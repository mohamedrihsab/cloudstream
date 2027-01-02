package com.lagradost.cloudstream3.ui.designsystem.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedCornerStyle
import com.kyant.shapes.RoundedRectangle
import com.lagradost.cloudstream3.ui.designsystem.motion.GlassMotion

@Immutable
data class GlassTokens(
    val background: Color,
    val backgroundElevated: Color,
    val foreground: Color,
    val foregroundMuted: Color,
    val foregroundDim: Color,
    val accent: Color,
    val onAccent: Color,
    val glassFillTop: Color,
    val glassFillBottom: Color,
    val glassHeavy: Color,
    val rimHighlight: Color,
    val rimMid: Color,
    val rimLow: Color,
    val sheen: Color,
    val lensTop: Color,
    val lensBottom: Color,
    val scrimBottom: Color,
    val isLight: Boolean,
)

/** G2 Continuous squircle shape tokens matching the approved iOS 26 aesthetic. */
object GlassShapes {
    val Pill = Capsule(RoundedCornerStyle.Continuous)
    val Card = RoundedRectangle(20.dp, RoundedCornerStyle.Continuous)
    val CardLarge = RoundedRectangle(26.dp, RoundedCornerStyle.Continuous)
    val Sheet = RoundedRectangle(34.dp, RoundedCornerStyle.Continuous)
    val Poster = RoundedRectangle(18.dp, RoundedCornerStyle.Continuous)
    val MiniThumb = RoundedRectangle(12.dp, RoundedCornerStyle.Continuous)
}

private val GlassTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 32.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
    ),
    headlineSmall = TextStyle(
        fontSize = 24.sp,
        lineHeight = 29.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.25).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.15).sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 13.5.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.Medium,
    ),
)

val LocalGlassThemeConfig = compositionLocalOf { GlassThemeConfig() }
val LocalGlassTokens = compositionLocalOf {
    buildGlassTokens(GlassThemeConfig(), Color(0xFF63B3FF), Color(0xFF04111F))
}
val LocalAppBackdrop = compositionLocalOf<LayerBackdrop?> { null }
/** True inside any Modifier.layerBackdrop subtree; prevents cyclic RenderNode self-sampling crashes. */
val LocalInBackdropScope = compositionLocalOf { false }

private fun buildGlassTokens(
    config: GlassThemeConfig,
    accent: Color,
    onAccent: Color,
): GlassTokens {
    val solid = config.reduceTransparency
    val onAccentLight = if (onAccent != Color.Unspecified) onAccent else Color.White
    return when (config.finish) {
        GlassFinish.ObsidianDark -> GlassTokens(
            background = Color(0xFF05060A),
            backgroundElevated = Color(0xFF101521),
            foreground = Color(0xFFF4F7FC),
            foregroundMuted = Color(0xCCE2EAF8),
            foregroundDim = Color(0x99CEDAF0),
            accent = accent,
            onAccent = onAccent,
            glassFillTop = if (solid) Color(0xFF151A27) else Color(0xCC1E2434),
            glassFillBottom = if (solid) Color(0xFF0E121C) else Color(0xDB0E111A),
            glassHeavy = if (solid) Color(0xFF111521) else Color(0xED10141F),
            rimHighlight = Color.White.copy(alpha = if (solid) 0.22f else 0.30f),
            rimMid = Color.White.copy(alpha = 0.14f),
            rimLow = Color.White.copy(alpha = 0.06f),
            sheen = if (solid) Color.Transparent else Color.White.copy(alpha = 0.09f),
            lensTop = Color.White.copy(alpha = 0.26f),
            lensBottom = accent.copy(alpha = 0.22f),
            scrimBottom = Color(0xFF05060A),
            isLight = false,
        )

        GlassFinish.ClearOptical -> GlassTokens(
            background = Color(0xFF0A101D),
            backgroundElevated = Color(0xFF141E36),
            foreground = Color(0xFFF8FBFF),
            foregroundMuted = Color(0xDCEEF5FF),
            foregroundDim = Color(0xA6DCE8FA),
            accent = accent,
            onAccent = onAccent,
            glassFillTop = if (solid) Color(0xFF17223B) else Color(0xB8182644),
            glassFillBottom = if (solid) Color(0xFF10192D) else Color(0xCC101A30),
            glassHeavy = if (solid) Color(0xFF141E36) else Color(0xE6111B31),
            rimHighlight = Color.White.copy(alpha = if (solid) 0.34f else 0.50f),
            rimMid = Color.White.copy(alpha = 0.24f),
            rimLow = Color(0xFFB4DCFF).copy(alpha = 0.20f),
            sheen = if (solid) Color.Transparent else Color.White.copy(alpha = 0.14f),
            lensTop = Color.White.copy(alpha = 0.34f),
            lensBottom = accent.copy(alpha = 0.26f),
            scrimBottom = Color(0xFF0A101D),
            isLight = false,
        )

        GlassFinish.FrostedLight -> GlassTokens(
            background = Color(0xFFEEF2F8),
            backgroundElevated = Color(0xFFFFFFFF),
            foreground = Color(0xFF0D1321),
            foregroundMuted = Color(0xCC141E34),
            foregroundDim = Color(0x99141E34),
            accent = accent,
            onAccent = onAccentLight,
            glassFillTop = if (solid) Color.White else Color(0xE6FFFFFF),
            glassFillBottom = if (solid) Color(0xFFE6ECF6) else Color(0xDCF0F5FF),
            glassHeavy = if (solid) Color.White else Color(0xF5F7FAFF),
            rimHighlight = Color.White.copy(alpha = 0.96f),
            rimMid = Color(0xFF121C30).copy(alpha = 0.16f),
            rimLow = Color(0xFF121C30).copy(alpha = 0.10f),
            sheen = if (solid) Color.Transparent else Color.White.copy(alpha = 0.22f),
            lensTop = Color.White.copy(alpha = 0.96f),
            lensBottom = accent.copy(alpha = 0.20f),
            scrimBottom = Color(0xFFEEF2F8),
            isLight = true,
        )

        GlassFinish.AmoledVoid -> GlassTokens(
            background = Color(0xFF000000),
            backgroundElevated = Color(0xFF0B0C11),
            foreground = Color(0xFFF7F8FB),
            foregroundMuted = Color(0xCCE2E6F0),
            foregroundDim = Color(0x99C4CCDE),
            accent = accent,
            onAccent = onAccent,
            glassFillTop = if (solid) Color(0xFF111218) else Color(0xDB15171F),
            glassFillBottom = if (solid) Color(0xFF090A0E) else Color(0xE808090D),
            glassHeavy = if (solid) Color(0xFF0D0E12) else Color(0xF20B0C11),
            rimHighlight = Color.White.copy(alpha = 0.24f),
            rimMid = Color.White.copy(alpha = 0.11f),
            rimLow = Color.White.copy(alpha = 0.05f),
            sheen = if (solid) Color.Transparent else Color.White.copy(alpha = 0.07f),
            lensTop = Color.White.copy(alpha = 0.22f),
            lensBottom = accent.copy(alpha = 0.24f),
            scrimBottom = Color(0xFF000000),
            isLight = false,
        )
    }
}

@Composable
private fun animateGlassTokens(target: GlassTokens, instant: Boolean): GlassTokens {
    val spec = tween<Color>(durationMillis = if (instant) 0 else GlassMotion.ColorMorphMs, easing = GlassMotion.SmoothEase)
    return GlassTokens(
        background = animateColorAsState(target.background, spec, label = "gt_bg").value,
        backgroundElevated = animateColorAsState(target.backgroundElevated, spec, label = "gt_bge").value,
        foreground = animateColorAsState(target.foreground, spec, label = "gt_fg").value,
        foregroundMuted = animateColorAsState(target.foregroundMuted, spec, label = "gt_fgm").value,
        foregroundDim = animateColorAsState(target.foregroundDim, spec, label = "gt_fgd").value,
        accent = animateColorAsState(target.accent, spec, label = "gt_acc").value,
        onAccent = animateColorAsState(target.onAccent, spec, label = "gt_oacc").value,
        glassFillTop = animateColorAsState(target.glassFillTop, spec, label = "gt_ft").value,
        glassFillBottom = animateColorAsState(target.glassFillBottom, spec, label = "gt_fb").value,
        glassHeavy = animateColorAsState(target.glassHeavy, spec, label = "gt_hv").value,
        rimHighlight = animateColorAsState(target.rimHighlight, spec, label = "gt_rh").value,
        rimMid = animateColorAsState(target.rimMid, spec, label = "gt_rm").value,
        rimLow = animateColorAsState(target.rimLow, spec, label = "gt_rl").value,
        sheen = animateColorAsState(target.sheen, spec, label = "gt_sh").value,
        lensTop = animateColorAsState(target.lensTop, spec, label = "gt_lt").value,
        lensBottom = animateColorAsState(target.lensBottom, spec, label = "gt_lb").value,
        scrimBottom = animateColorAsState(target.scrimBottom, spec, label = "gt_sc").value,
        isLight = target.isLight,
    )
}

/**
 * Root theme provider for the cohesive Jetpack Compose Liquid Glass phone app.
 * Automatically resolves Material You wallpaper accent on Android 12+ when selected,
 * smoothly morphs every token in-place, and supplies [LocalAppBackdrop].
 */
@Composable
fun LiquidGlassTheme(
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val config by GlassThemeStore.config.collectAsState()
    val backdrop = rememberLayerBackdrop()

    val (resolvedAccent, resolvedOnAccent) = remember(config.accent, config.finish, context) {
        if (config.accent.isDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val scheme = if (config.finish.isLight) {
                dynamicLightColorScheme(context)
            } else {
                dynamicDarkColorScheme(context)
            }
            scheme.primary to scheme.onPrimary
        } else {
            config.accent.color to config.accent.onColor
        }
    }

    val rawTokens = remember(config, resolvedAccent, resolvedOnAccent) {
        buildGlassTokens(config, resolvedAccent, resolvedOnAccent)
    }
    val tokens = animateGlassTokens(rawTokens, instant = config.reducedMotionOverride)

    val colorScheme: ColorScheme = remember(tokens) {
        if (tokens.isLight) {
            lightColorScheme(
                primary = tokens.accent,
                onPrimary = tokens.onAccent,
                background = tokens.background,
                onBackground = tokens.foreground,
                surface = tokens.backgroundElevated,
                onSurface = tokens.foreground,
                surfaceContainerLowest = tokens.background,
                surfaceContainerLow = tokens.backgroundElevated,
                surfaceContainer = Color(0xFFF3F6FC),
                surfaceContainerHigh = Color(0xFFE7ECF6),
                surfaceContainerHighest = Color(0xFFDCE4F2),
                surfaceVariant = Color(0xFFE2E8F4),
                onSurfaceVariant = tokens.foregroundMuted,
                outlineVariant = tokens.rimMid,
            )
        } else {
            darkColorScheme(
                primary = tokens.accent,
                onPrimary = tokens.onAccent,
                background = tokens.background,
                onBackground = tokens.foreground,
                surface = tokens.backgroundElevated,
                onSurface = tokens.foreground,
                surfaceContainerLowest = tokens.background,
                surfaceContainerLow = tokens.backgroundElevated,
                surfaceContainer = tokens.backgroundElevated,
                surfaceContainerHigh = Color(0xFF1A2133),
                surfaceContainerHighest = Color(0xFF232C42),
                surfaceVariant = Color(0xFF1B2234),
                onSurfaceVariant = tokens.foregroundMuted,
                outlineVariant = tokens.rimMid,
            )
        }
    }

    CompositionLocalProvider(
        LocalGlassThemeConfig provides config,
        LocalGlassTokens provides tokens,
        LocalAppBackdrop provides backdrop,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = GlassTypography,
            content = content,
        )
    }
}
