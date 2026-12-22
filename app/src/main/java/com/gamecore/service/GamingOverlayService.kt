package com.gamecore.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.PowerManager
import android.os.SystemClock
import android.widget.Toast
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.gamecore.MainActivity
import com.gamecore.R
import com.gamecore.actions.ActionsController
import com.gamecore.actions.overlay.ActionsOverlay
import com.gamecore.core.common.AccessLevel
import com.gamecore.core.common.Formatters
import com.gamecore.core.common.NotificationChannels
import com.gamecore.core.common.Observed
import com.gamecore.core.common.shortUnavailabilityText
import com.gamecore.core.common.unavailabilityText
import com.gamecore.core.common.valueOrNull
import com.gamecore.core.model.AccentChoice
import com.gamecore.core.model.AppSettings
import com.gamecore.core.model.AspectChoice
import com.gamecore.core.model.CROSSHAIR_COLOURS
import com.gamecore.core.model.CrosshairDesign
import com.gamecore.core.model.CrosshairPreset
import com.gamecore.core.model.DisplaySizeState
import com.gamecore.core.model.DockActionId
import com.gamecore.core.model.DockActionKind
import com.gamecore.core.model.DockActions
import com.gamecore.core.model.DockConfig
import com.gamecore.core.model.FloatingButtonConfig
import com.gamecore.core.model.FractionPoint
import com.gamecore.core.model.GameProfile
import com.gamecore.core.model.HudLayout
import com.gamecore.core.model.HudStat
import com.gamecore.core.model.HuntFilter
import com.gamecore.core.model.OverlayConfig
import com.gamecore.core.model.OverlayRequest
import com.gamecore.core.model.OverlayStatus
import com.gamecore.core.model.PanelLayoutStyle
import com.gamecore.core.model.ThermalClassifier
import com.gamecore.core.model.TurboGaugeChoice
import com.gamecore.core.model.VolumeTriggerBinding
import com.gamecore.core.model.VolumeTriggerButton
import com.gamecore.core.model.VolumeTriggerConfig
import com.gamecore.core.model.WheelButtonConfig
import com.gamecore.core.model.WheelOperatingMode
import com.gamecore.core.model.WheelProfile
import com.gamecore.core.overlay.WheelPowerButton
import com.gamecore.core.overlay.WheelQuickPanel
import com.gamecore.core.overlay.WheelStick
import com.gamecore.core.overlay.ApplyDiff
import com.gamecore.core.overlay.CrosshairOverlay
import com.gamecore.core.overlay.DockAction
import com.gamecore.core.overlay.DockPanel
import com.gamecore.core.overlay.DockRoute
import com.gamecore.core.overlay.DockScreen
import com.gamecore.core.overlay.DockSignals
import com.gamecore.core.overlay.DockToggle
import com.gamecore.core.overlay.DockUnavailableReason
import com.gamecore.core.overlay.FloatingDock
import com.gamecore.core.overlay.FloatingGameButton
import com.gamecore.core.overlay.HeldRow
import com.gamecore.core.overlay.HudOverlay
import com.gamecore.core.overlay.HuntOverlay
import com.gamecore.core.overlay.InstantReplaySavePill
import com.gamecore.core.overlay.LayoutPicker
import com.gamecore.core.overlay.LAYOUT_PICKER_WIDTH_DP
import com.gamecore.core.overlay.Macro
import com.gamecore.core.overlay.MacroBehavior
import com.gamecore.core.overlay.MacroChip
import com.gamecore.core.overlay.MacroCodec
import com.gamecore.core.overlay.MagnifierOverlay
import com.gamecore.core.overlay.ScoutOverlay
import com.gamecore.core.overlay.ScreenReadCalibrationOverlay
import com.gamecore.core.overlay.WheelOverlay
import com.gamecore.core.overlay.OverlayAction
import com.gamecore.core.overlay.OverlayControlPanel
import com.gamecore.core.overlay.OverlayCrosshair
import com.gamecore.core.overlay.OverlayFrame
import com.gamecore.core.overlay.OverlayLevel
import com.gamecore.core.overlay.OverlayLevelState
import com.gamecore.core.overlay.OverlayPanelState
import com.gamecore.core.overlay.OverlayPalette
import com.gamecore.core.overlay.OverlayPlacement
import com.gamecore.core.overlay.AspectChips
import com.gamecore.core.overlay.CrosshairChips
import com.gamecore.core.overlay.FullPanel
import com.gamecore.core.overlay.HoldToConfirm
import com.gamecore.core.overlay.OverlayPreset
import com.gamecore.core.overlay.OverlaySamplingGate
import com.gamecore.core.overlay.OverlaySlider
import com.gamecore.core.overlay.OverlaySlot
import com.gamecore.core.overlay.OverlayToggle
import com.gamecore.core.overlay.PanelControl
import com.gamecore.core.overlay.PanelTab
import com.gamecore.core.overlay.PresetChips
import com.gamecore.core.overlay.RateChips
import com.gamecore.core.overlay.ResolutionScaleNote
import com.gamecore.core.overlay.OverlaySplitPanel
import com.gamecore.core.overlay.OverlayViewHost
import com.gamecore.core.overlay.OverlayWindowSpec
import com.gamecore.core.overlay.OverlayWindows
import com.gamecore.core.overlay.PerformancePill
import com.gamecore.core.overlay.PositionFraction
import com.gamecore.core.overlay.QuickSheet
import com.gamecore.core.overlay.QuickSheetAutoClose
import com.gamecore.core.overlay.QuickSheetPins
import com.gamecore.core.overlay.QuickSheetSide
import com.gamecore.core.overlay.QuickToggle
import com.gamecore.core.overlay.QuickToggleState
import com.gamecore.core.overlay.ThermalDot
import com.gamecore.core.overlay.TriggerPointMarker
import com.gamecore.core.overlay.TriggerPointPlacement
import com.gamecore.core.overlay.TurboDeckPanel
import com.gamecore.core.overlay.TurboWingsPanel
import com.gamecore.core.overlay.isGatedByQuickActions
import com.gamecore.core.overlay.nextDockRate
import com.gamecore.core.overlay.route
import com.gamecore.core.overlay.toOverlayAction
import com.gamecore.core.overlay.refreshRateFeedback
import com.gamecore.core.overlay.thermalDot
import com.gamecore.core.overlay.unavailableReason
import com.gamecore.core.permissions.PermissionChecker
import com.gamecore.core.plugin.ActiveOverlayModule
import com.gamecore.core.plugin.PluginRegistry
import com.gamecore.core.plugin.overlay.ModuleStat
import com.gamecore.core.sensors.MotionFrame
import com.gamecore.core.sensors.MotionReading
import com.gamecore.core.sensors.MotionReadingReader
import com.gamecore.core.sensors.MotionSampler
import com.gamecore.core.screenread.CounterSetup
import com.gamecore.core.screenread.ScreenReadCalibration
import com.gamecore.core.screenread.ScreenReadCalibrationState
import com.gamecore.core.system.AudioControls
import com.gamecore.core.system.ControlOutcome
import com.gamecore.core.system.DisplayControls
import com.gamecore.core.system.DisplayReader
import com.gamecore.core.system.RefreshRateController
import com.gamecore.core.system.ScreenCaptureController
import com.gamecore.core.system.ScreenRotation
import com.gamecore.core.system.TorchControls
import com.gamecore.core.wheel.InjectionBackendStatus
import com.gamecore.core.wheel.InjectionState
import com.gamecore.core.wheel.WheelController
import com.gamecore.core.wheel.WheelRuntimeState
import com.gamecore.data.preferences.SecurePreferenceStore
import com.gamecore.data.repository.ColorPresetRepository
import com.gamecore.data.repository.CrosshairRepository
import com.gamecore.data.repository.GameProfileRepository
import com.gamecore.data.repository.HudLayoutRepository
import com.gamecore.data.repository.ScreenReadRepository
import com.gamecore.domain.color.ColorApplyResult
import com.gamecore.domain.color.ColorCorrectionController
import com.gamecore.domain.display.DisplaySizeController
import com.gamecore.domain.gaming.GamingCoordinator
import com.gamecore.domain.gaming.replay.StorageVerdict
import com.gamecore.domain.gaming.replay.replayChip
import com.gamecore.domain.media.MediaCommand
import com.gamecore.domain.media.MediaSessionReader
import com.gamecore.domain.media.NowPlaying
import com.gamecore.domain.monitoring.HudStatReader
import com.gamecore.domain.monitoring.PerformanceMonitor
import com.gamecore.domain.monitoring.StatReading
import com.gamecore.domain.overlay.OverlayController
import com.gamecore.domain.overlay.QuickApp
import com.gamecore.domain.overlay.QuickAppLauncher
import com.gamecore.domain.overlay.QuickLaunchOutcome
import com.gamecore.ui.capture.CaptureConsentActivity
import com.gamecore.ui.Destination
import com.gamecore.ui.components.InstantReplayChip
import com.gamecore.ui.plugins.render.PluginNodeTree
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import javax.inject.Inject

/**
 * The service that owns every overlay window.
 *
 * It is a renderer and nothing else. [OverlayController.desired] says which of the five windows should
 * be up; this puts them up, reports back what it managed, and stops itself when the answer is none.
 * Keeping the decision outside means the crosshair editor, the settings screens and a game profile all
 * change the overlay the same way, and none of them holds a `WindowManager`.
 *
 * `specialUse` is the foreground service type, declared here and in the manifest with a justification.
 * Android 14 has no type for "draws over other apps"; `specialUse` is what the platform documents for
 * exactly that case. The notification names what is on screen rather than saying "service running",
 * because it is the only handle the user has on a window they may not recognise.
 *
 * Two performance rules the class is built around:
 *
 *  - **The sampler runs only when something reads it.** [PerformanceMonitor.snapshots] publishes through
 *    `WhileSubscribed`, so subscribing is what starts the shared sampling loop. This subscribes when the
 *    pill, the HUD or the panel is up and not otherwise — a floating button on its own costs nothing.
 *  - **Windows are moved, never re-added.** `updateViewLayout` keeps the composition; removing and
 *    re-adding a `ComposeView` restarts it, which during a drag is a flicker per frame.
 *
 * Actions from the control panel are executed here through the same `core.system` controllers the rest
 * of the app uses, and a [ControlOutcome] that is not applied becomes a toast naming the reason. §32's
 * "no button that does nothing" is enforced twice over: an action the device cannot perform is greyed
 * with its reason before it is tapped, and one that fails anyway says so.
 */
@AndroidEntryPoint
class GamingOverlayService : GameCoreService() {

    @Inject lateinit var preferences: SecurePreferenceStore

    @Inject lateinit var permissions: PermissionChecker

    @Inject lateinit var overlays: OverlayController

    @Inject lateinit var monitor: PerformanceMonitor

    /** The gyroscope/accelerometer sampler behind the two `motion`-scoped overlay stats. */
    @Inject lateinit var motionSampler: MotionSampler

    @Inject lateinit var coordinator: GamingCoordinator

    @Inject lateinit var crosshairs: CrosshairRepository

    @Inject lateinit var hudLayouts: HudLayoutRepository

    /** The per-game screen-read calibrations; the only place the overlay layer reads or writes one. */
    @Inject lateinit var screenReads: ScreenReadRepository

    /**
     * The profile table, read for one question only: does the game in front have a volume trigger on it
     * (§3.7.1, feature 5)?
     *
     * The dock's TRIGGER POINT control places the point a profile's volume trigger fires at, so it has
     * nothing to place until such a trigger exists — and the service has no other way to find out, because
     * a trigger is a field on [GameProfile] rather than anything the overlay layer holds. One injection and
     * not three: the obvious alternative is to ask [com.gamecore.domain.trigger.QuickTriggerCoordinator]
     * whether the trigger is armed, but armed answers "can this fire right now", which also depends on the
     * accessibility service and on GameCore being in front, and a dock chip dimmed for *those* reasons would
     * be telling the user to go and grant something that has no bearing on placing a point. The honest gate
     * is the configuration, not the readiness of the mechanism that consumes it.
     *
     * Also the writer for a placed point: [persistTriggerPoint] reads the profile back, copies the new point
     * onto its trigger and saves, because no "save a placed point onto a profile" helper exists anywhere —
     * the in-app editor drafts the whole profile in memory and persists it on save, which an overlay with no
     * draft to hold cannot do.
     */
    @Inject lateinit var profiles: GameProfileRepository

    @Inject lateinit var audio: AudioControls

    @Inject lateinit var displayControls: DisplayControls

    @Inject lateinit var displayReader: DisplayReader

    @Inject lateinit var displaySize: DisplaySizeController

    /**
     * The same controller the profile applier and the performance screen use, injected rather than
     * reimplemented: writing `peak_refresh_rate` from here would be a second path to the same two keys, with
     * its own idea of whether the write took. The verification in [RefreshRateController] is most of what
     * that class is, and it is exactly the part a panel over a running game must not skip.
     */
    @Inject lateinit var refreshRate: RefreshRateController

    @Inject lateinit var torch: TorchControls

    @Inject lateinit var capture: ScreenCaptureController

    @Inject lateinit var colour: ColorCorrectionController

    @Inject lateinit var colorPresets: ColorPresetRepository

    /**
     * The media strip's only dependency, and the only class in the app that touches a media session.
     *
     * Injected here rather than reached through a controller in the domain layer, because unlike every
     * other control on this panel there is nothing to coordinate: no setting is written, no state is
     * restored at the end of a session, and no profile can configure it. The panel reads a session and
     * forwards three commands to whichever app owns it.
     */
    @Inject lateinit var media: MediaSessionReader

    /**
     * The quick-launch row's only dependency: package names in, icons out, and one launch intent.
     *
     * Injected for the same reason [media] is — there is nothing to coordinate. No setting is written by
     * a tap, no state is restored at the end of a session, and no profile configures it. It resolves
     * what the user chose in settings and starts whatever they tapped, with a plain launch intent and
     * no elevated shell of any kind.
     */
    @Inject lateinit var quickAppLauncher: QuickAppLauncher

    /**
     * The installed-plugin registry, read for one thing only: the list of overlay modules the user has
     * allowed on screen right now.
     *
     * The *interface* is injected, not the implementation, and that is the security boundary rather than
     * a style preference. Through this type the service can enumerate plugins and read their resolved
     * content; it cannot obtain a plugin's raw bytes, write a grant, or reach an elevated shell. The
     * registry has already applied every filter that could make a module not allowed — the kill switch,
     * the plugin's own state, the overlay permission, the data scopes behind each figure — so there is no
     * decision left here to get wrong, and no question this service asks a plugin. It reads a list.
     *
     * Nothing else in this file branches on a plugin id. [showPluginModules] draws whatever the list
     * holds, which is what keeps a plugin from ever needing a line of code in a 4000-line service.
     */
    @Inject lateinit var pluginRegistry: PluginRegistry

    /**
     * The High Sensitivity Wheel's runtime owner.
     *
     * The service draws the wheel and hands it raw pointer samples; the controller owns the mode, the
     * profile maths and the privileged binder. Injecting it rather than keeping a second copy here is what
     * makes the floating handle, the settings screen and the overlay agree about whether injection is on.
     */
    @Inject lateinit var wheel: WheelController

    /**
     * The Actions recorder/playback orchestrator.
     *
     * Injected rather than constructed here because its state must outlive this service: a recording
     * started over a game continues when the overlay is torn down and rebuilt, and the app screen reads
     * the same controller. The service supplies the foreground game and the windows; it does not own the
     * session.
     */
    @Inject lateinit var actions: ActionsController

    /**
     * The Actions trigger and status windows.
     *
     * Null until [onCreate] has built the window manager, and null again after [onDestroy] detaches it.
     * Kept as a field rather than created per reconcile because it holds the record of which trigger is
     * drawn in which slot.
     */
    private var actionsOverlay: ActionsOverlay? = null

    override val notificationId: Int = NotificationChannels.ID_OVERLAY

    override val serviceType: Int = TYPE_SPECIAL_USE

    /** One host for all five windows; see [OverlayViewHost] for why it is not one per window. */
    private val host = OverlayViewHost()

    private var windows: OverlayWindows? = null

    /**
     * The game the user asked to calibrate, while the consent sheet is (or may still be) up.
     *
     * Held here rather than in the window because there is no window yet: the layer can only open after a
     * projection exists, so the request has to survive the round trip through the consent Activity. The
     * timestamp lets a declined prompt expire instead of opening the layer minutes later when some other
     * feature happens to grant a projection.
     */
    private var pendingScreenReadPackage: String? = null

    private var pendingScreenReadAtMillis: Long = 0L

    /** The game the calibration window currently belongs to, or null when it is not up. */
    private var screenReadCalibrationPackage: String? = null

    /** What that game had saved before this pass, so the surface can prefill and offer Forget. */
    private var screenReadCalibrationInitial: ScreenReadCalibration? = null

    /** The setup the user just sent to be learned, kept to redraw the result after the window was hidden. */
    private var screenReadSetupInFlight: CounterSetup? = null

    /**
     * The live reading a recalibration interrupted, so cancelling puts it back.
     *
     * Opening the surface has to stop the sampler: the layer covers the counters with a scrim and two
     * boxes, and reading through it would read the overlay's own pixels. Stopping there must not also
     * throw away a reading the user already had — cancelling a recalibration should leave the game as it
     * was, not turn the feature off.
     */
    private var screenReadResumeCalibration: ScreenReadCalibration? = null

    /**
     * Which plugin module is currently drawn in each plugin slot.
     *
     * Exists to keep [showPluginModules] from rebuilding a window that has not changed. `reconcile()`
     * runs on every drag frame of the pill, and [OverlayWindows.show] replaces rather than refuses — so
     * without this, dragging the pill would re-attach every plugin module once per frame, restarting
     * each one's composition. That is the same flash the [OverlayWindows.move] KDoc warns about, and the
     * reason [showPill] guards itself the same way.
     *
     * Compared with `==` rather than by id: [ActiveOverlayModule] is a data class over a tree of data
     * classes, so a plugin whose content changed is a different value and is redrawn, while an unchanged
     * one is merely moved. An id alone would hold a stale tree on screen after a plugin was updated in
     * place.
     *
     * Not authoritative on its own, which is why the guard also asks [OverlayWindows.isVisible]. This map
     * records what was *put* in a slot; the manager knows what is in one. A [OverlayWindows.hideAll] —
     * the screen locking, a session ending — empties the manager without touching this, and the two
     * together mean the next reconcile re-adds the window instead of moving one that is gone.
     */
    private val liveModules = mutableMapOf<OverlaySlot, ActiveOverlayModule>()

    private val pillReadings = MutableStateFlow<List<StatReading>>(emptyList())

    /**
     * The two 3D gauge readings of the turbo panel, keyed by the user's gauge choice.
     *
     * A separate flow rather than extra entries in [pillReadings], because the pill draws whatever that
     * list holds — adding a gauge's stat there would quietly add a number to the pill the user did not
     * choose. Sampled from the same snapshot and on the same tick, and kept to the two chosen readings
     * so a gauge switch costs one stat lookup, not a second monitor.
     */
    private val turboReadings = MutableStateFlow<Map<TurboGaugeChoice, StatReading>>(emptyMap())

    private val hudReadings = MutableStateFlow<Map<HudStat, StatReading>>(emptyMap())

    /**
     * The latest motion frame behind the `motion`-scoped overlay stats, or [MotionFrame.EMPTY] when
     * no module on screen draws one. Fed by [streamMotion] under the same visibility gate as the stat
     * feed, and read by [pluginStatValue] through [MotionReadingReader].
     */
    private val motionFrame = MutableStateFlow(MotionFrame.EMPTY)

    /**
     * The thermal dot the floating button shows (spec §2), classified through the shared [ThermalClassifier]
     * so the button, the pill's thermal stat and the dashboard can never disagree about how hot is hot.
     *
     * It reflects heat only while the sampler is running — the same subscription that feeds the pill and HUD
     * ([streamReadings]) — and returns to [ThermalDot.NONE] the moment sampling stops. A button on screen by
     * itself does not spin the sampler up, so a bare button stays exactly as quiet as it is today; whether it
     * *should* keep the sampler alive is a performance-profile call left to a later step.
     */
    private val buttonThermalDot = MutableStateFlow(ThermalDot.NONE)

    private val crosshairPreset = MutableStateFlow<CrosshairPreset?>(null)

    private val hudLayout = MutableStateFlow<HudLayout?>(null)

    private val panel = MutableStateFlow(OverlayPanelState.EMPTY)

    /**
     * What is playing, for the panel's media strip.
     *
     * Its own flow rather than a field of [OverlayPanelState], for two reasons that both matter. It
     * carries a [android.graphics.Bitmap], and that class has no business inside a state object the
     * rest of the panel is rebuilt from on every tick of [runPanel] — copying a state holding a bitmap
     * five times a second is a copy nobody asked for. And it updates on the session's schedule, not on
     * the panel's: a track change arrives when the app changes the track, and folding it into the tick
     * would mean the title lagged the music by up to a full interval for no gain.
     *
     * Reset to [NowPlaying.Silent] on close rather than left holding the last track, so the strip cannot
     * flash stale metadata in the moment between a panel opening and its first read landing.
     */
    private val nowPlaying = MutableStateFlow<NowPlaying>(NowPlaying.Silent)

    /**
     * The quick-launch row, for the same two reasons [nowPlaying] is its own flow.
     *
     * It carries bitmaps, which have no business in a state object [runPanel] rebuilds five times a
     * second; and it changes on the settings' schedule rather than the panel's, so folding it into the
     * tick would resolve six icons from `PackageManager` every interval to answer a question whose
     * answer almost never changes.
     *
     * Empty when the feature is off, which is the single place that decision is made — see
     * [startPanelWatch]. The row composable draws nothing for an empty list, so "off", "on with nothing
     * chosen" and "the packages were all uninstalled" converge on the same honest outcome: no row.
     */
    private val quickApps = MutableStateFlow<List<QuickApp>>(emptyList())

    /**
     * Reasons learned from an action that was actually tried and refused.
     *
     * A capability like "can this device write `user_rotation`" cannot be answered honestly without
     * trying: the write goes through the elevated shell when there is one, so checking `WRITE_SETTINGS`
     * alone would grey out a button that works fine under Shizuku. So the first attempt is allowed, its
     * [ControlOutcome] becomes a toast, and if the reason was structural — an access that is missing, or
     * hardware that is absent — it is remembered here and the button is greyed with it from then on.
     * Cleared whenever the panel is opened, because by then the user may have granted the access.
     *
     * A flow rather than the plain map it used to be, because §3.7.1's dock reads it from a composable
     * ([DockPanelContent]) instead of through a probe. The full control panel folds this map into
     * [panel]'s state inside [probePanel] and so recomposes on the probe's next tick; the dock has no
     * probe — that is its whole premise, a handful of controls drawn over a running match without the
     * panel's suspend round trips — so a `mutableMapOf` written by [onAction] would update the memory and
     * leave the chip on screen undimmed until something unrelated recomposed it. The map inside stays
     * immutable and is replaced wholesale, which is what makes the flow emit at all.
     */
    private val denied = MutableStateFlow<Map<OverlayAction, String>>(emptyMap())

    /**
     * The same memory for the two sliders.
     *
     * Volume is the case that makes it necessary. `setStreamVolume` throws while Do Not Disturb is
     * silencing the device, and the state that would have predicted it — [AudioControls.doNotDisturbState]
     * — is itself unreadable without notification-policy access, which is exactly the situation in which
     * the throw happens. So the first drag is allowed to try, and its refusal is what dims the slider.
     */
    private val deniedLevels = mutableMapOf<OverlayLevel, String>()

    private val panelOpen = MutableStateFlow(false)

    /**
     * Whether the dock's control panel is expanded — the dock's equivalent of [panelOpen].
     *
     * Owned here, not by [com.gamecore.core.overlay.FloatingDock]: the handle only reports taps, and the
     * service decides whether a tap opens or closes the panel window, exactly as the floating button's tap
     * routes through [toggleQuickSheet]. Reset to false whenever the dock comes down, so a re-shown dock
     * always starts collapsed.
     */
    private val dockOpen = MutableStateFlow(false)

    /**
     * The panel width, in dp, the open dock panel was added at — the dock's [panelLayoutShown] (§3.7.1,
     * feature 4).
     *
     * Needed because [openDockPanel] latches the width into the window's own `LayoutParams`, and the plate
     * inside fills that window rather than sizing itself. So the slider on the dock customisation screen
     * writes a new width, [observe]'s `dock` collector reconciles, and nothing on screen moves: the panel is
     * still the window it was added as. Remembering what it was added at is what lets [syncDockPanelWidth]
     * tell a real change from a reconcile fired by one of the dozen other things in [DockConfig] — a drag of
     * the handle rewrites its x and y on every frame the finger moves, and rebuilding the panel on each of
     * those would be a window torn down and re-added dozens of times a second.
     *
     * Zero while the panel is closed, which is not a width any [DockConfig] can hold ([DockConfig.normalised]
     * floors it at 144), so the first open after a close always counts as a change.
     */
    private var dockPanelWidthShown: Int = 0

    /**
     * The display's selectable refresh rates, read once, or null while nothing has looked (§3.7.1, feature 5).
     *
     * Three states, and the third is why this is a nullable [Observed] rather than an [Observed] seeded with
     * a failure. `Observed` can say "here is the list" and "here is why there is no list"; it has no way to
     * say "nobody has asked yet", and conflating that with a failure is precisely the lie the dock must not
     * tell. [DisplayReader.supportedRates] is suspend, the dock draws without a probe, and so for the first
     * moments of a dock panel's life the honest answer to "how many rates can I offer" is *I have not looked* —
     * which maps to [DockUnavailableReason.RATES_NOT_READ_YET] and the "Checking refresh rates…" sentence, not
     * to "this panel runs at one rate only".
     *
     * Filled by a one-shot read in [observe] rather than re-read per dock open: a display's mode list does not
     * change while the device is awake, and [probePanel] already pays this cost on the full panel's schedule.
     */
    private val dockRates = MutableStateFlow<Observed<List<Float>>?>(null)

    /**
     * The profile of the game currently being tracked, or null when there is none (§3.7.1, feature 5).
     *
     * Kept as a field rather than collected inside the composable because the dock panel is a window that
     * comes and goes dozens of times a session and a database observation per open would be a new query each
     * time. Null covers both honest shapes of nothing — no game in front, and a game in front with no profile
     * saved for it — which the dock's reason sentence then separates, because "no game is being tracked" and
     * "this game has no trigger yet" send the user to two different places.
     */
    private val frontProfile = MutableStateFlow<GameProfile?>(null)

    /**
     * How many HUD layouts are saved, or null before the first emission (§3.7.1, feature 5).
     *
     * A count and not the layouts themselves, because the only question the dock asks is whether there is
     * anything to show — and holding the list here would be a second copy of what [HudLayoutRepository]
     * already owns.
     *
     * This exists rather than reusing [hudLayout], which looks like the obvious source and is the wrong one:
     * [resolveHud] publishes null into it whenever the HUD is *not* currently requested, so a dock that read
     * it would dim its HUD control in exactly the state the user is trying to leave — HUD off, about to switch
     * it on. [probePanel] does not have this bug because it asks the repository directly
     * (`hudLayouts.layouts.first().isEmpty()`); this field is that same question, pushed rather than pulled so
     * a composable can see it. Null is treated permissively — an unknown count must not dim a control.
     */
    private val savedHudLayouts = MutableStateFlow<Int?>(null)

    /**
     * Whether the display is on — the third term of the sampling gate in [streamReadings].
     *
     * Seeded optimistically to `true` and corrected from [PowerManager] the moment there is a context to
     * ask (see [watchScreenState]); a field initialiser runs before the service is attached, so the real
     * answer cannot be read here. Optimistic is right for the frame it lasts, because the overlay is put
     * up by a user action and the screen is therefore on — a `false` seed would blank the pill for one
     * tick on every single start.
     */
    private val screenInteractive = MutableStateFlow(true)

    /**
     * The listener that keeps [screenInteractive] honest, held so it can be released in [onDestroy].
     *
     * Null when registration was refused, which is why every use is null-checked rather than asserted.
     */
    private var screenReceiver: BroadcastReceiver? = null

    /**
     * Whether the quick sheet (§4) is on screen. Its own flag, not a mode of [panelOpen], because the two
     * are separate windows in separate slots: a tap opens the sheet, a double tap (or the sheet's "More")
     * opens the full panel, and the probe that fills [panel] has to run whenever *either* is up.
     */
    private val quickSheetOpen = MutableStateFlow(false)

    /**
     * Whether the in-game layout picker is on screen.
     *
     * Its own flag for [quickSheetOpen]'s reason: it is a separate window in a separate slot, and the
     * picker has no watch — every value it draws comes from the live preference flow collected inside
     * the window. Kept so the button can read itself as expanded while the picker hangs off it, and so
     * [closePanel]'s siblings can tear it down without asking the window manager what is up.
     */
    private val layoutPickerOpen = MutableStateFlow(false)

    /**
     * The sheet's watch, the sibling of [panelJob].
     *
     * The sheet draws the same [panel] state the full panel does — its toggles, its two sliders and its
     * clock all read from it — so it needs its own probe-and-tick running while it is open, for the reason
     * [openQuickSheet] gives: [panel] is empty unless something is filling it, and a sheet opened on its
     * own (the common single-tap path, with the full panel never touched) would otherwise show every
     * toggle off and both sliders dead. Cancelled in [closeQuickSheet], the one place the sheet comes down.
     */
    private var quickSheetJob: Job? = null

    /**
     * When the sheet was last touched, on [android.os.SystemClock.elapsedRealtime]'s monotonic clock, for
     * the auto-close of §4. Fed to [QuickSheetAutoClose]; every toggle tap and slider move pushes it
     * forward, and the watch loop closes the sheet once it is [QuickSheetAutoClose.idleAfterMillis] stale.
     *
     * `elapsedRealtime` and not `currentTimeMillis` for the reason the whole idle machine is arithmetic
     * rather than a `postDelayed`: it cannot run backwards when the wall clock is corrected mid-session,
     * so a clock change can never leave the sheet stuck open or snap it shut a beat early.
     */
    private var lastQuickInteraction: Long = 0L

    /**
     * The pending "commit this slider" per level, so a drag on the sheet writes the device once it settles
     * rather than every frame. Keyed by level because brightness and volume can be dragged in one sitting;
     * [onQuickLevel] cancels the level's own pending commit before posting a fresh one, and
     * [closeQuickSheet] cancels them all. See [onQuickLevel] for why the sheet needs this and the panel
     * does not.
     */
    private val quickLevelCommits = mutableMapOf<OverlayLevel, Job>()

    /**
     * The width the open panel is drawn at, in dp, while it is open.
     *
     * Held here rather than remembered inside the composable because a resize has to change two things at
     * once: the plate the panel draws and the window it is drawn in. The grip reports a new width, this
     * flow moves the plate, and [OverlayWindows.resize] moves the window in the same frame — a plate that
     * grew while its window did not would be a panel clipped by its own edge for as long as the drag
     * lasted, and a window that grew while its plate did not would be a band of empty screen beside it.
     *
     * Seeded from the stored preference at every open and written back once on release, so this is the
     * in-flight value and [FloatingButtonConfig.panelWidthDp] is the remembered one.
     */
    private val panelWidth = MutableStateFlow(FloatingButtonConfig.DEFAULT_PANEL_WIDTH_DP)

    private val accent = MutableStateFlow(Color(AccentChoice.CYAN.argb))

    /**
     * Whether the Redline skin is on, mirrored from preferences so the panel can pick its look. A plain
     * boolean flow like [accent]: it changes while the panel is up, and the panel recomposes from it.
     */
    private val redlineSkin = MutableStateFlow(false)

    /** The full panel's selected tab (§5). Reset to [PanelTab.DEFAULT] on close so a reopen starts on Display. */
    private val panelTab = MutableStateFlow(PanelTab.DEFAULT)

    /**
     * The end-session hold (§5), as [HoldToConfirm] arithmetic against a monotonic clock — never a timer.
     *
     * [endPressStart] is the finger-down timestamp on [android.os.SystemClock.elapsedRealtime] (monotonic,
     * for the same reason [lastQuickInteraction] is: a hold *duration* must not jump if the wall clock is
     * corrected mid-press, unlike the session *clock* which is deliberately wall-time). Null when the finger
     * is up, which is the whole of the cancel — every [HoldToConfirm] query reads null as "not pressing".
     * [endWasConfirmed] is the once-only latch, and [endProgress] is what the ring paints.
     */
    private val endHold = HoldToConfirm()
    private var endPressStart: Long? = null
    private var endWasConfirmed = false
    private val endProgress = MutableStateFlow(0f)

    /** The end-session ring's own fast loop, a child of [panelJob], live only while the finger is down. */
    private var endHoldJob: Job? = null

    private var panelJob: Job? = null

    /** The pending "open the panel" from a Quick Trigger, waiting for the button window to exist. */
    private var panelRequestJob: Job? = null

    /**
     * True between the first drag frame and the finger lifting.
     *
     * Without it, a preference write that lands mid-drag — the pill's position, an accent change — would
     * reconcile the button back to its stored coordinate and the user would watch it snap out from under
     * their finger.
     */
    private var draggingButton = false

    /**
     * [draggingButton]'s twin for the floating dock: true between the dock's first drag frame and the finger
     * lifting, so a preference write that lands mid-drag does not reconcile the dock back to its stored
     * coordinate and snap it out from under the finger.
     */
    private var draggingDock = false

    /**
     * True between the wheel handle's first drag frame and the finger lifting.
     *
     * The handle's position lives in [com.gamecore.core.model.WheelButtonConfig], and a preference write
     * landing mid-drag would otherwise reconcile it back to its stored fraction from under the finger. The
     * wheel itself has its own flag for the same reason: dragging it in positioning mode must not be undone
     * by a profile edit arriving from the settings screen.
     */
    private var draggingWheelButton = false
    private var draggingWheelStick = false

    /**
     * The slice of wheel runtime state that changes a window.
     *
     * Comparing this rather than the whole [com.gamecore.core.wheel.WheelRuntimeState] is what keeps a
     * per-sample diagnostics count from reconciling every overlay window at 120 Hz.
     */
    private data class WheelSurfaceKey(
        val mode: WheelOperatingMode,
        val arming: Boolean,
        val quickPanelOpen: Boolean,
        val profile: WheelProfile,
    )

    /**
     * The gap between the finger and the dock window's top-left, latched on the first frame of a drag and
     * cleared when it ends.
     *
     * [com.gamecore.core.overlay.FloatingDock] reports the raw screen coordinate and leaves the fold to the
     * service (see its KDoc), so — unlike the button, which folds in the composable through its
     * `positionProvider` — the service has to remember where on the handle the finger grabbed to keep it
     * under the finger. `null` whenever no dock drag is in flight.
     */
    private var dockGrabOffset: IntOffset? = null

    /**
     * The same guard for the panel's resize grip.
     *
     * The settings screen writes the panel's width to preferences, [reconcile] re-applies it to an open
     * panel, and both are wanted — that is what makes the slider a live preview over a game. But the grip
     * writes to the same preference on release, and a reconcile that landed between two drag frames would
     * re-apply the last *stored* width in the middle of the gesture and drag the edge back out from under
     * the finger.
     */
    private var resizingPanel = false

    /**
     * Which layout the open panel was built with, or null while it is closed.
     *
     * Kept because the layout is a preference and preferences change while the panel is up. It is not
     * something a running window can be edited into either: the layouts differ in the window's flags,
     * its size and how it is positioned, so switching means taking one down and putting the other up —
     * see [syncPanelLayout]. Reading [FloatingButtonConfig.panelLayout] instead would answer "what should
     * be on screen", and the question here is "what *is*".
     */
    private var panelLayoutShown: PanelLayoutStyle? = null

    /**
     * The rate GameCore last wrote *and confirmed the display adopted*, or null in every other case.
     *
     * The one piece of panel state held here rather than read back on each probe, and the reason is worth
     * being explicit about because the alternative looks better and is a lie. There are two things that
     * could be read instead, and both fail:
     *
     * `Display.getRefreshRate()` reports what is being composited now. The platform is entitled to drop a
     * panel pinned at 120 to 60 while the screen is static, so a low reading is not evidence the pin came
     * off — and unlighting the chip on it would mean the row went dark every time the player stopped moving.
     *
     * The stored `peak_refresh_rate` bound reports what was *asked for*. On the chipsets
     * [RefreshRateController.isKnownUnreliableChipset] names, that value is written, read back intact, and
     * the panel stays at 60. Filling a chip from it is precisely the claim
     * [com.gamecore.core.model.RefreshRateOutcome.NotHonoured] exists to refuse.
     *
     * So this holds the one thing that is evidence: a change GameCore made and verified this session. It
     * costs something and the cost is disclosed in [OverlayPanelState.pinnedRefreshRate] — a rate pinned by
     * a game profile rather than by this panel shows no chip filled. An unfilled row claims nothing, which
     * is the failure worth having.
     */
    private var pinnedRate: Float? = null

    /**
     * What the last rate change reported, when it was not a confirmed success. Null once one is.
     *
     * Kept beside the note the chips already show rather than only toasted, because the toast is gone in
     * three seconds and the row it explains is still on screen. Cleared by a confirmed change so the note
     * under the chips is never a stale reason for a rate that has since taken.
     */
    private var rateNote: String? = null

    /**
     * The frame the stored button and pill coordinates were last placed in.
     *
     * Kept so a rotation can go through [OverlayFrame.rescaleFrom] rather than [OverlayFrame.place]. The
     * difference is not cosmetic: a button parked at x = 1032 on a 1080-wide screen is at the right edge,
     * and re-snapping that same 1032 on a 2400-wide screen puts it on the *left*, because its centre is
     * now in the left half. Rescaling from the old frame keeps the side the user chose.
     */
    private var lastButtonFrame: OverlayFrame? = null

    /**
     * The frame the stored dock coordinate was last placed in — [lastButtonFrame] for the dock, kept for the
     * same reason: a rotation rescales the dock's parked position from the old frame through
     * [OverlayFrame.rescaleFrom] rather than re-snapping a raw pixel, so the edge the user parked it against
     * is the edge it returns to on a screen of a different width.
     */
    private var lastDockFrame: OverlayFrame? = null

    private var lastPillFrame: OverlayFrame? = null

    private var status = OverlayStatus.OFF

    override fun buildNotification() = ServiceNotifications.ongoing(
        context = this,
        channelId = NotificationChannels.OVERLAY,
        title = getString(R.string.notification_overlay_title),
        text = status.summary,
        stopTarget = GamingOverlayService::class.java,
        notificationId = notificationId,
    )

    override fun onCreate() {
        super.onCreate()
        if (!goForeground()) return
        host.start()
        val manager = OverlayWindows(this, permissions)
        windows = manager
        // Attached after the manager exists and before the first reconcile, so the first foreground game
        // already has its triggers when the overlay comes up. The overlay owns its own collection of
        // controller state; the service only hands it the windows and the accent.
        actionsOverlay = ActionsOverlay(this, actions, lifecycleScope, accent).also {
            it.attach(manager, host)
        }
        observe()
    }

    override fun onStopRequested(): Boolean {
        // The user's Stop is a decision about the overlay, not about this process: clearing the request
        // is what keeps the button from coming straight back the next time a profile is applied.
        overlays.hideAll()
        return true
    }

    /**
     * The Quick Trigger asking for the panel.
     *
     * The wait is the load-bearing part. A trigger fired while this service was not running starts it,
     * and the start intent arrives on the same looper as the flow collection that puts the floating
     * button up — so at this instant the button window very often does not exist yet, and a panel opened
     * against a button that is not there is anchored to the top-left corner of the screen. Waiting for
     * the anchor, briefly and with a ceiling, is the difference between the panel appearing where the
     * user expects it and appearing in the corner.
     */
    override fun onStartAction(intent: Intent?) {
        val action = intent?.action ?: return
        if (action != OverlayController.ACTION_OPEN_PANEL &&
            action != OverlayController.ACTION_TOGGLE_PANEL
        ) {
            return
        }
        panelRequestJob?.cancel()
        panelRequestJob = lifecycleScope.launch {
            var waited = 0L
            while (windows?.frameFor(OverlaySlot.BUTTON) == null && waited < PANEL_ANCHOR_TIMEOUT_MS) {
                delay(PANEL_ANCHOR_POLL_MS)
                waited += PANEL_ANCHOR_POLL_MS
            }
            if (action == OverlayController.ACTION_TOGGLE_PANEL) {
                togglePanel()
            } else if (!panelOpen.value) {
                openPanel()
            }
        }
    }

    /**
     * Re-places the windows after a rotation.
     *
     * The button and the pill hold pixel coordinates, so a device that was 1080 wide and is now 2400 has
     * a button parked in the middle of the screen and a pill off the right edge. Rescaling carries both
     * across proportionally; the crosshair and the HUD are full-screen and position their own content, so
     * they need nothing. The panel is closed rather than moved — it is anchored to the button, and the
     * button is about to be somewhere else.
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The calibrated rectangles are pixel coordinates, so a rotation or resize makes them describe
        // different pixels. An open surface is closed and a live reader stopped rather than carried across;
        // calibrating again is the only honest answer for the new geometry.
        if (capture.screenReadRunning.value || capture.screenReadHeld.value ||
            windows?.isVisible(OverlaySlot.SCREEN_READ_CALIBRATION) == true
        ) {
            cancelScreenReadCalibration(resumePrevious = false)
        }
        closePanel()
        // Anchored to the button, which is about to be rescaled to a new position — the same reason the
        // panel closes on a rotation rather than being carried across.
        closeQuickSheet()
        closeLayoutPicker()
        rescaleWindows()
        reconcile()
    }

    override fun onDestroy() {
        panelJob?.cancel()
        panelRequestJob?.cancel()
        quickSheetJob?.cancel()
        quickLevelCommits.values.forEach { it.cancel() }
        // Released before the windows go, and guarded: unregistering a receiver that never registered
        // throws, and a receiver left behind by a dying service is a logged leak.
        screenReceiver?.let { receiver -> runCatching { unregisterReceiver(receiver) } }
        screenReceiver = null
        // The wheel goes first: this cancels an injected pointer and unbinds the shell-uid helper, so a
        // service teardown can never leave a finger held down in another app. It also clears the runtime
        // stick flag, which is what keeps injection off after the next process start.
        closeWheelQuickPanel()
        wheel.disengage()
        // Actions' windows come down through their own manager first, so its slot bookkeeping is cleared
        // rather than left believing a window is up after hideAll empties the map.
        actionsOverlay?.detach()
        actionsOverlay = null
        // Screen reading is an overlay feature. When this service goes, its sampler and any consent held
        // for a calibration go with it; the capture service is told so it can settle its own notification
        // instead of staying foreground behind a reader nothing can display.
        pendingScreenReadPackage = null
        if (capture.screenReadRunning.value || capture.screenReadHeld.value) {
            capture.stopScreenRead()
            capture.releaseScreenReadHold()
            runCatching {
                ContextCompat.startForegroundService(
                    this,
                    ScreenRecordingService.intentFor(this, CapturePurpose.STOP_SCREEN_READ),
                )
            }
        }
        windows?.hideAll()
        windows = null
        // After the windows, never before: `DESTROYED` disposes every composition, and a composition
        // disposed while its view is still attached to the WindowManager leaves a blank window behind.
        host.stop()
        overlays.report(OverlayStatus(serviceRunning = false, hasPermission = permissions.hasOverlayPermission()))
        super.onDestroy()
    }

    // ------------------------------------------------------------------------------- observation

    /**
     * The uid the injector should address, or -1 when the package is not visible to this user.
     *
     * The same value [com.gamecore.core.wheel.WheelController] resolves for its own stream. Duplicating
     * the four lines rather than calling into the wheel keeps Actions usable when the wheel is disabled;
     * -1 is the helper's documented "inject untargeted" value, so a failure here is a fallback rather
     * than a broken session.
     */
    private fun resolveGameUid(packageName: String): Int =
        runCatching { packageManager.getApplicationInfo(packageName, 0).uid }.getOrDefault(-1)

    private fun observe() {
        watchScreenState()
        lifecycleScope.launch { overlays.desired.collect { reconcile() } }
        lifecycleScope.launch {
            preferences.floatingButton.collect {
                reconcile()
                // A gauge choice is a request for a different stat, and the panel can change it from
                // inside the open panel. Waiting for the next sampling tick would draw "n/a" for up to
                // one update interval on a gauge the user just chose, so re-sample the two keys this
                // config now names. The values come from the current snapshot; nothing is invented when
                // there is no snapshot yet.
                if (panelLayoutShown == PanelLayoutStyle.TURBO_WINGS) sampleTurboReadings()
            }
        }
        lifecycleScope.launch { preferences.overlay.collect { reconcile() } }
        // The dock's config — its size, opacity, snapped position — changes from the settings screen while
        // the dock is up, and none of that moves the desired request, so like the button's config it needs
        // its own collector to re-place and redraw the live window.
        lifecycleScope.launch { preferences.dock.collect { reconcile() } }
        // The wheel's durable config drives its handle, its size and its profile library. A profile edit
        // made from the settings screen has to resize or re-place the live window, and the handle's
        // visibility has to follow its own persisted flag.
        lifecycleScope.launch { preferences.wheel.collect { reconcile() } }
        lifecycleScope.launch {
            // Only the facts that change a *window* reach reconcile. The controller republishes runtime
            // state with fresh diagnostics on every injected sample, and reconciling at pointer rate would
            // be exactly the UI work the input path must not wait for.
            wheel.state
                .map { WheelSurfaceKey(it.mode, it.arming, it.quickPanelOpen, it.effectiveProfile) }
                .distinctUntilChanged()
                .collect { reconcile() }
        }
        lifecycleScope.launch {
            // The wheel leaves touch mode for the whole gesture. When its UP arrives before the hand-off
            // has finished, restoring touchability there would make the retry land on the wheel again.
            // The controller says when no gesture remains; only then does the ring become touchable.
            wheel.handoffFinished.collect {
                if (!wheel.isGestureActive()) {
                    windows?.setTouchable(OverlaySlot.WHEEL_STICK, true)
                }
            }
        }
        lifecycleScope.launch {
            // Screen off is a gesture loss, not a mode change. Release the helper's pointer immediately;
            // the wheel may stay armed for when the screen comes back, but nothing may remain held down.
            screenInteractive.collect { interactive ->
                if (!interactive) {
                    wheel.releaseAll("The screen turned off.")
                    windows?.setTouchable(OverlaySlot.WHEEL_STICK, true)
                }
            }
        }
        lifecycleScope.launch {
            // Automatic per-game profile selection. The coordinator already resolves the foreground game
            // for the session and the panel header, so the wheel reads the same fact rather than running
            // a second detector of its own.
            coordinator.gaming.collect { game ->
                if (wheel.setGame(game.playing, game.gameLabel)) {
                    // setGame cancels any stream before changing the target uid. That cancellation may
                    // have happened while the stick was in pass-through mode, so make the next gesture
                    // reachable again. Do not do this for identical state emissions: those can occur
                    // while a legitimate gesture is still in flight.
                    windows?.setTouchable(OverlaySlot.WHEEL_STICK, true)
                }
            }
        }
        // The Instant Replay save controls (§3.6) are up exactly while the rolling buffer runs, which is
        // capture state rather than a desired-overlay request — so their show/hide rides the buffer's own
        // running flag. The paused, saving and window flows are read inside the window's content with
        // `collectAsState`, so they recompose it live without a reconcile; only start/stop adds or removes.
        lifecycleScope.launch { capture.replayRunning.collect { reconcile() } }
        // Plugin overlay modules. Like the dock's config and the trigger mark, this moves without the
        // desired request moving: a module appears or disappears when the user grants a permission,
        // flips a plugin's switch, throws the kill switch or installs a package — none of which touch
        // `overlays.desired`. The registry has already reduced all of that to one list, so this collector
        // fires on the only thing the service cares about, which is the list changing.
        lifecycleScope.launch { pluginRegistry.activeOverlayModules.collect { reconcile() } }
        lifecycleScope.launch {
            preferences.settings
                .map { it.accent }
                .distinctUntilChanged()
                .collect { accent.value = Color(it.argb) }
        }
        lifecycleScope.launch {
            preferences.settings
                .map { it.redlineSkin }
                .distinctUntilChanged()
                .collect { redlineSkin.value = it }
        }
        lifecycleScope.launch {
            // The one Hunt input that changes without the desired request changing: the chosen grade. Its
            // window redraws itself from `preferences.settings` collected inside it, but whether that grade
            // needs the shared capture feed is decided in reconcile() — so a switch between a capture grade
            // and the capture-free MOVIE has to reconcile the feed. This never starts a feed that would need
            // consent (reconcile() only resumes one silently when a projection is already held), so changing
            // the filter in the settings screen never pops a projection prompt on its own.
            preferences.settings
                .map { it.huntFilter }
                .distinctUntilChanged()
                .collect { reconcile() }
        }
        lifecycleScope.launch {
            // The advanced HUD's master switch (AppSettings.advancedHudEnabled). Turned off it hides the
            // HUD window even while a layout is requested — the gate lives in reconcile(), so a change to
            // the flag on its own has to reconcile, exactly as the Hunt grade above does.
            preferences.settings
                .map { it.advancedHudEnabled }
                .distinctUntilChanged()
                .collect { reconcile() }
        }
        lifecycleScope.launch { resolveCrosshair() }
        lifecycleScope.launch { resolveHud() }
        lifecycleScope.launch { streamReadings() }
        lifecycleScope.launch { streamMotion() }
        lifecycleScope.launch {
            // Screen reading is bound to the game in front. A calibration belongs to one package and one
            // display geometry; carrying it into the next game would aim two rectangles at whatever now
            // occupies those pixels. The collector runs on every switch, including to null, so closing a
            // game also takes its sampler down without waiting for the service to be destroyed.
            coordinator.gaming
                .map { it.playing }
                .distinctUntilChanged()
                .collect { playing ->
                    // A pending calibration belongs to the game that asked for it. Switching games before
                    // consent lands must not open two rectangles over the new game's HUD.
                    if (pendingScreenReadPackage != null && pendingScreenReadPackage != playing) {
                        pendingScreenReadPackage = null
                    }
                    if (screenReadCalibrationPackage != null &&
                        screenReadCalibrationPackage != playing
                    ) {
                        // No resume: the previous game's rectangles do not describe this one, and the
                        // sampler is stopped on the next line anyway.
                        cancelScreenReadCalibration(resumePrevious = false)
                    }
                    stopScreenReadService()
                    if (playing == null) return@collect
                    if (capture.screenReadHeld.value) return@collect
                    if (!capture.hasProjection()) return@collect
                    if (screenReads.calibrationFor(playing) == null) return@collect
                    // Through the service: the projection may outlive the service that granted it, and
                    // a mirror display is only allowed while a mediaProjection service is foreground.
                    startScreenReadService(playing)
                }
        }
        lifecycleScope.launch {
            // A pending calibration waits for the consent the tap could not obtain from a service. The
            // window goes up only once a projection exists, so the system sheet is never drawn behind a
            // full-screen touchable layer.
            capture.projectionActive.collect { active ->
                if (!active) {
                    // The projection was revoked while the surface was up. There is nothing left to learn
                    // from, so the layer comes down instead of leaving a Learn button that cannot work.
                    if (screenReadCalibrationPackage != null ||
                        windows?.isVisible(OverlaySlot.SCREEN_READ_CALIBRATION) == true
                    ) {
                        cancelScreenReadCalibration(resumePrevious = false)
                    }
                    return@collect
                }
                val waiting = pendingScreenReadPackage ?: return@collect
                pendingScreenReadPackage = null
                if (SystemClock.elapsedRealtime() - pendingScreenReadAtMillis > SCREEN_READ_PENDING_TIMEOUT_MILLIS) {
                    return@collect
                }
                // The projection is live now, so the service must not settle between this and the first
                // Learn tap. holdScreenRead is idempotent and PREPARE already set it; setting it here too
                // covers the path where the projection came from some other feature's consent.
                capture.holdScreenRead()
                openScreenReadCalibration(waiting)
            }
        }
        lifecycleScope.launch {
            // The learn pass hides the window while it captures, then publishes a result. Re-show the same
            // surface — same boxes, same values — so the user sees what was learned and can save or adjust.
            capture.screenReadCalibration.collect { state ->
                if (state is ScreenReadCalibrationState.Idle ||
                    state is ScreenReadCalibrationState.Collecting
                ) {
                    return@collect
                }
                val packageName = screenReadCalibrationPackage ?: return@collect
                if (windows?.isVisible(OverlaySlot.SCREEN_READ_CALIBRATION) == true) return@collect
                showScreenReadCalibration(
                    packageName = packageName,
                    initial = screenReadCalibrationInitial,
                    seed = screenReadSetupInFlight,
                )
            }
        }
        lifecycleScope.launch {
            // The panel header names the game and its session timer; both change without any overlay
            // window changing, so the panel state is refreshed rather than the windows reconciled.
            coordinator.gaming.collect { if (panelOpen.value) probePanel() }
        }
        lifecycleScope.launch {
            // The session carries the one display fact the gaming state above does not: the resolution
            // scale GameCore recorded for it (§B8). It is filled a beat after the game is detected — the
            // recorder opens the row only once the profile has been applied — so the collector above can
            // fire with the scale not yet set. Re-probing when the session itself changes is what lets the
            // shape control name the downscale the moment it lands, and clear the line when the session ends.
            coordinator.session.collect { if (panelOpen.value) probePanel() }
        }
        lifecycleScope.launch {
            // The §2 "what changed" line. `application` is filled only on the automatic-apply path —
            // a manual Apply reports its own diff in-app, next to the button — so this toast is the one
            // sign an auto-applied profile gives that it did anything at all. Seeded with whatever is
            // already applied so a service restart mid-session does not re-announce it, and keyed on
            // `appliedAtMillis` (a fresh timestamp per apply) so it fires once per apply, never on the
            // panel refreshes above. A null summary — a profile that changed nothing — shows nothing
            // rather than an empty toast, exactly as the in-app path does.
            var lastAppliedAt = coordinator.gaming.value.application?.appliedAtMillis
            coordinator.gaming.collect { gaming ->
                val application = gaming.application ?: return@collect
                if (application.appliedAtMillis != lastAppliedAt) {
                    lastAppliedAt = application.appliedAtMillis
                    ApplyDiff.summarize(application.results)?.let { toast(it) }
                }
            }
        }
        lifecycleScope.launch {
            // §3.7.1's three dock signals, each for a reason the full panel does not have. The panel resolves
            // all three inside probePanel(), which is suspend and runs on a tick; the dock draws from a
            // composable and has no tick, so what it needs has to be pushed into a flow it can collect.
            //
            // The rate list once and not per open: a display's mode list does not change while the device is
            // awake, and this read goes through the same suspend call probePanel() pays for. Deliberately not
            // wrapped in a retry — Observed already carries why a read failed, and dockReasonText() shows that
            // reason rather than inventing one.
            dockRates.value = displayReader.supportedRates()
        }
        lifecycleScope.launch {
            // A count, not the layouts: the only question is whether there is anything for the HUD control to
            // show. See [savedHudLayouts] for why this is not read off `hudLayout`.
            hudLayouts.layouts.collect { savedHudLayouts.value = it.size }
        }
        lifecycleScope.launch {
            // The profile of whatever is in front, for the trigger-point control's gate and the §3.7.1 marker.
            //
            // Nested collectLatest rather than flatMapLatest, which is the obvious spelling and would drag
            // @OptIn(ExperimentalCoroutinesApi::class) onto this class for one line; the nesting has identical
            // semantics here because collectLatest cancels the inner collection the moment the game changes.
            // distinctUntilChanged first, because `gaming` emits on every stat tick and re-observing the
            // profile table on each of those would be a new query several times a second.
            coordinator.gaming
                .map { it.playing }
                .distinctUntilChanged()
                .collectLatest { playing ->
                    if (playing == null) {
                        frontProfile.value = null
                        // No game means no Actions profile and no triggers. The controller keeps any
                        // recording or playback that is already running: a game closing mid-session is
                        // exactly when the status chip's Stop has to keep working.
                        actions.setForegroundGame(null, null, null)
                        // Reconciled on the way out as well as the way in, and this is the branch that
                        // matters: the marker is drawn for the *tracked game's* point, so a game closing
                        // must take the mark down with it. Without this the mark would sit on the home
                        // screen pointing at where a fire button used to be.
                        reconcile()
                    } else {
                        profiles.observeProfileFor(playing).collect {
                            frontProfile.value = it
                            // The Actions profile is associated by package name, not by GameCore's
                            // profile id: a game with no GameCore profile still gets Actions triggers,
                            // and a GameCore profile that is disabled must not disable them.
                            actions.setForegroundGame(
                                packageName = playing,
                                label = it?.label ?: playing,
                                uid = resolveGameUid(playing),
                            )
                            // Every emission, not only the first. The marker window is driven off this
                            // profile's trigger config, so a point placed — by this service's own placement
                            // overlay or by the profile editor on another screen — has to reach reconcile()
                            // for the mark to appear, move or disappear. The repository emits on each write,
                            // so the mark follows the stored point without any further plumbing.
                            reconcile()
                        }
                    }
                }
        }
        lifecycleScope.launch {
            // The volume-trigger master switch (AppSettings.volumePointTriggerEnabled). Off, the §3.7.1 mark
            // comes down and the dock's Trigger chip dims — both decided in reconcile() and in dockSignals()
            // — so a change to the flag on its own has to reconcile, exactly as the Hunt grade and the
            // advanced-HUD switch above do.
            preferences.settings
                .map { it.volumePointTriggerEnabled }
                .distinctUntilChanged()
                .collect { reconcile() }
        }
    }

    /**
     * Starts watching the display, which is what lets [streamReadings] stop sampling in a pocket.
     *
     * A broadcast is the only way to learn this: there is no flow for screen state and polling
     * [PowerManager] would be the very wake-up this exists to avoid, so this is the app's one registered
     * receiver. Both actions are protected system broadcasts — no other app can send them — so this needs
     * no permission, and the filter is declared not-exported because nothing outside the system should be
     * able to reach it.
     *
     * The seed carries as much weight as the broadcasts. A receiver only ever reports the *next* change,
     * so the current state is read from [PowerManager] once, here. Without that read, an overlay put up
     * while the screen was already off — a profile applied by a trigger, say — would sample continuously
     * until the user next happened to wake the phone, which is precisely the leak being closed.
     *
     * Failure is survivable and deliberately not fatal: if registration is refused, [screenInteractive]
     * stays at its seeded value and the overlay behaves exactly as it did before §9, sampling whenever a
     * surface is up. Worse battery, never a blank pill.
     */
    private fun watchScreenState() {
        screenInteractive.value = getSystemService(PowerManager::class.java)?.isInteractive ?: true
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_ON -> screenInteractive.value = true
                    Intent.ACTION_SCREEN_OFF -> screenInteractive.value = false
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        runCatching {
            ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }.onSuccess { screenReceiver = receiver }
    }

    /**
     * Loads the crosshair the request names.
     *
     * The request names one whenever there is one to name: [OverlayController] fills the id in from the
     * preset the user last picked when the caller does not supply it, so the panel's own toggle and a
     * profile that switches the crosshair on without choosing a design both arrive here with an id. That
     * matters because the fallback below cannot tell "this preset was deleted" from "nobody said which",
     * and answering the second with the lowest-numbered saved preset is every design in the list looking
     * like the first one.
     *
     * The fallback is kept for what is left: an id that no longer exists, and a user who has never picked
     * a crosshair at all. A crosshair that was asked for and silently does not appear is worse than one
     * that is not the exact design intended, and the repository seeds defaults, so "first saved preset" is
     * never empty in practice.
     *
     * Combined against the saved list rather than read once per request, so a preset edited while its
     * crosshair is on screen redraws without the window being taken down and put back. The crosshair screen
     * stores a change as it is made and a slider when it is released, so that is the granularity a user
     * sees over the game. The trailing `distinctUntilChanged` stops a re-emission that changed nothing —
     * Room republishes the whole table on any write — from reconciling the windows again.
     */
    private suspend fun resolveCrosshair() {
        combine(
            overlays.desired.map { it.crosshair to it.crosshairPresetId }.distinctUntilChanged(),
            crosshairs.presets,
        ) { (wanted, id), saved ->
            if (!wanted) null else saved.firstOrNull { it.id == id } ?: saved.firstOrNull()
        }
            .distinctUntilChanged()
            .collect { preset ->
                crosshairPreset.value = preset
                reconcile()
                // Re-probed only while the panel is open, and probed *here* rather than in the chip handler
                // that caused the change. The quick-pick row's filled chip is meant to describe the crosshair
                // on the screen, and this is the line where that crosshair changes — a probe in the handler
                // would run before Room had republished the table and would read the design the user just
                // replaced. It costs one extra probe per crosshair edit with the panel open, which is the same
                // cost every other chip in that panel already pays.
                if (panelOpen.value) probePanel()
            }
    }

    /**
     * Loads the HUD layout a request names.
     *
     * A named layout that is not there is no HUD at all, unlike the crosshair: a HUD is the user's own
     * arrangement of widgets, and showing a different layout than the one a profile asked for would put
     * stats they did not choose over their game. That means no HUD window and a greyed HUD button in the
     * panel. An *unnamed* one takes the first saved layout, which after [OverlayController] has filled in
     * the last one the user picked can only be a user who has never picked one.
     *
     * Observed rather than read once, for the same reason as the crosshair: a widget moved in the HUD
     * builder moves on the live overlay when the builder saves.
     */
    private suspend fun resolveHud() {
        combine(
            overlays.desired.map { it.hud to it.hudLayoutId }.distinctUntilChanged(),
            hudLayouts.layouts,
        ) { (wanted, id), saved ->
            when {
                !wanted -> null
                id != null -> saved.firstOrNull { it.id == id }
                else -> saved.firstOrNull()
            }
        }
            .distinctUntilChanged()
            .collect { layout ->
                hudLayout.value = layout
                reconcile()
            }
    }

    /**
     * Keeps the pill, HUD and panel readings current while any of them is on screen *and the user can see
     * it* — the rule itself lives in [OverlaySamplingGate], which is where the reasoning is written down.
     *
     * The empty `collect` is deliberate and load-bearing. [PerformanceMonitor.snapshots] is a
     * `WhileSubscribed` stream, so holding a subscription is what keeps the one shared sampling loop
     * alive — and the loop underneath reads its latest value at the pill's own configured interval
     * instead of on every sample, which is what §8's update-interval setting is for. Sampling cadence
     * and display cadence are separate knobs, and this is the seam between them.
     *
     * That same seam is why the screen term costs nothing to add: dropping the subscription is all it
     * takes to stop the sampler, and `collectLatest` already tears the whole block down on every change,
     * so a screen going off cancels the `delay` mid-wait rather than finishing one more round of work.
     * The readings are cleared on the way out so the pill has nothing stale to draw if the display comes
     * back before the first new sample lands.
     *
     * The fourth flow is the plugin modules, and it is here rather than in [reconcile] because a module
     * displaying a reading is a request for sampling in exactly the way the pill is. The term is narrow
     * twice over: only modules the registry has already allowed on screen reach this flow, and only those
     * whose content actually holds a stat node count, so a plugin drawing a label starts nothing. A module
     * added while the pill is already up does not change `needed` and therefore does not restart the loop
     * — it does not need to, because [publishReadings] re-reads the module stats on every tick, so the new
     * reading appears within one interval rather than after a teardown.
     */
    private suspend fun streamReadings() {
        combine(
            overlays.desired,
            panelOpen,
            screenInteractive,
            pluginRegistry.activeOverlayModules,
        ) { request, open, awake, modules ->
            OverlaySamplingGate.shouldSample(
                pillVisible = request.pill,
                hudVisible = request.hud,
                panelOpen = open,
                pluginStatsVisible = modules.any { it.module.requiredStats.isNotEmpty() },
                screenInteractive = awake,
            )
        }
            .distinctUntilChanged()
            .collectLatest { needed ->
                if (!needed) {
                    pillReadings.value = emptyList()
                    turboReadings.value = emptyMap()
                    hudReadings.value = emptyMap()
                    buttonThermalDot.value = ThermalDot.NONE
                    return@collectLatest
                }
                coroutineScope {
                    launch { monitor.snapshots.collect { } }
                    while (isActive) {
                        publishReadings()
                        delay(preferences.overlay.value.normalised().updateIntervalMillis)
                    }
                }
            }
    }

    /**
     * Mirrors [streamReadings] for the motion sensors: it samples only while the screen is on and a
     * module that actually draws a motion reading is allowed on screen, and parks at
     * [MotionFrame.EMPTY] otherwise. A separate stream because motion comes from [MotionSampler]'s own
     * `callbackFlow` (register on collect, unregister on cancel) rather than from the shared
     * [PerformanceMonitor] snapshot, and `collectLatest` tears the sampler down the instant the gate
     * closes — the "do not keep sensors live for a module nobody is showing" rule enforced by the
     * subscription's lifetime, exactly as the stat loop enforces its own.
     */
    private suspend fun streamMotion() {
        combine(
            screenInteractive,
            pluginRegistry.activeOverlayModules,
        ) { awake, modules ->
            awake && modules.any { active ->
                active.module.requiredStats.any { it.motionReading() != null }
            }
        }
            .distinctUntilChanged()
            .collectLatest { needed ->
                if (!needed) {
                    motionFrame.value = MotionFrame.EMPTY
                    return@collectLatest
                }
                motionSampler.stream().collect { motionFrame.value = it }
            }
    }

    private fun publishReadings() {
        val snapshot = monitor.snapshots.value
        val elapsed = sessionElapsedMillis()
        // The screen-read pair travels alongside the snapshot rather than inside it: the game's own
        // counters are not part of a `PerformanceSnapshot`, and putting them there would invite an
        // average with the platform's frame rate. The reader keeps them under their own stats.
        val screenRead = capture.screenReadValues.value
        pillReadings.value = HudStatReader.readAll(
            stats = preferences.overlay.value.normalised().stats,
            snapshot = snapshot,
            sessionElapsedMillis = elapsed,
            screenRead = screenRead,
        )
        // The turbo panel's two gauges are sampled separately from the pill's selection: the gauge's
        // stat is a property of the panel, not of the pill, and a user who never put CPU in the pill
        // must still get a CPU ring. Keyed by the choice so a selector change is a new key rather than
        // a re-index, and distinct so choosing the same stat on both sides reads it once.
        sampleTurboReadings()
        // One sampled map serves both surfaces. The HUD's widgets name the stats the user arranged; the
        // plugin modules name the ones their content displays, and a module asking for a reading the HUD
        // does not show has to get it — otherwise the feature would work only for users who happened to
        // have built a HUD containing the same stat. Read fresh each tick rather than cached, so a module
        // appearing mid-session is sampled on the next interval without restarting the loop.
        val wanted = (hudLayout.value?.widgets?.map { it.stat }.orEmpty() + pluginModuleStats()).distinct()
        hudReadings.value = wanted.associateWith {
            HudStatReader.read(it, snapshot, elapsed, screenRead = screenRead)
        }
        // The button's dot rides the same sample. NONE until the first snapshot lands, and NONE for OK,
        // WARM and an unavailable temperature — only HOT and CRITICAL draw, so the button is silent unless
        // there is something worth glancing at.
        buttonThermalDot.value = snapshot?.let { thermalDot(ThermalClassifier.classify(it).level) } ?: ThermalDot.NONE
    }

    /**
     * Re-reads the two gauge stats named by the live button config.
     *
     * Shared by the sampling tick and the preference observer, so a gauge changed inside the open panel
     * is filled from the same rule as one changed in the settings screen — and neither path can draw a
     * number the reader did not produce. Reading the button flow here rather than taking it as a
     * parameter is safe: both callers are on the main dispatcher, and the flow's value is the same one
     * the panel is rendering.
     */
    private fun sampleTurboReadings() {
        val snapshot = monitor.snapshots.value
        val elapsed = sessionElapsedMillis()
        val button = preferences.floatingButton.value
        // The screen-read pair travels the same way it does for the pill: a gauge set to game FPS or
        // ping must read the game's own counter rather than the reader's "no calibration" note.
        val screenRead = capture.screenReadValues.value
        turboReadings.value = listOf(button.turboLeftGauge, button.turboRightGauge)
            .distinct()
            .associateWith { HudStatReader.read(it.stat, snapshot, elapsed, screenRead = screenRead) }
    }

    private fun sessionElapsedMillis(): Long? {
        val started = coordinator.session.value?.startedAtMillis ?: return null
        return (System.currentTimeMillis() - started).coerceAtLeast(0L)
    }

    private fun sessionElapsedLabel(): String? = sessionElapsedMillis()?.let(Formatters::duration)

    // ------------------------------------------------------------------------------- reconciling

    /**
     * Brings the windows in line with the request. The only place anything is added or removed.
     *
     * Called from every observer rather than each one changing its own window, because the decisions
     * interact: the panel belongs to the button, the pill's position is clamped against the screen, and
     * a request that asks for nothing has to stop the service. One function that reads the current
     * request and the current preferences and makes the screen match is easier to be sure of than six
     * that each move one piece.
     */
    private fun reconcile() {
        val manager = windows ?: return
        val request = overlays.desired.value
        // Two ways to end up with nothing on screen, both of them a stop. Either the user (or a profile
        // ending) asked for nothing, or the overlay permission was revoked from Settings while this ran —
        // in which case `addView` would throw `BadTokenException` on the next attempt anyway. `onDestroy`
        // reports the final status, and it reads the permission, so the dashboard says which it was.
        if (!request.anythingVisible || !manager.canDraw()) {
            closePanel()
            closeQuickSheet()
            closeLayoutPicker()
            // The placement surface is full screen and takes touches, so it is the one window that must not
            // be allowed to outlive the service even for the instant between hideAll() and stopSelf(). The
            // explicit close also drops its in-progress state, which hideAll() alone would leave behind to be
            // re-seeded if the service came back up.
            closeTriggerPlacement()
            closeWheelQuickPanel()
            manager.hideAll()
            stopSelf()
            return
        }
        val button = preferences.floatingButton.value.normalised()
        val pill = preferences.overlay.value.normalised()
        if (request.button) {
            showButton(button)
            syncPanelLayout(button.panelLayout)
            applyPanelWidth(button.panelWidthDp)
        } else {
            closePanel()
            // The sheet hangs off the button; with the button gone there is nothing for it to anchor to.
            closeQuickSheet()
            // The picker is anchored to the same button and would be a plate floating with no anchor.
            closeLayoutPicker()
            manager.hide(OverlaySlot.BUTTON)
        }
        if (request.pill) showPill(pill) else manager.hide(OverlaySlot.PILL)
        if (request.crosshair && crosshairPreset.value != null) {
            showCrosshair()
        } else {
            manager.hide(OverlaySlot.CROSSHAIR)
        }
        if (request.hud && hudLayout.value != null && preferences.settings.value.advancedHudEnabled) {
            showHud()
        } else {
            manager.hide(OverlaySlot.HUD)
        }
        // The four overlays that draw *through* the game rather than beside it — the loupe and its three
        // §Game-mode siblings — each own a window shown or hidden on their own request. Three of the four also
        // draw from one shared capture feed, and that is not per-window: it is a single virtual display on the
        // one MediaProjection, so it is decided once below for all of them rather than in four branches, where
        // two overlays turning off would each try to stop a feed the third still needs.
        if (request.magnifier) showMagnifier() else manager.hide(OverlaySlot.MAGNIFIER)
        if (request.scout) showScout() else manager.hide(OverlaySlot.SCOUT)
        if (request.hunt) showHunt() else manager.hide(OverlaySlot.HUNT)
        if (request.wheel) showWheel() else manager.hide(OverlaySlot.WHEEL)
        // The dock is the button's sibling: a touchable handle drawn beside the game, not through it, and
        // needing no capture feed. Its panel hangs off it exactly as the button's does, so dropping the dock
        // closes the panel first — a panel left up with no handle to anchor it is the dock's version of the
        // orphaned quick sheet the button branch guards against.
        if (request.dock) {
            val dock = preferences.dock.value.normalised()
            showDock(dock)
            syncDockPanelWidth(dock.panelWidthDp)
        } else {
            closeDockPanel()
            manager.hide(OverlaySlot.DOCK)
        }
        // The High Sensitivity Wheel's two windows. The handle is a persisted emergency control and is
        // independent of whether the wheel is armed; the stick is runtime-only and its request is set by
        // WheelController, which never restores it across a process. The stick is drawn only when there is a
        // live mode, and its content collects the controller's state for the actual injection readout.
        if (request.wheelButton) {
            showWheelButton(preferences.wheel.value.normalised().button)
        } else {
            closeWheelQuickPanel()
            manager.hide(OverlaySlot.WHEEL_BUTTON)
        }
        val wheelRuntime = wheel.state.value
        if (request.wheelStick && wheelRuntime.mode != WheelOperatingMode.DISABLED) {
            showWheelStick(wheelRuntime)
        } else {
            manager.hide(OverlaySlot.WHEEL_STICK)
        }
        // The stick is normally touchable, but a gaming gesture turns it off while its fingerprint would
        // otherwise swallow the events it is injecting. Any mode that is not GAMING must put touchability
        // back even if no UP arrived (a mode change from the quick panel, or a lost gesture).
        if (wheelRuntime.mode != WheelOperatingMode.GAMING) {
            manager.setTouchable(OverlaySlot.WHEEL_STICK, true)
        }
        if (request.wheelButton && wheelRuntime.quickPanelOpen) {
            showWheelQuickPanel()
        } else {
            closeWheelQuickPanel()
        }
        // The §3.7.1 trigger mark. The one window here whose show/hide is not read off `request`, because
        // there is no overlay toggle for it and there should not be: it is not a surface the user turns on,
        // it is the visible half of a volume key that is already bound. So it tracks the three facts that
        // make it true — the master switch, a game being tracked, and that game's profile carrying a placed
        // point — and the collectors in observe() reconcile on each of them.
        //
        // It is drawn for the key [triggerKeyToPlace] would place, so the mark and the dock's Trigger chip
        // always speak about the same binding, and a two-key setup never draws two marks the user cannot
        // tell apart.
        //
        // Nothing to hide when the service is stopping: the early return above takes every window down, and
        // a mark with no other overlay on screen is not a state the service stays alive for — it rides on a
        // session that already has the pill, the button or the dock up.
        val triggerPoint = markedTriggerPoint()
        if (triggerPoint != null) showTriggerMarker() else manager.hide(OverlaySlot.TRIGGER_MARKER)
        // §3.8 plugin overlay modules — the one branch in this service that draws content GameCore did
        // not author, and the only place in core that knows plugin modules exist at all.
        //
        // Generic by construction: it reads a list of validated node trees with positions and renders
        // them. There is no plugin id here, no per-plugin branch, and adding a plugin adds no code to
        // this file — which is the whole point of putting a registry between the two. A plugin system
        // that needed a branch per plugin in a 4000-line service would be a maintenance bill disguised
        // as a feature.
        //
        // It rides along exactly as the trigger mark above does: no term in `request`, no overlay toggle,
        // no settings of its own, and nothing to hide on the stopping path because the early return takes
        // every window down first. A plugin wanting to draw something is not a reason to keep this
        // service alive — a background service running because a plugin would like to show a number is a
        // battery cost the user never asked for — so a module only ever appears beside a session the pill,
        // the button or the dock already holds open.
        showPluginModules(manager)
        // Who needs the frames: the loupe and Scout always, Hunt only for the grades that re-draw the live
        // screen — the capture-free MOVIE tints GameCore's own glass and needs none. The wheels ring reads
        // nothing at all, so it never appears here.
        val wantsFeed = request.magnifier || request.scout ||
            (request.hunt && preferences.settings.value.huntFilter.needsCapture)
        // Resumed silently, never started: a feed needs a live projection and the consent for one has no place
        // on a path that runs every drag frame, so this only picks the feed back up when a projection is
        // already held — the consent-popping start stays in [execute]. Stopping needs no consent, so a feed
        // left mirroring the screen behind overlays that no longer want it — a profile dropping them as much
        // as the user's own toggle — is torn down here on every path, exactly the background cost §26 objects
        // to, and the running check keeps a stop from ever being routed through the consent sheet.
        if (wantsFeed) {
            if (!capture.magnifierRunning.value && capture.hasProjection()) {
                startCapture(CapturePurpose.START_FRAME_FEED)
            }
        } else if (capture.magnifierRunning.value) {
            startCapture(CapturePurpose.STOP_FRAME_FEED)
        }
        // The replay save controls track the buffer, not the desired-overlay request: shown while it runs,
        // hidden the moment it stops. Unlike the magnifier, hiding the window is the whole of it — the
        // buffer is owned by the recording service, and its own stop path (panel action, profile, teardown)
        // frees the capture; leaving the window up with a dead buffer is what this must not do, and the flag
        // driving both is the same one the collector in observe() reconciles on.
        if (capture.replayRunning.value) showReplayPill() else manager.hide(OverlaySlot.REPLAY)
        publishStatus()
    }

    /**
     * Carries the two positioned windows onto a screen that changed size.
     *
     * The rescaled position is written back to preferences along with the frame it was computed in, so
     * the stored coordinate and [lastButtonFrame] always describe the same screen. Without the write the
     * next reconcile would place the button from the old orientation's coordinate again and undo this.
     */
    private fun rescaleWindows() {
        val manager = windows ?: return
        val previousButton = lastButtonFrame
        val currentButton = buttonFrame()
        if (previousButton != null && currentButton != null && manager.isVisible(OverlaySlot.BUTTON)) {
            val config = preferences.floatingButton.value.normalised()
            // A fraction already remembered for the orientation we just turned into wins — that is the
            // whole point of storing per orientation. Only when this orientation has never been placed do
            // we carry the old screen's pixels across proportionally, then remember where that landed.
            val stored = config.positionFraction(portrait = currentButton.isPortrait)
            val placed = if (stored != null) {
                currentButton.fromFraction(PositionFraction(stored.first, stored.second), config.snapToEdge)
            } else {
                currentButton.rescaleFrom(previousButton, config.x, config.y, config.snapToEdge)
            }
            manager.move(OverlaySlot.BUTTON, placed.x, placed.y)
            lastButtonFrame = currentButton
            persistButtonPlacement(currentButton, placed)
        }
        val previousPill = lastPillFrame
        val currentPill = manager.frameFor(OverlaySlot.PILL)
        if (previousPill != null && currentPill != null && manager.isVisible(OverlaySlot.PILL)) {
            val config = preferences.overlay.value.normalised()
            // The pill never snaps: it is not draggable at the edge of a game and the user placed it
            // where they placed it. Proportional is the whole behaviour.
            val placed = currentPill.rescaleFrom(previousPill, config.pillX, config.pillY, snapToEdge = false)
            manager.move(OverlaySlot.PILL, placed.x, placed.y)
            lastPillFrame = currentPill
            preferences.updatePillPosition(placed.x, placed.y)
        }
        val previousDock = lastDockFrame
        val currentDock = dockFrame()
        if (previousDock != null && currentDock != null && manager.isVisible(OverlaySlot.DOCK)) {
            val config = preferences.dock.value.normalised()
            // The dock carries its position across a rotation exactly as the button does: a fraction already
            // remembered for the new orientation wins, otherwise the old screen's pixels are rescaled
            // proportionally and where they land is remembered — so the edge the user parked it against is
            // the edge it keeps on a screen of a different shape.
            val stored = config.positionFraction(portrait = currentDock.isPortrait)
            val placed = if (stored != null) {
                currentDock.fromFraction(PositionFraction(stored.first, stored.second), config.snapToEdge)
            } else {
                currentDock.rescaleFrom(previousDock, config.x, config.y, config.snapToEdge)
            }
            manager.move(OverlaySlot.DOCK, placed.x, placed.y)
            lastDockFrame = currentDock
            persistDockPlacement(currentDock, placed)
        }
        // The wheel handle stores one fraction rather than a pair per orientation, so a rotation simply
        // re-resolves it on the new screen; there is nothing to carry across and nothing to write back.
        val currentWheelButton = wheelButtonFrame()
        if (currentWheelButton != null && manager.isVisible(OverlaySlot.WHEEL_BUTTON)) {
            val config = preferences.wheel.value.normalised().button
            val placed = currentWheelButton.fromFraction(
                PositionFraction(config.xFraction, config.yFraction),
                snapToEdge = config.snapToEdge,
            )
            manager.move(OverlaySlot.WHEEL_BUTTON, placed.x, placed.y)
        }
        // The real wheel stores its centre, so the same re-resolution is a centre calculation rather
        // than a top-left placement.
        val currentWheelStick = manager.frameFor(OverlaySlot.WHEEL_STICK)
        if (currentWheelStick != null && manager.isVisible(OverlaySlot.WHEEL_STICK)) {
            val profile = wheel.state.value.effectiveProfile.normalised()
            val left = (profile.xFraction * currentWheelStick.screenWidth -
                currentWheelStick.windowWidth / 2f).roundToInt()
            val top = (profile.yFraction * currentWheelStick.screenHeight -
                currentWheelStick.windowHeight / 2f).roundToInt()
            val placed = currentWheelStick.clamp(left, top)
            manager.move(OverlaySlot.WHEEL_STICK, placed.x, placed.y)
        }
    }

    // ---------------------------------------------------------------------------------- windows

    /**
     * Adds the button, or moves the one that is up.
     *
     * The window is added once and the composable reads its own config from the preference flow, so
     * changing the size or the opacity recomposes rather than re-adding — see [OverlayWindows.move].
     * The position is applied from the outside because clamping and snapping need the screen, which the
     * composable deliberately knows nothing about.
     */
    private fun showButton(config: FloatingButtonConfig) {
        val manager = windows ?: return
        val frame = buttonFrame() ?: return
        lastButtonFrame = frame
        val placement = resolveButtonPlacement(frame, config)
        if (manager.isVisible(OverlaySlot.BUTTON)) {
            // Not while a finger is on it: a preference write landing mid-drag would otherwise pull the
            // button back to its stored coordinate from under the user.
            if (!draggingButton) manager.move(OverlaySlot.BUTTON, placement.x, placement.y)
            return
        }
        manager.show(
            slot = OverlaySlot.BUTTON,
            spec = OverlayWindowSpec(x = placement.x, y = placement.y, touchable = true),
            host = host,
        ) {
            val live by preferences.floatingButton.collectAsState()
            val tint by accent.collectAsState()
            val panelUp by panelOpen.collectAsState()
            val sheetUp by quickSheetOpen.collectAsState()
            val pickerUp by layoutPickerOpen.collectAsState()
            val dot by buttonThermalDot.collectAsState()
            val normalised = live.normalised()
            FloatingGameButton(
                config = normalised,
                accent = tint,
                positionProvider = ::buttonOffset,
                onDragTo = ::dragButtonTo,
                onDragFinished = ::finishButtonDrag,
                // One tap opens the full panel by default — the surface with every control on it — and the
                // quick sheet when the user has asked for the narrow one first. Either way the *other*
                // surface keeps the double tap, so preferring one never strands the other: the two simply
                // swap places. While the layout picker is up, a tap puts it away instead: the picker is
                // hanging off this button, and opening a second surface underneath it would bury it.
                onTap = {
                    when {
                        pickerUp -> closeLayoutPicker()
                        normalised.tapOpensPanel -> togglePanel()
                        else -> toggleQuickSheet()
                    }
                },
                // Wired live from the collected config, so changing either preference takes effect on the
                // next recomposition without the window being re-added. The panel's own double tap is only
                // armed when a single tap does not already open it.
                onDoubleTap = when {
                    pickerUp -> ::closeLayoutPicker
                    normalised.tapOpensPanel -> ::toggleQuickSheet
                    normalised.doubleTapForPanel -> ::togglePanel
                    else -> null
                },
                // Lit while any surface of the button's is up — all are "the button is open" as far as
                // the idle fade and the expanded look are concerned.
                isExpanded = panelUp || sheetUp || pickerUp,
                thermalDot = dot,
                // A held press is the layout picker. It is deliberately not the panel: a tap already
                // opens that, and a gesture that needs a second of stillness is the right place for a
                // change the user does not make mid-action very often.
                onLongPress = ::toggleLayoutPicker,
            )
        }
    }

    /**
     * The screen as the button sees it — measured from the live view when there is one, and from the
     * configured size in dp before it has been added.
     */
    private fun buttonFrame(): OverlayFrame? {
        val manager = windows ?: return null
        val margin = px(EDGE_MARGIN_DP)
        manager.frameFor(OverlaySlot.BUTTON, margin)?.let { return it }
        val size = px(preferences.floatingButton.value.normalised().sizeDp)
        return manager.frameFor(size, size, margin)
    }

    /**
     * Where the button belongs on [frame]: the fraction remembered for this orientation if there is one,
     * otherwise the stored pixels (spec §2).
     *
     * The fraction is the position that survives a rotation, so it wins whenever the user has placed the
     * button in this orientation. A config that has never been placed here — an older saved file, or the
     * first time the phone is turned this way — has no fraction, and the legacy pixel pair is exactly the
     * behaviour that shipped before, re-clamped to today's safe area.
     */
    private fun resolveButtonPlacement(frame: OverlayFrame, config: FloatingButtonConfig): OverlayPlacement {
        val fraction = config.positionFraction(portrait = frame.isPortrait)
        return if (fraction != null) {
            frame.fromFraction(PositionFraction(fraction.first, fraction.second), config.snapToEdge)
        } else {
            frame.place(config.x, config.y, config.snapToEdge)
        }
    }

    /** Where the button is right now, for a drag that must start from the window's real position. */
    private fun buttonOffset(): IntOffset {
        val live = windows?.positionOf(OverlaySlot.BUTTON)
        if (live != null) return IntOffset(live.x, live.y)
        val config = preferences.floatingButton.value
        return IntOffset(config.x, config.y)
    }

    /**
     * One drag frame: clamp to the screen and move the window. Nothing is written.
     *
     * A write per frame would be a keystore round trip per touch event, and snapping mid-drag would fight
     * the finger — both belong in [finishButtonDrag].
     */
    private fun dragButtonTo(x: Int, y: Int) {
        val manager = windows ?: return
        draggingButton = true
        // The panel and the sheet are both anchored to where the button was. Closing beats dragging a
        // stale anchor around.
        closePanel()
        closeQuickSheet()
        closeLayoutPicker()
        val clamped = buttonFrame()?.clamp(x, y) ?: return
        manager.move(OverlaySlot.BUTTON, clamped.x, clamped.y)
    }

    /** The finger lifted: snap if the user wants snapping, then persist once. */
    private fun finishButtonDrag(x: Int, y: Int) {
        val manager = windows ?: return
        draggingButton = false
        val config = preferences.floatingButton.value.normalised()
        val frame = buttonFrame() ?: return
        lastButtonFrame = frame
        val placed = frame.place(x, y, config.snapToEdge)
        manager.move(OverlaySlot.BUTTON, placed.x, placed.y)
        persistButtonPlacement(frame, placed)
    }

    /**
     * Stores where the button ended up as both the pixels for this screen and the fraction for this
     * orientation, from the placement that was actually applied so the two never disagree (spec §2).
     *
     * The fraction is taken of the placed position — after any snap — so what re-resolves on the next
     * rotation is the corner the button is sitting in, not the raw spot the finger left.
     */
    private fun persistButtonPlacement(frame: OverlayFrame, placed: OverlayPlacement) {
        val fraction = frame.fractionOf(placed.x, placed.y)
        preferences.updateButtonPlacement(
            x = placed.x,
            y = placed.y,
            portrait = frame.isPortrait,
            xFraction = fraction.xFraction,
            yFraction = fraction.yFraction,
        )
    }

    // ------------------------------------------------------------------------------------- dock

    /**
     * Adds the dock, or moves the one that is up.
     *
     * The floating button's twin ([showButton]): the window is added once and the composable reads its own
     * config from [SecurePreferenceStore.dock], so a size or opacity change recomposes rather than re-adds.
     * The position is applied from outside because clamping and snapping need the screen the composable
     * knows nothing about, and it is not re-applied under a finger — a preference write landing mid-drag
     * would otherwise pull the dock back to its stored coordinate from under it.
     */
    private fun showDock(config: DockConfig) {
        val manager = windows ?: return
        val frame = dockFrame() ?: return
        lastDockFrame = frame
        val placement = resolveDockPlacement(frame, config)
        if (manager.isVisible(OverlaySlot.DOCK)) {
            if (!draggingDock) manager.move(OverlaySlot.DOCK, placement.x, placement.y)
            return
        }
        manager.show(
            slot = OverlaySlot.DOCK,
            spec = OverlayWindowSpec(x = placement.x, y = placement.y, touchable = true),
            host = host,
        ) {
            val live by preferences.dock.collectAsState()
            val open by dockOpen.collectAsState()
            FloatingDock(
                config = live.normalised(),
                expanded = open,
                onTap = ::toggleDockPanel,
                onDragTo = ::dragDockTo,
                onDragFinished = ::finishDockDrag,
            )
        }
    }

    /**
     * The screen as the dock sees it — measured from the live view when there is one, and from the
     * configured size before it has been added.
     *
     * The estimate mirrors [FloatingDock]'s own geometry: a handle 1.6× as wide as it is tall (that file's
     * private `WIDTH_FACTOR`). It shapes only the very first, pre-measured frame, so any drift from that
     * constant costs at most one frame's clamp before the measured pass in [frameFor] corrects it.
     */
    private fun dockFrame(): OverlayFrame? {
        val manager = windows ?: return null
        val margin = px(EDGE_MARGIN_DP)
        manager.frameFor(OverlaySlot.DOCK, margin)?.let { return it }
        val height = px(preferences.dock.value.normalised().sizeDp)
        val width = (height * DOCK_WIDTH_FACTOR).roundToInt()
        return manager.frameFor(width, height, margin)
    }

    /**
     * Where the dock belongs on [frame]: the fraction remembered for this orientation if there is one,
     * otherwise the stored pixels — the same rotation-surviving rule the button follows
     * ([resolveButtonPlacement]).
     */
    private fun resolveDockPlacement(frame: OverlayFrame, config: DockConfig): OverlayPlacement {
        val fraction = config.positionFraction(portrait = frame.isPortrait)
        return if (fraction != null) {
            frame.fromFraction(PositionFraction(fraction.first, fraction.second), config.snapToEdge)
        } else {
            frame.place(config.x, config.y, config.snapToEdge)
        }
    }

    /**
     * One drag frame, folding [FloatingDock]'s raw screen coordinates into a window position.
     *
     * The button folds the drag inside its own composable and hands this service a finished window target;
     * the dock deliberately does not (see [FloatingDock]), so the fold lives here. On the first frame of a
     * gesture the grab offset — the gap between the finger and the window's top-left — is latched from where
     * the window actually is, so the handle does not jump to meet the finger. Every later frame is
     * `raw − offset`, clamped to the screen. Nothing is written and nothing snaps; both wait for
     * [finishDockDrag], for the reason [dragButtonTo] gives.
     */
    private fun dragDockTo(rawX: Float, rawY: Float) {
        val manager = windows ?: return
        val frame = dockFrame() ?: return
        val offset = dockGrabOffset ?: run {
            draggingDock = true
            // The expanded panel is anchored to where the handle was; dragging a stale anchor around is
            // worse than closing it.
            closeDockPanel()
            val origin = manager.positionOf(OverlaySlot.DOCK)
                ?: resolveDockPlacement(frame, preferences.dock.value.normalised())
            IntOffset(rawX.roundToInt() - origin.x, rawY.roundToInt() - origin.y).also {
                dockGrabOffset = it
            }
        }
        val clamped = frame.clamp(rawX.roundToInt() - offset.x, rawY.roundToInt() - offset.y)
        manager.move(OverlaySlot.DOCK, clamped.x, clamped.y)
    }

    /** The finger lifted: snap if the user wants snapping, then persist once, and drop the grab offset. */
    private fun finishDockDrag() {
        val manager = windows ?: return
        draggingDock = false
        dockGrabOffset = null
        val config = preferences.dock.value.normalised()
        val frame = dockFrame() ?: return
        lastDockFrame = frame
        val current = manager.positionOf(OverlaySlot.DOCK) ?: return
        val placed = frame.place(current.x, current.y, config.snapToEdge)
        manager.move(OverlaySlot.DOCK, placed.x, placed.y)
        persistDockPlacement(frame, placed)
    }

    /**
     * Stores where the dock ended up as both the pixels for this screen and the fraction for this
     * orientation, from the placement actually applied so the two never disagree — the dock's copy of
     * [persistButtonPlacement].
     */
    private fun persistDockPlacement(frame: OverlayFrame, placed: OverlayPlacement) {
        val fraction = frame.fractionOf(placed.x, placed.y)
        preferences.updateDockPlacement(
            x = placed.x,
            y = placed.y,
            portrait = frame.isPortrait,
            xFraction = fraction.xFraction,
            yFraction = fraction.yFraction,
        )
    }

    // ------------------------------------------------------------------------------------ wheel

    /**
     * Adds the High Sensitivity Wheel's handle, or moves the one that is up.
     *
     * The handle is the emergency control the feature is built around: it is restored from
     * [WheelButtonConfig] on every launch, and it stays on screen whether the wheel is armed or not. A
     * button that only existed while injection was running could not be used to stop injection after
     * something went wrong.
     *
     * The window is a fixed square of [WheelButtonConfig.sizeDp] and the composable reads its own config
     * from [SecurePreferenceStore.wheel], so a change of icon, opacity or fade recomposes rather than
     * re-adds. Its position is a fraction of the usable screen, like the floating button and the dock.
     */
    private fun showWheelButton(config: WheelButtonConfig) {
        val manager = windows ?: return
        val frame = wheelButtonFrame() ?: return
        val placement = frame.fromFraction(
            PositionFraction(config.xFraction, config.yFraction),
            snapToEdge = config.snapToEdge,
        )
        if (manager.isVisible(OverlaySlot.WHEEL_BUTTON)) {
            // Not while a finger is on it, for the reason every other draggable window here gives: a
            // preference write landing mid-drag would pull the handle off the finger.
            if (!draggingWheelButton) manager.move(OverlaySlot.WHEEL_BUTTON, placement.x, placement.y)
            return
        }
        manager.show(
            slot = OverlaySlot.WHEEL_BUTTON,
            spec = OverlayWindowSpec(x = placement.x, y = placement.y, touchable = true),
            host = host,
        ) {
            val live by preferences.wheel.collectAsState()
            // Only the fields this button draws are compared. The controller republishes diagnostics on
            // every injected sample, and recomposing the emergency switch at pointer rate would put
            // Compose work on the same main thread the injection path is using.
            val runtime by remember {
                wheel.state
                    .map { WheelButtonSurface(it.mode, it.arming, it.injector.status) }
                    .distinctUntilChanged()
            }.collectAsState(
                initial = wheel.state.value.let {
                    WheelButtonSurface(it.mode, it.arming, it.injector.status)
                },
            )
            WheelPowerButton(
                config = live.normalised().button,
                state = runtime.asRuntimeState(),
                positionProvider = ::wheelButtonOffset,
                onTap = { wheel.toggle() },
                onLongPress = { wheel.toggleQuickPanel() },
                onDragTo = ::dragWheelButtonTo,
                onDragFinished = ::finishWheelButtonDrag,
            )
        }
    }

    /** The screen as the wheel handle sees it, estimated before the view has been measured. */
    private fun wheelButtonFrame(): OverlayFrame? {
        val manager = windows ?: return null
        val margin = px(EDGE_MARGIN_DP)
        manager.frameFor(OverlaySlot.WHEEL_BUTTON, margin)?.let { return it }
        val size = px(preferences.wheel.value.normalised().button.sizeDp)
        return manager.frameFor(size, size, margin)
    }

    /** Where the handle is right now, for a drag that must start from the window's real position. */
    private fun wheelButtonOffset(): IntOffset {
        val live = windows?.positionOf(OverlaySlot.WHEEL_BUTTON)
        if (live != null) return IntOffset(live.x, live.y)
        val frame = wheelButtonFrame() ?: return IntOffset.Zero
        val config = preferences.wheel.value.normalised().button
        val placed = frame.fromFraction(
            PositionFraction(config.xFraction, config.yFraction),
            snapToEdge = config.snapToEdge,
        )
        return IntOffset(placed.x, placed.y)
    }

    /** One handle drag frame: clamp and move. Nothing is written until the finger lifts. */
    private fun dragWheelButtonTo(x: Int, y: Int) {
        val manager = windows ?: return
        draggingWheelButton = true
        // The quick panel hangs off the handle; dragging a stale anchor around is worse than closing it.
        closeWheelQuickPanel()
        val clamped = wheelButtonFrame()?.clamp(x, y) ?: return
        manager.move(OverlaySlot.WHEEL_BUTTON, clamped.x, clamped.y)
    }

    /** The finger lifted on the handle: clamp once more, then persist the fraction. */
    private fun finishWheelButtonDrag() {
        val manager = windows ?: return
        draggingWheelButton = false
        val frame = wheelButtonFrame() ?: return
        val current = manager.positionOf(OverlaySlot.WHEEL_BUTTON) ?: return
        val config = preferences.wheel.value.normalised().button
        val placed = frame.place(current.x, current.y, config.snapToEdge)
        manager.move(OverlaySlot.WHEEL_BUTTON, placed.x, placed.y)
        val fraction = frame.fractionOf(placed.x, placed.y)
        wheel.updateConfig { config ->
            config.copy(
                button = config.button.copy(
                    xFraction = fraction.xFraction,
                    yFraction = fraction.yFraction,
                ),
            )
        }
    }

    /**
     * Adds the real wheel, or moves the one that is up.
     *
     * A bounded square window, deliberately: a full-screen touchable layer would swallow every tap in the
     * game, and the wheel has no business being anywhere the user did not put it. The window is shown
     * only when [WheelController] has a live mode — in GAMING that means the injector has already
     * reported ready, so there is never a touchable ring that injects nothing.
     *
     * A change of diameter re-adds the window because [OverlayWindows.move] cannot resize; everything
     * else (style, accent, opacity, sensitivity readout) arrives through the collected flows.
     */
    private fun showWheelStick(runtime: WheelRuntimeState) {
        val manager = windows ?: return
        val profile = runtime.effectiveProfile.normalised()
        val size = px(profile.diameterDp).coerceAtLeast(1)
        val measured = manager.frameFor(OverlaySlot.WHEEL_STICK)
        if (measured != null && (measured.windowWidth != size || measured.windowHeight != size)) {
            manager.hide(OverlaySlot.WHEEL_STICK)
        }
        val frame = manager.frameFor(size, size)
        if (!frame.isMeasured) return
        // The profile stores the centre, because that is what the user aims at. The window is placed by
        // its top-left, because that is what WindowManager stores.
        val left = (profile.xFraction * frame.screenWidth - size / 2f).roundToInt()
        val top = (profile.yFraction * frame.screenHeight - size / 2f).roundToInt()
        val placement = frame.clamp(left, top)

        if (manager.isVisible(OverlaySlot.WHEEL_STICK)) {
            if (!draggingWheelStick) manager.move(OverlaySlot.WHEEL_STICK, placement.x, placement.y)
            return
        }
        manager.show(
            slot = OverlaySlot.WHEEL_STICK,
            spec = OverlayWindowSpec(
                x = placement.x,
                y = placement.y,
                width = size,
                height = size,
                touchable = true,
            ),
            host = host,
        ) {
            // The mode and the profile change rarely; the vector changes at the visual rate. Separating
            // them keeps a 120 Hz diagnostics publication from rebuilding the wheel canvas on top of the
            // live-frame redraw that is actually wanted.
            val surface by remember {
                wheel.state
                    .map { WheelSurfaceKey(it.mode, it.arming, it.quickPanelOpen, it.effectiveProfile) }
                    .distinctUntilChanged()
            }.collectAsState(initial = wheel.state.value.let {
                WheelSurfaceKey(it.mode, it.arming, it.quickPanelOpen, it.effectiveProfile)
            })
            val vector by wheel.liveFrame.collectAsState()
            WheelStick(
                profile = surface.profile,
                mode = surface.mode,
                liveFrame = vector,
                positionProvider = ::wheelStickOffset,
                onTouch = ::onWheelStickTouch,
                onDragTo = ::dragWheelStickTo,
                onDragFinished = ::finishWheelStickDrag,
                onUnlock = wheel::unlockPosition,
            )
        }
    }

    /**
     * The wheel stick's touch path, with the overlay hand-off around it.
     *
     * In GAMING the window is made `FLAG_NOT_TOUCHABLE` on DOWN, before the controller processes the
     * gesture. `InputDispatcher` keeps delivering the physical stream to a window it already latched even
     * after the flag changes, so the thumb stays connected to the wheel while the *injected* events can
     * reach the game underneath. The controller decides how long to wait for the flag and takes the wheel
     * down if the hand-off never succeeds. Touchability is restored on UP/CANCEL so the next gesture lands
     * on the wheel again.
     *
     * The injected stream is anchored at the wheel's centre, not the finger. That is what lets a wheel
     * placed over a game's existing joystick activate that joystick at the point the game expects; an
     * off-centre thumb no longer starts the game's touch outside its own activation area.
     *
     * Failure to apply the flag is a failed start: the wheel is switched off rather than left consuming
     * touches while injecting nothing.
     */
    private fun onWheelStickTouch(
        action: Int,
        x: Float,
        y: Float,
        eventTime: Long,
        downTime: Long,
    ): Boolean {
        val manager = windows
        val runtime = wheel.state.value
        if (action == MotionEvent.ACTION_DOWN && runtime.mode == WheelOperatingMode.GAMING) {
            if (!runtime.injector.canInject) {
                wheel.disengage(
                    "The injector is not ready. The wheel was switched off so the game stays playable.",
                )
                return true
            }
            if (manager?.setTouchable(OverlaySlot.WHEEL_STICK, false) != true) {
                wheel.disengage(
                    "The wheel could not leave touch mode. It was switched off so the game stays playable.",
                )
                return true
            }
        }
        val centre = wheelStickCentre()
        val consumed = wheel.onTouch(
            action,
            x,
            y,
            eventTime,
            downTime,
            originX = centre?.first ?: x,
            originY = centre?.second ?: y,
        )
        if (action == MotionEvent.ACTION_UP ||
            action == MotionEvent.ACTION_CANCEL ||
            (action == MotionEvent.ACTION_DOWN && !consumed)
        ) {
            // A UP can arrive while the first DOWN is still being handed to the game. Restoring
            // touchability here would make the hand-off retry land on the wheel itself, so the
            // controller's completion signal above is what puts the ring back into touch mode.
            if (!wheel.isGestureActive()) {
                manager?.setTouchable(OverlaySlot.WHEEL_STICK, true)
            }
        }
        return consumed
    }

    /** The wheel window's centre in screen pixels, or null before the window has been laid out. */
    private fun wheelStickCentre(): Pair<Float, Float>? {
        val manager = windows ?: return null
        val position = manager.positionOf(OverlaySlot.WHEEL_STICK) ?: return null
        val frame = manager.frameFor(OverlaySlot.WHEEL_STICK) ?: return null
        return (position.x + frame.windowWidth / 2f) to (position.y + frame.windowHeight / 2f)
    }

    /** Where the real wheel is right now, for a positioning drag. */
    private fun wheelStickOffset(): IntOffset {
        val live = windows?.positionOf(OverlaySlot.WHEEL_STICK)
        if (live != null) return IntOffset(live.x, live.y)
        return IntOffset.Zero
    }

    /** One positioning drag frame: clamp the wheel to the screen. Nothing is written until release. */
    private fun dragWheelStickTo(x: Int, y: Int) {
        val manager = windows ?: return
        draggingWheelStick = true
        val frame = manager.frameFor(OverlaySlot.WHEEL_STICK) ?: return
        val clamped = frame.clamp(x, y)
        manager.move(OverlaySlot.WHEEL_STICK, clamped.x, clamped.y)
    }

    /**
     * The positioning drag ended: persist the wheel centre as a fraction of the screen.
     *
     * Unlike the handle and the dock this is a centre, not a top-left — the wheel is a circle under a thumb
     * and its stored position is where the thumb aims, not where the window happens to begin.
     */
    private fun finishWheelStickDrag() {
        val manager = windows ?: return
        draggingWheelStick = false
        val frame = manager.frameFor(OverlaySlot.WHEEL_STICK) ?: return
        val current = manager.positionOf(OverlaySlot.WHEEL_STICK) ?: return
        val placed = frame.clamp(current.x, current.y)
        manager.move(OverlaySlot.WHEEL_STICK, placed.x, placed.y)
        val centreX = placed.x + frame.windowWidth / 2f
        val centreY = placed.y + frame.windowHeight / 2f
        wheel.updatePosition(
            xFraction = (centreX / frame.screenWidth.coerceAtLeast(1)).coerceIn(0f, 1f),
            yFraction = (centreY / frame.screenHeight.coerceAtLeast(1)).coerceIn(0f, 1f),
        )
    }

    /**
     * Opens the wheel's quick controls against its handle.
     *
     * Placed exactly as the floating button's quick sheet is: hugging the nearer screen edge and growing
     * down from the handle when there is room, up from it when there is not. The width is fixed and known
     * before layout, which is what lets x be exact; the height is not, which is why the upward case anchors
     * the bottom edge instead of estimating one.
     *
     * No watch is started: every value the panel draws comes from [WheelController.state] and
     * [SecurePreferenceStore.wheel], collected inside the window, and the panel has no session clock or
     * auto-close deadline to poll.
     */
    private fun showWheelQuickPanel() {
        val manager = windows ?: return
        if (manager.isVisible(OverlaySlot.WHEEL_QUICK_PANEL)) return
        val width = px(WHEEL_QUICK_PANEL_WIDTH_DP)
        val margin = px(EDGE_MARGIN_DP)
        val gap = px(PANEL_GAP_DP)
        val frame = manager.frameFor(width, 0, margin)
        val placement = manager.positionOf(OverlaySlot.WHEEL_BUTTON)
        val handle = manager.frameFor(OverlaySlot.WHEEL_BUTTON)
        val handleTop = placement?.y ?: 0
        val handleHeight = handle?.windowHeight ?: 0
        val handleCentreX = (placement?.x ?: 0) + (handle?.windowWidth ?: 0) / 2

        val onLeft = frame.isMeasured && handleCentreX < frame.screenWidth / 2
        val x = if (onLeft) margin else maxOf(margin, frame.maxX)

        val roomBelow = frame.screenHeight - (handleTop + handleHeight + gap) - margin
        val roomAbove = handleTop - gap - margin
        val below = !frame.isMeasured || roomBelow >= roomAbove
        val y = if (below) {
            (handleTop + handleHeight + gap).coerceAtLeast(margin)
        } else {
            (frame.screenHeight - (handleTop - gap)).coerceAtLeast(0)
        }

        val shown = manager.show(
            slot = OverlaySlot.WHEEL_QUICK_PANEL,
            spec = OverlayWindowSpec(
                x = x,
                y = y,
                width = width,
                touchable = true,
                dismissOnOutsideTouch = true,
                anchorBottom = !below,
            ),
            host = host,
        ) {
            val runtime by wheel.state.collectAsState()
            val config by preferences.wheel.collectAsState()
            WheelQuickPanel(
                state = runtime,
                profiles = config.normalised().profiles,
                onMode = wheel::setMode,
                onPower = { wheel.toggle() },
                onPrecision = wheel::setPrecision,
                onTurbo = wheel::setTurbo,
                onLock = { wheel.toggleLock() },
                onSensitivity = { wheel.nudgeSensitivity(it) },
                onSelectProfile = wheel::selectProfile,
                onOpenSettings = {
                    closeWheelQuickPanel()
                    openApp(Destination.Wheels.EXTERNAL)
                },
                onHideButton = {
                    closeWheelQuickPanel()
                    wheel.setButtonVisible(false)
                },
                onClose = { closeWheelQuickPanel() },
            )
        }
        // A window the platform refused must not leave the controller believing its panel is open: the
        // handle would draw as expanded with nothing under it.
        if (!shown) wheel.closeQuickPanel()
    }

    /** Takes the quick controls down. Safe to call when they are not up. */
    private fun closeWheelQuickPanel() {
        windows?.hide(OverlaySlot.WHEEL_QUICK_PANEL)
        if (wheel.state.value.quickPanelOpen) wheel.closeQuickPanel()
    }

    /**
     * The three fields [WheelPowerButton] actually draws, so diagnostics republishing does not recompose
     * the emergency switch at pointer rate.
     */
    private data class WheelButtonSurface(
        val mode: WheelOperatingMode,
        val arming: Boolean,
        val injector: InjectionBackendStatus,
    ) {
        /**
         * A runtime state with only those fields carried over. The button reads nothing else, and the
         * remaining defaults are the controller's own defaults rather than invented values.
         */
        fun asRuntimeState(): WheelRuntimeState = WheelRuntimeState(
            mode = mode,
            arming = arming,
            injector = InjectionState(status = injector),
        )
    }

    /** The handle was tapped: open the compact panel, or close it if it is already up. */
    private fun toggleDockPanel() {
        if (dockOpen.value) closeDockPanel() else openDockPanel()
    }

    /**
     * Opens the dock's compact panel (feature 1): the [DockPanel] anchored to the handle the user tapped.
     *
     * The floating button's [openQuickSheet] pattern, trimmed to the dock's needs. The panel hugs the screen
     * edge the handle's centre is nearer to and grows down from the handle's bottom when there is room, up
     * from it when there is not, so a dock parked in any corner opens a panel that stays on screen — and
     * neither the right-edge placement nor the upward growth needs the panel measured first, for the reasons
     * [openQuickSheet] gives. No watch is started, unlike the sheet: the dock panel has no session clock and
     * no §4 auto-close, and its toggles read their on-states live inside [DockPanelContent], so there is
     * nothing to poll. It closes on an outside tap ([DockPanelContent]) or a second handle tap
     * ([toggleDockPanel]).
     */
    private fun openDockPanel() {
        val manager = windows ?: return
        // The clear [startPanelWatch] makes, stated here because the dock has nowhere else to put it. A
        // structural refusal is remembered in [denied] so the second tap is prevented rather than repeated,
        // and an open is where that memory is dropped: by the time the user comes back to a surface they may
        // have granted the access it was refused for. The full panel does this in its watch; the dock starts
        // no watch at all (see below), so without this line a Magnifier refused once at the start of a
        // session would stay dimmed in the dock for the rest of it, with no way back short of killing the
        // service.
        denied.value = emptyMap()
        val config = preferences.dock.value.normalised()
        val width = px(config.panelWidthDp)
        val margin = px(EDGE_MARGIN_DP)
        val gap = px(PANEL_GAP_DP)
        val frame = manager.frameFor(width, 0, margin)
        val placement = manager.positionOf(OverlaySlot.DOCK)
        val handle = manager.frameFor(OverlaySlot.DOCK)
        val handleTop = placement?.y ?: 0
        val handleHeight = handle?.windowHeight ?: 0
        val handleCentreX = (placement?.x ?: 0) + (handle?.windowWidth ?: 0) / 2

        val onLeft = frame.isMeasured && handleCentreX < frame.screenWidth / 2
        val x = if (onLeft) margin else maxOf(margin, frame.maxX)

        val roomBelow = frame.screenHeight - (handleTop + handleHeight + gap) - margin
        val roomAbove = handleTop - gap - margin
        val below = !frame.isMeasured || roomBelow >= roomAbove
        val y = if (below) {
            (handleTop + handleHeight + gap).coerceAtLeast(margin)
        } else {
            (frame.screenHeight - (handleTop - gap)).coerceAtLeast(0)
        }

        val shown = manager.show(
            slot = OverlaySlot.DOCK_PANEL,
            spec = OverlayWindowSpec(
                x = x,
                y = y,
                width = width,
                touchable = true,
                dismissOnOutsideTouch = true,
                anchorBottom = !below,
            ),
            host = host,
        ) {
            DockPanelContent()
        }
        if (!shown) return
        dockOpen.value = true
        dockPanelWidthShown = config.panelWidthDp
    }

    /**
     * The dock panel's contents (features 4–5), built from the arrangement the user saved.
     *
     * Split out of [openDockPanel] so the `@OptIn` for the outside-touch filter sits on a composable, as
     * [QuickSheetContent] is split from [openQuickSheet]. What it draws is no longer a fixed five: §3.7.1
     * made the dock's contents a setting, so the two grids come from [DockConfig.actionOrder] and
     * [DockConfig.hiddenActions] through [DockActions.visibleOfKind], and each cell's behaviour comes from
     * [DockActionId.route] — neither decided here. This function's whole job is to turn pure answers into
     * [DockToggle]s and [DockAction]s.
     *
     * **Three gates, in this order, and the order is the design.**
     *
     * First, `dockCustomizationEnabled` off falls back to [DockActionId.DEFAULT_ORDER] rather than to
     * whatever the user last arranged. The switch hides the customisation screen, so with it off there is no
     * way to change the arrangement and no way to see what it is; drawing a saved one anyway would leave a
     * user who switched the feature off looking at a panel they cannot explain or edit. The shipped five is
     * the one arrangement that needs no screen to understand.
     *
     * Second, `quickActionsEnabled` off drops every [DockActionKind.ACTION] cell — [isGatedByQuickActions] —
     * and draws no chip, no ✕ and no sentence for them. That property's KDoc argues why this is a hide and
     * not a reason code, and the short of it is that seven greyed chips all carrying "switched off in
     * settings" is noise over a game rather than an explanation.
     *
     * Third, what survives both is drawn *whether or not the device can do it*, dimmed and carrying its
     * reason from [DockActionId.unavailableReason]. The quick sheet drops an unavailable pin; the dock keeps
     * it, because the dock is the surface the user arranged by hand and a control that silently vanished
     * would make the customisation screen and the live panel disagree about what is on it.
     *
     * On-states are read live from [OverlayController.desired] rather than from [panel], because the dock
     * panel starts no probe watch (see [openDockPanel]); availability is read from the four flows
     * [dockSignals] gathers for exactly that reason. Every cell routes through [onDockAction], so a tap here
     * persists the preference and updates every other surface in lockstep.
     *
     * [denied] wins over the computed reason wherever it has an entry. A structural refusal — a projection
     * the platform would not grant, a shell that is not there — is something that was *tried and refused*,
     * and that beats anything derivable in advance: [DockSignals] can say a device has a projection, and the
     * platform can still refuse this one.
     */
    @OptIn(ExperimentalComposeUiApi::class)
    @Composable
    private fun DockPanelContent() {
        val request by overlays.desired.collectAsState()
        val tint by accent.collectAsState()
        val config by preferences.dock.collectAsState()
        val settings by preferences.settings.collectAsState()
        val rates by dockRates.collectAsState()
        val layouts by savedHudLayouts.collectAsState()
        val profile by frontProfile.collectAsState()
        val gaming by coordinator.gaming.collectAsState()
        val capturing by capture.recording.collectAsState()
        val refused by denied.collectAsState()

        val tracked = gaming.playing != null
        val signals = dockSignals(
            settings = settings,
            rates = rates,
            savedLayouts = layouts,
            profile = profile,
            gameTracked = tracked,
            recording = capturing.isRecording,
        )
        // The arrangement, or the shipped one when the customisation screen is switched off — see the KDoc.
        val order = if (settings.dockCustomizationEnabled) {
            config.normalised().actionOrder
        } else {
            DockActionId.DEFAULT_ORDER
        }
        val hidden = if (settings.dockCustomizationEnabled) {
            config.normalised().hiddenActions
        } else {
            DockActionId.DEFAULT_HIDDEN
        }

        // One closure for both grids, so a cell's reason cannot be worked out one way for a toggle and
        // another way for a chip. Null means usable.
        val reasonFor: (DockActionId) -> String? = { id ->
            val route = id.route()
            val action = (route as? DockRoute.Overlay)?.action
            action?.let { refused[it] }
                ?: id.unavailableReason(signals)?.let { reason ->
                    dockReasonText(
                        reason = reason,
                        rates = rates,
                        triggerSwitchOn = settings.volumePointTriggerEnabled,
                        gameTracked = tracked,
                    )
                }
        }

        val toggles = DockActions.visibleOfKind(order, hidden, DockActionKind.TOGGLE).map { id ->
            val reason = reasonFor(id)
            DockToggle(
                label = id.label,
                // Read from the request rather than from the id, because a toggle cell's tick has to
                // describe the overlay that is actually up — which another surface may have changed since
                // this panel opened.
                isOn = isOverlayOn(id, request),
                onToggle = { onDockAction(id) },
                enabled = reason == null,
                reason = reason,
            )
        }
        val actions = if (settings.quickActionsEnabled) {
            DockActions.visibleOfKind(order, hidden, DockActionKind.ACTION).map { id ->
                val reason = reasonFor(id)
                DockAction(
                    label = id.label,
                    onRun = { onDockAction(id) },
                    enabled = reason == null,
                    reason = reason,
                )
            }
        } else {
            emptyList()
        }

        DockPanel(
            toggles = toggles,
            actions = actions,
            onClose = ::closeDockPanel,
            accent = tint,
            // The §4 close-on-outside-tap, the mechanism [QuickSheetContent] documents: ACTION_OUTSIDE
            // (from FLAG_WATCH_OUTSIDE_TOUCH) closes the panel and is consumed, while every other event
            // returns false so the panel's own toggles still receive their taps.
            modifier = Modifier.pointerInteropFilter { event ->
                if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                    closeDockPanel()
                    true
                } else {
                    false
                }
            },
        )
    }

    /**
     * Whether the overlay behind one dock toggle is on right now (§3.7.1, feature 5).
     *
     * The seven toggle cells read their tick from [OverlayRequest], and this is the one place that
     * correspondence is written. It leans on [DockActionId.route] for the mapping rather than repeating it —
     * `DockActionRoutesTest` already pins that a toggle cell routes to a toggle action — so the only thing
     * decided here is which field of the request each [OverlayAction] is stored in.
     *
     * The `when` over the action is exhaustive in the branches that matter and falls through to `false` for
     * the rest, which is the one `else` in this cluster and is honest: the panel's vocabulary is far larger
     * than the dock's, and the fall-through is only ever reached by an [OverlayAction] that is not an
     * overlay the request can hold — a one-shot like Screenshot, whose cell is a momentary chip with no tick
     * to draw. A toggle cell wired to one of those is already a compile-free mistake
     * `DockActionRoutesTest.a toggle cell always routes to a toggle action` catches, so this does not need to
     * catch it a second time.
     */
    private fun isOverlayOn(id: DockActionId, request: OverlayRequest): Boolean =
        when ((id.route() as? DockRoute.Overlay)?.action) {
            OverlayAction.CROSSHAIR -> request.crosshair
            OverlayAction.PILL -> request.pill
            OverlayAction.WHEEL -> request.wheel
            OverlayAction.HUD -> request.hud
            OverlayAction.MAGNIFIER -> request.magnifier
            OverlayAction.SCOUT -> request.scout
            OverlayAction.HUNT -> request.hunt
            else -> false
        }

    /**
     * The device-and-moment snapshot [DockActionId.unavailableReason] needs (§3.7.1, feature 5).
     *
     * Assembled from values already in hand and **nothing suspending**, which is the whole contract
     * [DockSignals] exists to make possible: the dock panel is a composable recomposing over a live game, so
     * every signal here is either a plain property read or a flow the service filled in [observe].
     *
     * Three of the eight fields are worth reading twice:
     *
     * - `hasHudLayout` comes from [savedHudLayouts] and not from [hudLayout], because that one is null
     *   whenever the HUD is not currently requested — so reading it would dim the HUD control in exactly the
     *   state the user is trying to leave.
     * - `selectableRates` stays null while [dockRates] is null *or* unreadable, and the two mean different
     *   things to the user; [dockReasonText] is where they are told apart.
     * - `triggerReady` is the composite gate, and it is built from the three things that are actually
     *   checkable here: the master preference, a game being tracked, and a profile carrying a
     *   [VolumeTriggerConfig] with at least one key bound. It deliberately does **not** consult
     *   [QuickTriggerCoordinator.armed] — that flag also depends on the accessibility service and on GameCore
     *   being the app in front, neither of which has anything to do with *placing* a point, and a chip dimmed
     *   because GameCore was in the background would be dimmed in the only state it is ever reached from.
     */
    private fun dockSignals(
        settings: AppSettings,
        rates: Observed<List<Float>>?,
        savedLayouts: Int?,
        profile: GameProfile?,
        gameTracked: Boolean,
        recording: Boolean,
    ): DockSignals {
        val trigger = profile?.volumeTrigger
        return DockSignals(
            captureSupported = capture.isSupported(),
            recording = recording,
            // Null — nothing has counted yet — is treated as "no layout", which is the permissive answer
            // here only in the sense that it dims rather than claims: the HUD control carries "no HUD layout
            // saved yet" for the instant before the first query lands, and the count arrives on the same
            // frame Room first publishes the table.
            hasHudLayout = (savedLayouts ?: 0) > 0,
            huntNeedsCapture = settings.huntFilter.needsCapture,
            selectableRates = rates?.valueOrNull?.size,
            triggerReady = settings.volumePointTriggerEnabled &&
                gameTracked &&
                trigger != null &&
                triggerKeyToPlace(trigger) != null,
            screenExtractionOffered = settings.screenExtractionEnabled,
            touchSamplingOffered = settings.touchSamplingEnabled,
        )
    }

    /**
     * One [DockUnavailableReason] turned into the sentence the cell shows (§3.7.1, feature 5).
     *
     * The service half of the split [DockUnavailableReason]'s own KDoc argues for: the pure layer names the
     * absence, this names it in words, and four of the seven words are string resources the full control
     * panel already shows for the same absence — so the dock and the panel cannot drift apart about what a
     * greyed Screenshot means.
     *
     * Exhaustive with **no `else`**, so a reason code added to that enum fails to build here rather than
     * reaching a cell as an empty sentence. Two branches narrow the code further than the code itself can,
     * which is the whole reason this is a function and not a lookup table:
     *
     * - [DockUnavailableReason.RATES_NOT_READ_YET] covers two states the pure layer cannot tell apart,
     *   because both leave the count null. A probe that has not run yet gets "Checking refresh rates…"; one
     *   that ran and could not read the mode list carries its own reason through
     *   [Observed.shortUnavailabilityText], exactly as `probePanel` does for the full panel's rate row.
     * - [DockUnavailableReason.TRIGGER_NOT_READY] is a composite of three, and they send the user to three
     *   different places: a switch in Settings, a wait for a game to be detected, or work to do in the
     *   profile editor. The order matters — the preference is checked first, because a user who switched the
     *   feature off is not waiting for a game.
     */
    private fun dockReasonText(
        reason: DockUnavailableReason,
        rates: Observed<List<Float>>?,
        triggerSwitchOn: Boolean,
        gameTracked: Boolean,
    ): String = when (reason) {
        DockUnavailableReason.CAPTURE_UNSUPPORTED -> getString(R.string.overlay_capture_unsupported)
        DockUnavailableReason.RECORDING_IN_PROGRESS -> getString(R.string.overlay_recording_in_progress)
        DockUnavailableReason.NO_HUD_LAYOUT -> getString(R.string.overlay_no_hud_layout)
        DockUnavailableReason.SINGLE_REFRESH_RATE -> getString(R.string.overlay_refresh_single_rate)
        DockUnavailableReason.RATES_NOT_READ_YET ->
            rates?.shortUnavailabilityText() ?: getString(R.string.overlay_refresh_rates_unknown)
        DockUnavailableReason.TRIGGER_NOT_READY -> when {
            !triggerSwitchOn -> getString(R.string.overlay_feature_switched_off)
            !gameTracked -> getString(R.string.overlay_trigger_no_game)
            else -> getString(R.string.overlay_trigger_not_ready)
        }
        DockUnavailableReason.FEATURE_SWITCHED_OFF -> getString(R.string.overlay_feature_switched_off)
    }

    /**
     * A press on one dock control, dispatched by [DockActionId.route] (§3.7.1, feature 5).
     *
     * The service end of the pure mapping, and the only place in this file that knows what a [DockRoute]
     * costs to perform. The `when` is exhaustive over all five routes with **no `else`** — a sixth added to
     * [DockRoute] fails to build here rather than becoming a chip that swallows the tap, which is the gate
     * that file was written around.
     *
     * Three of the five close the panel first, and each for its own reason rather than for tidiness.
     * [DockRoute.FullPanel] must, because both windows watch for an outside touch and the dock panel would
     * close the control panel the user just asked for. [DockRoute.TriggerPoint] must, because the placement
     * surface is full-screen and touchable and would otherwise be layered under a panel that is still taking
     * taps. [DockRoute.Screen] must, because the game is about to be swapped out and a panel left up would
     * come back on top of GameCore's own UI.
     *
     * The other two deliberately leave the panel open. An [DockRoute.Overlay] tap is the dock's bread and
     * butter — toggling the crosshair and watching its cell fill is the whole point of a panel whose cells
     * read their state live — and [DockRoute.NextRefreshRate] is a cycle the user steps through several taps
     * at a time, so closing on the first would make the other rates unreachable without re-opening.
     */
    private fun onDockAction(id: DockActionId) {
        when (val route = id.route()) {
            // Straight to the panel's own handler, never past it: the preference is written once and every
            // other surface follows, which is [DockRoute.Overlay]'s stated contract.
            is DockRoute.Overlay -> onAction(route.action)

            is DockRoute.FullPanel -> {
                closeDockPanel()
                openPanel()
            }

            // The pinned rate the controller last confirmed, stepped one mode up — or released past the top.
            // [nextDockRate] does the choosing; this only supplies what is held and what is offered, and
            // [onRate] does the rest exactly as the full panel's rate chips do.
            is DockRoute.NextRefreshRate ->
                onRate(nextDockRate(current = pinnedRate, offered = dockRates.value?.valueOrNull.orEmpty()))

            is DockRoute.TriggerPoint -> {
                closeDockPanel()
                openTriggerPlacement()
            }

            is DockRoute.Screen -> {
                closeDockPanel()
                openApp(destinationFor(route.screen))
            }
        }
    }

    /**
     * One [DockScreen] turned into the destination token [MainActivity] validates against (§3.7.1, feature 5).
     *
     * The second of the two compile-time gates [DockScreen]'s KDoc describes. That enum is pure and knows
     * nothing of intents; this is where a member of it becomes one of `MainActivity`'s `EXTRA_DESTINATION`
     * strings, and the `when` is exhaustive with **no `else`** so a screen added there is a build failure
     * here rather than an unrecognised token that lands the user on the dashboard.
     *
     * Each token is read from [MainActivity]'s own constant rather than typed out, so the closed set the
     * activity validates against and the set the dock can reach are the same set by construction.
     */
    private fun destinationFor(screen: DockScreen): String = when (screen) {
        DockScreen.SYSTEM_STATS -> MainActivity.DESTINATION_PERFORMANCE
        DockScreen.SCREEN_EXTRACTION -> MainActivity.DESTINATION_SCREEN_EXTRACTION
        DockScreen.TOUCH_SAMPLING -> MainActivity.DESTINATION_SAMPLING_MONITOR
    }

    /** Collapses the dock panel back to its handle. The header ✕, an outside tap and a second handle tap all land here. */
    private fun closeDockPanel() {
        dockOpen.value = false
        windows?.hide(OverlaySlot.DOCK_PANEL)
    }

    /**
     * Rebuilds the open dock panel when the user changes the width it should be drawn at (§3.7.1, feature 4).
     *
     * [syncPanelLayout] for the dock, and a close-and-reopen for the same reason that one is: the width is
     * not a property of the plate, it is a property of the *window*. [openDockPanel] hands it to
     * [OverlayWindowSpec] and derives the x coordinate from it — a panel hugging the right edge is placed at
     * `frame.maxX`, which is the screen width minus this one — so [OverlayWindows.resize], which moves a
     * window without re-specifying it, would narrow a right-hand panel and leave it floating a gap away from
     * the edge it is supposed to be against. Re-opening re-derives both.
     *
     * This is what makes the customisation screen's width slider a live preview rather than a number, exactly
     * as [applyPanelWidth] does for the floating button's panel. Guarded on the panel being open and on the
     * width having actually changed, and that second guard is the load-bearing one: this runs from
     * [reconcile], which fires on every emission of [SecurePreferenceStore.dock] — including the x and y a
     * drag of the handle rewrites on every frame the finger moves. Without it, dragging the dock would tear
     * the panel down and re-add it dozens of times a second.
     */
    private fun syncDockPanelWidth(widthDp: Int) {
        if (!dockOpen.value || dockPanelWidthShown == widthDp) return
        closeDockPanel()
        openDockPanel()
    }

    // --------------------------------------------------------------- in-game trigger-point placement

    /**
     * Which volume key the dock's Trigger control places a point for (§3.7.1).
     *
     * One key, chosen here, and the reason it is one key is worth stating because it is a limitation and not
     * an oversight. The placement surface is an aiming layer whose whole design argument is that it carries
     * as little chrome as possible — one plate, two buttons, nothing between the user and the thing they are
     * trying to put a mark on. A key selector on it would add two more tap targets to the surface and a
     * decision to a gesture that should be "point at the fire button, press Done".
     *
     * So the rule is the one that puts the user in front of the work that is actually outstanding: of the
     * keys bound in this game, prefer the first that has **no point yet** — the half-finished binding
     * [VolumeTriggerBinding.point]'s own KDoc describes, which is the state a user who just bound a key is
     * in — and otherwise take the first bound key so the control re-places rather than doing nothing. Volume
     * Up is asked about first, so the choice is stable rather than depending on which key was bound first.
     *
     * **The limitation, plainly:** a player who has already placed points for *both* keys can only re-place
     * Volume Up from the dock. The profile editor remains the way to place or re-place either one, and the
     * placement plate names the key it is placing ("Bound to Volume Up") so this is never silent — the user
     * is told which binding they are editing before they commit to it.
     *
     * Null means there is nothing to place: no key is bound in this game, which is exactly the state
     * [DockUnavailableReason.TRIGGER_NOT_READY] dims the control for and the profile editor is the cure for.
     */
    private fun triggerKeyToPlace(config: VolumeTriggerConfig): VolumeTriggerButton? {
        val bound = listOf(VolumeTriggerButton.VOLUME_UP, VolumeTriggerButton.VOLUME_DOWN)
            .filter { config.binding(it) != null }
        return bound.firstOrNull { config.binding(it)?.point == null } ?: bound.firstOrNull()
    }

    /** The user-facing name of one volume key, for the placement plate and nothing else. */
    private fun triggerKeyLabel(button: VolumeTriggerButton): String = when (button) {
        VolumeTriggerButton.VOLUME_UP -> "Volume Up"
        VolumeTriggerButton.VOLUME_DOWN -> "Volume Down"
    }

    /**
     * The point the §3.7.1 mark should be drawn at, or null for the five reasons there is nothing to mark.
     *
     * All five nulls are ordinary states and none is an error: the master switch is off, no game is tracked,
     * the tracked game has no profile, that profile carries no trigger config or has switched its own
     * per-game trigger off, or the key the dock would place has no point placed yet.
     *
     * The per-game [VolumeTriggerConfig.enabled] is checked as well as the global one, because they mean
     * different things — the global switch is "this feature exists on this phone", the per-game one is "this
     * key does this in this game" — and a mark drawn over a game whose own trigger is off would point at a
     * button that nothing is going to press.
     *
     * Takes its three facts as parameters rather than reading the flows itself, which is what lets the same
     * answer be computed in two places that have to agree: [reconcile] reads the flows' current values to
     * decide whether the window exists at all, while the composable inside it reads the same flows through
     * `collectAsState` so that a point moved slides the mark. A composable that called a function reading
     * `.value` would subscribe to nothing and the mark would freeze where it was first drawn.
     */
    private fun triggerPointFor(
        settings: AppSettings,
        playing: String?,
        profile: GameProfile?,
    ): FractionPoint? {
        if (!settings.volumePointTriggerEnabled) return null
        if (playing == null) return null
        val config = profile?.volumeTrigger?.normalised() ?: return null
        if (!config.enabled) return null
        val key = triggerKeyToPlace(config) ?: return null
        return config.binding(key)?.point
    }

    /** [triggerPointFor] against the flows as they stand, for [reconcile]'s window gate. */
    private fun markedTriggerPoint(): FractionPoint? = triggerPointFor(
        settings = preferences.settings.value,
        playing = coordinator.gaming.value.playing,
        profile = frontProfile.value,
    )

    /**
     * Adds the mark showing where the bound volume key presses, once, and leaves it alone (§3.7.1).
     *
     * [showCrosshair]'s shape exactly, and for its reason: the window goes up once and the composable inside
     * it reads the point from the flows, so a point moved — by the placement surface below, or by the profile
     * editor on another screen — slides the mark across the glass instead of tearing a window down and
     * putting another one up. The two are siblings in behaviour as well as in look; this is a sticker on the
     * glass that never takes a touch, which is why [OverlaySlot.TRIGGER_MARKER] is declared
     * `FLAG_NOT_TOUCHABLE` and why that flag is load-bearing here beyond the usual: the mark sits *exactly
     * on* the thing the trigger presses, which in a game is a fire button.
     *
     * The point is re-derived inside the window through [triggerPointFor] — the same function [reconcile]
     * gates on — so a mark can never be drawn at a point the gate would have refused to show, and the window
     * surviving one frame longer than the point does draws nothing rather than drawing a stale mark.
     */
    private fun showTriggerMarker() {
        val manager = windows ?: return
        if (manager.isVisible(OverlaySlot.TRIGGER_MARKER)) return
        manager.show(OverlaySlot.TRIGGER_MARKER, OverlayWindowSpec(fullScreen = true), host) {
            val tint by accent.collectAsState()
            val settings by preferences.settings.collectAsState()
            val profile by frontProfile.collectAsState()
            val gaming by coordinator.gaming.collectAsState()
            val point = triggerPointFor(
                settings = settings,
                playing = gaming.playing,
                profile = profile,
            )
            point?.let { TriggerPointMarker(point = it, accent = tint) }
        }
    }

    // ----------------------------------------------------------------- screen-read counters

    /**
     * Asks for the calibration surface, through consent when no projection is held yet.
     *
     * The surface needs a projection (to learn the glyphs and then to read them), and the consent sheet
     * cannot be raised over a full-screen touchable layer. So the request is split: this opens consent,
     * [openScreenReadCalibration] runs once a projection is live. When one is already live there is no
     * edge to wait for, and the surface opens immediately.
     */
    private fun requestScreenReadCalibration() {
        val packageName = coordinator.gaming.value.playing
        if (packageName == null) {
            toast(getString(R.string.overlay_screen_read_no_game))
            return
        }
        closePanel()
        pendingScreenReadAtMillis = SystemClock.elapsedRealtime()
        if (capture.hasProjection()) {
            pendingScreenReadPackage = null
            lifecycleScope.launch { openScreenReadCalibration(packageName) }
            return
        }
        pendingScreenReadPackage = packageName
        startCapture(CapturePurpose.PREPARE_SCREEN_READ)
    }

    /**
     * Opens the calibration surface for the game that was asked for, once a projection exists.
     *
     * The saved calibration is only a seed. A row made on another screen size is still read for its values,
     * but its rectangles are not reused: the composable's `matching` check falls back to defaults for the
     * current display, because moving yesterday's boxes onto a resized screen is how a number ends up being
     * read from the wrong pixels.
     */
    private suspend fun openScreenReadCalibration(packageName: String) {
        val manager = windows ?: return
        if (manager.isVisible(OverlaySlot.SCREEN_READ_CALIBRATION)) return
        val metrics = displayReader.mirrorMetrics()
        if (metrics.widthPixels <= 0 || metrics.heightPixels <= 0) {
            toast(getString(R.string.overlay_screen_read_failed))
            return
        }
        // The live sampler cannot run under this layer: the scrim and the two boxes change the pixels the
        // counters occupy. Remember what it was reading so Cancel can put it back, then take it down.
        screenReadResumeCalibration = if (capture.screenReadRunning.value) {
            screenReads.calibrationFor(packageName)
        } else {
            null
        }
        capture.stopScreenRead()
        capture.holdScreenRead()
        val initial = screenReads.latestFor(packageName)
        capture.resetScreenReadCalibration()
        showScreenReadCalibration(packageName = packageName, initial = initial, seed = null)
    }

    /**
     * Puts the calibration surface up.
     *
     * `FLAG_SECURE` through [OverlayWindowSpec.secure] is load-bearing rather than defensive: the boxes are
     * positioned over the game's own counters, so a screenshot taken while this is up would capture the
     * pixels the user is aiming at.
     */
    private fun showScreenReadCalibration(
        packageName: String,
        initial: ScreenReadCalibration?,
        seed: CounterSetup?,
    ) {
        val manager = windows ?: return
        val metrics = displayReader.mirrorMetrics()
        if (metrics.widthPixels <= 0 || metrics.heightPixels <= 0) {
            toast(getString(R.string.overlay_screen_read_failed))
            return
        }
        screenReadCalibrationPackage = packageName
        screenReadCalibrationInitial = initial
        val shown = manager.show(
            OverlaySlot.SCREEN_READ_CALIBRATION,
            OverlayWindowSpec(fullScreen = true, touchable = true, secure = true),
            host,
        ) {
            val state by capture.screenReadCalibration.collectAsState()
            val tint by accent.collectAsState()
            val profile by frontProfile.collectAsState()
            ScreenReadCalibrationOverlay(
                gameLabel = profile?.label ?: packageName,
                displayWidth = metrics.widthPixels,
                displayHeight = metrics.heightPixels,
                densityDpi = metrics.densityDpi,
                initial = initial,
                seedSetup = seed,
                state = state,
                accent = tint,
                onLearn = ::learnScreenReadCounters,
                onSave = { setup, bank -> saveScreenReadCalibration(packageName, setup, bank) },
                onForget = { forgetScreenReadCalibration(packageName) },
                onReset = {
                    capture.resetScreenReadCalibration()
                    screenReadSetupInFlight = null
                },
                onCancel = { cancelScreenReadCalibration() },
            )
        }
        if (!shown) {
            // The window manager refused the layer. Nothing can be drawn or learned, so the held consent
            // goes back to whatever it was doing before the tap.
            toast(getString(R.string.overlay_screen_read_failed))
            cancelScreenReadCalibration()
        }
    }

    /**
     * Hides the surface and asks the capture service for a short learn pass.
     *
     * The window is hidden *before* the service captures: a full-screen layer over the game would cover the
     * counters it is trying to read, and the scrim — light as it is — would change the pixel values the
     * glyphs are learned from.
     */
    private fun learnScreenReadCounters(setup: CounterSetup) {
        screenReadSetupInFlight = setup
        windows?.hide(OverlaySlot.SCREEN_READ_CALIBRATION)
        capture.resetScreenReadCalibration()
        if (!capture.hasProjection()) {
            capture.failScreenReadCalibration(getString(R.string.overlay_screen_read_consent_lost))
            return
        }
        try {
            ContextCompat.startForegroundService(
                this,
                ScreenRecordingService.screenReadCalibrationIntentFor(this, setup),
            )
        } catch (refused: IllegalStateException) {
            capture.failScreenReadCalibration(getString(R.string.overlay_screen_read_failed))
        } catch (denied: SecurityException) {
            capture.failScreenReadCalibration(getString(R.string.overlay_screen_read_failed))
        }
    }

    /**
     * Saves what was learned and starts the live sampler on the same consent.
     *
     * The row is written before the sampler starts so a process death between the two leaves a calibration
     * the next launch can use, rather than glyphs that existed only in memory. A failed start does not
     * discard the row: the number is still valid, and the reason it could not run is shown.
     */
    private fun saveScreenReadCalibration(
        packageName: String,
        setup: CounterSetup,
        bank: com.gamecore.core.screenread.GlyphBank,
    ) {
        lifecycleScope.launch {
            val metrics = displayReader.mirrorMetrics()
            if (metrics.widthPixels <= 0 || metrics.heightPixels <= 0) {
                toast(getString(R.string.overlay_screen_read_failed))
                return@launch
            }
            val calibration = ScreenReadCalibration(
                packageName = packageName,
                displayWidth = metrics.widthPixels,
                displayHeight = metrics.heightPixels,
                densityDpi = metrics.densityDpi,
                setup = setup,
                bank = bank,
                updatedAtMillis = System.currentTimeMillis(),
            )
            screenReads.save(calibration)
            // The row on disk is now what the surface would prefill from, whether the sampler starts or
            // not. Keeping the old row here would offer Forget for a calibration that no longer exists
            // and lose the values the user just confirmed if the surface has to come back.
            screenReadCalibrationInitial = calibration
            // The new calibration replaces whatever the interrupted sampler was using; resuming the old
            // bank after a successful save would undo the save.
            screenReadResumeCalibration = null
            // Gone before the sampler starts, for the reason the learn pass hides it too: a secure layer
            // still composited is read as black, and the first vote window would be built from nothing.
            windows?.hide(OverlaySlot.SCREEN_READ_CALIBRATION)
            if (capture.startScreenRead(calibration)) {
                screenReadCalibrationPackage = null
                screenReadCalibrationInitial = null
                screenReadSetupInFlight = null
                capture.releaseScreenReadHold()
                toast(getString(R.string.overlay_screen_read_started))
            } else {
                // The row is kept — the rectangles and glyphs are valid even when this device refuses a
                // second capture surface — and the surface comes back with the reason so the user can
                // retry or cancel instead of being left with a hidden window and a held projection.
                val reason = capture.screenReadValues.value.reason
                    ?: getString(R.string.overlay_screen_read_failed)
                capture.holdScreenRead()
                capture.failScreenReadCalibration(reason)
                showScreenReadCalibration(
                    packageName = packageName,
                    initial = screenReadCalibrationInitial,
                    seed = screenReadSetupInFlight,
                )
                toast(reason)
            }
        }
    }

    /**
     * Starts a saved calibration through the capture service.
     *
     * The service has to be foreground before the display is created, and the calibration is read
     * there rather than passed in: rectangles are display pixels and a glyph bank is a large blob, so
     * neither belongs in an Intent.
     */
    private fun startScreenReadService(packageName: String) {
        try {
            ContextCompat.startForegroundService(
                this,
                ScreenRecordingService.screenReadStartIntentFor(this, packageName),
            )
        } catch (refused: IllegalStateException) {
            // The platform will not run the service. The HUD carries the reader's reason; there is
            // nothing to toast for a reading that was started without the user tapping anything.
        } catch (denied: SecurityException) {
            // Same.
        }
    }

    /**
     * Stops the live sampler now and asks the capture service to settle its notification.
     *
     * The local stop makes the HUD drop the number on the same frame; the intent is what lets the
     * service leave the foreground. Without it a game switch would leave the screen-read notification
     * up behind no reader at all.
     */
    private fun stopScreenReadService() {
        val wasActive = capture.screenReadRunning.value || capture.screenReadHeld.value
        capture.stopScreenRead()
        capture.releaseScreenReadHold()
        if (!wasActive) return
        try {
            ContextCompat.startForegroundService(
                this,
                ScreenRecordingService.intentFor(this, CapturePurpose.STOP_SCREEN_READ),
            )
        } catch (refused: IllegalStateException) {
            // Already gone; the sampler is down either way.
        } catch (denied: SecurityException) {
            // Same.
        }
    }

    /** Removes every calibration for this game, on every screen it was made for. */
    private fun forgetScreenReadCalibration(packageName: String) {
        // Resuming the row that is about to be deleted would recreate the live reading Forget just removed.
        cancelScreenReadCalibration(resumePrevious = false)
        lifecycleScope.launch { screenReads.deleteFor(packageName) }
    }

    /**
     * Takes the calibration surface down and lets the held projection go.
     *
     * The stop intent goes through the capture service rather than `stopService` here: a recording or a
     * feed may be sharing the projection, and only that service knows what is left to host. When no
     * projection is held there is nothing to stop and the local flags are the whole of it.
     */
    private fun cancelScreenReadCalibration(resumePrevious: Boolean = true) {
        val hadProjection = capture.hasProjection()
        // Before the local flags are cleared: this is what tells the capture service it has a
        // notification to settle. A projection that was revoked while the surface was up leaves
        // `hasProjection` false but the held flag true, and stopping on that flag alone would leave
        // the mediaProjection service foreground behind nothing.
        val wasActive = capture.screenReadRunning.value || capture.screenReadHeld.value
        val resume = if (resumePrevious) screenReadResumeCalibration else null
        screenReadCalibrationPackage = null
        screenReadCalibrationInitial = null
        screenReadSetupInFlight = null
        screenReadResumeCalibration = null
        windows?.hide(OverlaySlot.SCREEN_READ_CALIBRATION)
        capture.resetScreenReadCalibration()
        capture.stopScreenRead()
        // A reading that was live before the surface opened comes back on the same consent. Only when it
        // was actually live: a resume with no previous sampler would arm a feature the user never turned on.
        val metrics = displayReader.mirrorMetrics()
        if (resume != null && hadProjection &&
            metrics.widthPixels > 0 && metrics.heightPixels > 0 &&
            resume.matches(metrics.widthPixels, metrics.heightPixels, metrics.densityDpi) &&
            capture.startScreenRead(resume)
        ) {
            capture.releaseScreenReadHold()
            return
        }
        capture.releaseScreenReadHold()
        if (!wasActive) return
        try {
            ContextCompat.startForegroundService(
                this,
                ScreenRecordingService.intentFor(this, CapturePurpose.STOP_SCREEN_READ),
            )
        } catch (refused: IllegalStateException) {
            // The projection is already gone; there is nothing left to keep alive.
        } catch (denied: SecurityException) {
            // Same.
        }
    }

    /**
     * Opens the full-screen surface the player aims through to place a trigger point (§3.7.1).
     *
     * The dock's Trigger chip lands here, and this is the whole of the "without entering the app" promise:
     * the point is placed over the running game, on the thing it is meant to press, with the game still
     * visible underneath. Placing it in the profile editor means placing it on a blank rectangle from memory,
     * which is how a mark ends up two centimetres from the fire button.
     *
     * Three things are decided before the window goes up, and each is a refusal rather than a best effort:
     *
     * - The key, by [triggerKeyToPlace]. No key bound in this game means nothing to place, and the chip is
     *   already dimmed for exactly that — this re-checks rather than trusting the chip, because the profile
     *   can change between the panel drawing and the tap landing.
     * - The seed point, which is the key's current point or null. Null makes the surface start at the centre
     *   of the screen, which is [TriggerPointPlacement]'s own default and the only honest starting place for
     *   a point that has never been placed.
     * - Nothing else. No probe, no shell read, no capture. The surface is geometry over the game.
     *
     * **Why the fraction needs no rotation maths here.** The window is `fullScreen`, so it is the display in
     * its *current* rotation, which is the same frame `QuickTriggerCoordinator.inject` resolves the stored
     * fraction against — it passes the live rotation as both `captureRotation` and `currentRotation`, because
     * a binding stores a fraction and no rotation. Placing in the frame the user is looking at and firing in
     * the frame the user is looking at is what makes the point survive a turn of the phone: the fraction
     * means the same corner of what is on screen either way. Pushing the committed fraction through
     * [com.gamecore.domain.trigger.TapCoordinateMapper] on the way *in* would be converting a value into
     * itself, and the honest version of that is this paragraph rather than a redundant call.
     */
    private fun openTriggerPlacement() {
        val manager = windows ?: return
        if (manager.isVisible(OverlaySlot.TRIGGER_PLACEMENT)) return
        val config = frontProfile.value?.volumeTrigger?.normalised() ?: return
        val key = triggerKeyToPlace(config) ?: return
        val seed = config.binding(key)?.point
        manager.show(
            OverlaySlot.TRIGGER_PLACEMENT,
            OverlayWindowSpec(fullScreen = true, touchable = true),
            host,
        ) {
            val tint by accent.collectAsState()
            TriggerPointPlacement(
                initialPoint = seed,
                accent = tint,
                keyLabel = triggerKeyLabel(key),
                onCommit = { point ->
                    // Closed before the write, not after: the write is a suspend round-trip through Room and
                    // leaving an aiming layer up over the game while it lands would have the user tapping at
                    // a game they cannot reach. The point is already in hand, so nothing is lost by closing
                    // first — and if the save fails the mark simply does not appear, which is the state the
                    // user was in before they started.
                    closeTriggerPlacement()
                    persistTriggerPoint(key, point)
                },
                onCancel = ::closeTriggerPlacement,
            )
        }
    }

    /**
     * Takes the placement surface down. Its own Done and Cancel, and [reconcile]'s stop branch, all land here.
     *
     * Hiding the window is the whole of it — there is no stored "placing" preference to clear, deliberately:
     * a full-screen touchable layer that could be restored by a service restart is a layer that could come
     * back up over a game the user is no longer placing anything in.
     */
    private fun closeTriggerPlacement() {
        windows?.hide(OverlaySlot.TRIGGER_PLACEMENT)
    }

    /**
     * Writes a placed point onto the tracked game's own profile (§3.7.1).
     *
     * Read–modify–write through [GameProfileRepository], and every part of that is deliberate. The profile is
     * re-read inside the coroutine rather than taken from [frontProfile], because the user has been aiming at
     * their game for a few seconds and anything could have written to that row in the meantime — a profile
     * edited on another screen, a different game coming to the front. Re-reading and copying the one field
     * this owns is what keeps a placement from reverting someone else's change.
     *
     * The game is resolved once, *before* the coroutine, from whatever was being tracked when Done was
     * pressed, and the profile is then fetched for that package rather than for whatever is in front by the
     * time the read lands. That ordering is what keeps a point from being written onto the wrong game when
     * the player alt-tabs between the tap and the write.
     *
     * Only [VolumeTriggerBinding.point] is touched. The press mode and the hold length belong to the profile
     * editor and are not asked about here, so an existing binding keeps its gesture and a key with no binding
     * at all gets a default one — which is the only way the key could have been bound for this to be
     * reachable, since [triggerKeyToPlace] returns null otherwise.
     *
     * The per-game [VolumeTriggerConfig.enabled] is switched **on** by a placement, and that is a judgement
     * worth naming: a user who has just aimed at their fire button and pressed Done has said what they want
     * as plainly as a switch could, and leaving the config off would store the point and then do nothing with
     * it — the placement would look like it had failed. The global master switch is *not* touched; that one is
     * the user's statement about the whole feature and no in-game gesture may flip it.
     */
    private fun persistTriggerPoint(button: VolumeTriggerButton, point: FractionPoint) {
        val playing = coordinator.gaming.value.playing ?: return
        lifecycleScope.launch {
            val profile = profiles.profileFor(playing) ?: return@launch
            val config = (profile.volumeTrigger ?: VolumeTriggerConfig.DEFAULT).normalised()
            val binding = (config.binding(button) ?: VolumeTriggerBinding())
                .copy(point = point.normalised())
            val updated = when (button) {
                VolumeTriggerButton.VOLUME_UP -> config.copy(enabled = true, up = binding)
                VolumeTriggerButton.VOLUME_DOWN -> config.copy(enabled = true, down = binding)
            }
            profiles.save(profile.copy(volumeTrigger = updated.normalised()))
            // No reconcile() here: saving emits on the repository's flow, the collector in observe() reconciles
            // on that emission, and the mark appears from there. Reconciling here as well would do the work
            // twice and — worse — would do it from the stale `frontProfile` this write has not reached yet.
        }
    }

    /**
     * Adds the pill, or moves the one that is up.
     *
     * Clamped, never snapped: the pill is not draggable over a game — its position comes from the overlay
     * settings screen — so the only job here is keeping a coordinate stored on one screen size on screen
     * at another. Before the first layout the frame has no window size to clamp against, which leaves the
     * user's coordinate untouched; the next reconcile has the measured width and does it properly.
     */
    private fun showPill(config: OverlayConfig) {
        val manager = windows ?: return
        val frame = manager.frameFor(OverlaySlot.PILL) ?: manager.frameFor(0, 0)
        lastPillFrame = frame
        val placement = frame.clamp(config.pillX, config.pillY)
        if (manager.isVisible(OverlaySlot.PILL)) {
            manager.move(OverlaySlot.PILL, placement.x, placement.y)
            return
        }
        manager.show(
            slot = OverlaySlot.PILL,
            spec = OverlayWindowSpec(x = placement.x, y = placement.y),
            host = host,
        ) {
            val readings by pillReadings.collectAsState()
            val live by preferences.overlay.collectAsState()
            val dot by buttonThermalDot.collectAsState()
            PerformancePill(readings = readings, config = live.normalised(), thermalDot = dot)
        }
    }

    /**
     * Fills the plugin-module slots from the registry and clears the rest.
     *
     * The zip against [OverlaySlot.PLUGIN_MODULES] is the second of two independent caps on this feature.
     * The registry already trims its list to `PluginOverlayModule.MAX_MODULES_ON_SCREEN`; this cannot
     * draw past the end of the slot list whatever that constant happens to say. Both would have to be
     * raised before a plugin could put a fourth window on screen, and a test pins the two equal so
     * neither can drift away from the other.
     *
     * Leftover slots are hidden rather than left alone. A module that stops being allowed — its plugin
     * disabled, its overlay permission revoked, its data scope withdrawn, the kill switch thrown — has to
     * leave the screen on the same reconcile that noticed, and the registry expresses every one of those
     * as a shorter list.
     */
    private fun showPluginModules(manager: OverlayWindows) {
        val modules = pluginRegistry.activeOverlayModules.value
        OverlaySlot.PLUGIN_MODULES.forEachIndexed { index, slot ->
            val active = modules.getOrNull(index)
            if (active == null) {
                liveModules.remove(slot)
                manager.hide(slot)
            } else {
                showPluginModule(manager, slot, active)
            }
        }
    }

    /**
     * Draws one plugin module: a small, fixed-size, untouchable window at a fraction of the screen.
     *
     * Three things here are the plugin boundary rather than layout preferences:
     *
     *  - **`touchable = false`.** The window cannot take a touch from the game underneath it. The codec
     *    has already refused every node type that could want one, so a plugin is stopped twice over —
     *    which is the right number of times for the one window whose content a third party supplies. It
     *    is also what keeps a plugin from creating a dead zone over someone's game.
     *  - **An explicit width and height** out of [ModuleSize]'s closed set, where every other window in
     *    this file uses `WRAP_CONTENT`. Wrapping lets the content decide the window's size, and the
     *    content is the one part GameCore did not write — a long enough string would become a wide
     *    enough window. Fixed dp from an enum cannot grow.
     *  - **A fraction, not pixels.** [PositionFraction] means the same thing after a rotation and on a
     *    tablet, which a pixel coordinate out of a plugin's JSON would not. `snapToEdge = false` because
     *    a module is not draggable: there is no gesture for a snap to resolve, and snapping something the
     *    user cannot move would quietly relocate it away from where its author put it.
     *
     * Opacity is applied to the content with [Modifier.alpha] rather than to the window, so the floor the
     * codec clamps to is the floor that actually renders — a window alpha and a content alpha would
     * compose and could land below it.
     *
     * The position is computed before the unchanged check so an already-live module can be moved: a
     * rotation changes the frame without changing the module, and [OverlayWindows.move] re-places the
     * window without restarting its composition.
     */
    private fun showPluginModule(manager: OverlayWindows, slot: OverlaySlot, active: ActiveOverlayModule) {
        val module = active.module
        val width = px(module.size.widthDp)
        val height = px(module.size.heightDp)
        val frame = manager.frameFor(width, height)
        val placement = frame.fromFraction(
            fraction = PositionFraction(module.anchor.xFraction, module.anchor.yFraction),
            snapToEdge = false,
        )
        if (liveModules[slot] == active && manager.isVisible(slot)) {
            manager.move(slot, placement.x, placement.y)
            return
        }
        val content = module.content
        val opacity = module.opacityPercent / 100f
        val shown = manager.show(
            slot = slot,
            spec = OverlayWindowSpec(
                x = placement.x,
                y = placement.y,
                width = width,
                height = height,
                touchable = false,
            ),
            host = host,
        ) {
            val readings by hudReadings.collectAsState()
            val motion by motionFrame.collectAsState()
            PluginNodeTree(
                node = content,
                stats = { id -> pluginStatValue(id, readings, motion) },
                modifier = Modifier.alpha(opacity),
            )
        }
        // Recorded only if the window actually attached. `show` returns false when the overlay permission
        // is gone or the host is down, and claiming a module is live when it is not would leave the next
        // reconcile moving a window that does not exist instead of trying to add it again.
        if (shown) liveModules[slot] = active else liveModules.remove(slot)
    }

    /**
     * One plugin module's stat, resolved against the host's own readings.
     *
     * Null means "no reading", and the renderer draws its own em dash for it — so an unavailable figure
     * looks the same whether the device has no such sensor, the sampler has not ticked yet, or the id was
     * not one GameCore knows. That is the honest rendering; the alternative is a zero, and a module
     * reading `0°C` would be worse than one reading nothing at all.
     *
     * A plugin never names a [HudStat]. It names one of [ModuleStat]'s six ids and the translation lives
     * here, in the service, at the boundary — which is what lets GameCore add, rename or re-source a
     * [HudStat] without breaking a plugin somebody already installed.
     */
    private fun pluginStatValue(
        id: String,
        readings: Map<HudStat, StatReading>,
        motion: MotionFrame,
    ): String? {
        val stat = ModuleStat.fromId(id) ?: return null
        stat.motionReading()?.let { reading ->
            // Motion has no HudStat and never enters the StatReading map: resolve it straight from
            // the frame to a display string (null = sensor absent, so the renderer draws its em dash).
            return MotionReadingReader.read(reading, motion).display()
        }
        val hud = stat.hudStatOrNull() ?: return null
        val reading = readings[hud] ?: return null
        return if (reading.isAvailable) reading.display() else null
    }

    /**
     * The host reading behind each stat the performance monitor serves, or null for a motion stat
     * (which [motionReading] resolves instead — motion comes from the sensor sampler, not the monitor
     * snapshot).
     *
     * Exhaustive with no `else`, so adding a [ModuleStat] is a compile error here rather than a stat that
     * silently never resolves.
     */
    private fun ModuleStat.hudStatOrNull(): HudStat? = when (this) {
        ModuleStat.FPS -> HudStat.FRAME_RATE
        ModuleStat.CPU -> HudStat.CPU_USAGE
        ModuleStat.GPU -> HudStat.GPU_USAGE
        ModuleStat.GPU_CLOCK -> HudStat.GPU_CLOCK
        ModuleStat.RAM -> HudStat.RAM_USAGE
        ModuleStat.BATTERY -> HudStat.BATTERY_LEVEL
        // Battery temperature rather than CPU: `HudStat.CPU_TEMPERATURE.isAlwaysAvailable` is false
        // because most devices expose no CPU thermal zone, and a module's single "temp" should be the
        // reading that exists everywhere rather than the one that is missing on most phones. The plugin
        // asked for a temperature, not for a particular sensor, and `thermals` is the scope whose own
        // description is "Temperature and battery readings".
        ModuleStat.TEMP -> HudStat.BATTERY_TEMPERATURE
        // Motion has no HudStat — it is sampled from MotionSampler, not the performance monitor — so it
        // resolves through motionReading() instead.
        ModuleStat.ROTATION_RATE, ModuleStat.MOVEMENT -> null
    }

    /**
     * The [MotionReading] behind a motion stat, or null for a stat the performance monitor serves.
     * Exhaustive with no `else` for the same reason [hudStatOrNull] is.
     */
    private fun ModuleStat.motionReading(): MotionReading? = when (this) {
        ModuleStat.ROTATION_RATE -> MotionReading.ROTATION_RATE
        ModuleStat.MOVEMENT -> MotionReading.MOVEMENT
        ModuleStat.FPS, ModuleStat.CPU, ModuleStat.GPU, ModuleStat.GPU_CLOCK,
        ModuleStat.RAM, ModuleStat.BATTERY, ModuleStat.TEMP -> null
    }

    /**
     * The host stats the plugin modules on screen are displaying — what [publishReadings] samples for
     * them and what [streamReadings]'s gate turns into a term.
     *
     * Derived from each module's content, never from its existence: `requiredStats` is empty for a module
     * with no stat node, so a decorative one adds nothing to sample and cannot start the loop.
     */
    private fun pluginModuleStats(): List<HudStat> =
        pluginRegistry.activeOverlayModules.value
            .flatMap { it.module.requiredStats }
            .mapNotNull { it.hudStatOrNull() }
            .distinct()

    /**
     * The Instant Replay save controls (§3.6): the status chip above the "Save last N" pill, up while the
     * rolling buffer runs and gone when it stops. A touchable window — the one overlay besides the button
     * and panel that takes touches, because the save is an action and not a decoration — so it is a small
     * deliberate dead zone, centred along the top edge and present only for as long as the buffer it saves.
     *
     * Self-anchored, unlike the pill and button: it holds no user coordinate and is never dragged, so it is
     * centred by gravity ([OverlayWindowSpec.centerHorizontal]) at a fixed top margin rather than clamped to
     * a stored position. Added once and left — the [OverlayWindows.isVisible] guard stops a reconcile fired
     * by some other state from removing and re-adding the window, which would restart its composition
     * mid-save. The live inputs — a thermal pause, a save in flight, the window being held — are read inside
     * the content with `collectAsState`, so the chip and pill recompose from the real capture state without
     * the window being moved or re-added.
     */
    private fun showReplayPill() {
        val manager = windows ?: return
        if (manager.isVisible(OverlaySlot.REPLAY)) return
        manager.show(
            slot = OverlaySlot.REPLAY,
            spec = OverlayWindowSpec(
                x = 0,
                y = px(REPLAY_PILL_TOP_MARGIN_DP),
                touchable = true,
                centerHorizontal = true,
            ),
            host = host,
        ) {
            val paused by capture.replayPaused.collectAsState()
            val saving by capture.replaySaving.collectAsState()
            val windowSeconds by capture.replayWindowSeconds.collectAsState()
            val tint by accent.collectAsState()
            // The two states reachable while the buffer runs: healthy (Buffering) and a self-clearing thermal
            // pause (PausedOverheating). Consent is held — the buffer could not have started without it — and
            // the storage guard and blocked-capture detection are not wired to a live flow on this path, so
            // their inputs are the honest "not the reason we are showing this": permission yes, storage
            // available, not blocked. The chip's other three states belong to the settings screen.
            val chip = replayChip(
                enabled = true,
                hasPermission = true,
                storage = StorageVerdict.Available,
                blocked = false,
                thermalPaused = paused,
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                InstantReplayChip(chip = chip)
                InstantReplaySavePill(
                    bufferSeconds = windowSeconds,
                    // A tap routes through the same capture path every action uses; the buffer holds the
                    // projection, so startCapture reaches the recording service directly rather than the
                    // consent sheet. The bare intent carries an empty display name, letting the saver name it.
                    onSaveClip = { startCapture(CapturePurpose.SAVE_REPLAY_CLIP) },
                    // Disabled while paused — the buffer is retaining no fresh footage, so there is nothing
                    // new to keep — with the chip beside it naming why (§10). A save in flight drops the tap.
                    enabled = !paused,
                    saving = saving,
                    accent = tint,
                )
            }
        }
    }

    /**
     * Adds the crosshair window once and leaves it alone.
     *
     * The composable reads the preset from [crosshairPreset], so editing a design in the crosshair editor
     * redraws this window instead of replacing it. That is what makes the editor's live preview *over the
     * game* smooth rather than a flicker per slider movement.
     */
    private fun showCrosshair() {
        val manager = windows ?: return
        if (manager.isVisible(OverlaySlot.CROSSHAIR)) return
        manager.show(OverlaySlot.CROSSHAIR, OverlayWindowSpec(fullScreen = true), host) {
            val preset by crosshairPreset.collectAsState()
            preset?.let { CrosshairOverlay(preset = it) }
        }
    }

    /** As [showCrosshair], for the HUD: added once, redrawn from [hudLayout] and [hudReadings]. */
    private fun showHud() {
        val manager = windows ?: return
        if (manager.isVisible(OverlaySlot.HUD)) return
        manager.show(OverlaySlot.HUD, OverlayWindowSpec(fullScreen = true), host) {
            val layout by hudLayout.collectAsState()
            val readings by hudReadings.collectAsState()
            val live by preferences.overlay.collectAsState()
            layout?.let { HudOverlay(layout = it, readings = readings, mode = live.hudDisplayMode) }
        }
    }

    /**
     * As [showCrosshair], for the magnifier: added once, redrawn as the feed delivers frames.
     *
     * The pixels come from [ScreenCaptureController.magnifierFrame], collected here as state so a new
     * frame recomposes this window rather than re-adding it. It draws nothing until the first frame
     * arrives, so a window shown the instant the request turns on — before the feed, or through the
     * consent it waits on — is simply a transparent, non-touchable sheet until there is something to draw.
     */
    private fun showMagnifier() {
        val manager = windows ?: return
        if (manager.isVisible(OverlaySlot.MAGNIFIER)) return
        manager.show(OverlaySlot.MAGNIFIER, OverlayWindowSpec(fullScreen = true), host) {
            val frame by capture.magnifierFrame.collectAsState()
            MagnifierOverlay(frame = frame)
        }
    }

    /**
     * As [showMagnifier], for the Scout pane: added once, redrawn as the feed delivers frames.
     *
     * Draws from the same [ScreenCaptureController.magnifierFrame] the loupe does — they are one feed on one
     * projection — and reads its zoom factor and dark-scene lift from settings, collected here so a change on
     * the Scout screen redraws this window rather than re-adding it. Like the loupe it draws nothing until the
     * first frame arrives, so a window shown before the feed — or through the consent it waits on — is a
     * transparent, non-touchable sheet until there is a crop to lift.
     */
    private fun showScout() {
        val manager = windows ?: return
        if (manager.isVisible(OverlaySlot.SCOUT)) return
        manager.show(OverlaySlot.SCOUT, OverlayWindowSpec(fullScreen = true), host) {
            val frame by capture.magnifierFrame.collectAsState()
            val settings by preferences.settings.collectAsState()
            ScoutOverlay(
                frame = frame,
                factor = settings.scoutZoomTenths / 10f,
                liftPercent = settings.scoutLiftPercent,
            )
        }
    }

    /**
     * As [showMagnifier], for the Hunt grade: added once, redrawn as the grade or the feed changes.
     *
     * The chosen grade is read from settings and collected here, so switching it on the Hunt screen redraws
     * this window in place. Only the capture grades read [ScreenCaptureController.magnifierFrame]; the
     * capture-free [HuntFilter.MOVIE] ignores the frame and tints GameCore's own glass, which is why
     * reconcile() never starts the feed for it. A capture grade shown before its first frame draws nothing —
     * the same transparent sheet the loupe is until the feed catches up.
     */
    private fun showHunt() {
        val manager = windows ?: return
        if (manager.isVisible(OverlaySlot.HUNT)) return
        manager.show(OverlaySlot.HUNT, OverlayWindowSpec(fullScreen = true), host) {
            val frame by capture.magnifierFrame.collectAsState()
            val settings by preferences.settings.collectAsState()
            HuntOverlay(filter = settings.huntFilter, frame = frame)
        }
    }

    /**
     * As [showCrosshair], for the wheels feel-guide: added once, redrawn from settings.
     *
     * Grouped with the crosshair rather than the loupe because that is what it is — a `FLAG_NOT_TOUCHABLE`
     * sticker on GameCore's own glass that reads nothing from the game and holds no feed. Its ring radius is a
     * user preference, collected here so a drag on the wheels screen redraws this window rather than replacing
     * it.
     */
    private fun showWheel() {
        val manager = windows ?: return
        if (manager.isVisible(OverlaySlot.WHEEL)) return
        manager.show(OverlaySlot.WHEEL, OverlayWindowSpec(fullScreen = true), host) {
            val settings by preferences.settings.collectAsState()
            WheelOverlay(radiusPercent = settings.wheelGuideRadiusPercent)
        }
    }

    /**
     * Tells [OverlayController] what is actually on screen, and re-titles the notification to match.
     *
     * Only when it changed. The status is recomputed on every reconcile, and a reconcile happens on every
     * drag frame; re-posting an identical notification sixty times a second is not free and shows up as a
     * notification-shade flicker on some ROMs.
     */
    private fun publishStatus() {
        val manager = windows
        val visible = manager?.visible ?: emptySet()
        val next = OverlayStatus(
            serviceRunning = true,
            buttonVisible = OverlaySlot.BUTTON in visible,
            pillVisible = OverlaySlot.PILL in visible,
            crosshairVisible = OverlaySlot.CROSSHAIR in visible,
            hudVisible = OverlaySlot.HUD in visible,
            wheelButtonVisible = OverlaySlot.WHEEL_BUTTON in visible,
            wheelStickVisible = OverlaySlot.WHEEL_STICK in visible,
            hasPermission = manager?.canDraw() ?: false,
        )
        if (next == status) return
        status = next
        overlays.report(next)
        refresh()
    }

    // ------------------------------------------------------------------------------------ panel

    private fun togglePanel() {
        if (panelOpen.value) closePanel() else openPanel()
    }

    /**
     * Opens the panel directly against the floating button.
     *
     * Below it when there is room, above it when there is not, and centred on it horizontally — the panel
     * belongs to that button, and a panel that appears somewhere else on screen makes the user look for
     * what they just opened.
     *
     * Neither y is an estimate, and neither needs the panel's height, which is the one measurement that
     * cannot be known before it is laid out: opening downwards is `buttonBottom + gap` with the window's
     * top edge anchored, and opening upwards is `screenHeight - (buttonTop - gap)` with its *bottom* edge
     * anchored — see [OverlayWindowSpec.anchorBottom]. The window system then does the subtraction with
     * the real measurement.
     *
     * What the height does decide is how much of the panel fits, so the room on the chosen side is passed
     * down as the panel's cap. A button parked near the bottom of the screen gets a shorter, scrolling
     * panel rather than one whose last row of buttons is under the edge.
     *
     * The width, by contrast, is the user's and is known before anything is drawn — which is what lets the
     * x above be exact. [panelWidthFor] is what keeps a figure chosen on a portrait settings screen from
     * opening a panel wider than the landscape game it opens over.
     *
     * None of the above applies to [PanelLayoutStyle.SPLIT_EDGES] or [PanelLayoutStyle.TURBO_DECK],
     * which is why they leave through [openSplitPanel] and [openTurboDeckPanel] before any of it runs:
     * those layouts are not positioned from the button, take the whole screen rather than the room beside
     * it, and derive their own width. The branch is here rather than inside the composable because it is
     * a difference in the *window*, not in what is drawn in it.
     */
    private fun openPanel() {
        // The panel supersedes the sheet — a double tap, or the sheet's "More", brings the full surface up
        // and the narrow one has to go, or both would be touchable at once. Covers the edge layouts too,
        // which are only ever reached through here.
        if (quickSheetOpen.value) closeQuickSheet()
        if (layoutPickerOpen.value) closeLayoutPicker()
        val config = preferences.floatingButton.value.normalised()
        when (config.panelLayout) {
            PanelLayoutStyle.TURBO_WINGS -> {
                openTurboPanel()
                return
            }
            PanelLayoutStyle.SPLIT_EDGES -> {
                openSplitPanel()
                return
            }
            PanelLayoutStyle.TURBO_DECK -> {
                openTurboDeckPanel()
                return
            }
            PanelLayoutStyle.CENTERED -> Unit
        }
        val manager = windows ?: return
        val widthDp = panelWidthFor(config.panelWidthDp)
        panelWidth.value = widthDp
        val width = px(widthDp)
        val margin = px(EDGE_MARGIN_DP)
        val gap = px(PANEL_GAP_DP)
        val frame = manager.frameFor(width, 0, margin)
        val placement = manager.positionOf(OverlaySlot.BUTTON)
        val button = manager.frameFor(OverlaySlot.BUTTON)
        val buttonTop = placement?.y ?: 0
        val buttonHeight = button?.windowHeight ?: 0
        val buttonCentreX = (placement?.x ?: 0) + (button?.windowWidth ?: 0) / 2

        val roomBelow = frame.screenHeight - (buttonTop + buttonHeight + gap) - margin
        val roomAbove = buttonTop - gap - margin
        // Below unless below is both too thin to be worth it and worse than above: the user asked for the
        // panel under the icon, so above is the exception rather than the better half of a coin toss.
        val below = !frame.isMeasured || roomBelow >= px(PANEL_MIN_ROOM_DP) || roomBelow >= roomAbove
        val maxHeightDp = dp(if (below) roomBelow else roomAbove)
        val shown = manager.show(
            slot = OverlaySlot.PANEL,
            spec = OverlayWindowSpec(
                // `maxOf` because `maxX` is floored at zero: on a screen narrower than the panel the
                // margin is above it, and `coerceIn` with a bound below its floor throws.
                x = (buttonCentreX - width / 2).coerceIn(margin, maxOf(margin, frame.maxX)),
                y = if (below) {
                    buttonTop + buttonHeight + gap
                } else {
                    (frame.screenHeight - (buttonTop - gap)).coerceAtLeast(0)
                },
                width = width,
                touchable = true,
                dismissOnOutsideTouch = true,
                anchorBottom = !below,
            ),
            host = host,
        ) {
            PanelContent(maxHeightDp = maxHeightDp)
        }
        if (!shown) return
        startPanelWatch(PanelLayoutStyle.CENTERED)
    }

    /**
     * The full panel's UI, wired to the same handlers the split panel and the sheet use (§5).
     *
     * Split out of [openPanel] so the `@OptIn` for the chip composables sits on a composable, and so the
     * whole controls map — which reads both [panel] and [nowPlaying] — is built where those two are
     * collected. The map is a **projection**: every `enabled`/`reason`/on-state is a read of the
     * [OverlayPanelState] `probePanel` already filled, and every slot points at an existing handler
     * ([onAction], [onSliderLevel], [onPreset], …) unchanged, so nothing here decides what a control does.
     */
    @Composable
    private fun PanelContent(maxHeightDp: Int) {
        val state by panel.collectAsState()
        val readings by pillReadings.collectAsState()
        val playing by nowPlaying.collectAsState()
        val apps by quickApps.collectAsState()
        val tint by accent.collectAsState()
        val tab by panelTab.collectAsState()
        val progress by endProgress.collectAsState()
        val live by panelWidth.collectAsState()
        val redline by redlineSkin.collectAsState()

        val track = playing as? NowPlaying.Track
        FullPanel(
            tab = tab,
            onTabSelected = { panelTab.value = it },
            gameLabel = state.gameLabel,
            clock = state.sessionElapsed.orEmpty(),
            controls = panelControls(state, tint, live),
            readings = readings,
            quickApps = apps,
            onLaunchApp = ::onLaunchApp,
            mediaPlaying = track != null,
            mediaPreviousEnabled = track?.canSkipPrevious == true,
            mediaPlayPauseEnabled = track?.canPlayPause == true,
            mediaNextEnabled = track?.canSkipNext == true,
            mediaIsPlaying = track?.isPlaying == true,
            onMediaPrevious = { onMedia(MediaCommand.PREVIOUS) },
            onMediaPlayPause = { onMedia(MediaCommand.PLAY_PAUSE) },
            onMediaNext = { onMedia(MediaCommand.NEXT) },
            endHoldProgress = progress,
            endEnabled = OverlayAction.STOP_SESSION !in state.unavailable,
            endReason = state.unavailable[OverlayAction.STOP_SESSION],
            onEndPressStart = ::onEndPressStart,
            onEndPressRelease = ::onEndPressRelease,
            onClose = ::closePanel,
            maxHeightDp = maxHeightDp,
            accent = tint,
            redline = redline,
        )
    }

    /**
     * The full panel's controls, keyed by tab (§5) — a projection of [OverlayPanelState], nothing more.
     *
     * Every control's `enabled` is `action !in state.unavailable`, its `reason` is `state.unavailable[..]`
     * (drawn once, by the panel's `ControlSlot`, so the [OverlayToggle]/[OverlaySlider] inside is passed
     * `enabled` but `reason = null`), and a toggle's on-state is `action in state.active`. Every slot fires
     * an **existing** handler — [onAction], [onSliderLevel], [onPreset]/[onAspect]/[onRate]/[onCrosshair*]
     * — so nothing here changes what a control does (§0). Two SESSION ids (`end_session`, `media_row`) are
     * not in this map: [FullPanel] draws them with its own footer and media row.
     *
     * The expandable rows (colour presets, aspect, refresh, crosshair chips) are drawn **inline** under
     * their toggle rather than behind the old long-press, because a tabbed panel has the room and a hidden
     * gesture in a redesigned surface is a control the user has to be told about. The old `*Expanded`
     * flags and the long-press stay live for the SPLIT_EDGES [OverlayControlPanel], untouched.
     */
    private fun panelControls(
        state: OverlayPanelState,
        accent: Color,
        widthDp: Int,
    ): Map<PanelTab, List<PanelControl>> {
        fun toggle(id: String, action: OverlayAction): PanelControl = PanelControl(
            id = id,
            label = action.label,
            enabled = state.isUsable(action),
            reason = state.unavailable[action],
        ) {
            OverlayToggle(
                label = action.label,
                checked = action in state.active,
                onCheckedChange = { onAction(action) },
                modifier = Modifier.fillMaxWidth(),
                enabled = state.isUsable(action),
                accent = accent,
            )
        }

        fun slider(id: String, level: OverlayLevel): PanelControl {
            val levelState = state.levelFor(level)
            return PanelControl(
                id = id,
                label = level.label,
                enabled = levelState.isUsable,
                reason = levelState.detail,
            ) {
                OverlaySlider(
                    label = level.label,
                    value = (levelState.value ?: level.range.first).toFloat(),
                    min = level.range.first.toFloat(),
                    max = level.range.last.toFloat(),
                    step = 1f,
                    unit = "",
                    onValueChange = { onSliderLevel(level, it, markInteraction = false) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = levelState.isUsable,
                    // The app-wide formatter, so a hue reads "+90°" / "0°" and an unread level reads "--"
                    // exactly as the colour editor and the old panel show it — one formatter, not two.
                    valueText = levelState.value?.let { level.format(it) } ?: "--",
                    accent = accent,
                )
            }
        }

        return mapOf(
            PanelTab.DISPLAY to listOf(
                slider("brightness", OverlayLevel.BRIGHTNESS),
                PanelControl(
                    id = "colour",
                    label = OverlayAction.COLOR.label,
                    enabled = state.isUsable(OverlayAction.COLOR),
                    reason = state.unavailable[OverlayAction.COLOR],
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OverlayToggle(
                            label = OverlayAction.COLOR.label,
                            checked = OverlayAction.COLOR in state.active,
                            onCheckedChange = { onAction(OverlayAction.COLOR) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = state.isUsable(OverlayAction.COLOR),
                            accent = accent,
                        )
                        // The three quick colour sliders and the saved presets, inline (the tile above
                        // opens the full editor). Sliders are signed — a saturation reads "−40%", a hue "+90°".
                        OverlayLevel.entries.filter { it.isColour }.forEach { level ->
                            val levelState = state.levelFor(level)
                            OverlaySlider(
                                label = level.label,
                                // Neutral (the range's midpoint) for an unread colour level, so an unknown
                                // hue parks mid-track rather than reading as fully anticlockwise; the "--"
                                // readout carries that it is unknown.
                                value = (levelState.value ?: (level.range.first + level.range.last) / 2).toFloat(),
                                min = level.range.first.toFloat(),
                                max = level.range.last.toFloat(),
                                step = 1f,
                                unit = if (level == OverlayLevel.HUE) "°" else "%",
                                onValueChange = { onSliderLevel(level, it, markInteraction = false) },
                                modifier = Modifier.fillMaxWidth(),
                                signed = true,
                                enabled = levelState.isUsable,
                                valueText = levelState.value?.let { level.format(it) } ?: "--",
                                accent = accent,
                            )
                        }
                        PresetChips(state = state, accent = accent, widthDp = widthDp, onPreset = ::onPreset)
                    }
                },
                PanelControl(
                    id = "aspect_ratio",
                    label = OverlayAction.ASPECT.label,
                    enabled = state.isUsable(OverlayAction.ASPECT),
                    reason = state.unavailable[OverlayAction.ASPECT],
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OverlayToggle(
                            label = OverlayAction.ASPECT.label,
                            checked = OverlayAction.ASPECT in state.active,
                            onCheckedChange = { onAction(OverlayAction.ASPECT) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = state.isUsable(OverlayAction.ASPECT),
                            accent = accent,
                        )
                        // Between the tile and the shapes: the scale is why the tile is lit, so it reads as
                        // the tile's own footnote rather than a caption on the stretch chips below it.
                        state.resolutionOverride?.let { ResolutionScaleNote(scale = it, accent = accent) }
                        AspectChips(state = state, accent = accent, widthDp = widthDp, onAspect = ::onAspect)
                    }
                },
                PanelControl(
                    id = "refresh_rate",
                    label = OverlayAction.REFRESH_RATE.label,
                    enabled = state.isUsable(OverlayAction.REFRESH_RATE),
                    reason = state.unavailable[OverlayAction.REFRESH_RATE],
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OverlayToggle(
                            label = OverlayAction.REFRESH_RATE.label,
                            checked = OverlayAction.REFRESH_RATE in state.active,
                            onCheckedChange = { onAction(OverlayAction.REFRESH_RATE) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = state.isUsable(OverlayAction.REFRESH_RATE),
                            accent = accent,
                        )
                        RateChips(state = state, accent = accent, widthDp = widthDp, onRate = ::onRate)
                    }
                },
                toggle("rotation", OverlayAction.ROTATION_LOCK),
            ),
            PanelTab.OVERLAYS to listOf(
                toggle("stats_pill", OverlayAction.PILL),
                PanelControl(
                    id = "crosshair",
                    label = OverlayAction.CROSSHAIR.label,
                    enabled = state.isUsable(OverlayAction.CROSSHAIR),
                    reason = state.unavailable[OverlayAction.CROSSHAIR],
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OverlayToggle(
                            label = OverlayAction.CROSSHAIR.label,
                            checked = OverlayAction.CROSSHAIR in state.active,
                            onCheckedChange = { onAction(OverlayAction.CROSSHAIR) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = state.isUsable(OverlayAction.CROSSHAIR),
                            accent = accent,
                        )
                        CrosshairChips(
                            state = state,
                            accent = accent,
                            widthDp = widthDp,
                            onCrosshairDesign = ::onCrosshairDesign,
                            onCrosshairColour = ::onCrosshairColour,
                        )
                    }
                },
                toggle("hud", OverlayAction.HUD),
                toggle("magnifier", OverlayAction.MAGNIFIER),
                toggle("scout", OverlayAction.SCOUT),
                toggle("hunt", OverlayAction.HUNT),
                toggle("wheels", OverlayAction.WHEEL),
                toggle("overlay_layout", OverlayAction.PANEL_LAYOUT),
            ),
            PanelTab.CAPTURE to listOf(
                toggle("screenshot", OverlayAction.SCREENSHOT),
                toggle("record", OverlayAction.RECORD),
                toggle("replay", OverlayAction.REPLAY),
                toggle("torch", OverlayAction.FLASHLIGHT),
            ),
            PanelTab.SESSION to listOf(
                toggle("silence_dnd", OverlayAction.DO_NOT_DISTURB),
                toggle("open_gamecore", OverlayAction.OPEN_APP),
                PanelControl(id = "actions", label = "Actions") {
                    // A panel control that opens a screen rather than toggling a device state. It is
                    // still a PanelControl so the reachability map can promise it exists: the panel's
                    // coverage test counts controls, not the shape of what they draw.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(OverlayPalette.PanelPlate)
                            .clickable {
                                // The panel is a full-screen window; the app cannot come to the front
                                // behind it. Closing first is also what the user sees: the panel goes,
                                // then the editor arrives.
                                closePanel()
                                openApp(Destination.Actions.EXTERNAL)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Actions",
                            color = OverlayPalette.Text,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                        )
                        Text(
                            text = "Record and replay touches · open the editor",
                            color = OverlayPalette.Muted,
                            fontSize = 11.sp,
                        )
                    }
                },
            ),
        )
    }

    /**
     * Opens the split-edges panel: one full-screen window, both plates inside it.
     *
     * Almost none of [openPanel]'s arithmetic survives here, and that is the point of the two being
     * separate. There is no x to compute because the window starts at the origin; no y and no
     * `anchorBottom`, because it is as tall as the screen and its height is therefore known in advance
     * rather than measured; no `maxHeightDp` for the same reason. The button's position is not consulted
     * at all — a panel pinned to both edges cannot also be positioned from a button that is near one of
     * them.
     *
     * `dismissOnOutsideTouch` is left false, and not as an oversight to tidy up later: it sets
     * `FLAG_WATCH_OUTSIDE_TOUCH`, whose `ACTION_OUTSIDE` is delivered for touches beyond the window's
     * bounds, and a window with `MATCH_PARENT` in both directions has none. Asking for it would install a
     * dismissal path that can never fire. [OverlaySplitPanel] carries its own — the gap between the plates
     * and the ✕ in its header.
     *
     * The width handed down is the screen's, in dp, because the plates are a share of it. Unmeasured is
     * possible for one frame after a window is added but not here — nothing of GameCore's has to be up for
     * this to be asked — so the fallback is the model's own minimum times two rather than a guess at a
     * screen size, which keeps the two plates drawable even in the case that cannot happen.
     */
    private fun openSplitPanel() {
        val manager = windows ?: return
        val frame = manager.frameFor(0, 0)
        val screenWidthDp = if (frame.isMeasured) {
            dp(frame.screenWidth)
        } else {
            FloatingButtonConfig.MIN_PANEL_WIDTH_DP * 2
        }
        val shown = manager.show(
            slot = OverlaySlot.PANEL,
            spec = OverlayWindowSpec(touchable = true, fullScreen = true),
            host = host,
        ) {
            val state by panel.collectAsState()
            val readings by pillReadings.collectAsState()
            val playing by nowPlaying.collectAsState()
            val apps by quickApps.collectAsState()
            val tint by accent.collectAsState()
            OverlaySplitPanel(
                state = state,
                readings = readings,
                nowPlaying = playing,
                quickApps = apps,
                accent = tint,
                screenWidthDp = screenWidthDp,
                onAction = ::onAction,
                onLongAction = ::onLongAction,
                onPreset = ::onPreset,
                onAspect = ::onAspect,
                onRate = ::onRate,
                onCrosshairDesign = ::onCrosshairDesign,
                onCrosshairColour = ::onCrosshairColour,
                onDragLevel = ::onDragLevel,
                onCommitLevel = ::onCommitLevel,
                onMedia = ::onMedia,
                onEnableMedia = ::onEnableMedia,
                onLaunchApp = ::onLaunchApp,
                onDismiss = ::closePanel,
            )
        }
        if (!shown) return
        startPanelWatch(PanelLayoutStyle.SPLIT_EDGES)
    }

    /**
     * Opens the turbo-wings panel: one full-screen window with the two angled plates inside it.
     *
     * The window mechanics are [openSplitPanel]'s, and deliberately not repeated here as a variation of
     * [openPanel]'s: this layout is pinned to both screen edges, so there is no x or y derived from the
     * button, no height to measure, and no outside-touch dismissal for a `MATCH_PARENT` window to receive.
     * The centre gap and the ✕ in the left header are the exit, exactly as they are in the split layout.
     *
     * The difference is the live configuration. The gauge choices are read from
     * [com.gamecore.data.preferences.SecurePreferenceStore.floatingButton] while the panel is open because
     * the gauge caption can change them from inside the panel, and those two fields are the only reason
     * this composable collects that flow at all. The readings themselves come from [turboReadings], the
     * separate per-tick map, so choosing a gauge never adds a stat to the user's stats pill.
     */
    private fun openTurboPanel() {
        val manager = windows ?: return
        val frame = manager.frameFor(0, 0)
        val screenWidthDp = if (frame.isMeasured) {
            dp(frame.screenWidth)
        } else {
            FloatingButtonConfig.MIN_PANEL_WIDTH_DP * 2
        }
        val shown = manager.show(
            slot = OverlaySlot.PANEL,
            spec = OverlayWindowSpec(touchable = true, fullScreen = true),
            host = host,
        ) {
            val state by panel.collectAsState()
            val readings by pillReadings.collectAsState()
            val gaugeReadings by turboReadings.collectAsState()
            val playing by nowPlaying.collectAsState()
            val apps by quickApps.collectAsState()
            val tint by accent.collectAsState()
            val button by preferences.floatingButton.collectAsState()
            TurboWingsPanel(
                state = state,
                readings = readings,
                gaugeReadings = gaugeReadings,
                leftGauge = button.turboLeftGauge,
                rightGauge = button.turboRightGauge,
                nowPlaying = playing,
                quickApps = apps,
                accent = tint,
                screenWidthDp = screenWidthDp,
                onAction = ::onAction,
                onLongAction = ::onLongAction,
                onPreset = ::onPreset,
                onAspect = ::onAspect,
                onRate = ::onRate,
                onCrosshairDesign = ::onCrosshairDesign,
                onCrosshairColour = ::onCrosshairColour,
                onDragLevel = ::onDragLevel,
                onCommitLevel = ::onCommitLevel,
                onMedia = ::onMedia,
                onEnableMedia = ::onEnableMedia,
                onLaunchApp = ::onLaunchApp,
                onLeftGaugeChange = { preferences.updateTurboLeftGauge(it) },
                onRightGaugeChange = { preferences.updateTurboRightGauge(it) },
                onDismiss = ::closePanel,
            )
        }
        if (!shown) return
        startPanelWatch(PanelLayoutStyle.TURBO_WINGS)
    }

    /**
     * Opens the turbo-deck panel: one full-screen window with the left-anchored GAMETURBO plate inside it.
     *
     * The window mechanics are [openSplitPanel]'s, and for the same reasons — the plate is pinned to an
     * edge, so there is no position derived from the button, no height to measure before drawing and no
     * outside-touch dismissal for a `MATCH_PARENT` window to receive. The strip of game on the right is
     * the layout's own exit, alongside the ✕ in its header.
     *
     * The difference from the wings is what is *not* collected: this layout has no gauges, so it does not
     * read [com.gamecore.data.preferences.SecurePreferenceStore.floatingButton] while open. Its width is
     * derived from the screen inside [TurboDeckPanel] by the same `turboDeckWidth` the geometry test holds,
     * which keeps the window and the plate from disagreeing about the one measurement that matters.
     */
    private fun openTurboDeckPanel() {
        val manager = windows ?: return
        val frame = manager.frameFor(0, 0)
        val screenWidthDp = if (frame.isMeasured) {
            dp(frame.screenWidth)
        } else {
            FloatingButtonConfig.MIN_PANEL_WIDTH_DP * 2
        }
        val shown = manager.show(
            slot = OverlaySlot.PANEL,
            spec = OverlayWindowSpec(touchable = true, fullScreen = true),
            host = host,
        ) {
            val state by panel.collectAsState()
            val readings by pillReadings.collectAsState()
            val playing by nowPlaying.collectAsState()
            val apps by quickApps.collectAsState()
            val tint by accent.collectAsState()
            TurboDeckPanel(
                state = state,
                readings = readings,
                nowPlaying = playing,
                quickApps = apps,
                accent = tint,
                screenWidthDp = screenWidthDp,
                onAction = ::onAction,
                onLongAction = ::onLongAction,
                onPreset = ::onPreset,
                onAspect = ::onAspect,
                onRate = ::onRate,
                onCrosshairDesign = ::onCrosshairDesign,
                onCrosshairColour = ::onCrosshairColour,
                onDragLevel = ::onDragLevel,
                onCommitLevel = ::onCommitLevel,
                onMedia = ::onMedia,
                onEnableMedia = ::onEnableMedia,
                onLaunchApp = ::onLaunchApp,
                onDismiss = ::closePanel,
            )
        }
        if (!shown) return
        startPanelWatch(PanelLayoutStyle.TURBO_DECK)
    }

    /**
     * What every layout does once its window is up: mark it open, forget last time's refusals, start the
     * tick and start listening for what is playing.
     *
     * Shared rather than repeated because it is bookkeeping about *a panel being open*, which no layout
     * has its own version of — and a copy in each would be one copy to forget to update. [denied]
     * and [deniedLevels] are cleared on open rather than on close so a capability the user has since
     * granted is retried, not remembered as refused.
     *
     * The media collection is a child of [panelJob] and not a job of its own, so that the one cancel in
     * [closePanel] takes it down with the tick. `MediaSessionReader.watch` registers two platform
     * listeners and unregisters them from `awaitClose`, which only runs when the collection is cancelled
     * — a second job tracked in a second field is a second thing to forget, and forgetting it would leave
     * a notification-listener callback alive against a panel that closed an hour ago.
     */
    private fun startPanelWatch(layout: PanelLayoutStyle) {
        panelOpen.value = true
        panelLayoutShown = layout
        denied.value = emptyMap()
        deniedLevels.clear()
        panelJob?.cancel()
        panelJob = lifecycleScope.launch {
            launch { media.watch().collect { nowPlaying.value = it } }
            launch { watchQuickApps() }
            runPanel()
        }
    }

    /**
     * Keeps [quickApps] in step with the two settings that decide it, for as long as a panel is open.
     *
     * Mapped to the pair *before* `distinctUntilChanged`, and that ordering is the whole point of this
     * being a function rather than a line. [preferences] `.floatingButton` also carries the button's x and
     * y, which a drag rewrites on every frame the finger moves; collecting the config itself would hand
     * this a new value dozens of times a second and re-resolve six packages against `PackageManager` for
     * each one. Mapped first, a drag is not a change.
     *
     * The toggle is applied here rather than in the composable, so that "turned off", "turned on with
     * nothing chosen yet" and "every chosen app has since been uninstalled" all arrive at the row as the
     * same empty list. One decision, one place — and the row's own rule stays a single line: no apps, no
     * row.
     */
    private suspend fun watchQuickApps() {
        preferences.floatingButton
            .map { it.showQuickApps to it.quickAppPackages }
            .distinctUntilChanged()
            .collectLatest { (show, packages) ->
                quickApps.value = if (show && packages.isNotEmpty()) {
                    quickAppLauncher.resolve(packages)
                } else {
                    emptyList()
                }
            }
    }

    private fun closePanel() {
        panelJob?.cancel()
        panelJob = null
        // Cleared rather than left at the last track: see [nowPlaying]. The cancel above has already
        // stopped the collection, so nothing is going to write over this.
        nowPlaying.value = NowPlaying.Silent
        // Dropped for a second reason as well as that one: the row holds six bitmaps, and a closed panel
        // has no use for half a megabyte of icons. They are cheap to rebuild — the next open resolves them
        // again, which is also what makes an app uninstalled in the meantime show as gone.
        quickApps.value = emptyList()
        // A grip drag still in flight when the window goes is still the user's choice, and the disposal of
        // the composition is not guaranteed to deliver a cancel to the detector that would have persisted
        // it. Only when one was in flight, though: [panelWidth] also holds screen-clamped widths, and
        // writing one of those back would turn a panel narrowed to fit this screen into the width stored
        // for every screen.
        if (resizingPanel) finishPanelResize()
        // The end-session hold is a child of panelJob, so the cancel above already stopped its loop; the
        // fields are reset here so a reopened panel starts with an empty ring rather than mid-hold.
        endHoldJob = null
        endPressStart = null
        endWasConfirmed = false
        endProgress.value = 0f
        panelTab.value = PanelTab.DEFAULT
        if (panelOpen.value) panelOpen.value = false
        panelLayoutShown = null
        windows?.hide(OverlaySlot.PANEL)
    }

    /**
     * The finger landing on "End session": start the ring, unless there is no session to end.
     *
     * Guarded on the same `unavailable[STOP_SESSION]` the footer dims from — a press on a disabled footer
     * does nothing rather than starting a hold that could never fire. The ring runs on its own fast loop
     * (a child of [panelJob], so [closePanel]'s one cancel takes it down): [HoldToConfirm.firesAt] is the
     * rising edge that ends the session exactly once, [endWasConfirmed] is the latch that stops a second
     * fire while the finger stays down, and [endProgress] is what the footer paints. `elapsedRealtime` for
     * the duration, monotonic, so a wall-clock correction mid-hold cannot skew the ring.
     */
    private fun onEndPressStart() {
        if (OverlayAction.STOP_SESSION in panel.value.unavailable) return
        endPressStart = SystemClock.elapsedRealtime()
        endWasConfirmed = false
        endHoldJob?.cancel()
        endHoldJob = lifecycleScope.launch {
            while (isActive) {
                val now = SystemClock.elapsedRealtime()
                if (endHold.firesAt(endWasConfirmed, endPressStart, now)) onAction(OverlayAction.STOP_SESSION)
                endWasConfirmed = endHold.isConfirmedAt(endPressStart, now)
                endProgress.value = endHold.progressAt(endPressStart, now)
                // Nothing left to schedule once the ring is full — stop waking rather than spin at the top.
                if (endHold.nextChangeAfterMillis(endPressStart, now) == null) break
                delay(END_HOLD_FRAME_MILLIS)
            }
        }
    }

    /**
     * The finger lifting (or the gesture cancelling): empty the ring and drop the latch.
     *
     * Setting [endPressStart] to null is the whole of the cancel — every [HoldToConfirm] query reads null as
     * "not pressing" and returns zero progress — so an early release unwinds nothing. The fire, if it
     * happened, already ran and closed the panel; this only matters for a release *before* the threshold.
     */
    private fun onEndPressRelease() {
        endHoldJob?.cancel()
        endHoldJob = null
        endPressStart = null
        endWasConfirmed = false
        endProgress.value = 0f
    }

    // ------------------------------------------------------------------------------- layout picker

    private fun toggleLayoutPicker() {
        if (layoutPickerOpen.value) closeLayoutPicker() else openLayoutPicker()
    }

    /**
     * Opens the in-game layout picker against the button, below it when there is room and above it when
     * there is not.
     *
     * The anchoring is [openQuickSheet]'s, with one difference: the picker is centred on the button
     * rather than hugging the nearest edge, because it is a choice about the button's own surface, not a
     * strip of controls that belongs to a screen edge. The width is fixed ([LAYOUT_PICKER_WIDTH_DP]) so
     * the x can be exact before the window is measured, and the height is left to the plate because it
     * is a short list of four.
     *
     * Both other surfaces are closed first. The panel because there would otherwise be two touchable
     * windows offering different shapes of the same thing, and the sheet because this picker is reached
     * from the sheet's own Layout button. Changing the preference is all [onSelect] does: the
     * `floatingButton` collector reconciles, and the next open uses the shape the user just chose.
     */
    @OptIn(ExperimentalComposeUiApi::class)
    private fun openLayoutPicker() {
        val manager = windows ?: return
        if (panelOpen.value) closePanel()
        if (quickSheetOpen.value) closeQuickSheet()
        val width = px(LAYOUT_PICKER_WIDTH_DP)
        val margin = px(EDGE_MARGIN_DP)
        val gap = px(PANEL_GAP_DP)
        val frame = manager.frameFor(width, 0, margin)
        val placement = manager.positionOf(OverlaySlot.BUTTON)
        val button = manager.frameFor(OverlaySlot.BUTTON)
        val buttonTop = placement?.y ?: 0
        val buttonHeight = button?.windowHeight ?: 0
        val buttonCentreX = (placement?.x ?: 0) + (button?.windowWidth ?: 0) / 2

        val roomBelow = frame.screenHeight - (buttonTop + buttonHeight + gap) - margin
        val roomAbove = buttonTop - gap - margin
        val below = !frame.isMeasured || roomBelow >= px(PANEL_MIN_ROOM_DP) || roomBelow >= roomAbove

        val shown = manager.show(
            slot = OverlaySlot.LAYOUT_PICKER,
            spec = OverlayWindowSpec(
                x = (buttonCentreX - width / 2).coerceIn(margin, maxOf(margin, frame.maxX)),
                y = if (below) {
                    (buttonTop + buttonHeight + gap).coerceAtLeast(margin)
                } else {
                    (frame.screenHeight - (buttonTop - gap)).coerceAtLeast(0)
                },
                width = width,
                touchable = true,
                dismissOnOutsideTouch = true,
                anchorBottom = !below,
            ),
            host = host,
        ) {
            val config by preferences.floatingButton.collectAsState()
            val tint by accent.collectAsState()
            LayoutPicker(
                selected = config.normalised().panelLayout,
                accent = tint,
                onSelect = { style ->
                    // The narrow writer, for the reason the panel's Layout tile uses it: the picker is
                    // open against the same button, so this process may hold a position a frame ahead
                    // of the stored one, and `updateFloatingButton` would write that position back.
                    preferences.updatePanelLayout(style)
                    closeLayoutPicker()
                },
                onDismiss = ::closeLayoutPicker,
                modifier = Modifier.pointerInteropFilter { event ->
                    // `dismissOnOutsideTouch` sets the flag; this is the handler that acts on the
                    // ACTION_OUTSIDE it delivers. The same split QuickSheetContent uses, because a
                    // window flag alone closes nothing.
                    if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                        closeLayoutPicker()
                        true
                    } else {
                        false
                    }
                },
            )
        }
        if (!shown) return
        layoutPickerOpen.value = true
    }

    private fun closeLayoutPicker() {
        layoutPickerOpen.value = false
        windows?.hide(OverlaySlot.LAYOUT_PICKER)
    }

    // ------------------------------------------------------------------------------- quick sheet

    private fun toggleQuickSheet() {
        if (quickSheetOpen.value) closeQuickSheet() else openQuickSheet()
    }

    /**
     * Opens the quick sheet (§4): a narrow strip hugging the screen edge nearest the button.
     *
     * The side is the button's own — a sheet on the far edge from the icon the user just tapped makes them
     * look across the screen for what they opened — so it hugs the edge the button's centre is closer to,
     * and its content is told which side that is so the header and close X sit against the same edge (see
     * [QuickSheetSide]). The width is the sheet's own clamp read back as a fixed figure: the composable
     * pins itself to at most [QUICK_SHEET_WIDTH_DP], so laying the window out at that width lets the right
     * edge be placed exactly rather than after a measure, the same trick [openPanel] uses for its width.
     *
     * The vertical anchor mirrors the panel's: grow down from the button's top when it sits high enough,
     * anchor the bottom and grow up when it does not, so a button near either edge does not push the sheet
     * off screen. Neither y needs the sheet's height — [OverlayWindowSpec.anchorBottom] lets the window
     * system do that subtraction with the real measurement.
     *
     * The full panel is closed first: the two are one gesture apart (a double tap, or the sheet's "More"),
     * and both up at once would be two touchable windows fighting for the same outside tap.
     */
    private fun openQuickSheet() {
        val manager = windows ?: return
        if (panelOpen.value) closePanel()
        if (layoutPickerOpen.value) closeLayoutPicker()
        val width = px(QUICK_SHEET_WIDTH_DP)
        val margin = px(EDGE_MARGIN_DP)
        val gap = px(PANEL_GAP_DP)
        val frame = manager.frameFor(width, 0, margin)
        val placement = manager.positionOf(OverlaySlot.BUTTON)
        val button = manager.frameFor(OverlaySlot.BUTTON)
        val buttonTop = placement?.y ?: 0
        val buttonHeight = button?.windowHeight ?: 0
        val buttonCentreX = (placement?.x ?: 0) + (button?.windowWidth ?: 0) / 2

        // The edge the button's centre is nearer to. Ties go right, matching the panel's own left/right
        // default; a measured screen is needed to know where the middle is, so an unmeasured frame keeps
        // the sheet on the right rather than guessing a side from a zero width.
        val onLeft = frame.isMeasured && buttonCentreX < frame.screenWidth / 2
        val side = if (onLeft) QuickSheetSide.LEFT else QuickSheetSide.RIGHT
        val x = if (onLeft) margin else maxOf(margin, frame.maxX)

        val roomBelow = frame.screenHeight - (buttonTop + gap) - margin
        val roomAbove = buttonTop - gap - margin
        val below = !frame.isMeasured || roomBelow >= roomAbove
        val y = if (below) {
            (buttonTop + gap).coerceAtLeast(margin)
        } else {
            (frame.screenHeight - (buttonTop - gap)).coerceAtLeast(0)
        }

        val shown = manager.show(
            slot = OverlaySlot.QUICK_SHEET,
            spec = OverlayWindowSpec(
                x = x,
                y = y,
                width = width,
                touchable = true,
                dismissOnOutsideTouch = true,
                anchorBottom = !below,
            ),
            host = host,
        ) {
            val state by panel.collectAsState()
            val tint by accent.collectAsState()
            QuickSheetContent(state = state, accent = tint, side = side)
        }
        if (!shown) return
        startQuickSheetWatch()
    }

    /**
     * The sheet's UI, wired to the same handlers the panel uses.
     *
     * Split out of [openQuickSheet] so the `@OptIn` for the outside-touch filter sits on a composable
     * rather than the whole opener. The filter is the §4 close-on-outside-tap: [OverlayWindowSpec]'s
     * `dismissOnOutsideTouch` sets `FLAG_WATCH_OUTSIDE_TOUCH`, whose `ACTION_OUTSIDE` arrives here for a
     * touch beyond the sheet, and returning `true` for it (and `false` for everything else, so the grid's
     * own taps still reach the toggles) is what closes the sheet while the tap still falls through to the
     * game — the same mechanism [OverlayControlPanel] uses.
     *
     * Pins, on-states and slider values are all read from [panel]: the watch fills it exactly as it does
     * for the full panel, so the sheet's toggles agree with the panel's tiles by construction. Every touch
     * — a toggle, a slider — pushes [lastQuickInteraction] forward, which is the whole of the auto-close
     * reset (§4): the watch closes the sheet once that timestamp is [QuickSheetAutoClose.idleAfterMillis]
     * stale.
     */
    @OptIn(ExperimentalComposeUiApi::class)
    @Composable
    private fun QuickSheetContent(state: OverlayPanelState, accent: Color, side: QuickSheetSide) {
        val available: (QuickToggle) -> Boolean = { toggle ->
            toggle.isAlwaysAvailable || state.isUsable(toggle.toOverlayAction())
        }
        val pins = QuickSheetPins
            .resolve(preferences.overlay.value.quickPins, available)
            .map { toggle ->
                val action = toggle.toOverlayAction()
                QuickToggleState(
                    toggle = toggle,
                    isOn = action in state.active,
                    onToggle = {
                        markQuickInteraction()
                        onAction(action)
                    },
                )
            }
        val brightness = state.levelFor(OverlayLevel.BRIGHTNESS)
        val volume = state.levelFor(OverlayLevel.VOLUME)
        // The §14 macros row, below the pinned grid. Decoded from the same config the pins come from and
        // resolved through [MacroCodec] here, at the surface boundary, exactly as the pins are resolved
        // through [QuickToggle.of] — the strangers and the barred actions are already gone by the time the
        // sheet sees a macro. A macro has no on/off state to show, so each is a momentary chip that runs its
        // actions on a tap through [onMacro] and marks the interaction like every other control here.
        val macros = MacroCodec.decode(preferences.overlay.value.macrosJson).map { macro ->
            MacroChip(
                name = macro.name,
                onRun = {
                    markQuickInteraction()
                    onMacro(macro)
                },
            )
        }
        QuickSheet(
            gameLabel = state.gameLabel,
            clock = state.sessionElapsed.orEmpty(),
            pins = pins,
            macros = macros,
            brightness = (brightness.value ?: 0).toFloat(),
            onBrightnessChange = { percent -> onQuickLevel(OverlayLevel.BRIGHTNESS, percent) },
            volume = (volume.value ?: 0).toFloat(),
            onVolumeChange = { percent -> onQuickLevel(OverlayLevel.VOLUME, percent) },
            onMore = {
                markQuickInteraction()
                openPanel()
            },
            onClose = ::closeQuickSheet,
            accent = accent,
            side = side,
            onLayout = {
                markQuickInteraction()
                openLayoutPicker()
            },
            modifier = Modifier.pointerInteropFilter { event ->
                if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                    closeQuickSheet()
                    true
                } else {
                    false
                }
            },
        )
    }

    /**
     * A quick-sheet slider moved. Displays now, commits when the finger settles.
     *
     * The [OverlaySlider] has one per-frame callback, not a drag-then-commit pair — it fires on every frame
     * of a drag. Writing the device on each would be the per-frame settings write §9 rules out (brightness
     * goes through the elevated shell), so this splits the one callback back into the two the service wants:
     * [onDragLevel] moves the thumb every frame by writing the requested value into [panel], and a single
     * commit is posted [QUICK_LEVEL_COMMIT_MILLIS] later, cancelling any still pending for this level, so
     * the write lands once the finger has stopped rather than sixty times while it moves.
     *
     * [markInteraction] is the one thing that differs between the two callers. The sheet marks every drag so
     * an adjustment keeps the sheet open (§4 auto-close); the panel has no such idle timer, so it passes
     * `false`. The debounce, the per-level cancel and the commit are identical for both — one implementation
     * of the "commit once the finger settles" rule, shared by every slider in the overlay.
     *
     * The value arrives as a **percent** (0..100), the value-space the [OverlaySlider] is configured with,
     * so there is no ×100 conversion here — it is clamped and rounded straight to the `Int` the level layer
     * stores.
     */
    private fun onSliderLevel(level: OverlayLevel, percent: Float, markInteraction: Boolean) {
        if (markInteraction) markQuickInteraction()
        onDragLevel(level, percent.roundToInt().coerceIn(0, 100))
        quickLevelCommits[level]?.cancel()
        quickLevelCommits[level] = lifecycleScope.launch {
            delay(QUICK_LEVEL_COMMIT_MILLIS)
            onCommitLevel(level)
        }
    }

    /** The quick sheet's slider: [onSliderLevel] with the auto-close reset the sheet needs and the panel does not. */
    private fun onQuickLevel(level: OverlayLevel, percent: Float) =
        onSliderLevel(level, percent, markInteraction = true)

    /** Push the auto-close deadline forward: any touch on the sheet resets its idle timer (§4). */
    private fun markQuickInteraction() {
        lastQuickInteraction = SystemClock.elapsedRealtime()
    }

    /**
     * The sheet's watch, the sibling of [startPanelWatch].
     *
     * Probes once so the toggles and sliders are live the instant the sheet appears — the bug this exists
     * to prevent is a sheet opened on its own (single tap, panel never touched) showing every toggle off,
     * because [panel] is only ever filled by a running watch. Then it ticks: the session clock is
     * arithmetic, so it is refreshed on the tick like the panel's, and the same loop checks the §4
     * auto-close, closing the sheet once [lastQuickInteraction] is stale. Capabilities are cleared on open,
     * not close, so an access granted since last time is retried — the rule [startPanelWatch] states.
     *
     * The auto-close gate is the user's setting ([OverlayConfig.quickAutoClose], default on). Turned off,
     * the loop still runs — it is also what ticks the session clock in the sheet's header — it simply has
     * no deadline to reach, and the sheet stays until something takes it down. The loop sleeps until the
     * *sooner* of the next tick and the close deadline, so it is one scheduled wake rather than a busy
     * poll (§9).
     */
    private fun startQuickSheetWatch() {
        quickSheetOpen.value = true
        denied.value = emptyMap()
        deniedLevels.clear()
        markQuickInteraction()
        quickSheetJob?.cancel()
        quickSheetJob = lifecycleScope.launch {
            probePanel()
            // Read once, at open: a setting changed while the sheet is up would otherwise arm or disarm a
            // deadline the user is in the middle of, and the sheet is short-lived enough that the next
            // open picks the change up anyway.
            val autoClose = QuickSheetAutoClose().takeIf { preferences.overlay.value.quickAutoClose }
            while (isActive) {
                val now = SystemClock.elapsedRealtime()
                if (autoClose?.shouldCloseAt(lastQuickInteraction, now) == true) break
                panel.value = panel.value.copy(sessionElapsed = sessionElapsedLabel())
                // Two different nulls, which is why the setting is folded into `autoClose` rather than
                // checked here: no machine at all means no deadline and a plain tick, while a machine
                // returning null means the deadline has already passed and the sheet is going now.
                val untilClose = when (autoClose) {
                    null -> PANEL_TICK_MILLIS
                    else -> autoClose.nextChangeAfterMillis(lastQuickInteraction, now) ?: break
                }
                delay(minOf(PANEL_TICK_MILLIS, untilClose))
            }
            // Reached only by the auto-close breaks above; an external close cancels this job at the
            // `delay` and never arrives here, so there is no double close.
            if (isActive) closeQuickSheet()
        }
    }

    /**
     * Takes the sheet down and stops everything it started.
     *
     * The one place the sheet closes, so it is where the watch is cancelled and the pending slider commits
     * are dropped — a commit still posted when the sheet goes would write a level the user was mid-drag on
     * and has since abandoned. The window is hidden last; the flag is dropped so [showButton] stops drawing
     * the button as expanded.
     */
    private fun closeQuickSheet() {
        quickSheetJob?.cancel()
        quickSheetJob = null
        quickLevelCommits.values.forEach { it.cancel() }
        quickLevelCommits.clear()
        if (quickSheetOpen.value) quickSheetOpen.value = false
        windows?.hide(OverlaySlot.QUICK_SHEET)
    }

    /**
     * One frame of a grip drag: clamp, resize the plate and its window together, write nothing.
     *
     * Nothing is written for the reason [dragButtonTo] gives — a preference write per touch event is a
     * keystore round trip per touch event — and for one more: the width is clamped against the screen on
     * the way in, so a drag that runs past the edge would otherwise store the clamp again on every frame.
     */
    private fun resizePanelTo(widthDp: Int) {
        if (setPanelWidth(widthDp)) resizingPanel = true
    }

    /** The finger lifted: persist once, for every game and every open from here on. */
    private fun finishPanelResize() {
        if (!resizingPanel) return
        resizingPanel = false
        preferences.updatePanelWidth(panelWidth.value)
    }

    /**
     * Re-applies a width changed elsewhere to a panel that is already open.
     *
     * This is what makes the settings screen's slider a live preview rather than a number: the panel is up,
     * the slider writes, [observe]'s `floatingButton` collector reconciles, and the panel on screen follows
     * the finger on the slider. Ignored while the grip is being dragged — see [resizingPanel].
     *
     * Also ignored while any edge layout is on screen, and that is not the same kind of guard. The grip
     * case is a race worth waiting out; this one is a width that does not exist. Split edges, turbo wings
     * and turbo deck all use a `MATCH_PARENT` window, so [setPanelWidth] would hand [OverlayWindows.resize]
     * a figure for a dimension the window does not have — narrowing the whole thing to a fraction of the
     * screen and leaving the rest of the layout off the edge of it. The stored width stays stored and
     * applies when the user switches back.
     */
    private fun applyPanelWidth(requestedDp: Int) {
        if (resizingPanel) return
        if (panelLayoutShown != PanelLayoutStyle.CENTERED) return
        setPanelWidth(requestedDp)
    }

    /**
     * Rebuilds the open panel when the user changes which layout it should be in.
     *
     * A close and a re-open rather than an update, because the layouts differ in everything
     * [OverlayWindowSpec] carries — flags, size, position, whether outside touches are watched — and
     * [OverlayWindows.resize] moves a window without re-specifying it. Re-opening also re-runs
     * [startPanelWatch], so the tick and the refusal lists belong to the layout on screen.
     *
     * Only while the panel is open. Closed, there is nothing to rebuild and the next [openPanel] reads the
     * preference itself.
     */
    private fun syncPanelLayout(style: PanelLayoutStyle) {
        if (!panelOpen.value || panelLayoutShown == style) return
        closePanel()
        openPanel()
    }

    /**
     * The one place the open panel's width changes. True when it did.
     *
     * Both the window and the flow the composable collects, in that order and in one call, because they are
     * two halves of the same change — see [panelWidth].
     */
    private fun setPanelWidth(requestedDp: Int): Boolean {
        val manager = windows ?: return false
        if (!panelOpen.value) return false
        val clamped = panelWidthFor(requestedDp)
        if (clamped == panelWidth.value) return false
        panelWidth.value = clamped
        manager.resize(OverlaySlot.PANEL, px(clamped), px(EDGE_MARGIN_DP))
        return true
    }

    /**
     * The stored width, clamped to the screen the panel is on.
     *
     * The second of the two clamps [FloatingButtonConfig.panelWidthDp] describes. The first, its
     * `normalised()`, holds the figure inside [FloatingButtonConfig.PANEL_WIDTH_RANGE] and can do no more
     * than that — a data class has no display to measure. This one is the honest limit: the panel opens
     * over a game, [FloatingButtonConfig.MAX_PANEL_WIDTH_DP] is deliberately wider than a phone in
     * portrait, and a width the screen cannot hold would put the grip past the edge with nothing left to
     * drag it back by.
     *
     * Floored at [FloatingButtonConfig.MIN_PANEL_WIDTH_DP] rather than at whatever the screen leaves: two
     * action tiles per row is the narrowest thing that is still a grid, and on a screen too narrow for even
     * that, a panel a few dp wider than its margins allow is better than one that has quietly become a
     * single column of buttons.
     */
    private fun panelWidthFor(requestedDp: Int): Int {
        val requested = requestedDp.coerceIn(FloatingButtonConfig.PANEL_WIDTH_RANGE)
        val frame = windows?.frameFor(0, 0) ?: return requested
        if (!frame.isMeasured) return requested
        val room = (dp(frame.screenWidth) - EDGE_MARGIN_DP * 2)
            .coerceAtLeast(FloatingButtonConfig.MIN_PANEL_WIDTH_DP)
        return requested.coerceAtMost(room)
    }

    /**
     * Keeps the open panel current.
     *
     * Capabilities are probed once here and again after every action, never on the tick:
     * [DisplayControls.isRotationLocked] and [AudioControls.doNotDisturbState] can go through the
     * elevated shell, and a shell round trip every second behind a panel that is sitting over a game is
     * exactly the background cost §26 rules out. The tick recomputes the session timer, which is
     * arithmetic on a start time and costs nothing.
     */
    private suspend fun runPanel() {
        probePanel()
        while (true) {
            delay(PANEL_TICK_MILLIS)
            panel.value = panel.value.copy(sessionElapsed = sessionElapsedLabel())
        }
    }

    /**
     * Gathers what the panel draws: which toggles are on, and for the rest, why not.
     *
     * Every unavailable entry carries a sentence, because a greyed button with no explanation is the
     * thing §24 objects to most — the user cannot tell a missing permission from a device that simply
     * does not have the hardware.
     */
    private suspend fun probePanel() {
        val request = overlays.desired.value
        val gaming = coordinator.gaming.value
        val active = mutableSetOf<OverlayAction>()
        val unavailable = mutableMapOf<OverlayAction, String>()

        if (request.pill) active += OverlayAction.PILL
        if (request.crosshair) active += OverlayAction.CROSSHAIR
        if (request.hud) active += OverlayAction.HUD
        // Lit from the request like the crosshair and HUD above, not from the feed running: the tile is the
        // user's switch and should read as on the instant they flip it, through the consent the first frame
        // waits on. The feed catching up is [showMagnifier]'s business, not the toggle's.
        if (request.magnifier) active += OverlayAction.MAGNIFIER
        // Scout, Hunt and the wheels guide light from the request for the same reason the loupe does — the
        // tile is the user's switch and reads as on the instant they flip it, through any consent the first
        // frame waits on. The feed catching up is [showScout]/[showHunt]'s business, not the toggle's.
        if (request.scout) active += OverlayAction.SCOUT
        if (request.hunt) active += OverlayAction.HUNT
        if (request.wheel) active += OverlayAction.WHEEL
        // The HUD is the user's own arrangement; with none saved there is nothing to put on screen, and
        // that is a different sentence from "it is switched off".
        if (hudLayouts.layouts.first().isEmpty()) {
            unavailable[OverlayAction.HUD] = getString(R.string.overlay_no_hud_layout)
        }

        val recording = capture.recording.value
        if (recording.isRecording) active += OverlayAction.RECORD
        // Its own peer virtual display on the shared projection, read straight off the controller like the
        // recording above — never gated on a recording being in progress, for the same reason the loupe is
        // not (they can share one projection).
        if (capture.replayRunning.value) active += OverlayAction.REPLAY
        if (!capture.isSupported()) {
            val reason = getString(R.string.overlay_capture_unsupported)
            unavailable[OverlayAction.SCREENSHOT] = reason
            unavailable[OverlayAction.RECORD] = reason
            // No MediaProjection means no frame feed to magnify, for the same reason it means no screenshot.
            // The feed and a recording can share one projection, though, so — unlike the screenshot below —
            // the loupe is never barred merely because a recording is running.
            unavailable[OverlayAction.MAGNIFIER] = reason
            // The replay buffer is another `createVirtualDisplay` on that same projection, so it is barred
            // by the same absence and, like the loupe, by nothing else.
            unavailable[OverlayAction.REPLAY] = reason
            // Scout draws from the loupe's feed, so no projection support bars it for the loupe's reason.
            // Hunt is barred only when its saved grade needs the feed — the capture-free MOVIE tints
            // GameCore's own glass and works on a build with no projection at all — and the wheels guide is
            // never barred here: it reads nothing and holds no feed, exactly like the crosshair.
            unavailable[OverlayAction.SCOUT] = reason
            if (preferences.settings.value.huntFilter.needsCapture) {
                unavailable[OverlayAction.HUNT] = reason
            }
        } else if (recording.isRecording) {
            // One MediaProjection at a time is all the platform gives, and the recording owns it.
            unavailable[OverlayAction.SCREENSHOT] = getString(R.string.overlay_recording_in_progress)
        }

        if (torch.isAvailable()) {
            if (torch.isOn()) active += OverlayAction.FLASHLIGHT
        } else {
            unavailable[OverlayAction.FLASHLIGHT] = getString(R.string.overlay_no_flash)
        }

        val dnd = audio.doNotDisturbState()
        if (dnd.valueOrNull?.isSilencing == true) active += OverlayAction.DO_NOT_DISTURB
        if (!permissions.hasNotificationPolicyAccess()) {
            unavailable[OverlayAction.DO_NOT_DISTURB] = getString(R.string.overlay_dnd_needs_access)
        } else {
            dnd.unavailabilityText()?.let { unavailable[OverlayAction.DO_NOT_DISTURB] = it }
        }

        val rotation = displayControls.isRotationLocked()
        if (rotation.valueOrNull == true) active += OverlayAction.ROTATION_LOCK
        rotation.unavailabilityText()?.let { unavailable[OverlayAction.ROTATION_LOCK] = it }

        // The colour tile is asked the narrow question — is *GameCore's* correction still in force — for
        // the reason [ColorCorrectionController.isEngagedByGameCore] gives: the full read is up to eight
        // shell round trips, and this panel is sitting over a game.
        if (colour.isEngagedByGameCore()) active += OverlayAction.COLOR

        // Deliberately never marked unavailable, unlike every other action here. A tap on it opens the
        // colour editor, and authoring a preset works on a device that cannot write a single colour key —
        // greying it out would take away the one screen that explains *why* the sliders are dimmed. The
        // access problem belongs to the controls that would actually be refused, and [levelStates] puts it
        // on all three of them.

        if (!gaming.isTracking) {
            unavailable[OverlayAction.STOP_SESSION] = getString(R.string.overlay_no_session)
        }

        // One read for the whole of the shape tile: whether it can be used at all, whether the display is
        // off its native size, which shapes this panel can take, and which of them is on screen now all
        // come out of the same [DisplaySizeController.state] call. Held to the rule the colour tile is held
        // to a few lines up — a window sitting over a game does not get to ask `wm` four separate times.
        //
        // The plate means the *display* is stretched, not that GameCore stretched it, which is the same
        // thing the rotation tile above reports and for the same reason: a player who finds their screen the
        // wrong shape needs the tile that fixes it to be lit, whoever set it.
        val sizes = displaySize.state()
        val sizeState = sizes.valueOrNull
        if (sizeState?.isOverridden == true) active += OverlayAction.ASPECT
        sizes.unavailabilityText()?.let { unavailable[OverlayAction.ASPECT] = it }

        // The rates come from the platform's own mode list, and the tile is dimmed when there is nothing to
        // choose from — a single-rate panel and an unreadable mode list being two different sentences, since
        // one has no fix and the other might. Held to the same one-read rule the two tiles above are: this is
        // `Display.getSupportedModes()`, which is a local call rather than a shell round trip, but it is
        // still one call for the tile, the row and the chips together.
        val rates = displayReader.supportedRates()
        // Two or more, matching [DisplayReader.hasVariableRefreshRate]'s own test: a row with one chip in it
        // looks like a control that failed to load, and the user has nothing to decide.
        val offeredRates = rates.valueOrNull?.takeIf { it.size >= MIN_SELECTABLE_RATES }.orEmpty()
        if (offeredRates.isEmpty()) {
            unavailable[OverlayAction.REFRESH_RATE] = rates.shortUnavailabilityText()
                ?: getString(R.string.overlay_refresh_single_rate)
        }
        // Lit from GameCore's own confirmed change and from nothing else — see [pinnedRate], which is where
        // the argument for that lives.
        if (pinnedRate != null) active += OverlayAction.REFRESH_RATE

        // The stored preference rather than [panelLayoutShown], which is the layout of the window this probe
        // is drawing into. The two agree everywhere except the one frame between the tap and the rebuild,
        // and in that frame the preference is the answer the user just gave — reading the window would make
        // the tile go dark on the tap that turned it on and light again a frame later.
        //
        // Never added to [unavailable]: there is no state of the device in which a preference of GameCore's
        // own cannot be written. See [OverlayAction.PANEL_LAYOUT].
        if (preferences.floatingButton.value.panelLayout != PanelLayoutStyle.CENTERED) {
            active += OverlayAction.PANEL_LAYOUT
        }

        panel.value = OverlayPanelState(
            gameLabel = gaming.gameLabel.ifEmpty { request.gameLabel },
            sessionElapsed = sessionElapsedLabel(),
            active = active,
            // What was tried and refused wins over what could be worked out in advance.
            unavailable = unavailable + denied.value,
            levels = levelStates(),
            presets = colorPresets.all().map { OverlayPreset(it.id, it.name) },
            // Carried over rather than defaulted. This is the one field in the state that is the user's
            // own doing and not a fact about the device, and a re-probe runs after every action — a
            // screenshot taken with the chips open would otherwise fold them away.
            presetsExpanded = panel.value.presetsExpanded,
            activePresetId = preferences.activeColorPresetId,
            // Empty on a device whose panel size could not be read, which is the honest answer: every shape
            // here is computed from that size, so without it there is not even a native chip to offer.
            // The saved customs follow the built-ins, in the order the user added them.
            aspects = sizeState?.optionsWith(preferences.settings.value.customAspectRatios) ?: emptyList(),
            // Carried over for the same reason [presetsExpanded] is.
            aspectsExpanded = panel.value.aspectsExpanded,
            activeAspect = sizeState?.activePreset,
            aspectNote = sizeState?.let(::aspectNote),
            // The scale GameCore recorded for this session, not a reading off the size: a downscale reaches
            // the display through the same `wm size` write as a stretch, so the size alone cannot tell the
            // shape tile above from the resolution it is actually running. Null outside a session and on
            // every session that left the resolution alone. See [OverlayPanelState.resolutionOverride].
            resolutionOverride = coordinator.session.value?.resolutionApplied,
            refreshRates = offeredRates,
            // Carried over for the same reason [presetsExpanded] is.
            refreshRatesExpanded = panel.value.refreshRatesExpanded,
            // The two fields in this state that are GameCore's own record rather than a reading. See
            // [pinnedRate] for why that is the honest way round for this one control.
            pinnedRefreshRate = pinnedRate,
            refreshRateNote = rateNote,
            // The crosshair that is actually being drawn, not the first row in the table — [resolveCrosshair]
            // has already picked between the profile's choice and the fallback, so reading its result is what
            // makes the chips describe the shape on the screen. Reduced to four fields by §24A.2.
            crosshair = crosshairPreset.value?.let {
                OverlayCrosshair(
                    id = it.id,
                    name = it.name,
                    design = it.design,
                    colorArgb = it.colorArgb,
                )
            },
            // Carried over for the same reason [presetsExpanded] is.
            crosshairExpanded = panel.value.crosshairExpanded,
                // The built-in eight plus whatever the user mixed in the picker, in that order, which is
                // the same row the crosshair screen draws. The panel offers no picker of its own — an HSV
                // square is a two-handed control and this window is open over a game — so the colours it
                // can reach are the built-ins and the ones already chosen somewhere with more room.
                crosshairColours = CROSSHAIR_COLOURS + preferences.customCrosshairColours,
        )
    }

    /**
     * What to say under the shape chips, or null when the chips say it themselves.
     *
     * Only the custom case needs words. A display sitting on one of the four shapes has that chip filled,
     * and a sentence repeating it would be noise; a display running a size the user typed into a profile
     * leaves every chip unfilled, and *that* row has to explain itself or it reads as one that failed to
     * load. The unreadable case is not handled here — the row has its own sentence for having no chips at
     * all, and the tile is already carrying the reason it cannot be used.
     */
    private fun aspectNote(state: DisplaySizeState): String? = if (state.isCustom) {
        getString(R.string.overlay_aspect_custom, state.active.label, state.active.aspectLabel)
    } else {
        null
    }

    /**
     * Where volume and brightness stand — the two device levels; the colour ones are
     * [colourLevelStates]' business, because they answer a different question.
     *
     * The two questions are kept apart because they have different answers. A level that could not be
     * *read* has no percentage to draw; a level that reads but cannot be *written* has a number and a
     * reason. Brightness is the case that needs both: `screen_brightness` is readable by any app and
     * writable only with WRITE_SETTINGS or a live elevated shell.
     *
     * Volume is deliberately given no pre-check. There is no way to ask whether `setStreamVolume` will be
     * refused without calling it — see [deniedLevels] — and greying the slider on a guess would be the
     * opposite failure to the one §32 names: a control that works, switched off in advance.
     */
    private suspend fun levelStates(): Map<OverlayLevel, OverlayLevelState> {
        val volume = audio.mediaVolumePercent()
        val brightness = displayControls.brightnessPercent()
        val brightnessReason = deniedLevels[OverlayLevel.BRIGHTNESS]
            ?: brightness.unavailabilityText()
            ?: getString(R.string.overlay_brightness_needs_access)
                .takeIf { !displayControls.canSetBrightness() }
        return mapOf(
            OverlayLevel.VOLUME to OverlayLevelState(
                value = volume.valueOrNull,
                reason = deniedLevels[OverlayLevel.VOLUME] ?: volume.unavailabilityText(),
            ),
            OverlayLevel.BRIGHTNESS to OverlayLevelState(
                value = brightness.valueOrNull,
                reason = brightnessReason,
            ),
        ) + colourLevelStates()
    }

    /**
     * Where the three quick colour sliders stand — and it is a different shape of answer.
     *
     * The value is never unreadable, because it is not read from the device: a correction is GameCore's
     * own stored intent, and [SecurePreferenceStore.colorCorrection] holds the fourteen values the user
     * last set whether or not this display could express them. That is also what makes the panel reopen
     * where the user left off.
     *
     * So the two facts that vary are the other two. [OverlayLevelState.reason] is the write mechanism:
     * every colour key is in `Settings.Secure`, so one missing access dims all three at once, and the
     * sentence names Shizuku as the way to fix it. [OverlayLevelState.note] is the field's reach on this
     * hardware, which is the fact the colour feature needs and volume and brightness never did — a hue
     * rotation is stored, travels with a preset and is honoured on a device that has a colour matrix,
     * and there is no `Settings.Secure` key for it here. Dimming that slider would strand the value; the
     * note is how the panel says so without pretending the control is broken.
     *
     * The live plan is preferred over the standing probe because it is the more specific truth: it
     * describes the value the user actually has set, where [ColorCorrectionController.reachability]
     * describes the field in the abstract. Both are pure arithmetic — see [ColorProjection] — so this
     * costs nothing beyond the one access check the sliders share.
     */
    private suspend fun colourLevelStates(): Map<OverlayLevel, OverlayLevelState> {
        val correction = preferences.colorCorrection.value
        val plan = colour.preview(correction)
        val accessReason = colour.access().unavailabilityText()
        return OverlayLevel.entries.mapNotNull { level ->
            val field = level.colourField ?: return@mapNotNull null
            level to OverlayLevelState(
                value = correction.valueOf(field),
                reason = deniedLevels[level] ?: accessReason,
                note = plan.limitFor(field)?.message ?: colour.reachability(field)?.message,
            )
        }.toMap()
    }

    /**
     * Re-reads the sliders without re-probing the buttons.
     *
     * Run after a slider is committed. The buttons' capabilities can go through the elevated shell and
     * have not changed because the volume moved, so paying for that round trip on every drag release is
     * the background cost §26 rules out.
     */
    private suspend fun refreshLevels() {
        panel.value = panel.value.copy(levels = levelStates())
    }

    // ---------------------------------------------------------------------------------- actions

    private fun onAction(action: OverlayAction) {
        lifecycleScope.launch {
            execute(action)
            // Re-probe when either surface is up: the quick sheet draws the same [panel] the panel does,
            // so a toggle fired from the sheet has to refresh its own on-states too, not just the panel's.
            //
            // The dock is deliberately **not** in this condition. Its on-states come from
            // [OverlayController.desired], which the execute above has already moved, so the tapped plate
            // relights from the recomposition that request triggers; and its dimming comes from
            // [dockSignals], which is arithmetic over values already in memory. Adding the dock here would
            // buy nothing and cost a probe — a suspend pass with shell round trips in it — on every tap
            // landing on a surface whose entire reason for existing is being the cheap one to open over a
            // running match. [denied] is the one thing the dock cannot work out for itself, and it is read
            // at composition rather than polled: a refusal recorded by [report] is on screen at the next
            // recomposition, and certainly by the next [openDockPanel], which clears it to try again.
            if (panelOpen.value || quickSheetOpen.value) probePanel()
        }
    }

    /**
     * Runs a §14 macro: its actions in order, on one tap, through the same [execute] the panel's own tiles
     * use — a macro is composition, not a new capability, so it can do nothing a tile cannot and every
     * control keeps its own honesty (its refusal toast, its unavailable reason).
     *
     * Deterministic replay is the point: a macro tapped twice must not undo what the first tap did. So a
     * [MacroBehavior.FORCE_ON] toggle is fired only when it is currently *off*, and "off" is read from a
     * single [panel] snapshot taken up front rather than re-read between steps — a toggle a macro lists once
     * is decided once, and a step cannot see the half-applied state a previous step left. A
     * [MacroBehavior.FIRE_ONCE] action simply runs. An action a macro may not carry cannot reach a stored
     * macro ([MacroCodec] drops it), and is ignored here rather than trusted.
     *
     * One launch for the whole run and one re-probe at the end, mirroring [onAction]: the sheet redraws its
     * toggle states once the sequence has settled, not after each step.
     */
    private fun onMacro(macro: Macro) {
        lifecycleScope.launch {
            val activeAtStart = panel.value.active
            macro.actions.forEach { action ->
                when (action.macroBehavior) {
                    MacroBehavior.FORCE_ON -> if (action !in activeAtStart) execute(action)
                    MacroBehavior.FIRE_ONCE -> execute(action)
                    null -> Unit
                }
            }
            if (panelOpen.value || quickSheetOpen.value) probePanel()
        }
    }

    /**
     * A transport button in the media strip.
     *
     * Nothing is written to [nowPlaying] here, and nothing is guessed about what the tap will do. The
     * owning app publishes a new [android.media.session.PlaybackState] when it acts on the command, the
     * watch started in [startPanelWatch] delivers it, and the strip redraws from that — so the Pause
     * button turning into a Play button is evidence the app actually paused rather than an optimistic
     * repaint. On a device where the app ignores the command the button simply does not change, which is
     * the truth.
     *
     * A refusal is a toast, on the same reasoning [report] gives for every other control: a button that
     * was tapped and did nothing visible is the failure mode this overlay is built to avoid. Not recorded
     * in [denied] — that map is keyed by [OverlayAction] and holds structural refusals, and a transport
     * call failing means the session died a moment ago, which the next emission has already fixed.
     */
    private fun onMedia(command: MediaCommand) {
        lifecycleScope.launch {
            if (!media.send(command)) toast(getString(R.string.overlay_media_send_failed))
        }
    }

    /**
     * The strip's "Enable" prompt: close the panel, open the screen that explains the access.
     *
     * Straight to [com.gamecore.ui.media.MediaAccessScreen] rather than straight to the system's
     * notification-access list. The system page names every app on the device and explains nothing about
     * why this one is asking — a user who arrives there from a game overlay is being asked to grant the
     * broadest-sounding permission Android has with no context at all, and the honest thing is to say
     * what it is read for, and what it is never read for, before they get there.
     *
     * The panel closes first for the reason [OverlayAction.COLOR] closes it: the app is about to come to
     * the front, and an overlay left up over it is a panel floating on top of the screen it opened.
     */
    private fun onEnableMedia() {
        closePanel()
        openApp(MainActivity.DESTINATION_MEDIA_ACCESS)
    }

    /**
     * A tap on a quick-launch icon: start the app, say so if it did not start.
     *
     * The panel is deliberately left open, and detection is deliberately left running — the spec for this
     * row says a quick launch is the same event as switching to any other app while GameCore is up, and it
     * is. [onEnableMedia] closes the panel because it brings *GameCore* to the front and an overlay over
     * its own settings screen is a bug; this brings a third-party app to the front, which is what the
     * overlay is for. The launched app covers the panel window itself, and coming back from it finds the
     * panel where it was left.
     *
     * Not filtered on [QuickApp.isAvailable] before calling, even though the row does not make unavailable
     * icons clickable. The check is in [QuickAppLauncher.launch] because that is where it can still be true
     * at the moment it matters: the row was resolved when the panel opened and an app can go away after
     * that. Two guards for one fact, and the one that runs last is the one that counts.
     */
    private fun onLaunchApp(app: QuickApp) {
        lifecycleScope.launch {
            val outcome = quickAppLauncher.launch(app.packageName)
            if (outcome is QuickLaunchOutcome.Failed) toast(outcome.reason)
        }
    }

    /**
     * The finger moving on a slider. Displayed, not written.
     *
     * The requested level goes into [panel] so the thumb has somewhere to be — a Compose slider draws
     * where its value says — and so that the write, which arrives later with no value of its own, has
     * something to read. Nothing touches the device here: a write per drag frame would be sixty settings
     * writes a second, each one possibly a shell command.
     */
    private fun onDragLevel(level: OverlayLevel, value: Int) {
        val current = panel.value
        val state = current.levelFor(level)
        if (!state.isUsable || state.value == value) return
        panel.value = current.copy(levels = current.levels + (level to state.copy(value = value)))
    }

    /**
     * The finger lifting: one write, then a read-back.
     *
     * The read-back is what makes the thumb honest. A media stream has around fifteen steps, so most
     * percentages a finger can land on are not reachable, and the level the device settled on is the one
     * the slider should show — [refreshLevels] is what moves it there.
     */
    private fun onCommitLevel(level: OverlayLevel) {
        val requested = panel.value.levelFor(level).value ?: return
        lifecycleScope.launch {
            val outcome = when (level) {
                OverlayLevel.VOLUME -> audio.setMediaVolumePercent(requested)
                OverlayLevel.BRIGHTNESS -> displayControls.setBrightnessPercent(requested)
                // All three take the same path and differ only by the field they carry, which is why
                // [OverlayLevel.applyTo] does the writing: the field the slider was drawn from is the
                // field it writes to, structurally.
                OverlayLevel.SATURATION,
                OverlayLevel.CONTRAST,
                OverlayLevel.HUE,
                -> commitColour(level, requested)
            }
            reportLevel(level, outcome)
            // Either surface: the sheet's brightness and volume sliders read back the same [panel] levels,
            // so a commit from a sheet drag has to re-read them too — otherwise the thumb would sit at the
            // requested percent rather than the one the device settled on.
            if (panelOpen.value || quickSheetOpen.value) refreshLevels()
        }
    }

    /**
     * Stores one colour value, then applies the whole correction.
     *
     * Stored first and unconditionally, because the store is the user's intent and the apply is what this
     * display can make of it. A hue this device has no sink for still has to survive the panel closing,
     * still has to travel into a preset the user saves later, and still has to be the number the slider
     * comes back to — §24's honesty cuts this way too: refusing to remember a value because the hardware
     * cannot express it is its own kind of lie.
     *
     * The whole correction goes to [ColorCorrectionController.apply] rather than the one field, because a
     * colour sink is not per-field: the night display's temperature is the red−blue difference and the
     * daltonizer is a mode, so a saturation change can move a key that the previous drag of a different
     * slider also moved. Applying the correction as a unit is what keeps the eight sinks consistent with
     * the fourteen values, and it is the same call the profile applier makes.
     *
     * The preset link is dropped, because it is no longer true. A user who loads "Night" and then drags
     * saturation is not on Night any more, and leaving the chip highlighted would have the panel claiming
     * a preset is applied when the values on screen are the user's own.
     */
    private suspend fun commitColour(level: OverlayLevel, value: Int): ControlOutcome {
        preferences.updateColorCorrection { level.applyTo(it, value) }
        preferences.activeColorPresetId = null
        return colour.apply(
            correction = preferences.colorCorrection.value,
            // The game the change was made for, so a correction still in force months later can be
            // attributed in session history rather than appearing from nowhere.
            packageName = coordinator.gaming.value.playing,
        ).toOutcome()
    }

    /**
     * A colour apply in the panel's vocabulary, so [reportLevel] needs no colour-specific branch.
     *
     * The restricted case is kept distinct from a failure on purpose: it is the one outcome the user can
     * do something about, and [ControlOutcome.RequiresAccess.needsShizuku] is what decides which button
     * the app offers them. Everything else that did not fully apply is a failure with the sentence the
     * result already composed.
     */
    private fun ColorApplyResult.toOutcome(): ControlOutcome = when {
        access is Observed.Restricted -> ControlOutcome.RequiresAccess(
            detail = message,
            needsShizuku = (access as Observed.Restricted).unlockedBy == AccessLevel.SHIZUKU,
        )
        isApplied -> ControlOutcome.Applied()
        else -> ControlOutcome.Failed(message)
    }

    /**
     * A long press, which two tiles have: it drops a second row under the grid.
     *
     * No coroutine and no re-probe. Everything either row draws is already in the state — [probePanel] reads
     * the colour presets and the active crosshair together with everything else — so the row appears on the
     * press rather than a database round trip later, and a gesture that has to be held already feels slow
     * enough without waiting for storage. Both empty cases are the composables' own, and they say so in words
     * rather than opening a blank row.
     *
     * A `when` over [OverlayAction.heldRow] rather than over the action, so the two tiles that offer the
     * gesture and the two rows it opens are the same fact stated once. The `null` branch is the twelve tiles
     * that pass no long-press handler at all — unreachable from the panel, and handled rather than asserted
     * against because a service is not the place to throw over a gesture.
     */
    private fun onLongAction(action: OverlayAction) {
        when (action.heldRow) {
            HeldRow.COLOUR_PRESETS ->
                panel.value = panel.value.copy(presetsExpanded = !panel.value.presetsExpanded)
            HeldRow.CROSSHAIR_QUICK_PICK ->
                panel.value = panel.value.copy(crosshairExpanded = !panel.value.crosshairExpanded)
            null -> Unit
        }
    }

    /**
     * A preset chip: load its values, remember which one it was, and apply.
     *
     * Read back by id rather than carried in the window state — §24A.2, the reason [OverlayPreset] holds
     * a name and an id and not fourteen values.
     *
     * A preset deleted in the editor while this panel sat over a game is a real case, and the honest
     * answer is to say so and take the chip away rather than to apply the last thing that was there.
     */
    private fun onPreset(id: Long) {
        lifecycleScope.launch {
            val preset = colorPresets.preset(id)
            if (preset == null) {
                toast(getString(R.string.overlay_preset_missing))
                if (panelOpen.value) probePanel()
                return@launch
            }
            preferences.setColorCorrection(preset.correction)
            preferences.activeColorPresetId = preset.id
            val result = colour.apply(preset.correction, coordinator.gaming.value.playing)
            // Silent only when the screen actually changed. A preset whose every value this display has no
            // sink for "applies" without a single write, and a chip that lights up over an unchanged screen
            // is exactly the button §32 rules out — so the sentence the result carries is shown.
            if (!result.isApplied || result.plan.engagesNothing) toast(result.message)
            if (panelOpen.value) probePanel()
        }
    }

    /**
     * A shape chip: stretch the display to it, or take the stretch off.
     *
     * Applies on the tap with no confirmation step, which is what "instant apply" means and what every
     * other control in this panel does — and it is safe to do here for a reason worth naming: the row's
     * first chip is always native, so the undo for a tap the user regrets is one tap away and is on screen
     * already. [DisplaySizeController.apply] refuses a size the panel cannot take before writing anything,
     * so the chips cannot walk the display somewhere it cannot come back from.
     *
     * The outcome is announced whenever it is not a confirmed success. A display size that was asked for
     * and silently ignored is the specific failure §3 names — some builds decline an override for the
     * built-in screen — and the chip row would otherwise sit there with nothing filled and nothing said.
     *
     * A saved custom shape takes the same path through [DisplaySizeController.apply]'s choice overload: it
     * is a literal size, so it is checked against the panel and read back exactly as a typed pair is. The
     * only difference is that it has no preset to route through.
     *
     * Re-probed afterwards for the same reason the colour chips are: the plate on the tile, the filled
     * chip and the note under the row are all read from the display, not from what was just requested.
     */
    private fun onAspect(choice: AspectChoice) {
        lifecycleScope.launch {
            val outcome = displaySize.apply(choice, coordinator.gaming.value.playing)
            if (!outcome.isSuccess) toast(outcome.message)
            if (panelOpen.value) probePanel()
        }
    }

    /**
     * A rate chip: hold the display at it, or stop holding it.
     *
     * Straight through [RefreshRateController], which is the same object the profile editor's rate field
     * writes through and the same one a game launch applies a profile's `targetRefreshRate` with. That
     * matters more here than it reads: pinning a rate is `Settings.System.min_refresh_rate` and
     * `peak_refresh_rate` written together, verified by reading them back, with a per-chipset caveat about
     * builds that accept both and honour neither. A second path that wrote one key, or skipped the
     * verification, or reported "done", would be a control that disagreed with the one in Settings about
     * what the display is doing. So the panel has no rate logic of its own — [refreshRateFeedback] is a
     * pure mapping of the outcome onto two pieces of panel state, not a second implementation.
     *
     * Applied on the tap with no confirmation, like the shape chips, and safe for the same structural
     * reason: the row's first chip is "leave alone", so the undo is one tap away and already on screen.
     *
     * The re-probe at the end is not what fills the chip — [pinnedRate] is set here, from the outcome,
     * before it runs. It is there because a rate change is a real change to the display and the rest of
     * the panel reads from the display.
     */
    private fun onRate(rateHz: Float?) {
        lifecycleScope.launch {
            val outcome = if (rateHz == null) refreshRate.release() else refreshRate.apply(rateHz)
            val feedback = refreshRateFeedback(requestedHz = rateHz, outcome = outcome)
            pinnedRate = feedback.pinnedRateHz
            rateNote = feedback.message
            // Toasted as well as noted under the row, because the row can be scrolled off a short plate
            // and "nothing happened" needs to reach the user who is looking at the game.
            feedback.message?.let(::toast)
            if (panelOpen.value) probePanel()
        }
    }

    /**
     * A design chip: change the saved crosshair's shape.
     *
     * The same write the crosshair screen makes, and that is the requirement rather than an implementation
     * detail. [CrosshairRepository.save] is a whole-row upsert, so the change is read-modify-write on the
     * preset that is *resolved* — `copy`, `normalised()`, save — which is exactly what the editor's own
     * `edit {}` does. There is deliberately no quick-pick copy of the crosshair anywhere: a design tapped
     * here is the design the crosshair screen opens on, because there is only one row.
     *
     * Nothing is poked afterwards. [resolveCrosshair] is collecting the presets table, so the save re-emits,
     * the resolved preset changes, and the crosshair window redraws where it stands — see its own KDoc, which
     * is the same mechanism a slider in the editor uses to redraw over a game. The panel's filled chip follows
     * from there rather than from what was just requested, which is why the probe is in that collector and not
     * in this handler: a chip filled here would be filled from the write, and a chip filled there is filled
     * from the crosshair that is actually on the screen.
     */
    private fun onCrosshairDesign(design: CrosshairDesign) {
        editCrosshair { it.copy(design = design) }
    }

    /** A swatch: change the saved crosshair's colour. Everything in [onCrosshairDesign] applies. */
    private fun onCrosshairColour(argb: Int) {
        editCrosshair { it.copy(colorArgb = argb) }
    }

    /**
     * The one write path both crosshair chips take.
     *
     * Reads [crosshairPreset] rather than the repository, so the row that is changed is the row that is being
     * drawn — on a device with several saved crosshairs those are not the same thing, and editing the first
     * one in the table while a profile draws the third is the bug this closes.
     *
     * Null means the presets table is empty, which the seeded defaults normally rule out and which the row
     * itself already explains. Guarded anyway rather than asserted: a service that threw here would take the
     * overlay down over a chip tap.
     */
    private fun editCrosshair(transform: (CrosshairPreset) -> CrosshairPreset) {
        val current = crosshairPreset.value ?: return
        lifecycleScope.launch {
            crosshairs.save(transform(current).normalised())
        }
    }

    /**
     * Runs one panel action.
     *
     * A `when` with no `else`, so an action added to [OverlayAction] and not handled here fails to
     * compile — §32's "no button that does nothing" made structural rather than remembered. The overlay
     * toggles go back through [OverlayController] instead of touching a window directly, so a toggle from
     * the panel and the same toggle from the settings screen end in the same state.
     */
    private suspend fun execute(action: OverlayAction) {
        when (action) {
            OverlayAction.PILL -> {
                val next = !overlays.desired.value.pill
                overlays.setPill(next)
                // Persisted, because a toggle here is the user changing their mind about the pill rather
                // than a temporary override: the settings screen shows the same switch.
                preferences.updateOverlay { it.copy(showPill = next) }
            }
            OverlayAction.CROSSHAIR -> {
                val request = overlays.desired.value
                val next = !request.crosshair
                overlays.setCrosshair(next)
                // Persisted like the pill, and for the same reason, with one condition the pill does not
                // need: these two flags are the manual state the next launch is rebuilt from, and while a
                // profile is driving the overlay the controller deliberately leaves the manual request
                // alone. Writing the flag then would put the stored state out of step with it — the
                // profile's session-long override would outlive the session.
                if (!request.fromProfile) preferences.showCrosshairOverlay = next
            }
            OverlayAction.HUD -> {
                val request = overlays.desired.value
                val next = !request.hud
                overlays.setHud(next)
                if (!request.fromProfile) preferences.showHudOverlay = next
            }
            // The loupe is two things where the crosshair is one — a window *and* a capture feed — so this
            // branch also drives the projection. Turning it on asks for the feed (through consent when no
            // projection is held yet); turning it off stops the feed, but only when a projection could be
            // running one, since a stop with none would send the user to the consent sheet just to switch
            // something off. The window itself follows [OverlayController.setMagnifier] like the others.
            //
            // Not persisted, unlike the crosshair and HUD. Their flags are the manual state the next launch
            // rebuilds from, but the feed needs a live MediaProjection and consent for one does not survive
            // the process — a magnifier "remembered" across a restart would be a switch shown on with an
            // empty loupe behind it. So the loupe is a within-session control, and [restoreManualState]
            // leaves it off.
            OverlayAction.MAGNIFIER -> {
                val next = !overlays.desired.value.magnifier
                overlays.setMagnifier(next)
                if (next) {
                    startCapture(CapturePurpose.START_FRAME_FEED)
                } else if (capture.hasProjection()) {
                    startCapture(CapturePurpose.STOP_FRAME_FEED)
                }
            }
            // Scout is the loupe's sibling — a window plus the same shared feed — and toggles exactly like it,
            // which is why this mirrors [MAGNIFIER] line for line: the feed is asked for on the way on (through
            // consent when no projection is held yet) and stopped on the way off when one could be running.
            // reconcile()'s unified feed block is the backstop that keeps the frames alive if the loupe or a
            // Hunt grade still needs them — a stop here it would undo is silently resumed there. Not persisted,
            // for the loupe's reason: a feed cannot survive the consent it needs across a restart.
            OverlayAction.SCOUT -> {
                val next = !overlays.desired.value.scout
                overlays.setScout(next)
                if (next) {
                    startCapture(CapturePurpose.START_FRAME_FEED)
                } else if (capture.hasProjection()) {
                    startCapture(CapturePurpose.STOP_FRAME_FEED)
                }
            }
            // Hunt is a window and — for the capture grades only — the same shared feed. The window always
            // follows [OverlayController.setHunt]; the projection is touched only when the saved grade needs
            // it, so the capture-free MOVIE never asks for one to tint GameCore's own glass. It *is* persisted,
            // unlike the loupe and Scout: a chosen filter is a setting the next launch rebuilds, and
            // [OverlayController.restoreManualState] brings back only the grade that needs no feed. Written
            // when the user flips it, not while a profile drives the overlay, for the crosshair's reason.
            OverlayAction.HUNT -> {
                val request = overlays.desired.value
                val next = !request.hunt
                overlays.setHunt(next)
                if (!request.fromProfile) preferences.updateSettings { it.copy(huntEnabled = next) }
                if (preferences.settings.value.huntFilter.needsCapture) {
                    if (next) {
                        startCapture(CapturePurpose.START_FRAME_FEED)
                    } else if (capture.hasProjection()) {
                        startCapture(CapturePurpose.STOP_FRAME_FEED)
                    }
                }
            }
            // The wheels guide holds no feed — a `FLAG_NOT_TOUCHABLE` sticker on GameCore's own glass like the
            // crosshair — so this is the plainest of the four: the window follows [OverlayController.setWheel]
            // and nothing here touches the projection. Persisted like Hunt and for the same reason, and
            // restored plainly next launch because there is no feed for a remembered flag to strand behind an
            // empty window.
            OverlayAction.WHEEL -> {
                val request = overlays.desired.value
                val next = !request.wheel
                overlays.setWheel(next)
                if (!request.fromProfile) preferences.updateSettings { it.copy(wheelGuideEnabled = next) }
            }
            OverlayAction.SCREENSHOT -> takeScreenshot()
            OverlayAction.RECORD -> toggleRecording()
            // A capture toggle like [RECORD], not a window like [MAGNIFIER], so it holds no overlay flag and
            // changes nothing the reconciler tears down — the buffer lives with the session, and its only
            // stops are the coordinator ending the session and the service being destroyed. The tap just
            // arms or disarms through the capture service: arming asks for a projection (through consent when
            // none is held yet); disarming discards, the same as the notification's Stop. Manual arming takes
            // the default window and quality — the profile-configured window is honoured by the auto-arm the
            // coordinator drives, which is the path that knows the profile.
            OverlayAction.REPLAY -> {
                if (capture.replayRunning.value) {
                    startCapture(CapturePurpose.STOP_REPLAY_BUFFER)
                } else {
                    startCapture(CapturePurpose.START_REPLAY_BUFFER)
                }
            }
            // A one-shot surface, not a toggle with a stored flag: it goes up over the game, learns or is
            // cancelled, and comes down. A second tap while it is up is Cancel, because the layer covers
            // the panel that was tapped and the only way back to it is the surface's own buttons — a tap
            // that did nothing would leave the user with no way out.
            OverlayAction.SCREEN_READ -> {
                if (windows?.isVisible(OverlaySlot.SCREEN_READ_CALIBRATION) == true) {
                    cancelScreenReadCalibration()
                } else {
                    requestScreenReadCalibration()
                }
            }
            OverlayAction.FLASHLIGHT -> report(action, torch.toggle())
            OverlayAction.DO_NOT_DISTURB -> {
                val silencing = audio.doNotDisturbState().valueOrNull?.isSilencing == true
                report(action, audio.setDoNotDisturb(!silencing))
            }
            OverlayAction.ROTATION_LOCK -> report(action, toggleRotationLock())
            // The one tile that opens a screen instead of changing something. Its filled plate still means
            // what every other plate in this grid means — the correction is in force — but fourteen values,
            // a gamma mode and a preset library do not fit in a window that has to stay out of the way of a
            // game, and the three sliders above are the part of it that belongs here. So the tap is a door,
            // and the long press is the shortcut to the thing users want most often: their saved presets.
            OverlayAction.COLOR -> {
                closePanel()
                openApp(MainActivity.DESTINATION_COLOUR)
            }
            // Opens the shape chips rather than a screen, unlike the tile above it. The whole control is
            // four sizes computed from this display, and they fit in a row; there is nothing left over to
            // put on a screen. So the tap that would have been a door is the control itself, and the way
            // back to native is the first chip it reveals.
            OverlayAction.ASPECT ->
                panel.value = panel.value.copy(aspectsExpanded = !panel.value.aspectsExpanded)
            // Opens its chips on the tap for the same reason the tile above it does, and the row it opens
            // has the same shape: every rate this panel reports, plus the way back off them. The chips
            // themselves are [onRate]'s business; this only decides whether they are showing.
            OverlayAction.REFRESH_RATE ->
                panel.value = panel.value.copy(refreshRatesExpanded = !panel.value.refreshRatesExpanded)
            // The one action that changes the window it was tapped in, and it does so without naming a
            // window: the preference is written, [observe]'s `floatingButton` collector reconciles, and
            // [syncPanelLayout] rebuilds the open panel in the other shape. Which means a switch from here
            // and a switch from the settings screen take the same path, and this branch cannot leave a
            // panel on screen in a layout the stored preference disagrees with.
            //
            // Written through the narrow [SecurePreferenceStore.updatePanelLayout] rather than
            // `updateFloatingButton`, for the reason that writer gives — the panel is open, so the button's
            // position in this process may be a frame ahead of the stored one.
            OverlayAction.PANEL_LAYOUT ->
                preferences.updatePanelLayout(preferences.floatingButton.value.panelLayout.next())
            OverlayAction.STOP_SESSION -> {
                closePanel()
                // Through the coordinator, which routes it through the detector: that is what suppresses
                // the game until the user actually leaves it, instead of it being announced again on the
                // next poll a second later.
                coordinator.stopCurrent()
            }
            OverlayAction.OPEN_APP -> {
                closePanel()
                openApp()
            }
        }
    }

    /**
     * Pins the screen to the orientation it is in, or releases the pin.
     *
     * The current rotation has to be read first. A lock writes `user_rotation`, and writing anything
     * other than what the user is holding rotates the screen under them — locking a phone in landscape
     * would flip it to portrait and then hold it there.
     */
    private suspend fun toggleRotationLock(): ControlOutcome {
        val locked = displayControls.isRotationLocked().valueOrNull ?: false
        if (locked) return displayControls.unlockRotation()
        val degrees = displayReader.read().rotationDegrees
        return displayControls.lockRotation(ScreenRotation.fromSurface(degrees / DEGREES_PER_STEP))
    }

    /**
     * Hands the screenshot to [ScreenRecordingService].
     *
     * Not taken here, and the reason is Android 14: `createVirtualDisplay` is only allowed while a
     * foreground service of type `mediaProjection` is running, so the only place a screenshot can legally
     * be taken is the service that declares that type — even though a screenshot is not a recording.
     *
     * The panel closes first and the capture waits for the window to actually leave the screen. A
     * screenshot with GameCore's own control panel in the middle of it is not the screenshot the user
     * asked for.
     */
    private suspend fun takeScreenshot() {
        closePanel()
        // A Screenshot pin can fire this from the sheet; the sheet has to leave the frame too, or the
        // screenshot has GameCore's own strip in the corner of it. The dock panel is the third surface that
        // can fire it (§3.7.1, feature 5) and the same sentence applies to it — it is a plate in the middle
        // of the screen, so a dock-fired screenshot that left it up would capture the control the user
        // pressed to take the screenshot.
        closeQuickSheet()
        closeDockPanel()
        delay(CAPTURE_SETTLE_MILLIS)
        startCapture(CapturePurpose.SCREENSHOT)
    }

    private suspend fun toggleRecording() {
        if (capture.recording.value.isRecording) {
            startCapture(CapturePurpose.STOP_RECORDING)
            return
        }
        closePanel()
        closeQuickSheet()
        // Not reachable from the dock's vocabulary today — [DockActionId] has no recording control — but
        // closed for [takeScreenshot]'s reason rather than left to whoever adds one: the first frame of the
        // recording is as much a screenshot as the screenshot is.
        closeDockPanel()
        delay(CAPTURE_SETTLE_MILLIS)
        startCapture(CapturePurpose.START_RECORDING)
    }

    /**
     * Starts a capture, through the consent activity when there is no projection to reuse.
     *
     * A service cannot ask for `MediaProjection` consent — it arrives as an activity result — which is
     * why §24B's "recording gets its own permission flow" is not a matter of style. An existing consent
     * is reused, so a second screenshot in the same session does not re-prompt.
     */
    private fun startCapture(purpose: CapturePurpose) {
        try {
            if (capture.hasProjection()) {
                ContextCompat.startForegroundService(this, ScreenRecordingService.intentFor(this, purpose))
            } else {
                startActivity(CaptureConsentActivity.intentFor(this, purpose))
            }
        } catch (refused: IllegalStateException) {
            // Foreground-service or background-activity start refused by the platform.
            toast(getString(R.string.overlay_capture_failed))
        } catch (denied: SecurityException) {
            toast(getString(R.string.overlay_capture_failed))
        }
    }

    /**
     * Brings GameCore to the front, optionally on a particular screen.
     *
     * [destination] is one of [MainActivity]'s own constants and never anything the user typed. That is
     * the whole of the contract: the activity treats the extra as untrusted and matches it against a
     * closed list, so a third-party app that guesses the extra's name can reach a GameCore screen and
     * nothing else — no path, no id, no package name travels this way.
     */
    private fun openApp(destination: String? = null) {
        val intent = Intent(this, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        destination?.let { intent.putExtra(MainActivity.EXTRA_DESTINATION, it) }
        try {
            startActivity(intent)
        } catch (denied: SecurityException) {
            // Background activity starts are restricted from Android 10, and the exemption that applies
            // here is the overlay permission itself. If it has just been revoked, this is how we find out.
            toast(getString(R.string.overlay_open_failed))
        }
    }

    /**
     * Says what an action did, and remembers a refusal that is not going to change by itself.
     *
     * An applied outcome is silent: the user watched the torch come on. Anything else is a toast, because
     * the alternative — a button that was tapped and did nothing visible — is the failure mode §32 names.
     * A structural refusal is also recorded in [denied] so the second tap is prevented rather than
     * repeated, while a one-off [ControlOutcome.Failed] leaves the button alone; a write the platform
     * refused once may well work on the next attempt.
     */
    private fun report(action: OverlayAction, outcome: ControlOutcome) {
        if (outcome.isApplied) {
            denied.value = denied.value - action
            return
        }
        when (outcome) {
            is ControlOutcome.RequiresAccess, is ControlOutcome.Unsupported ->
                denied.value = denied.value + (action to outcome.message)
            else -> Unit
        }
        toast(outcome.message)
    }

    private fun toast(message: String) {
        if (message.isBlank()) return
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    /**
     * [report] for a level, with one deliberate difference: an applied outcome is silent even when it
     * carries a detail.
     *
     * [AudioControls.setMediaVolumePercent] says "set to 40%, the closest level this device allows" when
     * it rounds a request to a stream step, and that is true of nearly every drag — a toast each time
     * would be noise over a game. The slider says the same thing better by moving to where the device
     * actually went, which [refreshLevels] makes it do a moment later.
     */
    private fun reportLevel(level: OverlayLevel, outcome: ControlOutcome) {
        if (outcome.isApplied) {
            deniedLevels.remove(level)
            return
        }
        when (outcome) {
            is ControlOutcome.RequiresAccess, is ControlOutcome.Unsupported ->
                deniedLevels[level] = outcome.message
            else -> Unit
        }
        toast(outcome.message)
    }

    private fun px(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    /** The inverse of [px], for handing a measured amount of room to a composable. */
    private fun dp(px: Int): Int = (px / resources.displayMetrics.density).toInt()

    private companion object {
        /**
         * How far the button and the panel stop short of the physical edge.
         *
         * A few pixels, for curved glass: a control flush against the edge of a phone with a waterfall
         * display is partly under the curve, where it both looks wrong and competes with the back gesture.
         */
        const val EDGE_MARGIN_DP = 6

        /**
         * How far the Instant Replay save controls (§3.6) sit below the top edge. Centred horizontally by
         * gravity, so only the vertical offset is set here — enough to clear the status bar and notch on a
         * phone held either way, and low enough to stay out of the way of a game's own top HUD.
         */
        const val REPLAY_PILL_TOP_MARGIN_DP = 36

        /** The gap between the floating button and the panel it opens. */
        const val PANEL_GAP_DP = 8

        /**
         * The dock handle's width as a multiple of its height, used only to shape the very first,
         * pre-measured [dockFrame]. It mirrors [com.gamecore.core.overlay.FloatingDock]'s own private
         * `WIDTH_FACTOR`; the two are read once at open, so a drift between them costs at most one frame's
         * clamp before the measured pass corrects it — see [dockFrame].
         */
        const val DOCK_WIDTH_FACTOR = 1.6f

        /**
         * The width the quick sheet's window is laid out at, matching the top of the composable's own
         * `widthIn(max = 300.dp)` clamp so the window is exactly as wide as the sheet draws itself. Laying
         * it out at a known width is what lets [openQuickSheet] place the right edge without waiting for a
         * measure — the same reason [openPanel] uses a fixed width for its own placement.
         */
        const val QUICK_SHEET_WIDTH_DP = 300

        /**
         * The wheel quick panel's window width, matching [WheelQuickPanel]'s own `PANEL_WIDTH`.
         *
         * Like [QUICK_SHEET_WIDTH_DP], fixing it before layout is what lets the opener place the edge
         * exactly rather than estimating from an unmeasured view.
         */
        const val WHEEL_QUICK_PANEL_WIDTH_DP = 286

        /**
         * How long after a quick-sheet slider stops moving before its value is written.
         *
         * The sheet's slider fires on every drag frame (§4 gives it one callback, not the panel's
         * drag-then-commit pair), and brightness writes go through the elevated shell. Coalescing to one
         * write this long after the finger settles keeps a drag from being sixty shell round trips (§9),
         * while being short enough that the level lands as soon as the user lets go. See [onQuickLevel].
         */
        const val QUICK_LEVEL_COMMIT_MILLIS = 120L

        /**
         * The room below the button that is worth opening into.
         *
         * Above the button is only preferred when below is thinner than this *and* thinner than above:
         * the panel scrolls, so a slightly short one is better than one that jumps to the other side of
         * an icon the user just tapped.
         */
        const val PANEL_MIN_ROOM_DP = 260

        /** The panel's session timer is the only thing in it that changes on a clock. */
        const val PANEL_TICK_MILLIS = 1_000L

        /**
         * How often the end-session ring repaints while the finger is held.
         *
         * Its own fast loop, not the 1 s [PANEL_TICK_MILLIS] — a ~2 s ring ticked once a second would jump
         * in two steps. ~30 ms is roughly a frame; the loop stops the instant the hold completes, so it is
         * live only for the couple of seconds a finger is actually down.
         */
        const val END_HOLD_FRAME_MILLIS = 30L

        /**
         * How long a Quick Trigger waits for the floating button before opening the panel anyway.
         *
         * Long enough for a cold service start to get its first window up, short enough that a trigger
         * never feels like it was ignored. On expiry the panel opens regardless, positioned against
         * whatever the window manager reports, because a panel in the wrong place is still better than
         * a shortcut that did nothing.
         */
        const val PANEL_ANCHOR_TIMEOUT_MS = 900L

        const val PANEL_ANCHOR_POLL_MS = 30L

        /**
         * How long to wait after closing the panel before capturing.
         *
         * `removeView` is asynchronous — the window is gone once the system has composited a frame
         * without it, not when the call returns. A handful of frames is enough to be sure the screenshot
         * does not contain the panel the user just tapped, and short enough that it does not feel like a
         * delay.
         */
        const val CAPTURE_SETTLE_MILLIS = 120L

        /** `Surface.ROTATION_*` counts quarter turns; [DisplayReader] reports degrees. */
        const val DEGREES_PER_STEP = 90

        /**
         * How many rates a display has to report before the panel offers a choice of them.
         *
         * Two, matching [DisplayReader.hasVariableRefreshRate]'s own test rather than restating it as one:
         * a row holding a single chip reads as a control that failed to load, and there is nothing for the
         * user to decide on a panel with one mode. Below this the tile is dimmed with a reason, which is a
         * different thing from a row of one.
         */
        const val MIN_SELECTABLE_RATES = 2

        /**
         * How long a calibration request waits for its consent result before it is forgotten.
         *
         * The consent Activity has no cancellation callback to this service. If the user backs out of the
         * system sheet, this is what stops the request from opening a surface a minute later when some
         * other feature happens to grant a projection.
         */
        const val SCREEN_READ_PENDING_TIMEOUT_MILLIS = 60_000L
    }
}
