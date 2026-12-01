package com.gamecore.actions.overlay

import android.view.MotionEvent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CircleShape
import com.gamecore.actions.model.ActionTrigger
import com.gamecore.core.overlay.DragGesture
import com.gamecore.core.overlay.OverlayPalette

/**
 * One floating Actions trigger.
 *
 * The same three-behaviour shape as the floating game button, for the same reasons:
 *
 *  - **Drag** through [DragGesture] and raw screen coordinates, because a window that follows the
 *    finger cannot use `detectDragGestures` deltas (see that class).
 *  - **Tap** plays the bound sequence. The tap is decided on the lift and only when total travel is
 *    inside the platform's touch slop, so a drag never fires a sequence halfway across the screen.
 *  - **Long-press** is not bound to an action here. A long press that started playback or opened a
 *    screen would compete with the drag, and the thing a held trigger most naturally does in a game is
 *    nothing at all. The editor is reached from the floating button's Actions entry.
 *
 * The button is drawn from [ActionTrigger] alone — slot number, label, size, opacity — so the overlay
 * manager can compare two triggers as data and redraw only when one actually changed.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ActionsTriggerButton(
    trigger: ActionTrigger,
    accent: Color,
    /** True while this trigger's sequence is the one being injected, so the ring shows it. */
    playing: Boolean,
    /** Reads the window's live position, so a drag starts where the button actually is. */
    positionProvider: () -> IntOffset,
    onDragTo: (x: Int, y: Int) -> Unit,
    onDragFinished: (x: Int, y: Int) -> Unit,
    onTap: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val slopPx = LocalViewConfiguration.current.touchSlop
    var gesture by remember { mutableStateOf(DragGesture.IDLE) }
    var pressed by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = when {
            gesture.isDrag(slopPx) -> 1.12f
            pressed -> 0.90f
            playing -> 1.06f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "actionsTriggerScale",
    )

    val size = trigger.sizeDp.dp
    val alpha = (trigger.opacityPercent / 100f).coerceIn(0.2f, 1f)
    val label = trigger.label.ifBlank { "T${trigger.slot + 1}" }
    val description = buildString {
        append("Actions trigger ").append(trigger.slot + 1)
        if (trigger.label.isNotBlank()) append(": ").append(trigger.label)
        append(". Double tap to play. Drag to move.")
    }

    Box(
        modifier = Modifier
            .size(size)
            .alpha(alpha)
            .scale(scale)
            .pointerInteropFilter { event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        val at = positionProvider()
                        gesture = DragGesture.IDLE.began(event.rawX, event.rawY, at.x, at.y)
                        pressed = true
                        true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val moved = gesture.movedTo(event.rawX, event.rawY)
                        gesture = moved
                        if (moved.isDrag(slopPx)) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDragTo(moved.targetX, moved.targetY)
                        }
                        true
                    }

                    MotionEvent.ACTION_UP -> {
                        pressed = false
                        val ended = gesture.movedTo(event.rawX, event.rawY)
                        gesture = ended.ended()
                        if (ended.isTap(slopPx)) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onTap()
                        } else {
                            onDragFinished(ended.targetX, ended.targetY)
                        }
                        true
                    }

                    MotionEvent.ACTION_CANCEL -> {
                        pressed = false
                        val ended = gesture.ended()
                        gesture = ended
                        // A cancel is the system taking the gesture away mid-drag. Commit where the
                        // window actually is rather than letting it jump back on the next restart.
                        if (ended.isDrag(slopPx)) onDragFinished(ended.targetX, ended.targetY)
                        true
                    }

                    else -> false
                }
            }
            .semantics {
                contentDescription = description
                role = Role.Button
                onClick(label = "Play") {
                    onTap()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(OverlayPalette.Plate, CircleShape)
                .border(
                    width = if (playing) 2.dp else 1.dp,
                    color = if (playing) accent else OverlayPalette.Divider,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = compactLabel(label),
                color = if (playing) accent else OverlayPalette.Text,
                fontSize = labelFontSize(trigger.sizeDp),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Two characters at most, because a trigger is a thumb-sized circle.
 *
 * A custom label is kept in full for the content description and the editor, where there is room to
 * read it; the button shows an abbreviation rather than shrinking the text until it is unreadable.
 */
private fun compactLabel(label: String): String {
    val trimmed = label.trim()
    if (trimmed.isEmpty()) return "?"
    val words = trimmed.split(' ', '\n', '-', '_').filter { it.isNotEmpty() }
    return if (words.size >= 2) {
        (words[0].take(1) + words[1].take(1)).uppercase()
    } else {
        trimmed.take(2).uppercase()
    }
}

/** Text shrinks with the button, but not below a legible size. */
private fun labelFontSize(sizeDp: Int) = when {
    sizeDp <= 36 -> 9.sp
    sizeDp <= 48 -> 11.sp
    sizeDp <= 64 -> 13.sp
    else -> 15.sp
}
