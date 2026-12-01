package com.gamecore.actions.playback

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.gamecore.actions.model.RepeatMode
import com.gamecore.actions.model.RepeatSpec
import com.gamecore.service.ActionsPlaybackAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** What an accessibility playback pass actually did. */
data class AccessibilityPlaybackResult(
    val gesturesSent: Int,
    val cancelled: Boolean,
)

/**
 * The single-pointer playback path when Shizuku is unavailable.
 *
 * ### What this can and cannot do
 *
 * `AccessibilityService.dispatchGesture` is the only touch-injection API an ordinary app can be granted,
 * and it is not a general one. It can draw one stroke at a time: a path, a start and a duration. It cannot
 * put two fingers down at different moments, cannot move them independently, and cannot express the
 * `POINTER_DOWN`/`POINTER_UP` stream a real multi-finger gesture has. Feeding it a multi-finger recording
 * as a sequence of taps would be a different gesture that happens to use the same coordinates — the exact
 * silent substitution this feature must not make.
 *
 * So this bridge refuses [PlannedSequence.maxPointers] greater than one, and the controller says why in
 * the UI. A single-finger recording — the majority of taps, swipes and long presses — plays correctly.
 *
 * ### Timing and stopping
 *
 * Each gesture is dispatched when its recorded start time arrives. A gesture already being dispatched
 * cannot be cancelled by the API, so Stop stops scheduling new gestures and lets the current stroke finish
 * at its recorded end; the UI says "finishing the current stroke" rather than pretending the finger is
 * already up. A stroke longer than [GestureDescription.getMaxGestureDuration] is refused before anything is
 * dispatched, because truncating it would change the gesture.
 */
@Singleton
class ActionsGestureBridge @Inject constructor() {

    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var serviceRef: WeakReference<ActionsPlaybackAccessibilityService>? = null

    private val _ready = kotlinx.coroutines.flow.MutableStateFlow(false)
    val ready: kotlinx.coroutines.flow.StateFlow<Boolean> = _ready

    val isReady: Boolean get() = serviceRef?.get() != null

    fun attach(service: ActionsPlaybackAccessibilityService) {
        serviceRef = WeakReference(service)
        _ready.value = true
    }

    fun detach(service: ActionsPlaybackAccessibilityService) {
        val current = serviceRef?.get()
        if (current == null || current === service) {
            serviceRef = null
            _ready.value = false
        }
    }

    /**
     * Plays a single-pointer plan.
     *
     * Must be called from a coroutine on the main thread or any dispatcher: it switches to Main itself,
     * because `dispatchGesture` and its callback are main-thread APIs.
     */
    suspend fun play(
        plan: PlannedSequence,
        repeat: RepeatSpec = RepeatSpec(),
        control: PlaybackControl,
        onProgress: (PlaybackProgress) -> Unit = {},
    ): Result<AccessibilityPlaybackResult> = withContext(Dispatchers.Main) {
        val service = serviceRef?.get()
            ?: return@withContext Result.failure(
                IllegalStateException(
                    "GameCore's playback accessibility service is not running. Enable it in " +
                        "Accessibility settings, or use Shizuku.",
                ),
            )
        if (plan.maxPointers > 1) {
            return@withContext Result.failure(
                IllegalStateException(
                    "This sequence uses ${plan.maxPointers} fingers at once. Accessibility can only " +
                        "play one finger, and GameCore will not turn a multi-finger gesture into " +
                        "sequential taps. Enable Shizuku for multi-touch playback.",
                ),
            )
        }
        val gestures = groupGestures(plan)
        if (gestures.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("No single-finger gesture could be built from this sequence."),
            )
        }
        val tooLong = gestures.firstOrNull {
            it.upMs - it.downMs > GestureDescription.getMaxGestureDuration()
        }
        if (tooLong != null) {
            return@withContext Result.failure(
                IllegalStateException(
                    "A stroke lasts ${tooLong.upMs - tooLong.downMs} ms, longer than the " +
                        "${GestureDescription.getMaxGestureDuration()} ms an accessibility gesture may " +
                        "hold a touch. Use Shizuku for this sequence.",
                ),
            )
        }

        val settings = repeat.normalised()
        val totalIterations = when (settings.mode) {
            RepeatMode.ONCE -> 1
            RepeatMode.COUNT -> settings.count
            RepeatMode.INFINITE -> Int.MAX_VALUE
        }
        val reportedIterations = if (settings.mode == RepeatMode.INFINITE) -1 else totalIterations

        var sent = 0
        var cancelled = false
        var iterations = 0
        loop@ while (iterations < totalIterations) {
            if (control.cancelled) {
                cancelled = true
                break@loop
            }
            iterations++
            // Pause between passes is taken before the next touch-down, never mid-stroke: the
            // accessibility API cannot freeze a gesture it has already dispatched.
            if (control.pauseRequested) {
                while (control.pauseRequested && !control.cancelled) delay(PAUSE_POLL_MS)
                if (control.cancelled) {
                    cancelled = true
                    break@loop
                }
            }
            val base = SystemClock.uptimeMillis()
            var shift = 0L
            for ((index, gesture) in gestures.withIndex()) {
                if (control.cancelled) {
                    cancelled = true
                    break@loop
                }
                if (control.pauseRequested) {
                    val pausedAt = SystemClock.uptimeMillis()
                    while (control.pauseRequested && !control.cancelled) delay(PAUSE_POLL_MS)
                    if (control.cancelled) {
                        cancelled = true
                        break@loop
                    }
                    // A gesture's start is scheduled from the wall clock, so a pause is removed from
                    // the wait: every later gesture starts at its recorded offset plus the paused time.
                    shift += SystemClock.uptimeMillis() - pausedAt
                }
                val target = base + gesture.downMs + shift
                while (SystemClock.uptimeMillis() < target) {
                    if (control.cancelled) {
                        cancelled = true
                        break@loop
                    }
                    delay(TICK_MS)
                }

                val path = Path().apply {
                    moveTo(gesture.points.first().first, gesture.points.first().second)
                    for (point in gesture.points.drop(1)) lineTo(point.first, point.second)
                    if (gesture.points.size == 1) {
                        lineTo(gesture.points.first().first, gesture.points.first().second)
                    }
                }
                val duration = (gesture.upMs - gesture.downMs).coerceAtLeast(1L)
                val description = GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(path, 0L, duration))
                    .build()
                val completed = suspendCancellableCoroutine { continuation ->
                    val callback = object : AccessibilityService.GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (continuation.isActive) continuation.resume(true)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (continuation.isActive) continuation.resume(false)
                        }
                    }
                    val accepted = try {
                        service.dispatchGesture(description, callback, main)
                    } catch (error: Throwable) {
                        if (continuation.isActive) continuation.resume(false)
                        false
                    }
                    if (!accepted && continuation.isActive) continuation.resume(false)
                }
                if (!completed) {
                    return@withContext Result.failure(
                        IllegalStateException(
                            "Android cancelled the accessibility gesture. Another accessibility " +
                                "service may be drawing at the same time.",
                        ),
                    )
                }
                sent++
                onProgress(
                    PlaybackProgress(
                        step = index + 1,
                        totalSteps = gestures.size,
                        iteration = iterations,
                        totalIterations = reportedIterations,
                        elapsedMs = gesture.upMs,
                        activePointers = 0,
                    ),
                )
            }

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
        Result.success(AccessibilityPlaybackResult(gesturesSent = sent, cancelled = cancelled))
    }

    private fun groupGestures(plan: PlannedSequence): List<AccessibilityGesture> {
        val gestures = ArrayList<AccessibilityGesture>()
        var points: MutableList<Pair<Float, Float>>? = null
        var downMs = 0L
        for (frame in plan.frames) {
            when (frame.action) {
                FrameAction.DOWN -> {
                    points = mutableListOf(frame.xs[0] to frame.ys[0])
                    downMs = frame.timeMs
                }

                FrameAction.MOVE -> points?.add(frame.xs[0] to frame.ys[0])

                FrameAction.UP -> {
                    val current = points ?: continue
                    current += frame.xs[0] to frame.ys[0]
                    gestures += AccessibilityGesture(downMs, frame.timeMs, current)
                    points = null
                }

                FrameAction.CANCEL -> points = null
                // POINTER_DOWN/UP cannot appear when maxPointers <= 1, but if a malformed plan did
                // carry one, dropping it silently would play the wrong gesture. The plan validation
                // above already refuses multi-pointer plans; this branch keeps the compiler exhaustive.
                else -> Unit
            }
        }
        return gestures
    }

    private data class AccessibilityGesture(
        val downMs: Long,
        val upMs: Long,
        val points: List<Pair<Float, Float>>,
    )

    private companion object {
        const val PAUSE_POLL_MS = 20L
        const val TICK_MS = 5L
    }
}
