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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gamecore.actions.data.ActionSequenceSummary
import com.gamecore.actions.edit.Stroke
import com.gamecore.actions.model.ActionSequence
import com.gamecore.actions.model.RecordedPoint
import com.gamecore.actions.model.RepeatMode
import com.gamecore.actions.model.TouchPhase
import com.gamecore.ui.components.ChoiceRow
import com.gamecore.ui.components.ConfirmDialog
import com.gamecore.ui.components.KeyValueRow
import com.gamecore.ui.components.NoteBanner
import com.gamecore.ui.components.PlainCard
import com.gamecore.ui.components.ScreenBottomPadding
import com.gamecore.ui.components.ScreenHeader
import com.gamecore.ui.components.ScreenPadding
import com.gamecore.ui.components.SectionCard
import com.gamecore.ui.components.SectionGap
import com.gamecore.ui.components.SliderRow
import com.gamecore.ui.components.StatusChip
import com.gamecore.ui.components.StepperRow
import com.gamecore.ui.components.SwitchRow
import com.gamecore.ui.components.TextFieldRow
import com.gamecore.ui.components.Tone
import com.gamecore.ui.theme.StatusColor
import kotlin.math.roundToInt

/**
 * The timeline editor.
 *
 * Three things are deliberately shown at once, because each answers a question the other two cannot:
 * the path map answers *where* the gesture went, the stroke list answers *when* each part happened and
 * is the only place a stroke can be deleted or moved, and the settings card answers *how many times* and
 * *where* it is allowed to run. A preview is the real playback engine injecting the draft, not a drawn
 * animation, so what the user sees is what the game will receive.
 */
@Composable
fun ActionsEditorScreen(
    onBack: () -> Unit,
    viewModel: ActionsEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmBack by remember { mutableStateOf(false) }

    val leave: () -> Unit = {
        if (state.dirty) confirmBack = true else onBack()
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
                title = "Timeline",
                subtitle = state.sequence?.name,
                onBack = leave,
                icon = Icons.Filled.Timeline,
                action = {
                    if (state.sequence != null) {
                        TextButton(onClick = { confirmDelete = true }) { Text("Delete") }
                    }
                },
            )
        }

        if (state.loading) {
            item { Text("Loading the sequence…") }
            return@LazyColumn
        }
        if (state.missing) {
            item {
                NoteBanner(
                    text = "This sequence no longer exists. It may have been deleted from the library.",
                    tone = Tone.Warning,
                )
            }
            item {
                OutlinedButton(onClick = onBack) { Text("Back to the library") }
            }
            return@LazyColumn
        }

        val sequence = state.sequence ?: return@LazyColumn

        state.message?.let { text ->
            item {
                NoteBanner(
                    text = text,
                    tone = Tone.Accent,
                    action = {
                        if (state.previewWaiting) {
                            TextButton(onClick = viewModel::stopPreview) { Text("Cancel preview") }
                        } else {
                            TextButton(onClick = viewModel::clearMessage) { Text("Dismiss") }
                        }
                    },
                )
            }
        }

        if (state.problems.isNotEmpty()) {
            item {
                NoteBanner(
                    text = buildString {
                        append("This sequence has ")
                        append(state.problems.size)
                        append(" problem")
                        if (state.problems.size != 1) append('s')
                        append(": ")
                        append(state.problems.take(3).joinToString(" "))
                        if (state.problems.size > 3) append(" …")
                    },
                    tone = Tone.Warning,
                )
            }
        }

        item {
            OverviewCard(
                sequence = sequence,
                playback = playback,
                dirty = state.dirty,
                saving = state.saving,
                onName = viewModel::setName,
                onScale = viewModel::scaleTimes,
                onPreview = viewModel::playPreview,
                onStop = viewModel::stopPreview,
            )
        }

        item {
            PathCard(sequence = sequence, playbackElapsedMs = playback.elapsedMs)
        }

        item {
            PlaybackSettingsCard(
                sequence = sequence,
                onRepeatMode = viewModel::setRepeatMode,
                onRepeatCount = viewModel::setRepeatCount,
                onRepeatDelay = viewModel::setRepeatDelay,
                onRequireForeground = viewModel::setRequireForeground,
                onStopAtEvent = viewModel::setStopAtEvent,
            )
        }

        item {
            ChainCard(
                sequence = sequence,
                library = state.library,
                onAdd = viewModel::addChainLink,
                onRemove = viewModel::removeChainLink,
                onMove = viewModel::moveChainLink,
            )
        }

        item {
            StrokesCard(
                sequence = sequence,
                onShift = viewModel::shiftStroke,
                onNudge = viewModel::nudgeStroke,
                onDeleteStroke = viewModel::deleteStroke,
                onDeleteFinger = viewModel::deleteFinger,
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = viewModel::save,
                    enabled = state.dirty && !state.saving,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (state.saving) "Saving…" else "Save")
                }
                OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) {
                    Text("Done")
                }
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete this sequence?",
            message = "The recording is removed from this device. This cannot be undone.",
            confirmLabel = "Delete",
            onConfirm = {
                confirmDelete = false
                viewModel.delete()
            },
            onDismiss = { confirmDelete = false },
        )
    }

    if (confirmBack) {
        ConfirmDialog(
            title = "Discard unsaved changes?",
            message = "Edits since the last save are lost. The stored sequence is unchanged.",
            confirmLabel = "Discard",
            onConfirm = {
                confirmBack = false
                onBack()
            },
            onDismiss = { confirmBack = false },
        )
    }

    if (state.deleted) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onBack() }
    }
}

@Composable
private fun OverviewCard(
    sequence: ActionSequence,
    playback: com.gamecore.actions.model.PlaybackState,
    dirty: Boolean,
    saving: Boolean,
    onName: (String) -> Unit,
    onScale: (Float) -> Unit,
    onPreview: () -> Unit,
    onStop: () -> Unit,
) {
    SectionCard(title = "Overview", icon = Icons.Filled.Timeline) {
        TextFieldRow(
            label = "Name",
            value = sequence.name,
            onValueChange = onName,
            placeholder = "Sequence name",
        )
        KeyValueRow("Points", sequence.pointCount().toString())
        KeyValueRow("Fingers", sequence.fingerIds.size.toString())
        KeyValueRow("Peak simultaneous", sequence.maximumSimultaneousPointers.toString())
        KeyValueRow("Duration", formatDuration(sequence.durationUs))
        KeyValueRow("Recorded on", "${sequence.screenWidth}×${sequence.screenHeight}")
        KeyValueRow("Game", sequence.packageName ?: "Any app")
        KeyValueRow(
            "Saved",
            if (dirty) "Unsaved changes" else "Up to date",
            if (dirty) Tone.Warning else Tone.Muted,
        )
        Text(
            text = "Re-time every stroke",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onScale(0.5f) }, modifier = Modifier.weight(1f)) {
                Text("2× faster")
            }
            OutlinedButton(onClick = { onScale(2f) }, modifier = Modifier.weight(1f)) {
                Text("2× slower")
            }
        }
        Spacer(Modifier.size(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onPreview,
                enabled = !playback.isActive && sequence.points.isNotEmpty(),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Play preview")
            }
            OutlinedButton(
                onClick = onStop,
                enabled = playback.isActive,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Stop")
            }
        }
        Text(
            text = "Preview injects the draft exactly as playback will, so it waits up to 15 seconds " +
                "for the recorded game to come to the front. Press it, then switch to the game; " +
                "GameCore will not inject into itself.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
        if (playback.isActive) {
            Spacer(Modifier.size(8.dp))
            StatusChip(
                text = "${playback.status.name.lowercase().replaceFirstChar { it.uppercase() }} · " +
                    "${playback.step}/${playback.totalSteps}",
                status = StatusColor.Info,
            )
        }
    }
}

@Composable
private fun PathCard(
    sequence: ActionSequence,
    playbackElapsedMs: Long,
) {
    val strokes = remember(sequence.points) {
        com.gamecore.actions.edit.TimelineEditor.strokes(sequence.points)
    }
    val fingers = remember(strokes) { strokes.map { it.fingerId }.distinct().sorted() }
    val ratio = remember(sequence.screenWidth, sequence.screenHeight) {
        if (sequence.screenWidth > 0 && sequence.screenHeight > 0) {
            (sequence.screenWidth.toFloat() / sequence.screenHeight).coerceIn(0.4f, 2.2f)
        } else {
            0.5f
        }
    }
    val playhead = remember(playbackElapsedMs, sequence.points) {
        sequence.points.lastOrNull { it.timeUs <= playbackElapsedMs * 1000L }
    }

    SectionCard(title = "Path", subtitle = "Where the recorded fingers went") {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .background(Color(0xFF101318), RoundedCornerShape(12.dp)),
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().aspectRatio(ratio)) {
                // A faint quarter grid, so a coordinate can be judged rather than guessed at.
                val grid = Color.White.copy(alpha = 0.08f)
                for (i in 1..3) {
                    val x = size.width * i / 4f
                    val y = size.height * i / 4f
                    drawLine(grid, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                }
                for (stroke in strokes) {
                    val colour = fingerColour(stroke.fingerId)
                    val path = Path()
                    stroke.points.forEachIndexed { index, point ->
                        val x = point.x.coerceIn(0f, 1f) * size.width
                        val y = point.y.coerceIn(0f, 1f) * size.height
                        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, colour.copy(alpha = 0.75f), style = DrawStroke(width = 3f))
                    val down = stroke.downPoint
                    drawCircle(
                        color = colour,
                        radius = 7f,
                        center = Offset(
                            down.x.coerceIn(0f, 1f) * size.width,
                            down.y.coerceIn(0f, 1f) * size.height,
                        ),
                    )
                }
                playhead?.let { point ->
                    drawCircle(
                        color = Color.White,
                        radius = 9f,
                        center = Offset(
                            point.x.coerceIn(0f, 1f) * size.width,
                            point.y.coerceIn(0f, 1f) * size.height,
                        ),
                        style = DrawStroke(width = 3f),
                    )
                }
            }
        }
        if (fingers.isNotEmpty()) {
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                fingers.take(6).forEach { finger ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(fingerColour(finger), RoundedCornerShape(50)),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "F$finger",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Text(
            text = "Down points are filled; the white ring is the sample being injected right now.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun PlaybackSettingsCard(
    sequence: ActionSequence,
    onRepeatMode: (RepeatMode) -> Unit,
    onRepeatCount: (Int) -> Unit,
    onRepeatDelay: (Long) -> Unit,
    onRequireForeground: (Boolean) -> Unit,
    onStopAtEvent: (Int?) -> Unit,
) {
    SectionCard(title = "Playback settings", icon = Icons.Filled.PlayArrow) {
        Text("Repeat", style = MaterialTheme.typography.labelLarge)
        ChoiceRow(
            options = RepeatMode.values().toList(),
            selected = sequence.repeat.mode,
            onSelect = onRepeatMode,
            label = {
                when (it) {
                    RepeatMode.ONCE -> "Once"
                    RepeatMode.COUNT -> "Count"
                    RepeatMode.INFINITE -> "Loop"
                }
            },
        )
        if (sequence.repeat.mode == RepeatMode.COUNT) {
            StepperRow(
                title = "Repeats",
                valueLabel = sequence.repeat.count.toString(),
                onStep = { onRepeatCount(sequence.repeat.count + it) },
                canDecrease = sequence.repeat.count > 1,
                canIncrease = sequence.repeat.count < 999,
                description = "How many times the whole sequence plays.",
            )
        }
        if (sequence.repeat.mode != RepeatMode.ONCE) {
            StepperRow(
                title = "Delay between plays",
                valueLabel = "${sequence.repeat.delayMs} ms",
                onStep = { onRepeatDelay(sequence.repeat.delayMs + it * 100L) },
                canDecrease = sequence.repeat.delayMs > 0L,
                canIncrease = sequence.repeat.delayMs < 60_000L,
            )
        }
        SwitchRow(
            title = "Only play in the recorded game",
            checked = sequence.requireForegroundGame,
            onCheckedChange = onRequireForeground,
            description = "Refuse to inject when another app, including GameCore itself, is in front.",
        )
        if (sequence.points.isNotEmpty()) {
            val stop = sequence.stopAtEvent
            SliderRow(
                title = "Stop after point",
                value = (stop ?: (sequence.points.size - 1)).coerceIn(0, sequence.points.size - 1),
                range = 0..(sequence.points.size - 1).coerceAtLeast(0),
                onValueChange = { onStopAtEvent(if (it >= sequence.points.size - 1) null else it) },
                valueLabel = if (stop == null) {
                    "Whole sequence"
                } else {
                    "${stop + 1} of ${sequence.points.size}"
                },
                description = "A partial sequence is useful for testing; the cut never leaves a finger held.",
            )
        }
    }
}

@Composable
private fun ChainCard(
    sequence: ActionSequence,
    library: List<ActionSequenceSummary>,
    onAdd: (Long, Long) -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    var adding by remember { mutableStateOf(false) }
    SectionCard(
        title = "Chain",
        subtitle = "Play other sequences after this one",
        icon = Icons.Filled.Add,
        action = {
            IconButton(onClick = { adding = true }, enabled = sequence.chain.size < 16) {
                Icon(Icons.Filled.Add, contentDescription = "Add a chain link")
            }
            DropdownMenu(expanded = adding, onDismissRequest = { adding = false }) {
                val choices = library.filter { it.id != sequence.id }
                if (choices.isEmpty()) {
                    DropdownMenuItem(
                        text = { Text("No other sequences yet") },
                        onClick = { adding = false },
                        enabled = false,
                    )
                }
                choices.forEach { choice ->
                    DropdownMenuItem(
                        text = { Text(choice.name) },
                        onClick = {
                            adding = false
                            onAdd(choice.id, 500L)
                        },
                    )
                }
            }
        },
    ) {
        if (sequence.chain.isEmpty()) {
            Text(
                text = "No chain. This sequence plays alone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            sequence.chain.forEachIndexed { index, link ->
                val name = library.firstOrNull { it.id == link.sequenceId }?.name
                    ?: "Sequence ${link.sequenceId}"
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${index + 1}. $name · ${link.delayMs} ms",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(
                        onClick = { onMove(index, -1) },
                        enabled = index > 0,
                    ) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = "Move up")
                    }
                    IconButton(
                        onClick = { onMove(index, 1) },
                        enabled = index < sequence.chain.lastIndex,
                    ) {
                        Icon(Icons.Filled.ArrowDownward, contentDescription = "Move down")
                    }
                    IconButton(onClick = { onRemove(index) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove chain link")
                    }
                }
            }
        }
        Text(
            text = "A chain follows its links once, in order, and never recurses. The delay is " +
                "measured from the end of the previous sequence.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun StrokesCard(
    sequence: ActionSequence,
    onShift: (Int, Long, Long) -> Unit,
    onNudge: (Int, Long, Float, Float) -> Unit,
    onDeleteStroke: (Int, Long) -> Unit,
    onDeleteFinger: (Int) -> Unit,
) {
    val strokes = remember(sequence.points) {
        com.gamecore.actions.edit.TimelineEditor.strokes(sequence.points)
    }
    val shown = strokes.take(MAX_SHOWN_STROKES)
    SectionCard(
        title = "Strokes",
        subtitle = "${strokes.size} across ${sequence.fingerIds.size} finger(s)",
        icon = Icons.Filled.Timeline,
    ) {
        if (strokes.isEmpty()) {
            Text(
                text = "No complete strokes. A recording needs a touch-down before it can be replayed.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        shown.forEachIndexed { index, stroke ->
            StrokeRow(
                stroke = stroke,
                ordinal = index + 1,
                onShift = onShift,
                onNudge = onNudge,
                onDelete = onDeleteStroke,
            )
        }
        if (strokes.size > shown.size) {
            Text(
                text = "Showing ${shown.size} of ${strokes.size} strokes. Deleting a finger removes its " +
                    "whole track.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (sequence.fingerIds.size > 1) {
            Text(
                text = "Delete a whole finger",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sequence.fingerIds.forEach { finger ->
                    OutlinedButton(onClick = { onDeleteFinger(finger) }) {
                        Text("Finger $finger")
                    }
                }
            }
        }
    }
}

@Composable
private fun StrokeRow(
    stroke: Stroke,
    ordinal: Int,
    onShift: (Int, Long, Long) -> Unit,
    onNudge: (Int, Long, Float, Float) -> Unit,
    onDelete: (Int, Long) -> Unit,
) {
    PlainCard(contentPadding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(fingerColour(stroke.fingerId), RoundedCornerShape(50)),
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Stroke $ordinal · finger ${stroke.fingerId}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "${formatTime(stroke.startUs)} → ${formatTime(stroke.endUs)} · " +
                        "${stroke.points.size} samples" +
                        if (!stroke.isComplete) " · not lifted" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (stroke.isComplete) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }
            IconButton(onClick = { onDelete(stroke.fingerId, stroke.startUs) }) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete stroke $ordinal")
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text("Time", style = MaterialTheme.typography.labelSmall)
            IconButton(onClick = { onShift(stroke.fingerId, stroke.startUs, -100_000L) }) {
                Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "100 ms earlier")
            }
            IconButton(onClick = { onShift(stroke.fingerId, stroke.startUs, 100_000L) }) {
                Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "100 ms later")
            }
            Spacer(Modifier.width(10.dp))
            Text("Move", style = MaterialTheme.typography.labelSmall)
            IconButton(onClick = { onNudge(stroke.fingerId, stroke.startUs, 0f, -0.005f) }) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up")
            }
            IconButton(onClick = { onNudge(stroke.fingerId, stroke.startUs, 0f, 0.005f) }) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down")
            }
            IconButton(onClick = { onNudge(stroke.fingerId, stroke.startUs, -0.005f, 0f) }) {
                Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Move left")
            }
            IconButton(onClick = { onNudge(stroke.fingerId, stroke.startUs, 0.005f, 0f) }) {
                Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Move right")
            }
        }
    }
}

private fun ActionSequence.pointCount(): Int = points.size

private fun formatTime(timeUs: Long): String {
    val ms = timeUs / 1000L
    return if (ms < 60_000L) {
        "%d.%03d s".format(ms / 1000L, ms % 1000L)
    } else {
        "%d:%02d.%03d".format(ms / 60_000L, (ms / 1000L) % 60L, ms % 1000L)
    }
}

private fun fingerColour(fingerId: Int): Color {
    val palette = listOf(
        Color(0xFF64B5F6),
        Color(0xFFFFB74D),
        Color(0xFF81C784),
        Color(0xFFE57373),
        Color(0xFFBA68C8),
        Color(0xFF4DD0E1),
        Color(0xFFFFF176),
        Color(0xFFA1887F),
        Color(0xFFF06292),
        Color(0xFF90A4AE),
    )
    return palette[((fingerId % palette.size) + palette.size) % palette.size]
}

private const val MAX_SHOWN_STROKES = 80
