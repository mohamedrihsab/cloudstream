package com.lagradost.cloudstream3.ui.designsystem.motion

import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassThemeConfig
import kotlin.math.abs

/**
 * Shared spring physics and easing curves for iOS 26-inspired Liquid Glass motion.
 */
object GlassMotion {
    val SmoothEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    fun <T> lensSpring(reducedMotion: Boolean): AnimationSpec<T> =
        if (reducedMotion) tween(0) else spring(
            dampingRatio = 0.72f,
            stiffness = 380f,
        )

    fun pressSpring(reducedMotion: Boolean): AnimationSpec<Float> =
        if (reducedMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        )

    fun sheetSpring(reducedMotion: Boolean): AnimationSpec<Float> =
        if (reducedMotion) tween(0) else spring(
            dampingRatio = 0.80f,
            stiffness = 320f,
        )

    const val ColorMorphMs = 300
    const val ScreenEnterMs = 300
    const val ScreenExitMs = 220

    /**
     * Converts horizontal drag velocity/delta into subtle liquid capsule stretch factors.
     */
    fun lensStretchForVelocity(velocityFraction: Float): Pair<Float, Float> {
        val v = abs(velocityFraction).coerceIn(0f, 1f)
        val scaleX = 1f + v * 0.14f
        val scaleY = 1f + v * 0.04f
        return scaleX to scaleY
    }

    /** Unique shared-element transition key for poster -> detail hero morphing. */
    fun posterKey(apiName: String, url: String): String = "poster:$apiName:$url"
}

/**
 * Returns true if either the user turned on Reduced Motion in Theme Studio
 * or the Android system animator duration scale is disabled.
 */
@Composable
fun rememberIsReducedMotion(): Boolean {
    val context = LocalContext.current
    val override = LocalGlassThemeConfig.current.reducedMotionOverride
    val systemReduced = remember(context) { isSystemReducedMotion(context) }
    return override || systemReduced
}

/**
 * Returns true when Android battery saver is active so glass effects can throttle automatically.
 */
@Composable
fun rememberIsPowerSaveMode(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isPowerSaveMode == true
        }.getOrDefault(false)
    }
}

private fun isSystemReducedMotion(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f
}.getOrDefault(false)

/**
 * Draw-phase-only spring press scale (`graphicsLayer`) — zero relayout or recomposition jank.
 */
@Composable
fun Modifier.glassPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.955f,
): Modifier {
    val reducedMotion = rememberIsReducedMotion()
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = GlassMotion.pressSpring(reducedMotion),
        label = "GlassPressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
