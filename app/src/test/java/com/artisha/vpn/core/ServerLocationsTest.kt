package com.artisha.vpn.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerLocationsTest {
    private fun profile(name: String, server: String = "vpn.example.org", type: String = "vless"): Profile =
        Profile("id-${name.hashCode()}", name, type, server, 443, "{}", "sub-test")

    @Test
    fun resolvesSwedenAndFinlandFromNamesAndEmoji() {
        val sweden = profile("Швеция · Стокгольм")
        assertEquals("SE", sweden.serverLocation?.countryCode)
        assertEquals("Швеция · Стокгольм", sweden.serverLocation?.label)

        val finland = profile("Финляндия")
        assertEquals("FI", finland.serverLocation?.countryCode)
        assertEquals("Финляндия · Хельсинки", finland.serverLocation?.label)

        assertEquals("FI Хельсинки", profile("FINLAND Helsinki").serverLocation?.let { "${it.countryCode} ${it.cityRu}" })
        assertEquals("FI", profile("🇫🇮 Быстрый узел").serverLocation?.countryCode)
        assertEquals("Финляндия · Тампере", profile("Tampere exit").serverLocation?.label)
        assertEquals("Швеция · Гётеборг", profile("Gothenburg #2").serverLocation?.label)
    }

    @Test
    fun resolvesFromHostnameTldAndArtishaHost() {
        val byTld = profile("Протокол VLESS v1", "node.example.fi")
        assertEquals("FI", byTld.serverLocation?.countryCode)
        assertEquals("Финляндия · Хельсинки", byTld.serverLocation?.label)
        assertEquals("DE", profile("Node 01", "de.vpn.example.org").serverLocation?.countryCode)
        assertEquals("GB", profile("Exit node", "edge.example.uk").serverLocation?.countryCode)

        // Default Artisha Connect profiles have abstract names; their known host still means Stockholm.
        val artisha = profile("Протокол VLESS v1", "artishavpn.hopto.org")
        assertEquals("SE", artisha.serverLocation?.countryCode)
        assertEquals("Швеция · Стокгольм", artisha.serverLocation?.label)
    }

    @Test
    fun resolvesCitiesAndLeavesUnknownProfilesWithoutLocation() {
        assertEquals("Германия · Берлин", profile("Германия · Берлин").serverLocation?.label)
        assertEquals("Нидерланды · Амстердам", profile("Netherlands").serverLocation?.label)
        assertEquals("США · Нью-Йорк", profile("USA New York").serverLocation?.label)
        assertEquals("Турция · Стамбул", profile("Турция Стамбул").serverLocation?.label)
        assertEquals("Япония · Токио", profile("Tokyo 01").serverLocation?.label)
        assertEquals("Финляндия · Хельсинки", profile("Хельсинки-2").serverLocation?.label)

        assertNull(profile("Протокол VLESS v1", "vpn.example.org").serverLocation)
        assertNull(profile("My custom server", "203.0.113.7").serverLocation)
        // A short alias must only match as a whole word, never inside another word.
        assertNull(profile("Приморье-1").serverLocation)
    }
}
