package com.lagradost.cloudstream4

import com.lagradost.cloudstream3.TvType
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
        assertEquals(20, InbuiltPlayerHelpers.clampBrightness(5))
        assertEquals(150, InbuiltPlayerHelpers.clampBrightness(250))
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
}

