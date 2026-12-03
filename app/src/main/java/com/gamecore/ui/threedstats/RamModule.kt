package com.gamecore.ui.threedstats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.sp
import com.gamecore.core.common.Formatters
import kotlin.math.min

/**
 * The RAM module: one raised memory bank per gigabyte, capped at twelve, filled from the bottom.
 *
 * The bar count is derived from the device's own total, so a 3 GB phone draws three banks and a
 * 16 GB phone draws twelve with the last one partial. Nothing here is fixed to a reference phone.
 */
@Composable
fun RamModule(
    ui: RamStats,
    animatedFraction: Float,
    pulse: Float,
    reduced: Boolean,
    modifier: Modifier = Modifier,
) {
    val painter = remember { ThreeDTextPainter() }
    ThreeDModule(
        description = "RAM. ${Formatters.percent(ui.usedFraction)} used, ${ui.pairLabel}.",
        reduced = reduced,
        modifier = modifier,
    ) { rect ->
        drawRamModule(rect, ui, animatedFraction, pulse, painter, reduced)
    }
}

private fun DrawScope.drawRamModule(
    rect: Rect,
    ui: RamStats,
    animatedFraction: Float,
    pulse: Float,
    painter: ThreeDTextPainter,
    reduced: Boolean,
) {
    val pad = rect.width * 0.05f
    val titleHeight = rect.height * 0.25f
    val title = Rect(rect.left, rect.top, rect.right, rect.top + titleHeight)
    drawTitlePlate(title, reduced)

    val percentText = if (ui.isAvailable) {
        Formatters.percent(animatedFraction.coerceIn(0f, 1f))
    } else {
        "—"
    }
    drawEmbossedText(
        painter = painter,
        text = percentText,
        x = title.left + pad,
        y = title.center.y - title.height * 0.01f,
        textSizePx = (title.height * 0.48f).coerceIn(9.sp.toPx(), 30.sp.toPx()),
        color = if (ui.isAvailable) ThreeDStatsConfig.neonBright else ThreeDStatsConfig.textLabel,
        maxWidthPx = title.width * 0.5f,
        glowColor = if (ui.isAvailable) ThreeDStatsConfig.neon else null,
    )
    drawEmbossedText(
        painter = painter,
        text = "RAM",
        x = title.left + pad,
        y = title.bottom - title.height * 0.14f,
        textSizePx = (title.height * 0.15f).coerceIn(6.sp.toPx(), 10.sp.toPx()),
        color = ThreeDStatsConfig.textLabel,
        maxWidthPx = title.width * 0.5f,
        monospace = false,
    )
    drawEmbossedText(
        painter = painter,
        text = ui.pairLabel,
        x = title.right - pad,
        y = title.center.y + title.height * 0.12f,
        textSizePx = (title.height * 0.16f).coerceIn(5.sp.toPx(), 10.sp.toPx()),
        color = ThreeDStatsConfig.textPrimary,
        align = android.graphics.Paint.Align.RIGHT,
        maxWidthPx = title.width * 0.44f,
    )

    val barsTop = title.bottom + rect.height * 0.035f
    val labelHeight = rect.height * 0.11f
    val barsBottom = rect.bottom - labelHeight
    val barsArea = Rect(rect.left, barsTop, rect.right, barsBottom)

    if (!ui.isAvailable || ui.barCount <= 0) {
        drawEmbossedTextCentered(
            painter = painter,
            text = "Memory counters could not be read",
            centerX = barsArea.center.x,
            centerY = barsArea.center.y,
            textSizePx = (barsArea.height * 0.09f).coerceIn(6.sp.toPx(), 11.sp.toPx()),
            color = ThreeDStatsConfig.textLabel,
            maxWidthPx = barsArea.width * 0.8f,
            monospace = false,
        )
        return
    }

    val gap = barsArea.width * 0.025f
    val barWidth = (barsArea.width - gap * (ui.barCount - 1)) / ui.barCount
    val barHeight = barsArea.height * 0.86f
    val barTop = barsArea.center.y - barHeight / 2f
    val barBottom = barTop + barHeight

    for (index in 0 until ui.barCount) {
        val left = barsArea.left + index * (barWidth + gap)
        val bar = Rect(left, barTop, left + barWidth, barBottom)
        drawMemoryBar(
            rect = bar,
            fill = ui.fillFor(index),
            painter = painter,
            reduced = reduced,
            pulse = pulse,
            index = index,
        )
    }

    drawEmbossedTextCentered(
        painter = painter,
        text = ui.pairLabel,
        centerX = rect.center.x,
        centerY = rect.bottom - labelHeight * 0.45f,
        textSizePx = (labelHeight * 0.55f).coerceIn(6.sp.toPx(), 12.sp.toPx()),
        color = ThreeDStatsConfig.textPrimary,
        maxWidthPx = rect.width * 0.7f,
    )

    // Side pin strips, lit proportionally to the same usage figure as the bars.
    val sideHeight = barsArea.height * 0.9f
    val sideTop = barsArea.center.y - sideHeight / 2f
    val sideWidth = (rect.width * 0.012f).coerceAtLeast(2f)
    drawSidePins(
        rect = Rect(rect.left + 1f, sideTop, rect.left + 1f + sideWidth, sideTop + sideHeight),
        fraction = ui.usedFraction,
        pulse = pulse,
    )
    drawSidePins(
        rect = Rect(rect.right - 1f - sideWidth, sideTop, rect.right - 1f, sideTop + sideHeight),
        fraction = ui.usedFraction,
        pulse = pulse,
    )
}

private fun DrawScope.drawMemoryBar(
    rect: Rect,
    fill: Float,
    painter: ThreeDTextPainter,
    reduced: Boolean,
    pulse: Float,
    index: Int,
) {
    val cut = min(rect.width, rect.height) * 0.12f
    val path = chamferedPath(rect, cut)
    drawPath(path, ThreeDStatsConfig.metalDeep)
    drawPath(path, ThreeDStatsConfig.metalHighlight.copy(alpha = 0.45f), style = Stroke(1f))
    drawPath(
        path = chamferedPath(
            Rect(rect.left + 1.5f, rect.top + 1.5f, rect.right - 1.5f, rect.bottom - 1.5f),
            cut * 0.75f,
        ),
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF232329), Color(0xFF0C0C0E)),
            startY = rect.top,
            endY = rect.bottom,
        ),
    )

    val f = fill.coerceIn(0f, 1f)
    if (f > 0f) {
        val fillTop = rect.bottom - rect.height * f
        val fillRect = Rect(rect.left + 2f, fillTop, rect.right - 2f, rect.bottom - 2f)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    ThreeDStatsConfig.neonBright.copy(alpha = 0.95f),
                    ThreeDStatsConfig.neon,
                    ThreeDStatsConfig.neonDeep,
                ),
                startY = fillRect.top,
                endY = fillRect.bottom,
            ),
            topLeft = fillRect.topLeft,
            size = fillRect.size,
        )
        // A glossy vertical highlight, and a bright surface line at the liquid's top.
        drawLine(
            color = Color.White.copy(alpha = 0.30f),
            start = Offset(fillRect.left + fillRect.width * 0.22f, fillRect.top + 2f),
            end = Offset(fillRect.left + fillRect.width * 0.22f, fillRect.bottom - 2f),
            strokeWidth = (fillRect.width * 0.08f).coerceAtLeast(1f),
        )
        drawLine(
            color = ThreeDStatsConfig.neonBright.copy(alpha = 0.9f),
            start = Offset(fillRect.left, fillRect.top),
            end = Offset(fillRect.right, fillRect.top),
            strokeWidth = 1.4f,
        )
        if (!reduced) {
            drawLine(
                color = ThreeDStatsConfig.neon.copy(alpha = 0.08f + pulse * 0.08f),
                start = Offset(fillRect.left, fillRect.top),
                end = Offset(fillRect.right, fillRect.top),
                strokeWidth = 4f,
            )
        }
    }

    // The bar's own connector pins: two at the bottom, like a DIMM's edge contacts.
    val pinWidth = rect.width * 0.12f
    val pinHeight = rect.height * 0.018f
    for (pin in 0..1) {
        drawRect(
            color = if (f > 0.05f) {
                ThreeDStatsConfig.neonBright.copy(alpha = 0.55f)
            } else {
                ThreeDStatsConfig.metalHighlight.copy(alpha = 0.35f)
            },
            topLeft = Offset(
                rect.left + rect.width * (0.18f + pin * 0.48f),
                rect.bottom - pinHeight * 2.2f,
            ),
            size = Size(pinWidth, pinHeight),
        )
    }

    // The index is not printed; it is in the semantics of the module as a whole. Keeping the bars
    // unlabelled is what makes the stack read as one instrument rather than twelve tiny cards.
}

private fun DrawScope.drawSidePins(rect: Rect, fraction: Float, pulse: Float) {
    val count = 8
    val gap = rect.height * 0.02f
    val pinHeight = (rect.height - gap * (count - 1)) / count
    val lit = fraction.coerceIn(0f, 1f)
    for (index in 0 until count) {
        val threshold = (index + 1).toFloat() / count
        val isLit = lit >= threshold - 0.0001f
        drawRoundRect(
            color = if (isLit) {
                ThreeDStatsConfig.neon.copy(alpha = (0.45f + pulse * 0.35f).coerceIn(0f, 1f))
            } else {
                ThreeDStatsConfig.metalHighlight.copy(alpha = 0.18f)
            },
            topLeft = Offset(rect.left, rect.top + index * (pinHeight + gap)),
            size = Size(rect.width, pinHeight),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(rect.width * 0.4f),
        )
    }
}
