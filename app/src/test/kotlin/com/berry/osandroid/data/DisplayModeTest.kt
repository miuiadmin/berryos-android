package com.berry.osandroid.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayModeTest {
    @Test
    fun parsesCanonicalAndLooseForms() {
        assertEquals("1920x1080@60", DisplayModes.parse("1920x1080@60"))
        assertEquals("1920x1080@60", DisplayModes.parse("1920x1080"))
        assertEquals("1920x1080@60", DisplayModes.parse(" 1920 × 1080 "))
        assertEquals("1600x900@60", DisplayModes.parse("1600X900@60"))
        assertEquals("1280x800@120", DisplayModes.parse("1280x800 @ 120"))
        assertEquals("1080x1920@60", DisplayModes.parse("1080x1920@60"))
    }

    @Test
    fun rejectsInvalidOrOutOfRangeModes() {
        assertNull(DisplayModes.parse(""))
        assertNull(DisplayModes.parse("abc"))
        assertNull(DisplayModes.parse("640x"))
        assertNull(DisplayModes.parse("640"))
        assertNull(DisplayModes.parse("0x480"))
        assertNull(DisplayModes.parse("640x0"))
        assertNull(DisplayModes.parse("640x480@0"))
        assertNull(DisplayModes.parse("640x480@1001"))
        assertNull(DisplayModes.parse("640x480@abc"))
        assertNull(DisplayModes.parse("15x16"))
        assertNull(DisplayModes.parse("1024000x16"))
        // 7680x4320 needs 132 MiB, beyond BerryBoot's 64 MiB framebuffer cap.
        assertNull(DisplayModes.parse("7680x4320@60"))
        // 5120x2880 needs 58.98 MiB, within the cap.
        assertEquals("5120x2880@60", DisplayModes.parse("5120x2880@60"))
    }

    @Test
    fun allPresetsAreValidCanonicalModes() {
        assertTrue(DisplayModes.presets.isNotEmpty())
        assertEquals("640x360@60", DisplayModes.DEFAULT)
        assertEquals("1920x1080@60", DisplayModes.LEGACY_DEFAULT)
        assertTrue(DisplayModes.presets.any { it.mode == DisplayModes.DEFAULT })
        assertTrue(DisplayModes.presets.any { it.mode == "640x360@60" })
        assertTrue(DisplayModes.presets.any { it.mode == "960x540@60" })
        for (p in DisplayModes.presets) {
            assertEquals("preset ${p.mode}", p.mode, DisplayModes.parse(p.mode))
            assertTrue("label ${p.label}", p.label.contains('×'))
        }
    }

    @Test
    fun labelsSummariesAndAlignment() {
        assertEquals("1920×1080", DisplayModes.label("1920x1080@60"))
        assertEquals("1920×1080 @ 60 Hz", DisplayModes.summary("1920x1080@60"))
        assertEquals("1080×1920 @ 60 Hz", DisplayModes.summary("1080x1920@60"))
        assertEquals(1088, DisplayModes.effectiveWidth("1080x1920@60"))
        assertEquals(1920, DisplayModes.effectiveWidth("1920x1080@60"))
        assertEquals(800, DisplayModes.effectiveWidth("800x600@60"))
    }
}
