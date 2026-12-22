package com.gamecore.core.screenread

/**
 * What the live sampler currently reads off the game's HUD.
 *
 * Both figures are null unless they were read and agreed on. [reason] says why they are absent, and is the
 * only thing the HUD shows in that case: a stale number kept on screen would look exactly like a live one.
 *
 * These values are the game's own claims about itself. They are never merged with the platform frame rate or
 * the network probe's latency — every surface that draws them labels them as screen-read.
 */
data class ScreenReadValues(
    val fps: Int? = null,
    val ping: Int? = null,
    val reason: String? = null,
) {
    val hasReading: Boolean get() = fps != null || ping != null
}

/**
 * Progress of the calibration capture, published by the controller for the in-game overlay.
 *
 * The overlay never owns a projection or a reader; it draws this state. [Idle] means no pass is running,
 * which is also what a cancelled pass leaves behind.
 */
sealed interface ScreenReadCalibrationState {
    data object Idle : ScreenReadCalibrationState

    /** [collected] of [needed] frames so far. */
    data class Collecting(val collected: Int, val needed: Int) : ScreenReadCalibrationState

    /** The self-check passed and this bank is what the user may save. */
    data class Learned(val result: CalibrationResult.Learned, val framesSeen: Int) :
        ScreenReadCalibrationState

    /** The self-check refused; the reason is shown and the user may retry. */
    data class Refused(val result: CalibrationResult.Refused, val framesSeen: Int) :
        ScreenReadCalibrationState

    /** The device could not capture at all, so a retry may not help; [reason] says why. */
    data class Failed(val reason: String) : ScreenReadCalibrationState
}
