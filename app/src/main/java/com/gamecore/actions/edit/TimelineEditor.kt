package com.gamecore.actions.edit

import com.gamecore.actions.model.ActionSequence
import com.gamecore.actions.model.RecordedPoint
import com.gamecore.actions.model.TouchPhase

/**
 * One finger's journey from a DOWN to the UP or CANCEL that ends it.
 *
 * A recording is a flat list of samples because that is what the kernel hands over; a person editing it
 * thinks in strokes. This is the translation, and it is deliberately a pure value: the editor can hold
 * one across a recomposition, compare two, and hand it back to [TimelineEditor] without either side
 * knowing about Compose or Room.
 */
data class Stroke(
    val fingerId: Int,
    val points: List<RecordedPoint>,
) {
    val startUs: Long get() = points.first().timeUs
    val endUs: Long get() = points.last().timeUs
    val durationUs: Long get() = (endUs - startUs).coerceAtLeast(0L)
    val downPoint: RecordedPoint get() = points.first()
    val isComplete: Boolean
        get() = points.last().phase == TouchPhase.UP || points.last().phase == TouchPhase.CANCEL
}

/**
 * The pure editing layer behind the Actions timeline.
 *
 * Every operation takes the old point list and returns a new one; nothing mutates, and nothing here
 * touches Android. That is what lets the invariants a playback engine depends on be unit-tested on the
 * JVM: a finger may not move before it is down, may not go down twice, and may not end the sequence still
 * held. The planner can survive a broken list by releasing what is open, but a saved sequence should not
 * need it, and an imported file definitely should not be trusted to be well-formed.
 *
 * Operations work at **stroke** granularity on purpose. Deleting one MOVE sample out of a swipe leaves a
 * gesture that still looks like a swipe but is no longer the one the user performed; deleting the stroke
 * is a thing a person can see and undo by recording again. Time and position edits apply to a whole
 * stroke for the same reason.
 */
object TimelineEditor {

    /** Strokes in start order, one per DOWN..UP run. Samples outside a run are ignored. */
    fun strokes(points: List<RecordedPoint>): List<Stroke> {
        val result = ArrayList<Stroke>()
        val open = LinkedHashMap<Int, MutableList<RecordedPoint>>()
        for (point in points.sortedWith(compareBy({ it.timeUs }, { it.fingerId }))) {
            when (point.phase) {
                TouchPhase.DOWN -> {
                    // A second DOWN without an UP is malformed input; the first run is closed as it
                    // stands rather than swallowing the new one into it.
                    open.remove(point.fingerId)?.let { result += Stroke(point.fingerId, it) }
                    open[point.fingerId] = mutableListOf(point)
                }

                TouchPhase.MOVE -> open[point.fingerId]?.add(point)

                TouchPhase.UP, TouchPhase.CANCEL -> {
                    val run = open.remove(point.fingerId) ?: continue
                    run.add(point)
                    result += Stroke(point.fingerId, run)
                }
            }
        }
        // An unterminated run is still shown, so the user can see the truncated stroke and delete it.
        open.forEach { (finger, run) -> result += Stroke(finger, run) }
        return result.sortedWith(compareBy({ it.startUs }, { it.fingerId }))
    }

    /** Removes one stroke, identified by its finger and its start time. */
    fun deleteStroke(points: List<RecordedPoint>, fingerId: Int, startUs: Long): List<RecordedPoint> {
        val stroke = strokes(points).firstOrNull { it.fingerId == fingerId && it.startUs == startUs }
            ?: return points
        val doomed = stroke.points.toSet()
        return points.filterNot { it in doomed }
    }

    /** Removes every stroke of one finger. */
    fun deleteFinger(points: List<RecordedPoint>, fingerId: Int): List<RecordedPoint> =
        points.filterNot { it.fingerId == fingerId }

    /**
     * Moves one stroke in time, clamped so it cannot start before zero.
     *
     * The whole stroke moves together, which is what preserves its shape. Two strokes of the same finger
     * may be moved into each other; [validate] reports that rather than this function silently dropping
     * or reordering one of them.
     */
    fun shiftStroke(
        points: List<RecordedPoint>,
        fingerId: Int,
        startUs: Long,
        deltaUs: Long,
    ): List<RecordedPoint> {
        val stroke = strokes(points).firstOrNull { it.fingerId == fingerId && it.startUs == startUs }
            ?: return points
        val shift = deltaUs.coerceAtLeast(-stroke.startUs)
        val moved = stroke.points.toSet()
        return points
            .map { if (it in moved) it.copy(timeUs = it.timeUs + shift) else it }
            .sortedWith(compareBy({ it.timeUs }, { it.fingerId }))
    }

    /**
     * Moves one stroke in screen space by a fraction of the display.
     *
     * [RecordedPoint.x] and [y] are the normalised truth the planner replays. The raw pair is kept in
     * step by inverting the sequence's own axis range, because leaving it behind would make the
     * diagnostics screen show a raw coordinate that no longer corresponds to the point being injected —
     * the one place where a stale number would look like a device fault.
     */
    fun nudgeStroke(
        sequence: ActionSequence,
        fingerId: Int,
        startUs: Long,
        dxFraction: Float,
        dyFraction: Float,
    ): List<RecordedPoint> {
        val stroke = strokes(sequence.points)
            .firstOrNull { it.fingerId == fingerId && it.startUs == startUs }
            ?: return sequence.points
        val moved = stroke.points.toSet()
        return sequence.points.map { point ->
            if (point !in moved) return@map point
            val x = (point.x + dxFraction).coerceIn(0f, 1f)
            val y = (point.y + dyFraction).coerceIn(0f, 1f)
            point.copy(
                x = x,
                y = y,
                rawX = rawFor(x, sequence.axisMinX, sequence.axisMaxX),
                rawY = rawFor(y, sequence.axisMinY, sequence.axisMaxY),
            )
        }
    }

    /** Re-times every sample by a factor. `2f` is half speed; `0.5f` is double speed. */
    fun scaleTimes(points: List<RecordedPoint>, factor: Float): List<RecordedPoint> {
        if (!factor.isFinite() || factor <= 0f) return points
        return points.map { it.copy(timeUs = (it.timeUs * factor).toLong().coerceAtLeast(0L)) }
            .sortedWith(compareBy({ it.timeUs }, { it.fingerId }))
    }

    /** The sequence's duration after an edit, from the samples rather than the stored column. */
    fun durationUs(points: List<RecordedPoint>): Long =
        points.maxOfOrNull { it.timeUs } ?: 0L

    /**
     * Problems a person can fix, in the order they appear.
     *
     * This is not a parser and it never throws: an imported file that breaks every rule still opens,
     * with the reasons listed, because refusing to show a recording is how a user loses the one they
     * were trying to repair. The planner independently refuses what it cannot inject.
     */
    fun validate(sequence: ActionSequence): List<String> {
        val problems = ArrayList<String>()
        val points = sequence.points
        if (points.isEmpty()) {
            problems += "This sequence has no points."
            return problems
        }
        if (points.size > 200_000) {
            problems += "This sequence has more than 200,000 points and will not be saved."
        }
        if (points.any { it.x !in 0f..1f || it.y !in 0f..1f }) {
            problems += "Some points are outside the screen; they will be clamped when played."
        }
        if (points.any { it.timeUs < 0L }) {
            problems += "Some timestamps are negative."
        }
        val perFinger = points.groupBy { it.fingerId }.toSortedMap()
        for ((finger, samples) in perFinger) {
            var open = false
            var downs = 0
            for (sample in samples.sortedBy { it.timeUs }) {
                when (sample.phase) {
                    TouchPhase.DOWN -> {
                        if (open) problems += "Finger $finger goes down twice without lifting."
                        open = true
                        downs++
                    }

                    TouchPhase.MOVE -> if (!open) {
                        problems += "Finger $finger moves before it goes down."
                    }

                    TouchPhase.UP, TouchPhase.CANCEL -> {
                        if (!open) problems += "Finger $finger lifts without going down."
                        open = false
                    }
                }
            }
            if (open) problems += "Finger $finger is still down at the end; playback will release it."
            if (downs == 0) problems += "Finger $finger has no touch-down at all."
        }
        val peak = sequence.maximumSimultaneousPointers
        if (peak > MAX_POINTERS) {
            problems += "Up to $peak fingers are down at once; Android injects at most $MAX_POINTERS."
        }
        return problems
    }

    /** The inverse of the recorder's axis mapping, so a nudged point keeps a truthful raw pair. */
    fun rawFor(value: Float, min: Int, max: Int): Int {
        if (max <= min) return 0
        return (min + value.coerceIn(0f, 1f) * (max - min)).toInt()
    }

    const val MAX_POINTERS = 10
}
