package com.gamecore.ui.threedstats

import android.app.ActivityManager
import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gamecore.core.common.Formatters
import com.gamecore.core.model.PerformanceSnapshot
import com.gamecore.data.preferences.SecurePreferenceStore
import com.gamecore.domain.monitoring.PerformanceMonitor
import com.gamecore.ui.components.ScreenBottomPadding
import com.gamecore.ui.theme.LocalAnimationsEnabled
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The 3D Stats destination.
 *
 * The screen owns no sampler. It collects [PerformanceMonitor.snapshots], the same cold flow Home and
 * Performance use, with a lifecycle-aware collector — so arriving here starts the existing loop and
 * leaving stops it, exactly as those screens do. Everything on the canvas is derived from that one
 * snapshot by [threeDStatsOf]; the modules never read a file, a sensor or a preference themselves.
 */
@HiltViewModel
class ThreeDStatsViewModel @Inject constructor(
    monitor: PerformanceMonitor,
    preferences: SecurePreferenceStore,
    @ApplicationContext context: Context,
) : ViewModel() {

    /**
     * The low-RAM flag is a property of the device, not a user choice. It is read once: a phone does
     * not grow memory while the app is open, and re-querying it per frame would be work for a value
     * that cannot change.
     */
    private val lowRamDevice: Boolean =
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true

    val snapshots: StateFlow<PerformanceSnapshot?> = monitor.snapshots

    /**
     * The user's own veto, plus the device one. The screen also ANDs in [LocalAnimationsEnabled], so
     * the app-wide Animations switch and the platform animator scale still win over this screen's
     * preference — a user who turned motion off for the whole app does not have to turn it off twice.
     */
    val reducedEffects: StateFlow<Boolean> = preferences.settings
        .map { it.reducedEffects || lowRamDevice }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = preferences.settings.value.reducedEffects || lowRamDevice,
        )
}

@Composable
fun ThreeDStatsScreen(
    onBack: () -> Unit,
    onOpenPerformance: () -> Unit,
    onOpenGraphs: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ThreeDStatsViewModel = hiltViewModel(),
) {
    val snapshot by viewModel.snapshots.collectAsStateWithLifecycle()
    val forcedReduced by viewModel.reducedEffects.collectAsStateWithLifecycle()
    val animationsEnabled = LocalAnimationsEnabled.current
    ThreeDStatsContent(
        snapshot = snapshot,
        reduced = forcedReduced || !animationsEnabled,
        onBack = onBack,
        onOpenPerformance = onOpenPerformance,
        onOpenGraphs = onOpenGraphs,
        modifier = modifier,
    )
}

@Composable
internal fun ThreeDStatsContent(
    snapshot: PerformanceSnapshot?,
    reduced: Boolean,
    onBack: () -> Unit,
    onOpenPerformance: () -> Unit,
    onOpenGraphs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui = remember(snapshot, reduced) { threeDStatsOf(snapshot, reduced) }
    ThreeDStatsLayout(
        ui = ui,
        reduced = reduced,
        onBack = onBack,
        onOpenPerformance = onOpenPerformance,
        onOpenGraphs = onOpenGraphs,
        modifier = modifier,
    )
}

@Composable
internal fun ThreeDStatsLayout(
    ui: ThreeDStatsUi,
    reduced: Boolean,
    onBack: () -> Unit,
    onOpenPerformance: () -> Unit,
    onOpenGraphs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = rememberThreeDStatsMotion(ui, reduced)
    val pulse = motion.pulse
    val phase = motion.phase
    val load = motion.load
    val ram = motion.ram
    val hz = motion.hz

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            ThreeDStatsConfig.backgroundTop,
                            ThreeDStatsConfig.backgroundBottom,
                        ),
                        startY = 0f,
                        endY = size.height,
                    ),
                )
                // One faint red glow behind the instrument panel. It is the only background light,
                // and it sits where the reference puts it: behind the top row.
                val centre = Offset(size.width * 0.5f, size.height * 0.26f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ThreeDStatsConfig.neon.copy(alpha = 0.13f),
                            ThreeDStatsConfig.neon.copy(alpha = 0.045f),
                            Color.Transparent,
                        ),
                        center = centre,
                        radius = size.maxDimension * 0.62f,
                    ),
                    radius = size.maxDimension * 0.62f,
                    center = centre,
                )
            },
    ) {
        val wide = maxWidth >= 700.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            ThreeDHeader(
                pulse = pulse,
                reduced = reduced,
                onBack = onBack,
            )
            Spacer(Modifier.height(14.dp))
            ThreeDTabs(
                onOpenPerformance = onOpenPerformance,
                onOpenGraphs = onOpenGraphs,
            )
            Spacer(Modifier.height(14.dp))

            ThreeDStatsModuleGrid(
                ui = ui,
                reduced = reduced,
                pulse = pulse,
                phase = phase,
                load = load,
                ram = ram,
                hz = hz,
                wide = wide,
            )

            if (ui.cpu.cores.isEmpty() && !ui.hasSample) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Waiting for the first sample from the performance monitor.",
                    color = ThreeDStatsConfig.textLabel,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(ScreenBottomPadding))
        }
    }
}

/**
 * The five modules in the brief's phone and wide arrangements.
 *
 * Shared by the full-screen 3D Stats layout and Home's Live performance section, so a change to the
 * instrument panel cannot make the two disagree about what the device is doing.
 */
@Composable
internal fun ThreeDStatsModuleGrid(
    ui: ThreeDStatsUi,
    reduced: Boolean,
    pulse: Float,
    phase: Float,
    load: Float,
    ram: Float,
    hz: Float,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (wide) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(330.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CpuModule(
                    ui = ui.cpu,
                    animatedLoadPercent = ui.cpu.totalLoadPercent?.let { load },
                    pulse = pulse,
                    reduced = reduced,
                    modifier = Modifier.weight(0.46f).fillMaxHeight(),
                )
                RamModule(
                    ui = ui.ram,
                    animatedFraction = ram,
                    pulse = pulse,
                    reduced = reduced,
                    modifier = Modifier.weight(0.27f).fillMaxHeight(),
                )
                BatteryModule(
                    ui = ui.battery,
                    pulse = pulse,
                    reduced = reduced,
                    modifier = Modifier.weight(0.27f).fillMaxHeight(),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ThermoModule(
                    ui = ui.thermal,
                    pulse = pulse,
                    reduced = reduced,
                    modifier = Modifier.weight(0.36f).fillMaxHeight(),
                )
                RefreshModule(
                    ui = ui.refresh,
                    animatedHz = ui.refresh.currentHz?.let { hz },
                    phase = phase,
                    pulse = pulse,
                    reduced = reduced,
                    modifier = Modifier.weight(0.64f).fillMaxHeight(),
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(350.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CpuModule(
                    ui = ui.cpu,
                    animatedLoadPercent = ui.cpu.totalLoadPercent?.let { load },
                    pulse = pulse,
                    reduced = reduced,
                    modifier = Modifier.weight(0.58f).fillMaxHeight(),
                )
                RamModule(
                    ui = ui.ram,
                    animatedFraction = ram,
                    pulse = pulse,
                    reduced = reduced,
                    modifier = Modifier.weight(0.42f).fillMaxHeight(),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BatteryModule(
                    ui = ui.battery,
                    pulse = pulse,
                    reduced = reduced,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                ThermoModule(
                    ui = ui.thermal,
                    pulse = pulse,
                    reduced = reduced,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                RefreshModule(
                    ui = ui.refresh,
                    animatedHz = ui.refresh.currentHz?.let { hz },
                    phase = phase,
                    pulse = pulse,
                    reduced = reduced,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

/** The pulse, wave phase and spring-animated values every module reads. */
private data class ThreeDStatsMotion(
    val pulse: Float,
    val phase: Float,
    val load: Float,
    val ram: Float,
    val hz: Float,
)

@Composable
private fun rememberThreeDStatsMotion(ui: ThreeDStatsUi, reduced: Boolean): ThreeDStatsMotion {
    // With reduced effects the infinite transitions are never created, rather than created and
    // multiplied by zero: a low-RAM device should not keep drawing frames for an invisible pulse.
    val pulse: Float
    val phase: Float
    if (reduced) {
        pulse = 0f
        phase = 0f
    } else {
        val transition = rememberInfiniteTransition(label = "threeD")
        val pulseRaw by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1800, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pulse",
        )
        val phaseRaw by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phase",
        )
        pulse = pulseRaw
        phase = phaseRaw
    }

    val load by animateFloatAsState(
        targetValue = ui.cpu.totalLoadPercent ?: 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "cpuLoad",
    )
    val ram by animateFloatAsState(
        targetValue = ui.ram.usedFraction,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "ramUsed",
    )
    val hz by animateFloatAsState(
        targetValue = ui.refresh.currentHz ?: 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "refreshHz",
    )

    return ThreeDStatsMotion(pulse, phase, load, ram, hz)
}

/**
 * The same module grid as a standalone Home section.
 *
 * Home supplies the monitor snapshot it is already collecting and the [show3DHomeStats] switch; this
 * composable creates no sampler of its own. When the switch is off Home keeps its flat tiles, so the
 * existing setting remains the way to turn the instruments off.
 */
@Composable
fun ThreeDStatsInline(
    snapshot: PerformanceSnapshot?,
    reduced: Boolean,
    modifier: Modifier = Modifier,
) {
    val ui = remember(snapshot, reduced) { threeDStatsOf(snapshot, reduced) }
    val motion = rememberThreeDStatsMotion(ui, reduced)
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        ThreeDStatsModuleGrid(
            ui = ui,
            reduced = reduced,
            pulse = motion.pulse,
            phase = motion.phase,
            load = motion.load,
            ram = motion.ram,
            hz = motion.hz,
            wide = maxWidth >= 700.dp,
        )
    }
}

@Composable
private fun ThreeDHeader(
    pulse: Float,
    reduced: Boolean,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HexBackButton(reduced = reduced, onBack = onBack)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "Game",
                    color = ThreeDStatsConfig.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.6).sp,
                )
                Text(
                    text = "Core",
                    color = ThreeDStatsConfig.neonBright,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.6).sp,
                )
            }
            Text(
                text = "3D STATS",
                color = ThreeDStatsConfig.textLabel,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 2.sp,
            )
        }
        LivePill(pulse = pulse, reduced = reduced)
    }
}

@Composable
private fun HexBackButton(reduced: Boolean, onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .semantics { contentDescription = "Back" }
            .clickable(onClick = onBack),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = min(size.width, size.height) * 0.47f
            val centre = Offset(size.width / 2f, size.height / 2f)
            val path = Path()
            for (index in 0..5) {
                val angle = Math.toRadians(60.0 * index - 30.0)
                val x = centre.x + radius * cos(angle).toFloat()
                val y = centre.y + radius * sin(angle).toFloat()
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, Color(0xFF121216))
            drawPath(
                path = path,
                color = ThreeDStatsConfig.neon.copy(alpha = 0.82f),
                style = Stroke(width = 1.4f),
            )
            if (!reduced) {
                drawPath(
                    path = path,
                    color = ThreeDStatsConfig.neon.copy(alpha = 0.16f),
                    style = Stroke(width = 5f),
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = null,
            tint = ThreeDStatsConfig.neonBright,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun LivePill(pulse: Float, reduced: Boolean) {
    val alpha = if (reduced) 0.9f else (0.55f + pulse * 0.45f).coerceIn(0f, 1f)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(ThreeDStatsConfig.metalDeep.copy(alpha = 0.92f))
            .border(
                width = 1.dp,
                color = ThreeDStatsConfig.green.copy(alpha = 0.35f),
                shape = RoundedCornerShape(50),
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(Modifier.size(7.dp)) {
            drawCircle(
                color = ThreeDStatsConfig.green.copy(alpha = 0.20f * alpha),
                radius = size.minDimension * 0.95f,
            )
            drawCircle(
                color = ThreeDStatsConfig.green.copy(alpha = alpha),
                radius = size.minDimension * 0.38f,
            )
        }
        Text(
            text = "LIVE",
            color = ThreeDStatsConfig.green,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp,
        )
    }
}

private val TabShape = GenericShape { size, _ ->
    val slant = size.height * 0.34f
    moveTo(slant, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width - slant, size.height)
    lineTo(0f, size.height)
    close()
}

@Composable
private fun ThreeDTabs(
    onOpenPerformance: () -> Unit,
    onOpenGraphs: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ThreeDTab(
            label = "3D Stats",
            active = true,
            onClick = {},
            modifier = Modifier.weight(1f),
        )
        ThreeDTab(
            label = "Performance",
            active = false,
            onClick = onOpenPerformance,
            modifier = Modifier.weight(1f),
        )
        ThreeDTab(
            label = "Graphs",
            active = false,
            onClick = onOpenGraphs,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ThreeDTab(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .height(36.dp)
            .clip(TabShape)
            .background(
                if (active) {
                    ThreeDStatsConfig.neon.copy(alpha = 0.20f)
                } else {
                    ThreeDStatsConfig.metalDark.copy(alpha = 0.72f)
                },
            )
            .border(
                width = 1.dp,
                color = if (active) {
                    ThreeDStatsConfig.neon.copy(alpha = 0.70f)
                } else {
                    ThreeDStatsConfig.metalHighlight.copy(alpha = 0.40f)
                },
                shape = TabShape,
            )
            .clickable(enabled = !active, onClick = onClick)
            .drawBehind {
                if (active) {
                    drawLine(
                        color = ThreeDStatsConfig.neonBright,
                        start = Offset(size.width * 0.16f, size.height - 2f),
                        end = Offset(size.width * 0.84f, size.height - 2f),
                        strokeWidth = 2.5f,
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // The label shrinks to the tab rather than ellipsising: at 200% font scale three tabs share
        // one phone width, and "Performance" cut to "Perfor…" is not a destination a user can read.
        val fitted = with(androidx.compose.ui.platform.LocalDensity.current) {
            (maxWidth.toPx() / (label.length.coerceAtLeast(1) * 0.62f)).toSp().value
        }
        Text(
            text = label,
            color = if (active) ThreeDStatsConfig.textPrimary else ThreeDStatsConfig.textLabel,
            fontSize = fitted.coerceIn(6f, 11f).sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
}

// ------------------------------------------------------------------------------------------------
// Previews. Fake values only: these exist to exercise the layout at the sizes and font scales the
// brief names, not to claim a device reading.

private fun previewCores(
    coreCount: Int,
    clusterSizes: List<Int>,
    loadPercent: Float?,
): Pair<CoreLayout, List<CoreTileStats>> {
    val tiers = when (clusterSizes.size) {
        0 -> emptyList()
        1 -> listOf(CoreTier.UNIFORM)
        2 -> listOf(CoreTier.PRIME, CoreTier.ECO)
        else -> listOf(CoreTier.PRIME, CoreTier.PERF, CoreTier.ECO)
    }
    var next = 0
    val clusters = clusterSizes.mapIndexed { index, size ->
        val cores = (next until next + size).toList()
        next += size
        CoreCluster(
            tier = tiers.getOrElse(index) { CoreTier.ECO },
            cores = cores,
            maxKHz = 2_800_000L - index * 600_000L,
        )
    }
    val layout = CoreLayout(clusters, isUniform = clusterSizes.size <= 1)
    val cores = (0 until coreCount).map { index ->
        CoreTileStats(
            index = index,
            tier = layout.tierOf(index),
            frequencyLabel = "1.8 GHz",
            loadFraction = loadPercent?.div(100f)?.coerceIn(0f, 1f),
            loadLabel = loadPercent?.let { "${it.toInt()}%" } ?: "N/A",
            source = if (loadPercent != null) CoreLoadSource.LOAD else CoreLoadSource.NONE,
            isOnline = true,
        )
    }
    return layout to cores
}

private fun previewUi(
    coreCount: Int = 8,
    clusterSizes: List<Int> = listOf(4, 4),
    loadPercent: Float? = 46f,
    ramUsedFraction: Float = 0.62f,
    ramTotalGb: Int = 8,
    levelPercent: Int? = 72,
    celsius: Float? = 38.4f,
    hz: Float? = 120f,
): ThreeDStatsUi {
    val (layout, cores) = previewCores(coreCount, clusterSizes, loadPercent)
    val totalBytes = ramTotalGb.toLong() * 1024L * 1024L * 1024L
    val usedBytes = (totalBytes * ramUsedFraction).toLong()
    return ThreeDStatsUi(
        cpu = CpuStats(
            coreCount = coreCount,
            totalLoadPercent = loadPercent,
            totalLoadLabel = loadPercent?.let { "${it.toInt()}%" } ?: "—",
            clusterSummary = if (clusterSizes.size <= 1) "$coreCount cores" else clusterSizes.joinToString("+"),
            cores = cores,
            layout = layout,
        ),
        ram = RamStats(
            usedFraction = ramUsedFraction,
            usedBytes = usedBytes,
            totalBytes = totalBytes,
            barCount = min(ramTotalGb, MAX_RAM_BARS),
            pairLabel = Formatters.memoryPair(usedBytes, totalBytes),
        ),
        battery = BatteryStats(
            levelPercent = levelPercent,
            isCharging = false,
            isFull = levelPercent == 100,
            statusLabel = when {
                levelPercent == null -> "Unknown"
                levelPercent == 100 -> "Full"
                else -> "Discharging"
            },
            temperatureDeciCelsius = 315,
        ),
        thermal = ThermalStats(
            celsius = celsius,
            deciCelsius = celsius?.times(10f)?.toInt(),
            sourceLabel = if (celsius != null) "CPU sensor" else "N/A",
            scaleMinCelsius = 20f,
            scaleMaxCelsius = 80f,
        ),
        refresh = RefreshStats(
            currentHz = hz,
            peakHz = 120f,
            isAdaptive = true,
            rateLabel = hz?.let { Formatters.hertz(it) } ?: "—",
            modeLabel = if (hz != null) "Adaptive" else "N/A",
        ),
        reducedEffects = false,
        hasSample = true,
    )
}

@Preview(name = "Phone 360dp", widthDp = 360, heightDp = 820, showBackground = true)
@Composable
private fun ThreeDStatsPhonePreview() {
    ThreeDStatsLayout(
        ui = previewUi(),
        reduced = false,
        onBack = {},
        onOpenPerformance = {},
        onOpenGraphs = {},
    )
}

@Preview(name = "Phone 200% font", widthDp = 360, heightDp = 820, fontScale = 2f, showBackground = true)
@Composable
private fun ThreeDStatsPhoneLargeFontPreview() {
    ThreeDStatsLayout(
        ui = previewUi(),
        reduced = false,
        onBack = {},
        onOpenPerformance = {},
        onOpenGraphs = {},
    )
}

@Preview(name = "Tablet 900dp", widthDp = 900, heightDp = 720, showBackground = true)
@Composable
private fun ThreeDStatsTabletPreview() {
    ThreeDStatsLayout(
        ui = previewUi(
            coreCount = 12,
            clusterSizes = listOf(4, 4, 4),
            ramTotalGb = 16,
            ramUsedFraction = 0.55f,
            hz = 144f,
        ),
        reduced = false,
        onBack = {},
        onOpenPerformance = {},
        onOpenGraphs = {},
    )
}

@Preview(name = "Foldable 700dp", widthDp = 700, heightDp = 800, showBackground = true)
@Composable
private fun ThreeDStatsFoldablePreview() {
    ThreeDStatsLayout(
        ui = previewUi(
            coreCount = 6,
            clusterSizes = listOf(2, 4),
            ramTotalGb = 3,
            ramUsedFraction = 0.81f,
            hz = 90f,
        ),
        reduced = true,
        onBack = {},
        onOpenPerformance = {},
        onOpenGraphs = {},
    )
}

@Preview(name = "Missing sensors", widthDp = 360, heightDp = 820, showBackground = true)
@Composable
private fun ThreeDStatsMissingSensorsPreview() {
    ThreeDStatsLayout(
        ui = previewUi(
            coreCount = 8,
            clusterSizes = listOf(4, 4),
            loadPercent = null,
            levelPercent = null,
            celsius = null,
            hz = null,
        ),
        reduced = false,
        onBack = {},
        onOpenPerformance = {},
        onOpenGraphs = {},
    )
}
