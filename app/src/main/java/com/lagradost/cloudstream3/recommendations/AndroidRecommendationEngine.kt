package com.lagradost.cloudstream3.recommendations

import android.content.Context
import com.lagradost.cloudstream3.APIHolder.apis
import com.lagradost.cloudstream3.CloudStreamApp.Companion.getKey
import com.lagradost.cloudstream3.CloudStreamApp.Companion.getKeys
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

data class WeightedLabel(
    val label: String,
    val score: Double,
)

data class ComputedTasteProfile(
    val topGenres: List<WeightedLabel> = emptyList(),
    val topActors: List<WeightedLabel> = emptyList(),
    val topLanguages: List<WeightedLabel> = emptyList(),
    val topDecades: List<WeightedLabel> = emptyList(),
    val topKeywords: List<String> = emptyList(),
    val totalSignals: Int = 0,
    val isColdStart: Boolean = true,
)

data class RecommendationCandidate(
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
    val matchScore: Double,
    val reason: String,
    val sourceTitle: String? = null,
    val searchResponse: SearchResponse? = null,
)

data class RecommendationSection(
    val title: String,
    val subtitle: String,
    val items: List<RecommendationCandidate>,
)

data class RecommendationFeed(
    val profile: ComputedTasteProfile,
    val sections: List<RecommendationSection>,
    val totalScoredCandidates: Int,
    val usedProviderCount: Int,
)

object AndroidRecommendationEngine {

    private val stopWords = setOf(
        "the", "and", "for", "with", "from", "that", "this", "season", "episode",
        "movie", "series", "watch", "online", "free", "hd", "4k", "part", "new",
    )

    fun buildTasteProfile(
        taste: TasteProfileSnapshot,
        bookmarks: List<DataStoreHelper.BookmarkedData>,
        searchHistory: List<String>,
        nowMs: Long = System.currentTimeMillis(),
    ): ComputedTasteProfile {
        val genreMap = linkedMapOf<String, Pair<String, Double>>()
        val actorMap = linkedMapOf<String, Pair<String, Double>>()
        val langMap = linkedMapOf<String, Double>()
        val decadeMap = linkedMapOf<Int, Double>()

        for ((key, sig) in taste.genreWeights) {
            if (key in taste.mutedGenres) continue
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

        // Incorporate existing Android bookmarks & watch-state tags/year/language
        for (item in bookmarks) {
            val state = item.id?.let { getResultWatchState(it) } ?: WatchType.PLANTOWATCH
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
                val key = clean.lowercase()
                if (clean.isNotEmpty() && key !in taste.mutedGenres) {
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
            .flatMap { it.lowercase().split(Regex("[^a-z0-9]+")) }
            .filter { it.length >= 3 && it !in stopWords }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(12)
            .map { it.key }

        val topGenres = genreMap.values
            .sortedByDescending { it.second }
            .take(8)
            .map { WeightedLabel(it.first, it.second) }

        val topActors = actorMap.values
            .sortedByDescending { it.second }
            .take(8)
            .map { WeightedLabel(it.first, it.second) }

        val topLanguages = langMap.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { WeightedLabel(it.key.uppercase(Locale.ROOT), it.value) }

        val topDecades = decadeMap.entries
            .sortedByDescending { it.value }
            .take(4)
            .map { WeightedLabel("${it.key}s", it.value) }

        val totalSignals = bookmarks.size + taste.totalPlayEvents + searchHistory.size + taste.genreWeights.size
        val isColdStart = topGenres.isEmpty() && topActors.isEmpty() && keywords.isEmpty() && bookmarks.isEmpty()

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

    suspend fun generateFeed(context: Context): RecommendationFeed = withContext(Dispatchers.IO) {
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

        val profile = buildTasteProfile(taste, bookmarks, searchQueries)

        val visibleApis: List<MainAPI> = runCatching {
            context.filterProviderByPreferredMedia(hasHomePageIsRequired = true)
        }.getOrDefault(apis.toList()).take(6)

        val alreadySeenUrls = bookmarks.mapTo(hashSetOf()) { it.url }

        val fetchedLists = supervisorScope {
            visibleApis.map { provider ->
                async(Dispatchers.IO) {
                    fetchProviderCandidates(provider)
                }
            }.flatMap { it.await() }
        }

        val candidatesById = LinkedHashMap<String, CandidateSeed>()

        for (cached in taste.cachedRelated) {
            if (cached.url in alreadySeenUrls || cached.id in taste.dismissedIds) continue
            candidatesById[cached.id] = CandidateSeed(
                itemId = cached.id,
                title = cached.title,
                url = cached.url,
                apiName = cached.apiName,
                type = cached.type,
                posterUrl = cached.posterUrl,
                year = cached.year,
                score = cached.score,
                language = cached.language,
                genres = cached.genres,
                actors = cached.actors,
                sourceTitle = cached.sourceTitle,
                searchResponse = null,
            )
        }

        for ((provider, sectionName, items) in fetchedLists) {
            for (item in items) {
                val id = AndroidTasteStore.candidateId(item)
                if (item.url in alreadySeenUrls || id in taste.dismissedIds) continue
                if (id !in candidatesById) {
                    candidatesById[id] = CandidateSeed(
                        itemId = id,
                        title = item.name,
                        url = item.url,
                        apiName = item.apiName,
                        type = item.type?.name ?: "Movie",
                        posterUrl = item.posterUrl,
                        year = null,
                        score = item.score?.toDouble(10),
                        language = provider.lang.lowercase().ifBlank { "en" },
                        genres = inferGenresFromSection(sectionName),
                        actors = emptyList(),
                        sourceTitle = null,
                        searchResponse = item,
                    )
                }
            }
        }

        val scored = candidatesById.values.mapNotNull { seed ->
            scoreCandidate(seed, profile, taste)
        }

        val topPicks = diversifyTopPicks(scored, limit = 20)
        val sections = buildList {
            if (topPicks.isNotEmpty()) {
                add(
                    RecommendationSection(
                        title = if (profile.isColdStart) "Popular Across Providers" else "Top Picks For You",
                        subtitle = if (profile.isColdStart) {
                            "Watch or bookmark titles to personalize your on-device feed"
                        } else {
                            "Ranked locally from ${profile.totalSignals} taste signal(s)"
                        },
                        items = topPicks,
                    )
                )
            }

            val becauseYouWatched = scored
                .filter { !it.sourceTitle.isNullOrBlank() }
                .sortedByDescending { it.matchScore }
                .take(18)
            if (becauseYouWatched.isNotEmpty()) {
                val anchor = becauseYouWatched.first().sourceTitle
                add(
                    RecommendationSection(
                        title = if (anchor != null) "Because You Viewed $anchor" else "Similar to Your Recent Picks",
                        subtitle = "Related titles from your browsing & watch history",
                        items = becauseYouWatched,
                    )
                )
            }

            profile.topGenres.take(2).forEach { topGenre ->
                val genreItems = scored
                    .filter { cand -> cand.genres.any { it.equals(topGenre.label, ignoreCase = true) } }
                    .sortedByDescending { it.matchScore }
                    .take(16)
                if (genreItems.size >= 2) {
                    add(
                        RecommendationSection(
                            title = "More ${topGenre.label} Picks",
                            subtitle = "Tailored to your local ${topGenre.label} affinity",
                            items = genreItems,
                        )
                    )
                }
            }

            val byProvider = scored
                .groupBy { it.apiName }
                .entries
                .sortedByDescending { it.value.size }
                .take(2)
            for ((provName, list) in byProvider) {
                if (list.size >= 3 && sectionsSizeGuard(size)) {
                    add(
                        RecommendationSection(
                            title = "Highlights from $provName",
                            subtitle = "Highest local match score from $provName",
                            items = list.sortedByDescending { it.matchScore }.take(14),
                        )
                    )
                }
            }
        }

        RecommendationFeed(
            profile = profile,
            sections = sections,
            totalScoredCandidates = scored.size,
            usedProviderCount = visibleApis.size,
        )
    }

    private fun sectionsSizeGuard(currentSize: Int): Boolean = currentSize < 6

    private data class FetchedTriple(
        val provider: MainAPI,
        val sectionName: String,
        val items: List<SearchResponse>,
    )

    private suspend fun fetchProviderCandidates(provider: MainAPI): List<FetchedTriple> {
        if (!provider.hasMainPage) return emptyList()
        val entry = provider.mainPage.firstOrNull() ?: return emptyList()
        return try {
            val resp = withTimeoutOrNull(4500L) {
                provider.getMainPage(1, MainPageRequest(entry.name, entry.data, entry.horizontalImages))
            }
            resp?.items.orEmpty().take(3).map { page ->
                FetchedTriple(provider, page.name, page.list.take(18))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private data class CandidateSeed(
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

    private fun scoreCandidate(
        seed: CandidateSeed,
        profile: ComputedTasteProfile,
        taste: TasteProfileSnapshot,
    ): RecommendationCandidate? {
        val genreKeys = seed.genres.map { it.lowercase() }
        if (genreKeys.any { it in taste.mutedGenres }) return null
        if (seed.actors.any { it.lowercase() in taste.mutedActors }) return null
        if (seed.language.lowercase() in taste.mutedLanguages) return null

        val genreLookup = profile.topGenres.associate { it.label.lowercase() to it.score }
        val actorLookup = profile.topActors.associate { it.label.lowercase() to it.score }
        val langLookup = profile.topLanguages.associate { it.label.lowercase() to it.score }
        val decadeLookup = profile.topDecades.associate { it.label to it.score }

        val reasons = mutableListOf<String>()
        var total = (seed.score ?: 6.0) * 0.45

        val matchedGenres = genreKeys.mapNotNull { g -> genreLookup[g]?.let { g to it } }
        if (matchedGenres.isNotEmpty()) {
            total += matchedGenres.sumOf { it.second }.coerceAtMost(12.0) * 1.4
            reasons += matchedGenres.sortedByDescending { it.second }.take(2)
                .joinToString(" • ") { it.first.replaceFirstChar { ch -> ch.uppercase() } }
        }

        val matchedActors = seed.actors.mapNotNull { a -> actorLookup[a.lowercase()]?.let { a to it } }
        if (matchedActors.isNotEmpty()) {
            total += matchedActors.sumOf { it.second }.coerceAtMost(10.0) * 1.5
            reasons += "With ${matchedActors.first().first}"
        }

        val langScore = langLookup[seed.language.lowercase()]
        if (langScore != null) {
            total += langScore.coerceAtMost(8.0) * 0.55
        }

        val decadeLabel = seed.year?.takeIf { it in 1920..2100 }?.let { "${(it / 10) * 10}s" }
        val decScore = decadeLabel?.let { decadeLookup[it] }
        if (decScore != null) {
            total += decScore.coerceAtMost(6.0) * 0.45
            reasons += decadeLabel
        }

        val titleLower = seed.title.lowercase()
        val keywordHit = profile.topKeywords.firstOrNull { titleLower.contains(it) }
        if (keywordHit != null) {
            total += 2.2
            reasons += "Matches \"$keywordHit\""
        }

        if (!seed.sourceTitle.isNullOrBlank()) {
            total += 1.6
            if (reasons.isEmpty()) reasons += "Similar to ${seed.sourceTitle}"
        }

        val reasonText = when {
            reasons.isNotEmpty() -> reasons.distinct().take(2).joinToString(" • ")
            seed.score != null && seed.score >= 7.5 -> "Top Rated (${"%.1f".format(seed.score)})"
            else -> "Trending on ${seed.apiName}"
        }

        return RecommendationCandidate(
            itemId = seed.itemId,
            title = seed.title,
            url = seed.url,
            apiName = seed.apiName,
            type = seed.type,
            posterUrl = seed.posterUrl,
            year = seed.year,
            score = seed.score,
            language = seed.language,
            genres = seed.genres,
            actors = seed.actors,
            matchScore = total,
            reason = reasonText,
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
            val idx = sorted.indexOfFirst { (providerCounts[it.apiName] ?: 0) < 4 }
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
