package com.gamecore.actions.overlay

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import com.gamecore.actions.ActionsController
import com.gamecore.actions.model.ActionTrigger
import com.gamecore.actions.model.ActionsUiState
import com.gamecore.core.overlay.OverlaySlot
import com.gamecore.core.overlay.OverlayViewHost
import com.gamecore.core.overlay.OverlayWindowSpec
import com.gamecore.core.overlay.OverlayWindows
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The Actions windows that ride along with the overlay service.
 *
 * ### Why this is not part of the service's reconcile
 *
 * The service's `reconcile()` decides the five windows of the floating overlay from [OverlayController]
 * state. Actions has a different lifetime: its triggers come from a Room table per foreground game, its
 * status chip follows a recorder and a playback engine that outlive any screen, and none of it should be
 * a reason to keep the overlay service alive on its own. Keeping the two apart means a change to a
 * trigger cannot accidentally hide the performance pill, and an Actions session ending cannot tear down
 * the floating button.
 *
 * ### What it draws
 *
 *  - Up to ten trigger buttons, one per visible trigger that has a sequence bound. An unbound trigger is
 *    not drawn over a game: a button that does nothing is a dead zone with no purpose. It stays visible
 *    and editable in the Actions screen, where there is no game underneath to block.
 *  - One status chip while a recording or a playback is running, with pause/resume and the emergency
 *    stop. It is a small strip, not a full-screen layer, so the dead zone it creates exists exactly
 *    while there is something to stop.
 *
 * Every window is rebuilt only when its content changes; a drag calls [OverlayWindows.move], which
 * updates the layout without restarting the composition. Rebuilding on every drag frame would restart
 * the button's press animation and make a drag feel like it is fighting the finger.
 */
class ActionsOverlay(
    private val context: Context,
    private val controller: ActionsController,
    private val scope: CoroutineScope,
    private val accent: StateFlow<Color>,
) {

    private var windows: OverlayWindows? = null
    private var host: OverlayViewHost? = null
    private var job: Job? = null

    /** What is currently in each trigger slot, so an unchanged trigger is moved rather than re-added. */
    private val drawn = HashMap<Int, TriggerSignature>()

    private var statusShown = false

    private val density: Float get() = context.resources.displayMetrics.density

    fun attach(windows: OverlayWindows, host: OverlayViewHost) {
        this.windows = windows
        this.host = host
        job?.cancel()
        job = scope.launch {
            controller.state.collect { state -> reconcile(state) }
        }
    }

    fun detach() {
        job?.cancel()
        job = null
        val manager = windows
        if (manager != null) {
            OverlaySlot.ACTION_TRIGGERS.forEach { manager.hide(it) }
            manager.hide(OverlaySlot.ACTIONS_STATUS)
        }
        drawn.clear()
        statusShown = false
        windows = null
        host = null
    }

    private fun reconcile(state: ActionsUiState) {
        val manager = windows ?: return
        val viewHost = host ?: return
        if (!viewHost.isRunning || !manager.canDraw()) return
        reconcileTriggers(state, manager, viewHost)
        reconcileStatus(state, manager, viewHost)
    }

    private fun reconcileTriggers(
        state: ActionsUiState,
        manager: OverlayWindows,
        viewHost: OverlayViewHost,
    ) {
        // Bound and visible only. A trigger with a null sequence is deliberately not a window: it would
        // swallow a touch and play nothing, which is the one thing a control over a game must never do.
        val visible = state.triggers
            .filter { it.visible && it.sequenceId != null }
            .associateBy { it.slot }

        for (slot in 0 until ActionTrigger.MAX_SLOTS) {
            val overlaySlot = OverlaySlot.actionTrigger(slot) ?: continue
            val trigger = visible[slot]
            if (trigger == null) {
                if (drawn.remove(slot) != null) manager.hide(overlaySlot)
                continue
            }

            val sizePx = sizePx(trigger)
            val frame = manager.frameFor(sizePx, sizePx)
            val placed = frame.clamp(
                xFor(trigger.xFraction, frame),
                yFor(trigger.yFraction, frame),
            )
            val signature = TriggerSignature(
                id = trigger.id,
                sequenceId = trigger.sequenceId,
                label = trigger.label,
                sizeDp = trigger.sizeDp,
                opacityPercent = trigger.opacityPercent,
            )
            val existing = drawn[slot]
            val needsWindow = existing != signature || !manager.isVisible(overlaySlot)
            if (needsWindow) {
                val shown = manager.show(
                    slot = overlaySlot,
                    spec = OverlayWindowSpec(
                        x = placed.x,
                        y = placed.y,
                        touchable = true,
                    ),
                    host = viewHost,
                ) {
                    val tint by accent.collectAsState()
                    val latest by controller.state.collectAsState()
                    val playing = latest.playback.isActive &&
                        latest.playback.sequenceId == trigger.sequenceId
                    ActionsTriggerButton(
                        trigger = trigger,
                        accent = tint,
                        playing = playing,
                        positionProvider = {
                            manager.positionOf(overlaySlot)?.let {
                                androidx.compose.ui.unit.IntOffset(it.x, it.y)
                            } ?: androidx.compose.ui.unit.IntOffset(placed.x, placed.y)
                        },
                        onDragTo = { x, y ->
                            val live = manager.frameFor(sizePx, sizePx)
                            val clamped = live.clamp(x, y)
                            manager.move(overlaySlot, clamped.x, clamped.y)
                        },
                        onDragFinished = { x, y ->
                            val live = manager.frameFor(sizePx, sizePx)
                            val clamped = live.clamp(x, y)
                            manager.move(overlaySlot, clamped.x, clamped.y)
                            if (live.isMeasured) {
                                controller.moveTrigger(
                                    slot = slot,
                                    xFraction = fractionOf(clamped.x, live.minX, live.maxX),
                                    yFraction = fractionOf(clamped.y, live.minY, live.maxY),
                                )
                            }
                        },
                        onTap = { controller.playTrigger(slot) },
                    )
                }
                if (shown) {
                    drawn[slot] = signature
                } else {
                    drawn.remove(slot)
                }
            } else {
                manager.move(overlaySlot, placed.x, placed.y)
            }
        }
    }

    private fun reconcileStatus(
        state: ActionsUiState,
        manager: OverlayWindows,
        viewHost: OverlayViewHost,
    ) {
        val wanted = state.isBusy
        if (!wanted) {
            if (statusShown) {
                manager.hide(OverlaySlot.ACTIONS_STATUS)
                statusShown = false
            }
            return
        }
        if (statusShown && manager.isVisible(OverlaySlot.ACTIONS_STATUS)) return
        val top = (STATUS_TOP_DP * density).roundToInt()
        statusShown = manager.show(
            slot = OverlaySlot.ACTIONS_STATUS,
            spec = OverlayWindowSpec(
                y = top,
                touchable = true,
                centerHorizontal = true,
            ),
            host = viewHost,
        ) {
            val tint by accent.collectAsState()
            val latest by controller.state.collectAsState()
            ActionsStatusChip(
                state = latest,
                accent = tint,
                onPauseRecording = controller::pauseRecording,
                onResumeRecording = controller::resumeRecording,
                onStopRecording = {
                    scope.launch { controller.stopRecording(save = true) }
                },
                onDiscardRecording = controller::discardRecording,
                onPausePlayback = controller::pausePlayback,
                onResumePlayback = controller::resumePlayback,
                onStopPlayback = controller::stopPlayback,
            )
        }
    }

    private fun sizePx(trigger: ActionTrigger): Int =
        (trigger.sizeDp * density).roundToInt().coerceAtLeast(1)

    /**
     * A fraction maps to the usable range, not the raw screen.
     *
     * 0 is the leftmost place the button is fully visible and 1 the rightmost, so a trigger parked at an
     * edge stays at that edge on a device with a different inset instead of half under a cutout.
     */
    private fun xFor(fraction: Float, frame: com.gamecore.core.overlay.OverlayFrame): Int {
        if (!frame.isMeasured) return 0
        val span = (frame.maxX - frame.minX).coerceAtLeast(0)
        return frame.minX + (fraction.coerceIn(0f, 1f) * span).roundToInt()
    }

    private fun yFor(fraction: Float, frame: com.gamecore.core.overlay.OverlayFrame): Int {
        if (!frame.isMeasured) return 0
        val span = (frame.maxY - frame.minY).coerceAtLeast(0)
        return frame.minY + (fraction.coerceIn(0f, 1f) * span).roundToInt()
    }

    private fun fractionOf(value: Int, min: Int, max: Int): Float {
        val span = max - min
        if (span <= 0) return 0f
        return ((value - min).toFloat() / span).coerceIn(0f, 1f)
    }

    /**
     * The fields that change what a trigger *draws*, as opposed to where it sits.
     *
     * Position is excluded on purpose: a drag updates it on every frame and must go through
     * [OverlayWindows.move], which does not restart composition. Including it here would rebuild the
     * window on every pixel of the drag.
     */
    private data class TriggerSignature(
        val id: Long,
        val sequenceId: Long?,
        val label: String,
        val sizeDp: Int,
        val opacityPercent: Int,
    )

    private companion object {
        /** Clear of the status bar on every device this app supports, and out of a thumb's way. */
        const val STATUS_TOP_DP = 64f
    }
}
