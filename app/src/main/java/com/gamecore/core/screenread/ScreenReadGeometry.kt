package com.gamecore.core.screenread

import java.nio.ByteBuffer

/**
 * Turns one captured RGBA frame into the small luma crop the counter reads.
 *
 * The sampler never hands the reader a full frame. It crops to the union of the two confirmed rectangles
 * plus a small margin, so what exists in memory at read time is a strip a few dozen pixels tall — not a
 * 1440p screenshot of a game. That is the privacy shape as much as the performance one: the rest of the
 * frame is never copied, converted or stored.
 *
 * Everything here is pure and JVM-testable. The Android side only supplies the plane's buffer, its
 * strides and the two rectangles; the arithmetic that can silently misread a HUD lives here.
 */
object ScreenReadGeometry {

    /** The margin kept around the union, so a glyph touching a rectangle's edge still has background. */
    const val MARGIN = 4

    /**
     * The rectangle to copy from the frame: the union of both counters plus [margin], clamped to the
     * frame. Null when either rectangle is outside the frame or the union collapses.
     *
     * A rectangle the user drew on a different display size is refused rather than clamped. Clamping it
     * would move a number's box onto a different part of the HUD and produce a confident wrong reading,
     * which is the one outcome this feature must not have.
     */
    fun cropFor(
        setup: CounterSetup,
        frameWidth: Int,
        frameHeight: Int,
        margin: Int = MARGIN,
    ): CounterRect? {
        if (frameWidth <= 0 || frameHeight <= 0) return null
        if (!inside(setup.fpsRect, frameWidth, frameHeight)) return null
        if (!inside(setup.pingRect, frameWidth, frameHeight)) return null
        val left = (minOf(setup.fpsRect.left, setup.pingRect.left) - margin).coerceAtLeast(0)
        val top = (minOf(setup.fpsRect.top, setup.pingRect.top) - margin).coerceAtLeast(0)
        val right = (maxOf(setup.fpsRect.right, setup.pingRect.right) + margin)
            .coerceAtMost(frameWidth - 1)
        val bottom = (maxOf(setup.fpsRect.bottom, setup.pingRect.bottom) + margin)
            .coerceAtMost(frameHeight - 1)
        if (right < left || bottom < top) return null
        return CounterRect(left, top, right, bottom)
    }

    /**
     * Copies [crop] out of an RGBA_8888 plane as luma, honouring the row and pixel strides.
     *
     * The luma weights are the integer Rec. 601 ones PIL uses — `(299r + 587g + 114b + 500) / 1000` —
     * because the validated corpus was converted with PIL's `RGB → L`. Any other rounding would move a
     * pixel across a binarisation threshold and make the Kotlin reader disagree with the prototype it
     * was measured against.
     *
     * [buffer] is read with absolute indices from its current position, and is never modified. A frame
     * with a pixel stride other than four (an opaque format, or a vendor variant) is refused rather than
     * decoded as if it were RGBA: reading the wrong channels produces a plausible grey picture and a
     * wrong number, which is worse than no reading.
     */
    fun lumaCrop(
        buffer: ByteBuffer,
        rowStride: Int,
        pixelStride: Int,
        crop: CounterRect,
    ): GrayImage? {
        if (rowStride <= 0 || pixelStride != RGBA_PIXEL_STRIDE) return null
        val width = crop.width
        val height = crop.height
        val base = buffer.position()
        val needed = (crop.top + height - 1).toLong() * rowStride +
            (crop.left + width - 1).toLong() * pixelStride + RGBA_PIXEL_STRIDE
        if (needed > buffer.limit() - base) return null
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            var index = base + (crop.top + y) * rowStride + crop.left * pixelStride
            val row = y * width
            for (x in 0 until width) {
                val r = buffer.get(index).toInt() and 0xFF
                val g = buffer.get(index + 1).toInt() and 0xFF
                val b = buffer.get(index + 2).toInt() and 0xFF
                pixels[row + x] = (299 * r + 587 * g + 114 * b + 500) / 1000
                index += pixelStride
            }
        }
        return GrayImage(width, height, pixels)
    }

    /**
     * Moves both rectangles into [crop]'s coordinates.
     *
     * The reader only ever sees the crop, so its setup has to describe the same two boxes in that
     * smaller frame. Null when a rectangle is not fully inside the crop, which can only happen if the
     * caller passed a crop that was not derived from this setup.
     */
    fun translate(setup: CounterSetup, crop: CounterRect): CounterSetup? {
        val fps = translate(setup.fpsRect, crop) ?: return null
        val ping = translate(setup.pingRect, crop) ?: return null
        return setup.copy(fpsRect = fps, pingRect = ping)
    }

    private fun translate(rect: CounterRect, crop: CounterRect): CounterRect? {
        if (rect.left < crop.left || rect.top < crop.top) return null
        if (rect.right > crop.right || rect.bottom > crop.bottom) return null
        return CounterRect(
            left = rect.left - crop.left,
            top = rect.top - crop.top,
            right = rect.right - crop.left,
            bottom = rect.bottom - crop.top,
        )
    }

    private fun inside(rect: CounterRect, width: Int, height: Int): Boolean =
        rect.right < width && rect.bottom < height

    private const val RGBA_PIXEL_STRIDE = 4
}
