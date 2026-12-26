package com.artisha.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.artisha.vpn.BuildConfig
import com.artisha.vpn.core.AppSettings
import com.artisha.vpn.core.AppState
import com.artisha.vpn.core.Profile
import com.artisha.vpn.core.Subscription
import com.artisha.vpn.core.ThemeMode
import com.artisha.vpn.core.VpnSnapshot
import com.artisha.vpn.updates.UpdateApk
import com.artisha.vpn.updates.UpdateManifest
import com.artisha.vpn.updates.UpdatePhase
import com.artisha.vpn.updates.UpdateUiState
import com.artisha.vpn.ui.theme.Artisha
import com.artisha.vpn.ui.theme.ArtishaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class HomeUpdateUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val notes = "• Быстрое подключение к выбранному серверу\n• Исправлена работа фоновых обновлений"

    private fun offeredUpdate(notes: String? = this.notes): UpdateUiState {
        val apk = UpdateApk("arm64-v8a", "https://example.invalid/update.apk", "a".repeat(64), 29_030_000L)
        val manifest = UpdateManifest(
            versionName = "2.8.0",
            versionCode = BuildConfig.VERSION_CODE + 1,
            publishedAt = "2026-12-28T09:00:00Z",
            notes = notes,
            apks = mapOf(apk.abi to apk),
        )
        return UpdateUiState(
            phase = UpdatePhase.AVAILABLE,
            manifest = manifest,
            apk = apk,
            totalBytes = 29_030_000L,
            lastCheckedAt = 1L,
        )
    }

    private fun homeState(): AppState {
        val profile = Profile("p1", "Швеция", "vless", "se.example", 443, "{}", "sub-1")
        return AppState(
            subscriptions = listOf(
                Subscription("sub-1", "Основная подписка", "https://example.invalid/sub", 1L, listOf(profile)),
            ),
            settings = AppSettings(selectedProfileId = profile.id),
            loaded = true,
        )
    }

    @Composable
    private fun HomeWithUpdate(state: AppState, update: UpdateUiState, onOpenUpdates: () -> Unit) {
        ArtishaTheme(themeMode = ThemeMode.DARK, newYearTheme = false) {
            HomeScreen(
                state = state,
                vpn = VpnSnapshot(),
                elapsedSeconds = 0L,
                onPowerClick = {},
                onOpenLocations = {},
                onOpenImport = {},
                onOpenLogs = {},
                animateOrb = false,
                updateState = update,
                onOpenUpdates = onOpenUpdates,
            )
        }
    }

    @Test
    fun homeBannerShowsExactVersionWordingAndTapOpensUpdates() {
        var opened = 0
        composeRule.setContent { HomeWithUpdate(homeState(), offeredUpdate(), onOpenUpdates = { opened++ }) }

        val title = "Доступно обновление, версия клиента 2.8.0"
        composeRule.onNodeWithText(title).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(title).performClick()
        assertEquals(1, opened)
    }

    @Test
    fun emptyHomeStillSurfacesTheUpdateBanner() {
        var opened = 0
        composeRule.setContent { HomeWithUpdate(AppState(loaded = true), offeredUpdate(), onOpenUpdates = { opened++ }) }

        val title = "Доступно обновление, версия клиента 2.8.0"
        composeRule.onNodeWithText(title).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Ваш сервер.\nВаш VPN.").assertExists()
        composeRule.onNodeWithText(title).performClick()
        assertEquals(1, opened)
    }

    @Test
    fun updateSheetShowsReleaseNotesAndDownloadActionCallsDownloadOnly() {
        var downloads = 0
        var installs = 0
        var checks = 0
        composeRule.setContent {
            ArtishaTheme(themeMode = ThemeMode.DARK, newYearTheme = false) {
                Box(Modifier.fillMaxSize().background(Artisha.colors.background)) {
                    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                        UpdateSheet(
                            state = offeredUpdate(),
                            currentVersionName = BuildConfig.VERSION_NAME,
                            onDismiss = {},
                            onCheck = { checks++ },
                            onDownload = { downloads++ },
                            onInstall = { installs++ },
                            embedded = true,
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("Обновление Artisha Connect").assertExists()
        composeRule.onNodeWithText("ЧТО НОВОГО").assertExists()
        composeRule.onNodeWithText(notes).assertExists()
        composeRule.onNodeWithText("Скачать и установить").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, downloads)
        assertEquals(0, installs)
        assertEquals(0, checks)
    }

    @Test
    fun readyUpdateSheetUsesNotesFallbackAndKeepsSeparateInstallAction() {
        var downloads = 0
        var installs = 0
        val ready = offeredUpdate(notes = "   ").copy(
            phase = UpdatePhase.READY_TO_INSTALL,
            progress = 1f,
            downloadedBytes = 29_030_000L,
            totalBytes = 29_030_000L,
        )
        composeRule.setContent {
            ArtishaTheme(themeMode = ThemeMode.DARK, newYearTheme = false) {
                Box(Modifier.fillMaxSize().background(Artisha.colors.background)) {
                    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                        UpdateSheet(
                            state = ready,
                            currentVersionName = BuildConfig.VERSION_NAME,
                            onDismiss = {},
                            onCheck = {},
                            onDownload = { downloads++ },
                            onInstall = { installs++ },
                            embedded = true,
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("Улучшения стабильности и исправления ошибок.").assertExists()
        composeRule.onNodeWithText("Установить").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, installs)
        assertEquals(0, downloads)
    }
}
