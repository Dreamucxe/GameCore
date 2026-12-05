package com.gamecore.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.gamecore.core.common.IoDispatcher
import com.gamecore.core.model.AccentChoice
import com.gamecore.core.model.AimLabOrientation
import com.gamecore.core.model.AnimationsMode
import com.gamecore.core.model.AppSettings
import com.gamecore.core.model.BackupSchedule
import com.gamecore.core.model.ColorCorrection
import com.gamecore.core.model.ColorVisionFilter
import com.gamecore.core.model.CustomCrosshairColours
import com.gamecore.core.model.DockActionId
import com.gamecore.core.model.DockActions
import com.gamecore.core.model.DockConfig
import com.gamecore.core.model.FloatingButtonConfig
import com.gamecore.core.model.FloatingButtonStyle
import com.gamecore.core.model.GammaMode
import com.gamecore.core.model.HudDisplayMode
import com.gamecore.core.model.HudStat
import com.gamecore.core.model.HuntFilter
import com.gamecore.core.model.IntelligenceAnalysisFrequency
import com.gamecore.core.model.OptimizationGoal
import com.gamecore.core.model.OverlayConfig
import com.gamecore.core.model.PanelLayoutStyle
import com.gamecore.core.model.PillDisplayMode
import com.gamecore.core.model.PluginSectionFont
import com.gamecore.core.model.QuickTriggerAction
import com.gamecore.core.model.QuickTriggerMethod
import com.gamecore.core.model.QuickTriggerSettings
import com.gamecore.aimlab.engine.TargetPalette
import com.gamecore.core.model.RecordingQuality
import com.gamecore.core.model.StartupAnimationStyle
import com.gamecore.core.model.ThemeChoice
import com.gamecore.core.model.TurboGaugeChoice
import com.gamecore.core.model.WheelConfig
import com.gamecore.core.model.WheelConfigCodec
import com.gamecore.core.schedule.AppearanceSchedule
import com.gamecore.core.schedule.AppearanceScheduleCodec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Every setting GameCore remembers, in one encrypted file.
 *
 * Encrypted rather than plain `SharedPreferences` because §24A.5 says so without an exemption for
 * "settings are not sensitive". Some of what lands here is not benign anyway: the list of games
 * with profiles is a list of what the user plays, and the pill's remembered position and stat
 * selection describes their screen. On a device where the sandbox is not intact — §24A.13's case —
 * a plain XML file is world-readable to anything with a shell.
 *
 * The whole file is read once, on first access, and held in memory; every read after that is a field
 * access on a [StateFlow]. That is not premature optimisation: the overlay service reads the pill
 * config on every tick, and Tink's AEAD decrypt per key per read would be a measurable cost inside a
 * loop running underneath a game. Writes go through to disk immediately and update the flow, so there
 * is one source of truth rather than a cache that can drift.
 *
 * "On first access" rather than in the constructor, because opening the file is Keystore work plus a
 * disk read plus a keyset decrypt — on a first launch, key generation in the TEE, which is tens to
 * hundreds of milliseconds. Hilt constructs singletons on whichever thread first asks for one, and
 * for a ViewModel dependency that is the main thread. [preload] exists so the startup path can pay
 * that cost on an IO dispatcher before any screen or overlay needs a value; `by lazy` means a caller
 * that gets there first still gets a correct answer, just a slower one.
 *
 * Values are read back through the models' own `normalised()` rather than trusted. A file that was
 * hand-edited, or written by a build with different bounds, produces a valid config here instead of
 * an overlay positioned off-screen.
 */
@Singleton
class SecurePreferenceStore @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) {

    /**
     * Null if the encrypted file cannot be opened.
     *
     * Losing the Keystore entry means losing preferences, which is annoying and not fatal — unlike
     * the database key, there is nothing here that cannot be re-chosen. When this is null the store
     * serves defaults and silently drops writes rather than throwing, because a settings file that
     * will not open should not stop the app from launching.
     */
    private val prefs: SharedPreferences? by lazy { openPreferences() }

    private val settingsState: MutableStateFlow<AppSettings> by lazy {
        MutableStateFlow(readSettings())
    }
    private val overlayState: MutableStateFlow<OverlayConfig> by lazy {
        MutableStateFlow(readOverlay())
    }
    private val buttonState: MutableStateFlow<FloatingButtonConfig> by lazy {
        MutableStateFlow(readButton())
    }
    private val dockState: MutableStateFlow<DockConfig> by lazy {
        MutableStateFlow(readDock())
    }
    private val wheelState: MutableStateFlow<WheelConfig> by lazy {
        MutableStateFlow(readWheel())
    }
    private val colorState: MutableStateFlow<ColorCorrection> by lazy {
        MutableStateFlow(readColor())
    }
    private val scheduleState: MutableStateFlow<AppearanceSchedule> by lazy {
        MutableStateFlow(readAppearanceSchedule())
    }
    private val backupScheduleState: MutableStateFlow<BackupSchedule> by lazy {
        MutableStateFlow(readBackupSchedule())
    }

    val settings: StateFlow<AppSettings> get() = settingsState.asStateFlow()
    val overlay: StateFlow<OverlayConfig> get() = overlayState.asStateFlow()
    val floatingButton: StateFlow<FloatingButtonConfig> get() = buttonState.asStateFlow()

    /** The floating dock's config and remembered position (feature 1) — the button's sibling window. */
    val dock: StateFlow<DockConfig> get() = dockState.asStateFlow()

    /**
     * The High Sensitivity Wheel's durable half: profile library, active profile, per-game bindings and
     * the floating button. Its *runtime* state deliberately lives in
     * [com.gamecore.core.wheel.WheelController] and is never written here — see [WheelConfig].
     */
    val wheel: StateFlow<WheelConfig> get() = wheelState.asStateFlow()

    /**
     * Where the user left the colour sliders, preset or no preset.
     *
     * Kept apart from [activeColorPresetId] because they answer different questions. The id says
     * which saved preset the values came from; this says what the values *are* — including after
     * the user has dragged three sliders away from that preset without saving. Reopening the
     * overlay panel has to show the second, or every adjustment made in a game is lost the moment
     * the panel closes.
     */
    val colorCorrection: StateFlow<ColorCorrection> get() = colorState.asStateFlow()

    /** The scheduled-backup switch, folder, interval and last outcome. */
    val backupSchedule: StateFlow<BackupSchedule> get() = backupScheduleState.asStateFlow()

    /**
     * The theme/dashboard schedule, stored beside the other preferences rather than in [AppSettings].
     *
     * It is a small structured document, not a scalar preference, and keeping it out of the settings
     * data class means the existing settings readers, writers and backup codec do not have to learn a
     * new nested shape. The schedule is still in the same encrypted file, so it gets the same at-rest
     * treatment as every other preference.
     */
    val appearanceSchedule: StateFlow<AppearanceSchedule> get() = scheduleState.asStateFlow()

    /** True when preferences are not persisting, so Settings can say so instead of lying. */
    val isPersisting: Boolean get() = prefs != null

    /**
     * Opens the file and populates the flows, off the main thread.
     *
     * Idempotent — `by lazy` is synchronised, so calling this while a screen is already reading is
     * safe and the second caller waits rather than duplicating the work.
     */
    suspend fun preload() = withContext(io) {
        settingsState.value
        overlayState.value
        buttonState.value
        dockState.value
        wheelState.value
        colorState.value
        scheduleState.value
        backupScheduleState.value
        Unit
    }

    // ------------------------------------------------------------------- settings

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(settingsState.value).normalised()
        settingsState.value = updated
        writeSettings(updated)
    }

    /** Writes the theme/dashboard schedule through the same encrypted file as the rest of Settings. */
    fun updateAppearanceSchedule(transform: (AppearanceSchedule) -> AppearanceSchedule) {
        val updated = transform(scheduleState.value).normalised()
        scheduleState.value = updated
        prefs?.edit()
            ?.putString(KEY_APPEARANCE_SCHEDULE, AppearanceScheduleCodec.encode(updated))
            ?.apply()
    }

    private fun readAppearanceSchedule(): AppearanceSchedule =
        AppearanceScheduleCodec.decode(prefs?.getString(KEY_APPEARANCE_SCHEDULE, null))

    /**
     * Writes the scheduled-backup choice.
     *
     * The folder URI is a persistable SAF grant, so it stays on this device and is not
     * part of the config backup. The last-run fields are written by the worker and by
     * a manual run, not by the screen.
     */
    fun updateBackupSchedule(transform: (BackupSchedule) -> BackupSchedule) {
        val updated = transform(backupScheduleState.value).normalised()
        backupScheduleState.value = updated
        val editor = prefs?.edit() ?: return
        editor
            .putBoolean(KEY_BACKUP_ENABLED, updated.enabled)
            .putInt(KEY_BACKUP_INTERVAL_DAYS, updated.intervalDays)
        if (updated.folderUri != null) {
            editor.putString(KEY_BACKUP_FOLDER_URI, updated.folderUri)
        } else {
            editor.remove(KEY_BACKUP_FOLDER_URI)
        }
        putLongOrRemove(editor, KEY_BACKUP_LAST_ATTEMPT, updated.lastAttemptAtMillis)
        putLongOrRemove(editor, KEY_BACKUP_LAST_SUCCESS, updated.lastSuccessAtMillis)
        if (updated.lastFailure != null) {
            editor.putString(KEY_BACKUP_LAST_FAILURE, updated.lastFailure)
        } else {
            editor.remove(KEY_BACKUP_LAST_FAILURE)
        }
        editor.apply()
    }

    private fun readBackupSchedule(): BackupSchedule {
        val p = prefs ?: return BackupSchedule()
        return BackupSchedule(
            enabled = p.getBoolean(KEY_BACKUP_ENABLED, false),
            folderUri = p.getString(KEY_BACKUP_FOLDER_URI, null),
            intervalDays = p.getInt(KEY_BACKUP_INTERVAL_DAYS, BackupSchedule.DEFAULT_INTERVAL_DAYS),
            lastAttemptAtMillis = p.getLongOrNull(KEY_BACKUP_LAST_ATTEMPT),
            lastSuccessAtMillis = p.getLongOrNull(KEY_BACKUP_LAST_SUCCESS),
            lastFailure = p.getString(KEY_BACKUP_LAST_FAILURE, null),
        ).normalised()
    }

    private fun putLongOrRemove(editor: SharedPreferences.Editor, key: String, value: Long?) {
        if (value == null) editor.remove(key) else editor.putLong(key, value)
    }

    // --------------------------------------------------------------- setup wizard (§A)

    /*
     * The wizard's *in-progress* state, kept apart from [AppSettings] on purpose.
     *
     * Where it has got to and what has been ticked are scratch, not preferences: they exist only while a
     * run of the wizard is unfinished, are cleared the moment it completes or is dismissed, and nothing
     * outside the wizard reads them. Putting them in [AppSettings] would push them through every
     * `settings` collector in the app — every screen observing settings would recompose on each Next tap.
     * Plain read/write properties for the same reason: there is no one to observe them but the wizard's
     * own ViewModel, which reads once on entry and writes on each step.
     *
     * Both are primitives, and the wizard's own types are mapped onto them one layer up in
     * `com.gamecore.domain.setup.SetupPreferences`. `WizardStep` and `WizardFeatureChoices` live in
     * `domain`, and nothing in `data` imports `domain` — the dependency runs the other way throughout this
     * app, and a store that named a domain type would be the one place it did not.
     *
     * What the wizard *decided* does belong in settings, and is there: `setupCompletedVersion` and
     * `setupDismissed`.
     */

    /**
     * The name of the step a half-finished wizard was last on, or null when there is nothing to resume.
     *
     * Kept as the raw string: a name written by a newer build and read by an older one is the same
     * ordinary case [readSettings] documents, and resolving it to a known step — or to null — is the
     * caller's business, not the file's.
     */
    var setupStepName: String?
        get() = prefs?.getString(KEY_SETUP_STEP, null)
        set(value) {
            val editor = prefs?.edit() ?: return
            if (value == null) editor.remove(KEY_SETUP_STEP) else editor.putString(KEY_SETUP_STEP, value)
            editor.apply()
        }

    /**
     * What the user has ticked on the Features step so far, as a bitmask.
     *
     * A bitmask rather than eight keys: it is written on every change to that step, and one `putInt` is
     * one write where eight `putBoolean`s are eight. A bit a newer build added is simply not read by an
     * older one, and an absent key reads as 0 — every choice false, which is the right answer for a user
     * who has ticked nothing. The bit positions are defined with the type they encode.
     */
    var setupChoiceBits: Int
        get() = prefs?.getInt(KEY_SETUP_CHOICES, 0) ?: 0
        set(value) {
            prefs?.edit()?.putInt(KEY_SETUP_CHOICES, value)?.apply()
        }

    /**
     * Reads the settings block.
     *
     * Enum values are stored and read by name, and an unrecognised name falls back to the default
     * rather than throwing — the same rule the database mappers follow, for the same reason: a
     * newer build's value in an older build's file is a normal thing to encounter, not corruption.
     */
    private fun readSettings(): AppSettings {
        val p = prefs ?: return AppSettings()
        val defaults = AppSettings()
        return AppSettings(
            theme = enumOrDefault(p.getString(KEY_THEME, null), ThemeChoice.entries, defaults.theme),
            accent = enumOrDefault(p.getString(KEY_ACCENT, null), AccentChoice.entries, defaults.accent),
            uiScalePercent = p.getInt(KEY_UI_SCALE, defaults.uiScalePercent),
            languageTag = p.getString(KEY_LANGUAGE, defaults.languageTag).orEmpty(),
            pluginSectionFont = enumOrDefault(
                p.getString(KEY_PLUGIN_SECTION_FONT, null),
                PluginSectionFont.entries,
                defaults.pluginSectionFont,
            ),
            pluginSectionFontScalePercent = p.getInt(
                KEY_PLUGIN_SECTION_FONT_SCALE,
                defaults.pluginSectionFontScalePercent,
            ),
            useDynamicColour = p.getBoolean(KEY_DYNAMIC_COLOUR, defaults.useDynamicColour),
            useCustomAccent = p.getBoolean(KEY_USE_CUSTOM_ACCENT, defaults.useCustomAccent),
            // 0 is the "no custom colour picked" sentinel: normalised() forces every stored custom accent
            // opaque, so a real one always has a 0xFF alpha byte and can never be 0.
            customAccentArgb = p.getInt(KEY_CUSTOM_ACCENT, 0).takeIf { it != 0 },
            useWallpaper = p.getBoolean(KEY_USE_WALLPAPER, defaults.useWallpaper),
            redlineSkin = p.getBoolean(KEY_REDLINE_SKIN, defaults.redlineSkin),
            themeEngineOverridesPlugins = p.getBoolean(
                KEY_ENGINE_OVERRIDES_PLUGINS,
                defaults.themeEngineOverridesPlugins,
            ),
            // The empty string is the "nothing imported" sentinel, read back through the same blank
            // check normalised() applies, so a cleared wallpaper and an absent one are one state.
            wallpaperPath = p.getString(KEY_WALLPAPER_PATH, null)?.takeIf { it.isNotBlank() },
            wallpaperScrimPercent = p.getInt(KEY_WALLPAPER_SCRIM, defaults.wallpaperScrimPercent),
            compactDensity = p.getBoolean(KEY_COMPACT_DENSITY, defaults.compactDensity),
            showBuiltInHomeStats = p.getBoolean(
                KEY_SHOW_BUILTIN_HOME_STATS,
                defaults.showBuiltInHomeStats,
            ),
            show3DHomeStats = p.getBoolean(KEY_SHOW_3D_HOME_STATS, defaults.show3DHomeStats),
            reducedEffects = p.getBoolean(KEY_REDUCED_EFFECTS, defaults.reducedEffects),
            animations = enumOrDefault(
                p.getString(KEY_ANIMATIONS, null),
                AnimationsMode.entries,
                defaults.animations,
            ),
            startupAnimation = enumOrDefault(
                p.getString(KEY_STARTUP_ANIMATION, null),
                StartupAnimationStyle.entries,
                defaults.startupAnimation,
            ),
            hapticsEnabled = p.getBoolean(KEY_HAPTICS, defaults.hapticsEnabled),
            allowElevatedReads = p.getBoolean(KEY_ALLOW_ELEVATED, defaults.allowElevatedReads),
            autoApplyProfiles = p.getBoolean(KEY_AUTO_APPLY, defaults.autoApplyProfiles),
            showResolutionOverrideNotice =
                p.getBoolean(KEY_RESOLUTION_NOTICE, defaults.showResolutionOverrideNotice),
            showConfigEditNotice =
                p.getBoolean(KEY_CONFIG_EDIT_NOTICE, defaults.showConfigEditNotice),
            showInstantReplayNotice =
                p.getBoolean(KEY_INSTANT_REPLAY_NOTICE, defaults.showInstantReplayNotice),
            trackSessions = p.getBoolean(KEY_TRACK_SESSIONS, defaults.trackSessions),
            detectionIntervalMillis = p.getLong(KEY_DETECT_INTERVAL, defaults.detectionIntervalMillis),
            sampleIntervalMillis = p.getLong(KEY_SAMPLE_INTERVAL, defaults.sampleIntervalMillis),
            measureLatency = p.getBoolean(KEY_MEASURE_LATENCY, defaults.measureLatency),
            latencyHost = p.getString(KEY_LATENCY_HOST, null) ?: defaults.latencyHost,
            keepScreenOnInGame = p.getBoolean(KEY_KEEP_SCREEN_ON, defaults.keepScreenOnInGame),
            showThermalWarnings = p.getBoolean(KEY_THERMAL_WARNINGS, defaults.showThermalWarnings),
            backgroundMonitoring = p.getBoolean(KEY_BACKGROUND_MONITOR, defaults.backgroundMonitoring),
            confirmBeforeDiscard = p.getBoolean(KEY_CONFIRM_DISCARD, defaults.confirmBeforeDiscard),
            recordingQuality = enumOrDefault(
                p.getString(KEY_RECORDING_QUALITY, null),
                RecordingQuality.entries,
                defaults.recordingQuality,
            ),
            hasSeenIntroduction = p.getBoolean(KEY_SEEN_INTRO, defaults.hasSeenIntroduction),
            setupCompletedVersion = p.getInt(KEY_SETUP_VERSION, defaults.setupCompletedVersion),
            setupDismissed = p.getBoolean(KEY_SETUP_DISMISSED, defaults.setupDismissed),
            neverKillPackages = readNeverKill(p),
            suggestionDismissals = readSuggestionDismissals(p),
            quickTrigger = readQuickTrigger(p),
            aimLabEnabled = p.getBoolean(KEY_AIMLAB_ENABLED, defaults.aimLabEnabled),
            aimLabOrientation = enumOrDefault(
                p.getString(KEY_AIMLAB_ORIENTATION, null),
                AimLabOrientation.entries,
                defaults.aimLabOrientation,
            ),
            aimLabHorizontalFovDegrees = p.getInt(KEY_AIMLAB_FOV, defaults.aimLabHorizontalFovDegrees),
            scoutZoomTenths = p.getInt(KEY_SCOUT_ZOOM, defaults.scoutZoomTenths),
            scoutLiftPercent = p.getInt(KEY_SCOUT_LIFT, defaults.scoutLiftPercent),
            huntEnabled = p.getBoolean(KEY_HUNT_ENABLED, defaults.huntEnabled),
            huntFilter = enumOrDefault(
                p.getString(KEY_HUNT_FILTER, null),
                HuntFilter.entries,
                defaults.huntFilter,
            ),
            wheelGuideEnabled = p.getBoolean(KEY_WHEEL_ENABLED, defaults.wheelGuideEnabled),
            wheelGuideRadiusPercent = p.getInt(KEY_WHEEL_RADIUS, defaults.wheelGuideRadiusPercent),
            wheelSensitivityPercent = p.getInt(KEY_WHEEL_SENSITIVITY, defaults.wheelSensitivityPercent),
            advancedHudEnabled = p.getBoolean(KEY_ADVANCED_HUD_ENABLED, defaults.advancedHudEnabled),
            networkStabilityEnabled =
                p.getBoolean(KEY_NETWORK_STABILITY_ENABLED, defaults.networkStabilityEnabled),
            customModulesEnabled = p.getBoolean(KEY_CUSTOM_MODULES_ENABLED, defaults.customModulesEnabled),
            screenExtractionEnabled =
                p.getBoolean(KEY_SCREEN_EXTRACTION_ENABLED, defaults.screenExtractionEnabled),
            touchSamplingEnabled =
                p.getBoolean(KEY_TOUCH_SAMPLING_ENABLED, defaults.touchSamplingEnabled),
            volumePointTriggerEnabled =
                p.getBoolean(KEY_VOLUME_POINT_TRIGGER_ENABLED, defaults.volumePointTriggerEnabled),
            dockCustomizationEnabled =
                p.getBoolean(KEY_DOCK_CUSTOMIZATION_ENABLED, defaults.dockCustomizationEnabled),
            quickActionsEnabled = p.getBoolean(KEY_QUICK_ACTIONS_ENABLED, defaults.quickActionsEnabled),
            leftHandedLayout = p.getBoolean(KEY_LEFT_HANDED, defaults.leftHandedLayout),
            targetPalette = enumOrDefault(
                p.getString(KEY_TARGET_PALETTE, null),
                TargetPalette.entries,
                defaults.targetPalette,
            ),
            largerTouchTargets = p.getBoolean(KEY_LARGER_TOUCH_TARGETS, defaults.largerTouchTargets),
            retentionDays = p.getInt(KEY_RETENTION_DAYS, defaults.retentionDays),
            detectionExcludedPackages = readDetectionExcludedPackages(p),
            pinnedPackage = p.getString(KEY_PINNED_PACKAGE, null)?.takeIf { it.isNotBlank() },
            customAspectRatios = readCustomAspectRatios(p),
            lastSeenWhatsNewVersionCode =
                p.getInt(KEY_LAST_SEEN_WHATSNEW, defaults.lastSeenWhatsNewVersionCode),
            optimizationGoal = enumOrDefault(
                p.getString(KEY_OPTIMIZATION_GOAL, null),
                OptimizationGoal.entries,
                defaults.optimizationGoal,
            ),
            smartLearningEnabled =
                p.getBoolean(KEY_SMART_LEARNING, defaults.smartLearningEnabled),
            intelligenceAnalysisFrequency = enumOrDefault(
                p.getString(KEY_INTELLIGENCE_FREQUENCY, null),
                IntelligenceAnalysisFrequency.entries,
                defaults.intelligenceAnalysisFrequency,
            ),
            intelligenceNotificationsEnabled = p.getBoolean(
                KEY_INTELLIGENCE_NOTIFICATIONS,
                defaults.intelligenceNotificationsEnabled,
            ),
            lastIntelligenceAnalysisAtMillis = p.getLong(
                KEY_LAST_INTELLIGENCE_ANALYSIS,
                defaults.lastIntelligenceAnalysisAtMillis,
            ),
        ).normalised()
    }

    /**
     * The quick-trigger block. Same enum-by-name rule as everything above it.
     *
     * A method this build does not recognise falls back to the default rather than disabling the
     * trigger, because the user's answer to "is the shortcut on" and their answer to "which key"
     * are separate decisions and only one of them can go stale.
     */
    private fun readQuickTrigger(p: SharedPreferences): QuickTriggerSettings {
        val defaults = QuickTriggerSettings()
        return QuickTriggerSettings(
            enabled = p.getBoolean(KEY_TRIGGER_ENABLED, defaults.enabled),
            method = enumOrDefault(
                p.getString(KEY_TRIGGER_METHOD, null),
                QuickTriggerMethod.entries,
                defaults.method,
            ),
            action = enumOrDefault(
                p.getString(KEY_TRIGGER_ACTION, null),
                QuickTriggerAction.entries,
                defaults.action,
            ),
            windowMillis = p.getLong(KEY_TRIGGER_WINDOW, defaults.windowMillis),
            shakeSensitivity = p.getInt(KEY_TRIGGER_SHAKE, defaults.shakeSensitivity),
            passThroughKeys = p.getBoolean(KEY_TRIGGER_PASS_THROUGH, defaults.passThroughKeys),
        ).normalised()
    }

    private fun writeSettings(value: AppSettings) {
        prefs?.edit()?.apply {
            putString(KEY_THEME, value.theme.name)
            putString(KEY_ACCENT, value.accent.name)
            putInt(KEY_UI_SCALE, value.uiScalePercent)
            putString(KEY_LANGUAGE, value.languageTag)
            putString(KEY_PLUGIN_SECTION_FONT, value.pluginSectionFont.name)
            putInt(KEY_PLUGIN_SECTION_FONT_SCALE, value.pluginSectionFontScalePercent)
            putBoolean(KEY_DYNAMIC_COLOUR, value.useDynamicColour)
            putBoolean(KEY_USE_CUSTOM_ACCENT, value.useCustomAccent)
            putInt(KEY_CUSTOM_ACCENT, value.customAccentArgb ?: 0)
            putBoolean(KEY_USE_WALLPAPER, value.useWallpaper)
            putBoolean(KEY_REDLINE_SKIN, value.redlineSkin)
            putBoolean(KEY_ENGINE_OVERRIDES_PLUGINS, value.themeEngineOverridesPlugins)
            putString(KEY_WALLPAPER_PATH, value.wallpaperPath ?: "")
            putInt(KEY_WALLPAPER_SCRIM, value.wallpaperScrimPercent)
            putBoolean(KEY_COMPACT_DENSITY, value.compactDensity)
            putBoolean(KEY_SHOW_BUILTIN_HOME_STATS, value.showBuiltInHomeStats)
            putBoolean(KEY_SHOW_3D_HOME_STATS, value.show3DHomeStats)
            putBoolean(KEY_REDUCED_EFFECTS, value.reducedEffects)
            putString(KEY_ANIMATIONS, value.animations.name)
            putString(KEY_STARTUP_ANIMATION, value.startupAnimation.name)
            putBoolean(KEY_HAPTICS, value.hapticsEnabled)
            putBoolean(KEY_ALLOW_ELEVATED, value.allowElevatedReads)
            putBoolean(KEY_AUTO_APPLY, value.autoApplyProfiles)
            putBoolean(KEY_RESOLUTION_NOTICE, value.showResolutionOverrideNotice)
            putBoolean(KEY_CONFIG_EDIT_NOTICE, value.showConfigEditNotice)
            putBoolean(KEY_INSTANT_REPLAY_NOTICE, value.showInstantReplayNotice)
            putBoolean(KEY_TRACK_SESSIONS, value.trackSessions)
            putLong(KEY_DETECT_INTERVAL, value.detectionIntervalMillis)
            putLong(KEY_SAMPLE_INTERVAL, value.sampleIntervalMillis)
            putBoolean(KEY_MEASURE_LATENCY, value.measureLatency)
            putString(KEY_LATENCY_HOST, value.latencyHost)
            putBoolean(KEY_KEEP_SCREEN_ON, value.keepScreenOnInGame)
            putBoolean(KEY_THERMAL_WARNINGS, value.showThermalWarnings)
            putBoolean(KEY_BACKGROUND_MONITOR, value.backgroundMonitoring)
            putBoolean(KEY_CONFIRM_DISCARD, value.confirmBeforeDiscard)
            putString(KEY_RECORDING_QUALITY, value.recordingQuality.name)
            putBoolean(KEY_SEEN_INTRO, value.hasSeenIntroduction)
            putInt(KEY_SETUP_VERSION, value.setupCompletedVersion)
            putBoolean(KEY_SETUP_DISMISSED, value.setupDismissed)
            putString(KEY_NEVER_KILL, value.neverKillPackages.joinToString(SEPARATOR))
            putString(KEY_SUGGESTION_DISMISSALS, value.suggestionDismissals.joinToString(SEPARATOR))
            putBoolean(KEY_TRIGGER_ENABLED, value.quickTrigger.enabled)
            putString(KEY_TRIGGER_METHOD, value.quickTrigger.method.name)
            putString(KEY_TRIGGER_ACTION, value.quickTrigger.action.name)
            putLong(KEY_TRIGGER_WINDOW, value.quickTrigger.windowMillis)
            putInt(KEY_TRIGGER_SHAKE, value.quickTrigger.shakeSensitivity)
            putBoolean(KEY_TRIGGER_PASS_THROUGH, value.quickTrigger.passThroughKeys)
            putBoolean(KEY_AIMLAB_ENABLED, value.aimLabEnabled)
            putString(KEY_AIMLAB_ORIENTATION, value.aimLabOrientation.name)
            putInt(KEY_AIMLAB_FOV, value.aimLabHorizontalFovDegrees)
            putInt(KEY_SCOUT_ZOOM, value.scoutZoomTenths)
            putInt(KEY_SCOUT_LIFT, value.scoutLiftPercent)
            putBoolean(KEY_HUNT_ENABLED, value.huntEnabled)
            putString(KEY_HUNT_FILTER, value.huntFilter.name)
            putBoolean(KEY_WHEEL_ENABLED, value.wheelGuideEnabled)
            putInt(KEY_WHEEL_RADIUS, value.wheelGuideRadiusPercent)
            putInt(KEY_WHEEL_SENSITIVITY, value.wheelSensitivityPercent)
            putBoolean(KEY_ADVANCED_HUD_ENABLED, value.advancedHudEnabled)
            putBoolean(KEY_NETWORK_STABILITY_ENABLED, value.networkStabilityEnabled)
            putBoolean(KEY_CUSTOM_MODULES_ENABLED, value.customModulesEnabled)
            putBoolean(KEY_SCREEN_EXTRACTION_ENABLED, value.screenExtractionEnabled)
            putBoolean(KEY_TOUCH_SAMPLING_ENABLED, value.touchSamplingEnabled)
            putBoolean(KEY_VOLUME_POINT_TRIGGER_ENABLED, value.volumePointTriggerEnabled)
            putBoolean(KEY_DOCK_CUSTOMIZATION_ENABLED, value.dockCustomizationEnabled)
            putBoolean(KEY_QUICK_ACTIONS_ENABLED, value.quickActionsEnabled)
            putBoolean(KEY_LEFT_HANDED, value.leftHandedLayout)
            putString(KEY_TARGET_PALETTE, value.targetPalette.name)
            putBoolean(KEY_LARGER_TOUCH_TARGETS, value.largerTouchTargets)
            putInt(KEY_RETENTION_DAYS, value.retentionDays)
            putString(KEY_DETECTION_EXCLUDED, value.detectionExcludedPackages.joinToString(SEPARATOR))
            putString(KEY_PINNED_PACKAGE, value.pinnedPackage ?: "")
            putString(KEY_CUSTOM_ASPECT_RATIOS, value.customAspectRatios.joinToString(SEPARATOR))
            putInt(KEY_LAST_SEEN_WHATSNEW, value.lastSeenWhatsNewVersionCode)
            putString(KEY_OPTIMIZATION_GOAL, value.optimizationGoal.name)
            putBoolean(KEY_SMART_LEARNING, value.smartLearningEnabled)
            putString(KEY_INTELLIGENCE_FREQUENCY, value.intelligenceAnalysisFrequency.name)
            putBoolean(KEY_INTELLIGENCE_NOTIFICATIONS, value.intelligenceNotificationsEnabled)
            putLong(KEY_LAST_INTELLIGENCE_ANALYSIS, value.lastIntelligenceAnalysisAtMillis)
        }?.apply()
    }

    /**
     * The never-close list, as package names joined by a separator.
     *
     * The same shape as the pill's stat list and for the same reason — order is the order the user
     * added them, which is the order the editor shows. `AppSettings.normalised()` validates every
     * entry, so nothing that fails to be a package name survives a read even if it is sitting in the
     * file. Absent or empty reads back as an empty list rather than a default, because a default
     * never-close list would be GameCore deciding which of the user's apps matter.
     */
    private fun readNeverKill(p: SharedPreferences): List<String> =
        p.getString(KEY_NEVER_KILL, null)
            ?.split(SEPARATOR)
            ?.filter { it.isNotBlank() }
            .orEmpty()

    /**
     * The §4 suggestion dismissals, as package names joined by [SEPARATOR] — a set, since order and
     * duplicates carry no meaning for "don't offer this game a profile again". Validated in
     * `AppSettings.normalised()`, so a hand-edited entry that is not a package name never survives the read.
     */
    private fun readSuggestionDismissals(p: SharedPreferences): Set<String> =
        p.getString(KEY_SUGGESTION_DISMISSALS, null)
            ?.split(SEPARATOR)
            ?.filter { it.isNotBlank() }
            ?.toSet()
            .orEmpty()

    /**
     * The game-detection exclusion list, as package names joined by [SEPARATOR] — a set, since order
     * and duplicates carry no meaning for "don't auto-apply for this package". Validated in
     * `AppSettings.normalised()`, so a hand-edited entry that is not a package name never survives the read.
     */
    private fun readDetectionExcludedPackages(p: SharedPreferences): Set<String> =
        p.getString(KEY_DETECTION_EXCLUDED, null)
            ?.split(SEPARATOR)
            ?.filter { it.isNotBlank() }
            ?.toSet()
            .orEmpty()

    /**
     * Custom aspect ratios the user added, as "WxH" strings joined by [SEPARATOR]. Each is validated
     * as a positive size on read. They appear as extra chips alongside the built-in presets.
     */
    private fun readCustomAspectRatios(p: SharedPreferences): List<String> =
        p.getString(KEY_CUSTOM_ASPECT_RATIOS, null)
            ?.split(SEPARATOR)
            ?.filter { it.isNotBlank() }
            .orEmpty()

    // -------------------------------------------------------------------- overlay

    fun updateOverlay(transform: (OverlayConfig) -> OverlayConfig) {
        val updated = transform(overlayState.value).normalised()
        overlayState.value = updated
        writeOverlay(updated)
    }

    /**
     * Records where the user dragged the pill to.
     *
     * Separate from [updateOverlay] because it is called on drag-release from the overlay service,
     * many times a session, and it has no business rewriting the stat list and interval each time.
     */
    fun updatePillPosition(x: Int, y: Int) {
        val updated = overlayState.value.copy(pillX = x, pillY = y)
        overlayState.value = updated
        prefs?.edit()?.putInt(KEY_PILL_X, x)?.putInt(KEY_PILL_Y, y)?.apply()
    }

    private fun readOverlay(): OverlayConfig {
        val p = prefs ?: return OverlayConfig()
        val defaults = OverlayConfig()
        return OverlayConfig(
            showPill = p.getBoolean(KEY_SHOW_PILL, defaults.showPill),
            pillX = p.getInt(KEY_PILL_X, defaults.pillX),
            pillY = p.getInt(KEY_PILL_Y, defaults.pillY),
            stats = readStats(p) ?: defaults.stats,
            updateIntervalMillis = p.getLong(KEY_PILL_INTERVAL, defaults.updateIntervalMillis),
            textSizeSp = p.getInt(KEY_PILL_TEXT_SIZE, defaults.textSizeSp),
            opacityPercent = p.getInt(KEY_PILL_OPACITY, defaults.opacityPercent),
            cornerRadiusDp = p.getInt(KEY_PILL_CORNER, defaults.cornerRadiusDp),
            isVertical = p.getBoolean(KEY_PILL_VERTICAL, defaults.isVertical),
            showLabels = p.getBoolean(KEY_PILL_LABELS, defaults.showLabels),
            displayMode = PillDisplayMode.of(p.getString(KEY_PILL_DISPLAY_MODE, null)),
            hudDisplayMode = HudDisplayMode.of(p.getString(KEY_HUD_DISPLAY_MODE, null)),
            quickPins = readQuickPins(p),
            quickAutoClose = p.getBoolean(KEY_QUICK_AUTO_CLOSE, defaults.quickAutoClose),
            // Opaque here (see [OverlayConfig.macrosJson]); `MacroCodec` gives it meaning at the service and
            // editor boundary, just as `QuickToggle.of` does for the pin names. Absent reads as "none set".
            macrosJson = p.getString(KEY_MACROS, defaults.macrosJson) ?: defaults.macrosJson,
        ).normalised()
    }

    private fun writeOverlay(value: OverlayConfig) {
        prefs?.edit()?.apply {
            putBoolean(KEY_SHOW_PILL, value.showPill)
            putInt(KEY_PILL_X, value.pillX)
            putInt(KEY_PILL_Y, value.pillY)
            putString(KEY_PILL_STATS, value.stats.joinToString(SEPARATOR) { it.name })
            putLong(KEY_PILL_INTERVAL, value.updateIntervalMillis)
            putInt(KEY_PILL_TEXT_SIZE, value.textSizeSp)
            putInt(KEY_PILL_OPACITY, value.opacityPercent)
            putInt(KEY_PILL_CORNER, value.cornerRadiusDp)
            putBoolean(KEY_PILL_VERTICAL, value.isVertical)
            putBoolean(KEY_PILL_LABELS, value.showLabels)
            putString(KEY_PILL_DISPLAY_MODE, value.displayMode.name)
            putString(KEY_HUD_DISPLAY_MODE, value.hudDisplayMode.name)
            putString(KEY_QUICK_PINS, value.quickPins.joinToString(SEPARATOR))
            putBoolean(KEY_QUICK_AUTO_CLOSE, value.quickAutoClose)
            putString(KEY_MACROS, value.macrosJson)
        }?.apply()
    }

    /**
     * The quick sheet's pinned toggles, as an ordered list of [com.gamecore.core.overlay.QuickToggle]
     * names. Same shape and reasoning as [readStats] and [readQuickApps]: a `StringSet` would lose the
     * left-to-right pin order, so it is a separator-joined string. Blank fragments are dropped; an absent
     * key reads as empty, which [OverlayConfig.quickPins] treats as "never set" so the service falls back to
     * the default pin set. Unknown names are *not* dropped here — this store cannot see `QuickToggle` — they
     * survive to the service, which parses them through `QuickToggle.of` and drops the strangers there.
     */
    private fun readQuickPins(p: SharedPreferences): List<String> =
        p.getString(KEY_QUICK_PINS, null)
            ?.split(SEPARATOR)
            ?.filter { it.isNotBlank() }
            .orEmpty()

    /**
     * The stat list, as names joined by a separator.
     *
     * A `StringSet` would be the obvious `SharedPreferences` type and is wrong here: a set has no
     * order, and the order of these is the left-to-right order of the pill. Unrecognised names are
     * dropped; an empty result returns null so the caller falls back to the default set rather than
     * rendering a pill with nothing in it.
     */
    private fun readStats(p: SharedPreferences): List<HudStat>? {
        val raw = p.getString(KEY_PILL_STATS, null) ?: return null
        val parsed = raw.split(SEPARATOR)
            .mapNotNull { name -> HudStat.entries.firstOrNull { it.name == name } }
        return parsed.ifEmpty { null }
    }

    // ------------------------------------------------------------- floating button

    fun updateFloatingButton(transform: (FloatingButtonConfig) -> FloatingButtonConfig) {
        val updated = transform(buttonState.value).normalised()
        buttonState.value = updated
        writeButton(updated)
    }

    /**
     * Sends the button back to a pixel default and forgets every remembered fraction — the "reset
     * position" action.
     *
     * The clear is the point: leaving the four fraction keys behind would let the next resolve re-place
     * the button from a fraction the user just asked to discard, and the pixel default would never show.
     * Narrow like the other position writers so a reset from the settings screen cannot carry a stale
     * position from a button being dragged in a game at the same moment.
     */
    fun updateButtonPosition(x: Int, y: Int) {
        val updated = buttonState.value.copy(x = x, y = y).clearedPositionFractions()
        buttonState.value = updated
        prefs?.edit()
            ?.putInt(KEY_BUTTON_X, x)
            ?.putInt(KEY_BUTTON_Y, y)
            ?.remove(KEY_BUTTON_PORTRAIT_X)
            ?.remove(KEY_BUTTON_PORTRAIT_Y)
            ?.remove(KEY_BUTTON_LANDSCAPE_X)
            ?.remove(KEY_BUTTON_LANDSCAPE_Y)
            ?.apply()
    }

    /**
     * Drag-release and rotation-rescale from the overlay service: the pixel position for this screen plus
     * the fraction it works out to in the orientation it happened in.
     *
     * The pixels stay the immediate truth [buttonOffset] reads back on the next drag; the fraction is what
     * survives a rotation, re-resolved against the new display so a spot chosen in portrait lands sensibly
     * in landscape. Only the given orientation's pair is touched — the other keeps whatever the user set
     * there. Narrow for the reason [updatePillPosition] is: a write per gesture, not a whole-config round
     * trip, and no chance of carrying a stale field from the settings screen.
     */
    fun updateButtonPlacement(x: Int, y: Int, portrait: Boolean, xFraction: Float, yFraction: Float) {
        val updated = buttonState.value
            .copy(x = x, y = y)
            .withPositionFraction(portrait, xFraction, yFraction)
        buttonState.value = updated
        val keyX = if (portrait) KEY_BUTTON_PORTRAIT_X else KEY_BUTTON_LANDSCAPE_X
        val keyY = if (portrait) KEY_BUTTON_PORTRAIT_Y else KEY_BUTTON_LANDSCAPE_Y
        prefs?.edit()
            ?.putInt(KEY_BUTTON_X, x)
            ?.putInt(KEY_BUTTON_Y, y)
            ?.putFloat(keyX, xFraction)
            ?.putFloat(keyY, yFraction)
            ?.apply()
    }

    /**
     * Records where the user let go of the panel's resize grip.
     *
     * Narrow for the same reason the two position writers are, and for one more: the panel is open
     * while this is written, and [updateFloatingButton] would rewrite the button's x and y from a
     * state the service may be a frame ahead of.
     */
    fun updatePanelWidth(widthDp: Int) {
        val clamped = widthDp.coerceIn(FloatingButtonConfig.PANEL_WIDTH_RANGE)
        val updated = buttonState.value.copy(panelWidthDp = clamped)
        buttonState.value = updated
        prefs?.edit()?.putInt(KEY_BUTTON_PANEL_WIDTH, clamped)?.apply()
    }

    /**
     * Switches the panel between its shapes, from the panel itself.
     *
     * Narrow for exactly the reason [updatePanelWidth] is, and the case is the same one: the tile that
     * calls this is inside the open panel, so the button's x and y are whatever the service last dragged
     * them to, and [updateFloatingButton] would write them back from a state it may be a frame behind on.
     * The stored width is left alone on purpose — neither edge layout uses it, and the user gets the
     * panel they had sized when they switch back.
     */
    fun updatePanelLayout(style: PanelLayoutStyle) {
        val updated = buttonState.value.copy(panelLayout = style)
        buttonState.value = updated
        prefs?.edit()?.putString(KEY_BUTTON_PANEL_LAYOUT, style.name)?.apply()
    }

    /**
     * Sets what the turbo panel's left 3D gauge measures.
     *
     * Narrow for the same reason [updatePanelLayout] is, and with one more caller: the gauge's own caption
     * in the open panel cycles this value too, while the service may be dragging the button behind it.
     * A whole-config write from either place would carry a stale x and y back to disk over the position
     * the finger last left, so only the gauge key is written and only the gauge field is copied.
     */
    fun updateTurboLeftGauge(choice: TurboGaugeChoice) {
        val updated = buttonState.value.copy(turboLeftGauge = choice)
        buttonState.value = updated
        prefs?.edit()?.putString(KEY_BUTTON_TURBO_LEFT_GAUGE, choice.name)?.apply()
    }

    /** The right wing's gauge, with the same narrow write as [updateTurboLeftGauge]. */
    fun updateTurboRightGauge(choice: TurboGaugeChoice) {
        val updated = buttonState.value.copy(turboRightGauge = choice)
        buttonState.value = updated
        prefs?.edit()?.putString(KEY_BUTTON_TURBO_RIGHT_GAUGE, choice.name)?.apply()
    }

    /**
     * Sets the quick-launch row's apps, in the order given.
     *
     * Narrow for the third time and the same reason [updatePanelWidth] and [updatePanelLayout] are: the
     * picker can be open while a game is running, which means the overlay service may be dragging the
     * button at the same moment, and a whole-config write from this screen would carry a stale x and y
     * back to disk over the position the finger just left.
     *
     * Normalised through the model rather than trusted from the caller, so the cap and the package-name
     * check apply to the write as well as to the read — the picker enforces both already, and a rule
     * enforced only in the UI is a rule the next caller does not get.
     */
    fun updateQuickApps(packages: List<String>) {
        val updated = buttonState.value.copy(quickAppPackages = packages).normalised()
        buttonState.value = updated
        prefs?.edit()
            ?.putString(KEY_BUTTON_QUICK_APPS, updated.quickAppPackages.joinToString(SEPARATOR))
            ?.apply()
    }

    private fun readButton(): FloatingButtonConfig {
        val p = prefs ?: return FloatingButtonConfig()
        val defaults = FloatingButtonConfig()
        return FloatingButtonConfig(
            show = p.getBoolean(KEY_BUTTON_SHOW, defaults.show),
            x = p.getInt(KEY_BUTTON_X, defaults.x),
            y = p.getInt(KEY_BUTTON_Y, defaults.y),
            sizeDp = p.getInt(KEY_BUTTON_SIZE, defaults.sizeDp),
            style = enumOrDefault(
                p.getString(KEY_BUTTON_STYLE, null),
                FloatingButtonStyle.entries,
                defaults.style,
            ),
            opacityPercent = p.getInt(KEY_BUTTON_OPACITY, defaults.opacityPercent),
            snapToEdge = p.getBoolean(KEY_BUTTON_SNAP, defaults.snapToEdge),
            idleOpacityPercent = p.getInt(KEY_BUTTON_IDLE_OPACITY, defaults.idleOpacityPercent),
            hapticFeedback = p.getBoolean(KEY_BUTTON_HAPTIC, defaults.hapticFeedback),
            tapOpensPanel = p.getBoolean(KEY_BUTTON_TAP_OPENS_PANEL, defaults.tapOpensPanel),
            doubleTapForPanel = p.getBoolean(KEY_BUTTON_DOUBLE_TAP_PANEL, defaults.doubleTapForPanel),
            panelWidthDp = p.getInt(KEY_BUTTON_PANEL_WIDTH, defaults.panelWidthDp),
            panelLayout = enumOrDefault(
                p.getString(KEY_BUTTON_PANEL_LAYOUT, null),
                PanelLayoutStyle.entries,
                defaults.panelLayout,
            ),
            turboLeftGauge = enumOrDefault(
                p.getString(KEY_BUTTON_TURBO_LEFT_GAUGE, null),
                TurboGaugeChoice.entries,
                defaults.turboLeftGauge,
            ),
            turboRightGauge = enumOrDefault(
                p.getString(KEY_BUTTON_TURBO_RIGHT_GAUGE, null),
                TurboGaugeChoice.entries,
                defaults.turboRightGauge,
            ),
            showQuickApps = p.getBoolean(KEY_BUTTON_QUICK_APPS_SHOW, defaults.showQuickApps),
            quickAppPackages = readQuickApps(p),
            portraitXFraction = p.getFloatOrNull(KEY_BUTTON_PORTRAIT_X),
            portraitYFraction = p.getFloatOrNull(KEY_BUTTON_PORTRAIT_Y),
            landscapeXFraction = p.getFloatOrNull(KEY_BUTTON_LANDSCAPE_X),
            landscapeYFraction = p.getFloatOrNull(KEY_BUTTON_LANDSCAPE_Y),
        ).normalised()
    }

    /**
     * A stored fraction, or null if the button has never been placed in that orientation.
     *
     * `SharedPreferences` has no nullable float, so absence is the key not being there — which is exactly
     * what an older file (written before this app knew about fractions) looks like. Those files read back
     * null on all four and the service falls back to the pixel [KEY_BUTTON_X]/[KEY_BUTTON_Y] pair, so no
     * migration is needed and a downgrade loses only the per-orientation memory, never the button.
     */
    private fun SharedPreferences.getFloatOrNull(key: String): Float? =
        if (contains(key)) getFloat(key, 0f) else null

    private fun SharedPreferences.getLongOrNull(key: String): Long? =
        if (contains(key)) getLong(key, 0L) else null

    /**
     * The quick-launch row's packages, in the order the user arranged them.
     *
     * A separated string and not a `StringSet`, for the reason [readNeverKill] gives and one more that
     * is specific to this list: a set has no order, and here the order *is* the setting — the row is a
     * set of positions under a thumb. `FloatingButtonConfig.normalised()` validates every entry and
     * caps the count, so a hand-edited file cannot put arbitrary text under an icon or forty icons over
     * a game. Absent reads back empty, never a default: which apps matter is not GameCore's guess.
     */
    private fun readQuickApps(p: SharedPreferences): List<String> =
        p.getString(KEY_BUTTON_QUICK_APPS, null)
            ?.split(SEPARATOR)
            ?.filter { it.isNotBlank() }
            .orEmpty()

    private fun writeButton(value: FloatingButtonConfig) {
        prefs?.edit()?.apply {
            putBoolean(KEY_BUTTON_SHOW, value.show)
            putInt(KEY_BUTTON_X, value.x)
            putInt(KEY_BUTTON_Y, value.y)
            putInt(KEY_BUTTON_SIZE, value.sizeDp)
            putString(KEY_BUTTON_STYLE, value.style.name)
            putInt(KEY_BUTTON_OPACITY, value.opacityPercent)
            putBoolean(KEY_BUTTON_SNAP, value.snapToEdge)
            putInt(KEY_BUTTON_IDLE_OPACITY, value.idleOpacityPercent)
            putBoolean(KEY_BUTTON_HAPTIC, value.hapticFeedback)
            putBoolean(KEY_BUTTON_TAP_OPENS_PANEL, value.tapOpensPanel)
            putBoolean(KEY_BUTTON_DOUBLE_TAP_PANEL, value.doubleTapForPanel)
            putInt(KEY_BUTTON_PANEL_WIDTH, value.panelWidthDp)
            putString(KEY_BUTTON_PANEL_LAYOUT, value.panelLayout.name)
            putString(KEY_BUTTON_TURBO_LEFT_GAUGE, value.turboLeftGauge.name)
            putString(KEY_BUTTON_TURBO_RIGHT_GAUGE, value.turboRightGauge.name)
            putBoolean(KEY_BUTTON_QUICK_APPS_SHOW, value.showQuickApps)
            putString(KEY_BUTTON_QUICK_APPS, value.quickAppPackages.joinToString(SEPARATOR))
            putFloatOrRemove(KEY_BUTTON_PORTRAIT_X, value.portraitXFraction)
            putFloatOrRemove(KEY_BUTTON_PORTRAIT_Y, value.portraitYFraction)
            putFloatOrRemove(KEY_BUTTON_LANDSCAPE_X, value.landscapeXFraction)
            putFloatOrRemove(KEY_BUTTON_LANDSCAPE_Y, value.landscapeYFraction)
        }?.apply()
    }

    /** Write a fraction, or clear the key when it is null so a reset genuinely forgets, not stores zero. */
    private fun SharedPreferences.Editor.putFloatOrRemove(key: String, value: Float?) {
        if (value != null) putFloat(key, value) else remove(key)
    }

    // ------------------------------------------------------------------- dock

    /** Whole-config write from the settings screen — opacity, size, snap, haptics, panel width, show. */
    fun updateDock(transform: (DockConfig) -> DockConfig) {
        val updated = transform(dockState.value).normalised()
        dockState.value = updated
        writeDock(updated)
    }

    /**
     * Sends the dock back to a pixel default and forgets every remembered fraction — "reset position".
     *
     * Narrow like [updateButtonPosition] and for the same reason: a reset from the settings screen must
     * not carry a stale x/y from a dock being dragged in a game at the same moment, and leaving the four
     * fraction keys behind would let the next resolve re-place the dock from a fraction just discarded.
     */
    fun updateDockPosition(x: Int, y: Int) {
        val updated = dockState.value.copy(x = x, y = y).clearedPositionFractions()
        dockState.value = updated
        prefs?.edit()
            ?.putInt(KEY_DOCK_X, x)
            ?.putInt(KEY_DOCK_Y, y)
            ?.remove(KEY_DOCK_PORTRAIT_X)
            ?.remove(KEY_DOCK_PORTRAIT_Y)
            ?.remove(KEY_DOCK_LANDSCAPE_X)
            ?.remove(KEY_DOCK_LANDSCAPE_Y)
            ?.apply()
    }

    /**
     * Drag-release and rotation-rescale from the overlay service: the pixel position for this screen plus
     * the fraction it works out to in the orientation it happened in. Mirrors [updateButtonPlacement] —
     * only the given orientation's pair is touched, and it is a write per gesture, not a whole-config round
     * trip, so a drag in a game cannot carry a stale field from the settings screen back to disk.
     */
    fun updateDockPlacement(x: Int, y: Int, portrait: Boolean, xFraction: Float, yFraction: Float) {
        val updated = dockState.value
            .copy(x = x, y = y)
            .withPositionFraction(portrait, xFraction, yFraction)
        dockState.value = updated
        val keyX = if (portrait) KEY_DOCK_PORTRAIT_X else KEY_DOCK_LANDSCAPE_X
        val keyY = if (portrait) KEY_DOCK_PORTRAIT_Y else KEY_DOCK_LANDSCAPE_Y
        prefs?.edit()
            ?.putInt(KEY_DOCK_X, x)
            ?.putInt(KEY_DOCK_Y, y)
            ?.putFloat(keyX, xFraction)
            ?.putFloat(keyY, yFraction)
            ?.apply()
    }

    // -------------------------------------------------------------------- wheel

    /**
     * Whole-config write for the High Sensitivity Wheel.
     *
     * One JSON document, normalised on the way in, for the reason the dock's writer uses scalar keys for
     * its flat fields and this one cannot: the profile library is a list of records with their own
     * namespaces. The write is synchronous in memory and `apply()` on disk, so a quick-panel change while
     * a game is running is visible to the next pointer sample without a keystore round trip in that sample.
     */
    fun updateWheel(transform: (WheelConfig) -> WheelConfig) {
        val updated = transform(wheelState.value).normalised()
        wheelState.value = updated
        prefs?.edit()
            ?.putString(KEY_WHEEL_CONFIG, WheelConfigCodec.encode(updated))
            ?.apply()
    }

    /** The wheel's whole document, decoded through the same total codec a backup uses. */
    private fun readWheel(): WheelConfig =
        WheelConfigCodec.decode(prefs?.getString(KEY_WHEEL_CONFIG, null))

    private fun readDock(): DockConfig {
        val p = prefs ?: return DockConfig()
        val defaults = DockConfig()
        return DockConfig(
            show = p.getBoolean(KEY_DOCK_SHOW, defaults.show),
            actionOrder = readDockActionOrder(p),
            hiddenActions = readDockHiddenActions(p),
            sizeDp = p.getInt(KEY_DOCK_SIZE, defaults.sizeDp),
            opacity = p.getFloat(KEY_DOCK_OPACITY, defaults.opacity),
            snapToEdge = p.getBoolean(KEY_DOCK_SNAP, defaults.snapToEdge),
            hapticFeedback = p.getBoolean(KEY_DOCK_HAPTIC, defaults.hapticFeedback),
            panelWidthDp = p.getInt(KEY_DOCK_PANEL_WIDTH, defaults.panelWidthDp),
            x = p.getInt(KEY_DOCK_X, defaults.x),
            y = p.getInt(KEY_DOCK_Y, defaults.y),
            portraitXFraction = p.getFloatOrNull(KEY_DOCK_PORTRAIT_X),
            portraitYFraction = p.getFloatOrNull(KEY_DOCK_PORTRAIT_Y),
            landscapeXFraction = p.getFloatOrNull(KEY_DOCK_LANDSCAPE_X),
            landscapeYFraction = p.getFloatOrNull(KEY_DOCK_LANDSCAPE_Y),
        ).normalised()
    }

    /**
     * The dock's action order, as names joined by [SEPARATOR] (feature 4).
     *
     * A separated string and not a `StringSet` for the reason [readStats] and [readQuickApps] give: a set
     * has no order, and here the order *is* the setting — these are grid positions under a thumb.
     *
     * The absent key is the load-bearing case. Null means "this user has never arranged the dock", which is
     * every user upgrading from 3.7.0, and it falls back to [DockActionId.DEFAULT_ORDER] so their panel
     * opens exactly as it did before the update. A *present* key is honoured even when it parses to
     * nothing, because [DockActions.parseOrder] completes a short or junk-filled list rather than
     * discarding it — a file hand-edited into nonsense produces the default arrangement, which is feature
     * 6's "corrupted settings fall back to defaults", and it does so without losing the parts that parsed.
     */
    private fun readDockActionOrder(p: SharedPreferences): List<DockActionId> {
        val raw = p.getString(KEY_DOCK_ACTION_ORDER, null) ?: return DockActionId.DEFAULT_ORDER
        return DockActions.parseOrder(raw.split(SEPARATOR).filter { it.isNotBlank() })
    }

    /**
     * The dock actions the user switched off, as names joined by [SEPARATOR] (feature 4).
     *
     * Absent falls back to [DockActionId.DEFAULT_HIDDEN] — everything outside the five controls the dock
     * shipped with — for the same upgrade reason [readDockActionOrder] documents. Present-but-empty is a
     * genuine state and is honoured: it is the user who switched everything on, and defaulting it would
     * silently undo that on every launch.
     */
    private fun readDockHiddenActions(p: SharedPreferences): Set<DockActionId> {
        val raw = p.getString(KEY_DOCK_HIDDEN_ACTIONS, null) ?: return DockActionId.DEFAULT_HIDDEN
        return DockActions.parseHidden(raw.split(SEPARATOR).filter { it.isNotBlank() })
    }

    private fun writeDock(value: DockConfig) {
        prefs?.edit()?.apply {
            putBoolean(KEY_DOCK_SHOW, value.show)
            putString(KEY_DOCK_ACTION_ORDER, value.actionOrder.joinToString(SEPARATOR) { it.name })
            putString(KEY_DOCK_HIDDEN_ACTIONS, encodeHiddenActions(value.hiddenActions))
            putInt(KEY_DOCK_SIZE, value.sizeDp)
            putFloat(KEY_DOCK_OPACITY, value.opacity)
            putBoolean(KEY_DOCK_SNAP, value.snapToEdge)
            putBoolean(KEY_DOCK_HAPTIC, value.hapticFeedback)
            putInt(KEY_DOCK_PANEL_WIDTH, value.panelWidthDp)
            putInt(KEY_DOCK_X, value.x)
            putInt(KEY_DOCK_Y, value.y)
            putFloatOrRemove(KEY_DOCK_PORTRAIT_X, value.portraitXFraction)
            putFloatOrRemove(KEY_DOCK_PORTRAIT_Y, value.portraitYFraction)
            putFloatOrRemove(KEY_DOCK_LANDSCAPE_X, value.landscapeXFraction)
            putFloatOrRemove(KEY_DOCK_LANDSCAPE_Y, value.landscapeYFraction)
        }?.apply()
    }

    /**
     * The hidden set as names, in enum order.
     *
     * Sorted rather than written in whatever order the set happens to iterate in, because the value is a
     * set and the file is the thing a backup diffs: two identical arrangements that stringify differently
     * would read as a change to anything comparing files, and an unstable string is also a nuisance to
     * assert on in a test.
     */
    private fun encodeHiddenActions(hidden: Set<DockActionId>): String =
        hidden.sortedBy { it.ordinal }.joinToString(SEPARATOR) { it.name }

    /**
     * Sets the dock panel's arrangement — which controls it offers and in what order (features 4–5).
     *
     * Narrow like [updateQuickApps] and for exactly its reason: the customisation screen can be open while
     * a game is running, which means the overlay service may be dragging the dock at that same moment, and
     * a whole-config write from this screen would carry a stale x and y back to disk over the position the
     * finger just left. Only the two action keys are touched.
     *
     * Normalised through the model rather than trusted from the caller, so the complete-and-distinct rule
     * applies to the write as well as to the read. A rule enforced only in the UI is a rule the next caller
     * does not get.
     */
    fun updateDockActions(order: List<DockActionId>, hidden: Set<DockActionId>) {
        val updated = dockState.value.copy(actionOrder = order, hiddenActions = hidden).normalised()
        dockState.value = updated
        prefs?.edit()
            ?.putString(KEY_DOCK_ACTION_ORDER, updated.actionOrder.joinToString(SEPARATOR) { it.name })
            ?.putString(KEY_DOCK_HIDDEN_ACTIONS, encodeHiddenActions(updated.hiddenActions))
            ?.apply()
    }

    /**
     * Puts the dock's appearance and position back to the shipped values — "Reset dock" (feature 6).
     *
     * Writes the appearance keys and clears the four remembered fractions, and touches **nothing else**:
     * the action arrangement, the dock's on/off and every other preference in the file survive. That
     * narrowness is the feature — the user asked for one thing to be reset, and a reset that reached into
     * unrelated settings would be the bug this is written to avoid. The fraction keys are removed rather
     * than zeroed for the reason [updateDockPosition] gives: a fraction left behind re-places the dock on
     * the next resolve from a position the user just discarded.
     */
    fun resetDockAppearance() {
        val updated = dockState.value.withDefaultAppearance().normalised()
        dockState.value = updated
        prefs?.edit()
            ?.putInt(KEY_DOCK_SIZE, updated.sizeDp)
            ?.putFloat(KEY_DOCK_OPACITY, updated.opacity)
            ?.putBoolean(KEY_DOCK_SNAP, updated.snapToEdge)
            ?.putBoolean(KEY_DOCK_HAPTIC, updated.hapticFeedback)
            ?.putInt(KEY_DOCK_PANEL_WIDTH, updated.panelWidthDp)
            ?.putInt(KEY_DOCK_X, updated.x)
            ?.putInt(KEY_DOCK_Y, updated.y)
            ?.remove(KEY_DOCK_PORTRAIT_X)
            ?.remove(KEY_DOCK_PORTRAIT_Y)
            ?.remove(KEY_DOCK_LANDSCAPE_X)
            ?.remove(KEY_DOCK_LANDSCAPE_Y)
            ?.apply()
    }

    /**
     * Puts the dock panel's arrangement back to the shipped five — "Reset quick actions" (feature 6).
     *
     * The mirror of [resetDockAppearance], and narrow in the same way: two keys, nothing else. Size,
     * opacity, snap, haptics, panel width and the remembered position all survive, because a user resetting
     * which buttons are on the dock has not asked to have the dock moved or resized.
     */
    fun resetDockActions() {
        val updated = dockState.value.withDefaultActions().normalised()
        dockState.value = updated
        prefs?.edit()
            ?.putString(KEY_DOCK_ACTION_ORDER, updated.actionOrder.joinToString(SEPARATOR) { it.name })
            ?.putString(KEY_DOCK_HIDDEN_ACTIONS, encodeHiddenActions(updated.hiddenActions))
            ?.apply()
    }

    // ----------------------------------------------------------------- colour

    /**
     * Records a slider movement.
     *
     * Called on every change from both the full editor and the overlay panel's three quick
     * sliders, which is many times per drag. `SharedPreferences.apply()` is asynchronous and
     * batched by the framework, so this is a memory write plus an enqueued commit rather than a
     * disk write per frame — but note what it is *not* doing: it does not apply anything to the
     * display. Storing what the user chose and asking the settings provider to honour it are two
     * different operations, and only one of them can fail.
     */
    fun updateColorCorrection(transform: (ColorCorrection) -> ColorCorrection) {
        val updated = transform(colorState.value).normalised()
        colorState.value = updated
        writeColor(updated)
    }

    /** Replaces the stored values outright, for "load this preset into the sliders". */
    fun setColorCorrection(correction: ColorCorrection) = updateColorCorrection { correction }

    /**
     * Which saved preset the sliders currently reflect, or null for values the user built by hand.
     *
     * Set alongside [setColorCorrection] when a preset is loaded, and cleared by the editor as soon
     * as a slider moves — a chip still showing "Night" highlighted after the user has warmed it by
     * another 20% is a label that has stopped being true.
     */
    var activeColorPresetId: Long?
        get() = prefs?.getLong(KEY_ACTIVE_COLOR, -1L)?.takeIf { it > 0L }
        set(value) {
            prefs?.edit()?.putLong(KEY_ACTIVE_COLOR, value ?: -1L)?.apply()
        }

    private fun readColor(): ColorCorrection {
        val p = prefs ?: return ColorCorrection.NEUTRAL
        val defaults = ColorCorrection.NEUTRAL
        return ColorCorrection(
            redGain = p.getInt(KEY_COLOR_RED, defaults.redGain),
            greenGain = p.getInt(KEY_COLOR_GREEN, defaults.greenGain),
            blueGain = p.getInt(KEY_COLOR_BLUE, defaults.blueGain),
            gammaMode = enumOrDefault(
                p.getString(KEY_COLOR_GAMMA_MODE, null),
                GammaMode.entries,
                defaults.gammaMode,
            ),
            gamma = p.getInt(KEY_COLOR_GAMMA, defaults.gamma),
            redGamma = p.getInt(KEY_COLOR_RED_GAMMA, defaults.redGamma),
            greenGamma = p.getInt(KEY_COLOR_GREEN_GAMMA, defaults.greenGamma),
            blueGamma = p.getInt(KEY_COLOR_BLUE_GAMMA, defaults.blueGamma),
            saturation = p.getInt(KEY_COLOR_SATURATION, defaults.saturation),
            contrast = p.getInt(KEY_COLOR_CONTRAST, defaults.contrast),
            hueDegrees = p.getInt(KEY_COLOR_HUE, defaults.hueDegrees),
            brightnessOffset = p.getInt(KEY_COLOR_BRIGHTNESS, defaults.brightnessOffset),
            visionFilter = enumOrDefault(
                p.getString(KEY_COLOR_FILTER, null),
                ColorVisionFilter.entries,
                defaults.visionFilter,
            ),
            invertColors = p.getBoolean(KEY_COLOR_INVERT, defaults.invertColors),
        ).normalised()
    }

    private fun writeColor(value: ColorCorrection) {
        prefs?.edit()?.apply {
            putInt(KEY_COLOR_RED, value.redGain)
            putInt(KEY_COLOR_GREEN, value.greenGain)
            putInt(KEY_COLOR_BLUE, value.blueGain)
            putString(KEY_COLOR_GAMMA_MODE, value.gammaMode.name)
            putInt(KEY_COLOR_GAMMA, value.gamma)
            putInt(KEY_COLOR_RED_GAMMA, value.redGamma)
            putInt(KEY_COLOR_GREEN_GAMMA, value.greenGamma)
            putInt(KEY_COLOR_BLUE_GAMMA, value.blueGamma)
            putInt(KEY_COLOR_SATURATION, value.saturation)
            putInt(KEY_COLOR_CONTRAST, value.contrast)
            putInt(KEY_COLOR_HUE, value.hueDegrees)
            putInt(KEY_COLOR_BRIGHTNESS, value.brightnessOffset)
            putString(KEY_COLOR_FILTER, value.visionFilter.name)
            putBoolean(KEY_COLOR_INVERT, value.invertColors)
        }?.apply()
    }

    // ----------------------------------------------------------- crosshair + layout

    /**
     * The active crosshair preset and HUD layout, when no game profile is in charge.
     *
     * These are the "manual" selections — what the crosshair screen's preview toggle and the HUD
     * screen's overlay toggle use. A running profile overrides them for the duration of a session
     * and puts them back afterwards, which is why they are stored rather than derived: after a
     * session ends there has to be something to go back to.
     */
    var activeCrosshairPresetId: Long?
        get() = prefs?.getLong(KEY_ACTIVE_CROSSHAIR, -1L)?.takeIf { it > 0L }
        set(value) {
            prefs?.edit()?.putLong(KEY_ACTIVE_CROSSHAIR, value ?: -1L)?.apply()
        }

    var activeHudLayoutId: Long?
        get() = prefs?.getLong(KEY_ACTIVE_HUD, -1L)?.takeIf { it > 0L }
        set(value) {
            prefs?.edit()?.putLong(KEY_ACTIVE_HUD, value ?: -1L)?.apply()
        }

    var showCrosshairOverlay: Boolean
        get() = prefs?.getBoolean(KEY_SHOW_CROSSHAIR, false) ?: false
        set(value) {
            prefs?.edit()?.putBoolean(KEY_SHOW_CROSSHAIR, value)?.apply()
        }

    var showHudOverlay: Boolean
        get() = prefs?.getBoolean(KEY_SHOW_HUD, false) ?: false
        set(value) {
            prefs?.edit()?.putBoolean(KEY_SHOW_HUD, value)?.apply()
        }

    /**
     * The colours the user mixed in the crosshair picker, most recent first.
     *
     * A plain `var` like the two above rather than a fifth `MutableStateFlow`, because nothing observes
     * this: the crosshair screen reads it when it opens and after it adds one, and the overlay's
     * quick-pick row reads it when the panel opens. A flow would exist to push a change to a screen that
     * caused the change.
     *
     * Every rule about ordering, opacity and the cap lives in [CustomCrosshairColours], which both the
     * getter and the setter go through — so a list that got into the file by some other route still reads
     * back clean, and the same is true of one written by a caller that skipped [CustomCrosshairColours
     * .remember].
     */
    var customCrosshairColours: List<Int>
        get() = CustomCrosshairColours.decode(prefs?.getString(KEY_CUSTOM_CROSSHAIR_COLOURS, null))
        set(value) {
            prefs?.edit()
                ?.putString(KEY_CUSTOM_CROSSHAIR_COLOURS, CustomCrosshairColours.encode(value))
                ?.apply()
        }

    /**
     * Whether the user has already been asked to exempt GameCore from battery optimisation.
     *
     * Stored so §24B's prompt happens when overlay or session tracking is switched on and then not
     * again. A dialog that reappears every launch is how users learn to dismiss dialogs without
     * reading them.
     */
    var hasAskedBatteryExemption: Boolean
        get() = prefs?.getBoolean(KEY_ASKED_BATTERY, false) ?: false
        set(value) {
            prefs?.edit()?.putBoolean(KEY_ASKED_BATTERY, value)?.apply()
        }

    /**
     * Resets everything to defaults.
     *
     * Settings only — not the database. "Clear history" and "reset settings" are separate actions
     * in Settings because they destroy different things, and one button doing both would delete
     * session history for someone who wanted their accent colour back.
     */
    fun resetToDefaults() {
        prefs?.edit()?.clear()?.commit()
        settingsState.value = AppSettings()
        overlayState.value = OverlayConfig()
        buttonState.value = FloatingButtonConfig()
        dockState.value = DockConfig()
        wheelState.value = WheelConfig()
        colorState.value = ColorCorrection.NEUTRAL
        scheduleState.value = AppearanceSchedule()
    }

    // --------------------------------------------------------------------- internals

    private fun openPreferences(): SharedPreferences? = runCatching {
        EncryptedSharedPreferences.create(
            context,
            FILE_NAME,
            MasterKey.Builder(context, MASTER_KEY_ALIAS)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrNull()

    private fun <T : Enum<T>> enumOrDefault(name: String?, values: List<T>, fallback: T): T =
        values.firstOrNull { it.name == name } ?: fallback

    private companion object {
        const val FILE_NAME = "gamecore-settings"

        /** Distinct from the database key's alias: losing one must not take the other with it. */
        const val MASTER_KEY_ALIAS = "gamecore_prefs_master_key"

        /** `|` cannot appear in an enum constant name, so it needs no escaping. */
        const val SEPARATOR = "|"

        const val KEY_THEME = "theme"
        const val KEY_ACCENT = "accent"
        const val KEY_UI_SCALE = "ui_scale"
        const val KEY_LANGUAGE = "language_tag"
        const val KEY_PLUGIN_SECTION_FONT = "plugin_section_font"
        const val KEY_PLUGIN_SECTION_FONT_SCALE = "plugin_section_font_scale"
        const val KEY_DYNAMIC_COLOUR = "dynamic_colour"
        const val KEY_USE_CUSTOM_ACCENT = "use_custom_accent"
        const val KEY_CUSTOM_ACCENT = "custom_accent_argb"
        const val KEY_USE_WALLPAPER = "use_wallpaper"
        const val KEY_REDLINE_SKIN = "redline_skin"
        const val KEY_ENGINE_OVERRIDES_PLUGINS = "engine_overrides_plugins"
        const val KEY_WALLPAPER_PATH = "wallpaper_path"
        const val KEY_WALLPAPER_SCRIM = "wallpaper_scrim_percent"
        const val KEY_COMPACT_DENSITY = "compact_density"
        const val KEY_SHOW_BUILTIN_HOME_STATS = "show_builtin_home_stats"
        const val KEY_SHOW_3D_HOME_STATS = "show_3d_home_stats"
        const val KEY_REDUCED_EFFECTS = "reduced_effects"
        const val KEY_ANIMATIONS = "animations_mode"
        const val KEY_STARTUP_ANIMATION = "startup_animation_style"
        const val KEY_HAPTICS = "haptics_enabled"
        const val KEY_ALLOW_ELEVATED = "allow_elevated"
        const val KEY_AUTO_APPLY = "auto_apply"
        const val KEY_RESOLUTION_NOTICE = "resolution_notice"
        const val KEY_CONFIG_EDIT_NOTICE = "config_edit_notice"
        const val KEY_INSTANT_REPLAY_NOTICE = "instant_replay_notice"
        const val KEY_TRACK_SESSIONS = "track_sessions"
        const val KEY_DETECT_INTERVAL = "detect_interval"
        const val KEY_SAMPLE_INTERVAL = "sample_interval"
        const val KEY_MEASURE_LATENCY = "measure_latency"
        const val KEY_LATENCY_HOST = "latency_host"
        const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        const val KEY_THERMAL_WARNINGS = "thermal_warnings"
        const val KEY_BACKGROUND_MONITOR = "background_monitor"
        const val KEY_CONFIRM_DISCARD = "confirm_discard"
        const val KEY_RECORDING_QUALITY = "recording_quality"
        const val KEY_SEEN_INTRO = "seen_intro"
        const val KEY_SETUP_VERSION = "setup_version"
        const val KEY_SETUP_DISMISSED = "setup_dismissed"
        const val KEY_SETUP_STEP = "setup_step"
        const val KEY_SETUP_CHOICES = "setup_choices"
        const val KEY_NEVER_KILL = "never_kill"
        const val KEY_SUGGESTION_DISMISSALS = "suggestion_dismissals"
        const val KEY_TRIGGER_ENABLED = "trigger_enabled"
        const val KEY_TRIGGER_METHOD = "trigger_method"
        const val KEY_TRIGGER_ACTION = "trigger_action"
        const val KEY_TRIGGER_WINDOW = "trigger_window"
        const val KEY_TRIGGER_SHAKE = "trigger_shake"
        const val KEY_TRIGGER_PASS_THROUGH = "trigger_pass_through"
        const val KEY_AIMLAB_ENABLED = "aimlab_enabled"
        const val KEY_AIMLAB_ORIENTATION = "aimlab_orientation"
        const val KEY_AIMLAB_FOV = "aimlab_horizontal_fov"

        const val KEY_SCOUT_ZOOM = "scout_zoom_tenths"
        const val KEY_SCOUT_LIFT = "scout_lift_percent"
        const val KEY_HUNT_ENABLED = "hunt_enabled"
        const val KEY_HUNT_FILTER = "hunt_filter"
        const val KEY_WHEEL_ENABLED = "wheel_guide_enabled"
        const val KEY_WHEEL_RADIUS = "wheel_guide_radius_percent"
        const val KEY_WHEEL_SENSITIVITY = "wheel_sensitivity_percent"
        const val KEY_ADVANCED_HUD_ENABLED = "advanced_hud_enabled"
        const val KEY_NETWORK_STABILITY_ENABLED = "network_stability_enabled"
        const val KEY_CUSTOM_MODULES_ENABLED = "custom_modules_enabled"
        const val KEY_SCREEN_EXTRACTION_ENABLED = "screen_extraction_enabled"
        const val KEY_TOUCH_SAMPLING_ENABLED = "touch_sampling_enabled"
        const val KEY_VOLUME_POINT_TRIGGER_ENABLED = "volume_point_trigger_enabled"
        const val KEY_DOCK_CUSTOMIZATION_ENABLED = "dock_customization_enabled"
        const val KEY_QUICK_ACTIONS_ENABLED = "quick_actions_enabled"
        const val KEY_LEFT_HANDED = "left_handed_layout"
        const val KEY_TARGET_PALETTE = "target_palette"
        const val KEY_LARGER_TOUCH_TARGETS = "larger_touch_targets"
        const val KEY_RETENTION_DAYS = "retention_days"
        const val KEY_DETECTION_EXCLUDED = "detection_excluded_packages"
        const val KEY_PINNED_PACKAGE = "pinned_package"
        const val KEY_CUSTOM_ASPECT_RATIOS = "custom_aspect_ratios"
        const val KEY_LAST_SEEN_WHATSNEW = "last_seen_whatsnew_version"
        const val KEY_OPTIMIZATION_GOAL = "optimization_goal"
        const val KEY_SMART_LEARNING = "smart_learning_enabled"
        const val KEY_INTELLIGENCE_FREQUENCY = "intelligence_analysis_frequency"
        const val KEY_INTELLIGENCE_NOTIFICATIONS = "intelligence_notifications_enabled"
        const val KEY_LAST_INTELLIGENCE_ANALYSIS = "last_intelligence_analysis_at"
        const val KEY_APPEARANCE_SCHEDULE = "appearance_schedule"
        const val KEY_BACKUP_ENABLED = "backup_schedule_enabled"
        const val KEY_BACKUP_FOLDER_URI = "backup_schedule_folder_uri"
        const val KEY_BACKUP_INTERVAL_DAYS = "backup_schedule_interval_days"
        const val KEY_BACKUP_LAST_ATTEMPT = "backup_schedule_last_attempt"
        const val KEY_BACKUP_LAST_SUCCESS = "backup_schedule_last_success"
        const val KEY_BACKUP_LAST_FAILURE = "backup_schedule_last_failure"

        const val KEY_SHOW_PILL = "pill_show"
        const val KEY_PILL_X = "pill_x"
        const val KEY_PILL_Y = "pill_y"
        const val KEY_PILL_STATS = "pill_stats"
        const val KEY_PILL_INTERVAL = "pill_interval"
        const val KEY_PILL_TEXT_SIZE = "pill_text_size"
        const val KEY_PILL_OPACITY = "pill_opacity"
        const val KEY_PILL_CORNER = "pill_corner"
        const val KEY_PILL_VERTICAL = "pill_vertical"
        const val KEY_PILL_LABELS = "pill_labels"
        const val KEY_PILL_DISPLAY_MODE = "pill_display_mode"
        const val KEY_HUD_DISPLAY_MODE = "hud_display_mode"
        const val KEY_QUICK_PINS = "quick_pins"
        const val KEY_QUICK_AUTO_CLOSE = "quick_auto_close"
        const val KEY_MACROS = "quick_macros"

        const val KEY_BUTTON_SHOW = "button_show"
        const val KEY_BUTTON_X = "button_x"
        const val KEY_BUTTON_Y = "button_y"
        const val KEY_BUTTON_SIZE = "button_size"
        const val KEY_BUTTON_STYLE = "button_style"
        const val KEY_BUTTON_OPACITY = "button_opacity"
        const val KEY_BUTTON_SNAP = "button_snap"
        const val KEY_BUTTON_IDLE_OPACITY = "button_idle_opacity"
        const val KEY_BUTTON_HAPTIC = "button_haptic"
        const val KEY_BUTTON_TAP_OPENS_PANEL = "button_tap_opens_panel"
        const val KEY_BUTTON_DOUBLE_TAP_PANEL = "button_double_tap_panel"
        const val KEY_BUTTON_PANEL_WIDTH = "button_panel_width"
        const val KEY_BUTTON_PANEL_LAYOUT = "button_panel_layout"
        const val KEY_BUTTON_TURBO_LEFT_GAUGE = "button_turbo_left_gauge"
        const val KEY_BUTTON_TURBO_RIGHT_GAUGE = "button_turbo_right_gauge"
        const val KEY_BUTTON_QUICK_APPS_SHOW = "button_quick_apps_show"
        const val KEY_BUTTON_QUICK_APPS = "button_quick_apps"
        const val KEY_BUTTON_PORTRAIT_X = "button_portrait_x_fraction"
        const val KEY_BUTTON_PORTRAIT_Y = "button_portrait_y_fraction"
        const val KEY_BUTTON_LANDSCAPE_X = "button_landscape_x_fraction"
        const val KEY_BUTTON_LANDSCAPE_Y = "button_landscape_y_fraction"

        const val KEY_DOCK_SHOW = "dock_show"
        const val KEY_DOCK_ACTION_ORDER = "dock_action_order"
        const val KEY_DOCK_HIDDEN_ACTIONS = "dock_hidden_actions"
        const val KEY_DOCK_SIZE = "dock_size"
        const val KEY_DOCK_OPACITY = "dock_opacity"
        const val KEY_DOCK_SNAP = "dock_snap"
        const val KEY_DOCK_HAPTIC = "dock_haptic"
        const val KEY_DOCK_PANEL_WIDTH = "dock_panel_width"
        const val KEY_DOCK_X = "dock_x"
        const val KEY_DOCK_Y = "dock_y"
        const val KEY_DOCK_PORTRAIT_X = "dock_portrait_x_fraction"
        const val KEY_DOCK_PORTRAIT_Y = "dock_portrait_y_fraction"
        const val KEY_DOCK_LANDSCAPE_X = "dock_landscape_x_fraction"
        const val KEY_DOCK_LANDSCAPE_Y = "dock_landscape_y_fraction"

        /** The High Sensitivity Wheel's profile library and floating-button config, as one JSON document. */
        const val KEY_WHEEL_CONFIG = "wheel_config_json"

        const val KEY_ACTIVE_CROSSHAIR = "active_crosshair"
        const val KEY_ACTIVE_HUD = "active_hud"
        const val KEY_SHOW_CROSSHAIR = "show_crosshair"
        const val KEY_SHOW_HUD = "show_hud"
        const val KEY_CUSTOM_CROSSHAIR_COLOURS = "custom_crosshair_colours"
        const val KEY_ASKED_BATTERY = "asked_battery"

        const val KEY_ACTIVE_COLOR = "active_color"
        const val KEY_COLOR_RED = "color_red"
        const val KEY_COLOR_GREEN = "color_green"
        const val KEY_COLOR_BLUE = "color_blue"
        const val KEY_COLOR_GAMMA_MODE = "color_gamma_mode"
        const val KEY_COLOR_GAMMA = "color_gamma"
        const val KEY_COLOR_RED_GAMMA = "color_red_gamma"
        const val KEY_COLOR_GREEN_GAMMA = "color_green_gamma"
        const val KEY_COLOR_BLUE_GAMMA = "color_blue_gamma"
        const val KEY_COLOR_SATURATION = "color_saturation"
        const val KEY_COLOR_CONTRAST = "color_contrast"
        const val KEY_COLOR_HUE = "color_hue"
        const val KEY_COLOR_BRIGHTNESS = "color_brightness"
        const val KEY_COLOR_FILTER = "color_filter"
        const val KEY_COLOR_INVERT = "color_invert"
    }
}
