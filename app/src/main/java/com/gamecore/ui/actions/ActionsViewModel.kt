package com.gamecore.ui.actions

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gamecore.actions.ActionsController
import com.gamecore.actions.data.ActionSequenceCodec
import com.gamecore.actions.data.ActionsRepository
import com.gamecore.actions.data.ActionSequenceSummary
import com.gamecore.actions.model.ActionProfile
import com.gamecore.actions.model.ActionSequence
import com.gamecore.actions.model.ActionsUiState
import com.gamecore.actions.model.InputDeviceInfo
import com.gamecore.actions.model.VolumeAction
import com.gamecore.core.common.IoDispatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the Actions home screen renders. */
data class ActionsHomeState(
    val core: ActionsUiState = ActionsUiState(),
    val profiles: List<ActionProfile> = emptyList(),
    val sequences: List<ActionSequenceSummary> = emptyList(),
    /** Null means every profile's sequences; a profile id narrows the library to one game. */
    val selectedProfileId: Long? = null,
    val devices: List<InputDeviceInfo> = emptyList(),
    val message: String? = null,
    val working: Boolean = false,
) {
    val selectedProfile: ActionProfile?
        get() = selectedProfileId?.let { id -> profiles.firstOrNull { it.id == id } }

    val visibleSequences: List<ActionSequenceSummary>
        get() = if (selectedProfileId == null) {
            sequences
        } else {
            sequences.filter { it.profileId == selectedProfileId }
        }
}

/**
 * The library and the recording controls.
 *
 * The recorder and the playback engine live in [ActionsController], not here, because both outlive this
 * screen. This ViewModel owns only what is genuinely screen state: which profile the library is filtered
 * to, the device list, and the last sentence the user needs to read. Import and export go through a
 * content URI the screen supplies from the system picker, so no file permission is declared and the app
 * never learns a path it was not handed.
 */
@HiltViewModel
class ActionsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val controller: ActionsController,
    private val repository: ActionsRepository,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    private val selectedProfileId = MutableStateFlow<Long?>(null)
    private val devices = MutableStateFlow<List<InputDeviceInfo>>(emptyList())
    private val message = MutableStateFlow<String?>(null)
    private val working = MutableStateFlow(false)

    val state: StateFlow<ActionsHomeState> = combine(
        controller.state,
        controller.profiles,
        controller.sequences,
        selectedProfileId,
        combine(devices, message, working) { d, m, w -> Triple(d, m, w) },
    ) { core, profiles, sequences, selected, local ->
        ActionsHomeState(
            core = core,
            profiles = profiles,
            sequences = sequences,
            selectedProfileId = selected?.takeIf { id -> profiles.any { it.id == id } },
            devices = local.first,
            message = local.second,
            working = local.third,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActionsHomeState())

    init {
        discoverDevices()
        controller.refreshCapabilities()
    }

    fun selectProfile(id: Long?) {
        selectedProfileId.value = id
    }

    fun refresh() {
        controller.refreshCapabilities()
        discoverDevices()
    }

    fun discoverDevices() {
        viewModelScope.launch {
            controller.discoverDevices()
                .onSuccess { devices.value = it }
                .onFailure { message.value = it.message ?: "Touchscreens could not be listed." }
        }
    }

    fun startRecording(name: String, devicePath: String?) {
        if (working.value) return
        working.value = true
        viewModelScope.launch {
            try {
                val device = devices.value.firstOrNull { it.path == devicePath }
                controller.startRecording(name, device)
                    .onSuccess { message.value = null }
                    .onFailure { message.value = it.message ?: "Recording could not start." }
            } finally {
                working.value = false
            }
        }
    }

    fun stopRecording() {
        viewModelScope.launch {
            working.value = true
            try {
                controller.stopRecording(save = true).fold(
                    onSuccess = { id ->
                        if (id != null) message.value = "Recording saved to the library."
                    },
                    onFailure = { message.value = it.message ?: "The recording could not be saved." },
                )
            } finally {
                working.value = false
            }
        }
    }

    fun discardRecording() {
        controller.discardRecording()
        message.value = "Recording discarded."
    }

    fun pauseRecording() = controller.pauseRecording()

    fun resumeRecording() = controller.resumeRecording()

    fun play(sequenceId: Long) = controller.play(sequenceId)

    fun pausePlayback() = controller.pausePlayback()

    fun resumePlayback() = controller.resumePlayback()

    fun stopPlayback() = controller.stopPlayback()

    fun deleteSequence(id: Long) {
        viewModelScope.launch {
            repository.deleteSequence(id).fold(
                onSuccess = { message.value = "Sequence deleted." },
                onFailure = { message.value = it.message ?: "The sequence could not be deleted." },
            )
        }
    }

    fun duplicateSequence(id: Long) {
        viewModelScope.launch {
            val source = withContext(io) { repository.sequence(id) }
            if (source == null) {
                message.value = "That sequence no longer exists."
                return@launch
            }
            val now = System.currentTimeMillis()
            val copy = source.copy(
                id = 0L,
                name = source.name.take(MAX_NAME) + " copy",
                createdAt = now,
                updatedAt = now,
            )
            repository.saveSequence(copy).fold(
                onSuccess = { message.value = "Sequence duplicated." },
                onFailure = { message.value = it.message ?: "The sequence could not be duplicated." },
            )
        }
    }

    fun renameSequence(id: Long, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            message.value = "A sequence needs a name."
            return
        }
        viewModelScope.launch {
            val source = withContext(io) { repository.sequence(id) }
            if (source == null) {
                message.value = "That sequence no longer exists."
                return@launch
            }
            repository.saveSequence(source.copy(name = trimmed.take(MAX_NAME))).fold(
                onSuccess = { message.value = "Sequence renamed." },
                onFailure = { message.value = it.message ?: "The sequence could not be renamed." },
            )
        }
    }

    fun saveVolumeKeys(
        profile: ActionProfile,
        volumeUp: VolumeAction,
        volumeDown: VolumeAction,
        volumeUpSequenceId: Long?,
        volumeDownSequenceId: Long?,
    ) {
        viewModelScope.launch {
            repository.saveProfile(
                profile.copy(
                    volumeUp = volumeUp,
                    volumeDown = volumeDown,
                    volumeUpSequenceId = volumeUpSequenceId,
                    volumeDownSequenceId = volumeDownSequenceId,
                ),
            ).fold(
                onSuccess = {
                    controller.refreshGameContext()
                    message.value = "Volume keys saved for ${profile.name}."
                },
                onFailure = { message.value = it.message ?: "The volume keys could not be saved." },
            )
        }
    }

    /** Writes one sequence as JSON to a document the user chose in the system picker. */
    fun exportSequence(id: Long, uri: Uri) {
        viewModelScope.launch {
            working.value = true
            try {
                val sequence = withContext(io) { repository.sequence(id) }
                if (sequence == null) {
                    message.value = "That sequence no longer exists."
                    return@launch
                }
                val json = repository.exportSequence(sequence)
                val wrote = withContext(io) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri, "wt")?.use { stream ->
                            stream.write(json.toByteArray(Charsets.UTF_8))
                        } ?: error("The chosen file could not be opened for writing.")
                    }
                }
                wrote.fold(
                    onSuccess = { message.value = "Exported ${sequence.name}." },
                    onFailure = { message.value = it.message ?: "The export failed." },
                )
            } finally {
                working.value = false
            }
        }
    }

    /**
     * Reads a sequence from a document the user chose, validates it, and stores it as a new row.
     *
     * The size is checked while reading rather than after, so a multi-gigabyte file cannot be pulled into
     * memory just to be rejected. The decoded sequence keeps its own game association unless the library
     * is currently filtered to one profile, in which case the import is filed under that profile — the
     * user has said which game they are looking at.
     */
    fun importSequence(uri: Uri) {
        viewModelScope.launch {
            working.value = true
            try {
                val json = withContext(io) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            readCapped(stream, ActionSequenceCodec.MAX_JSON_CHARS)
                        } ?: error("The chosen file could not be opened.")
                    }
                }.getOrElse {
                    message.value = it.message ?: "The file could not be read."
                    return@launch
                }
                val imported = repository.importSequence(json).getOrElse {
                    message.value = it.message ?: "The sequence file could not be read."
                    return@launch
                }
                val now = System.currentTimeMillis()
                val filed = imported.copy(
                    id = 0L,
                    profileId = selectedProfileId.value ?: imported.profileId,
                    createdAt = now,
                    updatedAt = now,
                )
                repository.saveSequence(filed).fold(
                    onSuccess = { message.value = "Imported ${filed.name}." },
                    onFailure = { message.value = it.message ?: "The imported sequence could not be saved." },
                )
            } finally {
                working.value = false
            }
        }
    }

    fun clearMessage() {
        message.value = null
    }

    private fun readCapped(stream: InputStream, max: Int): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            total += read
            if (total > max) {
                error("The file is larger than the ${max / (1024 * 1024)} MB import limit.")
            }
            out.write(buffer, 0, read)
        }
        return out.toString("UTF-8")
    }

    private companion object {
        const val MAX_NAME = 120
    }
}
