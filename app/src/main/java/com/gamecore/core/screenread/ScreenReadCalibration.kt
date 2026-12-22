package com.gamecore.core.screenread

/**
 * One game's screen-read calibration: where its two numbers are drawn, what they read when the user
 * confirmed them, and the glyphs learned from that moment.
 *
 * Keyed by package name and display geometry because the rectangles are pixel coordinates. A game
 * rotated, a display size changed, or a density override applied is a different screen with the same
 * package, and reusing the old rectangles there would aim the reader at whatever now occupies those
 * pixels. The honest answer is "not calibrated for this screen", which the UI offers to fix.
 *
 * No frames and no screenshots are part of this type. [bank] holds normalised 24×24 glyph shapes only.
 */
data class ScreenReadCalibration(
    val packageName: String,
    val displayWidth: Int,
    val displayHeight: Int,
    val densityDpi: Int,
    val setup: CounterSetup,
    val bank: GlyphBank,
    val updatedAtMillis: Long,
) {
    fun matches(width: Int, height: Int, density: Int): Boolean =
        displayWidth == width && displayHeight == height && densityDpi == density
}
