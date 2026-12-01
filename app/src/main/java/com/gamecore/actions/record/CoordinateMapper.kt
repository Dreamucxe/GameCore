package com.gamecore.actions.record

import com.gamecore.actions.model.InputDeviceInfo
import com.gamecore.actions.model.TouchCalibration

/**
 * Turns a touchscreen's raw axes into the normalised display space a recording stores.
 *
 * The kernel reports a panel's native coordinates; Android's InputReader rotates them into whatever
 * orientation the display is in before an app sees a `MotionEvent`. A recording that stored raw values
 * and replayed them as pixels would therefore be wrong by a quarter turn the moment the phone was held
 * sideways — which, for a game, is most of the time. The two steps are kept separate:
 *
 *  1. **Calibration** corrects the panel's own axes: swapping them for a panel mounted rotated, or
 *     flipping one for a panel whose origin is the other corner. The default is the common case, and the
 *     diagnostics screen is where a device that differs is fixed by looking at a dot under the finger
 *     rather than by guessing.
 *  2. **Rotation** applies the display's current `Surface.ROTATION_*` using the same quarter-turn
 *     convention as the platform: at 90° the raw Y becomes display X and raw X is mirrored; at 270° the
 *     reverse; at 180° both axes are mirrored.
 *
 * The result is 0..1 on each axis, so a 1080x2400 recording can be replayed into a 2400x1080 window
 * without carrying a device's pixels around. [toPixels] is the one place the normalised value becomes a
 * coordinate again, and it uses the display the playback is actually running on.
 */
class CoordinateMapper(
    private val device: InputDeviceInfo,
    private val calibration: TouchCalibration,
    private val rotation: Int,
) {

    fun toNormalized(rawX: Int, rawY: Int): Pair<Float, Float> {
        val spanX = (device.maxX - device.minX).coerceAtLeast(1)
        val spanY = (device.maxY - device.minY).coerceAtLeast(1)
        var x = (rawX - device.minX).toFloat() / spanX
        var y = (rawY - device.minY).toFloat() / spanY
        x = x.coerceIn(0f, 1f)
        y = y.coerceIn(0f, 1f)

        if (calibration.swapAxes) {
            val swap = x
            x = y
            y = swap
        }
        if (calibration.flipX) x = 1f - x
        if (calibration.flipY) y = 1f - y

        if (calibration.applyRotation) {
            val rotated = when (rotation) {
                1 -> y to (1f - x) // Surface.ROTATION_90
                2 -> (1f - x) to (1f - y) // Surface.ROTATION_180
                3 -> (1f - y) to x // Surface.ROTATION_270
                else -> x to y
            }
            x = rotated.first
            y = rotated.second
        }
        return x.coerceIn(0f, 1f) to y.coerceIn(0f, 1f)
    }

    companion object {
        /**
         * The inverse of [toNormalized]'s normalisation, for drawing a raw point on the diagnostics
         * canvas without pretending it is already a display coordinate.
         */
        fun rawFraction(device: InputDeviceInfo, rawX: Int, rawY: Int): Pair<Float, Float> {
            val x = (rawX - device.minX).toFloat() /
                (device.maxX - device.minX).coerceAtLeast(1)
            val y = (rawY - device.minY).toFloat() /
                (device.maxY - device.minY).coerceAtLeast(1)
            return x.coerceIn(0f, 1f) to y.coerceIn(0f, 1f)
        }

        /** Normalised display coordinates to pixels on the display playback is running on. */
        fun toPixels(x: Float, y: Float, width: Int, height: Int): Pair<Float, Float> =
            (x.coerceIn(0f, 1f) * width).coerceIn(0f, width - 1f) to
                (y.coerceIn(0f, 1f) * height).coerceIn(0f, height - 1f)
    }
}
