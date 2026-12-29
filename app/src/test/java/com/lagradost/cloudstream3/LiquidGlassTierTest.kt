package com.lagradost.cloudstream3

import com.lagradost.cloudstream3.ui.theme.LiquidGlassTier
import com.lagradost.cloudstream3.ui.theme.liquidGlassTierForSdk
import org.junit.Assert.assertEquals
import org.junit.Test

class LiquidGlassTierTest {

    @Test
    fun selectsTranslucentFallbackOnAndroid11AndOlder() {
        assertEquals(LiquidGlassTier.TranslucentFrosted, liquidGlassTierForSdk(23))
        assertEquals(LiquidGlassTier.TranslucentFrosted, liquidGlassTierForSdk(30))
    }

    @Test
    fun selectsHardwareBlurOnAndroid12() {
        assertEquals(LiquidGlassTier.HardwareBlur, liquidGlassTierForSdk(31))
        assertEquals(LiquidGlassTier.HardwareBlur, liquidGlassTierForSdk(32))
    }

    @Test
    fun selectsShaderLensOnAndroid13AndNewer() {
        assertEquals(LiquidGlassTier.ShaderLens, liquidGlassTierForSdk(33))
        assertEquals(LiquidGlassTier.ShaderLens, liquidGlassTierForSdk(36))
    }
}
