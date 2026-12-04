package com.gamecore.ui.permissions

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gamecore.core.permissions.GamePermission
import com.gamecore.ui.components.ActionRow
import com.gamecore.ui.components.NoteBanner
import com.gamecore.ui.components.OnResume
import com.gamecore.core.i18n.LocalStrings
import com.gamecore.ui.components.RowDivider
import com.gamecore.ui.components.ScreenBottomPadding
import com.gamecore.ui.components.ScreenHeader
import com.gamecore.ui.components.ScreenPadding
import com.gamecore.ui.components.SectionCard
import com.gamecore.ui.components.StatusChip
import com.gamecore.ui.components.Tone
import com.gamecore.ui.components.colour
import com.gamecore.ui.components.startIntentSafely

/**
 * §21's permissions centre: every access GameCore can ask for, what it is for, and what breaks without it.
 *
 * One card per access rather than a list of switches, because the interesting part of a permission is not
 * its state but its consequence — "the HUD cannot be drawn" is the sentence that lets someone decide, and
 * `whatBreaks` is written for exactly that. Nothing here is granted by GameCore: each button opens the page
 * or raises the dialog that Android owns, and the answer is read back on the next resume.
 */
@Composable
fun PermissionsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PermissionsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val strings = LocalStrings.current
    val context = LocalContext.current
    val padded = Modifier.padding(horizontal = ScreenPadding)

    // §24B: POST_NOTIFICATIONS is the one access here with a system dialog, and a dialog can only be
    // raised from a launcher registered in a composable — a ViewModel has no Activity to raise it from.
    val notifications = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { isGranted -> viewModel.onNotificationResult(isGranted) }

    // Everything else is granted in another app's UI, which never calls back. This is the only signal.
    OnResume { viewModel.refresh() }

    val launch: (Intent?) -> Unit = { intent ->
        if (intent == null || !context.startIntentSafely(intent)) viewModel.onIntentFailed()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = ScreenBottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ScreenHeader(title = strings.permissionsTitle, subtitle = state.summary, onBack = onBack)
        }

        state.message?.let { message ->
            item {
                NoteBanner(
                    text = message,
                    tone = Tone.Warning,
                    icon = Icons.Filled.Info,
                    modifier = padded,
                    action = {
                        TextButton(onClick = viewModel::dismissMessage) { Text(strings.ok) }
                    },
                )
            }
        }

        item {
            NoteBanner(
                text = strings.permissionsIntroduction,
                tone = Tone.Muted,
                icon = Icons.Filled.Shield,
                modifier = padded,
            )
        }

        if (state.needsBatteryExemption) {
            item {
                NoteBanner(
                    text = strings.permissionsDozeExplanation,
                    tone = Tone.Warning,
                    icon = Icons.Filled.BatterySaver,
                    modifier = padded,
                    action = {
                        TextButton(onClick = { launch(viewModel.batteryExemptionIntent()) }) {
                            Text(strings.permissionsAllow)
                        }
                    },
                )
            }
        }

        items(state.rows, key = { it.permission.name }) { row ->
            PermissionCard(
                row = row,
                onOpen = { launch(viewModel.settingsIntentFor(row.permission)) },
                onRequestDialog = {
                    notifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                },
                dialogRefused = state.notificationDialogRefused,
                modifier = padded,
            )
        }

        item {
            NoteBanner(
                text = strings.permissionsClosingNote,
                tone = Tone.Muted,
                icon = Icons.Filled.Info,
                modifier = padded,
            )
        }
    }
}

/**
 * One access, with the two sentences that matter and at most one button.
 *
 * [PermissionRow.isActionable] decides whether there is a button at all, so a card for something this
 * version of Android has no page for is a card with no button rather than one that opens nothing. The
 * notification row is the exception in *how* it asks: a dialog until Android stops showing it, the Settings
 * page after that, which is what [dialogRefused] switches over.
 */
@Composable
private fun PermissionCard(
    row: PermissionRow,
    onOpen: () -> Unit,
    onRequestDialog: () -> Unit,
    dialogRefused: Boolean,
    modifier: Modifier = Modifier,
) {
    val permission = row.permission
    val strings = LocalStrings.current
    val permissionId = permission.name.lowercase()
    SectionCard(
        title = strings.permissionTitle(permissionId),
        modifier = modifier,
        subtitle = strings.permissionsKind(permission.kind.name.lowercase()),
        icon = iconFor(permission),
        action = {
            when {
                row.unavailableReason != null -> {
                    StatusChip(strings.permissionsNotApplicable, Tone.Muted)
                }
                row.isGranted -> StatusChip(strings.permissionsGranted, Tone.Good, Icons.Filled.Check)
                else -> StatusChip(strings.permissionsNotGranted, Tone.Warning)
            }
        },
    ) {
        Text(
            text = strings.permissionWhy(permissionId),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RowDivider()
        Text(
            text = row.unavailableReason ?: strings.permissionWhatBreaks(permissionId),
            style = MaterialTheme.typography.bodySmall,
            color = if (row.isGranted || row.unavailableReason != null) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                Tone.Warning.colour()
            },
        )
        if (row.isActionable) {
            ActionRow {
                if (row.canRequestDialog && !dialogRefused) {
                    Button(onClick = onRequestDialog) { Text(strings.permissionsAllow) }
                } else {
                    Button(onClick = onOpen) { Text(strings.permissionsOpenSetting) }
                }
            }
        }
    }
}

private fun iconFor(permission: GamePermission): ImageVector = when (permission) {
    GamePermission.OVERLAY -> Icons.Filled.Layers
    GamePermission.USAGE_ACCESS -> Icons.Filled.Timeline
    GamePermission.WRITE_SETTINGS -> Icons.Filled.Tune
    GamePermission.NOTIFICATION_POLICY -> Icons.Filled.DoNotDisturbOn
    GamePermission.POST_NOTIFICATIONS -> Icons.Filled.Notifications
    GamePermission.BATTERY_OPTIMISATION_EXEMPTION -> Icons.Filled.BatterySaver
    GamePermission.PACKAGE_VISIBILITY -> Icons.Filled.Visibility
    // A note rather than a bell, because the row is about what the access is for and not about
    // the switch's name. A second bell next to POST_NOTIFICATIONS would read as two entries for
    // one thing, which is exactly the confusion the catalogue wording is trying to avoid.
    GamePermission.NOTIFICATION_LISTENER -> Icons.Filled.MusicNote
}
