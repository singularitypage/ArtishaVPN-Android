package com.artisha.vpn.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Parses a standard WireGuard wg-quick .conf text ([Interface] + one or more [Peer] sections)
 * into a sing-box WireGuard endpoint Profile.
 */
internal object WireGuardConfigParser {
    private val interfaceHeader = Regex("(?im)^\\s*\\[Interface]\\s*$")
    private val peerHeader = Regex("(?im)^\\s*\\[Peer]\\s*$")

    fun looksLikeConfig(text: String): Boolean = interfaceHeader.containsMatchIn(text) && peerHeader.containsMatchIn(text)

    fun parse(text: String, sourceId: String, profileName: String? = null): List<Profile> {
        val sections = ArrayList<Pair<String, MutableMap<String, String>>>()
        var currentKey: String? = null
        var current: MutableMap<String, String>? = null

        for (rawLine in text.lineSequence()) {
            val line = rawLine.substringBefore('#').substringBefore(';').trim()
            if (line.isEmpty()) continue
            if (line.startsWith("[") && line.endsWith("]")) {
                currentKey = line.substring(1, line.length - 1).trim().lowercase(Locale.US)
                current = LinkedHashMap()
                sections.add(currentKey to current)
            } else if (current != null) {
                val eq = line.indexOf('=')
                if (eq > 0) {
                    current[line.substring(0, eq).trim().lowercase(Locale.US)] = line.substring(eq + 1).trim()
                }
            }
        }

        val iface = sections.firstOrNull { it.first == "interface" }?.second
            ?: throw SubscriptionException("В WireGuard-конфиге нет секции [Interface]")
        val peers = sections.filter { it.first == "peer" }.map { it.second }
        if (peers.isEmpty()) throw SubscriptionException("В WireGuard-конфиге нет секции [Peer]")

        val privateKey = iface["privatekey"].orEmpty().ifBlank { throw SubscriptionException("В WireGuard-конфиге нет PrivateKey") }
        val addresses = iface["address"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.map(::withPrefix)
        if (addresses.isEmpty()) throw SubscriptionException("В WireGuard-конфиге нет Address")

        val endpointPeers = JSONArray()
        var firstHost = ""
        var firstPort = 0
        for (peer in peers) {
            val publicKey = peer["publickey"].orEmpty()
            if (publicKey.isBlank()) continue
            val endpoint = peer["endpoint"].orEmpty()
            val hostPort = splitEndpoint(endpoint) ?: continue
            if (firstHost.isBlank()) {
                firstHost = hostPort.first
                firstPort = hostPort.second
            }
            val jsonPeer = JSONObject()
                .put("address", hostPort.first)
                .put("port", hostPort.second)
                .put("public_key", publicKey)
                .put("allowed_ips", JSONArray().put("0.0.0.0/0").put("::/0"))
            peer["presharedkey"]?.takeIf { it.isNotBlank() }?.let { jsonPeer.put("pre_shared_key", it) }
            peer["persistentkeepalive"]?.trim()?.toIntOrNull()?.takeIf { it > 0 }?.let { jsonPeer.put("persistent_keepalive_interval", it) }
            endpointPeers.put(jsonPeer)
        }
        if (firstHost.isBlank() || firstPort !in 1..65535) {
            throw SubscriptionException("В WireGuard-конфиге не указан корректный Endpoint")
        }

        val endpoint = JSONObject()
            .put("type", "wireguard")
            .put("address", JSONArray(addresses))
            .put("private_key", privateKey)
            .put("peers", endpointPeers)
        iface["mtu"]?.trim()?.toIntOrNull()?.takeIf { it in 576..65535 }?.let { endpoint.put("mtu", it) }

        val name = cleanProfileName(profileName?.takeIf { it.isNotBlank() } ?: "WireGuard")
        val id = SubscriptionParser.profileId(sourceId, name, "wireguard", firstHost, firstPort)
        endpoint.put("tag", id)
        return listOf(Profile(id, name, "wireguard", firstHost, firstPort, endpoint.toString(), sourceId))
    }

    private fun withPrefix(address: String): String {
        if ('/' in address) return address
        return if (':' in address) "$address/128" else "$address/32"
    }

    private fun splitEndpoint(raw: String): Pair<String, Int>? {
        val value = raw.trim().trimEnd('/')
        if (value.isEmpty()) return null
        val host: String
        val portText: String
        if (value.startsWith("[")) {
            val close = value.indexOf(']')
            if (close <= 0 || close + 1 >= value.length || value[close + 1] != ':') return null
            host = value.substring(1, close)
            portText = value.substring(close + 2)
        } else {
            val colon = value.lastIndexOf(':')
            if (colon <= 0) return null
            host = value.substring(0, colon)
            portText = value.substring(colon + 1)
            if (':' in host) return null
        }
        val port = portText.toIntOrNull() ?: return null
        if (host.isBlank() || port !in 1..65535) return null
        return host to port
    }
}
