package com.gamecore.ui.actions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gamecore.actions.data.ActionSequenceSummary
import com.gamecore.actions.model.ActionTrigger
import com.gamecore.actions.model.VolumeAction
import com.gamecore.ui.components.ChoiceRow
import com.gamecore.ui.components.NoteBanner
import com.gamecore.ui.components.ScreenBottomPadding
import com.gamecore.ui.components.ScreenHeader
import com.gamecore.ui.components.ScreenPadding
import com.gamecore.ui.components.SectionCard
import com.gamecore.ui.components.SectionGap
import com.gamecore.ui.components.SliderRow
import com.gamecore.ui.components.SwitchRow
import com.gamecore.ui.components.TextFieldRow
import com.gamecore.ui.components.Tone

/**
 * The ten floating triggers and the volume keys of one game profile.
 *
 * This is the *binding* editor. Positions are not typed here because a position is a place on a game, and
 * the only way to choose one honestly is to drag the button over that game; the editor offers a reset to
 * a sensible default and says that dragging is how a trigger is placed. The live overlay follows the
 * saved list, so a binding changed here reaches the button on the next emission.
 */
@Composable
fun ActionsTriggersScreen(
    onBack: () -> Unit,
    viewModel: ActionsTriggersViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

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
                title = "Triggers",
                subtitle = state.profile?.name,
                onBack = onBack,
                icon = Icons.Filled.Tune,
            )
        }

        if (state.loading) {
            item { Text("Loading the profile…") }
            return@LazyColumn
        }
        if (state.missing) {
            item {
                NoteBanner(
                    text = "This game profile no longer exists. Record a sequence in the game to " +
                        "create one again.",
                    tone = Tone.Warning,
                )
            }
            return@LazyColumn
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
            NoteBanner(
                text = "Drag a trigger over the game to place it. Only visible triggers with a bound " +
                    "sequence are drawn; an unbound trigger is not a button that does nothing.",
                tone = Tone.Muted,
                icon = Icons.Filled.Info,
            )
        }

        if (state.sequences.isEmpty()) {
            item {
                NoteBanner(
                    text = "This profile has no sequences yet. Record one in the game, then come back " +
                        "to bind it to a trigger.",
                    tone = Tone.Warning,
                )
            }
        }

        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Trigger positions",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = viewModel::resetAllPositions) { Text("Reset all") }
            }
        }

        items((0 until ActionTrigger.MAX_SLOTS).toList(), key = { it }) { slot ->
            val trigger = state.triggers.firstOrNull { it.slot == slot }
            if (trigger != null) {
                TriggerCard(
                    trigger = trigger,
                    sequences = state.sequences,
                    onSequence = { viewModel.setSequence(slot, it) },
                    onLabel = { viewModel.setLabel(slot, it) },
                    onSize = { viewModel.setSize(slot, it) },
                    onOpacity = { viewModel.setOpacity(slot, it) },
                    onVisible = { viewModel.setVisible(slot, it) },
                    onResetPosition = { viewModel.resetPosition(slot) },
                )
            }
        }

        item {
            val profile = state.profile
            if (profile != null) {
                VolumeKeysCard(
                    profile = profile,
                    sequences = state.sequences,
                    onUp = viewModel::setVolumeUp,
                    onDown = viewModel::setVolumeDown,
                    onUpSequence = viewModel::setVolumeUpSequence,
                    onDownSequence = viewModel::setVolumeDownSequence,
                )
            }
        }

        item {
            Button(
                onClick = viewModel::save,
                enabled = state.dirty && !state.saving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (state.saving) "Saving…" else "Save triggers and keys")
            }
        }
    }
}

@Composable
private fun TriggerCard(
    trigger: ActionTrigger,
    sequences: List<ActionSequenceSummary>,
    onSequence: (Long?) -> Unit,
    onLabel: (String) -> Unit,
    onSize: (Int) -> Unit,
    onOpacity: (Int) -> Unit,
    onVisible: (Boolean) -> Unit,
    onResetPosition: () -> Unit,
) {
    SectionCard(
        title = "Trigger ${trigger.slot + 1}",
        subtitle = if (trigger.sequenceId == null) "Unbound" else "Bound",
        icon = Icons.Filled.Tune,
    ) {
        SequencePicker(
            label = "Plays",
            sequences = sequences,
            selectedId = trigger.sequenceId,
            onSelect = onSequence,
        )
        TextFieldRow(
            label = "Label",
            value = trigger.label,
            onValueChange = onLabel,
            placeholder = "T${trigger.slot + 1}",
            description = "Shown in full to TalkBack; the button draws an abbreviation.",
        )
        SliderRow(
            title = "Size",
            value = trigger.sizeDp,
            range = 32..96,
            onValueChange = onSize,
            valueLabel = "${trigger.sizeDp} dp",
        )
        SliderRow(
            title = "Opacity",
            value = trigger.opacityPercent,
            range = 20..100,
            onValueChange = onOpacity,
            valueLabel = "${trigger.opacityPercent}%",
        )
        SwitchRow(
            title = "Show over the game",
            checked = trigger.visible,
            onCheckedChange = onVisible,
            description = "Hidden triggers keep their binding and position.",
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Position ${(trigger.xFraction * 100).toInt()}%, " +
                    "${(trigger.yFraction * 100).toInt()}%",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onResetPosition) { Text("Reset position") }
        }
    }
}

@Composable
private fun VolumeKeysCard(
    profile: com.gamecore.actions.model.ActionProfile,
    sequences: List<ActionSequenceSummary>,
    onUp: (VolumeAction) -> Unit,
    onDown: (VolumeAction) -> Unit,
    onUpSequence: (Long?) -> Unit,
    onDownSequence: (Long?) -> Unit,
) {
    SectionCard(title = "Volume keys", subtitle = "While this game is in front", icon = Icons.Filled.Tune) {
        Text("Volume Up", style = MaterialTheme.typography.labelLarge)
        ChoiceRow(
            options = VolumeAction.values().toList(),
            selected = profile.volumeUp,
            onSelect = onUp,
            label = { it.label },
            perRow = 2,
        )
        if (profile.volumeUp == VolumeAction.PLAY_SEQUENCE) {
            SequencePicker(
                label = "Volume Up plays",
                sequences = sequences,
                selectedId = profile.volumeUpSequenceId,
                onSelect = onUpSequence,
            )
        }
        Spacer(Modifier.size(12.dp))
        Text("Volume Down", style = MaterialTheme.typography.labelLarge)
        ChoiceRow(
            options = VolumeAction.values().toList(),
            selected = profile.volumeDown,
            onSelect = onDown,
            label = { it.label },
            perRow = 2,
        )
        if (profile.volumeDown == VolumeAction.PLAY_SEQUENCE) {
            SequencePicker(
                label = "Volume Down plays",
                sequences = sequences,
                selectedId = profile.volumeDownSequenceId,
                onSelect = onDownSequence,
            )
        }
        NoteBanner(
            text = "A game's own point trigger claims its key first, then Actions, then GameCore's " +
                "app-wide Quick Trigger. Binding a key here does not change what it does in other apps.",
            tone = Tone.Muted,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun SequencePicker(
    label: String,
    sequences: List<ActionSequenceSummary>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val selectedName = sequences.firstOrNull { it.id == selectedId }?.name ?: "None"
    Column(modifier = Modifier.padding(top = 8.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.size(4.dp))
        Box {
            OutlinedButton(
                onClick = { open = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = selectedName,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(
                    text = { Text("None") },
                    onClick = {
                        open = false
                        onSelect(null)
                    },
                )
                sequences.forEach { sequence ->
                    DropdownMenuItem(
                        text = { Text(sequence.name) },
                        onClick = {
                            open = false
                            onSelect(sequence.id)
                        },
                    )
                }
            }
        }
    }
}
