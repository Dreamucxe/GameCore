package com.gamecore.core.model

/**
 * The user's scheduled-backup choice, stored beside the rest of Settings.
 *
 * [folderUri] is a Storage Access Framework tree URI, not a path: the user picks the
 * folder once, GameCore takes a persistable grant on it, and every later run writes
 * through the provider. That is also why the URI is deliberately absent from the
 * config backup — a grant belongs to one device and one install, and restoring a URI
 * that this install cannot write to would turn a restored schedule into a weekly
 * failure notification.
 *
 * [lastFailure] carries a [ScheduledBackupFailure] name rather than a message so the
 * stored value is stable across translations and can be mapped to copy at display
 * time. It is cleared by the next successful run.
 */
data class BackupSchedule(
    val enabled: Boolean = false,
    val folderUri: String? = null,
    val intervalDays: Int = DEFAULT_INTERVAL_DAYS,
    val lastAttemptAtMillis: Long? = null,
    val lastSuccessAtMillis: Long? = null,
    val lastFailure: String? = null,
) {

    /** True only when a run has both a folder and the switch. */
    val isReady: Boolean get() = enabled && !folderUri.isNullOrBlank()

    /**
     * Bounds the interval to what WorkManager can actually schedule and what the
     * screen offers. A hand-edited file with 0 or 400 days becomes a valid weekly
     * schedule instead of a worker that never runs or one that runs constantly.
     */
    fun normalised(): BackupSchedule = copy(
        folderUri = folderUri?.takeIf { it.isNotBlank() },
        intervalDays = intervalDays.coerceIn(MIN_INTERVAL_DAYS, MAX_INTERVAL_DAYS),
    )

    companion object {
        /** Weekly is the default the roadmap asked for. */
        const val DEFAULT_INTERVAL_DAYS = 7

        const val MIN_INTERVAL_DAYS = 1
        const val MAX_INTERVAL_DAYS = 30

        /** Daily, weekly, every thirty days — the three choices the card offers. */
        val INTERVAL_OPTIONS = listOf(1, DEFAULT_INTERVAL_DAYS, MAX_INTERVAL_DAYS)
    }
}

/**
 * Why a scheduled run could not write its file, reduced to the cases the UI can act on.
 *
 * The enum name, not an exception message, is what [BackupSchedule.lastFailure] stores:
 * a provider's error text can contain a path or an account name, and the notification
 * and the card only need to know whether the folder is unreachable or the write failed.
 */
enum class ScheduledBackupFailure {
    /** The persisted SAF grant is gone or read-only, so the folder must be chosen again. */
    PERMISSION,

    /** The tree URI resolved to no document, or the provider refused to create a file. */
    FOLDER,

    /** The folder accepted a document but writing its bytes failed. */
    WRITE,

    /** Anything unexpected; the UI still tells the user the run failed. */
    UNKNOWN,
}
