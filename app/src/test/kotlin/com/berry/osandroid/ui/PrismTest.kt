package com.berry.osandroid.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PrismTest {
    private fun contrastRatio(a: Color, b: Color): Float {
        val l1 = maxOf(a.luminance(), b.luminance())
        val l2 = minOf(a.luminance(), b.luminance())
        return (l1 + 0.05f) / (l2 + 0.05f)
    }

    @Test
    fun vividUsesSeedAccentAndCalibratedSurfaceHierarchy() {
        val light = prismColors(PrismDefaultRed, dark = false, PrismColorStyle.VIVID, null)
        val dark = prismColors(PrismDefaultRed, dark = true, PrismColorStyle.VIVID, null)
        assertEquals(PrismDefaultRed, light.primary)
        // Light: card brighter than page; block not darker/muddier than page
        assertTrue(light.card.luminance() > light.page.luminance())
        assertTrue(light.page.luminance() >= light.inset.luminance())
        // Dark: monotonic surface ladder inset > block > card > page
        assertTrue(dark.page.luminance() < dark.card.luminance())
        assertTrue(dark.card.luminance() < dark.block.luminance())
        assertTrue(dark.block.luminance() < dark.inset.luminance())
        // WCAG AA readability on secondaryText
        assertTrue(contrastRatio(light.secondaryText, light.card) >= 4.5f)
        assertTrue(contrastRatio(dark.secondaryText, dark.card) >= 4.5f)
    }

    @Test
    fun styleVariantsChangeSurfaceTintAndMonochromeDropsAllHue() {
        val vivid = prismColors(Color(0xFF007AFF), dark = false, PrismColorStyle.VIVID, null)
        val tinted = prismColors(Color(0xFF007AFF), dark = false, PrismColorStyle.TINTED, null)
        val monoLight = prismColors(Color(0xFF007AFF), dark = false, PrismColorStyle.MONOCHROME, null)
        val monoDark = prismColors(Color(0xFF007AFF), dark = true, PrismColorStyle.MONOCHROME, null)
        assertNotEquals(vivid.page, tinted.page)
        // Monochrome primary is high-contrast neutral near-black / near-white
        assertTrue(monoLight.primary.luminance() < 0.05f)
        assertTrue(monoDark.primary.luminance() > 0.85f)
        // Monochrome glyph plates have zero chromatic leak
        for (plate in monoLight.glyphPlates + monoDark.glyphPlates) {
            assertEquals(plate.red, plate.green, 0.01f)
            assertEquals(plate.green, plate.blue, 0.01f)
        }
    }

    @Test
    fun dynamicPrimaryOverridesSeedForVividPrimaryRole() {
        val dynamic = androidx.compose.material3.lightColorScheme(primary = Color(0xFF34C759))
        val colors = prismColors(PrismDefaultRed, dark = false, PrismColorStyle.VIVID, dynamic)
        assertEquals(Color(0xFF34C759), colors.primary)
    }

    @Test
    fun collapseStateTracksNestedScrollDownAndBack() {
        val state = PrismCollapseState()
        state.maxOffset = 200f
        val pre = state.nestedScrollConnection.onPreScroll(
            Offset(0f, -140f),
            NestedScrollSource.UserInput,
        )
        assertEquals(-140f, pre.y, 0.01f)
        assertEquals(140f, state.offset, 0.01f)
        val post = state.nestedScrollConnection.onPostScroll(
            Offset.Zero,
            Offset(0f, 60f),
            NestedScrollSource.UserInput,
        )
        assertEquals(60f, post.y, 0.01f)
        assertEquals(80f, state.offset, 0.01f)
        val rest = state.nestedScrollConnection.onPreScroll(
            Offset(0f, -150f),
            NestedScrollSource.UserInput,
        )
        assertEquals(-120f, rest.y, 0.01f)
        assertEquals(200f, state.offset, 0.01f)
    }

    @Test
    fun rubberBandIsBijectiveSymmetricAndAsymptotic() {
        val extent = 1000f
        for (x in listOf(-1200f, -400f, -80f, 0f, 80f, 400f, 1200f)) {
            val y = prismRubberBand(x, extent)
            assertEquals(-y, prismRubberBand(-x, extent), 0.01f)
            assertTrue(abs(y) < extent)
            val roundTrip = prismInverseRubberBand(y, extent)
            assertEquals(x, roundTrip, 0.25f)
        }
        // Initial slope at 0 is ~0.55x (not 1.0x), and keeps growing smoothly without a hard 96dp wall
        val y1 = prismRubberBand(10f, extent)
        assertTrue(y1 > 5.0f && y1 < 5.6f)
        assertTrue(prismRubberBand(1500f, extent) > prismRubberBand(800f, extent))
    }

    @Test
    fun bouncePhysicsSupportsBothTopAndBottomPullAndClampsReturnVelocity() {
        val physics = PrismBouncePhysics()
        physics.viewportExtent = 900f

        // Top pull down (+)
        physics.absorbOverscrollDrag(200f)
        assertTrue(physics.visualOffset > 0f && physics.visualOffset < 200f)
        val unwoundTop = physics.consumeReturnDrag(-80f)
        assertEquals(-80f, unwoundTop, 0.01f)
        assertEquals(-120f, physics.consumeReturnDrag(-500f), 0.01f)
        assertEquals(0f, physics.visualOffset, 0.01f)

        // Bottom pull up (-) — symmetrical!
        physics.absorbOverscrollDrag(-200f)
        assertTrue(physics.visualOffset < 0f && physics.visualOffset > -200f)
        val clampedBack = prismClampReturnVelocity(
            velocityY = 50_000f,
            visualOffset = physics.visualOffset,
            rawOvershoot = physics.rawOvershoot,
            extent = 900f,
        )
        assertTrue(abs(clampedBack) <= PRISM_BOUNCE_OMEGA0 * abs(physics.visualOffset) + 0.01f)
        assertEquals(200f, physics.consumeReturnDrag(500f), 0.01f)
        assertEquals(0f, physics.visualOffset, 0.01f)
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

    @Test
    fun glassTierAutoGradesByHardwareAndPowerSave() {
        assertEquals(
            PrismGlassResolved.FULL,
            resolveGlassTier(PrismGlassTier.AUTO, totalRamBytes = 8L shl 30, isLowRamDevice = false, apiLevel = 34, isPowerSaveMode = false),
        )
        assertEquals(
            PrismGlassResolved.FROSTED,
            resolveGlassTier(PrismGlassTier.AUTO, totalRamBytes = 4L shl 30, isLowRamDevice = false, apiLevel = 34, isPowerSaveMode = false),
        )
        assertEquals(
            PrismGlassResolved.SOLID,
            resolveGlassTier(PrismGlassTier.AUTO, totalRamBytes = 8L shl 30, isLowRamDevice = false, apiLevel = 35, isPowerSaveMode = true),
        )
        assertEquals(
            PrismGlassResolved.SOLID,
            resolveGlassTier(PrismGlassTier.AUTO, totalRamBytes = 3L shl 30, isLowRamDevice = true, apiLevel = 33, isPowerSaveMode = false),
        )
        assertEquals(
            PrismGlassResolved.FROSTED,
            resolveGlassTier(PrismGlassTier.FROSTED, totalRamBytes = 12L shl 30, isLowRamDevice = false, apiLevel = 35, isPowerSaveMode = false),
        )
    }
}
