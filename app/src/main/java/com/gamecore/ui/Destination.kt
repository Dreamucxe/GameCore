package com.gamecore.ui

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.ui.graphics.vector.ImageVector
import com.gamecore.aimlab.ui.home.AimLabRoutes

/**
 * Every place the app can be, as a sealed set of routes.
 *
 * Routes are declared here rather than as string literals at the call sites so that a destination and
 * the navigation to it cannot disagree about spelling — the compiler resolves `Destination.Sessions.route`
 * and there is no such thing as a typo that only shows up as a silent no-op tap on a user's device.
 *
 * Arguments are built by [route] functions that take the value, so the encoding of an id into a path is
 * also in one place. [GameCoreNav] parses them back out.
 */
sealed interface Destination {

    val route: String

    /**
     * The five that live on the bottom bar: Home, Games, Aim Lab, Sessions, Settings, in that order (§9).
     *
     * Being a [Top] is also how [GameCoreNav] decides *how* to navigate — tabs replace each other and keep
     * their scroll position, everything else is pushed onto a back stack — so this is a statement about
     * behaviour, not only about where an icon is drawn.
     */
    sealed interface Top : Destination {
        val label: String
        val icon: ImageVector
    }

    data object Home : Top {
        override val route = "home"
        override val label = "Home"
        override val icon = Icons.Filled.Home
    }

    data object Games : Top {
        override val route = "games"
        override val label = "Games"
        override val icon = Icons.Filled.SportsEsports
    }

    /**
     * The experimental emulator frontend: installed-emulator detection and the ROM hand-off library.
     *
     * Pushed from Games rather than given a bottom-bar slot. It is a launcher for applications the user
     * installed themselves, not a sixth section of GameCore, and marking it experimental in the route's
     * own screen keeps the distinction visible instead of implying GameCore ships an emulator.
     */
    data object Emulators : Destination {
        override val route = "emulators"
    }

    data object Sessions : Top {
        override val route = "sessions"
        override val label = "Sessions"
        override val icon = Icons.Filled.History
    }

    data object Settings : Top {
        override val route = "settings"
        override val label = "Settings"
        override val icon = Icons.Filled.Settings
    }

    /** The rest, reached from the five above. */

    /*
     * The HUD builder used to hold the third tab. §9 gives that slot to Aim Lab, which is a whole section
     * a user returns to, where the HUD list is somewhere you go once to build a layout and then leave. The
     * route string is untouched, so nothing that names it breaks; what changes is that it is now pushed
     * rather than swapped in, which is why [com.gamecore.ui.hud.HudScreen] grew a back arrow. It keeps all
     * three of its entry points: Home's "Everything else" card, the profile editor's empty state and the
     * Overlays card in Settings.
     */
    data object Hud : Destination {
        override val route = "hud"
    }

    /**
     * The performance screen: governor, CPU/GPU tuning and the thermal readout.
     *
     * Reachable from outside the app since §3.7.1, because the dock can carry a "System stats" control and
     * the whole point of the dock is that it works without entering the app first — so the chip has to be
     * able to open the one screen that *is* the full reading. The dock draws it as a one-shot rather than a
     * toggle for exactly the reason a screen is not a state: see `DockActionId.opensAppScreen`.
     */
    data object Performance : Destination {
        override val route = "performance"

        const val EXTERNAL = "performance"
    }

    /**
     * The full-screen 3D Stats layout: CPU, RAM, battery, thermal and refresh rate drawn as hardware
     * whose shape carries the reading. Home embeds the same module grid directly and reaches this
     * layout through the expand control in its Live performance header, so the route stays out of the
     * bottom bar while remaining a real, searchable destination.
     */
    data object ThreeDStats : Destination {
        override val route = "three_d_stats"
    }

    /**
     * Offline device analysis, evidence-backed recommendations, real capture benchmarks and the
     * local outcome history. It is deliberately internal: a benchmark needs an explicit target and
     * informed start action, so an outside intent cannot silently begin one.
     */
    data object Intelligence : Destination {
        override val route = "intelligence"

        const val EXTERNAL = "intelligence"
    }

    data object Crosshair : Destination {
        override val route = "crosshair"
    }

    /**
     * The Scout magnifier's own settings: the centre pixel-zoom pane's zoom factor and screen-lift.
     *
     * A sibling of [Crosshair] — an overlay feature with a small settings screen of its own, reached from
     * the Overlays card. It draws the shared MediaProjection frame feed; nothing about it reads another
     * player's state. Not in [external]: nothing outside the app has a reason to open it.
     */
    data object Scout : Destination {
        override val route = "scout"
    }

    /**
     * The Hunt colour-grade picker: choose a [com.gamecore.core.model.HuntFilter] preset and turn the
     * full-screen grade on or off. A sibling of [Crosshair]/[Scout], reached from the Overlays card.
     */
    data object Hunt : Destination {
        override val route = "hunt"
    }

    /**
     * High-sensitivity Wheels: the real injected joystick, its profiles and diagnostics, beside the older
     * feel-only guide-ring overlay and the sensitivity value the Aim Lab training surface remaps against.
     * Reached from the Overlays card, and from outside the app by the wheel's own quick panel — the
     * emergency handle is over a running game and its "full settings" action has nowhere else to go.
     */
    data object Wheels : Destination {
        override val route = "wheels"

        const val EXTERNAL = "wheels"
    }

    /**
     * Charge bypass: the standalone control for the kernel charge-control node (§3.5 power).
     *
     * Reached from Settings, not from a game's profile — the per-game switch lives in the profile editor,
     * while this screen is the one place to probe support and toggle it by hand. It reaches the node
     * through the elevated shell; see [com.gamecore.domain.charge.ChargeBypassController].
     */
    data object Charge : Destination {
        override val route = "charge"
    }

    /**
     * Network stability: the live connection GameCore can actually read — the transport in use, the
     * Wi-Fi band and signal, the link speed Android estimates — beside the latency and jitter it already
     * measures, and an honest list of the things it cannot do.
     *
     * A sibling of [Charge] in that it is a screen you go to rather than a control: it composes the network
     * readers the app already has and opens no socket or connection of its own. The capabilities it cannot
     * offer — pinning a route, locking Wi-Fi against mobile, throttling other apps, per-packet loss — say so
     * on the screen rather than being left to look unfinished; jitter and the failed-probe count stand in
     * for loss. Reached from Settings. Not in [external]: nothing outside the app has a reason to open it.
     */
    data object NetworkStability : Destination {
        override val route = "network_stability"
    }

    /**
     * The Graphics screen: render resolution and the frame-rate cap, the two device levers that lighten
     * what the system draws without reaching into a game's own renderer. Reached from Settings, a leaf
     * that takes only a way back. Not in [external] — nothing outside the app opens a standing setting.
     */
    data object Graphics : Destination {
        override val route = "graphics"
    }

    /**
     * The Theme Engine's calibration dashboard: a live backdrop driven by the device's own CPU, memory
     * and thermal readings, with manual overrides, adjustable trigger thresholds and save points.
     *
     * Reached from Settings and a leaf — it needs only a way back. Not in [external]: nothing outside the
     * app has a reason to open a calibration screen, and the engine keeps running regardless of whether
     * this screen is in front.
     */
    data object ThemeEngine : Destination {
        override val route = "theme-engine"
    }

    data object Shizuku : Destination {
        override val route = "shizuku"
    }

    data object Permissions : Destination {
        override val route = "permissions"
    }

    /**
     * The display-override recovery console.
     *
     * Pushed from Settings, and reachable from the launch notification when a display override was
     * applied and never confirmed. A plain leaf — no arguments, because the screen reads its one
     * piece of state (the pending override) from the store rather than trusting the route, and a
     * stale argument could resurrect a confirmation that was already answered.
     *
     * In [external] for one reason, and it is the reason this screen exists: the user who most needs
     * it is the one whose display is stretched and who cannot read the app to swipe to it. The
     * notification's content tap is the only way in that does not already depend on being able to
     * see the app.
     */
    data object Recovery : Destination {
        override val route = "recovery"

        const val EXTERNAL = "recovery"
    }

    /**
     * The first-run setup wizard (spec §A2).
     *
     * Pushed like any other screen rather than given its own navigation graph or a pre-Activity: it is
     * reachable from three places — a fresh install, the Home card, and Settings — and a user who reaches
     * it the third way is in the middle of a session they should be able to back out of. Making it a
     * destination is what keeps the back stack honest about that.
     */
    data object SetupWizard : Destination {
        override val route = "setup-wizard"
    }

    /**
     * The setup health screen (spec §A3): what is set up, what is not, and what each gap costs.
     *
     * Separate from the wizard because it answers a different question. The wizard walks a user through
     * choices once; this says where things stand now, and stays useful long after setup is finished —
     * which is why it lives in Settings and not behind the first-run flag.
     */
    data object SetupHealth : Destination {
        override val route = "setup-health"
    }

    data object Tools : Destination {
        override val route = "tools"
    }

    /**
     * Global search over the app's screens, settings and features.
     *
     * A leaf reached from the search row at the top of Home. It resolves a result to an existing route
     * rather than owning any screen of its own, so it is deliberately not in [external] — nothing outside
     * the app has a reason to open a search field.
     */
    data object Search : Destination {
        override val route = "search"
    }

    /**
     * The device fitness check: what this device needs for GameCore's features, and what each gap costs.
     *
     * A sibling of [SetupHealth] in that it reports rather than changes — every row that can be fixed opens
     * the Android settings page for it — and reached from Home's Device card. Not in [external].
     */
    data object Fitness : Destination {
        override val route = "fitness"
    }

    /**
     * Sensor calibration: a still capture of the gyroscope and accelerometer, then the bias, noise and
     * drift those readings actually show.
     *
     * Reached from Home's Device card and a leaf that only needs a way back. It reads the device's own
     * sensors through the same sampler the rest of the app uses; nothing here is in [external].
     */
    data object SensorCalibration : Destination {
        override val route = "sensor_calibration"
    }

    data object Overlay : Destination {
        override val route = "overlay"
    }

    /** Live gyroscope / accelerometer readings and the optional aim-motion summary. Category: INPUT. */
    data object Motion : Destination {
        override val route = "motion"
    }

    /** The touch heatmap: only the touches this app can legitimately observe. Category: INPUT. */
    data object Touch : Destination {
        override val route = "touch"
    }

    /** Attached controllers, their axes, and the input they are sending. Category: INPUT. */
    data object Controller : Destination {
        override val route = "controller"
    }

    /** GPU and video-codec capabilities as Android actually exposes them. Category: HARDWARE. */
    data object Capability : Destination {
        override val route = "capability"
    }

    /** The shortcut that opens GameCore, and what each way of firing it costs. Category: GAMECORE. */
    data object QuickTrigger : Destination {
        override val route = "quick-trigger"
    }

    /**
     * The apps a profile's "free RAM on launch" pass will never close.
     *
     * Reached from Settings and not from the profile editor, even though the switch that gives it a
     * purpose is per-game: the list itself is one list for the whole device, and a per-game screen that
     * edited a global setting would read as a per-game one.
     */
    data object NeverClose : Destination {
        override val route = "never-close"
    }

    /**
     * What each game is holding in cache, and the one part of it GameCore can delete.
     *
     * Reached from Settings rather than from a game's profile, for the same reason [NeverClose] is: the
     * screen measures every game on the device at once, and the delete it offers is not a setting that
     * gets applied when a game launches. Nothing about it belongs to one profile.
     */
    data object GameStorage : Destination {
        override val route = "game-storage"
    }


    /**
     * The apps the control panel's quick-launch row offers, and the order they sit in.
     *
     * Reached from the Overlay screen's control-panel card and from nowhere else — it configures one part
     * of one window, unlike [NeverClose] and [GameStorage], which are device-wide lists that happen to be
     * reached from Settings. Not in [external] either: nothing outside the app has a reason to ask for a
     * screen that only edits a row of icons.
     */
    data object QuickApps : Destination {
        override val route = "quick-apps"
    }

    /**
     * The §14 macro editor: name, order and delete the one-tap macros that appear as a row on the quick
     * sheet, and choose which panel actions each one replays.
     *
     * A sibling of [QuickApps] in every way that matters here — it configures one row of one surface (the
     * quick sheet), is reached only from that surface's card on the Overlay screen, and is deliberately not
     * in [external]: a macro is a free-text composition of controls the user built, never a stable audited
     * capability something outside the app could name and ask for. That same reasoning is why a macro is
     * not a [PanelReachability] control; see the note in `PanelTabs.kt`.
     */
    data object MacroEditor : Destination {
        override val route = "macro-editor"
    }

    /**
     * Which controls the floating dock offers, in what order, and the two resets that put it back (§3.7.1,
     * features 4–6).
     *
     * A sibling of [QuickApps] and [MacroEditor]: a screen that arranges one surface — here the dock's two
     * grids — reached from the Overlays card in Settings and from nowhere else. It is a screen rather than a
     * card on that list for the reason [com.gamecore.ui.dock.DockCustomizationScreen] gives in full: a
     * fourteen-row arrangement folded between two sliders is a list nobody scrolls to the bottom of.
     *
     * Not in [external]. The dock itself is reachable without entering the app — that is the whole point of
     * it — but *arranging* it is a deliberate sit-down task, and nothing outside the app has a reason to ask
     * for the editor. The dock's quick actions that open a screen (feature 5) are what joined [external] in
     * §3.7.1; the screen that configures them is not one of them.
     */
    data object DockCustomization : Destination {
        override val route = "dock-customization"
    }

    /**
     * Who wrote this and where to find them. The last row of Settings.
     *
     * Not in [external], and it would be harmless there — the screen holds three of its own addresses and
     * reads nothing from an intent. It stays out because nothing outside the app has a reason to ask for it.
     */
    data object Developer : Destination {
        override val route = "developer"
    }

    /**
     * The durable crash and session history: GameCore's own crashes, the games it watched, and the
     * boundaries between their sessions.
     *
     * A leaf reached from Settings. It is not in [external] — a crash log can name installed packages
     * and window titles, and an intent from another app has no reason to open a screen that lists
     * them. The record switch lives on the screen itself rather than in Settings because the history
     * is what gives the switch its meaning; a toggle on a settings list would be a promise with no
     * visible consequence.
     */
    data object Logs : Destination {
        override val route = "logs"
    }

    /**
     * The plugin manager: installed plugins, enable/disable, the always-reachable "Reset to
     * default", and the way in to the in-app marketplace. Reached from Settings. Not in
     * [external] — a plugin is installed and managed deliberately from inside the app, and the
     * manager is one of the safety screens a plugin can never theme, so nothing outside the app
     * opens it.
     */
    data object Plugins : Destination {
        override val route = "plugins"
    }

    /**
     * Every theme bundled with GameCore, previewed and applied from one grid.
     *
     * A sibling of [Plugins] rather than a tab inside it: the manager answers "what is installed and
     * what may it do", and this answers "what could the app look like". Both write through the same
     * registry theme selection, so this is a lens over the plugin system, not a second appearance
     * store. Reached from Settings' Appearance card and from Search; not in [external], for the same
     * reason [Plugins] is not — applying a theme is a deliberate choice made inside the app.
     */
    data object ThemeLibrary : Destination {
        override val route = "theme-library"
    }

    /**
     * Discover: the curated plugin index, with update detection against what is installed.
     *
     * Reached from Settings and from the manager's Get plugins card. The screen never installs from
     * the index directly — a tap downloads, the hash is checked, and the same package loader and
     * consent screen a sideloaded file uses remain in the path. Not in [external]: discovery is a
     * deliberate action inside the app, and an untrusted intent should not be able to open a screen
     * whose buttons fetch and install software.
     */
    data object Market : Destination {
        override val route = "discover"
    }

    /**
     * The Glass Control Center: the material a schema-4 theme asked for, and the one slider that
     * decides how much of it the app wears.
     *
     * Reached from Settings, and it is a leaf — it takes a way back and nothing else. It is the only
     * screen that *drives* the appearance rather than reporting it, which is why it is a destination
     * rather than a control inside the Settings list: the preview it draws is a real panel through the
     * app's own renderer, and that needs a screen's worth of room.
     *
     * Not in [external] — nothing outside the app has a reason to move a theme's material.
     */
    data object GlassCentre : Destination {
        override val route = "glass-centre"
    }

    /**
     * One plugin's preview/install screen, reached from the manager or the marketplace with the
     * plugin's id. Shows the permissions by risk tier, the compatibility verdict (and blocks
     * install when unsupported), developer, version, changelog and hash before the user trusts
     * it. A core safety screen: never themeable.
     */
    data object PluginDetail : Destination {
        override val route = "plugin/{$ARG_PLUGIN_ID}"
        fun routeFor(pluginId: String): String = "plugin/$pluginId"
    }

    /**
     * One declarative screen a plugin declares, reached from that plugin's detail screen with the
     * plugin id and the screen id. Drawn by the host under the GLOBAL theme (never the plugin's
     * houseTheme) and resolved live from the registry every frame, so a revoked grant or the kill
     * switch replaces it with an honest unavailable panel. Deliberately NOT in [external]: a plugin
     * screen is reached from inside the app, after the user opened the plugin that owns it.
     */
    data object PluginScreen : Destination {
        override val route = "plugin/{$ARG_PLUGIN_ID}/screen/{$ARG_SCREEN_ID}"
        fun routeFor(pluginId: String, screenId: String): String =
            "plugin/$pluginId/screen/$screenId"
    }

    /**
     * The user's automation history, shown to a plugin that holds the `automation_history` read scope.
     * Reached from that plugin's detail screen. Unlike [PluginScreen] this is a *host* screen drawn under
     * houseTheme — it is GameCore rendering GameCore's own automation trail, not plugin content; the
     * plugin only requested that the host show it, and never receives a line. The screen resolves the
     * trail live through the registry's scope gate, so a revoked grant or the kill switch leaves an
     * honest unavailable panel. Not in [external]: it is reached from inside, after the user opened the
     * plugin that holds the scope.
     */
    data object PluginAutomationHistory : Destination {
        override val route = "plugin/{$ARG_PLUGIN_ID}/automation-history"
        fun routeFor(pluginId: String): String = "plugin/$pluginId/automation-history"
    }

    /**
     * Back up all configuration to one file and restore it (§20). Reached from Settings' Data card.
     *
     * Config only — appearance, settings, profiles, presets, HUD layouts and macros — never session
     * history. Not in [external]: nothing outside the app has a reason to open the backup screen, and a
     * restore is a deliberate, destructive-capable action a user starts from inside Settings.
     */
    data object BackupRestore : Destination {
        override val route = "backup-restore"
    }

    /**
     * The Dashboard Composer: arrange built-in panels and plugin dashboard widgets into one saved layout
     * (Personal OS §5 / Dashboard Composer plugin). Reached from Settings' Access and tools card. Not in
     * [external]: a dashboard is composed deliberately from inside the app, and nothing outside it has a
     * reason to open the editor.
     */
    data object DashboardComposer : Destination {
        override val route = "dashboard-composer"
    }

    /**
     * The theme/dashboard scheduler: daily time windows and per-game overrides, layered above the
     * user's manual theme and Home-stats choice. Reached from Settings' Appearance card. Not in
     * [external]: scheduling is a deliberate configuration action, not a surface another app opens.
     */
    data object AppearanceSchedule : Destination {
        override val route = "appearance-schedule"
    }

    /**
     * Screen extraction's own screen. In [external] since §3.7.1 for the dock's sake — see [Performance].
     */
    data object ScreenExtraction : Destination {
        override val route = "screen-extraction"

        const val EXTERNAL = "screen-extraction"
    }

    /**
     * The touch-sampling monitor. In [external] since §3.7.1 for the dock's sake — see [Performance].
     */
    data object SamplingMonitor : Destination {
        override val route = "sampling-monitor"

        const val EXTERNAL = "sampling-monitor"
    }

    data object WhatsNew : Destination {
        override val route = "whats-new"
    }

    /**
     * The colour correction editor: fourteen values, the gamma mode and the preset library.
     *
     * The one destination reachable from outside the app — the overlay panel's colour tile opens it while
     * a game is in front, because the panel has room for three sliders and not for the editor. [EXTERNAL]
     * is the token that travels in the intent; see [fromExternal] for why it is a token and not a route.
     */
    data object Colour : Destination {
        override val route = "colour"

        const val EXTERNAL = "colour"
    }

    /**
     * What the media strip in the overlay panel reads, and the access it needs to read it.
     *
     * The second destination reachable from outside the app, and for the same reason [Colour] is the
     * first: the overlay panel is over a running game and has room for a sentence, while the decision the
     * user is being asked to make — grant notification listener access — deserves the full explanation
     * that only a screen can hold. The strip's "Enable" opens this, and this opens the system page.
     */
    data object MediaAccess : Destination {
        override val route = "media-access"

        const val EXTERNAL = "media-access"
    }

    /**
     * The profile editor. A new profile is `profile/0`, since Room ids start at 1.
     *
     * The optional `?seed=` flag (default false, so [routeFor] and every existing caller are unchanged) is
     * set only by the §4 suggested-profile card via [routeForSuggested]: when it is true and the game has no
     * saved profile, the editor opens on a suggestion derived from recorded sessions, as an unsaved draft the
     * user reviews. The arg has a default, so a route that omits it still resolves.
     */
    data object ProfileEditor : Destination {
        override val route = "profile/{$ARG_PACKAGE}?$ARG_SEED={$ARG_SEED}"
        fun routeFor(packageName: String): String = "profile/$packageName"
        fun routeForSuggested(packageName: String): String = "profile/$packageName?$ARG_SEED=true"
    }

    /** The HUD layout editor for one saved layout. */
    data object HudEditor : Destination {
        override val route = "hud/{$ARG_ID}"
        fun routeFor(layoutId: Long): String = "hud/$layoutId"
    }

    /** One session's report. */
    data object SessionReport : Destination {
        override val route = "session/{$ARG_ID}"
        fun routeFor(sessionId: Long): String = "session/$sessionId"
    }

    /**
     * The config-file browser for one game's sandbox (spec §A3/§A7).
     *
     * Carries three arguments, not one: a [ConfigTarget][com.gamecore.core.config.ConfigTarget] is a
     * package, an Android user and a path together, and the browser walks a tree, so the same route shape
     * has to name a folder as well as the game whose folder it is. Package and user sit in the path; the
     * relative path is a *query* argument with an empty default, because it is the one part that contains
     * slashes — a slash in a path segment would split the route into segments that never match — and the
     * root of the sandbox is the empty path rather than a missing one. Every value is [Uri.encode]d on the
     * way in and read back decoded by [ConfigBrowserViewModel][com.gamecore.ui.config.ConfigBrowserViewModel].
     */
    data object ConfigBrowser : Destination {
        override val route = "config-browser/{$ARG_CFG_PACKAGE}/{$ARG_CFG_USER}?$ARG_CFG_PATH={$ARG_CFG_PATH}"
        fun routeFor(packageName: String, userId: Int, relativePath: String = ""): String =
            "config-browser/${Uri.encode(packageName)}/$userId?$ARG_CFG_PATH=${Uri.encode(relativePath)}"
    }

    /**
     * The config-file editor for one file in a game's sandbox (spec §A3/§28).
     *
     * The same three arguments as [ConfigBrowser] and encoded the same way — a file is reached by naming its
     * package, user and relative path — so a tap on a file row in the browser becomes this route with the
     * path the row carried. The path is a query argument here too, for the same slash reason; unlike the
     * browser it has no sensible root default, but the argument still declares one so a route that somehow
     * omits it resolves to the editor's own "opened without a file" state rather than failing to match.
     */
    data object ConfigEditor : Destination {
        override val route = "config-editor/{$ARG_CFG_PACKAGE}/{$ARG_CFG_USER}?$ARG_CFG_PATH={$ARG_CFG_PATH}"
        fun routeFor(packageName: String, userId: Int, relativePath: String): String =
            "config-editor/${Uri.encode(packageName)}/$userId?$ARG_CFG_PATH=${Uri.encode(relativePath)}"
    }

    // --------------------------------------------------------------------------------- Aim Lab

    /*
     * The Aim Lab section. Flat, like everything above it — thirteen argument-less screens plus one that
     * carries a session id — and the route strings come from `AimLabRoutes` rather than being spelled here,
     * because the section's own UI names those constants when it asks to be navigated.
     *
     * These are the only destinations in this file that are registered conditionally: `GameCoreNav` adds
     * them to the graph only while `AppSettings.aimLabEnabled` is true. Declaring them unconditionally is
     * correct — a `Destination` is a name for a screen, not a promise that the screen is currently in the
     * graph — and a route that is not registered behaves exactly like an unknown one: it lands on Home.
     * That fallback is the safety net rather than the plan: [topFor] is what actually keeps the disabled
     * section off the bar, so the fallback is never the thing a user meets.
     *
     * None of them is in [external]. The section reads sensors and draws a full-screen arena; nothing
     * outside the app has a reason to be able to open one, and the closed map is what keeps that true.
     */

    /**
     * The section's front door, and the third tab (§9).
     *
     * It is a [Top] even though the section can be switched off, because what a destination *is* does not
     * change with a setting. What changes is whether the bar offers it: [topFor] drops it while Aim Lab is
     * disabled, so the bar never shows a tab whose route is not in the graph.
     */
    data object AimLabHome : Top {
        override val route = AimLabRoutes.HOME
        override val label = "Aim Lab"
        override val icon = Icons.Filled.TrackChanges
    }

    data object AimLabFlick : Destination {
        override val route = AimLabRoutes.FLICK
    }

    data object AimLabTracking : Destination {
        override val route = AimLabRoutes.TRACKING
    }

    data object AimLabReaction : Destination {
        override val route = AimLabRoutes.REACTION
    }

    data object AimLabGyro : Destination {
        override val route = AimLabRoutes.GYRO
    }

    data object AimLabRecoil : Destination {
        override val route = AimLabRoutes.RECOIL
    }

    data object AimLabMovement : Destination {
        override val route = AimLabRoutes.MOVEMENT
    }

    data object AimLabPractice : Destination {
        override val route = AimLabRoutes.PRACTICE
    }

    data object AimLabSensitivity : Destination {
        override val route = AimLabRoutes.SENSITIVITY
    }

    data object AimLabWeapon : Destination {
        override val route = AimLabRoutes.WEAPON
    }

    data object AimLabControls : Destination {
        override val route = AimLabRoutes.CONTROLS
    }

    data object AimLabStats : Destination {
        override val route = AimLabRoutes.STATS
    }

    data object AimLabRecords : Destination {
        override val route = AimLabRoutes.RECORDS
    }

    data object AimLabHistory : Destination {
        override val route = AimLabRoutes.HISTORY
    }

    /**
     * One Aim Lab session's report, reached from the session list with that session's row id.
     *
     * Encoded the same way [SessionReport] is, and read back out the same way: [GameCoreNav] declares the
     * argument as a `Long`, and the ViewModel accepts a string as well, so a route that arrives from
     * anywhere else still resolves rather than opening a report on session zero.
     */
    data object AimLabResults : Destination {
        override val route = "${AimLabRoutes.RESULTS}/{$ARG_ID}"
        fun routeFor(sessionId: Long): String = "${AimLabRoutes.RESULTS}/$sessionId"
    }

    /**
     * Actions: the touch recorder and playback library.
     *
     * Reached from the floating panel's Session tab and from outside the app by the panel's own
     * control, which is why it has an [EXTERNAL] token. The editor, monitor, trigger editor and
     * diagnostics are pushed from here and are deliberately not externally reachable: each needs a
     * sequence or a profile chosen in the app, and an outside caller has no business choosing one.
     */
    data object Actions : Destination {
        override val route = "actions"

        const val EXTERNAL = "actions"
    }

    /**
     * One sequence's timeline editor.
     *
     * `actions/editor/0` is the unsaved draft the recorder hands over before the user has named it; a
     * saved sequence uses its Room id. The ViewModel reads the argument as either a Long or a String,
     * like [HudEditor], so a route change cannot silently edit the wrong row.
     */
    data object ActionsEditor : Destination {
        override val route = "actions/editor/{$ARG_ID}"
        fun routeFor(sequenceId: Long): String = "actions/editor/$sequenceId"
    }

    /** The live playback monitor: progress, backend, pause/resume and the emergency stop. */
    data object ActionsMonitor : Destination {
        override val route = "actions/monitor"
    }

    /**
     * The ten floating triggers of one game profile.
     *
     * The profile is an argument rather than read from the foreground-game state because the user is
     * looking at GameCore itself while editing, which is exactly when no game is tracked.
     */
    data object ActionsTriggers : Destination {
        override val route = "actions/triggers/{$ARG_ID}"
        fun routeFor(profileId: Long): String = "actions/triggers/$profileId"
    }

    /** Capability report, touchscreen discovery and the coordinate calibration test. */
    data object ActionsDiagnostics : Destination {
        override val route = "actions/diagnostics"
    }

    companion object {
        const val ARG_ID = "id"
        const val ARG_PACKAGE = "package"
        const val ARG_SEED = "seed"

        /** A plugin's string id, carried by [PluginDetail]. Separate from [ARG_ID] (a Long). */
        const val ARG_PLUGIN_ID = "plugin_id"

        /** A plugin screen's string id, carried by [PluginScreen] alongside [ARG_PLUGIN_ID]. */
        const val ARG_SCREEN_ID = "screen_id"

        /**
         * The three parts a [ConfigTarget][com.gamecore.core.config.ConfigTarget] travels as, one nav
         * argument each: [ConfigBrowser] and [ConfigEditor] name them in their routes, `GameCoreNav`
         * registers navArguments under exactly these keys, and the config ViewModels read them back out.
         * The path is the query argument (it alone can hold slashes); the other two are path segments.
         */
        const val ARG_CFG_PACKAGE = "cfg_package"
        const val ARG_CFG_USER = "cfg_user"
        const val ARG_CFG_PATH = "cfg_path"

        /**
         * The Android user a config browse opens against. GameCore edits the primary user's sandbox, so the
         * profile editor's entry point supplies this rather than asking; a route can still carry any user id.
         */
        const val PRIMARY_USER = 0

        /**
         * The bottom bar, in order: Home, Games, Aim Lab, Sessions, Settings (§9).
         *
         * Prefer [topFor] at any call site that can see the settings — this list is the full set, and the
         * full set is only correct while Aim Lab is enabled.
         */
        val top: List<Top> = listOf(Home, Games, AimLabHome, Sessions, Settings)

        /**
         * The bar as it should actually be drawn.
         *
         * Aim Lab is the one section a user can switch off, and `GameCoreNav` registers its routes only
         * while it is on. A tab for an unregistered route is not a small cosmetic wrong: tapping it would
         * land the user on Home with no explanation of why the thing they asked for did not open. So when
         * the section is off the bar is four tabs, not five with a dead one — and the slot comes back the
         * moment the switch does, because the bar is derived from the setting rather than stored.
         *
         * Nothing else is conditional. The other four are always present, always in this order.
         */
        fun topFor(aimLabEnabled: Boolean): List<Top> =
            if (aimLabEnabled) top else top.filterNot { it == AimLabHome }

        /** A new profile: the editor opens with nothing selected and asks for an app. */
        const val NEW_PROFILE = "new"

        /** A new HUD layout. Not a real row id, so it cannot collide with one. */
        const val NEW_LAYOUT = 0L

        /**
         * The destinations GameCore is willing to be opened *at* by an intent, and nothing else.
         *
         * [MainActivity] is exported — it has to be, it is the launcher activity — so the extra that
         * carries this arrives from wherever the sender likes. A closed map is what makes that safe: the
         * only thing an intent can do is name one of these tokens, and anything else lands on Home. No
         * route string, no id, no package name and no path is ever taken from an intent, so there is
         * nothing for a caller to smuggle a value through.
         *
         * A token rather than the route itself, so that a route can be renamed — or given an argument —
         * without changing what outside callers are allowed to ask for.
         *
         * The last three joined in §3.7.1 and all three arrived for one reason: the dock's quick actions
         * (feature 5) are routed to existing functionality, never reimplemented, and a control that *is* a
         * screen can only be honoured by opening that screen. A dock chip whose destination were missing
         * from this map would land the user on Home and look like a bug, so adding a screen-opening
         * `DockActionId` means adding its token here too.
         */
        private val external: Map<String, Destination> = mapOf(
            Colour.EXTERNAL to Colour,
            MediaAccess.EXTERNAL to MediaAccess,
            Performance.EXTERNAL to Performance,
            Intelligence.EXTERNAL to Intelligence,
            ScreenExtraction.EXTERNAL to ScreenExtraction,
            SamplingMonitor.EXTERNAL to SamplingMonitor,
            // The dead-man's switch's notices. The user who taps one is looking at a display they may
            // not be able to read GameCore through, so the tap has to land on the screen that fixes it.
            Recovery.EXTERNAL to Recovery,
            // The wheel's quick panel over a game. It has room for a few chips, not for profile editing
            // or injector diagnostics, so its full-settings action names this screen.
            Wheels.EXTERNAL to Wheels,
            // The floating panel's Actions row. The panel is over a game and cannot host a library,
            // a timeline or a ten-slot trigger editor; it opens the screen that can.
            Actions.EXTERNAL to Actions,
        )

        /** The destination an intent asked for, or null for anything unrecognised. */
        fun fromExternal(token: String?): Destination? = external[token?.trim()]
    }
}
