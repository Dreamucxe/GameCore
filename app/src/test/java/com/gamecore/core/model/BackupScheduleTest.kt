package com.gamecore.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The scheduled-backup model's defaults and clamps.
 *
 * The screen is not the only writer: a restored preference file, a hand-edited one or
 * a future build can all produce an interval outside the offered list. [normalised]
 * is the single gate every read and write passes through, so these tests pin the two
 * promises the worker relies on — weekly is the default, and an interval is always
 * something WorkManager can actually schedule.
 */
class BackupScheduleTest {

    @Test
    fun `a fresh schedule is off, weekly and not ready`() {
        val schedule = BackupSchedule()

        assertFalse(schedule.enabled)
        assertNull(schedule.folderUri)
        assertEquals(7, schedule.intervalDays)
        assertFalse(schedule.isReady)
    }

    @Test
    fun `ready needs both the switch and a folder`() {
        assertFalse(BackupSchedule(enabled = true).isReady)
        assertFalse(BackupSchedule(folderUri = "content://tree/backups").isReady)
        assertTrue(
            BackupSchedule(
                enabled = true,
                folderUri = "content://tree/backups",
            ).isReady,
        )
    }

    @Test
    fun `an interval below one day is raised to a day`() {
        assertEquals(1, BackupSchedule(intervalDays = 0).normalised().intervalDays)
        assertEquals(1, BackupSchedule(intervalDays = -30).normalised().intervalDays)
    }

    @Test
    fun `an interval above thirty days is lowered to thirty`() {
        assertEquals(30, BackupSchedule(intervalDays = 400).normalised().intervalDays)
    }

    @Test
    fun `an offered interval is left exactly as chosen`() {
        BackupSchedule.INTERVAL_OPTIONS.forEach { days ->
            assertEquals(days, BackupSchedule(intervalDays = days).normalised().intervalDays)
        }
    }

    @Test
    fun `a blank folder is no folder`() {
        assertNull(BackupSchedule(folderUri = "").normalised().folderUri)
        assertNull(BackupSchedule(folderUri = "   ").normalised().folderUri)
    }
}
