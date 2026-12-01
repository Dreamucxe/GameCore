package com.gamecore.actions

import android.content.Context
import android.os.SystemClock
import android.view.KeyEvent
import android.view.Surface
import android.view.WindowManager
import com.gamecore.actions.data.ActionSequenceSummary
import com.gamecore.actions.data.ActionsRepository
import com.gamecore.actions.model.ActionProfile
import com.gamecore.actions.model.ActionSequence
import com.gamecore.actions.model.ActionTrigger
import com.gamecore.actions.model.ActionsUiState
import com.gamecore.actions.model.InputDeviceInfo
import com.gamecore.actions.model.PlaybackState
import com.gamecore.actions.model.PlaybackStatus
import com.gamecore.actions.model.RecordedSequence
import com.gamecore.actions.model.RecorderStatus
import com.gamecore.actions.model.ScreenRect
import com.gamecore.actions.model.TouchCalibration
import com.gamecore.actions.model.VolumeAction
import com.gamecore.actions.playback.ActionsGestureBridge
import com.gamecore.actions.playback.FrameAction
import com.gamecore.actions.playback.MotionEventPlanner
import com.gamecore.actions.playback.PlaybackControl
import com.gamecore.actions.playback.PlaybackEngine
import com.gamecore.actions.playback.PlaybackProgress
import com.gamecore.actions.playback.PlannedSequence
import com.gamecore.actions.record.ShizukuTouchRecorder
import com.gamecore.core.common.ApplicationScope
import com.gamecore.core.common.IoDispatcher
import com.gamecore.core.model.ShizukuState
import com.gamecore.core.shizuku.ShizukuShell
import com.gamecore.core.wheel.InjectionBackendStatus
import com.gamecore.core.wheel.ShizukuInputBridge
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The one object the Actions screens, the overlay and the volume keys talk to.
 *
 * ### Why a controller rather than logic in the screens
 *
 * Recording and playback outlive the screen that started them. A recording keeps reading the touchscreen
 * while the user is in the game; a playback keeps injecting while the sheet is closed. Keeping that work
 * in a ViewModel would tie a privileged stream to a composition. This class owns the lifetime, the
 * single-session guard and the honest state, and the UI only renders what it publishes.
 *
 * ### Backend choice
 *
 * Shizuku is tried first because it is the only path that can replay true multi-finger gestures. When it
 * is unavailable, a **single-pointer** sequence may fall back to the accessibility gesture service. A
 * multi-finger sequence never falls back: sequential taps are a different gesture, and this class
 * refuses rather than substituting one. The refusal is a sentence in [ActionsUiState.playback], not a
 * disabled button with no explanation.
 *
 * ### Volume keys
 *
 * A game profile may bind a volume key to start/stop recording, play a sequence, or stop everything.
 * [onVolumeKey] answers whether the key was claimed, and the Quick Trigger coordinator asks this before
 * its app-wide shortcuts. Duplicate bindings are rejected in the editor; this class assumes that and
 * still claims only a key the profile actually names.
 */
@Singleton
class ActionsController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val recorder: ShizukuTouchRecorder,
    private val engine: PlaybackEngine,
    private val planner: MotionEventPlanner,
    private val repository: ActionsRepository,
    private val bridge: ShizukuInputBridge,
    private val gestures: ActionsGestureBridge,
    private val shell: ShizukuShell,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val io: CoroutineDispatcher,
) {

    private data class GameContext(
        val packageName: String? = null,
        val label: String? = null,
        val profile: ActionProfile? = null,
        val triggers: List<ActionTrigger> = emptyList(),
    )

    private data class Core(
        val recorder: com.gamecore.actions.model.RecorderState,
        val playback: PlaybackState,
        val injection: com.gamecore.core.wheel.InjectionState,
    )

    private data class Capabilities(
        val accessibility: Boolean,
        val shizuku: ShizukuState,
    )

    private val _playback = MutableStateFlow(PlaybackState())
    private val _game = MutableStateFlow(GameContext())
    private val _notice = MutableStateFlow<String?>(null)

    /** The profile list, for the home screen. */
    val profiles = repository.profiles

    private var triggerJob: Job? = null
    private var playbackJob: Job? = null
    private var control: PlaybackControl? = null
    private var lastDevice: InputDeviceInfo? = null
    private var recordingExclusions: List<ScreenRect> = emptyList()
    private var recordingLabel: String = ""
    private var recordingPackage: String? = null

    /**
     * The axis correction every recording uses, stored outside Room.
     *
     * It is a property of the device's touchscreen, not of any one recording or game, so it does not
     * belong in the profile tables. Plain preferences rather than the encrypted store: a boolean that
     * says "swap X and Y" is not a secret, and the recorder must read it before the first frame without
     * waiting on a keystore unlock. The diagnostics screen is the only writer.
     */
    private val calibrationStore =
        context.getSharedPreferences("actions_calibration", Context.MODE_PRIVATE)

    val sequences: StateFlow<List<ActionSequenceSummary>> = repository.sequences(null)
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val state: StateFlow<ActionsUiState> = combine(
        combine(recorder.state, _playback, bridge.state) { r, p, i -> Core(r, p, i) },
        combine(gestures.ready, shell.state) { ready, shizuku -> Capabilities(ready, shizuku) },
        _game,
        _notice,
    ) { core, capabilities, game, notice ->
        ActionsUiState(
            recorder = core.recorder,
            playback = core.playback,
            injectionReady = core.injection.canInject,
            injectionDetail = core.injection.detail,
            accessibilityReady = capabilities.accessibility,
            accessibilityDetail = if (capabilities.accessibility) {
                "GameCore's playback accessibility service is on. It can play single-finger sequences."
            } else {
                "Off. Enable GameCore Actions playback in Accessibility settings for single-finger " +
                    "playback without Shizuku."
            },
            shizukuReady = capabilities.shizuku.isUsable,
            gamePackage = game.packageName,
            gameLabel = game.label,
            profile = game.profile,
            triggers = game.triggers,
            notice = notice,
        )
    }.stateIn(scope, SharingStarted.Eagerly, ActionsUiState())

    /**
     * Tells the controller which game is in front.
     *
     * Called by [com.gamecore.service.GamingOverlayService] whenever its tracked profile changes. A null
     * package means no game is tracked; the controller then has no profile and no triggers, and a
     * recording it starts is saved as a standalone sequence.
     */
    fun setForegroundGame(packageName: String?, label: String?, uid: Int?) {
        val previous = _game.value.packageName
        _game.value = _game.value.copy(
            packageName = packageName,
            label = label,
            profile = if (previous == packageName) _game.value.profile else null,
            triggers = if (previous == packageName) _game.value.triggers else emptyList(),
        )
        bridge.setTargetUid(uid ?: -1)
        if (previous == packageName) return
        triggerJob?.cancel()
        if (packageName == null) return
        triggerJob = scope.launch {
            val profile = withContext(io) { repository.profileFor(packageName) }
            _game.value = _game.value.copy(profile = profile)
            if (profile == null) return@launch
            repository.triggers(profile.id).collect { triggers ->
                // Every trigger, including hidden and unbound ones. The overlay decides what to draw;
                // keeping the full list here is what lets a drag persist a position without first
                // re-reading the table and racing the write it is about to make.
                _game.value = _game.value.copy(triggers = triggers)
            }
        }
    }

    /** Re-reads the profile and triggers after the editor saves something. */
    fun refreshGameContext() {
        val packageName = _game.value.packageName ?: return
        triggerJob?.cancel()
        triggerJob = scope.launch {
            val profile = withContext(io) { repository.profileFor(packageName) }
            _game.value = _game.value.copy(profile = profile)
            if (profile == null) return@launch
            repository.triggers(profile.id).collect { triggers ->
                _game.value = _game.value.copy(triggers = triggers)
            }
        }
    }

    /**
     * Persists a trigger's new position after the user drags it over a game.
     *
     * The whole list is written because the repository replaces a profile's triggers in one transaction;
     * that keeps the write atomic and means a drag cannot land half of the ten. The in-memory list is
     * updated first so the next reconcile moves the window to exactly where the finger left it rather
     * than waiting a Room round-trip, and the write failure restores nothing: the window is already where
     * the user put it, and a failed write only means the position returns to its old fraction after the
     * service restarts, which [ActionsUiState.notice] says out loud.
     */
    fun moveTrigger(slot: Int, xFraction: Float, yFraction: Float) {
        val profile = _game.value.profile ?: return
        val current = _game.value.triggers
        if (current.none { it.slot == slot }) return
        val x = xFraction.coerceIn(0f, 1f)
        val y = yFraction.coerceIn(0f, 1f)
        val updated = current.map {
            if (it.slot == slot) it.copy(xFraction = x, yFraction = y) else it
        }
        _game.value = _game.value.copy(triggers = updated)
        scope.launch {
            withContext(io) { repository.saveTriggers(profile.id, updated) }
                .onFailure {
                    _notice.value = "The trigger moved, but its new position could not be saved."
                }
        }
    }

    /**
     * Writes a profile's trigger list, for the editor.
     *
     * The editor can change a binding, label, size, opacity or visibility and then save the whole list;
     * the live overlay follows through the repository's flow. Kept on the controller rather than letting
     * the editor write the repository directly so there is exactly one place that knows a profile is
     * required and what happens when the write fails.
     */
    suspend fun saveTriggers(profileId: Long, triggers: List<ActionTrigger>): Result<Unit> =
        withContext(io) { repository.saveTriggers(profileId, triggers) }
            .onSuccess { refreshGameContext() }
            .onFailure {
                _notice.value = "The triggers could not be saved: ${it.message ?: "unknown error"}."
            }
    /** The display geometry recordings are normalised against and playback is scaled into. */
    private data class Geometry(val width: Int, val height: Int, val rotation: Int)

    private fun geometry(): Geometry {
        val manager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val metrics = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        val display = manager?.defaultDisplay
        @Suppress("DEPRECATION")
        display?.getRealMetrics(metrics)
        val rotation = when (display?.rotation) {
            Surface.ROTATION_90 -> 1
            Surface.ROTATION_180 -> 2
            Surface.ROTATION_270 -> 3
            else -> 0
        }
        return Geometry(
            width = metrics.widthPixels.coerceAtLeast(1),
            height = metrics.heightPixels.coerceAtLeast(1),
            rotation = rotation,
        )
    }

    fun refreshCapabilities() {
        scope.launch {
            withContext(io) { shell.refresh() }
            bridge.refresh()
        }
    }

    /** The axis correction every new recording will use. */
    fun storedCalibration(): TouchCalibration = TouchCalibration(
        applyRotation = calibrationStore.getBoolean(KEY_APPLY_ROTATION, true),
        swapAxes = calibrationStore.getBoolean(KEY_SWAP_AXES, false),
        flipX = calibrationStore.getBoolean(KEY_FLIP_X, false),
        flipY = calibrationStore.getBoolean(KEY_FLIP_Y, false),
    )

    /** Replaces the axis correction. The next recording uses it; a running one does not. */
    fun saveCalibration(calibration: TouchCalibration) {
        calibrationStore.edit()
            .putBoolean(KEY_APPLY_ROTATION, calibration.applyRotation)
            .putBoolean(KEY_SWAP_AXES, calibration.swapAxes)
            .putBoolean(KEY_FLIP_X, calibration.flipX)
            .putBoolean(KEY_FLIP_Y, calibration.flipY)
            .apply()
    }

    // ------------------------------------------------------------------------------------ recording

    suspend fun discoverDevices(): Result<List<InputDeviceInfo>> {
        val result = recorder.discoverDevices()
        result.getOrNull()?.let { lastDevice = it.firstOrNull() }
        return result
    }

    fun setRecordingExclusions(rects: List<ScreenRect>) {
        recordingExclusions = rects
    }

    /**
     * Starts reading a touchscreen.
     *
     * [device] is null to use the first device discovered. The screen geometry and rotation are captured
     * now because they define what every later coordinate means; a rotation during recording stops the
     * stream with a reason rather than silently reinterpreting it.
     */
    suspend fun startRecording(
        name: String,
        device: InputDeviceInfo? = null,
        calibration: TouchCalibration? = null,
    ): Result<Unit> {
        if (playbackJob?.isActive == true) {
            return Result.failure(IllegalStateException("Stop the current playback before recording."))
        }
        val chosen = device ?: lastDevice ?: discoverDevices().getOrElse {
            return Result.failure(it)
        }.firstOrNull()
            ?: return Result.failure(IllegalStateException("No touchscreen was found."))
        lastDevice = chosen
        val geometry = geometry()
        val label = name.ifBlank { defaultRecordingName() }
        recordingLabel = label
        recordingPackage = _game.value.packageName
        return recorder.start(
            scope = scope,
            device = chosen,
            calibration = calibration ?: storedCalibration(),
            exclusions = recordingExclusions,
            name = label,
            packageName = recordingPackage,
            rotation = geometry.rotation,
            screenWidth = geometry.width,
            screenHeight = geometry.height,
        )
    }

    fun pauseRecording() = recorder.pause()

    fun resumeRecording() = recorder.resume()

    /**
     * Stops the stream and optionally saves it.
     *
     * Returns the new sequence id, or null when nothing was captured or the user discarded it. A save
     * failure is returned rather than swallowed: a recording that disappears without a sentence is
     * worse than one that says why it could not be stored.
     */
    suspend fun stopRecording(save: Boolean = true): Result<Long?> {
        val captured = recorder.stopAndBuild()
            ?: return Result.success(null)
        if (!save) return Result.success(null)
        return saveCaptured(captured, recordingLabel, recordingPackage)
    }

    fun discardRecording() = recorder.discard()

    /**
     * Stops the stream and returns the capture without saving it.
     *
     * The diagnostics screen's calibration test needs the points themselves — a count is not enough to
     * tell a swapped axis from a correct one — but a test touch is not a sequence anyone wants in their
     * library. This is the one caller, and it does not create a row.
     */
    suspend fun stopRecordingCaptured(): RecordedSequence? = recorder.stopAndBuild()

    private suspend fun saveCaptured(
        captured: RecordedSequence,
        name: String,
        packageName: String?,
    ): Result<Long?> {
        val now = System.currentTimeMillis()
        val profile = packageName?.let { pkg ->
            withContext(io) {
                repository.ensureProfile(pkg, _game.value.label ?: pkg)
            }
        }
        val sequence = ActionSequence(
            id = 0L,
            profileId = profile?.id,
            name = name,
            packageName = packageName,
            points = captured.points,
            durationUs = captured.durationUs,
            screenWidth = captured.screenWidth,
            screenHeight = captured.screenHeight,
            rotation = captured.rotation,
            axisMinX = captured.axisMinX,
            axisMaxX = captured.axisMaxX,
            axisMinY = captured.axisMinY,
            axisMaxY = captured.axisMaxY,
            createdAt = now,
            updatedAt = now,
        )
        return withContext(io) { repository.saveSequence(sequence) }
            .fold(
                onSuccess = { id ->
                    _notice.value =
                        "Saved ${captured.points.size} points from ${captured.fingerCount} finger(s)."
                    refreshGameContext()
                    Result.success(id)
                },
                onFailure = { error ->
                    Result.failure(
                        IllegalStateException(
                            "The recording could not be saved: ${error.message ?: error.javaClass.simpleName}",
                        ),
                    )
                },
            )
    }

    private fun defaultRecordingName(): String =
        "Recording " + SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date())

    // ------------------------------------------------------------------------------------- playback

    /** Plays a saved sequence. Fire-and-forget: the monitor observes [state]. */
    fun play(sequenceId: Long, speed: Float = 1f) {
        if (!beginPlayback()) return
        playbackJob = scope.launch {
            try {
                val sequence = withContext(io) { repository.sequence(sequenceId) }
                if (sequence == null) {
                    fail("That sequence no longer exists.")
                    return@launch
                }
                runChain(sequence, speed)
            } finally {
                control = null
                playbackJob = null
            }
        }
    }

    /** Plays an in-memory sequence, for the editor's preview before it is saved. */
    fun play(sequence: ActionSequence, speed: Float = 1f) {
        if (!beginPlayback()) return
        playbackJob = scope.launch {
            try {
                playOne(sequence, speed)
            } finally {
                control = null
                playbackJob = null
            }
        }
    }

    /** Plays whatever sequence the given floating trigger slot is bound to. */
    fun playTrigger(slot: Int) {
        val trigger = _game.value.triggers.firstOrNull { it.slot == slot }
        val sequenceId = trigger?.sequenceId
        if (sequenceId == null) {
            _notice.value = "Trigger ${slot + 1} has no sequence bound."
            return
        }
        play(sequenceId)
    }

    fun pausePlayback() {
        val current = control ?: return
        current.requestPause()
        _playback.value = _playback.value.copy(
            status = PlaybackStatus.PAUSING,
            detail = "A gesture in progress finishes before the pause. Stop releases it immediately.",
        )
    }

    fun resumePlayback() {
        val current = control ?: return
        current.resume()
        _playback.value = _playback.value.copy(status = PlaybackStatus.PLAYING, detail = null)
    }

    fun stopPlayback() {
        val current = control ?: return
        current.cancel()
        _playback.value = _playback.value.copy(
            status = PlaybackStatus.STOPPING,
            detail = "Releasing the current touch.",
        )
    }

    fun clearNotice() {
        _notice.value = null
    }

    private fun beginPlayback(): Boolean {
        if (playbackJob?.isActive == true) {
            _notice.value = "A sequence is already playing."
            return false
        }
        if (recorder.state.value.isActive) {
            _notice.value = "Stop recording before playing a sequence."
            return false
        }
        _notice.value = null
        return true
    }

    private fun fail(message: String) {
        _playback.value = _playback.value.copy(
            status = PlaybackStatus.ERROR,
            error = message,
            detail = null,
        )
        _notice.value = message
    }

    private suspend fun runChain(first: ActionSequence, speed: Float) {
        val root = playOne(first, speed)
        if (root.isFailure) return
        if (control?.cancelled == true) return
        if (first.chain.isEmpty()) return
        for (link in first.chain.take(MAX_CHAIN_LINKS)) {
            if (control?.cancelled == true) return
            delay(link.delayMs.coerceIn(0L, MAX_CHAIN_DELAY_MS))
            val next = withContext(io) { repository.sequence(link.sequenceId) }
            if (next == null) {
                fail("The next sequence in the chain was deleted.")
                return
            }
            val result = playOne(next, speed)
            if (result.isFailure) return
            if (control?.cancelled == true) return
        }
    }

    private sealed interface Backend {
        data object Shizuku : Backend
        data object Accessibility : Backend
        data class Unavailable(val reason: String) : Backend
    }

    private suspend fun chooseBackend(plan: PlannedSequence): Backend {
        if (bridge.state.value.canInject) return Backend.Shizuku
        bridge.armForActions()
        if (bridge.state.value.canInject) return Backend.Shizuku
        // Give a bind that is already in flight a moment, but never the full playback timeout: an
        // absent Shizuku must fall back quickly rather than look like a hang.
        val terminal = withTimeoutOrNull(BIND_WAIT_MS) {
            bridge.state.first { state ->
                state.canInject || (
                    !state.bound &&
                        state.status != InjectionBackendStatus.UNKNOWN &&
                        state.status != InjectionBackendStatus.BINDING
                    )
            }
        }
        if (terminal?.canInject == true) return Backend.Shizuku
        if (plan.maxPointers <= 1 && gestures.ready.value) return Backend.Accessibility
        return Backend.Unavailable(
            when {
                plan.maxPointers > 1 ->
                    "This sequence uses ${plan.maxPointers} fingers at once. Shizuku is not ready, and " +
                        "accessibility can only play one finger. GameCore will not turn a multi-finger " +
                        "gesture into sequential taps."

                else -> "Touch injection is not ready: ${bridge.state.value.detail}"
            },
        )
    }

    private suspend fun playOne(sequence: ActionSequence, speed: Float): Result<Unit> {
        val gate = foregroundGate(sequence)
        if (gate != null) {
            fail(gate)
            return Result.failure(IllegalStateException(gate))
        }
        val geometry = geometry()
        val plan = planner.plan(
            sequence = sequence,
            width = geometry.width,
            height = geometry.height,
            speed = speed,
        ).getOrElse { error ->
            fail(error.message ?: "The sequence could not be prepared.")
            return Result.failure(error)
        }

        val warnings = buildList {
            addAll(plan.warnings)
            if (
                sequence.screenWidth > 0 &&
                sequence.screenHeight > 0 &&
                aspectDiffers(sequence.screenWidth, sequence.screenHeight, geometry.width, geometry.height)
            ) {
                add(
                    "This sequence was recorded at ${sequence.screenWidth}x${sequence.screenHeight} " +
                        "and is playing at ${geometry.width}x${geometry.height}; it is stretched to fit.",
                )
            }
        }

        val backend = chooseBackend(plan)
        if (backend is Backend.Unavailable) {
            fail(backend.reason)
            return Result.failure(IllegalStateException(backend.reason))
        }

        val current = PlaybackControl()
        control = current
        _playback.value = PlaybackState(
            status = PlaybackStatus.PREPARING,
            sequenceId = sequence.id,
            sequenceName = sequence.name,
            totalSteps = plan.frames.size,
            totalIterations = when (sequence.repeat.mode) {
                com.gamecore.actions.model.RepeatMode.ONCE -> 1
                com.gamecore.actions.model.RepeatMode.COUNT -> sequence.repeat.count
                com.gamecore.actions.model.RepeatMode.INFINITE -> -1
            },
            backendLabel = when (backend) {
                Backend.Shizuku -> "Shizuku (multi-touch capable)"
                Backend.Accessibility -> "Accessibility (single finger)"
                is Backend.Unavailable -> "Unavailable"
            },
            detail = warnings.firstOrNull(),
        )

        val progress: (PlaybackProgress) -> Unit = { tick ->
            val status = when {
                current.cancelled -> PlaybackStatus.STOPPING
                current.pauseRequested && tick.activePointers == 0 -> PlaybackStatus.PAUSED
                current.pauseRequested -> PlaybackStatus.PAUSING
                else -> PlaybackStatus.PLAYING
            }
            _playback.value = _playback.value.copy(
                status = status,
                step = tick.step,
                totalSteps = tick.totalSteps,
                iteration = tick.iteration,
                totalIterations = tick.totalIterations,
                elapsedMs = tick.elapsedMs,
                activePointers = tick.activePointers,
                error = null,
                detail = if (status == PlaybackStatus.PAUSING) {
                    "A gesture in progress finishes before the pause."
                } else {
                    warnings.firstOrNull()
                },
            )
        }

        _playback.value = _playback.value.copy(status = PlaybackStatus.PLAYING)

        val result = when (backend) {
            Backend.Shizuku -> engine.play(
                plan = plan,
                repeat = sequence.repeat,
                control = current,
                onProgress = progress,
            ).map { outcome ->
                if (outcome.cancelled) {
                    _notice.value = "Playback stopped."
                } else {
                    _notice.value = "Played ${sequence.name} — ${outcome.framesSent} events" +
                        if (outcome.lateFrames > 0) {
                            ", ${outcome.lateFrames} late."
                        } else {
                            "."
                        }
                }
            }

            Backend.Accessibility -> gestures.play(
                plan = plan,
                repeat = sequence.repeat,
                control = current,
                onProgress = progress,
            ).map { outcome ->
                if (outcome.cancelled) {
                    _notice.value = "Playback stopped after the current stroke."
                } else {
                    _notice.value =
                        "Played ${sequence.name} through accessibility — ${outcome.gesturesSent} gesture(s)."
                }
            }

            is Backend.Unavailable -> Result.failure(IllegalStateException(backend.reason))
        }

        return result.fold(
            onSuccess = {
                _playback.value = _playback.value.copy(
                    status = PlaybackStatus.IDLE,
                    detail = null,
                    error = null,
                )
                Result.success(Unit)
            },
            onFailure = { error ->
                fail(error.message ?: "Playback failed.")
                Result.failure(error)
            },
        )
    }

    private fun aspectDiffers(aWidth: Int, aHeight: Int, bWidth: Int, bHeight: Int): Boolean {
        if (aWidth <= 0 || aHeight <= 0 || bWidth <= 0 || bHeight <= 0) return false
        val a = aWidth.toDouble() / aHeight
        val b = bWidth.toDouble() / bHeight
        return kotlin.math.abs(a - b) / a > ASPECT_WARN_RATIO
    }

    /**
     * The only condition Actions enforces before injecting: the recording's game is the tracked game.
     *
     * This is the one condition Android lets the app observe reliably — the overlay service already
     * knows which game is in front, because that is how it decides which profile to apply. A sequence
     * recorded in one game must not fire blind into another, and injecting while GameCore itself is in
     * front would send the taps to GameCore's own UI. Both are refused with a sentence rather than
     * played into whatever happens to be focused.
     *
     * A sequence with no recorded package (an import from a file that did not name one) has nothing to
     * check against, so it is allowed. [ActionSequence.requireForegroundGame] turns the check off for a
     * user who deliberately wants to replay a sequence anywhere.
     */
    private fun foregroundGate(sequence: ActionSequence): String? {
        if (!sequence.requireForegroundGame) return null
        val recorded = sequence.packageName?.takeIf { it.isNotBlank() } ?: return null
        val current = _game.value.packageName
        return when {
            current == null ->
                "This sequence was recorded in ${sequence.packageName}. Open that game and play it " +
                    "from its floating trigger; GameCore will not inject into itself."
            current != recorded ->
                "This sequence was recorded in ${sequence.packageName}, but $current is in front. " +
                    "Open the recorded game to play it."
            else -> null
        }
    }

    /**
     * Waits for a game to be in front before an editor preview starts.
     *
     * A preview is pressed while GameCore itself is on screen, so the gate would otherwise refuse every
     * sequence recorded in a game — the button could never do what its label says. The editor starts this
     * wait, the user switches to the game, and playback begins as soon as the overlay service reports
     * the game. A sequence with no recorded package waits for any tracked game rather than injecting
     * into GameCore's own UI; the timeout returns a sentence, never a silent no-op.
     */
    suspend fun awaitPreviewTarget(sequence: ActionSequence, timeoutMs: Long): String? {
        val recorded = sequence.packageName?.takeIf { it.isNotBlank() }
        val matches = { packageName: String? ->
            if (recorded != null) packageName == recorded else packageName != null
        }
        if (matches(_game.value.packageName)) return null
        val reached = withTimeoutOrNull(timeoutMs) {
            _game.map { it.packageName }.first { matches(it) }
            true
        } ?: false
        if (reached) return null
        val seconds = (timeoutMs / 1_000L).coerceAtLeast(1L)
        return if (recorded != null) {
            "Preview did not start: $recorded did not come to the front within $seconds seconds."
        } else {
            "Preview did not start: no game came to the front within $seconds seconds."
        }
    }

    // ------------------------------------------------------------------------------- volume bindings

    /**
     * A volume key from the Quick Trigger coordinator or the activity.
     *
     * Returns true when the profile bound this key and the action was performed. A key the profile does
     * not name is not claimed, so the volume still changes as the user expects.
     */
    fun onVolumeKey(keyCode: Int, action: Int, repeatCount: Int): Boolean {
        if (action != KeyEvent.ACTION_DOWN || repeatCount != 0) return false
        val profile = _game.value.profile ?: return false
        val binding = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> profile.volumeUp
            KeyEvent.KEYCODE_VOLUME_DOWN -> profile.volumeDown
            else -> return false
        }
        if (binding == VolumeAction.NONE) return false
        when (binding) {
            VolumeAction.START_STOP_RECORDING -> {
                if (recorder.state.value.isActive) {
                    scope.launch { stopRecording(save = true) }
                } else {
                    startRecordingFromVolume()
                }
            }

            VolumeAction.PAUSE_RESUME_RECORDING -> {
                when (recorder.state.value.status) {
                    RecorderStatus.RECORDING -> recorder.pause()
                    RecorderStatus.PAUSED -> recorder.resume()
                    else -> _notice.value = "No recording is running to pause."
                }
            }

            VolumeAction.PLAY_SEQUENCE -> {
                val id = when (keyCode) {
                    KeyEvent.KEYCODE_VOLUME_UP -> profile.volumeUpSequenceId
                    else -> profile.volumeDownSequenceId
                }
                if (id == null) {
                    _notice.value = "That volume key has no sequence bound."
                } else {
                    play(id)
                }
            }

            VolumeAction.STOP_ACTIONS -> {
                stopPlayback()
                if (recorder.state.value.isActive) scope.launch { stopRecording(save = true) }
            }

            VolumeAction.NONE -> return false
        }
        return true
    }

    private fun startRecordingFromVolume() {
        scope.launch {
            val result = startRecording(defaultRecordingName())
            if (result.isFailure) {
                _notice.value = result.exceptionOrNull()?.message ?: "Recording could not start."
            }
        }
    }

    /** The device the user last chose, so the settings screen can show which touchscreen will be read. */
    fun lastDevice(): InputDeviceInfo? = lastDevice

    private companion object {
        const val BIND_WAIT_MS = 1_500L
        const val MAX_CHAIN_LINKS = 16
        const val MAX_CHAIN_DELAY_MS = 60 * 60 * 1000L
        const val ASPECT_WARN_RATIO = 0.05
        const val KEY_APPLY_ROTATION = "apply_rotation"
        const val KEY_SWAP_AXES = "swap_axes"
        const val KEY_FLIP_X = "flip_x"
        const val KEY_FLIP_Y = "flip_y"
    }
}
