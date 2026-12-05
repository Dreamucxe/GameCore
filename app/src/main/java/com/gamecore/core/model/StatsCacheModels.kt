package com.gamecore.core.model

import com.gamecore.core.common.Formatters

/**
 * The last CPU and temperature figures the monitor actually sampled, kept for the
 * Quick Settings tile.
 *
 * A tile is bound by the system whether or not GameCore is running, and it must not
 * start a sampler of its own — the app has exactly one sampling loop and a tile is
 * not allowed to become a second one. So the monitor writes each snapshot here while
 * it is already sampling, the tile reads the last value when the shade opens, and a
 * reading older than [STALE_AFTER_MILLIS] is reported as absent rather than shown as
 * current. The tile never claims a measurement it did not receive.
 */
data class CachedStats(
    val cpuPercent: Float?,
    val temperatureDeciCelsius: Int?,
    val capturedAtMillis: Long,
) {

    fun isFresh(nowMillis: Long, staleAfterMillis: Long = STALE_AFTER_MILLIS): Boolean =
        nowMillis - capturedAtMillis in 0..staleAfterMillis

    /**
     * `CPU 23% · 41°C`, or null when the reading is stale or carries neither figure.
     *
     * The separator is a middle dot with spaces, matching the rest of the app's
     * compact readouts. A missing figure is omitted rather than rendered as a dash:
     * `41°C` alone is honest, and a dash on a tile reads as zero.
     */
    fun summary(nowMillis: Long, staleAfterMillis: Long = STALE_AFTER_MILLIS): String? {
        if (!isFresh(nowMillis, staleAfterMillis)) return null
        val parts = buildList {
            cpuPercent?.let { add("CPU ${Formatters.percentValue(it)}") }
            temperatureDeciCelsius?.let { add(Formatters.temperatureShort(it)) }
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    companion object {
        /**
         * Five minutes. The monitor stops when the last screen or service that needs
         * it stops, so a figure older than this is almost certainly from before the
         * user left the app; showing it as live would be a lie the tile cannot
         * qualify in the space it has.
         */
        const val STALE_AFTER_MILLIS = 5 * 60_000L
    }
}
