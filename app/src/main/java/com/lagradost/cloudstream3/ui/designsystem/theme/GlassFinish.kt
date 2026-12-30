package com.lagradost.cloudstream3.ui.designsystem.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Dual-mode Liquid Glass material finishes aligned with the approved design spec.
 * All finishes morph instantaneously in-place without recreating the Activity.
 */
enum class GlassFinish(
    val id: String,
    val displayName: String,
    val isLight: Boolean,
) {
    ObsidianDark(id = "obsidian", displayName = "Obsidian Black", isLight = false),
    ClearOptical(id = "clear", displayName = "Clear Optics", isLight = false),
    FrostedLight(id = "light", displayName = "Ice Frost", isLight = true),
    AmoledVoid(id = "amoled", displayName = "AMOLED Black", isLight = false);

    companion object {
        fun fromId(id: String?): GlassFinish =
            entries.firstOrNull { it.id == id } ?: ObsidianDark
    }
}

/**
 * Date gate for the optional winter snowflakes animation (Dec 20 through Jan 15 inclusive).
 */
object SeasonalSnow {
    fun isSnowflakeSeason(monthOneBased: Int, dayOfMonth: Int): Boolean =
        (monthOneBased == 12 && dayOfMonth >= 20) || (monthOneBased == 1 && dayOfMonth <= 15)

    fun isSnowflakeSeasonNow(): Boolean {
        val cal = java.util.Calendar.getInstance()
        return isSnowflakeSeason(
            monthOneBased = cal.get(java.util.Calendar.MONTH) + 1,
            dayOfMonth = cal.get(java.util.Calendar.DAY_OF_MONTH),
        )
    }
}

/**
 * Curated accent palettes for Theme Studio (+ dynamic Material You on API 31+).
 */
enum class GlassAccent(
    val id: String,
    val displayName: String,
    val color: Color,
    val onColor: Color,
    val isDynamic: Boolean = false,
) {
    IceBlue("ice_blue", "Ice Blue", Color(0xFF63B3FF), Color(0xFF04111F)),
    CinemaGold("cinema_gold", "Cinema Gold", Color(0xFFF5B856), Color(0xFF1A1002)),
    IrisViolet("iris_violet", "Iris Violet", Color(0xFFA78BFA), Color(0xFF120826)),
    CoralPulse("coral_pulse", "Coral Pulse", Color(0xFFFF7A6B), Color(0xFF210704)),
    Emerald("emerald", "Emerald", Color(0xFF34D399), Color(0xFF021C12)),
    RoseQuartz("rose_quartz", "Rose Quartz", Color(0xFFF472B6), Color(0xFF230516)),
    MaterialYou("material_you", "Wallpaper", Color(0xFF63B3FF), Color(0xFF04111F), isDynamic = true);

    companion object {
        fun fromId(id: String?): GlassAccent =
            entries.firstOrNull { it.id == id } ?: IceBlue
    }
}

@Immutable
data class GlassThemeConfig(
    val finish: GlassFinish = GlassFinish.ObsidianDark,
    val accent: GlassAccent = GlassAccent.IceBlue,
    val blurRadiusDp: Float = 24f,
    val refractionStrength: Float = 0.72f,
    val ambientGlowEnabled: Boolean = true,
    val reduceTransparency: Boolean = false,
    val lowPowerGlass: Boolean = false,
    val reducedMotionOverride: Boolean = false,
    val snowflakesEnabled: Boolean = false,
)

/**
 * Process-scoped reactive store for the Theme Studio engine.
 * Persists changes to SharedPreferences asynchronously and broadcasts via [StateFlow].
 */
object GlassThemeStore {
    private const val PREFS_NAME = "liquid_glass_theme_prefs"
    private const val KEY_FINISH = "finish"
    private const val KEY_ACCENT = "accent"
    private const val KEY_BLUR = "blur_dp"
    private const val KEY_REFRACT = "refract"
    private const val KEY_AMBIENT = "ambient_glow"
    private const val KEY_REDUCE_TRANS = "reduce_transparency"
    private const val KEY_LOW_POWER = "low_power_glass"
    private const val KEY_REDUCED_MOTION = "reduced_motion"
    private const val KEY_SNOWFLAKES = "snowflakes_enabled"

    private val _config = MutableStateFlow(GlassThemeConfig())
    val config: StateFlow<GlassThemeConfig> = _config.asStateFlow()

    @Volatile
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        val appContext = context.applicationContext
        val sp = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        _config.update {
            GlassThemeConfig(
                finish = GlassFinish.fromId(sp.getString(KEY_FINISH, GlassFinish.ObsidianDark.id)),
                accent = GlassAccent.fromId(sp.getString(KEY_ACCENT, GlassAccent.IceBlue.id)),
                blurRadiusDp = sp.getFloat(KEY_BLUR, 24f).coerceIn(0f, 36f),
                refractionStrength = sp.getFloat(KEY_REFRACT, 0.72f).coerceIn(0f, 1f),
                ambientGlowEnabled = sp.getBoolean(KEY_AMBIENT, true),
                reduceTransparency = sp.getBoolean(KEY_REDUCE_TRANS, false),
                lowPowerGlass = sp.getBoolean(KEY_LOW_POWER, false),
                reducedMotionOverride = sp.getBoolean(KEY_REDUCED_MOTION, false),
                snowflakesEnabled = sp.getBoolean(KEY_SNOWFLAKES, false),
            )
        }
    }

    fun update(transform: (GlassThemeConfig) -> GlassThemeConfig) {
        _config.update { current ->
            transform(current).also { next -> persist(next) }
        }
    }

    fun setFinish(finish: GlassFinish) = update { it.copy(finish = finish) }
    fun setAccent(accent: GlassAccent) = update { it.copy(accent = accent) }
    fun setBlurRadius(dp: Float) = update { it.copy(blurRadiusDp = dp.coerceIn(0f, 36f)) }
    fun setRefraction(value: Float) = update { it.copy(refractionStrength = value.coerceIn(0f, 1f)) }
    fun setAmbientGlow(enabled: Boolean) = update { it.copy(ambientGlowEnabled = enabled) }
    fun setReduceTransparency(enabled: Boolean) = update { it.copy(reduceTransparency = enabled) }
    fun setLowPowerGlass(enabled: Boolean) = update { it.copy(lowPowerGlass = enabled) }
    fun setReducedMotion(enabled: Boolean) = update { it.copy(reducedMotionOverride = enabled) }
    fun setSnowflakesEnabled(enabled: Boolean) = update { it.copy(snowflakesEnabled = enabled) }

    private fun persist(value: GlassThemeConfig) {
        prefs?.edit()?.apply {
            putString(KEY_FINISH, value.finish.id)
            putString(KEY_ACCENT, value.accent.id)
            putFloat(KEY_BLUR, value.blurRadiusDp)
            putFloat(KEY_REFRACT, value.refractionStrength)
            putBoolean(KEY_AMBIENT, value.ambientGlowEnabled)
            putBoolean(KEY_REDUCE_TRANS, value.reduceTransparency)
            putBoolean(KEY_LOW_POWER, value.lowPowerGlass)
            putBoolean(KEY_REDUCED_MOTION, value.reducedMotionOverride)
            putBoolean(KEY_SNOWFLAKES, value.snowflakesEnabled)
            apply()
        }
    }
}
