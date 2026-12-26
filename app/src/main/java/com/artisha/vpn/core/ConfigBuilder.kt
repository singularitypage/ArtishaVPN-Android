package com.artisha.vpn.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

object ConfigBuilder {
    const val PROXY_TAG = "proxy"
    const val AUTO_TAG = "auto"
    const val DIRECT_TAG = "direct"
    const val DNS_BOOTSTRAP_TAG = "dns-bootstrap"
    const val DNS_REMOTE_TAG = "dns-remote"
    const val URL_TEST_URL = "http://cp.cloudflare.com/generate_204"
    const val URL_TEST_TOLERANCE_MS = 20

    fun build(
        selected: Profile,
        allProfiles: List<Profile>,
        settings: AppSettings,
        ruleDir: File,
    ): String {
        // Rust core builds every sing-box config when its JNI library is loaded: auto-select,
        // WireGuard endpoints and all AppSettings are supported. Any native error returns null
        // and the original Kotlin builder below is used as a safety fallback.
        RustBridge.buildConfig(selected, allProfiles, settings, ruleDir)?.let { return it }

        val profiles = (if (allProfiles.any { it.id == selected.id }) allProfiles else allProfiles + selected)
            .distinctBy { it.id }
        val config = JSONObject()

        config.put(
            "log",
            JSONObject()
                .put("level", "info")
                .put("timestamp", true),
        )

        val remoteDns = dnsServer(settings)
        val remoteDnsServer = JSONObject()
            .put("type", "https")
            .put("tag", DNS_REMOTE_TAG)
            .put("server", remoteDns)
            .put("detour", PROXY_TAG)
        if (!isIpLiteral(remoteDns)) remoteDnsServer.put("domain_resolver", DNS_BOOTSTRAP_TAG)
        config.put(
            "dns",
            JSONObject()
                .put(
                    "servers",
                    JSONArray()
                        .put(
                            JSONObject()
                                .put("type", "https")
                                .put("tag", DNS_BOOTSTRAP_TAG)
                                .put("server", "1.1.1.1"),
                        )
                        .put(remoteDnsServer),
                )
                .put("final", DNS_REMOTE_TAG)
                .put("strategy", "prefer_ipv4"),
        )

        val tun = JSONObject()
            .put("type", "tun")
            .put("tag", "tun-in")
            .put("interface_name", "tun0")
            .put("address", JSONArray().put("172.19.0.1/30").put("fdfe:dcba:9876::1/126"))
            .put("mtu", 9000)
            .put("auto_route", true)
            .put("strict_route", true)
            .put("stack", "mixed")
            .put("dns_mode", "hijack")
        config.put("inbounds", JSONArray().put(tun))

        val profileTags = JSONArray()
        profiles.forEach { profileTags.put(it.id) }
        val selectorMembers = JSONArray().put(AUTO_TAG)
        profiles.forEach { selectorMembers.put(it.id) }

        val outbounds = JSONArray()
        val endpoints = JSONArray()
        outbounds.put(
            JSONObject()
                .put("type", "selector")
                .put("tag", PROXY_TAG)
                .put("outbounds", selectorMembers)
                .put("default", if (settings.autoSelectServer) AUTO_TAG else selected.id),
        )
        outbounds.put(
            JSONObject()
                .put("type", "urltest")
                .put("tag", AUTO_TAG)
                .put("outbounds", profileTags)
                // Plain HTTP avoids an extra TLS handshake per probe. The old HTTPS test added
                // 40-110 ms to distant nodes and made our numbers look much worse than TCP/HTTP pings
                // in other clients even though the actual tunnel was fine.
                .put("url", URL_TEST_URL)
                .put("interval", if (settings.autoSelectServer) "3m" else "10m")
                .put("tolerance", URL_TEST_TOLERANCE_MS)
                .put("interrupt_exist_connections", false),
        )
        for (profile in profiles) {
            val outbound = runCatching { JSONObject(profile.outboundJson) }.getOrElse {
                throw IllegalArgumentException("Повреждённый профиль «${profile.name}»")
            }
            val oldTag = outbound.optString("tag")
            val detour = outbound.optString("detour")
            if (detour == PROXY_TAG || detour == AUTO_TAG || detour == oldTag || detour == profile.id) {
                outbound.remove("detour")
            }
            outbound.put("tag", profile.id)
            if (isEndpointProfile(profile)) endpoints.put(outbound) else outbounds.put(outbound)
        }
        outbounds.put(JSONObject().put("type", "direct").put("tag", DIRECT_TAG))
        config.put("outbounds", outbounds)
        if (endpoints.length() > 0) config.put("endpoints", endpoints)

        val rules = JSONArray()
        rules.put(JSONObject().put("action", "sniff"))
        rules.put(JSONObject().put("protocol", "dns").put("action", "hijack-dns"))
        rules.put(
            JSONObject()
                .put("ip_is_private", true)
                .put("action", "route")
                .put("outbound", DIRECT_TAG),
        )
        // User rules have priority over the built-in RU bypass/ad block rules.
        settings.customRules.forEach { rule ->
            val match = routeRuleMatcher(rule.value) ?: return@forEach
            when (rule.action) {
                RouteAction.BLOCK -> match.put("action", "reject")
                RouteAction.PROXY -> match.put("action", "route").put("outbound", PROXY_TAG)
                RouteAction.DIRECT -> match.put("action", "route").put("outbound", DIRECT_TAG)
            }
            rules.put(match)
        }

        val ruleSets = JSONArray()
        val smart = settings.routingMode == RoutingMode.SMART
        if (settings.blockAds) {
            ruleSets.put(localRuleSet("ads", "geosite-ads.srs", ruleDir))
            rules.put(
                JSONObject()
                    .put("rule_set", JSONArray().put("ads"))
                    .put("action", "reject"),
            )
        }
        if (smart && settings.bypassRu) {
            ruleSets.put(localRuleSet("geosite-ru", "geosite-ru.srs", ruleDir))
            ruleSets.put(localRuleSet("geoip-ru", "geoip-ru.srs", ruleDir))
            rules.put(
                JSONObject()
                    .put("rule_set", JSONArray().put("geosite-ru"))
                    .put("action", "route")
                    .put("outbound", DIRECT_TAG),
            )
            rules.put(
                JSONObject()
                    .put("rule_set", JSONArray().put("geoip-ru"))
                    .put("action", "route")
                    .put("outbound", DIRECT_TAG),
            )
        }

        val route = JSONObject()
            .put("auto_detect_interface", true)
            .put("default_domain_resolver", DNS_BOOTSTRAP_TAG)
            .put("final", PROXY_TAG)
            .put("rules", rules)
        if (ruleSets.length() > 0) route.put("rule_set", ruleSets)
        config.put("route", route)

        return config.toString(2)
    }

    private fun localRuleSet(tag: String, fileName: String, ruleDir: File): JSONObject {
        return JSONObject()
            .put("tag", tag)
            .put("type", "local")
            .put("format", "binary")
            .put("path", File(ruleDir, fileName).absolutePath)
    }

    private fun isEndpointProfile(profile: Profile): Boolean {
        if (profile.type.equals("wireguard", ignoreCase = true)) return true
        val outbound = runCatching { JSONObject(profile.outboundJson) }.getOrNull() ?: return false
        return outbound.optString("type").equals("wireguard", ignoreCase = true) || outbound.has("peers")
    }

    /** DoH host used for proxied remote DNS; default preserves the historical Cloudflare server. */
    fun dnsServer(settings: AppSettings): String = when (settings.dnsProvider) {
        DnsProvider.CLOUDFLARE -> "1.1.1.1"
        DnsProvider.QUAD9 -> "9.9.9.9"
        DnsProvider.ADGUARD -> "94.140.14.14"
        DnsProvider.GOOGLE -> "8.8.8.8"
        DnsProvider.CUSTOM -> normalizeDnsHost(settings.customDns).ifBlank { "1.1.1.1" }
    }

    /** Accepts a hostname or IP, tolerating a pasted https:// URL and optional port. */
    fun normalizeDnsHost(raw: String): String {
        var value = raw.trim()
        for (prefix in listOf("https://", "http://", "tls://")) {
            if (value.startsWith(prefix, ignoreCase = true)) value = value.substring(prefix.length)
        }
        value = value.substringBefore('/').substringBefore('?').substringBefore('#').trim()
        if (value.startsWith("[")) {
            val end = value.indexOf(']')
            if (end > 1) return value.substring(1, end).lowercase()
        }
        if (value.count { it == ':' } == 1) value = value.substringBefore(':')
        value = value.trim().lowercase()
        return if (value.matches(Regex("[a-z0-9._:-]+"))) value else ""
    }

    private fun isIpLiteral(host: String): Boolean =
        host.contains(':') || host.matches(Regex("[0-9.]+"))

    private fun validIpv4(value: String): Boolean {
        val parts = value.split('.')
        return parts.size == 4 && parts.all { part ->
            part.isNotEmpty() && part.length <= 3 && part.all { it.isDigit() } && part.toInt() in 0..255
        }
    }

    private fun ipCidr(raw: String): JSONObject? {
        val value = raw.trim().lowercase(Locale.ROOT)
        if (value.isEmpty() || value.count { it == '/' } > 1) return null
        val host = value.substringBefore('/')
        val prefix = value.substringAfter('/', "").toIntOrNull()
        if (value.substringAfter('/', "").isNotEmpty() && prefix == null) return null
        if (validIpv4(host)) {
            if (prefix != null && prefix !in 0..32) return null
            return JSONObject().put("ip_cidr", JSONArray().put(if (prefix == null) "$host/32" else "$host/$prefix"))
        }
        if (host.contains(':') && host.all { it.isDigit() || it.isLetter() || it == ':' || it == '.' }) {
            if (prefix != null && prefix !in 0..128) return null
            return JSONObject().put("ip_cidr", JSONArray().put(if (prefix == null) "$host/128" else "$host/$prefix"))
        }
        return null
    }

    /**
     * Converts the compact rule syntax into a sing-box rule:
     * "example.com" → domain_suffix, "full:example.com" → exact domain,
     * "203.0.113.0/24" or "2001:db8::/32" → ip_cidr, "443" → port.
     */
    fun routeRuleMatcher(raw: String): JSONObject? {
        val value = raw.trim().lowercase(Locale.ROOT)
        if (value.isEmpty() || value.length > 253 || value.any { it.isWhitespace() }) return null
        if (value.all { it.isDigit() }) {
            val port = value.toIntOrNull() ?: return null
            return if (port in 1..65535) JSONObject().put("port", JSONArray().put(port)) else null
        }
        val hasDomainPrefix = value.startsWith("full:") || value.startsWith("domain:") || value.startsWith("suffix:")
        if (!hasDomainPrefix && (value.contains('/') || value.contains(':') || validIpv4(value))) {
            return ipCidr(value)
        }
        var kind = "domain_suffix"
        var host = value
        if (host.startsWith("full:")) { kind = "domain"; host = host.removePrefix("full:") }
        else if (host.startsWith("domain:") || host.startsWith("suffix:")) host = host.substringAfter(':')
        if (host.startsWith("*.")) host = host.removePrefix("*.")
        val valid = host.length in 1..253 && host.any { it.isLetter() } &&
            host.split('.').none { label -> label.isEmpty() || label.length > 63 || label.startsWith('-') || label.endsWith('-') || label.any { !(it.isLetterOrDigit() || it == '-') } }
        return if (valid) JSONObject().put(kind, JSONArray().put(host)) else null
    }

    fun isValidRouteRule(raw: String): Boolean = routeRuleMatcher(raw) != null

    fun routingSummary(settings: AppSettings): String {
        return when {
            settings.routingMode == RoutingMode.GLOBAL -> "Все через VPN"
            settings.bypassRu -> "Умная · РФ напрямую"
            else -> "Умная"
        }
    }
}
