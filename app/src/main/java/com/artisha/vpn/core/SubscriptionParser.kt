package com.artisha.vpn.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.GZIPInputStream

class SubscriptionException(message: String) : Exception(message)

internal object Base64Codec {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    fun decode(input: String): ByteArray? {
        val cleaned = input.trim().replace('-', '+').replace('_', '/').filterNot { it.isWhitespace() }.trimEnd('=')
        if (cleaned.isEmpty() || cleaned.any { it !in ALPHABET }) return null
        if (cleaned.length % 4 == 1) return null
        val output = ByteArrayOutputStream()
        var buffer = 0
        var bits = 0
        for (ch in cleaned) {
            buffer = (buffer shl 6) or ALPHABET.indexOf(ch)
            bits += 6
            if (bits >= 8) {
                bits -= 8
                output.write((buffer shr bits) and 0xFF)
                buffer = buffer and ((1 shl bits) - 1)
            }
        }
        return output.toByteArray()
    }

    fun decodeToString(input: String): String? = decode(input)?.toString(Charsets.UTF_8)
}

object SubscriptionParser {
    private val PROXY_TYPES = setOf(
        "vless", "vmess", "trojan", "hysteria2", "hysteria", "tuic",
        "shadowsocks", "anytls", "wireguard", "socks", "http", "ssh",
    )

    private val SCHEMES = listOf(
        "vless://", "vmess://", "trojan://", "hysteria2://", "hy2://", "hysteria://",
        "tuic://", "ss://", "anytls://", "socks5://", "socks5h://", "socks://", "ssh://",
        "http-proxy://", "https-proxy://",
    )

    private val NEW_FORMAT_MARKERS = listOf(
        "hysteria://", "socks5://", "socks5h://", "socks://", "ssh://", "http-proxy://", "https-proxy://",
    )

    fun looksLikeRemoteUrl(input: String): Boolean {
        val value = input.trim()
        return value.startsWith("https://", ignoreCase = true) || value.startsWith("http://", ignoreCase = true)
    }

    /**
     * An `http(s)://user:pass@host:port#name` link is an HTTP proxy config, not a subscription URL.
     * Subscription URLs almost never contain `@` in the authority and are normally without a fragment.
     */
    fun looksLikeHttpProxyLink(input: String): Boolean {
        val value = input.trim()
        if (!value.startsWith("http://", ignoreCase = true) && !value.startsWith("https://", ignoreCase = true)) return false
        val beforeHash = value.substringBefore('#')
        val authority = beforeHash.substringAfter("://").substringBefore('/').substringBefore('?')
        if ('#' !in value) {
            // Without a fragment only accept a bare proxy URL (no subscription path or query).
            if ('?' in beforeHash || beforeHash.substringAfter("://").substringAfter('/', "").isNotEmpty()) return false
        }
        val at = authority.lastIndexOf('@')
        if (at <= 0) return false
        val hostPort = authority.substring(at + 1)
        return parseHostPortOrNull(hostPort) != null
    }

    private fun looksLikeNewFormatInput(trimmed: String): Boolean {
        if (ClashConfigParser.looksLikeYaml(trimmed)) return true
        if (trimmed.contains("\"endpoints\"", ignoreCase = true)) return true
        if (trimmed.contains("\"proxies\"")) return true
        if (looksLikeHttpProxyLink(trimmed)) return true
        if (trimmed.lineSequence().flatMap { it.trim().split(Regex("\\s+")).asSequence() }.any { looksLikeHttpProxyLink(it) }) return true
        return NEW_FORMAT_MARKERS.any { trimmed.contains(it, ignoreCase = true) }
    }

    fun parseText(input: String, sourceId: String): List<Profile> {
        val trimmed = input.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty()) throw SubscriptionException("Сервер вернул пустой ответ")

        // Rust core handles JSON, Xray and WireGuard text when libartisha_core.so is available.
        // Clash YAML, sing-box endpoints and extra proxy schemes are still handled by Kotlin below.
        if (!looksLikeNewFormatInput(trimmed)) {
            val rustProfiles = RustBridge.parseText(input, sourceId)
            if (rustProfiles != null) return rustProfiles
        }

        parseRecognized(trimmed, sourceId)?.let { return it }

        val decoded = Base64Codec.decodeToString(trimmed)
        if (!decoded.isNullOrBlank() && decoded != trimmed) {
            val decodedTrimmed = decoded.trim().removePrefix("\uFEFF")
            if (decodedTrimmed != trimmed) parseRecognized(decodedTrimmed, sourceId)?.let { return it }
        }

        throw SubscriptionException(
            "Формат не распознан. Поддерживаются ссылки подписок (HTTPS), share-ссылки VLESS, VMess, Trojan, Shadowsocks, " +
                "Hysteria / Hysteria2, TUIC, AnyTLS, SOCKS, HTTP, SSH, sing-box JSON, Clash / Mihomo YAML, base64- и plain-списки."
        )
    }

    private fun parseRecognized(text: String, sourceId: String): List<Profile>? {
        if (text.startsWith("{") || text.startsWith("[")) {
            val jsonProfiles = runCatching { parseJsonText(text, sourceId) }.getOrNull().orEmpty()
            if (jsonProfiles.isNotEmpty()) return jsonProfiles
        }
        val directProfiles = parseLinks(text, sourceId)
        if (directProfiles.isNotEmpty()) return directProfiles
        if (WireGuardConfigParser.looksLikeConfig(text)) {
            val wireGuardProfiles = WireGuardConfigParser.parse(text, sourceId)
            if (wireGuardProfiles.isNotEmpty()) return wireGuardProfiles
        }
        if (ClashConfigParser.looksLikeYaml(text)) {
            val yamlProfiles = ClashConfigParser.parseYaml(text, sourceId)
            if (yamlProfiles.isNotEmpty()) return yamlProfiles
        }
        return null
    }

    fun parseJsonText(text: String, sourceId: String): List<Profile> {
        val value = JSONTokener(text).nextValue()
        return when (value) {
            is JSONObject -> parseJsonObject(value, sourceId)
            is JSONArray -> parseJsonArray(value, sourceId)
            else -> throw SubscriptionException("Неизвестный формат JSON")
        }
    }

    private fun parseJsonObject(obj: JSONObject, sourceId: String): List<Profile> {
        val result = ArrayList<Profile>()
        if (XrayConfigParser.looksLikeXray(obj)) result.addAll(XrayConfigParser.parse(obj, sourceId))
        obj.optJSONArray("outbounds")?.let { result.addAll(parseOutboundsArray(it, sourceId)) }
        obj.optJSONArray("endpoints")?.let { result.addAll(parseEndpointsArray(it, sourceId)) }
        obj.optJSONArray("proxies")?.let { array ->
            result.addAll(parseOutboundsArray(array, sourceId))
            result.addAll(ClashConfigParser.parseJsonProxies(array, sourceId))
        }
        obj.optJSONArray("servers")?.let { result.addAll(parseSip008Servers(it, sourceId)) }
        if (result.isEmpty()) {
            val single = JSONArray().put(obj)
            result.addAll(parseOutboundsArray(single, sourceId))
            result.addAll(ClashConfigParser.parseJsonProxies(single, sourceId))
        }
        val profiles = result.distinctBy { it.id }
        if (profiles.isEmpty()) throw SubscriptionException("В конфигурации нет поддерживаемых прокси-профилей")
        return profiles
    }

    private fun parseJsonArray(array: JSONArray, sourceId: String): List<Profile> {
        val profiles = (parseOutboundsArray(array, sourceId) + ClashConfigParser.parseJsonProxies(array, sourceId)).distinctBy { it.id }
        if (profiles.isEmpty()) throw SubscriptionException("В списке нет поддерживаемых прокси-профилей")
        return profiles
    }

    /** SIP008 JSON (Shadowsocks subscription): {"version":1,"servers":[{server, server_port, method, password, remarks}]}. */
    private fun parseSip008Servers(array: JSONArray, sourceId: String): List<Profile> {
        val result = ArrayList<Profile>()
        val seen = HashSet<String>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val server = obj.optString("server").trim()
            val port = obj.optInt("server_port", obj.optInt("port", -1))
            val method = obj.optString("method").trim()
            if (server.isBlank() || port !in 1..65535 || method.isBlank()) continue
            val name = cleanProfileName(obj.optString("remarks").ifBlank { obj.optString("name").ifBlank { "Shadowsocks" } })
            val id = profileId(sourceId, name, "shadowsocks", server, port)
            if (!seen.add(id)) continue
            val outbound = JSONObject()
                .put("type", "shadowsocks")
                .put("tag", id)
                .put("server", server)
                .put("server_port", port)
                .put("method", method)
                .put("password", obj.optString("password"))
            obj.optString("plugin").takeIf { it.isNotBlank() }?.let { outbound.put("plugin", it) }
            obj.optString("plugin_opts").takeIf { it.isNotBlank() }?.let { outbound.put("plugin_opts", it) }
            result.add(Profile(id, name, "shadowsocks", server, port, outbound.toString(), sourceId))
        }
        return result
    }

    private fun parseOutboundsArray(array: JSONArray, sourceId: String): List<Profile> {
        val result = ArrayList<Profile>()
        val seen = HashSet<String>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val type = obj.optString("type").lowercase(Locale.US)
            if (type !in PROXY_TYPES || type == "wireguard") continue
            val server = obj.optString("server").trim()
            val port = obj.optInt("server_port", -1)
            if (server.isBlank() || port !in 1..65535) continue
            val name = cleanProfileName(obj.optString("tag"))
            val id = profileId(sourceId, name, type, server, port)
            if (!seen.add(id)) continue
            obj.put("tag", id)
            result.add(Profile(id, name, type, server, port, obj.toString(), sourceId))
        }
        return result
    }

    private fun parseEndpointsArray(array: JSONArray, sourceId: String): List<Profile> {
        val result = ArrayList<Profile>()
        val seen = HashSet<String>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val type = obj.optString("type").lowercase(Locale.US)
            if (type != "wireguard") continue
            val peer = obj.optJSONArray("peers")?.optJSONObject(0) ?: continue
            val server = peer.optString("address").trim()
            val port = peer.optInt("port", -1)
            if (server.isBlank() || port !in 1..65535) continue
            val name = cleanProfileName(obj.optString("tag"))
            val id = profileId(sourceId, name, type, server, port)
            if (!seen.add(id)) continue
            obj.put("tag", id)
            result.add(Profile(id, name, type, server, port, obj.toString(), sourceId))
        }
        return result
    }

    private fun parseLinks(text: String, sourceId: String): List<Profile> {
        val tokens = text.lineSequence()
            .flatMap { it.trim().split(Regex("\\s+")).asSequence() }
            .map { it.trim() }
            .filter { token -> SCHEMES.any { token.startsWith(it, ignoreCase = true) } || looksLikeHttpProxyLink(token) }
            .toList()
        if (tokens.isEmpty()) return emptyList()
        val result = ArrayList<Profile>()
        val seen = HashSet<String>()
        for (token in tokens) {
            val built = runCatching { parseLink(token, sourceId) }.getOrNull() ?: continue
            if (seen.add(built.first.id)) result.add(built.first)
        }
        return result
    }

    private fun parseLink(rawLink: String, sourceId: String): Pair<Profile, Unit> {
        val scheme = rawLink.substringBefore("://").lowercase(Locale.US)
        when (scheme) {
            "vmess" -> return parseVmess(rawLink, sourceId) to Unit
            "ss" -> return parseShadowsocks(rawLink, sourceId) to Unit
            "hysteria" -> return parseHysteriaLink(rawLink, sourceId) to Unit
            "socks", "socks5", "socks5h" -> return parseSocksHttpLink(rawLink, sourceId, socks = true) to Unit
            "http-proxy", "https-proxy" -> return parseSocksHttpLink(rawLink, sourceId, socks = false) to Unit
            "http", "https" -> {
                if (!looksLikeHttpProxyLink(rawLink)) throw SubscriptionException("Некорректная ссылка HTTP-прокси")
                return parseSocksHttpLink(rawLink, sourceId, socks = false) to Unit
            }
            "ssh" -> return parseSshLink(rawLink, sourceId) to Unit
        }

        val hashIndex = rawLink.indexOf('#')
        val name = cleanProfileName(if (hashIndex >= 0) percentDecode(rawLink.substring(hashIndex + 1)) else "Профиль")
        val withoutFragment = if (hashIndex >= 0) rawLink.substring(0, hashIndex) else rawLink
        val queryIndex = withoutFragment.indexOf('?')
        val query = if (queryIndex >= 0) parseQuery(withoutFragment.substring(queryIndex + 1)) else emptyMap()
        val body = withoutFragment.substringAfter("://").substringBefore("?")
        val atIndex = body.lastIndexOf('@')
        val userInfo: String
        val hostPort: Pair<String, Int>
        if (atIndex > 0) {
            userInfo = percentDecode(body.substring(0, atIndex))
            hostPort = parseHostPort(body.substring(atIndex + 1))
        } else if (scheme == "hysteria2" || scheme == "hy2") {
            // Some panels put the password in the query instead of the userinfo.
            userInfo = query["password"] ?: query["auth"] ?: ""
            if (userInfo.isBlank()) throw SubscriptionException("Некорректная ссылка Hysteria2")
            hostPort = parseHostPort(body)
        } else {
            throw SubscriptionException("Некорректная ссылка $scheme")
        }
        val host = hostPort.first
        val port = hostPort.second
        val secret = userInfo
        val normalizedType = when (scheme) {
            "hy2" -> "hysteria2"
            else -> scheme
        }
        val outbound = JSONObject()
            .put("type", normalizedType)
            .put("server", host)
            .put("server_port", port)

        when (normalizedType) {
            "vless" -> {
                outbound.put("uuid", secret)
                query["flow"]?.takeIf { it.isNotBlank() }?.let { outbound.put("flow", it) }
                val packetEncoding = query["packetEncoding"] ?: query["packet-encoding"] ?: "xudp"
                outbound.put("packet_encoding", if (packetEncoding in setOf("xudp", "packetaddr")) packetEncoding else "xudp")
                val security = query["security"]?.lowercase(Locale.US)
                val tls = buildTls(query, host, defaultEnabled = security == "tls" || security == "reality" || security == "xtls")
                tls?.let { outbound.put("tls", it) }
                buildTransport(query)?.let { outbound.put("transport", it) }
            }
            "trojan" -> {
                outbound.put("password", secret)
                val defaultTls = query["security"]?.lowercase(Locale.US) != "none"
                val tls = buildTls(query, host, defaultEnabled = defaultTls)
                tls?.let { outbound.put("tls", it) }
                buildTransport(query)?.let { outbound.put("transport", it) }
            }
            "hysteria2" -> {
                outbound.put("password", secret)
                val tls = buildTls(query, host, defaultEnabled = true, defaultAlpn = listOf("h3"))
                tls?.let { outbound.put("tls", it) }
                query["obfs"]?.takeIf { it.isNotBlank() }?.let { obfs ->
                    outbound.put("obfs", JSONObject().put("type", obfs).put("password", query["obfs-password"] ?: query["obfs_password"] ?: ""))
                }
                (query["upmbps"] ?: query["up_mbps"])?.toIntOrNull()?.let { outbound.put("up_mbps", it) }
                (query["downmbps"] ?: query["down_mbps"])?.toIntOrNull()?.let { outbound.put("down_mbps", it) }
                (query["mport"] ?: query["ports"])?.takeIf { it.isNotBlank() }?.let { ports ->
                    parsePortRanges(ports)?.let { outbound.put("server_ports", it) }
                }
            }
            "tuic" -> {
                val parts = secret.split(':', limit = 2)
                if (parts.size == 2) {
                    outbound.put("uuid", parts[0])
                    outbound.put("password", parts[1])
                } else {
                    outbound.put("uuid", parts[0])
                    query["password"]?.let { outbound.put("password", it) }
                }
                outbound.put("congestion_control", (query["congestion_control"] ?: query["congestion-controller"])?.takeIf { it.isNotBlank() } ?: "bbr")
                outbound.put("udp_relay_mode", (query["udp_relay_mode"] ?: query["udp-relay-mode"])?.takeIf { it.isNotBlank() } ?: "native")
                val tls = buildTls(query, host, defaultEnabled = true, defaultAlpn = listOf("h3"))
                tls?.let { outbound.put("tls", it) }
            }
            "anytls" -> {
                outbound.put("password", secret)
                val tls = buildTls(query, host, defaultEnabled = true)
                tls?.let { outbound.put("tls", it) }
            }
            else -> throw SubscriptionException("Протокол $scheme пока не поддерживается")
        }
        return finalize(outbound, name, normalizedType, host, port, sourceId) to Unit
    }

    private fun parseHysteriaLink(rawLink: String, sourceId: String): Profile {
        val hashIndex = rawLink.indexOf('#')
        val name = cleanProfileName(if (hashIndex >= 0) percentDecode(rawLink.substring(hashIndex + 1)) else "Hysteria")
        val withoutFragment = if (hashIndex >= 0) rawLink.substring(0, hashIndex) else rawLink
        val queryIndex = withoutFragment.indexOf('?')
        val query = if (queryIndex >= 0) parseQuery(withoutFragment.substring(queryIndex + 1)) else emptyMap()
        val body = withoutFragment.substringAfter("://").substringBefore("?")
        val at = body.lastIndexOf('@')
        val authFromUser = if (at > 0) percentDecode(body.substring(0, at)) else ""
        val hostPort = parseHostPort(if (at > 0) body.substring(at + 1) else body)
        val (host, port) = hostPort
        val outbound = JSONObject()
            .put("type", "hysteria")
            .put("server", host)
            .put("server_port", port)
            .put("up_mbps", (query["upmbps"] ?: query["up_mbps"])?.toIntOrNull() ?: 10)
            .put("down_mbps", (query["downmbps"] ?: query["down_mbps"])?.toIntOrNull() ?: 50)
        (query["auth"] ?: query["auth_str"] ?: authFromUser).takeIf { it.isNotBlank() }?.let { outbound.put("auth_str", it) }
        query["obfs"]?.takeIf { it.isNotBlank() && it != "none" }?.let { outbound.put("obfs", it) }
        buildTls(query, host, defaultEnabled = true)?.let { outbound.put("tls", it) }
        return finalize(outbound, name, "hysteria", host, port, sourceId)
    }

    private fun parseSocksHttpLink(rawLink: String, sourceId: String, socks: Boolean): Profile {
        val hashIndex = rawLink.indexOf('#')
        val name = cleanProfileName(if (hashIndex >= 0) percentDecode(rawLink.substring(hashIndex + 1)) else if (socks) "SOCKS" else "HTTP")
        val withoutFragment = if (hashIndex >= 0) rawLink.substring(0, hashIndex) else rawLink
        val queryIndex = withoutFragment.indexOf('?')
        val query = if (queryIndex >= 0) parseQuery(withoutFragment.substring(queryIndex + 1)) else emptyMap()
        val body = withoutFragment.substringAfter("://").substringBefore("?")
        val at = body.lastIndexOf('@')
        if (at <= 0) throw SubscriptionException("В ссылке прокси не указаны логин и пароль")
        var credentials = percentDecode(body.substring(0, at))
        if (':' !in credentials) {
            Base64Codec.decodeToString(credentials)?.takeIf { ':' in it }?.let { credentials = it }
        }
        val hostPort = parseHostPort(body.substring(at + 1))
        val (host, port) = hostPort
        val outbound = JSONObject()
            .put("type", if (socks) "socks" else "http")
            .put("server", host)
            .put("server_port", port)
        if (socks) outbound.put("version", "5")
        val parts = credentials.split(':', limit = 2)
        parts[0].takeIf { it.isNotBlank() }?.let { outbound.put("username", it) }
        parts.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { outbound.put("password", it) }
        val tlsRequested = query["tls"] == "1" || query["tls"] == "true" ||
            rawLink.startsWith("https://", ignoreCase = true) || rawLink.startsWith("https-proxy://", ignoreCase = true)
        if (tlsRequested) buildTls(query, host, defaultEnabled = true)?.let { outbound.put("tls", it) }
        return finalize(outbound, name, if (socks) "socks" else "http", host, port, sourceId)
    }

    private fun parseSshLink(rawLink: String, sourceId: String): Profile {
        val hashIndex = rawLink.indexOf('#')
        val name = cleanProfileName(if (hashIndex >= 0) percentDecode(rawLink.substring(hashIndex + 1)) else "SSH")
        val withoutFragment = if (hashIndex >= 0) rawLink.substring(0, hashIndex) else rawLink
        val queryIndex = withoutFragment.indexOf('?')
        val query = if (queryIndex >= 0) parseQuery(withoutFragment.substring(queryIndex + 1)) else emptyMap()
        val body = withoutFragment.substringAfter("://").substringBefore("?")
        val at = body.lastIndexOf('@')
        if (at <= 0) throw SubscriptionException("В SSH-ссылке не указан пользователь")
        val credentials = percentDecode(body.substring(0, at))
        val hostPort = parseHostPort(body.substring(at + 1))
        val (host, port) = hostPort
        val parts = credentials.split(':', limit = 2)
        if (parts[0].isBlank()) throw SubscriptionException("В SSH-ссылке не указан пользователь")
        val outbound = JSONObject()
            .put("type", "ssh")
            .put("server", host)
            .put("server_port", port)
            .put("user", parts[0])
        parts.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { outbound.put("password", it) }
        val privateKey = query["private_key"] ?: query["private-key"]
        if (!privateKey.isNullOrBlank()) {
            outbound.put("private_key", privateKey)
        } else {
            query["private_key_path"]?.takeIf { it.isNotBlank() }?.let { outbound.put("private_key_path", it) }
        }
        query["private_key_passphrase"]?.takeIf { it.isNotBlank() }?.let { outbound.put("private_key_passphrase", it) }
        query["host_key"]?.takeIf { it.isNotBlank() }?.let { outbound.put("host_key", it) }
        return finalize(outbound, name, "ssh", host, port, sourceId)
    }

    private fun buildTls(query: Map<String, String>, host: String, defaultEnabled: Boolean, defaultAlpn: List<String>? = null): JSONObject? {
        val security = query["security"]?.lowercase(Locale.US)
        val realityKey = query["pbk"]
        val enabled = when {
            security == "none" -> false
            security == "reality" -> true
            security == "tls" -> true
            security == "xtls" -> true
            realityKey != null -> true
            else -> defaultEnabled
        }
        if (!enabled) return null
        val tls = JSONObject().put("enabled", true)
        val serverName = query["sni"]?.takeIf { it.isNotBlank() }
            ?: query["peer"]?.takeIf { it.isNotBlank() }
            ?: query["servername"]?.takeIf { it.isNotBlank() }
            ?: host
        tls.put("server_name", serverName)
        val fingerprint = query["fp"] ?: query["fingerprint"]
        if (!fingerprint.isNullOrBlank()) {
            tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", fingerprint))
        }
        if (security == "reality" || !realityKey.isNullOrBlank()) {
            val reality = JSONObject().put("enabled", true).put("public_key", realityKey ?: "")
            reality.put("short_id", query["sid"] ?: "")
            tls.put("reality", reality)
            if (tls.optJSONObject("utls") == null) {
                tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", "chrome"))
            }
        }
        if (query["allowInsecure"] == "1" || query["insecure"] == "1" || query["allow_insecure"] == "1" ||
            query["allowInsecure"] == "true" || query["insecure"] == "true" || query["skip-cert-verify"] == "1"
        ) {
            tls.put("insecure", true)
        }
        val alpn = query["alpn"]?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: defaultAlpn
        if (!alpn.isNullOrEmpty()) tls.put("alpn", JSONArray(alpn))
        return tls
    }

    private fun buildTransport(query: Map<String, String>): JSONObject? {
        val type = (query["type"] ?: query["network"] ?: query["transport"] ?: "tcp").lowercase(Locale.US)
        if (type in setOf("tcp", "none", "raw", "")) return null
        val transport = JSONObject().put("type", if (type == "h2") "http" else type)
        when (type) {
            "ws" -> {
                transport.put("path", query["path"]?.takeIf { it.isNotBlank() } ?: "/")
                val host = query["host"]
                if (!host.isNullOrBlank()) transport.put("headers", JSONObject().put("Host", host))
                query["ed"]?.toIntOrNull()?.let { transport.put("max_early_data", it) }
                query["eh"]?.takeIf { it.isNotBlank() }?.let { transport.put("early_data_header_name", it) }
            }
            "grpc" -> {
                transport.put("service_name", query["serviceName"] ?: query["service_name"] ?: query["path"] ?: "")
            }
            "httpupgrade" -> {
                transport.put("path", query["path"] ?: "/")
                transport.put("host", query["host"] ?: "")
            }
            "http", "h2" -> {
                transport.put("path", query["path"]?.takeIf { it.isNotBlank() } ?: "/")
                val hosts = query["host"]?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
                if (!hosts.isNullOrEmpty()) transport.put("host", JSONArray(hosts))
            }
            "quic" -> Unit
            else -> return null
        }
        return transport
    }

    private fun parseVmess(rawLink: String, sourceId: String): Profile {
        val payload = rawLink.substringAfter("://").substringBefore('#')
        val decoded = Base64Codec.decodeToString(payload)
        val json = decoded?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (json == null || json.optString("add").isBlank()) return parseVmessUri(rawLink, sourceId)
        val host = json.optString("add").trim()
        val port = json.optString("port").toIntOrNull() ?: throw SubscriptionException("Некорректный порт VMess")
        val name = cleanProfileName(json.optString("ps"))
        val transportType = json.optString("net").lowercase(Locale.US)
        val tlsEnabled = json.optString("tls").lowercase(Locale.US).let { it == "tls" || it == "reality" }
        val outbound = JSONObject()
            .put("type", "vmess")
            .put("server", host)
            .put("server_port", port)
            .put("uuid", json.optString("id"))
            .put("security", json.optString("scy").ifBlank { "auto" })
            .put("alter_id", json.optString("aid").toIntOrNull() ?: 0)
        if (tlsEnabled) {
            val tls = JSONObject().put("enabled", true).put("server_name", json.optString("sni").ifBlank { host })
            if (json.optBoolean("allowInsecure", false) || json.optBoolean("skip-cert-verify", false) ||
                json.optString("allowInsecure") == "1" || json.optString("skip-cert-verify") == "true"
            ) {
                tls.put("insecure", true)
            }
            if (json.optString("alpn").isNotBlank()) {
                tls.put("alpn", JSONArray(json.optString("alpn").split(',').map { it.trim() }.filter { it.isNotEmpty() }))
            }
            val fingerprint = json.optString("fp").ifBlank { json.optString("fingerprint") }
            if (fingerprint.isNotBlank()) {
                tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", fingerprint))
            }
            outbound.put("tls", tls)
        }
        if (transportType.isNotBlank() && transportType != "tcp") {
            val t = JSONObject().put("type", transportType)
            val path = json.optString("path")
            val hostHeader = json.optString("host")
            when (transportType) {
                "ws" -> {
                    t.put("path", path.ifBlank { "/" })
                    if (hostHeader.isNotBlank()) t.put("headers", JSONObject().put("Host", hostHeader))
                }
                "grpc" -> t.put("service_name", path)
                "httpupgrade" -> {
                    t.put("path", path.ifBlank { "/" })
                    t.put("host", hostHeader)
                }
                "h2", "http" -> {
                    t.put("type", "http")
                    t.put("path", path.ifBlank { "/" })
                    if (hostHeader.isNotBlank()) t.put("host", JSONArray(hostHeader.split(',').map { it.trim() }))
                }
                else -> return finalize(outbound, name, "vmess", host, port, sourceId)
            }
            outbound.put("transport", t)
        }
        return finalize(outbound, name, "vmess", host, port, sourceId)
    }

    /** VMessAEAD / Xray-style URI: vmess://uuid@host:port?security=tls&type=ws&path=/…&sni=…#name */
    private fun parseVmessUri(rawLink: String, sourceId: String): Profile {
        val hashIndex = rawLink.indexOf('#')
        val name = cleanProfileName(if (hashIndex >= 0) percentDecode(rawLink.substring(hashIndex + 1)) else "VMess")
        val withoutFragment = if (hashIndex >= 0) rawLink.substring(0, hashIndex) else rawLink
        val queryIndex = withoutFragment.indexOf('?')
        val query = if (queryIndex >= 0) parseQuery(withoutFragment.substring(queryIndex + 1)) else emptyMap()
        val body = withoutFragment.substringAfter("://").substringBefore("?")
        val at = body.lastIndexOf('@')
        if (at <= 0) throw SubscriptionException("Некорректная ссылка VMess")
        val uuid = percentDecode(body.substring(0, at))
        val hostPort = parseHostPort(body.substring(at + 1))
        val (host, port) = hostPort
        val outbound = JSONObject()
            .put("type", "vmess")
            .put("server", host)
            .put("server_port", port)
            .put("uuid", uuid)
            .put("security", query["encryption"]?.takeIf { it.isNotBlank() } ?: query["scy"]?.takeIf { it.isNotBlank() } ?: "auto")
            .put("alter_id", query["alterId"]?.toIntOrNull() ?: query["aid"]?.toIntOrNull() ?: 0)
        val security = query["security"]?.lowercase(Locale.US)
        buildTls(query, host, defaultEnabled = security == "tls" || security == "reality")?.let { outbound.put("tls", it) }
        buildTransport(query)?.let { outbound.put("transport", it) }
        return finalize(outbound, name, "vmess", host, port, sourceId)
    }

    private fun parseShadowsocks(rawLink: String, sourceId: String): Profile {
        val fragmentIndex = rawLink.indexOf('#')
        val name = cleanProfileName(if (fragmentIndex >= 0) percentDecode(rawLink.substring(fragmentIndex + 1)) else "Shadowsocks")
        val base = if (fragmentIndex >= 0) rawLink.substring(0, fragmentIndex) else rawLink
        val bodyAndQuery = base.substringAfter("://")
        val body = bodyAndQuery.substringBefore('?')
        val query = if (bodyAndQuery.contains('?')) parseQuery(bodyAndQuery.substringAfter('?')) else emptyMap()
        var method: String
        var password: String
        var host: String
        var port: Int
        if (body.contains('@')) {
            val at = body.lastIndexOf('@')
            var userInfo = percentDecode(body.substring(0, at))
            if (!userInfo.contains(':')) {
                userInfo = Base64Codec.decodeToString(userInfo) ?: userInfo
            }
            val split = userInfo.split(':', limit = 2)
            if (split.size != 2) throw SubscriptionException("Некорректные данные Shadowsocks")
            method = split[0]
            password = split[1]
            val hostPort = parseHostPort(body.substring(at + 1))
            host = hostPort.first
            port = hostPort.second
        } else {
            val decoded = Base64Codec.decodeToString(percentDecode(body)) ?: throw SubscriptionException("Некорректная ссылка Shadowsocks")
            val at = decoded.lastIndexOf('@')
            if (at <= 0) throw SubscriptionException("Некорректная ссылка Shadowsocks")
            val creds = decoded.substring(0, at).split(':', limit = 2)
            if (creds.size != 2) throw SubscriptionException("Некорректные данные Shadowsocks")
            method = creds[0]
            password = creds[1]
            val hostPort = parseHostPort(decoded.substring(at + 1))
            host = hostPort.first
            port = hostPort.second
        }
        val outbound = JSONObject()
            .put("type", "shadowsocks")
            .put("server", host)
            .put("server_port", port)
            .put("method", method)
            .put("password", password)
        query["plugin"]?.takeIf { it.isNotBlank() }?.let { plugin ->
            val pluginName = plugin.substringBefore(';')
            val opts = plugin.substringAfter(';', "")
            outbound.put("plugin", pluginName)
            if (opts.isNotBlank()) outbound.put("plugin_opts", opts)
        }
        return finalize(outbound, name, "shadowsocks", host, port, sourceId)
    }

    private fun finalize(outbound: JSONObject, name: String, type: String, host: String, port: Int, sourceId: String): Profile {
        val id = profileId(sourceId, name, type, host, port)
        outbound.put("tag", id)
        return Profile(id, name, type, host, port, outbound.toString(), sourceId)
    }

    private fun parseHostPort(value: String): Pair<String, Int> {
        val cleaned = value.trim().trimEnd('/')
        val host: String
        val portText: String
        if (cleaned.startsWith("[")) {
            val close = cleaned.indexOf(']')
            if (close <= 0 || close + 1 >= cleaned.length || cleaned[close + 1] != ':') throw SubscriptionException("Некорректный адрес сервера")
            host = cleaned.substring(1, close)
            portText = cleaned.substring(close + 2)
        } else {
            val colon = cleaned.lastIndexOf(':')
            if (colon <= 0) throw SubscriptionException("В ссылке не указан порт сервера")
            host = cleaned.substring(0, colon)
            portText = cleaned.substring(colon + 1)
        }
        val port = portText.toIntOrNull() ?: throw SubscriptionException("Некорректный порт сервера")
        if (host.isBlank() || port !in 1..65535) throw SubscriptionException("Некорректный адрес или порт сервера")
        return host to port
    }

    private fun parseHostPortOrNull(value: String): Pair<String, Int>? = runCatching { parseHostPort(value) }.getOrNull()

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

    private fun parseQuery(query: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        for (pair in query.split('&')) {
            if (pair.isBlank()) continue
            val key = percentDecode(pair.substringBefore('='))
            val value = percentDecode(pair.substringAfter('=', ""))
            map[key] = value
        }
        return map
    }

    private fun percentDecode(value: String): String {
        if ('%' !in value) return value
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '%' && i + 2 < value.length) {
                val hex = value.substring(i + 1, i + 3).toIntOrNull(16)
                if (hex != null) {
                    out.write(hex)
                    i += 3
                    continue
                }
            }
            out.write(ch.toString().toByteArray(Charsets.UTF_8))
            i++
        }
        return out.toByteArray().toString(Charsets.UTF_8)
    }

    fun profileId(sourceId: String, name: String, type: String, server: String, port: Int): String {
        val material = "$sourceId\u0000$name\u0000${type.lowercase(Locale.US)}\u0000${server.lowercase(Locale.US)}\u0000$port"
        return sha256(material).take(14)
    }

    fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun suggestTitle(url: String, body: String): String {
        val host = runCatching { URI(url).host }.getOrNull().orEmpty()
        if (host.contains("artisha", ignoreCase = true)) return "Artisha Connect"
        if (body.trimStart().startsWith("{")) {
            runCatching {
                val remarks = JSONObject(body).optString("remarks").trim()
                if (remarks.isNotBlank()) return remarks.take(42)
            }
        }
        return host.removePrefix("www.").ifBlank { "Подписка" }.take(42)
    }

    suspend fun fetch(rawInput: String, customTitle: String?): ParsedSubscription = withContext(Dispatchers.IO) {
        val input = rawInput.trim()
        if (input.isEmpty()) throw SubscriptionException("Вставьте ссылку на подписку, конфиг или выберите файл")
        if (!looksLikeRemoteUrl(input) || looksLikeHttpProxyLink(input)) {
            val sourceId = "local-" + sha256(input).take(12)
            val profiles = parseText(input, sourceId)
            val title = customTitle?.trim()?.takeIf { it.isNotEmpty() } ?: "Мой профиль"
            return@withContext ParsedSubscription(title, null, profiles, isLocal = true)
        }
        val uri = runCatching { URI(input) }.getOrNull() ?: throw SubscriptionException("Некорректная ссылка")
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            throw SubscriptionException("Ссылка должна начинаться с https:// — подписка содержит секретный ключ")
        }
        if (uri.host.isNullOrBlank()) throw SubscriptionException("В ссылке не указан адрес сервера")
        val sourceId = "sub-" + sha256(input).take(12)
        var downloaded: DownloadedSubscription? = null
        val profiles = try {
            downloaded = downloadSubscriptionText(input, "ArtishaConnect/1.7 (sing-box 1.14.10)")
            parseText(downloaded.text, sourceId)
        } catch (e: SubscriptionException) {
            // Many panels switch their payload format based on User-Agent. Ask once more as Clash
            // Meta if the primary answer was HTML, empty, or otherwise not recognized.
            val fallbackDownload = runCatching { downloadSubscriptionText(input, "clash.meta/1.19.0") }.getOrNull()
            val fallback = fallbackDownload?.let { runCatching { parseText(it.text, sourceId) }.getOrNull() }
            if (fallback != null && fallbackDownload != null) {
                downloaded = fallbackDownload
                fallback
            } else {
                throw e
            }
        }
        val title = customTitle?.trim()?.takeIf { it.isNotEmpty() } ?: suggestTitle(input, downloaded?.text.orEmpty())
        ParsedSubscription(title, input, profiles, isLocal = false, remote = downloaded?.remote ?: SubscriptionRemoteMeta())
    }

    private data class DownloadedSubscription(val text: String, val remote: SubscriptionRemoteMeta)

    private fun downloadSubscriptionText(url: String, userAgent: String): DownloadedSubscription {
        val connection = try {
            (URL(url).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "application/json, application/yaml, text/yaml, text/plain, */*")
                setRequestProperty("Cache-Control", "no-cache")
            }
        } catch (e: IOException) {
            throw SubscriptionException("Не удалось открыть ссылку подписки")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw SubscriptionException("Сервер подписки ответил HTTP $code")
            val finalUrl = connection.url.toString()
            if (finalUrl.startsWith("http://", ignoreCase = true)) {
                throw SubscriptionException("Подписка перенаправлена на незащищённый HTTP")
            }
            val rawBytes = connection.inputStream.use { readLimitedBytes(it) }
            val bytes = if (rawBytes.size >= 2 && rawBytes[0] == 0x1f.toByte() && rawBytes[1] == 0x8b.toByte()) {
                GZIPInputStream(ByteArrayInputStream(rawBytes)).use { readLimitedBytes(it) }
            } else {
                rawBytes
            }
            val remote = parseRemoteMetadata(
                userinfo = connection.getHeaderField("Subscription-Userinfo"),
                updateInterval = connection.getHeaderField("Profile-Update-Interval"),
            )
            return DownloadedSubscription(bytes.toString(Charsets.UTF_8), remote)
        } catch (e: SubscriptionException) {
            throw e
        } catch (e: IOException) {
            throw SubscriptionException("Не удалось загрузить подписку. Проверьте соединение и ссылку.")
        } finally {
            connection.disconnect()
        }
    }

    internal fun parseRemoteMetadata(userinfo: String?, updateInterval: String?): SubscriptionRemoteMeta {
        RustBridge.parseRemoteMetadata(userinfo.orEmpty(), updateInterval.orEmpty())?.let { return it }
        var upload = 0L
        var download = 0L
        var total = 0L
        var expire = 0L
        userinfo.orEmpty().split(';').forEach { part ->
            val separator = part.indexOf('=')
            if (separator <= 0) return@forEach
            val key = part.substring(0, separator).trim().lowercase()
            val value = part.substring(separator + 1).trim().toLongOrNull() ?: return@forEach
            when (key) {
                "upload" -> upload = value.coerceAtLeast(0)
                "download" -> download = value.coerceAtLeast(0)
                "total" -> total = value.coerceAtLeast(0)
                "expire" -> expire = value.coerceAtLeast(0)
            }
        }
        val interval = updateInterval?.trim()?.toDoubleOrNull()?.toInt()?.takeIf { it in 1..720 } ?: 24
        return SubscriptionRemoteMeta(
            usedBytes = (upload + download).coerceAtLeast(0),
            totalBytes = total,
            expiresAt = if (expire > 0) expire * 1000L else 0L,
            updateIntervalHours = interval,
        )
    }

    private fun readLimitedBytes(stream: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            total += count
            if (total > 5 * 1024 * 1024) throw SubscriptionException("Ответ подписки слишком большой")
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }
}
