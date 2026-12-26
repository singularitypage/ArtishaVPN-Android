package com.artisha.vpn.core

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Verifies that palette settings really reach SharedPreferences and reload from disk. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PaletteRepositoryPersistenceTest {
    @Test
    fun updateSettingsPersistsPaletteAndFreshRepositoryReloadsIt() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = AppRepository.get(context)
        assertFalse(repository.currentSettings().paletteEnabled)
        repository.updateSettings {
            it.copy(paletteEnabled = true, accentColor = "#FF6FB5", backgroundColor = "#1A1024")
        }
        val persisted = context.getSharedPreferences("artisha_private_prefs", Context.MODE_PRIVATE)
            .getString("settings_v1", null)
        val json = JSONObject(persisted!!)
        assertTrue(json.getBoolean("paletteEnabled"))
        assertEquals("#FF6FB5", json.getString("accentColor"))
        assertEquals("#1A1024", json.getString("backgroundColor"))

        // Drop the in-memory singleton and let AppRepository load settings from disk again.
        val instance = AppRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }
        instance.set(null, null)
        val reloaded = AppRepository.get(context)
        val settings = reloaded.currentSettings()
        assertTrue(settings.paletteEnabled)
        assertEquals("#FF6FB5", settings.accentColor)
        assertEquals("#1A1024", settings.backgroundColor)

        reloaded.updateSettings {
            it.copy(paletteEnabled = false, accentColor = AppPalette.DEFAULT_ACCENT, backgroundColor = AppPalette.DEFAULT_BACKGROUND)
        }
        instance.set(null, null)
        val resetReload = AppRepository.get(context).currentSettings()
        assertFalse(resetReload.paletteEnabled)
        assertEquals(AppPalette.DEFAULT_ACCENT, resetReload.accentColor)
        assertEquals(AppPalette.DEFAULT_BACKGROUND, resetReload.backgroundColor)
    }
}
