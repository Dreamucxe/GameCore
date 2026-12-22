package com.gamecore.service

/**
 * Why a capture is being started.
 *
 * A closed set because both the consent Activity and [ScreenRecordingService] are reached by `Intent`,
 * and an Intent extra is untrusted input even for a component that is not exported — §24A.3 and §24A.8.
 * [from] returns null for anything unrecognised, which the receivers treat as "do nothing and stop"
 * rather than guessing at an intent, and the `when` that dispatches a valid purpose has no `else`.
 *
 * Screenshots are in here alongside recording because of an Android 14 rule that surprises everyone:
 * `createVirtualDisplay` is only permitted while a foreground service of type `mediaProjection` is
 * running, so a single frame of the screen has to be taken by the same service that records video.
 */
enum class CapturePurpose {
    SCREENSHOT,
    START_RECORDING,
    STOP_RECORDING,

    /**
     * Start and stop the pinned magnifier's frame feed (§13).
     *
     * Here for the same reason screenshots are: the feed is a `createVirtualDisplay` call, which Android 14
     * only permits while a `mediaProjection` foreground service is running, so it has to be driven through
     * the same service. [START_FRAME_FEED] needs a live projection exactly as the others do — no projection
     * means the consent flow first. [STOP_FRAME_FEED] is the one purpose that must *not* open consent when
     * there is no projection: stopping a feed that is already down is a no-op, not a reason to prompt.
     */
    START_FRAME_FEED,
    STOP_FRAME_FEED,

    /**
     * Start, stop and save the Instant Replay rolling buffer (§3.6).
     *
     * Here for the same Android 14 reason as the feed and screenshots: the buffer records through
     * `createVirtualDisplay`, which is only permitted while a `mediaProjection` foreground service runs, so
     * it has to be driven through that same service. [START_REPLAY_BUFFER] needs a live projection like the
     * other starts — no projection routes through consent first. [STOP_REPLAY_BUFFER] and [SAVE_REPLAY_CLIP]
     * must *not* open consent when there is no projection: stopping a buffer that is already down is a no-op,
     * and a save with nothing captured has nothing to reach — neither is a reason to prompt for a projection.
     */
    START_REPLAY_BUFFER,
    STOP_REPLAY_BUFFER,
    SAVE_REPLAY_CLIP,

    /**
     * Grab a single frame into memory for Screen Extraction (feature 2).
     *
     * Here for the same Android 14 reason screenshots are: one frame is a `createVirtualDisplay` call,
     * only permitted while a `mediaProjection` foreground service runs, so it goes through that service.
     * Unlike [SCREENSHOT] the frame is not written to the gallery — it is handed to the in-app cropper
     * through [com.gamecore.core.system.ScreenCaptureController.lastExtractedFrame], and only a region the
     * user then chooses is saved or shared. One-shot: the branch that serves it grabs a frame and adds no
     * keep-alive of its own, so a projection started only for an extraction does not outlive the grab.
     * Needs a live projection like the other starts — no projection routes through consent first.
     */
    EXTRACT_FRAME,

    /**
     * Hold the projection so the in-game calibration surface can be drawn and then learn from a game's
     * own HUD.
     *
     * The surface itself is an overlay window and needs no projection; the frames it will ask for do,
     * and asking for consent while a full-screen touchable calibration layer is up would put the system
     * dialog behind that layer. So the tap asks first, this purpose keeps the service and projection
     * alive while nothing is being captured yet, and the layer opens once consent has landed. Needs a
     * live projection like the other starts — no projection routes through consent first.
     */
    PREPARE_SCREEN_READ,

    /**
     * Learn one game's glyphs from a short capture of the two rectangles the user drew.
     *
     * The setup travels in the intent because the user drew it; every field is re-validated before a
     * display is created. Keeps the projection held after the result so Save can start the live sampler
     * on the same consent, rather than prompting twice for one calibration. Needs a live projection.
     */
    CALIBRATE_SCREEN_READ,

    /**
     * Start the live sampler for one game's saved calibration.
     *
     * Routed through this service rather than calling the controller from the overlay window because
     * `createVirtualDisplay` is only permitted while a `mediaProjection` foreground service runs. A
     * projection can still be held after a screenshot or a finished recording while this service is
     * stopped; starting a sampler in that state is a refusal, not a read. The package name travels in
     * the intent and the calibration is looked up here, so no rectangles are carried as extras. Needs a
     * live projection like the other starts; with none there is nothing saved to start, and the caller
     * asks for consent first.
     */
    START_SCREEN_READ,

    /**
     * Stop the live screen-read sampler and let the held projection go.
     *
     * Consent-free when idle, like the other stop purposes: turning off a reader that is already down is
     * a no-op, not a reason to ask for the screen. This is also the route the notification's Stop button
     * takes, so a consent prompt behind it would be a dead end.
     */
    STOP_SCREEN_READ,
    ;

    companion object {
        fun from(raw: String?): CapturePurpose? = entries.firstOrNull { it.name == raw }
    }
}
