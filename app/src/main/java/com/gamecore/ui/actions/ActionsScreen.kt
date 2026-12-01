package com.gamecore.ui.actions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gamecore.actions.data.ActionSequenceSummary
import com.gamecore.actions.model.ActionProfile
import com.gamecore.actions.model.RecorderStatus
import com.gamecore.ui.components.ActionRow
import com.gamecore.ui.components.ChoiceChip
import com.gamecore.ui.components.ConfirmDialog
import com.gamecore.ui.components.KeyValueRow
import com.gamecore.ui.components.NoteBanner
import com.gamecore.ui.components.PlainCard
import com.gamecore.ui.components.ScreenBottomPadding
import com.gamecore.ui.components.ScreenHeader
import com.gamecore.ui.components.ScreenPadding
import com.gamecore.ui.components.SectionCard
import com.gamecore.ui.components.SectionGap
import com.gamecore.ui.components.StatusChip
import com.gamecore.ui.components.TextFieldRow
import com.gamecore.ui.components.Tone
import com.gamecore.ui.theme.StatusColor

/**
 * Actions' front door: what this device can do, what has been recorded, and the controls that start and
 * stop a session.
 *
 * The capability card is first and is not a decoration. Recording needs Shizuku because only a shell can
 * read a touchscreen's event node; playback can fall back to accessibility for one finger. Those are
 * different promises and the screen states both before offering a button, rather than letting a user
 * discover the difference by watching a multi-finger sequence play as a series of taps.
 */
@Composable
fun ActionsScreen(
    onBack: () -> Unit,
    onOpenEditor: (Long) -> Unit,
    onOpenMonitor: () -> Unit,
    onOpenTriggers: (Long) -> Unit,
    onOpenDiagnostics: () -> Unit,
    viewModel: ActionsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableLongStateOf(0L) }
    var pendingRename by remember { mutableStateOf<ActionSequenceSummary?>(null) }
    var renameText by remember { mutableStateOf("") }
    var exportId by remember { mutableLongStateOf(0L) }
    var menuFor by remember { mutableLongStateOf(0L) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importSequence(uri)
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null && exportId != 0L) viewModel.exportSequence(exportId, uri)
        exportId = 0L
    }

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
                title = "Actions",
                subtitle = "Record touches in a game and replay them",
                onBack = onBack,
                icon = Icons.Filled.Gesture,
            )
        }

        item {
            NoteBanner(
                text = "Automating a game can break its terms of service and its anti-cheat. Use " +
                    "Actions only in games and modes where automation is allowed. GameCore cannot " +
                    "tell whether a game permits it.",
                tone = Tone.Warning,
                icon = Icons.Filled.Info,
            )
        }

        state.message?.let { text ->
            item {
                NoteBanner(
                    text = text,
                    tone = Tone.Accent,
                    action = {
                        TextButton(onClick = viewModel::clearMessage) { Text("Dismiss") }
                    },
                )
            }
        }

        item {
            CapabilityCard(
                state = state,
                onRefresh = viewModel::refresh,
                onOpenDiagnostics = onOpenDiagnostics,
            )
        }

        item {
            RecordingCard(
                state = state,
                onStart = viewModel::startRecording,
                onStop = viewModel::stopRecording,
                onDiscard = viewModel::discardRecording,
                onPause = viewModel::pauseRecording,
                onResume = viewModel::resumeRecording,
                onOpenDiagnostics = onOpenDiagnostics,
            )
        }

        if (state.core.playback.isActive) {
            item {
                PlaybackCard(
                    state = state,
                    onPause = viewModel::pausePlayback,
                    onResume = viewModel::resumePlayback,
                    onStop = viewModel::stopPlayback,
                    onOpenMonitor = onOpenMonitor,
                )
            }
        }

        item {
            LibraryHeader(
                state = state,
                onSelectProfile = viewModel::selectProfile,
                onImport = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                onOpenTriggers = onOpenTriggers,
            )
        }

        if (state.visibleSequences.isEmpty()) {
            item {
                PlainCard {
                    Text(
                        text = if (state.sequences.isEmpty()) {
                            "No sequences yet. Start a recording while the game is in front, or " +
                                "import a .json sequence someone shared."
                        } else {
                            "This game has no sequences yet. Choose All, or record one while this " +
                                "game is in front."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(state.visibleSequences, key = { it.id }) { sequence ->
                SequenceRow(
                    sequence = sequence,
                    playing = state.core.playback.isActive &&
                        state.core.playback.sequenceId == sequence.id,
                    menuOpen = menuFor == sequence.id,
                    onMenu = { menuFor = if (menuFor == sequence.id) 0L else sequence.id },
                    onDismissMenu = { menuFor = 0L },
                    onPlay = {
                        menuFor = 0L
                        viewModel.play(sequence.id)
                    },
                    onEdit = {
                        menuFor = 0L
                        onOpenEditor(sequence.id)
                    },
                    onRename = {
                        menuFor = 0L
                        renameText = sequence.name
                        pendingRename = sequence
                    },
                    onDuplicate = {
                        menuFor = 0L
                        viewModel.duplicateSequence(sequence.id)
                    },
                    onExport = {
                        menuFor = 0L
                        exportId = sequence.id
                        exportLauncher.launch("${safeFileName(sequence.name)}.json")
                    },
                    onDelete = {
                        menuFor = 0L
                        pendingDelete = sequence.id
                    },
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenDiagnostics, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.BugReport, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Diagnostics")
                }
                OutlinedButton(onClick = onOpenMonitor, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Monitor")
                }
            }
        }
    }

    if (pendingDelete != 0L) {
        ConfirmDialog(
            title = "Delete this sequence?",
            message = "The recording is removed from this device. This cannot be undone.",
            confirmLabel = "Delete",
            onConfirm = {
                viewModel.deleteSequence(pendingDelete)
                pendingDelete = 0L
            },
            onDismiss = { pendingDelete = 0L },
        )
    }

    pendingRename?.let { sequence ->
        AlertDialog(
            onDismissRequest = { pendingRename = null },
            title = { Text("Rename sequence") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("Name") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renameSequence(sequence.id, renameText)
                        pendingRename = null
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRename = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun CapabilityCard(
    state: ActionsHomeState,
    onRefresh: () -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    SectionCard(
        title = "What this device can do",
        icon = Icons.Filled.TouchApp,
        action = {
            IconButton(onClick = onRefresh) {
                Icon(Icons.Filled.Refresh, contentDescription = "Check capabilities again")
            }
        },
    ) {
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
                text = "Recording",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            StatusChip(
                text = if (state.core.shizukuReady) "Shizuku" else "Needs Shizuku",
                status = if (state.core.shizukuReady) StatusColor.Ok else StatusColor.Unavailable,
            )
        }
        Text(
            text = "A recording is read from the touchscreen's kernel stream. Only Shizuku can open " +
                "that stream; an accessibility service cannot see touches inside another app.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.size(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Fallback playback",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            StatusChip(
                text = if (state.core.accessibilityReady) "On" else "Off",
                status = if (state.core.accessibilityReady) StatusColor.Info else StatusColor.Unavailable,
            )
        }
        Text(
            text = state.core.accessibilityDetail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        TextButton(onClick = onOpenDiagnostics, modifier = Modifier.padding(top = 6.dp)) {
            Text("Open capability report")
        }
    }
}

@Composable
private fun RecordingCard(
    state: ActionsHomeState,
    onStart: (String, String?) -> Unit,
    onStop: () -> Unit,
    onDiscard: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    val recorder = state.core.recorder
    var name by remember { mutableStateOf("") }
    var devicePath by remember { mutableStateOf<String?>(null) }

    SectionCard(title = "Record", icon = Icons.Filled.TouchApp) {
        if (recorder.isActive) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusChip(
                    text = when (recorder.status) {
                        RecorderStatus.PAUSED -> "Paused"
                        RecorderStatus.STARTING -> "Starting"
                        else -> "Recording"
                    },
                    status = if (recorder.status == RecorderStatus.PAUSED) {
                        StatusColor.Warm
                    } else {
                        StatusColor.Critical
                    },
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = formatElapsed(recorder.elapsedMs),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            KeyValueRow("Points", recorder.pointCount.toString())
            KeyValueRow("Fingers down", recorder.activeFingers.toString())
            KeyValueRow("Device", recorder.deviceName.ifBlank { "Touchscreen" })
            if (recorder.droppedFrames > 0) {
                KeyValueRow("Dropped frames", recorder.droppedFrames.toString(), Tone.Warning)
            }
            recorder.error?.let {
                NoteBanner(text = it, tone = Tone.Danger)
            }
            ActionRow {
                OutlinedButton(
                    onClick = if (recorder.status == RecorderStatus.PAUSED) onResume else onPause,
                ) {
                    Icon(
                        if (recorder.status == RecorderStatus.PAUSED) {
                            Icons.Filled.PlayArrow
                        } else {
                            Icons.Filled.Pause
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (recorder.status == RecorderStatus.PAUSED) "Resume" else "Pause")
                }
                Button(onClick = onStop) {
                    Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Stop and save")
                }
                TextButton(onClick = onDiscard) { Text("Discard") }
            }
            Text(
                text = "Pause stops capturing new samples but keeps the recording open. Stop saves " +
                    "what was captured; Discard throws it away.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        } else {
            Text(
                text = "The recording captures every finger, its path and its timing. Start it, switch " +
                    "to the game and play; the overlay chip keeps Stop within reach.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(10.dp))
            TextFieldRow(
                label = "Name",
                value = name,
                onValueChange = { name = it },
                placeholder = "Recording name",
                description = "Left blank, the recording is named with the date and time.",
            )
            if (state.devices.isNotEmpty()) {
                Text(
                    text = "Touchscreen",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.devices.forEach { device ->
                        ChoiceChip(
                            text = device.name.ifBlank { device.path },
                            isSelected = (devicePath ?: state.devices.first().path) == device.path,
                            onClick = { devicePath = device.path },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            Spacer(Modifier.size(10.dp))
            if (!state.core.shizukuReady) {
                NoteBanner(
                    text = "Recording needs Shizuku, which is not ready. Playback can still work " +
                        "through the accessibility fallback for single-finger sequences.",
                    tone = Tone.Warning,
                    action = { TextButton(onClick = onOpenDiagnostics) { Text("Fix") } },
                )
                Spacer(Modifier.size(8.dp))
            }
            Button(
                onClick = { onStart(name, devicePath) },
                enabled = state.core.shizukuReady && !state.working && state.devices.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (state.working) "Starting…" else "Start recording")
            }
            if (state.devices.isEmpty()) {
                Text(
                    text = "No touchscreen was found. Open Diagnostics to list input devices and " +
                        "check Shizuku's permission.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun PlaybackCard(
    state: ActionsHomeState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onOpenMonitor: () -> Unit,
) {
    val playback = state.core.playback
    SectionCard(
        title = "Playing",
        icon = Icons.Filled.PlayArrow,
        action = { TextButton(onClick = onOpenMonitor) { Text("Monitor") } },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = playback.sequenceName.ifBlank { "Sequence" },
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            StatusChip(
                text = playback.status.name.lowercase().replaceFirstChar { it.uppercase() },
                status = if (playback.status.name.contains("PAUSE")) {
                    StatusColor.Warm
                } else {
                    StatusColor.Info
                },
            )
        }
        KeyValueRow("Step", "${playback.step} / ${playback.totalSteps}")
        if (playback.totalIterations != 0) {
            KeyValueRow(
                "Iteration",
                if (playback.totalIterations < 0) {
                    "${playback.iteration} (loop)"
                } else {
                    "${playback.iteration} / ${playback.totalIterations}"
                },
            )
        }
        KeyValueRow("Fingers down", playback.activePointers.toString())
        KeyValueRow("Backend", playback.backendLabel.ifBlank { "Not chosen yet" })
        playback.detail?.let {
            NoteBanner(text = it, tone = Tone.Muted)
        }
        playback.error?.let {
            NoteBanner(text = it, tone = Tone.Danger)
        }
        ActionRow {
            OutlinedButton(onClick = if (playback.status.name.contains("PAUSE")) onResume else onPause) {
                Text(if (playback.status.name.contains("PAUSE")) "Resume" else "Pause")
            }
            Button(onClick = onStop) { Text("Stop now") }
        }
    }
}

@Composable
private fun LibraryHeader(
    state: ActionsHomeState,
    onSelectProfile: (Long?) -> Unit,
    onImport: () -> Unit,
    onOpenTriggers: (Long) -> Unit,
) {
    SectionCard(
        title = "Library",
        icon = Icons.Filled.Gesture,
        action = {
            IconButton(onClick = onImport) {
                Icon(Icons.Filled.FileUpload, contentDescription = "Import a sequence file")
            }
        },
    ) {
        if (state.profiles.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip(
                    text = "All",
                    isSelected = state.selectedProfileId == null,
                    onClick = { onSelectProfile(null) },
                    modifier = Modifier.weight(1f),
                )
                state.profiles.take(3).forEach { profile ->
                    ChoiceChip(
                        text = profile.name,
                        isSelected = state.selectedProfileId == profile.id,
                        onClick = { onSelectProfile(profile.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (state.profiles.size > 3) {
                Text(
                    text = "${state.profiles.size - 3} more game profile(s) are listed in Triggers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Spacer(Modifier.size(8.dp))
        }
        val selected = state.selectedProfile
        if (selected != null) {
            OutlinedButton(
                onClick = { onOpenTriggers(selected.id) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Triggers and volume keys for ${selected.name}")
            }
        } else {
            Text(
                text = "Choose a game to edit its floating triggers and volume-key bindings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SequenceRow(
    sequence: ActionSequenceSummary,
    playing: Boolean,
    menuOpen: Boolean,
    onMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    PlainCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sequence.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append(sequence.pointCount).append(" points · ")
                        append(formatDuration(sequence.durationUs))
                        append(" · ")
                        append(sequence.packageName ?: "any app")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (playing) {
                StatusChip(text = "Playing", status = StatusColor.Info)
            }
        }
        ActionRow {
            OutlinedButton(onClick = onPlay, enabled = !playing) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Play")
            }
            OutlinedButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Edit")
            }
            Spacer(Modifier.weight(1f))
            Column {
                IconButton(onClick = onMenu) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "More actions for ${sequence.name}")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = onDismissMenu) {
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        onClick = onRename,
                    )
                    DropdownMenuItem(
                        text = { Text("Duplicate") },
                        onClick = onDuplicate,
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                    )
                    DropdownMenuItem(
                        text = { Text("Export…") },
                        onClick = onExport,
                        leadingIcon = { Icon(Icons.Filled.FileDownload, contentDescription = null) },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        onClick = onDelete,
                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                    )
                }
            }
        }
    }
}

internal fun formatDuration(durationUs: Long): String {
    val ms = (durationUs / 1000L).coerceAtLeast(0L)
    return if (ms < 1000L) {
        "$ms ms"
    } else {
        val seconds = ms / 1000L
        val tenths = (ms % 1000L) / 100L
        if (seconds < 60L) "$seconds.${tenths} s" else "${seconds / 60}m ${seconds % 60}s"
    }
}

internal fun formatElapsed(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L)) / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val tenths = (ms.coerceAtLeast(0L) % 1000L) / 100L
    return if (minutes > 0) "%d:%02d".format(minutes, seconds) else "%d.%d".format(seconds, tenths)
}

private fun safeFileName(name: String): String {
    val cleaned = name.trim().map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '_' }
    return cleaned.joinToString("").take(60).ifBlank { "sequence" }
}
