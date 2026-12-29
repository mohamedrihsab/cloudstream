package com.lagradost.cloudstream4.providers

import androidx.compose.runtime.Immutable
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream4.AppSettings

/**
 * Unified content-type filter taxonomy used across Search, For You, Provider Picker,
 * and Direct Streams. Extends raw [TvType] with smart classification for Sports and Radio.
 */
@Immutable
enum class ContentCategory(
    val label: String,
    val shortLabel: String,
    val isAdult: Boolean = false,
) {
    All("All", "All"),
    Movie("Movies", "Movie"),
    Series("Series", "Series"),
    Anime("Anime", "Anime"),
    Drama("Drama", "Drama"),
    Cartoon("Cartoons", "Cartoon"),
    Documentary("Documentary", "Docs"),
    Live("Live TV", "Live"),
    Sports("Sports", "Sports"),
    Radio("Radio", "Radio"),
    Music("Music", "Music"),
    Torrent("Torrents", "Torrent"),
    NSFW("NSFW (18+)", "18+", isAdult = true),
}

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
        TvType.Music,
        TvType.Audio,
        TvType.Podcast,
        TvType.AudioBook,
        TvType.Torrent,
        TvType.NSFW,
    )

    val nsfwOrdinalKey: String = TvType.NSFW.ordinal.toString()

    private val sportsRegex = Regex(
        """\b(sports?|football|soccer|nba|nfl|nhl|mlb|ufc|mma|f1|formula\s*1|cricket|ipl|t20|tennis|boxing|wwe|motogp|rugby|golf|espn|bein|dazn|sky\s*sports|euro\s*sport|star\s*sports|ten\s*sports|match\s*tv|laliga|premier\s*league|champions\s*league|bundesliga|serie\s*a|fifa|uefa)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val radioRegex = Regex(
        """\b(radio|fm\s*\d{2,3}|\d{2,3}\.\d\s*fm|am\s*radio|broadcast|talk\s*radio|internet\s*radio|podcast|audiobook|audio\s*stream|bbc\s*radio|sirius|npr)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val liveRegex = Regex(
        """\b(live\s*tv|live\s*stream|iptv|24/7|channel|hd\s*tv|news\s*live|on\s*air)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val musicRegex = Regex(
        """\b(music|concert|mtv|vevo|hits|playlist|songs?|album|audio\s*mix|lo-?fi)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun categoriesForSearch(nsfwEnabled: Boolean): List<ContentCategory> =
        if (nsfwEnabled) ContentCategory.entries
        else ContentCategory.entries.filterNot { it.isAdult }

    /**
     * Categories shown in For You — explicitly excludes NSFW per privacy/family-safe requirement.
     */
    fun categoriesForForYou(): List<ContentCategory> =
        ContentCategory.entries.filterNot { it.isAdult }

    fun isSportsContent(title: String?, providerName: String? = null, sectionHint: String? = null): Boolean =
        (!title.isNullOrBlank() && sportsRegex.containsMatchIn(title)) ||
            (!providerName.isNullOrBlank() && sportsRegex.containsMatchIn(providerName)) ||
            (!sectionHint.isNullOrBlank() && sportsRegex.containsMatchIn(sectionHint))

    fun isRadioContent(type: TvType?, title: String?, providerName: String? = null, sectionHint: String? = null): Boolean =
        type == TvType.Audio ||
            type == TvType.Podcast ||
            type == TvType.AudioBook ||
            (!title.isNullOrBlank() && radioRegex.containsMatchIn(title)) ||
            (!providerName.isNullOrBlank() && radioRegex.containsMatchIn(providerName)) ||
            (!sectionHint.isNullOrBlank() && radioRegex.containsMatchIn(sectionHint))

    fun matchesCategory(
        type: TvType?,
        title: String? = null,
        providerName: String? = null,
        sectionHint: String? = null,
        category: ContentCategory,
    ): Boolean = when (category) {
        ContentCategory.All -> true
        ContentCategory.Movie -> type == TvType.Movie || type == TvType.AnimeMovie
        ContentCategory.Series -> type == TvType.TvSeries || type == TvType.AsianDrama
        ContentCategory.Anime -> type == TvType.Anime || type == TvType.AnimeMovie || type == TvType.OVA
        ContentCategory.Drama -> type == TvType.AsianDrama
        ContentCategory.Cartoon -> type == TvType.Cartoon
        ContentCategory.Documentary -> type == TvType.Documentary
        ContentCategory.Live -> type == TvType.Live ||
            (!title.isNullOrBlank() && liveRegex.containsMatchIn(title)) ||
            (!providerName.isNullOrBlank() && liveRegex.containsMatchIn(providerName)) ||
            (!sectionHint.isNullOrBlank() && liveRegex.containsMatchIn(sectionHint))
        ContentCategory.Sports -> isSportsContent(title, providerName, sectionHint)
        ContentCategory.Radio -> isRadioContent(type, title, providerName, sectionHint)
        ContentCategory.Music -> type == TvType.Music ||
            (!title.isNullOrBlank() && musicRegex.containsMatchIn(title)) ||
            (!sectionHint.isNullOrBlank() && musicRegex.containsMatchIn(sectionHint))
        ContentCategory.Torrent -> type == TvType.Torrent
        ContentCategory.NSFW -> type == TvType.NSFW
    }

    fun matchesProviderCategory(api: MainAPI, category: ContentCategory): Boolean {
        if (category == ContentCategory.All) return true
        val types = api.supportedTypes
        return when (category) {
            ContentCategory.All -> true
            ContentCategory.Movie -> TvType.Movie in types || TvType.AnimeMovie in types
            ContentCategory.Series -> TvType.TvSeries in types || TvType.AsianDrama in types
            ContentCategory.Anime -> TvType.Anime in types || TvType.AnimeMovie in types || TvType.OVA in types
            ContentCategory.Drama -> TvType.AsianDrama in types
            ContentCategory.Cartoon -> TvType.Cartoon in types
            ContentCategory.Documentary -> TvType.Documentary in types
            ContentCategory.Live -> TvType.Live in types || liveRegex.containsMatchIn(api.name)
            ContentCategory.Sports -> TvType.Live in types || sportsRegex.containsMatchIn(api.name)
            ContentCategory.Radio -> TvType.Audio in types || TvType.Podcast in types || TvType.AudioBook in types || radioRegex.containsMatchIn(api.name)
            ContentCategory.Music -> TvType.Music in types || musicRegex.containsMatchIn(api.name)
            ContentCategory.Torrent -> TvType.Torrent in types
            ContentCategory.NSFW -> TvType.NSFW in types
        }
    }

    fun primaryCategoryBadge(
        type: TvType?,
        title: String? = null,
        providerName: String? = null,
        sectionHint: String? = null,
    ): String? = when {
        type == TvType.NSFW -> "NSFW"
        isRadioContent(type, title, providerName, sectionHint) -> "Radio"
        isSportsContent(title, providerName, sectionHint) -> "Sports"
        type == TvType.AnimeMovie -> "Anime Movie"
        type == TvType.Anime -> "Anime"
        type == TvType.OVA -> "OVA"
        type == TvType.Cartoon -> "Cartoon"
        type == TvType.AsianDrama -> "Drama"
        type == TvType.Documentary -> "Doc"
        type == TvType.Live -> "Live"
        type == TvType.Music -> "Music"
        type == TvType.Torrent -> "Torrent"
        type == TvType.TvSeries -> "Series"
        type == TvType.Movie -> "Movie"
        type == TvType.Video -> "Video"
        else -> null
    }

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
