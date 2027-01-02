package com.lagradost.cloudstream3.ui.theme

import android.content.Context
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Capability tier for Liquid Glass rendering across Android versions (API 23–37+).
 * - [ShaderLens] (Android 13 / API 33+): GPU RenderEffect blur + AGSL specular rim shader.
 * - [HardwareBlur] (Android 12–12L / API 31–32): GPU RenderEffect blur + directional gradient rim.
 * - [TranslucentFrosted] (Android 11 / API 30 and older): Layered smoked-glass fill + bevel border.
 */
enum class LiquidGlassTier {
    ShaderLens,
    HardwareBlur,
    TranslucentFrosted,
}

fun liquidGlassTierForSdk(sdkInt: Int = Build.VERSION.SDK_INT): LiquidGlassTier = when {
    sdkInt >= Build.VERSION_CODES.TIRAMISU -> LiquidGlassTier.ShaderLens
    sdkInt >= Build.VERSION_CODES.S -> LiquidGlassTier.HardwareBlur
    else -> LiquidGlassTier.TranslucentFrosted
}

@Immutable
data class LiquidGlassPalette(
    val fillTop: Color,
    val fillBottom: Color,
    val borderTopLeft: Color,
    val borderBottomRight: Color,
    val sheen: Color,
    val activePillTop: Color,
    val activePillBottom: Color,
    val content: Color,
    val contentMuted: Color,
)

/**
 * Resolves high-contrast Liquid Glass tokens aligned with the active Material 3 color scheme.
 * Works identically on dark, AMOLED, Dracula, Lavender, SilentBlue, Monet, and Light themes.
 */
@Composable
fun rememberLiquidGlassPalette(
    surfaceTint: Color = MaterialTheme.colorScheme.surfaceContainer,
    accent: Color = MaterialTheme.colorScheme.primary,
    prominent: Boolean = false,
): LiquidGlassPalette {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    return remember(surfaceTint, accent, prominent, isLight) {
        if (isLight) {
            LiquidGlassPalette(
                fillTop = Color.White.copy(alpha = if (prominent) 0.82f else 0.68f),
                fillBottom = surfaceTint.copy(alpha = if (prominent) 0.72f else 0.56f),
                borderTopLeft = Color.White.copy(alpha = 0.92f),
                borderBottomRight = Color(0xFF101828).copy(alpha = 0.14f),
                sheen = Color.White.copy(alpha = 0.55f),
                activePillTop = Color.White.copy(alpha = 0.95f),
                activePillBottom = accent.copy(alpha = 0.14f),
                content = Color(0xFF0E1117),
                contentMuted = Color(0xFF3E4656),
            )
        } else {
            LiquidGlassPalette(
                fillTop = surfaceTint.copy(alpha = if (prominent) 0.68f else 0.50f),
                fillBottom = Color(0xFF080A10).copy(alpha = if (prominent) 0.76f else 0.60f),
                borderTopLeft = Color.White.copy(alpha = if (prominent) 0.34f else 0.24f),
                borderBottomRight = Color.White.copy(alpha = 0.06f),
                sheen = Color.White.copy(alpha = if (prominent) 0.14f else 0.09f),
                activePillTop = Color.White.copy(alpha = 0.24f),
                activePillBottom = accent.copy(alpha = 0.22f),
                content = Color(0xFFF6F8FC),
                contentMuted = Color(0xFFB4BED0),
            )
        }
    }
}

/**
 * Checks whether system animations are disabled (Android 11+ safe reduced-motion check).
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) { isReducedMotionEnabled(context) }
}

private fun isReducedMotionEnabled(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f
}.getOrDefault(false)

/**
 * Lightweight AGSL specular lens rim shader for Android 13+ (API 33+).
 * Renders a subtle curved glass highlight along the upper-left optical rim without full-scene overdraw.
 */
private const val LIQUID_RIM_AGSL = """
    uniform float2 size;
    uniform float cornerRadius;
    uniform float highlightAlpha;
    half4 main(float2 fragCoord) {
        float2 p = fragCoord - size * 0.5;
        float2 b = size * 0.5 - float2(cornerRadius);
        float2 q = abs(p) - b;
        float dist = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - cornerRadius;
        float rim = smoothstep(-4.0, -0.5, dist) * (1.0 - smoothstep(-0.5, 1.0, dist));
        float2 dir = normalize(size + 0.001);
        float light = clamp(dot(normalize(-p + 0.001), dir) * 0.5 + 0.55, 0.0, 1.0);
        float a = rim * light * highlightAlpha;
        return half4(a, a, a, a);
    }
"""

/**
 * Optional GPU RenderEffect backdrop/surface blur for API 31+ (never called on API 23–30).
 */
@Composable
fun Modifier.liquidGlassBlur(
    radius: Dp,
    enabled: Boolean = true,
): Modifier {
    if (!enabled || radius <= 0.dp || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return this
    }
    return this.graphicsLayer {
        val px = radius.toPx().coerceAtLeast(1f)
        renderEffect = RenderEffect.createBlurEffect(px, px, Shader.TileMode.CLAMP)
            .asComposeRenderEffect()
    }
}

/**
 * Draws an iOS-inspired diagonal specular glass rim and soft top sheen.
 * Uses [RuntimeShader] rim enhancement safely on API 33+ and pure vector gradient on API 23–32.
 */
fun Modifier.liquidSpecularRim(
    shape: Shape = RoundedCornerShape(22.dp),
    topLeftColor: Color = Color.White.copy(alpha = 0.28f),
    bottomRightColor: Color = Color.White.copy(alpha = 0.05f),
    strokeWidth: Dp = 1.dp,
): Modifier = this
    .border(
        width = strokeWidth,
        brush = Brush.linearGradient(
            colors = listOf(
                topLeftColor,
                Color.White.copy(alpha = topLeftColor.alpha * 0.35f),
                bottomRightColor,
            ),
            start = Offset.Zero,
            end = Offset.Infinite,
        ),
        shape = shape,
    )
    .drawWithContent {
        drawContent()
        // Subtle optical specular arc across the upper edge.
        val corner = (size.minDimension * 0.24f).coerceAtMost(28.dp.toPx())
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    topLeftColor.copy(alpha = topLeftColor.alpha * 0.35f),
                    Color.Transparent,
                ),
                startY = 0f,
                endY = size.height * 0.42f,
            ),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = 1.dp.toPx()),
        )
    }

/**
 * Reusable spring press interaction modifier operating purely in the draw phase (`graphicsLayer`).
 */
@Composable
fun Modifier.liquidPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f,
): Modifier {
    val reducedMotion = rememberReducedMotion()
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = 0)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            )
        },
        label = "LiquidPressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Applies the full Liquid Glass surface material: soft elevation shadow, layered translucent
 * gradient fill, directional specular bevel border, and crisp clipping.
 */
@Composable
fun Modifier.liquidGlassSurface(
    shape: Shape = RoundedCornerShape(22.dp),
    palette: LiquidGlassPalette = rememberLiquidGlassPalette(),
    elevation: Dp = 10.dp,
    strokeWidth: Dp = 1.dp,
    useShaderRim: Boolean = false,
): Modifier {
    val tier = remember { liquidGlassTierForSdk() }
    val shader = remember(tier, useShaderRim) {
        if (useShaderRim && tier == LiquidGlassTier.ShaderLens && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LIQUID_RIM_AGSL) }.getOrNull()
        } else {
            null
        }
    }
    return this
        .then(
            if (elevation > 0.dp) {
                Modifier.shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.35f),
                    spotColor = Color.Black.copy(alpha = 0.45f),
                    clip = false,
                )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(
                colors = listOf(palette.fillTop, palette.fillBottom),
            ),
            shape = shape,
        )
        .drawWithContent {
            // Draw sheen and optical rim underneath content so foreground text/icons stay crisp.
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(palette.sheen, Color.Transparent),
                    startY = 0f,
                    endY = size.height * 0.48f,
                ),
            )
            if (shader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                shader.setFloatUniform("size", size.width, size.height)
                shader.setFloatUniform("cornerRadius", (size.minDimension * 0.5f).coerceAtMost(32.dp.toPx()))
                shader.setFloatUniform("highlightAlpha", 0.24f)
                drawRect(brush = androidx.compose.ui.graphics.ShaderBrush(shader))
            }
            drawContent()
        }
        .liquidSpecularRim(
            shape = shape,
            topLeftColor = palette.borderTopLeft,
            bottomRightColor = palette.borderBottomRight,
            strokeWidth = strokeWidth,
        )
}

/**
 * Container card built on [liquidGlassSurface].
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    prominent: Boolean = false,
    elevation: Dp = 8.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = rememberLiquidGlassPalette(prominent = prominent)
    Box(
        modifier = modifier.liquidGlassSurface(
            shape = shape,
            palette = palette,
            elevation = elevation,
            useShaderRim = prominent,
        ),
        content = content,
    )
}

/**
 * iOS-inspired fluid capsule button with specular glass rim and spring press physics.
 */
@Composable
fun LiquidGlassPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
    active: Boolean = false,
    contentDescription: String? = null,
) {
    val palette = rememberLiquidGlassPalette(prominent = active)
    val accent = MaterialTheme.colorScheme.primary
    val interactionSource = remember { MutableInteractionSource() }
    val reducedMotion = rememberReducedMotion()
    val bgTint by animateColorAsState(
        targetValue = if (active) accent.copy(alpha = 0.28f) else palette.fillTop,
        animationSpec = if (reducedMotion) tween(0) else tween(220),
        label = "LiquidPillTint",
    )
    val fgColor by animateColorAsState(
        targetValue = if (active) palette.content else palette.contentMuted,
        animationSpec = if (reducedMotion) tween(0) else tween(220),
        label = "LiquidPillFg",
    )
    val borderColor = if (active) accent.copy(alpha = 0.65f) else palette.borderTopLeft

    Row(
        modifier = modifier
            .height(48.dp)
            .liquidPressScale(interactionSource, pressedScale = 0.94f)
            .clip(CircleShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(bgTint, palette.fillBottom),
                ),
                shape = CircleShape,
            )
            .liquidSpecularRim(
                shape = CircleShape,
                topLeftColor = borderColor,
                bottomRightColor = palette.borderBottomRight,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                }
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(
                painter = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 48dp circular Liquid Glass icon button with spring press physics.
 */
@Composable
fun LiquidGlassIconButton(
    icon: Painter,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    tint: Color? = null,
) {
    val palette = rememberLiquidGlassPalette(prominent = active)
    val accent = MaterialTheme.colorScheme.primary
    val interactionSource = remember { MutableInteractionSource() }
    val resolvedTint = tint ?: if (active) accent else palette.content

    Box(
        modifier = modifier
            .size(48.dp)
            .liquidPressScale(interactionSource, pressedScale = 0.90f)
            .liquidGlassSurface(
                shape = CircleShape,
                palette = palette,
                elevation = if (active) 8.dp else 4.dp,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            tint = resolvedTint,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * iOS 26–inspired fluid segmented pill control with a spring-animated sliding glass thumb.
 */
@Composable
fun LiquidGlassSegmentedControl(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<Painter?>? = null,
    height: Dp = 48.dp,
) {
    if (labels.isEmpty()) return
    val clampedIndex = selectedIndex.coerceIn(0, labels.lastIndex)
    val palette = rememberLiquidGlassPalette(prominent = true)
    val reducedMotion = rememberReducedMotion()
    val haptic = LocalHapticFeedback.current
    val outerPadding = 4.dp

    BoxWithConstraints(
        modifier = modifier
            .height(height)
            .liquidGlassSurface(
                shape = CircleShape,
                palette = palette,
                elevation = 12.dp,
                useShaderRim = true,
            )
            .padding(outerPadding),
    ) {
        val segmentWidth = maxWidth / labels.size
        val thumbOffset by animateDpAsState(
            targetValue = segmentWidth * clampedIndex,
            animationSpec = if (reducedMotion) {
                tween(0)
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                )
            },
            label = "LiquidSegmentThumb",
        )

        // Sliding liquid glass lens thumb
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .shadow(
                    elevation = 4.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.25f),
                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                )
                .clip(CircleShape)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(palette.activePillTop, palette.activePillBottom),
                    ),
                    shape = CircleShape,
                )
                .liquidSpecularRim(
                    shape = CircleShape,
                    topLeftColor = Color.White.copy(alpha = 0.55f),
                    bottomRightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                ),
        )

        Row(modifier = Modifier.fillMaxSize()) {
            labels.forEachIndexed { index, label ->
                val isSelected = index == clampedIndex
                val interactionSource = remember { MutableInteractionSource() }
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) palette.content else palette.contentMuted,
                    animationSpec = if (reducedMotion) tween(0) else tween(180),
                    label = "LiquidSegmentText",
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .liquidPressScale(interactionSource, pressedScale = 0.94f)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = {
                                if (!isSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(index)
                                }
                            },
                        )
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                            contentDescription = label
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                ) {
                    val icon = icons?.getOrNull(index)
                    if (icon != null) {
                        Icon(
                            painter = icon,
                            contentDescription = null,
                            tint = textColor,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
