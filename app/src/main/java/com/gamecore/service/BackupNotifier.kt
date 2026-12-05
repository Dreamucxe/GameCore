package com.gamecore.service

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import com.gamecore.R
import com.gamecore.core.common.NotificationChannels
import com.gamecore.core.model.ScheduledBackupFailure
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The only notification a scheduled backup posts, and only when it fails.
 *
 * The two copy families are deliberately different: a missing folder needs the user
 * to choose it again, while a write error needs only a retry. Neither includes the
 * provider's exception text — that can carry a path or an account name, and it would
 * not help the person reading the shade.
 */
@Singleton
class BackupNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    fun notifyFailure(reason: ScheduledBackupFailure) {
        if (!NotificationChannels.areEnabled(context)) return
        val text = context.getString(
            when (reason) {
                ScheduledBackupFailure.PERMISSION,
                ScheduledBackupFailure.FOLDER -> R.string.notification_backup_failed_folder
                ScheduledBackupFailure.WRITE,
                ScheduledBackupFailure.UNKNOWN -> R.string.notification_backup_failed_write
            },
        )
        val notification = ServiceNotifications.backupFailure(context, text)
        // The permission can be revoked between the check above and the post; a
        // SecurityException here must never take down a worker that already did its
        // job of recording the failure.
        runCatching {
            NotificationManagerCompat.from(context)
                .notify(NotificationChannels.ID_BACKUP_FAILURE, notification)
        }
    }
}
