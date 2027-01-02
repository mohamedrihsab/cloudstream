package com.lagradost.cloudstream3.ui.designsystem.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.lagradost.cloudstream3.ui.designsystem.motion.GlassMotion
import com.lagradost.cloudstream3.ui.designsystem.motion.glassPressScale
import com.lagradost.cloudstream3.ui.designsystem.motion.rememberIsPowerSaveMode
import com.lagradost.cloudstream3.ui.designsystem.motion.rememberIsReducedMotion
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassShapes
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalAppBackdrop
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassThemeConfig
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassTokens
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalInBackdropScope

/**
 * Core Liquid Glass surface modifier backed by Kyant0 Backdrop 2.0.1.
 * - API 33+: live backdrop capture + vibrancy + GPU blur + AGSL SDF lens refraction + highlight
 * - API 31–32: live backdrop capture + vibrancy + GPU blur + directional specular rim
 * - API 23–30 (incl. Android 11): multi-layered optical frosted glass with high-craft bevel rim
 *   (and respects Reduce Transparency & Low-Power Glass automatically).
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape = GlassShapes.Card,
    elevated: Boolean = true,
    useLens: Boolean = true,
    accentBorder: Boolean = false,
    heavy: Boolean = false,
): Modifier {
    val config = LocalGlassThemeConfig.current
    val tokens = LocalGlassTokens.current
    val inBackdropScope = LocalInBackdropScope.current
    val backdrop = if (inBackdropScope) null else LocalAppBackdrop.current
    val powerSave = rememberIsPowerSaveMode()
    val density = LocalDensity.current

    val effectiveBlurDp = when {
        config.reduceTransparency -> 0f
        config.lowPowerGlass || powerSave -> config.blurRadiusDp.coerceAtMost(8f)
        else -> config.blurRadiusDp
    }
    val effectiveRefract = when {
        config.reduceTransparency || config.lowPowerGlass || powerSave -> 0f
        else -> config.refractionStrength
    }

    val blurPx = with(density) { effectiveBlurDp.dp.toPx() }
    val lensHeightPx = with(density) { (10f + 10f * effectiveRefract).dp.toPx() }
    val lensAmountPx = with(density) { (18f + 18f * effectiveRefract).dp.toPx() }

    val fillTop = if (heavy) tokens.glassHeavy else tokens.glassFillTop
    val fillBottom = if (heavy) tokens.glassHeavy else tokens.glassFillBottom

    val rimBrush = remember(tokens, accentBorder) {
        Brush.linearGradient(
            colors = listOf(
                if (accentBorder) tokens.accent.copy(alpha = 0.72f) else tokens.rimHighlight,
                tokens.rimMid,
                tokens.accent.copy(alpha = if (accentBorder) 0.35f else 0.14f),
                tokens.rimLow,
            ),
            start = Offset.Zero,
            end = Offset.Infinite,
        )
    }

    val canUseBackdrop = backdrop != null &&
        !config.reduceTransparency &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val base = if (canUseBackdrop) {
        this.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                if (blurPx > 0.5f) {
                    blur(blurPx)
                }
                if (useLens && effectiveRefract > 0.05f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    lens(
                        refractionHeight = lensHeightPx,
                        refractionAmount = lensAmountPx,
                        chromaticAberration = effectiveRefract > 0.45f,
                    )
                }
            },
            highlight = {
                if (effectiveRefract > 0.05f) Highlight.Default else null
            },
            shadow = {
                if (elevated) Shadow.Default else null
            },
            onDrawSurface = {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(fillTop, fillBottom),
                    ),
                )
            },
        )
    } else {
        this
            .then(
                if (elevated) {
                    Modifier.shadow(
                        elevation = 12.dp,
                        shape = shape,
                        ambientColor = Color.Black.copy(alpha = if (tokens.isLight) 0.16f else 0.55f),
                        spotColor = Color.Black.copy(alpha = if (tokens.isLight) 0.20f else 0.65f),
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(fillTop, fillBottom),
                ),
                shape = shape,
            )
    }

    return base
        .drawWithContent {
            // Draw optical specular sheen underneath foreground text/icons so contrast stays crisp.
            if (tokens.sheen != Color.Transparent) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(tokens.sheen, Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.46f,
                    ),
                )
            }
            drawContent()
        }
        .border(width = 1.dp, brush = rimBrush, shape = shape)
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = GlassShapes.Card,
    elevated: Boolean = true,
    useLens: Boolean = false,
    accentBorder: Boolean = false,
    heavy: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.liquidGlass(
            shape = shape,
            elevated = elevated,
            useLens = useLens,
            accentBorder = accentBorder,
            heavy = heavy,
        ),
        content = content,
    )
}

@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    painter: Painter? = null,
    size: Dp = 44.dp,
    tint: Color? = null,
    active: Boolean = false,
) {
    val tokens = LocalGlassTokens.current
    val interaction = remember { MutableInteractionSource() }
    val resolvedTint = tint ?: if (active) tokens.accent else tokens.foreground

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .glassPressScale(interaction, pressedScale = 0.92f)
            .liquidGlass(shape = GlassShapes.Pill, elevated = true, useLens = true, accentBorder = active)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = resolvedTint,
                modifier = Modifier.size(20.dp),
            )
        } else if (painter != null) {
            Icon(
                painter = painter,
                contentDescription = null,
                tint = resolvedTint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun GlassPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    leadingIcon: ImageVector? = null,
    height: Dp = 44.dp,
) {
    val tokens = LocalGlassTokens.current
    val interaction = remember { MutableInteractionSource() }

    val contentColor = if (primary) tokens.onAccent else tokens.foreground
    val surfaceModifier = if (primary) {
        Modifier
            .clip(GlassShapes.Pill)
            .background(tokens.accent, GlassShapes.Pill)
    } else {
        Modifier.liquidGlass(shape = GlassShapes.Pill, elevated = true, useLens = true)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        modifier = modifier
            .heightIn(min = height)
            .glassPressScale(interaction, pressedScale = 0.95f)
            .then(surfaceModifier)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
fun GlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val reducedMotion = rememberIsReducedMotion()
    val interaction = remember { MutableInteractionSource() }
    val fg by animateColorAsState(
        targetValue = if (selected) tokens.onAccent else tokens.foreground,
        animationSpec = tween(if (reducedMotion) 0 else 200, easing = GlassMotion.SmoothEase),
        label = "GlassChipFg",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .glassPressScale(interaction, pressedScale = 0.94f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics {
                this.selected = selected
                this.role = Role.Tab
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .height(36.dp)
                .then(
                    if (selected) {
                        Modifier
                            .clip(GlassShapes.Pill)
                            .background(tokens.accent, GlassShapes.Pill)
                    } else {
                        Modifier.liquidGlass(shape = GlassShapes.Pill, elevated = false, useLens = false)
                    }
                )
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                maxLines = 1,
            )
        }
    }
}
