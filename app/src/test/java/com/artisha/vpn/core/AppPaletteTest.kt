package com.artisha.vpn.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPaletteTest {
    @Test
    fun presetsAndDefaultsMatchDesktop() {
        assertEquals("#2D9BFF", AppPalette.DEFAULT_ACCENT)
        assertEquals("#0B1D2F", AppPalette.DEFAULT_BACKGROUND)
        assertEquals(
            listOf("#2D9BFF", "#61D8FF", "#7C83FF", "#B172FF", "#FF6FB5", "#FF6A78", "#FF9A4D", "#FFD24A", "#4ADE80", "#2ED9B4", "#F0F7FF", "#FFB54D"),
            AppPalette.ACCENT_PRESETS,
        )
        assertEquals(
            listOf("#0B1D2F", "#06111F", "#0D1A16", "#1A1024", "#0D1B2A", "#2A1720", "#F7F9FC", "#EEF4FB", "#F8F1E7", "#0A0A0A"),
            AppPalette.BACKGROUND_PRESETS,
        )
        assertEquals(12, AppPalette.ACCENT_PRESETS.size)
        assertEquals(10, AppPalette.BACKGROUND_PRESETS.size)
        assertTrue((AppPalette.ACCENT_PRESETS + AppPalette.BACKGROUND_PRESETS).all { AppPalette.parseHexColor(it) != null })
    }

    @Test
    fun parsesAnySixDigitHexAndRejectsInvalidInput() {
        assertEquals(0x2D9BFF, AppPalette.parseHexColor("#2D9BFF"))
        assertEquals(0x2D9BFF, AppPalette.parseHexColor("#2d9bff"))
        assertEquals(0x2D9BFF, AppPalette.parseHexColor("2D9BFF"))
        assertEquals(0x000000, AppPalette.parseHexColor("  #000000  "))
        assertEquals(0xFFFFFF, AppPalette.parseHexColor("#ffffff"))
        assertEquals(0xFFFFFF, AppPalette.parseHexColor("#FFFFFF"))
        assertEquals(0x123456, AppPalette.parseHexColor("#123456"))
        for (bad in listOf(null, "", "   ", "#", "#1", "#12", "#12345", "#1234567", "#GGGGGG", "#12345G", "red", "0x2D9BFF", "#2D 9BFF", "##2D9BFF")) {
            assertNull("must reject '$bad'", AppPalette.parseHexColor(bad))
        }
    }

    @Test
    fun normalizeReturnsUppercaseHexOrFallback() {
        assertEquals("#2D9BFF", AppPalette.normalizeHexColor("2d9bff", "#000000"))
        assertEquals("#FF6FB5", AppPalette.normalizeHexColor(" #ff6fb5 ", "#000000"))
        assertEquals("#000000", AppPalette.normalizeHexColor("not-a-color", "#000000"))
        assertEquals("#000000", AppPalette.normalizeHexColor("", "#000000"))
        assertEquals("#000000", AppPalette.normalizeHexColor(null, "#000000"))
    }

    @Test
    fun emptyOrInvalidColorsFallBack() {
        assertNull(AppPalette.derive("", "#0B1D2F"))
        assertNull(AppPalette.derive("#2D9BFF", ""))
        assertNull(AppPalette.derive(null, null))
        assertNull(AppPalette.derive("nope", "#0B1D2F"))
        assertNull(AppPalette.derive("#2D9BFF", "#12345"))
        assertNull(AppPalette.derive(" #12GG34 ", "#0B1D2F"))
        assertNull(AppPalette.derive("#2D9BFF", "#0B1D2F #0B1D2F"))
        assertNotNull(AppPalette.derive("2d9bff", "0b1d2f"))
    }

    @Test
    fun desktopBackgroundsChooseTheCorrectDirection() {
        val lightOnes = setOf("#F7F9FC", "#EEF4FB", "#F8F1E7")
        for (background in AppPalette.BACKGROUND_PRESETS) {
            val derived = AppPalette.derive("#2D9BFF", background)!!
            assertEquals("direction for $background", background !in lightOnes, derived.isDark)
            if (derived.isDark) {
                assertTrue(AppPalette.relativeLuminance(derived.textPrimary) > 0.7f)
            } else {
                assertTrue(AppPalette.relativeLuminance(derived.textPrimary) < 0.1f)
            }
        }
    }

    @Test
    fun derivesSurfacesOutlinesAndTextFromBackgroundAndAccent() {
        val dark = AppPalette.derive("#2D9BFF", "#0B1D2F")!!
        assertTrue(dark.isDark)
        assertEquals(0xFF0B1D2F.toInt(), dark.background)
        assertEquals(0xFF2D9BFF.toInt(), dark.accent)
        assertEquals(0xFFF0F7FF.toInt(), dark.textPrimary)
        assertTrue(dark.surface != dark.background)
        assertTrue(AppPalette.contrastRatio(dark.surfaceHigh, dark.background) > AppPalette.contrastRatio(dark.surface, dark.background))
        assertTrue(AppPalette.contrastRatio(dark.outline, dark.background) > 1.3f)
        assertEquals(dark.surfaceElevated, dark.heroStart)
        assertEquals(dark.surface, dark.heroEnd)
        assertTrue(AppPalette.relativeLuminance(dark.accentSecondary) > AppPalette.relativeLuminance(dark.accent))

        val light = AppPalette.derive("#2D9BFF", "#F7F9FC")!!
        assertFalse(light.isDark)
        assertEquals(0xFFF7F9FC.toInt(), light.background)
        assertTrue(AppPalette.relativeLuminance(light.surface) >= AppPalette.relativeLuminance(light.background))
        assertTrue(AppPalette.relativeLuminance(light.textPrimary) < 0.1f)
        // Same background, different accent: derived accent-dependent tokens change.
        val pink = AppPalette.derive("#FF6FB5", "#0B1D2F")!!
        assertEquals(dark.background, pink.background)
        assertTrue(dark.accentSoft != pink.accentSoft)
        assertTrue(dark.outline != pink.outline)
        assertTrue(dark.accentSecondary != pink.accentSecondary)
    }

    @Test
    fun allDesktopPresetCombinationsStayReadable() {
        var combinations = 0
        for (accent in AppPalette.ACCENT_PRESETS) {
            for (background in AppPalette.BACKGROUND_PRESETS) {
                val p = AppPalette.derive(accent, background)
                assertNotNull(p)
                p!!
                combinations++
                assertEquals(0xFF000000.toInt() or AppPalette.parseHexColor(accent)!!, p.accent)
                assertEquals(0xFF000000.toInt() or AppPalette.parseHexColor(background)!!, p.background)
                val surfaces = listOf(p.background, p.surface, p.surfaceElevated, p.surfaceHigh)
                for (surface in surfaces) {
                    assertContrast("$accent/$background textPrimary", p.textPrimary, surface, 4.4f)
                    assertContrast("$accent/$background textSecondary", p.textSecondary, surface, 4.4f)
                    assertContrast("$accent/$background textTertiary", p.textTertiary, surface, 2.9f)
                    assertContrast("$accent/$background connected", p.connected, surface, 4.4f)
                    assertContrast("$accent/$background warning", p.warning, surface, 4.4f)
                    assertContrast("$accent/$background danger", p.danger, surface, 4.4f)
                    assertContrast("$accent/$background info", p.info, surface, 4.4f)
                }
                assertContrast("$accent/$background connectedSoft", p.connected, p.connectedSoft, 4.4f)
                assertContrast("$accent/$background dangerSoft", p.danger, p.dangerSoft, 4.4f)
                assertContrast("$accent/$background infoSoft", p.info, p.infoSoft, 4.4f)
                assertContrast("$accent/$background onAccent/accent", p.onAccent, p.accent, 3.0f)
            }
        }
        assertEquals(120, combinations)
    }

    @Test
    fun anyValidRgbCombinationProducesAUsablePalette() {
        val channels = intArrayOf(0x00, 0x33, 0x66, 0x99, 0xCC, 0xFF)
        val accents = listOf("#2D9BFF", "#FFD24A", "#FF6A78", "#2ED9B4", "#000000", "#FFFFFF", "#808080")
        var checked = 0
        for (r in channels) {
            for (g in channels) {
                for (b in channels) {
                    val backgroundRgb = (r shl 16) or (g shl 8) or b
                    val background = AppPalette.toHexColor(backgroundRgb)
                    for (accent in accents) {
                        val p = AppPalette.derive(accent, background) ?: throw AssertionError("failed for $accent/$background")
                        checked++
                        assertEquals("background $background", 0xFF000000.toInt() or backgroundRgb, p.background)
                        assertEquals("accent $accent", 0xFF000000.toInt() or AppPalette.parseHexColor(accent)!!, p.accent)
                        for (token in listOf(
                            p.background, p.surface, p.surfaceElevated, p.surfaceHigh, p.outline, p.outlineSoft,
                            p.textPrimary, p.textSecondary, p.textTertiary, p.accent, p.accentSecondary, p.accentDeep,
                            p.accentSoft, p.connected, p.connectedSoft, p.warning, p.danger, p.dangerSoft, p.info,
                            p.infoSoft, p.heroStart, p.heroEnd, p.navBar, p.onAccent,
                        )) {
                            assertEquals("opaque token for $accent/$background", 0xFF, (token ushr 24) and 0xFF)
                        }
                        assertTrue("scrim alpha for $accent/$background", ((p.scrim ushr 24) and 0xFF) in 1..254)
                        // Pure black/white backgrounds cannot be moved further toward their direction.
                        val bgLum = AppPalette.relativeLuminance(p.background)
                        assertTrue("surface differs for $background", p.surface != p.background || bgLum < 0.002f || bgLum > 0.998f)
                        assertContrast("$accent/$background textPrimary", p.textPrimary, p.background, 4.4f)
                        assertContrast("$accent/$background textSecondary", p.textSecondary, p.background, 4.4f)
                        assertContrast("$accent/$background textTertiary", p.textTertiary, p.background, 2.9f)
                        assertContrast("$accent/$background connected", p.connected, p.background, 4.4f)
                        assertContrast("$accent/$background warning", p.warning, p.background, 4.4f)
                        assertContrast("$accent/$background danger", p.danger, p.background, 4.4f)
                        assertContrast("$accent/$background info", p.info, p.background, 4.4f)
                    }
                }
            }
        }
        assertEquals(216 * accents.size, checked)
    }

    @Test
    fun onAccentUsesDarkInkForLightAccentsAndWhiteForDarkOnes() {
        assertEquals(0xFF03101C.toInt(), AppPalette.derive("#FFD24A", "#0B1D2F")!!.onAccent)
        assertEquals(0xFF03101C.toInt(), AppPalette.derive("#F0F7FF", "#0A0A0A")!!.onAccent)
        assertEquals(0xFFFFFFFF.toInt(), AppPalette.derive("#000000", "#F7F9FC")!!.onAccent)
        assertEquals(0xFFFFFFFF.toInt(), AppPalette.derive("#0000FF", "#0B1D2F")!!.onAccent)
    }

    private fun assertContrast(label: String, foreground: Int, background: Int, minimum: Float) {
        val ratio = AppPalette.contrastRatio(foreground, background)
        assertTrue("$label contrast ${"%.2f".format(ratio)} < $minimum", ratio >= minimum)
    }
}
