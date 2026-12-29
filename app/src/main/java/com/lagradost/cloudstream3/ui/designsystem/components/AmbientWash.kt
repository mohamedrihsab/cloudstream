package com.lagradost.cloudstream3.ui.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.lagradost.cloudstream3.ui.designsystem.motion.GlassMotion
import com.lagradost.cloudstream3.ui.designsystem.motion.rememberIsReducedMotion
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassThemeConfig
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassTokens

/**
 * Dynamic poster-adaptive ambient color wash sitting behind scrolling content so
 * every Liquid Glass surface refracts living atmospheric color.
 */
@Composable
fun AmbientWash(
    primaryGlow: Color,
    secondaryGlow: Color,
    modifier: Modifier = Modifier,
) {
    val config = LocalGlassThemeConfig.current
    val tokens = LocalGlassTokens.current
    val reducedMotion = rememberIsReducedMotion()
    val spec = tween<Color>(
        durationMillis = if (reducedMotion) 0 else 650,
        easing = GlassMotion.SmoothEase,
    )
    val c1 by animateColorAsState(
        targetValue = if (config.ambientGlowEnabled) primaryGlow else Color.Transparent,
        animationSpec = spec,
        label = "AmbientPrimary",
    )
    val c2 by animateColorAsState(
        targetValue = if (config.ambientGlowEnabled) secondaryGlow else Color.Transparent,
        animationSpec = spec,
        label = "AmbientSecondary",
    )
    val accentGlow by animateColorAsState(
        targetValue = if (config.ambientGlowEnabled) tokens.accent else Color.Transparent,
        animationSpec = spec,
        label = "AmbientAccent",
    )
    val baseAlpha = if (tokens.isLight) 0.20f else 0.34f

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = tokens.background)
        if (!config.ambientGlowEnabled) return@Canvas
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(c1.copy(alpha = baseAlpha), Color.Transparent),
                center = Offset(size.width * 0.16f, size.height * 0.08f),
                radius = size.width * 0.92f,
            ),
            radius = size.width * 0.92f,
            center = Offset(size.width * 0.16f, size.height * 0.08f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(c2.copy(alpha = baseAlpha * 0.72f), Color.Transparent),
                center = Offset(size.width * 0.88f, size.height * 0.28f),
                radius = size.width * 0.78f,
            ),
            radius = size.width * 0.78f,
            center = Offset(size.width * 0.88f, size.height * 0.28f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentGlow.copy(alpha = baseAlpha * 0.45f), Color.Transparent),
                center = Offset(size.width * 0.42f, size.height * 0.88f),
                radius = size.width * 0.75f,
            ),
            radius = size.width * 0.75f,
            center = Offset(size.width * 0.42f, size.height * 0.88f),
        )
    }
}
