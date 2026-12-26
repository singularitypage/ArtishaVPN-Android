package com.artisha.vpn.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.artisha.vpn.core.AppSettings
import com.artisha.vpn.core.AppState
import com.artisha.vpn.core.Profile
import com.artisha.vpn.core.Subscription
import com.artisha.vpn.core.ThemeMode
import com.artisha.vpn.core.VpnSnapshot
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
class HomeSubscriptionsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun profile(id: String, subscriptionId: String, name: String, server: String) =
        Profile(id, name, "vless", server, 443, "{}", subscriptionId)

    private fun subscription(id: String, title: String, profiles: List<Profile>, isLocal: Boolean = false, url: String? = null) =
        Subscription(
            id = id,
            title = title,
            url = url ?: if (isLocal) null else "https://example.invalid/$id",
            updatedAt = 1L,
            profiles = profiles,
            isLocal = isLocal,
        )

    @Composable
    private fun HomeUnderTest(state: AppState, onSelectProfile: (Profile) -> Unit = {}) {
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
                onSelectProfile = onSelectProfile,
            )
        }
    }

    @Test
    fun groupsAreExpandedByDefaultAndCollapseIndependentlyWithoutChangingSelection() {
        val alpha1 = profile("alpha-1", "sub-alpha", "Альфа-1", "alpha.example")
        val alpha2 = profile("alpha-2", "sub-alpha", "Альфа-2", "alpha2.example")
        val beta1 = profile("beta-1", "sub-beta", "Бета-1", "beta.example")
        val state = AppState(
            subscriptions = listOf(
                subscription("sub-alpha", "Основная подписка", listOf(alpha1, alpha2)),
                subscription("sub-beta", "Резервная подписка", listOf(beta1)),
            ),
            settings = AppSettings(selectedProfileId = alpha1.id),
            loaded = true,
        )
        var selectedCalls = 0
        composeRule.setContent { HomeUnderTest(state, onSelectProfile = { selectedCalls++ }) }

        composeRule.onNodeWithText("СЕРВЕРЫ ПОДКЛЮЧЕНИЯ · 3").assertExists()
        composeRule.onNodeWithText("Авто · лучший сервер").assertExists()
        composeRule.onNodeWithTag("home-subscription-sub-alpha")
            .assertExists()
            .assertTextContains("Основная подписка")
            .assertTextContains("2 профиля")
            .assertTextContains("Выбран: Альфа-1")
        composeRule.onNodeWithTag("home-subscription-sub-beta")
            .assertExists()
            .assertTextContains("Резервная подписка")
            .assertTextContains("1 профиль")
            .assertTextContains("Сервер: beta.example")
        composeRule.onNodeWithText("Альфа-1").assertExists()
        composeRule.onNodeWithText("Альфа-2").assertExists()
        composeRule.onNodeWithText("Бета-1").assertExists()
        composeRule.onNodeWithContentDescription("Свернуть подписку «Основная подписка»").assertExists()

        composeRule.onNodeWithTag("home-subscription-sub-alpha").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Альфа-1").assertDoesNotExist()
        composeRule.onNodeWithText("Альфа-2").assertDoesNotExist()
        composeRule.onNodeWithText("Бета-1").assertExists()
        composeRule.onNodeWithText("Авто · лучший сервер").assertExists()
        composeRule.onNodeWithTag("home-subscription-sub-alpha")
            .assertTextContains("Основная подписка")
            .assertTextContains("Выбран: Альфа-1")
        composeRule.onNodeWithContentDescription("Развернуть подписку «Основная подписка»").assertExists()
        assertEquals("Collapsing a group must not select a server", 0, selectedCalls)

        composeRule.onNodeWithTag("home-subscription-sub-beta").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Бета-1").assertDoesNotExist()
        assertEquals(0, selectedCalls)

        composeRule.onNodeWithTag("home-subscription-sub-alpha").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Альфа-1").assertExists()
        composeRule.onNodeWithText("Альфа-2").assertExists()
        composeRule.onNodeWithText("Бета-1").assertDoesNotExist()
        composeRule.onNodeWithText("Авто · лучший сервер").assertExists()
        composeRule.onNodeWithTag("home-subscription-sub-alpha").assertTextContains("Выбран: Альфа-1")
        assertEquals(0, selectedCalls)

        composeRule.onNodeWithText("Альфа-2").performScrollTo().performClick()
        assertEquals(1, selectedCalls)
    }

    @Test
    fun untitledAndEmptySubscriptionsGetReadableHeadersAndAnEmptyHint() {
        val remoteProfile = profile("r-1", "sub-remote", "Удалённый сервер", "remote.example")
        val localProfile = profile("l-1", "sub-local", "Локальный сервер", "local.example")
        val state = AppState(
            subscriptions = listOf(
                subscription("sub-remote", "   ", listOf(remoteProfile)),
                subscription("sub-local", "", listOf(localProfile), isLocal = true),
                subscription("sub-empty", "Пустая подписка", emptyList()),
            ),
            settings = AppSettings(selectedProfileId = remoteProfile.id),
            loaded = true,
        )
        composeRule.setContent { HomeUnderTest(state) }

        composeRule.onNodeWithTag("home-subscription-sub-remote")
            .assertTextContains("Подписка")
            .assertTextContains("1 профиль")
            .assertTextContains("Выбран: Удалённый сервер")
        composeRule.onNodeWithTag("home-subscription-sub-local")
            .assertTextContains("Локальные профили")
            .assertTextContains("1 профиль")
            .assertTextContains("Сервер: local.example")
        composeRule.onNodeWithTag("home-subscription-sub-empty")
            .assertTextContains("Пустая подписка")
            .assertTextContains("0 профилей")
            .assertTextContains("Нет профилей")
        composeRule.onNodeWithText("В этой подписке пока нет профилей").assertExists()
        composeRule.onNodeWithText("Авто · лучший сервер").assertExists()

        composeRule.onNodeWithTag("home-subscription-sub-empty").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("В этой подписке пока нет профилей").assertDoesNotExist()
        composeRule.onNodeWithTag("home-subscription-sub-empty").assertExists()
        composeRule.onNodeWithText("Авто · лучший сервер").assertExists()

        composeRule.onNodeWithTag("home-subscription-sub-empty").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("В этой подписке пока нет профилей").assertExists()
    }

    @Test
    fun collapsedGroupStaysCollapsedAfterSaveableStateRestoration() {
        val alpha = profile("alpha-1", "sub-alpha", "Альфа-1", "alpha.example")
        val beta = profile("beta-1", "sub-beta", "Бета-1", "beta.example")
        val state = AppState(
            subscriptions = listOf(
                subscription("sub-alpha", "Основная подписка", listOf(alpha)),
                subscription("sub-beta", "Резервная подписка", listOf(beta)),
            ),
            settings = AppSettings(selectedProfileId = alpha.id),
            loaded = true,
        )
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { HomeUnderTest(state) }

        composeRule.onNodeWithTag("home-subscription-sub-alpha").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Альфа-1").assertDoesNotExist()

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Альфа-1").assertDoesNotExist()
        composeRule.onNodeWithText("Бета-1").assertExists()
        composeRule.onNodeWithText("Авто · лучший сервер").assertExists()
        composeRule.onNodeWithTag("home-subscription-sub-alpha").assertTextContains("Выбран: Альфа-1")
    }
}
