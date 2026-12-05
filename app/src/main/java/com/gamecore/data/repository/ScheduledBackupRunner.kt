package com.gamecore.data.repository

import android.net.Uri
import com.gamecore.core.model.ScheduledBackupFailure
import com.gamecore.data.preferences.SecurePreferenceStore
import com.gamecore.service.BackupNotifier
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One scheduled backup run, shared by the weekly worker and the card's "Back up now".
 *
 * Keeping the run here rather than in the worker means a manual attempt and a
 * background attempt cannot differ in what they write, what they record or when they
 * notify. The mutex makes the two mutually exclusive: a user tapping "Back up now"
 * while WorkManager happens to be starting the weekly run waits for it instead of
 * producing two files a second apart.
 *
 * A failure is recorded on the schedule and — for a background run only — posted as a
 * notification. The manual run already reports its outcome on screen, so notifying
 * there would say the same thing twice.
 */
@Singleton
class ScheduledBackupRunner @Inject constructor(
    private val backups: BackupManager,
    private val preferences: SecurePreferenceStore,
    private val notifier: BackupNotifier,
) {

    private val mutex = Mutex()

    suspend fun run(notifyOnFailure: Boolean): ScheduledBackupOutcome = mutex.withLock {
        val schedule = preferences.backupSchedule.value.normalised()
        val folder = schedule.folderUri?.let(Uri::parse)
        if (!schedule.enabled || folder == null) return@withLock ScheduledBackupOutcome.NotConfigured

        val startedAt = System.currentTimeMillis()
        val write = runCatching { backups.exportTo(folder) }
            .getOrElse { ScheduledBackupWrite.Failed(ScheduledBackupFailure.UNKNOWN) }

        when (write) {
            is ScheduledBackupWrite.Written -> {
                preferences.updateBackupSchedule {
                    it.copy(
                        lastAttemptAtMillis = startedAt,
                        lastSuccessAtMillis = System.currentTimeMillis(),
                        lastFailure = null,
                    )
                }
                ScheduledBackupOutcome.Saved(write.fileName)
            }

            is ScheduledBackupWrite.Failed -> {
                preferences.updateBackupSchedule {
                    it.copy(
                        lastAttemptAtMillis = startedAt,
                        lastFailure = write.reason.name,
                    )
                }
                if (notifyOnFailure) notifier.notifyFailure(write.reason)
                ScheduledBackupOutcome.Failed(write.reason)
            }
        }
    }
}

/** What one run did, for the card's line and for the worker's log-free decision. */
sealed interface ScheduledBackupOutcome {
    data class Saved(val fileName: String) : ScheduledBackupOutcome

    data class Failed(val reason: ScheduledBackupFailure) : ScheduledBackupOutcome

    /** The switch is off or no folder has been chosen; nothing was attempted. */
    data object NotConfigured : ScheduledBackupOutcome
}
