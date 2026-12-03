package com.gamecore.ui.threedstats

import com.gamecore.core.common.Formatters
import com.gamecore.core.common.valueOrNull
import com.gamecore.core.model.BatteryStatus
import com.gamecore.core.model.PerformanceSnapshot
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Where a core tile's fill came from. Printed on the tile so the screen never implies a measurement. */
enum class CoreLoadSource(val label: String) {
    /** `/proc/stat` per-core utilisation, when the device exposes it. */
    LOAD("LOAD"),

    /** `scaling_cur_freq / cpuinfo_max_freq`, an honest fallback and labelled as such. */
    FREQ("FREQ"),

    /** Nothing readable. The tile keeps its shape and says N/A. */
    NONE("N/A"),
}

/** One core's live values, already formatted for the canvas. */
data class CoreTileStats(
    val index: Int,
    val tier: CoreTier,
    val frequencyLabel: String,
    val loadFraction: Float?,
    val loadLabel: String,
    val source: CoreLoadSource,
    val isOnline: Boolean,
)

data class CpuStats(
    val coreCount: Int,
    val totalLoadPercent: Float?,
    val totalLoadLabel: String,
    val clusterSummary: String,
    val cores: List<CoreTileStats>,
    val layout: CoreLayout,
) {
    val meterFraction: Float? get() = totalLoadPercent?.div(100f)?.coerceIn(0f, 1f)
}

data class RamStats(
    val usedFraction: Float,
    val usedBytes: Long,
    val totalBytes: Long,
    val barCount: Int,
    val pairLabel: String,
) {
    val isAvailable: Boolean get() = totalBytes > 0L

    /** How much of the [index]th one-gigabyte bar is filled. The last bar is the partial one. */
    fun fillFor(index: Int): Float {
        if (!isAvailable || barCount <= 0) return 0f
        val lit = usedFraction.coerceIn(0f, 1f) * barCount
        return (lit - index).coerceIn(0f, 1f)
    }
}

data class BatteryStats(
    val levelPercent: Int?,
    val isCharging: Boolean,
    val isFull: Boolean,
    val statusLabel: String,
    val temperatureDeciCelsius: Int?,
)

data class ThermalStats(
    val celsius: Float?,
    val deciCelsius: Int?,
    val sourceLabel: String,
    val scaleMinCelsius: Float,
    val scaleMaxCelsius: Float,
) {
    val fraction: Float?
        get() {
            val value = celsius ?: return null
            val span = (scaleMaxCelsius - scaleMinCelsius).coerceAtLeast(1f)
            return ((value - scaleMinCelsius) / span).coerceIn(0f, 1f)
        }
}

data class RefreshStats(
    val currentHz: Float?,
    val peakHz: Float?,
    val isAdaptive: Boolean,
    val rateLabel: String,
    val modeLabel: String,
)

/**
 * Everything the 3D Stats screen draws, derived from one [PerformanceSnapshot].
 *
 * Kept separate from the composables so the mapping is testable without a device: a snapshot whose
 * per-core utilisation is absent must produce tiles labelled FREQ (or N/A), never a plausible number.
 */
data class ThreeDStatsUi(
    val cpu: CpuStats,
    val ram: RamStats,
    val battery: BatteryStats,
    val thermal: ThermalStats,
    val refresh: RefreshStats,
    val reducedEffects: Boolean,
    val hasSample: Boolean,
) {
    companion object {
        fun awaiting(reducedEffects: Boolean) = ThreeDStatsUi(
            cpu = CpuStats(
                coreCount = 0,
                totalLoadPercent = null,
                totalLoadLabel = "—",
                clusterSummary = "measuring",
                cores = emptyList(),
                layout = CoreLayout(emptyList(), isUniform = true),
            ),
            ram = RamStats(0f, 0L, 0L, 0, "—"),
            battery = BatteryStats(null, false, false, "Unknown", null),
            thermal = ThermalStats(null, null, "N/A", 20f, 80f),
            refresh = RefreshStats(null, null, false, "—", "N/A"),
            reducedEffects = reducedEffects,
            hasSample = false,
        )
    }
}

/**
 * Maps one monitor sample to the screen's own values.
 *
 * Nothing here invents a reading. A missing total CPU percentage stays null, a missing core load
 * stays null and is labelled with the source that was actually available, and a missing temperature
 * produces an empty tube rather than a mid-scale one.
 */
fun threeDStatsOf(snapshot: PerformanceSnapshot?, reducedEffects: Boolean): ThreeDStatsUi {
    if (snapshot == null) return ThreeDStatsUi.awaiting(reducedEffects)

    val cpu = snapshot.cpu
    val frequencies = cpu.frequenciesKHz.valueOrNull.orEmpty()
        .filter { it.coreIndex in 0 until cpu.coreCount }
        .associateBy { it.coreIndex }
    val perCore = cpu.perCorePercent.valueOrNull
    val layout = CoreClusterResolver.resolve(cpu.coreCount, cpu.frequenciesKHz.valueOrNull.orEmpty())

    val cores = (0 until cpu.coreCount).map { index ->
        val frequency = frequencies[index]
        val percent = perCore?.getOrNull(index)?.takeIf { it.isFinite() }?.coerceIn(0f, 100f)
        val frequencyLoad = frequency?.takeIf { it.isOnline }?.loadFraction
        val fraction = when {
            percent != null -> percent / 100f
            frequencyLoad != null -> frequencyLoad
            else -> null
        }
        val source = when {
            percent != null -> CoreLoadSource.LOAD
            frequencyLoad != null -> CoreLoadSource.FREQ
            else -> CoreLoadSource.NONE
        }
        CoreTileStats(
            index = index,
            tier = layout.tierOf(index),
            frequencyLabel = when {
                frequency == null -> "—"
                !frequency.isOnline -> "OFF"
                frequency.currentKHz <= 0L -> "—"
                else -> Formatters.frequencyKHz(frequency.currentKHz)
            },
            loadFraction = fraction,
            loadLabel = fraction?.let { Formatters.percent(it, decimals = 0) } ?: "N/A",
            source = source,
            isOnline = frequency?.isOnline ?: true,
        )
    }

    val total = cpu.overallPercent.valueOrNull?.takeIf { it.isFinite() }?.coerceIn(0f, 100f)
    val clusterSummary = if (layout.isUniform || layout.clusters.size <= 1) {
        Formatters.count(cpu.coreCount, "core")
    } else {
        layout.clusters.joinToString("+") { it.cores.size.toString() }
    }

    val memory = snapshot.memory
    val totalGb = memory.totalBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    val barCount = if (memory.totalBytes <= 0L) {
        0
    } else {
        ceil(totalGb).toInt().coerceIn(1, MAX_RAM_BARS)
    }

    val battery = snapshot.battery
    val level = battery.levelPercent.takeIf { it in 0..100 }
    val charging = battery.isCharging || battery.status == BatteryStatus.CHARGING

    val cpuTemperature = snapshot.thermal.cpuTemperatureDeciCelsius.valueOrNull
    val batteryTemperature = battery.temperatureDeciCelsius.valueOrNull
    val deci = cpuTemperature ?: batteryTemperature
    val celsius = deci?.div(10f)
    val scaleMin = min(DEFAULT_TEMP_MIN, ((celsius ?: DEFAULT_TEMP_MIN) - 5f).let { floor(it / 5f) * 5f })
    val scaleMax = max(DEFAULT_TEMP_MAX, ((celsius ?: DEFAULT_TEMP_MAX) + 5f).let { ceil(it / 5f) * 5f })

    val display = snapshot.display
    val hz = display.currentRefreshRate.valueOrNull
    val rates = display.supportedRates.valueOrNull.orEmpty().filter { it > 0f }
    val adaptive = rates.distinctBy { it.toInt() }.size > 1

    return ThreeDStatsUi(
        cpu = CpuStats(
            coreCount = cpu.coreCount,
            totalLoadPercent = total,
            totalLoadLabel = total?.let { Formatters.percentValue(it, decimals = 0) } ?: "—",
            clusterSummary = clusterSummary,
            cores = cores,
            layout = layout,
        ),
        ram = RamStats(
            usedFraction = memory.usedFraction,
            usedBytes = memory.usedBytes,
            totalBytes = memory.totalBytes,
            barCount = barCount,
            pairLabel = if (memory.totalBytes > 0L) {
                Formatters.memoryPair(memory.usedBytes, memory.totalBytes)
            } else {
                "—"
            },
        ),
        battery = BatteryStats(
            levelPercent = level,
            isCharging = charging,
            isFull = battery.status == BatteryStatus.FULL,
            statusLabel = battery.status.label,
            temperatureDeciCelsius = batteryTemperature,
        ),
        thermal = ThermalStats(
            celsius = celsius,
            deciCelsius = deci,
            sourceLabel = when {
                cpuTemperature != null -> "CPU sensor"
                batteryTemperature != null -> "Battery sensor"
                else -> "N/A"
            },
            scaleMinCelsius = scaleMin,
            scaleMaxCelsius = scaleMax,
        ),
        refresh = RefreshStats(
            currentHz = hz,
            peakHz = rates.maxOrNull(),
            isAdaptive = adaptive,
            rateLabel = hz?.let { Formatters.hertz(it) } ?: "—",
            modeLabel = when {
                hz == null -> "N/A"
                adaptive -> "Adaptive"
                else -> "Single-rate panel"
            },
        ),
        reducedEffects = reducedEffects,
        hasSample = true,
    )
}

/** At most twelve bars, so a 24 GB phone still fits the module rather than drawing hairlines. */
const val MAX_RAM_BARS = 12

private const val DEFAULT_TEMP_MIN = 20f
private const val DEFAULT_TEMP_MAX = 80f
