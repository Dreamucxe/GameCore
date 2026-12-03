package com.gamecore.ui.threedstats

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.min

/**
 * Every colour and threshold the 3D Stats screen uses.
 *
 * One object, per the feature brief: the chassis, the neon, the status ramp and the thermal bands
 * are defined here once, so a module cannot quietly disagree with its neighbour about what "hot"
 * means. The screen is deliberately its own dark-red instrument panel rather than the app theme —
 * it is a hardware read-out, and the reference look is part of the feature.
 */
object ThreeDStatsConfig {
    val backgroundTop = Color(0xFF050505)
    val backgroundBottom = Color(0xFF0B0304)

    val metalDark = Color(0xFF1A1A1E)
    val metalMid = Color(0xFF26262B)
    val metalDeep = Color(0xFF0E0E11)
    val metalHighlight = Color(0xFF3A3A42)

    val neon = Color(0xFFFF2A2A)
    val neonBright = Color(0xFFFF5252)
    val neonDeep = Color(0xFF8A0F0F)

    val amber = Color(0xFFFFB300)
    val green = Color(0xFF2EE66B)
    val hot = Color(0xFFFF6A00)

    val textPrimary = Color(0xFFFFFFFF)
    val textLabel = Color(0xFFB8B8C0)

    /** The brief's single hierarchy constant: a prime tile is 1.35× an efficiency tile's width. */
    const val PERF_SCALE = 1.35f

    /** Fake perspective tilt, identical for every module face. */
    const val TILT_DEGREES = 7f

    const val BATTERY_LOW_PERCENT = 20
    const val BATTERY_MID_PERCENT = 50

    const val TEMP_COOL_CELSIUS = 40f
    const val TEMP_WARM_CELSIUS = 50f
    const val TEMP_HOT_CELSIUS = 60f

    /** The thermal tube's printed scale, before a reading outside it extends the range. */
    const val TEMP_SCALE_MIN = 20f
    const val TEMP_SCALE_MAX = 80f
}

/**
 * A reusable paint plus the typefaces the canvas text needs.
 *
 * Held in a `remember` by each module so a 60 fps value animation does not allocate a `Paint` and two
 * `Typeface`s per text run per frame.
 */
class ThreeDTextPainter {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val monoBold: Typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    val mono: Typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
    val sansBold: Typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    val sans: Typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
}

/**
 * Draws one line of embossed text on the tilted module face.
 *
 * Embossed means drawn, not overlaid: a dark drop below-right, a faint light edge above-left, an
 * optional thin red halo, then the fill. The text shrinks until it fits [maxWidthPx], so "2.27 GHz"
 * and "100%" survive a 200% font scale in a 60 dp-wide efficiency tile.
 */
fun DrawScope.drawEmbossedText(
    painter: ThreeDTextPainter,
    text: String,
    x: Float,
    y: Float,
    textSizePx: Float,
    color: Color,
    align: Paint.Align = Paint.Align.LEFT,
    maxWidthPx: Float = Float.POSITIVE_INFINITY,
    minTextSizePx: Float = 5f,
    bold: Boolean = true,
    monospace: Boolean = true,
    glowColor: Color? = null,
) {
    if (text.isEmpty()) return
    val paint = painter.paint
    paint.typeface = when {
        monospace && bold -> painter.monoBold
        monospace -> painter.mono
        bold -> painter.sansBold
        else -> painter.sans
    }
    paint.textAlign = align
    paint.style = Paint.Style.FILL
    var size = textSizePx
    paint.textSize = size
    if (maxWidthPx.isFinite() && maxWidthPx > 0f) {
        while (size > minTextSizePx && paint.measureText(text) > maxWidthPx) {
            size *= 0.92f
            paint.textSize = size
        }
    }
    val canvas = drawContext.canvas.nativeCanvas

    if (glowColor != null) {
        paint.color = glowColor.copy(alpha = 0.16f).toArgb()
        val halo = (size * 0.06f).coerceIn(0.8f, 2.5f)
        canvas.drawText(text, x - halo, y, paint)
        canvas.drawText(text, x + halo, y, paint)
        canvas.drawText(text, x, y - halo, paint)
        canvas.drawText(text, x, y + halo, paint)
    }
    paint.color = Color.Black.copy(alpha = 0.62f).toArgb()
    canvas.drawText(text, x + 1f, y + 1f, paint)
    paint.color = Color.White.copy(alpha = 0.16f).toArgb()
    canvas.drawText(text, x - 1f, y - 1f, paint)
    paint.color = color.toArgb()
    canvas.drawText(text, x, y, paint)
}

/** Embossed text centred on [centerX], with the baseline moved to the optical middle of [centerY]. */
fun DrawScope.drawEmbossedTextCentered(
    painter: ThreeDTextPainter,
    text: String,
    centerX: Float,
    centerY: Float,
    textSizePx: Float,
    color: Color,
    maxWidthPx: Float = Float.POSITIVE_INFINITY,
    minTextSizePx: Float = 5f,
    bold: Boolean = true,
    monospace: Boolean = true,
    glowColor: Color? = null,
) {
    if (text.isEmpty()) return
    // Size first with a throwaway pass so the baseline uses the final ascent/descent.
    val paint = painter.paint
    paint.typeface = when {
        monospace && bold -> painter.monoBold
        monospace -> painter.mono
        bold -> painter.sansBold
        else -> painter.sans
    }
    paint.textAlign = Paint.Align.CENTER
    var size = textSizePx
    paint.textSize = size
    if (maxWidthPx.isFinite() && maxWidthPx > 0f) {
        while (size > minTextSizePx && paint.measureText(text) > maxWidthPx) {
            size *= 0.92f
            paint.textSize = size
        }
    }
    val baseline = centerY - (paint.ascent() + paint.descent()) / 2f
    drawEmbossedText(
        painter = painter,
        text = text,
        x = centerX,
        y = baseline,
        textSizePx = size,
        color = color,
        align = Paint.Align.CENTER,
        maxWidthPx = maxWidthPx,
        minTextSizePx = minTextSizePx,
        bold = bold,
        monospace = monospace,
        glowColor = glowColor,
    )
}

/** A cut-corner rectangle: the shape every piece of chassis in this screen is built from. */
fun chamferedPath(rect: Rect, cut: Float): Path {
    val c = cut.coerceAtMost(min(rect.width, rect.height) * 0.45f)
    return Path().apply {
        moveTo(rect.left, rect.top + c)
        lineTo(rect.left + c, rect.top)
        lineTo(rect.right - c, rect.top)
        lineTo(rect.right, rect.top + c)
        lineTo(rect.right, rect.bottom - c)
        lineTo(rect.right - c, rect.bottom)
        lineTo(rect.left + c, rect.bottom)
        lineTo(rect.left, rect.bottom - c)
        close()
    }
}

/** The soft red ellipse under a module. Drawn outside the tilted face so it stays on the floor. */
fun DrawScope.drawFloorReflection(rect: Rect, color: Color = ThreeDStatsConfig.neon) {
    val cx = rect.center.x
    val cy = rect.bottom + rect.height * 0.015f
    val rx = rect.width * 0.46f
    val ry = rect.height * 0.075f
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = 0.24f), color.copy(alpha = 0.07f), Color.Transparent),
            center = Offset(cx, cy),
            radius = rx.coerceAtLeast(1f),
        ),
        topLeft = Offset(cx - rx, cy - ry),
        size = Size(rx * 2f, ry * 2f),
    )
}

/**
 * The shared armoured chassis: dark outer edge, beveled light inner edge, and a red edge-light on
 * the top-left side, where the one global light source is.
 */
fun DrawScope.drawModuleChassis(
    rect: Rect,
    reduced: Boolean,
    extrusion: Float = 1f,
) {
    val cut = min(rect.width, rect.height) * 0.09f
    val outer = chamferedPath(rect, cut)

    translate(0f, 3f * extrusion) {
        drawPath(outer, Color.Black.copy(alpha = 0.55f))
    }
    drawPath(
        path = outer,
        brush = Brush.verticalGradient(
            colors = listOf(ThreeDStatsConfig.metalMid, ThreeDStatsConfig.metalDeep),
            startY = rect.top,
            endY = rect.bottom,
        ),
    )

    val inset = (2f + 1.2f * extrusion).coerceAtMost(min(rect.width, rect.height) * 0.06f)
    val innerRect = Rect(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
    drawPath(
        path = chamferedPath(innerRect, cut * 0.78f),
        brush = Brush.verticalGradient(
            colors = listOf(
                ThreeDStatsConfig.metalMid,
                ThreeDStatsConfig.metalDark,
                ThreeDStatsConfig.metalDeep,
            ),
            startY = innerRect.top,
            endY = innerRect.bottom,
        ),
    )

    // Top-left light. The same two edges are lit on every module, tile and plate.
    drawLine(
        color = ThreeDStatsConfig.metalHighlight.copy(alpha = 0.85f),
        start = Offset(rect.left + cut, rect.top + inset * 0.5f),
        end = Offset(rect.right - cut, rect.top + inset * 0.5f),
        strokeWidth = 1f,
    )
    drawLine(
        color = ThreeDStatsConfig.metalHighlight.copy(alpha = 0.55f),
        start = Offset(rect.left + inset * 0.5f, rect.top + cut),
        end = Offset(rect.left + inset * 0.5f, rect.bottom - cut),
        strokeWidth = 1f,
    )
    drawLine(
        color = Color.Black.copy(alpha = 0.7f),
        start = Offset(rect.left + cut, rect.bottom - inset * 0.5f),
        end = Offset(rect.right - cut, rect.bottom - inset * 0.5f),
        strokeWidth = 1.5f,
    )
    drawLine(
        color = Color.Black.copy(alpha = 0.55f),
        start = Offset(rect.right - inset * 0.5f, rect.top + cut),
        end = Offset(rect.right - inset * 0.5f, rect.bottom - cut),
        strokeWidth = 1.5f,
    )

    drawLine(
        color = ThreeDStatsConfig.neonBright.copy(alpha = 0.5f),
        start = Offset(rect.left + cut, rect.top + inset * 1.35f),
        end = Offset(rect.right - cut, rect.top + inset * 1.35f),
        strokeWidth = 1.1f,
    )
    drawLine(
        color = ThreeDStatsConfig.neon.copy(alpha = 0.32f),
        start = Offset(rect.left + inset * 1.35f, rect.top + cut),
        end = Offset(rect.left + inset * 1.35f, rect.bottom - cut),
        strokeWidth = 1.1f,
    )
    if (!reduced) {
        drawLine(
            color = ThreeDStatsConfig.neon.copy(alpha = 0.08f),
            start = Offset(rect.left + cut, rect.top + inset * 1.35f),
            end = Offset(rect.right - cut, rect.top + inset * 1.35f),
            strokeWidth = 4f,
        )
    }
}

/** A raised plate for a module's title, lit from the top-left like everything else. */
fun DrawScope.drawTitlePlate(rect: Rect, reduced: Boolean, accent: Color = ThreeDStatsConfig.neon) {
    val cut = min(rect.width, rect.height) * 0.16f
    val path = chamferedPath(rect, cut)
    drawPath(
        path = path,
        brush = Brush.verticalGradient(
            colors = listOf(
                accent.copy(alpha = 0.24f),
                ThreeDStatsConfig.metalDeep.copy(alpha = 0.9f),
            ),
            startY = rect.top,
            endY = rect.bottom,
        ),
    )
    drawPath(path, Color.Black.copy(alpha = 0.45f), style = Stroke(width = 1f))
    drawLine(
        color = ThreeDStatsConfig.metalHighlight.copy(alpha = 0.6f),
        start = Offset(rect.left + cut, rect.top + 1f),
        end = Offset(rect.right - cut, rect.top + 1f),
        strokeWidth = 1f,
    )
    drawLine(
        color = accent.copy(alpha = 0.65f),
        start = Offset(rect.left + cut, rect.bottom - 1f),
        end = Offset(rect.right - cut, rect.bottom - 1f),
        strokeWidth = 1f,
    )
    if (!reduced) {
        drawLine(
            color = accent.copy(alpha = 0.10f),
            start = Offset(rect.left + cut, rect.bottom),
            end = Offset(rect.right - cut, rect.bottom),
            strokeWidth = 4f,
        )
    }
}

/**
 * The bevel of one core tile. [depth] is the extrusion multiplier: prime tiles are about 1.5×.
 * [glow] is the core's own load, 0..1, and drives both edge brightness and the halo.
 */
fun DrawScope.drawTileBevel(
    rect: Rect,
    depth: Float,
    glow: Float,
    reduced: Boolean,
    accent: Color = ThreeDStatsConfig.neon,
    dimmed: Boolean = false,
) {
    val cut = min(rect.width, rect.height) * 0.12f
    val path = chamferedPath(rect, cut)
    val lit = if (dimmed) 0.08f else glow.coerceIn(0f, 1f)

    translate(0f, 1.6f * depth) {
        drawPath(path, Color.Black.copy(alpha = 0.5f))
    }
    drawPath(
        path = path,
        brush = Brush.verticalGradient(
            colors = if (dimmed) {
                listOf(Color(0xFF1B1B1E), Color(0xFF101012))
            } else {
                listOf(
                    ThreeDStatsConfig.metalMid.copy(alpha = 0.98f),
                    ThreeDStatsConfig.metalDark,
                    ThreeDStatsConfig.metalDeep,
                )
            },
            startY = rect.top,
            endY = rect.bottom,
        ),
    )

    val inset = (1.2f + depth).coerceAtMost(min(rect.width, rect.height) * 0.08f)
    drawPath(
        path = chamferedPath(
            Rect(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset),
            cut * 0.7f,
        ),
        brush = Brush.verticalGradient(
            colors = if (dimmed) {
                listOf(Color(0xFF17171A), Color(0xFF0C0C0E))
            } else {
                listOf(ThreeDStatsConfig.metalDark, ThreeDStatsConfig.metalDeep)
            },
            startY = rect.top,
            endY = rect.bottom,
        ),
    )

    drawLine(
        color = if (dimmed) {
            ThreeDStatsConfig.metalHighlight.copy(alpha = 0.25f)
        } else {
            ThreeDStatsConfig.metalHighlight.copy(alpha = 0.7f)
        },
        start = Offset(rect.left + cut, rect.top + inset * 0.5f),
        end = Offset(rect.right - cut, rect.top + inset * 0.5f),
        strokeWidth = 1f,
    )
    drawLine(
        color = Color.Black.copy(alpha = 0.65f),
        start = Offset(rect.left + cut, rect.bottom - inset * 0.5f),
        end = Offset(rect.right - cut, rect.bottom - inset * 0.5f),
        strokeWidth = 1.2f,
    )

    val edge = if (dimmed) accent.copy(alpha = 0.10f) else accent.copy(alpha = 0.18f + lit * 0.68f)
    drawLine(
        color = edge,
        start = Offset(rect.left + cut, rect.top + inset * 1.4f),
        end = Offset(rect.right - cut, rect.top + inset * 1.4f),
        strokeWidth = 1f + depth * 0.7f,
    )
    drawLine(
        color = edge.copy(alpha = edge.alpha * 0.7f),
        start = Offset(rect.left + inset * 1.4f, rect.top + cut),
        end = Offset(rect.left + inset * 1.4f, rect.bottom - cut),
        strokeWidth = 1f + depth * 0.5f,
    )
    if (!reduced && lit > 0.02f) {
        drawLine(
            color = accent.copy(alpha = 0.05f + lit * 0.10f),
            start = Offset(rect.left + cut, rect.top + inset * 1.4f),
            end = Offset(rect.right - cut, rect.top + inset * 1.4f),
            strokeWidth = 3f + depth * 2f,
        )
    }
}

/** Evenly spaced connector pins along a module's bottom edge. Lit pins follow [fraction]. */
fun DrawScope.drawPinStrip(rect: Rect, fraction: Float?, pulse: Float, count: Int = 12) {
    val lit = fraction?.coerceIn(0f, 1f)
    val pinW = rect.width / (count * 2.1f)
    val gap = (rect.width - pinW * count) / (count - 1).coerceAtLeast(1)
    val h = rect.height
    for (i in 0 until count) {
        val x = rect.left + i * (pinW + gap)
        val isLit = lit != null && i < (lit * count + 0.999f).toInt()
        val alpha = when {
            lit == null -> 0.12f
            isLit -> (0.45f + pulse * 0.45f).coerceIn(0f, 1f)
            else -> 0.14f
        }
        drawRoundRect(
            color = if (isLit) ThreeDStatsConfig.neonBright.copy(alpha = alpha) else {
                ThreeDStatsConfig.metalHighlight.copy(alpha = alpha * 0.7f)
            },
            topLeft = Offset(x, rect.bottom - h),
            size = Size(pinW, h),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(pinW * 0.3f),
        )
    }
}

/** The LED ladder down a module's left edge. Lit segments equal the total load. */
fun DrawScope.drawLedStrip(rect: Rect, fraction: Float?, pulse: Float, segments: Int = 10) {
    val lit = fraction?.coerceIn(0f, 1f)
    val gap = rect.height * 0.03f
    val segH = (rect.height - gap * (segments - 1)) / segments
    val w = rect.width
    for (i in 0 until segments) {
        // Filled from the bottom, like a level meter.
        val threshold = (segments - i).toFloat() / segments
        val isLit = lit != null && lit >= threshold - 0.0001f
        val y = rect.top + i * (segH + gap)
        drawRoundRect(
            color = when {
                isLit -> ThreeDStatsConfig.neonBright.copy(alpha = (0.55f + pulse * 0.35f).coerceIn(0f, 1f))
                lit == null -> ThreeDStatsConfig.metalHighlight.copy(alpha = 0.18f)
                else -> ThreeDStatsConfig.neonDeep.copy(alpha = 0.45f)
            },
            topLeft = Offset(rect.left, y),
            size = Size(w, segH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.35f),
        )
    }
}

/**
 * The common module frame: floor reflection, chassis, then the module's own content on the tilted
 * face. [reduced] removes the perspective tilt and the wider glow passes; the shape stays.
 */
@Composable
fun ThreeDModule(
    description: String,
    reduced: Boolean,
    modifier: Modifier = Modifier,
    content: DrawScope.(Rect) -> Unit,
) {
    Box(modifier.clearAndSetSemantics { contentDescription = description }) {
        Canvas(Modifier.matchParentSize()) {
            drawFloorReflection(Rect(Offset.Zero, size))
        }
        Canvas(
            modifier = Modifier
                .matchParentSize()
                .then(
                    if (reduced) {
                        Modifier
                    } else {
                        Modifier.graphicsLayer {
                            rotationX = ThreeDStatsConfig.TILT_DEGREES
                            cameraDistance = 14f * density
                        }
                    },
                ),
        ) {
            val full = Rect(Offset.Zero, size)
            val bezel = min(size.width, size.height) * 0.045f
            val rect = Rect(
                full.left + bezel,
                full.top + bezel,
                full.right - bezel,
                full.bottom - bezel,
            )
            drawModuleChassis(rect, reduced)
            content(rect)
        }
    }
}

/** A small badge, e.g. PERF or ECO, drawn as a cut-corner tag on a tile. */
fun DrawScope.drawBadge(
    painter: ThreeDTextPainter,
    text: String,
    topRight: Offset,
    accent: Color,
    textSizePx: Float,
) {
    val pad = textSizePx * 0.45f
    painter.paint.textSize = textSizePx
    painter.paint.typeface = painter.monoBold
    val w = painter.paint.measureText(text) + pad * 2f
    val h = textSizePx * 1.6f
    val rect = Rect(topRight.x - w, topRight.y, topRight.x, topRight.y + h)
    drawPath(chamferedPath(rect, h * 0.25f), accent.copy(alpha = 0.22f))
    drawPath(chamferedPath(rect, h * 0.25f), accent.copy(alpha = 0.7f), style = Stroke(1f))
    drawEmbossedText(
        painter = painter,
        text = text,
        x = rect.center.x,
        y = rect.center.y - (painter.paint.ascent() + painter.paint.descent()) / 2f,
        textSizePx = textSizePx,
        color = accent,
        align = Paint.Align.CENTER,
        maxWidthPx = w - pad,
        glowColor = accent,
    )
}

/** A vertical fill meter, used on the right edge of a prime core tile. */
fun DrawScope.drawVerticalMeter(rect: Rect, fraction: Float?, accent: Color) {
    drawRoundRect(
        color = ThreeDStatsConfig.metalDeep,
        topLeft = rect.topLeft,
        size = rect.size,
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(rect.width * 0.4f),
    )
    drawRoundRect(
        color = ThreeDStatsConfig.metalHighlight.copy(alpha = 0.25f),
        topLeft = rect.topLeft,
        size = rect.size,
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(rect.width * 0.4f),
        style = Stroke(1f),
    )
    val f = fraction?.coerceIn(0f, 1f) ?: return
    if (f <= 0f) return
    val h = rect.height * f
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(accent, ThreeDStatsConfig.neonDeep),
            startY = rect.bottom - h,
            endY = rect.bottom,
        ),
        topLeft = Offset(rect.left, rect.bottom - h),
        size = Size(rect.width, h),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(rect.width * 0.4f),
    )
}

/** A horizontal fill bar along the bottom of an efficiency tile. */
fun DrawScope.drawHorizontalMeter(rect: Rect, fraction: Float?, accent: Color) {
    drawRoundRect(
        color = ThreeDStatsConfig.metalDeep,
        topLeft = rect.topLeft,
        size = rect.size,
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(rect.height * 0.5f),
    )
    val f = fraction?.coerceIn(0f, 1f) ?: return
    if (f <= 0f) return
    val w = rect.width * f
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colors = listOf(accent, ThreeDStatsConfig.neonDeep),
            startX = rect.left,
            endX = rect.left + w.coerceAtLeast(1f),
        ),
        topLeft = rect.topLeft,
        size = Size(w, rect.height),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(rect.height * 0.5f),
    )
}

/** Convenience for a value-dependent status colour on the battery module. */
fun batteryColour(levelPercent: Int?): Color = when {
    levelPercent == null -> ThreeDStatsConfig.textLabel
    levelPercent < ThreeDStatsConfig.BATTERY_LOW_PERCENT -> ThreeDStatsConfig.neon
    levelPercent <= ThreeDStatsConfig.BATTERY_MID_PERCENT -> ThreeDStatsConfig.amber
    else -> ThreeDStatsConfig.green
}

/** The thermal ramp, shared by the tube's mercury and its glow. */
fun thermalColour(celsius: Float?): Color = when {
    celsius == null -> ThreeDStatsConfig.textLabel
    celsius < ThreeDStatsConfig.TEMP_COOL_CELSIUS -> ThreeDStatsConfig.green
    celsius < ThreeDStatsConfig.TEMP_WARM_CELSIUS -> ThreeDStatsConfig.amber
    celsius < ThreeDStatsConfig.TEMP_HOT_CELSIUS -> ThreeDStatsConfig.hot
    else -> ThreeDStatsConfig.neon
}

/** Text size in pixels for a fraction of a module's smaller dimension, clamped to a legible range. */
fun DrawScope.scaledTextSize(fractionOfMinDimension: Float, minSp: Float, maxSp: Float): Float {
    val bySize = min(size.width, size.height) * fractionOfMinDimension
    return bySize.coerceIn(minSp.sp.toPx(), maxSp.sp.toPx())
}

/** A stroke path helper that keeps the neon halo out of the reduced-effects path. */
fun DrawScope.neonStroke(path: Path, colour: Color, width: Float, reduced: Boolean) {
    drawPath(path, colour, style = Stroke(width = width, cap = StrokeCap.Round))
    if (!reduced) {
        drawPath(
            path = path,
            color = colour.copy(alpha = 0.10f),
            style = Stroke(width = max(width * 3f, width + 2f), cap = StrokeCap.Round),
        )
    }
}
