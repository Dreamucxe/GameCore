package com.gamecore.ui.threedstats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The thermometer module: a glass tube and bulb whose mercury height is the reading on a scale that
 * starts at 20–80 °C and extends itself when the device reports outside that band.
 *
 * The scale labels are computed from the same range as the mercury, so "60" is always at the height
 * 60 occupies — they are not decoration. The source (CPU sensor or battery sensor) is printed under
 * the value, and an unreadable temperature leaves a neutral empty tube and N/A.
 */
@Composable
fun ThermoModule(
    ui: ThermalStats,
    pulse: Float,
    reduced: Boolean,
    modifier: Modifier = Modifier,
) {
    val painter = remember { ThreeDTextPainter() }
    ThreeDModule(
        description = thermalDescription(ui),
        reduced = reduced,
        modifier = modifier,
    ) { rect ->
        drawThermoModule(rect, ui, pulse, painter, reduced)
    }
}

private fun DrawScope.drawThermoModule(
    rect: Rect,
    ui: ThermalStats,
    pulse: Float,
    painter: ThreeDTextPainter,
    reduced: Boolean,
) {
    val pad = rect.width * 0.045f
    val titleHeight = rect.height * 0.20f
    val title = Rect(rect.left, rect.top, rect.right, rect.top + titleHeight)
    val accent = thermalColour(ui.celsius)
    drawTitlePlate(title, reduced, accent = accent)

    drawEmbossedText(
        painter = painter,
        text = "THERMAL",
        x = title.left + pad,
        y = title.center.y + title.height * 0.07f,
        textSizePx = (title.height * 0.19f).coerceIn(5.sp.toPx(), 9.sp.toPx()),
        color = ThreeDStatsConfig.textLabel,
        maxWidthPx = title.width * 0.52f,
    )
    drawEmbossedText(
        painter = painter,
        text = ui.sourceLabel,
        x = title.right - pad,
        y = title.center.y + title.height * 0.07f,
        textSizePx = (title.height * 0.14f).coerceIn(4.sp.toPx(), 7.sp.toPx()),
        color = if (ui.celsius != null) ThreeDStatsConfig.textLabel else ThreeDStatsConfig.textLabel.copy(alpha = 0.7f),
        align = android.graphics.Paint.Align.RIGHT,
        maxWidthPx = title.width * 0.48f,
        monospace = false,
    )

    val area = Rect(
        rect.left,
        title.bottom + rect.height * 0.035f,
        rect.right,
        rect.bottom,
    )
    if (area.height <= 0f) return

    val tubeAreaWidth = area.width * 0.40f
    val tubeWidth = min(tubeAreaWidth * 0.26f, area.height * 0.09f).coerceAtLeast(3f)
    val bulbRadius = tubeWidth * 0.95f
    val tubeCx = area.left + tubeAreaWidth * 0.46f
    val bulbCy = area.bottom - bulbRadius - area.height * 0.02f
    val tubeTop = area.top + area.height * 0.035f
    val tubeBottom = bulbCy - bulbRadius * 0.15f
    val tubeLeft = tubeCx - tubeWidth / 2f
    val tubeRight = tubeCx + tubeWidth / 2f

    // Glass tube and bulb outline.
    drawRoundRect(
        color = ThreeDStatsConfig.metalDeep.copy(alpha = 0.85f),
        topLeft = Offset(tubeLeft, tubeTop),
        size = Size(tubeWidth, tubeBottom - tubeTop),
        cornerRadius = CornerRadius(tubeWidth / 2f),
    )
    drawCircle(
        color = ThreeDStatsConfig.metalDeep.copy(alpha = 0.85f),
        radius = bulbRadius,
        center = Offset(tubeCx, bulbCy),
    )
    drawRoundRect(
        color = ThreeDStatsConfig.metalHighlight.copy(alpha = 0.50f),
        topLeft = Offset(tubeLeft, tubeTop),
        size = Size(tubeWidth, tubeBottom - tubeTop),
        cornerRadius = CornerRadius(tubeWidth / 2f),
        style = Stroke(1f),
    )
    drawCircle(
        color = ThreeDStatsConfig.metalHighlight.copy(alpha = 0.50f),
        radius = bulbRadius,
        center = Offset(tubeCx, bulbCy),
        style = Stroke(1f),
    )
    // Glass gloss down the left of the tube.
    drawLine(
        color = Color.White.copy(alpha = 0.18f),
        start = Offset(tubeLeft + tubeWidth * 0.28f, tubeTop + tubeWidth * 0.45f),
        end = Offset(tubeLeft + tubeWidth * 0.28f, tubeBottom - 1f),
        strokeWidth = 1f,
    )

    val fraction = ui.fraction
    if (fraction != null) {
        val mercuryTop = tubeBottom - (tubeBottom - tubeTop) * fraction
        val innerWidth = tubeWidth * 0.56f
        val innerLeft = tubeCx - innerWidth / 2f
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(accent, accent.copy(alpha = 0.78f), accent.copy(alpha = 0.42f)),
                startY = mercuryTop,
                endY = tubeBottom,
            ),
            topLeft = Offset(innerLeft, mercuryTop),
            size = Size(innerWidth, tubeBottom - mercuryTop + bulbRadius * 0.3f),
            cornerRadius = CornerRadius(innerWidth / 2f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent, accent.copy(alpha = 0.85f), accent.copy(alpha = 0.45f)),
                center = Offset(tubeCx - bulbRadius * 0.2f, bulbCy - bulbRadius * 0.2f),
                radius = bulbRadius * 1.2f,
            ),
            radius = bulbRadius * 0.72f,
            center = Offset(tubeCx, bulbCy),
        )
        // A bright meniscus, and a glow that rises with the temperature.
        drawLine(
            color = accent.copy(alpha = 0.95f),
            start = Offset(innerLeft, mercuryTop),
            end = Offset(innerLeft + innerWidth, mercuryTop),
            strokeWidth = 1.4f,
        )
        if (!reduced) {
            drawRoundRect(
                color = accent.copy(alpha = 0.10f + pulse * 0.08f),
                topLeft = Offset(innerLeft - 1f, mercuryTop),
                size = Size(innerWidth + 2f, (tubeBottom - mercuryTop).coerceAtLeast(1f)),
                cornerRadius = CornerRadius(innerWidth / 2f),
                style = Stroke(width = 4f),
            )
        }
    }

    // Ticks and labels. The range comes from the reading, so the marks always align with the mercury.
    val tickSpan = (ui.scaleMaxCelsius - ui.scaleMinCelsius).coerceAtLeast(1f)
    val tickStep = when {
        tickSpan <= 70f -> 10
        tickSpan <= 120f -> 20
        else -> 40
    }
    val firstTick = (floor(ui.scaleMinCelsius / tickStep) * tickStep).toInt()
    val labelStep = tickStep * 2
    val tickGap = tubeWidth * 0.60f
    var tick = firstTick
    while (tick <= ui.scaleMaxCelsius) {
        val tf = ((tick - ui.scaleMinCelsius) / tickSpan).coerceIn(0f, 1f)
        val y = tubeBottom - (tubeBottom - tubeTop) * tf
        val major = tick % labelStep == 0
        val tickLength = if (major) tubeWidth * 0.70f else tubeWidth * 0.40f
        drawLine(
            color = ThreeDStatsConfig.metalHighlight.copy(alpha = if (major) 0.75f else 0.40f),
            start = Offset(tubeRight + tickGap, y),
            end = Offset(tubeRight + tickGap + tickLength, y),
            strokeWidth = if (major) 1.2f else 1f,
        )
        if (major) {
            drawEmbossedText(
                painter = painter,
                text = tick.toString(),
                x = tubeRight + tickGap + tickLength + tubeWidth * 0.20f,
                y = y + tubeWidth * 0.22f,
                textSizePx = (tubeWidth * 0.58f).coerceIn(4.sp.toPx(), 8.sp.toPx()),
                color = ThreeDStatsConfig.textLabel,
                maxWidthPx = tubeAreaWidth * 0.28f,
            )
        }
        tick += tickStep
    }

    // The value plate to the right of the tube.
    val plateLeft = area.left + tubeAreaWidth + area.width * 0.02f
    val plate = Rect(plateLeft, area.top, area.right, area.bottom)
    val valueText = ui.celsius?.let { String.format(Locale.US, "%.1f°C", it) } ?: "N/A"
    drawEmbossedTextCentered(
        painter = painter,
        text = valueText,
        centerX = plate.center.x,
        centerY = plate.top + plate.height * 0.34f,
        textSizePx = (plate.width * 0.24f).coerceIn(8.sp.toPx(), 26.sp.toPx()),
        color = if (ui.celsius != null) accent else ThreeDStatsConfig.textLabel,
        maxWidthPx = plate.width * 0.92f,
        glowColor = if (ui.celsius != null) accent else null,
    )
    drawEmbossedTextCentered(
        painter = painter,
        text = "Temp",
        centerX = plate.center.x,
        centerY = plate.top + plate.height * 0.52f,
        textSizePx = (plate.width * 0.12f).coerceIn(5.sp.toPx(), 10.sp.toPx()),
        color = ThreeDStatsConfig.textLabel,
        maxWidthPx = plate.width * 0.8f,
        monospace = false,
    )
    if (ui.celsius != null) {
        drawEmbossedTextCentered(
            painter = painter,
            text = thermalBandLabel(ui.celsius),
            centerX = plate.center.x,
            centerY = plate.top + plate.height * 0.66f,
            textSizePx = (plate.width * 0.10f).coerceIn(4.sp.toPx(), 8.sp.toPx()),
            color = accent.copy(alpha = 0.9f),
            maxWidthPx = plate.width * 0.8f,
        )
    }
    drawPinStrip(
        rect = Rect(plate.left, plate.bottom - 3f, plate.right, plate.bottom),
        fraction = fraction,
        pulse = pulse,
    )
}

private fun thermalBandLabel(celsius: Float): String = when {
    celsius < ThreeDStatsConfig.TEMP_COOL_CELSIUS -> "COOL"
    celsius < ThreeDStatsConfig.TEMP_WARM_CELSIUS -> "WARM"
    celsius < ThreeDStatsConfig.TEMP_HOT_CELSIUS -> "HOT"
    else -> "CRITICAL"
}

private fun thermalDescription(ui: ThermalStats): String = buildString {
    append("Temperature. ")
    if (ui.celsius != null) {
        append(String.format(Locale.US, "%.1f degrees Celsius", ui.celsius))
        append(", ${ui.sourceLabel}, ${thermalBandLabel(ui.celsius).lowercase()}.")
    } else {
        append("not available.")
    }
}
