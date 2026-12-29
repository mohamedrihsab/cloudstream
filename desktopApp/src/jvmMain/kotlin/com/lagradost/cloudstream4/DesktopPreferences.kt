package com.lagradost.cloudstream4

import com.mihon.common.preference.PreferenceData
import com.mihon.common.preference.PreferenceStore
import kotlinx.coroutines.flow.Flow

enum class DesktopPlayerKind(val displayName: String) {
    Inbuilt("Inbuilt Player (Recommended)"),
    Auto("Auto-detect External (MPV / VLC / Default)"),
    Mpv("MPV (External)"),
    Vlc("VLC Media Player (External)"),
    PotPlayer("PotPlayer (External)"),
    MpcHc("MPC-HC (External)"),
    Ffplay("FFplay (External)"),
    Custom("Custom Executable"),
    SystemDefault("System Default"),
}

/**
 * Desktop-only settings stored inside the same persistent [PreferenceStore] as [AppSettings].
 */
class DesktopPreferences(private val store: PreferenceStore = defaultPreferenceStore()) {
    val playerKind: PreferenceData<String> = store.getString("desktop_player_kind", DesktopPlayerKind.Inbuilt.name)
    val customPlayerPath: PreferenceData<String> = store.getString("desktop_custom_player_path", "")
    val customPlayerArgs: PreferenceData<String> = store.getString(
        "desktop_custom_player_args",
        "{url}"
    )
    val preferFullscreen: PreferenceData<Boolean> = store.getBoolean("desktop_player_fullscreen", false)
    val playerPreloadSeconds: PreferenceData<Int> = store.getInt("desktop_player_preload_sec", 20)
    val playerPreloadNextEpisode: PreferenceData<Boolean> = store.getBoolean("desktop_player_preload_next", true)
    val playerBrightnessPercent: PreferenceData<Int> = store.getInt("desktop_player_brightness_pct", 100)
    val playerVolumePercent: PreferenceData<Int> = store.getInt("desktop_player_volume_pct", 100)
    val playerDefaultSpeed: PreferenceData<String> = store.getString("desktop_player_default_speed", "1.0")
    val rememberWindowBounds: PreferenceData<Boolean> = store.getBoolean("desktop_remember_window", true)
    val defaultProviderName: PreferenceData<String> = store.getString("desktop_default_provider", "")
    val showHeroBanner: PreferenceData<Boolean> = store.getBoolean("desktop_show_hero_banner", true)
    val gridPosterSizeDp: PreferenceData<Int> = store.getInt("desktop_grid_poster_size_dp", 168)
    val hasCompletedSetup: PreferenceData<Boolean> = store.getBoolean("desktop_setup_completed", false)
    val searchTimeoutSeconds: PreferenceData<Int> = store.getInt("desktop_search_timeout_sec", 8)
    val searchGroupedByProvider: PreferenceData<Boolean> = store.getBoolean("desktop_search_grouped", true)
    val reduceMotion: PreferenceData<Boolean> = store.getBoolean("desktop_reduce_motion", false)
    val compactSidebar: PreferenceData<Boolean> = store.getBoolean("desktop_compact_sidebar", false)
    val pauseTasteLearning: PreferenceData<Boolean> = store.getBoolean("desktop_pause_taste_learning", false)
    val incognitoSearch: PreferenceData<Boolean> = store.getBoolean("desktop_incognito_search", false)
    val privateMode: PreferenceData<Boolean> = store.getBoolean("desktop_private_mode", false)
    val autoCheckUpdates: PreferenceData<Boolean> = store.getBoolean("desktop_auto_check_updates", true)
    val skippedUpdateTag: PreferenceData<String> = store.getString("desktop_skipped_update_tag", "")

    val playerKindChanges: Flow<String> get() = playerKind.changes()

    fun resolvedPlayerKind(): DesktopPlayerKind =
        runCatching { DesktopPlayerKind.valueOf(playerKind.get()) }.getOrDefault(DesktopPlayerKind.Inbuilt)

    fun isInbuiltPlayerPreferred(): Boolean = resolvedPlayerKind() == DesktopPlayerKind.Inbuilt

    fun resolveVisibleDefaultProvider(visibleNames: List<String>): String? {
        if (visibleNames.isEmpty()) return null
        val saved = defaultProviderName.get().takeIf { it.isNotBlank() }
        if (saved != null && saved in visibleNames) return saved
        val fallback = visibleNames.first()
        if (saved != null) {
            defaultProviderName.set(fallback)
        }
        return fallback
    }

    fun exportAll(): Map<String, String> =
        store.getAll().mapValues { (_, v) -> v?.toString().orEmpty() }

    fun importAll(values: Map<String, String>) {
        values.forEach { (key, value) ->
            when {
                key in knownBooleanKeys -> value.toBooleanStrictOrNull()?.let { store.getBoolean(key).set(it) }
                key in knownIntKeys -> value.toIntOrNull()?.let { store.getInt(key).set(it) }
                key in knownStringKeys -> store.getString(key).set(value)
                key in knownStringSetKeys -> {
                    // JvmPreferenceStore stores string sets as comma-separated Base64 tokens
                    store.getString(key).set(value)
                }
                else -> store.getString(key).set(value)
            }
        }
    }

    companion object {
        private val knownBooleanKeys = setOf(
            "desktop_player_fullscreen",
            "desktop_remember_window",
            "desktop_show_hero_banner",
            "desktop_setup_completed",
            "desktop_search_grouped",
            "desktop_reduce_motion",
            "desktop_compact_sidebar",
            "desktop_pause_taste_learning",
            "desktop_incognito_search",
            "desktop_private_mode",
            "desktop_player_preload_next",
            "desktop_auto_check_updates",
            "auto_update_plugins",
            "enable_nsfw_on_providers_key",
            "show_title_key",
            "show_rating_key",
            "jsdelivr_proxy_key",
        )
        private val knownIntKeys = setOf(
            "desktop_grid_poster_size_dp",
            "desktop_search_timeout_sec",
            "desktop_player_preload_sec",
            "desktop_player_brightness_pct",
            "desktop_player_volume_pct",
            "parallel_downloads_key",
        )
        private val knownStringKeys = setOf(
            "desktop_player_kind",
            "desktop_custom_player_path",
            "desktop_custom_player_args",
            "desktop_player_default_speed",
            "desktop_default_provider",
            "desktop_skipped_update_tag",
            "app_theme_key",
            "primary_color_key",
            "download_path_key",
        )
        private val knownStringSetKeys = setOf(
            "prefer_media_type_key_2",
            "provider_lang_key",
            "display_sub_key",
            "pref_filter_search_quality_key2",
        )
    }
}
