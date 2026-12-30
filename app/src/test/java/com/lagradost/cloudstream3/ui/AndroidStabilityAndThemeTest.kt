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
}
