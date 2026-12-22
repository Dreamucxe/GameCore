package com.gamecore.domain.monitoring

import com.gamecore.core.common.DataSource
import com.gamecore.core.model.HudStat
import com.gamecore.core.screenread.ScreenReadValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The screen-read pair as readings, not as a fallback.
 *
 * The rule this file exists for is the one a future "just use the platform number when the game's is
 * missing" change would break: [HudStat.SCREEN_READ_FPS] and [HudStat.SCREEN_READ_PING] carry the game's
 * own claim about itself, tagged [DataSource.SCREEN_READ], and they are never filled from the platform
 * frame rate or GameCore's network probe. A missing number stays missing with the reader's reason.
 */
class ScreenReadHudTest {

    @Test
    fun `a live counter reading is its own stat with its own source`() {
        val fps = HudStatReader.read(
            stat = HudStat.SCREEN_READ_FPS,
            snapshot = null,
            screenRead = ScreenReadValues(fps = 58, ping = 41),
        )
        assertEquals("58", fps.value)
        assertEquals(DataSource.SCREEN_READ, fps.source)

        val ping = HudStatReader.read(
            stat = HudStat.SCREEN_READ_PING,
            snapshot = null,
            screenRead = ScreenReadValues(fps = 58, ping = 41),
        )
        assertEquals("41", ping.value)
        assertEquals(DataSource.SCREEN_READ, ping.source)
    }

    @Test
    fun `an uncalibrated game says so instead of borrowing the platform figure`() {
        val fps = HudStatReader.read(
            stat = HudStat.SCREEN_READ_FPS,
            snapshot = null,
            screenRead = ScreenReadValues(reason = "Screen reading is not running."),
        )
        assertNull(fps.value)
        assertEquals(DataSource.SCREEN_READ, fps.source)
        assertEquals("Screen reading is not running.", fps.reason)

        // The platform stat is a different stat and does not inherit the screen-read value.
        val platform = HudStatReader.read(HudStat.FRAME_RATE, snapshot = null)
        assertNull(platform.value)
        assertTrue(platform.reason == StatReading.AWAITING_REASON)
    }

    @Test
    fun `the stat label says the figure came off the game's screen`() {
        assertTrue(HudStat.SCREEN_READ_FPS.label.contains("on-screen"))
        assertTrue(HudStat.SCREEN_READ_PING.label.contains("on-screen"))
    }
}
