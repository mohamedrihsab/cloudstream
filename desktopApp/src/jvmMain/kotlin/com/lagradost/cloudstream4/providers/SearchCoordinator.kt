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
import kotlinx.coroutines.withTimeoutOrNull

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
                    val snapshot = stateMutex.withLock {
                        results[entry.name] = result
                        completed += 1
                        SearchProgressSnapshot(
                            query = trimmed,
                            totalProviders = targetProviders.size,
                            completedProviders = completed,
                            isRunning = completed < targetProviders.size,
                            resultsByProvider = LinkedHashMap(results),
                        )
                    }
                    send(snapshot)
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
            val raw = withTimeoutOrNull(timeoutMs) {
                searchFn(entry.api, query)
            }
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
            if (raw == null) {
                // withTimeoutOrNull returns null on timeout; also distinguish if elapsed hit timeout.
                val status = if (elapsedMs >= (timeoutMs * 0.9).toLong()) {
                    ProviderSearchStatus.TimedOut
                } else {
                    ProviderSearchStatus.Empty
                }
                val err = if (status == ProviderSearchStatus.TimedOut) {
                    "Timed out after ${timeoutMs / 1000}s"
                } else {
                    null
                }
                ProviderSearchResult(entry.name, entry.badge, status, errorMessage = err, durationMs = elapsedMs)
            } else {
                val filtered = raw.filter { ContentFilters.filterSearchItem(it, nsfwEnabled) }
                val status = if (filtered.isNotEmpty()) ProviderSearchStatus.Done else ProviderSearchStatus.Empty
                ProviderSearchResult(entry.name, entry.badge, status, items = filtered, durationMs = elapsedMs)
            }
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

    fun flatItems(groups: List<ProviderSearchResult>): List<SearchResponse> =
        groups.flatMap { it.items }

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
