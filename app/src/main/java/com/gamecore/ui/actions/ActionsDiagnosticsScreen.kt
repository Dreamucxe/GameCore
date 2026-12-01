package com.gamecore.ui.actions

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gamecore.actions.edit.TimelineEditor
import com.gamecore.actions.model.InputDeviceInfo
import com.gamecore.actions.model.RecordedSequence
import com.gamecore.actions.model.TouchCalibration
import com.gamecore.actions.model.TouchPhase
import com.gamecore.ui.components.ChoiceChip
import com.gamecore.ui.components.KeyValueRow
import com.gamecore.ui.components.NoteBanner
import com.gamecore.ui.components.ScreenBottomPadding
import com.gamecore.ui.components.ScreenHeader
import com.gamecore.ui.components.ScreenPadding
import com.gamecore.ui.components.SectionCard
import com.gamecore.ui.components.SectionGap
import com.gamecore.ui.components.StatusChip
import com.gamecore.ui.components.SwitchRow
import com.gamecore.ui.components.Tone
import com.gamecore.ui.theme.StatusColor

/**
 * The honest report: what is available, what is not, and the one test that can prove the axis mapping.
 *
 * The capability section repeats the controller's own sentences instead of re-deriving them, so a device
 * that cannot record says why here in the same words the recording card uses. The calibration section
 * writes the correction the recorder will apply to every future recording; the test below it reads a
 * real touchstream, draws it, and stops without saving.
 */
@Composable
fun ActionsDiagnosticsScreen(
    onBack: () -> Unit,
    viewModel: ActionsDiagnosticsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var devicePath by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            start = ScreenPadding,
            end = ScreenPadding,
            top = 0.dp,
            bottom = ScreenBottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ScreenHeader(
                title = "Actions diagnostics",
                subtitle = "Capabilities, input devices and calibration",
                onBack = onBack,
                icon = Icons.Filled.BugReport,
                action = {
                    IconButton(onClick = viewModel::refresh) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Check again")
                    }
                },
            )
        }

        state.message?.let { text ->
            item {
                NoteBanner(
                    text = text,
                    tone = Tone.Accent,
                    action = { TextButton(onClick = viewModel::clearMessage) { Text("Dismiss") } },
                )
            }
        }

        item {
            SectionCard(title = "Capabilities", icon = Icons.Filled.BugReport) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Shizuku",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    StatusChip(
                        text = if (state.core.shizukuReady) "Ready" else "Not ready",
                        status = if (state.core.shizukuReady) StatusColor.Ok else StatusColor.Unavailable,
                    )
                }
                Text(
                    text = if (state.core.shizukuReady) {
                        "Shizuku is running and GameCore may use it."
                    } else {
                        "Shizuku is not usable. Start it, then grant GameCore permission; recording " +
                            "and multi-finger playback need it."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.size(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Privileged injection",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    StatusChip(
                        text = if (state.core.injectionReady) "Ready" else "Unavailable",
                        status = if (state.core.injectionReady) StatusColor.Ok else StatusColor.Unavailable,
                    )
                }
                Text(
                    text = state.core.injectionDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.size(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Accessibility fallback",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    StatusChip(
                        text = if (state.core.accessibilityReady) "On" else "Off",
                        status = if (state.core.accessibilityReady) {
                            StatusColor.Info
                        } else {
                            StatusColor.Unavailable
                        },
                    )
                }
                Text(
                    text = state.core.accessibilityDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        item {
            SectionCard(title = "Touchscreens", icon = Icons.Filled.BugReport) {
                if (state.devices.isEmpty()) {
                    Text(
                        text = "No touchscreen was listed. This usually means Shizuku is not running " +
                            "or its permission has not been granted.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    state.devices.forEach { device ->
                        DeviceCard(
                            device = device,
                            selected = (devicePath ?: state.devices.first().path) == device.path,
                            onClick = { devicePath = device.path },
                        )
                    }
                }
                Text(
                    text = "Axis ranges are read from each device's own report. They are not guessed, " +
                        "and a device whose range is zero is not offered for recording.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        item {
            CalibrationCard(
                calibration = state.calibration,
                onChange = viewModel::setCalibration,
            )
        }

        item {
            SectionCard(title = "Calibration test", icon = Icons.Filled.PlayArrow) {
                Text(
                    text = "Start the test, touch the square below with one finger, then stop. The " +
                        "path is drawn from the same reader a game recording uses. If it does not " +
                        "follow your finger, change the correction above and test again.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.size(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.startTest(devicePath) },
                        enabled = !state.testing && state.devices.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Start test")
                    }
                    OutlinedButton(
                        onClick = viewModel::stopTest,
                        enabled = state.testing,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Stop")
                    }
                }
                if (state.testing) {
                    Spacer(Modifier.size(8.dp))
                    KeyValueRow("Points so far", state.core.recorder.pointCount.toString())
                    KeyValueRow("Fingers down", state.core.recorder.activeFingers.toString())
                    if (state.core.recorder.droppedFrames > 0) {
                        KeyValueRow(
                            "Dropped frames",
                            state.core.recorder.droppedFrames.toString(),
                            Tone.Warning,
                        )
                    }
                }
                state.testCapture?.let { captured ->
                    Spacer(Modifier.size(12.dp))
                    TestResult(captured)
                }
            }
        }
    }
}

@Composable
private fun DeviceCard(
    device: InputDeviceInfo,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(modifier = Modifier.padding(bottom = 8.dp)) {
        ChoiceChip(
            text = device.name.ifBlank { device.path },
            isSelected = selected,
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = device.path,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "X ${device.minX}..${device.maxX} · Y ${device.minY}..${device.maxY} · " +
                if (device.isUsable) "usable" else "not usable",
            style = MaterialTheme.typography.bodySmall,
            color = if (device.isUsable) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.error
            },
        )
        Text(
            text = buildString {
                append(if (device.hasSlots) "multi-touch slots" else "no slots")
                append(" · ")
                append(if (device.hasTrackingId) "tracking ids" else "no tracking ids")
                if (device.hasPressure) append(" · pressure 0..${device.pressureMax}")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CalibrationCard(
    calibration: TouchCalibration,
    onChange: (TouchCalibration) -> Unit,
) {
    SectionCard(title = "Axis correction", icon = Icons.Filled.BugReport) {
        Text(
            text = "The kernel reports the panel's native axes; Android rotates them into the display. " +
                "Most devices follow the default below. Change one switch at a time and re-run the test " +
                "until the drawn path matches your finger.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SwitchRow(
            title = "Apply display rotation",
            checked = calibration.applyRotation,
            onCheckedChange = { onChange(calibration.copy(applyRotation = it)) },
            description = "Rotate the panel's axes into the current display orientation.",
        )
        SwitchRow(
            title = "Swap X and Y",
            checked = calibration.swapAxes,
            onCheckedChange = { onChange(calibration.copy(swapAxes = it)) },
            description = "For panels whose long axis is reported as X.",
        )
        SwitchRow(
            title = "Flip X",
            checked = calibration.flipX,
            onCheckedChange = { onChange(calibration.copy(flipX = it)) },
        )
        SwitchRow(
            title = "Flip Y",
            checked = calibration.flipY,
            onCheckedChange = { onChange(calibration.copy(flipY = it)) },
        )
        Text(
            text = "This correction is stored on the device and applied to every new recording. An " +
                "existing recording keeps the coordinates it was captured with.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun TestResult(captured: RecordedSequence) {
    val firstDown = captured.points.firstOrNull { it.phase == TouchPhase.DOWN }
    KeyValueRow("Captured", "${captured.points.size} points, ${captured.fingerCount} finger(s)")
    KeyValueRow("Screen", "${captured.screenWidth}×${captured.screenHeight}, rotation ${captured.rotation}")
    KeyValueRow(
        "Axis ranges",
        "X ${captured.axisMinX}..${captured.axisMaxX}, Y ${captured.axisMinY}..${captured.axisMaxY}",
    )
    if (firstDown != null) {
        KeyValueRow(
            "First down",
            "%.1f%%, %.1f%% (raw %d, %d)".format(
                firstDown.x * 100f,
                firstDown.y * 100f,
                firstDown.rawX,
                firstDown.rawY,
            ),
        )
    }
    val ratio = if (captured.screenWidth > 0 && captured.screenHeight > 0) {
        (captured.screenWidth.toFloat() / captured.screenHeight).coerceIn(0.4f, 2.2f)
    } else {
        0.5f
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .aspectRatio(ratio)
            .background(Color(0xFF101318), RoundedCornerShape(12.dp)),
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().aspectRatio(ratio)) {
            val grid = Color.White.copy(alpha = 0.10f)
            for (i in 1..3) {
                drawLine(
                    grid,
                    Offset(size.width * i / 4f, 0f),
                    Offset(size.width * i / 4f, size.height),
                    strokeWidth = 1f,
                )
                drawLine(
                    grid,
                    Offset(0f, size.height * i / 4f),
                    Offset(size.width, size.height * i / 4f),
                    strokeWidth = 1f,
                )
            }
            for (stroke in TimelineEditor.strokes(captured.points)) {
                val colour = diagnosticColour(stroke.fingerId)
                val path = androidx.compose.ui.graphics.Path()
                stroke.points.forEachIndexed { index, point ->
                    val x = point.x.coerceIn(0f, 1f) * size.width
                    val y = point.y.coerceIn(0f, 1f) * size.height
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, colour, style = DrawStroke(width = 4f))
                val down = stroke.downPoint
                drawCircle(
                    colour,
                    radius = 8f,
                    center = Offset(
                        down.x.coerceIn(0f, 1f) * size.width,
                        down.y.coerceIn(0f, 1f) * size.height,
                    ),
                )
            }
        }
    }
    Text(
        text = "The dot is the first touch-down; the line is where the reader says your finger went.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp),
    )
}

private fun diagnosticColour(fingerId: Int): Color {
    val palette = listOf(
        Color(0xFF64B5F6),
        Color(0xFFFFB74D),
        Color(0xFF81C784),
        Color(0xFFE57373),
        Color(0xFFBA68C8),
    )
    return palette[((fingerId % palette.size) + palette.size) % palette.size]
}
