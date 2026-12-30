package com.lagradost.cloudstream3.ui.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassTokens
import com.lagradost.cloudstream3.ui.designsystem.theme.SeasonalSnow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight, zero-allocation-per-frame optional seasonal snowflakes overlay.
 * Strictly gated to Dec 20 – Jan 15 inclusive via [SeasonalSnow].
 */
@Composable
fun SnowfallOverlay(
    enabled: Boolean,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val active = remember(enabled, reducedMotion) {
        enabled && !reducedMotion && SeasonalSnow.isSnowflakeSeasonNow()
    }
    if (!active) return

    val tokens = LocalGlassTokens.current
    val flakeColor = if (tokens.isLight) {
        Color(0xFF9FB8D9)
    } else {
        Color.White
    }

    val count = 38
    val state = remember {
        val rng = Random(20261220)
        SnowState(
            x = FloatArray(count) { rng.nextFloat() },
            y = FloatArray(count) { rng.nextFloat() },
            speedY = FloatArray(count) { 0.032f + rng.nextFloat() * 0.055f },
            radius = FloatArray(count) { 1.8f + rng.nextFloat() * 3.0f },
            alpha = FloatArray(count) { 0.28f + rng.nextFloat() * 0.44f },
            phase = FloatArray(count) { rng.nextFloat() * 6.28318f },
            drift = FloatArray(count) { 0.008f + rng.nextFloat() * 0.014f },
        )
    }

    var frameTimeNanos by remember { mutableLongStateOf(0L) }

    LaunchedEffect(active) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                val dtSec = if (lastNanos == 0L) 0f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = now
                if (dtSec > 0f) {
                    val t = now / 1_000_000_000f
                    for (i in 0 until count) {
                        var ny = state.y[i] + state.speedY[i] * dtSec
                        if (ny > 1.04f) ny = -0.04f
                        state.y[i] = ny
                        var nx = state.x[i] + sin(t * 0.9f + state.phase[i]) * state.drift[i] * dtSec
                        if (nx < -0.03f) nx = 1.03f
                        if (nx > 1.03f) nx = -0.03f
                        state.x[i] = nx
                    }
                }
                frameTimeNanos = now
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        // Read frameTimeNanos strictly inside draw phase to avoid recomposing parent tree
        val tick = frameTimeNanos
        if (tick < 0L) return@Canvas
        val w = size.width
        val h = size.height
        val d = density
        for (i in 0 until count) {
            drawCircle(
                color = flakeColor.copy(alpha = state.alpha[i]),
                radius = state.radius[i] * d * 0.55f,
                center = Offset(state.x[i] * w, state.y[i] * h),
            )
        }
    }
}

private class SnowState(
    val x: FloatArray,
    val y: FloatArray,
    val speedY: FloatArray,
    val radius: FloatArray,
    val alpha: FloatArray,
    val phase: FloatArray,
    val drift: FloatArray,
)
