package com.gamecore.ui.threedstats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.sp
import com.gamecore.core.common.Formatters
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * The refresh-rate module: a slanted glass panel with a red grid and a sine wave whose frequency is
 * proportional to the actual rate.
 *
 * The wave is normalised against 60 Hz so a 60 Hz panel shows one cycle, 90 shows one and a half,
 * 120 shows two and 144 shows two and a half — visibly different, and scaled to whatever the device
 * reports rather than to a list of known panels. The rate itself glides through an animated value
 * supplied by the screen, so a mode switch bends the wave instead of snapping it.
 */
@Composable
fun RefreshModule(
    ui: RefreshStats,
    animatedHz: Float?,
    phase: Float,
    pulse: Float,
    reduced: Boolean,
    modifier: Modifier = Modifier,
) {
    val painter = remember { ThreeDTextPainter() }
    ThreeDModule(
        description = refreshDescription(ui),
        reduced = reduced,
        modifier = modifier,
    ) { rect ->
        drawRefreshModule(rect, ui, animatedHz, phase, pulse, painter, reduced)
    }
}

private fun DrawScope.drawRefreshModule(
    rect: Rect,
    ui: RefreshStats,
    animatedHz: Float?,
    phase: Float,
    pulse: Float,
    painter: ThreeDTextPainter,
    reduced: Boolean,
) {
    val pad = rect.width * 0.045f
    val titleHeight = rect.height * 0.20f
    val title = Rect(rect.left, rect.top, rect.right, rect.top + titleHeight)
    drawTitlePlate(title, reduced)

    drawEmbossedText(
        painter = painter,
        text = "REFRESH",
        x = title.left + pad,
        y = title.center.y + title.height * 0.07f,
        textSizePx = (title.height * 0.19f).coerceIn(5.sp.toPx(), 9.sp.toPx()),
        color = ThreeDStatsConfig.textLabel,
        maxWidthPx = title.width * 0.48f,
    )
    drawEmbossedText(
        painter = painter,
        text = ui.modeLabel,
        x = title.right - pad,
        y = title.center.y + title.height * 0.07f,
        textSizePx = (title.height * 0.14f).coerceIn(4.sp.toPx(), 7.sp.toPx()),
        color = if (ui.currentHz != null) ThreeDStatsConfig.neonBright else ThreeDStatsConfig.textLabel,
        align = android.graphics.Paint.Align.RIGHT,
        maxWidthPx = title.width * 0.52f,
        monospace = false,
    )

    val screenArea = Rect(
        rect.left + pad * 0.5f,
        title.bottom + rect.height * 0.035f,
        rect.right - pad * 0.5f,
        rect.bottom - rect.height * 0.02f,
    )
    if (screenArea.height <= 0f) return

    val slant = screenArea.width * 0.045f
    val screenPath = Path().apply {
        moveTo(screenArea.left + slant, screenArea.top)
        lineTo(screenArea.right, screenArea.top)
        lineTo(screenArea.right - slant, screenArea.bottom)
        lineTo(screenArea.left, screenArea.bottom)
        close()
    }

    drawPath(screenPath, ThreeDStatsConfig.metalDeep)
    drawPath(
        path = screenPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF0B0B0E),
                Color(0xFF07070A),
                Color(0xFF040405),
            ),
            startY = screenArea.top,
            endY = screenArea.bottom,
        ),
    )

    clipPath(screenPath) {
        // Faint red grid. One cell is a fixed fraction of the panel, so the grid reads as a screen
        // behind the wave rather than as a chart with an axis.
        val cell = (screenArea.width / 7f).coerceAtLeast(1f)
        var x = screenArea.left
        while (x <= screenArea.right) {
            drawLine(
                color = ThreeDStatsConfig.neon.copy(alpha = 0.10f),
                start = Offset(x, screenArea.top),
                end = Offset(x - slant, screenArea.bottom),
                strokeWidth = 1f,
            )
            x += cell
        }
        var y = screenArea.top + cell * 0.4f
        while (y <= screenArea.bottom) {
            drawLine(
                color = ThreeDStatsConfig.neon.copy(alpha = 0.08f),
                start = Offset(screenArea.left, y),
                end = Offset(screenArea.right, y),
                strokeWidth = 1f,
            )
            y += cell * 0.4f
        }

        val valueText = animatedHz?.let { Formatters.hertz(it) } ?: "—"
        val valueSize = (screenArea.width * 0.22f)
            .coerceIn(9.sp.toPx(), 28.sp.toPx())
        drawEmbossedTextCentered(
            painter = painter,
            text = valueText,
            centerX = screenArea.center.x,
            centerY = screenArea.top + screenArea.height * 0.30f,
            textSizePx = valueSize,
            color = if (ui.currentHz != null) ThreeDStatsConfig.neonBright else ThreeDStatsConfig.textLabel,
            maxWidthPx = screenArea.width * 0.82f,
            glowColor = if (ui.currentHz != null) ThreeDStatsConfig.neon else null,
        )
        drawEmbossedTextCentered(
            painter = painter,
            text = "Refresh Rate",
            centerX = screenArea.center.x,
            centerY = screenArea.top + screenArea.height * 0.46f,
            textSizePx = (screenArea.width * 0.075f).coerceIn(4.5.sp.toPx(), 9.sp.toPx()),
            color = ThreeDStatsConfig.textLabel,
            maxWidthPx = screenArea.width * 0.72f,
            monospace = false,
        )

        // The wave. Lower half of the screen, amplitude fixed as a fraction of the panel so a tall
        // module does not produce a wave that leaves its own display.
        val waveCy = screenArea.top + screenArea.height * 0.74f
        val amplitude = screenArea.height * 0.085f
        val wavePath = Path()
        val samples = 96
        for (index in 0..samples) {
            val t = index / samples.toFloat()
            val x = screenArea.left + screenArea.width * t
            val cycles = ((animatedHz ?: 60f) / 60f).coerceIn(0.6f, 3.4f)
            val angle = t * cycles * PI.toFloat() * 2f - phase * PI.toFloat() * 2f
            val y = waveCy + sin(angle) * amplitude
            if (index == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
        }
        if (ui.currentHz != null) {
            neonStroke(
                path = wavePath,
                colour = ThreeDStatsConfig.neonBright,
                width = (screenArea.height * 0.010f).coerceAtLeast(1.2f),
                reduced = reduced,
            )
            // A dimmer echo above the main wave, at half the amplitude.
            val echo = Path()
            for (index in 0..samples) {
                val t = index / samples.toFloat()
                val x = screenArea.left + screenArea.width * t
                val cycles = ((animatedHz ?: 60f) / 60f).coerceIn(0.6f, 3.4f)
                val angle = t * cycles * PI.toFloat() * 2f - phase * PI.toFloat() * 2f
                val y = waveCy + sin(angle + PI.toFloat() * 0.5f) * amplitude * 0.5f
                if (index == 0) echo.moveTo(x, y) else echo.lineTo(x, y)
            }
            drawPath(echo, ThreeDStatsConfig.neon.copy(alpha = 0.28f), style = Stroke(1f))
        } else {
            drawLine(
                color = ThreeDStatsConfig.textLabel.copy(alpha = 0.35f),
                start = Offset(screenArea.left, waveCy),
                end = Offset(screenArea.right, waveCy),
                strokeWidth = 1f,
            )
        }
    }

    drawPath(
        path = screenPath,
        color = ThreeDStatsConfig.metalHighlight.copy(alpha = 0.55f),
        style = Stroke(1f),
    )
    // Top-left screen bezel light, following the same global light as every other module.
    drawLine(
        color = ThreeDStatsConfig.neonBright.copy(alpha = 0.45f),
        start = Offset(screenArea.left + slant, screenArea.top + 1f),
        end = Offset(screenArea.right, screenArea.top + 1f),
        strokeWidth = 1f,
    )
    if (!reduced && ui.currentHz != null) {
        drawLine(
            color = ThreeDStatsConfig.neon.copy(alpha = 0.06f + pulse * 0.06f),
            start = Offset(screenArea.left + slant, screenArea.top + 1f),
            end = Offset(screenArea.right, screenArea.top + 1f),
            strokeWidth = 4f,
        )
    }

    val peak = ui.peakHz
    if (peak != null && peak > 0f) {
        drawEmbossedTextCentered(
            painter = painter,
            text = "Peak ${Formatters.hertz(peak)}",
            centerX = rect.center.x,
            centerY = rect.bottom - rect.height * 0.012f,
            textSizePx = (rect.width * 0.05f).coerceIn(4.sp.toPx(), 8.sp.toPx()),
            color = ThreeDStatsConfig.textLabel.copy(alpha = 0.8f),
            maxWidthPx = rect.width * 0.8f,
            monospace = false,
        )
    }

    val sideWidth = (rect.width * 0.012f).coerceAtLeast(2f)
    val sideHeight = screenArea.height * 0.8f
    val sideTop = screenArea.center.y - sideHeight / 2f
    drawLedStrip(
        rect = Rect(rect.left + 1f, sideTop, rect.left + 1f + sideWidth, sideTop + sideHeight),
        fraction = animatedHz?.div(144f)?.coerceIn(0f, 1f),
        pulse = pulse,
        segments = 8,
    )
    drawPinStrip(
        rect = Rect(screenArea.left, screenArea.bottom - 3f, screenArea.right, screenArea.bottom),
        fraction = ui.currentHz?.div(144f)?.coerceIn(0f, 1f),
        pulse = pulse,
    )
}

private fun refreshDescription(ui: RefreshStats): String = buildString {
    append("Refresh rate. ")
    if (ui.currentHz != null) {
        append(ui.rateLabel)
        append(", ")
        append(ui.modeLabel)
        ui.peakHz?.let { append(", peak ${Formatters.hertz(it)}") }
        append(".")
    } else {
        append("not available.")
    }
}
