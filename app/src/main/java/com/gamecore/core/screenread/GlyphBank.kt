package com.gamecore.core.screenread

/**
 * The glyphs one game taught the app, and the nearest-template match over them.
 *
 * Templates come from calibration frames only and are kept per game in app storage; nothing about a game's
 * typeface ships in the APK. Classification is a cosine match against every template of every digit, taking
 * the best template per class. [GlyphPrediction.margin] is the gap to the runner-up class: a large margin
 * means the glyph looked like one digit and not much like another, which is the signal the reading vote uses.
 */
class GlyphBank internal constructor(internal val templates: Map<Char, List<FloatArray>>) {

    val isEmpty: Boolean get() = templates.values.all { it.isEmpty() }

    internal fun classify(vector: FloatArray): GlyphPrediction {
        var bestScore = Float.NEGATIVE_INFINITY
        var secondScore = Float.NEGATIVE_INFINITY
        var bestDigit = '?'
        for (digit in CLASSES) {
            var classScore = -1f
            for (template in templates[digit].orEmpty()) {
                val score = dot(vector, template)
                if (score > classScore) classScore = score
            }
            if (classScore >= bestScore) {
                secondScore = bestScore
                bestScore = classScore
                bestDigit = digit
            } else if (classScore >= secondScore) {
                secondScore = classScore
            }
        }
        return GlyphPrediction(bestDigit, bestScore, bestScore - secondScore)
    }

    private fun dot(a: FloatArray, b: FloatArray): Float {
        var sum = 0f
        for (index in a.indices) sum += a[index] * b[index]
        return sum
    }

    companion object {
        const val CLASSES = "0123456789"
    }
}

/** Which digit a glyph looked most like, how similar, and how far ahead of the next class. */
data class GlyphPrediction(val digit: Char, val score: Float, val margin: Float)
