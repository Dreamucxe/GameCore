package com.gamecore.ui.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gamecore.core.common.Formatters
import com.gamecore.core.i18n.LocalStrings
import com.gamecore.core.i18n.Strings
import com.gamecore.core.model.BackupSchedule
import com.gamecore.data.repository.BackupPolicy
import com.gamecore.data.repository.BackupPreview
import com.gamecore.data.repository.RetentionStatus
import com.gamecore.ui.components.ActionRow
import com.gamecore.ui.components.ConfirmDialog
import com.gamecore.ui.components.KeyValueRow
import com.gamecore.ui.components.NavRow
import com.gamecore.ui.components.NoteBanner
import com.gamecore.ui.components.OnResume
import com.gamecore.ui.components.PlainCard
import com.gamecore.ui.components.ScreenBottomPadding
import com.gamecore.ui.components.ScreenHeader
import com.gamecore.ui.components.ScreenPadding
import com.gamecore.ui.components.SectionCard
import com.gamecore.ui.components.Tone
import com.gamecore.ui.components.colour
import com.gamecore.ui.components.startIntentSafely
import com.gamecore.ui.settings.RETENTION_DAY_OPTIONS

/**
 * The §20 backup screen: write every configuration store and the recorded history to one file to keep or
 * move to another device, restore such a file back — carefully, and only after saying what is in it — and
 * decide how long recorded sessions are kept.
 *
 * A sibling of `MacroEditorScreen` in its skeleton (a `LazyColumn` with the shared header, no `Scaffold`)
 * but not in its nature: there is no list to render and no live store to mirror, because a backup is an
 * action rather than a document. So the screen is four cards — back up, scheduled backups, restore,
 * retention — over a
 * plain-language account of exactly what a backup does and does not carry, and both destructive paths (the
 * replace restore and the explicit purge) are kept behind an explicit confirmation. A picked file is decoded
 * and counted *before* the confirmation, so the user confirms what is actually in the file rather than a
 * promise about it. The file itself is picked with the Storage Access Framework, so no storage permission is
 * asked for and GameCore only ever sees the one file the user points it at.
 */
@Composable
fun BackupRestoreScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BackupRestoreViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val strings = LocalStrings.current
    val context = LocalContext.current
    val padded = Modifier.padding(horizontal = ScreenPadding)
    var confirmReplace by remember { mutableStateOf(false) }
    var pendingPolicy by remember { mutableStateOf(BackupPolicy.MERGE) }

    // The user picks the file after choosing what a restore should do; the chosen policy rides in [pendingPolicy]
    // until the picker returns a document. The file is then decoded and counted, and the restore happens only
    // from the confirmation that follows — a cancelled pick returns null and simply does nothing.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.preview(uri, pendingPolicy)
    }

    // The scheduled backup's folder, picked once and remembered through a persistable
    // SAF grant. A cancelled pick returns null and leaves the current folder alone.
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.setScheduleFolder(uri)
    }

    // Notification permission can be changed in Android settings while this screen is
    // in the background; the failure-only note should reflect the state on return.
    OnResume { viewModel.refreshNotifications() }
    val openFile: (BackupPolicy) -> Unit = { policy ->
        pendingPolicy = policy
        picker.launch(arrayOf(MIME_JSON))
    }

    // A written backup stages a one-shot share intent; launch it once and let the ViewModel clear it.
    LaunchedEffect(state.share?.id) {
        state.share?.let { request ->
            context.startIntentSafely(request.intent)
            viewModel.onShareLaunched()
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = ScreenBottomPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            ScreenHeader(
                title = strings.backupTitle,
                subtitle = strings.backupSubtitle,
                onBack = onBack,
            )
        }
        item {
            PlainCard(modifier = padded) {
                Text(text = strings.backupWhatIs, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            BackUpCard(canAct = state.canAct, isBusy = state.isBusy, onExport = viewModel::export, modifier = padded)
        }
        item {
            ScheduleCard(
                schedule = state.schedule,
                folderName = state.folderName,
                notificationsEnabled = state.notificationsEnabled,
                canAct = state.canAct && !state.scheduleBusy,
                isBusy = state.scheduleBusy,
                onEnabledChange = viewModel::setScheduleEnabled,
                onChooseFolder = { folderPicker.launch(null) },
                onIntervalChange = viewModel::setScheduleInterval,
                onRunNow = { viewModel.runScheduledNow(strings) },
                modifier = padded,
            )
        }
        item {
            RestoreCard(
                canAct = state.canAct,
                onMerge = { openFile(BackupPolicy.MERGE) },
                onReplace = { confirmReplace = true },
                modifier = padded,
            )
        }
        item {
            RetentionCard(
                retention = state.retention,
                canAct = state.canAct,
                onSetDays = viewModel::setRetentionDays,
                onPurge = viewModel::purgeNow,
                modifier = padded,
            )
        }
        state.message?.let { message ->
            item {
                NoteBanner(
                    text = message,
                    tone = state.messageTone,
                    icon = if (state.messageTone == Tone.Danger) Icons.Filled.Warning else Icons.Filled.Info,
                    modifier = padded,
                )
            }
        }
    }

    // The replace warning comes first, before the picker, because it is about the policy; the preview below
    // comes after the pick, because it is about the file.
    if (confirmReplace) {
        ConfirmDialog(
            title = strings.backupLetFileWin,
            message = strings.backupReplaceWarning,
            confirmLabel = strings.backupChooseFile,
            onConfirm = {
                confirmReplace = false
                openFile(BackupPolicy.REPLACE)
            },
            onDismiss = { confirmReplace = false },
        )
    }

    val preview = state.preview
    if (preview != null) {
        ConfirmDialog(
            title = strings.backupFileContains,
            message = previewMessage(preview, pendingPolicy, strings),
            confirmLabel = strings.backupRestore,
            onConfirm = viewModel::confirmRestore,
            onDismiss = viewModel::dismissPreview,
            isDestructive = pendingPolicy == BackupPolicy.REPLACE,
        )
    }
}

/**
 * The "back up" half: one primary action that writes the file and hands it to the share sheet.
 *
 * A filled [Button] rather than the restore card's text buttons, because writing a backup is the screen's
 * headline action and the one a first-time visitor is looking for. It is disabled while any action runs
 * ([canAct]) and reads back its own progress ([isBusy]) so a slow write never looks like a dead tap.
 */
@Composable
private fun BackUpCard(
    canAct: Boolean,
    isBusy: Boolean,
    onExport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    SectionCard(title = strings.backupBackUp, modifier = modifier) {
        Text(
            text = strings.backupBackUpDescription,
            style = MaterialTheme.typography.bodyMedium,
        )
        ActionRow {
            Button(onClick = onExport, enabled = canAct) {
                Text(if (isBusy) strings.backupWriting else strings.backupBackUpNow)
            }
        }
    }
}

/**
 * The scheduled half: a folder chosen once, a weekly run that survives reboots, and
 * one notification only when a run fails.
 *
 * The folder row is a normal [NavRow] rather than a text field: a SAF tree is not a
 * path a user can type, and the picker is the only way to grant it. The frequency
 * dropdown offers daily, weekly and thirty-day runs; weekly is the stored default,
 * so a user who only flips the switch gets the roadmap's cadence without opening it.
 */
@Composable
private fun ScheduleCard(
    schedule: BackupSchedule,
    folderName: String?,
    notificationsEnabled: Boolean,
    canAct: Boolean,
    isBusy: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onChooseFolder: () -> Unit,
    onIntervalChange: (Int) -> Unit,
    onRunNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    SectionCard(title = strings.backupScheduleTitle, modifier = modifier) {
        Text(text = strings.backupScheduleExplanation, style = MaterialTheme.typography.bodyMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = strings.backupScheduleEnable,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = schedule.enabled,
                onCheckedChange = onEnabledChange,
                enabled = canAct,
            )
        }
        NavRow(
            title = strings.backupScheduleFolder,
            description = folderName ?: strings.backupScheduleNoFolder,
            trailing = if (folderName == null) {
                strings.backupScheduleChooseFolder
            } else {
                strings.backupScheduleChangeFolder
            },
            onClick = { if (canAct) onChooseFolder() },
        )
        DropdownRow(
            title = strings.backupScheduleFrequency,
            value = scheduleIntervalLabel(schedule.intervalDays, strings),
            options = BackupSchedule.INTERVAL_OPTIONS,
            label = { scheduleIntervalLabel(it, strings) },
            onSelect = { if (canAct) onIntervalChange(it) },
        )
        KeyValueRow(
            label = strings.backupScheduleLast,
            value = schedule.lastSuccessAtMillis?.let { Formatters.dateTime(it) }
                ?: strings.backupScheduleNever,
        )
        if (schedule.enabled && schedule.folderUri == null) {
            Text(
                text = strings.backupScheduleMissingFolder,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (schedule.enabled && !notificationsEnabled) {
            Text(
                text = strings.backupScheduleNotificationsOff,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        ActionRow {
            Button(
                onClick = onRunNow,
                enabled = canAct && schedule.isReady,
            ) {
                Text(if (isBusy) strings.backupWriting else strings.backupScheduleRunNow)
            }
        }
    }
}

/** The three frequency choices, with thirty days named rather than "monthly". */
private fun scheduleIntervalLabel(days: Int, strings: Strings): String = when (days) {
    1 -> strings.backupScheduleDaily
    BackupSchedule.DEFAULT_INTERVAL_DAYS -> strings.backupScheduleWeekly
    BackupSchedule.MAX_INTERVAL_DAYS -> strings.backupScheduleMonthly
    else -> Formatters.count(days, strings.countDay, strings.countDays)
}

/**
 * The "restore" half: the safe merge on the left, the destructive replace on the right.
 *
 * Two text buttons rather than one, because merge and replace are genuinely different acts and a mode
 * toggle would hide that. [onMerge] launches the file picker straight away; [onReplace] shows the warning
 * first. Either way the picked file is decoded and counted before anything is written — the confirmation
 * that follows is the screen's, and it names what the file actually holds.
 */
@Composable
private fun RestoreCard(
    canAct: Boolean,
    onMerge: () -> Unit,
    onReplace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    SectionCard(title = strings.backupRestore, modifier = modifier) {
        Text(text = strings.backupRestoreExplanation, style = MaterialTheme.typography.bodyMedium)
        ActionRow {
            TextButton(onClick = onMerge, enabled = canAct) { Text(strings.backupMergeFromFile) }
            TextButton(onClick = onReplace, enabled = canAct) {
                Text(text = strings.backupReplaceFromFile, color = Tone.Danger.colour())
            }
        }
    }
}

/**
 * The retention half: the window dropdown, what it currently puts out of scope, and an explicit purge.
 *
 * The count is read from the manager rather than computed here, and the button is live only when there is
 * something for it to delete — a disabled destructive action beside a truthful "nothing to delete" is the
 * only honest way to show a purge that would otherwise be a no-op. The confirmation names the count and the
 * window, and the copy says plainly that personal records survive.
 */
@Composable
private fun RetentionCard(
    retention: RetentionStatus?,
    canAct: Boolean,
    onSetDays: (Int) -> Unit,
    onPurge: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmPurge by remember { mutableStateOf(false) }
    val strings = LocalStrings.current
    SectionCard(title = strings.backupRetentionTitle, modifier = modifier) {
        Text(text = strings.backupRetentionExplanation, style = MaterialTheme.typography.bodyMedium)
        val loaded = retention
        if (loaded == null) {
            Text(
                text = strings.backupReadingHistory,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val days = loaded.retentionDays
            val count = loaded.purgeableSessions
            val canPurge = canAct && days > 0 && count > 0
            DropdownRow(
                title = strings.backupDeleteOlderThan,
                value = retentionWindowLabel(days, strings),
                options = RETENTION_DAY_OPTIONS,
                label = { retentionWindowLabel(it, strings) },
                onSelect = onSetDays,
                description = strings.backupRetentionDescription,
            )
            ActionRow {
                TextButton(onClick = { confirmPurge = true }, enabled = canPurge) {
                    Text(
                        text = if (count > 0) {
                            strings.backupDeleteNowCount(
                                Formatters.count(count, strings.countSession, strings.countSessions),
                            )
                        } else {
                            strings.backupDeleteNow
                        },
                        color = if (canPurge) Tone.Danger.colour() else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = purgeableCaption(days, count, strings),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val loaded = retention
    if (confirmPurge && loaded != null) {
        ConfirmDialog(
            title = strings.backupDeleteOldTitle,
            message = strings.backupDeleteOldMessage(
                Formatters.count(
                    loaded.purgeableSessions,
                    strings.countSession,
                    strings.countSessions,
                ),
                retentionWindowLabel(loaded.retentionDays, strings),
            ),
            confirmLabel = strings.sessionsDelete,
            onConfirm = {
                confirmPurge = false
                onPurge()
            },
            onDismiss = { confirmPurge = false },
        )
    }
}

/**
 * A row whose value opens a Material dropdown, built from the screen's existing row and menu parts.
 *
 * Deliberately a copy of Settings' identical row rather than a shared component: the two controls that want
 * it are both "pick one of a short fixed list", and the shared list itself ([RETENTION_DAY_OPTIONS]) already
 * travels between the two screens, which is the part that must not diverge.
 */
@Composable
private fun <T> DropdownRow(
    title: String,
    value: String,
    options: List<T>,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        NavRow(
            title = title,
            onClick = { expanded = true },
            description = description,
            trailing = value,
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

/** The preview's one paragraph: what the file holds, what the chosen policy will do, and what it will not. */
private fun previewMessage(
    preview: BackupPreview.Ready,
    policy: BackupPolicy,
    strings: Strings,
): String = buildString {
    append(
        strings.backupPreviewCounts(
            preview.profiles,
            preview.gameSessions,
            preview.aimLabSessions,
            preview.personalRecords,
        ),
    )
    append(" ")
    append(
        strings.backupPreviewAlso(
            Formatters.count(preview.layouts, strings.countHudLayout, strings.countHudLayouts),
            preview.crosshairs,
            preview.colours,
            preview.macros,
        ),
    )
    append(" ")
    if (preview.version < 2) {
        append(strings.backupPreviewNoHistory)
        append(" ")
    }
    append(
        if (policy == BackupPolicy.MERGE) strings.backupPreviewMerge else strings.backupPreviewReplace,
    )
    append(" ")
    append(strings.backupPreviewConfirmNote)

    // §20. Where the file came from, and what may not mean the same thing here. A v1/v2 file has no
    // snapshot at all, and that is said as "unknown origin" rather than dressed up as compatibility:
    // an absent comparison is not a reassuring one.
    val device = preview.device
    if (device == null) {
        append("\n\n")
        append(strings.backupPreviewOriginUnknown)
    } else {
        append("\n\n")
        append(strings.backupPreviewOrigin(device.label))
        val checks = preview.migration
        if (checks.isEmpty()) {
            append(" ")
            append(strings.backupPreviewNoDifferences)
        } else {
            checks.forEach { check ->
                append("\n• ${check.title}: ${check.detail}")
            }
        }
    }
}

/** A retention window in the words the dropdown uses. Zero is "keep forever"; odd values still read true. */
private fun retentionWindowLabel(days: Int, strings: Strings): String = when (days) {
    0 -> strings.backupKeepForever
    30, 90, 180, 365 -> strings.backupDays(days)
    else -> Formatters.count(days, strings.countDay, strings.countDays)
}

/** The line under the button: why it is disabled, or what it would remove right now. */
private fun purgeableCaption(days: Int, count: Int, strings: Strings): String = when {
    days <= 0 -> strings.backupPurgeOff
    count == 0 -> strings.backupPurgeNothing
    else -> strings.backupPurgeCount(
        Formatters.count(count, strings.countSession, strings.countSessions),
    )
}

/** The MIME type the picker filters to and the backup is written as; a plain JSON document. */
private const val MIME_JSON = "application/json"
