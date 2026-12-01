package com.gamecore.actions.model

/**
 * One finger's state in a recorded or planned touch stream.
 *
 * [DOWN] and [UP] delimit a stroke; [MOVE] samples the path between them; [CANCEL] ends every open
 * pointer at once. The names are the kernel's own vocabulary (a `SYN_REPORT` with a tracking id of -1 is
 * an UP), so a parser can translate without inventing a second language for the same fact.
 */
enum class TouchPhase { DOWN, MOVE, UP, CANCEL }

/**
 * One recorded pointer sample, in both coordinate spaces that matter.
 *
 * [x] and [y] are normalised to the display the user was touching, 0..1 on each axis, so a recording
 * survives a device whose panel is 1080x2400 and a replay on one whose window is 2400x1080. [rawX] and
 * [rawY] are kept beside them because they are the only way to explain a mapping that turned out wrong:
 * the diagnostics screen can show the raw pair under the finger and the normalised pair the engine will
 * use, and the difference is visible rather than argued about.
 *
 * [timeUs] is microseconds from the first sample of the recording, on the kernel's monotonic clock.
 * Microseconds rather than milliseconds because a 120 Hz panel samples every 8.3 ms and rounding each
 * event to a millisecond would make a drag visibly stutter when it was replayed.
 */
data class RecordedPoint(
    val fingerId: Int,
    val phase: TouchPhase,
    val timeUs: Long,
    val x: Float,
    val y: Float,
    val rawX: Int,
    val rawY: Int,
    val pressure: Float?,
)

/**
 * What the recorder captured, before it is named or stored.
 *
 * The screen geometry is part of the recording rather than of the profile: a sequence captured in
 * landscape on a 2400x1080 window cannot be silently replayed into a portrait window, and keeping the
 * numbers lets the engine refuse with a reason instead of guessing. [axisMinX]..[axisMaxY] are the
 * touchscreen's own raw ranges, which is what makes [RecordedPoint.rawX] meaningful on a later run.
 */
data class RecordedSequence(
    val name: String,
    val packageName: String?,
    val points: List<RecordedPoint>,
    val durationUs: Long,
    val screenWidth: Int,
    val screenHeight: Int,
    val rotation: Int,
    val axisMinX: Int,
    val axisMaxX: Int,
    val axisMinY: Int,
    val axisMaxY: Int,
    val droppedFrames: Int,
) {
    val isEmpty: Boolean get() = points.isEmpty()

    /** The number of distinct fingers that ever went down. */
    val fingerCount: Int get() = points.map { it.fingerId }.distinct().size
}

/** How many times a sequence plays. */
enum class RepeatMode { ONCE, COUNT, INFINITE }

/** The repeat settings stored with a sequence. */
data class RepeatSpec(
    val mode: RepeatMode = RepeatMode.ONCE,
    val count: Int = 1,
    val delayMs: Long = 500L,
) {
    fun normalised(): RepeatSpec = copy(
        count = count.coerceIn(1, MAX_COUNT),
        delayMs = delayMs.coerceIn(0L, MAX_DELAY_MS),
    )

    companion object {
        const val MAX_COUNT = 9_999
        const val MAX_DELAY_MS = 60 * 60 * 1000L
    }
}

/** The next sequence in a chain, and how long to wait before it starts. */
data class ChainLink(val sequenceId: Long, val delayMs: Long = 500L)

/**
 * A saved, editable recording.
 *
 * [id] is zero until the repository inserts it. [profileId] is null for a sequence that belongs to no
 * game; [packageName] is the game it was recorded in, kept even when the profile is deleted so an
 * imported file can still say where it came from.
 */
data class ActionSequence(
    val id: Long = 0L,
    val profileId: Long? = null,
    val name: String,
    val packageName: String? = null,
    val points: List<RecordedPoint> = emptyList(),
    val durationUs: Long = 0L,
    val screenWidth: Int = 0,
    val screenHeight: Int = 0,
    val rotation: Int = 0,
    val axisMinX: Int = 0,
    val axisMaxX: Int = 0,
    val axisMinY: Int = 0,
    val axisMaxY: Int = 0,
    val repeat: RepeatSpec = RepeatSpec(),
    val chain: List<ChainLink> = emptyList(),
    /** Stop after this event ordinal on the first iteration; null means play the whole sequence. */
    val stopAtEvent: Int? = null,
    /** Refuse to start unless the recording's game is still in front. */
    val requireForegroundGame: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    val eventCount: Int get() = points.size

    val fingerIds: List<Int> get() = points.map { it.fingerId }.distinct().sorted()

    val maximumSimultaneousPointers: Int
        get() {
            var active = 0
            var peak = 0
            for (point in points.sortedBy { it.timeUs }) {
                when (point.phase) {
                    TouchPhase.DOWN -> active++
                    TouchPhase.UP, TouchPhase.CANCEL -> active = (active - 1).coerceAtLeast(0)
                    TouchPhase.MOVE -> Unit
                }
                if (active > peak) peak = active
            }
            return peak
        }
}

/** One game's Actions profile. */
data class ActionProfile(
    val id: Long = 0L,
    val packageName: String,
    val name: String,
    val volumeUp: VolumeAction = VolumeAction.NONE,
    val volumeDown: VolumeAction = VolumeAction.NONE,
    val volumeUpSequenceId: Long? = null,
    val volumeDownSequenceId: Long? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

/** What a volume key does while the game is in front. */
enum class VolumeAction(val label: String) {
    NONE("Nothing"),
    START_STOP_RECORDING("Start / stop recording"),
    PAUSE_RESUME_RECORDING("Pause / resume recording"),
    PLAY_SEQUENCE("Play a sequence"),
    STOP_ACTIONS("Stop recording or playback"),
}

/** One of the ten floating triggers, bound to a sequence. */
data class ActionTrigger(
    val id: Long = 0L,
    val profileId: Long,
    val slot: Int,
    val sequenceId: Long?,
    val label: String,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.5f,
    val sizeDp: Int = 48,
    val opacityPercent: Int = 80,
    val visible: Boolean = true,
) {
    companion object {
        const val MAX_SLOTS = 10
    }
}

/** A screen-space rectangle, in display pixels. */
data class ScreenRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    fun contains(x: Int, y: Int): Boolean = x in left until right && y in top until bottom
}

/** The touchscreen a recording came from. */
data class InputDeviceInfo(
    val path: String,
    val name: String,
    val minX: Int,
    val maxX: Int,
    val minY: Int,
    val maxY: Int,
    val hasSlots: Boolean,
    val hasTrackingId: Boolean,
    val hasPressure: Boolean,
    val pressureMax: Int,
) {
    val isUsable: Boolean get() = maxX > minX && maxY > minY
}

/**
 * A correction applied to the raw axes before the display rotation is applied.
 *
 * The kernel reports a panel's native axes; Android's InputReader rotates them into the display. Most
 * devices follow the same convention, and the defaults below reproduce it. A device that does not is
 * not guessed at: the diagnostics screen lets the user swap or flip the axes and watch a dot follow
 * their finger until it is right, and the result is stored with the recording.
 */
data class TouchCalibration(
    val applyRotation: Boolean = true,
    val swapAxes: Boolean = false,
    val flipX: Boolean = false,
    val flipY: Boolean = false,
)

/** The recorder's live state. */
enum class RecorderStatus { IDLE, STARTING, RECORDING, PAUSED, STOPPING, ERROR }

/** What the recording screen and the overlay indicator read. */
data class RecorderState(
    val status: RecorderStatus = RecorderStatus.IDLE,
    val deviceName: String = "",
    val elapsedMs: Long = 0L,
    val pointCount: Int = 0,
    val activeFingers: Int = 0,
    val droppedFrames: Int = 0,
    val error: String? = null,
) {
    val isActive: Boolean get() = status == RecorderStatus.RECORDING || status == RecorderStatus.PAUSED
}

/** What one playback backend can actually do. */
data class BackendCapabilities(
    val supportsRecording: Boolean,
    val supportsMultiTouch: Boolean,
    val maxConcurrentPointers: Int,
    val label: String,
    val detail: String,
)

/** One event the playback engine has to send, already scaled to the requested speed. */
data class PlaybackFrame(
    val timeMs: Long,
    val action: Int,
    val pointerIds: IntArray,
    val xs: FloatArray,
    val ys: FloatArray,
    val changedIndex: Int,
    val downTimeMs: Long,
) {
    val pointerCount: Int get() = pointerIds.size
}

/** Playback state, shared by the monitor, the status chip and the notification. */
enum class PlaybackStatus { IDLE, PREPARING, PLAYING, PAUSING, PAUSED, STOPPING, ERROR }

data class PlaybackState(
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    /** The saved sequence being played, or 0 for an unsaved editor preview. */
    val sequenceId: Long = 0L,
    val sequenceName: String = "",
    val step: Int = 0,
    val totalSteps: Int = 0,
    val iteration: Int = 0,
    val totalIterations: Int = 0,
    val elapsedMs: Long = 0L,
    val activePointers: Int = 0,
    val backendLabel: String = "",
    val error: String? = null,
    /** A sentence the monitor shows beside the state, e.g. why a pause is not instant. */
    val detail: String? = null,
) {
    val isActive: Boolean
        get() = status == PlaybackStatus.PLAYING ||
            status == PlaybackStatus.PAUSING ||
            status == PlaybackStatus.PAUSED ||
            status == PlaybackStatus.STOPPING
}

/** The one state object the overlay and the screens render. */
data class ActionsUiState(
    val recorder: RecorderState = RecorderState(),
    val playback: PlaybackState = PlaybackState(),
    val injectionReady: Boolean = false,
    val injectionDetail: String = "Not checked yet.",
    val accessibilityReady: Boolean = false,
    val accessibilityDetail: String = "Not checked yet.",
    val shizukuReady: Boolean = false,
    val gamePackage: String? = null,
    val gameLabel: String? = null,
    val profile: ActionProfile? = null,
    val triggers: List<ActionTrigger> = emptyList(),
    /** The last completed action's sentence, for a snackbar or the monitor's footer. */
    val notice: String? = null,
) {
    val isBusy: Boolean get() = recorder.isActive || playback.isActive
}
