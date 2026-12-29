package com.lagradost.cloudstream4.providers

import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream4.data.LibrarySnapshot
import com.lagradost.cloudstream4.data.LocalTasteSignal
import com.lagradost.cloudstream4.data.TasteProfileSnapshot
import com.lagradost.cloudstream4.data.WatchStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.exp
import kotlin.math.ln

data class WeightedFeature(
    val label: String,
    val normalizedKey: String,
    val weight: Double,
)

data class ComputedTasteProfile(
    val genres: List<WeightedFeature>,
    val actors: List<WeightedFeature>,
    val languages: List<WeightedFeature>,
    val eras: List<WeightedFeature>,
    val mediaTypes: List<WeightedFeature>,
    val searchKeywords: List<WeightedFeature>,
    val preferredDurationLabel: String?,
    val totalSignals: Int,
    val genreWeightMap: Map<String, Double>,
    val actorWeightMap: Map<String, Double>,
    val languageWeightMap: Map<String, Double>,
    val eraWeightMap: Map<String, Double>,
    val typeWeightMap: Map<String, Double>,
    val keywordWeightMap: Map<String, Double>,
    val durationBucketWeights: Map<String, Double>,
)

data class ScoredRecommendation(
    val id: String,
    val title: String,
    val url: String,
    val apiName: String,
    val typeName: String,
    val type: TvType?,
    val posterUrl: String?,
    val scoreText: String?,
    val relevanceScore: Double,
    val reasons: List<String>,
    val seedTitle: String? = null,
    val sectionHint: String? = null,
)

data class RecommendationSection(
    val key: String,
    val title: String,
    val subtitle: String,
    val items: List<ScoredRecommendation>,
)

data class RecommendationFeed(
    val profile: ComputedTasteProfile,
    val topPicks: List<ScoredRecommendation>,
    val sections: List<RecommendationSection>,
    val candidatesScanned: Int,
)

/**
 * Pure on-device recommendation analyzer & scorer.
 * Processes library status, watch completion duration, genre/actor/language/era signals,
 * and local search history without sending any user profile data outside the machine.
 */
object LocalRecommendationEngine {

    private val stopWords = setOf(
        "the", "and", "for", "with", "from", "this", "that", "season", "episode",
        "part", "movie", "series", "watch", "online", "full", "free", "hd", "4k",
    )

    fun buildTasteProfile(
        taste: TasteProfileSnapshot,
        library: LibrarySnapshot,
        nowMs: Long = System.currentTimeMillis(),
    ): ComputedTasteProfile {
        val genreWeights = LinkedHashMap<String, Double>()
        val genreLabels = LinkedHashMap<String, String>()
        val actorWeights = LinkedHashMap<String, Double>()
        val actorLabels = LinkedHashMap<String, String>()
        val langWeights = LinkedHashMap<String, Double>()
        val eraWeights = LinkedHashMap<String, Double>()
        val typeWeights = LinkedHashMap<String, Double>()
        val keywordWeights = LinkedHashMap<String, Double>()
        val durationWeights = LinkedHashMap<String, Double>()

        val libraryById = library.items.associateBy { it.id }
        val seenIds = HashSet<String>()

        fun addWeight(map: MutableMap<String, Double>, key: String, delta: Double) {
            if (key.isBlank() || delta == 0.0) return
            map[key] = (map[key] ?: 0.0) + delta
        }

        // 1. Metadata signals (genres, actors, language, year, duration, completion)
        for (sig in taste.signals) {
            seenIds += sig.itemId
            val libItem = libraryById[sig.itemId]
            val baseWeight = computeEngagementWeight(sig, libItem?.status, libItem?.isFavorite == true, libItem?.watchedEpisodes?.size ?: 0, nowMs)
            if (baseWeight == 0.0) continue

            for (g in sig.genres) {
                val key = g.trim().lowercase()
                if (key.isNotEmpty() && key !in taste.mutedGenres) {
                    genreLabels.putIfAbsent(key, g.trim())
                    addWeight(genreWeights, key, baseWeight)
                }
            }
            for (a in sig.actors) {
                val key = a.trim().lowercase()
                if (key.isNotEmpty() && key !in taste.mutedActors) {
                    actorLabels.putIfAbsent(key, a.trim())
                    addWeight(actorWeights, key, baseWeight * 0.85)
                }
            }
            val langKey = sig.language.trim().lowercase()
            if (langKey.isNotEmpty() && langKey !in taste.mutedLanguages) {
                addWeight(langWeights, langKey, baseWeight * 0.75)
            }
            eraForYear(sig.year)?.let { addWeight(eraWeights, it, baseWeight * 0.65) }
            addWeight(typeWeights, sig.type, baseWeight * 0.9)
            durationBucket(sig.durationMinutes)?.let { addWeight(durationWeights, it, baseWeight * 0.6) }
            tokenizeTitle(sig.title).forEach { tok -> addWeight(keywordWeights, tok, baseWeight * 0.45) }
        }

        // 2. Library items that don't yet have full Detail metadata
        for (item in library.items) {
            if (item.id in seenIds) continue
            val ageDays = ((nowMs - item.updatedAtMs).coerceAtLeast(0L)) / 86_400_000.0
            val decay = exp(-ageDays / 35.0)
            val statusBoost = statusMultiplier(item.status, item.isFavorite, item.watchedEpisodes.size)
            val w = statusBoost * decay
            addWeight(typeWeights, item.type, w)
            eraForYear(item.year)?.let { addWeight(eraWeights, it, w * 0.6) }
            tokenizeTitle(item.title).forEach { tok -> addWeight(keywordWeights, tok, w * 0.5) }
        }

        // 3. Watch history entries without TasteSignals
        for (hist in library.history) {
            val ageDays = ((nowMs - hist.watchedAtMs).coerceAtLeast(0L)) / 86_400_000.0
            val decay = exp(-ageDays / 25.0)
            val ratio = if (hist.durationSeconds > 0L) {
                (hist.positionSeconds.toDouble() / hist.durationSeconds.toDouble()).coerceIn(0.2, 1.0)
            } else 0.55
            val w = (0.7 + ratio) * decay
            if (hist.itemId !in seenIds) {
                addWeight(typeWeights, hist.type, w * 0.8)
                tokenizeTitle(hist.title).forEach { tok -> addWeight(keywordWeights, tok, w * 0.4) }
            }
            if (hist.durationSeconds > 0L) {
                durationBucket((hist.durationSeconds / 60L).toInt())?.let {
                    addWeight(durationWeights, it, w * 0.5)
                }
            }
        }

        // 4. Deep local search intent (SearchSignals with recency, repeat count, click-through, bigrams & inferred genre/lang/era)
        val trackedSearchNorms = HashSet<String>()
        taste.searchSignals.forEach { sig ->
            trackedSearchNorms += sig.normalizedQuery
            val ageDays = ((nowMs - sig.lastSearchedMs).coerceAtLeast(0L)) / 86_400_000.0
            val decay = exp(-ageDays / 14.0)
            val clickBoost = sig.clickedItemIds.size * 0.65
            val repeatBoost = ln(1.0 + sig.searchCount.coerceAtLeast(1)) * 0.7
            val w = (1.35 + repeatBoost + clickBoost) * decay

            val tokens = tokenizeTitle(sig.query)
            tokens.forEach { tok -> addWeight(keywordWeights, tok, w) }
            extractBigrams(tokens).forEach { phrase -> addWeight(keywordWeights, phrase, w * 1.25) }
            sig.clickedTitles.forEach { clicked ->
                tokenizeTitle(clicked).forEach { tok -> addWeight(keywordWeights, tok, w * 0.55) }
            }
            inferSearchIntent(
                query = sig.query,
                weight = w,
                genreWeights = genreWeights,
                genreLabels = genreLabels,
                langWeights = langWeights,
                eraWeights = eraWeights,
                typeWeights = typeWeights,
            )
        }

        library.searchHistory.forEachIndexed { idx, rawQuery ->
            val norm = rawQuery.trim().lowercase().replace(Regex("\\s+"), " ")
            if (norm !in trackedSearchNorms) {
                val recencyWeight = 1.2 * exp(-idx * 0.18)
                val tokens = tokenizeTitle(rawQuery)
                tokens.forEach { tok -> addWeight(keywordWeights, tok, recencyWeight) }
                extractBigrams(tokens).forEach { phrase -> addWeight(keywordWeights, phrase, recencyWeight * 1.2) }
                inferSearchIntent(
                    query = rawQuery,
                    weight = recencyWeight,
                    genreWeights = genreWeights,
                    genreLabels = genreLabels,
                    langWeights = langWeights,
                    eraWeights = eraWeights,
                    typeWeights = typeWeights,
                )
            }
        }

        fun topPositive(map: Map<String, Double>, labelLookup: (String) -> String = { it }, limit: Int = 10): List<WeightedFeature> =
            map.entries
                .filter { it.value > 0.05 }
                .sortedByDescending { it.value }
                .take(limit)
                .map { WeightedFeature(labelLookup(it.key), it.key, it.value) }

        val topGenres = topPositive(genreWeights, { k -> genreLabels[k] ?: k }, 10)
        val topActors = topPositive(actorWeights, { k -> actorLabels[k] ?: k }, 10)
        val topLanguages = topPositive(langWeights, { it.uppercase() }, 6)
        val topEras = topPositive(eraWeights, { it }, 5)
        val topTypes = topPositive(typeWeights, { it }, 6)
        val topKeywords = topPositive(keywordWeights, { it }, 12)
        val topDuration = durationWeights.entries.filter { it.value > 0.0 }.maxByOrNull { it.value }?.key

        val signalCount = taste.signals.size + taste.searchSignals.size + library.items.size + library.history.size + library.searchHistory.size

        return ComputedTasteProfile(
            genres = topGenres,
            actors = topActors,
            languages = topLanguages,
            eras = topEras,
            mediaTypes = topTypes,
            searchKeywords = topKeywords,
            preferredDurationLabel = topDuration,
            totalSignals = signalCount,
            genreWeightMap = genreWeights,
            actorWeightMap = actorWeights,
            languageWeightMap = langWeights,
            eraWeightMap = eraWeights,
            typeWeightMap = typeWeights,
            keywordWeightMap = keywordWeights,
            durationBucketWeights = durationWeights,
        )
    }

    internal data class RawCandidate(
        val id: String,
        val title: String,
        val url: String,
        val apiName: String,
        val type: TvType?,
        val posterUrl: String?,
        val rating: Double?,
        val language: String,
        val seedTitle: String? = null,
        val sectionHint: String? = null,
        val yearHint: Int? = null,
    )

    private data class CacheEntry(
        val key: String,
        val timestampMs: Long,
        val feed: RecommendationFeed,
    )

    private const val CACHE_TTL_MS = 5 * 60 * 1000L

    @Volatile
    private var lastCache: CacheEntry? = null

    fun clearCache() {
        lastCache = null
    }

    internal fun buildCacheKey(
        providers: List<ProviderEntry>,
        taste: TasteProfileSnapshot,
        library: LibrarySnapshot,
        nsfwEnabled: Boolean,
    ): String = buildString {
        append(nsfwEnabled).append('|')
        append(providers.size).append('|')
        append(providers.joinToString(",") { it.name }.hashCode()).append('|')
        append(taste.signals.size).append('|')
        append(taste.searchSignals.size).append('|')
        append(taste.mutedGenres.hashCode()).append('|')
        append(taste.mutedActors.hashCode()).append('|')
        append(taste.dismissedIds.size).append('|')
        append(library.items.size).append('|')
        append(library.history.size)
    }

    suspend fun generateRecommendations(
        providers: List<ProviderEntry>,
        taste: TasteProfileSnapshot,
        library: LibrarySnapshot,
        nsfwEnabled: Boolean,
        maxProvidersToQuery: Int = 8,
        forceRefresh: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): RecommendationFeed = withContext(Dispatchers.IO) {
        val visibleProviders = if (nsfwEnabled) {
            ContentFilters.filterVisibleProviders(providers, true)
        } else {
            providers.filterNot { it.isNsfw || isAdultLabel(it.name) }
        }
        val cacheKey = buildCacheKey(visibleProviders, taste, library, nsfwEnabled)
        if (!forceRefresh) {
            val cached = lastCache
            if (cached != null && cached.key == cacheKey && (nowMs - cached.timestampMs) in 0L..CACHE_TTL_MS) {
                return@withContext cached.feed
            }
        }

        val profile = buildTasteProfile(taste, library, nowMs)

        val candidates = harvestLocalCandidates(
            visibleProviders = visibleProviders,
            taste = taste,
            profile = profile,
            nsfwEnabled = nsfwEnabled,
            maxProviders = maxProvidersToQuery,
        )

        val feed = scoreAndRank(
            profile = profile,
            candidates = candidates,
            taste = taste,
            library = library,
            nsfwEnabled = nsfwEnabled,
        )
        if (feed.topPicks.isNotEmpty() || visibleProviders.isEmpty()) {
            lastCache = CacheEntry(cacheKey, nowMs, feed)
        }
        feed
    }

    internal fun scoreAndRank(
        profile: ComputedTasteProfile,
        candidates: List<RawCandidate>,
        taste: TasteProfileSnapshot,
        library: LibrarySnapshot,
        nsfwEnabled: Boolean,
    ): RecommendationFeed {
        val watchedOrSavedIds = (library.items.map { it.id } + library.history.map { it.itemId }).toHashSet()
        val watchedTitles = (library.items.map { it.title.lowercase() } + library.history.map { it.title.lowercase() }).toHashSet()

        val scored = candidates
            .asSequence()
            .filter { it.id !in taste.dismissedIds }
            .filter { it.id !in watchedOrSavedIds && it.title.lowercase() !in watchedTitles }
            .filter { nsfwEnabled || !isNsfwCandidate(it) }
            .distinctBy { it.apiName + "::" + it.url }
            .map { cand -> scoreSingleCandidate(cand, profile, taste) }
            .sortedByDescending { it.relevanceScore }
            .toList()

        // Diversity pass: keep max 3 items per apiName in top picks unless pool is small
        val topPicks = applyDiversity(scored, maxPerProvider = 3, limit = 24)

        val sections = mutableListOf<RecommendationSection>()
        val bySeed = scored.filter { !it.seedTitle.isNullOrBlank() }.groupBy { it.seedTitle.orEmpty() }
        bySeed.entries.take(3).forEach { (seed, items) ->
            if (items.size >= 2) {
                sections += RecommendationSection(
                    key = "seed_$seed",
                    title = "Because You Watched $seed",
                    subtitle = "Directly related titles from your installed providers",
                    items = items.take(16),
                )
            }
        }

        val topGenre = profile.genres.firstOrNull()
        if (topGenre != null) {
            val matched = scored.filter { item ->
                item.title.contains(topGenre.label, ignoreCase = true) ||
                    item.reasons.any { it.contains(topGenre.label, ignoreCase = true) }
            }
            if (matched.isNotEmpty()) {
                sections += RecommendationSection(
                    key = "genre_${topGenre.normalizedKey}",
                    title = "Top ${topGenre.label} Picks",
                    subtitle = "Ranked by your local watch & genre history",
                    items = matched.take(16),
                )
            }
        }

        val topKeyword = profile.searchKeywords.firstOrNull()
        val searchSectionItems = scored.filter { item ->
            item.reasons.any { it.startsWith("Matches \"", ignoreCase = true) || it.startsWith("Search:", ignoreCase = true) } ||
                (topKeyword != null && item.title.contains(topKeyword.label, ignoreCase = true))
        }
        if (searchSectionItems.isNotEmpty()) {
            val labelHint = topKeyword?.label?.let { " ($it)" }.orEmpty()
            sections += RecommendationSection(
                key = "kw_${topKeyword?.normalizedKey ?: "searches"}",
                title = "Inspired by Your Searches$labelHint",
                subtitle = "Matched locally from your search phrases, clicks & intent",
                items = searchSectionItems.take(16),
            )
        }

        return RecommendationFeed(
            profile = profile,
            topPicks = topPicks,
            sections = sections,
            candidatesScanned = candidates.size,
        )
    }

    private fun scoreSingleCandidate(
        cand: RawCandidate,
        profile: ComputedTasteProfile,
        taste: TasteProfileSnapshot,
    ): ScoredRecommendation {
        var score = 0.0
        val reasons = mutableListOf<String>()

        // Seed relation boost (collaborative/item-item signal from LoadResponse.recommendations)
        if (!cand.seedTitle.isNullOrBlank()) {
            score += 3.2
            reasons += "Similar to ${cand.seedTitle}"
        }

        // Media type match
        val typeKey = cand.type?.name
        if (typeKey != null) {
            val tw = profile.typeWeightMap[typeKey] ?: 0.0
            if (tw > 0.0) {
                score += ln(1.0 + tw) * 1.4
            }
        }

        // Language match (skip if muted)
        val langKey = cand.language.trim().lowercase()
        if (langKey.isNotEmpty()) {
            if (langKey in taste.mutedLanguages) {
                score -= 5.0
            } else {
                val lw = profile.languageWeightMap[langKey] ?: 0.0
                if (lw > 0.0) {
                    score += ln(1.0 + lw) * 1.1
                    reasons += langKey.uppercase()
                }
            }
        }

        // Genre / section / keyword overlap
        val titleTokens = tokenizeTitle(cand.title)
        val tokens = (titleTokens + tokenizeTitle(cand.sectionHint.orEmpty()) + extractBigrams(titleTokens)).distinct()
        val matchedGenres = profile.genres.filter { g ->
            g.normalizedKey !in taste.mutedGenres &&
                (cand.sectionHint?.contains(g.label, ignoreCase = true) == true ||
                    cand.title.contains(g.label, ignoreCase = true))
        }
        if (matchedGenres.isNotEmpty()) {
            val synergyBonus = if (matchedGenres.size > 1) (matchedGenres.size - 1) * 0.65 else 0.0
            score += matchedGenres.sumOf { ln(1.0 + it.weight) } * 1.6 + synergyBonus
            reasons += matchedGenres.first().label
        }

        val matchedKeywords = tokens.mapNotNull { tok ->
            profile.keywordWeightMap[tok]?.takeIf { it > 0.1 }?.let { tok to it }
        }
        if (matchedKeywords.isNotEmpty()) {
            score += matchedKeywords.sumOf { ln(1.0 + it.second) } * 1.25
            val topTok = matchedKeywords.maxByOrNull { it.second }?.first
            if (topTok != null && reasons.none { it.equals(topTok, ignoreCase = true) }) {
                reasons += "Matches \"$topTok\""
            }
        }
        if (cand.sectionHint?.startsWith("Search:", ignoreCase = true) == true) {
            score += 1.15
            reasons += cand.sectionHint
        }

        // Year / Era match (from explicit year or title suffix)
        val inferredYear = cand.yearHint ?: extractYearFromTitle(cand.title)
        eraForYear(inferredYear)?.let { era ->
            val ew = profile.eraWeightMap[era] ?: 0.0
            if (ew > 0.0) {
                score += ln(1.0 + ew) * 0.9
                reasons += era
            }
        }

        // Rating quality tie-breaker
        val rating = cand.rating?.takeIf { it > 0.0 }
        if (rating != null) {
            score += (rating / 10.0) * 1.3
        }

        // Fallback reason if nothing specific triggered
        if (reasons.isEmpty()) {
            cand.type?.let { reasons += it.name }
        }

        return ScoredRecommendation(
            id = cand.id,
            title = cand.title,
            url = cand.url,
            apiName = cand.apiName,
            typeName = cand.type?.name ?: "Movie",
            type = cand.type,
            posterUrl = cand.posterUrl,
            scoreText = rating?.let { "%.1f".format(it) },
            relevanceScore = score,
            reasons = reasons.distinct().take(3),
            seedTitle = cand.seedTitle,
            sectionHint = cand.sectionHint,
        )
    }

    private suspend fun harvestLocalCandidates(
        visibleProviders: List<ProviderEntry>,
        taste: TasteProfileSnapshot,
        profile: ComputedTasteProfile,
        nsfwEnabled: Boolean,
        maxProviders: Int,
    ): List<RawCandidate> = supervisorScope {
        val collected = mutableListOf<RawCandidate>()

        // 1. Always include locally cached recommendations from previously opened titles (0 network latency)
        val providerLangMap = visibleProviders.associate { it.name to it.lang }
        taste.cachedRelated.forEach { rel ->
            val parsedType = runCatching { TvType.valueOf(rel.type) }.getOrNull()
            if (nsfwEnabled || parsedType != TvType.NSFW) {
                val cand = RawCandidate(
                    id = rel.id,
                    title = rel.title,
                    url = rel.url,
                    apiName = rel.apiName,
                    type = parsedType,
                    posterUrl = rel.posterUrl,
                    rating = rel.score,
                    language = rel.language.ifBlank { providerLangMap[rel.apiName].orEmpty() },
                    seedTitle = rel.seedTitle,
                )
                if (nsfwEnabled || !isNsfwCandidate(cand)) {
                    collected += cand
                }
            }
        }

        // 2. Pull home feeds & targeted queries from top visible providers (prioritize providers matching user languages)
        val prioritizedProviders = visibleProviders
            .filter { it.api.hasMainPage }
            .sortedByDescending { entry ->
                val langKey = entry.lang.trim().lowercase()
                (profile.languageWeightMap[langKey] ?: 0.0) + if (entry.isBuiltIn) 0.5 else 1.0
            }
            .take(maxProviders)

        val recentSearchQueries = taste.searchSignals
            .sortedByDescending { it.lastSearchedMs }
            .map { it.query }
            .take(3)
        val searchQueries = (recentSearchQueries +
            profile.genres.take(2).map { it.label } +
            profile.actors.take(1).map { it.label } +
            profile.searchKeywords.take(2).map { it.label })
            .distinct()
            .take(5)

        val semaphore = Semaphore(6)
        val fetchedLists = prioritizedProviders.map { entry ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    fetchProviderCandidates(entry, searchQueries, recentSearchQueries.toSet(), nsfwEnabled)
                }
            }
        }.awaitAll()

        fetchedLists.forEach { collected += it }
        collected
    }

    private suspend fun fetchProviderCandidates(
        entry: ProviderEntry,
        searchQueries: List<String>,
        userSearchSet: Set<String>,
        nsfwEnabled: Boolean,
    ): List<RawCandidate> {
        val out = mutableListOf<RawCandidate>()
        try {
            val firstPage = entry.api.mainPage.firstOrNull()
            if (firstPage != null) {
                val resp = withTimeoutOrNull(3_500L) {
                    entry.api.getMainPage(1, MainPageRequest(firstPage.name, firstPage.data, firstPage.horizontalImages))
                }
                resp?.items.orEmpty().forEach { section ->
                    section.list.forEach { item ->
                        if (ContentFilters.filterSearchItem(item, nsfwEnabled)) {
                            out += item.toRawCandidate(entry.lang, sectionHint = section.name)
                        }
                    }
                }
            }
            for (q in searchQueries.take(2)) {
                val res = withTimeoutOrNull(2_800L) { entry.api.search(q, 1)?.items }
                val hint = if (q in userSearchSet) "Search: $q" else q
                res.orEmpty().take(12).forEach { item ->
                    if (ContentFilters.filterSearchItem(item, nsfwEnabled)) {
                        out += item.toRawCandidate(entry.lang, sectionHint = hint)
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Isolate failing providers cleanly
        }
        return out
    }

    private fun SearchResponse.toRawCandidate(language: String, sectionHint: String?): RawCandidate =
        RawCandidate(
            id = "${apiName}::${url}",
            title = name,
            url = url,
            apiName = apiName,
            type = type,
            posterUrl = posterUrl,
            rating = score?.toDouble(10),
            language = language,
            sectionHint = sectionHint,
        )

    private fun applyDiversity(
        sorted: List<ScoredRecommendation>,
        maxPerProvider: Int,
        limit: Int,
    ): List<ScoredRecommendation> {
        val counts = HashMap<String, Int>()
        val selected = mutableListOf<ScoredRecommendation>()
        val overflow = mutableListOf<ScoredRecommendation>()
        for (item in sorted) {
            val c = counts[item.apiName] ?: 0
            if (c < maxPerProvider) {
                selected += item
                counts[item.apiName] = c + 1
            } else {
                overflow += item
            }
            if (selected.size >= limit) break
        }
        if (selected.size < limit) {
            for (item in overflow) {
                selected += item
                if (selected.size >= limit) break
            }
        }
        return selected
    }

    internal fun computeEngagementWeight(
        sig: LocalTasteSignal,
        status: WatchStatus?,
        isFavorite: Boolean,
        watchedEpisodesCount: Int,
        nowMs: Long,
    ): Double {
        val ageDays = ((nowMs - sig.lastSignalMs).coerceAtLeast(0L)) / 86_400_000.0
        val decay = exp(-ageDays / 30.0)
        if (status == WatchStatus.Dropped) {
            return -1.5 * decay
        }
        val statusBoost = statusMultiplier(status, isFavorite, watchedEpisodesCount)
        val completionBoost = 0.6 + (sig.completionRatio.coerceIn(0.0, 1.0) * 1.4)
        val repeatBoost = ln(1.0 + sig.viewCount.coerceAtLeast(1))
        return (statusBoost + completionBoost + repeatBoost * 0.5) * decay
    }

    private fun statusMultiplier(status: WatchStatus?, isFavorite: Boolean, watchedEpisodesCount: Int): Double {
        val base = when (status) {
            WatchStatus.Completed -> 1.8
            WatchStatus.Watching -> 1.5
            WatchStatus.PlanToWatch -> 0.8
            WatchStatus.OnHold -> 0.5
            WatchStatus.Dropped -> -1.5
            null -> 0.6
        }
        val favBoost = if (isFavorite) 1.4 else 0.0
        val epBoost = if (watchedEpisodesCount > 0) ln(1.0 + watchedEpisodesCount) * 0.45 else 0.0
        return base + favBoost + epBoost
    }

    internal fun eraForYear(year: Int?): String? {
        year ?: return null
        if (year < 1900 || year > 2100) return null
        return when {
            year >= 2020 -> "2020s"
            year >= 2010 -> "2010s"
            year >= 2000 -> "2000s"
            year >= 1990 -> "1990s"
            else -> "Classic (<1990)"
        }
    }

    internal fun durationBucket(minutes: Int?): String? {
        minutes ?: return null
        if (minutes <= 0) return null
        return when {
            minutes < 45 -> "Short (<45m)"
            minutes <= 130 -> "Feature (45-130m)"
            else -> "Epic (>130m)"
        }
    }

    internal fun tokenizeTitle(text: String): List<String> =
        text.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in stopWords }
            .distinct()

    internal fun extractBigrams(tokens: List<String>): List<String> {
        if (tokens.size < 2) return emptyList()
        return (0 until tokens.size - 1).map { i -> "${tokens[i]} ${tokens[i + 1]}" }.distinct()
    }

    private fun inferSearchIntent(
        query: String,
        weight: Double,
        genreWeights: MutableMap<String, Double>,
        genreLabels: MutableMap<String, String>,
        langWeights: MutableMap<String, Double>,
        eraWeights: MutableMap<String, Double>,
        typeWeights: MutableMap<String, Double>,
    ) {
        val lower = query.lowercase()
        val knownGenres = listOf(
            "action" to "Action", "adventure" to "Adventure", "animation" to "Animation",
            "comedy" to "Comedy", "crime" to "Crime", "documentary" to "Documentary",
            "drama" to "Drama", "fantasy" to "Fantasy", "horror" to "Horror",
            "mystery" to "Mystery", "romance" to "Romance", "sci-fi" to "Sci-Fi",
            "scifi" to "Sci-Fi", "thriller" to "Thriller", "western" to "Western",
        )
        knownGenres.forEach { (needle, label) ->
            if (Regex("\\b${Regex.escape(needle)}\\b").containsMatchIn(lower)) {
                val key = label.lowercase()
                genreLabels.putIfAbsent(key, label)
                genreWeights[key] = (genreWeights[key] ?: 0.0) + weight * 0.85
            }
        }
        val knownLangs = mapOf(
            "english" to "en", "hindi" to "hi", "tamil" to "ta", "telugu" to "te",
            "malayalam" to "ml", "kannada" to "kn", "japanese" to "ja", "korean" to "ko",
            "spanish" to "es", "french" to "fr", "german" to "de", "arabic" to "ar",
        )
        knownLangs.forEach { (needle, code) ->
            if (Regex("\\b$needle\\b").containsMatchIn(lower)) {
                langWeights[code] = (langWeights[code] ?: 0.0) + weight * 0.8
            }
        }
        val knownTypes = mapOf(
            "anime" to "Anime", "movie" to "Movie", "movies" to "Movie",
            "series" to "TvSeries", "kdrama" to "AsianDrama", "documentary" to "Documentary",
        )
        knownTypes.forEach { (needle, typeName) ->
            if (Regex("\\b$needle\\b").containsMatchIn(lower)) {
                typeWeights[typeName] = (typeWeights[typeName] ?: 0.0) + weight * 0.75
            }
        }
        extractYearFromTitle(query)?.let { year ->
            eraForYear(year)?.let { era ->
                eraWeights[era] = (eraWeights[era] ?: 0.0) + weight * 0.75
            }
        }
    }

    private fun extractYearFromTitle(title: String): Int? =
        Regex("\\b(19\\d{2}|20\\d{2})\\b").find(title)?.groupValues?.getOrNull(1)?.toIntOrNull()

    private val adultLabelRegex = Regex(
        """(?:\bnsfw\b|\bxxx\b|\bporn(?:hub|o)?\b|\bhentai\b|\berotic(?:a)?\b|\bjav\b|\badult\b|\b18\+\b|\bonlyfans\b|\bsex\s*scenes?\b|\bsoftcore\b|\buncensored\s+18\b)""",
        RegexOption.IGNORE_CASE,
    )

    internal fun isAdultLabel(text: String?): Boolean =
        !text.isNullOrBlank() && adultLabelRegex.containsMatchIn(text)

    internal fun isNsfwCandidate(cand: RawCandidate): Boolean =
        cand.type == TvType.NSFW ||
            isAdultLabel(cand.apiName) ||
            isAdultLabel(cand.sectionHint) ||
            isAdultLabel(cand.title)
}

