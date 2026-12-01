package com.gamecore.actions.playback

import com.gamecore.actions.model.ActionSequence
import com.gamecore.actions.model.RecordedPoint
import com.gamecore.actions.model.TouchPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The recording → `MotionEvent` translation, on the JVM.
 *
 * The planner is the load-bearing piece of playback: a game does not receive a list of samples, it
 * receives Android's pointer protocol. These tests pin the protocol rules that are easy to get subtly
 * wrong — a second finger is `POINTER_DOWN`, not `DOWN`; a lift carries the index of the finger that
 * left; the last lift is `UP`; a cut sequence releases what it left held — without needing a device.
 */
class MotionEventPlannerTest {

    private val planner = MotionEventPlanner()

    @Test
    fun `a single tap becomes down then up`() {
        val planned = plan(
            listOf(
                down(0, 0, x = 0.25f, y = 0.75f),
                up(0, 10_000, x = 0.25f, y = 0.75f),
            ),
        )

        assertEquals(2, planned.frames.size)
        assertEquals(FrameAction.DOWN, planned.frames[0].action)
        assertEquals(FrameAction.UP, planned.frames[1].action)
        assertEquals(0L, planned.frames[0].timeMs)
        assertEquals(10L, planned.frames[1].timeMs)
        assertEquals(250f, planned.frames[0].xs[0], 0.5f)
        assertEquals(750f, planned.frames[0].ys[0], 0.5f)
        assertEquals(1, planned.maxPointers)
        assertEquals(0, planned.droppedSamples)
    }

    @Test
    fun `a second finger is a pointer down and a lift carries its index`() {
        val planned = plan(
            listOf(
                down(0, 0, x = 0.1f, y = 0.1f),
                down(1, 0, x = 0.9f, y = 0.9f),
                move(0, 10_000, x = 0.2f, y = 0.2f),
                move(1, 10_000, x = 0.8f, y = 0.8f),
                up(1, 20_000, x = 0.8f, y = 0.8f),
                up(0, 30_000, x = 0.2f, y = 0.2f),
            ),
        )

        assertEquals(
            listOf(
                FrameAction.DOWN,
                FrameAction.POINTER_DOWN,
                FrameAction.MOVE,
                FrameAction.POINTER_UP,
                FrameAction.UP,
            ),
            planned.frames.map { it.action },
        )
        assertEquals(1, planned.frames[1].changedIndex)
        assertEquals(listOf(0, 1), planned.frames[1].pointerIds.toList())
        assertEquals(listOf(0, 1), planned.frames[2].pointerIds.toList())
        assertEquals(1, planned.frames[3].changedIndex)
        assertEquals(listOf(0), planned.frames[4].pointerIds.toList())
        assertEquals(2, planned.maxPointers)
    }

    @Test
    fun `lifting the first of two fingers keeps the remaining pointer id`() {
        val planned = plan(
            listOf(
                down(0, 0),
                down(1, 0),
                up(0, 10_000),
                up(1, 20_000),
            ),
        )

        assertEquals(FrameAction.POINTER_UP, planned.frames[2].action)
        assertEquals(0, planned.frames[2].changedIndex)
        assertEquals(FrameAction.UP, planned.frames[3].action)
        assertEquals(listOf(1), planned.frames[3].pointerIds.toList())
    }

    @Test
    fun `a cancel releases everything at once`() {
        val planned = plan(
            listOf(
                down(0, 0),
                down(1, 0),
                cancel(1, 10_000),
            ),
        )

        assertEquals(FrameAction.CANCEL, planned.frames.last().action)
        assertEquals(listOf(0, 1), planned.frames.last().pointerIds.toList())
    }

    @Test
    fun `a recording that starts mid gesture is reported not invented`() {
        val planned = plan(
            listOf(
                move(0, 0, x = 0.4f, y = 0.4f),
                down(0, 10_000, x = 0.5f, y = 0.5f),
                up(0, 20_000, x = 0.5f, y = 0.5f),
            ),
        )

        assertEquals(1, planned.droppedSamples)
        assertTrue(planned.warnings.any { it.contains("mid-gesture") })
        assertEquals(FrameAction.DOWN, planned.frames.first().action)
    }

    @Test
    fun `a stream with no down at all is refused`() {
        val result = planner.plan(
            sequence(listOf(move(0, 0), move(0, 10_000))),
            width = 1000,
            height = 1000,
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("finger going down"))
    }

    @Test
    fun `a duplicate down is treated as a move and counted`() {
        val planned = plan(
            listOf(
                down(0, 0, x = 0.1f, y = 0.1f),
                down(0, 10_000, x = 0.4f, y = 0.4f),
                up(0, 20_000, x = 0.4f, y = 0.4f),
            ),
        )

        assertEquals(1, planned.droppedSamples)
        assertEquals(FrameAction.MOVE, planned.frames[1].action)
        assertEquals(1, planned.frames[1].pointerCount)
    }

    @Test
    fun `a cut sequence releases the finger it left held`() {
        val planned = plan(
            listOf(
                down(0, 0),
                down(1, 0),
                move(0, 5_000),
                move(1, 5_000),
            ),
            stopAtEvent = 3,
        )

        assertTrue(planned.warnings.any { it.contains("released at the cut") })
        assertEquals(FrameAction.POINTER_UP, planned.frames[planned.frames.size - 2].action)
        assertEquals(FrameAction.UP, planned.frames.last().action)
        assertTrue(planned.frames.last().timeMs > 5L)
    }

    @Test
    fun `speed scales timestamps relative to the first sample`() {
        val planned = planner.plan(
            sequence(
                listOf(
                    down(0, 1_000_000),
                    up(0, 1_200_000),
                ),
            ),
            width = 1000,
            height = 1000,
            speed = 2f,
        ).getOrThrow()

        assertEquals(0L, planned.frames[0].timeMs)
        assertEquals(100L, planned.frames[1].timeMs)
        assertEquals(100L, planned.durationMs)
    }

    @Test
    fun `an unknown display size is refused with a reason`() {
        val result = planner.plan(sequence(listOf(down(0, 0), up(0, 10_000))), width = 0, height = 0)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("display size"))
    }

    @Test
    fun `an empty sequence is refused with a reason`() {
        val result = planner.plan(sequence(emptyList()), width = 1000, height = 1000)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("no recorded points"))
    }

    // --------------------------------------------------------------------------------------------- helpers

    private fun plan(
        points: List<RecordedPoint>,
        stopAtEvent: Int? = null,
    ): PlannedSequence = planner.plan(
        sequence(points),
        width = 1000,
        height = 1000,
        stopAtEvent = stopAtEvent,
    ).getOrThrow()

    private fun sequence(points: List<RecordedPoint>) = ActionSequence(
        name = "test",
        points = points,
        screenWidth = 1000,
        screenHeight = 1000,
    )

    private fun down(finger: Int, timeUs: Long, x: Float = 0.5f, y: Float = 0.5f) =
        point(finger, TouchPhase.DOWN, timeUs, x, y)

    private fun move(finger: Int, timeUs: Long, x: Float = 0.5f, y: Float = 0.5f) =
        point(finger, TouchPhase.MOVE, timeUs, x, y)

    private fun up(finger: Int, timeUs: Long, x: Float = 0.5f, y: Float = 0.5f) =
        point(finger, TouchPhase.UP, timeUs, x, y)

    private fun cancel(finger: Int, timeUs: Long, x: Float = 0.5f, y: Float = 0.5f) =
        point(finger, TouchPhase.CANCEL, timeUs, x, y)

    private fun point(
        finger: Int,
        phase: TouchPhase,
        timeUs: Long,
        x: Float,
        y: Float,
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
}
