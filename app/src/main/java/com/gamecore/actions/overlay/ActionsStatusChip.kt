package com.gamecore.actions.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gamecore.actions.model.ActionsUiState
import com.gamecore.actions.model.PlaybackStatus
import com.gamecore.actions.model.RecorderStatus
import com.gamecore.core.overlay.OverlayPalette

/**
 * The compact Actions indicator over a game.
 *
 * It exists because the two things Actions does to a game are invisible by design: injected touches look
 * like touches and a recording reads a kernel stream nobody can see. A player who cannot tell whether a
 * sequence is running, or how much has been recorded, has no way to stop either at the right moment.
 *
 * The chip is deliberately small and touchable only where it draws. It carries the emergency stop on
 * every state that can inject, and the recording controls only while a recording is running. Nothing
 * here is a shortcut for something the app screen can do better; the chip exists for the moment the app
 * is not in front.
 */
@Composable
fun ActionsStatusChip(
    state: ActionsUiState,
    accent: Color,
    onPauseRecording: () -> Unit,
    onResumeRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onDiscardRecording: () -> Unit,
    onPausePlayback: () -> Unit,
    onResumePlayback: () -> Unit,
    onStopPlayback: () -> Unit,
) {
    val recording = state.recorder.isActive
    val playback = state.playback.isActive
    val tone = when {
        recording && state.recorder.status == RecorderStatus.PAUSED -> OverlayPalette.Warning
        recording -> OverlayPalette.Danger
        playback && state.playback.status == PlaybackStatus.PAUSED -> OverlayPalette.Warning
        playback -> accent
        else -> OverlayPalette.Muted
    }

    Row(
        modifier = Modifier
            .background(OverlayPalette.Plate, RoundedCornerShape(50))
            .padding(start = 10.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .background(tone, CircleShape),
        )
        if (recording) {
            RecordingReadout(state)
            IconButton(
                onClick = {
                    if (state.recorder.status == RecorderStatus.PAUSED) {
                        onResumeRecording()
                    } else {
                        onPauseRecording()
                    }
                },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = if (state.recorder.status == RecorderStatus.PAUSED) {
                        Icons.Filled.PlayArrow
                    } else {
                        Icons.Filled.Pause
                    },
                    contentDescription = if (state.recorder.status == RecorderStatus.PAUSED) {
                        "Resume recording"
                    } else {
                        "Pause recording"
                    },
                    tint = OverlayPalette.Text,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(onClick = onStopRecording, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.Stop,
                    contentDescription = "Stop and save recording",
                    tint = OverlayPalette.Danger,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(onClick = onDiscardRecording, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Discard recording",
                    tint = OverlayPalette.Muted,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else if (playback) {
            PlaybackReadout(state, accent)
            IconButton(
                onClick = {
                    if (state.playback.status == PlaybackStatus.PAUSED) {
                        onResumePlayback()
                    } else {
                        onPausePlayback()
                    }
                },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = if (state.playback.status == PlaybackStatus.PAUSED) {
                        Icons.Filled.PlayArrow
                    } else {
                        Icons.Filled.Pause
                    },
                    contentDescription = if (state.playback.status == PlaybackStatus.PAUSED) {
                        "Resume playback"
                    } else {
                        "Pause playback"
                    },
                    tint = OverlayPalette.Text,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(onClick = onStopPlayback, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.Stop,
                    contentDescription = "Stop playback now",
                    tint = OverlayPalette.Danger,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun RecordingReadout(state: ActionsUiState) {
    val recorder = state.recorder
    val status = when (recorder.status) {
        RecorderStatus.PAUSED -> "PAUSED"
        RecorderStatus.STARTING -> "STARTING"
        else -> "REC"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = status,
            color = if (recorder.status == RecorderStatus.PAUSED) {
                OverlayPalette.Warning
            } else {
                OverlayPalette.Danger
            },
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = formatElapsed(recorder.elapsedMs),
            color = OverlayPalette.Text,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
        )
        Text(
            text = buildString {
                append(recorder.pointCount).append(" pts")
                if (recorder.activeFingers > 0) {
                    append(" · ").append(recorder.activeFingers).append(" finger")
                    if (recorder.activeFingers != 1) append('s')
                }
                if (recorder.droppedFrames > 0) {
                    append(" · ").append(recorder.droppedFrames).append(" dropped")
                }
            },
            color = OverlayPalette.Muted,
            fontSize = 11.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun PlaybackReadout(state: ActionsUiState, accent: Color) {
    val playback = state.playback
    val status = when (playback.status) {
        PlaybackStatus.PAUSING -> "PAUSING"
        PlaybackStatus.PAUSED -> "PAUSED"
        PlaybackStatus.STOPPING -> "STOPPING"
        PlaybackStatus.PREPARING -> "READY"
        else -> "PLAY"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = status,
            color = if (playback.status == PlaybackStatus.PAUSED) OverlayPalette.Warning else accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = playback.sequenceName.ifBlank { "Sequence" },
            color = OverlayPalette.Text,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 120.dp),
        )
        Text(
            text = buildString {
                append(playback.step).append('/').append(playback.totalSteps)
                if (playback.totalIterations == -1) {
                    append(" · loop ").append(playback.iteration)
                } else if (playback.totalIterations > 1) {
                    append(" · ").append(playback.iteration).append('/')
                        .append(playback.totalIterations)
                }
                if (playback.activePointers > 0) {
                    append(" · ").append(playback.activePointers).append("p")
                }
            },
            color = OverlayPalette.Muted,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
}

/**
 * `m:ss.d` while recording, because a recording is usually seconds long and the tenths are what tell a
 * user the clock is moving. An hour-long session still fits without the chip resizing every second.
 */
private fun formatElapsed(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L)) / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val tenths = (ms.coerceAtLeast(0L) % 1000L) / 100L
    return if (minutes > 0) {
        "%d:%02d".format(minutes, seconds)
    } else {
        "%d.%d".format(seconds, tenths)
    }
}
