package com.lagradost.cloudstream3.ui.feature.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.ui.designsystem.components.GlassCard
import com.lagradost.cloudstream3.ui.designsystem.components.GlassIconButton
import com.lagradost.cloudstream3.ui.designsystem.components.liquidGlass
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassShapes
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassTokens

@Immutable
data class GlassPlayerHudState(
    val visible: Boolean = true,
    val title: String = "",
    val qualityBadge: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 1L,
    val subtitleLabel: String = "Subtitles",
    val audioLabel: String = "Audio",
    val speedLabel: String = "1.0×",
)

/**
 * Translucent iOS 26 Liquid Glass Video Player HUD overlay.
 * Designed to float cleanly above CloudStream's Media3 / NextLib / libass video surface.
 */
@Composable
fun GlassPlayerHud(
    state: GlassPlayerHudState,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenAudio: () -> Unit,
    onCycleSpeed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val safeDuration = state.durationMs.coerceAtLeast(1L)
    val fraction = (state.positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    AnimatedVisibility(
        visible = state.visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f)),
        ) {
            // Top Glass Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                GlassIconButton(
                    onClick = onBack,
                    contentDescription = stringResource(R.string.for_you_back),
                    painter = painterResource(R.drawable.ic_baseline_arrow_back_24),
                    size = 42.dp,
                    tint = Color.White,
                    modifier = Modifier
                        .clip(GlassShapes.Pill)
                        .background(Color(0xAD0E121C), GlassShapes.Pill),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .weight(1f)
                        .clip(GlassShapes.Pill)
                        .background(Color(0xAD0E121C), GlassShapes.Pill)
                        .liquidGlass(shape = GlassShapes.Pill, elevated = true, useLens = true, heavy = false)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.qualityBadge.isNotBlank()) {
                        Text(
                            text = state.qualityBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                }
            }

            // Center Liquid Playback Orbs
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(26.dp),
                modifier = Modifier.align(Alignment.Center),
            ) {
                HudSkipOrb(label = "-10", onClick = onSeekBackward)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(76.dp)
                        .clip(GlassShapes.Pill)
                        .background(Color(0xAD0E121C), GlassShapes.Pill)
                        .clickable(onClick = onTogglePlayPause),
                ) {
                    Icon(
                        painter = painterResource(
                            if (state.isPlaying) R.drawable.netflix_pause else R.drawable.ic_baseline_play_arrow_24,
                        ),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(34.dp),
                    )
                }
                HudSkipOrb(label = "+10", onClick = onSeekForward)
            }

            // Bottom Floating Glass Control Deck
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .clip(GlassShapes.Sheet)
                    .background(Color(0xC80E121C), GlassShapes.Sheet),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = formatMs(state.positionMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                        )
                        Slider(
                            value = fraction,
                            onValueChange = { onSeekTo((it * safeDuration).toLong()) },
                            colors = SliderDefaults.colors(
                                thumbColor = tokens.accent,
                                activeTrackColor = tokens.accent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = formatMs(safeDuration),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.78f),
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        HudControlPill(state.subtitleLabel, onOpenSubtitles)
                        HudControlPill(state.audioLabel, onOpenAudio)
                        HudControlPill(state.speedLabel, onCycleSpeed)
                    }
                }
            }
        }
    }
}

@Composable
private fun HudSkipOrb(label: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(52.dp)
            .clip(GlassShapes.Pill)
            .background(Color(0xAD0E121C), GlassShapes.Pill)
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
    }
}

@Composable
private fun HudControlPill(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(GlassShapes.Pill)
            .background(Color.White.copy(alpha = 0.14f), GlassShapes.Pill)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            maxLines = 1,
        )
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
