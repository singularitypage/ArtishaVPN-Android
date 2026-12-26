package com.artisha.vpn.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteSettingsTest {
    @Test
    fun paletteDefaultsAreOptInAndMatchDesktopPreset() {
        val defaults = AppSettings()
        assertFalse(defaults.paletteEnabled)
        assertEquals("#2D9BFF", defaults.accentColor)
        assertEquals("#0B1D2F", defaults.backgroundColor)
    }

    @Test
    fun paletteSettingsSurviveEncodeDecodeRoundTrip() {
        val settings = AppSettings(
            selectedProfileId = "p1",
            themeMode = ThemeMode.LIGHT,
            newYearTheme = false,
            paletteEnabled = true,
            accentColor = "#FF6FB5",
            backgroundColor = "#EEF4FB",
        )
        val encoded = encodeSettings(settings)
        val json = JSONObject(encoded)
        assertTrue(json.getBoolean("paletteEnabled"))
        assertEquals("#FF6FB5", json.getString("accentColor"))
        assertEquals("#EEF4FB", json.getString("backgroundColor"))
        assertEquals(settings, decodeSettings(encoded))
    }

    @Test
    fun legacySettingsWithoutPaletteFieldsDecodeToDefaults() {
        // Persisted settings / backups written before the palette feature have no palette keys.
        val legacy = JSONObject(encodeSettings(AppSettings(themeMode = ThemeMode.DARK)))
            .apply {
                remove("paletteEnabled")
                remove("accentColor")
                remove("backgroundColor")
            }
            .toString()
        val decoded = decodeSettings(legacy)
        assertFalse(decoded.paletteEnabled)
        assertEquals("#2D9BFF", decoded.accentColor)
        assertEquals("#0B1D2F", decoded.backgroundColor)
        assertEquals(ThemeMode.DARK, decoded.themeMode)
    }

    @Test
    fun invalidOrMissingStoredColorsFallBackToDefaults() {
        val bad = JSONObject(encodeSettings(AppSettings()))
            .put("paletteEnabled", true)
            .put("accentColor", "#GGGGGG")
            .put("backgroundColor", "   ")
            .toString()
        val decoded = decodeSettings(bad)
        assertTrue(decoded.paletteEnabled)
        assertEquals("#2D9BFF", decoded.accentColor)
        assertEquals("#0B1D2F", decoded.backgroundColor)

        val lowercase = JSONObject(encodeSettings(AppSettings())).put("accentColor", " #ff6fb5 ").toString()
        assertEquals("#FF6FB5", decodeSettings(lowercase).accentColor)
    }

    @Test
    fun emptyAndBrokenJsonReturnSafeDefaults() {
        assertEquals(AppSettings(), decodeSettings(null))
        assertEquals(AppSettings(), decodeSettings(""))
        assertEquals(AppSettings(), decodeSettings("   "))
    }
}
