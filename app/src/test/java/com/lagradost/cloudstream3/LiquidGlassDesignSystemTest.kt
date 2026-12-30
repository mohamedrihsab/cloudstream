package com.lagradost.cloudstream3

import com.lagradost.cloudstream3.ui.designsystem.motion.GlassMotion
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassAccent
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassFinish
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidGlassDesignSystemTest {

    @Test
    fun glassFinishRoundTripsIdsAndLightFlag() {
        assertEquals(GlassFinish.ObsidianDark, GlassFinish.fromId("obsidian"))
        assertEquals(GlassFinish.ClearOptical, GlassFinish.fromId("clear"))
        assertEquals(GlassFinish.FrostedLight, GlassFinish.fromId("light"))
        assertEquals(GlassFinish.AmoledVoid, GlassFinish.fromId("amoled"))
        assertEquals(GlassFinish.ObsidianDark, GlassFinish.fromId("unknown"))
        assertTrue(GlassFinish.FrostedLight.isLight)
        assertTrue(!GlassFinish.ObsidianDark.isLight)
    }

    @Test
    fun glassAccentResolvesFallbackSafely() {
        assertEquals(GlassAccent.IceBlue, GlassAccent.fromId(null))
        assertEquals(GlassAccent.CinemaGold, GlassAccent.fromId("cinema_gold"))
        assertTrue(GlassAccent.MaterialYou.isDynamic)
    }

    @Test
    fun lensStretchStaysBoundedForVelocity() {
        val (sx0, sy0) = GlassMotion.lensStretchForVelocity(0f)
        assertEquals(1f, sx0, 0.001f)
        assertEquals(1f, sy0, 0.001f)

        val (sxMax, syMax) = GlassMotion.lensStretchForVelocity(5f)
        assertEquals(1.14f, sxMax, 0.001f)
        assertEquals(1.04f, syMax, 0.001f)
    }
}
