package com.lagradost.cloudstream3.ui.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.ui.designsystem.motion.GlassMotion
import com.lagradost.cloudstream3.ui.designsystem.motion.glassPressScale
import com.lagradost.cloudstream3.ui.designsystem.motion.rememberIsReducedMotion
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassShapes
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassTokens
import com.lagradost.cloudstream3.ui.navigation.DockTab
import kotlin.math.roundToInt

/**
 * Floating iOS 26 Capsule Dock (`Home · Library · Saves · Settings`) with a draggable,
 * velocity-stretching liquid refraction lens + detached circular Search Orb on the right.
 */
@Composable
fun GlassDockWithSearchOrb(
    activeTab: DockTab,
    onSelectTab: (DockTab) -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val haptics = LocalHapticFeedback.current
    val reducedMotion = rememberIsReducedMotion()
    val tabs = DockTab.entries
    val selectedIndex = tabs.indexOf(activeTab).coerceAtLeast(0)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(62.dp)
                .liquidGlass(shape = GlassShapes.Pill, elevated = true, useLens = true, heavy = true)
                .padding(4.dp),
        ) {
            val density = LocalDensity.current
            val innerWidthPx = with(density) { maxWidth.toPx() }
            val slotWidthDp = maxWidth / tabs.size
            val slotWidthPx = innerWidthPx / tabs.size

            var isDragging by remember { mutableStateOf(false) }
            var dragFraction by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
            var dragVelocity by remember { mutableFloatStateOf(0f) }
            var lastHapticIndex by remember { mutableIntStateOf(selectedIndex) }

            val animFraction by animateFloatAsState(
                targetValue = if (isDragging) dragFraction else selectedIndex.toFloat(),
                animationSpec = if (isDragging || reducedMotion) tween(0) else GlassMotion.lensSpring(false),
                label = "DockLensFraction",
            )
            val (stretchX, stretchY) = remember(isDragging, dragVelocity, reducedMotion) {
                if (!isDragging || reducedMotion) 1f to 1f else GlassMotion.lensStretchForVelocity(dragVelocity)
            }
            val smoothScaleX by animateFloatAsState(
                targetValue = stretchX,
                animationSpec = GlassMotion.pressSpring(reducedMotion),
                label = "DockLensScaleX",
            )
            val smoothScaleY by animateFloatAsState(
                targetValue = stretchY,
                animationSpec = GlassMotion.pressSpring(reducedMotion),
                label = "DockLensScaleY",
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(tabs.size, slotWidthPx) {
                        detectHorizontalDragGestures(
                            onDragStart = { startOffset ->
                                isDragging = true
                                lastHapticIndex = selectedIndex
                                dragFraction = ((startOffset.x - slotWidthPx * 0.5f) / slotWidthPx)
                                    .coerceIn(0f, (tabs.size - 1).toFloat())
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragFraction = ((change.position.x - slotWidthPx * 0.5f) / slotWidthPx)
                                    .coerceIn(0f, (tabs.size - 1).toFloat())
                                dragVelocity = (dragAmount / slotWidthPx.coerceAtLeast(1f)) * 4f
                                val hovered = dragFraction.roundToInt().coerceIn(0, tabs.lastIndex)
                                if (hovered != lastHapticIndex) {
                                    lastHapticIndex = hovered
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onDragEnd = {
                                val target = dragFraction.roundToInt().coerceIn(0, tabs.lastIndex)
                                isDragging = false
                                dragVelocity = 0f
                                onSelectTab(tabs[target])
                            },
                            onDragCancel = {
                                isDragging = false
                                dragVelocity = 0f
                            },
                        )
                    },
            ) {
                // Sliding refraction lens thumb
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(x = (animFraction * slotWidthPx).roundToInt(), y = 0)
                        }
                        .width(slotWidthDp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = smoothScaleX
                            scaleY = smoothScaleY
                        }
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
                    tabs.forEachIndexed { index, tab ->
                        val isSelected = index == selectedIndex
                        val tint by animateColorAsState(
                            targetValue = if (isSelected) tokens.foreground else tokens.foregroundMuted,
                            animationSpec = tween(if (reducedMotion) 0 else 180),
                            label = "DockTabTint",
                        )
                        val interaction = remember { MutableInteractionSource() }
                        val iconPainter = dockIconPainter(tab)
                        val labelText = dockLabelText(tab)

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .glassPressScale(interaction, pressedScale = 0.92f)
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null,
                                    role = Role.Tab,
                                    onClick = {
                                        if (!isSelected) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectTab(tab)
                                        }
                                    },
                                )
                                .semantics {
                                    this.selected = isSelected
                                    this.role = Role.Tab
                                },
                        ) {
                            Icon(
                                painter = iconPainter,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = labelText,
                                color = tint,
                                fontSize = 10.5.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Detached Circular Glass Search Orb
        val searchInteraction = remember { MutableInteractionSource() }
        val searchDesc = stringResource(R.string.search)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(60.dp)
                .glassPressScale(searchInteraction, pressedScale = 0.91f)
                .liquidGlass(shape = GlassShapes.Pill, elevated = true, useLens = true, heavy = true)
                .clickable(
                    interactionSource = searchInteraction,
                    indication = null,
                    role = Role.Button,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenSearch()
                    },
                )
                .semantics { contentDescription = searchDesc },
        ) {
            Icon(
                painter = painterResource(R.drawable.search_icon),
                contentDescription = null,
                tint = tokens.foreground,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun dockIconPainter(tab: DockTab): Painter = when (tab) {
    DockTab.Home -> painterResource(R.drawable.ic_outline_home_24)
    DockTab.Library -> painterResource(R.drawable.ic_baseline_bookmark_border_24)
    DockTab.Downloads -> painterResource(R.drawable.netflix_download)
    DockTab.Settings -> painterResource(R.drawable.ic_outline_settings_24)
}

@Composable
private fun dockLabelText(tab: DockTab): String = when (tab) {
    DockTab.Home -> stringResource(R.string.title_home)
    DockTab.Library -> stringResource(R.string.library)
    DockTab.Downloads -> stringResource(R.string.title_downloads)
    DockTab.Settings -> stringResource(R.string.title_settings)
}
