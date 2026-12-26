package com.artisha.vpn.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Converts ordinary Xray JSON client configurations (outbounds with "protocol" + "settings" +
 * optional "streamSettings") into Artisha Connect profiles. This is an import converter for configs
 * whose transport is also supported by the bundled sing-box core — it is not an Xray runtime.
 */
internal object XrayConfigParser {
    private val SUPPORTED = setOf("vless", "vmess", "trojan", "shadowsocks", "socks", "http")

    fun looksLikeXray(root: JSONObject): Boolean {
        val outbounds = root.optJSONArray("outbounds") ?: return false
        for (i in 0 until outbounds.length()) {
            val obj = outbounds.optJSONObject(i) ?: continue
            if (obj.has("protocol") && obj.has("settings")) return true
        }
        return false
    }

    fun parse(root: JSONObject, sourceId: String): List<Profile> {
        val outbounds = root.optJSONArray("outbounds") ?: return emptyList()
        val result = ArrayList<Profile>()
        val seen = HashSet<String>()
        for (i in 0 until outbounds.length()) {
            val obj = outbounds.optJSONObject(i) ?: continue
            val profile = runCatching { convert(obj, sourceId) }.getOrNull() ?: continue
            if (seen.add(profile.id)) result.add(profile)
        }
        return result
    }

    private fun convert(obj: JSONObject, sourceId: String): Profile? {
        val protocol = obj.optString("protocol").lowercase(Locale.US)
        if (protocol !in SUPPORTED) return null
        val settings = obj.optJSONObject("settings") ?: return null
        val name = cleanProfileName(obj.optString("tag").ifBlank { protocol.uppercase(Locale.US) })
        val stream = obj.optJSONObject("streamSettings")

        return when (protocol) {
            "vless" -> {
                val vnext = settings.optJSONArray("vnext")?.optJSONObject(0) ?: return null
                val user = vnext.optJSONArray("users")?.optJSONObject(0) ?: return null
                val address = vnext.optString("address").trim()
                val port = vnext.optInt("port", -1)
                if (address.isBlank() || port !in 1..65535) return null
                val outbound = JSONObject()
                    .put("type", "vless")
                    .put("server", address)
                    .put("server_port", port)
                    .put("uuid", user.optString("id"))
                    .put("packet_encoding", "xudp")
                user.optString("flow").takeIf { it.isNotBlank() }?.let { outbound.put("flow", it) }
                applyStream(outbound, stream, address)
                finalize(outbound, name, "vless", address, port, sourceId)
            }
            "vmess" -> {
                val vnext = settings.optJSONArray("vnext")?.optJSONObject(0) ?: return null
                val user = vnext.optJSONArray("users")?.optJSONObject(0) ?: return null
                val address = vnext.optString("address").trim()
                val port = vnext.optInt("port", -1)
                if (address.isBlank() || port !in 1..65535) return null
                val outbound = JSONObject()
                    .put("type", "vmess")
                    .put("server", address)
                    .put("server_port", port)
                    .put("uuid", user.optString("id"))
                    .put("security", user.optString("security").ifBlank { "auto" })
                    .put("alter_id", user.optInt("alterId", 0))
                applyStream(outbound, stream, address)
                finalize(outbound, name, "vmess", address, port, sourceId)
            }
            "trojan" -> {
                val server = settings.optJSONArray("servers")?.optJSONObject(0) ?: return null
                val address = server.optString("address").trim()
                val port = server.optInt("port", -1)
                if (address.isBlank() || port !in 1..65535) return null
                val outbound = JSONObject()
                    .put("type", "trojan")
                    .put("server", address)
                    .put("server_port", port)
                    .put("password", server.optString("password"))
                applyStream(outbound, stream, address, tlsDefault = true)
                finalize(outbound, name, "trojan", address, port, sourceId)
            }
            "shadowsocks" -> {
                val server = settings.optJSONArray("servers")?.optJSONObject(0) ?: return null
                val address = server.optString("address").trim()
                val port = server.optInt("port", -1)
                if (address.isBlank() || port !in 1..65535) return null
                val outbound = JSONObject()
                    .put("type", "shadowsocks")
                    .put("server", address)
                    .put("server_port", port)
                    .put("method", server.optString("method"))
                    .put("password", server.optString("password"))
                server.optString("plugin").takeIf { it.isNotBlank() }?.let { outbound.put("plugin", it) }
                server.optString("plugin_opts").takeIf { it.isNotBlank() }?.let { outbound.put("plugin_opts", it) }
                finalize(outbound, name, "shadowsocks", address, port, sourceId)
            }
            "socks", "http" -> {
                val server = settings.optJSONArray("servers")?.optJSONObject(0) ?: return null
                val address = server.optString("address").trim()
                val port = server.optInt("port", -1)
                if (address.isBlank() || port !in 1..65535) return null
                val outbound = JSONObject()
                    .put("type", protocol)
                    .put("server", address)
                    .put("server_port", port)
                if (protocol == "socks") outbound.put("version", "5")
                val user = server.optJSONArray("users")?.optJSONObject(0)
                if (user != null) {
                    user.optString("user").takeIf { it.isNotBlank() }?.let { outbound.put("username", it) }
                    user.optString("pass").takeIf { it.isNotBlank() }?.let { outbound.put("password", it) }
                } else {
                    settings.optJSONObject("auth")?.let { auth ->
                        auth.optString("user").takeIf { it.isNotBlank() }?.let { outbound.put("username", it) }
                        auth.optString("pass").takeIf { it.isNotBlank() }?.let { outbound.put("password", it) }
                    }
                }
                applyStream(outbound, stream, address, onlyTls = true)
                finalize(outbound, name, protocol, address, port, sourceId)
            }
            else -> null
        }
    }

    private fun applyStream(outbound: JSONObject, stream: JSONObject?, address: String, tlsDefault: Boolean = false, onlyTls: Boolean = false) {
        if (stream == null) {
            if (tlsDefault && !onlyTls) {
                outbound.put("tls", JSONObject().put("enabled", true).put("server_name", address))
            }
            return
        }
        val security = stream.optString("security").lowercase(Locale.US)
        if (security == "tls" || security == "reality" || (tlsDefault && security != "none")) {
            val tls = JSONObject().put("enabled", true)
            val tlsSettings = stream.optJSONObject("tlsSettings")
            val reality = stream.optJSONObject("realitySettings")
            val serverName = reality?.optString("serverName").orEmpty().ifBlank { tlsSettings?.optString("serverName").orEmpty() }.ifBlank { address }
            tls.put("server_name", serverName)
            if (tlsSettings?.optBoolean("allowInsecure", false) == true || reality?.optBoolean("allowInsecure", false) == true) {
                tls.put("insecure", true)
            }
            (tlsSettings?.optJSONArray("alpn"))?.let { alpn ->
                if (alpn.length() > 0) tls.put("alpn", alpn)
            }
            val fingerprint = tlsSettings?.optString("fingerprint").orEmpty().ifBlank { reality?.optString("fingerprint").orEmpty() }
            if (reality != null) {
                val publicKey = reality.optString("publicKey")
                if (publicKey.isNotBlank()) {
                    tls.put("reality", JSONObject().put("enabled", true).put("public_key", publicKey).put("short_id", reality.optString("shortId")))
                    tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", fingerprint.ifBlank { "chrome" }))
                }
            } else if (fingerprint.isNotBlank()) {
                tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", fingerprint))
            }
            if (!onlyTls) outbound.put("tls", tls) else if (tls.optJSONObject("reality") == null) outbound.put("tls", tls)
        }

        if (onlyTls) return
        val network = stream.optString("network").lowercase(Locale.US).ifBlank { "tcp" }
        when (network) {
            "tcp", "raw" -> Unit
            "ws" -> {
                val ws = stream.optJSONObject("wsSettings")
                val transport = JSONObject().put("type", "ws").put("path", ws?.optString("path").orEmpty().ifBlank { "/" })
                val host = ws?.optJSONObject("headers")?.optString("Host").orEmpty().ifBlank { ws?.optString("host").orEmpty() }
                if (host.isNotBlank()) transport.put("headers", JSONObject().put("Host", host))
                outbound.put("transport", transport)
            }
            "grpc" -> {
                val grpc = stream.optJSONObject("grpcSettings")
                outbound.put("transport", JSONObject().put("type", "grpc").put("service_name", grpc?.optString("serviceName").orEmpty()))
            }
            "http" -> {
                val http = stream.optJSONObject("httpSettings")
                val transport = JSONObject().put("type", "http").put("path", http?.optString("path").orEmpty().ifBlank { "/" })
                val hosts = http?.optJSONArray("host")
                if (hosts != null && hosts.length() > 0) transport.put("host", hosts)
                outbound.put("transport", transport)
            }
            "httpupgrade" -> {
                val upgrade = stream.optJSONObject("httpupgradeSettings")
                outbound.put(
                    "transport",
                    JSONObject()
                        .put("type", "httpupgrade")
                        .put("path", upgrade?.optString("path").orEmpty().ifBlank { "/" })
                        .put("host", upgrade?.optString("host").orEmpty()),
                )
            }
            else -> Unit
        }
    }

    private fun finalize(outbound: JSONObject, name: String, type: String, host: String, port: Int, sourceId: String): Profile {
        val id = SubscriptionParser.profileId(sourceId, name, type, host, port)
        outbound.put("tag", id)
        return Profile(id, name, type, host, port, outbound.toString(), sourceId)
    }
}
