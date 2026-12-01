package com.gamecore.ui.actions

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gamecore.actions.model.PlaybackStatus
import com.gamecore.ui.components.KeyValueRow
import com.gamecore.ui.components.Meter
import com.gamecore.ui.components.NoteBanner
import com.gamecore.ui.components.ScreenBottomPadding
import com.gamecore.ui.components.ScreenHeader
import com.gamecore.ui.components.ScreenPadding
import com.gamecore.ui.components.SectionCard
import com.gamecore.ui.components.SectionGap
import com.gamecore.ui.components.StatusChip
import com.gamecore.ui.components.Tone
import com.gamecore.ui.theme.StatusColor

/**
 * What the engine is doing right now, frame by frame.
 *
 * This is a diagnostic surface as much as a remote control. A playback that is slower than expected, a
 * sequence that paused at a gesture boundary, a fallback that refused a second finger — all of those are
 * facts the engine publishes and this screen repeats without rounding them into a progress bar that looks
 * healthy. The progress meter is per injected step, which is what the engine actually knows.
 */
@Composable
fun ActionsMonitorScreen(
    onBack: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    viewModel: ActionsMonitorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playback = state.playback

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
                title = "Monitor",
                subtitle = playback.sequenceName.ifBlank { "Playback" },
                onBack = onBack,
                icon = Icons.Filled.MonitorHeart,
            )
        }

        state.notice?.let { text ->
            item {
                NoteBanner(
                    text = text,
                    tone = Tone.Accent,
                    action = { TextButton(onClick = viewModel::clearNotice) { Text("Dismiss") } },
                )
            }
        }

        item {
            SectionCard(
                title = "Engine",
                icon = Icons.Filled.MonitorHeart,
                action = {
                    StatusChip(
                        text = statusLabel(playback.status),
                        status = when (playback.status) {
                            PlaybackStatus.ERROR -> StatusColor.Critical
                            PlaybackStatus.PAUSED, PlaybackStatus.PAUSING -> StatusColor.Warm
                            PlaybackStatus.IDLE -> StatusColor.Unavailable
                            else -> StatusColor.Info
                        },
                    )
                },
            ) {
                if (!playback.isActive && playback.status != PlaybackStatus.ERROR) {
                    Text(
                        text = "Nothing is playing. Start a sequence from the library, a floating " +
                            "trigger or a volume key; this screen follows it as soon as it starts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    if (playback.totalSteps > 0) {
                        Meter(
                            fraction = playback.step.toFloat() / playback.totalSteps,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    KeyValueRow("Step", "${playback.step} / ${playback.totalSteps}")
                    KeyValueRow(
                        "Iteration",
                        when {
                            playback.totalIterations < 0 -> "${playback.iteration} (loop)"
                            playback.totalIterations == 0 -> "—"
                            else -> "${playback.iteration} / ${playback.totalIterations}"
                        },
                    )
                    KeyValueRow("Elapsed", formatElapsed(playback.elapsedMs))
                    KeyValueRow("Fingers down", playback.activePointers.toString())
                    KeyValueRow("Backend", playback.backendLabel.ifBlank { "Not chosen yet" })
                    KeyValueRow("Sequence id", playback.sequenceId.takeIf { it > 0 }?.toString() ?: "Draft")
                    playback.detail?.let { NoteBanner(text = it, tone = Tone.Muted) }
                    playback.error?.let { NoteBanner(text = it, tone = Tone.Danger) }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        if (playback.status == PlaybackStatus.PAUSED) viewModel.resume() else viewModel.pause()
                    },
                    enabled = playback.isActive,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (playback.status == PlaybackStatus.PAUSED) {
                            Icons.Filled.PlayArrow
                        } else {
                            Icons.Filled.Pause
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (playback.status == PlaybackStatus.PAUSED) "Resume" else "Pause")
                }
                Button(
                    onClick = viewModel::stop,
                    enabled = playback.isActive,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Stop now")
                }
            }
        }

        item {
            SectionCard(title = "What the numbers mean", icon = Icons.Filled.Info) {
                Text(
                    text = "A step is one injected MotionEvent frame, not one game frame. The engine " +
                        "paces frames against the recording's own timestamps; a slow frame shows up here " +
                        "as elapsed time outrunning the step count, not as a dropped step.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Pause is taken at a gesture boundary: a finger already down finishes its " +
                        "stroke before the engine holds. Stop cancels immediately and releases every " +
                        "held pointer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    text = "The privileged backend is the only one that can hold two or more fingers " +
                        "down at once. The accessibility fallback plays one finger and refuses a " +
                        "sequence that needs more rather than turning it into taps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                OutlinedButton(
                    onClick = onOpenDiagnostics,
                    modifier = Modifier.padding(top = 10.dp),
                ) {
                    Icon(Icons.Filled.BugReport, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open diagnostics")
                }
            }
        }
    }
}

private fun statusLabel(status: PlaybackStatus): String = when (status) {
    PlaybackStatus.IDLE -> "Idle"
    PlaybackStatus.PREPARING -> "Preparing"
    PlaybackStatus.PLAYING -> "Playing"
    PlaybackStatus.PAUSING -> "Pausing"
    PlaybackStatus.PAUSED -> "Paused"
    PlaybackStatus.STOPPING -> "Stopping"
    PlaybackStatus.ERROR -> "Error"
}
