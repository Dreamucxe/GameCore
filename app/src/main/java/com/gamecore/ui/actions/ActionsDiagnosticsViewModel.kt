package com.gamecore.ui.actions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gamecore.actions.ActionsController
import com.gamecore.actions.model.ActionsUiState
import com.gamecore.actions.model.InputDeviceInfo
import com.gamecore.actions.model.RecordedSequence
import com.gamecore.actions.model.TouchCalibration
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the diagnostics and calibration screen renders. */
data class ActionsDiagnosticsState(
    val core: ActionsUiState = ActionsUiState(),
    val devices: List<InputDeviceInfo> = emptyList(),
    val calibration: TouchCalibration = TouchCalibration(),
    val testing: Boolean = false,
    val testCapture: RecordedSequence? = null,
    val message: String? = null,
)

/**
 * Capability report, device discovery and the calibration test.
 *
 * The test is a real recording: the same reader, the same axis mapping and the same rotation the game
 * recordings use. It is stopped without saving, because a calibration touch is evidence, not a sequence
 * the user wants in their library. Showing the resulting path is the point — a swapped axis is obvious
 * when the drawn dot goes sideways, and no amount of prose about raw ranges is as convincing.
 */
@HiltViewModel
class ActionsDiagnosticsViewModel @Inject constructor(
    private val controller: ActionsController,
) : ViewModel() {

    private val local = MutableStateFlow(ActionsDiagnosticsState(calibration = controller.storedCalibration()))

    val state: StateFlow<ActionsDiagnosticsState> = combine(controller.state, local) { core, own ->
        own.copy(core = core, testing = core.recorder.isActive && own.testing)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value)

    init {
        refresh()
    }

    fun refresh() {
        controller.refreshCapabilities()
        viewModelScope.launch {
            controller.discoverDevices().fold(
                onSuccess = { devices ->
                    local.value = local.value.copy(devices = devices)
                },
                onFailure = {
                    local.value = local.value.copy(
                        message = it.message ?: "Input devices could not be listed.",
                    )
                },
            )
        }
    }

    fun setCalibration(calibration: TouchCalibration) {
        controller.saveCalibration(calibration)
        local.value = local.value.copy(calibration = calibration, message = null)
    }

    fun startTest(devicePath: String?) {
        if (local.value.testing || state.value.core.recorder.isActive) {
            local.value = local.value.copy(message = "A recording is already running.")
            return
        }
        val device = local.value.devices.firstOrNull { it.path == devicePath }
        viewModelScope.launch {
            controller.startRecording(
                name = "Calibration test",
                device = device,
                calibration = local.value.calibration,
            ).fold(
                onSuccess = {
                    local.value = local.value.copy(
                        testing = true,
                        testCapture = null,
                        message = "Touch the square below, then stop the test.",
                    )
                },
                onFailure = {
                    local.value = local.value.copy(
                        testing = false,
                        message = it.message ?: "The test recording could not start.",
                    )
                },
            )
        }
    }

    fun stopTest() {
        viewModelScope.launch {
            val captured = controller.stopRecordingCaptured()
            local.value = local.value.copy(
                testing = false,
                testCapture = captured,
                message = when {
                    captured == null || captured.isEmpty ->
                        "No touch was captured. Check Shizuku and the selected device."

                    else ->
                        "Captured ${captured.points.size} points from " +
                            "${captured.fingerCount} finger(s)."
                },
            )
        }
    }

    fun discardTest() {
        controller.discardRecording()
        local.value = local.value.copy(testing = false, testCapture = null, message = null)
    }

    fun clearMessage() {
        local.value = local.value.copy(message = null)
    }

    override fun onCleared() {
        // Only a test this ViewModel started is running; a real recording would have made startTest
        // refuse. Leaving the screen must not leave a privileged read open.
        if (local.value.testing) controller.discardRecording()
        super.onCleared()
    }
}
