package com.lagradost.cloudstream3.recommendations

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.lagradost.cloudstream3.APIHolder.apis
import com.lagradost.cloudstream3.CloudStreamApp.Companion.getKey
import com.lagradost.cloudstream3.CloudStreamApp.Companion.getKeys
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.ui.WatchType
import com.lagradost.cloudstream3.ui.search.SEARCH_HISTORY_KEY
import com.lagradost.cloudstream3.ui.search.SearchHistoryItem
import com.lagradost.cloudstream3.utils.AppContextUtils.filterProviderByPreferredMedia
import com.lagradost.cloudstream3.utils.DataStoreHelper
import com.lagradost.cloudstream3.utils.DataStoreHelper.currentAccount
import com.lagradost.cloudstream3.utils.DataStoreHelper.getAllWatchStateIds
import com.lagradost.cloudstream3.utils.DataStoreHelper.getBookmarkedData
import com.lagradost.cloudstream3.utils.DataStoreHelper.getResultWatchState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/**
 * Safe content categories shown in For You (NSFW is strictly excluded).
 */
enum class ForYouCategory(@StringRes val labelRes: Int) {
    All(R.string.for_you_cat_all),
    Movies(R.string.for_you_cat_movies),
    Series(R.string.for_you_cat_series),
    Anime(R.string.for_you_cat_anime),
    Documentary(R.string.for_you_cat_documentary),
    Live(R.string.for_you_cat_live),
    Sports(R.string.for_you_cat_sports),
}

@Immutable
data class WeightedLabel(
    val label: String,
    val score: Double,
)

@Immutable
data class ComputedTasteProfile(
    val topGenres: ImmutableList<WeightedLabel> = persistentListOf(),
    val topActors: ImmutableList<WeightedLabel> = persistentListOf(),
    val topLanguages: ImmutableList<WeightedLabel> = persistentListOf(),
    val topDecades: ImmutableList<WeightedLabel> = persistentListOf(),
    val topKeywords: ImmutableList<String> = persistentListOf(),
    val totalSignals: Int = 0,
    val isColdStart: Boolean = true,
)

sealed interface RecommendationReason {
    data class MatchedSignals(val summary: String) : RecommendationReason
    data class WithActor(val actor: String) : RecommendationReason
    data class KeywordMatch(val keyword: String) : RecommendationReason
    data class SimilarTo(val sourceTitle: String) : RecommendationReason
    data class TopRated(val scoreFormatted: String) : RecommendationReason
    data class Trending(val apiName: String) : RecommendationReason
}

@Immutable
data class RecommendationCandidate(
    val itemId: String,
    val title: String,
    val url: String,
    val apiName: String,
    val type: String,
    val category: ForYouCategory,
    val posterUrl: String?,
    val year: Int?,
    val score: Double?,
    val language: String,
    val genres: ImmutableList<String>,
    val actors: ImmutableList<String>,
    val matchScore: Double,
    val matchPercent: Int,
    val reason: RecommendationReason,
    val sourceTitle: String? = null,
    val searchResponse: SearchResponse? = null,
)

sealed interface RecommendationSectionKind {
    data object Popular : RecommendationSectionKind
    data object TopPicks : RecommendationSectionKind
    data class BecauseViewed(val anchorTitle: String?) : RecommendationSectionKind
    data class MoreGenre(val genre: String) : RecommendationSectionKind
    data class ProviderHighlights(val providerName: String) : RecommendationSectionKind
}

@Immutable
data class RecommendationSection(
    val key: String,
    val kind: RecommendationSectionKind,
    val items: ImmutableList<RecommendationCandidate>,
)

@Immutable
data class RecommendationFeed(
    val profile: ComputedTasteProfile,
    val allCandidates: ImmutableList<RecommendationCandidate>,
    val sections: ImmutableList<RecommendationSection>,
    val categoryCounts: ImmutableMap<ForYouCategory, Int>,
    val totalScoredCandidates: Int,
    val usedProviderCount: Int,
)

object AndroidRecommendationEngine {

    private val stopWords = setOf(
        "the", "and", "for", "with", "from", "that", "this", "season", "episode",
        "movie", "series", "watch", "online", "free", "hd", "4k", "part", "new",
    )

    private val nsfwKeywords = setOf(
        "nsfw", "hentai", "porn", "xxx", "erotica", "erotic", "ecchi",
        "jav", "adult", "18+", "onlyfans", "camgirl", "milf", "nude",
    )

    private val nsfwWordRegex = Regex("\\b(nsfw|hentai|porn|xxx|jav|erotica|erotic|ecchi|18\\+|onlyfans)\\b", RegexOption.IGNORE_CASE)

    fun isNsfwText(title: String?, tags: List<String>?): Boolean {
        if (!title.isNullOrBlank() && nsfwWordRegex.containsMatchIn(title)) return true
        if (!tags.isNullOrEmpty()) {
            for (tag in tags) {
                val lower = tag.trim().lowercase(Locale.ROOT)
                if (lower in nsfwKeywords || nsfwWordRegex.containsMatchIn(lower)) return true
            }
        }
        return false
    }

    fun isNsfwProvider(provider: MainAPI): Boolean {
        val types = provider.supportedTypes
        if (types.isNotEmpty() && types.all { it == TvType.NSFW }) return true
        return nsfwWordRegex.containsMatchIn(provider.name)
    }

    fun classifyCategory(
        typeName: String?,
        title: String,
        genres: List<String>,
    ): ForYouCategory {
        val normalizedType = typeName?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val combined = "$normalizedType ${genres.joinToString(" ")} $title".lowercase(Locale.ROOT)
        return when {
            normalizedType in setOf("anime", "animemovie", "ova") || "anime" in combined -> ForYouCategory.Anime
            normalizedType == "documentary" || "documentary" in combined -> ForYouCategory.Documentary
            normalizedType == "live" || "live tv" in combined || "channel" in combined -> ForYouCategory.Live
            "sport" in combined || "football" in combined || "cricket" in combined || "f1" in combined || "ufc" in combined -> ForYouCategory.Sports
            normalizedType in setOf("tvseries", "cartoondrama", "asiandrama", "cartoon") -> ForYouCategory.Series
            else -> ForYouCategory.Movies
        }
    }

    fun buildTasteProfile(
        taste: TasteProfileSnapshot,
        bookmarks: List<DataStoreHelper.BookmarkedData>,
        searchHistory: List<String>,
        watchStateLookup: (Int) -> WatchType = { id -> getResultWatchState(id) },
        nowMs: Long = System.currentTimeMillis(),
    ): ComputedTasteProfile {
        val genreMap = linkedMapOf<String, Pair<String, Double>>()
        val actorMap = linkedMapOf<String, Pair<String, Double>>()
        val langMap = linkedMapOf<String, Double>()
        val decadeMap = linkedMapOf<Int, Double>()

        for ((key, sig) in taste.genreWeights) {
            if (key in taste.mutedGenres || key in nsfwKeywords) continue
            val w = AndroidTasteStore.decayedWeight(sig.weight, sig.updatedAtMs, nowMs)
            if (w > 0.05) genreMap[key] = sig.name to w
        }
        for ((key, sig) in taste.actorWeights) {
            if (key in taste.mutedActors) continue
            val w = AndroidTasteStore.decayedWeight(sig.weight, sig.updatedAtMs, nowMs)
            if (w > 0.05) actorMap[key] = sig.name to w
        }
        for ((code, sig) in taste.languageWeights) {
            if (code in taste.mutedLanguages) continue
            val w = AndroidTasteStore.decayedWeight(sig.weight, sig.updatedAtMs, nowMs)
            if (w > 0.05) langMap[code] = w
        }
        for ((decade, sig) in taste.decadeWeights) {
            val w = AndroidTasteStore.decayedWeight(sig.weight, sig.updatedAtMs, nowMs)
            if (w > 0.05) decadeMap[decade] = w
        }

        val safeBookmarks = bookmarks.filter { it.type != TvType.NSFW && !isNsfwText(it.name, it.tags.orEmpty()) }
        for (item in safeBookmarks) {
            val state = item.id?.let(watchStateLookup) ?: WatchType.PLANTOWATCH
            if (state == WatchType.DROPPED) continue
            val statusBoost = when (state) {
                WatchType.COMPLETED -> 1.8
                WatchType.WATCHING -> 1.5
                WatchType.ONHOLD -> 0.8
                else -> 1.0
            }
            val itemDecayed = AndroidTasteStore.decayedWeight(statusBoost, item.latestUpdatedTime, nowMs)
            item.tags.orEmpty().forEach { tag ->
                val clean = tag.trim()
                val key = clean.lowercase(Locale.ROOT)
                if (clean.isNotEmpty() && key !in taste.mutedGenres && key !in nsfwKeywords) {
                    val prev = genreMap[key]
                    genreMap[key] = (prev?.first ?: clean) to ((prev?.second ?: 0.0) + itemDecayed)
                }
            }
            item.year?.takeIf { it in 1920..2100 }?.let { y ->
                val dec = (y / 10) * 10
                decadeMap[dec] = (decadeMap[dec] ?: 0.0) + itemDecayed
            }
        }

        val keywords = searchHistory
            .flatMap { it.lowercase(Locale.ROOT).split(Regex("[^a-z0-9]+")) }
            .filter { it.length >= 3 && it !in stopWords && it !in nsfwKeywords }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(12)
            .map { it.key }
            .toImmutableList()

        val topGenres = genreMap.values
            .sortedByDescending { it.second }
            .take(8)
            .map { WeightedLabel(it.first, it.second) }
            .toImmutableList()

        val topActors = actorMap.values
            .sortedByDescending { it.second }
            .take(8)
            .map { WeightedLabel(it.first, it.second) }
            .toImmutableList()

        val topLanguages = langMap.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { WeightedLabel(it.key.uppercase(Locale.ROOT), it.value) }
            .toImmutableList()

        val topDecades = decadeMap.entries
            .sortedByDescending { it.value }
            .take(4)
            .map { WeightedLabel("${it.key}s", it.value) }
            .toImmutableList()

        val totalSignals = safeBookmarks.size + taste.totalPlayEvents + searchHistory.size + taste.genreWeights.size
        val isColdStart = topGenres.isEmpty() && topActors.isEmpty() && keywords.isEmpty() && safeBookmarks.isEmpty()

        return ComputedTasteProfile(
            topGenres = topGenres,
            topActors = topActors,
            topLanguages = topLanguages,
            topDecades = topDecades,
            topKeywords = keywords,
            totalSignals = totalSignals,
            isColdStart = isColdStart,
        )
    }

    /**
     * Pure scoring & section builder usable from both runtime and deterministic JVM unit tests.
     */
    fun buildFeedFromSeeds(
        taste: TasteProfileSnapshot,
        profile: ComputedTasteProfile,
        seeds: List<CandidateSeed>,
        usedProviderCount: Int,
        category: ForYouCategory = ForYouCategory.All,
    ): RecommendationFeed {
        val scoredAll = seeds.mapNotNull { seed ->
            if (isNsfwSeed(seed)) return@mapNotNull null
            scoreCandidate(seed, profile, taste)
        }
        val categoryCounts = buildCategoryCounts(scoredAll)
        val filtered = if (category == ForYouCategory.All) {
            scoredAll
        } else {
            scoredAll.filter { it.category == category }
        }
        val sections = buildSections(filtered, profile)
        return RecommendationFeed(
            profile = profile,
            allCandidates = scoredAll.sortedByDescending { it.matchScore }.toImmutableList(),
            sections = sections,
            categoryCounts = categoryCounts,
            totalScoredCandidates = filtered.size,
            usedProviderCount = usedProviderCount,
        )
    }

    fun filterFeedByCategory(
        feed: RecommendationFeed,
        category: ForYouCategory,
        dismissedIds: Set<String>,
    ): ImmutableList<RecommendationSection> {
        val visible = feed.allCandidates.filter { cand ->
            cand.itemId !in dismissedIds && (category == ForYouCategory.All || cand.category == category)
        }
        return buildSections(visible, feed.profile)
    }

    private fun buildCategoryCounts(candidates: List<RecommendationCandidate>): ImmutableMap<ForYouCategory, Int> {
        val counts = linkedMapOf<ForYouCategory, Int>()
        counts[ForYouCategory.All] = candidates.size
        for (cat in ForYouCategory.entries) {
            if (cat == ForYouCategory.All) continue
            val c = candidates.count { it.category == cat }
            if (c > 0) counts[cat] = c
        }
        return counts.toImmutableMap()
    }

    private fun buildSections(
        scored: List<RecommendationCandidate>,
        profile: ComputedTasteProfile,
    ): ImmutableList<RecommendationSection> {
        // Deduplicate identical titles across providers, keeping the highest-scored / postered entry
        val uniqueByTitle = scored
            .sortedWith(
                compareByDescending<RecommendationCandidate> { !it.posterUrl.isNullOrBlank() }
                    .thenByDescending { it.matchScore },
            )
            .distinctBy { it.title.trim().lowercase(Locale.ROOT) }

        val topPicks = diversifyTopPicks(uniqueByTitle, limit = 30)
        return buildList {
            if (topPicks.isNotEmpty()) {
                add(
                    RecommendationSection(
                        key = "top_picks",
                        kind = if (profile.isColdStart) RecommendationSectionKind.Popular else RecommendationSectionKind.TopPicks,
                        items = topPicks.toImmutableList(),
                    )
                )
            }

            val becauseYouWatched = uniqueByTitle
                .filter { !it.sourceTitle.isNullOrBlank() }
                .sortedByDescending { it.matchScore }
                .take(18)
            if (becauseYouWatched.isNotEmpty()) {
                val anchor = becauseYouWatched.first().sourceTitle
                add(
                    RecommendationSection(
                        key = "because_viewed",
                        kind = RecommendationSectionKind.BecauseViewed(anchor),
                        items = becauseYouWatched.toImmutableList(),
                    )
                )
            }

            profile.topGenres.take(5).forEach { topGenre ->
                val genreItems = uniqueByTitle
                    .filter { cand -> cand.genres.any { it.equals(topGenre.label, ignoreCase = true) } }
                    .sortedByDescending { it.matchScore }
                    .take(18)
                if (genreItems.size >= 2) {
                    add(
                        RecommendationSection(
                            key = "genre_${topGenre.label.lowercase(Locale.ROOT)}",
                            kind = RecommendationSectionKind.MoreGenre(topGenre.label),
                            items = genreItems.toImmutableList(),
                        )
                    )
                }
            }

            // Fill out discovery rows by content type (no provider-grouped rails)
            val movies = uniqueByTitle.filter { it.category == ForYouCategory.Movies }.take(18)
            if (movies.size >= 3 && none { it.key == "genre_movies" }) {
                add(
                    RecommendationSection(
                        key = "type_movies",
                        kind = RecommendationSectionKind.MoreGenre("Movies"),
                        items = movies.toImmutableList(),
                    )
                )
            }
            val series = uniqueByTitle.filter { it.category == ForYouCategory.Series }.take(18)
            if (series.size >= 3 && none { it.key == "genre_series" }) {
                add(
                    RecommendationSection(
                        key = "type_series",
                        kind = RecommendationSectionKind.MoreGenre("Series"),
                        items = series.toImmutableList(),
                    )
                )
            }
            val anime = uniqueByTitle.filter { it.category == ForYouCategory.Anime }.take(18)
            if (anime.size >= 3 && none { it.key == "genre_anime" }) {
                add(
                    RecommendationSection(
                        key = "type_anime",
                        kind = RecommendationSectionKind.MoreGenre("Anime"),
                        items = anime.toImmutableList(),
                    )
                )
            }
        }.toImmutableList()
    }

    private data class CacheEntry(
        val key: String,
        val timestampMs: Long,
        val feed: RecommendationFeed,
    )

    private const val CACHE_TTL_MS = 15 * 60 * 1000L
    private const val MAX_PROVIDERS_TO_SAMPLE = 12
    private const val MAX_CONCURRENT_PROVIDERS = 10
    private const val PROVIDER_TAB_TIMEOUT_MS = 2500L

    @Volatile
    private var lastCache: CacheEntry? = null

    fun clearCache() {
        lastCache = null
    }

    suspend fun generateFeed(
        context: Context,
        forceRefresh: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
        onProgress: ((RecommendationFeed) -> Unit)? = null,
    ): RecommendationFeed = withContext(Dispatchers.IO) {
        val tasteStore = AndroidTasteStore.getInstance(context)
        val taste = tasteStore.snapshot.value

        val bookmarks = runCatching {
            getAllWatchStateIds()?.mapNotNull { id -> getBookmarkedData(id) }.orEmpty()
        }.getOrDefault(emptyList())

        val searchQueries = runCatching {
            getKeys("$currentAccount/$SEARCH_HISTORY_KEY")
                ?.mapNotNull { key -> getKey<SearchHistoryItem>(key) }
                ?.sortedByDescending { it.searchedAt }
                ?.take(25)
                ?.map { it.searchText }
                .orEmpty()
        }.getOrDefault(emptyList())

        val preferredApis: List<MainAPI> = runCatching {
            context.filterProviderByPreferredMedia(hasHomePageIsRequired = true)
        }.getOrDefault(emptyList())
            .filterNot { isNsfwProvider(it) }

        val fallbackApis: List<MainAPI> = if (preferredApis.size < 6) {
            runCatching {
                apis.withLock { apis.filter { it.hasMainPage } }
            }.getOrDefault(emptyList())
                .filterNot { isNsfwProvider(it) }
        } else {
            emptyList()
        }

        val visibleApis: List<MainAPI> = (preferredApis + fallbackApis)
            .distinctBy { it.name }
            .take(MAX_PROVIDERS_TO_SAMPLE)

        val cacheKey = buildString {
            append(currentAccount).append('|')
            append(visibleApis.joinToString(",") { it.name }.hashCode()).append('|')
            append(bookmarks.size).append('|')
            append(searchQueries.size).append('|')
            append(taste.totalPlayEvents).append('|')
            append(taste.dismissedIds.size).append('|')
            append(taste.mutedGenres.hashCode())
        }
        val cached = lastCache
        if (!forceRefresh && cached != null && cached.key == cacheKey && (nowMs - cached.timestampMs) in 0L..CACHE_TTL_MS) {
            return@withContext cached.feed
        }

        val profile = buildTasteProfile(taste, bookmarks, searchQueries, nowMs = nowMs)
        val alreadySeenUrls = bookmarks.mapTo(hashSetOf()) { it.url }

        val candidatesById = LinkedHashMap<String, CandidateSeed>()
        val seedLock = Any()

        for (cachedRel in taste.cachedRelated) {
            if (cachedRel.url in alreadySeenUrls || cachedRel.id in taste.dismissedIds) continue
            if (cachedRel.type.equals("NSFW", ignoreCase = true) || isNsfwText(cachedRel.title, cachedRel.genres)) continue
            val cleanTitle = TitleSanitizer.cleanForSearch(cachedRel.title)
            if (cleanTitle.isEmpty()) continue
            candidatesById[cachedRel.id] = CandidateSeed(
                itemId = cachedRel.id,
                title = cleanTitle,
                url = cachedRel.url,
                apiName = cachedRel.apiName,
                type = cachedRel.type,
                posterUrl = cachedRel.posterUrl,
                year = cachedRel.year,
                score = cachedRel.score,
                language = cachedRel.language,
                genres = cachedRel.genres,
                actors = cachedRel.actors,
                sourceTitle = cachedRel.sourceTitle?.let { TitleSanitizer.cleanForSearch(it) },
                searchResponse = null,
            )
        }

        // Emit cached related items immediately if available so the user sees content instantly
        if (onProgress != null && candidatesById.isNotEmpty()) {
            val initialFeed = buildFeedFromSeeds(
                taste = taste,
                profile = profile,
                seeds = candidatesById.values.toList(),
                usedProviderCount = 0,
            )
            onProgress(initialFeed)
        }

        // Primary source: TMDB catalog (clean official titles, HD posters, years, genres, ratings, NSFW-free)
        val tmdbSeeds = TmdbCatalogFetcher.fetchCatalogSeeds(profile) { batch ->
            val snapshot = synchronized(seedLock) {
                var addedAny = false
                for (seed in batch) {
                    if (seed.itemId in taste.dismissedIds) continue
                    if (seed.itemId !in candidatesById) {
                        candidatesById[seed.itemId] = seed
                        addedAny = true
                    }
                }
                if (addedAny && onProgress != null) candidatesById.values.toList() else null
            }
            if (snapshot != null && onProgress != null) {
                onProgress(
                    buildFeedFromSeeds(
                        taste = taste,
                        profile = profile,
                        seeds = snapshot,
                        usedProviderCount = 1,
                    )
                )
            }
        }

        var usedSources = if (tmdbSeeds.isNotEmpty()) 1 else 0

        // Fallback to installed extensions only when TMDB is unreachable / returns empty
        if (tmdbSeeds.isEmpty() && visibleApis.isNotEmpty()) {
            val semaphore = Semaphore(MAX_CONCURRENT_PROVIDERS)
            var resolvedCount = 0
            supervisorScope {
                visibleApis.map { provider ->
                    async(Dispatchers.IO) {
                        val triples = semaphore.withPermit { fetchProviderCandidates(provider) }
                        if (triples.isEmpty()) return@async
                        val snapshotForProgress = synchronized(seedLock) {
                            var addedAny = false
                            for ((prov, sectionName, items) in triples) {
                                for (item in items) {
                                    if (item.type == TvType.NSFW) continue
                                    val inferredGenres = inferGenresFromSection(sectionName)
                                    if (isNsfwText(item.name, inferredGenres) || isNsfwText(sectionName, emptyList())) continue
                                    val id = AndroidTasteStore.candidateId(item)
                                    if (item.url in alreadySeenUrls || id in taste.dismissedIds) continue
                                    val cleanTitle = TitleSanitizer.cleanForSearch(item.name)
                                    if (cleanTitle.isEmpty()) continue
                                    if (id !in candidatesById) {
                                        candidatesById[id] = CandidateSeed(
                                            itemId = id,
                                            title = cleanTitle,
                                            url = item.url,
                                            apiName = item.apiName,
                                            type = item.type?.name ?: "Movie",
                                            posterUrl = item.posterUrl,
                                            year = null,
                                            score = item.score?.toDouble(10),
                                            language = prov.lang.lowercase(Locale.ROOT).ifBlank { "en" },
                                            genres = inferredGenres,
                                            actors = emptyList(),
                                            sourceTitle = null,
                                            searchResponse = item,
                                        )
                                        addedAny = true
                                    }
                                }
                            }
                            resolvedCount++
                            if (onProgress != null && addedAny && (resolvedCount <= 3 || resolvedCount % 3 == 0)) {
                                candidatesById.values.toList() to resolvedCount
                            } else {
                                null
                            }
                        }
                        if (snapshotForProgress != null && onProgress != null) {
                            val partialFeed = buildFeedFromSeeds(
                                taste = taste,
                                profile = profile,
                                seeds = snapshotForProgress.first,
                                usedProviderCount = snapshotForProgress.second,
                            )
                            onProgress(partialFeed)
                        }
                    }
                }.awaitAll()
            }
            usedSources = visibleApis.size
        }

        val feed = buildFeedFromSeeds(
            taste = taste,
            profile = profile,
            seeds = synchronized(seedLock) { candidatesById.values.toList() },
            usedProviderCount = usedSources,
        )
        if (feed.allCandidates.isNotEmpty() || visibleApis.isEmpty()) {
            lastCache = CacheEntry(cacheKey, nowMs, feed)
        }
        feed
    }

    private data class FetchedTriple(
        val provider: MainAPI,
        val sectionName: String,
        val items: List<SearchResponse>,
    )

    private suspend fun fetchProviderCandidates(provider: MainAPI): List<FetchedTriple> {
        if (!provider.hasMainPage || isNsfwProvider(provider)) return emptyList()
        val entry = provider.mainPage.firstOrNull() ?: return emptyList()
        val collected = mutableListOf<FetchedTriple>()
        try {
            val resp = withTimeoutOrNull(PROVIDER_TAB_TIMEOUT_MS) {
                provider.getMainPage(1, MainPageRequest(entry.name, entry.data, entry.horizontalImages))
            }
            resp?.items.orEmpty()
                .filterNot { isNsfwText(it.name, emptyList()) }
                .take(4)
                .forEach { page ->
                    collected += FetchedTriple(provider, page.name, page.list.take(16))
                }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Skip failing provider cleanly
        }
        return collected
    }

    data class CandidateSeed(
        val itemId: String,
        val title: String,
        val url: String,
        val apiName: String,
        val type: String,
        val posterUrl: String?,
        val year: Int?,
        val score: Double?,
        val language: String,
        val genres: List<String>,
        val actors: List<String>,
        val sourceTitle: String?,
        val searchResponse: SearchResponse?,
    )

    private fun isNsfwSeed(seed: CandidateSeed): Boolean =
        seed.type.equals("NSFW", ignoreCase = true) ||
            nsfwWordRegex.containsMatchIn(seed.apiName) ||
            isNsfwText(seed.title, seed.genres)

    private fun scoreCandidate(
        seed: CandidateSeed,
        profile: ComputedTasteProfile,
        taste: TasteProfileSnapshot,
    ): RecommendationCandidate? {
        val genreKeys = seed.genres.map { it.lowercase(Locale.ROOT) }
        if (genreKeys.any { it in taste.mutedGenres }) return null
        if (seed.actors.any { it.lowercase(Locale.ROOT) in taste.mutedActors }) return null
        if (seed.language.lowercase(Locale.ROOT) in taste.mutedLanguages) return null

        val genreLookup = profile.topGenres.associate { it.label.lowercase(Locale.ROOT) to it.score }
        val actorLookup = profile.topActors.associate { it.label.lowercase(Locale.ROOT) to it.score }
        val langLookup = profile.topLanguages.associate { it.label.lowercase(Locale.ROOT) to it.score }
        val decadeLookup = profile.topDecades.associate { it.label to it.score }

        var total = (seed.score ?: 6.0) * 0.45
        var primaryReason: RecommendationReason? = null

        val matchedGenres = genreKeys.mapNotNull { g -> genreLookup[g]?.let { g to it } }
        if (matchedGenres.isNotEmpty()) {
            total += matchedGenres.sumOf { it.second }.coerceAtMost(12.0) * 1.4
            val summary = matchedGenres.sortedByDescending { it.second }.take(2)
                .joinToString(" • ") { it.first.replaceFirstChar { ch -> ch.uppercase(Locale.ROOT) } }
            primaryReason = RecommendationReason.MatchedSignals(summary)
        }

        val matchedActors = seed.actors.mapNotNull { a -> actorLookup[a.lowercase(Locale.ROOT)]?.let { a to it } }
        if (matchedActors.isNotEmpty()) {
            total += matchedActors.sumOf { it.second }.coerceAtMost(10.0) * 1.5
            if (primaryReason == null) {
                primaryReason = RecommendationReason.WithActor(matchedActors.first().first)
            }
        }

        val langScore = langLookup[seed.language.lowercase(Locale.ROOT)]
        if (langScore != null) {
            total += langScore.coerceAtMost(8.0) * 0.55
        }

        val decadeLabel = seed.year?.takeIf { it in 1920..2100 }?.let { "${(it / 10) * 10}s" }
        val decScore = decadeLabel?.let { decadeLookup[it] }
        if (decScore != null) {
            total += decScore.coerceAtMost(6.0) * 0.45
        }

        val titleLower = seed.title.lowercase(Locale.ROOT)
        val keywordHit = profile.topKeywords.firstOrNull { titleLower.contains(it) }
        if (keywordHit != null) {
            total += 2.2
            if (primaryReason == null) {
                primaryReason = RecommendationReason.KeywordMatch(keywordHit)
            }
        }

        if (!seed.sourceTitle.isNullOrBlank()) {
            total += 1.6
            if (primaryReason == null) {
                primaryReason = RecommendationReason.SimilarTo(seed.sourceTitle)
            }
        }

        val resolvedReason = when {
            primaryReason != null -> primaryReason
            seed.score != null && seed.score >= 7.5 ->
                RecommendationReason.TopRated(String.format(Locale.getDefault(), "%.1f", seed.score))
            else -> RecommendationReason.Trending(seed.apiName)
        }

        val matchPercent = (58 + (total * 3.1).toInt()).coerceIn(60, 99)

        return RecommendationCandidate(
            itemId = seed.itemId,
            title = seed.title,
            url = seed.url,
            apiName = seed.apiName,
            type = seed.type,
            category = classifyCategory(seed.type, seed.title, seed.genres),
            posterUrl = seed.posterUrl,
            year = seed.year,
            score = seed.score,
            language = seed.language,
            genres = seed.genres.toImmutableList(),
            actors = seed.actors.toImmutableList(),
            matchScore = total,
            matchPercent = matchPercent,
            reason = resolvedReason,
            sourceTitle = seed.sourceTitle,
            searchResponse = seed.searchResponse,
        )
    }

    private fun diversifyTopPicks(
        candidates: List<RecommendationCandidate>,
        limit: Int,
    ): List<RecommendationCandidate> {
        val sorted = candidates.sortedByDescending { it.matchScore }.toMutableList()
        val picked = mutableListOf<RecommendationCandidate>()
        val providerCounts = mutableMapOf<String, Int>()
        while (sorted.isNotEmpty() && picked.size < limit) {
            val idx = sorted.indexOfFirst { (providerCounts[it.apiName] ?: 0) < 3 }
                .takeIf { it >= 0 } ?: 0
            val next = sorted.removeAt(idx)
            picked += next
            providerCounts[next.apiName] = (providerCounts[next.apiName] ?: 0) + 1
        }
        return picked
    }

    private fun inferGenresFromSection(sectionName: String): List<String> {
        val known = listOf(
            "Action", "Adventure", "Animation", "Anime", "Comedy", "Crime",
            "Documentary", "Drama", "Family", "Fantasy", "Horror", "Mystery",
            "Romance", "Sci-Fi", "Thriller", "War", "Western",
        )
        return known.filter { sectionName.contains(it, ignoreCase = true) }
    }
}
