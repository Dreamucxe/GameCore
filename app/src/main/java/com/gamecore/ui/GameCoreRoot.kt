package com.gamecore.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.gamecore.aimlab.ui.flick.FlickScreen
import com.gamecore.aimlab.ui.gyro.GyroScreen
import com.gamecore.aimlab.ui.history.HistoryScreen
import com.gamecore.aimlab.ui.input.ApplyAimLabOrientation
import com.gamecore.aimlab.ui.home.AimLabHomeScreen
import com.gamecore.aimlab.ui.home.AimLabRoutes
import com.gamecore.aimlab.ui.hud.ControlEditorScreen
import com.gamecore.aimlab.ui.movement.MovementScreen
import com.gamecore.aimlab.ui.practice.PracticeScreen
import com.gamecore.aimlab.ui.reaction.ReactionScreen
import com.gamecore.aimlab.ui.recoil.RecoilScreen
import com.gamecore.aimlab.ui.records.RecordsScreen
import com.gamecore.aimlab.ui.results.ResultsScreen
import com.gamecore.aimlab.ui.results.ResultsState
import com.gamecore.aimlab.ui.sensitivity.SensitivityLabScreen
import com.gamecore.aimlab.ui.stats.StatisticsScreen
import com.gamecore.aimlab.ui.tracking.TrackingScreen
import com.gamecore.aimlab.ui.weapon.WeaponEditorScreen
import com.gamecore.core.config.LineDiff
import com.gamecore.core.i18n.ProvideStrings
import com.gamecore.core.model.StartupAnimationStyle
import com.gamecore.domain.setup.WizardEntry
import com.gamecore.themeengine.CalibrationDashboard
import com.gamecore.ui.backup.BackupRestoreScreen
import com.gamecore.ui.actions.ActionsDiagnosticsScreen
import com.gamecore.ui.actions.ActionsEditorScreen
import com.gamecore.ui.actions.ActionsMonitorScreen
import com.gamecore.ui.actions.ActionsScreen
import com.gamecore.ui.actions.ActionsTriggersScreen
import com.gamecore.ui.capability.CapabilityScreen
import com.gamecore.ui.color.ColorScreen
import com.gamecore.ui.components.ScreenPadding
import com.gamecore.ui.config.ConfigBackupPickerDialog
import com.gamecore.ui.charge.ChargeBypassScreen
import com.gamecore.ui.config.ConfigBrowserNav
import com.gamecore.ui.config.ConfigBrowserScreen
import com.gamecore.ui.config.ConfigBrowserViewModel
import com.gamecore.ui.config.ConfigCheckpointDialog
import com.gamecore.ui.config.ConfigDiffDialog
import com.gamecore.ui.config.ConfigEditNoticeDialog
import com.gamecore.ui.config.ConfigEditorScreen
import com.gamecore.ui.config.ConfigEditorViewModel
import com.gamecore.ui.controller.ControllerScreen
import com.gamecore.ui.crosshair.CrosshairScreen
import com.gamecore.ui.dashboard.DashboardComposerRoute
import com.gamecore.ui.schedule.AppearanceScheduleRoute
import com.gamecore.ui.developer.DeveloperScreen
import com.gamecore.ui.dock.DockCustomizationScreen
import com.gamecore.ui.emulators.EmulatorScreen
import com.gamecore.ui.extraction.ScreenExtractionScreen
import com.gamecore.ui.fitness.FitnessScreen
import com.gamecore.ui.games.GamesScreen
import com.gamecore.ui.games.ProfileEditorScreen
import com.gamecore.ui.glass.GlassCentreScreen
import com.gamecore.ui.home.HomeScreen
import com.gamecore.ui.hud.HudEditorScreen
import com.gamecore.ui.hud.HudScreen
import com.gamecore.ui.hunt.HuntScreen
import com.gamecore.ui.intelligence.IntelligenceScreen
import com.gamecore.ui.macros.MacroEditorScreen
import com.gamecore.ui.media.MediaAccessScreen
import com.gamecore.ui.motion.MotionScreen
import com.gamecore.ui.graphics.GraphicsScreen
import com.gamecore.ui.network.NetworkStabilityScreen
import com.gamecore.ui.overlay.OverlayScreen
import com.gamecore.ui.performance.PerformanceScreen
import com.gamecore.ui.threedstats.ThreeDStatsScreen
import com.gamecore.ui.permissions.PermissionsScreen
import com.gamecore.ui.recovery.RecoveryScreen
import com.gamecore.ui.plugins.PluginAutomationHistoryRoute
import com.gamecore.ui.plugins.PluginDetailScreen
import com.gamecore.ui.plugins.PluginScreenRoute
import com.gamecore.ui.logs.LogsScreen
import com.gamecore.ui.market.MarketScreen
import com.gamecore.ui.plugins.PluginsScreen
import com.gamecore.ui.quickapps.QuickAppsScreen
import com.gamecore.ui.scout.ScoutScreen
import com.gamecore.ui.search.SearchScreen
import com.gamecore.ui.sensors.SensorCalibrationScreen
import com.gamecore.ui.sessions.SessionReportScreen
import com.gamecore.ui.sessions.SessionsScreen
import com.gamecore.ui.settings.NeverCloseScreen
import com.gamecore.ui.settings.SettingsScreen
import com.gamecore.ui.themelibrary.ThemeLibraryScreen
import com.gamecore.ui.setup.SetupHealthScreen
import com.gamecore.ui.setup.SetupWizardScreen
import com.gamecore.ui.shizuku.ShizukuScreen
import com.gamecore.ui.startup.StartupMask
import com.gamecore.ui.storage.GameStorageScreen
import com.gamecore.ui.theme.GameCoreTheme
import com.gamecore.ui.theme.GlassBackdrop
import com.gamecore.ui.theme.LocalAnimationsEnabled
import com.gamecore.ui.theme.LocalGlassMaterial
import com.gamecore.ui.theme.MotionTokens
import com.gamecore.ui.theme.PluginSectionTheme
import com.gamecore.ui.theme.WallpaperLayer
import com.gamecore.ui.theme.glassPanel
import com.gamecore.ui.tools.ToolsScreen
import com.gamecore.ui.touch.SamplingMonitorScreen
import com.gamecore.ui.touch.TouchScreen
import com.gamecore.ui.trigger.QuickTriggerScreen
import com.gamecore.ui.whatsnew.WhatsNewCard
import com.gamecore.ui.whatsnew.WhatsNewScreen
import com.gamecore.ui.wheels.WheelsScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The whole app above the screens: the theme, the back stack, and the bar that floats over both.
 *
 * `MainActivity` calls this and nothing else, so what is here is what a single-activity app has to
 * decide once rather than per screen:
 *
 *  - **The theme is the user's, observed.** [RootViewModel] carries the three appearance settings, and
 *    because the Settings screen sits inside this theme, a change to the accent or the UI scale lands on
 *    the screen doing the editing. An active plugin's theme is the second input and is observed the same
 *    way, so turning a plugin off on the Plugins screen repaints the screen that turned it off.
 *  - **The window insets are applied here.** `ScreenHeader` applies none deliberately — a screen that
 *    inset itself would inset twice inside a dialog or a preview — so the one place that knows it is
 *    directly under the status bar is this one. The bottom inset is applied once, to the column that holds
 *    the bar and the banner, rather than by either of them: the element that has to clear the gesture area
 *    is whichever of the two is lowest, and that changes with the screen.
 *  - **The bar floats over the content** (§27), which is why every screen ends its scroll with
 *    `ScreenBottomPadding` rather than the bar reserving space in the layout.
 *
 * The bar shows on the [Destination.Top] routes and slides away everywhere else. That is not decoration: a
 * screen reached with a back arrow has a place to go back to, and offering the tabs on top of it would
 * leave the user unsure which of the two gestures keeps their unsaved profile edit.
 */
@Composable
fun GameCoreRoot(
    viewModel: RootViewModel = hiltViewModel(),
    openAt: StateFlow<Destination?> = remember { MutableStateFlow<Destination?>(null) },
    onOpened: () -> Unit = {},
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    // Null is GameCore's own theme, and null is also what this is for the first frames of a launch: the
    // registry reads packages off the main thread, so a plugin-themed user sees the house theme settle
    // into theirs. See [RootViewModel.pluginTheme] for why nothing is gated on that arriving.
    val pluginTheme by viewModel.pluginTheme.collectAsStateWithLifecycle()
    // §5.10.1. The launch cover: visible from the first frame, gone once the registry has read the
    // installed packages or the bounded wait expires. The style is read from [settings] as well as the
    // visibility flag so an Off choice draws nothing on the very first frame rather than one frame later.
    val startupMaskVisible by viewModel.startupMaskVisible.collectAsStateWithLifecycle()
    val pluginsLoaded by viewModel.pluginsLoaded.collectAsStateWithLifecycle()

    // The engine's live colour. Null until the engine has resolved its first vector; passed to the theme
    // unconditionally so the override switch takes effect without rebuilding the shell.
    val engineTintArgb by viewModel.engineTint.collectAsStateWithLifecycle()
    val engineTint = engineTintArgb?.let { androidx.compose.ui.graphics.Color(it) }
    // What a schema-3 theme's glitch block may react to. Constant for every theme that did not ask
    // for reactive motion — the ViewModel stops sampling in that case — so collecting it here costs
    // a single comparison for the overwhelming majority of installs.
    val glitchConditions by viewModel.glitchConditions.collectAsStateWithLifecycle()
    // The schema-4 material, or null. Null for every theme before schema 4 and for a glass theme the
    // user has dialled to nothing, so this costs one flow read and no layer on the overwhelming
    // majority of installs. See [GlassMaterialStore] for what resolving it involves.
    val glass by viewModel.glass.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val requested by openAt.collectAsStateWithLifecycle()
    // §A1. How the setup wizard should present this launch, or null until the facts have loaded. The root
    // acts on exactly one value — a fresh install — and the Home card owns the rest.
    val launchEntry by viewModel.launchEntry.collectAsStateWithLifecycle()
    // §3.7 Updates. The releases to announce on this launch, or empty when there is nothing new. Empty during
    // first-run setup and while the launch decision is still loading (see [RootViewModel.whatsNewLaunch]), so
    // the card below never fights the wizard latch.
    val whatsNewEntries by viewModel.whatsNewLaunch.collectAsStateWithLifecycle()
    // The bar Aim Lab's own switch decides the shape of: five tabs while the section is on, four while it
    // is off, so the bar never offers a tab whose route is not in the graph (§9).
    val tabs = Destination.topFor(settings.aimLabEnabled)
    val onTab = tabs.any { it.route == route }

    // One navigator for both the bar and the screens, so a tab tap and a card tap cannot end up with
    // different back-stack rules for the same destination.
    val open: (Destination) -> Unit = remember(navController) { { navController.open(it) } }

    // A screen an intent asked for, pushed on top of Home rather than replacing it, so the back gesture
    // out of it lands where a launch does instead of closing the app. Cleared through [onOpened] the
    // moment it is acted on: a request that stayed set would reopen the screen the first time the user
    // navigated away from it.
    LaunchedEffect(requested) {
        val destination = requested ?: return@LaunchedEffect
        navController.openUnguarded(destination)
        onOpened()
    }

    // §A1. A fresh install is taken straight into the wizard, once. `openUnguarded` for the same reason the
    // intent request above uses it — this is the app moving itself on a cold start, before Home has settled,
    // so the tap guard would drop it — and `launchSingleTop` there stops a second push if this recomposes
    // while the wizard is already on top. The `rememberSaveable` latch is what makes it *once*: it survives
    // rotation and process death, so a user who rotates the phone on the welcome step is not thrown back to
    // it. Completing or dismissing the wizard flips [launchEntry] away from FullWizard, so returning to Home
    // never reopens it; null — the not-yet-loaded state — is deliberately not FullWizard, so the wizard does
    // not flash open over an upgrader's Home before their profiles have been read.
    var routedToWizard by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(launchEntry) {
        if (!routedToWizard && launchEntry == WizardEntry.FullWizard) {
            routedToWizard = true
            navController.openUnguarded(Destination.SetupWizard)
        }
    }

    // §3.7 Updates. The once-per-launch latch for the What's New card, the sibling of [routedToWizard] above:
    // it hides the card the instant either button is tapped and survives a rotation while it is up. The
    // persisted seen-version that [RootViewModel.markWhatsNewSeen] writes is what stops the card returning on
    // a later launch; this latch is only for the current one. It cannot collide with first-run setup —
    // [RootViewModel.whatsNewLaunch] is empty on a fresh install (the FullWizard case), so on the launch the
    // wizard takes over there is nothing for the card to draw.
    var whatsNewSeen by rememberSaveable { mutableStateOf(false) }

    // Turning Aim Lab on or off changes which routes exist at all, and a NavHost whose graph changes drops
    // its back stack and returns to the start destination. The switch that does it lives on the Settings
    // screen, so without this the user's own tap would throw them out to the dashboard — a rebuild they did
    // not ask for reading as a glitch. Nothing fires on the first composition, or on any other settings
    // change: only a value that differs from the one the graph was last built with counts as a flip.
    var aimLabInGraph by remember { mutableStateOf(settings.aimLabEnabled) }
    LaunchedEffect(settings.aimLabEnabled) {
        if (settings.aimLabEnabled == aimLabInGraph) return@LaunchedEffect
        aimLabInGraph = settings.aimLabEnabled
        navController.openUnguarded(Destination.Settings)
    }

    GameCoreTheme(settings, pluginTheme, engineTint, glitchConditions, glass?.fraction ?: 1f) {
        // One provider above every screen and every dialog: the nav labels, the wizard, the settings
        // chrome and the plugin manager all read the same catalogue, and switching language on the
        // Settings screen rebuilds this subtree in place rather than waiting for a relaunch.
        ProvideStrings(settings.languageTag) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.fillMaxSize()) {
                // The ambient bloom a glass theme's panels are drawn against, or nothing at all. Above
                // the background fill and below the wallpaper, because that ordering is what makes the
                // material read as a material: a translucent panel needs light behind it, and a user
                // who chose a wallpaper gets the wallpaper instead — which is the better backdrop of
                // the two and the one the glass was always going to pick up on a real device.
                GlassBackdrop(
                    material = glass?.material,
                    primaryColour = MaterialTheme.colorScheme.primary,
                    accentColour = MaterialTheme.colorScheme.secondary,
                )
                // Behind everything, inside the themed Surface so the scrim is mixed from the scheme the
                // app is actually wearing — including a plugin's. Drawn first and never again: it is one
                // layer under the whole navigation graph, not something each screen opts into.
                WallpaperLayer(
                    path = settings.wallpaperPath?.takeIf { settings.useWallpaper },
                    scrimPercent = settings.wallpaperScrimPercent,
                )
                GameCoreNav(
                    navController = navController,
                    open = open,
                    aimLabEnabled = settings.aimLabEnabled,
                    aimLabOrientation = settings.aimLabOrientation,
                    // Re-applies GameCore's own theme to a subtree inside the themed shell. Built here
                    // rather than inside the graph because this is the only scope that holds both inputs
                    // and can therefore guarantee the house theme is the house theme — the same
                    // `settings`, with the plugin argument simply absent.
                    houseTheme = { content -> GameCoreTheme(settings) { content() } },
                    // The plugin section follows the theme the rest of the app is wearing, with only
                    // its own face and text size layered on top. It is a nested typography override,
                    // not a second GameCoreTheme, so colours, shapes and the plugin theme's density
                    // are exactly the ones the shell already resolved.
                    pluginSectionTheme = { content ->
                        PluginSectionTheme(
                            font = settings.pluginSectionFont,
                            fontScalePercent = settings.pluginSectionFontScalePercent,
                            content = content,
                        )
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .systemBarsPadding()
                        .displayCutoutPadding(),
                )
                // The bar is bottom-aligned and takes the navigation-bar inset, so it clears the gesture
                // area while staying anchored at the bottom where the thumb expects it.
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding(),
                ) {
                    AnimatedVisibility(
                        visible = onTab,
                        enter = fadeIn(tween(BAR_IN_MILLIS)) +
                            slideInVertically(tween(BAR_IN_MILLIS)) { it / 2 },
                        exit = fadeOut(tween(BAR_OUT_MILLIS)) +
                            slideOutVertically(tween(BAR_OUT_MILLIS)) { it / 2 },
                    ) {
                        FloatingNavBar(currentRoute = route, tabs = tabs, onSelect = open)
                    }
                }

                // §3.7 Updates. The one-time What's New card, over everything, on the launch after an update
                // that added features. Latched like the wizard host above: [markWhatsNewSeen] persists the
                // seen version so it never returns on a later launch, and [whatsNewSeen] hides it immediately
                // on either tap. It cannot collide with first-run setup — its source is empty on a fresh
                // install, so nothing draws while the wizard takes over. "See all" opens the full screen
                // through the same guarded [open] the taps use, then marks it seen.
                if (!whatsNewSeen && whatsNewEntries.isNotEmpty()) {
                    WhatsNewCard(
                        entries = whatsNewEntries,
                        onDismiss = {
                            whatsNewSeen = true
                            viewModel.markWhatsNewSeen()
                        },
                        onViewAll = {
                            whatsNewSeen = true
                            open(Destination.WhatsNew)
                            viewModel.markWhatsNewSeen()
                        },
                    )
                }

                // §5.10.1. The startup cover, above even the What's New card: the card is for a settled
                // app, and one that appeared under a mask would look like a flash of its own. The exit is
                // a fade so the first real Home frame is revealed rather than cut to; the enter is
                // zero-length because this is already visible on the first composition.
                AnimatedVisibility(
                    visible = startupMaskVisible && settings.startupAnimation != StartupAnimationStyle.OFF,
                    enter = fadeIn(tween(0)),
                    exit = fadeOut(
                        tween(if (LocalAnimationsEnabled.current) STARTUP_MASK_OUT_MILLIS else 0),
                    ),
                ) {
                    StartupMask(
                        style = settings.startupAnimation,
                        pluginsLoaded = pluginsLoaded,
                        onSkip = viewModel::dismissStartupMask,
                    )
                }
            }
        }
        }
    }
}

/**
 * The floating dock: the top destinations on a plate that clears the system bar.
 *
 * This is deliberately not Material's [NavigationBar] any more. The dock is the app's most-seen surface,
 * so it carries the new identity: a pill that slides between items, an icon that springs up when it is
 * selected, and a label that is revealed only for the current tab. Five labelled tabs at phone width
 * would either shrink the text or wrap it; one label at a time keeps every tab name readable while the
 * icon row stays compact.
 *
 * The parts a screen reader needs are still exact. Each item is a `selectable` with [Role.Tab], so it
 * announces "tab, selected" and is reachable by switch access; the icon carries the label because the
 * visible text is cleared from semantics to avoid reading the name twice.
 *
 * The width change is animated with the same [MotionTokens.SHORT_MILLIS] budget as the pill, and the
 * whole thing collapses to a snap when [LocalAnimationsEnabled] is false. The plate keeps the card
 * treatment — `surface`, a hairline outline, no shadow — because a shadow is invisible against the
 * near-black scheme and only costs a layer.
 *
 * The navigation-bar inset is applied by the caller, on the column this shares with the ad banner,
 * because the element that has to clear the gesture area is whichever one is lowest — the dock on a tab,
 * the banner on a screen where the dock is gone — and that changes with the screen. The gap applied here
 * is [BarMargin], which is the plate's own breathing room.
 *
 * [currentRoute] is compared here rather than a [Destination.Top] being handed in, so that while the dock
 * slides away toward a screen that is not a tab, nothing is highlighted — which is the truth.
 *
 * [tabs] is passed in rather than read from [Destination.top] here, because the set is not constant: Aim
 * Lab can be switched off, and the dock has to be four items on the frame that happens rather than five
 * with one that goes nowhere. The caller owns the settings, so the caller decides.
 */
@Composable
private fun FloatingNavBar(
    currentRoute: String?,
    tabs: List<Destination.Top>,
    onSelect: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val strings = com.gamecore.core.i18n.LocalStrings.current
    val motion = LocalAnimationsEnabled.current
    val duration = if (motion) MotionTokens.SHORT_MILLIS else 0
    // A plugin theme that asked for a material gets to dress the dock too. Before this the bar was the
    // one large surface a glass theme could not reach, which made the material stop at the bottom edge
    // of every screen. Null is the ordinary case and leaves the plate exactly as it was.
    val glass = LocalGlassMaterial.current
    val shape = MaterialTheme.shapes.extraLarge

    // A single specular band crosses the plate when the selected tab changes. It is the dock's version
    // of the glass sheen — one shot per selection, never a loop — so the bar acknowledges the tap with
    // light rather than with a second colour flash. Reduced motion leaves the band at rest.
    val sheen = remember { Animatable(1f) }
    LaunchedEffect(currentRoute) {
        if (!motion) {
            sheen.snapTo(1f)
            return@LaunchedEffect
        }
        sheen.snapTo(0f)
        sheen.animateTo(1f, tween(DOCK_SHEEN_MILLIS))
    }

    val plate = modifier
        .padding(horizontal = ScreenPadding, vertical = BarMargin)
        .clip(shape)
        .drawWithContent {
            drawContent()
            val progress = sheen.value
            if (progress < 1f) {
                val band = size.width * 0.16f
                val x = -band + (size.width + band * 2f) * progress
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = DOCK_SHEEN_ALPHA),
                            Color.Transparent,
                        ),
                        start = Offset(x - band, 0f),
                        end = Offset(x + band, size.height),
                    ),
                )
            }
        }
    val panel = if (glass == null) plate else plate.glassPanel(glass, shape)

    Surface(
        modifier = panel,
        shape = shape,
        color = if (glass == null) scheme.surface else Color.Transparent,
        border = if (glass == null) BorderStroke(1.dp, scheme.outlineVariant) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { destination ->
                val selected = destination.route == currentRoute
                // The selected item takes the room its label needs; the rest give it up. Animating the
                // weight is what turns "the label appeared" into "the dock made space for it".
                val weight by animateFloatAsState(
                    targetValue = if (selected) 1.8f else 0.8f,
                    animationSpec = tween(duration),
                    label = "dockWeight",
                )
                DockItem(
                    destination = destination,
                    label = destination.localizedLabel(strings),
                    selected = selected,
                    motion = motion,
                    onClick = { onSelect(destination) },
                    modifier = Modifier.weight(weight),
                )
            }
        }
    }
}

/** One tab in the dock. See [FloatingNavBar] for why the label is selected-only. */
@Composable
private fun DockItem(
    destination: Destination.Top,
    label: String,
    selected: Boolean,
    motion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalGlassMaterial.current
    val duration = if (motion) MotionTokens.SHORT_MILLIS else 0
    val pill by animateColorAsState(
        // On a glass plate the opaque container would read as a hole in the material, so the selected
        // capsule is a tinted pane instead — the same accent, letting the backdrop through.
        targetValue = when {
            !selected -> Color.Transparent
            glass != null -> scheme.primary.copy(alpha = 0.20f)
            else -> scheme.primaryContainer
        },
        animationSpec = tween(duration),
        label = "dockPill",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) scheme.primary else scheme.onSurfaceVariant,
        animationSpec = tween(duration),
        label = "dockContent",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = if (motion) {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
        } else {
            snap()
        },
        label = "dockIcon",
    )
    // The selected icon lifts a couple of dp as it swells, so the motion has a direction instead of
    // being a scale around a fixed centre. It settles back with the same spring.
    val iconLift by animateDpAsState(
        targetValue = if (selected) (-2).dp else 0.dp,
        animationSpec = if (motion) {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
        } else {
            snap()
        },
        label = "dockLift",
    )
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(pill)
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = destination.icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier
                    .offset(y = iconLift)
                    .size(22.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    },
            )
            AnimatedVisibility(
                visible = selected,
                enter = fadeIn(tween(duration)) + expandHorizontally(
                    animationSpec = tween(duration),
                    expandFrom = Alignment.Start,
                ),
                exit = fadeOut(tween(duration)) + shrinkHorizontally(
                    animationSpec = tween(duration),
                    shrinkTowards = Alignment.Start,
                ),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .clearAndSetSemantics { },
                )
            }
        }
    }
}

/**
 * Every route, wired to the screen that answers it.
 *
 * [open] is handed down rather than the controller itself, so a screen names a [Destination] and the
 * back-stack rules stay in one place — the same boundary §25 draws around system access, applied to
 * navigation. The three routes that carry an argument are the exception, because only the graph knows how
 * a value is encoded into a path: `Destination.routeFor` does the encoding and [navArgument] below
 * declares the type the ViewModel will read back out.
 *
 * `NavType.LongType` on the two id routes is what lets `SavedStateHandle.get<Long>` succeed. Both of
 * those ViewModels also accept a string and parse it, which is the braces to this belt — a route reached
 * from anywhere else still resolves rather than opening an editor on layout zero.
 *
 * The transition is a short fade with a small horizontal push — twelve per cent of the width in, a
 * little less out — so a push reads as moving deeper and a pop reads as coming back, without the
 * full-screen slide that makes a tab switch feel heavy. It is also load-bearing: an entry is not
 * `RESUMED` until it settles, and [isSettled] uses exactly that to tell a second tap from a second
 * destination.
 *
 * [aimLabEnabled] is the one thing here that changes the *shape* of the graph rather than what a route
 * resolves to. See the section at the bottom for why the switch is applied here and nowhere else.
 *
 * [houseTheme] wraps a subtree back into GameCore's own appearance from inside the themed shell. The
 * plugin screens now follow the current theme, so it is used for their safety-critical cards and
 * dialogs rather than for a whole route: a plugin must not paint the controls that turn it off.
 * [pluginSectionTheme] layers the section's own face and text size over the current theme without
 * replacing its colours, shapes or density.
 */
@Composable
private fun GameCoreNav(
    navController: NavHostController,
    open: (Destination) -> Unit,
    aimLabEnabled: Boolean,
    aimLabOrientation: com.gamecore.core.model.AimLabOrientation,
    houseTheme: @Composable (@Composable () -> Unit) -> Unit,
    pluginSectionTheme: @Composable (@Composable () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val back: () -> Unit = remember(navController) { { navController.back() } }

    NavHost(
        navController = navController,
        startDestination = Destination.Home.route,
        modifier = modifier,
        enterTransition = {
            fadeIn(tween(SCREEN_IN_MILLIS)) +
                slideInHorizontally(tween(SCREEN_IN_MILLIS)) { it / 10 } +
                scaleIn(tween(SCREEN_IN_MILLIS), initialScale = 0.97f)
        },
        exitTransition = {
            fadeOut(tween(SCREEN_OUT_MILLIS)) +
                slideOutHorizontally(tween(SCREEN_OUT_MILLIS)) { -it / 18 } +
                scaleOut(tween(SCREEN_OUT_MILLIS), targetScale = 1.01f)
        },
        popEnterTransition = {
            fadeIn(tween(SCREEN_IN_MILLIS)) +
                slideInHorizontally(tween(SCREEN_IN_MILLIS)) { -it / 10 } +
                scaleIn(tween(SCREEN_IN_MILLIS), initialScale = 0.97f)
        },
        popExitTransition = {
            fadeOut(tween(SCREEN_OUT_MILLIS)) +
                slideOutHorizontally(tween(SCREEN_OUT_MILLIS)) { it / 18 } +
                scaleOut(tween(SCREEN_OUT_MILLIS), targetScale = 1.01f)
        },
    ) {
        composable(Destination.Home.route) {
            HomeScreen(
                onNavigate = open,
                aimLabEnabled = aimLabEnabled,
                onOpenProfile = { name -> navController.push(Destination.ProfileEditor.routeFor(name)) },
                onReviewSuggestion = { name ->
                    navController.push(Destination.ProfileEditor.routeForSuggested(name))
                },
            )
        }

        composable(Destination.Games.route) {
            GamesScreen(
                onOpenProfile = { name -> navController.push(Destination.ProfileEditor.routeFor(name)) },
                onNavigate = open,
            )
        }

        composable(Destination.Emulators.route) {
            EmulatorScreen(onBack = back)
        }

        composable(Destination.Hud.route) {
            HudScreen(
                onOpenEditor = { id -> navController.push(Destination.HudEditor.routeFor(id)) },
                onNavigate = open,
                onBack = back,
            )
        }

        composable(Destination.Sessions.route) {
            SessionsScreen(
                onOpenReport = { id -> navController.push(Destination.SessionReport.routeFor(id)) },
                // The history merges both repositories, so a row can be an Aim Lab run, and a run's report
                // is Aim Lab's own results screen. That route is only registered while Aim Lab is enabled;
                // the screen already knows that and stops offering the tap when it is off.
                onOpenAimLabRun = { id -> navController.push(Destination.AimLabResults.routeFor(id)) },
                onNavigate = open,
            )
        }

        composable(Destination.Settings.route) {
            SettingsScreen(onNavigate = open)
        }

        // Global search. A result names an existing route rather than a new screen, so the helper below
        // resolves it to the same navigator a card tap uses: tabs replace each other, everything else is
        // pushed, and every Aim Lab result lands on the section's front door (the section is gated as a
        // whole, so a mode screen is not a stable thing to open from a search that outlives the switch).
        composable(Destination.Search.route) {
            SearchScreen(
                onOpen = { route -> navController.openSearchResult(route, open, aimLabEnabled) },
                onBack = back,
            )
        }

        // The two device diagnostics, both reached from Home's Device card. Leaves that need only a way
        // back; Fitness opens Android's own settings pages for anything it cannot fix itself.
        composable(Destination.Fitness.route) {
            FitnessScreen(onBack = back)
        }

        composable(Destination.SensorCalibration.route) {
            SensorCalibrationScreen(onBack = back)
        }

        composable(Destination.Performance.route) {
            PerformanceScreen(onNavigate = open)
        }

        composable(Destination.ThreeDStats.route) {
            ThreeDStatsScreen(
                onBack = back,
                // The brief's "Performance" and "Graphs" tabs both land on the existing Performance
                // screen: this build has no separate Graphs destination, and its graph cards already
                // live there. One route, so the two tabs cannot drift apart.
                onOpenPerformance = { open(Destination.Performance) },
                onOpenGraphs = { open(Destination.Performance) },
            )
        }

        composable(Destination.Intelligence.route) {
            IntelligenceScreen(
                onBack = back,
                onOpenProfile = { packageName ->
                    navController.push(Destination.ProfileEditor.routeFor(packageName))
                },
                onOpenAccess = { navController.push(Destination.SetupHealth.route) },
            )
        }

        composable(Destination.Crosshair.route) {
            CrosshairScreen(onBack = back, onNavigate = open)
        }

        // Scout / Hunt / Wheels: the three overlay-feature settings screens, siblings of Crosshair. Each is
        // a leaf that only needs a way back; their toggles reach the overlay through their own ViewModels.
        composable(Destination.Scout.route) {
            ScoutScreen(onBack = back)
        }

        composable(Destination.Hunt.route) {
            HuntScreen(onBack = back)
        }

        composable(Destination.Wheels.route) {
            WheelsScreen(onBack = back)
        }

        // Actions: the touch recorder and its library. The editor, monitor, trigger editor and
        // diagnostics are pushed from here rather than made externally reachable — each needs a
        // sequence or a profile the user chose in the app, and an intent has no business choosing one.
        composable(Destination.Actions.route) {
            ActionsScreen(
                onBack = back,
                onOpenEditor = { id -> navController.push(Destination.ActionsEditor.routeFor(id)) },
                onOpenMonitor = { navController.push(Destination.ActionsMonitor.route) },
                onOpenTriggers = { id ->
                    navController.push(Destination.ActionsTriggers.routeFor(id))
                },
                onOpenDiagnostics = { navController.push(Destination.ActionsDiagnostics.route) },
            )
        }

        composable(Destination.ActionsMonitor.route) {
            ActionsMonitorScreen(
                onBack = back,
                onOpenDiagnostics = { navController.push(Destination.ActionsDiagnostics.route) },
            )
        }

        composable(Destination.ActionsDiagnostics.route) {
            ActionsDiagnosticsScreen(onBack = back)
        }

        composable(
            route = Destination.ActionsEditor.route,
            arguments = listOf(navArgument(Destination.ARG_ID) { type = NavType.LongType }),
        ) {
            ActionsEditorScreen(onBack = back)
        }

        composable(
            route = Destination.ActionsTriggers.route,
            arguments = listOf(navArgument(Destination.ARG_ID) { type = NavType.LongType }),
        ) {
            ActionsTriggersScreen(onBack = back)
        }

        // Charge bypass's standalone control (§3.5 power). A leaf reached from Settings; the per-game switch
        // lives in the profile editor.
        composable(Destination.Charge.route) {
            ChargeBypassScreen(onBack = back)
        }

        // Network stability's read-only diagnostics. A leaf reached from Settings; it composes the existing
        // network readers and opens no connection of its own.
        composable(Destination.NetworkStability.route) {
            NetworkStabilityScreen(onBack = back)
        }

        // Graphics: render resolution and the frame-rate cap. A leaf reached from Settings, drawing the
        // same device levers a game profile drives, as standing controls rather than per-game ones.
        composable(Destination.Graphics.route) {
            GraphicsScreen(onBack = back)
        }

        // The Theme Engine's calibration dashboard. A leaf reached from Settings that both edits the
        // engine's calibration and drives its preview from the same performance sampler the rest of the
        // app reads.
        composable(Destination.ThemeEngine.route) {
            CalibrationDashboard(onBack = back)
        }

        // The Glass Control Center. A leaf reached from Settings, and the one screen that drives the
        // schema-4 material rather than reporting it: it draws its preview through the app's own glass
        // renderer and stores the result in the plugin's own settings, so the value travels with the
        // plugin and not with GameCore.
        composable(Destination.GlassCentre.route) {
            GlassCentreScreen(onBack = back)
        }

        // §3.7 Screen Extraction / Touch Sampling Monitor / What's New: three leaves reached from Settings,
        // each needing only a way back — wired exactly like the Touch route. Their feature switches live in
        // Settings and gate whether the entry points appear, not whether the route exists.
        composable(Destination.ScreenExtraction.route) {
            ScreenExtractionScreen(onBack = back)
        }

        composable(Destination.SamplingMonitor.route) {
            SamplingMonitorScreen(onBack = back)
        }

        composable(Destination.WhatsNew.route) {
            WhatsNewScreen(onBack = back)
        }

        // Reached from the overlay panel's colour tile as well as from inside the app, which is why
        // `openUnguarded` exists — see [Destination.Colour].
        composable(Destination.Colour.route) {
            ColorScreen(onBack = back, onNavigate = open)
        }

        // The other one an intent can ask for, from the panel's media strip. See [Destination.MediaAccess].
        composable(Destination.MediaAccess.route) {
            MediaAccessScreen(onBack = back, onNavigate = open)
        }

        composable(Destination.Shizuku.route) {
            ShizukuScreen(onNavigate = open)
        }

        composable(Destination.Permissions.route) {
            PermissionsScreen(onBack = back)
        }

        // §15. The display-override recovery console. It reads its own state rather than taking an
        // argument: a route argument could resurrect a confirmation the user already answered, and the
        // pending row is the one source of truth about what is waiting.
        composable(Destination.Recovery.route) {
            RecoveryScreen(onBack = back)
        }

        // §A2. The wizard pops itself rather than taking a back callback: every way out of it — Finish,
        // Skip setup, or backing out of the confirm — means the same thing to the stack, and a screen
        // with three exits that all do one thing should express that once.
        composable(Destination.SetupWizard.route) {
            SetupWizardScreen(onFinished = back)
        }

        // §A3. `onAddGame` is the one thing this screen cannot do with `onNavigate`: the "no games yet"
        // row has to land on a *new* profile, which is a parameterised route rather than a Destination.
        composable(Destination.SetupHealth.route) {
            SetupHealthScreen(
                onBack = back,
                onNavigate = open,
                onAddGame = {
                    navController.push(Destination.ProfileEditor.routeFor(Destination.NEW_PROFILE))
                },
            )
        }

        composable(Destination.Tools.route) {
            ToolsScreen(onBack = back)
        }

        composable(Destination.Developer.route) {
            DeveloperScreen(onBack = back)
        }

        // House-themed like every safety surface. A crash record is not plugin content, and the screen
        // that shows a plugin's crash must not be painted by the plugin that caused it.
        composable(Destination.Logs.route) {
            houseTheme {
                LogsScreen(onBack = back)
            }
        }

        // The plugin manager follows the current theme, because it is part of the app the user is
        // already looking at. The safety card and confirmation dialogs inside it are wrapped back into
        // the house theme by `PluginsScreen` itself: a plugin must not paint the controls that turn it
        // off, and an escape hatch styled by the thing it escapes is not one. The bridge already
        // substitutes illegible ink, so this is not only about unreadable text — it is about a theme
        // that is perfectly readable and still makes the "off" affordance look inert.
        composable(Destination.Plugins.route) {
            pluginSectionTheme {
                PluginsScreen(
                    onBack = back,
                    onOpenPlugin = { id -> navController.push(Destination.PluginDetail.routeFor(id)) },
                    onOpenDiscover = { navController.push(Destination.Market.route) },
                    safetyTheme = houseTheme,
                )
            }
        }

        // Discover. House-themed like every safety surface, for the same reason the manager is: the
        // screen that installs or updates a plugin must not be painted by that plugin.
        composable(Destination.Market.route) {
            houseTheme {
                MarketScreen(
                    onBack = back,
                    onOpenPlugins = { navController.push(Destination.Plugins.route) },
                )
            }
        }

        // The Theme Library. House-themed like every safety surface: a broken theme must never be
        // able to make the screen that fixes it unreadable, and the previews draw their own nested
        // MaterialTheme rather than asking this screen to wear each one.
        composable(Destination.ThemeLibrary.route) {
            houseTheme {
                ThemeLibraryScreen(
                    onBack = back,
                    onOpenPlugins = { navController.push(Destination.Plugins.route) },
                )
            }
        }

        // `StringType` with no default, and no encoding in `routeFor`: a plugin id is validated against
        // the package grammar at install time (`TextSanitizer.validatePackageName`), so it cannot carry a
        // slash or a query character into the path. The screen handles an id that resolves to nothing,
        // which is what a stale back stack after an uninstall leaves behind.
        composable(
            route = Destination.PluginDetail.route,
            arguments = listOf(navArgument(Destination.ARG_PLUGIN_ID) { type = NavType.StringType }),
        ) {
            pluginSectionTheme {
                PluginDetailScreen(
                    onBack = back,
                    onOpenScreen = { pluginId, screenId ->
                        navController.push(Destination.PluginScreen.routeFor(pluginId, screenId))
                    },
                    onOpenAutomationHistory = { pluginId ->
                        navController.push(Destination.PluginAutomationHistory.routeFor(pluginId))
                    },
                    safetyTheme = houseTheme,
                )
            }
        }

        // The host's own record of automations that have run on the device, reachable from a plugin's
        // detail screen only while that plugin holds the automation-history read scope. It follows the
        // current theme like the rest of the plugin section; the entries themselves are GameCore's own
        // records and no plugin is handed any of them. The id is a validated package grammar that cannot
        // carry a slash; the route itself handles an id that resolves to nothing after a revoke.
        composable(
            route = Destination.PluginAutomationHistory.route,
            arguments = listOf(navArgument(Destination.ARG_PLUGIN_ID) { type = NavType.StringType }),
        ) {
            pluginSectionTheme {
                PluginAutomationHistoryRoute(onBack = back)
            }
        }

        // A plugin's own declarative screen is a full navigation destination, drawn under GameCore's
        // active theme so a plugin cannot restyle the chrome the user relies on while standing on its
        // content. It is also the one plugin route that does not take the section's typography override:
        // this is the plugin's own screen, so its theme's face wins. Two StringType args, no encoding —
        // both ids are validated grammars that cannot carry a slash. The route itself handles an id
        // that resolves to nothing (a stale back stack after a revoke).
        composable(
            route = Destination.PluginScreen.route,
            arguments = listOf(
                navArgument(Destination.ARG_PLUGIN_ID) { type = NavType.StringType },
                navArgument(Destination.ARG_SCREEN_ID) { type = NavType.StringType },
            ),
        ) {
            PluginScreenRoute(onBack = back)
        }

        composable(Destination.Overlay.route) {
            OverlayScreen(onBack = back, onNavigate = open)
        }

        composable(Destination.Motion.route) {
            MotionScreen(onBack = back)
        }

        composable(Destination.Touch.route) {
            TouchScreen(onBack = back)
        }

        composable(Destination.Controller.route) {
            ControllerScreen(onBack = back)
        }

        composable(Destination.Capability.route) {
            CapabilityScreen(onBack = back)
        }

        composable(Destination.QuickTrigger.route) {
            QuickTriggerScreen(onBack = back)
        }

        composable(Destination.QuickApps.route) {
            QuickAppsScreen(onBack = back)
        }

        composable(Destination.MacroEditor.route) {
            MacroEditorScreen(onBack = back)
        }

        composable(Destination.DockCustomization.route) {
            DockCustomizationScreen(onBack = back)
        }

        composable(Destination.BackupRestore.route) {
            BackupRestoreScreen(onBack = back)
        }

        composable(Destination.DashboardComposer.route) {
            DashboardComposerRoute(onBack = back)
        }

        composable(Destination.AppearanceSchedule.route) {
            AppearanceScheduleRoute(onBack = back)
        }

        composable(Destination.NeverClose.route) {
            NeverCloseScreen(onBack = back)
        }

        composable(Destination.GameStorage.route) {
            GameStorageScreen(onBack = back, onNavigate = open)
        }

        composable(
            route = Destination.ProfileEditor.route,
            arguments = listOf(
                navArgument(Destination.ARG_PACKAGE) { type = NavType.StringType },
                navArgument(Destination.ARG_SEED) {
                    type = NavType.BoolType
                    defaultValue = false
                },
            ),
        ) {
            ProfileEditorScreen(
                onBack = back,
                onNavigate = open,
                // The browser opens against the primary user; the profile screen threads only the package,
                // and the destination pins the user id (see [Destination.PRIMARY_USER]).
                onOpenConfigBrowser = { pkg ->
                    navController.push(Destination.ConfigBrowser.routeFor(pkg, Destination.PRIMARY_USER))
                },
            )
        }

        composable(
            route = Destination.HudEditor.route,
            arguments = listOf(navArgument(Destination.ARG_ID) { type = NavType.LongType }),
        ) {
            HudEditorScreen(onBack = back)
        }

        composable(
            route = Destination.SessionReport.route,
            arguments = listOf(navArgument(Destination.ARG_ID) { type = NavType.LongType }),
        ) {
            SessionReportScreen(onBack = back)
        }

        // The config-file browser and editor (spec §A3/§A7/§28). Both carry the same three arguments — the
        // package and user as path segments, the relative path as a query argument with an empty default so
        // the root resolves and a slash in a path cannot split the route — matching the keys the config
        // ViewModels read out of their own SavedStateHandle.
        composable(
            route = Destination.ConfigBrowser.route,
            arguments = listOf(
                navArgument(Destination.ARG_CFG_PACKAGE) { type = NavType.StringType },
                navArgument(Destination.ARG_CFG_USER) { type = NavType.IntType },
                navArgument(Destination.ARG_CFG_PATH) {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) {
            val browserViewModel = hiltViewModel<ConfigBrowserViewModel>()
            val browserState by browserViewModel.state.collectAsStateWithLifecycle()
            val navIntent by browserViewModel.nav.collectAsStateWithLifecycle()
            // The VM only names where a tap wants to go; this reads that and does the moving — a folder opens
            // another browser one level down, a file opens the editor — then clears it through onNavHandled so
            // the same intent cannot fire twice. Routing lives here, off a retained value read with the
            // lifecycle rather than a one-shot flow the VM pushed: that is the launch-intent pattern up in
            // GameCoreRoot, and it is what stops a tap from being lost in the gap before the host reads it.
            // The move is [pushUnguarded] because the app is moving itself a step removed from the tap, so the
            // settle guard [push] uses is the wrong tool here (§32) — the call the intent and wizard also make.
            LaunchedEffect(navIntent) {
                when (val intent = navIntent) {
                    null -> Unit
                    is ConfigBrowserNav.OpenDirectory -> {
                        navController.pushUnguarded(
                            Destination.ConfigBrowser.routeFor(
                                intent.packageName, intent.userId, intent.relativePath,
                            ),
                        )
                        browserViewModel.onNavHandled()
                    }
                    is ConfigBrowserNav.OpenFile -> {
                        navController.pushUnguarded(
                            Destination.ConfigEditor.routeFor(
                                intent.packageName, intent.userId, intent.relativePath,
                            ),
                        )
                        browserViewModel.onNavHandled()
                    }
                }
            }
            ConfigBrowserScreen(
                title = browserState.title,
                items = browserState.items,
                isLoading = browserState.isLoading,
                emptyMessage = browserState.emptyMessage,
                onOpen = { item -> browserViewModel.onOpen(item.relativePath) },
                onBack = back,
            )
        }

        composable(
            route = Destination.ConfigEditor.route,
            arguments = listOf(
                navArgument(Destination.ARG_CFG_PACKAGE) { type = NavType.StringType },
                navArgument(Destination.ARG_CFG_USER) { type = NavType.IntType },
                navArgument(Destination.ARG_CFG_PATH) {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) {
            val editorViewModel = hiltViewModel<ConfigEditorViewModel>()
            val editorState by editorViewModel.state.collectAsStateWithLifecycle()
            // Whether the diff is being confirmed and whether a checkpoint is being named are facts about
            // this view, not the document, so they live here and reset when the screen leaves. The notice,
            // the backup picker and the drift banner are the VM's, because they outlive a single tap.
            var confirmingSave by remember { mutableStateOf(false) }
            var namingCheckpoint by remember { mutableStateOf(false) }
            ConfigEditorScreen(
                fileName = editorState.fileName,
                text = editorState.text,
                onTextChange = editorViewModel::onTextChange,
                isDirty = editorState.isDirty,
                readOnly = editorState.readOnly,
                isLoading = editorState.isLoading,
                showDriftWarning = editorState.showDriftWarning,
                message = editorState.message,
                error = editorState.error,
                // Save never writes straight away: it raises the diff so the user sees exactly what the
                // whole-file replace will change before it commits.
                onSave = { confirmingSave = true },
                onRestore = editorViewModel::requestRestore,
                onCheckpoint = { namingCheckpoint = true },
                onDismissDriftWarning = editorViewModel::dismissDriftWarning,
                onMessageShown = editorViewModel::dismissMessage,
                onBack = back,
            )
            // The one-time §26 notice sits in front of the buffer until it is accepted. Backing out pops the
            // editor rather than only hiding the notice: the dialog's contract is that no edit follows a
            // dismiss, and leaving an editable buffer behind a dropped back would break exactly that.
            if (editorState.showEditNotice) {
                ConfigEditNoticeDialog(
                    onProceed = editorViewModel::proceedPastNotice,
                    onDismiss = back,
                )
            }
            if (confirmingSave) {
                // The diff is the textbook O(m·n) LCS over lines; recomputing it on every recomposition
                // while the dialog is up — any unrelated state change would force one — is wasted work on
                // the main thread. Key it on the two texts so it runs once per (baseline, text) pair; while
                // the dialog is open both are held still anyway, so in practice it computes exactly once.
                val diff = remember(editorState.baseline, editorState.text) {
                    LineDiff.diff(editorState.baseline, editorState.text)
                }
                ConfigDiffDialog(
                    result = diff,
                    onConfirm = {
                        confirmingSave = false
                        editorViewModel.save()
                    },
                    onDismiss = { confirmingSave = false },
                )
            }
            if (namingCheckpoint) {
                ConfigCheckpointDialog(
                    onConfirm = { label ->
                        namingCheckpoint = false
                        editorViewModel.checkpoint(label)
                    },
                    onDismiss = { namingCheckpoint = false },
                )
            }
            if (editorState.showBackupPicker) {
                ConfigBackupPickerDialog(
                    backups = editorState.backups,
                    onPick = { backup -> editorViewModel.restore(backup.id) },
                    onDismiss = editorViewModel::dismissBackupPicker,
                )
            }
        }

        // ------------------------------------------------------------------------------- Aim Lab
        //
        // §38's master switch, applied where it can actually disable something. With the setting off the
        // section's fifteen routes are never added to the graph, so there is nothing to land on: a saved
        // back-stack entry or a stale link naming one resolves to nothing and the user ends up on Home,
        // exactly as an unknown route already does. Guarding inside each screen instead would leave every
        // one of them reachable and allocated, which is hiding the UI rather than disabling the feature.
        //
        // The Aim Lab home screen is handed the route string itself rather than a `Destination`, because
        // the section names its own routes (`AimLabRoutes`) and a grid of thirteen cards would otherwise
        // need a second mapping from card to destination that could only ever disagree with the first.
        if (aimLabEnabled) {
            composable(Destination.AimLabHome.route) {
                // No back arrow: this is a tab now (§9), and the bar is underneath it. A header arrow on a
                // tab would offer a second, different way out of a screen the user did not arrive at from
                // anywhere in particular.
                AimLabHomeScreen(onOpen = { route -> navController.push(route) })
            }

            // Every training screen forces the user's Aim Lab orientation while it is on top and restores
            // the previous one on exit (§1); the HUD editor forces its own orientation while editing, so it
            // is not wrapped here. The rest of GameCore keeps whatever orientation it had.
            composable(Destination.AimLabFlick.route) {
                ApplyAimLabOrientation(aimLabOrientation); FlickScreen(onBack = back)
            }
            composable(Destination.AimLabTracking.route) {
                ApplyAimLabOrientation(aimLabOrientation); TrackingScreen(onBack = back)
            }
            composable(Destination.AimLabReaction.route) {
                ApplyAimLabOrientation(aimLabOrientation); ReactionScreen(onBack = back)
            }
            composable(Destination.AimLabGyro.route) {
                ApplyAimLabOrientation(aimLabOrientation); GyroScreen(onBack = back)
            }
            composable(Destination.AimLabRecoil.route) {
                ApplyAimLabOrientation(aimLabOrientation); RecoilScreen(onBack = back)
            }
            composable(Destination.AimLabMovement.route) {
                ApplyAimLabOrientation(aimLabOrientation); MovementScreen(onBack = back)
            }
            composable(Destination.AimLabPractice.route) {
                ApplyAimLabOrientation(aimLabOrientation); PracticeScreen(onBack = back)
            }

            composable(Destination.AimLabSensitivity.route) { SensitivityLabScreen(onBack = back) }
            composable(Destination.AimLabWeapon.route) { WeaponEditorScreen(onBack = back) }
            composable(Destination.AimLabControls.route) { ControlEditorScreen(onBack = back) }

            composable(Destination.AimLabStats.route) { StatisticsScreen(onBack = back) }

            // `onTrain` is left at its default, which is `onBack`: records is reached from the Aim Lab
            // home screen, so going back is going to the list of modes the user is being invited to run.
            composable(Destination.AimLabRecords.route) { RecordsScreen(onBack = back) }

            composable(Destination.AimLabHistory.route) {
                HistoryScreen(
                    onOpenSession = { id -> navController.push(Destination.AimLabResults.routeFor(id)) },
                    onBack = back,
                )
            }

            composable(
                route = Destination.AimLabResults.route,
                arguments = listOf(navArgument(Destination.ARG_ID) { type = NavType.LongType }),
            ) { entry ->
                // The ViewModel reads the same id out of its `SavedStateHandle`; this is the argument the
                // screen's own parameter takes, and the fallback is the sentinel rather than zero so that a
                // route somehow arriving without an id says "that session is not here" instead of opening
                // a report on whatever row id zero would match.
                ResultsScreen(
                    sessionId = entry.arguments?.getLong(Destination.ARG_ID) ?: ResultsState.MISSING_ID,
                    onBack = back,
                )
            }
        }
    }
}

/**
 * Whether the back stack has finished its last move.
 *
 * An entry reaches `RESUMED` only once the transition into it has settled, which makes this the cheapest
 * honest way to tell a second tap on a row from a request for a second destination. Without it, a double
 * tap on "Session history" pushes the same report twice and the first back press looks like it did
 * nothing, and a tap that lands mid-transition opens a screen the user cannot see they asked for.
 */
private fun NavHostController.isSettled(): Boolean =
    currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED

/**
 * Goes to one destination, with the rules that destination deserves.
 *
 * The five tabs replace each other: everything above Home is popped, the outgoing tab's scroll position
 * is saved and the incoming one's restored, and Home is left underneath so the system back gesture from
 * any tab lands where a launch does. Home is reused rather than stacked on itself.
 *
 * Everything else is pushed, because it was opened *from* somewhere and the back arrow in its header has
 * to have somewhere to return to. That is also why a tab tapped from a detail screen still pops it: the
 * user asked for the HUD list, not for the HUD list on top of a half-edited profile.
 */
private fun NavHostController.open(destination: Destination) {
    if (destination !is Destination.Top) {
        push(destination.route)
        return
    }
    if (!isSettled()) return
    navigate(destination.route) {
        popUpTo(Destination.Home.route) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Pushes one route, id and all, encoded by the [Destination] that owns the encoding. */
private fun NavHostController.push(route: String) {
    if (!isSettled()) return
    navigate(route) { launchSingleTop = true }
}

/**
 * Pushes one route without the settle guard the taps use, for a move the app makes itself.
 *
 * The route-string sibling of [openUnguarded], for the same reason. The config browser holds a tapped row's
 * destination as a retained value and the host navigates here when it reads one — a step removed from the tap,
 * not the tap itself. [isSettled] is there to tell a second tap from a second destination, which this is not:
 * the value is consumed the moment it is acted on, and `launchSingleTop` covers the only duplicate a fast
 * double tap could produce. Going through the guarded [push] instead would let the guard drop the move on the
 * same cold-start and graph-rebuild edges [openUnguarded] guards against, silently forgetting the screen the
 * user asked for — the §32 failure.
 */
private fun NavHostController.pushUnguarded(route: String) {
    navigate(route) { launchSingleTop = true }
}

/**
 * Goes to one screen without the settle guard the taps use.
 *
 * Both callers are the app moving itself rather than answering a tap, and [isSettled] is there to tell a
 * second tap from a second destination. On a cold start an intent's request arrives before Home has
 * finished its cross-fade, and a graph rebuilt under the Aim Lab switch has just reset the back stack — in
 * either case the guard would drop the move and the screen the user is owed would be silently forgotten,
 * which is the §32 failure. `launchSingleTop` covers the only duplicate either can produce, which is the
 * same screen asked for twice while it is already on top.
 */
private fun NavHostController.openUnguarded(destination: Destination) {
    navigate(destination.route) { launchSingleTop = true }
}

/**
 * The back arrow in a screen header.
 *
 * Guarded like the rest, for the same reason: two quick taps would otherwise pop twice and take the user
 * a screen further back than they pressed for. Nothing calls this from a tab, so there is no stack for it
 * to empty and no blank window at the end of one.
 */
private fun NavHostController.back() {
    if (!isSettled()) return
    popBackStack()
}

/**
 * Opens one route named by [com.gamecore.ui.search.SearchScreen].
 *
 * Search keeps its index deliberately free of navigation policy: it hands back a route string, and this
 * is the one place that knows what each kind of route means. The rules are the app's existing ones,
 * reused rather than re-decided —
 *
 *  - a tab route goes through [open], so the bar and the back stack treat a search tap exactly like the
 *    tab it names;
 *  - an Aim Lab route lands on [AimLabRoutes.HOME], the section's front door, because the section names
 *    its own routes and the search index outlives the Aim Lab switch. With the section off, that route is
 *    not in the graph at all, so the tap goes to the Settings screen that owns the switch instead of
 *    throwing on an unknown destination;
 *  - an argument-carrying route in the index is a template (a plugin id, a config path), and opening the
 *    template itself would match nothing. Each resolves to the list that can supply its argument;
 *  - everything else is a flat, registered destination and is pushed like any other row.
 */
private fun NavHostController.openSearchResult(
    route: String,
    open: (Destination) -> Unit,
    aimLabEnabled: Boolean,
) {
    val aimLabRoute = route == AimLabRoutes.HOME ||
        route in AimLabRoutes.flatRoutes ||
        route.startsWith("${AimLabRoutes.RESULTS}/")
    if (aimLabRoute) {
        if (aimLabEnabled) push(AimLabRoutes.HOME) else open(Destination.Settings)
        return
    }

    val tab = Destination.top.firstOrNull { it.route == route }
    if (tab != null) {
        open(tab)
        return
    }

    val parent = when (route) {
        Destination.ConfigBrowser.route,
        Destination.ConfigEditor.route,
        Destination.ProfileEditor.route -> Destination.Games

        Destination.PluginDetail.route,
        Destination.PluginScreen.route,
        Destination.PluginAutomationHistory.route -> Destination.Plugins

        Destination.HudEditor.route -> Destination.Hud
        Destination.SessionReport.route -> Destination.Sessions
        Destination.ActionsEditor.route,
        Destination.ActionsMonitor.route,
        Destination.ActionsTriggers.route,
        Destination.ActionsDiagnostics.route -> Destination.Actions
        else -> null
    }
    if (parent != null) {
        open(parent)
        return
    }

    push(route)
}

/** The bar's rise and the fade-through between screens: short enough to read as a response (§27). */
private const val BAR_IN_MILLIS = 220
private const val BAR_OUT_MILLIS = 140
private const val SCREEN_IN_MILLIS = 200
private const val SCREEN_OUT_MILLIS = 160

/** The one-shot specular sweep across the dock when the selected tab changes. */
private const val DOCK_SHEEN_MILLIS = 520
private const val DOCK_SHEEN_ALPHA = 0.16f

/**
 * The startup cover's fade-out. Long enough to feel like a reveal, short enough that it never delays
 * the first tap: the Home content underneath is already composed while this runs.
 */
private const val STARTUP_MASK_OUT_MILLIS = 340

/** The gap under the plate, above the navigation bar. `ScreenBottomPadding` is sized to clear both. */
private val BarMargin = 12.dp
