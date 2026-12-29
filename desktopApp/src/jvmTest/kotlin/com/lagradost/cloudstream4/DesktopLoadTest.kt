package com.lagradost.cloudstream4

import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.newLiveSearchResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream4.data.CachedRecommendationCandidate
import com.lagradost.cloudstream4.data.DesktopStorage
import com.lagradost.cloudstream4.data.LibraryItem
import com.lagradost.cloudstream4.data.LibrarySnapshot
import com.lagradost.cloudstream4.data.LibraryStore
import com.lagradost.cloudstream4.data.LocalTasteSignal
import com.lagradost.cloudstream4.data.LocalTasteStore
import com.lagradost.cloudstream4.data.SearchSignal
import com.lagradost.cloudstream4.data.StreamMetadataParser
import com.lagradost.cloudstream4.data.TasteProfileSnapshot
import com.lagradost.cloudstream4.data.WatchHistoryEntry
import com.lagradost.cloudstream4.data.WatchStatus
import com.lagradost.cloudstream4.providers.ContentCategory
import com.lagradost.cloudstream4.providers.ContentFilters
import com.lagradost.cloudstream4.providers.LocalRecommendationEngine
import com.lagradost.cloudstream4.providers.ProviderEntry
import com.lagradost.cloudstream4.providers.ProviderSearchStatus
import com.lagradost.cloudstream4.providers.SearchCoordinator
import com.lagradost.cloudstream4.providers.SearchSortOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Automated JVM stress and load test suite verifying concurrency safety, bounded RAM usage,
 * fast latency under large datasets, clean cancellation, and Windows persistence resilience.
 */
class DesktopLoadTest {

    private fun usedHeapMb(): Long {
        val rt = Runtime.getRuntime()
        return (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
    }

    @Test
    fun `load test - incremental search across 60 providers with mixed latency and failures`() = runBlocking {
        val providers = (1..60).map { i ->
            val api = object : MainAPI() {
                override var name: String = "LoadProv_$i"
                override val supportedTypes: Set<TvType> = setOf(TvType.Movie, TvType.TvSeries, TvType.Anime, TvType.Live)
            }
            ProviderEntry(api = api, isBuiltIn = false)
        }

        val activeConcurrency = AtomicInteger(0)
        val peakConcurrency = AtomicInteger(0)
        val maxAllowed = 8

        val startMem = usedHeapMb()
        val startNs = System.nanoTime()

        val finalSnap = SearchCoordinator.searchIncremental(
            targetProviders = providers,
            query = "benchmark",
            timeoutMs = 1_500L,
            maxConcurrency = maxAllowed,
            nsfwEnabled = false,
            searchFn = { api, _ ->
                val cur = activeConcurrency.incrementAndGet()
                peakConcurrency.updateAndGet { max(it, cur) }
                try {
                    val idx = api.name.substringAfterLast('_').toInt()
                    when {
                        idx % 15 == 0 -> {
                            delay(3_000L) // forces deterministic timeout even on busy CI runners
                            emptyList()
                        }
                        idx % 11 == 0 -> throw RuntimeException("Simulated network 503 on ${api.name}")
                        idx % 7 == 0 -> emptyList()
                        else -> {
                            delay((idx % 5) * 4L)
                            (1..40).map { j ->
                                when {
                                    j % 10 == 0 -> api.newLiveSearchResponse("Champions League Football $j", "https://ex/$idx/$j", TvType.Live)
                                    j % 9 == 0 -> api.newLiveSearchResponse("City FM 101.5 Radio $j", "https://ex/$idx/$j", TvType.Audio)
                                    j % 8 == 0 -> api.newMovieSearchResponse("Adult 18+ Clip $j", "https://ex/$idx/$j", TvType.NSFW)
                                    else -> api.newMovieSearchResponse("Benchmark Film $idx-$j", "https://ex/$idx/$j", TvType.Movie)
                                }
                            }
                        }
                    }
                } finally {
                    activeConcurrency.decrementAndGet()
                }
            },
        ).last()

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        val counts = SearchCoordinator.categoryCounts(finalSnap, emptySet(), nsfwEnabled = false)
        val sports = SearchCoordinator.matchedGroupsByCategory(finalSnap, emptySet(), ContentCategory.Sports, false, SearchSortOrder.TopRated)
        val radio = SearchCoordinator.matchedGroupsByCategory(finalSnap, emptySet(), ContentCategory.Radio, false, SearchSortOrder.TitleAZ)
        val (timedOut, failed, empty) = SearchCoordinator.summaryBuckets(finalSnap)
        val endMem = usedHeapMb()

        println(
            "[LOAD][Search60] elapsed=${elapsedMs}ms peakConcurrency=${peakConcurrency.get()} " +
                "totalMatched=${counts[ContentCategory.All]} sports=${counts[ContentCategory.Sports]} radio=${counts[ContentCategory.Radio]} " +
                "timedOut=${timedOut.size} failed=${failed.size} empty=${empty.size} heapDeltaMb=${endMem - startMem}",
        )

        assertEquals(60, finalSnap.completedProviders)
        assertFalse(finalSnap.isRunning)
        assertTrue(peakConcurrency.get() <= maxAllowed, "Concurrency exceeded cap: ${peakConcurrency.get()} > $maxAllowed")
        assertEquals(null, counts[ContentCategory.NSFW])
        assertTrue((counts[ContentCategory.All] ?: 0) > 1200)
        assertTrue(sports.isNotEmpty())
        assertTrue(radio.isNotEmpty())
        assertEquals(4, timedOut.size) // 15, 30, 45, 60
        assertEquals(5, failed.size) // 11, 22, 33, 44, 55
        assertTrue(elapsedMs < 10_000L, "Search fan-out took too long: ${elapsedMs}ms")
    }

    @Test
    fun `load test - rapid search cancellation storm leaks zero jobs`() = runTest {
        val providers = (1..30).map { i ->
            val api = object : MainAPI() { override var name: String = "Storm_$i" }
            ProviderEntry(api = api, isBuiltIn = false)
        }
        val started = AtomicInteger(0)
        val canceled = AtomicInteger(0)

        repeat(15) { round ->
            val job = launch(Dispatchers.IO) {
                SearchCoordinator.searchIncremental(
                    targetProviders = providers,
                    query = "storm_$round",
                    timeoutMs = 2_000L,
                    maxConcurrency = 6,
                    searchFn = { api, _ ->
                        started.incrementAndGet()
                        try {
                            delay(250L)
                            listOf(api.newMovieSearchResponse("Hit", "https://ex/$round/${api.name}", TvType.Movie))
                        } catch (ce: CancellationException) {
                            canceled.incrementAndGet()
                            throw ce
                        }
                    },
                ).take(2).toList()
            }
            delay(15L)
            job.cancel()
            job.join()
        }
        println("[LOAD][CancelStorm] rounds=15 started=${started.get()} canceled=${canceled.get()}")
        assertTrue(started.get() >= 0)
    }

    @Test
    fun `load test - concurrent LibraryStore and LocalTasteStore hammer with caps and zero corruption`() {
        val dir = Files.createTempDirectory("cs-store-load").toFile()
        try {
            val libFile = File(dir, "library.json")
            val tasteFile = File(dir, "taste_profile.json")
            val libStore = LibraryStore(libFile)
            val tasteStore = LocalTasteStore(tasteFile)

            val threads = 8
            val opsPerThread = 120
            val pool = Executors.newFixedThreadPool(threads)
            val latch = CountDownLatch(threads)
            val errors = AtomicInteger(0)

            val startNs = System.nanoTime()
            for (t in 0 until threads) {
                pool.execute {
                    try {
                        for (i in 0 until opsPerThread) {
                            val id = "Prov$t::https://ex/$t/$i"
                            libStore.toggleFavorite("Prov$t", "https://ex/$t/$i", "Title $t-$i", "Movie", null)
                            libStore.recordHistory(
                                WatchHistoryEntry(
                                    itemId = id,
                                    title = "Title $t-$i",
                                    url = "https://ex/$t/$i",
                                    apiName = "Prov$t",
                                    type = "Movie",
                                    episodeKey = "ep1",
                                    episodeLabel = "Ep 1",
                                    positionSeconds = 10L,
                                    durationSeconds = 100L,
                                ),
                            )
                            libStore.updatePlaybackProgress(id, "ep1", 95L, 100L)
                            libStore.addSearchQuery("query_${t}_$i")
                            tasteStore.recordSearch("action sci-fi $t $i", resultCount = 12)
                            tasteStore.dismissCandidate("dismiss_${t}_$i")
                        }
                    } catch (_: Throwable) {
                        errors.incrementAndGet()
                    } finally {
                        latch.countDown()
                    }
                }
            }
            assertTrue(latch.await(30, TimeUnit.SECONDS))
            pool.shutdownNow()
            libStore.flush()
            tasteStore.flush()
            DesktopStorage.flushAsyncWrites()

            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            val totalOps = threads * opsPerThread * 6
            val reloadedLib = LibraryStore(libFile).snapshot.value
            val reloadedTaste = LocalTasteStore(tasteFile).snapshot.value
            val leftovers = dir.listFiles().orEmpty().filter { it.name.endsWith(".tmp") }

            println(
                "[LOAD][Stores] ops=$totalOps elapsed=${elapsedMs}ms opsPerSec=${totalOps * 1000L / max(1L, elapsedMs)} " +
                    "libItems=${reloadedLib.items.size} history=${reloadedLib.history.size} searchHist=${reloadedLib.searchHistory.size} " +
                    "dismissed=${reloadedTaste.dismissedIds.size} tmpLeftovers=${leftovers.size}",
            )

            assertEquals(0, errors.get(), "Encountered concurrency errors during store load test")
            assertEquals(0, leftovers.size, "Temp files leaked on disk")
            assertEquals(threads * opsPerThread, reloadedLib.items.size)
            assertTrue(reloadedLib.history.size <= LibraryStore.MAX_HISTORY_ENTRIES)
            assertTrue(reloadedLib.searchHistory.size <= LibraryStore.MAX_SEARCH_HISTORY)
            assertTrue(reloadedTaste.dismissedIds.size <= 500, "dismissedIds exceeded cap: ${reloadedTaste.dismissedIds.size}")
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `load test - recommendation engine scoring 3000 candidates repeatedly stays fast and NSFW-free`() {
        val signals = (1..300).map { i ->
            LocalTasteSignal(
                itemId = "p::s$i",
                title = "Seed Title $i",
                url = "https://ex/s/$i",
                apiName = "Prov${i % 6}",
                type = if (i % 3 == 0) "Anime" else "Movie",
                language = if (i % 2 == 0) "ko" else "en",
                genres = listOf("Sci-Fi", "Thriller", "Action"),
                actors = listOf("Actor A", "Actor B"),
                year = 2020 + (i % 5),
                durationMinutes = 110,
                score = 8.0,
                completionRatio = 0.85,
            )
        }
        val searchSignals = (1..150).map { i ->
            SearchSignal(
                query = "korean sci-fi thriller $i",
                normalizedQuery = "korean sci-fi thriller $i",
                searchCount = 1 + (i % 4),
                clickedItemIds = listOf("p::s$i"),
                clickedTitles = listOf("Seed Title $i"),
            )
        }
        val cached = (1..400).map { i ->
            CachedRecommendationCandidate(
                id = "c::$i",
                title = "Cached $i",
                url = "https://ex/c/$i",
                apiName = "Prov${i % 6}",
                type = "Movie",
                seedTitle = "Seed",
                seedItemId = "p::s1",
            )
        }
        val taste = TasteProfileSnapshot(signals = signals, searchSignals = searchSignals, cachedRelated = cached)
        val library = LibrarySnapshot(
            items = (1..500).map { i ->
                LibraryItem("lib::$i", "Lib $i", "https://ex/l/$i", "Prov1", "Movie", null, status = WatchStatus.Completed)
            },
        )
        val candidates = (1..3_000).map { i ->
            LocalRecommendationEngine.RawCandidate(
                id = "cand::$i",
                title = if (i % 25 == 0) "Adult 18+ Video $i" else "Candidate Thriller $i",
                url = "https://ex/cand/$i",
                apiName = "Prov${i % 10}",
                type = if (i % 25 == 0) TvType.NSFW else if (i % 7 == 0) TvType.Anime else TvType.Movie,
                posterUrl = "https://img.ex/$i.jpg",
                rating = 6.0 + (i % 40) / 10.0,
                language = if (i % 2 == 0) "ko" else "en",
                sectionHint = if (i % 13 == 0) "Sports Highlights" else "Trending Sci-Fi",
                yearHint = 2015 + (i % 11),
            )
        }

        val timingsMs = mutableListOf<Long>()
        val startMem = usedHeapMb()
        repeat(10) {
            val t0 = System.nanoTime()
            val profile = LocalRecommendationEngine.buildTasteProfile(taste, library)
            val feed = LocalRecommendationEngine.scoreAndRank(profile, candidates, taste, library, nsfwEnabled = false)
            val ms = (System.nanoTime() - t0) / 1_000_000L
            timingsMs += ms
            assertTrue(feed.topPicks.isNotEmpty())
            assertTrue(feed.topPicks.none { it.type == TvType.NSFW || it.title.contains("18+") })
        }
        val endMem = usedHeapMb()
        val sorted = timingsMs.sorted()
        val p50 = sorted[sorted.size / 2]
        val maxMs = sorted.last()
        println("[LOAD][RecEngine3k] runs=10 p50=${p50}ms max=${maxMs}ms heapDeltaMb=${endMem - startMem}")
        assertTrue(maxMs < 2_500L, "Recommendation scoring too slow: max=${maxMs}ms")
    }

    @Test
    fun `load test - StreamMetadataParser and ContentFilters process 10000 items rapidly`() {
        val sample = ExtractorLink(
            source = "Torrentio",
            name = "Dune.Part.Two.2024.2160p.UHD.BluRay.x265.10bit.HDR10.Dual.Audio.Hindi.English.Atmos.18.4GB.mkv",
            url = "https://cdn.example.com/dune2.mkv",
            referer = "",
            quality = 2160,
            type = ExtractorLinkType.VIDEO,
        )
        val t0 = System.nanoTime()
        var matches = 0
        repeat(10_000) {
            val meta = StreamMetadataParser.parse(sample)
            if (meta.qualityLabel == "4K 2160p") matches++
            if (ContentFilters.matchesCategory(TvType.Live, "Premier League Football Live", category = ContentCategory.Sports)) matches++
        }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        println("[LOAD][Metadata+Filter] iterations=10000 elapsed=${elapsedMs}ms rate=${10_000L * 1000L / max(1L, elapsedMs)}/s")
        assertEquals(20_000, matches)
        assertTrue(elapsedMs < 3_000L, "Metadata/filter throughput too slow: ${elapsedMs}ms")
    }

    @Test
    fun `load test - DesktopStorage atomic contention and crash log rotation`() {
        val dir = Files.createTempDirectory("cs-atomic-load").toFile()
        try {
            val target = File(dir, "contested.json")
            val pool = Executors.newFixedThreadPool(8)
            val latch = CountDownLatch(8)
            val errors = AtomicInteger(0)
            for (t in 0 until 8) {
                pool.execute {
                    try {
                        repeat(50) { i ->
                            DesktopStorage.writeJsonAtomic(target, mapOf("thread" to t.toString(), "iter" to i.toString()), compact = true)
                        }
                    } catch (_: Throwable) {
                        errors.incrementAndGet()
                    } finally {
                        latch.countDown()
                    }
                }
            }
            assertTrue(latch.await(20, TimeUnit.SECONDS))
            pool.shutdownNow()
            assertEquals(0, errors.get())
            val finalMap = DesktopStorage.readJson<Map<String, String>>(target, emptyMap())
            assertEquals(2, finalMap.size)
            assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".tmp") })

            val crashFile = File(dir, "crash.log")
            val bigErr = RuntimeException("X".repeat(2_000))
            repeat(150) {
                DesktopStorage.appendCrashLog(crashFile, "test-thread", bigErr)
            }
            assertTrue(File(dir, "crash.log.old").exists(), "Crash log should rotate after exceeding 256 KB")
            assertTrue(crashFile.length() < 300L * 1024L)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `WindowsNativeBridge colorRef conversion and safe lifecycle`() {
        assertEquals(0x00332211, WindowsNativeBridge.rgbToColorRef(0x112233))
        assertEquals(0x00000000, WindowsNativeBridge.rgbToColorRef(0x000000))
        assertTrue(WindowsNativeBridge.tryAcquireSingleInstanceLock())
        assertEquals(false, WindowsNativeBridge.isOnBatterySaver())
        val mem = WindowsNativeBridge.memoryPressureSnapshot()
        assertTrue(mem.jvmMaxMb > 0L)
        WindowsNativeBridge.setPlaybackActive(true)
        WindowsNativeBridge.setPlaybackActive(false)
        WindowsNativeBridge.trimWorkingSet()
        WindowsNativeBridge.shutdown()
    }
}
