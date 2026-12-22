package com.gamecore.core.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.Composable
import com.gamecore.core.permissions.PermissionChecker

/** The windows GameCore can put on screen. One live view each, at most. */
enum class OverlaySlot {
    /** The draggable button of §7. Takes touches. */
    BUTTON,

    /** What the button expands into. Takes touches, and dismisses when one lands outside it. */
    PANEL,

    /**
     * The quick sheet of §4: a narrow edge-anchored strip of pinned toggles that a single tap on the
     * button opens (the full [PANEL] is the double-tap). Takes touches, and dismisses on an outside tap
     * like the panel — it is narrow, so "outside" exists. A separate slot from [PANEL] so the two never
     * share a window: opening one must not hide the other through the same [hide] call.
     */
    QUICK_SHEET,

    /**
     * The in-game panel-layout chooser: a small plate anchored to the button with the four
     * [com.gamecore.core.model.PanelLayoutStyle] choices. Takes touches and dismisses on an outside tap,
     * like the sheet. Its own slot rather than a mode of [QUICK_SHEET] so opening one always tears down
     * the other through its own [hide], and so a choice made here never races the sheet's auto-close.
     */
    LAYOUT_PICKER,

    /** The stats pill of §8. Never takes touches. */
    PILL,

    /** The crosshair of §9. Full screen, never takes touches. */
    CROSSHAIR,

    /** The user's HUD layout from §10. Full screen, never takes touches. */
    HUD,

    /**
     * The pinned magnifier of §13. Full screen, never takes touches: like the crosshair and the HUD it is
     * a decoration the player looks *through*, so it must pass every touch to the game. The window covers
     * the screen but the loupe it draws is a single corner rectangle computed from the [MediaProjection]
     * frame; the rest is transparent. A separate slot so hiding the magnifier never disturbs the crosshair
     * or the HUD sharing the screen with it.
     */
    MAGNIFIER,

    /**
     * The Instant Replay save controls of §3.6: the status chip and the "Save last N" pill, up only while
     * the rolling buffer is running. Takes touches — unlike the pill, crosshair, HUD and magnifier, this is
     * an action the player reaches for mid-game, not a decoration looked through, so the save has to be
     * tappable. It is the one deliberate dead zone: a small self-anchored strip along the top edge, present
     * only while buffering, so the touch-blocked area exists exactly when the action it carries does. A
     * separate slot so showing or hiding it never disturbs a recording pill or the magnifier beside it.
     */
    REPLAY,

    /**
     * The §Scout zoom pane. Full screen, never takes touches — like the magnifier it is a decoration the
     * player looks through, so every touch passes to the game. Its own slot so parking or hiding Scout never
     * disturbs the loupe sharing the screen: the two are siblings, both centre-crops lifted into a corner,
     * and either can be up without the other.
     */
    SCOUT,

    /**
     * The §Hunt grade. Full screen, never takes touches. The capture-free grade paints a translucent tint
     * and vignette the player still sees the game through; the capture-based grades paint the re-graded
     * frame back opaque. A separate slot so switching Hunt on or off never disturbs the crosshair, HUD,
     * loupe or Scout pane it may share the screen with.
     */
    HUNT,

    /**
     * The §Wheels feel-guide ring. Full screen, never takes touches: a `FLAG_NOT_TOUCHABLE` sticker on the
     * glass like the crosshair, marking where an on-screen stick sits. Its own slot so it can come up beside
     * the crosshair without either hiding the other through a shared [hide].
     */
    WHEEL,

    /**
     * The High Sensitivity Wheel itself: a real touchable joystick, not the feel-only [WHEEL] guide.
     *
     * A bounded window (the profile's diameter) rather than full screen, because it is a control under a
     * thumb, not a layer looked through. It is **touchable while in positioning/calibration**, and it is
     * touchable in gaming mode only while the injector is ready — the service enforces both by choosing
     * the window flags when it reconciles. Its own slot so the guide ring and the real wheel can coexist
     * if a user wants both.
     */
    WHEEL_STICK,

    /**
     * The floating handle that arms and disarms the wheel. The same shape of window as [BUTTON] and
     * [DOCK] — dragged, tapped and long-pressed — and its own slot for the same reason: all three can be
     * on screen at once and none may tear down another through a shared [hide].
     */
    WHEEL_BUTTON,

    /**
     * The wheel's quick-controls sheet: tap-target mode, precision, turbo, lock, sensitivity and a route
     * to the full screen. Anchored to [WHEEL_BUTTON], closes on an outside tap, and never carries the
     * gesture stream — the wheel's touch path lives in [WHEEL_STICK] and must not be interrupted by a
     * panel opening.
     */
    WHEEL_QUICK_PANEL,

    /**
     * The §Dock handle: a small draggable button the user parks against an edge, the same shape of window as
     * [BUTTON]. Takes touches — it is dragged and tapped, not looked through — and it is the collapsed state
     * of the dock, expanding into [DOCK_PANEL] on a tap. Its own slot so it can sit beside the game button
     * without either hiding the other through a shared [hide].
     */
    DOCK,

    /**
     * What the dock expands into: a compact control panel, the dock's equivalent of the button's [PANEL].
     * Takes touches and dismisses on an outside tap, so the player can close it by tapping the game behind
     * it. A separate slot from [DOCK] so the panel and its handle never share a window — opening the panel
     * must not tear down the handle that anchors it.
     */
    DOCK_PANEL,

    /**
     * The §3.7.1 in-game placement surface for a volume trigger point: a full-screen layer the player aims
     * *through* to put the trigger's mark on something in the game.
     *
     * One of two slots that are both full screen **and** touchable ([SCREEN_READ_CALIBRATION] is the
     * other), which every other window here deliberately is not — a full-screen touchable window is a total
     * dead zone in the game underneath, and that is precisely what this one is for. Every touch it swallows
     * is a touch meant for it: the player is choosing a point, and a tap that fell through to the game would
     * fire whatever it landed on instead of placing the mark. It is therefore up only while the user is
     * placing, torn down by its own Done or Cancel, and never driven by a stored preference — there is no
     * state in which GameCore leaves this window on screen.
     *
     * Its own slot rather than a mode of [DOCK_PANEL] because the two are opposite shapes of window and are
     * up at different times: the dock panel closes on its way here, so sharing a slot would have the panel's
     * teardown and this window's add race over one view.
     */
    TRIGGER_PLACEMENT,

    /**
     * The in-game screen-read calibration surface: two rectangles the player drags over a game's own FPS
     * and ping counters, a keypad for the values they read, and the learned/refused result.
     *
     * Full screen and touchable for [TRIGGER_PLACEMENT]'s reason — every touch is meant for the boxes on
     * it, and a touch that fell through would hit whatever the game has under the counter. It is the only
     * slot marked `secure`, and the reason is the calibration itself: the two rectangles are
     * positioned over live game pixels, and a screenshot of this surface would carry a crop of the game's
     * HUD in the places the boxes sit. `FLAG_SECURE` keeps it out of screenshots and recordings.
     */
    SCREEN_READ_CALIBRATION,

    /**
     * The §3.7.1 persistent mark showing where a volume trigger presses. Full screen, never takes touches.
     *
     * [CROSSHAIR]'s kind of window and for [CROSSHAIR]'s reason: a sticker on the glass the player glances at
     * and never aims at. `FLAG_NOT_TOUCHABLE` is load-bearing here beyond the usual — the mark sits exactly
     * on the thing the trigger presses, which in a game is a fire button, so a window that took touches would
     * turn the one spot the player most needs into the one spot they cannot reach.
     *
     * A separate slot from [TRIGGER_PLACEMENT] because the two are up at opposite times and have opposite
     * touch behaviour, and a separate slot from [CROSSHAIR] because either can be up without the other.
     */
    TRIGGER_MARKER,

    /**
     * The three windows a plugin's overlay module can occupy. Bounded — never full screen — and never
     * touchable.
     *
     * These are the only slots in this enum whose *content* comes from outside GameCore, so they are also
     * the only ones whose constraints are a security boundary rather than a design preference:
     *
     *  - **Never touchable.** The module is drawn from a tree of validated nodes, and the node types that
     *    could want a touch (button, slider, switch, scroll) are rejected by the codec before a module is
     *    ever built. So the window is `FLAG_NOT_TOUCHABLE` and the thing inside it has nothing to touch —
     *    two independent reasons, which is what you want for the one window a third party supplies. A
     *    plugin cannot be handed a dead zone over someone's game.
     *  - **Never full screen.** The size is a closed enum of small, medium and large boxes, so a module
     *    cannot grow into a surface that covers the game by arithmetic on a width.
     *
     * Three fixed slots rather than a map keyed by plugin id because [live] holds one view per slot and
     * every call site here — [hide], [hideAll], [visible] — is built on that. A richer key would touch all
     * of them to buy a fourth simultaneous module, so instead the registry caps what it hands over and the
     * manager says when a module was dropped. Three is the cap, stated once, in the enum that enforces it.
     *
     * Modules **ride along** with a session that is already up, the rule [TRIGGER_MARKER] follows: they are
     * drawn beside the pill, the button or the dock and go down with them. A plugin module is not a reason
     * to keep the overlay service alive on its own — a background service running because a plugin would
     * like to draw something is a battery cost the user never asked for.
     */
    PLUGIN_MODULE_1,
    PLUGIN_MODULE_2,
    PLUGIN_MODULE_3,

    /**
     * The ten floating Actions triggers, one window each.
     *
     * Each is a small, touchable button the user places over a game and binds to a saved sequence. They
     * are separate slots rather than one window drawing ten buttons because each has its own stored
     * position, size and visibility, and a single window would have to be as large as the screen to
     * contain the one a user parked in the opposite corner — a full-screen dead zone for nine buttons
     * that are not there. Ten fixed slots also keep [OverlayWindows.live] honest: one view per slot, so
     * hiding slot 3 can never take down slot 7.
     *
     * Only bound and visible triggers are shown. An unbound trigger is not drawn over a game, because a
     * button that does nothing is a dead zone with no purpose; it is still editable in the Actions
     * screen, where there is no game underneath to block.
     */
    ACTION_TRIGGER_1,
    ACTION_TRIGGER_2,
    ACTION_TRIGGER_3,
    ACTION_TRIGGER_4,
    ACTION_TRIGGER_5,
    ACTION_TRIGGER_6,
    ACTION_TRIGGER_7,
    ACTION_TRIGGER_8,
    ACTION_TRIGGER_9,
    ACTION_TRIGGER_10,

    /**
     * The compact Actions recording/playback indicator.
     *
     * Touchable, unlike the performance pill, because it carries the one control that must always be
     * reachable while a sequence is injecting: Stop. It is a small strip rather than a full-screen
     * window, so the dead zone it creates exists exactly while an Actions session is running and covers
     * only the buttons it draws. Its own slot so showing it never disturbs a trigger, the wheel or the
     * floating button beside it.
     */
    ACTIONS_STATUS;

    companion object {
        /**
         * The plugin-module slots, in the order the registry fills them.
         *
         * The size of this list *is* the cap on simultaneous plugin modules, so the cap lives in the same
         * declaration as the windows that implement it instead of as a number written somewhere else that
         * could drift away from how many slots actually exist. The plugin layer carries its own copy of
         * the number — it cannot see this enum, by design — and a test asserts the two agree.
         */
        val PLUGIN_MODULES: List<OverlaySlot> = listOf(PLUGIN_MODULE_1, PLUGIN_MODULE_2, PLUGIN_MODULE_3)

        /**
         * The Actions trigger slots in slot order.
         *
         * The list's size is the cap [com.gamecore.actions.model.ActionTrigger.MAX_SLOTS] names, and the
         * two are asserted equal in a test: the model cannot import this enum (it is pure Kotlin and the
         * planner is unit-tested on the JVM), so the number is stated twice and checked rather than
         * derived from a magic ten in three places.
         */
        val ACTION_TRIGGERS: List<OverlaySlot> = listOf(
            ACTION_TRIGGER_1,
            ACTION_TRIGGER_2,
            ACTION_TRIGGER_3,
            ACTION_TRIGGER_4,
            ACTION_TRIGGER_5,
            ACTION_TRIGGER_6,
            ACTION_TRIGGER_7,
            ACTION_TRIGGER_8,
            ACTION_TRIGGER_9,
            ACTION_TRIGGER_10,
        )

        /** The slot for a zero-based trigger index, or null outside 0 until [ACTION_TRIGGERS] size. */
        fun actionTrigger(index: Int): OverlaySlot? = ACTION_TRIGGERS.getOrNull(index)
    }
}

/**
 * How one overlay window should be laid out.
 *
 * [touchable] is the field that matters most. A window that takes touches and covers part of a game is
 * a dead zone in that game — taps land on GameCore and the player's ability to shoot at whatever is
 * behind the pill quietly disappears. Only the button and the panel are touchable; the pill, the
 * crosshair and the HUD are decoration and must pass every touch through.
 */
data class OverlayWindowSpec(
    val x: Int = 0,
    val y: Int = 0,
    /** [WindowManager.LayoutParams.WRAP_CONTENT] unless the window is full screen. */
    val width: Int = WindowManager.LayoutParams.WRAP_CONTENT,
    val height: Int = WindowManager.LayoutParams.WRAP_CONTENT,
    val touchable: Boolean = false,
    /** True for the crosshair and the HUD, which are positioned by their own content. */
    val fullScreen: Boolean = false,
    /**
     * Adds `FLAG_SECURE`, keeping the window out of screenshots and screen recordings.
     *
     * Only the calibration surface sets it. The reason is that the surface itself is positioned over a
     * game's HUD: without the flag, a screenshot taken while calibrating would capture the very pixels the
     * rectangles are aimed at, in a file the user might share. The live reader's crop is never drawn in any
     * other window, so no other overlay needs it.
     */
    val secure: Boolean = false,
    /** Delivers outside taps to the view so the panel can close itself. Implies [touchable]. */
    val dismissOnOutsideTouch: Boolean = false,
    /**
     * Measures [y] up from the bottom edge of the screen instead of down from the top, so the window
     * grows upwards.
     *
     * For the control panel, whose height depends on how many action buttons, sliders and stats it ends
     * up drawing — the one measurement that cannot be known before it is laid out. The panel opens
     * against the floating button, and a button sitting low on the screen needs the panel to grow *up*
     * from it. Computing a y for that would need the height; anchoring the bottom edge at
     * `screenHeight - buttonTop` lets the window system do the same arithmetic with the real
     * measurement, which is exact rather than an estimate.
     */
    val anchorBottom: Boolean = false,
    /**
     * Centres the window horizontally instead of measuring [x] from the left edge, so a `WRAP_CONTENT`
     * window sits mid-screen without its width — unknown until it is laid out — being measured first. With
     * this set, [x] becomes an offset from centre (0 for dead centre).
     *
     * For the Instant Replay controls ([OverlaySlot.REPLAY]), which are not draggable and hold no stored
     * coordinate: they belong centred along the top edge, and centring by gravity is exact on the very
     * first frame, where computing a centred x from a not-yet-measured width would place them half a
     * window off until something triggered a re-clamp.
     */
    val centerHorizontal: Boolean = false,
)

/**
 * Everything GameCore does to `WindowManager`, in one place.
 *
 * Not a singleton and not injected: it holds live `View`s, and the lifetime of a live view is the
 * lifetime of the service that owns the window. A singleton would outlive
 * [com.gamecore.service.GamingOverlayService] and leak every view the last run added — visible to the
 * user as a floating button that cannot be removed without a force-stop.
 *
 * Every entry point returns a `Boolean` rather than throwing. The three failures are all reachable on a
 * device the user is holding: overlay permission revoked from Settings while the service runs
 * (`BadTokenException` on the *next* `addView`, not at revocation time), a manufacturer ROM that
 * refuses overlay windows to non-system apps (`SecurityException`), and a view removed twice because
 * two stop paths raced (`IllegalArgumentException`). §28 asks for all of them handled without a crash,
 * and a crash here is particularly bad: it takes the foreground service down mid-game.
 */
class OverlayWindows(
    private val context: Context,
    private val permissions: PermissionChecker,
) {

    private val windowManager: WindowManager? =
        context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager

    private val live = mutableMapOf<OverlaySlot, View>()

    /** Slots currently on screen, for [com.gamecore.core.model.OverlayStatus]. */
    val visible: Set<OverlaySlot> get() = live.keys.toSet()

    /** True when a window could be added right now. Checked before every add, not cached. */
    fun canDraw(): Boolean = windowManager != null && permissions.hasOverlayPermission()

    fun isVisible(slot: OverlaySlot): Boolean = live.containsKey(slot)

    /**
     * The screen as [OverlayFrame] sees it, for a window of the given size.
     *
     * `currentWindowMetrics` on R and up because `getMetrics` is deprecated there and, more to the
     * point, returns the *application* bounds, which on a device in split-screen is not the screen the
     * overlay window is placed in. Below R there is no alternative and the difference does not arise,
     * because an overlay window in split-screen is not something Android 8 and 9 produce.
     */
    @Suppress("DEPRECATION")
    fun frameFor(windowWidth: Int, windowHeight: Int, marginPx: Int = 0): OverlayFrame {
        val manager = windowManager ?: return OverlayFrame.UNMEASURED
        val bounds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            manager.currentWindowMetrics.bounds
        } else {
            null
        }
        val width: Int
        val height: Int
        if (bounds != null) {
            width = bounds.width()
            height = bounds.height()
        } else {
            val metrics = android.util.DisplayMetrics()
            manager.defaultDisplay.getRealMetrics(metrics)
            width = metrics.widthPixels
            height = metrics.heightPixels
        }
        return OverlayFrame(
            screenWidth = width,
            screenHeight = height,
            windowWidth = windowWidth,
            windowHeight = windowHeight,
            marginPx = marginPx,
        )
    }

    /**
     * The frame for a window that is already up, measured from the view itself.
     *
     * The pill's width is whatever its stats add up to and the button's is a configured size in dp; both
     * are known exactly once the view has been laid out, and clamping against an estimate is how a window
     * ends up a few pixels short of the edge it was told to snap to. Null when the slot is not showing or
     * has not been measured yet, which is the caller's cue to fall back to its own estimate — a window is
     * unmeasured for exactly one frame after it is added.
     */
    fun frameFor(slot: OverlaySlot, marginPx: Int = 0): OverlayFrame? {
        val view = live[slot] ?: return null
        if (view.width <= 0 || view.height <= 0) return null
        return frameFor(view.width, view.height, marginPx)
    }

    /**
     * Adds a window, or replaces the one already in that slot.
     *
     * Replacing rather than refusing: a slot's content changes when the user edits its config, and the
     * caller should not have to remember to remove first. Returns false if the window could not be
     * added, in which case nothing is left in the slot.
     */
    fun show(
        slot: OverlaySlot,
        spec: OverlayWindowSpec,
        host: OverlayViewHost,
        content: @Composable () -> Unit,
    ): Boolean {
        val manager = windowManager ?: return false
        if (!host.isRunning || !canDraw()) return false
        hide(slot)
        val view = host.attach(context, content)
        return try {
            manager.addView(view, spec.toLayoutParams())
            live[slot] = view
            true
        } catch (denied: WindowManager.BadTokenException) {
            false
        } catch (refused: SecurityException) {
            false
        } catch (rejected: IllegalStateException) {
            false
        }
    }

    /**
     * Moves a live window. A no-op for a slot that is not showing.
     *
     * `updateViewLayout` rather than remove-and-add, because re-adding a `ComposeView` restarts its
     * composition — the pill would flash and its animations would restart on every drag frame.
     */
    fun move(slot: OverlaySlot, x: Int, y: Int): Boolean {
        val manager = windowManager ?: return false
        val view = live[slot] ?: return false
        val params = view.layoutParams as? WindowManager.LayoutParams ?: return false
        if (params.x == x && params.y == y) return true
        params.x = x
        params.y = y
        return try {
            manager.updateViewLayout(view, params)
            true
        } catch (gone: IllegalArgumentException) {
            // The view was detached between the lookup and the update. Forget it rather than leaving a
            // dead entry that makes `isVisible` lie.
            live.remove(slot)
            false
        }
    }

    /** Reads a live window's current position, so a drag can start from where it actually is. */
    fun positionOf(slot: OverlaySlot): OverlayPlacement? {
        val params = live[slot]?.layoutParams as? WindowManager.LayoutParams ?: return null
        return OverlayPlacement(params.x, params.y, ScreenEdge.FLOATING)
    }

    /**
     * Resizes a live window's width, keeping its right edge on screen. A no-op for a slot that is
     * not showing.
     *
     * A sibling of [move] rather than a widening of it, because [move] compares only x and y and
     * returns early when both already match — a width-only change through it would be dropped
     * without a sign. The two things a caller cannot do separately are done together here: widening
     * a window whose left edge is already well to the right pushes its right edge off screen, and
     * the x that fixes that depends on the new width, so setting the width and re-clamping x in one
     * `updateViewLayout` is what stops the panel from spending a frame hanging over the edge.
     *
     * [marginPx] is the same edge inset [frameFor] and the panel's opening x are given, so a resize
     * lands the window exactly where a fresh open would have.
     *
     * Also `updateViewLayout` rather than remove-and-add, for the reason [move] gives: re-adding a
     * `ComposeView` restarts composition, and here that would mean the panel's sliders snapping back
     * to their loaded values in the middle of a drag.
     */
    fun resize(slot: OverlaySlot, width: Int, marginPx: Int = 0): Boolean {
        val manager = windowManager ?: return false
        val view = live[slot] ?: return false
        val params = view.layoutParams as? WindowManager.LayoutParams ?: return false
        val frame = frameFor(width, view.height, marginPx)
        val x = if (frame.isMeasured) {
            params.x.coerceIn(marginPx.coerceAtMost(frame.maxX), frame.maxX)
        } else {
            params.x
        }
        if (params.width == width && params.x == x) return true
        params.width = width
        params.x = x
        return try {
            manager.updateViewLayout(view, params)
            true
        } catch (gone: IllegalArgumentException) {
            live.remove(slot)
            false
        }
    }

    /**
     * Turns an already-visible window's touchability on or off without re-adding it.
     *
     * This is the High Sensitivity Wheel's pass-through switch. While a wheel gesture is in flight, the
     * overlay must stop being the topmost touchable window at those coordinates, or the injected events
     * would be delivered back to GameCore instead of the game. The *physical* gesture is not lost when the
     * flag changes: `InputDispatcher` keeps delivering a stream to the window it started on as long as that
     * window still exists, even after the window becomes `FLAG_NOT_TOUCHABLE`. On the UP/CANCEL path the
     * service turns touchability back on, so the next gesture lands on the wheel again.
     *
     * `updateViewLayout` rather than remove-and-add, for [move]'s reason: re-adding a `ComposeView` would
     * restart composition and drop the very gesture stream whose lifetime this call exists to preserve.
     *
     * Returns false when the slot is not showing or the platform rejects the update. The caller must treat
     * that as "the pass-through did not happen" and keep its own gesture safety rules; it is not an error
     * that should crash the service.
     */
    fun setTouchable(slot: OverlaySlot, touchable: Boolean): Boolean {
        val manager = windowManager ?: return false
        val view = live[slot] ?: return false
        val params = view.layoutParams as? WindowManager.LayoutParams ?: return false
        val isTouchable = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE == 0
        if (isTouchable == touchable) return true
        val previousFlags = params.flags
        params.flags = if (touchable) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return try {
            manager.updateViewLayout(view, params)
            true
        } catch (gone: IllegalArgumentException) {
            live.remove(slot)
            false
        } catch (refused: SecurityException) {
            // The view may still be attached with the old flags. Restore the local LayoutParams too, or
            // the next call would incorrectly return early as if this rejected update had succeeded.
            params.flags = previousFlags
            false
        } catch (rejected: IllegalStateException) {
            params.flags = previousFlags
            false
        }
    }

    fun hide(slot: OverlaySlot) {
        val view = live.remove(slot) ?: return
        try {
            windowManager?.removeView(view)
        } catch (absent: IllegalArgumentException) {
            // Already gone — the window was removed by the system, or a second stop path beat us here.
        }
    }

    /** Removes every window. Called from the owning service's `onDestroy`. */
    fun hideAll() {
        OverlaySlot.entries.forEach(::hide)
    }

    /**
     * The flag set, which is where an overlay is made either invisible to the app behind it or a
     * permanent obstruction of it.
     *
     * `FLAG_NOT_FOCUSABLE` on everything: an overlay that takes focus steals the hardware back button
     * and the IME from the game underneath, so a player who opens the chat box in a game finds their
     * keyboard talking to nothing.
     *
     * `FLAG_NOT_TOUCHABLE` on everything that is not [OverlayWindowSpec.touchable] — see that field.
     *
     * `FLAG_LAYOUT_NO_LIMITS` only for full-screen windows, so the crosshair reaches under the status
     * bar and the notch cutout and its centre is the centre of the *screen* rather than of the visible
     * rectangle. Applying it to the button would let it be dragged into the cutout.
     *
     * `Gravity.LEFT`, not `START`: x is a stored pixel offset from the left edge of the screen, and
     * `START` resolves against layout direction, so on an RTL locale the same saved coordinate would
     * put the button on the opposite side from where the user left it.
     */
    private fun OverlayWindowSpec.toLayoutParams(): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (!touchable && !dismissOnOutsideTouch) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        if (dismissOnOutsideTouch) {
            flags = flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        }
        if (fullScreen) {
            flags = flags or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        }
        if (secure) {
            flags = flags or WindowManager.LayoutParams.FLAG_SECURE
        }
        return WindowManager.LayoutParams(
            if (fullScreen) WindowManager.LayoutParams.MATCH_PARENT else width,
            if (fullScreen) WindowManager.LayoutParams.MATCH_PARENT else height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = if (anchorBottom) {
                Gravity.BOTTOM or Gravity.LEFT
            } else {
                Gravity.TOP or Gravity.LEFT
            }
            if (centerHorizontal) {
                // Replace the horizontal component only, so a centred window still anchors to top or
                // bottom as [anchorBottom] chose. CENTER_HORIZONTAL makes [x] an offset from centre.
                gravity = (gravity and Gravity.HORIZONTAL_GRAVITY_MASK.inv()) or Gravity.CENTER_HORIZONTAL
            }
            this.x = this@toLayoutParams.x
            this.y = this@toLayoutParams.y
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }
}
