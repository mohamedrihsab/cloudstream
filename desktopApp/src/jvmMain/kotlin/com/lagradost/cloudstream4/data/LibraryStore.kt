package com.lagradost.cloudstream4.data

import com.lagradost.cloudstream4.DesktopPaths
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

class LibraryStore(
    private val file: File = DesktopPaths.libraryFile,
) {
    private val lock = Any()
    private val _snapshot = MutableStateFlow(DesktopStorage.readJson(file, LibrarySnapshot()))
    val snapshot: StateFlow<LibrarySnapshot> = _snapshot.asStateFlow()

    private fun mutate(
        immediateDisk: Boolean = true,
        transform: (LibrarySnapshot) -> LibrarySnapshot,
    ) {
        val next: LibrarySnapshot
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

    fun getItem(id: String): LibraryItem? = _snapshot.value.items.firstOrNull { it.id == id }

    fun itemId(apiName: String, url: String): String = "$apiName::$url"

    fun upsertItem(item: LibraryItem) {
        val now = System.currentTimeMillis()
        mutate { current ->
            val updated = item.copy(updatedAtMs = now)
            val without = current.items.filterNot { it.id == item.id }
            current.copy(items = (listOf(updated) + without).take(MAX_LIBRARY_ITEMS))
        }
    }

    fun setWatchStatus(
        apiName: String,
        url: String,
        title: String,
        type: String,
        posterUrl: String?,
        year: Int?,
        score: Double?,
        status: WatchStatus,
        totalEpisodes: Int? = null,
    ) {
        val id = itemId(apiName, url)
        val now = System.currentTimeMillis()
        mutate { current ->
            val existing = current.items.firstOrNull { it.id == id }
            val updated = existing?.copy(
                title = title,
                type = type,
                posterUrl = posterUrl ?: existing.posterUrl,
                year = year ?: existing.year,
                score = score ?: existing.score,
                status = status,
                totalEpisodes = totalEpisodes ?: existing.totalEpisodes,
                updatedAtMs = now,
            ) ?: LibraryItem(
                id = id,
                title = title,
                url = url,
                apiName = apiName,
                type = type,
                posterUrl = posterUrl,
                year = year,
                score = score,
                status = status,
                totalEpisodes = totalEpisodes,
                addedAtMs = now,
                updatedAtMs = now,
            )
            current.copy(items = (listOf(updated) + current.items.filterNot { it.id == id }).take(MAX_LIBRARY_ITEMS))
        }
    }

    fun toggleFavorite(
        apiName: String,
        url: String,
        title: String,
        type: String,
        posterUrl: String?,
        year: Int? = null,
        score: Double? = null,
    ) {
        val id = itemId(apiName, url)
        val now = System.currentTimeMillis()
        mutate { current ->
            val existing = current.items.firstOrNull { it.id == id }
            val updated = existing?.copy(
                isFavorite = !existing.isFavorite,
                updatedAtMs = now,
            ) ?: LibraryItem(
                id = id,
                title = title,
                url = url,
                apiName = apiName,
                type = type,
                posterUrl = posterUrl,
                year = year,
                score = score,
                status = WatchStatus.PlanToWatch,
                isFavorite = true,
                addedAtMs = now,
                updatedAtMs = now,
            )
            current.copy(items = (listOf(updated) + current.items.filterNot { it.id == id }).take(MAX_LIBRARY_ITEMS))
        }
    }

    fun toggleEpisodeWatched(
        apiName: String,
        url: String,
        title: String,
        type: String,
        posterUrl: String?,
        episodeKey: String,
        totalEpisodes: Int? = null,
    ) {
        val id = itemId(apiName, url)
        val now = System.currentTimeMillis()
        mutate { current ->
            val existing = current.items.firstOrNull { it.id == id }
            val watched = existing?.watchedEpisodes.orEmpty()
            val nextWatched = if (episodeKey in watched) watched - episodeKey else watched + episodeKey
            val autoStatus = when {
                existing != null -> existing.status
                nextWatched.isNotEmpty() -> WatchStatus.Watching
                else -> WatchStatus.PlanToWatch
            }
            val updated = existing?.copy(
                watchedEpisodes = nextWatched,
                totalEpisodes = totalEpisodes ?: existing.totalEpisodes,
                status = autoStatus,
                updatedAtMs = now,
            ) ?: LibraryItem(
                id = id,
                title = title,
                url = url,
                apiName = apiName,
                type = type,
                posterUrl = posterUrl,
                status = autoStatus,
                watchedEpisodes = nextWatched,
                totalEpisodes = totalEpisodes,
                addedAtMs = now,
                updatedAtMs = now,
            )
            current.copy(items = (listOf(updated) + current.items.filterNot { it.id == id }).take(MAX_LIBRARY_ITEMS))
        }
    }

    fun markEpisodesWatched(
        apiName: String,
        url: String,
        title: String,
        type: String,
        posterUrl: String?,
        episodeKeys: List<String>,
        totalEpisodes: Int? = null,
    ) {
        if (episodeKeys.isEmpty()) return
        val id = itemId(apiName, url)
        val now = System.currentTimeMillis()
        mutate { current ->
            val existing = current.items.firstOrNull { it.id == id }
            val nextWatched = existing?.watchedEpisodes.orEmpty() + episodeKeys
            val autoStatus = when {
                existing != null && existing.status != WatchStatus.PlanToWatch -> existing.status
                else -> WatchStatus.Watching
            }
            val updated = existing?.copy(
                watchedEpisodes = nextWatched,
                totalEpisodes = totalEpisodes ?: existing.totalEpisodes,
                status = autoStatus,
                updatedAtMs = now,
            ) ?: LibraryItem(
                id = id,
                title = title,
                url = url,
                apiName = apiName,
                type = type,
                posterUrl = posterUrl,
                status = autoStatus,
                watchedEpisodes = nextWatched,
                totalEpisodes = totalEpisodes,
                addedAtMs = now,
                updatedAtMs = now,
            )
            current.copy(items = (listOf(updated) + current.items.filterNot { it.id == id }).take(MAX_LIBRARY_ITEMS))
        }
    }

    fun removeItem(id: String) {
        mutate { current ->
            current.copy(items = current.items.filterNot { it.id == id })
        }
    }

    fun recordHistory(entry: WatchHistoryEntry) {
        val now = System.currentTimeMillis()
        mutate { current ->
            val updated = entry.copy(watchedAtMs = now)
            val filtered = current.history.filterNot {
                it.itemId == entry.itemId && it.episodeKey == entry.episodeKey
            }
            val nextHistory = (listOf(updated) + filtered).take(MAX_HISTORY_ENTRIES)
            val items = if (entry.episodeKey != null) {
                current.items.map { item ->
                    if (item.id == entry.itemId) {
                        item.copy(
                            watchedEpisodes = item.watchedEpisodes + entry.episodeKey,
                            status = if (item.status == WatchStatus.PlanToWatch) WatchStatus.Watching else item.status,
                            updatedAtMs = now,
                        )
                    } else item
                }
            } else {
                current.items
            }
            current.copy(history = nextHistory, items = items)
        }
    }

    fun updatePlaybackProgress(
        itemId: String,
        episodeKey: String?,
        positionSeconds: Long,
        durationSeconds: Long,
    ) {
        if (positionSeconds <= 0L) return
        val now = System.currentTimeMillis()
        val markCompleted = durationSeconds > 0L && positionSeconds >= (durationSeconds * 0.90).toLong()
        mutate(immediateDisk = false) { current ->
            var changed = false
            val updatedHistory = current.history.map { entry ->
                if (entry.itemId == itemId && entry.episodeKey == episodeKey) {
                    changed = true
                    entry.copy(
                        positionSeconds = positionSeconds,
                        durationSeconds = durationSeconds.coerceAtLeast(entry.durationSeconds),
                        watchedAtMs = now,
                    )
                } else entry
            }
            val updatedItems = if (markCompleted && episodeKey != null) {
                current.items.map { item ->
                    if (item.id == itemId && episodeKey !in item.watchedEpisodes) {
                        changed = true
                        item.copy(
                            watchedEpisodes = item.watchedEpisodes + episodeKey,
                            updatedAtMs = now,
                        )
                    } else item
                }
            } else current.items
            if (!changed) current else current.copy(history = updatedHistory, items = updatedItems)
        }
    }

    fun clearHistory() {
        mutate(immediateDisk = true) { it.copy(history = emptyList()) }
    }

    fun removeHistoryEntry(itemId: String, episodeKey: String?) {
        mutate { current ->
            current.copy(
                history = current.history.filterNot { it.itemId == itemId && it.episodeKey == episodeKey }
            )
        }
    }

    fun addSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        mutate { current ->
            val updated = (listOf(trimmed) + current.searchHistory.filterNot { it.equals(trimmed, ignoreCase = true) })
                .take(MAX_SEARCH_HISTORY)
            current.copy(searchHistory = updated)
        }
    }

    fun removeSearchQuery(query: String) {
        mutate { current ->
            current.copy(searchHistory = current.searchHistory.filterNot { it == query })
        }
    }

    fun clearSearchHistory() {
        mutate(immediateDisk = true) { it.copy(searchHistory = emptyList()) }
    }

    fun replaceSnapshot(snapshot: LibrarySnapshot) {
        mutate(immediateDisk = true) { snapshot }
    }

    companion object {
        const val MAX_LIBRARY_ITEMS = 2_000
        const val MAX_HISTORY_ENTRIES = 200
        const val MAX_SEARCH_HISTORY = 20
    }
}
