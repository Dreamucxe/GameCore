package com.gamecore.ui.threedstats

import com.gamecore.core.common.AccessLevel
import com.gamecore.core.common.DataSource
import com.gamecore.core.common.Observed
import com.gamecore.core.model.BatteryReading
import com.gamecore.core.model.BatteryStatus
import com.gamecore.core.model.ChargingSource
import com.gamecore.core.model.CoreFrequency
import com.gamecore.core.model.CpuReading
import com.gamecore.core.model.DisplayReading
import com.gamecore.core.model.MemoryReading
import com.gamecore.core.model.NetworkReading
import com.gamecore.core.model.NetworkTransport
import com.gamecore.core.model.PerformanceSnapshot
import com.gamecore.core.model.StorageReading
import com.gamecore.core.model.ThermalReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The snapshot-to-screen mapping, tested without a device.
 *
 * The rules under test are the honest-data rules from the brief: per-core load is used only when it
 * exists, a frequency-derived fill is labelled FREQ, a missing sensor is N/A rather than a mid-scale
 * guess, and RAM bars scale from the reported total instead of a reference phone.
 */
class ThreeDStatsStateTest {

    private val gb = 1024L * 1024L * 1024L

    private fun frequenciesFor(coreCount: Int, primeCores: Int = coreCount / 2): List<CoreFrequency> =
        (0 until coreCount).map { index ->
            CoreFrequency(
                coreIndex = index,
                currentKHz = if (index < primeCores) 1_400_000L else 900_000L,
                minKHz = 300_000L,
                maxKHz = if (index < primeCores) 1_800_000L else 2_800_000L,
                isOnline = true,
            )
        }

    private fun snapshot(
        coreCount: Int = 8,
        perCore: List<Float>? = listOf(40f, 41f, 42f, 43f, 44f, 45f, 46f, 47f),
        frequencies: List<CoreFrequency>? = frequenciesFor(8),
        cpuTemperatureDeci: Int? = null,
        batteryTemperatureDeci: Int? = 315,
        levelPercent: Int = 72,
        charging: Boolean = false,
        status: BatteryStatus = BatteryStatus.DISCHARGING,
        totalRamBytes: Long = 8L * gb,
        usedRamBytes: Long = 5L * gb,
        currentHz: Float? = 120f,
        supportedRates: List<Float>? = listOf(120f, 90f, 60f),
    ): PerformanceSnapshot = PerformanceSnapshot(
        capturedAtMillis = 1_000L,
        cpu = CpuReading(
            coreCount = coreCount,
            overallPercent = Observed.of(46f, DataSource.PROC_FS),
            perCorePercent = perCore?.let { Observed.of(it, DataSource.PROC_FS) }
                ?: Observed.notPresent("Per-core counters are blocked"),
            frequenciesKHz = frequencies?.let { Observed.of(it, DataSource.SYS_FS) }
                ?: Observed.notPresent("cpufreq is not readable"),
            loadAverage = Observed.notPresent("Not used here"),
            temperatureDeciCelsius = Observed.notPresent("Not used here"),
        ),
        memory = MemoryReading(
            totalBytes = totalRamBytes,
            availableBytes = (totalRamBytes - usedRamBytes).coerceAtLeast(0L),
            cachedBytes = Observed.notPresent("Not used here"),
            freeBytes = Observed.notPresent("Not used here"),
            swapTotalBytes = Observed.notPresent("Not used here"),
            swapFreeBytes = Observed.notPresent("Not used here"),
            lowMemoryThresholdBytes = Observed.notPresent("Not used here"),
            isLowMemory = false,
        ),
        battery = BatteryReading(
            levelPercent = levelPercent,
            isCharging = charging,
            chargingSource = if (charging) ChargingSource.USB else ChargingSource.NONE,
            status = status,
            health = Observed.notPresent("Not used here"),
            temperatureDeciCelsius = batteryTemperatureDeci?.let {
                Observed.of(it, DataSource.BATTERY_BROADCAST)
            } ?: Observed.notPresent("No battery temperature"),
            voltageMilliVolts = Observed.notPresent("Not used here"),
            currentMicroAmps = Observed.notPresent("Not used here"),
            isPowerSaveMode = false,
        ),
        thermal = ThermalReading(
            status = Observed.notPresent("Not used here"),
            cpuTemperatureDeciCelsius = cpuTemperatureDeci?.let {
                Observed.of(it, DataSource.SYS_FS)
            } ?: Observed.notPresent("No CPU thermal zone"),
            sensors = Observed.notPresent("Not used here"),
            statusSupported = false,
        ),
        storage = StorageReading(128L * gb, 64L * gb),
        display = DisplayReading(
            widthPixels = 1080,
            heightPixels = 2400,
            densityDpi = 420,
            currentRefreshRate = currentHz?.let { Observed.of(it, DataSource.DISPLAY_MANAGER) }
                ?: Observed.notPresent("No display rate"),
            supportedRates = supportedRates?.let { Observed.of(it, DataSource.DISPLAY_MANAGER) }
                ?: Observed.notPresent("No supported rates"),
            activeMode = Observed.notPresent("Not used here"),
            modes = Observed.notPresent("Not used here"),
            rotationDegrees = 0,
            isHdr = false,
        ),
        network = NetworkReading(
            transport = NetworkTransport.NONE,
            isConnected = false,
            isMetered = false,
            isVpnActive = false,
            linkDownstreamKbps = Observed.notPresent("Not used here"),
            linkUpstreamKbps = Observed.notPresent("Not used here"),
            totalRxBytes = Observed.notPresent("Not used here"),
            totalTxBytes = Observed.notPresent("Not used here"),
            rxRateBytesPerSecond = Observed.notPresent("Not used here"),
            txRateBytesPerSecond = Observed.notPresent("Not used here"),
            signalStrengthDbm = Observed.notPresent("Not used here"),
        ),
        frameRate = Observed.notPresent("Not used here"),
        latency = Observed.notPresent("Not used here"),
        gpu = Observed.notPresent("Not used here"),
        accessLevel = AccessLevel.NORMAL,
    )

    @Test
    fun `no snapshot is an honest awaiting state`() {
        val ui = threeDStatsOf(null, reducedEffects = true)
        assertFalse(ui.hasSample)
        assertTrue(ui.reducedEffects)
        assertTrue(ui.cpu.cores.isEmpty())
        assertEquals("—", ui.cpu.totalLoadLabel)
        assertEquals("N/A", ui.thermal.sourceLabel)
    }

    @Test
    fun `per-core load is preferred and labelled LOAD`() {
        val ui = threeDStatsOf(snapshot(), reducedEffects = false)
        assertTrue(ui.hasSample)
        assertEquals(CoreLoadSource.LOAD, ui.cpu.cores[0].source)
        assertEquals("42%", ui.cpu.cores[2].loadLabel)
        assertEquals(0.42f, ui.cpu.cores[2].loadFraction!!, 0.001f)
    }

    @Test
    fun `frequency fallback is labelled FREQ and never LOAD`() {
        val ui = threeDStatsOf(snapshot(perCore = null), reducedEffects = false)
        assertEquals(CoreLoadSource.FREQ, ui.cpu.cores[0].source)
        assertEquals("FREQ", ui.cpu.cores[0].source.label)
        assertNotNull(ui.cpu.cores[0].loadFraction)
    }

    @Test
    fun `nothing readable is N A rather than a fabricated percentage`() {
        val ui = threeDStatsOf(
            snapshot(perCore = null, frequencies = null),
            reducedEffects = false,
        )
        assertEquals(CoreLoadSource.NONE, ui.cpu.cores[0].source)
        assertEquals("N/A", ui.cpu.cores[0].loadLabel)
        assertNull(ui.cpu.cores[0].loadFraction)
        assertEquals("—", ui.cpu.cores[0].frequencyLabel)
    }

    @Test
    fun `an offline core says OFF and is dimmed`() {
        val offline = frequenciesFor(8).map {
            if (it.coreIndex == 3) it.copy(isOnline = false, currentKHz = 0L) else it
        }
        val ui = threeDStatsOf(snapshot(perCore = null, frequencies = offline), reducedEffects = false)
        assertFalse(ui.cpu.cores[3].isOnline)
        assertEquals("OFF", ui.cpu.cores[3].frequencyLabel)
        assertEquals(CoreLoadSource.NONE, ui.cpu.cores[3].source)
        assertEquals("N/A", ui.cpu.cores[3].loadLabel)
    }

    @Test
    fun `unknown battery level is null rather than zero`() {
        val ui = threeDStatsOf(
            snapshot(levelPercent = -1, status = BatteryStatus.UNKNOWN),
            reducedEffects = false,
        )
        assertNull(ui.battery.levelPercent)
        assertEquals("Unknown", ui.battery.statusLabel)
    }

    @Test
    fun `charging and full keep their own states`() {
        val charging = threeDStatsOf(
            snapshot(levelPercent = 44, charging = true, status = BatteryStatus.CHARGING),
            reducedEffects = false,
        )
        assertTrue(charging.battery.isCharging)
        assertFalse(charging.battery.isFull)

        val full = threeDStatsOf(
            snapshot(levelPercent = 100, status = BatteryStatus.FULL),
            reducedEffects = false,
        )
        assertTrue(full.battery.isFull)
    }

    @Test
    fun `eighty five degrees uses the CPU sensor and extends the scale`() {
        val ui = threeDStatsOf(snapshot(cpuTemperatureDeci = 850), reducedEffects = false)
        assertEquals(85f, ui.thermal.celsius!!, 0.001f)
        assertEquals("CPU sensor", ui.thermal.sourceLabel)
        assertTrue(ui.thermal.scaleMaxCelsius >= 85f)
        assertTrue(ui.thermal.fraction!! in 0f..1f)
    }

    @Test
    fun `battery temperature is the labelled fallback`() {
        val ui = threeDStatsOf(
            snapshot(cpuTemperatureDeci = null, batteryTemperatureDeci = 321),
            reducedEffects = false,
        )
        assertEquals(32.1f, ui.thermal.celsius!!, 0.001f)
        assertEquals("Battery sensor", ui.thermal.sourceLabel)
    }

    @Test
    fun `no temperature is an empty neutral tube`() {
        val ui = threeDStatsOf(
            snapshot(cpuTemperatureDeci = null, batteryTemperatureDeci = null),
            reducedEffects = false,
        )
        assertNull(ui.thermal.celsius)
        assertNull(ui.thermal.fraction)
        assertEquals("N/A", ui.thermal.sourceLabel)
    }

    @Test
    fun `three gigabytes draws three bars`() {
        val ui = threeDStatsOf(
            snapshot(totalRamBytes = 3L * gb, usedRamBytes = gb + gb / 2),
            reducedEffects = false,
        )
        assertEquals(3, ui.ram.barCount)
        assertEquals(0.5f, ui.ram.usedFraction, 0.001f)
    }

    @Test
    fun `sixteen gigabytes is capped at twelve bars`() {
        val ui = threeDStatsOf(
            snapshot(totalRamBytes = 16L * gb, usedRamBytes = 8L * gb),
            reducedEffects = false,
        )
        assertEquals(MAX_RAM_BARS, ui.ram.barCount)
        assertEquals(0.5f, ui.ram.usedFraction, 0.001f)
    }

    @Test
    fun `adaptive panel reports peak and mode`() {
        val ui = threeDStatsOf(snapshot(currentHz = 90f), reducedEffects = false)
        assertEquals(90f, ui.refresh.currentHz!!, 0.001f)
        assertEquals(120f, ui.refresh.peakHz!!, 0.001f)
        assertTrue(ui.refresh.isAdaptive)
        assertEquals("Adaptive", ui.refresh.modeLabel)
    }

    @Test
    fun `single rate panel is named as such`() {
        val ui = threeDStatsOf(
            snapshot(currentHz = 60f, supportedRates = listOf(60f)),
            reducedEffects = false,
        )
        assertFalse(ui.refresh.isAdaptive)
        assertEquals("Single-rate panel", ui.refresh.modeLabel)
    }

    @Test
    fun `missing display rate is N A`() {
        val ui = threeDStatsOf(
            snapshot(currentHz = null, supportedRates = null),
            reducedEffects = false,
        )
        assertNull(ui.refresh.currentHz)
        assertEquals("—", ui.refresh.rateLabel)
        assertEquals("N/A", ui.refresh.modeLabel)
    }

    @Test
    fun `zero and one hundred percent are both real readings`() {
        val zero = threeDStatsOf(snapshot(perCore = List(8) { 0f }), reducedEffects = false)
        assertEquals("0%", zero.cpu.cores[0].loadLabel)
        assertEquals(CoreLoadSource.LOAD, zero.cpu.cores[0].source)

        val full = threeDStatsOf(snapshot(perCore = List(8) { 100f }), reducedEffects = false)
        assertEquals("100%", full.cpu.cores[0].loadLabel)
        assertEquals(1f, full.cpu.cores[0].loadFraction!!, 0.001f)
    }

    @Test
    fun `each common panel rate is reported without inventing a peak`() {
        listOf(60f, 90f, 120f, 144f).forEach { hz ->
            val ui = threeDStatsOf(
                snapshot(currentHz = hz, supportedRates = listOf(hz, hz / 2f)),
                reducedEffects = false,
            )
            assertEquals("current $hz", hz, ui.refresh.currentHz!!, 0.001f)
            assertEquals("peak $hz", hz, ui.refresh.peakHz!!, 0.001f)
            assertTrue("adaptive $hz", ui.refresh.isAdaptive)
        }
    }

    @Test
    fun `cluster summary follows the detected layout`() {
        val ui = threeDStatsOf(snapshot(), reducedEffects = false)
        assertEquals("4+4", ui.cpu.clusterSummary)
    }
}
