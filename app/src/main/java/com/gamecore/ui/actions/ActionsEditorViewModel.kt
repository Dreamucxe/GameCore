package com.gamecore.ui.actions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gamecore.actions.ActionsController
import com.gamecore.actions.data.ActionSequenceSummary
import com.gamecore.actions.data.ActionsRepository
import com.gamecore.actions.edit.TimelineEditor
import com.gamecore.actions.model.ActionSequence
import com.gamecore.actions.model.ChainLink
import com.gamecore.actions.model.PlaybackState
import com.gamecore.actions.model.RepeatMode
import com.gamecore.actions.model.RepeatSpec
import com.gamecore.core.common.IoDispatcher
import com.gamecore.ui.Destination
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the timeline editor renders. */
data class ActionsEditorState(
    val sequence: ActionSequence? = null,
    val library: List<ActionSequenceSummary> = emptyList(),
    val loading: Boolean = true,
    val missing: Boolean = false,
    val problems: List<String> = emptyList(),
    val dirty: Boolean = false,
    val saving: Boolean = false,
    val deleted: Boolean = false,
    val message: String? = null,
    /** True while Play preview is waiting for the recorded game to come to the front. */
    val previewWaiting: Boolean = false,
) {
    val strokes get() = sequence?.let { TimelineEditor.strokes(it.points) }.orEmpty()
}

/**
 * The timeline editor's state and its edits.
 *
 * The draft is held here and is never overwritten by a background emission: the library flow is for the
 * chain picker only. Every mutation goes through [apply], which re-derives the duration from the samples
 * and re-runs the validator, so the problems list beside the Save button always describes the sequence
 * the button would save rather than the one that was loaded.
 */
@HiltViewModel
class ActionsEditorViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repository: ActionsRepository,
    private val controller: ActionsController,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    private val sequenceId: Long = savedState.get<Long>(Destination.ARG_ID)
        ?: savedState.get<String>(Destination.ARG_ID)?.toLongOrNull()
        ?: 0L

    private val _state = MutableStateFlow(ActionsEditorState())
    val state: StateFlow<ActionsEditorState> = _state

    private var previewJob: Job? = null

    val playback: StateFlow<PlaybackState> = controller.state
        .map { it.playback }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlaybackState())

    init {
        viewModelScope.launch {
            val loaded = if (sequenceId > 0L) {
                withContext(io) { repository.sequence(sequenceId) }
            } else {
                ActionSequence(name = "New sequence")
            }
            _state.value = if (loaded == null) {
                ActionsEditorState(loading = false, missing = true)
            } else {
                ActionsEditorState(
                    sequence = loaded,
                    loading = false,
                    problems = TimelineEditor.validate(loaded),
                )
            }
        }
        viewModelScope.launch {
            repository.sequences(null).collect { library ->
                _state.value = _state.value.copy(library = library)
            }
        }
    }

    fun setName(name: String) = apply { it.copy(name = name.take(MAX_NAME)) }

    fun setRepeatMode(mode: RepeatMode) = apply {
        it.copy(repeat = it.repeat.copy(mode = mode).normalised())
    }

    fun setRepeatCount(count: Int) = apply {
        it.copy(repeat = it.repeat.copy(count = count).normalised())
    }

    fun setRepeatDelay(delayMs: Long) = apply {
        it.copy(repeat = it.repeat.copy(delayMs = delayMs.coerceIn(0L, MAX_DELAY_MS)))
    }

    fun setRequireForeground(required: Boolean) = apply { it.copy(requireForegroundGame = required) }

    /** Null means the whole sequence; a number stops after that many points on the first pass. */
    fun setStopAtEvent(event: Int?) = apply {
        val max = it.points.size - 1
        it.copy(stopAtEvent = event?.coerceIn(0, max.coerceAtLeast(0)))
    }

    fun deleteStroke(fingerId: Int, startUs: Long) = apply {
        it.copy(points = TimelineEditor.deleteStroke(it.points, fingerId, startUs))
    }

    fun deleteFinger(fingerId: Int) = apply {
        it.copy(points = TimelineEditor.deleteFinger(it.points, fingerId))
    }

    fun shiftStroke(fingerId: Int, startUs: Long, deltaUs: Long) = apply {
        it.copy(points = TimelineEditor.shiftStroke(it.points, fingerId, startUs, deltaUs))
    }

    fun nudgeStroke(fingerId: Int, startUs: Long, dx: Float, dy: Float) = apply { sequence ->
        sequence.copy(
            points = TimelineEditor.nudgeStroke(sequence, fingerId, startUs, dx, dy),
        )
    }

    fun scaleTimes(factor: Float) = apply {
        it.copy(points = TimelineEditor.scaleTimes(it.points, factor))
    }

    fun addChainLink(sequenceId: Long, delayMs: Long) = apply { sequence ->
        if (sequence.chain.size >= MAX_CHAIN_LINKS || sequenceId == sequence.id) {
            sequence
        } else {
            sequence.copy(
                chain = sequence.chain + ChainLink(
                    sequenceId = sequenceId,
                    delayMs = delayMs.coerceIn(0L, MAX_DELAY_MS),
                ),
            )
        }
    }

    fun removeChainLink(index: Int) = apply { sequence ->
        sequence.copy(chain = sequence.chain.filterIndexed { i, _ -> i != index })
    }

    fun moveChainLink(index: Int, delta: Int) = apply { sequence ->
        val target = index + delta
        if (index !in sequence.chain.indices || target !in sequence.chain.indices) {
            sequence
        } else {
            val links = sequence.chain.toMutableList()
            val link = links.removeAt(index)
            links.add(target, link)
            sequence.copy(chain = links)
        }
    }

    fun save() {
        val draft = _state.value.sequence ?: return
        if (draft.name.isBlank()) {
            _state.value = _state.value.copy(message = "The sequence needs a name.")
            return
        }
        if (draft.points.isEmpty()) {
            _state.value = _state.value.copy(message = "An empty sequence cannot be saved.")
            return
        }
        viewModelScope.launch {
            _state.value = _state.value.copy(saving = true, message = null)
            val now = System.currentTimeMillis()
            val toSave = draft.copy(
                durationUs = TimelineEditor.durationUs(draft.points),
                updatedAt = now,
                createdAt = if (draft.createdAt == 0L) now else draft.createdAt,
            )
            repository.saveSequence(toSave).fold(
                onSuccess = { id ->
                    _state.value = _state.value.copy(
                        sequence = toSave.copy(id = id),
                        dirty = false,
                        saving = false,
                        message = "Saved.",
                    )
                },
                onFailure = { error ->
                    _state.value = _state.value.copy(
                        saving = false,
                        message = error.message ?: "The sequence could not be saved.",
                    )
                },
            )
        }
    }

    fun delete() {
        val id = _state.value.sequence?.id ?: 0L
        if (id <= 0L) {
            _state.value = _state.value.copy(deleted = true)
            return
        }
        viewModelScope.launch {
            repository.deleteSequence(id).fold(
                onSuccess = { _state.value = _state.value.copy(deleted = true) },
                onFailure = {
                    _state.value = _state.value.copy(
                        message = it.message ?: "The sequence could not be deleted.",
                    )
                },
            )
        }
    }

    /**
     * Plays the draft exactly as it would be saved. This is a real injection, not a drawn preview.
     *
     * The editor is in front when this is pressed, so playback first waits for the recorded game to
     * come to the front. Starting immediately would only produce the gate's refusal; waiting turns the
     * button into what it says it is. [stopPreview] cancels a preview that is still waiting.
     */
    fun playPreview() {
        val draft = _state.value.sequence ?: return
        if (draft.points.isEmpty()) {
            _state.value = _state.value.copy(message = "There is nothing to play.")
            return
        }
        if (previewJob?.isActive == true) {
            _state.value = _state.value.copy(message = "A preview is already waiting for the game.")
            return
        }
        val prepared = draft.copy(durationUs = TimelineEditor.durationUs(draft.points))
        val target = prepared.packageName?.takeIf { it.isNotBlank() } ?: "the game"
        _state.value = _state.value.copy(
            previewWaiting = true,
            message = "Preview starts when $target comes to the front. Switch to it now — " +
                "GameCore will not inject into itself.",
        )
        previewJob = viewModelScope.launch {
            val blocked = controller.awaitPreviewTarget(prepared, PREVIEW_WAIT_MS)
            if (blocked != null) {
                _state.value = _state.value.copy(previewWaiting = false, message = blocked)
                return@launch
            }
            _state.value = _state.value.copy(previewWaiting = false, message = null)
            controller.play(prepared)
        }
    }

    /** Cancels a preview that is waiting for the game, and stops one that has started. */
    fun stopPreview() {
        val waiting = previewJob?.isActive == true
        previewJob?.cancel()
        previewJob = null
        controller.stopPlayback()
        _state.value = _state.value.copy(
            previewWaiting = false,
            message = if (waiting) "Preview cancelled." else _state.value.message,
        )
    }

    fun clearMessage() {
        _state.value = _state.value.copy(message = null)
    }

    private fun apply(transform: (ActionSequence) -> ActionSequence) {
        val current = _state.value.sequence ?: return
        val next = transform(current)
        _state.value = _state.value.copy(
            sequence = next.copy(durationUs = TimelineEditor.durationUs(next.points)),
            problems = TimelineEditor.validate(next),
            dirty = true,
        )
    }

    private companion object {
        const val MAX_NAME = 120
        const val MAX_CHAIN_LINKS = 16
        const val MAX_DELAY_MS = 60 * 60 * 1000L
        const val PREVIEW_WAIT_MS = 15_000L
    }
}
