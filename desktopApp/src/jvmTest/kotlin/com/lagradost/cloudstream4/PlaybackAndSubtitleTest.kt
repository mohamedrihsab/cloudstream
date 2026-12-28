package com.lagradost.cloudstream4

import com.lagradost.cloudstream3.DubStatus
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.newAnimeLoadResponse
import com.lagradost.cloudstream3.newEpisode
import com.lagradost.cloudstream3.newTvSeriesLoadResponse
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.newExtractorLink
import com.lagradost.cloudstream4.data.DesktopSubtitleSearch
import com.lagradost.cloudstream4.data.DetailPlaybackUtils
import com.lagradost.cloudstream4.data.LibraryStore
import com.lagradost.cloudstream4.data.WatchHistoryEntry
import com.lagradost.cloudstream4.player.ExternalPlayerLauncher
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaybackAndSubtitleTest {

    private val testApi = object : MainAPI() {
        override var name = "TestProv"
    }

    @Test
    fun subtitleJsonParsingPrefersMatchingYearAndLanguage() {
        val cinemeta = """
            {
              "metas": [
                {"id": "tt0001111", "name": "Dune", "year": 1984},
                {"id": "tt1160419", "name": "Dune", "year": 2021}
              ]
            }
        """.trimIndent()
        assertEquals("tt1160419", DesktopSubtitleSearch.parseCinemetaImdbId(cinemeta, 2021))
        assertEquals("tt0001111", DesktopSubtitleSearch.parseCinemetaImdbId(cinemeta, null))
        assertEquals("tt1160419", DesktopSubtitleSearch.extractImdbId("https://www.imdb.com/title/tt1160419/"))

        val osJson = """
            {
              "subtitles": [
                {"id": "1", "lang": "spa", "release": "Dune.SPA.srt", "url": "https://example.com/spa.srt"},
                {"id": "2", "lang": "eng", "release": "Dune.2160p.WEB-DL.srt", "url": "https://example.com/eng.srt"},
                {"id": "3", "lang": "fre", "url": "https://example.com/fre.srt"}
              ]
            }
        """.trimIndent()
        val parsed = DesktopSubtitleSearch.parseOpenSubtitlesJson(osJson)
        assertEquals(3, parsed.size)
        val sorted = DesktopSubtitleSearch.sortSubtitlesForLocale(parsed, "eng")
        assertEquals("eng", sorted.first().language)
        assertEquals("Dune.2160p.WEB-DL.srt", sorted.first().releaseName)
        assertEquals(
            "https://opensubtitles-v3.strem.io/subtitles/series/tt0903747:2:5.json",
            DesktopSubtitleSearch.buildOpenSubtitlesUrl("tt0903747", isSeries = true, season = 2, episode = 5),
        )
    }

    @Test
    fun episodeFilteringNextUnwatchedAndMarkBelowWork() = runTest {
        with(testApi) {
            val ep1 = newEpisode("https://example.com/e1") {
                name = "Pilot"
                season = 1
                episode = 1
            }
            val ep2 = newEpisode("https://example.com/e2") {
                name = "The Signal"
                season = 1
                episode = 2
            }
            val ep3 = newEpisode("https://example.com/e3") {
                name = "Aftermath"
                season = 2
                episode = 1
            }
            val resp = newTvSeriesLoadResponse("Show", "https://example.com/show", TvType.TvSeries, listOf(ep1, ep2, ep3))

            val byDub = DetailPlaybackUtils.extractEpisodesByDub(resp)
            assertEquals(3, byDub[DubStatus.None]?.size)

            val season1 = DetailPlaybackUtils.filterEpisodes(listOf(ep1, ep2, ep3), selectedSeason = 1, query = "")
            assertEquals(2, season1.size)

            val signalMatch = DetailPlaybackUtils.filterEpisodes(listOf(ep1, ep2, ep3), selectedSeason = null, query = "signal")
            assertEquals(listOf(ep2), signalMatch)

            val next = DetailPlaybackUtils.findNextUnwatchedEpisode(listOf(ep1, ep2, ep3), setOf("S1E1"))
            assertEquals(ep2, next)

            val upToTwo = DetailPlaybackUtils.episodeKeysUpTo(listOf(ep1, ep2, ep3), ep2)
            assertEquals(listOf("S1E1", "S1E2"), upToTwo)

            val anime = newAnimeLoadResponse("Anime", "https://example.com/a", TvType.Anime) {
                episodes[DubStatus.Subbed] = mutableListOf(ep1)
                episodes[DubStatus.Dubbed] = mutableListOf(ep2)
            }
            val animeDubs = DetailPlaybackUtils.extractEpisodesByDub(anime)
            assertTrue(DubStatus.Subbed in animeDubs && DubStatus.Dubbed in animeDubs)
        }
    }

    @Test
    fun qualitySortingOrdersHigherResolutionFirst() = runTest {
        val low = newExtractorLink("s1", "Low", "https://cdn.example/low.mp4", ExtractorLinkType.VIDEO) {
            quality = Qualities.P480.value
        }
        val hls1080 = newExtractorLink("s2", "HLS", "https://cdn.example/high.m3u8", ExtractorLinkType.M3U8) {
            quality = Qualities.P1080.value
        }
        val mp41080 = newExtractorLink("s3", "MP4", "https://cdn.example/high.mp4", ExtractorLinkType.VIDEO) {
            quality = Qualities.P1080.value
        }
        val uhd = newExtractorLink("s4", "4K", "https://cdn.example/4k.mp4", ExtractorLinkType.VIDEO) {
            quality = Qualities.P2160.value
        }

        val sorted = DetailPlaybackUtils.sortLinksByQuality(listOf(low, hls1080, mp41080, uhd))
        assertEquals(listOf("4K", "MP4", "HLS", "Low"), sorted.map { it.name })
    }

    @Test
    fun mpvIpcParserAndLibraryProgressUpdateWork() {
        assertEquals(125.4, ExternalPlayerLauncher.parseMpvIpcPropertyResponse("""{"data":125.4,"request_id":0,"error":"success"}"""))
        assertNull(ExternalPlayerLauncher.parseMpvIpcPropertyResponse("""{"error":"property unavailable"}"""))
        assertNull(ExternalPlayerLauncher.parseMpvIpcPropertyResponse("not json"))

        val tempDir = createTempDirectory("cs-progress-test").toFile()
        try {
            val store = LibraryStore(File(tempDir, "library.json"))
            val id = store.itemId("Prov", "https://example.com/item")
            store.recordHistory(
                WatchHistoryEntry(
                    itemId = id,
                    title = "Test Show",
                    url = "https://example.com/item",
                    apiName = "Prov",
                    type = "TvSeries",
                    episodeKey = "S1E2",
                )
            )
            store.updatePlaybackProgress(id, "S1E2", positionSeconds = 950L, durationSeconds = 1000L)
            val updatedEntry = store.snapshot.value.history.first()
            assertEquals(950L, updatedEntry.positionSeconds)
            assertEquals(1000L, updatedEntry.durationSeconds)

            store.markEpisodesWatched("Prov", "https://example.com/item", "Test Show", "TvSeries", null, listOf("S1E1", "S1E2"), 10)
            assertEquals(setOf("S1E1", "S1E2"), store.getItem(id)?.watchedEpisodes)
            assertEquals("15:50", DetailPlaybackUtils.formatDurationHms(950L))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
