package com.gamecore.core.model

import com.gamecore.aimlab.engine.TargetPalette
import com.gamecore.core.common.TextSanitizer

/**
 * Everything in Settings that is not a profile, a layout or a preset.
 *
 * One data class rather than a bag of loose keys, because almost every screen needs several of
 * these at once and a `Flow` per key would mean a screen recomposing five times for one change.
 * The store reads them all out of one encrypted file in one pass.
 *
 * Nothing here is a capability. [allowElevatedReads] is the user's permission for GameCore to use
 * Shizuku when it is there, not a claim that it is there; [autoApplyProfiles] is a preference, not
 * a statement that usage access has been granted. Conflating the two is how an app ends up with a
 * settings screen that promises behaviour the device will not perform.
 */
data class AppSettings(
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val accent: AccentChoice = AccentChoice.CYAN,
    val uiScalePercent: Int = 100,
    val useDynamicColour: Boolean = false,

    /**
     * The BCP-47 tag of the language GameCore's own chrome is drawn in, or empty for "follow the device".
     *
     * A string rather than an enum name: catalogues are assets, so a translation can be added without
     * recompiling, and a tag written by a newer build must survive a downgrade instead of being erased.
     * An unknown tag simply resolves to English (see `AppLanguage.resolve`), which is also what happens
     * when the catalogue for a known tag is unreadable. Empty is the default for every existing install,
     * so upgrading changes no wording until the user chooses a language.
     */
    val languageTag: String = "",

    /**
     * The typeface used by the plugin manager, its consent screen and automation history.
     *
     * [PluginSectionFont.THEME] is the default and means "leave the current theme's own face alone",
     * so selecting a plugin theme still changes the plugin section. The other choices are a local
     * override for the one section a user may need to read while a theme is making the rest of the
     * app hard to use. It is stored as an enum name, so an older build that has never heard of a
     * newer choice reads it as [PluginSectionFont.THEME] rather than failing.
     */
    val pluginSectionFont: PluginSectionFont = PluginSectionFont.THEME,

    /**
     * An additional text-only scale for the plugin section, as a percentage.
     *
     * Separate from [uiScalePercent] on purpose: the global scale moves the whole interface, while
     * this one only changes type in the plugin manager. It is applied on top of whatever scale the
     * current theme and [uiScalePercent] already resolved, so turning it up never cancels the
     * accessibility setting the user chose for the rest of the app.
     */
    val pluginSectionFontScalePercent: Int = 100,

    /**
     * Use [customAccentArgb] instead of one of the eight [AccentChoice] swatches.
     *
     * A flag rather than a magic enum entry: the palette stays a clean, ordered eight, and "custom" is a
     * mode on top of it. When true and [customAccentArgb] is a usable colour, the theme builds from that;
     * when true but no custom colour has been picked yet, the theme falls back to [accent] — never to a
     * broken or invisible accent. [useDynamicColour] still wins over both where the platform supplies it.
     */
    val useCustomAccent: Boolean = false,

    /**
     * The user's chosen custom accent as an ARGB int, or null when none has been picked.
     *
     * Stored as a value the theme layer can read without a `Context`, exactly like [AccentChoice.argb].
     * The alpha byte is forced opaque in [normalised] so a half-transparent pick cannot make text on the
     * accent unreadable, and a null here with [useCustomAccent] on simply falls back to the palette accent.
     */
    val customAccentArgb: Int? = null,

    /**
     * Draw [wallpaperPath] behind the app instead of the scheme's flat background.
     *
     * A mode flag beside a nullable value, exactly like [useCustomAccent] and [customAccentArgb], and
     * for the same reason: "no image was ever imported" and "an image the user switched off" are
     * different states, and collapsing them into one would throw away an import every time the switch
     * went off. True with no usable path falls back to the flat background — never to a black screen.
     */
    val useWallpaper: Boolean = false,

    /**
     * The built-in REDLINE / RedMagic skin: the red-on-black scheme, the cut-corner jagged shapes, the
     * pinwheel mark and the restyled home banner. Off by default, so a user who never turns it on gets
     * exactly today's GameCore. A dark skin by construction — [com.gamecore.ui.theme.GameCoreTheme]
     * forces dark polarity when it is on, because a light Redline is a contradiction rather than a
     * variant. A plugin theme still outranks it: selecting a plugin on the Plugins screen is the more
     * specific act, and the skin steps aside so that selection is never silently overridden.
     */
    val redlineSkin: Boolean = false,

    /**
     * Let the Theme Engine's live colour outrank a plugin's theme.
     *
     * Off by default, and the precedence it reverses is deliberate: selecting a plugin theme on the
     * Plugins screen is a specific act, and a standing preference must not silently undo it. So this is
     * the switch that says "I know a plugin is supplying colours, and I want the engine's vector anyway".
     * When it is on, a plugin with `change_ui` no longer changes the app's colours — it keeps every other
     * thing it does (its screens, its panels, its settings) and only stops choosing the palette.
     *
     * Ignored when no engine is running: true with no vector to paint is simply "no override", never a
     * theme-less app. See [com.gamecore.ui.theme.GameCoreTheme].
     */
    val themeEngineOverridesPlugins: Boolean = false,

    /**
     * The absolute path of the imported wallpaper inside GameCore's own storage, or null when none.
     *
     * A path and not a `Uri`: the import decodes and re-encodes into app-private storage, so nothing
     * here depends on a content permission the provider can revoke, and the file stays GameCore's to
     * read for as long as this setting names it. Each import writes a *new* file name, so this value
     * changes whenever the image does — which is what makes the UI redraw. See `WallpaperImageStore`.
     */
    val wallpaperPath: String? = null,

    /**
     * How much of the scheme's background is laid over the wallpaper, as a percentage.
     *
     * Not a decoration. The theme contract guarantees `onSurface` text is legible against `background`,
     * and a photograph behind that text voids the guarantee silently — nothing fails, the app just
     * becomes unreadable in patches. So the scrim is always drawn and its floor is
     * [MIN_WALLPAPER_SCRIM], clamped in [normalised]. The user decides how much of their image shows
     * through; they cannot remove the guarantee.
     */
    val wallpaperScrimPercent: Int = DEFAULT_WALLPAPER_SCRIM,

    /**
     * Tighten between-element spacing across the app (§3 "Compact density option").
     *
     * Off by default. When on, the section and card gaps shrink by [Density.COMPACT_FACTOR] while inner
     * padding and the 48.dp touch-target floor are untouched — a denser layout, not a cramped one.
     */
    val compactDensity: Boolean = false,

    /**
     * Draw GameCore's own five live metric tiles on Home.
     *
     * On by default. Off leaves the plugin dashboard widgets in place for a user whose plugin already
     * shows the same CPU, RAM, battery, temperature and refresh-rate readings and does not want the
     * host's tiles repeated above them. The Device card and its diagnostics are not live stats and
     * stay available either way.
     */
    val showBuiltInHomeStats: Boolean = true,

    /**
     * Replace Home's live metric cards with the 3D instrument panel.
     *
     * When on, the Live performance section draws the CPU's cores, the memory banks, the battery, a
     * thermometer and the refresh panel as hardware whose shape carries the reading — the same modules
     * and mapping as the full 3D Stats layout. On by default; switching it off restores the original
     * rectangular cards and Material icons.
     */
    val show3DHomeStats: Boolean = true,

    /**
     * Forces the 3D instruments' static rendering on Home and the 3D Stats layout: no pulse, no
     * scrolling wave, no wide glow passes.
     *
     * Low-RAM devices turn this on automatically, so the screen degrades before it drops frames. The
     * switch exists for a user whose device the platform does not flag but who would still rather have
     * the shapes than the motion. It is scoped to that one screen; the rest of the app follows
     * [animations].
     */
    val reducedEffects: Boolean = false,

    /**
     * Whether the app animates, and whether it defers to the system's animator scale (§2 motion).
     *
     * [AnimationsMode.SYSTEM] (the default) multiplies our 150–250 ms tokens by the device's
     * `ANIMATOR_DURATION_SCALE`, so "reduce motion" in accessibility or Developer options genuinely reduces
     * ours — including to zero. [AnimationsMode.OFF] forces scale 0 regardless of the system; [ON] forces a
     * 1× scale even if the system is at 0, for a user who wants GameCore's motion without changing a global.
     */
    val animations: AnimationsMode = AnimationsMode.SYSTEM,

    /**
     * What the full-screen startup mask draws while plugins and the saved theme load.
     *
     * The mask is not decoration: the first frames of a launch can show [show3DHomeStats] before the
     * stored preference arrives, and a plugin theme arrives only after every installed package has been
     * read. Covering that settle is the point; the style only chooses which of the three compositions
     * does it. [StartupAnimationStyle.OFF] removes the mask entirely, for a user who would rather see
     * the app assemble itself than wait behind a cover.
     *
     * The global [animations] switch and the platform animator scale still win: with motion off the
     * chosen composition is drawn static rather than skipped, so the loading cover still does its job.
     * Stored by enum name, like every other choice here, so a value from a newer build reads as the
     * default rather than as corruption.
     */
    val startupAnimation: StartupAnimationStyle = StartupAnimationStyle.ORBIT,

    /**
     * Global haptics switch (§3). Off means no view performs a haptic, whatever it would otherwise do.
     *
     * A preference, not a capability: it cannot conjure a vibrator the device lacks, and a caller still
     * checks for one. It exists because a constant tick on every toggle is exactly the kind of thing a user
     * turns off once and expects to stay off everywhere, overlay included.
     */
    val hapticsEnabled: Boolean = true,

    /** Whether GameCore may use the elevated shell for reads and writes when it is available. */
    val allowElevatedReads: Boolean = true,

    /** Detect game launches and apply the matching profile without asking. */
    val autoApplyProfiles: Boolean = true,

    /**
     * Whether the §B7 one-time resolution-override note is still armed.
     *
     * A preference, not a capability — it says nothing about whether the elevated shell can change a
     * resolution, only whether the editor should explain what doing so means before the first time. True
     * on a fresh install; the editor flips it false the moment the user continues past the note, which is
     * what makes it "one-time". Exposed in Settings so it is revocable: turning it back on re-arms the note,
     * the same way [showThermalWarnings] and [confirmBeforeDiscard] are plain on/off warnings the user owns.
     *
     * Global rather than per-profile because the thing being explained — what a system-level resolution
     * change is, and that it is not a guaranteed frame-rate win — is the same for every game, so a user who
     * has read it once for one game has read it for all of them.
     */
    val showResolutionOverrideNotice: Boolean = true,

    /**
     * Whether the §A2 one-time config-edit disclaimer is still armed.
     *
     * A preference, not a capability — it says nothing about whether the elevated shell can reach a game's
     * sandbox, only whether the config editor should explain what editing a game's own files means before
     * the first time. True on a fresh install; the editor flips it false the moment the user continues past
     * the notice, which is what makes it "one-time". Exposed in Settings so it is revocable: turning it back
     * on re-arms the notice, exactly like [showResolutionOverrideNotice] and the plain warnings the user owns.
     *
     * Global rather than per-game because the thing being explained — that editing a config file can corrupt
     * a save or make a game misbehave, and that GameCore secures one untouched original first and can restore
     * it — is the same for every game, so a user who has read it once has read it for all of them.
     */
    val showConfigEditNotice: Boolean = true,

    /**
     * Whether the §3.6 one-time Instant Replay disclaimer is still armed.
     *
     * A preference, not a capability — it says nothing about whether this device can hold a
     * `MediaProjection`, only whether the editor should explain what a rolling video buffer keeps before the
     * first time one is switched on. True on a fresh install; the editor flips it false the moment the user
     * continues past the disclaimer, which is what makes it "one-time". Exposed in Settings so it is
     * revocable: turning it back on re-arms the disclaimer, exactly like [showResolutionOverrideNotice] and
     * [showConfigEditNotice].
     *
     * Global rather than per-profile because the thing being explained — that a buffer is continuously
     * recording video to a private cache and what leaves the device when a clip is saved — is the same for
     * every game, so a user who has read it once for one game has read it for all of them.
     */
    val showInstantReplayNotice: Boolean = true,

    /** Record a session for every game launch that has a profile with tracking on. */
    val trackSessions: Boolean = true,

    /** How often the detection service checks which app is in front. */
    val detectionIntervalMillis: Long = DEFAULT_DETECTION_INTERVAL,

    /** Sampling interval for the monitoring pipeline while a session is being recorded. */
    val sampleIntervalMillis: Long = DEFAULT_SAMPLE_INTERVAL,

    /** Whether to probe network latency at all. It is the one metric that sends packets. */
    val measureLatency: Boolean = true,

    /** Host the latency prober pings. Configurable because the default may be blocked. */
    val latencyHost: String = DEFAULT_LATENCY_HOST,

    val keepScreenOnInGame: Boolean = false,
    val showThermalWarnings: Boolean = true,

    /**
     * Keep sampling while GameCore is closed and no overlay is on screen.
     *
     * Off by default, and the one setting in here that costs battery on its own: it holds a foreground
     * service open for the sole purpose of keeping the sample loop running, so it is the user's decision
     * rather than a default. With it off, sampling still happens for a session, an overlay or an open
     * screen — the loop is shared and lives as long as something reads it.
     */
    val backgroundMonitoring: Boolean = false,

    /** Ask before dropping a session shorter than the model's saveable floor. */
    val confirmBeforeDiscard: Boolean = true,

    val recordingQuality: RecordingQuality = RecordingQuality.BALANCED,

    /** Has the user been shown the one-time explanation of what this app can and cannot do? */
    val hasSeenIntroduction: Boolean = false,

    /**
     * The app version at which the §A setup wizard was last completed, or 0 if it never has been.
     *
     * A version and not a boolean, because a later release can add a feature the wizard should offer an
     * existing user — `decideEntry` compares this against the running version and can ask again for the
     * new part only. 0 rather than null so the value round-trips through `SharedPreferences.getInt`
     * without a separate "is set" key; it is mapped back to null at the
     * [com.gamecore.domain.setup.SetupSignals] boundary, where "never" is the meaningful state.
     */
    val setupCompletedVersion: Int = 0,

    /**
     * Whether the user dismissed the setup wizard and its Home card for good.
     *
     * Separate from [setupCompletedVersion] because skipping is not finishing: a user who dismisses has
     * told GameCore to stop asking, and that answer has to survive the version bump that would otherwise
     * bring the card back. Setup stays reachable from Settings either way — this silences the prompt, it
     * does not remove the feature.
     */
    val setupDismissed: Boolean = false,

    /**
     * Packages the launch-time memory reclaim must never close, whatever state they are in.
     *
     * The user's own list, on top of the protections
     * [com.gamecore.domain.memory.ReclaimFilter] applies without being asked. It exists because
     * GameCore cannot know that the app in the background is a heart-rate monitor, or a recorder
     * mid-take, or a download the user is waiting on — the filter can only see what Android says
     * the process is doing, and a cached process that matters is indistinguishable from one that
     * does not.
     *
     * Additive only. Nothing the user puts here makes the reclaim close something it otherwise
     * would not, so a malformed entry costs the feature nothing and is dropped on read.
     */
    val neverKillPackages: List<String> = emptyList(),

    /**
     * Packages whose §4 "suggested profile" card the user dismissed, so it never nags again.
     *
     * Held to the same package-name validation as [neverKillPackages] in [normalised], so a hand-edited
     * file cannot smuggle arbitrary text through it. Additive: an entry only ever silences a suggestion, so
     * a malformed one costs nothing and is dropped on read. A game is offered a suggestion again only while
     * it is absent from this set.
     */
    val suggestionDismissals: Set<String> = emptySet(),

    /**
     * The shortcut that opens GameCore's panel, and how it is fired.
     *
     * Off by default, and nested rather than flattened because the fields only make sense together:
     * a sensitivity belongs to a shake, a press window belongs to a key combination, and neither
     * means anything while [QuickTriggerSettings.enabled] is false.
     */
    val quickTrigger: QuickTriggerSettings = QuickTriggerSettings(),

    /**
     * Whether the Aim Lab feature is available.
     *
     * On by default. When off, Aim Lab is hidden from navigation and none of its components — sensors,
     * training loops, timers — are ever initialised: a genuine feature disable, not a hidden UI. The rest
     * of GameCore is unaffected either way.
     */
    val aimLabEnabled: Boolean = true,

    /**
     * The screen orientation Aim Lab training and HUD-editor screens request (§landscape).
     *
     * Applied via `requestedOrientation` only while such a screen is on top, and the previous orientation
     * is restored on exit — the rest of GameCore is never affected. Landscape is the default because the
     * 3D arena reads best wide. Stored as the [AimLabOrientation] name.
     */
    val aimLabOrientation: AimLabOrientation = AimLabOrientation.LANDSCAPE,

    /**
     * The horizontal field of view for the 3D training camera, in degrees (§camera).
     *
     * The vertical FOV is derived from the real aspect ratio at draw time, so aim feel matches in both
     * orientations. Clamped to [AIMLAB_FOV_MIN]..[AIMLAB_FOV_MAX] in [normalised].
     */
    val aimLabHorizontalFovDegrees: Int = AIMLAB_FOV_DEFAULT,

    /**
     * The Scout zoom factor (§Scout), in tenths, so a whole-number preference maps to a 0.1× step: 25 is
     * 2.5×, the loupe's own default. The zoom draws a centre crop into a corner pane, never touching the
     * game. Clamped to [SCOUT_ZOOM_MIN_TENTHS]..[SCOUT_ZOOM_MAX_TENTHS] in [normalised].
     */
    val scoutZoomTenths: Int = SCOUT_ZOOM_DEFAULT_TENTHS,

    /**
     * The Scout dark-scene brightness lift (§Scout), 0–100 percent, applied to the zoomed crop only via a
     * colour matrix — the magnifier has no such control. Zero is a faithful crop; higher values raise
     * shadow detail in a dim scene. Clamped to 0..[SCOUT_LIFT_MAX] in [normalised].
     */
    val scoutLiftPercent: Int = 0,

    /**
     * Whether the hunting filter (§Hunt) was left on. The persisted record of the overlay's on/off, the
     * same role [SecurePreferenceStore.showCrosshairOverlay] plays for the crosshair, read back by
     * [com.gamecore.domain.overlay.OverlayController.restoreManualState] — which only restores it when the
     * saved [huntFilter] needs no capture.
     */
    val huntEnabled: Boolean = false,

    /** Which grade the hunting filter draws (§Hunt). Stored by name; falls to [HuntFilter.DEFAULT] on read. */
    val huntFilter: HuntFilter = HuntFilter.DEFAULT,

    /**
     * Whether the high-sensitivity wheels feel-guide (§Wheels) was left on. The persisted on/off for the
     * ring overlay, restored plainly on the next launch because — unlike Scout and the capture grades — it
     * reads nothing and needs no projection.
     */
    val wheelGuideEnabled: Boolean = false,

    /**
     * The wheels guide ring's radius (§Wheels) as a percentage of the shorter screen edge, so it scales
     * across displays. Clamped to [WHEEL_RADIUS_MIN]..[WHEEL_RADIUS_MAX] in [normalised].
     */
    val wheelGuideRadiusPercent: Int = WHEEL_RADIUS_DEFAULT,

    /**
     * The legacy gain the Aim Lab wheel exercise applies inside GameCore's own surface (§Wheels), as a percentage
     * where 100 is neutral: a value above 100 makes a given stick displacement turn faster. It never
     * touches another app — the guide overlay is feel-only and the remap is confined to GameCore's training
     * surface. Clamped to [WHEEL_SENSITIVITY_MIN]..[WHEEL_SENSITIVITY_MAX] in [normalised].
     */
    val wheelSensitivityPercent: Int = WHEEL_SENSITIVITY_DEFAULT,

    /**
     * Whether the advanced HUD stats (GPU usage, §3) are on offer.
     *
     * On by default. When off, the advanced readouts are not offered in the HUD editor or the pill's stat
     * picker — a genuine feature disable rather than a greyed control. A boolean, so [normalised] leaves it
     * untouched.
     */
    val advancedHudEnabled: Boolean = true,

    /**
     * Whether the Network Stability feature is available.
     *
     * On by default. When off, Network Stability is hidden from navigation and its controller never composes
     * the readers behind it, so nothing is sampled for it — the rest of GameCore is unaffected either way,
     * exactly like [aimLabEnabled].
     */
    val networkStabilityEnabled: Boolean = true,

    /**
     * Whether the custom modules feature is available.
     *
     * On by default. When off, the custom modules are hidden and never initialised — a genuine feature
     * disable, not a hidden UI, in the same shape as [aimLabEnabled]. A boolean, so [normalised] leaves it
     * untouched.
     */
    val customModulesEnabled: Boolean = true,

    /**
     * Whether Screen Extraction is available (§3.7).
     *
     * On by default. When off, the feature is hidden from navigation and its ViewModel never asks for a
     * `MediaProjection`, so nothing is captured — a genuine feature disable, not a greyed control, in the
     * same shape as [aimLabEnabled]. A boolean, so [normalised] leaves it untouched. It is a preference,
     * not a capability: it says nothing about whether this device can hold a projection.
     */
    val screenExtractionEnabled: Boolean = true,

    /**
     * Whether the Touch Sampling Monitor is available (§3.7).
     *
     * On by default. When off, the monitor screen is hidden and its capture pad is never attached, so no
     * pointer stream is read. A preference, not a capability — it never claims the panel's true sampling
     * rate, only whether the feature is offered. A boolean, so [normalised] leaves it untouched.
     */
    val touchSamplingEnabled: Boolean = true,

    /**
     * The global master switch for the §3.7 Volume Button Point Trigger.
     *
     * On by default, but inert until a per-game [com.gamecore.core.model.VolumeTriggerConfig] is assigned
     * and both the accessibility service and Shizuku are available — this switch only says the feature is
     * offered, never that the device can inject a tap. When off, the volume keys are never intercepted on
     * the trigger path, so normal volume control is untouched. A boolean, so [normalised] leaves it alone.
     */
    val volumePointTriggerEnabled: Boolean = true,

    /**
     * Whether the §3.7.1 dock customisation screen is offered (feature 4).
     *
     * On by default. When off, the customisation screen is hidden from Settings and the dock draws its
     * shipped arrangement — the saved order and hidden set are *kept*, not cleared, so switching it back on
     * returns the user to the dock they built rather than to a default one. A preference, not a capability:
     * it says nothing about whether the device can draw an overlay. A boolean, so [normalised] leaves it
     * untouched, in the same shape as [aimLabEnabled].
     */
    val dockCustomizationEnabled: Boolean = true,

    /**
     * Whether the dock's quick actions are offered at all (feature 5).
     *
     * On by default. When off, the dock panel draws only its toggle grid and no action chips, and the
     * customisation screen says why rather than showing an inert action list — a genuine feature disable,
     * not a greyed control. Separate from [dockCustomizationEnabled] because they are different decisions:
     * a user can want a rearranged dock without one-tap commands on it, or the commands without the
     * rearranging. A boolean, so [normalised] leaves it untouched.
     */
    val quickActionsEnabled: Boolean = true,

    /**
     * The app [versionCode] whose What's New card the user has already seen, or 0 if none (§3.7 Updates).
     *
     * A version and not a boolean, for the same reason as [setupCompletedVersion]: the one-time startup
     * card must show exactly once per feature-bearing update, so the gate compares this against the running
     * [com.gamecore.BuildConfig.VERSION_CODE]. 0 rather than null so it round-trips through
     * `SharedPreferences.getInt` without a separate "is set" key; a genuine fresh install seeds it to the
     * current version so the card never appears retroactively on the very first launch.
     */
    val lastSeenWhatsNewVersionCode: Int = 0,

    /**
     * Mirror the on-screen controls horizontally for left-handed play.
     *
     * When true, the control layout used by the Aim Lab overlay and training surface is
     * flipped left-to-right at draw time. The stored layout is not modified — the mirror
     * is a pure view transform so the original coordinates are preserved and toggling back
     * is instant.
     */
    val leftHandedLayout: Boolean = false,

    /**
     * The target colour palette for colour-vision accessibility.
     *
     * Stored by enum name; falls to [TargetPalette.STANDARD] on read. The palette propagates
     * through the training renderer and the 2D training surface so every target draws in the
     * chosen palette without the game logic knowing about it.
     */
    val targetPalette: TargetPalette = TargetPalette.STANDARD,

    /**
     * Enlarge interactive targets (buttons, sliders, list rows) to a comfortable minimum.
     *
     * When true, the app enforces a 56.dp minimum touch target height on navigation rows,
     * settings toggles and the overlay panel chips — larger than the Material 48.dp baseline
     * but still within the layout's natural spacing. It does not change text size or spacing
     * otherwise, so the screen still fits the same amount of content.
     */
    val largerTouchTargets: Boolean = false,

    /**
     * How many days of session history to keep before auto-purge.
     *
     * Zero means keep forever. When positive, any session older than this many days is
     * deleted on app start and after a backup restore. The purge runs in the background and
     * never blocks the UI.
     */
    val retentionDays: Int = 0,

    /**
     * The priority Smart Intelligence uses when weighing measured trade-offs.
     *
     * A preference, not a device state: it changes which recommendation the engine prefers when two
     * are defensible, never what the device is allowed to do. Stored by name and read defensively,
     * so a goal written by a newer build falls back to [OptimizationGoal.MAXIMUM_PERFORMANCE] rather
     * than preventing the settings file from loading.
     */
    val optimizationGoal: OptimizationGoal = OptimizationGoal.MAXIMUM_PERFORMANCE,

    /**
     * Whether locally recorded outcomes may adjust recommendation confidence.
     *
     * On by default and entirely local: the records live in the app's encrypted database and are
     * never uploaded. Turning it off stops new confidence adjustments without deleting the history —
     * the reset action on the Intelligence screen is the separate, destructive choice.
     */
    val smartLearningEnabled: Boolean = true,

    /** How often a detected configured game may trigger a fresh local analysis. */
    val intelligenceAnalysisFrequency: IntelligenceAnalysisFrequency =
        IntelligenceAnalysisFrequency.MANUAL,

    /** Whether an automatic analysis may notify the user when it finds supported actions. */
    val intelligenceNotificationsEnabled: Boolean = false,

    /** Last completed automatic analysis, used only to enforce [intelligenceAnalysisFrequency]. */
    val lastIntelligenceAnalysisAtMillis: Long = 0L,

    /**
     * Packages explicitly excluded from game detection.
     *
     * A package in this set will never trigger a profile auto-apply, even if it matches an
     * enabled profile. Validated in [normalised] so a hand-edited entry that is not a package
     * name never survives the read. Additive: an entry only ever silences a detection.
     */
    val detectionExcludedPackages: Set<String> = emptySet(),

    /**
     * A manually pinned profile package that stays active even when the foreground app changes.
     *
     * When set and [autoApplyProfiles] is true, this package's profile is treated as the
     * active one regardless of what [GameDetector] reports. Null means no pin. Validated as a
     * package name in [normalised].
     */
    val pinnedPackage: String? = null,

    /**
     * Custom aspect ratios the user has added for the overlay's Aspect tile.
     *
     * Stored as "WxH" strings joined by [SEPARATOR]. Each is validated as a positive size on
     * read. They appear as extra chips in the aspect-ratio row of the panel and the profile
     * editor, alongside the built-in presets.
     */
    val customAspectRatios: List<String> = emptyList(),
) {
    /**
     * Clamps every numeric field into a range the rest of the app can rely on.
     *
     * Called on read as well as on write. A value read back from a file that was edited by hand,
     * or written by a version with different bounds, is not trusted just because it came out of
     * storage. [neverKillPackages] is held to the same rule: every entry is validated as a package
     * name here, so a hand-edited file cannot put arbitrary text in front of the user or into an
     * argument list, and duplicates collapse.
     */
    fun normalised(): AppSettings = copy(
        uiScalePercent = uiScalePercent.coerceIn(MIN_UI_SCALE, MAX_UI_SCALE),
        // A tag, not a sentence: trim it and keep it short, but do not validate it against today's
        // catalogue. A tag this build has never heard of belongs to a newer build or a backup from one,
        // and the resolver already knows how to fall back to English without throwing the choice away.
        languageTag = languageTag.trim().take(MAX_LANGUAGE_TAG_LENGTH),
        pluginSectionFontScalePercent = pluginSectionFontScalePercent.coerceIn(
            MIN_PLUGIN_SECTION_FONT_SCALE,
            MAX_PLUGIN_SECTION_FONT_SCALE,
        ),
        detectionIntervalMillis = detectionIntervalMillis
            .coerceIn(MIN_DETECTION_INTERVAL, MAX_DETECTION_INTERVAL),
        sampleIntervalMillis = sampleIntervalMillis
            .coerceIn(MIN_SAMPLE_INTERVAL, MAX_SAMPLE_INTERVAL),
        latencyHost = latencyHost.trim().ifBlank { DEFAULT_LATENCY_HOST },
        neverKillPackages = neverKillPackages
            .mapNotNull { TextSanitizer.validatePackageName(it) }
            .distinct()
            .take(MAX_NEVER_KILL_ENTRIES),
        suggestionDismissals = suggestionDismissals
            .mapNotNull { TextSanitizer.validatePackageName(it) }
            .toSet(),
        quickTrigger = quickTrigger.normalised(),
        aimLabHorizontalFovDegrees = aimLabHorizontalFovDegrees.coerceIn(AIMLAB_FOV_MIN, AIMLAB_FOV_MAX),
        scoutZoomTenths = scoutZoomTenths.coerceIn(SCOUT_ZOOM_MIN_TENTHS, SCOUT_ZOOM_MAX_TENTHS),
        scoutLiftPercent = scoutLiftPercent.coerceIn(0, SCOUT_LIFT_MAX),
        wheelGuideRadiusPercent = wheelGuideRadiusPercent.coerceIn(WHEEL_RADIUS_MIN, WHEEL_RADIUS_MAX),
        wheelSensitivityPercent = wheelSensitivityPercent
            .coerceIn(WHEEL_SENSITIVITY_MIN, WHEEL_SENSITIVITY_MAX),
        // Force the custom accent opaque. A pick that arrived with a transparent (or partly transparent)
        // alpha byte — from a hand-edited file, or a picker that let alpha through — would make text drawn
        // on the accent unreadable; the accent is always a solid fill, so the alpha is not the user's to set.
        customAccentArgb = customAccentArgb?.let { it or ALPHA_OPAQUE },
        // A blank path is not a path. Collapsing it to null here is what stops a half-set state — the
        // flag on, the file gone, an empty string left behind — from reaching the renderer as something
        // it would try to decode.
        wallpaperPath = wallpaperPath?.trim()?.ifBlank { null },
        // Clamped rather than refused: a scrim out of range arrived from a restored backup or a
        // hand-edited preference file, and the right answer there is a legible app, not no app.
        wallpaperScrimPercent = wallpaperScrimPercent
            .coerceIn(MIN_WALLPAPER_SCRIM, MAX_WALLPAPER_SCRIM),
        lastIntelligenceAnalysisAtMillis = lastIntelligenceAnalysisAtMillis.coerceAtLeast(0L),
        // Validate the pinned package name if set.
        pinnedPackage = pinnedPackage?.takeIf { TextSanitizer.validatePackageName(it) != null },
        // Validate custom aspect ratios: parse "WxH", keep only positive sizes, dedupe.
        customAspectRatios = customAspectRatios
            .mapNotNull { DisplaySize.parse(it)?.let { it.argument } }
            .distinct()
            .take(MAX_CUSTOM_ASPECT_RATIOS),
    )

    companion object {
        const val MIN_UI_SCALE = 85
        const val MAX_UI_SCALE = 130

        /** Long enough for any real BCP-47 tag, short enough that a hand-edited file cannot bloat the store. */
        const val MAX_LANGUAGE_TAG_LENGTH = 32

        /**
         * The plugin section's own type-scale bounds.
         *
         * Narrower than the global scale at the top and with the same floor at the bottom: this is
         * a readability aid on top of a theme, not a second whole-interface scale. At 140% a long
         * plugin description still wraps in the card it was measured for, and at 85% the section
         * does not become smaller than the user has already proved they can read.
         */
        const val MIN_PLUGIN_SECTION_FONT_SCALE = 85
        const val MAX_PLUGIN_SECTION_FONT_SCALE = 140

        /**
         * The wallpaper scrim's bounds, as a percentage of the scheme background laid over the image.
         *
         * The floor is the legibility guarantee made real: below roughly a quarter, a bright photograph
         * takes `onSurfaceVariant` body text under the contrast the rest of the app is held to, and the
         * result reads as a broken app rather than a customised one. The ceiling stops short of 100 so
         * the setting always shows *something* of the image — at 100 the wallpaper is invisible and the
         * control looks like it does nothing.
         */
        const val MIN_WALLPAPER_SCRIM = 25
        const val MAX_WALLPAPER_SCRIM = 90
        const val DEFAULT_WALLPAPER_SCRIM = 60

        /**
         * Two seconds between foreground checks.
         *
         * `UsageStatsManager` queries are not free — each one asks system_server to scan an event
         * window — and a game launch being noticed two seconds late costs nothing, because the
         * game is still loading. Below a second the polling itself would show up in the very CPU
         * figures this app reports.
         */
        const val DEFAULT_DETECTION_INTERVAL = 2_000L
        const val MIN_DETECTION_INTERVAL = 1_000L
        const val MAX_DETECTION_INTERVAL = 15_000L

        const val DEFAULT_SAMPLE_INTERVAL = 2_000L
        const val MIN_SAMPLE_INTERVAL = 1_000L
        const val MAX_SAMPLE_INTERVAL = 30_000L

        /**
         * The default latency target.
         *
         * A DNS resolver rather than a game server: GameCore has no idea which server the game in
         * front is talking to, and pretending a figure measured against one host is "your ping in
         * this match" would be inventing a number. The HUD labels this as network latency to a
         * reference host, which is what it is.
         */
        const val DEFAULT_LATENCY_HOST = "1.1.1.1"

        /**
         * A ceiling on the never-close list, so that a corrupted file cannot turn one preference
         * into a set the filter walks for every candidate. Far above any plausible real list.
         */
        const val MAX_NEVER_KILL_ENTRIES = 200

        /** Aim Lab 3D camera horizontal FOV bounds and default (§camera). */
        const val AIMLAB_FOV_MIN = 60
        const val AIMLAB_FOV_MAX = 120
        const val AIMLAB_FOV_DEFAULT = 90

        /** Scout zoom bounds and default, in tenths of a factor (§Scout): 2.0×–8.0×, default 2.5×. */
        const val SCOUT_ZOOM_MIN_TENTHS = 20
        const val SCOUT_ZOOM_MAX_TENTHS = 80
        const val SCOUT_ZOOM_DEFAULT_TENTHS = 25

        /** Ceiling on the Scout dark-scene lift, in percent (§Scout). Floor is a plain 0. */
        const val SCOUT_LIFT_MAX = 100

        /** Wheels guide ring radius bounds and default, as a percent of the shorter screen edge (§Wheels). */
        const val WHEEL_RADIUS_MIN = 8
        const val WHEEL_RADIUS_MAX = 40
        const val WHEEL_RADIUS_DEFAULT = 22

        /** Wheels remap gain bounds and default, in percent where 100 is neutral (§Wheels). */
        const val WHEEL_SENSITIVITY_MIN = 50
        const val WHEEL_SENSITIVITY_MAX = 300
        const val WHEEL_SENSITIVITY_DEFAULT = 150

        /** OR-mask that forces an ARGB int fully opaque, used to keep the custom accent readable. */
        const val ALPHA_OPAQUE = 0xFF000000.toInt()

        /** Ceiling on custom aspect ratios, so a corrupted file cannot grow the chip row unbounded. */
        const val MAX_CUSTOM_ASPECT_RATIOS = 8
    }
}

/**
 * Whether GameCore animates, and how it treats the system's animator duration scale (§2 motion).
 *
 * Stored by name so a build that never heard of a value falls back to [SYSTEM] on read. The name is the
 * stable key; the [label] is display text only.
 */
enum class AnimationsMode(val label: String) {
    /**
     * Multiply our 150–250 ms tokens by the device's `ANIMATOR_DURATION_SCALE`. The default: a user who has
     * dialled motion down (accessibility, Developer options) gets less of ours too, down to none at 0×.
     */
    SYSTEM("Follow system"),

    /** Always animate at 1×, even if the system scale is 0. For motion GameCore-side without a global change. */
    ON("On"),

    /** Never animate. Forces scale 0 regardless of the system setting. */
    OFF("Off"),
    ;

    companion object {
        fun fromName(name: String?): AnimationsMode = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

/**
 * The composition the full-screen startup mask uses while the app settles.
 *
 * All three animated choices share the same brand mark and progress line; they differ only in what
 * moves around the mark, so switching between them is a change of mood rather than of layout. The
 * global [AnimationsMode] and the platform animator scale turn the motion off without removing the
 * mask, because the mask's job — keeping the first Home frame from being a partially-configured one —
 * is not a motion feature.
 */
enum class StartupAnimationStyle(val label: String) {
    /** Two counter-rotating arcs with a travelling highlight: the default house mark. */
    ORBIT("Orbit"),

    /** Concentric ripples expanding from the mark, for a calmer, more centred startup. */
    PULSE("Pulse"),

    /** A still mark and a single sweeping progress line. The quietest animated choice. */
    MINIMAL("Minimal"),

    /** No mask at all. The app is visible from its first frame, including whatever is still loading. */
    OFF("Off"),
    ;

    companion object {
        fun fromName(name: String?): StartupAnimationStyle =
            entries.firstOrNull { it.name == name } ?: ORBIT
    }
}

/**
 * The orientation an Aim Lab training or HUD-editor screen requests (§landscape).
 *
 * Applied only while such a screen is on top, via `requestedOrientation`, and undone on exit — the rest
 * of GameCore keeps whatever orientation it had. Landscape is sensor-based so both landscape directions
 * work; the others lock. Name is the stable stored key.
 */
enum class AimLabOrientation(val label: String) {
    LANDSCAPE("Landscape"),
    REVERSE_LANDSCAPE("Reverse landscape"),
    PORTRAIT("Portrait"),
    AUTO("Auto-rotate"),
    ;

    companion object {
        fun fromName(name: String?): AimLabOrientation = entries.firstOrNull { it.name == name } ?: LANDSCAPE
    }
}

/**
 * Dark-first, as §27 asks, but the user's system setting wins by default.
 *
 * [AMOLED] is a true-black variant of dark (§3): a pure `#000000` background so an OLED panel switches
 * those pixels off entirely, with near-black surfaces separated by outlines rather than by a lighter
 * fill. Stored by name; an older build that never heard of it falls back to the default on read.
 */
enum class ThemeChoice(val label: String) {
    SYSTEM("Follow system"),
    DARK("Dark"),
    LIGHT("Light"),
    AMOLED("AMOLED black"),
}

/**
 * The named looks the quick theme switch cycles through.
 *
 * A preset is not a second theme engine: it is a curated pair of the two settings that already exist —
 * [ThemeChoice] and [AccentChoice] — plus the shape personality [com.gamecore.ui.theme.GameCoreTheme]
 * derives from the same pair. That keeps one source of truth: the Settings screen still edits the mode
 * and the accent individually, and picking a preset simply writes both. A custom accent or wallpaper
 * colours deliberately match no preset, so the switch reports "Custom" instead of pretending the user
 * is on Graphite.
 *
 * Stored nowhere. [matching] recomputes the active preset from settings on every read, so an older
 * build's settings file, a hand-edited accent and a preset applied by a newer build all resolve the
 * same way without a migration.
 */
enum class ThemePreset(
    val label: String,
    val theme: ThemeChoice,
    val accent: AccentChoice,
    val description: String,
) {
    GRAPHITE("Graphite", ThemeChoice.DARK, AccentChoice.CYAN, "Cool graphite and cyan"),
    NEON("Neon", ThemeChoice.DARK, AccentChoice.GREEN, "Electric lime on black"),
    CYBER("Cyber", ThemeChoice.DARK, AccentChoice.TEAL, "Deep teal command centre"),
    VIOLET("Violet", ThemeChoice.DARK, AccentChoice.VIOLET, "Violet over graphite"),
    EMBER("Ember", ThemeChoice.DARK, AccentChoice.ORANGE, "Warm ember highlights"),
    DAYLIGHT("Daylight", ThemeChoice.LIGHT, AccentChoice.BLUE, "Bright cool daylight"),
    AMOLED("AMOLED", ThemeChoice.AMOLED, AccentChoice.GREEN, "True black, lime edge"),
    ;

    /** Writes this preset's mode and accent, and drops the overrides that would outrank them. */
    fun applyTo(settings: AppSettings): AppSettings = settings.copy(
        theme = theme,
        accent = accent,
        useCustomAccent = false,
        useDynamicColour = false,
        // Redline paints its own scheme ahead of the house palettes, so leaving it on would make a pack
        // tap change two fields the user cannot see. [matching] already refuses to name a pack under it;
        // choosing one has to be the way out, or the rail is a control that does nothing.
        redlineSkin = false,
    )

    companion object {
        /**
         * The preset the current settings describe, or null when the user has stepped outside the set.
         *
         * Wallpaper colours and a custom accent both outrank the palette in [GameCoreTheme], so reporting
         * a preset while either is on would name a look the screen is not wearing. Redline is a skin with
         * its own identity and likewise matches nothing.
         */
        fun matching(settings: AppSettings): ThemePreset? {
            if (settings.useCustomAccent || settings.useDynamicColour || settings.redlineSkin) return null
            return entries.firstOrNull { it.theme == settings.theme && it.accent == settings.accent }
        }

        /** The preset a tap on the quick switch moves to, wrapping at the end. */
        fun next(settings: AppSettings): ThemePreset {
            val current = matching(settings)
            val index = if (current == null) -1 else entries.indexOf(current)
            return entries[(index + 1) % entries.size]
        }
    }
}

/**
 * The typeface choices offered by the plugin section's appearance card.
 *
 * [THEME] is not a family of its own: it is the instruction to keep the current theme's typography,
 * including a plugin theme's face. The rest are explicit overrides, and [MINECRAFT] is the bundled
 * pixel face rather than a request to load a font from a plugin package. Stored by enum name in
 * settings; an unknown name reads back as [THEME].
 */
enum class PluginSectionFont(val label: String) {
    THEME("Theme"),
    SYSTEM("System"),
    ROUNDED("Rounded"),
    MONO("Mono"),
    SERIF("Serif"),
    CURSIVE("Cursive"),
    MINECRAFT("Minecraft"),
}

/**
 * Accent colours as ARGB literals rather than resource ids.
 *
 * The theme is built in Compose from these values, so an accent is a value the settings store can
 * round-trip by name and the theme layer can read without a `Context`.
 */
enum class AccentChoice(val label: String, val argb: Int) {
    CYAN("Cyan", 0xFF00E5FF.toInt()),
    GREEN("Green", 0xFF4CE07A.toInt()),
    AMBER("Amber", 0xFFFFB300.toInt()),
    VIOLET("Violet", 0xFF9C6BFF.toInt()),
    ROSE("Rose", 0xFFFF5A87.toInt()),
    BLUE("Blue", 0xFF4C8DFF.toInt()),
    TEAL("Teal", 0xFF2BD4C0.toInt()),
    ORANGE("Orange", 0xFFFF8A4C.toInt()),
    ;

    companion object {
        /**
         * The fixed palette the swatch row offers (§3: "a fixed palette of 8"). Exactly the eight entries
         * above; the custom colour is not one of these — it lives in [AppSettings.customAccentArgb] and is
         * chosen with [useCustomAccent], so the palette stays a stable, ordered eight.
         */
        val PALETTE: List<AccentChoice> = entries
    }
}
