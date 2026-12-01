package com.gamecore.actions.edit

import com.gamecore.actions.model.ActionSequence
import com.gamecore.actions.model.RecordedPoint
import com.gamecore.actions.model.TouchPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The stroke editor, driven on the JVM.
 *
 * The editor is where a recording stops being a kernel transcript and becomes something a person can
 * repair: a truncated stroke deleted, a whole finger removed, a gesture moved off the edge of the
 * screen. Every operation here is pure, so the invariants the planner relies on can be asserted without
 * a device, a database or a composition.
 */
class TimelineEditorTest {

    // -------------------------------------------------------------------------------------------- strokes

    @Test
    fun `strokes split per finger in start order`() {
        val points = listOf(
            point(0, TouchPhase.DOWN, 0),
            point(1, TouchPhase.DOWN, 10),
            point(0, TouchPhase.MOVE, 20),
            point(0, TouchPhase.UP, 30),
            point(1, TouchPhase.UP, 40),
            point(0, TouchPhase.DOWN, 50),
            point(0, TouchPhase.UP, 60),
        )

        val strokes = TimelineEditor.strokes(points)

        assertEquals(3, strokes.size)
        assertEquals(listOf(0, 1, 0), strokes.map { it.fingerId })
        assertEquals(listOf(0L, 10L, 50L), strokes.map { it.startUs })
        assertEquals(3, strokes[0].points.size)
        assertEquals(2, strokes[1].points.size)
        assertTrue(strokes.all { it.isComplete })
    }

    @Test
    fun `a move before any down is not invented into a stroke`() {
        val points = listOf(
            point(0, TouchPhase.MOVE, 0),
            point(0, TouchPhase.DOWN, 10),
            point(0, TouchPhase.UP, 20),
        )

        val strokes = TimelineEditor.strokes(points)

        assertEquals(1, strokes.size)
        assertEquals(10L, strokes.single().startUs)
    }

    @Test
    fun `an unterminated stroke is shown but marked incomplete`() {
        val points = listOf(
            point(3, TouchPhase.DOWN, 100),
            point(3, TouchPhase.MOVE, 200),
        )

        val stroke = TimelineEditor.strokes(points).single()

        assertFalse(stroke.isComplete)
        assertEquals(100L, stroke.startUs)
        assertEquals(100L, stroke.durationUs)
    }

    @Test
    fun `a duplicate down closes the first run instead of merging it`() {
        val points = listOf(
            point(0, TouchPhase.DOWN, 0),
            point(0, TouchPhase.DOWN, 10),
            point(0, TouchPhase.UP, 20),
        )

        val strokes = TimelineEditor.strokes(points)

        assertEquals(2, strokes.size)
        assertEquals(0L, strokes[0].startUs)
        assertEquals(10L, strokes[1].startUs)
    }

    // -------------------------------------------------------------------------------------------- deletes

    @Test
    fun `deleteStroke removes only the identified run`() {
        val points = listOf(
            point(0, TouchPhase.DOWN, 0),
            point(0, TouchPhase.UP, 10),
            point(1, TouchPhase.DOWN, 20),
            point(1, TouchPhase.UP, 30),
            point(0, TouchPhase.DOWN, 40),
            point(0, TouchPhase.UP, 50),
        )

        val result = TimelineEditor.deleteStroke(points, fingerId = 0, startUs = 40)

        assertEquals(listOf(0L, 10L, 20L, 30L), result.map { it.timeUs })
    }

    @Test
    fun `deleteStroke with an unknown run leaves the list unchanged`() {
        val points = listOf(point(0, TouchPhase.DOWN, 0), point(0, TouchPhase.UP, 10))

        assertEquals(points, TimelineEditor.deleteStroke(points, 0, startUs = 999))
    }

    @Test
    fun `deleteFinger removes every run of that finger`() {
        val points = listOf(
            point(0, TouchPhase.DOWN, 0),
            point(0, TouchPhase.UP, 10),
            point(1, TouchPhase.DOWN, 20),
            point(1, TouchPhase.UP, 30),
        )

        val result = TimelineEditor.deleteFinger(points, fingerId = 1)

        assertEquals(listOf(0, 0), result.map { it.fingerId })
    }

    // ---------------------------------------------------------------------------------------------- moves

    @Test
    fun `shiftStroke keeps the shape and refuses to start before zero`() {
        val points = listOf(
            point(0, TouchPhase.DOWN, 100),
            point(0, TouchPhase.MOVE, 150),
            point(0, TouchPhase.UP, 200),
        )

        val result = TimelineEditor.shiftStroke(points, 0, 100, -500)

        assertEquals(listOf(0L, 50L, 100L), result.map { it.timeUs })
        assertEquals(listOf(50L, 50L), result.zipWithNext { a, b -> b.timeUs - a.timeUs })
    }

    @Test
    fun `shiftStroke moves only the identified run`() {
        val points = listOf(
            point(0, TouchPhase.DOWN, 0),
            point(0, TouchPhase.UP, 10),
            point(0, TouchPhase.DOWN, 100),
            point(0, TouchPhase.UP, 110),
        )

        val result = TimelineEditor.shiftStroke(points, 0, 100, 50)

        assertEquals(listOf(0L, 10L, 150L, 160L), result.map { it.timeUs })
    }

    @Test
    fun `nudgeStroke clamps inside the screen and keeps raw truthful`() {
        val sequence = sequence(
            listOf(
                point(0, TouchPhase.DOWN, 0, x = 0.95f, y = 0.05f),
                point(0, TouchPhase.UP, 10, x = 0.95f, y = 0.05f),
            ),
        )

        val result = TimelineEditor.nudgeStroke(sequence, 0, 0, dxFraction = 0.2f, dyFraction = -0.2f)

        assertEquals(1f, result[0].x, 0f)
        assertEquals(0f, result[0].y, 0f)
        assertEquals(1000, result[0].rawX)
        assertEquals(0, result[0].rawY)
    }

    @Test
    fun `scaleTimes scales every sample and keeps order`() {
        val points = listOf(
            point(0, TouchPhase.DOWN, 100),
            point(0, TouchPhase.MOVE, 200),
            point(0, TouchPhase.UP, 300),
        )

        val result = TimelineEditor.scaleTimes(points, 0.5f)

        assertEquals(listOf(50L, 100L, 150L), result.map { it.timeUs })
    }

    @Test
    fun `scaleTimes ignores a factor that is not a positive number`() {
        val points = listOf(point(0, TouchPhase.DOWN, 100), point(0, TouchPhase.UP, 200))

        assertEquals(points, TimelineEditor.scaleTimes(points, 0f))
        assertEquals(points, TimelineEditor.scaleTimes(points, -2f))
        assertEquals(points, TimelineEditor.scaleTimes(points, Float.NaN))
    }

    @Test
    fun `duration comes from the samples`() {
        val points = listOf(point(0, TouchPhase.DOWN, 40), point(0, TouchPhase.UP, 90))

        assertEquals(90L, TimelineEditor.durationUs(points))
        assertEquals(0L, TimelineEditor.durationUs(emptyList()))
    }

    // ------------------------------------------------------------------------------------------- validate

    @Test
    fun `a well formed sequence has no problems`() {
        val sequence = sequence(
            listOf(
                point(0, TouchPhase.DOWN, 0, x = 0.2f, y = 0.2f),
                point(0, TouchPhase.MOVE, 10, x = 0.4f, y = 0.4f),
                point(0, TouchPhase.UP, 20, x = 0.6f, y = 0.6f),
            ),
        )

        assertEquals(emptyList<String>(), TimelineEditor.validate(sequence))
    }

    @Test
    fun `an empty sequence is reported rather than thrown`() {
        val problems = TimelineEditor.validate(sequence(emptyList()))

        assertTrue(problems.single().contains("no points", ignoreCase = true))
    }

    @Test
    fun `a move without a down is reported`() {
        val problems = TimelineEditor.validate(
            sequence(
                listOf(
                    point(2, TouchPhase.MOVE, 0),
                    point(2, TouchPhase.DOWN, 10),
                    point(2, TouchPhase.UP, 20),
                ),
            ),
        )

        assertTrue(problems.any { it.contains("moves before it goes down") })
    }

    @Test
    fun `a second down without a lift is reported`() {
        val problems = TimelineEditor.validate(
            sequence(
                listOf(
                    point(0, TouchPhase.DOWN, 0),
                    point(0, TouchPhase.DOWN, 10),
                    point(0, TouchPhase.UP, 20),
                ),
            ),
        )

        assertTrue(problems.any { it.contains("goes down twice") })
    }

    @Test
    fun `a finger still down at the end is reported`() {
        val problems = TimelineEditor.validate(
            sequence(listOf(point(0, TouchPhase.DOWN, 0), point(0, TouchPhase.MOVE, 10))),
        )

        assertTrue(problems.any { it.contains("still down at the end") })
    }

    @Test
    fun `a lift without a down is reported`() {
        val problems = TimelineEditor.validate(
            sequence(listOf(point(0, TouchPhase.UP, 0))),
        )

        assertTrue(problems.any { it.contains("lifts without going down") })
        assertTrue(problems.any { it.contains("no touch-down at all") })
    }

    @Test
    fun `a coordinate outside the screen is a warning with a consequence`() {
        val sequence = sequence(
            listOf(
                point(0, TouchPhase.DOWN, 0, x = 1.4f),
                point(0, TouchPhase.UP, 10, x = 1.4f),
            ),
        )

        val problems = TimelineEditor.validate(sequence)

        assertTrue(problems.any { it.contains("outside the screen") })
        assertTrue(problems.any { it.contains("clamped") })
    }

    @Test
    fun `more than ten simultaneous pointers is named`() {
        val points = ArrayList<RecordedPoint>()
        for (finger in 0..10) {
            points += point(finger, TouchPhase.DOWN, 0)
        }
        for (finger in 0..10) {
            points += point(finger, TouchPhase.UP, 10)
        }

        val problems = TimelineEditor.validate(sequence(points))

        assertTrue(problems.any { it.contains("11 fingers") && it.contains("at most 10") })
    }

    // --------------------------------------------------------------------------------------------- helpers

    @Test
    fun `rawFor inverts the recorder's range`() {
        assertEquals(0, TimelineEditor.rawFor(0f, 0, 1079))
        assertEquals(1079, TimelineEditor.rawFor(1f, 0, 1079))
        assertEquals(541, TimelineEditor.rawFor(0.5f, 1, 1081))
        assertEquals(0, TimelineEditor.rawFor(0.5f, 10, 10))
    }

    private fun point(
        finger: Int,
        phase: TouchPhase,
        timeUs: Long,
        x: Float = 0.5f,
        y: Float = 0.5f,
    ) = RecordedPoint(
        fingerId = finger,
        phase = phase,
        timeUs = timeUs,
        x = x,
        y = y,
        rawX = (x * 1000).toInt(),
        rawY = (y * 1000).toInt(),
        pressure = null,
    )

    private fun sequence(points: List<RecordedPoint>) = ActionSequence(
        name = "test",
        points = points,
        durationUs = TimelineEditor.durationUs(points),
        screenWidth = 1000,
        screenHeight = 1000,
        axisMinX = 0,
        axisMaxX = 1000,
        axisMinY = 0,
        axisMaxY = 1000,
    )
}
