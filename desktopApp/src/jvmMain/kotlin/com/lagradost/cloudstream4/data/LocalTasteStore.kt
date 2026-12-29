package com.lagradost.cloudstream4.data

import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream4.DesktopPaths
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import java.io.File

@Serializable
data class LocalTasteSignal(
    val itemId: String,
    val title: String,
    val url: String,
    val apiName: String,
    val type: String,
    val language: String = "",
    val genres: List<String> = emptyList(),
    val actors: List<String> = emptyList(),
    val year: Int? = null,
    val durationMinutes: Int? = null,
    val score: Double? = null,
    val posterUrl: String? = null,
    val viewCount: Int = 1,
    val watchedSeconds: Long = 0L,
    val completionRatio: Double = 0.0,
    val lastSignalMs: Long = System.currentTimeMillis(),
)

@Serializable
data class CachedRecommendationCandidate(
    val id: String,
    val title: String,
    val url: String,
    val apiName: String,
    val type: String,
    val posterUrl: String? = null,
    val score: Double? = null,
    val seedTitle: String,
    val seedItemId: String,
    val language: String = "",
    val cachedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class SearchSignal(
    val query: String,
    val normalizedQuery: String,
    val searchCount: Int = 1,
    val clickedItemIds: List<String> = emptyList(),
    val clickedTitles: List<String> = emptyList(),
    val resultCount: Int = 0,
    val lastSearchedMs: Long = System.currentTimeMillis(),
)

@Serializable
data class TasteProfileSnapshot(
    val signals: List<LocalTasteSignal> = emptyList(),
    val searchSignals: List<SearchSignal> = emptyList(),
    val cachedRelated: List<CachedRecommendationCandidate> = emptyList(),
    val mutedGenres: Set<String> = emptySet(),
    val mutedActors: Set<String> = emptySet(),
    val mutedLanguages: Set<String> = emptySet(),
    val dismissedIds: Set<String> = emptySet(),
)

/**
 * 100% on-device taste signal store persisted locally in `%APPDATA%/CloudStream/taste_profile.json`.
 * No data ever leaves the device.
 */
class LocalTasteStore(
    private val file: File = DesktopPaths.tasteProfileFile,
) {
    private val lock = Any()
    private val _snapshot = MutableStateFlow(DesktopStorage.readJson(file, TasteProfileSnapshot()))
    val snapshot: StateFlow<TasteProfileSnapshot> = _snapshot.asStateFlow()

    private fun mutate(
        immediateDisk: Boolean = true,
        transform: (TasteProfileSnapshot) -> TasteProfileSnapshot,
    ) {
        val next: TasteProfileSnapshot
        synchronized(lock) {
            next = transform(_snapshot.value)
            _snapshot.value = next
        }
        if (immediateDisk) {
            runCatching { DesktopStorage.writeJsonAtomic(file, next, compact = true) }
        } else {
            DesktopStorage.writeJsonAsync(file, next, compact = true)
        }
    }

    fun flush() {
        val snap = synchronized(lock) { _snapshot.value }
        runCatching { DesktopStorage.writeJsonAtomic(file, snap, compact = true) }
    }

    fun recordLoadMetadata(
        itemId: String,
        apiName: String,
        url: String,
        language: String,
        response: LoadResponse,
        paused: Boolean,
    ) {
        if (paused) return
        val now = System.currentTimeMillis()
        val genres = response.tags.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(12)
        val actors = response.actors.orEmpty().mapNotNull { it.actor.name.trim().takeIf { n -> n.isNotEmpty() } }
            .distinct().take(12)
        val recos = response.recommendations.orEmpty().take(15).map { rec ->
            CachedRecommendationCandidate(
                id = "${rec.apiName}::${rec.url}",
                title = rec.name,
                url = rec.url,
                apiName = rec.apiName,
                type = rec.type?.name ?: response.type.name,
                posterUrl = rec.posterUrl,
                score = rec.score?.toDouble(10),
                seedTitle = response.name,
                seedItemId = itemId,
                language = language,
                cachedAtMs = now,
            )
        }

        mutate { current ->
            val existing = current.signals.firstOrNull { it.itemId == itemId }
            val updated = LocalTasteSignal(
                itemId = itemId,
                title = response.name,
                url = url,
                apiName = apiName,
                type = response.type.name,
                language = language.ifBlank { existing?.language.orEmpty() },
                genres = genres.ifEmpty { existing?.genres.orEmpty() },
                actors = actors.ifEmpty { existing?.actors.orEmpty() },
                year = response.year ?: existing?.year,
                durationMinutes = response.duration ?: existing?.durationMinutes,
                score = response.score?.toDouble(10) ?: existing?.score,
                posterUrl = response.posterUrl ?: existing?.posterUrl,
                viewCount = (existing?.viewCount ?: 0) + 1,
                watchedSeconds = existing?.watchedSeconds ?: 0L,
                completionRatio = existing?.completionRatio ?: 0.0,
                lastSignalMs = now,
            )
            val nextSignals = (listOf(updated) + current.signals.filterNot { it.itemId == itemId }).take(300)
            val nextRelated = mergeRelated(current.cachedRelated, recos)
            current.copy(signals = nextSignals, cachedRelated = nextRelated)
        }
    }

    fun recordPlaybackEngagement(
        itemId: String,
        title: String,
        url: String,
        apiName: String,
        type: String,
        language: String,
        posterUrl: String?,
        positionSeconds: Long,
        durationSeconds: Long,
        paused: Boolean,
    ) {
        if (paused) return
        val now = System.currentTimeMillis()
        val ratio = if (durationSeconds > 0L && positionSeconds > 0L) {
            (positionSeconds.toDouble() / durationSeconds.toDouble()).coerceIn(0.0, 1.0)
        } else {
            0.35 // launching playback indicates meaningful interest even before IPC position arrives
        }
        mutate(immediateDisk = false) { current ->
            val existing = current.signals.firstOrNull { it.itemId == itemId }
            val updated = existing?.copy(
                watchedSeconds = maxOf(existing.watchedSeconds, positionSeconds),
                completionRatio = maxOf(existing.completionRatio, ratio),
                lastSignalMs = now,
            ) ?: LocalTasteSignal(
                itemId = itemId,
                title = title,
                url = url,
                apiName = apiName,
                type = type,
                language = language,
                posterUrl = posterUrl,
                viewCount = 1,
                watchedSeconds = positionSeconds.coerceAtLeast(0L),
                completionRatio = ratio,
                lastSignalMs = now,
            )
            val nextSignals = (listOf(updated) + current.signals.filterNot { it.itemId == itemId }).take(300)
            current.copy(signals = nextSignals)
        }
    }

    fun recordSearch(query: String, resultCount: Int = 0) {
        val clean = query.trim()
        val norm = clean.lowercase().replace(Regex("\\s+"), " ")
        if (norm.length < 2) return
        val now = System.currentTimeMillis()
        mutate { current ->
            val existing = current.searchSignals.firstOrNull { it.normalizedQuery == norm }
            val updated = existing?.copy(
                query = clean,
                searchCount = existing.searchCount + 1,
                resultCount = if (resultCount > 0) resultCount else existing.resultCount,
                lastSearchedMs = now,
            ) ?: SearchSignal(
                query = clean,
                normalizedQuery = norm,
                searchCount = 1,
                resultCount = resultCount,
                lastSearchedMs = now,
            )
            val next = (listOf(updated) + current.searchSignals.filterNot { it.normalizedQuery == norm }).take(150)
            current.copy(searchSignals = next)
        }
    }

    fun recordSearchClick(query: String, itemId: String, itemTitle: String) {
        val norm = query.trim().lowercase().replace(Regex("\\s+"), " ")
        if (norm.length < 2) return
        val now = System.currentTimeMillis()
        mutate { current ->
            val existing = current.searchSignals.firstOrNull { it.normalizedQuery == norm }
                ?: SearchSignal(query = query.trim(), normalizedQuery = norm, lastSearchedMs = now)
            val nextIds = (listOf(itemId) + existing.clickedItemIds.filterNot { it == itemId }).take(20)
            val nextTitles = (listOf(itemTitle) + existing.clickedTitles.filterNot { it == itemTitle }).take(20)
            val updated = existing.copy(
                clickedItemIds = nextIds,
                clickedTitles = nextTitles,
                lastSearchedMs = now,
            )
            val next = (listOf(updated) + current.searchSignals.filterNot { it.normalizedQuery == norm }).take(150)
            current.copy(searchSignals = next)
        }
    }

    fun dismissCandidate(itemId: String) {
        mutate { current ->
            val next = (current.dismissedIds + itemId).toList().takeLast(500).toSet()
            current.copy(dismissedIds = next)
        }
    }

    fun toggleMutedGenre(genre: String) {
        val key = genre.trim().lowercase()
        if (key.isEmpty()) return
        mutate { current ->
            val next = if (key in current.mutedGenres) current.mutedGenres - key else current.mutedGenres + key
            current.copy(mutedGenres = next)
        }
    }

    fun toggleMutedActor(actor: String) {
        val key = actor.trim().lowercase()
        if (key.isEmpty()) return
        mutate { current ->
            val next = if (key in current.mutedActors) current.mutedActors - key else current.mutedActors + key
            current.copy(mutedActors = next)
        }
    }

    fun toggleMutedLanguage(language: String) {
        val key = language.trim().lowercase()
        if (key.isEmpty()) return
        mutate { current ->
            val next = if (key in current.mutedLanguages) current.mutedLanguages - key else current.mutedLanguages + key
            current.copy(mutedLanguages = next)
        }
    }

    fun clearAll() {
        mutate { TasteProfileSnapshot() }
    }

    private fun mergeRelated(
        existing: List<CachedRecommendationCandidate>,
        incoming: List<CachedRecommendationCandidate>,
    ): List<CachedRecommendationCandidate> {
        if (incoming.isEmpty()) return existing
        val byId = LinkedHashMap<String, CachedRecommendationCandidate>()
        for (item in incoming) byId[item.id] = item
        for (item in existing) {
            if (item.id !in byId) byId[item.id] = item
        }
        return byId.values.take(400)
    }

    companion object {
        fun candidateId(item: SearchResponse): String = "${item.apiName}::${item.url}"
    }
}
