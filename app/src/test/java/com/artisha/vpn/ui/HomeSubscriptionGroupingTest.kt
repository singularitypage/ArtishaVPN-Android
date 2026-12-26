package com.artisha.vpn.ui

import com.artisha.vpn.core.Profile
import com.artisha.vpn.core.Subscription
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeSubscriptionGroupingTest {
    private fun profile(
        id: String,
        subscriptionId: String,
        name: String = "Сервер $id",
        server: String = "$id.example",
    ) = Profile(id, name, "vless", server, 443, "{}", subscriptionId)

    private fun subscription(
        id: String,
        title: String,
        profiles: List<Profile>,
        isLocal: Boolean = false,
    ) = Subscription(
        id = id,
        title = title,
        url = if (isLocal) null else "https://example.invalid/$id",
        updatedAt = 1L,
        profiles = profiles,
        isLocal = isLocal,
    )

    @Test
    fun groupsPreserveSubscriptionOrderTitlesAndProfiles() {
        val first = subscription("first", "  Первая  ", listOf(profile("a", "first"), profile("b", "first")))
        val second = subscription("second", "Вторая", listOf(profile("c", "second")))

        val groups = homeSubscriptionGroups(listOf(first, second))

        assertEquals(listOf("first", "second"), groups.map { it.key })
        assertEquals(listOf("Первая", "Вторая"), groups.map { it.title })
        assertEquals(listOf("a", "b"), groups[0].profiles.map { it.id })
        assertEquals(3, groups.sumOf { it.profiles.size })
    }

    @Test
    fun untitledRemoteAndLocalSubscriptionsUseReadableFallbacks() {
        val remote = subscription("remote", "   ", listOf(profile("a", "remote")))
        val local = subscription("local", "", listOf(profile("b", "local")), isLocal = true)
        val namedLocal = subscription("named-local", "Мои ключи", listOf(profile("c", "named-local")), isLocal = true)

        val groups = homeSubscriptionGroups(listOf(remote, local, namedLocal))

        assertEquals("Подписка", groups[0].title)
        assertEquals("Локальные профили", groups[1].title)
        assertEquals("Мои ключи", groups[2].title)
    }

    @Test
    fun orphanProfilesFallBackToALocalGroupInsteadOfDisappearing() {
        val orphan = profile("orphan", "missing")

        val groups = homeSubscriptionGroups(emptyList(), listOf(orphan))

        assertEquals(1, groups.size)
        assertEquals("Локальные профили", groups.single().title)
        assertEquals(listOf("orphan"), groups.single().profiles.map { it.id })
        assertEquals(emptyList<HomeSubscriptionGroup>(), homeSubscriptionGroups(emptyList(), emptyList()))
    }

    @Test
    fun summaryHandlesEmptySelectedAutoAndServerFallbackStates() {
        val first = profile("a", "group", name = "Альфа", server = "a.example")
        val second = profile("b", "group", name = "Бета", server = "b.example")
        val group = HomeSubscriptionGroup("group", "Группа", listOf(first, second))

        assertEquals("Нет профилей", homeSubscriptionSummary(group.copy(profiles = emptyList()), null, autoSelected = false))
        assertEquals("Авто · лучший сервер", homeSubscriptionSummary(group, null, autoSelected = true))
        assertEquals("Выбран: Альфа", homeSubscriptionSummary(group, first, autoSelected = false))
        assertEquals("Сервер: a.example", homeSubscriptionSummary(group, profile("x", "other"), autoSelected = false))
        assertEquals(
            "Выберите сервер",
            homeSubscriptionSummary(
                group.copy(profiles = listOf(profile("z", "group", server = "  "))),
                selectedProfile = null,
                autoSelected = false,
            ),
        )
    }
}
