package com.lagradost.cloudstream3

import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.recommendations.AndroidRecommendationEngine
import com.lagradost.cloudstream3.recommendations.AndroidTasteStore
import com.lagradost.cloudstream3.recommendations.ForYouCategory
import com.lagradost.cloudstream3.recommendations.RecommendationReason
import com.lagradost.cloudstream3.ui.WatchType
import com.lagradost.cloudstream3.utils.DataStoreHelper
import com.lagradost.cloudstream3.utils.formatIcuPattern
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class AndroidRecommendationTest {

    private val dummyApi = object : MainAPI() {
        override var name = "AndroidTestProv"
        override var lang = "en"
    }

    @Test
    fun tasteStoreRecordsMetadataMutesCapsAndExcludesNsfw() = runBlocking {
        val dir = createTempDirectory("cs-android-taste").toFile()
        try {
            val store = AndroidTasteStore(File(dir, "taste_profile.json"))
            val resp = with(dummyApi) {
                newMovieLoadResponse("Interstellar", "https://example.com/interstellar", TvType.Movie, "data") {
                    year = 2014
                    tags = listOf("Sci-Fi", "Drama")
                    addActors(listOf("Matthew McConaughey", "Anne Hathaway"))
                }
            }
            store.recordLoadMetadata("AndroidTestProv", "https://example.com/interstellar", "en", resp, paused = false)
            store.recordPlaybackEngagement("AndroidTestProv", "en", positionSeconds = 5400, durationSeconds = 6000, paused = false, isNsfw = false)

            // NSFW load & playback must never be learned.
            val nsfwResp = with(dummyApi) {
                newMovieLoadResponse("Adult Clip", "https://example.com/adult", TvType.NSFW, "data") {
                    tags = listOf("NSFW", "Adult")
                }
            }
            store.recordLoadMetadata("AndroidTestProv", "https://example.com/adult", "en", nsfwResp, paused = false)
            store.recordPlaybackEngagement("AndroidTestProv", "en", positionSeconds = 600, durationSeconds = 600, paused = false, isNsfw = true)

            val snap = store.snapshot.value
            assertTrue("sci-fi" in snap.genreWeights)
            assertFalse("nsfw" in snap.genreWeights)
            assertFalse("adult" in snap.genreWeights)
            assertTrue("matthew mcconaughey" in snap.actorWeights)
            assertEquals(1, snap.totalPlayEvents)

            store.toggleMutedGenre("Drama")
            store.toggleMutedLanguage("jp")
            assertTrue("drama" in store.snapshot.value.mutedGenres)
            assertTrue("jp" in store.snapshot.value.mutedLanguages)

            // Dismiss + restore + cap check.
            store.dismissCandidate("id-1")
            assertTrue("id-1" in store.snapshot.value.dismissedIds)
            store.restoreCandidate("id-1")
            assertFalse("id-1" in store.snapshot.value.dismissedIds)

            repeat(AndroidTasteStore.MAX_DISMISSED_IDS + 20) { idx ->
                store.dismissCandidate("cap-$idx")
            }
            assertEquals(AndroidTasteStore.MAX_DISMISSED_IDS, store.snapshot.value.dismissedIds.size)

            // Paused mode must not record.
            val pausedResp = with(dummyApi) {
                newMovieLoadResponse("Horror Show", "https://example.com/horror", TvType.Movie, "data") {
                    tags = listOf("Horror")
                }
            }
            store.recordLoadMetadata("AndroidTestProv", "https://example.com/horror", "en", pausedResp, paused = true)
            assertFalse("horror" in store.snapshot.value.genreWeights)

            store.clearAll()
            assertTrue(store.snapshot.value.genreWeights.isEmpty())
            assertEquals(0, store.snapshot.value.totalPlayEvents)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun recommendationEngineExcludesNsfwCategorizesAndComputesMatchPercent() {
        val dir = createTempDirectory("cs-android-profile").toFile()
        try {
            val store = AndroidTasteStore(File(dir, "taste_profile.json"))
            val now = System.currentTimeMillis()
            val bookmarks = listOf(
                DataStoreHelper.BookmarkedData(
                    bookmarkedTime = now,
                    id = 42,
                    latestUpdatedTime = now,
                    name = "Blade Runner 2049",
                    url = "https://example.com/br2049",
                    apiName = "AndroidTestProv",
                    type = TvType.Movie,
                    posterUrl = null,
                    year = 2017,
                    tags = listOf("Sci-Fi", "Mystery"),
                ),
                DataStoreHelper.BookmarkedData(
                    bookmarkedTime = now,
                    id = 99,
                    latestUpdatedTime = now,
                    name = "Hidden NSFW Item",
                    url = "https://example.com/nsfw",
                    apiName = "AdultSite",
                    type = TvType.NSFW,
                    posterUrl = null,
                    year = 2024,
                    tags = listOf("NSFW"),
                ),
            )
            val profile = AndroidRecommendationEngine.buildTasteProfile(
                taste = store.snapshot.value,
                bookmarks = bookmarks,
                searchHistory = listOf("cyberpunk sci fi movies", "nsfw xxx", "sci fi thriller"),
                watchStateLookup = { WatchType.COMPLETED },
                nowMs = now,
            )
            assertFalse(profile.isColdStart)
            assertEquals("Sci-Fi", profile.topGenres.first().label)
            assertFalse("nsfw" in profile.topKeywords)
            assertTrue("cyberpunk" in profile.topKeywords)

            val seeds = listOf(
                AndroidRecommendationEngine.CandidateSeed(
                    itemId = "m1",
                    title = "Cyberpunk Chronicles",
                    url = "https://example.com/cp",
                    apiName = "TestCinema",
                    type = "Movie",
                    posterUrl = null,
                    year = 2019,
                    score = 8.4,
                    language = "en",
                    genres = listOf("Sci-Fi", "Mystery"),
                    actors = emptyList(),
                    sourceTitle = null,
                    searchResponse = null,
                ),
                AndroidRecommendationEngine.CandidateSeed(
                    itemId = "a1",
                    title = "Space Odyssey",
                    url = "https://example.com/anime",
                    apiName = "AnimeBox",
                    type = "Anime",
                    posterUrl = null,
                    year = 2023,
                    score = 8.0,
                    language = "en",
                    genres = listOf("Sci-Fi"),
                    actors = emptyList(),
                    sourceTitle = null,
                    searchResponse = null,
                ),
                AndroidRecommendationEngine.CandidateSeed(
                    itemId = "x1",
                    title = "Explicit Adult Movie",
                    url = "https://example.com/x1",
                    apiName = "AdultHub",
                    type = "NSFW",
                    posterUrl = null,
                    year = 2024,
                    score = 9.0,
                    language = "en",
                    genres = listOf("NSFW"),
                    actors = emptyList(),
                    sourceTitle = null,
                    searchResponse = null,
                ),
                AndroidRecommendationEngine.CandidateSeed(
                    itemId = "x2",
                    title = "Uncensored Hentai OVA",
                    url = "https://example.com/x2",
                    apiName = "AnimeBox",
                    type = "Anime",
                    posterUrl = null,
                    year = 2024,
                    score = 8.5,
                    language = "en",
                    genres = listOf("Anime"),
                    actors = emptyList(),
                    sourceTitle = null,
                    searchResponse = null,
                ),
            )

            val feed = AndroidRecommendationEngine.buildFeedFromSeeds(
                taste = store.snapshot.value,
                profile = profile,
                seeds = seeds,
                usedProviderCount = 2,
            )
            val ids = feed.allCandidates.map { it.itemId }.toSet()
            assertEquals(setOf("m1", "a1"), ids)
            assertEquals(2, feed.categoryCounts[ForYouCategory.All])
            assertEquals(1, feed.categoryCounts[ForYouCategory.Movies])
            assertEquals(1, feed.categoryCounts[ForYouCategory.Anime])

            val top = feed.allCandidates.first()
            assertEquals("m1", top.itemId)
            assertTrue(top.matchPercent in 60..99)
            assertTrue(top.reason is RecommendationReason.MatchedSignals)

            val animeOnly = AndroidRecommendationEngine.filterFeedByCategory(feed, ForYouCategory.Anime, emptySet())
            assertEquals(listOf("a1"), animeOnly.first().items.map { it.itemId })

            val withDismissed = AndroidRecommendationEngine.filterFeedByCategory(feed, ForYouCategory.All, setOf("m1"))
            assertEquals(listOf("a1"), withDismissed.first().items.map { it.itemId })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun icuPatternFallbackFormatsZeroOneAndOtherPlurals() {
        val pattern = "{count, plural, =0 {No local signals yet} one {# local signal} other {# local signals}}"
        assertEquals("No local signals yet", formatIcuPattern(pattern, mapOf("count" to 0)))
        assertEquals("1 local signal", formatIcuPattern(pattern, mapOf("count" to 1)))
        assertEquals("12 local signals", formatIcuPattern(pattern, mapOf("count" to 12)))
    }

    @Test
    fun recommendationEngineSurfacesUpToSixProviderHighlightRails() {
        val dir = createTempDirectory("cs-android-multisrc").toFile()
        try {
            val store = AndroidTasteStore(File(dir, "taste_profile.json"))
            val profile = AndroidRecommendationEngine.buildTasteProfile(
                taste = store.snapshot.value,
                bookmarks = emptyList(),
                searchHistory = emptyList(),
            )
            val seeds = (1..6).flatMap { provIdx ->
                (1..2).map { itemIdx ->
                    AndroidRecommendationEngine.CandidateSeed(
                        itemId = "p${provIdx}_i${itemIdx}",
                        title = "Movie $provIdx-$itemIdx",
                        url = "https://example.com/p$provIdx/$itemIdx",
                        apiName = "Provider$provIdx",
                        type = "Movie",
                        posterUrl = null,
                        year = 2024,
                        score = 7.5 + (provIdx * 0.1),
                        language = "en",
                        genres = listOf("Drama"),
                        actors = emptyList(),
                        sourceTitle = null,
                        searchResponse = null,
                    )
                }
            }
            val feed = AndroidRecommendationEngine.buildFeedFromSeeds(
                taste = store.snapshot.value,
                profile = profile,
                seeds = seeds,
                usedProviderCount = 6,
            )
            val providerRails = feed.sections.filter {
                it.kind is com.lagradost.cloudstream3.recommendations.RecommendationSectionKind.ProviderHighlights
            }
            assertEquals(6, providerRails.size)
            val topPicksProviders = feed.sections.first().items.map { it.apiName }.toSet()
            assertEquals(6, topPicksProviders.size)
        } finally {
            dir.deleteRecursively()
        }
    }
}
