package com.gamecore.ui.actions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gamecore.actions.ActionsController
import com.gamecore.actions.data.ActionSequenceSummary
import com.gamecore.actions.data.ActionsRepository
import com.gamecore.actions.model.ActionProfile
import com.gamecore.actions.model.ActionTrigger
import com.gamecore.actions.model.VolumeAction
import com.gamecore.core.common.IoDispatcher
import com.gamecore.ui.Destination
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the trigger editor renders. */
data class ActionsTriggersState(
    val profile: ActionProfile? = null,
    val triggers: List<ActionTrigger> = emptyList(),
    val sequences: List<ActionSequenceSummary> = emptyList(),
    val loading: Boolean = true,
    val missing: Boolean = false,
    val dirty: Boolean = false,
    val saving: Boolean = false,
    val message: String? = null,
)

/**
 * The ten floating triggers of one game profile, plus that profile's volume-key bindings.
 *
 * The profile is loaded by id from the route rather than taken from the foreground-game state: the user
 * is necessarily looking at GameCore while editing, and GameCore is not the game the triggers belong to.
 * The draft is local until Save so a half-finished edit cannot move a live button under the player's
 * thumb; the overlay only sees the new list once the repository write succeeds.
 */
@HiltViewModel
class ActionsTriggersViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repository: ActionsRepository,
    private val controller: ActionsController,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    private val profileId: Long = savedState.get<Long>(Destination.ARG_ID)
        ?: savedState.get<String>(Destination.ARG_ID)?.toLongOrNull()
        ?: 0L

    private val _state = MutableStateFlow(ActionsTriggersState())
    val state: StateFlow<ActionsTriggersState> = _state

    init {
        viewModelScope.launch {
            val profile = withContext(io) { repository.profile(profileId) }
            if (profile == null) {
                _state.value = ActionsTriggersState(loading = false, missing = true)
                return@launch
            }
            val existing = withContext(io) { repository.triggers(profileId).first() }
            _state.value = ActionsTriggersState(
                profile = profile,
                triggers = ensureSlots(existing, profileId),
                loading = false,
            )
        }
        viewModelScope.launch {
            repository.sequences(profileId).collect { sequences ->
                _state.value = _state.value.copy(sequences = sequences)
            }
        }
    }

    fun setSequence(slot: Int, sequenceId: Long?) = edit(slot) {
        it.copy(sequenceId = sequenceId)
    }

    fun setLabel(slot: Int, label: String) = edit(slot) {
        it.copy(label = label.take(24))
    }

    fun setSize(slot: Int, sizeDp: Int) = edit(slot) {
        it.copy(sizeDp = sizeDp.coerceIn(32, 96))
    }

    fun setOpacity(slot: Int, percent: Int) = edit(slot) {
        it.copy(opacityPercent = percent.coerceIn(20, 100))
    }

    fun setVisible(slot: Int, visible: Boolean) = edit(slot) {
        it.copy(visible = visible)
    }

    fun resetPosition(slot: Int) = edit(slot) {
        val (x, y) = defaultPosition(slot)
        it.copy(xFraction = x, yFraction = y)
    }

    fun resetAllPositions() {
        val current = _state.value
        _state.value = current.copy(
            triggers = current.triggers.map {
                val (x, y) = defaultPosition(it.slot)
                it.copy(xFraction = x, yFraction = y)
            },
            dirty = true,
        )
    }

    fun setVolumeUp(action: VolumeAction) = editProfile {
        it.copy(
            volumeUp = action,
            volumeUpSequenceId = if (action == VolumeAction.PLAY_SEQUENCE) {
                it.volumeUpSequenceId ?: _state.value.sequences.firstOrNull()?.id
            } else {
                null
            },
        )
    }

    fun setVolumeDown(action: VolumeAction) = editProfile {
        it.copy(
            volumeDown = action,
            volumeDownSequenceId = if (action == VolumeAction.PLAY_SEQUENCE) {
                it.volumeDownSequenceId ?: _state.value.sequences.firstOrNull()?.id
            } else {
                null
            },
        )
    }

    fun setVolumeUpSequence(id: Long?) = editProfile { it.copy(volumeUpSequenceId = id) }

    fun setVolumeDownSequence(id: Long?) = editProfile { it.copy(volumeDownSequenceId = id) }

    fun save() {
        val current = _state.value
        val profile = current.profile ?: return
        if (profile.volumeUp == VolumeAction.PLAY_SEQUENCE && profile.volumeUpSequenceId == null) {
            _state.value = current.copy(
                message = "Volume Up is set to play a sequence, but no sequence is chosen.",
            )
            return
        }
        if (profile.volumeDown == VolumeAction.PLAY_SEQUENCE && profile.volumeDownSequenceId == null) {
            _state.value = current.copy(
                message = "Volume Down is set to play a sequence, but no sequence is chosen.",
            )
            return
        }
        viewModelScope.launch {
            _state.value = _state.value.copy(saving = true, message = null)
            val triggersSaved = controller.saveTriggers(profile.id, current.triggers)
            if (triggersSaved.isFailure) {
                _state.value = _state.value.copy(
                    saving = false,
                    message = triggersSaved.exceptionOrNull()?.message
                        ?: "The triggers could not be saved.",
                )
                return@launch
            }
            repository.saveProfile(profile).fold(
                onSuccess = {
                    controller.refreshGameContext()
                    _state.value = _state.value.copy(
                        saving = false,
                        dirty = false,
                        message = "Saved. The overlay follows this list while the game is in front.",
                    )
                },
                onFailure = {
                    _state.value = _state.value.copy(
                        saving = false,
                        message = it.message ?: "The volume keys could not be saved.",
                    )
                },
            )
        }
    }

    fun clearMessage() {
        _state.value = _state.value.copy(message = null)
    }

    private fun edit(slot: Int, transform: (ActionTrigger) -> ActionTrigger) {
        val current = _state.value
        _state.value = current.copy(
            triggers = current.triggers.map { if (it.slot == slot) transform(it) else it },
            dirty = true,
        )
    }

    private fun editProfile(transform: (ActionProfile) -> ActionProfile) {
        val current = _state.value
        val profile = current.profile ?: return
        _state.value = current.copy(profile = transform(profile), dirty = true)
    }

    private fun ensureSlots(existing: List<ActionTrigger>, profileId: Long): List<ActionTrigger> {
        val bySlot = existing.associateBy { it.slot }
        return (0 until ActionTrigger.MAX_SLOTS).map { slot ->
            bySlot[slot] ?: ActionTrigger(
                profileId = profileId,
                slot = slot,
                sequenceId = null,
                label = "T${slot + 1}",
                xFraction = defaultPosition(slot).first,
                yFraction = defaultPosition(slot).second,
                visible = true,
            )
        }
    }

    /** Two columns down the sides, clear of the middle where a game's own controls usually sit. */
    private fun defaultPosition(slot: Int): Pair<Float, Float> {
        val column = slot % 2
        val row = slot / 2
        val x = if (column == 0) 0.08f else 0.78f
        val y = (0.24f + row * 0.13f).coerceAtMost(0.86f)
        return x to y
    }
}
