package com.artisha.vpn.core

import org.json.JSONArray
import org.json.JSONObject
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Converts Clash / Mihomo YAML (and Clash-style JSON proxy maps) into the same Profile
 * representation that the rest of Artisha Connect uses. Every converted proxy becomes an ordinary
 * sing-box outbound (or a WireGuard endpoint), so no Clash runtime or external converter is needed.
 */
internal object ClashConfigParser {
    private val YAML_PROXIES = Regex("(?m)^[ \\t]*(proxies|Proxy|Proxies)[ \\t]*:")

    fun looksLikeYaml(text: String): Boolean = YAML_PROXIES.containsMatchIn(text)

    fun parseYaml(text: String, sourceId: String): List<Profile> {
        val options = LoaderOptions().apply {
            codePointLimit = 6 * 1024 * 1024
            maxAliasesForCollections = 100
        }
        val loaded: Any? = try {
            Yaml(SafeConstructor(options)).load<Any?>(text)
        } catch (e: Exception) {
            throw SubscriptionException("Не удалось разобрать YAML-конфигурацию: ${e.message?.take(160) ?: "ошибка синтаксиса"}")
        }
        val proxies: List<*> = when (loaded) {
            is Map<*, *> -> (loaded["proxies"] ?: loaded["Proxy"] ?: loaded["Proxies"]) as? List<*>
                ?: throw SubscriptionException("В YAML-конфигурации не найден список proxies")
            is List<*> -> loaded
            else -> throw SubscriptionException("YAML-конфигурация не содержит списка прокси")
        }
        val profiles = convertProxies(proxies, sourceId)
        if (profiles.isEmpty()) throw SubscriptionException(UNSUPPORTED_PROXIES)
        return profiles
    }

    fun parseJsonProxies(array: JSONArray, sourceId: String): List<Profile> {
        val proxies = ArrayList<Map<*, *>>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            proxies.add(jsonObjectToMap(obj))
        }
        return convertProxies(proxies, sourceId)
    }

    private fun convertProxies(proxies: List<*>, sourceId: String): List<Profile> {
        val result = ArrayList<Profile>()
        val seen = HashSet<String>()
        for (item in proxies) {
            val map = item as? Map<*, *> ?: continue
            val profile = runCatching { convert(map, sourceId) }.getOrNull() ?: continue
            if (seen.add(profile.id)) result.add(profile)
        }
        return result
    }

    private fun convert(raw: Map<*, *>, sourceId: String): Profile? {
        val typeRaw = raw.str("type").lowercase(Locale.US)
        val server = raw.str("server").trim()
        val port = raw.int("port") ?: return null
        if (server.isBlank() || port !in 1..65535) return null
        val name = cleanProfileName(raw.str("name").ifBlank { "Профиль" })
        val outbound: JSONObject = when (typeRaw) {
            "vless" -> convertVless(raw, server, port)
            "vmess" -> convertVmess(raw, server, port)
            "trojan" -> convertTrojan(raw, server, port)
            "ss", "shadowsocks" -> convertShadowsocks(raw, server, port)
            "hysteria2", "hy2" -> convertHysteria2(raw, server, port)
            "hysteria" -> convertHysteria(raw, server, port)
            "tuic" -> convertTuic(raw, server, port)
            "anytls" -> convertAnyTls(raw, server, port)
            "socks5", "socks" -> convertSocksHttp(raw, server, port, socks = true)
            "http" -> convertSocksHttp(raw, server, port, socks = false)
            "wireguard" -> convertWireGuard(raw, server, port) ?: return null
            else -> return null
        }
        val type = when (typeRaw) {
            "ss" -> "shadowsocks"
            "hy2" -> "hysteria2"
            "socks5", "socks" -> "socks"
            else -> typeRaw
        }
        return finalize(outbound, name, type, server, port, sourceId)
    }

    private fun convertVless(raw: Map<*, *>, server: String, port: Int): JSONObject {
        val out = JSONObject()
            .put("type", "vless")
            .put("server", server)
            .put("server_port", port)
            .put("uuid", raw.str("uuid"))
        raw.str("flow").takeIf { it.isNotBlank() }?.let { out.put("flow", it) }
        val packetEncoding = raw.str("packet-encoding").ifBlank { raw.str("packet_encoding") }.ifBlank { "xudp" }
        out.put("packet_encoding", if (packetEncoding in setOf("xudp", "packetaddr")) packetEncoding else "xudp")
        tlsFor(raw, server, defaultEnabled = false)?.let { out.put("tls", it) }
        transportFor(raw)?.let { out.put("transport", it) }
        return out
    }

    private fun convertVmess(raw: Map<*, *>, server: String, port: Int): JSONObject {
        val out = JSONObject()
            .put("type", "vmess")
            .put("server", server)
            .put("server_port", port)
            .put("uuid", raw.str("uuid"))
            .put("security", raw.str("cipher").ifBlank { raw.str("security").ifBlank { "auto" } })
            .put("alter_id", raw.int("alterId") ?: raw.int("alter-id") ?: 0)
        tlsFor(raw, server, defaultEnabled = false)?.let { out.put("tls", it) }
        transportFor(raw)?.let { out.put("transport", it) }
        return out
    }

    private fun convertTrojan(raw: Map<*, *>, server: String, port: Int): JSONObject {
        val out = JSONObject()
            .put("type", "trojan")
            .put("server", server)
            .put("server_port", port)
            .put("password", raw.str("password"))
        tlsFor(raw, server, defaultEnabled = true)?.let { out.put("tls", it) }
        transportFor(raw)?.let { out.put("transport", it) }
        return out
    }

    private fun convertShadowsocks(raw: Map<*, *>, server: String, port: Int): JSONObject {
        val out = JSONObject()
            .put("type", "shadowsocks")
            .put("server", server)
            .put("server_port", port)
            .put("method", raw.str("cipher").ifBlank { raw.str("method") })
            .put("password", raw.str("password"))
        val plugin = raw.str("plugin").lowercase(Locale.US)
        if (plugin.isNotBlank()) {
            val opts = raw.obj("plugin-opts")
            when (plugin) {
                "obfs", "simple-obfs", "obfs-local" -> {
                    val mode = opts?.str("mode").orEmpty()
                    val host = opts?.str("host").orEmpty()
                    out.put("plugin", "obfs-local")
                    out.put("plugin_opts", listOfNotNull("obfs=$mode".takeIf { mode.isNotBlank() }, "obfs-host=$host".takeIf { host.isNotBlank() }).joinToString(";"))
                }
                "v2ray-plugin" -> {
                    val parts = ArrayList<String>()
                    val mode = opts?.str("mode").orEmpty().ifBlank { "websocket" }
                    parts.add("mode=$mode")
                    if (opts?.bool("tls") == true) parts.add("tls")
                    opts?.str("host")?.takeIf { it.isNotBlank() }?.let { parts.add("host=$it") }
                    opts?.str("path")?.takeIf { it.isNotBlank() }?.let { parts.add("path=$it") }
                    out.put("plugin", "v2ray-plugin")
                    out.put("plugin_opts", parts.joinToString(";"))
                }
                else -> {
                    out.put("plugin", plugin)
                    val options = opts?.entries?.joinToString(";") { "${it.key}=${it.value}" }.orEmpty()
                    if (options.isNotBlank()) out.put("plugin_opts", options)
                }
            }
        }
        return out
    }

    private fun convertHysteria2(raw: Map<*, *>, server: String, port: Int): JSONObject {
        val out = JSONObject()
            .put("type", "hysteria2")
            .put("server", server)
            .put("server_port", port)
            .put("password", raw.str("password").ifBlank { raw.str("auth") })
        raw.str("obfs").takeIf { it.isNotBlank() }?.let { obfs ->
            out.put("obfs", JSONObject().put("type", obfs).put("password", raw.str("obfs-password").ifBlank { raw.str("obfs_password") }))
        }
        mbps(raw["up"])?.let { out.put("up_mbps", it) }
        mbps(raw["down"])?.let { out.put("down_mbps", it) }
        val ports = raw.str("ports").ifBlank { raw.str("mport") }
        parsePortRanges(ports)?.let { out.put("server_ports", it) }
        tlsFor(raw, server, defaultEnabled = true, defaultAlpn = listOf("h3"))?.let { out.put("tls", it) }
        return out
    }

    private fun convertHysteria(raw: Map<*, *>, server: String, port: Int): JSONObject {
        val out = JSONObject()
            .put("type", "hysteria")
            .put("server", server)
            .put("server_port", port)
            .put("up_mbps", mbps(raw["up"]) ?: 10)
            .put("down_mbps", mbps(raw["down"]) ?: 50)
        raw.str("auth-str").ifBlank { raw.str("auth_str") }.ifBlank { raw.str("auth") }.takeIf { it.isNotBlank() }?.let { out.put("auth_str", it) }
        raw.str("obfs").takeIf { it.isNotBlank() }?.let { out.put("obfs", it) }
        tlsFor(raw, server, defaultEnabled = true)?.let { out.put("tls", it) }
        return out
    }

    private fun convertTuic(raw: Map<*, *>, server: String, port: Int): JSONObject {
        val out = JSONObject()
            .put("type", "tuic")
            .put("server", server)
            .put("server_port", port)
            .put("uuid", raw.str("uuid"))
            .put("password", raw.str("password"))
            .put("congestion_control", raw.str("congestion-controller").ifBlank { raw.str("congestion_control").ifBlank { "bbr" } })
            .put("udp_relay_mode", raw.str("udp-relay-mode").ifBlank { raw.str("udp_relay_mode").ifBlank { "native" } })
        val tls = tlsFor(raw, server, defaultEnabled = true, defaultAlpn = listOf("h3"))
        if (tls != null) {
            if (raw.bool("disable-sni")) tls.put("disable_sni", true)
            out.put("tls", tls)
        }
        return out
    }

    private fun convertAnyTls(raw: Map<*, *>, server: String, port: Int): JSONObject {
        val out = JSONObject()
            .put("type", "anytls")
            .put("server", server)
            .put("server_port", port)
            .put("password", raw.str("password"))
        tlsFor(raw, server, defaultEnabled = true)?.let { out.put("tls", it) }
        return out
    }

    private fun convertSocksHttp(raw: Map<*, *>, server: String, port: Int, socks: Boolean): JSONObject {
        val out = JSONObject()
            .put("type", if (socks) "socks" else "http")
            .put("server", server)
            .put("server_port", port)
        if (socks) out.put("version", "5")
        raw.str("username").takeIf { it.isNotBlank() }?.let { out.put("username", it) }
        raw.str("password").takeIf { it.isNotBlank() }?.let { out.put("password", it) }
        if (raw.bool("tls")) tlsFor(raw, server, defaultEnabled = true)?.let { out.put("tls", it) }
        return out
    }

    private fun convertWireGuard(raw: Map<*, *>, server: String, port: Int): JSONObject? {
        val privateKey = raw.str("private-key").ifBlank { raw.str("private_key") }
        val publicKey = raw.str("public-key").ifBlank { raw.str("public_key") }
        if (privateKey.isBlank() || publicKey.isBlank()) return null
        val addresses = ArrayList<String>()
        raw.str("ip").takeIf { it.isNotBlank() }?.let { ip -> addresses.add(if ('/' in ip) ip else "$ip/32") }
        raw.str("ipv6").takeIf { it.isNotBlank() }?.let { ip -> addresses.add(if ('/' in ip) ip else "$ip/128") }
        if (addresses.isEmpty()) return null
        val peer = JSONObject()
            .put("address", server)
            .put("port", port)
            .put("public_key", publicKey)
            .put("allowed_ips", JSONArray().put("0.0.0.0/0").put("::/0"))
        raw.str("pre-shared-key").ifBlank { raw.str("pre_shared_key") }.takeIf { it.isNotBlank() }?.let { peer.put("pre_shared_key", it) }
        raw.int("persistent-keepalive")?.let { if (it > 0) peer.put("persistent_keepalive_interval", it) }
        parseReserved(raw["reserved"])?.let { peer.put("reserved", it) }
        val out = JSONObject()
            .put("type", "wireguard")
            .put("address", JSONArray(addresses))
            .put("private_key", privateKey)
            .put("peers", JSONArray().put(peer))
        raw.int("mtu")?.takeIf { it in 576..65535 }?.let { out.put("mtu", it) }
        return out
    }

    private fun tlsFor(raw: Map<*, *>, host: String, defaultEnabled: Boolean, defaultAlpn: List<String>? = null): JSONObject? {
        val realityOpts = raw.obj("reality-opts")
        val enabled = defaultEnabled || raw.bool("tls") || realityOpts != null
        if (!enabled) return null
        val tls = JSONObject().put("enabled", true)
        val sni = raw.str("servername").ifBlank { raw.str("sni") }.ifBlank { raw.str("peer") }.ifBlank { host }
        tls.put("server_name", sni)
        if (raw.bool("skip-cert-verify")) tls.put("insecure", true)
        val alpn = raw.stringList("alpn").ifEmpty { defaultAlpn ?: emptyList() }
        if (alpn.isNotEmpty()) tls.put("alpn", JSONArray(alpn))
        val fingerprint = raw.str("client-fingerprint").ifBlank { raw.str("fingerprint") }
        if (realityOpts != null) {
            val publicKey = realityOpts.str("public-key").ifBlank { realityOpts.str("public_key") }
            val shortId = realityOpts.str("short-id").ifBlank { realityOpts.str("short_id") }
            tls.put("reality", JSONObject().put("enabled", true).put("public_key", publicKey).put("short_id", shortId))
            tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", fingerprint.ifBlank { "chrome" }))
        } else if (fingerprint.isNotBlank()) {
            tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", fingerprint))
        }
        return tls
    }

    private fun transportFor(raw: Map<*, *>): JSONObject? {
        val wsOpts = raw.obj("ws-opts")
        val grpcOpts = raw.obj("grpc-opts")
        val httpOpts = raw.obj("http-opts")
        val h2Opts = raw.obj("h2-opts")
        val network = raw.str("network").ifBlank { raw.str("net") }.lowercase(Locale.US).ifBlank {
            when {
                wsOpts != null -> "ws"
                grpcOpts != null -> "grpc"
                h2Opts != null -> "h2"
                httpOpts != null -> "http"
                else -> "tcp"
            }
        }
        return when (network) {
            "ws", "websocket" -> {
                val out = JSONObject().put("type", "ws")
                val path = wsOpts?.str("path").takeUnless { it.isNullOrBlank() }
                    ?: raw.str("ws-path").ifBlank { "/" }
                out.put("path", path.ifBlank { "/" })
                val host = wsOpts?.hostHeader()
                    ?: (raw["ws-headers"] as? Map<*, *>)?.hostHeader()
                    ?: raw.str("host")
                if (!host.isNullOrBlank()) out.put("headers", JSONObject().put("Host", host))
                val earlyData = wsOpts?.int("max-early-data")
                if (earlyData != null && earlyData > 0) out.put("max_early_data", earlyData)
                val earlyName = wsOpts?.str("early-data-header-name").orEmpty()
                if (earlyName.isNotBlank()) out.put("early_data_header_name", earlyName)
                out
            }
            "grpc" -> JSONObject()
                .put("type", "grpc")
                .put("service_name", grpcOpts?.str("grpc-service-name").orEmpty().ifBlank { raw.str("grpc-service-name").ifBlank { raw.str("path") } })
            "http", "h2" -> {
                val opts = if (network == "h2") h2Opts else httpOpts
                val out = JSONObject().put("type", "http")
                val pathValue = opts?.get("path") ?: raw["path"]
                val path = when (pathValue) {
                    is List<*> -> pathValue.firstOrNull()?.toString().orEmpty()
                    is String -> pathValue
                    else -> ""
                }
                out.put("path", path.ifBlank { "/" })
                val hosts = rawValues(opts?.get("host") ?: raw["host"]).ifEmpty { rawValues(opts?.get("Host")) }
                if (hosts.isNotEmpty()) out.put("host", JSONArray(hosts))
                out
            }
            "httpupgrade" -> {
                val opts = raw.obj("httpupgrade-opts")
                JSONObject()
                    .put("type", "httpupgrade")
                    .put("path", opts?.str("path").orEmpty().ifBlank { raw.str("path").ifBlank { "/" } })
                    .put("host", opts?.str("host").orEmpty().ifBlank { raw.str("host") })
            }
            "quic" -> JSONObject().put("type", "quic")
            else -> null
        }
    }

    private fun finalize(outbound: JSONObject, name: String, type: String, host: String, port: Int, sourceId: String): Profile {
        val id = SubscriptionParser.profileId(sourceId, name, type, host, port)
        outbound.put("tag", id)
        return Profile(id, name, type, host, port, outbound.toString(), sourceId)
    }

    private const val UNSUPPORTED_PROXIES =
        "В конфигурации нет поддерживаемых прокси. Поддерживаются VLESS, VMess, Trojan, Shadowsocks, Hysteria / Hysteria2, TUIC, AnyTLS, SOCKS5, HTTP и WireGuard."

    // ---------- map helpers ----------
    private fun Map<*, *>.str(key: String): String = this[key]?.toString()?.trim().orEmpty()

    private fun Map<*, *>.int(key: String): Int? = when (val value = this[key]) {
        is Number -> value.toInt()
        is String -> value.trim().toIntOrNull()
        else -> null
    }

    private fun Map<*, *>.bool(key: String): Boolean = when (val value = this[key]) {
        is Boolean -> value
        is Number -> value.toInt() != 0
        is String -> value.trim().lowercase(Locale.US) in setOf("true", "1", "yes", "on")
        else -> false
    }

    private fun Map<*, *>.obj(key: String): Map<*, *>? = this[key] as? Map<*, *>

    private fun Map<*, *>.stringList(key: String): List<String> = rawValues(this[key])

    private fun rawValues(value: Any?): List<String> = when (value) {
        is List<*> -> value.mapNotNull { it?.toString()?.trim() }.filter { it.isNotEmpty() }
        is String -> value.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        else -> emptyList()
    }

    private fun Map<*, *>.hostHeader(): String? {
        val headers = this["headers"] as? Map<*, *> ?: return null
        return headers.entries.firstOrNull { it.key.toString().equals("Host", ignoreCase = true) }?.value?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun mbps(value: Any?): Int? {
        val number = when (value) {
            is Number -> value.toDouble()
            is String -> {
                val match = Regex("([0-9]+(?:[.,][0-9]+)?)").find(value) ?: return null
                val base = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
                val lower = value.lowercase(Locale.US)
                when {
                    "gbps" in lower -> base * 1000.0
                    "kbps" in lower -> base / 1000.0
                    else -> base
                }
            }
            else -> return null
        }
        return number.roundToInt().takeIf { it > 0 }
    }

    private fun parsePortRanges(raw: String): JSONArray? {
        if (raw.isBlank()) return null
        val parts = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val array = JSONArray()
        for (part in parts) {
            val normalized = part.replace('-', ':')
            if (!Regex("^\\d{1,5}(:\\d{1,5})?$").matches(normalized)) return null
            array.put(normalized)
        }
        return array
    }

    private fun parseReserved(value: Any?): JSONArray? {
        val numbers: List<Int> = when (value) {
            is List<*> -> value.mapNotNull { (it as? Number)?.toInt() ?: it?.toString()?.trim()?.toIntOrNull() }
            is String -> value.split(',').mapNotNull { it.trim().toIntOrNull() }
            is Number -> value.toInt().let { if (it in 100..999) it.toString().map { ch -> ch.digitToInt() } else listOf(it) }
            else -> emptyList()
        }
        if (numbers.size !in 1..3 || numbers.any { it !in 0..255 }) return null
        return JSONArray(numbers)
    }

    private fun jsonObjectToMap(obj: JSONObject): Map<String, Any?> {
        val map = LinkedHashMap<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            map[key] = jsonValue(obj.opt(key))
        }
        return map
    }

    private fun jsonValue(value: Any?): Any? = when (value) {
        is JSONObject -> jsonObjectToMap(value)
        is JSONArray -> (0 until value.length()).map { jsonValue(value.opt(it)) }
        JSONObject.NULL -> null
        else -> value
    }
}
