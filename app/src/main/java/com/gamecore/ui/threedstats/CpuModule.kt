package com.gamecore.ui.threedstats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.min

/**
 * The CPU module: a title plate carrying the same total load Home shows, then every logical core as
 * a raised tile, sized by the cluster the kernel's own maximum clocks describe.
 *
 * The module never claims a per-core percentage it does not have. A device that hides `/proc/stat`
 * per-core counters but exposes `cpufreq` gets tiles labelled FREQ, filled by the core's position
 * between its own minimum and maximum clock; a device that exposes neither gets N/A tiles that keep
 * their shape and their "OFF"/"N/A" words.
 */
@Composable
fun CpuModule(
    ui: CpuStats,
    animatedLoadPercent: Float?,
    pulse: Float,
    reduced: Boolean,
    modifier: Modifier = Modifier,
) {
    val painter = remember { ThreeDTextPainter() }
    ThreeDModule(
        description = cpuDescription(ui),
        reduced = reduced,
        modifier = modifier,
    ) { rect ->
        drawCpuModule(rect, ui, animatedLoadPercent, pulse, painter, reduced)
    }
}

private fun DrawScope.drawCpuModule(
    rect: Rect,
    ui: CpuStats,
    animatedLoadPercent: Float?,
    pulse: Float,
    painter: ThreeDTextPainter,
    reduced: Boolean,
) {
    val pad = rect.width * 0.04f
    val titleHeight = rect.height * 0.22f
    val title = Rect(rect.left, rect.top, rect.right, rect.top + titleHeight)
    drawTitlePlate(title, reduced)

    val loadText = animatedLoadPercent
        ?.let { com.gamecore.core.common.Formatters.percentValue(it, decimals = 0) }
        ?: ui.totalLoadLabel
    val valueSize = (title.height * 0.52f).coerceIn(10.sp.toPx(), 34.sp.toPx())
    drawEmbossedText(
        painter = painter,
        text = loadText,
        x = title.left + pad * 1.4f,
        y = title.center.y - title.height * 0.02f,
        textSizePx = valueSize,
        color = if (ui.totalLoadPercent != null) ThreeDStatsConfig.neonBright else ThreeDStatsConfig.textLabel,
        maxWidthPx = title.width * 0.44f,
        glowColor = if (ui.totalLoadPercent != null) ThreeDStatsConfig.neon else null,
    )
    drawEmbossedText(
        painter = painter,
        text = "CPU LOAD",
        x = title.left + pad * 1.4f,
        y = title.bottom - title.height * 0.15f,
        textSizePx = (title.height * 0.16f).coerceIn(6.sp.toPx(), 10.sp.toPx()),
        color = ThreeDStatsConfig.textLabel,
        maxWidthPx = title.width * 0.44f,
        bold = true,
        monospace = false,
    )

    val rightEdge = title.right - pad * 1.4f
    drawEmbossedText(
        painter = painter,
        text = if (ui.coreCount > 0) {
            com.gamecore.core.common.Formatters.count(ui.coreCount, "core")
        } else {
            "measuring"
        },
        x = rightEdge,
        y = title.center.y - title.height * 0.06f,
        textSizePx = (title.height * 0.18f).coerceIn(6.sp.toPx(), 11.sp.toPx()),
        color = ThreeDStatsConfig.textPrimary,
        align = android.graphics.Paint.Align.RIGHT,
        maxWidthPx = title.width * 0.42f,
        monospace = false,
    )
    drawEmbossedText(
        painter = painter,
        text = ui.clusterSummary,
        x = rightEdge,
        y = title.bottom - title.height * 0.15f,
        textSizePx = (title.height * 0.15f).coerceIn(5.sp.toPx(), 9.sp.toPx()),
        color = ThreeDStatsConfig.neonBright,
        align = android.graphics.Paint.Align.RIGHT,
        maxWidthPx = title.width * 0.42f,
        glowColor = ThreeDStatsConfig.neon,
    )

    val areaTop = title.bottom + rect.height * 0.035f
    val ledWidth = (rect.width * 0.018f).coerceAtLeast(3f)
    val gap = rect.width * 0.025f
    drawLedStrip(
        rect = Rect(rect.left, areaTop, rect.left + ledWidth, rect.bottom),
        fraction = ui.meterFraction,
        pulse = pulse,
    )

    val coreArea = Rect(
        left = rect.left + ledWidth + gap * 0.6f,
        top = areaTop,
        right = rect.right,
        bottom = rect.bottom,
    )

    if (ui.cores.isEmpty()) {
        drawEmbossedTextCentered(
            painter = painter,
            text = "Waiting for the first sample",
            centerX = coreArea.center.x,
            centerY = coreArea.center.y,
            textSizePx = (coreArea.height * 0.10f).coerceIn(7.sp.toPx(), 13.sp.toPx()),
            color = ThreeDStatsConfig.textLabel,
            maxWidthPx = coreArea.width * 0.8f,
            monospace = false,
        )
        drawPinStrip(
            rect = Rect(coreArea.left, coreArea.bottom - 3f, coreArea.right, coreArea.bottom),
            fraction = null,
            pulse = pulse,
        )
        return
    }

    if (ui.layout.isUniform || ui.layout.clusters.size <= 1) {
        drawCoreGrid(
            area = coreArea,
            cores = ui.cores,
            gap = gap,
            columns = if (ui.cores.size > 8) 3 else 2,
            painter = painter,
            reduced = reduced,
            pulse = pulse,
        )
    } else {
        val prime = ui.layout.clusters.first()
        val rest = ui.layout.clusters.drop(1)
        // One prime column against two efficiency columns, solved from the brief's single hierarchy
        // constant: a prime tile ends up PERF_SCALE wider than an ECO tile instead of a magic 40%.
        val primeWidth = coreArea.width * (
            ThreeDStatsConfig.PERF_SCALE / (ThreeDStatsConfig.PERF_SCALE + 2f)
        )
        val primeRect = Rect(coreArea.left, coreArea.top, coreArea.left + primeWidth, coreArea.bottom)
        drawStackedCores(primeRect, prime, ui, gap, painter, reduced, pulse)

        val restRect = Rect(
            coreArea.left + primeWidth + gap,
            coreArea.top,
            coreArea.right,
            coreArea.bottom,
        )
        val rowsPerCluster = rest.map { ceil(it.cores.size / 2.0).toInt().coerceAtLeast(1) }
        val totalRows = rowsPerCluster.sum().coerceAtLeast(1)
        val clusterGap = gap * 0.7f
        var top = restRect.top
        rest.forEachIndexed { index, cluster ->
            val rows = rowsPerCluster[index]
            val height = (restRect.height - clusterGap * (rest.size - 1)) *
                (rows.toFloat() / totalRows.toFloat())
            val clusterRect = Rect(restRect.left, top, restRect.right, top + height)
            drawCoreGrid(
                area = clusterRect,
                cores = ui.cores.filter { it.index in cluster.cores },
                gap = gap * 0.8f,
                columns = 2,
                painter = painter,
                reduced = reduced,
                pulse = pulse,
            )
            top += height + clusterGap
        }
    }

    drawPinStrip(
        rect = Rect(coreArea.left, coreArea.bottom - 3f, coreArea.right, coreArea.bottom),
        fraction = ui.meterFraction,
        pulse = pulse,
    )
}

private fun DrawScope.drawStackedCores(
    area: Rect,
    cluster: CoreCluster,
    ui: CpuStats,
    gap: Float,
    painter: ThreeDTextPainter,
    reduced: Boolean,
    pulse: Float,
) {
    val cores = ui.cores.filter { it.index in cluster.cores }
    if (cores.isEmpty()) return
    val tileGap = gap * 0.8f
    val tileHeight = (area.height - tileGap * (cores.size - 1)) / cores.size
    cores.forEachIndexed { index, core ->
        val top = area.top + index * (tileHeight + tileGap)
        drawCoreTile(
            rect = Rect(area.left, top, area.right, top + tileHeight),
            tile = core,
            painter = painter,
            reduced = reduced,
            pulse = pulse,
        )
    }
}

private fun DrawScope.drawCoreGrid(
    area: Rect,
    cores: List<CoreTileStats>,
    gap: Float,
    columns: Int,
    painter: ThreeDTextPainter,
    reduced: Boolean,
    pulse: Float,
) {
    if (cores.isEmpty()) return
    val cols = columns.coerceAtLeast(1)
    val rows = ceil(cores.size / cols.toDouble()).toInt().coerceAtLeast(1)
    val tileWidth = (area.width - gap * (cols - 1)) / cols
    val tileHeight = (area.height - gap * (rows - 1)) / rows
    cores.forEachIndexed { index, core ->
        val row = index / cols
        val col = index % cols
        val left = area.left + col * (tileWidth + gap)
        val top = area.top + row * (tileHeight + gap)
        drawCoreTile(
            rect = Rect(left, top, left + tileWidth, top + tileHeight),
            tile = core,
            painter = painter,
            reduced = reduced,
            pulse = pulse,
        )
    }
}

private fun DrawScope.drawCoreTile(
    rect: Rect,
    tile: CoreTileStats,
    painter: ThreeDTextPainter,
    reduced: Boolean,
    pulse: Float,
) {
    val prime = tile.tier == CoreTier.PRIME
    val eco = tile.tier == CoreTier.ECO
    val depth = when {
        prime -> 1.5f
        eco -> 0.7f
        else -> 1f
    }
    val load = tile.loadFraction
    val accent = when {
        !tile.isOnline -> ThreeDStatsConfig.textLabel
        prime -> ThreeDStatsConfig.neonBright
        eco -> ThreeDStatsConfig.neon
        else -> ThreeDStatsConfig.neonBright
    }
    drawTileBevel(
        rect = rect,
        depth = depth,
        glow = load ?: 0f,
        reduced = reduced,
        accent = accent,
        dimmed = !tile.isOnline,
    )

    val pad = min(rect.width, rect.height) * 0.08f
    val unit = min(rect.width, rect.height)
    val meterWidth = if (prime) (rect.width * 0.055f).coerceIn(2f, 5f) else 0f
    val meterGap = if (prime) pad * 0.8f else 0f
    val textRight = rect.right - pad - meterWidth - meterGap
    val textWidth = (textRight - rect.left - pad).coerceAtLeast(1f)

    val labelSize = (unit * 0.14f).coerceIn(5.sp.toPx(), 10.sp.toPx())
    val freqSize = (unit * 0.15f).coerceIn(5.sp.toPx(), 12.sp.toPx())
    val loadSize = (unit * if (prime) 0.34f else 0.30f)
        .coerceIn(7.sp.toPx(), if (prime) 27.sp.toPx() else 21.sp.toPx())
    val sourceSize = (unit * 0.10f).coerceIn(4.sp.toPx(), 8.sp.toPx())

    drawEmbossedText(
        painter = painter,
        text = "C${tile.index}",
        x = rect.left + pad,
        y = rect.top + pad + labelSize * 0.9f,
        textSizePx = labelSize,
        color = if (tile.isOnline) ThreeDStatsConfig.textLabel else ThreeDStatsConfig.textLabel.copy(alpha = 0.6f),
        maxWidthPx = textWidth * 0.45f,
    )

    if (tile.tier == CoreTier.PRIME) {
        drawBadge(
            painter = painter,
            text = "PRIME",
            topRight = Offset(rect.right - pad, rect.top + pad * 0.8f),
            accent = ThreeDStatsConfig.neonBright,
            textSizePx = (unit * 0.11f).coerceIn(4.sp.toPx(), 8.sp.toPx()),
        )
    } else if (tile.tier == CoreTier.PERF) {
        drawBadge(
            painter = painter,
            text = "PERF",
            topRight = Offset(rect.right - pad, rect.top + pad * 0.8f),
            accent = ThreeDStatsConfig.neonBright,
            textSizePx = (unit * 0.10f).coerceIn(4.sp.toPx(), 7.sp.toPx()),
        )
    } else if (tile.tier == CoreTier.ECO && rect.width > unit * 0.9f) {
        drawBadge(
            painter = painter,
            text = "ECO",
            topRight = Offset(rect.right - pad, rect.top + pad * 0.8f),
            accent = ThreeDStatsConfig.neon,
            textSizePx = (unit * 0.09f).coerceIn(4.sp.toPx(), 6.sp.toPx()),
        )
    }

    if (!tile.isOnline) {
        drawEmbossedTextCentered(
            painter = painter,
            text = "OFF",
            centerX = rect.center.x,
            centerY = rect.center.y,
            textSizePx = (unit * 0.28f).coerceIn(7.sp.toPx(), 20.sp.toPx()),
            color = ThreeDStatsConfig.textLabel,
            maxWidthPx = textWidth,
        )
        drawEmbossedText(
            painter = painter,
            text = tile.frequencyLabel,
            x = rect.left + pad,
            y = rect.bottom - pad * 1.2f,
            textSizePx = freqSize * 0.8f,
            color = ThreeDStatsConfig.textLabel.copy(alpha = 0.7f),
            maxWidthPx = textWidth,
        )
        return
    }

    val showFreq = rect.height > unit * 0.85f
    if (showFreq) {
        drawEmbossedText(
            painter = painter,
            text = tile.frequencyLabel,
            x = rect.left + pad,
            y = rect.top + pad + labelSize * 0.9f + freqSize * 1.35f,
            textSizePx = freqSize,
            color = ThreeDStatsConfig.textPrimary,
            maxWidthPx = textWidth,
        )
    }

    val loadCenterY = if (showFreq) {
        rect.top + rect.height * 0.60f
    } else {
        rect.center.y
    }
    drawEmbossedTextCentered(
        painter = painter,
        text = tile.loadLabel,
        centerX = rect.left + pad + textWidth / 2f,
        centerY = loadCenterY,
        textSizePx = loadSize,
        color = if (load != null) ThreeDStatsConfig.neonBright else ThreeDStatsConfig.textLabel,
        maxWidthPx = textWidth,
        glowColor = if (load != null) ThreeDStatsConfig.neon else null,
    )

    val sourceY = if (eco) rect.bottom - pad * 2.6f else rect.bottom - pad * 1.3f
    if (rect.height > unit * 0.7f) {
        drawEmbossedText(
            painter = painter,
            text = tile.source.label,
            x = rect.left + pad,
            y = sourceY,
            textSizePx = sourceSize,
            color = ThreeDStatsConfig.textLabel.copy(alpha = 0.8f),
            maxWidthPx = textWidth * 0.7f,
        )
    }

    if (prime) {
        drawVerticalMeter(
            rect = Rect(
                left = rect.right - pad - meterWidth,
                top = rect.top + pad * 2.2f,
                right = rect.right - pad,
                bottom = rect.bottom - pad * 2.0f,
            ),
            fraction = load,
            accent = ThreeDStatsConfig.neonBright,
        )
    } else if (eco) {
        drawHorizontalMeter(
            rect = Rect(
                left = rect.left + pad,
                top = rect.bottom - pad * 1.1f,
                right = textRight,
                bottom = rect.bottom - pad * 0.5f,
            ),
            fraction = load,
            accent = ThreeDStatsConfig.neon,
        )
    } else if (tile.tier == CoreTier.PERF) {
        drawHorizontalMeter(
            rect = Rect(
                left = rect.left + pad,
                top = rect.bottom - pad * 1.0f,
                right = textRight,
                bottom = rect.bottom - pad * 0.55f,
            ),
            fraction = load,
            accent = ThreeDStatsConfig.neonBright,
        )
    }

    // The pulse is only a hint that the module is live; it follows load, and disappears when motion
    // is reduced.
    if (!reduced && load != null && load > 0.75f) {
        drawLine(
            color = ThreeDStatsConfig.neonBright.copy(alpha = 0.05f + pulse * 0.10f),
            start = Offset(rect.left + pad, rect.bottom - pad * 0.3f),
            end = Offset(textRight, rect.bottom - pad * 0.3f),
            strokeWidth = 2f,
        )
    }
}

private fun cpuDescription(ui: CpuStats): String = buildString {
    append("CPU. ")
    append(if (ui.totalLoadPercent != null) "${ui.totalLoadLabel} load. " else "Load not available. ")
    append("${ui.coreCount} cores")
    if (ui.clusterSummary.isNotEmpty()) append(", clusters ${ui.clusterSummary}")
    append(". ")
    ui.cores.take(16).forEach { core ->
        append("Core ${core.index} ")
        append(if (core.isOnline) core.frequencyLabel else "offline")
        append(", ")
        append(core.loadLabel)
        append(" ")
        append(core.source.label)
        append(". ")
    }
}
