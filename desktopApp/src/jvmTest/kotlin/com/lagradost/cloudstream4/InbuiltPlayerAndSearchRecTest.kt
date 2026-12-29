package com.lagradost.cloudstream4

import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.newLiveSearchResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream4.data.LibrarySnapshot
import com.lagradost.cloudstream4.data.SearchSignal
import com.lagradost.cloudstream4.data.StreamMetadataParser
import com.lagradost.cloudstream4.data.TasteProfileSnapshot
import com.lagradost.cloudstream4.player.InbuiltPlayerHelpers
import com.lagradost.cloudstream4.player.PlayerAspectMode
import com.lagradost.cloudstream4.player.PlayerTrack
import com.lagradost.cloudstream4.providers.LocalRecommendationEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InbuiltPlayerAndSearchRecTest {

    @Test
    fun `StreamMetadataParser extracts languages codecs container and size from long filename`() {
        val link = ExtractorLink(
            source = "Torrentio",
            name = "Inception.2010.2160p.UHD.BluRay.x265.10bit.HDR10.Dual.Audio.Hindi.English.Atmos.14.2GB.mkv",
            url = "https://cdn.example.com/stream/inception.mkv",
            referer = "",
            quality = 2160,
            type = ExtractorLinkType.VIDEO,
        )
        val meta = StreamMetadataParser.parse(link)
        assertEquals("4K 2160p", meta.qualityLabel)
        assertTrue("Dual-Audio" in meta.languages)
        assertTrue("Hindi" in meta.languages)
        assertTrue("English" in meta.languages)
        assertTrue("HEVC" in meta.codecs)
        assertTrue("10-bit" in meta.codecs)
        assertTrue("HDR10" in meta.codecs)
        assertTrue("Surround" in meta.codecs)
        assertEquals("MKV", meta.container)
        assertEquals("14.2GB", meta.sizeHint)
    }

    @Test
    fun `InbuiltPlayerHelpers filters tracks and clamps controls accurately`() {
        val tracks = listOf(
            PlayerTrack(1, "English (AAC 5.1)", true),
            PlayerTrack(2, "Hindi (Stereo)", false),
            PlayerTrack(3, "Japanese (Original)", false),
        )
        val filtered = InbuiltPlayerHelpers.filterTracks(tracks, "hin")
        assertEquals(1, filtered.size)
        assertEquals(2, filtered.first().id)

        assertEquals(0, InbuiltPlayerHelpers.clampVolume(-20))
        assertEquals(150, InbuiltPlayerHelpers.clampVolume(200))
        assertEquals(0.25f, InbuiltPlayerHelpers.clampSpeed(0.1f))
        assertEquals(2.0f, InbuiltPlayerHelpers.clampSpeed(3.0f))
        assertEquals(PlayerAspectMode.Fill, InbuiltPlayerHelpers.nextAspectMode(PlayerAspectMode.Fit))
    }

    @Test
    fun `DesktopPlayerKind defaults to Inbuilt and roundtrips preference`() {
        val prefs = DesktopPreferences()
        prefs.playerKind.set(DesktopPlayerKind.Inbuilt.name)
        assertTrue(prefs.isInbuiltPlayerPreferred())
        prefs.playerKind.set(DesktopPlayerKind.Mpv.name)
        assertEquals(DesktopPlayerKind.Mpv, prefs.resolvedPlayerKind())
        // Restore default
        prefs.playerKind.set(DesktopPlayerKind.Inbuilt.name)
    }

    @Test
    fun `LocalRecommendationEngine infers genre language era and bigrams from SearchSignals`() {
        val taste = TasteProfileSnapshot(
            searchSignals = listOf(
                SearchSignal(
                    query = "korean sci-fi thriller 2024",
                    normalizedQuery = "korean sci-fi thriller 2024",
                    searchCount = 3,
                    clickedItemIds = listOf("p::1"),
                    clickedTitles = listOf("Dark Horizon"),
                ),
            ),
        )
        val profile = LocalRecommendationEngine.buildTasteProfile(taste, LibrarySnapshot())
        assertTrue(profile.genres.any { it.label == "Sci-Fi" })
        assertTrue(profile.genres.any { it.label == "Thriller" })
        assertTrue(profile.languages.any { it.normalizedKey == "ko" })
        assertTrue(profile.eras.any { it.normalizedKey == "2020s" })
        assertTrue(profile.searchKeywords.any { it.normalizedKey == "korean" })

        val candidates = listOf(
            LocalRecommendationEngine.RawCandidate(
                id = "prov::a",
                title = "Dark Horizon Rising",
                url = "https://example.com/a",
                apiName = "ProviderA",
                type = TvType.Movie,
                posterUrl = null,
                rating = 8.4,
                language = "ko",
                sectionHint = "Search: korean sci-fi thriller 2024",
                yearHint = 2024,
            ),
            LocalRecommendationEngine.RawCandidate(
                id = "prov::b",
                title = "Unrelated Comedy",
                url = "https://example.com/b",
                apiName = "ProviderA",
                type = TvType.Movie,
                posterUrl = null,
                rating = 6.0,
                language = "en",
                sectionHint = "Comedy",
                yearHint = 1995,
            ),
        )

        val feed = LocalRecommendationEngine.scoreAndRank(
            profile = profile,
            candidates = candidates,
            taste = taste,
            library = LibrarySnapshot(),
            nsfwEnabled = false,
        )
        assertEquals("prov::a", feed.topPicks.first().id)
        assertTrue(feed.sections.any { it.title.startsWith("Inspired by Your Searches") })
    }

    @Test
    fun `LocalRecommendationEngine excludes NSFW and adult-labeled candidates when nsfwEnabled is false`() {
        val adultCandidate = LocalRecommendationEngine.RawCandidate(
            id = "mix::1",
            title = "Sample Adult 18+ Show",
            url = "https://example.com/x",
            apiName = "MixedProvider",
            type = TvType.Movie,
            posterUrl = null,
            rating = 9.0,
            language = "en",
            sectionHint = "Trending",
            yearHint = 2025,
        )
        val nsfwSectionCandidate = adultCandidate.copy(
            id = "mix::2",
            title = "Normal Title",
            sectionHint = "Uncensored Hentai",
        )
        val safeCandidate = adultCandidate.copy(
            id = "mix::3",
            title = "Interstellar",
            sectionHint = "Sci-Fi Classics",
        )
        assertTrue(LocalRecommendationEngine.isNsfwCandidate(adultCandidate))
        assertTrue(LocalRecommendationEngine.isNsfwCandidate(nsfwSectionCandidate))
        assertEquals(false, LocalRecommendationEngine.isNsfwCandidate(safeCandidate))

        val feed = LocalRecommendationEngine.scoreAndRank(
            profile = LocalRecommendationEngine.buildTasteProfile(TasteProfileSnapshot(), LibrarySnapshot()),
            candidates = listOf(adultCandidate, nsfwSectionCandidate, safeCandidate),
            taste = TasteProfileSnapshot(),
            library = LibrarySnapshot(),
            nsfwEnabled = false,
        )
        assertEquals(listOf("mix::3"), feed.topPicks.map { it.id })
    }

    @Test
    fun `DesktopAutoUpdater parses versions compares semver and picks newest desktop release`() {
        assertEquals(listOf(4, 9, 6), com.lagradost.cloudstream4.data.DesktopAutoUpdater.parseVersionParts("desktop-v4.9.6"))
        assertEquals(listOf(4, 10, 0), com.lagradost.cloudstream4.data.DesktopAutoUpdater.parseVersionParts("v4.10.0-beta"))
        assertTrue(com.lagradost.cloudstream4.data.DesktopAutoUpdater.isNewerVersion("desktop-v4.10.0", "4.9.6"))
        assertTrue(com.lagradost.cloudstream4.data.DesktopAutoUpdater.isNewerVersion("desktop-v4.9.7", "4.9.6"))
        assertEquals(false, com.lagradost.cloudstream4.data.DesktopAutoUpdater.isNewerVersion("desktop-v4.9.6", "4.9.6"))
        assertEquals(false, com.lagradost.cloudstream4.data.DesktopAutoUpdater.isNewerVersion("desktop-v4.9.5", "4.9.6"))

        val fakeJson = """
            [
              {
                "tag_name": "v9.9.9",
                "name": "Android release",
                "draft": false,
                "prerelease": false,
                "body": "Android only",
                "html_url": "https://example.com/android",
                "published_at": "2026-12-20T00:00:00Z",
                "assets": []
              },
              {
                "tag_name": "desktop-v4.9.8",
                "name": "Desktop 4.9.8",
                "draft": true,
                "prerelease": false,
                "body": "Draft",
                "html_url": "https://example.com/draft",
                "published_at": "2026-12-28T00:00:00Z",
                "assets": []
              },
              {
                "tag_name": "desktop-v4.9.7",
                "name": "Desktop 4.9.7",
                "draft": false,
                "prerelease": false,
                "body": "Bug fixes and PiP polish",
                "html_url": "https://example.com/497",
                "published_at": "2026-12-27T12:00:00Z",
                "assets": [
                  {"name": "CloudStream-4.9.7.exe", "browser_download_url": "https://example.com/cs.exe", "size": 123456}
                ]
              }
            ]
        """.trimIndent()
        val parsed = com.lagradost.cloudstream4.data.DesktopAutoUpdater.parseLatestDesktopRelease(fakeJson, "4.9.6")
        assertTrue(parsed is com.lagradost.cloudstream4.data.UpdateCheckResult.UpdateAvailable)
        assertEquals("desktop-v4.9.7", parsed.info.tagName)
        assertEquals("4.9.7", parsed.info.version)
        assertEquals("2026-12-27", parsed.info.publishedAt)

        val upToDate = com.lagradost.cloudstream4.data.DesktopAutoUpdater.parseLatestDesktopRelease(fakeJson, "4.9.7")
        assertTrue(upToDate is com.lagradost.cloudstream4.data.UpdateCheckResult.UpToDate)
    }

    @Test
    fun `InbuiltPlayerFactory prioritizes bundled resources and appDataDir vlc directory`() {
        val prev = System.getProperty("compose.application.resources.dir")
        val fakeRes = kotlin.io.path.createTempDirectory("cs-res-test").toFile()
        try {
            System.setProperty("compose.application.resources.dir", fakeRes.absolutePath)
            val dirs = com.lagradost.cloudstream4.player.InbuiltPlayerFactory.candidateVlcDirectories()
            assertEquals(java.io.File(fakeRes, "vlc").absolutePath, dirs.first().absolutePath)
            assertTrue(dirs.any { it.absolutePath == com.lagradost.cloudstream4.player.VlcEngineDownloader.installDir().absolutePath })
        } finally {
            if (prev == null) System.clearProperty("compose.application.resources.dir")
            else System.setProperty("compose.application.resources.dir", prev)
            fakeRes.deleteRecursively()
        }
    }

    @Test
    fun `VlcEngineDownloader isInstalled detects complete runtime layout`() {
        val dir = kotlin.io.path.createTempDirectory("cs-vlc-test").toFile()
        try {
            assertEquals(false, com.lagradost.cloudstream4.player.VlcEngineDownloader.isInstalled(dir))
            java.io.File(dir, "libvlc.dll").writeText("dll")
            java.io.File(dir, "libvlccore.dll").writeText("dll")
            java.io.File(dir, "plugins").mkdirs()
            assertEquals(true, com.lagradost.cloudstream4.player.VlcEngineDownloader.isInstalled(dir))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `ContentFilters classifies Movie Series Anime Live Sports Radio Music Torrent and excludes NSFW from For You`() {
        val searchCats = com.lagradost.cloudstream4.providers.ContentFilters.categoriesForSearch(nsfwEnabled = false)
        assertEquals(false, com.lagradost.cloudstream4.providers.ContentCategory.NSFW in searchCats)
        val searchCatsNsfw = com.lagradost.cloudstream4.providers.ContentFilters.categoriesForSearch(nsfwEnabled = true)
        assertTrue(com.lagradost.cloudstream4.providers.ContentCategory.NSFW in searchCatsNsfw)
        val forYouCats = com.lagradost.cloudstream4.providers.ContentFilters.categoriesForForYou()
        assertEquals(false, com.lagradost.cloudstream4.providers.ContentCategory.NSFW in forYouCats)

        assertTrue(
            com.lagradost.cloudstream4.providers.ContentFilters.matchesCategory(
                type = TvType.Live,
                title = "Premier League Football Live",
                category = com.lagradost.cloudstream4.providers.ContentCategory.Sports,
            ),
        )
        assertTrue(
            com.lagradost.cloudstream4.providers.ContentFilters.matchesCategory(
                type = TvType.Live,
                title = "BBC Radio 1 FM 97.6",
                category = com.lagradost.cloudstream4.providers.ContentCategory.Radio,
            ),
        )
        assertTrue(
            com.lagradost.cloudstream4.providers.ContentFilters.matchesCategory(
                type = TvType.AnimeMovie,
                title = "Your Name",
                category = com.lagradost.cloudstream4.providers.ContentCategory.Anime,
            ),
        )
        assertTrue(
            com.lagradost.cloudstream4.providers.ContentFilters.matchesCategory(
                type = TvType.AnimeMovie,
                title = "Your Name",
                category = com.lagradost.cloudstream4.providers.ContentCategory.Movie,
            ),
        )
        assertEquals(
            "Sports",
            com.lagradost.cloudstream4.providers.ContentFilters.primaryCategoryBadge(TvType.Live, "Formula 1 Live"),
        )
        assertEquals(
            "Radio",
            com.lagradost.cloudstream4.providers.ContentFilters.primaryCategoryBadge(TvType.Audio, "Jazz FM"),
        )
    }

    @Test
    fun `SearchCoordinator filters by ContentCategory computes live counts and sorts properly`() {
        val api = object : com.lagradost.cloudstream3.MainAPI() {
            override var name: String = "TestProv"
        }
        val movie = api.newMovieSearchResponse("Alpha Movie", "https://ex/1", TvType.Movie)
        val sports = api.newLiveSearchResponse("Champions League Football", "https://ex/2", TvType.Live)
        val radio = api.newLiveSearchResponse("Chill FM 104.5 Radio", "https://ex/3", TvType.Audio)
        val nsfw = api.newMovieSearchResponse("Adult Clip", "https://ex/4", TvType.NSFW)
        val snap = com.lagradost.cloudstream4.providers.SearchProgressSnapshot(
            query = "test",
            totalProviders = 1,
            completedProviders = 1,
            isRunning = false,
            resultsByProvider = mapOf(
                "TestProv" to com.lagradost.cloudstream4.providers.ProviderSearchResult(
                    providerName = "TestProv",
                    badge = "EN",
                    status = com.lagradost.cloudstream4.providers.ProviderSearchStatus.Done,
                    items = listOf(movie, sports, radio, nsfw),
                    durationMs = 120L,
                ),
            ),
        )
        val counts = com.lagradost.cloudstream4.providers.SearchCoordinator.categoryCounts(snap, emptySet(), nsfwEnabled = false)
        assertEquals(3, counts[com.lagradost.cloudstream4.providers.ContentCategory.All])
        assertEquals(1, counts[com.lagradost.cloudstream4.providers.ContentCategory.Sports])
        assertEquals(1, counts[com.lagradost.cloudstream4.providers.ContentCategory.Radio])
        assertEquals(null, counts[com.lagradost.cloudstream4.providers.ContentCategory.NSFW])

        val sportsOnly = com.lagradost.cloudstream4.providers.SearchCoordinator.matchedGroupsByCategory(
            snapshot = snap,
            selectedProviders = emptySet(),
            selectedCategory = com.lagradost.cloudstream4.providers.ContentCategory.Sports,
            nsfwEnabled = false,
        )
        assertEquals(listOf("Champions League Football"), sportsOnly.flatMap { it.items }.map { it.name })
    }

    @Test
    fun `WindowsNativeBridge safely reports memory and no-ops playback guards on non-Windows`() {
        val mem = WindowsNativeBridge.memoryPressureSnapshot()
        assertTrue(mem.jvmMaxMb > 0L)
        WindowsNativeBridge.setPlaybackActive(true)
        WindowsNativeBridge.setPlaybackActive(false)
        WindowsNativeBridge.trimWorkingSet()
    }

    @Test
    fun `ExternalPlayerLauncher maps Inbuilt to Auto so fallback never throws not detected`() {
        assertEquals(
            DesktopPlayerKind.Auto,
            com.lagradost.cloudstream4.player.ExternalPlayerLauncher.resolveEffectiveExternalKind(DesktopPlayerKind.Inbuilt),
        )
        assertEquals(
            DesktopPlayerKind.Mpv,
            com.lagradost.cloudstream4.player.ExternalPlayerLauncher.resolveEffectiveExternalKind(DesktopPlayerKind.Mpv),
        )
        assertEquals(
            DesktopPlayerKind.Vlc,
            com.lagradost.cloudstream4.player.ExternalPlayerLauncher.resolveEffectiveExternalKind(DesktopPlayerKind.Vlc),
        )
    }

    @Test
    fun `copyRgbaRows strips decoder row padding when pitch exceeds width times four`() {
        val rowBytes = 8 // 2 pixels * 4 bytes
        val height = 2
        val pitch = 12 // 4 padding bytes per row
        val src = java.nio.ByteBuffer.wrap(
            byteArrayOf(
                1, 2, 3, 4, 5, 6, 7, 8, 99, 99, 99, 99,
                11, 12, 13, 14, 15, 16, 17, 18, 88, 88, 88, 88,
            ),
        )
        val dst = ByteArray(rowBytes * height)
        com.lagradost.cloudstream4.player.copyRgbaRows(src, dst, rowBytes, height, pitch)
        assertEquals(
            listOf<Byte>(1, 2, 3, 4, 5, 6, 7, 8, 11, 12, 13, 14, 15, 16, 17, 18),
            dst.toList(),
        )

        val packedSrc = java.nio.ByteBuffer.wrap(
            byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16),
        )
        val packedDst = ByteArray(rowBytes * height)
        com.lagradost.cloudstream4.player.copyRgbaRows(packedSrc, packedDst, rowBytes, height, rowBytes)
        assertEquals(
            (1..16).map { it.toByte() },
            packedDst.toList(),
        )
    }

    @Test
    fun `LocalRecommendationEngine cache returns cached feed within TTL and bypasses on forceRefresh`() = kotlinx.coroutines.test.runTest {
        com.lagradost.cloudstream4.providers.LocalRecommendationEngine.clearCache()
        val emptyTaste = com.lagradost.cloudstream4.data.TasteProfileSnapshot()
        val emptyLib = com.lagradost.cloudstream4.data.LibrarySnapshot()
        val t0 = 1_000_000L
        val first = com.lagradost.cloudstream4.providers.LocalRecommendationEngine.generateRecommendations(
            providers = emptyList(),
            taste = emptyTaste,
            library = emptyLib,
            nsfwEnabled = false,
            forceRefresh = false,
            nowMs = t0,
        )
        val cached = com.lagradost.cloudstream4.providers.LocalRecommendationEngine.generateRecommendations(
            providers = emptyList(),
            taste = emptyTaste,
            library = emptyLib,
            nsfwEnabled = false,
            forceRefresh = false,
            nowMs = t0 + 60_000L,
        )
        assertTrue(first === cached)

        val refreshed = com.lagradost.cloudstream4.providers.LocalRecommendationEngine.generateRecommendations(
            providers = emptyList(),
            taste = emptyTaste,
            library = emptyLib,
            nsfwEnabled = false,
            forceRefresh = true,
            nowMs = t0 + 60_000L,
        )
        assertTrue(first !== refreshed)
    }
}

