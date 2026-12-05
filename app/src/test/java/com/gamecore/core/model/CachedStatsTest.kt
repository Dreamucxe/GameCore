package com.gamecore.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Quick Settings tile's reading rules.
 *
 * The tile cannot qualify a number the way a screen can, so the cache draws a hard
 * line at [CachedStats.STALE_AFTER_MILLIS] and the summary drops whichever figure was
 * not measured. These tests pin both: a stale reading produces no line at all, and a
 * half reading still says the half it has rather than inventing a zero for the rest.
 */
class CachedStatsTest {

    private val now = 1_000_000_000L

    @Test
    fun `a fresh reading carries CPU and temperature in that order`() {
        val reading = CachedStats(
            cpuPercent = 23.4f,
            temperatureDeciCelsius = 410,
            capturedAtMillis = now - 1_000,
        )

        assertEquals("CPU 23% · 41°C", reading.summary(now))
    }

    @Test
    fun `a reading with only CPU says only CPU`() {
        val reading = CachedStats(cpuPercent = 12f, temperatureDeciCelsius = null, capturedAtMillis = now)

        assertEquals("CPU 12%", reading.summary(now))
    }

    @Test
    fun `a reading with only temperature says only temperature`() {
        val reading = CachedStats(cpuPercent = null, temperatureDeciCelsius = 385, capturedAtMillis = now)

        assertEquals("39°C", reading.summary(now))
    }

    @Test
    fun `a reading with neither figure has no summary`() {
        val reading = CachedStats(cpuPercent = null, temperatureDeciCelsius = null, capturedAtMillis = now)

        assertNull(reading.summary(now))
    }

    @Test
    fun `a reading at the staleness boundary is still current`() {
        val reading = CachedStats(
            cpuPercent = 10f,
            temperatureDeciCelsius = 400,
            capturedAtMillis = now - CachedStats.STALE_AFTER_MILLIS,
        )

        assertTrue(reading.isFresh(now))
        assertEquals("CPU 10% · 40°C", reading.summary(now))
    }

    @Test
    fun `a reading past the boundary is not shown`() {
        val reading = CachedStats(
            cpuPercent = 10f,
            temperatureDeciCelsius = 400,
            capturedAtMillis = now - CachedStats.STALE_AFTER_MILLIS - 1,
        )

        assertFalse(reading.isFresh(now))
        assertNull(reading.summary(now))
    }

    @Test
    fun `a timestamp from the future is not treated as fresh`() {
        val reading = CachedStats(cpuPercent = 10f, temperatureDeciCelsius = 400, capturedAtMillis = now + 1)

        assertFalse(reading.isFresh(now))
    }
}
