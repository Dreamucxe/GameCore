package com.gamecore.actions.record

import android.content.Context
import android.os.SystemClock
import com.gamecore.actions.model.InputDeviceInfo
import com.gamecore.actions.model.RecordedPoint
import com.gamecore.actions.model.RecordedSequence
import com.gamecore.actions.model.RecorderState
import com.gamecore.actions.model.RecorderStatus
import com.gamecore.actions.model.ScreenRect
import com.gamecore.actions.model.TouchCalibration
import com.gamecore.actions.model.TouchPhase
import com.gamecore.core.shizuku.ShizukuShell
import com.gamecore.core.shizuku.ShellCommand
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Records real touches from another app's screen through a Shizuku shell.
 *
 * ### Why this is not [com.gamecore.core.input.TouchLog]
 *
 * `TouchLog` records pointer events delivered to one of GameCore's own views, and its documentation is
 * right that an ordinary app cannot see touches meant for another app. Shizuku is not an ordinary app:
 * it runs a process as shell uid 2000, which is in the `input` group on Android, and that process can
 * read the touchscreen's `/dev/input/eventN` node. This class is the narrow use of that authority — one
 * read-only stream from one discovered event node, parsed into the same kind of stroke model the rest of
 * the app already understands.
 *
 * ### What it will not do
 *
 * It will not fall back to an AccessibilityService and call the result recording: there is no API there
 * that sees another app's touches. If Shizuku is absent, the event node cannot be read, or `getevent`
 * cannot enumerate a touchscreen, [discoverDevices] and [start] fail with a sentence the UI shows. No
 * synthetic events are produced.
 *
 * ### Timing
 *
 * The parser keeps the kernel's `timeval`, which is a monotonic clock. The recorder subtracts the first
 * frame's time and any paused interval, so the stored timeline is what the user did, not when the phone
 * happened to boot. Pausing keeps draining the stream instead of leaving the kernel's ring buffer to
 * overflow; the paused frames are discarded and the gap is removed from the timeline.
 */
@Singleton
class ShizukuTouchRecorder @Inject constructor(
    private val shell: ShizukuShell,
    @ApplicationContext private val context: Context,
) {

    private val _state = MutableStateFlow(RecorderState())
    val state: StateFlow<RecorderState> = _state.asStateFlow()

    private var scope: CoroutineScope? = null
    private var job: Job? = null
    private var stderrJob: Job? = null
    private var process: Process? = null
    private var parser: InputEventParser? = null
    private var device: InputDeviceInfo? = null
    private var mapper: CoordinateMapper? = null
    private var calibration: TouchCalibration = TouchCalibration()
    private var exclusions: List<ScreenRect> = emptyList()

    private val points = mutableListOf<RecordedPoint>()
    private val activeFingers = LinkedHashMap<Int, RecordedPoint>()
    private val excludedFingers = mutableSetOf<Int>()

    private var firstAbsoluteUs = -1L
    private var lastAbsoluteUs = -1L
    private var lastRelativeUs = 0L
    private var pausedAtAbsoluteUs = -1L
    private var pausedTotalUs = 0L
    private var lastPublishAt = 0L

    private var screenWidth = 0
    private var screenHeight = 0
    private var rotation = 0
    private var sequenceName = "Recording"
    private var packageName: String? = null
    private var readError: String? = null
    private val stopping = AtomicBoolean(false)

    /** Reads the touchscreens the shell can see. Refreshes Shizuku first, so a stale binder is not a verdict. */
    suspend fun discoverDevices(): Result<List<InputDeviceInfo>> = withContext(Dispatchers.IO) {
        val result = shell.execute(ShellCommand.InputDevices, DISCOVERY_TIMEOUT_MILLIS)
        if (!result.isSuccess) {
            return@withContext Result.failure(
                IllegalStateException(
                    "Could not read the input devices: ${result.failureReason()}",
                ),
            )
        }
        val devices = InputDeviceCatalog.parse(result.stdout)
        if (devices.isEmpty()) {
            Result.failure(
                IllegalStateException(
                    "No touchscreen with ABS_MT_POSITION_X and ABS_MT_POSITION_Y was found. " +
                        "This device may hide its touchscreen from the shell, or getevent may be missing.",
                ),
            )
        } else {
            Result.success(devices)
        }
    }

    /**
     * Starts reading [device]. Returns immediately; the stream is owned by the supplied [scope].
     *
     * The screen geometry is captured now, at the start, because a rotation during recording changes the
     * meaning of every subsequent raw point. The recorder does not try to follow it; it stops with a
     * reason and lets the user record again in the orientation they want.
     */
    fun start(
        scope: CoroutineScope,
        device: InputDeviceInfo,
        calibration: TouchCalibration,
        exclusions: List<ScreenRect>,
        name: String,
        packageName: String?,
        rotation: Int,
        screenWidth: Int,
        screenHeight: Int,
    ): Result<Unit> {
        if (job?.isActive == true) {
            return Result.failure(IllegalStateException("A recording is already running."))
        }
        if (!device.isUsable) {
            return Result.failure(IllegalStateException("The selected input device has no usable axes."))
        }
        val stream = shell.openStream(ShellCommand.ReadInputDevice(device.path))
            ?: return Result.failure(
                IllegalStateException(
                    "Shizuku could not open ${device.path}. Start Shizuku, grant GameCore permission, " +
                        "and try again.",
                ),
            )

        resetFields()
        this.scope = scope
        this.device = device
        this.mapper = CoordinateMapper(device, calibration, rotation)
        this.calibration = calibration
        this.exclusions = exclusions
        this.sequenceName = name
        this.packageName = packageName
        this.rotation = rotation
        this.screenWidth = screenWidth
        this.screenHeight = screenHeight
        this.process = stream
        this.parser = InputEventParser(
            recordSize = if (android.os.Process.is64Bit()) 24 else 16,
            hasSlots = device.hasSlots,
            pressureMax = device.pressureMax,
        )
        _state.value = RecorderState(
            status = RecorderStatus.RECORDING,
            deviceName = device.name,
        )

        stderrJob = scope.launch(Dispatchers.IO) { readStderr(stream) }
        job = scope.launch(Dispatchers.IO) { readLoop(stream) }
        return Result.success(Unit)
    }

    fun pause() {
        if (_state.value.status != RecorderStatus.RECORDING) return
        pausedAtAbsoluteUs = lastAbsoluteUs
        _state.value = _state.value.copy(status = RecorderStatus.PAUSED)
    }

    fun resume() {
        if (_state.value.status != RecorderStatus.PAUSED) return
        // The gap is measured when the next frame arrives; there is no clock to read here that would
        // mean the same thing as the kernel's own timeval.
        _state.value = _state.value.copy(status = RecorderStatus.RECORDING)
    }

    /** Stops, closes the stream and returns what was captured, or null when nothing was. */
    suspend fun stopAndBuild(): RecordedSequence? {
        if (job == null) return null
        stopping.set(true)
        runCatching { process?.destroy() }
        runCatching { process?.inputStream?.close() }
        runCatching { job?.join() }
        runCatching { stderrJob?.join() }
        job = null
        stderrJob = null
        process = null

        val now = (lastRelativeUs + SYNTHETIC_UP_GAP_US).coerceAtLeast(SYNTHETIC_UP_GAP_US)
        val captured = synchronized(points) {
            for ((fingerId, last) in activeFingers) {
                points += last.copy(
                    fingerId = fingerId,
                    phase = TouchPhase.UP,
                    timeUs = now,
                    pressure = null,
                )
            }
            points.sortedBy { it.timeUs }
        }
        activeFingers.clear()
        excludedFingers.clear()
        val duration = captured.lastOrNull()?.timeUs ?: 0L
        val result = if (captured.isEmpty()) {
            null
        } else {
            RecordedSequence(
                name = sequenceName,
                packageName = packageName,
                points = captured,
                durationUs = duration,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                rotation = rotation,
                axisMinX = device?.minX ?: 0,
                axisMaxX = device?.maxX ?: 0,
                axisMinY = device?.minY ?: 0,
                axisMaxY = device?.maxY ?: 0,
                droppedFrames = parser?.droppedFrames ?: 0,
            )
        }
        val error = readError
        _state.value = RecorderState(
            status = if (error != null) RecorderStatus.ERROR else RecorderStatus.IDLE,
            error = error,
        )
        parser?.reset()
        parser = null
        stopping.set(false)
        return result
    }

    fun discard() {
        stopping.set(true)
        runCatching { process?.destroy() }
        runCatching { process?.inputStream?.close() }
        job?.cancel()
        stderrJob?.cancel()
        job = null
        stderrJob = null
        process = null
        synchronized(points) { points.clear() }
        activeFingers.clear()
        excludedFingers.clear()
        parser?.reset()
        parser = null
        _state.value = RecorderState()
        stopping.set(false)
    }

    private fun readLoop(stream: Process) {
        val parser = parser ?: return
        val buffer = ByteArray(READ_BUFFER_BYTES)
        try {
            val input: InputStream = stream.inputStream
            while (!stopping.get()) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read > 0) {
                    parser.feed(buffer, 0, read) { frame -> onFrame(frame) }
                }
            }
            if (!stopping.get()) {
                readError = "The touchscreen stream ended. Shizuku may have stopped, or the device " +
                    "node was closed."
                _state.value = _state.value.copy(status = RecorderStatus.ERROR, error = readError)
            }
        } catch (error: Throwable) {
            if (!stopping.get()) {
                readError = "Reading ${device?.path ?: "the touchscreen"} failed: " +
                    (error.message ?: error.javaClass.simpleName)
                _state.value = _state.value.copy(status = RecorderStatus.ERROR, error = readError)
            }
        }
    }

    private fun readStderr(stream: Process) {
        val buffer = ByteArray(512)
        val text = StringBuilder()
        try {
            val error = stream.errorStream ?: return
            while (!stopping.get()) {
                val read = error.read(buffer)
                if (read < 0) break
                if (read > 0 && text.length < MAX_STDERR_CHARS) {
                    text.append(String(buffer, 0, read))
                }
            }
            val message = text.toString().trim()
            if (!stopping.get() && message.isNotEmpty()) {
                readError = message.take(300)
                _state.value = _state.value.copy(
                    status = RecorderStatus.ERROR,
                    error = readError,
                )
            }
        } catch (ignored: Throwable) {
            // The stream closing is the normal end of a stop; there is nothing to report.
        }
    }

    private fun onFrame(frame: RawTouchFrame) {
        if (stopping.get()) return
        if (firstAbsoluteUs < 0L) firstAbsoluteUs = frame.timeUs
        if (pausedAtAbsoluteUs >= 0L) {
            pausedTotalUs += (frame.timeUs - pausedAtAbsoluteUs).coerceAtLeast(0L)
            pausedAtAbsoluteUs = -1L
        }
        lastAbsoluteUs = frame.timeUs
        if (_state.value.status == RecorderStatus.PAUSED) return
        val mapper = mapper ?: return

        for (sample in frame.samples) {
            if (sample.phase == TouchPhase.DOWN) {
                val (nx, ny) = mapper.toNormalized(sample.rawX, sample.rawY)
                val pixelX = (nx * screenWidth).toInt()
                val pixelY = (ny * screenHeight).toInt()
                if (exclusions.any { it.contains(pixelX, pixelY) }) {
                    excludedFingers += sample.trackingId
                    continue
                }
                excludedFingers -= sample.trackingId
            }
            if (sample.trackingId in excludedFingers) {
                if (sample.phase == TouchPhase.UP || sample.phase == TouchPhase.CANCEL) {
                    excludedFingers -= sample.trackingId
                }
                continue
            }

            val (nx, ny) = mapper.toNormalized(sample.rawX, sample.rawY)
            val relative = (sample.timeUs - firstAbsoluteUs - pausedTotalUs).coerceAtLeast(0L)
            val point = RecordedPoint(
                fingerId = sample.trackingId,
                phase = sample.phase,
                timeUs = relative,
                x = nx,
                y = ny,
                rawX = sample.rawX,
                rawY = sample.rawY,
                pressure = sample.pressure,
            )
            synchronized(points) { points += point }
            when (sample.phase) {
                TouchPhase.DOWN, TouchPhase.MOVE -> activeFingers[sample.trackingId] = point
                TouchPhase.UP, TouchPhase.CANCEL -> activeFingers.remove(sample.trackingId)
            }
            lastRelativeUs = relative
        }
        publish()
    }

    private fun publish() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastPublishAt < PUBLISH_INTERVAL_MILLIS) return
        lastPublishAt = now
        _state.value = RecorderState(
            status = _state.value.status,
            deviceName = device?.name ?: "",
            elapsedMs = lastRelativeUs / 1_000L,
            pointCount = synchronized(points) { points.size },
            activeFingers = activeFingers.size,
            droppedFrames = parser?.droppedFrames ?: 0,
        )
    }

    private fun resetFields() {
        synchronized(points) { points.clear() }
        activeFingers.clear()
        excludedFingers.clear()
        firstAbsoluteUs = -1L
        lastAbsoluteUs = -1L
        lastRelativeUs = 0L
        pausedAtAbsoluteUs = -1L
        pausedTotalUs = 0L
        lastPublishAt = 0L
        readError = null
        stopping.set(false)
    }

    private companion object {
        const val DISCOVERY_TIMEOUT_MILLIS = 15_000L
        const val READ_BUFFER_BYTES = 8 * 1024
        const val PUBLISH_INTERVAL_MILLIS = 100L
        const val SYNTHETIC_UP_GAP_US = 1_000L
        const val MAX_STDERR_CHARS = 1_024
    }
}
