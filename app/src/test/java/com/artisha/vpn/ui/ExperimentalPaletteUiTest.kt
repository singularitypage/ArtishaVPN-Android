package com.artisha.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.artisha.vpn.core.AppPalette
import com.artisha.vpn.core.AppSettings
import com.artisha.vpn.core.AppState
import com.artisha.vpn.core.ThemeMode
import com.artisha.vpn.core.VpnSnapshot
import com.artisha.vpn.ui.theme.Artisha
import com.artisha.vpn.ui.theme.ArtishaTheme
import com.artisha.vpn.updates.UpdateUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class ExperimentalPaletteUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun paletteState(enabled: Boolean, accent: String = "#2D9BFF", background: String = "#0B1D2F"): AppState =
        AppState(
            settings = AppSettings(paletteEnabled = enabled, accentColor = accent, backgroundColor = background),
            loaded = true,
        )

    @Composable
    private fun PaletteMoreScreen(
        state: AppState,
        onPaletteEnabledChange: (Boolean) -> Unit = {},
        onAccentColorChange: (String) -> Unit = {},
        onBackgroundColorChange: (String) -> Unit = {},
        onPaletteReset: () -> Unit = {},
    ) {
        val settings = state.settings
        ArtishaTheme(
            themeMode = ThemeMode.DARK,
            newYearTheme = false,
            paletteEnabled = settings.paletteEnabled,
            accentColor = settings.accentColor,
            backgroundColor = settings.backgroundColor,
        ) {
            Box(Modifier.fillMaxSize().background(Artisha.colors.background)) {
                MoreScreen(
                    state = state,
                    vpn = VpnSnapshot(),
                    logCount = 0,
                    onOpenLocations = {},
                    onAutoConnectChange = {},
                    onThemeChange = {},
                    onPaletteEnabledChange = onPaletteEnabledChange,
                    onAccentColorChange = onAccentColorChange,
                    onBackgroundColorChange = onBackgroundColorChange,
                    onPaletteReset = onPaletteReset,
                    onOpenLogs = {},
                    onOpenAbout = {},
                    onOpenVpnSettings = {},
                    onCheckIp = {},
                    updateState = UpdateUiState(),
                    onOpenUpdates = {},
                    onOpenTelegram = {},
                    onOpenEmail = {},
                    onOpenWebsite = {},
                )
            }
        }
    }

    @Test
    fun paletteIsOffByDefaultAndToggleEnablesIt() {
        var toggled: Boolean? = null
        composeRule.setContent {
            PaletteMoreScreen(paletteState(enabled = false), onPaletteEnabledChange = { toggled = it })
        }
        composeRule.onNodeWithText("ЭКСПЕРИМЕНТАЛЬНО").assertExists()
        composeRule.onNodeWithText("Цветовая палитра").performScrollTo()
        composeRule.onNodeWithContentDescription("Акцент #FF6FB5").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Фон #F7F9FC").assertDoesNotExist()
        composeRule.onNodeWithText("Цветовая палитра").performClick()
        assertEquals(true, toggled)
    }

    @Test
    fun swatchesHexFieldsAndResetInvokeCallbacks() {
        var accent = ""
        var background = ""
        var resets = 0
        composeRule.setContent {
            PaletteMoreScreen(
                paletteState(enabled = true),
                onAccentColorChange = { accent = it },
                onBackgroundColorChange = { background = it },
                onPaletteReset = { resets++ },
            )
        }
        composeRule.onNodeWithContentDescription("Акцент #FF6FB5").performScrollTo().performClick()
        assertEquals("#FF6FB5", accent)
        composeRule.onNodeWithContentDescription("Фон #F7F9FC").performScrollTo().performClick()
        assertEquals("#F7F9FC", background)
        composeRule.onNodeWithTag("palette-accent-hex").performScrollTo().performTextReplacement("#123456")
        assertEquals("#123456", accent)
        composeRule.onNodeWithTag("palette-background-hex").performScrollTo().performTextReplacement("#12345")
        assertEquals("invalid hex must not be applied", "#F7F9FC", background)
        composeRule.onNodeWithText("Формат #RRGGBB").assertExists()
        composeRule.onNodeWithText("Сбросить").performScrollTo().performClick()
        assertEquals(1, resets)
    }

    @Test
    fun resetDisablesPaletteAndRestoresDefaultColors() {
        var latest = paletteState(enabled = true, accent = "#FF6FB5", background = "#F7F9FC")
        composeRule.setContent {
            var state by remember { mutableStateOf(paletteState(enabled = true, accent = "#FF6FB5", background = "#F7F9FC")) }
            latest = state
            PaletteMoreScreen(
                state,
                onPaletteReset = {
                    state = state.copy(
                        settings = state.settings.copy(
                            paletteEnabled = false,
                            accentColor = AppPalette.DEFAULT_ACCENT,
                            backgroundColor = AppPalette.DEFAULT_BACKGROUND,
                        ),
                    )
                },
            )
        }
        composeRule.onNodeWithText("Сбросить").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(latest.settings.paletteEnabled)
        assertEquals(AppPalette.DEFAULT_ACCENT, latest.settings.accentColor)
        assertEquals(AppPalette.DEFAULT_BACKGROUND, latest.settings.backgroundColor)
        composeRule.onNodeWithContentDescription("Акцент #FF6FB5").assertDoesNotExist()
    }
}
