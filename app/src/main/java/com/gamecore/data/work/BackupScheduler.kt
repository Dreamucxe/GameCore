package com.gamecore.data.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.gamecore.core.model.BackupSchedule
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps WorkManager's periodic work in step with the schedule the user chose.
 *
 * Called only when the switch, folder or interval changes — WorkManager itself
 * persists the work across reboots and app updates, so there is nothing to re-enqueue
 * on every launch. [ExistingPeriodicWorkPolicy.UPDATE] is the policy that lets an
 * interval change take effect without cancelling and recreating the work, which would
 * also reset its next run.
 *
 * The first run is deliberately soon (fifteen minutes) rather than a full interval
 * away: a user who has just chosen a folder expects to see a file appear, and waiting
 * a week to discover the folder is read-only is a bad way to learn it. After that the
 * chosen interval applies. "Back up now" exists for the impatient case and for
 * retrying after a failure.
 */
@Singleton
class BackupScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    fun sync(schedule: BackupSchedule) {
        val workManager = WorkManager.getInstance(context)
        if (!schedule.isReady) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }

        val request = PeriodicWorkRequestBuilder<BackupWorker>(
            schedule.intervalDays.toLong(),
            TimeUnit.DAYS,
        )
            .setInitialDelay(FIRST_RUN_DELAY_MINUTES, TimeUnit.MINUTES)
            // A backup that cannot fit on the device is a failure waiting to happen;
            // letting WorkManager defer until storage is healthy is kinder than
            // writing a truncated file and reporting it as a backup.
            .setConstraints(
                Constraints.Builder()
                    .setRequiresStorageNotLow(true)
                    .build(),
            )
            .addTag(WORK_TAG)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    companion object {
        const val UNIQUE_WORK_NAME = "gamecore.scheduled-backup"
        const val WORK_TAG = "gamecore.scheduled-backup"

        /** Long enough not to race the user out of the screen, short enough to be useful. */
        const val FIRST_RUN_DELAY_MINUTES = 15L
    }
}
