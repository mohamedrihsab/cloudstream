package com.lagradost.cloudstream3

import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.recommendations.AndroidRecommendationEngine
import com.lagradost.cloudstream3.recommendations.AndroidTasteStore
import com.lagradost.cloudstream3.utils.DataStoreHelper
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
    fun tasteStoreRecordsMetadataMutesAndResetsLocally() = runBlocking {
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
            store.recordPlaybackEngagement("AndroidTestProv", "en", positionSeconds = 5400, durationSeconds = 6000, paused = false)

            val snap = store.snapshot.value
            assertTrue("sci-fi" in snap.genreWeights)
            assertTrue("matthew mcconaughey" in snap.actorWeights)
            assertEquals(1, snap.totalPlayEvents)

            store.toggleMutedGenre("Drama")
            assertTrue("drama" in store.snapshot.value.mutedGenres)

            // Paused mode must not record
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
    fun recommendationEngineBuildsProfileFromTasteAndBookmarks() {
        val dir = createTempDirectory("cs-android-profile").toFile()
        try {
            val store = AndroidTasteStore(File(dir, "taste_profile.json"))
            val bookmark = DataStoreHelper.BookmarkedData(
                bookmarkedTime = System.currentTimeMillis(),
                id = 42,
                latestUpdatedTime = System.currentTimeMillis(),
                name = "Blade Runner 2049",
                url = "https://example.com/br2049",
                apiName = "AndroidTestProv",
                type = TvType.Movie,
                posterUrl = null,
                year = 2017,
                tags = listOf("Sci-Fi", "Mystery"),
            )
            val profile = AndroidRecommendationEngine.buildTasteProfile(
                taste = store.snapshot.value,
                bookmarks = listOf(bookmark),
                searchHistory = listOf("cyberpunk sci fi movies", "sci fi thriller"),
            )
            assertFalse(profile.isColdStart)
            assertEquals("Sci-Fi", profile.topGenres.first().label)
            assertTrue("2010s" in profile.topDecades.map { it.label })
            assertTrue("cyberpunk" in profile.topKeywords)
        } finally {
            dir.deleteRecursively()
        }
    }
}
