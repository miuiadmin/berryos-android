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
    fun collapseStateTracksNestedScrollDownAndBack() {
        val state = PrismCollapseState()
        state.maxOffset = 200f
        val pre = state.nestedScrollConnection.onPreScroll(
            androidx.compose.ui.geometry.Offset(0f, -140f),
            androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput,
        )
        assertEquals(-140f, pre.y, 0.01f)
        assertEquals(140f, state.offset, 0.01f)
        val post = state.nestedScrollConnection.onPostScroll(
            androidx.compose.ui.geometry.Offset.Zero,
            androidx.compose.ui.geometry.Offset(0f, 60f),
            androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput,
        )
        assertEquals(60f, post.y, 0.01f)
        assertEquals(80f, state.offset, 0.01f)
        val rest = state.nestedScrollConnection.onPreScroll(
            androidx.compose.ui.geometry.Offset(0f, -150f),
            androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput,
        )
        assertEquals(-120f, rest.y, 0.01f)
        assertEquals(200f, state.offset, 0.01f)
    }

    @Test
    fun bouncePullsOnlyDownWithDampingAndClampsAtMax() {
        val bounce = PrismBounceState()
        bounce.addPull(-40f, 300f)
        assertEquals(0f, bounce.pull, 0.01f) // 不能向上越界
        bounce.addPull(100f, 300f)
        assertEquals(100f, bounce.pull, 0.01f)
        bounce.addPull(100f, 300f)
        assertTrue(bounce.pull > 100f && bounce.pull < 200f) // 阻尼递增，不再 1:1
        repeat(50) { bounce.addPull(200f, 300f) }
        assertTrue(bounce.pull <= 300f)
        val consumed = bounce.consumeUp(-50f)
        assertEquals(-50f, consumed, 0.01f)
        assertTrue(bounce.pull < 300f)
        val remaining = bounce.pull
        assertEquals(-remaining, bounce.consumeUp(-10_000f), 0.01f)
        assertEquals(0f, bounce.pull, 0.01f)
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
