package com.gamecore.actions.playback

import android.os.SystemClock
import com.gamecore.actions.model.PlaybackFrame
import com.gamecore.actions.model.RepeatMode
import com.gamecore.actions.model.RepeatSpec
import com.gamecore.core.wheel.InjectionBackendStatus
import com.gamecore.core.wheel.ShizukuInputBridge
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The pause and stop controls the overlay and the monitor share with a running playback.
 *
 * Pause is a request, not a state flip, because a gesture cannot be frozen halfway: the engine finishes
 * the gesture it is in (until no pointer is down) and only then holds. Stopping is immediate and sends a
 * `CANCEL`, because a finger left pressed in a game after the user pressed Stop is a bug, not a pause.
 */
class PlaybackControl {

    @Volatile
    var pauseRequested: Boolean = false
        private set

    @Volatile
    var cancelled: Boolean = false
        private set

    fun requestPause() {
        pauseRequested = true
    }

    fun resume() {
        pauseRequested = false
    }

    fun cancel() {
        cancelled = true
        pauseRequested = false
    }
}

/** One progress tick, already in the units the monitor renders. */
data class PlaybackProgress(
    val step: Int,
    val totalSteps: Int,
    val iteration: Int,
    val totalIterations: Int,
    val elapsedMs: Long,
    val activePointers: Int,
)

/** How a playback pass ended. A failure carries the reason, not a silent stop. */
data class PlaybackResult(
    val iterationsPlayed: Int,
    val framesSent: Int,
    val lateFrames: Int,
    val cancelled: Boolean,
)

/**
 * Plays a [PlannedSequence] through the privileged injector.
 *
 * ### Timing
 *
 * Every frame carries an offset from the recording. The engine waits until that offset has elapsed on
 * the wall clock, then stamps the event with `downTime + offset`, so the timeline the game sees is the
 * recorded one scaled by speed — not the engine's scheduling jitter. If the device falls behind (a
 * binder stall, a busy main thread), the frame is sent late rather than skipped, and the count is
 * reported in [PlaybackResult.lateFrames]. There is no claim of frame-perfect replay.
 *
 * ### One stream at a time
 *
 * [AtomicBoolean] guards this engine, and the injector itself refuses to stack a second DOWN on an open
 * stream. The overlay additionally refuses to start Actions while the High Sensitivity Wheel is
 * injecting, because the helper has one stream slot by design.
 *
 * ### Cleanup
 *
 * Whatever happens — completion, cancellation, a rejected frame, a binder death — the engine calls
 * `releaseAll` before returning. The helper then sends one `CANCEL` for anything it still holds, so a
 * game never keeps a pressed finger after playback ends.
 */
@Singleton
class PlaybackEngine @Inject constructor(
    private val bridge: ShizukuInputBridge,
) {

    private val running = AtomicBoolean(false)

    fun isRunning(): Boolean = running.get()

    /**
     * Plays [plan] [repeat] times.
     *
     * The caller owns the loop/chain: this method plays one sequence's own repeat count and returns. A
     * chain link is the controller's next call, which keeps repository lookups out of the timing path.
     */
    suspend fun play(
        plan: PlannedSequence,
        repeat: RepeatSpec = RepeatSpec(),
        control: PlaybackControl = PlaybackControl(),
        onProgress: (PlaybackProgress) -> Unit = {},
    ): Result<PlaybackResult> {
        if (plan.frames.isEmpty()) {
            return Result.failure(IllegalArgumentException("There is nothing to play."))
        }
        if (!running.compareAndSet(false, true)) {
            return Result.failure(IllegalStateException("Another playback is already running."))
        }
        try {
            val readiness = awaitReady()
            if (readiness != null) return Result.failure(IllegalStateException(readiness))

            val settings = repeat.normalised()
            val totalIterations = when (settings.mode) {
                RepeatMode.ONCE -> 1
                RepeatMode.COUNT -> settings.count
                RepeatMode.INFINITE -> Int.MAX_VALUE
            }
            val reportedIterations = if (settings.mode == RepeatMode.INFINITE) -1 else totalIterations
            var iterations = 0
            var framesSent = 0
            var lateFrames = 0
            var cancelled = false
            var failed: String? = null

            loop@ while (iterations < totalIterations) {
                if (control.cancelled) {
                    cancelled = true
                    break@loop
                }
                iterations++
                var downTime = 0L
                var base = 0L
                for ((index, frame) in plan.frames.withIndex()) {
                    if (control.cancelled) {
                        cancelled = true
                        break@loop
                    }
                    // Pause only at a gesture boundary. A frame list starts with DOWN and ends with
                    // UP/CANCEL, so a DOWN is exactly "about to touch, nothing held".
                    if (control.pauseRequested && frame.action == FrameAction.DOWN) {
                        val pausedAt = SystemClock.uptimeMillis()
                        while (control.pauseRequested && !control.cancelled) {
                            delay(PAUSE_POLL_MS)
                        }
                        if (control.cancelled) {
                            cancelled = true
                            break@loop
                        }
                        // A pause before the first frame must not leave the stream's down time in the
                        // past; one after a frame only shifts the wall-clock wait, never the event
                        // timeline the game sees.
                        if (downTime != 0L) {
                            base += SystemClock.uptimeMillis() - pausedAt
                        }
                    }
                    if (downTime == 0L) {
                        downTime = SystemClock.uptimeMillis()
                        base = downTime
                    }

                    val target = base + frame.timeMs
                    if (!sleepUntil(target, control)) {
                        cancelled = true
                        break@loop
                    }
                    val late = (SystemClock.uptimeMillis() - target).coerceAtLeast(0L)
                    if (late > LATE_FRAME_THRESHOLD_MS) lateFrames++

                    val accepted = bridge.injectFrame(
                        pointerIds = frame.pointerIds,
                        xs = frame.xs,
                        ys = frame.ys,
                        action = frame.action,
                        changedIndex = frame.changedIndex,
                        downTime = downTime,
                        eventTime = downTime + frame.timeMs,
                    )
                    if (!accepted) {
                        failed = bridge.state.value.lastError
                            ?: "The input dispatcher rejected frame ${index + 1} of ${plan.frames.size}."
                        break@loop
                    }
                    framesSent++
                    onProgress(
                        PlaybackProgress(
                            step = index + 1,
                            totalSteps = plan.frames.size,
                            iteration = iterations,
                            totalIterations = reportedIterations,
                            elapsedMs = frame.timeMs,
                            activePointers = activePointersAfter(frame),
                        ),
                    )
                }

                if (failed != null) break@loop
                if (iterations < totalIterations) {
                    val waitUntil = SystemClock.uptimeMillis() + settings.delayMs
                    while (SystemClock.uptimeMillis() < waitUntil) {
                        if (control.cancelled) {
                            cancelled = true
                            break@loop
                        }
                        delay(PAUSE_POLL_MS)
                    }
                }
            }

            val error = failed
            return if (error != null) {
                Result.failure(IllegalStateException(error))
            } else {
                Result.success(
                    PlaybackResult(
                        iterationsPlayed = iterations,
                        framesSent = framesSent,
                        lateFrames = lateFrames,
                        cancelled = cancelled,
                    ),
                )
            }
        } finally {
            // Idempotent, and the only cleanup that also covers a helper whose state disagrees with ours.
            bridge.releaseAll()
            running.set(false)
        }
    }

    private fun activePointersAfter(frame: PlaybackFrame): Int = when (frame.action) {
        FrameAction.UP, FrameAction.CANCEL -> 0
        FrameAction.POINTER_UP -> (frame.pointerCount - 1).coerceAtLeast(0)
        else -> frame.pointerCount
    }

    /**
     * Waits for the injector to be usable.
     *
     * Returns null when ready, or a sentence explaining why not. A terminal backend state ends the wait
     * immediately instead of making the user watch a spinner for six seconds.
     */
    private suspend fun awaitReady(): String? {
        if (bridge.state.value.canInject) return null
        bridge.armForActions()
        if (bridge.state.value.canInject) return null
        withTimeoutOrNull(READY_TIMEOUT_MS) {
            bridge.state.first { state ->
                state.canInject || (
                    !state.bound &&
                        state.status != InjectionBackendStatus.UNKNOWN &&
                        state.status != InjectionBackendStatus.BINDING
                    )
            }
        }
        val state = bridge.state.value
        return if (state.canInject) {
            null
        } else {
            "Touch injection is not ready: ${state.detail}"
        }
    }

    /**
     * Sleeps until [target], cancellable within a few milliseconds.
     *
     * `delay` alone can overshoot by a scheduler quantum. The last couple of milliseconds are a short
     * yield loop so a 120 Hz recording is not quantised to the timer's granularity; the loop is bounded
     * to that final sliver and never runs for a long wait.
     */
    private suspend fun sleepUntil(target: Long, control: PlaybackControl): Boolean {
        while (true) {
            if (control.cancelled) return false
            val remaining = target - SystemClock.uptimeMillis()
            if (remaining <= 0L) return true
            if (remaining > SPIN_THRESHOLD_MS) {
                delay(remaining - SPIN_THRESHOLD_MS)
            } else {
                while (SystemClock.uptimeMillis() < target) {
                    if (control.cancelled) return false
                    Thread.yield()
                }
                return true
            }
        }
    }

    private companion object {
        const val READY_TIMEOUT_MS = 8_000L
        const val PAUSE_POLL_MS = 15L
        const val SPIN_THRESHOLD_MS = 3L
        const val LATE_FRAME_THRESHOLD_MS = 8L
    }
}
