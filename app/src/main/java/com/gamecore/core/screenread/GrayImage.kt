package com.gamecore.core.screenread

/**
 * One luma crop of a captured frame.
 *
 * The screen-read counter never holds a full frame: the capture sampler crops to the two calibration
 * rectangles before this type exists, so what is stored here (and briefly, at that) is the counter strip and
 * nothing else. Pixels are 8-bit luma, row-major, `0..255`.
 */
class GrayImage(
    val width: Int,
    val height: Int,
    val pixels: IntArray,
) {
    init {
        require(width > 0 && height > 0) { "a crop needs a positive size" }
        require(pixels.size == width * height) {
            "expected ${width * height} pixels for ${width}x$height, got ${pixels.size}"
        }
    }

    operator fun get(x: Int, y: Int): Int = pixels[y * width + x]
}

/** An inclusive-pixel rectangle in capture coordinates. */
data class CounterRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    init {
        require(right >= left && bottom >= top) { "a rectangle cannot have a negative side" }
        require(left >= 0 && top >= 0) { "a crop rectangle starts inside the frame" }
    }

    val width: Int get() = right - left + 1
    val height: Int get() = bottom - top + 1
}

/** The two numbers a game's HUD draws. */
enum class CounterKind { FPS, PING }

/**
 * What the user confirms once per game: where each number is drawn, and what it currently reads.
 *
 * Two rectangles rather than one strip box. The labels around the digits ("FPS", "PING:", "ms") vary in
 * wording, order and font between games, and reading them would be a second OCR problem on top of the one
 * this feature exists to solve. A rectangle around each number removes labels from the problem entirely:
 * whatever is inside is a digit of a known count.
 *
 * [fps] and [ping] may be equal. The rectangles make the values unambiguous, so the prototype's "skip the
 * game when the two numbers match" limitation does not apply here.
 */
data class CounterSetup(
    val fps: Int,
    val ping: Int,
    val fpsRect: CounterRect,
    val pingRect: CounterRect,
) {
    init {
        require(fps >= 0 && fps <= MAX_VALUE) { "fps out of range" }
        require(ping >= 0 && ping <= MAX_VALUE) { "ping out of range" }
    }

    fun expected(kind: CounterKind): String = when (kind) {
        CounterKind.FPS -> fps.toString()
        CounterKind.PING -> ping.toString()
    }

    fun rect(kind: CounterKind): CounterRect = when (kind) {
        CounterKind.FPS -> fpsRect
        CounterKind.PING -> pingRect
    }

    private companion object {
        /** No game HUD draws a four-digit FPS or ping; refusing one keeps a mistyped value from calibrating. */
        const val MAX_VALUE = 9999
    }
}
