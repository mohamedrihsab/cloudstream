package com.lagradost.cloudstream3.ui.feature.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.BuildConfig
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.ui.designsystem.components.GlassCard
import com.lagradost.cloudstream3.ui.designsystem.components.GlassIconButton
import com.lagradost.cloudstream3.ui.designsystem.motion.GlassMotion
import com.lagradost.cloudstream3.ui.designsystem.motion.glassPressScale
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassAccent
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassFinish
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassShapes
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassThemeStore
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassTokens
import com.lagradost.cloudstream3.ui.designsystem.theme.SeasonalSnow
import com.lagradost.cloudstream3.ui.navigation.SettingsSectionIds
import com.lagradost.cloudstream3.utils.ProviderPopupBlocker

/**
 * Pure Compose Liquid Glass Settings Hub.
 * Features the prominent `Extensions & Repos` glass hero card at top,
 * inline live Theme Finish quick-switcher, and inset grouped preference cards.
 */
@Composable
fun SettingsHubScreen(
    onOpenExtensions: () -> Unit,
    onOpenThemeStudio: () -> Unit,
    onOpenSection: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val tokens = LocalGlassTokens.current
    val themeConfig by GlassThemeStore.config.collectAsState()
    remember(context) {
        ProviderPopupBlocker.init(context)
        true
    }
    val blockPopups by ProviderPopupBlocker.enabled.collectAsState()

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        item(key = "header") {
            Column(modifier = Modifier.padding(top = 14.dp, bottom = 2.dp)) {
                Text(
                    text = stringResource(R.string.title_settings),
                    style = MaterialTheme.typography.displaySmall,
                    color = tokens.foreground,
                )
            }
        }

        // Prominent Extensions & Repos Hero Glass Card
        item(key = "extensions_hero") {
            val interaction = remember { MutableInteractionSource() }
            GlassCard(
                shape = GlassShapes.CardLarge,
                elevated = true,
                useLens = true,
                accentBorder = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .glassPressScale(interaction, 0.97f)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onOpenExtensions,
                    ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(GlassShapes.Card)
                            .background(tokens.accent.copy(alpha = 0.22f)),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.extension_24px),
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.pref_category_extensions),
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.foreground,
                        )
                        Text(
                            text = "Repositories & plugins",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.foregroundMuted,
                        )
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_keyboard_arrow_right_24),
                        contentDescription = null,
                        tint = tokens.foregroundMuted,
                    )
                }
            }
        }

        // Live Theme Finish Quick Switcher + Theme Studio link
        item(key = "theme_preview_card") {
            GlassCard(
                shape = GlassShapes.CardLarge,
                elevated = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenThemeStudio),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.format_paint_24px),
                                contentDescription = null,
                                tint = tokens.accent,
                                modifier = Modifier.size(20.dp),
                            )
                            Column {
                                Text(
                                    text = "Theme Studio",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tokens.foreground,
                                )
                                Text(
                                    text = "${themeConfig.finish.displayName} · ${themeConfig.accent.displayName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.foregroundMuted,
                                )
                            }
                        }
                        Icon(
                            painter = painterResource(R.drawable.ic_baseline_keyboard_arrow_right_24),
                            contentDescription = null,
                            tint = tokens.foregroundMuted,
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        GlassFinish.entries.forEach { finish ->
                            val selected = themeConfig.finish == finish
                            val borderColor by animateColorAsState(
                                targetValue = if (selected) tokens.accent else tokens.rimMid,
                                animationSpec = tween(220, easing = GlassMotion.SmoothEase),
                                label = "FinishBorder",
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(GlassShapes.MiniThumb)
                                    .background(
                                        if (selected) tokens.accent.copy(alpha = 0.20f) else tokens.backgroundElevated.copy(alpha = 0.4f),
                                    )
                                    .border(1.dp, borderColor, GlassShapes.MiniThumb)
                                    .clickable { GlassThemeStore.setFinish(finish) },
                            ) {
                                Text(
                                    text = finish.displayName.substringBefore(" "),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) tokens.foreground else tokens.foregroundMuted,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Inset Grouped Preferences Card
        item(key = "grouped_prefs") {
            val rows = listOf(
                Triple(SettingsSectionIds.GENERAL, R.string.category_general, "Language, downloads & links"),
                Triple(SettingsSectionIds.PLAYER, R.string.category_player, "Subtitles, gestures & cache"),
                Triple(SettingsSectionIds.UI, R.string.category_ui, "Layout & posters"),
                Triple(SettingsSectionIds.UPDATES, R.string.category_updates, "App updates & backup"),
                Triple(SettingsSectionIds.ACCOUNT, R.string.category_account, "Profiles, lock & privacy"),
            )
            GlassCard(
                shape = GlassShapes.CardLarge,
                elevated = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    rows.forEachIndexed { idx, (id, titleRes, subtitle) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenSection(id) }
                                .padding(horizontal = 16.dp, vertical = 15.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(titleRes),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tokens.foreground,
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.foregroundMuted,
                                )
                            }
                            Icon(
                                painter = painterResource(R.drawable.ic_baseline_keyboard_arrow_right_24),
                                contentDescription = null,
                                tint = tokens.foregroundDim,
                            )
                        }
                        if (idx < rows.lastIndex) {
                            HorizontalDivider(
                                color = tokens.rimMid.copy(alpha = 0.55f),
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                }
            }
        }

        // Provider Pop-up Blocker Card
        item(key = "popup_blocker") {
            GlassCard(
                shape = GlassShapes.CardLarge,
                elevated = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { ProviderPopupBlocker.setEnabled(context, !blockPopups) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Block provider pop-ups",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.foreground,
                        )
                        Text(
                            text = "Suppress pop-ups and redirects from extensions",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.foregroundMuted,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = blockPopups,
                        onCheckedChange = { ProviderPopupBlocker.setEnabled(context, it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = tokens.onAccent,
                            checkedTrackColor = tokens.accent,
                        ),
                    )
                }
            }
        }

        item(key = "build_stamp") {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            ) {
                Text(
                    text = "CloudStream ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.foregroundDim,
                )
            }
        }
    }
}

/**
 * Full Theme Studio screen.
 */
@Composable
fun ThemeStudioScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val config by GlassThemeStore.config.collectAsState()
    val showSnowOption = remember { SeasonalSnow.isSnowflakeSeasonNow() }

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        item(key = "top") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 12.dp),
            ) {
                GlassIconButton(
                    onClick = onBack,
                    contentDescription = stringResource(R.string.for_you_back),
                    painter = painterResource(R.drawable.ic_baseline_arrow_back_24),
                    size = 42.dp,
                )
                Text(
                    text = "Theme Studio",
                    style = MaterialTheme.typography.headlineSmall,
                    color = tokens.foreground,
                )
            }
        }

        item(key = "finishes") {
            GlassCard(shape = GlassShapes.CardLarge, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
                    Text("Theme Finish", style = MaterialTheme.typography.titleMedium, color = tokens.foreground)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        GlassFinish.entries.take(2).forEach { finish ->
                            FinishTile(finish, config.finish == finish, Modifier.weight(1f)) {
                                GlassThemeStore.setFinish(finish)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        GlassFinish.entries.drop(2).forEach { finish ->
                            FinishTile(finish, config.finish == finish, Modifier.weight(1f)) {
                                GlassThemeStore.setFinish(finish)
                            }
                        }
                    }
                }
            }
        }

        item(key = "accents") {
            GlassCard(shape = GlassShapes.CardLarge, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
                    Text("Accent Palette", style = MaterialTheme.typography.titleMedium, color = tokens.foreground)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(GlassAccent.entries, key = { it.id }) { accent ->
                            val selected = config.accent == accent
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .clip(GlassShapes.Pill)
                                    .background(if (selected) tokens.accent.copy(alpha = 0.22f) else tokens.backgroundElevated.copy(alpha = 0.5f))
                                    .border(1.dp, if (selected) tokens.accent else tokens.rimMid, GlassShapes.Pill)
                                    .clickable { GlassThemeStore.setAccent(accent) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(GlassShapes.Pill)
                                        .background(
                                            if (accent.isDynamic) {
                                                Brush.linearGradient(listOf(Color(0xFF63B3FF), Color(0xFFF472B6)))
                                            } else {
                                                Brush.linearGradient(listOf(accent.color, accent.color))
                                            },
                                        ),
                                )
                                Text(
                                    text = accent.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = tokens.foreground,
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "toggles") {
            GlassCard(shape = GlassShapes.CardLarge, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    StudioToggleRow("Poster-adaptive ambient glow", config.ambientGlowEnabled) {
                        GlassThemeStore.setAmbientGlow(it)
                    }
                    HorizontalDivider(color = tokens.rimMid.copy(alpha = 0.5f))
                    StudioToggleRow("Reduce transparency", config.reduceTransparency) {
                        GlassThemeStore.setReduceTransparency(it)
                    }
                    HorizontalDivider(color = tokens.rimMid.copy(alpha = 0.5f))
                    StudioToggleRow("Reduced motion", config.reducedMotionOverride) {
                        GlassThemeStore.setReducedMotion(it)
                    }
                    if (showSnowOption) {
                        HorizontalDivider(color = tokens.rimMid.copy(alpha = 0.5f))
                        StudioToggleRow("Seasonal snowflakes", config.snowflakesEnabled) {
                            GlassThemeStore.setSnowflakesEnabled(it)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FinishTile(
    finish: GlassFinish,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val tokens = LocalGlassTokens.current
    val previewColors = when (finish) {
        GlassFinish.ObsidianDark -> listOf(Color(0xFF232B3D), Color(0xFF080A10))
        GlassFinish.ClearOptical -> listOf(Color(0x88FFFFFF), Color(0xFF0C162B))
        GlassFinish.FrostedLight -> listOf(Color(0xFFFFFFFF), Color(0xFFD6E0F2))
        GlassFinish.AmoledVoid -> listOf(Color(0xFF1B1D24), Color(0xFF000000))
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .clip(GlassShapes.Card)
            .background(if (selected) tokens.accent.copy(alpha = 0.16f) else tokens.backgroundElevated.copy(alpha = 0.45f))
            .border(1.5.dp, if (selected) tokens.accent else tokens.rimMid, GlassShapes.Card)
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(GlassShapes.MiniThumb)
                .background(Brush.linearGradient(previewColors))
                .border(1.dp, Color.White.copy(alpha = 0.28f), GlassShapes.MiniThumb),
        )
        Text(
            text = finish.displayName,
            style = MaterialTheme.typography.labelLarge,
            color = tokens.foreground,
            maxLines = 1,
        )
    }
}

@Composable
private fun StudioToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val tokens = LocalGlassTokens.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = tokens.foreground)
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = tokens.onAccent,
                checkedTrackColor = tokens.accent,
            ),
        )
    }
}
