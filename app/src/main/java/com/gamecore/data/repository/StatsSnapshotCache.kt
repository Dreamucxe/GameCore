package com.gamecore.data.repository

import android.content.Context
import com.gamecore.core.common.Observed
import com.gamecore.core.model.CachedStats
import com.gamecore.core.model.PerformanceSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The last CPU and temperature reading, for surfaces that are not allowed to sample.
 *
 * The Quick Settings tile is bound by SystemUI and has no lifecycle of its own to
 * subscribe to [com.gamecore.domain.monitoring.PerformanceMonitor]. Starting a
 * collector there would keep the whole sampling loop alive for as long as the tile
 * existed — a second reason for the device to read `/proc/stat` — which is exactly
 * what the monitor's `WhileSubscribed` design exists to prevent. So the monitor
 * records each snapshot it already took, and the tile reads the last one.
 *
 * The cache is deliberately a plain preference file rather than the encrypted
 * settings store: it holds a CPU percentage and a temperature, neither of which is
 * personal, and the tile must be able to read it without a Keystore round trip on
 * the main thread when the shade opens. It is written at most every
 * [PERSIST_EVERY_MILLIS] so a one-second sampling loop does not cause a disk write
 * every second; the in-memory value is always current while the process lives.
 */
@Singleton
class StatsSnapshotCache @Inject constructor(
    @ApplicationContext context: Context,
) {

    private val prefs = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var memory: CachedStats? = null

    @Volatile
    private var lastPersistedAtMillis: Long = 0L

    /** Called by the monitor for every snapshot it captures, including one-shot samples. */
    fun record(snapshot: PerformanceSnapshot) {
        val reading = CachedStats(
            cpuPercent = (snapshot.cpu.overallPercent as? Observed.Value)?.value,
            temperatureDeciCelsius = (snapshot.primaryTemperatureDeciCelsius as? Observed.Value)?.value,
            capturedAtMillis = snapshot.capturedAtMillis,
        )
        val first = memory == null
        memory = reading

        val now = System.currentTimeMillis()
        if (!first && now - lastPersistedAtMillis < PERSIST_EVERY_MILLIS) return
        lastPersistedAtMillis = now
        val editor = prefs.edit().putLong(KEY_CAPTURED_AT, reading.capturedAtMillis)
        val cpu = reading.cpuPercent
        if (cpu == null) editor.remove(KEY_CPU) else editor.putFloat(KEY_CPU, cpu)
        val temperature = reading.temperatureDeciCelsius
        if (temperature == null) {
            editor.remove(KEY_TEMPERATURE)
        } else {
            editor.putInt(KEY_TEMPERATURE, temperature)
        }
        editor.apply()
    }

    /** The most recent reading, from memory while the process lives, otherwise from disk. */
    fun latest(): CachedStats? {
        memory?.let { return it }
        if (!prefs.contains(KEY_CAPTURED_AT)) return null
        val capturedAt = prefs.getLong(KEY_CAPTURED_AT, 0L)
        if (capturedAt <= 0L) return null
        return CachedStats(
            cpuPercent = if (prefs.contains(KEY_CPU)) prefs.getFloat(KEY_CPU, 0f) else null,
            temperatureDeciCelsius = if (prefs.contains(KEY_TEMPERATURE)) {
                prefs.getInt(KEY_TEMPERATURE, 0)
            } else {
                null
            },
            capturedAtMillis = capturedAt,
        ).also { memory = it }
    }

    private companion object {
        const val FILE_NAME = "gamecore-stats-cache"
        const val KEY_CPU = "cpu_percent"
        const val KEY_TEMPERATURE = "temperature_deci_celsius"
        const val KEY_CAPTURED_AT = "captured_at_millis"

        /** Two writes a minute is enough to survive process death without costing the loop an I/O each tick. */
        const val PERSIST_EVERY_MILLIS = 30_000L
    }
}
