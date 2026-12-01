package com.gamecore.ui.actions

import androidx.lifecycle.ViewModel
import com.gamecore.actions.ActionsController
import com.gamecore.actions.model.ActionsUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/**
 * The live playback monitor.
 *
 * It owns nothing: every value comes from [ActionsController], because the playback it describes is
 * running outside this screen and often outside the app. A ViewModel that copied the state would be a
 * second source of truth for "is a finger down", which is the one thing a monitor must never get wrong.
 */
@HiltViewModel
class ActionsMonitorViewModel @Inject constructor(
    private val controller: ActionsController,
) : ViewModel() {

    val state: StateFlow<ActionsUiState> = controller.state

    fun pause() = controller.pausePlayback()

    fun resume() = controller.resumePlayback()

    fun stop() = controller.stopPlayback()

    fun clearNotice() = controller.clearNotice()
}
