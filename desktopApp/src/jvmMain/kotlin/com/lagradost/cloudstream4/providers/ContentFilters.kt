package com.lagradost.cloudstream4.providers

import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream4.AppSettings

/**
 * Shared content and NSFW filtering helpers aligned with [ExtensionsViewModel2]'s
 * `preferredMedia` check (`TvType.NSFW.ordinal.toString()`).
 */
object ContentFilters {
    val selectableMediaTypes: List<TvType> = listOf(
        TvType.Movie,
        TvType.TvSeries,
        TvType.Anime,
        TvType.AnimeMovie,
        TvType.Cartoon,
        TvType.AsianDrama,
        TvType.Documentary,
        TvType.Live,
        TvType.OVA,
        TvType.Torrent,
        TvType.NSFW,
    )

    val nsfwOrdinalKey: String = TvType.NSFW.ordinal.toString()

    fun isNsfwEnabled(settings: AppSettings): Boolean =
        settings.provider.preferredMedia.get().contains(nsfwOrdinalKey)

    fun setNsfwEnabled(settings: AppSettings, enabled: Boolean) {
        val current = settings.provider.preferredMedia.get().toMutableSet()
        if (enabled) {
            current.add(nsfwOrdinalKey)
        } else {
            current.remove(nsfwOrdinalKey)
        }
        settings.provider.preferredMedia.set(current)
        settings.provider.enableNsfwOnProviders.set(enabled)
    }

    fun getSelectedMediaTypes(settings: AppSettings): Set<TvType> {
        val ordinals = settings.provider.preferredMedia.get()
        return TvType.entries.filterTo(linkedSetOf()) { it.ordinal.toString() in ordinals }
    }

    fun toggleMediaType(settings: AppSettings, type: TvType, enabled: Boolean) {
        val current = settings.provider.preferredMedia.get().toMutableSet()
        val key = type.ordinal.toString()
        if (enabled) current.add(key) else current.remove(key)
        settings.provider.preferredMedia.set(current)
        if (type == TvType.NSFW) {
            settings.provider.enableNsfwOnProviders.set(enabled)
        }
    }

    fun setSelectedMediaTypes(settings: AppSettings, types: Set<TvType>) {
        settings.provider.preferredMedia.set(types.mapTo(linkedSetOf()) { it.ordinal.toString() })
        settings.provider.enableNsfwOnProviders.set(TvType.NSFW in types)
    }

    fun isNsfwOnlyProvider(api: MainAPI): Boolean =
        api.supportedTypes.isNotEmpty() && api.supportedTypes.all { it == TvType.NSFW }

    fun filterVisibleProviders(
        providers: List<ProviderEntry>,
        nsfwEnabled: Boolean,
    ): List<ProviderEntry> = if (nsfwEnabled) {
        providers
    } else {
        providers.filterNot { isNsfwOnlyProvider(it.api) }
    }

    fun filterSearchItem(item: SearchResponse, nsfwEnabled: Boolean): Boolean =
        nsfwEnabled || item.type != TvType.NSFW
}
