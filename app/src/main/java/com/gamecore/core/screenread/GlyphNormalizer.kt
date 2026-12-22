package com.gamecore.core.screenread

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Turns one digit component into a 24x24 vector that can be compared with another capture of the same glyph.
 *
 * The steps remove everything that is not the glyph's shape: background estimated from the crop itself, a
 * contrast stretch, the ink bounding box, a uniform scale, and the centroid pinned to the canvas centre.
 * Blur, brightness and JPEG ringing then change the vector only slightly, which is what lets a template
 * learned from one frame recognise the next.
 *
 * Vector is zero-mean and unit-length, so a dot product is a cosine similarity in `[-1, 1]`.
 */
internal object GlyphNormalizer {

    fun normalize(image: GrayImage, box: CounterRect): FloatArray? {
        val left = max(0, box.left - PAD)
        val top = max(0, box.top - PAD)
        val right = min(image.width - 1, box.right + PAD)
        val bottom = min(image.height - 1, box.bottom + PAD)
        val cropWidth = right - left + 1
        val cropHeight = bottom - top + 1
        val crop = DoubleArray(cropWidth * cropHeight) {
            image.pixels[(top + it / cropWidth) * image.width + left + it % cropWidth].toDouble()
        }

        // Percentile, not minimum: one dark noise pixel must not become the background and stretch everything.
        val background = percentile(crop, BACKGROUND_PERCENTILE)
        var peak = 0.0
        for (index in crop.indices) {
            val value = max(0.0, crop[index] - background)
            crop[index] = value
            if (value > peak) peak = value
        }
        if (peak < MIN_CONTRAST) return null
        for (index in crop.indices) crop[index] /= peak

        var inkLeft = Int.MAX_VALUE
        var inkTop = Int.MAX_VALUE
        var inkRight = -1
        var inkBottom = -1
        var inkPixels = 0
        for (y in 0 until cropHeight) {
            for (x in 0 until cropWidth) {
                if (crop[y * cropWidth + x] > INK_THRESHOLD) {
                    inkPixels++
                    inkLeft = min(inkLeft, x)
                    inkTop = min(inkTop, y)
                    inkRight = max(inkRight, x)
                    inkBottom = max(inkBottom, y)
                }
            }
        }
        if (inkPixels < 2) return null

        val glyphWidth = inkRight - inkLeft + 1
        val glyphHeight = inkBottom - inkTop + 1
        var mass = 0.0
        var centroidX = 0.0
        var centroidY = 0.0
        for (y in 0 until glyphHeight) {
            for (x in 0 until glyphWidth) {
                val value = crop[(inkTop + y) * cropWidth + inkLeft + x]
                mass += value
                centroidX += value * x
                centroidY += value * y
            }
        }
        if (mass < MIN_MASS) return null
        centroidX /= mass
        centroidY /= mass

        val scale = INNER.toDouble() / max(glyphHeight, glyphWidth)
        val targetHeight = max(1, (glyphHeight * scale).roundToInt())
        val targetWidth = max(1, (glyphWidth * scale).roundToInt())
        val resized = resize(
            source = crop,
            sourceWidth = cropWidth,
            sourceLeft = inkLeft,
            sourceTop = inkTop,
            width = glyphWidth,
            height = glyphHeight,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
        )

        val canvas = FloatArray(GRID * GRID)
        val pasteX = (GRID / 2.0 - centroidX * scale).roundToInt().coerceIn(0, GRID - targetWidth)
        val pasteY = (GRID / 2.0 - centroidY * scale).roundToInt().coerceIn(0, GRID - targetHeight)
        for (y in 0 until targetHeight) {
            for (x in 0 until targetWidth) {
                val quantised = (resized[y * targetWidth + x] * 255.0).roundToInt().coerceIn(0, 255)
                canvas[(pasteY + y) * GRID + pasteX + x] = quantised / 255f
            }
        }

        var mean = 0.0
        for (value in canvas) mean += value
        mean /= canvas.size

        var energy = 0.0
        for (index in canvas.indices) {
            val value = (canvas[index] - mean).toFloat()
            canvas[index] = value
            energy += value * value
        }
        val norm = sqrt(energy)
        if (norm < MIN_NORM) return null
        for (index in canvas.indices) canvas[index] = (canvas[index] / norm).toFloat()
        return canvas
    }

    /** Bilinear resize of a rectangular region of [source], pixel-centre mapping, edges clamped. */
    private fun resize(
        source: DoubleArray,
        sourceWidth: Int,
        sourceLeft: Int,
        sourceTop: Int,
        width: Int,
        height: Int,
        targetWidth: Int,
        targetHeight: Int,
    ): DoubleArray {
        val out = DoubleArray(targetWidth * targetHeight)
        for (y in 0 until targetHeight) {
            val sampleY = (y + 0.5) * height / targetHeight - 0.5
            val baseY = floor(sampleY).toInt()
            val fractionY = sampleY - baseY
            val y0 = baseY.coerceIn(0, height - 1)
            val y1 = (baseY + 1).coerceIn(0, height - 1)
            for (x in 0 until targetWidth) {
                val sampleX = (x + 0.5) * width / targetWidth - 0.5
                val baseX = floor(sampleX).toInt()
                val fractionX = sampleX - baseX
                val x0 = baseX.coerceIn(0, width - 1)
                val x1 = (baseX + 1).coerceIn(0, width - 1)
                val topLeft = source[(sourceTop + y0) * sourceWidth + sourceLeft + x0]
                val topRight = source[(sourceTop + y0) * sourceWidth + sourceLeft + x1]
                val bottomLeft = source[(sourceTop + y1) * sourceWidth + sourceLeft + x0]
                val bottomRight = source[(sourceTop + y1) * sourceWidth + sourceLeft + x1]
                val topValue = topLeft * (1 - fractionX) + topRight * fractionX
                val bottomValue = bottomLeft * (1 - fractionX) + bottomRight * fractionX
                out[y * targetWidth + x] = topValue * (1 - fractionY) + bottomValue * fractionY
            }
        }
        return out
    }

    /** numpy's linear percentile, so the prototype's background estimate carries over exactly. */
    private fun percentile(values: DoubleArray, percent: Double): Double {
        val sorted = values.copyOf()
        sorted.sort()
        val position = (sorted.size - 1) * percent / 100.0
        val low = floor(position).toInt()
        val high = min(low + 1, sorted.size - 1)
        val fraction = position - low
        return sorted[low] * (1 - fraction) + sorted[high] * fraction
    }

    const val GRID = 24
    private const val INNER = 20
    private const val PAD = 1
    private const val BACKGROUND_PERCENTILE = 20.0
    private const val MIN_CONTRAST = 1e-3
    private const val INK_THRESHOLD = 0.18
    private const val MIN_MASS = 1e-6
    private const val MIN_NORM = 1e-6
}
