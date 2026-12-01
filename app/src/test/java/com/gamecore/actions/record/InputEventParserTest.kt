package com.gamecore.actions.record

import com.gamecore.actions.record.InputEventParser.Companion.ABS_MT_POSITION_X
import com.gamecore.actions.record.InputEventParser.Companion.ABS_MT_POSITION_Y
import com.gamecore.actions.record.InputEventParser.Companion.ABS_MT_PRESSURE
import com.gamecore.actions.record.InputEventParser.Companion.ABS_MT_SLOT
import com.gamecore.actions.record.InputEventParser.Companion.ABS_MT_TRACKING_ID
import com.gamecore.actions.record.InputEventParser.Companion.BTN_TOUCH
import com.gamecore.actions.record.InputEventParser.Companion.EV_ABS
import com.gamecore.actions.record.InputEventParser.Companion.EV_KEY
import com.gamecore.actions.record.InputEventParser.Companion.EV_SYN
import com.gamecore.actions.record.InputEventParser.Companion.SYN_DROPPED
import com.gamecore.actions.record.InputEventParser.Companion.SYN_REPORT
import com.gamecore.actions.model.TouchPhase
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The kernel event reader, driven with synthetic `input_event` records.
 *
 * The parser exists because a text tool such as `getevent -l` buffers its stdout and loses the timing a
 * replay needs. That makes the binary layout and the two multi-touch protocols the contract; both are
 * asserted here without a device, including the identity rules a type A panel cannot provide and the
 * `SYN_DROPPED` handling that must discard rather than stitch a gap.
 */
class InputEventParserTest {

    @Test
    fun `type B reports down, move and up for one slot`() {
        val parser = InputEventParser(recordSize = 24, hasSlots = true, pressureMax = 255)
        val frames = mutableListOf<RawTouchFrame>()

        parser.feed(
            bytes(
                event(1, 0, EV_ABS, ABS_MT_SLOT, 0),
                event(1, 0, EV_ABS, ABS_MT_TRACKING_ID, 42),
                event(1, 0, EV_ABS, ABS_MT_POSITION_X, 500),
                event(1, 0, EV_ABS, ABS_MT_POSITION_Y, 700),
                event(1, 0, EV_ABS, ABS_MT_PRESSURE, 128),
                event(1, 0, EV_SYN, SYN_REPORT, 0),
                event(2, 500, EV_ABS, ABS_MT_POSITION_X, 600),
                event(2, 500, EV_SYN, SYN_REPORT, 0),
                event(3, 0, EV_ABS, ABS_MT_TRACKING_ID, -1),
                event(3, 0, EV_SYN, SYN_REPORT, 0),
            ),
            onFrame = { frames += it },
        )

        assertEquals(3, frames.size)
        val down = frames[0].samples.single()
        assertEquals(42, down.trackingId)
        assertEquals(TouchPhase.DOWN, down.phase)
        assertEquals(500, down.rawX)
        assertEquals(700, down.rawY)
        assertEquals(128f / 255f, down.pressure!!, 0.0001f)
        assertEquals(1_000_000L, down.timeUs)

        val move = frames[1].samples.single()
        assertEquals(TouchPhase.MOVE, move.phase)
        assertEquals(600, move.rawX)
        assertEquals(2_000_500L, move.timeUs)

        val up = frames[2].samples.single()
        assertEquals(TouchPhase.UP, up.phase)
        assertEquals(600, up.rawX)
        assertEquals(700, up.rawY)
        assertEquals(3_000_000L, up.timeUs)
        assertEquals(10L, parser.recordsParsed)
    }

    @Test
    fun `two slots go down in the same report`() {
        val parser = InputEventParser(recordSize = 24, hasSlots = true)
        val frames = mutableListOf<RawTouchFrame>()

        parser.feed(
            bytes(
                event(1, 0, EV_ABS, ABS_MT_SLOT, 0),
                event(1, 0, EV_ABS, ABS_MT_TRACKING_ID, 10),
                event(1, 0, EV_ABS, ABS_MT_POSITION_X, 100),
                event(1, 0, EV_ABS, ABS_MT_POSITION_Y, 200),
                event(1, 0, EV_ABS, ABS_MT_SLOT, 1),
                event(1, 0, EV_ABS, ABS_MT_TRACKING_ID, 11),
                event(1, 0, EV_ABS, ABS_MT_POSITION_X, 300),
                event(1, 0, EV_ABS, ABS_MT_POSITION_Y, 400),
                event(1, 0, EV_SYN, SYN_REPORT, 0),
            ),
            onFrame = { frames += it },
        )

        val samples = frames.single().samples
        assertEquals(2, samples.size)
        assertEquals(listOf(10, 11), samples.map { it.trackingId })
        assertEquals(listOf(TouchPhase.DOWN, TouchPhase.DOWN), samples.map { it.phase })
    }

    @Test
    fun `a record split across two reads is still parsed`() {
        val parser = InputEventParser(recordSize = 24, hasSlots = true)
        val frames = mutableListOf<RawTouchFrame>()
        val payload = bytes(
            event(1, 0, EV_ABS, ABS_MT_SLOT, 0),
            event(1, 0, EV_ABS, ABS_MT_TRACKING_ID, 7),
            event(1, 0, EV_ABS, ABS_MT_POSITION_X, 100),
            event(1, 0, EV_ABS, ABS_MT_POSITION_Y, 200),
            event(1, 0, EV_SYN, SYN_REPORT, 0),
        )

        parser.feed(payload.copyOfRange(0, 10), onFrame = { frames += it })
        assertTrue(frames.isEmpty())
        parser.feed(payload.copyOfRange(10, payload.size), onFrame = { frames += it })

        assertEquals(1, frames.size)
        assertEquals(7, frames.single().samples.single().trackingId)
    }

    @Test
    fun `syn dropped is counted and discards the incomplete frame`() {
        val parser = InputEventParser(recordSize = 24, hasSlots = true)
        val frames = mutableListOf<RawTouchFrame>()

        parser.feed(
            bytes(
                event(1, 0, EV_ABS, ABS_MT_SLOT, 0),
                event(1, 0, EV_ABS, ABS_MT_TRACKING_ID, 1),
                event(1, 0, EV_ABS, ABS_MT_POSITION_X, 100),
                event(1, 0, EV_ABS, ABS_MT_POSITION_Y, 200),
                event(1, 0, EV_SYN, SYN_REPORT, 0),
                // The kernel lost events here. The next report must not be stitched onto the old state.
                event(2, 0, EV_SYN, SYN_DROPPED, 0),
                event(2, 0, EV_ABS, ABS_MT_POSITION_X, 600),
                event(2, 0, EV_SYN, SYN_REPORT, 0),
                event(3, 0, EV_ABS, ABS_MT_POSITION_Y, 800),
                event(3, 0, EV_SYN, SYN_REPORT, 0),
            ),
            onFrame = { frames += it },
        )

        assertEquals(1, parser.droppedFrames)
        assertEquals(2, frames.size)
        val afterGap = frames[1].samples.single()
        assertEquals(TouchPhase.MOVE, afterGap.phase)
        assertEquals(600, afterGap.rawX)
        assertEquals(800, afterGap.rawY)
    }

    @Test
    fun `type A assigns identity by position and reports a lift`() {
        val parser = InputEventParser(recordSize = 24, hasSlots = false, pressureMax = 255)
        val frames = mutableListOf<RawTouchFrame>()

        parser.feed(
            bytes(
                event(1, 0, EV_ABS, ABS_MT_POSITION_X, 100),
                event(1, 0, EV_ABS, ABS_MT_POSITION_Y, 200),
                event(1, 0, EV_SYN, SYN_REPORT, 0),
                event(2, 0, EV_ABS, ABS_MT_POSITION_X, 110),
                event(2, 0, EV_ABS, ABS_MT_POSITION_Y, 200),
                event(2, 0, EV_SYN, SYN_REPORT, 0),
                event(3, 0, EV_KEY, BTN_TOUCH, 0),
            ),
            onFrame = { frames += it },
        )

        assertEquals(3, frames.size)
        assertEquals(TouchPhase.DOWN, frames[0].samples.single().phase)
        assertEquals(TouchPhase.MOVE, frames[1].samples.single().phase)
        assertEquals(TouchPhase.UP, frames[2].samples.single().phase)
        assertNull(frames[2].samples.single().pressure)
    }

    @Test
    fun `type A keeps the first finger when a second one lifts`() {
        val parser = InputEventParser(recordSize = 24, hasSlots = false)
        val frames = mutableListOf<RawTouchFrame>()

        parser.feed(
            bytes(
                event(1, 0, EV_ABS, ABS_MT_POSITION_X, 100),
                event(1, 0, EV_ABS, ABS_MT_POSITION_Y, 200),
                event(1, 0, EV_ABS, ABS_MT_POSITION_X, 300),
                event(1, 0, EV_ABS, ABS_MT_POSITION_Y, 400),
                event(1, 0, EV_SYN, SYN_REPORT, 0),
                event(2, 0, EV_ABS, ABS_MT_POSITION_X, 110),
                event(2, 0, EV_ABS, ABS_MT_POSITION_Y, 200),
                event(2, 0, EV_SYN, SYN_REPORT, 0),
            ),
            onFrame = { frames += it },
        )

        assertEquals(2, frames[0].samples.size)
        assertEquals(listOf(TouchPhase.DOWN, TouchPhase.DOWN), frames[0].samples.map { it.phase })
        assertEquals(listOf(0, 1), frames[0].samples.map { it.trackingId })

        val second = frames[1].samples
        assertEquals(2, second.size)
        assertEquals(TouchPhase.MOVE, second[0].phase)
        assertEquals(0, second[0].trackingId)
        assertEquals(110, second[0].rawX)
        assertEquals(TouchPhase.UP, second[1].phase)
        assertEquals(1, second[1].trackingId)
        assertEquals(300, second[1].rawX)
        assertEquals(400, second[1].rawY)
    }

    @Test
    fun `reset clears counters and state`() {
        val parser = InputEventParser(recordSize = 24, hasSlots = true)
        parser.feed(
            bytes(
                event(1, 0, EV_SYN, SYN_DROPPED, 0),
                event(1, 0, EV_ABS, ABS_MT_SLOT, 0),
                event(1, 0, EV_ABS, ABS_MT_TRACKING_ID, 1),
                event(1, 0, EV_SYN, SYN_REPORT, 0),
            ),
            onFrame = {},
        )

        assertTrue(parser.recordsParsed > 0)
        assertEquals(1, parser.droppedFrames)

        parser.reset()

        assertEquals(0L, parser.recordsParsed)
        assertEquals(0, parser.droppedFrames)
    }

    // --------------------------------------------------------------------------------------------- helpers

    private fun bytes(vararg arrays: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        arrays.forEach { out.write(it) }
        return out.toByteArray()
    }

    private fun event(sec: Long, usec: Long, type: Int, code: Int, value: Int): ByteArray =
        ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).apply {
            putLong(sec)
            putLong(usec)
            putShort(type.toShort())
            putShort(code.toShort())
            putInt(value)
        }.array()

    private fun InputEventParser.feed(payload: ByteArray, onFrame: (RawTouchFrame) -> Unit) {
        feed(payload, 0, payload.size, onFrame)
    }
}
