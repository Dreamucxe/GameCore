package com.gamecore.core.screenread

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer

/**
 * The crop arithmetic the capture sampler depends on.
 *
 * A mistake here is not a cosmetic bug: it moves a rectangle onto a different part of the HUD and the
 * reader then reports a confident number from the wrong pixels. The tests use a padded buffer, so the
 * row-stride path — the one that skews a bitmap when it is ignored — is exercised rather than assumed.
 */
class ScreenReadGeometryTest {

    @Test
    fun `crop is the union of both rectangles plus margin`() {
        val setup = setup(fps = rect(100, 40, 130, 60), ping = rect(300, 40, 340, 60))
        val crop = ScreenReadGeometry.cropFor(setup, frameWidth = 800, frameHeight = 400)
        assertEquals(CounterRect(96, 36, 344, 64), crop)
    }

    @Test
    fun `crop is clamped at the frame edge`() {
        val setup = setup(fps = rect(1, 1, 10, 10), ping = rect(20, 20, 30, 30))
        val crop = ScreenReadGeometry.cropFor(setup, frameWidth = 32, frameHeight = 32)
        assertEquals(CounterRect(0, 0, 31, 31), crop)
    }

    @Test
    fun `a rectangle outside the frame is refused rather than clamped`() {
        val setup = setup(fps = rect(100, 40, 130, 60), ping = rect(700, 40, 820, 60))
        assertNull(ScreenReadGeometry.cropFor(setup, frameWidth = 800, frameHeight = 400))
    }

    @Test
    fun `rectangles translate into the crop`() {
        val setup = setup(fps = rect(100, 40, 130, 60), ping = rect(300, 40, 340, 60))
        val crop = ScreenReadGeometry.cropFor(setup, 800, 400)!!
        val translated = ScreenReadGeometry.translate(setup, crop)!!
        assertEquals(CounterRect(4, 4, 34, 24), translated.fpsRect)
        assertEquals(CounterRect(204, 4, 244, 24), translated.pingRect)
    }

    @Test
    fun `luma uses the PIL weights and honours row stride`() {
        // 3x2 frame padded to a 16-byte row stride. The crop is the middle column, both rows.
        val rowStride = 16
        val buffer = ByteBuffer.allocate(rowStride * 2)
        fun put(x: Int, y: Int, r: Int, g: Int, b: Int) {
            val index = y * rowStride + x * 4
            buffer.put(index, r.toByte())
            buffer.put(index + 1, g.toByte())
            buffer.put(index + 2, b.toByte())
            buffer.put(index + 3, 255.toByte())
        }
        put(0, 0, 255, 0, 0)
        put(1, 0, 0, 255, 0)
        put(2, 0, 0, 0, 255)
        put(0, 1, 255, 255, 255)
        put(1, 1, 0, 0, 0)
        put(2, 1, 128, 64, 32)

        val crop = ScreenReadGeometry.lumaCrop(
            buffer = buffer,
            rowStride = rowStride,
            pixelStride = 4,
            crop = CounterRect(1, 0, 1, 1),
        )
        assertNotNull(crop)
        assertEquals(1, crop!!.width)
        assertEquals(2, crop.height)
        assertEquals(150, crop[0, 0]) // (587*255 + 500) / 1000
        assertEquals(0, crop[0, 1])
    }

    @Test
    fun `a buffer shorter than the crop is refused`() {
        val buffer = ByteBuffer.allocate(31)
        assertNull(
            ScreenReadGeometry.lumaCrop(
                buffer = buffer,
                rowStride = 16,
                pixelStride = 4,
                crop = CounterRect(0, 0, 3, 1),
            ),
        )
    }

    @Test
    fun `a non-RGBA pixel stride is refused`() {
        val buffer = ByteBuffer.allocate(64)
        assertNull(
            ScreenReadGeometry.lumaCrop(
                buffer = buffer,
                rowStride = 16,
                pixelStride = 3,
                crop = CounterRect(0, 0, 1, 1),
            ),
        )
    }

    private fun setup(fps: CounterRect, ping: CounterRect) = CounterSetup(
        fps = 60,
        ping = 89,
        fpsRect = fps,
        pingRect = ping,
    )

    private fun rect(left: Int, top: Int, right: Int, bottom: Int) =
        CounterRect(left, top, right, bottom)
}
