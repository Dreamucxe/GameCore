package com.gamecore.ui.threedstats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.sp
import com.gamecore.core.common.Formatters
import kotlin.math.min
import kotlin.math.sin

/**
 * The battery module: one cylindrical cell whose liquid level is the exact charge.
 *
 * The cell is drawn as a cell, not as a percentage bar: a cap, a glass body and a chrome base, with
 * the fill clipped to the glass and a wave surface on top. Charging adds the bolt and rising bubbles;
 * discharging adds a slow ripple and no bolt; full and not-charging keep their own labels. A device
 * that reports no level draws an empty tube and the word N/A rather than a full-looking cell.
 */
@Composable
fun BatteryModule(
    ui: BatteryStats,
    pulse: Float,
    reduced: Boolean,
    modifier: Modifier = Modifier,
) {
    val painter = remember { ThreeDTextPainter() }
    ThreeDModule(
        description = batteryDescription(ui),
        reduced = reduced,
        modifier = modifier,
    ) { rect ->
        drawBatteryModule(rect, ui, pulse, painter, reduced)
    }
}

private fun DrawScope.drawBatteryModule(
    rect: Rect,
    ui: BatteryStats,
    pulse: Float,
    painter: ThreeDTextPainter,
    reduced: Boolean,
) {
    val pad = rect.width * 0.045f
    val titleHeight = rect.height * 0.20f
    val title = Rect(rect.left, rect.top, rect.right, rect.top + titleHeight)
    drawTitlePlate(title, reduced, accent = batteryColour(ui.levelPercent))

    val labelSize = (title.height * 0.20f).coerceIn(5.sp.toPx(), 9.sp.toPx())
    drawEmbossedText(
        painter = painter,
        text = "BATTERY",
        x = title.left + pad,
        y = title.center.y + labelSize * 0.35f,
        textSizePx = labelSize,
        color = ThreeDStatsConfig.textLabel,
        maxWidthPx = title.width * 0.45f,
    )
    drawEmbossedText(
        painter = painter,
        text = ui.statusLabel.uppercase(),
        x = title.right - pad,
        y = title.center.y - title.height * 0.06f,
        textSizePx = (title.height * 0.17f).coerceIn(4.5.sp.toPx(), 8.sp.toPx()),
        color = when {
            ui.isCharging -> ThreeDStatsConfig.green
            ui.isFull -> ThreeDStatsConfig.green
            ui.levelPercent == null -> ThreeDStatsConfig.textLabel
            else -> batteryColour(ui.levelPercent)
        },
        align = android.graphics.Paint.Align.RIGHT,
        maxWidthPx = title.width * 0.50f,
        glowColor = if (ui.isCharging || ui.isFull) ThreeDStatsConfig.green else null,
    )
    ui.temperatureDeciCelsius?.let { deci ->
        drawEmbossedText(
            painter = painter,
            text = Formatters.temperatureShort(deci),
            x = title.right - pad,
            y = title.bottom - title.height * 0.16f,
            textSizePx = (title.height * 0.14f).coerceIn(4.sp.toPx(), 7.sp.toPx()),
            color = ThreeDStatsConfig.textLabel,
            align = android.graphics.Paint.Align.RIGHT,
            maxWidthPx = title.width * 0.42f,
        )
    }

    val baseHeight = rect.height * 0.035f
    val bodyTop = title.bottom + rect.height * 0.055f
    val bodyBottom = rect.bottom - baseHeight - rect.height * 0.015f
    if (bodyBottom <= bodyTop) return
    val cellWidth = min(rect.width * 0.42f, (bodyBottom - bodyTop) * 0.46f)
    val cx = rect.center.x
    val body = Rect(cx - cellWidth / 2f, bodyTop, cx + cellWidth / 2f, bodyBottom)
    val radius = CornerRadius(cellWidth * 0.20f)
    val bodyPath = Path().apply {
        addRoundRect(RoundRect(body, radius, radius, radius, radius))
    }

    // Chrome base and cap, both behind the glass so the body's outline stays on top.
    val base = Rect(
        left = body.left - cellWidth * 0.07f,
        top = body.bottom,
        right = body.right + cellWidth * 0.07f,
        bottom = body.bottom + baseHeight,
    )
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(ThreeDStatsConfig.metalHighlight, ThreeDStatsConfig.metalDeep),
            startY = base.top,
            endY = base.bottom,
        ),
        topLeft = base.topLeft,
        size = base.size,
        cornerRadius = CornerRadius(baseHeight * 0.45f),
    )
    drawLine(
        color = Color.White.copy(alpha = 0.25f),
        start = Offset(base.left + 2f, base.top + 1f),
        end = Offset(base.right - 2f, base.top + 1f),
        strokeWidth = 1f,
    )

    val capWidth = cellWidth * 0.38f
    val capHeight = (bodyTop - title.bottom) * 0.42f
    val cap = Rect(
        left = cx - capWidth / 2f,
        top = bodyTop - capHeight,
        right = cx + capWidth / 2f,
        bottom = bodyTop + 1f,
    )
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(ThreeDStatsConfig.metalMid, ThreeDStatsConfig.metalDeep),
            startY = cap.top,
            endY = cap.bottom,
        ),
        topLeft = cap.topLeft,
        size = cap.size,
        cornerRadius = CornerRadius(capWidth * 0.22f),
    )
    drawRoundRect(
        color = ThreeDStatsConfig.metalHighlight.copy(alpha = 0.55f),
        topLeft = cap.topLeft,
        size = cap.size,
        cornerRadius = CornerRadius(capWidth * 0.22f),
        style = Stroke(1f),
    )

    // Glass body: dark, slightly translucent, with a vertical gloss down the left third.
    drawPath(bodyPath, ThreeDStatsConfig.metalDeep)
    drawPath(
        path = bodyPath,
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.055f),
                Color.White.copy(alpha = 0.012f),
                Color.Black.copy(alpha = 0.18f),
            ),
            startX = body.left,
            endX = body.right,
        ),
    )

    val level = ui.levelPercent?.coerceIn(0, 100)
    val fraction = (level ?: 0) / 100f
    val fillColour = batteryColour(level)
    val surfaceY = body.bottom - body.height * fraction

    if (level != null && fraction > 0f) {
        val amplitude = if (reduced) 0f else body.width * 0.028f
        val liquid = Path().apply {
            moveTo(body.left, body.bottom)
            lineTo(body.left, surfaceY)
            var x = body.left
            while (x <= body.right) {
                val phase = ((x - body.left) / body.width) * Math.PI.toFloat() * 2.2f
                val y = surfaceY + sin(phase + pulse * Math.PI.toFloat() * 2f) * amplitude
                lineTo(x, y)
                x += (body.width / 48f).coerceAtLeast(1f)
            }
            lineTo(body.right, body.bottom)
            close()
        }
        clipPath(bodyPath) {
            drawPath(
                path = liquid,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        fillColour.copy(alpha = 0.92f),
                        fillColour.copy(alpha = 0.72f),
                        fillColour.copy(alpha = 0.38f),
                    ),
                    startY = surfaceY,
                    endY = body.bottom,
                ),
            )
            // A glossy strip inside the liquid, and a bright surface line at the meniscus.
            drawLine(
                color = Color.White.copy(alpha = 0.30f),
                start = Offset(body.left + body.width * 0.24f, surfaceY + body.height * 0.02f),
                end = Offset(body.left + body.width * 0.24f, body.bottom - 2f),
                strokeWidth = (body.width * 0.07f).coerceAtLeast(1f),
            )
            drawLine(
                color = fillColour.copy(alpha = 0.95f),
                start = Offset(body.left, surfaceY),
                end = Offset(body.right, surfaceY),
                strokeWidth = 1.5f,
            )
            if (!reduced) {
                drawLine(
                    color = fillColour.copy(alpha = 0.08f + pulse * 0.07f),
                    start = Offset(body.left, surfaceY),
                    end = Offset(body.right, surfaceY),
                    strokeWidth = 5f,
                )
            }
        }
    }

    // Charging: a bolt on the glass and bubbles rising through the liquid. Both are motion, so both
    // disappear under reduced effects; the bolt remains as a static state marker because "charging"
    // is information, not decoration.
    if (ui.isCharging) {
        drawBolt(
            centre = Offset(body.center.x, body.center.y - body.height * 0.02f),
            height = body.height * 0.34f,
            colour = ThreeDStatsConfig.green,
            reduced = reduced,
        )
        if (!reduced && level != null && fraction > 0.06f) {
            repeat(7) { index ->
                val bx = body.left + body.width * (0.22f + 0.085f * index)
                val speed = 0.35f + 0.09f * index
                val t = (pulse * speed + index * 0.16f) % 1f
                val by = surfaceY - t * (surfaceY - body.top) * 0.72f
                val r = (body.width * (0.022f + 0.008f * (index % 3))).coerceAtLeast(1f)
                drawCircle(
                    color = Color.White.copy(alpha = (0.28f * (1f - t)).coerceIn(0f, 0.28f)),
                    radius = r,
                    center = Offset(bx, by),
                )
            }
        }
    } else if (level != null && fraction > 0.02f && !reduced) {
        // Discharging: a slow ripple below the surface, no bolt.
        repeat(2) { index ->
            val y = surfaceY + body.height * (0.08f + index * 0.07f) +
                sin(pulse * Math.PI.toFloat() * 2f + index) * body.height * 0.01f
            drawLine(
                color = fillColour.copy(alpha = 0.18f),
                start = Offset(body.left + body.width * 0.18f, y),
                end = Offset(body.right - body.width * 0.18f, y),
                strokeWidth = 1f,
            )
        }
    }

    drawPath(
        path = bodyPath,
        color = ThreeDStatsConfig.metalHighlight.copy(alpha = 0.55f),
        style = Stroke(1.2f),
    )
    drawLine(
        color = Color.White.copy(alpha = 0.22f),
        start = Offset(body.left + radius.x, body.top + 1f),
        end = Offset(body.right - radius.x, body.top + 1f),
        strokeWidth = 1f,
    )

    val valueText = level?.let { "$it%" } ?: "N/A"
    val valueSize = min(body.width * 0.46f, body.height * 0.20f)
        .coerceIn(10.sp.toPx(), 32.sp.toPx())
    drawEmbossedTextCentered(
        painter = painter,
        text = valueText,
        centerX = body.center.x,
        centerY = body.center.y - body.height * 0.02f,
        textSizePx = valueSize,
        color = if (level != null) ThreeDStatsConfig.textPrimary else ThreeDStatsConfig.textLabel,
        maxWidthPx = body.width * 0.86f,
        glowColor = if (level != null) fillColour else null,
    )
    drawEmbossedTextCentered(
        painter = painter,
        text = "Battery",
        centerX = body.center.x,
        centerY = body.center.y + body.height * 0.16f,
        textSizePx = (body.width * 0.14f).coerceIn(5.sp.toPx(), 10.sp.toPx()),
        color = ThreeDStatsConfig.textLabel,
        maxWidthPx = body.width * 0.8f,
        monospace = false,
    )
}

private fun DrawScope.drawBolt(centre: Offset, height: Float, colour: Color, reduced: Boolean) {
    val half = height / 2f
    val width = height * 0.48f
    val path = Path().apply {
        moveTo(centre.x + width * 0.10f, centre.y - half)
        lineTo(centre.x - width * 0.44f, centre.y + half * 0.10f)
        lineTo(centre.x - width * 0.04f, centre.y + half * 0.10f)
        lineTo(centre.x - width * 0.16f, centre.y + half)
        lineTo(centre.x + width * 0.44f, centre.y - half * 0.16f)
        lineTo(centre.x + width * 0.02f, centre.y - half * 0.16f)
        close()
    }
    if (!reduced) {
        drawPath(path, colour.copy(alpha = 0.16f), style = Stroke(width = 6f))
    }
    drawPath(path, colour.copy(alpha = 0.92f))
    drawPath(path, Color.White.copy(alpha = 0.55f), style = Stroke(1f))
}

private fun batteryDescription(ui: BatteryStats): String = buildString {
    append("Battery. ")
    append(ui.levelPercent?.let { "$it percent" } ?: "level not available")
    append(". ")
    append(ui.statusLabel)
    append(".")
    ui.temperatureDeciCelsius?.let { append(" ${Formatters.temperature(it)}.") }
}
