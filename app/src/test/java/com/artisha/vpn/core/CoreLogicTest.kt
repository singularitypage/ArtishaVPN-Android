package com.artisha.vpn.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Base64

// Touch: AppSettings gained auto-list and kill-switch fields in 1.6.0.
class CoreLogicTest {
    private val sourceId = "sub-test000000001"

    private fun jsonOutbound(type: String, tag: String, port: Int, extra: JSONObject.() -> Unit = {}): JSONObject {
        return JSONObject().put("type", type).put("tag", tag).put("server", "vpn.example.org").put("server_port", port).apply(extra)
    }

    private fun realityVless(tag: String, port: Int): JSONObject = jsonOutbound("vless", tag, port) {
        put("uuid", "11111111-1111-4111-8111-111111111111")
        put("flow", "xtls-rprx-vision")
        put("tls", JSONObject().put("enabled", true).put("server_name", "example.com").put("utls", JSONObject().put("enabled", true).put("fingerprint", "firefox")).put("reality", JSONObject().put("enabled", true).put("public_key", "test-public-key").put("short_id", "ab12")))
    }

    private fun sampleSubscriptionJson(): String {
        val outbounds = JSONArray()
            .put(jsonOutbound("selector", "proxy", 0) { put("outbounds", JSONArray().put("auto")) })
            .put(jsonOutbound("urltest", "auto", 0) { put("outbounds", JSONArray().put("Протокол Hysteria2 v1")) })
            .put(jsonOutbound("direct", "direct", 0))
            .put(jsonOutbound("hysteria2", "Протокол Hysteria2 v1", 447) {
                put("password", "dummy-password")
                put("tls", JSONObject().put("enabled", true))
            })
            .put(jsonOutbound("tuic", "Протокол TUIC v1", 446) {
                put("uuid", "22222222-2222-4222-8222-222222222222")
                put("password", "dummy-password")
                put("tls", JSONObject().put("enabled", true))
            })
            .put(jsonOutbound("vless", "Протокол VLESS v2", 7443) {
                put("uuid", "11111111-1111-4111-8111-111111111111")
                put("flow", "xtls-rprx-vision")
                put("tls", JSONObject().put("enabled", true))
            })
            .put(realityVless("Протокол VLESS v1", 9443))
            .put(realityVless("ОБХОД № 1 [БЕТА]", 8443))
            .put(realityVless("ОБХОД № 2 [БЕТА]", 8450))
            .put(jsonOutbound("trojan", "Протокол Trojan v1", 449) {
                put("password", "dummy-password")
                put("tls", JSONObject().put("enabled", true).put("utls", JSONObject().put("enabled", true).put("fingerprint", "firefox")).put("reality", JSONObject().put("enabled", true).put("public_key", "test-public-key").put("short_id", "ab12")))
            })
        return JSONObject().put("inbounds", JSONArray()).put("outbounds", outbounds).toString()
    }

    @Test
    fun parsesRealWorldSuiSubscriptionShape() {
        val profiles = SubscriptionParser.parseText(sampleSubscriptionJson(), sourceId)
        assertEquals(7, profiles.size)
        assertEquals(listOf("hysteria2", "tuic", "vless", "vless", "vless", "vless", "trojan"), profiles.map { it.type })
        assertEquals(7, profiles.map { it.id }.toSet().size)
        assertEquals(2, profiles.count { it.filterCategory == "QUIC" })
        assertEquals(4, profiles.count { it.filterCategory == "Reality" })
        assertEquals(1, profiles.count { it.filterCategory == "TLS" })
        assertTrue(profiles.all { it.server == "vpn.example.org" })
        assertEquals("QUIC · UDP 447", profiles[0].subtitle)
        assertEquals("TLS · TCP 7443", profiles[2].subtitle)
        assertEquals("Reality · TCP 9443", profiles[3].subtitle)
        assertEquals("Протокол TUIC v1", profiles[1].name)
        // Parsing is deterministic, so refresh keeps the selected profile id.
        assertEquals(profiles.map { it.id }, SubscriptionParser.parseText(sampleSubscriptionJson(), sourceId).map { it.id })
    }

    @Test
    fun stripsHumanTagsAndStoresStableIds() {
        val profiles = SubscriptionParser.parseText(sampleSubscriptionJson(), sourceId)
        for (profile in profiles) {
            val outbound = JSONObject(profile.outboundJson)
            assertEquals(profile.id, outbound.getString("tag"))
            assertEquals("vpn.example.org", profile.server)
            assertTrue(outbound.getInt("server_port") in 1..65535)
        }
    }

    @Test
    fun ignoresUnsupportedOutboundsAndRejectsEmptyResult() {
        val json = JSONObject().put("outbounds", JSONArray().put(JSONObject().put("type", "direct").put("tag", "direct")))
        assertThrows(SubscriptionException::class.java) { SubscriptionParser.parseText(json.toString(), sourceId) }
        assertThrows(SubscriptionException::class.java) { SubscriptionParser.parseText("not a subscription at all", sourceId) }
        val objectOnly = JSONObject().put("type", "vless").put("tag", "only-one").put("server", "vpn.example.org").put("server_port", 443).put("uuid", "11111111-1111-4111-8111-111111111111").toString()
        val single = SubscriptionParser.parseText(objectOnly, sourceId)
        assertEquals(1, single.size)
        assertEquals("vless", single[0].type)
    }

    @Test
    fun parsesVlessRealityShareLink() {
        val link = "vless://11111111-1111-4111-8111-111111111111@vpn.example.org:443?encryption=none&flow=xtls-rprx-vision&security=reality&sni=example.com&fp=chrome&pbk=test-public-key&sid=ab12&type=tcp#My%20Reality"
        val profile = SubscriptionParser.parseText(link, sourceId).single()
        assertEquals("My Reality", profile.name)
        assertEquals("vless", profile.type)
        assertEquals(443, profile.port)
        assertEquals("Reality", profile.securityLabel)
        assertEquals("xtls-rprx-vision", profile.outbound!!.getString("flow"))
        val tls = profile.outbound!!.getJSONObject("tls")
        assertEquals("example.com", tls.getString("server_name"))
        assertTrue(tls.getJSONObject("reality").getBoolean("enabled"))
        assertEquals("test-public-key", tls.getJSONObject("reality").getString("public_key"))
        assertEquals("ab12", tls.getJSONObject("reality").getString("short_id"))
    }

    @Test
    fun parsesVlessWebSocketTlsLink() {
        val link = "vless://11111111-1111-4111-8111-111111111111@vpn.example.org:443?security=tls&sni=example.com&type=ws&path=%2Fws&host=edge.example.com&alpn=h2%2Chttp%2F1.1#WS"
        val outbound = SubscriptionParser.parseText(link, sourceId).single().outbound!!
        val transport = outbound.getJSONObject("transport")
        assertEquals("ws", transport.getString("type"))
        assertEquals("/ws", transport.getString("path"))
        assertEquals("edge.example.com", transport.getJSONObject("headers").getString("Host"))
        assertEquals("example.com", outbound.getJSONObject("tls").getString("server_name"))
        assertEquals(2, outbound.getJSONObject("tls").getJSONArray("alpn").length())
    }

    @Test
    fun parsesHysteria2TuicTrojanLinks() {
        val hy2 = "hy2://secret@vpn.example.org:8443?sni=edge.example.com&insecure=1&obfs=salamander&obfs-password=xyz&mport=20000-20010#HY2%20Node"
        val h = SubscriptionParser.parseText(hy2, sourceId).single()
        assertEquals("hysteria2", h.type)
        assertEquals("HY2 Node", h.name)
        assertEquals("secret", h.outbound!!.getString("password"))
        assertTrue(h.outbound!!.getJSONObject("tls").getBoolean("insecure"))
        assertEquals("salamander", h.outbound!!.getJSONObject("obfs").getString("type"))
        assertEquals("xyz", h.outbound!!.getJSONObject("obfs").getString("password"))
        assertEquals("20000:20010", h.outbound!!.getJSONArray("server_ports").getString(0))

        val tuic = SubscriptionParser.parseText("tuic://22222222-2222-4222-8222-222222222222:pass@vpn.example.org:446?congestion_control=bbr&alpn=h3#TUIC", sourceId).single()
        assertEquals("tuic", tuic.type)
        assertEquals("22222222-2222-4222-8222-222222222222", tuic.outbound!!.getString("uuid"))
        assertEquals("pass", tuic.outbound!!.getString("password"))
        assertEquals("bbr", tuic.outbound!!.getString("congestion_control"))

        val trojan = SubscriptionParser.parseText("trojan://pass@vpn.example.org:449?security=reality&sni=example.com&fp=firefox&pbk=test-public-key&sid=ab12#Trojan%20Node", sourceId).single()
        assertEquals("trojan", trojan.type)
        assertEquals("Trojan Node", trojan.name)
        assertEquals("pass", trojan.outbound!!.getString("password"))
        assertEquals("Reality", trojan.securityLabel)
    }

    @Test
    fun parsesVmessAndShadowsocksAndBase64Subscription() {
        val vmessJson = JSONObject().put("v", "2").put("ps", "VMess WS").put("add", "vpn.example.org").put("port", "443").put("id", "11111111-1111-4111-8111-111111111111").put("aid", "0").put("scy", "auto").put("net", "ws").put("type", "none").put("host", "cdn.example.com").put("path", "/vmess").put("tls", "tls").put("sni", "cdn.example.com").toString()
        val vmessLink = "vmess://" + Base64.getEncoder().encodeToString(vmessJson.toByteArray())
        val vmess = SubscriptionParser.parseText(vmessLink, sourceId).single()
        assertEquals("vmess", vmess.type)
        assertEquals("VMess WS", vmess.name)
        assertEquals("ws", vmess.outbound!!.getJSONObject("transport").getString("type"))
        assertTrue(vmess.outbound!!.getJSONObject("tls").getBoolean("enabled"))

        val ssCreds = Base64.getUrlEncoder().withoutPadding().encodeToString("aes-256-gcm:dummy-pass".toByteArray())
        val ssLink = "ss://$ssCreds@vpn.example.org:8388#SS%20Node"
        val ss = SubscriptionParser.parseText(ssLink, sourceId).single()
        assertEquals("shadowsocks", ss.type)
        assertEquals("aes-256-gcm", ss.outbound!!.getString("method"))
        assertEquals("dummy-pass", ss.outbound!!.getString("password"))

        val legacy = "ss://" + Base64.getEncoder().encodeToString("chacha20-ietf-poly1305:legacy-pass@vpn.example.org:8388".toByteArray()) + "#Legacy"
        assertEquals("legacy-pass", SubscriptionParser.parseText(legacy, sourceId).single().outbound!!.getString("password"))

        val bundle = Base64.getEncoder().encodeToString("$vmessLink\n$ssLink\n".toByteArray())
        assertEquals(2, SubscriptionParser.parseText(bundle, sourceId).size)
    }

    @Test
    fun rejectsInsecureAndMalformedLinks() {
        assertThrows(SubscriptionException::class.java) { SubscriptionParser.parseText("vless://uuid@example.org#no-port", sourceId) }
        assertThrows(SubscriptionException::class.java) { SubscriptionParser.parseText("vless://uuid@example.org:99999?security=tls#bad-port", sourceId) }
    }

    @Test
    fun buildsSmartConfigWithRuleSetsAndOrdering() {
        val profiles = SubscriptionParser.parseText(sampleSubscriptionJson(), sourceId)
        val ruleDir = File("src/main/assets/rules")
        assertTrue("rule sets present", File(ruleDir, "geosite-ru.srs").exists())
        val selected = profiles[2]
        val configText = ConfigBuilder.build(
            selected,
            profiles,
            AppSettings(routingMode = RoutingMode.SMART, bypassRu = true, blockAds = true),
            ruleDir,
        )
        val config = JSONObject(configText)
        assertEquals("prefer_ipv4", config.getJSONObject("dns").getString("strategy"))
        assertEquals(ConfigBuilder.DNS_REMOTE_TAG, config.getJSONObject("dns").getString("final"))
        val tun = config.getJSONArray("inbounds").getJSONObject(0)
        assertEquals("tun", tun.getString("type"))
        assertEquals(9000, tun.getInt("mtu"))
        assertTrue(tun.getBoolean("auto_route"))
        assertEquals(2, tun.getJSONArray("address").length())

        val outbounds = config.getJSONArray("outbounds")
        val selector = outbounds.getJSONObject(0)
        assertEquals("selector", selector.getString("type"))
        assertEquals(selected.id, selector.getString("default"))
        assertEquals(8, selector.getJSONArray("outbounds").length())
        val auto = outbounds.getJSONObject(1)
        assertEquals("urltest", auto.getString("type"))
        assertEquals(profiles.size, auto.getJSONArray("outbounds").length())
        // Ping is the HTTP round-trip through each node; plain HTTP avoids an extra TLS handshake.
        assertEquals("http://cp.cloudflare.com/generate_204", auto.getString("url"))
        assertEquals(20, auto.getInt("tolerance"))
        val proxyTags = (2 until outbounds.length() - 1).map { outbounds.getJSONObject(it).getString("tag") }
        assertEquals(profiles.map { it.id }, proxyTags)
        assertEquals("direct", outbounds.getJSONObject(outbounds.length() - 1).getString("tag"))

        val route = config.getJSONObject("route")
        assertEquals("proxy", route.getString("final"))
        assertEquals(ConfigBuilder.DNS_BOOTSTRAP_TAG, route.getString("default_domain_resolver"))
        val rules = route.getJSONArray("rules")
        assertEquals("sniff", rules.getJSONObject(0).getString("action"))
        assertEquals("hijack-dns", rules.getJSONObject(1).getString("action"))
        val actions = (0 until rules.length()).map { rules.getJSONObject(it).optString("action") }
        val rejectIndex = actions.indexOf("reject")
        val firstGeoRouteIndex = (0 until rules.length()).first { index ->
            val tag = rules.getJSONObject(index).optJSONArray("rule_set")?.optString(0)
            tag == "geosite-ru" || tag == "geoip-ru"
        }
        assertTrue(rejectIndex in 0 until firstGeoRouteIndex)
        val ruleSets = route.getJSONArray("rule_set")
        assertEquals(3, ruleSets.length())
        assertEquals(setOf("ads", "geosite-ru", "geoip-ru"), (0 until ruleSets.length()).map { ruleSets.getJSONObject(it).getString("tag") }.toSet())
        assertTrue(ruleSets.getJSONObject(0).getString("path").endsWith("geosite-ads.srs"))
    }

    @Test
    fun buildsGlobalConfigWithoutGeoRules() {
        val profiles = SubscriptionParser.parseText(sampleSubscriptionJson(), sourceId)
        val config = JSONObject(
            ConfigBuilder.build(
                profiles.first(),
                profiles,
                AppSettings(routingMode = RoutingMode.GLOBAL, bypassRu = true, blockAds = false),
                File("src/main/assets/rules"),
            ),
        )
        val route = config.getJSONObject("route")
        assertEquals("proxy", route.getString("final"))
        assertFalse(route.has("rule_set"))
        val rules = route.getJSONArray("rules")
        val hasRuRule = (0 until rules.length()).any { rules.getJSONObject(it).optJSONArray("rule_set")?.optString(0) == "geosite-ru" }
        assertFalse(hasRuRule)
        assertTrue(rules.toString().contains("ip_is_private"))
        assertEquals(3, rules.length())
    }

    @Test
    fun formattersAndRedaction() {
        assertEquals("00:00", formatTimer(0))
        assertEquals("06:23:18", formatTimer(22_998))
        assertEquals("00:12", formatTimer(12))
        assertEquals("1 КБ", formatBytes(1024))
        assertEquals("1 МБ", formatBytes(1024 * 1024))
        assertEquals("0,0 Мбит/с", formatSpeed(0))
        assertEquals("8,0 Мбит/с", formatSpeed(1_000_000))
        assertFalse(maskSubscriptionUrl("https://vpn.example.org:1488/sub/SECRET-TOKEN").contains("SECRET-TOKEN"))
        assertTrue(maskSubscriptionUrl("https://vpn.example.org:1488/sub/SECRET-TOKEN").endsWith("/••••"))
        val redacted = VpnRuntime.redact("password=supersecret uuid: 11111111-1111-4111-8111-111111111111")
        assertFalse(redacted.contains("supersecret"))
        assertFalse(redacted.contains("11111111-1111-4111-8111-111111111111"))
        assertNotNull(redacted)
        assertEquals("VPN", "VPN")
    }

    @Test
    fun nodePulseRecordsLatencyHistoryWithThrottling() {
        VpnRuntime.markConnected("p1", 1_000L)
        VpnRuntime.recordLatencies(mapOf("p1" to 52, "p2" to 70), 1_000L)
        assertEquals(listOf(52), VpnRuntime.current().latencyHistory)
        assertEquals(52, VpnRuntime.current().latencies["p1"])
        // A second group update in the same sampling window only refreshes the live map.
        VpnRuntime.recordLatencies(mapOf("p1" to 49), 2_000L)
        assertEquals(listOf(52), VpnRuntime.current().latencyHistory)
        assertEquals(49, VpnRuntime.current().latencies["p1"])
        // After the interval the selected profile's latency becomes a new pulse point.
        VpnRuntime.recordLatencies(mapOf("p1" to 47, "p2" to 72), 4_000L)
        assertEquals(listOf(52, 47), VpnRuntime.current().latencyHistory)
        assertEquals(72, VpnRuntime.current().latencies["p2"])
        assertTrue(VpnRuntime.current().latencyHistory.size <= 24)
        VpnRuntime.markDisconnected()
        assertTrue(VpnRuntime.current().latencyHistory.isEmpty())
    }

    @Test
    fun staleLatencyFromDeadServerIsPrunedAfterNextRound() {
        VpnRuntime.markConnected("p1", 1_000L)
        VpnRuntime.recordLatencies(mapOf("p1" to 44, "p2" to 61), 1_000L)
        VpnRuntime.recordLatencies(mapOf("p1" to 46), 3_000L)
        VpnRuntime.pruneStaleLatencies(notBefore = 2_000L)
        val snap = VpnRuntime.current()
        assertEquals(46, snap.latencies["p1"])
        assertFalse("timed-out p2 must not keep its old low latency forever", snap.latencies.containsKey("p2"))
        assertTrue(snap.latencyHistory.isNotEmpty())
        VpnRuntime.markDisconnected()
    }

    @Test
    fun dnsProviderIsWrittenToKotlinConfigAndCustomHostIsNormalized() {
        val profiles = SubscriptionParser.parseText(sampleSubscriptionJson(), sourceId)
        val rules = File("src/main/assets/rules")
        fun dns(settings: AppSettings): JSONObject = JSONObject(
            ConfigBuilder.build(profiles[2], profiles, settings, rules),
        ).getJSONObject("dns").getJSONArray("servers").getJSONObject(1)

        assertEquals("1.1.1.1", dns(AppSettings()).getString("server"))
        assertEquals("9.9.9.9", dns(AppSettings(dnsProvider = DnsProvider.QUAD9)).getString("server"))
        assertEquals("94.140.14.14", dns(AppSettings(dnsProvider = DnsProvider.ADGUARD)).getString("server"))
        val custom = dns(AppSettings(dnsProvider = DnsProvider.CUSTOM, customDns = "https://dns.example.com/dns-query"))
        assertEquals("dns.example.com", custom.getString("server"))
        assertEquals(ConfigBuilder.DNS_BOOTSTRAP_TAG, custom.getString("domain_resolver"))
        assertEquals("dns.example.com", ConfigBuilder.normalizeDnsHost("https://dns.example.com:443/dns-query"))
        assertEquals("", ConfigBuilder.normalizeDnsHost("https://bad host/dns-query"))
    }

    @Test
    fun latencyJitterUsesRecentSamplesOnly() {
        assertEquals(3, latencyJitter(listOf(40, 44, 42, 46)))
        assertEquals(null, latencyJitter(listOf(42, 44)))
        assertEquals(2, latencyJitter(listOf(42, 44, 42, 44)))
        assertEquals(null, latencyJitter(emptyList()))
    }

    @Test
    fun customRoutingRulesValidateAndLandBeforeBuiltInRules() {
        val profiles = SubscriptionParser.parseText(sampleSubscriptionJson(), sourceId)
        val settings = AppSettings(
            blockAds = true,
            customRules = listOf(
                RouteRule("example.com", RouteAction.PROXY),
                RouteRule("full:exact.example.org", RouteAction.DIRECT),
                RouteRule("203.0.113.0/24", RouteAction.DIRECT),
                RouteRule("443", RouteAction.BLOCK),
            ),
        )
        val config = JSONObject(ConfigBuilder.build(profiles[2], profiles, settings, File("src/main/assets/rules")))
        val rules = config.getJSONObject("route").getJSONArray("rules")
        val stringified = (0 until rules.length()).map { rules.getJSONObject(it).toString() }
        val domainIndex = stringified.indexOfFirst { it.contains("\"domain_suffix\":[\"example.com\"]") }
        val adsIndex = stringified.indexOfFirst { it.contains("\"rule_set\":[\"ads\"]") }
        assertTrue(domainIndex >= 0 && adsIndex > domainIndex)
        assertTrue(stringified.any { it.contains("\"domain\":[\"exact.example.org\"]") && it.contains("\"outbound\":\"direct\"") })
        assertTrue(stringified.any { it.contains("\"ip_cidr\":[\"203.0.113.0/24\"]") && it.contains("\"outbound\":\"direct\"") })
        assertTrue(stringified.any { it.contains("\"port\":[443]") && it.contains("\"action\":\"reject\"") })
        assertTrue(ConfigBuilder.isValidRouteRule("example.com"))
        assertFalse(ConfigBuilder.isValidRouteRule("https://example.com/path"))
        assertFalse(ConfigBuilder.isValidRouteRule("70000"))
    }

    @Test
    fun medianAndResponseLossDescribePingQuality() {
        assertEquals(42, latencyMedian(listOf(50, 40, 42, 60, 30)))
        assertEquals(41, latencyMedian(listOf(40, 42)))
        assertEquals(null, latencyMedian(emptyList()))
        assertEquals(50, pingResponseLossPercent(4, mapOf("a" to 12, "b" to 0, "c" to 30)))
        assertEquals(0, pingResponseLossPercent(2, mapOf("a" to 12, "b" to 20)))
        assertEquals(null, pingResponseLossPercent(0, emptyMap()))
    }

    @Test
    fun watchdogPrefersHealthyBackupThenFastestHealthyServer() {
        val profiles = SubscriptionParser.parseText(sampleSubscriptionJson(), sourceId)
        val current = profiles[0]
        val backup = profiles[2]
        val fastest = profiles.first { it.id != current.id && it.id != backup.id }
        val latencies = profiles.associate { it.id to (if (it.id == current.id) 5 else 50) }
        val backupPick = WatchdogPolicy.pickFallback(profiles, "backup", setOf(backup.id), latencies, current.id)
        assertEquals(backup.id, backupPick?.id)
        val noBackupPing = profiles.associate { it.id to when (it.id) {
            current.id -> 5
            backup.id -> 0
            fastest.id -> 10
            else -> 50
        } }
        val fastestPick = WatchdogPolicy.pickFallback(profiles, "backup", setOf(backup.id), noBackupPing, current.id)
        assertEquals(fastest.id, fastestPick?.id)
        val noData = WatchdogPolicy.pickFallback(profiles, "backup", setOf(backup.id), emptyMap(), current.id)
        assertEquals(backup.id, noData?.id)
        assertEquals(null, WatchdogPolicy.pickFallback(listOf(current), "backup", emptySet(), emptyMap(), current.id))
    }

    @Test
    fun watchdogProbesUseHttpsBecauseManifestForbidsCleartext() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:usesCleartextTraffic=\"false\""))
        assertTrue(WatchdogPolicy.PROBE_ENDPOINTS.isNotEmpty())
        assertTrue(WatchdogPolicy.PROBE_ENDPOINTS.all { it.startsWith("https://") })
        assertTrue(WatchdogPolicy.FAILURE_THRESHOLD >= 2)
    }
    @Test
    fun pingWithoutVpnIsEnabledByDefault() {
        assertTrue(AppSettings().pingWithoutVpn)
    }

    @Test
    fun directPingCanPublishLatencyWhileDisconnected() {
        VpnRuntime.markDisconnected()
        VpnRuntime.updateDirectLatencies(mapOf("p1" to 37, "p2" to 81), "p1")
        val snap = VpnRuntime.current()
        assertEquals(37, snap.latencies["p1"])
        assertEquals(81, snap.latencies["p2"])
        assertTrue(snap.latencyHistory.contains(37))
        VpnRuntime.clearLatencies()
        VpnRuntime.markDisconnected()
    }

}
