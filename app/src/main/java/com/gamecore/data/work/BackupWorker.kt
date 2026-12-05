package com.gamecore.data.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.gamecore.data.repository.ScheduledBackupRunner
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * The weekly backup, run by WorkManager.
 *
 * The runner owns the outcome, including recording a failure and posting the one
 * notification the feature sends. This worker therefore reports success once the
 * attempt has been made: returning `retry` would make WorkManager re-run a folder
 * that is still missing every few hours and post the same notification each time.
 * The next scheduled period is the retry, and "Back up now" is the immediate one.
 *
 * Dependencies arrive through an entry point rather than `@HiltWorker` so WorkManager
 * does not need a custom factory in the Application — the default initializer can
 * construct this class on any process start, including the one WorkManager creates
 * after a reboot.
 */
class BackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val runner = EntryPointAccessors
            .fromApplication(applicationContext, BackupWorkerEntryPoint::class.java)
            .scheduledBackupRunner()
        runCatching { runner.run(notifyOnFailure = true) }
        return Result.success()
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface BackupWorkerEntryPoint {
    fun scheduledBackupRunner(): ScheduledBackupRunner
}
