package com.gamecore.data.database

import com.gamecore.core.common.TextSanitizer
import com.gamecore.core.model.ColorCodec
import com.gamecore.core.model.ColorCorrection
import com.gamecore.core.model.ColorPreset
import com.gamecore.core.model.ColorVisionFilter
import com.gamecore.core.model.CpuAffinityPreset
import com.gamecore.core.model.CrosshairDesign
import com.gamecore.core.model.CrosshairPreset
import com.gamecore.core.model.DisplaySize
import com.gamecore.core.model.FractionPoint
import com.gamecore.core.model.GameProfile
import com.gamecore.core.model.GameSession
import com.gamecore.core.model.GammaMode
import com.gamecore.core.model.HudLayout
import com.gamecore.core.model.HudStat
import com.gamecore.core.model.HudWidget
import com.gamecore.core.model.LatencyLog
import com.gamecore.core.model.NetworkTransport
import com.gamecore.core.model.ThermalClass
import com.gamecore.core.model.PerformanceMode
import com.gamecore.core.model.ResolutionScale
import com.gamecore.core.model.ScreenOrientationLock
import com.gamecore.core.model.SessionEvent
import com.gamecore.core.model.SessionEventKind
import com.gamecore.core.model.SessionSample
import com.gamecore.core.model.SessionTrendAggregate
import com.gamecore.core.model.SessionTrendSession
import com.gamecore.core.model.StopReason
import com.gamecore.core.model.VolumeTriggerBinding
import com.gamecore.core.model.VolumeTriggerConfig
import com.gamecore.core.model.VolumeTriggerPressMode
import java.time.LocalDate

/**
 * Entity ↔ model conversion, and the one place enum names and user text cross the boundary.
 *
 * Two rules are enforced here rather than trusted to callers:
 *
 * **Enum names are parsed defensively.** `valueOf` throws on an unrecognised name, and an
 * unrecognised name is not hypothetical — it is what a row written by a newer version of
 * GameCore looks like to an older one, and what a hand-edited database looks like always.
 * Every read falls back to a sane default instead of crashing the Games screen.
 *
 * **User and third-party text is sanitised on the way in.** Profile labels come from another
 * app's manifest, layout and preset names come from the user, and all three are drawn into
 * overlay windows and notifications. §24A.4 asks for sanitisation before storage *and* before
 * render; this is the before-storage half, and it is on the only path into the tables.
 */
internal object Mappers {

    // ------------------------------------------------------------------- profiles

    fun toEntity(profile: GameProfile, nowMillis: Long): GameProfileEntity = GameProfileEntity(
        packageName = profile.packageName,
        label = TextSanitizer.sanitizeName(profile.label).ifBlank { profile.packageName },
        isEnabled = profile.isEnabled,
        targetRefreshRate = profile.targetRefreshRate,
        brightnessPercent = profile.brightnessPercent?.coerceIn(0, 100),
        rotationLock = profile.rotationLock?.name,
        screenTimeoutMillis = profile.screenTimeoutMillis,
        mediaVolumePercent = profile.mediaVolumePercent?.coerceIn(0, 100),
        enableDoNotDisturb = profile.enableDoNotDisturb,
        showFloatingButton = profile.showFloatingButton,
        showPerformancePill = profile.showPerformancePill,
        showCrosshair = profile.showCrosshair,
        hudLayoutId = profile.hudLayoutId,
        crosshairPresetId = profile.crosshairPresetId,
        colorPresetId = profile.colorPresetId,
        displaySize = profile.displaySize?.argument,
        resolutionOverride = profile.resolutionOverride?.name,
        performanceMode = profile.performanceMode.name,
        useShizukuOptimizations = profile.useShizukuOptimizations,
        trackSession = profile.trackSession,
        freeRamOnLaunch = profile.freeRamOnLaunch,
        cpuAffinity = profile.cpuAffinity?.name,
        // 3.5 smart features. Enum stored by name like every other enum here; the numeric parameters are
        // clamped/validated on the way back in toModel, so a hand-edited row cannot feed the machines junk.
        thermalDownshiftEnabled = profile.thermalDownshiftEnabled,
        thermalLimitDeciCelsius = profile.thermalLimitDeciCelsius,
        thermalStatusFloor = profile.thermalStatusFloor?.name,
        thermalFloorRateHz = profile.thermalFloorRateHz,
        thermalHysteresisDeciCelsius = profile.thermalHysteresisDeciCelsius,
        thermalSustainHotMillis = profile.thermalSustainHotMillis,
        thermalSustainCoolMillis = profile.thermalSustainCoolMillis,
        thermalMinIntervalMillis = profile.thermalMinIntervalMillis,
        networkCheckEnabled = profile.networkCheckEnabled,
        networkPreLaunchWarn = profile.networkPreLaunchWarn,
        networkAlertsEnabled = profile.networkAlertsEnabled,
        fullPerformanceEnabled = profile.fullPerformanceEnabled,
        // Instant Replay (§3.6). Passed straight through; the buffer window is clamped to the allowed
        // set in toModel, not here, so the stored column is only ever a value the picker could produce.
        instantReplayEnabled = profile.instantReplayEnabled,
        instantReplayBufferSeconds = profile.instantReplayBufferSeconds,
        instantReplayIncludeAudio = profile.instantReplayIncludeAudio,
        // Charge bypass (§3.5 power). Plain NOT-NULL Boolean, passed straight through.
        chargeBypassEnabled = profile.chargeBypassEnabled,
        // Volume-button point trigger (§3.7). Stored raw across nine flat columns; the point's fractions
        // and the hold are clamped on read in toModel, not here, matching this file's store-raw discipline.
        // A null binding writes a null mode column, which is how toModel tells "unassigned" from "assigned".
        volumeTriggerEnabled = profile.volumeTrigger?.enabled ?: false,
        volumeTriggerUpX = profile.volumeTrigger?.up?.point?.x,
        volumeTriggerUpY = profile.volumeTrigger?.up?.point?.y,
        volumeTriggerUpMode = profile.volumeTrigger?.up?.pressMode?.name,
        volumeTriggerUpHoldMs = profile.volumeTrigger?.up?.holdMs,
        volumeTriggerDownX = profile.volumeTrigger?.down?.point?.x,
        volumeTriggerDownY = profile.volumeTrigger?.down?.point?.y,
        volumeTriggerDownMode = profile.volumeTrigger?.down?.pressMode?.name,
        volumeTriggerDownHoldMs = profile.volumeTrigger?.down?.holdMs,
        updatedAtMillis = nowMillis,
    )

    fun toModel(entity: GameProfileEntity): GameProfile = GameProfile(
        packageName = entity.packageName,
        label = entity.label,
        isEnabled = entity.isEnabled,
        targetRefreshRate = entity.targetRefreshRate,
        brightnessPercent = entity.brightnessPercent,
        rotationLock = entity.rotationLock?.let { name ->
            ScreenOrientationLock.entries.firstOrNull { it.name == name }
        },
        screenTimeoutMillis = entity.screenTimeoutMillis,
        mediaVolumePercent = entity.mediaVolumePercent,
        enableDoNotDisturb = entity.enableDoNotDisturb,
        showFloatingButton = entity.showFloatingButton,
        showPerformancePill = entity.showPerformancePill,
        showCrosshair = entity.showCrosshair,
        hudLayoutId = entity.hudLayoutId,
        crosshairPresetId = entity.crosshairPresetId,
        colorPresetId = entity.colorPresetId,
        // Parsed rather than trusted, for the reason the enum names above are: an unparseable
        // token becomes null, which every caller already reads as "leave the display alone".
        // Better than a profile that cannot be opened because one row holds "1080x" — and
        // better than stretching the display to a size nobody asked for.
        displaySize = entity.displaySize?.let { DisplaySize.parse(it) },
        // The resolution sibling of display_size, parsed the same defensive way every enum here is:
        // an unrecognised name means this profile stops overriding the resolution, which is what null
        // means everywhere else and the safe direction to fail in. Never both — the editor and applier
        // keep display_size and this one mutually exclusive, and this mapper trusts what it is given.
        resolutionOverride = entity.resolutionOverride?.let { name ->
            ResolutionScale.entries.firstOrNull { it.name == name }
        },
        performanceMode = PerformanceMode.entries
            .firstOrNull { it.name == entity.performanceMode }
            ?: PerformanceMode.BALANCED,
        useShizukuOptimizations = entity.useShizukuOptimizations,
        trackSession = entity.trackSession,
        freeRamOnLaunch = entity.freeRamOnLaunch,
        // Same defensive parse, and here the fallback is the field's own default rather than a
        // substitute: an unrecognised preset name means this profile stops choosing cores, which is
        // what null means everywhere else and is the safe direction to fail in.
        cpuAffinity = entity.cpuAffinity?.let { name ->
            CpuAffinityPreset.entries.firstOrNull { it.name == name }
        },
        // 3.5 smart features, all read defensively — a value from a hand-edited row or a newer build is
        // clamped into range or dropped, never trusted, matching the enum-by-name discipline above. A
        // negative or absurd timing would otherwise drive the state machines into a corner.
        thermalDownshiftEnabled = entity.thermalDownshiftEnabled,
        thermalLimitDeciCelsius = entity.thermalLimitDeciCelsius?.coerceIn(0, 1_500),
        thermalStatusFloor = entity.thermalStatusFloor?.let { name ->
            ThermalClass.entries.firstOrNull { it.name == name }
        },
        thermalFloorRateHz = entity.thermalFloorRateHz?.takeIf { it in 1f..480f },
        thermalHysteresisDeciCelsius = entity.thermalHysteresisDeciCelsius?.coerceIn(0, 500),
        thermalSustainHotMillis = entity.thermalSustainHotMillis?.coerceIn(0L, 600_000L),
        thermalSustainCoolMillis = entity.thermalSustainCoolMillis?.coerceIn(0L, 600_000L),
        thermalMinIntervalMillis = entity.thermalMinIntervalMillis?.coerceIn(0L, 600_000L),
        networkCheckEnabled = entity.networkCheckEnabled,
        networkPreLaunchWarn = entity.networkPreLaunchWarn,
        networkAlertsEnabled = entity.networkAlertsEnabled,
        fullPerformanceEnabled = entity.fullPerformanceEnabled,
        // Instant Replay (§3.6), read defensively like every field above. The window is snapped to the
        // allowed set {15,30,60,120}s and falls back to the 30s default if a hand-edited row holds
        // anything else, so the ring buffer is never asked for a size the picker could not have chosen.
        instantReplayEnabled = entity.instantReplayEnabled,
        instantReplayBufferSeconds = entity.instantReplayBufferSeconds
            .takeIf { it in GameProfile.INSTANT_REPLAY_BUFFER_CHOICES } ?: 30,
        instantReplayIncludeAudio = entity.instantReplayIncludeAudio,
        // Charge bypass (§3.5 power). NOT-NULL Boolean, read straight through like the toggles above.
        chargeBypassEnabled = entity.chargeBypassEnabled,
        // Volume-button point trigger (§3.7), rebuilt from the nine flat columns and normalised on read —
        // the point's fractions clamped to 0..1 and the hold into range, nothing trusted out of storage.
        // A config equal to the default (feature off, neither key assigned) reads back as null, so
        // toModel(toEntity(p)) == p for a profile that never set one.
        volumeTrigger = readVolumeTrigger(entity),
    )

    /**
     * The volume-trigger config rebuilt from a profile row, or null when the row carries none.
     *
     * Read defensively like every field above: each key's binding comes back only where its `_mode` column
     * is set — a null mode is the row's own "this key is unassigned" — the point is rebuilt only when both
     * fraction columns are present, and the whole config is [VolumeTriggerConfig.normalised] so a fraction
     * or a hold a hand-edited row put out of range is clamped rather than trusted. A config that ends up
     * equal to [VolumeTriggerConfig.DEFAULT] — the feature off with neither key bound — is read back as
     * null, so a profile that never set one round-trips as null rather than as an empty config.
     */
    private fun readVolumeTrigger(entity: GameProfileEntity): VolumeTriggerConfig? {
        val config = VolumeTriggerConfig(
            enabled = entity.volumeTriggerEnabled,
            up = readBinding(
                x = entity.volumeTriggerUpX,
                y = entity.volumeTriggerUpY,
                mode = entity.volumeTriggerUpMode,
                holdMs = entity.volumeTriggerUpHoldMs,
            ),
            down = readBinding(
                x = entity.volumeTriggerDownX,
                y = entity.volumeTriggerDownY,
                mode = entity.volumeTriggerDownMode,
                holdMs = entity.volumeTriggerDownHoldMs,
            ),
        ).normalised()
        return config.takeUnless { it == VolumeTriggerConfig.DEFAULT }
    }

    /**
     * One key's binding, or null when its `_mode` column is absent — the presence flag. The point is
     * rebuilt only when both fraction columns are set (a half-placed marker stays null), the mode is parsed
     * through [VolumeTriggerPressMode.of] so a name a newer build wrote falls back to the safe default, and
     * a missing hold falls back to [VolumeTriggerBinding.DEFAULT_HOLD_MS] before normalisation clamps it.
     */
    private fun readBinding(x: Float?, y: Float?, mode: String?, holdMs: Int?): VolumeTriggerBinding? {
        if (mode == null) return null
        val point = if (x != null && y != null) FractionPoint(x, y) else null
        return VolumeTriggerBinding(
            point = point,
            pressMode = VolumeTriggerPressMode.of(mode),
            holdMs = holdMs ?: VolumeTriggerBinding.DEFAULT_HOLD_MS,
        )
    }

    // ------------------------------------------------------------------------ hud

    fun toEntity(layout: HudLayout, nowMillis: Long): HudLayoutEntity = HudLayoutEntity(
        id = layout.id,
        name = TextSanitizer.sanitizeName(layout.name, HudLayout.MAX_NAME_LENGTH)
            .ifBlank { "Layout" },
        createdAtMillis = if (layout.createdAtMillis > 0L) layout.createdAtMillis else nowMillis,
        updatedAtMillis = nowMillis,
    )

    fun toEntity(widget: HudWidget, layoutId: Long): HudWidgetEntity =
        widget.normalised().let {
            HudWidgetEntity(
                widgetId = it.id,
                layoutId = layoutId,
                stat = it.stat.name,
                xFraction = it.xFraction,
                yFraction = it.yFraction,
                textSizeSp = it.textSizeSp,
                opacityPercent = it.opacityPercent,
                showLabel = it.showLabel,
                showBackground = it.showBackground,
                colorArgb = it.colorArgb,
            )
        }

    fun toModel(entity: HudLayoutEntity, widgets: List<HudWidgetEntity>): HudLayout = HudLayout(
        id = entity.id,
        name = entity.name,
        // A widget whose stat name is unrecognised is dropped rather than defaulted: showing
        // CPU usage where the user configured something else is worse than showing nothing.
        widgets = widgets.mapNotNull { toModelOrNull(it) },
        createdAtMillis = entity.createdAtMillis,
        updatedAtMillis = entity.updatedAtMillis,
    )

    private fun toModelOrNull(entity: HudWidgetEntity): HudWidget? {
        val stat = HudStat.entries.firstOrNull { it.name == entity.stat } ?: return null
        return HudWidget(
            id = entity.widgetId,
            stat = stat,
            xFraction = entity.xFraction,
            yFraction = entity.yFraction,
            textSizeSp = entity.textSizeSp,
            opacityPercent = entity.opacityPercent,
            showLabel = entity.showLabel,
            showBackground = entity.showBackground,
            colorArgb = entity.colorArgb,
        ).normalised()
    }

    // ------------------------------------------------------------------ crosshair

    fun toEntity(preset: CrosshairPreset): CrosshairPresetEntity =
        preset.normalised().let {
            CrosshairPresetEntity(
                id = it.id,
                name = TextSanitizer.sanitizeName(it.name, CrosshairPreset.MAX_NAME_LENGTH)
                    .ifBlank { "Crosshair" },
                design = it.design.name,
                sizeDp = it.sizeDp,
                thicknessDp = it.thicknessDp,
                centreGapDp = it.centreGapDp,
                opacityPercent = it.opacityPercent,
                rotationDegrees = it.rotationDegrees,
                colorArgb = it.colorArgb,
                showDot = it.showDot,
                showOutline = it.showOutline,
                xFraction = it.xFraction,
                yFraction = it.yFraction,
                imagePath = it.imagePath,
            )
        }

    fun toModel(entity: CrosshairPresetEntity): CrosshairPreset = CrosshairPreset(
        id = entity.id,
        name = entity.name,
        design = CrosshairDesign.entries.firstOrNull { it.name == entity.design }
            ?: CrosshairDesign.CROSS,
        sizeDp = entity.sizeDp,
        thicknessDp = entity.thicknessDp,
        centreGapDp = entity.centreGapDp,
        opacityPercent = entity.opacityPercent,
        rotationDegrees = entity.rotationDegrees,
        colorArgb = entity.colorArgb,
        showDot = entity.showDot,
        showOutline = entity.showOutline,
        xFraction = entity.xFraction,
        yFraction = entity.yFraction,
        imagePath = entity.imagePath,
    ).normalised()

    // --------------------------------------------------------------------- colour

    fun toEntity(preset: ColorPreset): ColorPresetEntity =
        preset.normalised().let { normalised ->
            val c = normalised.correction
            ColorPresetEntity(
                id = normalised.id,
                name = TextSanitizer.sanitizeName(normalised.name, ColorPreset.MAX_NAME_LENGTH)
                    .ifBlank { ColorPreset.DEFAULT_NAME },
                redGain = c.redGain,
                greenGain = c.greenGain,
                blueGain = c.blueGain,
                gammaMode = c.gammaMode.name,
                gamma = c.gamma,
                redGamma = c.redGamma,
                greenGamma = c.greenGamma,
                blueGamma = c.blueGamma,
                saturation = c.saturation,
                contrast = c.contrast,
                hueDegrees = c.hueDegrees,
                brightnessOffset = c.brightnessOffset,
                visionFilter = c.visionFilter.name,
                invertColors = c.invertColors,
            )
        }

    /**
     * A stored preset as a model.
     *
     * Both enum columns fall back to the neutral value rather than throwing, for the reason this
     * object exists: an unrecognised name is what a row written by a newer build looks like to an
     * older one, and a colour picker that crashes on one bad row is worse than one that shows that
     * preset with its filter off.
     */
    fun toModel(entity: ColorPresetEntity): ColorPreset = ColorPreset(
        id = entity.id,
        name = entity.name,
        correction = ColorCorrection(
            redGain = entity.redGain,
            greenGain = entity.greenGain,
            blueGain = entity.blueGain,
            gammaMode = GammaMode.entries.firstOrNull { it.name == entity.gammaMode }
                ?: GammaMode.COMBINED,
            gamma = entity.gamma,
            redGamma = entity.redGamma,
            greenGamma = entity.greenGamma,
            blueGamma = entity.blueGamma,
            saturation = entity.saturation,
            contrast = entity.contrast,
            hueDegrees = entity.hueDegrees,
            brightnessOffset = entity.brightnessOffset,
            visionFilter = ColorVisionFilter.entries.firstOrNull { it.name == entity.visionFilter }
                ?: ColorVisionFilter.NONE,
            invertColors = entity.invertColors,
        ),
    ).normalised()

    // ------------------------------------------------------------------- sessions

    fun toEntity(session: GameSession): SessionEntity = SessionEntity(
        id = session.id,
        packageName = session.packageName,
        gameLabel = TextSanitizer.sanitizeName(session.gameLabel)
            .ifBlank { session.packageName },
        startedAtMillis = session.startedAtMillis,
        endedAtMillis = session.endedAtMillis,
        batteryStartPercent = session.batteryStartPercent,
        batteryEndPercent = session.batteryEndPercent,
        wasCharging = session.wasCharging,
        averageCpuPercent = session.averageCpuPercent,
        peakCpuPercent = session.peakCpuPercent,
        averageMemoryPercent = session.averageMemoryPercent,
        peakMemoryPercent = session.peakMemoryPercent,
        averageTemperatureDeciCelsius = session.averageTemperatureDeciCelsius,
        peakTemperatureDeciCelsius = session.peakTemperatureDeciCelsius,
        averageRefreshRate = session.averageRefreshRate,
        averageFrameRate = session.averageFrameRate,
        averageLatencyMillis = session.averageLatencyMillis,
        averageScreenReadFps = session.averageScreenReadFps,
        averageScreenReadPing = session.averageScreenReadPing,
        profileApplied = session.profileApplied,
        sampleCount = session.sampleCount,
        stopReason = session.stopReason?.name,
        // Sanitised like every other user string on the way in, and encoded rather than
        // spread over fourteen columns because a session's colour reading is written once
        // and read once.
        colorPreset = session.colorPresetName
            ?.let { TextSanitizer.sanitizeName(it, ColorPreset.MAX_NAME_LENGTH) }
            ?.takeIf { it.isNotBlank() },
        colorValues = session.colorCorrection?.let(ColorCodec::encode),
        // All six or none. `latencyProbes` is the presence flag on the way back in, so writing a
        // failure count beside a NULL probe count would produce a row that reads as "no log kept"
        // and quietly discards the rest of it.
        latencyProbes = session.latencyLog?.completedProbes,
        latencyFailed = session.latencyLog?.failedProbes,
        latencySpikes = session.latencyLog?.spikes,
        latencyWorst = session.latencyLog?.worstMillis,
        latencyJitter = session.latencyLog?.jitterMillis,
        latencyFailedRun = session.latencyLog?.longestFailureRun,
        // 3.5 summary fields, stored as-is; enum by name like everywhere else. No avg/jitter/loss
        // beside transport: the session's latency already lives in `avg_latency` and the `latency_*`
        // columns, and no loss figure is stored (see SessionEntity.transport).
        downshiftCount = session.downshiftCount,
        lowestRateHz = session.lowestRateHz,
        transport = session.transport?.name,
        fullPerformanceOverridden = session.fullPerformanceOverridden,
        systemReenabledSaver = session.systemReenabledSaver,
        resolutionApplied = session.resolutionApplied?.name,
        // Instant Replay (§3.6). Pass-through: a null means the feature was off or the session predates
        // it, and that null must survive to the row rather than becoming a 0 that reads as a measurement.
        instantReplayUsed = session.instantReplayUsed,
        clipsSaved = session.clipsSaved,
        // Conditions at session start (v19). Pass-through: NULL means the opening snapshot did not carry
        // the reading, and that absence must survive to the row rather than becoming `false`.
        thermalStatus = session.thermalStatus,
        powerSaver = session.powerSaver,
        refreshCapped = session.refreshCapped,
    )

    fun toModel(entity: SessionEntity): GameSession = GameSession(
        id = entity.id,
        packageName = entity.packageName,
        gameLabel = entity.gameLabel,
        startedAtMillis = entity.startedAtMillis,
        endedAtMillis = entity.endedAtMillis,
        batteryStartPercent = entity.batteryStartPercent,
        batteryEndPercent = entity.batteryEndPercent,
        wasCharging = entity.wasCharging,
        averageCpuPercent = entity.averageCpuPercent,
        peakCpuPercent = entity.peakCpuPercent,
        averageMemoryPercent = entity.averageMemoryPercent,
        peakMemoryPercent = entity.peakMemoryPercent,
        averageTemperatureDeciCelsius = entity.averageTemperatureDeciCelsius,
        peakTemperatureDeciCelsius = entity.peakTemperatureDeciCelsius,
        averageRefreshRate = entity.averageRefreshRate,
        averageFrameRate = entity.averageFrameRate,
        averageLatencyMillis = entity.averageLatencyMillis,
        // Clamped only where a negative would be a nonsense claim; NULL stays NULL, so a session with
        // no screen-read calibration never reads as a measured zero.
        averageScreenReadFps = entity.averageScreenReadFps?.takeIf { it > 0f },
        averageScreenReadPing = entity.averageScreenReadPing?.takeIf { it >= 0 },
        profileApplied = entity.profileApplied,
        sampleCount = entity.sampleCount,
        stopReason = StopReason.entries.firstOrNull { it.name == entity.stopReason },
        colorPresetName = entity.colorPreset,
        // Null for a row the codec cannot parse, which is the same as "no reading" to every
        // caller. A report that renders one session without its colour line is a small loss;
        // one that throws on the way to the list is not.
        colorCorrection = ColorCodec.decode(entity.colorValues),
        // A log exists iff the probe count does. The three counts fall back to zero rather than
        // failing the read: a row hand-edited into a half-log should lose the counts it does not
        // have, not the session. `worst` and `jitter` stay nullable inside a present log, because
        // "no probe completed" and "fewer than two completed" are both real states of a real log.
        latencyLog = entity.latencyProbes?.let { probes ->
            LatencyLog(
                completedProbes = probes,
                failedProbes = entity.latencyFailed ?: 0,
                spikes = entity.latencySpikes ?: 0,
                worstMillis = entity.latencyWorst,
                jitterMillis = entity.latencyJitter,
                longestFailureRun = entity.latencyFailedRun ?: 0,
            )
        },
        // 3.5 summary fields, read defensively: the downshift count clamped non-negative, the rate to a
        // plausible panel range, and the transport enum matched by name and dropped if unknown — a
        // hand-edited row cannot put a nonsense figure in front of the user or a bad enum name through
        // valueOf. No avg/jitter/loss to read: those figures live in the latency fields above.
        downshiftCount = entity.downshiftCount?.coerceAtLeast(0),
        lowestRateHz = entity.lowestRateHz?.takeIf { it in 1f..480f },
        transport = entity.transport?.let { name ->
            NetworkTransport.entries.firstOrNull { it.name == name }
        },
        fullPerformanceOverridden = entity.fullPerformanceOverridden,
        systemReenabledSaver = entity.systemReenabledSaver,
        // Matched by name and dropped if unknown, like transport above; NULL stays NULL rather than
        // becoming FULL, so "the resolution was left alone" never reads as a reset-to-native.
        resolutionApplied = entity.resolutionApplied?.let { name ->
            ResolutionScale.entries.firstOrNull { it.name == name }
        },
        // Instant Replay (§3.6), read defensively: NULL stays NULL ("not recorded"), and a saved-clip
        // count is clamped non-negative so a hand-edited negative can never read back as a real total.
        instantReplayUsed = entity.instantReplayUsed,
        clipsSaved = entity.clipsSaved?.coerceAtLeast(0),
        // Conditions at session start (v19), read straight through. NULL stays NULL, which is what the
        // report uses to omit the row entirely rather than claiming a condition nobody recorded.
        thermalStatus = entity.thermalStatus?.takeIf { it.isNotBlank() },
        powerSaver = entity.powerSaver,
        refreshCapped = entity.refreshCapped,
    )

    /**
     * One package-day aggregate, or null when SQLite's day string is not an ISO date.
     *
     * The query builds the string itself, so this should always parse. Returning null rather than
     * throwing is the same choice the rest of this file makes for a row from another build: a malformed
     * day costs that day's point, not the whole Trends screen.
     */
    fun toTrendAggregate(row: SessionDayAggregate): SessionTrendAggregate? {
        val day = runCatching { LocalDate.parse(row.day) }.getOrNull() ?: return null
        return SessionTrendAggregate(
            day = day,
            packageName = row.packageName,
            sessionCount = row.sessionCount,
            playTimeMillis = row.playTimeMillis,
            frameRateWeightedSum = row.frameRateWeightedSum,
            frameRateWeightMillis = row.frameRateWeightMillis,
            frameRateSessionCount = row.frameRateSessionCount,
            temperatureWeightedSum = row.temperatureWeightedSum,
            temperatureWeightMillis = row.temperatureWeightMillis,
            temperatureSessionCount = row.temperatureSessionCount,
            drainRateSum = row.drainRateSum,
            drainSessionCount = row.drainSessionCount,
            chargingSessionCount = row.chargingSessionCount,
        )
    }

    fun toTrendSession(row: TrendSessionProjection): SessionTrendSession = SessionTrendSession(
        id = row.id,
        packageName = row.packageName,
        gameLabel = row.gameLabel,
        startedAtMillis = row.startedAtMillis,
        durationMillis = row.durationMillis,
        averageFrameRate = row.averageFrameRate,
    )

    fun toEntity(sample: SessionSample): SessionSampleEntity = SessionSampleEntity(
        sessionId = sample.sessionId,
        elapsedMillis = sample.elapsedMillis,
        cpuPercent = sample.cpuPercent,
        memoryPercent = sample.memoryPercent,
        batteryPercent = sample.batteryPercent,
        currentMicroAmps = sample.currentMicroAmps,
        voltageMilliVolts = sample.voltageMilliVolts,
        temperatureDeciCelsius = sample.temperatureDeciCelsius,
        refreshRate = sample.refreshRate,
        frameRate = sample.frameRate,
        latencyMillis = sample.latencyMillis,
        screenReadFps = sample.screenReadFps,
        screenReadPing = sample.screenReadPing,
    )

    fun toModel(entity: SessionSampleEntity): SessionSample = SessionSample(
        sessionId = entity.sessionId,
        elapsedMillis = entity.elapsedMillis,
        cpuPercent = entity.cpuPercent,
        memoryPercent = entity.memoryPercent,
        batteryPercent = entity.batteryPercent,
        currentMicroAmps = entity.currentMicroAmps,
        voltageMilliVolts = entity.voltageMilliVolts,
        temperatureDeciCelsius = entity.temperatureDeciCelsius,
        refreshRate = entity.refreshRate,
        frameRate = entity.frameRate,
        latencyMillis = entity.latencyMillis,
        screenReadFps = entity.screenReadFps?.takeIf { it > 0f },
        screenReadPing = entity.screenReadPing?.takeIf { it >= 0 },
    )

    fun toEntity(event: SessionEvent): SessionEventEntity = SessionEventEntity(
        sessionId = event.sessionId,
        elapsedMillis = event.elapsedMillis.coerceAtLeast(0L),
        kind = event.kind.name,
        detail = event.detail?.takeIf { it.isNotBlank() },
        value = event.value,
    )

    /**
     * One event, or null when this build does not know its kind.
     *
     * Null rather than a fallback kind. A `SessionEventKind` is a promise about what happened, and
     * mapping an unfamiliar name onto the nearest known one would make a timeline claim something the
     * row does not say. The caller's `mapNotNull` drops it, which is the same choice the enum-reading
     * mappers above make — except that here there is no safe default to choose.
     */
    fun toModel(entity: SessionEventEntity): SessionEvent? {
        val kind = SessionEventKind.entries.firstOrNull { it.name == entity.kind } ?: return null
        return SessionEvent(
            sessionId = entity.sessionId,
            elapsedMillis = entity.elapsedMillis,
            kind = kind,
            detail = entity.detail?.takeIf { it.isNotBlank() },
            value = entity.value,
        )
    }
}
