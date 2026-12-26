package com.artisha.vpn.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Features16Test {
    private val sourceId = "sub-features16"

    private fun profile(name: String, port: Int): Profile =
        SubscriptionParser.parseText(
            "vless://11111111-1111-4111-8111-111111111111@vpn.example.org:$port?encryption=none&security=reality&sni=example.com&fp=chrome&pbk=AQIDBAUGBwgJCgsMDQ4PEBESExQVFhcYGRobHB0eHyA&sid=ab12&type=tcp#$name",
            sourceId,
        ).single()

    @Test
    fun autoSelectUsesTheUrltestGroupAsSelectorDefault() {
        val first = profile("Sweden", 9443)
        val second = profile("Finland", 443)
        val rules = File("src/main/assets/rules")
        val manual = JSONObject(ConfigBuilder.build(first, listOf(first, second), AppSettings(), rules))
        val auto = JSONObject(ConfigBuilder.build(first, listOf(first, second), AppSettings(autoSelectServer = true), rules))
        assertEquals(first.id, manual.getJSONArray("outbounds").getJSONObject(0).getString("default"))
        assertEquals(ConfigBuilder.AUTO_TAG, auto.getJSONArray("outbounds").getJSONObject(0).getString("default"))
        // Both profiles stay available for an immediate manual override.
        val selectorMembers = auto.getJSONArray("outbounds").getJSONObject(0).getJSONArray("outbounds")
        assertTrue((0 until selectorMembers.length()).any { selectorMembers.getString(it) == second.id })
        val autoGroup = (0 until auto.getJSONArray("outbounds").length())
            .map { auto.getJSONArray("outbounds").getJSONObject(it) }
            .first { it.optString("tag") == ConfigBuilder.AUTO_TAG }
        assertEquals("3m", autoGroup.getString("interval"))
        File("build/test-configs").apply { mkdirs() }.resolve("auto-select.json").writeText(auto.toString(2))
    }

    @Test
    fun parsesSubscriptionQuotaHeadersAndFallsBackTo24Hours() {
        val meta = SubscriptionParser.parseRemoteMetadata(
            "upload=100; download=250; total=1000; expire=1769999999",
            "6",
        )
        assertEquals(350L, meta.usedBytes)
        assertEquals(1000L, meta.totalBytes)
        assertEquals(1_769_999_999_000L, meta.expiresAt)
        assertEquals(6, meta.updateIntervalHours)
        val fallback = SubscriptionParser.parseRemoteMetadata(null, null)
        assertEquals(0L, fallback.usedBytes)
        assertEquals(0L, fallback.totalBytes)
        assertEquals(0L, fallback.expiresAt)
        assertEquals(24, fallback.updateIntervalHours)
        assertEquals(24, SubscriptionParser.parseRemoteMetadata("upload=1; upload=2; total=10", "0.0").updateIntervalHours)
    }

    @Test
    fun newSettingsAreOptInAndDoNotBreakExistingDefault() {
        val defaults = AppSettings()
        assertFalse(defaults.autoSelectServer)
        assertFalse(defaults.killSwitch)
        val subscribed = Subscription("sub", "Test", "https://example.invalid/sub", 1L, emptyList())
        assertEquals(0L, subscribed.usedBytes)
        assertEquals(0L, subscribed.totalBytes)
        assertEquals(0L, subscribed.expiresAt)
        assertEquals(0, subscribed.updateIntervalHours)
        assertEquals(SubscriptionRemoteMeta(updateIntervalHours = 0), ParsedSubscription("x", null, emptyList(), true).remote)
    }

    @Test
    fun byteRateLabelUsesBytesPerSecond() {
        assertEquals("0 Б/с", formatByteRate(0))
        assertTrue(formatByteRate(1024).endsWith("/с"))
    }
}
