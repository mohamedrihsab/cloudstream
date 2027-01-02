package com.lagradost.cloudstream3.ui

import com.lagradost.cloudstream3.ui.designsystem.theme.GlassFinish
import com.lagradost.cloudstream3.ui.designsystem.theme.SeasonalSnow
import com.lagradost.cloudstream3.ui.player.MediaMimeResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidStabilityAndThemeTest {

    @Test
    fun detectsPlainAndMislabeledHlsUrls() {
        assertTrue(MediaMimeResolver.isLikelyHlsUrl("https://cdn.example.com/1080/index.m3u8"))
        assertTrue(MediaMimeResolver.isLikelyHlsUrl("https://kitaiskipidar.site/getm3u8/2BGH4WPD"))
        // Base64 decodes to: m3u8/41/4a7292e7394b1e8f0a5b99b233065859/1080p/1080p.m3u8?id=
        assertTrue(
            MediaMimeResolver.isLikelyHlsUrl(
                "https://lizer123.site/stream/bTN1OC80MS80YTcyOTJlNzM5NGIxZThmMGE1Yjk5YjIzMzA2NTg1OS8xMDgwcC8xMDgwcC5tM3U4P2lkPQ=="
            )
        )
        assertFalse(MediaMimeResolver.isLikelyHlsUrl("https://cdn.example.com/video/movie.mp4"))
        assertFalse(MediaMimeResolver.isLikelyHlsUrl("https://cdn.example.com/watch/12345678901234"))
    }

    @Test
    fun snowflakeSeasonDateBoundariesAreExact() {
        assertFalse(SeasonalSnow.isSnowflakeSeason(12, 19))
        assertTrue(SeasonalSnow.isSnowflakeSeason(12, 20))
        assertTrue(SeasonalSnow.isSnowflakeSeason(12, 30))
        assertTrue(SeasonalSnow.isSnowflakeSeason(12, 31))
        assertTrue(SeasonalSnow.isSnowflakeSeason(1, 1))
        assertTrue(SeasonalSnow.isSnowflakeSeason(1, 15))
        assertFalse(SeasonalSnow.isSnowflakeSeason(1, 16))
        assertFalse(SeasonalSnow.isSnowflakeSeason(6, 15))
        assertFalse(SeasonalSnow.isSnowflakeSeason(11, 30))
    }

    @Test
    fun themeFinishDisplayNamesMatchRequestedLabels() {
        assertEquals("Obsidian Black", GlassFinish.ObsidianDark.displayName)
        assertEquals("Clear Optics", GlassFinish.ClearOptical.displayName)
        assertEquals("Ice Frost", GlassFinish.FrostedLight.displayName)
        assertEquals("AMOLED Black", GlassFinish.AmoledVoid.displayName)
    }

    @Test
    fun streamMetadataFormatsSizeAndDetectsLanguage() {
        assertEquals("1.50 GB", com.lagradost.cloudstream3.ui.feature.detail.StreamMetadataHelper.formatBytes(1_610_612_736L))
        assertEquals("42.5 MB", com.lagradost.cloudstream3.ui.feature.detail.StreamMetadataHelper.formatBytes(44_564_480L))
        assertEquals(
            "Dual Audio · Hindi",
            com.lagradost.cloudstream3.ui.feature.detail.StreamMetadataHelper.detectLanguageLabel(
                name = "Movie 2026 1080p Dual Audio Hindi",
                source = "ServerA",
            ),
        )
        assertEquals(
            "Android-v4-alpha",
            com.lagradost.cloudstream3.ui.settings.GithubReleases.APK_PRERELEASE,
        )
    }

    @Test
    fun forYouOmitsProviderRailsAndDeduplicatesTitles() {
        val seeds = listOf(
            com.lagradost.cloudstream3.recommendations.AndroidRecommendationEngine.CandidateSeed(
                itemId = "1", title = "Interstellar", url = "/a/1", apiName = "ProvA", type = "Movie",
                posterUrl = "https://img/1.jpg", year = 2014, score = 8.7, language = "en",
                genres = listOf("Sci-Fi"), actors = emptyList(), sourceTitle = null, searchResponse = null,
            ),
            com.lagradost.cloudstream3.recommendations.AndroidRecommendationEngine.CandidateSeed(
                itemId = "2", title = "interstellar ", url = "/b/1", apiName = "ProvB", type = "Movie",
                posterUrl = null, year = 2014, score = 8.1, language = "en",
                genres = listOf("Sci-Fi"), actors = emptyList(), sourceTitle = null, searchResponse = null,
            ),
            com.lagradost.cloudstream3.recommendations.AndroidRecommendationEngine.CandidateSeed(
                itemId = "3", title = "Inception", url = "/a/2", apiName = "ProvA", type = "Movie",
                posterUrl = "https://img/2.jpg", year = 2010, score = 8.8, language = "en",
                genres = listOf("Sci-Fi"), actors = emptyList(), sourceTitle = null, searchResponse = null,
            ),
            com.lagradost.cloudstream3.recommendations.AndroidRecommendationEngine.CandidateSeed(
                itemId = "4", title = "Arrival", url = "/b/2", apiName = "ProvB", type = "Movie",
                posterUrl = "https://img/3.jpg", year = 2016, score = 7.9, language = "en",
                genres = listOf("Sci-Fi"), actors = emptyList(), sourceTitle = null, searchResponse = null,
            ),
        )
        val feed = com.lagradost.cloudstream3.recommendations.AndroidRecommendationEngine.buildFeedFromSeeds(
            taste = com.lagradost.cloudstream3.recommendations.TasteProfileSnapshot(),
            profile = com.lagradost.cloudstream3.recommendations.ComputedTasteProfile(),
            seeds = seeds,
            usedProviderCount = 2,
        )
        assertTrue(
            feed.sections.none {
                it.kind is com.lagradost.cloudstream3.recommendations.RecommendationSectionKind.ProviderHighlights
            }
        )
        val topPickTitles = feed.sections.first().items.map { it.title.trim().lowercase() }
        assertEquals(topPickTitles.size, topPickTitles.toSet().size)
        assertEquals(3, topPickTitles.size)
    }

    @Test
    fun titleSanitizerCleansNoisyProviderTitlesAndPreservesCleanOnes() {
        val sanitizer = com.lagradost.cloudstream3.recommendations.TitleSanitizer
        assertEquals("Mayan", sanitizer.cleanForSearch("Mayan * Chapter - 1"))
        assertEquals("Harry Potter", sanitizer.cleanForSearch("Harry Potter • S1"))
        assertEquals(
            "Avengers: Infinity War",
            sanitizer.cleanForSearch("Avengers: Infinity War - (Hindi Dub) HVEC MKV 1080p"),
        )
        assertEquals("Dune: Part Two", sanitizer.cleanForSearch("Dune: Part Two"))
        assertEquals("Interstellar", sanitizer.cleanForSearch("Interstellar (2014) 4K HDR"))
        assertEquals("", sanitizer.cleanForSearch("   "))
    }

    @Test
    fun tmdbParserFiltersAdultAndBuildsCleanMetadata() {
        val sampleJson = """
            {
              "results": [
                {
                  "id": 157336,
                  "media_type": "movie",
                  "title": "Interstellar",
                  "poster_path": "/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg",
                  "release_date": "2014-11-05",
                  "vote_average": 8.4,
                  "original_language": "en",
                  "genre_ids": [12, 18, 878],
                  "adult": false
                },
                {
                  "id": 31910,
                  "media_type": "tv",
                  "name": "Naruto Shippuden",
                  "poster_path": "/kV27j3Nz4d5z8u6mN3EJw9RiLg2.jpg",
                  "first_air_date": "2007-02-15",
                  "vote_average": 8.6,
                  "original_language": "ja",
                  "genre_ids": [16, 10759],
                  "adult": false
                },
                {
                  "id": 999,
                  "media_type": "movie",
                  "title": "Blocked Adult Item",
                  "poster_path": "/bad.jpg",
                  "release_date": "2024-01-01",
                  "adult": true
                },
                {
                  "id": 1234,
                  "media_type": "person",
                  "name": "Some Actor"
                }
              ]
            }
        """.trimIndent()

        val parsed = com.lagradost.cloudstream3.recommendations.TmdbCatalogFetcher.parseTmdbResponse(sampleJson, null)
        assertEquals(2, parsed.size)

        val movie = parsed[0]
        assertEquals("Interstellar", movie.title)
        assertEquals("TMDB", movie.apiName)
        assertEquals("Movie", movie.type)
        assertEquals(2014, movie.year)
        assertEquals("https://image.tmdb.org/t/p/w500/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg", movie.posterUrl)
        assertEquals(listOf("Adventure", "Drama", "Sci-Fi"), movie.genres)

        val anime = parsed[1]
        assertEquals("Naruto Shippuden", anime.title)
        assertEquals("Anime", anime.type)
        assertEquals(2007, anime.year)
    }

    @Test
    fun popupBlockerIdentifiesThirdPartyPluginFramesOnly() {
        val blocker = com.lagradost.cloudstream3.utils.ProviderPopupBlocker
        assertFalse(
            blocker.isPluginStackTrace(
                listOf(
                    "com.lagradost.cloudstream3.utils.ProviderPopupBlocker",
                    "com.lagradost.cloudstream3.CommonActivity",
                    "com.lagradost.cloudstream3.ui.home.HomeFragment",
                ),
            ),
        )
        assertTrue(
            blocker.isPluginStackTrace(
                listOf(
                    "com.lagradost.cloudstream3.utils.ProviderPopupBlocker",
                    "com.lagradost.cloudstream3.CommonActivity",
                    "com.phisher98.SomeProvider",
                ),
            ),
        )
    }

    @Test
    fun repositoryManagerStripsRefsHeadsForJsDelivrAndValidatesZipMagic() {
        val rm = com.lagradost.cloudstream3.plugins.RepositoryManager
        assertEquals(
            "https://cdn.jsdelivr.net/gh/phisher98/cloudstream-extensions-phisher@builds/repo.json",
            rm.toJsDelivrUrl(
                "https://raw.githubusercontent.com/phisher98/cloudstream-extensions-phisher/refs/heads/builds/repo.json",
            ),
        )
        assertEquals(
            "https://cdn.jsdelivr.net/gh/NivinCNC/CNCVerse-Cloud-Stream-Extension@builds/CNC.json",
            rm.toJsDelivrUrl(
                "https://raw.githubusercontent.com/NivinCNC/CNCVerse-Cloud-Stream-Extension/builds/CNC.json",
            ),
        )

        val validZip = java.io.File.createTempFile("cs3_valid_", ".cs3")
        val htmlError = java.io.File.createTempFile("cs3_html_", ".cs3")
        try {
            validZip.writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00))
            htmlError.writeText("<!DOCTYPE html><html><body>404</body></html>")
            assertTrue(rm.isValidZipFile(validZip))
            assertFalse(rm.isValidZipFile(htmlError))
        } finally {
            validZip.delete()
            htmlError.delete()
        }
    }
}
