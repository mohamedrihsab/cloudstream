package com.lagradost.cloudstream4

import com.lagradost.cloudstream3.Actor
import com.lagradost.cloudstream3.ActorData
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.newMovieLoadResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream4.data.LibraryItem
import com.lagradost.cloudstream4.data.LibrarySnapshot
import com.lagradost.cloudstream4.data.LocalTasteSignal
import com.lagradost.cloudstream4.data.LocalTasteStore
import com.lagradost.cloudstream4.data.TasteProfileSnapshot
import com.lagradost.cloudstream4.data.WatchHistoryEntry
import com.lagradost.cloudstream4.data.WatchStatus
import com.lagradost.cloudstream4.providers.LocalRecommendationEngine
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecommendationTest {

    private fun tempFile(name: String): File {
        val dir = Files.createTempDirectory("cs-taste").toFile()
        return File(dir, name)
    }

    private fun fakeApi(apiName: String = "TestSource", lang: String = "en"): MainAPI =
        object : MainAPI() {
            override var name: String = apiName
            override var lang: String = lang
        }

    @Test
    fun tasteStorePersistsSignalsRespectsPauseAndSupportsWipe() = kotlinx.coroutines.test.runTest {
        val file = tempFile("taste_profile.json")
        val store = LocalTasteStore(file)
        val api = fakeApi("Cinema", "en")

        val loadRes = api.newMovieLoadResponse("Inception", "https://example.com/inception", TvType.Movie, "data") {
            year = 2010
            duration = 148
            tags = listOf("Sci-Fi", "Thriller")
            actors = listOf(ActorData(Actor("Leonardo DiCaprio")))
            recommendations = listOf(
                api.newMovieSearchResponse("Interstellar", "https://example.com/interstellar", TvType.Movie)
            )
        }

        // Ignored while paused
        store.recordLoadMetadata("Cinema::https://example.com/inception", "Cinema", "https://example.com/inception", "en", loadRes, paused = true)
        assertTrue(store.snapshot.value.signals.isEmpty())

        // Recorded when active
        store.recordLoadMetadata("Cinema::https://example.com/inception", "Cinema", "https://example.com/inception", "en", loadRes, paused = false)
        assertEquals(1, store.snapshot.value.signals.size)
        assertEquals(1, store.snapshot.value.cachedRelated.size)
        assertEquals(listOf("Sci-Fi", "Thriller"), store.snapshot.value.signals.first().genres)

        // Reload from disk
        val reloaded = LocalTasteStore(file)
        assertEquals(1, reloaded.snapshot.value.signals.size)
        assertEquals("Leonardo DiCaprio", reloaded.snapshot.value.signals.first().actors.first())

        reloaded.clearAll()
        assertTrue(reloaded.snapshot.value.signals.isEmpty())
        assertTrue(reloaded.snapshot.value.cachedRelated.isEmpty())
    }

    @Test
    fun recommendationEngineAnalyzesGenresActorsLanguageEraDurationAndSearchHistory() {
        val now = 1_700_000_000_000L
        val taste = TasteProfileSnapshot(
            signals = listOf(
                LocalTasteSignal(
                    itemId = "Src::dark",
                    title = "Dark",
                    url = "https://ex/dark",
                    apiName = "Src",
                    type = "TvSeries",
                    language = "de",
                    genres = listOf("Sci-Fi", "Mystery"),
                    actors = listOf("Louis Hofmann"),
                    year = 2017,
                    durationMinutes = 55,
                    viewCount = 4,
                    completionRatio = 0.95,
                    lastSignalMs = now - 86_400_000L,
                ),
                LocalTasteSignal(
                    itemId = "Src::bad",
                    title = "Dropped Comedy",
                    url = "https://ex/bad",
                    apiName = "Src",
                    type = "Movie",
                    language = "fr",
                    genres = listOf("Slapstick"),
                    year = 2005,
                    durationMinutes = 90,
                    viewCount = 1,
                    completionRatio = 0.1,
                    lastSignalMs = now - 86_400_000L,
                ),
            ),
        )
        val library = LibrarySnapshot(
            items = listOf(
                LibraryItem(
                    id = "Src::dark",
                    title = "Dark",
                    url = "https://ex/dark",
                    apiName = "Src",
                    type = "TvSeries",
                    status = WatchStatus.Completed,
                    isFavorite = true,
                    watchedEpisodes = setOf("S1E1", "S1E2", "S1E3"),
                ),
                LibraryItem(
                    id = "Src::bad",
                    title = "Dropped Comedy",
                    url = "https://ex/bad",
                    apiName = "Src",
                    type = "Movie",
                    status = WatchStatus.Dropped,
                ),
            ),
            history = listOf(
                WatchHistoryEntry(
                    itemId = "Src::dark",
                    title = "Dark",
                    url = "https://ex/dark",
                    apiName = "Src",
                    type = "TvSeries",
                    positionSeconds = 3000L,
                    durationSeconds = 3200L,
                    watchedAtMs = now,
                ),
            ),
            searchHistory = listOf("cyberpunk", "time travel"),
        )

        val profile = LocalRecommendationEngine.buildTasteProfile(taste, library, nowMs = now)
        assertEquals("Sci-Fi", profile.genres.first().label)
        assertEquals("Louis Hofmann", profile.actors.first().label)
        assertEquals("DE", profile.languages.first().label)
        assertEquals("2010s", profile.eras.first().label)
        assertEquals("Feature (45-130m)", profile.preferredDurationLabel)
        assertTrue(profile.genres.none { it.label == "Slapstick" })
        assertTrue(profile.searchKeywords.any { it.label == "cyberpunk" })

        val candidates = listOf(
            LocalRecommendationEngine.RawCandidate(
                id = "Src::dark", // Already watched -> must be filtered out
                title = "Dark",
                url = "https://ex/dark",
                apiName = "Src",
                type = TvType.TvSeries,
                posterUrl = null,
                rating = 9.0,
                language = "de",
            ),
            LocalRecommendationEngine.RawCandidate(
                id = "Src::1899",
                title = "1899 (2022)",
                url = "https://ex/1899",
                apiName = "Src",
                type = TvType.TvSeries,
                posterUrl = null,
                rating = 8.4,
                language = "de",
                seedTitle = "Dark",
                sectionHint = "Sci-Fi Mystery",
                yearHint = 2019,
            ),
            LocalRecommendationEngine.RawCandidate(
                id = "Src::nsfw",
                title = "Adult Title",
                url = "https://ex/nsfw",
                apiName = "Src",
                type = TvType.NSFW,
                posterUrl = null,
                rating = 8.0,
                language = "en",
            ),
            LocalRecommendationEngine.RawCandidate(
                id = "Src::cyber",
                title = "Cyberpunk Edgerunners",
                url = "https://ex/cyber",
                apiName = "Src",
                type = TvType.Anime,
                posterUrl = null,
                rating = 8.6,
                language = "ja",
                sectionHint = "Sci-Fi",
            ),
        )

        val feed = LocalRecommendationEngine.scoreAndRank(profile, candidates, taste, library, nsfwEnabled = false)
        assertFalse(feed.topPicks.any { it.id == "Src::dark" })
        assertFalse(feed.topPicks.any { it.type == TvType.NSFW })
        assertEquals("Src::1899", feed.topPicks.first().id)
        assertTrue(feed.topPicks.first().reasons.any { it.contains("Dark") })
    }

    @Test
    fun mutedTagsAndDismissedItemsAreExcluded() {
        val now = 1_700_000_000_000L
        val taste = TasteProfileSnapshot(
            signals = listOf(
                LocalTasteSignal(
                    itemId = "Src::x",
                    title = "Action Hero",
                    url = "https://ex/x",
                    apiName = "Src",
                    type = "Movie",
                    genres = listOf("Action", "Comedy"),
                    lastSignalMs = now,
                )
            ),
            mutedGenres = setOf("comedy"),
            dismissedIds = setOf("Src::dismissed"),
        )
        val profile = LocalRecommendationEngine.buildTasteProfile(taste, LibrarySnapshot(), nowMs = now)
        assertTrue(profile.genres.any { it.label == "Action" })
        assertFalse(profile.genres.any { it.label == "Comedy" })

        val candidates = listOf(
            LocalRecommendationEngine.RawCandidate("Src::dismissed", "Hidden Pick", "u1", "Src", TvType.Movie, null, 8.0, "en"),
            LocalRecommendationEngine.RawCandidate("Src::kept", "Kept Pick", "u2", "Src", TvType.Movie, null, 8.0, "en"),
        )
        val feed = LocalRecommendationEngine.scoreAndRank(profile, candidates, taste, LibrarySnapshot(), nsfwEnabled = false)
        assertEquals(listOf("Src::kept"), feed.topPicks.map { it.id })
    }
}
