package com.gamecore.actions.playback

import com.gamecore.actions.model.ActionSequence
import com.gamecore.actions.model.PlaybackFrame
import com.gamecore.actions.model.RecordedPoint
import com.gamecore.actions.model.TouchPhase
import com.gamecore.actions.record.CoordinateMapper
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong

/**
 * Raw `MotionEvent` actions used by [PlaybackFrame].
 *
 * These are the platform's own values, kept here so the planner and the binder contract agree without
 * the planner importing `android.view.MotionEvent`. A pure-JVM test can therefore exercise the planner
 * without Robolectric. The values are stable public API and the AIDL contract names them explicitly.
 */
object FrameAction {
    const val DOWN = 0
    const val UP = 1
    const val MOVE = 2
    const val CANCEL = 3
    const val POINTER_DOWN = 5
    const val POINTER_UP = 6
}

/** What the planner produced, plus every fact the UI needs to describe it honestly. */
data class PlannedSequence(
    val frames: List<PlaybackFrame>,
    val durationMs: Long,
    val maxPointers: Int,
    val droppedSamples: Int,
    val warnings: List<String>,
) {
    val isEmpty: Boolean get() = frames.isEmpty()
}

/**
 * Turns a recorded point list into the exact sequence of `MotionEvent`s Android expects.
 *
 * ### Why a recording is not a list of events
 *
 * A touchscreen reports *changes* at a `SYN_REPORT`, and several fingers can change in the same frame.
 * Android, however, has one `ACTION_DOWN` for the first finger, `ACTION_POINTER_DOWN` for each
 * additional finger, one `ACTION_MOVE` carrying every pointer that moved, `ACTION_POINTER_UP` for a
 * finger that leaves while others remain, and `ACTION_UP` only for the last one. Sending the kernel's
 * changes straight through would produce a stream no app has ever seen.
 *
 * This planner rebuilds that stream:
 *
 *  - New fingers in one frame become `DOWN` (if the screen was empty) followed by one `POINTER_DOWN`
 *    each, appended in the order they arrived so a pointer index stays stable for its lifetime.
 *  - All moves in one frame become a single `MOVE` carrying every pointer at its latest position.
 *  - Lifts become `POINTER_UP` until one finger remains, then `UP`.
 *  - A `CANCEL` releases everything at once.
 *
 * ### What it refuses to invent
 *
 * A recording that begins mid-gesture (the recorder was started while a finger was already down) has
 * `MOVE` samples for a pointer that never had a `DOWN`. Those samples cannot be replayed, because
 * starting with a `MOVE` is not a valid stream. They are counted in [PlannedSequence.droppedSamples]
 * and named in a warning; they are not turned into a synthetic touch at an unknown origin.
 *
 * Coordinates are normalised in the recording and become pixels only here, against the display the
 * playback is actually running on. A different aspect ratio therefore stretches the gesture rather than
 * silently moving it; the controller compares aspect ratios and warns before playback.
 */
@Singleton
class MotionEventPlanner @Inject constructor() {

    /**
     * @param width/height the display the playback will run on, in pixels.
     * @param speed playback multiplier: 2.0 is twice as fast, 0.5 is half speed.
     * @param stopAtEvent stop after this zero-based point ordinal (inclusive), releasing any finger that
     *   is still down. Null plays the whole sequence. Used by the timeline editor's "play to here".
     */
    fun plan(
        sequence: ActionSequence,
        width: Int,
        height: Int,
        speed: Float = 1f,
        stopAtEvent: Int? = sequence.stopAtEvent,
    ): Result<PlannedSequence> {
        if (width <= 0 || height <= 0) {
            return Result.failure(IllegalArgumentException("The display size is not known yet."))
        }
        if (sequence.points.isEmpty()) {
            return Result.failure(IllegalArgumentException("This sequence has no recorded points."))
        }
        if (sequence.points.size > MAX_POINTS) {
            return Result.failure(
                IllegalArgumentException(
                    "This sequence has ${sequence.points.size} points; the limit is $MAX_POINTS.",
                ),
            )
        }
        val safeSpeed = speed.takeIf { it.isFinite() && it > 0f }?.coerceIn(MIN_SPEED, MAX_SPEED) ?: 1f
        val sorted = sequence.points.withIndex()
            .sortedWith(compareBy({ it.value.timeUs }, { it.index }))
            .map { it.value }
        val limit = stopAtEvent?.let { (it + 1).coerceIn(0, sorted.size) } ?: sorted.size
        val usable = sorted.take(limit)
        if (usable.isEmpty()) {
            return Result.failure(IllegalArgumentException("The selected range contains no points."))
        }

        val firstUs = usable.first().timeUs
        val frames = ArrayList<PlaybackFrame>(usable.size + 8)
        val warnings = ArrayList<String>(4)
        val active = LinkedHashMap<Int, RecordedPoint>(MAX_POINTERS)
        var dropped = 0
        var maxPointers = 0
        var lastTimeMs = 0L
        var midGestureStartReported = false

        fun timeMsFor(point: RecordedPoint): Long {
            val relativeUs = (point.timeUs - firstUs).coerceAtLeast(0L)
            val scaled = (relativeUs / 1_000.0 / safeSpeed).roundToLong()
            return scaled.coerceAtLeast(0L)
        }

        fun emit(
            timeMs: Long,
            action: Int,
            ids: List<Int>,
            changedIndex: Int,
        ) {
            val xs = ArrayList<Float>(ids.size)
            val ys = ArrayList<Float>(ids.size)
            for (id in ids) {
                val point = active[id] ?: continue
                val (px, py) = CoordinateMapper.toPixels(point.x, point.y, width, height)
                xs += px
                ys += py
            }
            if (ids.size != xs.size) return
            if (ids.size > MAX_POINTERS) {
                throw IllegalStateException(
                    "A frame needs ${ids.size} pointers; Android touchscreens support at most $MAX_POINTERS.",
                )
            }
            if (ids.size > maxPointers) maxPointers = ids.size
            lastTimeMs = maxOf(lastTimeMs, timeMs)
            frames += PlaybackFrame(
                timeMs = timeMs,
                action = action,
                pointerIds = ids.toIntArray(),
                xs = xs.toFloatArray(),
                ys = ys.toFloatArray(),
                changedIndex = changedIndex,
                downTimeMs = 0L,
            )
        }

        try {
            // groupBy keeps first-encounter order for both the groups and their members.
            for ((timeUs, group) in usable.groupBy { it.timeUs }) {
                val timeMs = timeMsFor(group.first())
                val cancels = group.filter { it.phase == TouchPhase.CANCEL }
                if (cancels.isNotEmpty()) {
                    if (active.isNotEmpty()) {
                        emit(timeMs, FrameAction.CANCEL, active.keys.toList(), 0)
                        active.clear()
                    }
                    if (group.all { it.phase == TouchPhase.CANCEL }) continue
                }

                // 1. New fingers. A finger that goes down and moves in the same kernel frame is placed
                //    at the DOWN coordinate first; the MOVE below then advances it.
                var moved = false
                for (point in group) {
                    if (point.phase != TouchPhase.DOWN) continue
                    if (active.containsKey(point.fingerId)) {
                        // A duplicate DOWN is malformed. Treat it as a move to the new position rather
                        // than opening a second pointer with the same id.
                        active[point.fingerId] = point
                        dropped++
                        moved = true
                        continue
                    }
                    if (active.isEmpty()) {
                        active[point.fingerId] = point
                        emit(timeMs, FrameAction.DOWN, listOf(point.fingerId), 0)
                    } else {
                        active[point.fingerId] = point
                        emit(
                            timeMs,
                            FrameAction.POINTER_DOWN,
                            active.keys.toList(),
                            active.size - 1,
                        )
                    }
                }

                // 2. Movement. One MOVE per frame carrying every pointer, which is what the platform
                //    delivers after batching and what keeps a two-finger drag coherent.
                for (point in group) {
                    if (point.phase != TouchPhase.MOVE) continue
                    if (!active.containsKey(point.fingerId)) {
                        if (!midGestureStartReported) {
                            midGestureStartReported = true
                            warnings +=
                                "The recording starts mid-gesture: samples for a finger that never went " +
                                    "down were skipped."
                        }
                        dropped++
                        continue
                    }
                    active[point.fingerId] = point
                    moved = true
                }
                if (moved && active.isNotEmpty()) {
                    emit(timeMs, FrameAction.MOVE, active.keys.toList(), 0)
                }

                // 3. Lifts. POINTER_UP while more than one finger remains, UP for the last one.
                for (point in group) {
                    if (point.phase != TouchPhase.UP) continue
                    if (!active.containsKey(point.fingerId)) {
                        dropped++
                        continue
                    }
                    active[point.fingerId] = point
                    if (active.size == 1) {
                        emit(timeMs, FrameAction.UP, listOf(point.fingerId), 0)
                        active.clear()
                    } else {
                        val ids = active.keys.toList()
                        val index = ids.indexOf(point.fingerId)
                        emit(timeMs, FrameAction.POINTER_UP, ids, index)
                        active.remove(point.fingerId)
                    }
                }
            }

            // A cut sequence must not leave a finger pressed. Releasing with normal UPs is kinder than a
            // CANCEL: the game sees a clean lift at the last known position instead of a discarded touch.
            if (active.isNotEmpty()) {
                val releaseAt = lastTimeMs + 1L
                warnings +=
                    "Playback stopped before the recording ended; ${active.size} finger(s) were released " +
                        "at the cut."
                while (active.size > 1) {
                    val ids = active.keys.toList()
                    val last = ids.last()
                    emit(releaseAt, FrameAction.POINTER_UP, ids, ids.size - 1)
                    active.remove(last)
                }
                emit(releaseAt, FrameAction.UP, active.keys.toList(), 0)
                active.clear()
            }
        } catch (error: IllegalStateException) {
            return Result.failure(error)
        }

        if (frames.isEmpty()) {
            return Result.failure(
                IllegalArgumentException(
                    "No replayable touch events were found. Record a gesture that starts with a finger " +
                        "going down.",
                ),
            )
        }
        return Result.success(
            PlannedSequence(
                frames = frames,
                durationMs = frames.last().timeMs,
                maxPointers = maxPointers,
                droppedSamples = dropped,
                warnings = warnings,
            ),
        )
    }

    companion object {
        /** Android's practical ceiling for simultaneous touch points, and Actions' trigger ceiling. */
        const val MAX_POINTERS = 10

        /** A hard cap on an imported sequence, so a malicious file cannot exhaust memory. */
        const val MAX_POINTS = 200_000

        const val MIN_SPEED = 0.1f
        const val MAX_SPEED = 10f
    }
}
