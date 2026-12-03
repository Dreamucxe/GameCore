package com.gamecore.ui.settings

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Dock
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gamecore.aimlab.engine.TargetPalette
import com.gamecore.core.common.Formatters
import com.gamecore.core.i18n.AppLanguage
import com.gamecore.core.i18n.LocalStrings
import com.gamecore.core.model.AccentChoice
import com.gamecore.core.model.AnimationsMode
import com.gamecore.core.model.AppSettings
import com.gamecore.core.model.RecordingQuality
import com.gamecore.core.model.StartupAnimationStyle
import com.gamecore.core.model.TextSizePreset
import com.gamecore.core.model.ThemeChoice
import com.gamecore.core.model.ThemePreset
import com.gamecore.core.model.appVersionLabel
import com.gamecore.core.model.customAccentLabel
import com.gamecore.core.model.scaleForPreset
import com.gamecore.core.model.textSizePreset
import com.gamecore.core.model.uiScaleLabel
import com.gamecore.ui.Destination
import com.gamecore.ui.components.ActionRow
import com.gamecore.ui.components.ChoiceRow
import com.gamecore.ui.components.ClickableCard
import com.gamecore.ui.components.ColourPicker
import com.gamecore.ui.components.ColourSwatches
import com.gamecore.ui.components.ConfirmDialog
import com.gamecore.ui.components.KeyValueRow
import com.gamecore.ui.components.LanguagePickerDialog
import com.gamecore.ui.components.LanguageSettingRow
import com.gamecore.ui.components.NavRow
import com.gamecore.ui.components.NoteBanner
import com.gamecore.ui.components.RowDivider
import com.gamecore.ui.components.ScreenBottomPadding
import com.gamecore.ui.components.ScreenHeader
import com.gamecore.ui.components.ScreenPadding
import com.gamecore.ui.components.SectionCard
import com.gamecore.ui.components.SectionLabel
import com.gamecore.ui.components.SliderRow
import com.gamecore.ui.components.StepperRow
import com.gamecore.ui.components.SwitchRow
import com.gamecore.ui.components.TextFieldRow
import com.gamecore.ui.components.Tone
import com.gamecore.ui.components.startIntentSafely
import com.gamecore.ui.theme.LocalAnimationsEnabled
import com.gamecore.ui.theme.MotionTokens
import com.gamecore.ui.theme.Spacing
import com.gamecore.ui.theme.StatLabelStyle

/**
 * §22's settings, in the order a user looks for them.
 *
 * Appearance first because it is the reason most people open this screen; the destructive things last,
 * behind confirmations, where nobody reaches them by accident. Everything in between writes through as it
 * is touched — there is no save button on this screen and no draft to lose.
 *
 * The rows that lead somewhere else ([Destination.Overlay], [Destination.Crosshair],
 * [Destination.Permissions], [Destination.Tools], [Destination.Shizuku]) are here rather than duplicated as
 * controls: a floating pill has a dozen settings of its own and a screen that shows a live preview of them,
 * and reproducing three of the twelve here would give two places to change one thing.
 *
 * Every section takes lambdas rather than the ViewModel, as the profile editor does. `onEdit` is the one
 * transform every switch and choice goes through; the sections that own a gesture or an action take the
 * specific callback for it.
 */
@Composable
fun SettingsScreen(
    onNavigate: (Destination) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val padded = Modifier.padding(horizontal = ScreenPadding)
    val strings = LocalStrings.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = ScreenBottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenHeader(title = strings.settingsTitle, subtitle = strings.settingsSubtitle) }

        state.message?.let { message ->
            item {
                NoteBanner(
                    text = message,
                    tone = Tone.Accent,
                    icon = Icons.Filled.Info,
                    modifier = padded,
                    action = { TextButton(onClick = viewModel::dismissMessage) { Text("OK") } },
                )
            }
        }

        if (state.isLoaded && !state.isPersisting) {
            item {
                NoteBanner(
                    text = NOT_PERSISTING,
                    tone = Tone.Warning,
                    icon = Icons.Filled.Shield,
                    modifier = padded,
                )
            }
        }

        // The screen opens on a control centre rather than on a form: the current look, its four
        // most-changed properties, and the theme packs that change all of them together. AppearanceCard
        // below keeps every individual control; this is the summary a returning user reads first.
        item {
            SettingsHero(
                state = state,
                onEdit = viewModel::update,
                modifier = padded,
            )
        }

        item {
            SectionLabel(
                text = "Shortcuts",
                subtitle = "The screens you open most often from Settings.",
                modifier = padded.padding(top = Spacing.xs),
            )
        }
        SETTINGS_SHORTCUTS.chunked(2).forEach { row ->
            item {
                Row(
                    modifier = padded
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    row.forEach { shortcut ->
                        SettingsShortcutTile(
                            shortcut = shortcut,
                            onClick = { onNavigate(shortcut.destination) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        item {
            SectionLabel(
                text = "Look & feel",
                subtitle = "Theme, type, icon and accessibility.",
                modifier = padded.padding(top = Spacing.xs),
            )
        }
        item {
            AppearanceCard(
                state = state,
                onEdit = viewModel::update,
                onImportWallpaper = viewModel::importWallpaper,
                onClearWallpaper = viewModel::clearWallpaper,
                onNavigate = onNavigate,
                modifier = padded,
            )
        }
        // Its own ViewModel: the icon is not an AppSettings field and is not in an export, so it does
        // not belong in the settings form. See AppIconCard.
        item { AppIconCard(modifier = padded) }
        item {
            DisplayTextCard(
                state = state,
                onScaleChange = viewModel::setUiScale,
                onScaleCommit = viewModel::commitScale,
                modifier = padded,
            )
        }
        item {
            AccessibilityCard(
                state = state,
                onEdit = viewModel::update,
                modifier = padded,
            )
        }

        item {
            SectionLabel(
                text = "Game behaviour",
                subtitle = "What happens when a game starts, and what draws over it.",
                modifier = padded.padding(top = Spacing.xs),
            )
        }
        item { BehaviorCard(state = state, onEdit = viewModel::update, modifier = padded) }
        item { OverlaysCard(state = state, onEdit = viewModel::update, onNavigate = onNavigate, modifier = padded) }
        item {
            GamesCard(
                state = state,
                onEdit = viewModel::update,
                onStepDetection = viewModel::stepDetectionInterval,
                onNavigate = onNavigate,
                modifier = padded,
            )
        }
        item {
            DetectionCard(
                state = state,
                onNavigate = onNavigate,
                modifier = padded,
            )
        }

        item {
            SectionLabel(
                text = "Monitoring",
                subtitle = "What is measured, how often, and where it goes.",
                modifier = padded.padding(top = Spacing.xs),
            )
        }
        item {
            MonitoringCard(
                state = state,
                onEdit = viewModel::update,
                onStepSample = viewModel::stepSampleInterval,
                onNavigate = onNavigate,
                modifier = padded,
            )
        }
        item {
            NetworkCard(
                state = state,
                onEdit = viewModel::update,
                onHostChange = viewModel::setLatencyHost,
                onHostCommit = viewModel::commitLatencyHost,
                onHostReset = viewModel::resetLatencyHost,
                modifier = padded,
            )
        }
        item {
            RecordingCard(
                state = state,
                onEdit = viewModel::update,
                onNavigate = onNavigate,
                modifier = padded,
            )
        }

        item {
            SectionLabel(
                text = "Access & data",
                subtitle = "Permissions, plugins, backups and the destructive controls.",
                modifier = padded.padding(top = Spacing.xs),
            )
        }
        item {
            AccessCard(
                hasGlassTheme = state.hasGlassTheme,
                onNavigate = onNavigate,
                modifier = padded,
            )
        }
        item {
            DataCard(
                state = state,
                onExport = viewModel::export,
                onDismissExport = viewModel::dismissExport,
                onClearHistory = viewModel::askClearHistory,
                onResetSettings = viewModel::askResetSettings,
                onSetRetention = viewModel::setRetentionDays,
                onNavigate = onNavigate,
                modifier = padded,
            )
        }

        item {
            SectionLabel(
                text = "About",
                subtitle = "Version, device and the way back to the release notes.",
                modifier = padded.padding(top = Spacing.xs),
            )
        }
        item { AboutCard(onNavigate = onNavigate, modifier = padded) }
    }

    if (state.pendingClearHistory) {
        ConfirmDialog(
            title = "Clear all history?",
            message = "Every recorded session and all of its samples are deleted. Your profiles, HUD " +
                "layouts and settings are not touched. This cannot be undone.",
            confirmLabel = "Delete everything",
            onConfirm = viewModel::confirmClearHistory,
            onDismiss = viewModel::cancelPending,
        )
    }

    if (state.pendingResetSettings) {
        ConfirmDialog(
            title = "Reset all settings?",
            message = "Appearance, intervals, the reference host and the recording quality go back to " +
                "their defaults. Recorded sessions, game profiles and HUD layouts are kept.",
            confirmLabel = "Reset",
            onConfirm = viewModel::confirmResetSettings,
            onDismiss = viewModel::cancelPending,
        )
    }
}

/**
 * Theme, accent, custom colour and density (§7).
 *
 * Dynamic colour appears only on Android 12 and later, where the platform actually has a wallpaper palette
 * to take. On Android 11 a switch for it would be a control that does nothing, which §32 does not allow, so
 * the row is replaced by a line saying the device has no such palette.
 *
 * The ninth swatch is the custom colour, in the same row as the eight rather than in a row of its own —
 * it is the same kind of thing, a colour one tap away, and the row is where a user looks to see which
 * colour is currently on. That also makes the swatch row the *only* place `useCustomAccent` is switched:
 * tapping one of the eight turns it off, tapping the ninth turns it on. A separate "use custom colour"
 * toggle would give one visible property two owners, and the two would be out of step the first time
 * somebody tapped a swatch while the toggle was off.
 */
@Composable
private fun ThemePresetRow(
    active: ThemePreset?,
    onSelect: (ThemePreset) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ThemePreset.entries.forEach { preset ->
            ThemePresetChip(
                preset = preset,
                selected = preset == active,
                onClick = { onSelect(preset) },
            )
        }
    }
}

/**
 * One named look: a miniature of its surface and accent, its name, and the one-line promise.
 *
 * The miniature is drawn from fixed preview literals rather than the current scheme, because its job is
 * to show what the preset looks like *instead* of the current theme. The swatch under the name is the
 * preset's real [AccentChoice] value, so the two cannot drift apart.
 */
@Composable
private fun ThemePresetChip(
    preset: ThemePreset,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = LocalAnimationsEnabled.current
    val duration = if (motion) MotionTokens.SHORT_MILLIS else 0
    val previewSurface = when (preset.theme) {
        ThemeChoice.LIGHT -> Color(0xFFF2F4F8)
        ThemeChoice.AMOLED -> Color.Black
        else -> Color(0xFF101318)
    }
    // A pack is a whole look, so selecting one is a bigger event than flipping a switch. The chip swells
    // and its fill warms while the check fades in, which makes the tap feel like the app changing clothes
    // rather than a radio button being ticked.
    val background by animateColorAsState(
        targetValue = if (selected) {
            scheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            scheme.surfaceVariant.copy(alpha = 0.35f)
        },
        animationSpec = tween(duration),
        label = "presetFill",
    )
    val borderColour by animateColorAsState(
        targetValue = if (selected) scheme.primary else scheme.outlineVariant,
        animationSpec = tween(duration),
        label = "presetBorder",
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.97f,
        animationSpec = if (motion) {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        } else {
            snap()
        },
        label = "presetScale",
    )
    val checkAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(duration),
        label = "presetCheck",
    )
    Surface(
        modifier = Modifier
            .width(104.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = "${preset.label}. ${preset.description}"
            },
        shape = MaterialTheme.shapes.medium,
        color = background,
        contentColor = scheme.onSurface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = borderColour,
        ),
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(previewSurface),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(0.58f)
                        .height(6.dp)
                        .background(Color(preset.accent.argb)),
                )
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = Color(preset.accent.argb),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(14.dp)
                        .graphicsLayer { alpha = checkAlpha },
                )
            }
            Spacer(modifier = Modifier.height(7.dp))
            Text(
                text = preset.label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
            Text(
                text = preset.description,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The control centre at the top of Settings: what the app is wearing right now, in one glance, and the
 * theme packs that change all of it together.
 *
 * This is deliberately not another settings card. The old screen began with a form row (language) and a
 * theme mode grid, which made the most visual decision in the app look like a database field. Here the
 * current theme, accent, text size and density are read as four figures, and the packs sit underneath
 * them as the one control that changes the whole surface. Every individual control still lives in
 * [AppearanceCard] below; nothing is removed from it except the duplicated pack row.
 */
@Composable
private fun SettingsHero(
    state: SettingsUiState,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val activePreset = ThemePreset.matching(state.settings)
    // The figures name what is painting the screen, in the order [GameCoreTheme] resolves it: Redline
    // ahead of wallpaper colours, wallpaper colours ahead of the swatch. Showing "Teal" while the app
    // is red-on-black, or while the accent is coming from the wallpaper, would be the one lie on a
    // screen built out of readings.
    val themeName = if (state.settings.redlineSkin) "Redline" else activePreset?.label ?: "Custom"
    val accentName = when {
        state.settings.redlineSkin -> "Redline"
        state.settings.useDynamicColour -> "Wallpaper"
        state.settings.useCustomAccent -> "Custom"
        else -> state.settings.accent.label
    }
    val density = if (state.settings.compactDensity) "Compact" else "Standard"

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = scheme.primaryContainer.copy(alpha = 0.24f),
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.35f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            scheme.primary.copy(alpha = 0.22f),
                            Color.Transparent,
                            scheme.secondary.copy(alpha = 0.10f),
                        ),
                    ),
                )
                .padding(16.dp),
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(MaterialTheme.shapes.large)
                            .background(scheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CONTROL CENTRE",
                            style = StatLabelStyle,
                            color = scheme.primary,
                        )
                        Text(
                            text = "Make GameCore yours",
                            style = MaterialTheme.typography.headlineSmall,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = "The look, the behaviour and the record — all from one place.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                // Four figures across a phone, two by two when the screen is narrow or the user has
                // asked for large text. Each figure is a label and a one-line value, so a quarter of a
                // 320 dp card is where "Standard" starts ellipsising into a word nobody can read.
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val twoRows = maxWidth < 360.dp || LocalDensity.current.fontScale >= 1.3f
                    val stats: @Composable RowScope.() -> Unit = {
                        HeroStat("THEME", themeName, Modifier.weight(1f))
                        HeroStat("ACCENT", accentName, Modifier.weight(1f))
                        HeroStat("TEXT", uiScaleLabel(state.uiScalePercent), Modifier.weight(1f))
                        HeroStat("DENSITY", density, Modifier.weight(1f))
                    }
                    if (twoRows) {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                HeroStat("THEME", themeName, Modifier.weight(1f))
                                HeroStat("ACCENT", accentName, Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                HeroStat("TEXT", uiScaleLabel(state.uiScalePercent), Modifier.weight(1f))
                                HeroStat("DENSITY", density, Modifier.weight(1f))
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) { stats() }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "THEME PACK",
                    style = StatLabelStyle,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(6.dp))
                ThemePresetRow(
                    active = activePreset,
                    onSelect = { preset -> onEdit { preset.applyTo(it) } },
                )
                if (activePreset == null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Custom appearance. A pack sets the mode and accent together, so the " +
                            "whole app changes at once.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** One figure in the hero. The value rolls when the theme, accent or scale changes. */
@Composable
private fun HeroStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val motion = LocalAnimationsEnabled.current
    val duration = if (motion) MotionTokens.SHORT_MILLIS else 0
    Column(modifier = modifier) {
        Text(
            text = label,
            style = StatLabelStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        AnimatedContent(
            targetState = value,
            transitionSpec = {
                (
                    fadeIn(tween(duration)) +
                        slideInVertically(tween(duration)) { height -> height / 3 }
                    ).togetherWith(
                    fadeOut(tween(duration)) +
                        slideOutVertically(tween(duration)) { height -> -height / 3 },
                )
            },
            label = "heroStat",
        ) { shown ->
            Text(
                text = shown,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The four destinations a settings screen is opened for most often. */
private data class SettingsShortcut(
    val label: String,
    val description: String,
    val icon: ImageVector,
    val destination: Destination,
)

private val SETTINGS_SHORTCUTS = listOf(
    SettingsShortcut(
        label = "Overlay & HUD",
        description = "The pill, crosshair and everything that draws over a game.",
        icon = Icons.Filled.Layers,
        destination = Destination.Overlay,
    ),
    SettingsShortcut(
        label = "Permissions",
        description = "Overlay access, usage access and the elevated shell.",
        icon = Icons.Filled.Shield,
        destination = Destination.Permissions,
    ),
    SettingsShortcut(
        label = "Plugins",
        description = "Install packages, switch themes and manage every grant.",
        icon = Icons.Filled.Extension,
        destination = Destination.Plugins,
    ),
    SettingsShortcut(
        label = "Tools",
        description = "The instruments and screens that have no tab of their own.",
        icon = Icons.Filled.Build,
        destination = Destination.Tools,
    ),
)

/**
 * One shortcut as a grid tile: an icon, a name and the reason to open it.
 *
 * It is a [ClickableCard], not a [NavRow], because these four are peers rather than a list of settings
 * — the same reason Home's tools are a rail. Each tile is a whole destination, so a tap anywhere on it
 * is the same action and the card carries the same spring press as every other surface.
 */
@Composable
private fun SettingsShortcutTile(
    shortcut: SettingsShortcut,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ClickableCard(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 112.dp),
        contentPadding = 12.dp,
        fillHeight = true,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = shortcut.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = shortcut.label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = shortcut.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AppearanceCard(
    state: SettingsUiState,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
    onImportWallpaper: (Uri) -> Unit,
    onClearWallpaper: () -> Unit,
    onNavigate: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickerOpen by remember { mutableStateOf(false) }
    var languageOpen by remember { mutableStateOf(false) }
    val strings = LocalStrings.current
    val custom = state.settings.customAccentArgb
    val motion = LocalAnimationsEnabled.current
    val duration = if (motion) MotionTokens.SHORT_MILLIS else 0

    // The picker hands back a URI GameCore can read for this call only, which is why the store decodes
    // and re-encodes the image rather than keeping the URI. No `ContentResolver` appears in this file.
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let(onImportWallpaper)
    }

    SectionCard(title = strings.settingsAppearance, icon = Icons.Filled.Tune, modifier = modifier) {
        LanguageSettingRow(
            selectedTag = state.settings.languageTag,
            onOpen = { languageOpen = true },
        )
        RowDivider()
        Text(
            text = "THEME",
            style = StatLabelStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // The library first, because it is the way most people will pick a theme: a grid of palettes
        // they can see beats three words ("Light", "Dark", "System") they have to imagine. The choice
        // row underneath still works exactly as before and is what the library replaces the selection
        // through, so the two controls cannot disagree about which theme is in force.
        NavRow(
            title = "Theme Library",
            onClick = { onNavigate(Destination.ThemeLibrary) },
            description = "Every theme bundled with GameCore, drawn in its own palette before you apply " +
                "it. Search by name, plugin, developer or font, and switch back to the house theme at " +
                "any time.",
            icon = Icons.Filled.GridView,
        )
        ChoiceRow(
            options = ThemeChoice.entries.toList(),
            selected = state.settings.theme,
            onSelect = { choice -> onEdit { it.copy(theme = choice) } },
            label = { it.label },
            perRow = 2,
        )
        RowDivider()
        Text(
            text = "ACCENT",
            style = StatLabelStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // The empty ninth swatch is drawn in the surface's own grey: it is a slot, not a colour anybody
        // chose, and filling it with a plausible hue would be a colour the user never picked being offered
        // back to them as if they had.
        val emptyCustom = MaterialTheme.colorScheme.surfaceVariant
        ColourSwatches(
            colours = AccentChoice.entries.map { Color(it.argb) } + (custom?.let { Color(it) } ?: emptyCustom),
            selected = if (state.settings.useCustomAccent && custom != null) {
                Color(custom)
            } else {
                Color(state.settings.accent.argb)
            },
            onSelect = { picked ->
                val choice = AccentChoice.entries.firstOrNull { Color(it.argb) == picked }
                when {
                    choice != null -> onEdit { it.copy(accent = choice, useCustomAccent = false) }
                    custom != null -> onEdit { it.copy(useCustomAccent = true) }
                    // Nothing mixed yet, so the ninth swatch has nothing to select. Opening the picker is
                    // what the tap was asking for anyway.
                    else -> pickerOpen = true
                }
            },
            perRow = 5,
        )
        NavRow(
            title = "Custom colour",
            onClick = { pickerOpen = !pickerOpen },
            icon = Icons.Filled.Palette,
            description = "Mix your own accent. It joins the swatches above as the ninth colour.",
            trailing = customAccentLabel(custom, state.settings.useCustomAccent),
        )
        AnimatedVisibility(
            visible = pickerOpen,
            enter = fadeIn(tween(duration)) + expandVertically(tween(duration)),
            exit = fadeOut(tween(duration)) + shrinkVertically(tween(duration)),
        ) {
            ColourPicker(
                initialArgb = custom ?: state.settings.accent.argb,
                // Picking is also choosing: a colour mixed and then not applied would leave the user
                // looking at an unchanged screen wondering which control they still had to find.
                onPick = { argb ->
                    onEdit { it.copy(customAccentArgb = argb, useCustomAccent = true) }
                    pickerOpen = false
                },
            )
        }
        if (state.settings.useDynamicColour) {
            Text(
                text = "The accent is coming from your wallpaper while dynamic colour is on.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        RowDivider()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SwitchRow(
                title = "Use wallpaper colours",
                checked = state.settings.useDynamicColour,
                onCheckedChange = { enabled -> onEdit { it.copy(useDynamicColour = enabled) } },
                description = "Takes the accent from Android's own palette instead of the swatches above.",
            )
        } else {
            KeyValueRow(label = "Wallpaper colours", value = "Android 12+", tone = Tone.Muted)
        }
        SwitchRow(
            title = "Compact density",
            checked = state.settings.compactDensity,
            onCheckedChange = { enabled -> onEdit { it.copy(compactDensity = enabled) } },
            description = "Tightens the space between rows. Tap targets keep their full size.",
        )
        SwitchRow(
            title = "Show GameCore stats on Home",
            checked = state.settings.showBuiltInHomeStats,
            onCheckedChange = { enabled -> onEdit { it.copy(showBuiltInHomeStats = enabled) } },
            description = "Hides the CPU, RAM, battery, temperature and refresh-rate tiles. Plugin " +
                "dashboard widgets stay visible, so a plugin that already shows these readings can be " +
                "the only Home dashboard.",
        )
        SwitchRow(
            title = "3D Home stat designs",
            checked = state.settings.show3DHomeStats,
            enabled = state.settings.showBuiltInHomeStats,
            onCheckedChange = { enabled -> onEdit { it.copy(show3DHomeStats = enabled) } },
            description = "Draws Home's CPU, RAM, battery, temperature and refresh-rate readings as the " +
                "full 3D instrument panel. Switch this off to restore the original rectangular cards " +
                "and flat icons.",
        )
        SwitchRow(
            title = "Reduced effects",
            checked = state.settings.reducedEffects,
            onCheckedChange = { enabled -> onEdit { it.copy(reducedEffects = enabled) } },
            description = "Keeps the 3D instrument shapes on Home and the 3D Stats screen but stops " +
                "their pulse, scrolling wave and glow. Low-RAM devices switch this on automatically.",
        )
        RowDivider()
        SwitchRow(
            title = "Redline skin",
            checked = state.settings.redlineSkin,
            onCheckedChange = { enabled -> onEdit { it.copy(redlineSkin = enabled) } },
            description = "A red-on-black RedMagic-style look: cut-corner cards, the pinwheel mark and " +
                "a restyled home banner. Always dark. A selected plugin theme overrides it.",
        )
        RowDivider()
        // "Background image", not "wallpaper": the row above already says "wallpaper colours", and that
        // one means *Android's* wallpaper, not GameCore's. Two controls in one card both called
        // wallpaper, meaning different things, is a question a user should never have to stop and ask.
        Text(
            text = "BACKGROUND IMAGE",
            style = StatLabelStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.settings.wallpaperPath == null) {
            Text(
                text = "Draws an image of your own behind the app. It is copied into GameCore's own " +
                    "storage and shrunk to fit your screen, so the original file is never held open.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ActionRow {
                TextButton(onClick = { imagePicker.launch("image/*") }) { Text("Choose image") }
            }
        } else {
            SwitchRow(
                title = "Show background image",
                checked = state.settings.useWallpaper,
                onCheckedChange = { enabled -> onEdit { it.copy(useWallpaper = enabled) } },
                description = "Keeps the image but lets you switch back to the flat background.",
            )
            SliderRow(
                title = "Dim",
                value = state.settings.wallpaperScrimPercent,
                range = AppSettings.MIN_WALLPAPER_SCRIM..AppSettings.MAX_WALLPAPER_SCRIM,
                onValueChange = { percent -> onEdit { it.copy(wallpaperScrimPercent = percent) } },
                valueLabel = "${state.settings.wallpaperScrimPercent}%",
                description = "How much of the theme's background covers the image. It stops at " +
                    "${AppSettings.MIN_WALLPAPER_SCRIM}% because text has to stay readable on top of it.",
            )
            ActionRow {
                TextButton(onClick = { imagePicker.launch("image/*") }) { Text("Replace") }
                TextButton(onClick = onClearWallpaper) { Text("Remove") }
            }
        }
    }

    if (languageOpen) {
        LanguagePickerDialog(
            selectedTag = state.settings.languageTag,
            onSelect = { language ->
                onEdit { it.copy(languageTag = language.tag) }
                languageOpen = false
            },
            onDismiss = { languageOpen = false },
        )
    }
}

/**
 * Font scale and the text-size presets — one stored multiplier, two ways to move it (§7).
 *
 * The presets are *derived* from [SettingsUiState.uiScalePercent] by [textSizePreset] rather than stored
 * alongside it, which is what keeps them in sync: there is one number, so there is nothing to drift. Drag
 * the slider to 90% and "Small" lights up; tap "Large" and the slider moves to 115%. A value between the
 * stops is named [TextSizePreset.CUSTOM] rather than rounded to the nearest preset, because a user who
 * deliberately chose 122% has not asked for 115%.
 *
 * "Custom" is shown but inert — tapping it stores nothing ([scaleForPreset] returns the current value). It
 * is there because the row has to be able to *report* that state, and a preset row that silently lit
 * nothing at 122% would read as the screen having lost track of the setting.
 */
@Composable
private fun DisplayTextCard(
    state: SettingsUiState,
    onScaleChange: (Int) -> Unit,
    onScaleCommit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val preset = textSizePreset(state.uiScalePercent)

    SectionCard(title = LocalStrings.current.settingsDisplayText, icon = Icons.Filled.FormatSize, modifier = modifier) {
        SliderRow(
            title = "Font scale",
            value = state.uiScalePercent,
            range = AppSettings.MIN_UI_SCALE..AppSettings.MAX_UI_SCALE,
            onValueChange = onScaleChange,
            valueLabel = uiScaleLabel(state.uiScalePercent),
            description = "Multiplies Android's own font size setting inside GameCore. It does not " +
                "change anything outside this app.",
            onValueChangeFinished = onScaleCommit,
        )
        Text(
            text = "TEXT SIZE",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChoiceRow(
            options = TextSizePreset.entries.toList(),
            selected = preset,
            onSelect = { chosen ->
                val next = scaleForPreset(chosen, state.uiScalePercent)
                if (next != state.uiScalePercent) {
                    onScaleChange(next)
                    onScaleCommit()
                }
            },
            label = { it.label },
            perRow = 4,
        )
        if (preset == TextSizePreset.CUSTOM) {
            Text(
                text = "The slider is between the presets, at ${uiScaleLabel(state.uiScalePercent)}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Accessibility options that are about how Aim Lab looks and how the interface receives a touch.
 *
 * The palette is a dropdown rather than a row of swatches: the enum carries five named palettes and the
 * label is the decision ("Deuteranopia"), not a colour chip the user has to decode. Left-handed and the
 * larger-target switch each say only what they do — the note under them repeats the three limits once, so
 * no switch here can be read as changing anything outside its own sentence.
 */
@Composable
private fun AccessibilityCard(
    state: SettingsUiState,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(
        title = LocalStrings.current.settingsAccessibility,
        icon = Icons.Filled.Accessibility,
        subtitle = "Colour, handedness and touch-target size",
        modifier = modifier,
    ) {
        DropdownRow(
            title = "Target palette",
            description = "The colours Aim Lab targets draw in. The rest of the app keeps the theme's " +
                "colours.",
            value = state.settings.targetPalette.label,
            options = TargetPalette.entries.toList(),
            label = { it.label },
            onSelect = { palette -> onEdit { it.copy(targetPalette = palette) } },
        )
        RowDivider()
        SwitchRow(
            title = "Left-handed layout",
            checked = state.settings.leftHandedLayout,
            onCheckedChange = { enabled -> onEdit { it.copy(leftHandedLayout = enabled) } },
            description = "Mirrors the on-screen Aim Lab controls left to right at draw time. The saved " +
                "layout is not modified, so switching back is instant.",
        )
        SwitchRow(
            title = "Larger touch targets",
            checked = state.settings.largerTouchTargets,
            onCheckedChange = { enabled -> onEdit { it.copy(largerTouchTargets = enabled) } },
            description = "Raises the minimum height of navigation rows, settings switches and overlay " +
                "panel chips.",
        )
        Text(
            text = "The palette affects Aim Lab targets only; left-handed mirrors Aim Lab's on-screen " +
                "controls; larger touch targets change row height only. None of the three changes the " +
                "app's text size or spacing.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Motion and haptics (§7).
 *
 * Animations defaults to [AnimationsMode.SYSTEM] and the description says what that means, because
 * "Follow system" on its own does not tell a user which system setting is being followed — and the one
 * being followed here is an accessibility setting some people have deliberately turned all the way down.
 */
@Composable
private fun BehaviorCard(
    state: SettingsUiState,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(title = LocalStrings.current.settingsBehavior, icon = Icons.Filled.Animation, modifier = modifier) {
        Text(
            text = "ANIMATIONS",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChoiceRow(
            options = AnimationsMode.entries.toList(),
            selected = state.settings.animations,
            onSelect = { mode -> onEdit { it.copy(animations = mode) } },
            label = { it.label },
            perRow = 3,
        )
        Text(
            text = "Following the system uses Android's animation scale, so motion turned down for " +
                "accessibility stays turned down here.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RowDivider()
        Text(
            text = "STARTUP",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChoiceRow(
            options = StartupAnimationStyle.entries.toList(),
            selected = state.settings.startupAnimation,
            onSelect = { style -> onEdit { it.copy(startupAnimation = style) } },
            label = { it.label },
            perRow = 4,
        )
        Text(
            text = "A full-screen mark covers the first frames while plugins and the saved theme " +
                "load, so Home never flashes a half-applied layout. The chosen look turns static " +
                "when animations are off; Off removes the cover itself.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RowDivider()
        SwitchRow(
            title = "Haptics",
            checked = state.settings.hapticsEnabled,
            onCheckedChange = { enabled -> onEdit { it.copy(hapticsEnabled = enabled) } },
            description = "A short vibration on the floating button and on destructive actions.",
        )
    }
}

/**
 * The three overlays, each behind a link to the screen that owns it.
 *
 * None of them is reproduced as a control here. The pill alone has a dozen settings and a screen that shows
 * a live preview of them, and putting three of the twelve on this card would give the user two places to
 * change one thing and no way to tell which one won.
 */
@Composable
private fun OverlaysCard(
    state: SettingsUiState,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
    onNavigate: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(
        title = LocalStrings.current.settingsOverlays,
        icon = Icons.Filled.Layers,
        subtitle = "Each has its own screen, with a live preview",
        modifier = modifier,
    ) {
        NavRow(
            title = "Floating button and performance pill",
            onClick = { onNavigate(Destination.Overlay) },
            description = "Position, size, opacity, corner radius, update interval and which readings the " +
                "pill shows.",
            icon = Icons.Filled.TouchApp,
        )
        // Shown only while customisation is on, which is what [AppSettings.dockCustomizationEnabled] means by
        // "the customisation screen is hidden from Settings": with the flag off the dock draws its shipped
        // arrangement and there is nothing here to arrange. The screen itself still handles being open with
        // the flag off — a backup restore can flip it under the user — but the ordinary way in is this row.
        if (state.settings.dockCustomizationEnabled) {
            NavRow(
                title = "Dock controls",
                onClick = { onNavigate(Destination.DockCustomization) },
                description = "Choose which toggles and quick actions the floating dock offers, the order " +
                    "they sit in, and reset either half on its own.",
                icon = Icons.Filled.Dock,
            )
        }
        NavRow(
            title = "Crosshair",
            onClick = { onNavigate(Destination.Crosshair) },
            description = "Design, size, colour, thickness, rotation and where it sits.",
            icon = Icons.Filled.CenterFocusStrong,
        )
        NavRow(
            title = "Scout magnifier",
            onClick = { onNavigate(Destination.Scout) },
            description = "A centre pixel-zoom pane that magnifies the middle of the screen. It draws the " +
                "shared screen feed and reads no other player's state.",
            icon = Icons.Filled.ZoomIn,
        )
        NavRow(
            title = "Hunt colour grade",
            onClick = { onNavigate(Destination.Hunt) },
            description = "A full-screen colour filter — Movie, Instrument, Film or Sketch — to make " +
                "shapes easier to pick out.",
            icon = Icons.Filled.Palette,
        )
        NavRow(
            title = "High-sensitivity Wheels",
            onClick = { onNavigate(Destination.Wheels) },
            description = "A real Shizuku-injected virtual joystick with amplified movement, profiles, " +
                "per-game bindings, calibration and an emergency floating button.",
            icon = Icons.Filled.Speed,
        )
        NavRow(
            title = "HUD layouts",
            onClick = { onNavigate(Destination.Hud) },
            description = "Drag the readouts where you want them, then pick a layout per game.",
            icon = Icons.Filled.GridView,
            trailing = Formatters.count(state.layoutCount, "layout"),
        )
        RowDivider()
        SwitchRow(
            title = "Advanced HUD",
            checked = state.settings.advancedHudEnabled,
            onCheckedChange = { v -> onEdit { it.copy(advancedHudEnabled = v) } },
            description = "Adds the extra readouts this release brings to the HUD — a GPU-usage figure " +
                "among the stats, and a value-only compact layout that drops each widget's label and " +
                "background plate. Off keeps the HUD to its standard readings and full labels; layouts " +
                "you have already built are untouched.",
        )
        SwitchRow(
            title = "Custom modules",
            checked = state.settings.customModulesEnabled,
            onCheckedChange = { v -> onEdit { it.copy(customModulesEnabled = v) } },
            description = "Turns the custom modules feature on or off. Anything you have already built is " +
                "kept either way, so switching it off and on again loses nothing.",
        )
        SwitchRow(
            title = "Dock customisation",
            checked = state.settings.dockCustomizationEnabled,
            onCheckedChange = { v -> onEdit { it.copy(dockCustomizationEnabled = v) } },
            description = "Lets you rearrange the floating dock — which controls it carries and in what " +
                "order — from the Dock controls screen above. Off makes the dock draw the arrangement it " +
                "shipped with; the one you built is kept, not cleared, and comes back when you switch this " +
                "on again.",
        )
        SwitchRow(
            title = "Quick actions on the dock",
            checked = state.settings.quickActionsEnabled,
            onCheckedChange = { v -> onEdit { it.copy(quickActionsEnabled = v) } },
            description = "Adds the one-tap action chips — next refresh rate, open a stats screen, place a " +
                "trigger point — to the dock panel beside its toggles. Off draws the toggles alone and no " +
                "chips at all; the actions are routed to features you already have, never new behaviour.",
        )
    }
}

/**
 * Detection, and what happens when a game is detected.
 *
 * The switch is worded as a preference and not as a capability: turning it on does not grant usage access,
 * and a settings screen that implies otherwise is how an app ends up promising behaviour the device will
 * refuse. The description says where the grant lives.
 *
 * The never-close list is last and is a row rather than a switch, because it is the one thing on this card
 * with no effect of its own — it only narrows what the per-game "free RAM on launch" switch is allowed to
 * do. It lives here, next to the profiles it constrains, rather than under Access: nothing about it is a
 * permission, and its count reads as "none" rather than "0 apps" so an empty list does not look broken.
 *
 * The Aim Lab switch sits last, on its own, because it is the only control here that turns a whole section
 * of GameCore off rather than changing how one works. Its description says what off actually does — the
 * section's screens stop being registered as destinations rather than being hidden behind a greyed-out
 * entry — and says that nothing recorded in Aim Lab is deleted, because a master switch that quietly threw
 * a user's scores away would be the worst possible reading of it.
 */
@Composable
private fun GamesCard(
    state: SettingsUiState,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
    onStepDetection: (Int) -> Unit,
    onNavigate: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(title = LocalStrings.current.settingsGames, icon = Icons.Filled.SportsEsports, modifier = modifier) {
        NavRow(
            title = "Game profiles",
            onClick = { onNavigate(Destination.Games) },
            description = "What GameCore changes when each game starts, and puts back when it stops.",
            icon = Icons.Filled.SportsEsports,
            trailing = Formatters.count(state.profileCount, "profile"),
        )
        RowDivider()
        NavRow(
            title = "Performance Intelligence",
            onClick = { onNavigate(Destination.Intelligence) },
            description = "Choose a goal, inspect recommendations, run real captures and manage local learning.",
            icon = Icons.Filled.Insights,
        )
        RowDivider()
        SwitchRow(
            title = "Apply profiles automatically",
            checked = state.settings.autoApplyProfiles,
            onCheckedChange = { enabled -> onEdit { it.copy(autoApplyProfiles = enabled) } },
            description = "Needs usage access, which the permissions screen grants. With this off, a " +
                "profile applies only when you start it yourself.",
        )
        SwitchRow(
            title = "Keep the screen on in a game",
            checked = state.settings.keepScreenOnInGame,
            onCheckedChange = { enabled -> onEdit { it.copy(keepScreenOnInGame = enabled) } },
            description = "Holds the display awake while a game with a profile is in front.",
        )
        SwitchRow(
            title = "Explain resolution override before first use",
            checked = state.settings.showResolutionOverrideNotice,
            onCheckedChange = { enabled -> onEdit { it.copy(showResolutionOverrideNotice = enabled) } },
            description = "Shows a one-time note the first time you lower a game's resolution — what the " +
                "change does at the system level, and that it is not a guaranteed frame-rate win. GameCore " +
                "stops showing it once you continue past it; turn this back on to see it again.",
        )
        SwitchRow(
            title = "Explain config editing before first use",
            checked = state.settings.showConfigEditNotice,
            onCheckedChange = { enabled -> onEdit { it.copy(showConfigEditNotice = enabled) } },
            description = "Shows a one-time note the first time you edit a game's config files — that a bad " +
                "edit can corrupt a save, and that GameCore keeps an untouched original you can restore. " +
                "It keeps appearing until you tick \"Don't show this again\" in the note itself; turn this " +
                "back on to see it again.",
        )
        SwitchRow(
            title = "Explain Instant Replay before first use",
            checked = state.settings.showInstantReplayNotice,
            onCheckedChange = { enabled -> onEdit { it.copy(showInstantReplayNotice = enabled) } },
            description = "Shows a one-time note the first time you switch Instant Replay on for a game — " +
                "that it keeps a rolling window of video in a private cache while you play, records no " +
                "audio, and only writes a file when you save a clip. GameCore stops showing it once you " +
                "continue past it; turn this back on to see it again.",
        )
        StepperRow(
            title = "Check what is in front every",
            valueLabel = "${state.detectionSeconds}s",
            onStep = onStepDetection,
            description = "Longer costs less battery and notices a launch later. Two seconds is enough — " +
                "the game is still loading.",
            canDecrease = state.detectionSeconds > DETECTION_SECONDS_RANGE.first,
            canIncrease = state.detectionSeconds < DETECTION_SECONDS_RANGE.last,
        )
        RowDivider()
        NavRow(
            title = "Never close these apps",
            onClick = { onNavigate(Destination.NeverClose) },
            description = "Kept running when a profile frees memory on launch, on top of everything " +
                "GameCore already leaves alone.",
            icon = Icons.Filled.Memory,
            trailing = if (state.settings.neverKillPackages.isEmpty()) {
                "None"
            } else {
                Formatters.count(state.settings.neverKillPackages.size, "app")
            },
        )
        NavRow(
            title = "Game storage",
            onClick = { onNavigate(Destination.GameStorage) },
            description = "What each game is holding in cache, and clearing the part of it that is safe " +
                "to delete. Saves are never touched.",
            icon = Icons.Filled.CleaningServices,
        )
        RowDivider()
        NavRow(
            title = "Quick trigger",
            onClick = { onNavigate(Destination.QuickTrigger) },
            description = "A shortcut that opens the GameCore panel — a volume double-tap, a shake, or a " +
                "Quick Settings tile, each with what it actually needs.",
            icon = Icons.Filled.Bolt,
        )
        RowDivider()
        SwitchRow(
            title = "Aim Lab",
            checked = state.settings.aimLabEnabled,
            onCheckedChange = { enabled -> onEdit { it.copy(aimLabEnabled = enabled) } },
            description = "Off turns the whole feature off: its screens leave the app's navigation rather " +
                "than being hidden, so nothing in the section is reachable. Aim Lab data you have already " +
                "saved is kept either way.",
        )
    }
}

/**
 * Detection's two lists, reported here and edited on the Games screen.
 *
 * The count and the pin are facts about the same device-wide settings [GamesCard] already links to, but
 * they are not reproduced as controls: the exclusion list is toggled row by row on Games, and the pin is
 * a dropdown of installed profiles there. A second editor in Settings would be a second place to change
 * one thing, so this card says what is set and sends the user to the screen that owns it.
 */
@Composable
private fun DetectionCard(
    state: SettingsUiState,
    onNavigate: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val excluded = state.detectionExcludedCount
    SectionCard(
        title = LocalStrings.current.settingsDetection,
        icon = Icons.Filled.Visibility,
        subtitle = "Which apps GameCore may treat as a game",
        modifier = modifier,
    ) {
        KeyValueRow(
            label = "Excluded packages",
            value = if (excluded == 0) "None" else Formatters.count(excluded, "app"),
            tone = if (excluded == 0) Tone.Muted else Tone.Neutral,
        )
        NavRow(
            title = "Manage exclusions",
            onClick = { onNavigate(Destination.Games) },
            description = "Choose which apps never trigger a profile, and which profile stays pinned when " +
                "the app in front changes.",
            icon = Icons.Filled.SportsEsports,
            trailing = "Manage",
        )
        KeyValueRow(
            label = "Pinned profile",
            value = state.pinnedProfile ?: "None",
            tone = if (state.pinnedProfile == null) Tone.Muted else Tone.Neutral,
        )
        Text(
            text = "The Games screen owns both editors: the per-app exclusions and the pinned profile. " +
                "Nothing here changes detection on its own.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * What gets measured, how often, and at whose expense.
 *
 * "Keep measuring in the background" is the one switch on this screen that costs battery on its own, and it
 * says so rather than being buried: it holds a foreground service open for no reason other than keeping the
 * sample loop alive. The thermal row says what GameCore does with a temperature and what it will never do
 * with one, because §24 rules out the thing users expect a "gaming app" to offer here.
 */
@Composable
private fun MonitoringCard(
    state: SettingsUiState,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
    onStepSample: (Int) -> Unit,
    onNavigate: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(title = LocalStrings.current.settingsMonitoring, icon = Icons.Filled.Insights, modifier = modifier) {
        SwitchRow(
            title = "Record sessions",
            checked = state.settings.trackSessions,
            onCheckedChange = { enabled -> onEdit { it.copy(trackSessions = enabled) } },
            description = "One row per game session, with the readings that were actually taken while it ran.",
        )
        SwitchRow(
            title = "Ask before discarding a short session",
            checked = state.settings.confirmBeforeDiscard,
            onCheckedChange = { enabled -> onEdit { it.copy(confirmBeforeDiscard = enabled) } },
            description = "A session under a minute is more often a mis-tap on an icon than a game.",
            enabled = state.settings.trackSessions,
        )
        StepperRow(
            title = "Take a reading every",
            valueLabel = "${state.sampleSeconds}s",
            onStep = onStepSample,
            description = "CPU, memory, temperature, refresh rate and latency, for as long as something " +
                "is reading them.",
            canDecrease = state.sampleSeconds > SAMPLE_SECONDS_RANGE.first,
            canIncrease = state.sampleSeconds < SAMPLE_SECONDS_RANGE.last,
        )
        RowDivider()
        SwitchRow(
            title = "Keep measuring in the background",
            checked = state.settings.backgroundMonitoring,
            onCheckedChange = { enabled -> onEdit { it.copy(backgroundMonitoring = enabled) } },
            description = "Holds a foreground service open with no session running and no overlay on " +
                "screen. This is the one setting here that costs battery by itself.",
        )
        SwitchRow(
            title = "Warn when the device gets hot",
            checked = state.settings.showThermalWarnings,
            onCheckedChange = { enabled -> onEdit { it.copy(showThermalWarnings = enabled) } },
            description = "GameCore reports the temperature Android gives it. It never changes a thermal " +
                "limit — no app can do that safely.",
        )
        SwitchRow(
            title = "Use the elevated shell for readings",
            checked = state.settings.allowElevatedReads,
            onCheckedChange = { enabled -> onEdit { it.copy(allowElevatedReads = enabled) } },
            description = "When Shizuku is connected, lets GameCore read the figures Android will not give " +
                "an ordinary app. Turning this off does not disconnect Shizuku.",
        )
        RowDivider()
        SwitchRow(
            title = "Screen extraction",
            checked = state.settings.screenExtractionEnabled,
            onCheckedChange = { enabled -> onEdit { it.copy(screenExtractionEnabled = enabled) } },
            description = "Turns on Screen Extraction, which reads the shared screen feed to lift text and " +
                "shapes off the frame. Off hides it from navigation and asks for no projection, so nothing " +
                "is captured — a preference, not a claim that this device can hold one.",
        )
        SwitchRow(
            title = "Touch sampling monitor",
            checked = state.settings.touchSamplingEnabled,
            onCheckedChange = { enabled -> onEdit { it.copy(touchSamplingEnabled = enabled) } },
            description = "Turns on the Touch Sampling Monitor, which reads only the touches this app can " +
                "legitimately see and reports how fast they arrive. Off hides it and attaches no capture " +
                "pad, so no pointer stream is read. It never claims the panel's true sampling rate.",
        )
        SwitchRow(
            title = "Volume-button point trigger",
            checked = state.settings.volumePointTriggerEnabled,
            onCheckedChange = { enabled -> onEdit { it.copy(volumePointTriggerEnabled = enabled) } },
            description = "Lets the volume buttons fire a point tap while a game with a trigger set is in " +
                "front. Off leaves the volume keys alone, so normal volume control is untouched. It needs " +
                "the accessibility service and Shizuku to actually inject a tap.",
        )
        NavRow(
            title = "Live performance",
            onClick = { onNavigate(Destination.Performance) },
            description = "The graphs, and where each reading is actually measured from.",
            icon = Icons.Filled.Insights,
        )
        RowDivider()
        NavRow(
            title = "Display recovery",
            onClick = { onNavigate(Destination.Recovery) },
            description = "When a game has stretched the display and the screen is hard to read: " +
                "confirm the change or put the display's own size back. Also where to go if a " +
                "display change was left unconfirmed.",
            icon = Icons.Filled.PhoneAndroid,
        )
    }
}

/**
 * The one measurement that sends packets, and the host it sends them to.
 *
 * The host is applied on a button rather than per keystroke: "1.1.1." is a state every valid address passes
 * through, and a field that rejects it mid-word cannot be typed into. The description says outright that
 * this is not the game's own server, because a number labelled "ping" next to a game is read as the ping in
 * that match, and GameCore has no way to know which server the game is talking to.
 */
@Composable
private fun NetworkCard(
    state: SettingsUiState,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
    onHostChange: (String) -> Unit,
    onHostCommit: () -> Unit,
    onHostReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(title = LocalStrings.current.settingsNetwork, icon = Icons.Filled.Speed, modifier = modifier) {
        SwitchRow(
            title = "Measure latency",
            checked = state.settings.measureLatency,
            onCheckedChange = { enabled -> onEdit { it.copy(measureLatency = enabled) } },
            description = "Opens a connection to the host below and times it. Off means the HUD and the " +
                "graphs show no latency at all, rather than an estimate.",
        )
        TextFieldRow(
            label = "Reference host",
            value = state.latencyHostDraft,
            onValueChange = onHostChange,
            placeholder = AppSettings.DEFAULT_LATENCY_HOST,
            maxLength = HOST_FIELD_LENGTH,
            description = "A hostname or IP address — no scheme, port or path. This is a reference host, " +
                "not the server your game is on, and GameCore never calls the figure your ping.",
        )
        ActionRow {
            TextButton(
                onClick = onHostCommit,
                enabled = state.settings.measureLatency && state.isHostEdited,
            ) { Text("Apply") }
            TextButton(
                onClick = onHostReset,
                enabled = state.settings.latencyHost != AppSettings.DEFAULT_LATENCY_HOST ||
                    state.isHostEdited,
            ) { Text("Use default") }
        }
        KeyValueRow(label = "Measuring against", value = state.settings.latencyHost)
        RowDivider()
        SwitchRow(
            title = "Network stability",
            checked = state.settings.networkStabilityEnabled,
            onCheckedChange = { v -> onEdit { it.copy(networkStabilityEnabled = v) } },
            description = "Turns on the Network stability screen, which reads your live connection — the " +
                "transport in use, the Wi-Fi band and signal, and the link speed Android estimates — beside " +
                "the latency and jitter GameCore already measures. It opens no connection of its own, and " +
                "needs \"Measure latency\" above switched on.",
        )
    }
}

/**
 * Recording quality, with the file size each choice actually produces.
 *
 * The sizes are on screen because "High" is not a decision anyone can make without them: a minute of full
 * panel at 60 fps is about 90 MB, and the user finding that out from a full storage partition is the wrong
 * time. §24B's consent flow is not a setting and is not offered here — Android asks for its own permission
 * at the moment each recording starts, and nothing in GameCore can pre-approve that.
 */
@Composable
private fun RecordingCard(
    state: SettingsUiState,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
    onNavigate: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(title = LocalStrings.current.settingsRecording, icon = Icons.Filled.CenterFocusStrong, modifier = modifier) {
        ChoiceRow(
            options = RecordingQuality.entries.toList(),
            selected = state.settings.recordingQuality,
            onSelect = { quality -> onEdit { it.copy(recordingQuality = quality) } },
            label = { it.label },
            perRow = 3,
        )
        Text(
            text = state.settings.recordingQuality.explanation,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RowDivider()
        NavRow(
            title = "Start a recording",
            onClick = { onNavigate(Destination.Tools) },
            description = "Android asks its own permission each time. GameCore cannot skip that, and does " +
                "not pretend to.",
            icon = Icons.Filled.Build,
        )
    }
}

/**
 * Four screens rather than four settings: none of these is a value, they are all a state of the device.
 *
 * [hasGlassTheme] is the one row here that is not gated by the user: the Glass Control Center has nothing
 * to control until a schema-4 theme asks for a material, and a row that opened onto an empty screen would
 * be a control that does nothing. It appears the moment such a theme is selected and leaves with it, which
 * is the same bargain the Screen extraction and Touch sampling rows make with their feature switches.
 */
@Composable
private fun AccessCard(
    hasGlassTheme: Boolean,
    onNavigate: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(title = LocalStrings.current.settingsAccess, icon = Icons.Filled.Shield, modifier = modifier) {
        // Only while a theme is actually wearing glass. Placed above Plugins because it is the control for
        // the thing the Plugins row installs — the intensity of the material that theme asked for.
        if (hasGlassTheme) {
            NavRow(
                title = "Glass Control Center",
                onClick = { onNavigate(Destination.GlassCentre) },
                description = "How much of the material the active theme asked for the app wears — " +
                    "transparency, gloss and blur, moved together, with a live panel to judge it by.",
                icon = Icons.Filled.BlurOn,
            )
        }
        // §A3, and first in this card because it is the summary over the two rows beneath it: it reads
        // every grant Permissions lists and the Shizuku state that screen explains, and says which of
        // them something the user actually turned on is waiting for. Someone who knows which grant is
        // missing still goes straight to the row they want.
        NavRow(
            title = "Setup health",
            onClick = { onNavigate(Destination.SetupHealth) },
            description = "What is set up, what is not, and what each gap costs you.",
            icon = Icons.Filled.Checklist,
        )
        NavRow(
            title = "Permissions",
            onClick = { onNavigate(Destination.Permissions) },
            description = "What each permission is for, whether this device has granted it, and the " +
                "settings page that does.",
            icon = Icons.Filled.Shield,
        )
        NavRow(
            title = "Shizuku",
            onClick = { onNavigate(Destination.Shizuku) },
            description = "Optional. What it adds, what it still cannot add, and how to set it up.",
            icon = Icons.Filled.Terminal,
        )
        // Directly under Shizuku because that row explains the thing a plugin's "advanced access" is
        // asking for. A plugin never gets Shizuku itself — it names an action GameCore already knows how
        // to perform and GameCore performs it — and putting the two rows together is what makes that
        // distinction visible rather than something the detail screen has to argue from scratch.
        NavRow(
            title = "Plugins",
            onClick = { onNavigate(Destination.Plugins) },
            description = "Installed plugins, what each one asked for, and the switch that stops all of " +
                "them. Plugins are data GameCore reads, not code it runs.",
            icon = Icons.Filled.Extension,
        )
        // Directly under Plugins: the index is where new plugins come from, and update detection is
        // the reason to open it again after the first install.
        NavRow(
            title = "Discover plugins",
            onClick = { onNavigate(Destination.Market) },
            description = "A curated index of reviewed plugins, with updates for what is installed. " +
                "Every package is hash-checked before the normal install and consent screen.",
            icon = Icons.Filled.Search,
        )
        // Directly under Plugins because a plugin crash is one of the things the history records,
        // and because "the app misbehaved" is a question a person asks right after changing what
        // runs inside it. The switch is on the screen: the history is what gives the switch meaning.
        NavRow(
            title = "Logs & crashes",
            onClick = { onNavigate(Destination.Logs) },
            description = "GameCore's own crashes, the games it watched, and their session boundaries — " +
                "copyable, shareable, and kept on this device. Recording can be turned off.",
            icon = Icons.Filled.BugReport,
        )
        NavRow(
            title = "Dashboard",
            onClick = { onNavigate(Destination.DashboardComposer) },
            description = "Compose a dashboard from built-in panels and your plugins' widgets — play " +
                "time, aim trend, and whatever your plugins provide, arranged how you like.",
            icon = Icons.Filled.Dashboard,
        )
        NavRow(
            title = "Theme & dashboard schedule",
            onClick = { onNavigate(Destination.AppearanceSchedule) },
            description = "Switch the plugin theme and Home dashboard on a daily clock, or while a " +
                "particular game is running. Manual choices return when the schedule does not apply.",
            icon = Icons.Filled.DateRange,
        )
        NavRow(
            title = "Theme Engine",
            onClick = { onNavigate(Destination.ThemeEngine) },
            description = "A live backdrop painted from this device's CPU, memory and thermal readings — " +
                "with manual overrides, the thresholds where the colour steps up, and save points kept on " +
                "this device.",
            icon = Icons.Filled.Palette,
        )
        NavRow(
            title = "Graphics",
            onClick = { onNavigate(Destination.Graphics) },
            description = "Run the display below its own resolution and cap the refresh rate. Both are " +
                "device-level levers and are read back after every change; a game's own textures and " +
                "filtering are inside its renderer and are not something this can touch.",
            icon = Icons.Filled.Tune,
        )
        NavRow(
            title = "Charge bypass",
            onClick = { onNavigate(Destination.Charge) },
            description = "While plugged in, feed the phone from the charger instead of the battery so the " +
                "pack runs cooler. Needs Shizuku, and does nothing off a charger.",
            icon = Icons.Filled.Bolt,
        )
        NavRow(
            title = "Network stability",
            onClick = { onNavigate(Destination.NetworkStability) },
            description = "The live connection GameCore can read — transport, signal and the link speed " +
                "Android estimates — with latency and jitter, and an honest note on the switches it cannot " +
                "flip. Needs \"Network stability\" and \"Measure latency\" switched on to fill in.",
            icon = Icons.Filled.Speed,
        )
        NavRow(
            title = "Gaming tools",
            onClick = { onNavigate(Destination.Tools) },
            description = "Screenshot, recording, brightness, volume, Do Not Disturb, rotation and torch.",
            icon = Icons.Filled.Build,
        )
        NavRow(
            title = "Screen extraction",
            onClick = { onNavigate(Destination.ScreenExtraction) },
            description = "Reads the shared screen feed to lift text and shapes off the frame, on the " +
                "device only. Needs \"Screen extraction\" switched on to open.",
            icon = Icons.Filled.CenterFocusStrong,
        )
        NavRow(
            title = "Touch sampling monitor",
            onClick = { onNavigate(Destination.SamplingMonitor) },
            description = "How fast the touches this app can legitimately see are arriving. Needs \"Touch " +
                "sampling monitor\" switched on to open.",
            icon = Icons.Filled.TouchApp,
        )
    }
}

/**
 * What is stored, how to get a copy of it out, and the two ways to destroy it.
 *
 * The counts come from the database rather than from a figure carried across a navigation, so the number
 * beside "Recorded sessions" is what "Clear history" will actually delete. The two destructive buttons are
 * separate and confirm separately: nobody should lose six weeks of history to get their accent colour back.
 */
@Composable
private fun DataCard(
    state: SettingsUiState,
    onExport: () -> Unit,
    onDismissExport: () -> Unit,
    onClearHistory: () -> Unit,
    onResetSettings: () -> Unit,
    onSetRetention: (Int) -> Unit,
    onNavigate: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    SectionCard(
        title = LocalStrings.current.settingsData,
        icon = Icons.Filled.Storage,
        subtitle = "Recorded here, kept here, sent nowhere",
        modifier = modifier,
    ) {
        KeyValueRow(label = "Recorded sessions", value = Formatters.count(state.sessionCount, "session"))
        KeyValueRow(label = "Game profiles", value = Formatters.count(state.profileCount, "profile"))
        KeyValueRow(label = "HUD layouts", value = Formatters.count(state.layoutCount, "layout"))
        RowDivider()
        DropdownRow(
            title = "Keep session history",
            description = "Sessions older than this window are removed automatically. Keep forever stores " +
                "everything.",
            value = retentionLabel(state.settings.retentionDays),
            options = RETENTION_DAY_OPTIONS,
            label = { days -> retentionLabel(days) },
            onSelect = { days -> onSetRetention(days) },
        )
        Text(
            text = "Retention is applied by GameCore itself — when it starts and after a restore — and " +
                "Backup & restore has a Delete now action for doing it immediately. Clear history below " +
                "still removes every recorded session unconditionally.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RowDivider()
        NavRow(
            title = "Backup & restore",
            onClick = { onNavigate(Destination.BackupRestore) },
            description = "Save your appearance, settings, profiles, presets, HUD layouts, macros and " +
                "your recorded history to a file, or bring them back.",
            icon = Icons.Filled.SettingsBackupRestore,
        )
        RowDivider()
        Text(
            text = "Export writes a CSV with one row per session. An empty cell means that reading was " +
                "never taken — nothing is filled in or averaged to make the file look complete.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.export?.let { note ->
            NoteBanner(
                text = note.text,
                tone = if (note.isProblem) Tone.Warning else Tone.Good,
                icon = if (note.isProblem) Icons.Filled.Info else Icons.Filled.Check,
                action = {
                    if (note.uri == null) {
                        TextButton(onClick = onDismissExport) { Text("OK") }
                    } else {
                        TextButton(
                            onClick = { context.startIntentSafely(shareIntent(note.uri)) },
                        ) { Text("Share") }
                    }
                },
            )
        }
        ActionRow {
            Button(onClick = onExport, enabled = state.hasHistory && !state.isExporting) {
                Text(if (state.isExporting) "Writing the file…" else "Export history")
            }
        }
        RowDivider()
        ActionRow {
            TextButton(onClick = onClearHistory, enabled = state.hasHistory) { Text("Clear history") }
            TextButton(onClick = onResetSettings) { Text("Reset settings") }
        }
    }
}

/**
 * A share of the exported file, with a read grant that lasts for that share.
 *
 * The URI is a `content://` one from GameCore's own `FileProvider`, which is why the export needs no storage
 * permission on any API level and why the receiving app gets the one file rather than a directory.
 */
private fun shareIntent(uri: Uri): Intent = Intent(Intent.ACTION_SEND).apply {
    type = "text/csv"
    putExtra(Intent.EXTRA_STREAM, uri)
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

/** The build, the device it is on, the licence, and the short version of what this app will not do. */
@Composable
private fun AboutCard(
    onNavigate: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var licenceOpen by remember { mutableStateOf(false) }

    // Read from the *installed* package rather than from `BuildConfig` (§7). A compiled-in constant
    // describes the APK this code was built into, which is the same thing right up until it is not —
    // a sideloaded build over the top, a user comparing two APKs, a bug report about "3.3" that turns out
    // to be a different 3.3. The build number is the half that settles those, and it is the half a
    // constant is least able to prove.
    val version = remember(context) {
        try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            // Null means the package manager answered without a version. "Unavailable" then, not a
            // guess — §0 applies to GameCore's own version as much as to a sensor's.
            appVersionLabel(info.versionName, code)
                ?: "Unavailable — the package reports no version"
        } catch (e: PackageManager.NameNotFoundException) {
            "Unavailable — Android could not find the package ${context.packageName}"
        }
    }

    SectionCard(title = LocalStrings.current.settingsAbout, icon = Icons.Filled.PhoneAndroid, modifier = modifier) {
        KeyValueRow(
            label = "GameCore",
            value = version,
            tone = if (version.startsWith("Unavailable")) Tone.Muted else Tone.Neutral,
        )
        KeyValueRow(
            label = "Android",
            value = "${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}",
        )
        KeyValueRow(label = "Device", value = "${Build.MANUFACTURER} ${Build.MODEL}")
        RowDivider()
        Text(
            text = ABOUT_TEXT,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RowDivider()
        NavRow(
            title = "License",
            onClick = { licenceOpen = !licenceOpen },
            description = "GameCore is open source.",
            icon = Icons.Filled.Gavel,
            trailing = LICENCE_NAME,
        )
        if (licenceOpen) {
            Text(
                text = LICENCE_TEXT,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        NavRow(
            title = "What's new",
            onClick = { onNavigate(Destination.WhatsNew) },
            description = "The features each GameCore update brought, newest first — the same notes as the " +
                "card shown once after an update.",
            icon = Icons.Filled.Info,
        )
        NavRow(
            title = "Developer",
            onClick = { onNavigate(Destination.Developer) },
            description = "Who made GameCore, and the three places to reach them.",
            icon = Icons.Filled.Person,
        )
    }
}

/**
 * A row whose value opens a Material dropdown, built from the screen's existing row and menu parts.
 *
 * Deliberately local to Settings: the two controls that want it (target palette and retention) are both
 * "pick one of a short fixed list", and a shared component with one caller shape would only move the same
 * six lines into another file. The row is a [NavRow] so it looks and reads like every other row that goes
 * somewhere; the menu is anchored to it rather than to the whole card.
 */
@Composable
private fun <T> DropdownRow(
    title: String,
    value: String,
    options: List<T>,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        NavRow(
            title = title,
            onClick = { expanded = true },
            description = description,
            trailing = value,
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

/** A retention window in the words the dropdown uses. Zero is "keep forever"; odd values still read true. */
private fun retentionLabel(days: Int): String = when (days) {
    0 -> "Keep forever"
    30, 90, 180, 365 -> "$days days"
    else -> Formatters.count(days, "day")
}

/** The host field's own limit. A DNS name cannot exceed 253 characters, so neither can this. */
private const val HOST_FIELD_LENGTH = 253

private const val NOT_PERSISTING =
    "Settings cannot be saved on this device — the encrypted preferences file would not open. Everything " +
        "here still works, but every change is lost when GameCore stops running."

/** The licence GameCore is actually shipped under — the same one as the `LICENSE` file in the repository. */
private const val LICENCE_NAME = "MIT"

/**
 * The licence, abbreviated to the part that answers the question someone taps the row to ask.
 *
 * Not the full text. The warranty disclaimer is two paragraphs of capitals that nobody reads on a phone,
 * and pasting them here would bury the grant. The copyright line and the permission sentence are the two
 * things that are actually *about this app*, and the row says plainly that the rest is in the repository
 * rather than implying this is the whole document.
 */
private const val LICENCE_TEXT =
    "MIT License · Copyright (c) 2026 Dreamucxe\n\n" +
        "Permission is hereby granted, free of charge, to any person obtaining a copy of this software " +
        "and associated documentation files to deal in the Software without restriction, including " +
        "without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense " +
        "and/or sell copies of the Software, subject to the copyright notice and this permission notice " +
        "being included in all copies.\n\n" +
        "The Software is provided \"as is\", without warranty of any kind. The full text ships with the " +
        "source."

private const val ABOUT_TEXT =
    "Everything GameCore records stays on this device. There is no account and no server of its own, no " +
        "ads, and nothing you measure, record or save is uploaded anywhere. One thing uses the network: " +
        "the latency measurement you can switch off above. It does not root the device, modify a game, " +
        "or report a change it could not actually make — where Android does not allow something, the " +
        "screen for it says so instead."
