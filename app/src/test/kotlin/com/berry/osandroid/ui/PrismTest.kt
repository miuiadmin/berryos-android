package com.berry.osandroid.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrismTest {
    @Test
    fun vividUsesSeedAccentAndDarkensSurfacesInDarkMode() {
        val light = prismColors(PrismDefaultRed, dark = false, PrismColorStyle.VIVID, null)
        val dark = prismColors(PrismDefaultRed, dark = true, PrismColorStyle.VIVID, null)
        assertEquals(PrismDefaultRed, light.primary)
        assertTrue(dark.page.luminance() < light.page.luminance())
        assertTrue(dark.card.luminance() < light.card.luminance())
        assertTrue(light.page != light.card)
    }

    @Test
    fun styleVariantsChangeSurfaceTintAndMonochromeDropsHue() {
        val vivid = prismColors(Color(0xFF007AFF), dark = false, PrismColorStyle.VIVID, null)
        val tinted = prismColors(Color(0xFF007AFF), dark = false, PrismColorStyle.TINTED, null)
        val mono = prismColors(Color(0xFF007AFF), dark = false, PrismColorStyle.MONOCHROME, null)
        assertNotEquals(vivid.page, tinted.page)
        assertEquals(mono.primary.red, mono.primary.green, 0.01f)
        assertEquals(mono.primary.green, mono.primary.blue, 0.01f)
    }

    @Test
    fun dynamicPrimaryOverridesSeedForPrimaryRole() {
        val dynamic = androidx.compose.material3.lightColorScheme(primary = Color(0xFF34C759))
        val colors = prismColors(PrismDefaultRed, dark = false, PrismColorStyle.VIVID, dynamic)
        assertEquals(Color(0xFF34C759), colors.primary)
    }

    @Test
    fun glyphPlatesAreDistinctAndInkContrasts() {
        val colors = prismColors(PrismDefaultRed, dark = false, PrismColorStyle.VIVID, null)
        assertEquals(4, colors.glyphPlates.size)
        assertNotEquals(colors.glyphPlates[0], colors.glyphPlates[1])
        for (i in colors.glyphPlates.indices) {
            assertTrue(colors.glyphInks[i] != colors.glyphPlates[i])
        }
    }
}
