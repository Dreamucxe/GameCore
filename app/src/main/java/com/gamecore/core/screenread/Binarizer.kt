package com.gamecore.core.screenread

import kotlin.math.abs

/**
 * Turns a counter crop into ink masks, several ways.
 *
 * No single threshold works for game HUDs. Bright text on a dark panel survives a local high-pass, but the
 * same text over a bright daylight scene is better found with a global high threshold, and a blurred glyph
 * can shatter under Otsu while a slightly softer cut keeps it whole. Rather than decide up front, this
 * produces every plausible mask and lets calibration and reading pick the one that behaves like text.
 *
 * The arithmetic is deliberately plain: integer box blur, integer thresholds, no platform imaging calls. The
 * same numbers come out of the Python prototype, which is what makes its measured accuracy transferable.
 */
internal object Binarizer {

    /** One mask and the short name of the cut that produced it. */
    class Candidate(val label: String, val ink: BooleanArray)

    fun candidates(image: GrayImage): List<Candidate> {
        val count = image.width * image.height
        val blurred = boxBlur(image)
        val highPass = IntArray(count) { (image.pixels[it] - blurred[it] + OFFSET).coerceIn(0, 255) }

        // A fixed offset cannot follow a dark panel and a bright sky at once. The spread of the high-pass
        // around its median can: flat backgrounds collapse to a narrow band, textured ones widen it.
        val blurMedian = median(highPass)
        val deviation = DoubleArray(count) { abs(highPass[it] - blurMedian) }
        val mad = median(deviation)
        val spread = (MAD_SCALE * mad).coerceIn(MIN_SPREAD, MAX_SPREAD)

        val out = ArrayList<Candidate>(1 + HIGH_PASS.size + RAW_PERCENTILES.size + 1)
        for ((factor, label) in HIGH_PASS) {
            val threshold = blurMedian + spread * factor
            out += Candidate(label, BooleanArray(count) { highPass[it] > threshold })
        }

        val hist = histogram(image.pixels)
        for (percent in RAW_PERCENTILES) {
            val threshold = percentileValue(hist, percent)
            out += Candidate("raw$percent", BooleanArray(count) { image.pixels[it] > threshold })
        }
        val low = percentileValue(hist, 5)
        val high = percentileValue(hist, 99)
        val middle = (low + high) / 2
        out += Candidate("rawmid", BooleanArray(count) { image.pixels[it] > middle })
        return out
    }

    /**
     * Two-pass integer box blur, radius 2, edges clamped, round-half-up per pass.
     *
     * Integer arithmetic on purpose: a floating-point mean can differ by one unit of least precision between
     * this and the prototype, and one unit in a blurred pixel becomes a different threshold and a different
     * connected component on a 7-pixel glyph.
     */
    private fun boxBlur(image: GrayImage): IntArray {
        val w = image.width
        val h = image.height
        val horizontal = IntArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var sum = 0
                for (dx in -HALF..HALF) sum += image.pixels[row + (x + dx).coerceIn(0, w - 1)]
                horizontal[row + x] = (sum + HALF) / WINDOW
            }
        }
        val out = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sum = 0
                for (dy in -HALF..HALF) sum += horizontal[(y + dy).coerceIn(0, h - 1) * w + x]
                out[y * w + x] = (sum + HALF) / WINDOW
            }
        }
        return out
    }

    private fun median(values: IntArray): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.copyOf()
        sorted.sort()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        } else {
            sorted[mid].toDouble()
        }
    }

    private fun median(values: DoubleArray): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.copyOf()
        sorted.sort()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        } else {
            sorted[mid]
        }
    }

    private fun histogram(pixels: IntArray): IntArray {
        val histogram = IntArray(256)
        for (pixel in pixels) histogram[pixel.coerceIn(0, 255)]++
        return histogram
    }

    /** The value below which [percent] of the crop falls; the prototype's `_pct_value`. */
    private fun percentileValue(histogram: IntArray, percent: Int): Int {
        val total = histogram.sum()
        val target = total * percent / 100.0
        var seen = 0
        for (value in 0..255) {
            seen += histogram[value]
            if (seen >= target) return value
        }
        return 255
    }

    private const val WINDOW = 5
    private const val HALF = WINDOW / 2
    private const val OFFSET = 128
    private const val MAD_SCALE = 3.0
    private const val MIN_SPREAD = 6.0
    private const val MAX_SPREAD = 30.0
    private val HIGH_PASS = listOf(0.75 to "hp-low", 1.0 to "hp", 1.5 to "hp-high")
    private val RAW_PERCENTILES = intArrayOf(85, 90, 94)
}
