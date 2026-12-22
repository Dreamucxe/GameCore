package com.gamecore.core.overlay

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gamecore.core.screenread.CounterKind
import com.gamecore.core.screenread.CounterRect
import com.gamecore.core.screenread.CounterSetup
import com.gamecore.core.screenread.GlyphBank
import com.gamecore.core.screenread.ScreenReadCalibration
import com.gamecore.core.screenread.ScreenReadCalibrationState
import kotlin.math.roundToInt

/**
 * The in-game surface that teaches GameCore where one game draws its FPS and ping.
 *
 * It is a full-screen touchable window over the running game for [com.gamecore.core.overlay.OverlaySlot.TRIGGER_PLACEMENT]'s
 * reason: every touch it swallows is a touch meant for it. The game stays visible through a light scrim so
 * the user can see the counters they are boxing, and the two rectangles are moved and resized directly on
 * top of the pixels they describe.
 *
 * **Why two rectangles and not one strip.** Labels around the digits ("FPS", "PING", "ms") differ between
 * games in wording, order and font. A box around each number removes labels from the problem: whatever is
 * inside a box is a digit of the count the user confirmed. The reader never sees the rest of the screen —
 * the capture crops to the union of these two boxes before a pixel is converted.
 *
 * **Why a keypad and not a text field.** The overlay window is `FLAG_NOT_FOCUSABLE`, like every other
 * overlay GameCore draws: taking focus would steal the keyboard from the game. A numeric pad is also the
 * honest input here — all that is asked for is "what do these two numbers say right now", and four keys
 * cannot type a word that looks like a reading.
 *
 * The calibration pass itself is owned by [com.gamecore.core.system.ScreenCaptureController] and the
 * `mediaProjection` service; this composable only collects the setup, hides while the pass runs, and draws
 * the learned/refused result. It never holds a projection and never sees a frame.
 */
@Composable
fun ScreenReadCalibrationOverlay(
    gameLabel: String,
    displayWidth: Int,
    displayHeight: Int,
    densityDpi: Int,
    initial: ScreenReadCalibration?,
    seedSetup: CounterSetup? = null,
    state: ScreenReadCalibrationState,
    accent: Color,
    onLearn: (CounterSetup) -> Unit,
    onSave: (CounterSetup, GlyphBank) -> Unit,
    onForget: () -> Unit,
    onReset: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val matching = initial?.takeIf { it.matches(displayWidth, displayHeight, densityDpi) }
    val seed = seedSetup ?: matching?.setup
    var fpsRect by remember {
        mutableStateOf(seed?.fpsRect ?: defaultRect(displayWidth, displayHeight, topFraction = 0.10f))
    }
    var pingRect by remember {
        mutableStateOf(seed?.pingRect ?: defaultRect(displayWidth, displayHeight, topFraction = 0.16f))
    }
    var fpsText by remember { mutableStateOf(seed?.fps?.toString().orEmpty()) }
    var pingText by remember { mutableStateOf(seed?.ping?.toString().orEmpty()) }
    var selected by remember { mutableStateOf(CounterKind.FPS) }
    var editing by remember { mutableStateOf(true) }

    LaunchedEffect(state) {
        if (state is ScreenReadCalibrationState.Learned ||
            state is ScreenReadCalibrationState.Refused ||
            state is ScreenReadCalibrationState.Failed
        ) {
            editing = false
        }
    }

    val setup = setupOrNull(fpsRect, pingRect, fpsText, pingText, displayWidth, displayHeight)
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(OverlayPalette.Plate.copy(alpha = SCRIM_ALPHA)),
    ) {
        val scaleX = with(density) { maxWidth.toPx() } / displayWidth.coerceAtLeast(1)
        val scaleY = with(density) { maxHeight.toPx() } / displayHeight.coerceAtLeast(1)

        // The HUD underneath stays visible between the two boxes. The scrim is light for exactly that
        // reason: this is a surface for aiming at something on the screen, not a settings page.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 12.dp)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        text = "On-screen counters",
                        style = TextStyle(
                            color = OverlayPalette.Text,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    BasicText(
                        text = gameLabel.ifBlank { "This game" },
                        style = TextStyle(color = OverlayPalette.Muted, fontSize = 12.sp),
                    )
                }
                PlateButton(label = "Cancel", accent = OverlayPalette.Muted, onClick = onCancel)
            }
            BasicText(
                text = "Drag each box over one number. Use the corner handle to resize it.",
                modifier = Modifier.padding(top = 54.dp),
                style = TextStyle(color = OverlayPalette.Muted, fontSize = 12.sp),
            )
        }

        CounterBox(
            rect = fpsRect,
            label = "FPS",
            accent = accent,
            scaleX = scaleX,
            scaleY = scaleY,
            displayWidth = displayWidth,
            displayHeight = displayHeight,
            enabled = editing,
            onRect = { fpsRect = it },
        )
        CounterBox(
            rect = pingRect,
            label = "PING",
            accent = OverlayPalette.Warning,
            scaleX = scaleX,
            scaleY = scaleY,
            displayWidth = displayWidth,
            displayHeight = displayHeight,
            enabled = editing,
            onRect = { pingRect = it },
        )

        CalibrationPanel(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing),
            state = state,
            editing = editing,
            fpsText = fpsText,
            pingText = pingText,
            selected = selected,
            setup = setup,
            // Any row, not just one for this geometry: Forget deletes every screen's calibration for
            // the game, so a row made before a rotation must still be clearable from here.
            hasExisting = initial != null,
            accent = accent,
            onSelect = { selected = it },
            onDigit = { digit ->
                when (selected) {
                    CounterKind.FPS -> fpsText = append(fpsText, digit, MAX_FPS_DIGITS)
                    CounterKind.PING -> pingText = append(pingText, digit, MAX_PING_DIGITS)
                }
            },
            onBackspace = {
                when (selected) {
                    CounterKind.FPS -> fpsText = fpsText.dropLast(1)
                    CounterKind.PING -> pingText = pingText.dropLast(1)
                }
            },
            onClear = {
                when (selected) {
                    CounterKind.FPS -> fpsText = ""
                    CounterKind.PING -> pingText = ""
                }
            },
            onLearn = { setup?.let(onLearn) },
            onSave = {
                val learned = state as? ScreenReadCalibrationState.Learned
                if (learned != null && setup != null) onSave(setup, learned.result.bank)
            },
            onForget = onForget,
            onRetry = {
                editing = true
                onReset()
            },
            onCancel = onCancel,
        )
    }
}

/**
 * One draggable rectangle. The whole box moves; the small square at its bottom-right resizes.
 *
 * Both gestures clamp to the display, and the minimum side is [MIN_RECT_PX] because a box smaller than a
 * glyph cannot be calibrated and would only waste a two-second pass.
 */
@Composable
private fun CounterBox(
    rect: CounterRect,
    label: String,
    accent: Color,
    scaleX: Float,
    scaleY: Float,
    displayWidth: Int,
    displayHeight: Int,
    enabled: Boolean,
    onRect: (CounterRect) -> Unit,
) {
    val density = LocalDensity.current
    // The gesture detectors are keyed on the geometry, not on `rect`: keying them on the rectangle would
    // restart the detector after the first moved frame and turn one drag into a single pixel step. The
    // current rectangle is read through `rememberUpdatedState` when a gesture starts, and the gesture
    // then works from its own origin plus accumulated pixels.
    val currentRect by rememberUpdatedState(rect)
    val left = (rect.left * scaleX).roundToInt()
    val top = (rect.top * scaleY).roundToInt()
    val width = ((rect.width * scaleX).roundToInt()).coerceAtLeast(1)
    val height = ((rect.height * scaleY).roundToInt()).coerceAtLeast(1)
    val widthDp = with(density) { width.toDp() }
    val heightDp = with(density) { height.toDp() }
    Box(
        modifier = Modifier
            .offset { IntOffset(left, top) }
            .size(widthDp, heightDp)
            .background(Color.Black.copy(alpha = 0.16f))
            .border(2.dp, accent, RoundedCornerShape(4.dp))
            .then(
                if (enabled) {
                    Modifier.pointerInput(scaleX, scaleY, displayWidth, displayHeight) {
                        // One detector for both gestures: a drag that starts on the bottom-right handle
                        // resizes, anything else moves. Two nested detectors would race for the same
                        // pointer, and a handle-sized target inside the box is easy to hit deliberately.
                        val handlePx = HANDLE_DP.dp.toPx()
                        var origin = currentRect
                        var resizing = false
                        var totalX = 0f
                        var totalY = 0f
                        detectDragGestures(
                            onDragStart = { start ->
                                origin = currentRect
                                resizing = start.x >= origin.width * scaleX - handlePx &&
                                    start.y >= origin.height * scaleY - handlePx
                                totalX = 0f
                                totalY = 0f
                            },
                            onDrag = { change, drag ->
                                change.consume()
                                totalX += drag.x
                                totalY += drag.y
                                val dx = (totalX / scaleX).roundToInt()
                                val dy = (totalY / scaleY).roundToInt()
                                if (resizing) {
                                    val right = (origin.right + dx)
                                        .coerceIn(origin.left + MIN_RECT_PX - 1, displayWidth - 1)
                                    val bottom = (origin.bottom + dy)
                                        .coerceIn(origin.top + MIN_RECT_PX - 1, displayHeight - 1)
                                    onRect(origin.copy(right = right, bottom = bottom))
                                } else {
                                    val maxLeft = (displayWidth - 1 - origin.width).coerceAtLeast(0)
                                    val maxTop = (displayHeight - 1 - origin.height).coerceAtLeast(0)
                                    val newLeft = (origin.left + dx).coerceIn(0, maxLeft)
                                    val newTop = (origin.top + dy).coerceIn(0, maxTop)
                                    onRect(
                                        origin.copy(
                                            left = newLeft,
                                            top = newTop,
                                            right = newLeft + origin.width - 1,
                                            bottom = newTop + origin.height - 1,
                                        ),
                                    )
                                }
                            },
                        )
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        BasicText(
            text = label,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp),
            style = TextStyle(color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold),
        )
        if (enabled) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(HANDLE_DP.dp)
                    .background(accent.copy(alpha = 0.45f)),
            )
        }
    }
}

/** The bottom plate: the two confirmed values, the numeric pad, and the action for the current state. */
@Composable
private fun CalibrationPanel(
    modifier: Modifier,
    state: ScreenReadCalibrationState,
    editing: Boolean,
    fpsText: String,
    pingText: String,
    selected: CounterKind,
    setup: CounterSetup?,
    hasExisting: Boolean,
    accent: Color,
    onSelect: (CounterKind) -> Unit,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onLearn: () -> Unit,
    onSave: () -> Unit,
    onForget: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(OverlayPalette.PanelPlate.copy(alpha = 0.96f))
            .border(1.dp, OverlayPalette.Divider, RoundedCornerShape(18.dp))
            .padding(14.dp),
    ) {
        when {
            state is ScreenReadCalibrationState.Learned -> LearnedResult(
                state = state,
                accent = accent,
                onSave = onSave,
                onRetry = onRetry,
                onCancel = onCancel,
            )
            state is ScreenReadCalibrationState.Refused -> RefusedResult(
                state = state,
                onRetry = onRetry,
                onCancel = onCancel,
            )
            state is ScreenReadCalibrationState.Failed -> FailedResult(
                state = state,
                onRetry = onRetry,
                onCancel = onCancel,
            )
            state is ScreenReadCalibrationState.Collecting -> CollectingResult(state)
            editing -> EditingControls(
                fpsText = fpsText,
                pingText = pingText,
                selected = selected,
                setup = setup,
                hasExisting = hasExisting,
                accent = accent,
                onSelect = onSelect,
                onDigit = onDigit,
                onBackspace = onBackspace,
                onClear = onClear,
                onLearn = onLearn,
                onForget = onForget,
            )
            else -> {
                BasicText(
                    text = "Learning has not started.",
                    style = TextStyle(color = OverlayPalette.Muted, fontSize = 12.sp),
                )
                Spacer(Modifier.height(8.dp))
                PlateButton(
                    label = "Back to the boxes",
                    accent = accent,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onRetry,
                )
            }
        }
    }
}

/**
 * The editable half of the plate: the two confirmed values, the keypad and the action.
 *
 * Side by side in landscape and stacked in portrait. The landscape split is not cosmetic: a game fills
 * the height, and a stacked plate tall enough for a keypad would sit over the two numbers it is asking
 * the user to box.
 */
@Composable
private fun EditingControls(
    fpsText: String,
    pingText: String,
    selected: CounterKind,
    setup: CounterSetup?,
    hasExisting: Boolean,
    accent: Color,
    onSelect: (CounterKind) -> Unit,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onLearn: () -> Unit,
    onForget: () -> Unit,
) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val fields: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ValueField(
                modifier = Modifier.weight(1f),
                label = "FPS",
                value = fpsText,
                selected = selected == CounterKind.FPS,
                accent = accent,
                onClick = { onSelect(CounterKind.FPS) },
            )
            ValueField(
                modifier = Modifier.weight(1f),
                label = "Ping",
                value = pingText,
                selected = selected == CounterKind.PING,
                accent = OverlayPalette.Warning,
                onClick = { onSelect(CounterKind.PING) },
            )
        }
    }
    val actions: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            BasicText(
                text = when {
                    setup == null && fpsText.isNotEmpty() && pingText.isNotEmpty() ->
                        "Enter both values and keep each box at least ${MIN_RECT_PX}px on a side."
                    setup == null -> "Enter the numbers the game is showing right now."
                    else -> "The count of digits is learned too, so type the value exactly as drawn."
                },
                style = TextStyle(color = OverlayPalette.Muted, fontSize = 11.sp),
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlateButton(
                    label = "Learn these counters",
                    accent = accent,
                    enabled = setup != null,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onLearn,
                )
                if (hasExisting) {
                    PlateButton(
                        label = "Forget this game's counters",
                        accent = OverlayPalette.Danger,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onForget,
                    )
                }
            }
        }
    }
    if (landscape) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                fields()
                Spacer(Modifier.height(8.dp))
                Keypad(onDigit = onDigit, onBackspace = onBackspace, onClear = onClear)
            }
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                actions()
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth()) {
            fields()
            Spacer(Modifier.height(8.dp))
            Keypad(onDigit = onDigit, onBackspace = onBackspace, onClear = onClear)
            Spacer(Modifier.height(10.dp))
            actions()
        }
    }
}

@Composable
private fun LearnedResult(
    state: ScreenReadCalibrationState.Learned,
    accent: Color,
    onSave: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    BasicText(
        text = "Counters learned",
        style = TextStyle(
            color = OverlayPalette.Good,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        ),
    )
    BasicText(
        text = "${state.framesSeen} frames captured, ${state.result.framesUsed} clean enough to learn from. " +
            "Nothing is saved until you tap Save.",
        modifier = Modifier.padding(top = 4.dp),
        style = TextStyle(color = OverlayPalette.Muted, fontSize = 12.sp),
    )
    Spacer(Modifier.height(10.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PlateButton(
            label = "Try again",
            accent = OverlayPalette.Muted,
            modifier = Modifier.weight(1f),
            onClick = onRetry,
        )
        PlateButton(
            label = "Save and start reading",
            accent = accent,
            modifier = Modifier.weight(2f),
            onClick = onSave,
        )
    }
    Spacer(Modifier.height(6.dp))
    PlateButton(
        label = "Cancel",
        accent = OverlayPalette.Muted,
        modifier = Modifier.fillMaxWidth(),
        onClick = onCancel,
    )
}

@Composable
private fun RefusedResult(
    state: ScreenReadCalibrationState.Refused,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    BasicText(
        text = "Could not learn these counters",
        style = TextStyle(
            color = OverlayPalette.Warning,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        ),
    )
    BasicText(
        text = when (state.result.reason) {
            com.gamecore.core.screenread.RefusalReason.NOT_ENOUGH_FRAMES ->
                "Only ${state.result.framesUsed} of ${state.framesSeen} frames had the exact digit count " +
                    "you confirmed. Box each number more tightly, or type the value exactly as drawn."
            com.gamecore.core.screenread.RefusalReason.SELF_CHECK_FAILED ->
                "The learned shapes could not reproduce the values you confirmed on held-back frames. " +
                    "Box each number more tightly and try again."
        },
        modifier = Modifier.padding(top = 4.dp),
        style = TextStyle(color = OverlayPalette.Muted, fontSize = 12.sp),
    )
    BasicText(
        text = "Nothing was saved. A wrong number is worse than none, so GameCore refuses rather than guesses.",
        modifier = Modifier.padding(top = 4.dp),
        style = TextStyle(color = OverlayPalette.Muted, fontSize = 11.sp),
    )
    Spacer(Modifier.height(10.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PlateButton(
            label = "Cancel",
            accent = OverlayPalette.Muted,
            modifier = Modifier.weight(1f),
            onClick = onCancel,
        )
        PlateButton(
            label = "Adjust and try again",
            accent = OverlayPalette.Warning,
            modifier = Modifier.weight(2f),
            onClick = onRetry,
        )
    }
}

@Composable
private fun FailedResult(
    state: ScreenReadCalibrationState.Failed,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    BasicText(
        text = "Calibration could not run",
        style = TextStyle(
            color = OverlayPalette.Danger,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        ),
    )
    BasicText(
        text = state.reason,
        modifier = Modifier.padding(top = 4.dp),
        style = TextStyle(color = OverlayPalette.Muted, fontSize = 12.sp),
    )
    Spacer(Modifier.height(10.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PlateButton(
            label = "Cancel",
            accent = OverlayPalette.Muted,
            modifier = Modifier.weight(1f),
            onClick = onCancel,
        )
        PlateButton(
            label = "Try again",
            accent = OverlayPalette.Warning,
            modifier = Modifier.weight(2f),
            onClick = onRetry,
        )
    }
}

@Composable
private fun CollectingResult(state: ScreenReadCalibrationState.Collecting) {
    BasicText(
        text = "Capturing the counters…",
        style = TextStyle(
            color = OverlayPalette.Text,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        ),
    )
    BasicText(
        text = "${state.collected} of ${state.needed} frames. Keep the game showing its counters.",
        modifier = Modifier.padding(top = 4.dp),
        style = TextStyle(color = OverlayPalette.Muted, fontSize = 12.sp),
    )
}

@Composable
private fun ValueField(
    modifier: Modifier,
    label: String,
    value: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.18f) else OverlayPalette.Plate)
            .border(
                1.dp,
                if (selected) accent else OverlayPalette.Divider,
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = OverlayPalette.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold),
        )
        BasicText(
            text = value.ifEmpty { "—" },
            style = TextStyle(
                color = if (value.isEmpty()) OverlayPalette.Absent else OverlayPalette.Text,
                fontSize = 22.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

@Composable
private fun Keypad(
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
) {
    // Two rows of six rather than the usual three-by-four. A game is usually landscape, where the
    // shell's height is ~400 dp and a four-row pad plus the buttons would cover the counters the user is
    // aiming at; six across still gives each key a finger's width in portrait.
    val rows = listOf(
        listOf("1", "2", "3", "4", "5", "6"),
        listOf("7", "8", "9", "0", "C", "⌫"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.forEach { key ->
                    KeyButton(
                        key = key,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            when (key) {
                                "C" -> onClear()
                                "⌫" -> onBackspace()
                                else -> key.firstOrNull()?.let(onDigit)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.KeyButton(key: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(OverlayPalette.Plate)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = key,
            style = TextStyle(
                color = OverlayPalette.Text,
                fontSize = 18.sp,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

@Composable
private fun PlateButton(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (enabled) accent.copy(alpha = 0.18f) else OverlayPalette.Plate)
            .border(
                1.dp,
                if (enabled) accent else OverlayPalette.Divider,
                RoundedCornerShape(12.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = if (enabled) accent else OverlayPalette.Absent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

/** A default box for a screen with no calibration yet: two small targets high on the right. */
private fun defaultRect(displayWidth: Int, displayHeight: Int, topFraction: Float): CounterRect {
    val left = (displayWidth * 0.66f).roundToInt().coerceIn(0, displayWidth - 1)
    val top = (displayHeight * topFraction).roundToInt().coerceIn(0, displayHeight - 1)
    val right = (left + (displayWidth * 0.12f).roundToInt()).coerceAtMost(displayWidth - 1)
    val bottom = (top + (displayHeight * 0.055f).roundToInt()).coerceAtMost(displayHeight - 1)
    return CounterRect(
        left = left,
        top = top,
        right = right.coerceAtLeast(left + MIN_RECT_PX - 1).coerceAtMost(displayWidth - 1),
        bottom = bottom.coerceAtLeast(top + MIN_RECT_PX - 1).coerceAtMost(displayHeight - 1),
    )
}

/** Both values typed, positive, and both boxes at least [MIN_RECT_PX] on a side and inside the frame. */
private fun setupOrNull(
    fpsRect: CounterRect,
    pingRect: CounterRect,
    fpsText: String,
    pingText: String,
    displayWidth: Int,
    displayHeight: Int,
): CounterSetup? {
    val fps = fpsText.toIntOrNull()?.takeIf { it in 1..9999 } ?: return null
    val ping = pingText.toIntOrNull()?.takeIf { it in 1..9999 } ?: return null
    val rectsValid = listOf(fpsRect, pingRect).all { rect ->
        rect.width >= MIN_RECT_PX && rect.height >= MIN_RECT_PX &&
            rect.right < displayWidth && rect.bottom < displayHeight
    }
    if (!rectsValid) return null
    return CounterSetup(fps = fps, ping = ping, fpsRect = fpsRect, pingRect = pingRect)
}

private fun append(current: String, digit: Char, maxDigits: Int): String =
    if (current.length >= maxDigits) current else current + digit

private const val MIN_RECT_PX = 8
private const val HANDLE_DP = 28
private const val MAX_FPS_DIGITS = 3
private const val MAX_PING_DIGITS = 4

/** Light enough to aim through: the game's own counters have to remain the brightest thing on screen. */
private const val SCRIM_ALPHA = 0.30f
