package com.lagradost.cloudstream3.ui.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.ui.designsystem.motion.GlassMotion
import com.lagradost.cloudstream3.ui.designsystem.motion.rememberIsReducedMotion
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassShapes
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassTokens
import kotlin.math.roundToInt

/**
 * Floating iOS 26 segmented glass pill (`Discover | For You` or Library status switchers)
 * with spring-driven sliding refraction lens.
 */
@Composable
fun GlassSegmentedPill(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val haptics = LocalHapticFeedback.current
    val reducedMotion = rememberIsReducedMotion()
    val safeIndex = selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0))

    BoxWithConstraints(
        modifier = modifier
            .height(42.dp)
            .liquidGlass(shape = GlassShapes.Pill, elevated = true, useLens = true)
            .padding(4.dp),
    ) {
        val density = LocalDensity.current
        val segmentWidthDp = maxWidth / options.size.coerceAtLeast(1)
        val segmentWidthPx = with(density) { segmentWidthDp.toPx() }
        val offsetFraction by animateFloatAsState(
            targetValue = safeIndex.toFloat(),
            animationSpec = GlassMotion.lensSpring(reducedMotion),
            label = "SegmentedPillOffset",
        )

        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .offset { IntOffset((offsetFraction * segmentWidthPx).roundToInt(), 0) }
                    .width(segmentWidthDp)
                    .fillMaxHeight()
                    .clip(GlassShapes.Pill)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(tokens.lensTop, tokens.lensBottom),
                        ),
                        shape = GlassShapes.Pill,
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(tokens.rimHighlight, Color.Transparent),
                        ),
                        shape = GlassShapes.Pill,
                    ),
            )

            Row(modifier = Modifier.fillMaxSize()) {
                options.forEachIndexed { index, label ->
                    val isSelected = index == safeIndex
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) tokens.foreground else tokens.foregroundMuted,
                        animationSpec = tween(if (reducedMotion) 0 else 180),
                        label = "SegmentedPillFg",
                    )
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Tab,
                                onClick = {
                                    if (!isSelected) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelect(index)
                                    }
                                },
                            )
                            .semantics {
                                this.selected = isSelected
                                this.role = Role.Tab
                            },
                    ) {
                        Text(
                            text = label,
                            color = textColor,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
