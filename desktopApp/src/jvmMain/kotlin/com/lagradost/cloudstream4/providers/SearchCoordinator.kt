package com.lagradost.cloudstream4.providers

import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

enum class ProviderSearchStatus {
    Searching,
    Done,
    Empty,
    TimedOut,
    Failed,
}

data class ProviderSearchResult(
    val providerName: String,
    val badge: String,
    val status: ProviderSearchStatus,
    val items: List<SearchResponse> = emptyList(),
    val errorMessage: String? = null,
    val durationMs: Long = 0L,
)

data class SearchProgressSnapshot(
    val query: String,
    val totalProviders: Int,
    val completedProviders: Int,
    val isRunning: Boolean,
    val resultsByProvider: Map<String, ProviderSearchResult>,
) {
    val totalItems: Int
        get() = resultsByProvider.values.sumOf { it.items.size }
}

/**
 * Incremental, bounded-concurrency search coordinator.
 * Emits a fresh [SearchProgressSnapshot] as each provider finishes so fast providers
 * appear immediately without waiting for slow or broken extensions.
 */
object SearchCoordinator {
    const val DEFAULT_TIMEOUT_MS = 8_000L
    const val DEFAULT_MAX_CONCURRENCY = 8

    fun searchIncremental(
        targetProviders: List<ProviderEntry>,
        query: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        maxConcurrency: Int = DEFAULT_MAX_CONCURRENCY,
        nsfwEnabled: Boolean = false,
        searchFn: suspend (MainAPI, String) -> List<SearchResponse>? = { api, q ->
            api.search(q, 1)?.items
        },
    ): Flow<SearchProgressSnapshot> = channelFlow {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || targetProviders.isEmpty()) {
            send(
                SearchProgressSnapshot(
                    query = trimmed,
                    totalProviders = targetProviders.size,
                    completedProviders = 0,
                    isRunning = false,
                    resultsByProvider = emptyMap(),
                )
            )
            return@channelFlow
        }

        val stateMutex = Mutex()
        val results = LinkedHashMap<String, ProviderSearchResult>()
        var completed = 0
        val semaphore = Semaphore(maxConcurrency.coerceAtLeast(1))

        send(
            SearchProgressSnapshot(
                query = trimmed,
                totalProviders = targetProviders.size,
                completedProviders = 0,
                isRunning = true,
                resultsByProvider = emptyMap(),
            )
        )

        supervisorScope {
            for (entry in targetProviders) {
                launch(Dispatchers.IO) {
                    val result = semaphore.withPermit {
                        runSingleProvider(
                            entry = entry,
                            query = trimmed,
                            timeoutMs = timeoutMs,
                            nsfwEnabled = nsfwEnabled,
                            searchFn = searchFn,
                        )
                    }
                    stateMutex.withLock {
                        results[entry.name] = result
                        completed += 1
                        send(
                            SearchProgressSnapshot(
                                query = trimmed,
                                totalProviders = targetProviders.size,
                                completedProviders = completed,
                                isRunning = completed < targetProviders.size,
                                resultsByProvider = LinkedHashMap(results),
                            )
                        )
                    }
                }
            }
        }
    }

    private suspend fun runSingleProvider(
        entry: ProviderEntry,
        query: String,
        timeoutMs: Long,
        nsfwEnabled: Boolean,
        searchFn: suspend (MainAPI, String) -> List<SearchResponse>?,
    ): ProviderSearchResult {
        val startNs = System.nanoTime()
        return try {
            val raw = withTimeout(timeoutMs) {
                searchFn(entry.api, query)
            }
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
            if (raw == null) {
                ProviderSearchResult(entry.name, entry.badge, ProviderSearchStatus.Empty, durationMs = elapsedMs)
            } else {
                val filtered = raw.filter { ContentFilters.filterSearchItem(it, nsfwEnabled) }
                val status = if (filtered.isNotEmpty()) ProviderSearchStatus.Done else ProviderSearchStatus.Empty
                ProviderSearchResult(entry.name, entry.badge, status, items = filtered, durationMs = elapsedMs)
            }
        } catch (_: TimeoutCancellationException) {
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
            ProviderSearchResult(
                providerName = entry.name,
                badge = entry.badge,
                status = ProviderSearchStatus.TimedOut,
                errorMessage = "Timed out after ${timeoutMs / 1000}s",
                durationMs = elapsedMs,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: NotImplementedError) {
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
            ProviderSearchResult(entry.name, entry.badge, ProviderSearchStatus.Empty, durationMs = elapsedMs)
        } catch (t: Throwable) {
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
            ProviderSearchResult(
                providerName = entry.name,
                badge = entry.badge,
                status = ProviderSearchStatus.Failed,
                errorMessage = t.message?.takeIf { it.isNotBlank() } ?: t::class.simpleName,
                durationMs = elapsedMs,
            )
        }
    }

    /**
     * Returns non-empty provider groups matching the active filters in stable arrival order.
     */
    fun matchedGroups(
        snapshot: SearchProgressSnapshot?,
        selectedProviders: Set<String>,
        selectedType: TvType?,
        nsfwEnabled: Boolean,
    ): List<ProviderSearchResult> {
        snapshot ?: return emptyList()
        return snapshot.resultsByProvider.values.mapNotNull { group ->
            if (selectedProviders.isNotEmpty() && group.providerName !in selectedProviders) {
                return@mapNotNull null
            }
            val items = group.items.filter { item ->
                (selectedType == null || item.type == selectedType) &&
                    ContentFilters.filterSearchItem(item, nsfwEnabled)
            }
            if (items.isEmpty()) null else group.copy(items = items)
        }
    }

    /**
     * Returns non-empty provider groups matching [selectedCategory] and sorted by [sortOrder].
     */
    fun matchedGroupsByCategory(
        snapshot: SearchProgressSnapshot?,
        selectedProviders: Set<String>,
        selectedCategory: ContentCategory,
        nsfwEnabled: Boolean,
        sortOrder: SearchSortOrder = SearchSortOrder.Relevance,
    ): List<ProviderSearchResult> {
        snapshot ?: return emptyList()
        val filtered = snapshot.resultsByProvider.values.mapNotNull { group ->
            if (selectedProviders.isNotEmpty() && group.providerName !in selectedProviders) {
                return@mapNotNull null
            }
            val items = group.items.filter { item ->
                ContentFilters.filterSearchItem(item, nsfwEnabled) &&
                    ContentFilters.matchesCategory(
                        type = item.type,
                        title = item.name,
                        providerName = item.apiName,
                        category = selectedCategory,
                    )
            }
            if (items.isEmpty()) null else group.copy(items = sortItems(items, sortOrder))
        }
        return when (sortOrder) {
            SearchSortOrder.Fastest -> filtered.sortedBy { it.durationMs }
            SearchSortOrder.TopRated -> filtered.sortedByDescending { grp ->
                grp.items.maxOfOrNull { it.score?.toDouble(10) ?: 0.0 } ?: 0.0
            }
            else -> filtered
        }
    }

    fun sortItems(items: List<SearchResponse>, sortOrder: SearchSortOrder): List<SearchResponse> =
        when (sortOrder) {
            SearchSortOrder.TopRated -> items.sortedByDescending { it.score?.toDouble(10) ?: 0.0 }
            SearchSortOrder.TitleAZ -> items.sortedBy { it.name.lowercase() }
            SearchSortOrder.Relevance, SearchSortOrder.Fastest -> items
        }

    fun categoryCounts(
        snapshot: SearchProgressSnapshot?,
        selectedProviders: Set<String>,
        nsfwEnabled: Boolean,
    ): Map<ContentCategory, Int> {
        snapshot ?: return emptyMap()
        val pool = snapshot.resultsByProvider.values
            .filter { selectedProviders.isEmpty() || it.providerName in selectedProviders }
            .flatMap { it.items }
            .filter { ContentFilters.filterSearchItem(it, nsfwEnabled) }
        val counts = LinkedHashMap<ContentCategory, Int>()
        for (cat in ContentFilters.categoriesForSearch(nsfwEnabled)) {
            val n = pool.count { item ->
                ContentFilters.matchesCategory(
                    type = item.type,
                    title = item.name,
                    providerName = item.apiName,
                    category = cat,
                )
            }
            if (cat == ContentCategory.All || n > 0) {
                counts[cat] = n
            }
        }
        return counts
    }

    fun flatItems(groups: List<ProviderSearchResult>): List<SearchResponse> =
        groups.flatMap { it.items }

    fun flatItemsSorted(
        groups: List<ProviderSearchResult>,
        sortOrder: SearchSortOrder,
    ): List<SearchResponse> = sortItems(groups.flatMap { it.items }, sortOrder)

    fun summaryBuckets(snapshot: SearchProgressSnapshot?): Triple<List<ProviderSearchResult>, List<ProviderSearchResult>, List<ProviderSearchResult>> {
        snapshot ?: return Triple(emptyList(), emptyList(), emptyList())
        val timedOut = mutableListOf<ProviderSearchResult>()
        val failed = mutableListOf<ProviderSearchResult>()
        val empty = mutableListOf<ProviderSearchResult>()
        for (res in snapshot.resultsByProvider.values) {
            when (res.status) {
                ProviderSearchStatus.TimedOut -> timedOut += res
                ProviderSearchStatus.Failed -> failed += res
                ProviderSearchStatus.Empty -> empty += res
                else -> Unit
            }
        }
        return Triple(timedOut, failed, empty)
    }
}

enum class SearchSortOrder(val label: String) {
    Relevance("Relevance"),
    TopRated("Top Rated"),
    TitleAZ("A–Z"),
    Fastest("Fastest"),
}
