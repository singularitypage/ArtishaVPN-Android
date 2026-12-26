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

class ImportFormatsTest {
    private val sourceId = "sub-formats000001"

    private fun sampleClashYaml(): String = """
        port: 7890
        socks-port: 7891
        mode: rule
        proxies:
          - name: "VLESS Reality"
            type: vless
            server: vless.example.org
            port: 443
            uuid: 11111111-1111-4111-8111-111111111111
            tls: true
            flow: xtls-rprx-vision
            servername: example.com
            client-fingerprint: chrome
            reality-opts:
              public-key: AQIDBAUGBwgJCgsMDQ4PEBESExQVFhcYGRobHB0eHyA
              short-id: ab12
            network: tcp
          - name: "VMess WS"
            type: vmess
            server: vmess.example.org
            port: 8443
            uuid: 11111111-1111-4111-8111-111111111111
            alterId: 0
            cipher: auto
            tls: true
            servername: cdn.example.com
            network: ws
            ws-opts:
              path: "/vmess"
              headers:
                Host: cdn.example.com
          - name: "Trojan TLS"
            type: trojan
            server: trojan.example.org
            port: 443
            password: "dummy-trojan-pass"
            sni: trojan.example.org
            skip-cert-verify: true
          - name: "Shadowsocks"
            type: ss
            server: ss.example.org
            port: 8388
            cipher: aes-256-gcm
            password: "dummy-ss-pass"
            plugin: obfs
            plugin-opts:
              mode: tls
              host: obfs.example.org
          - name: "Hysteria2"
            type: hysteria2
            server: hy2.example.org
            port: 8443
            password: "dummy-hy2-pass"
            obfs: salamander
            obfs-password: "dummy-obfs-pass"
            sni: hy2.example.org
            skip-cert-verify: true
            up: "50 Mbps"
            down: "200 Mbps"
            ports: "20000-20010,30000-30010"
          - name: "Hysteria v1"
            type: hysteria
            server: hy1.example.org
            port: 36712
            auth-str: "dummy-hy1-auth"
            up: "20 Mbps"
            down: "80 Mbps"
            obfs: xplus
            sni: hy1.example.org
            skip-cert-verify: true
          - name: "TUIC"
            type: tuic
            server: tuic.example.org
            port: 10443
            uuid: 22222222-2222-4222-8222-222222222222
            password: "dummy-tuic-pass"
            congestion-controller: bbr
            udp-relay-mode: native
            sni: tuic.example.org
            alpn: [h3]
            skip-cert-verify: true
          - name: "AnyTLS"
            type: anytls
            server: anytls.example.org
            port: 443
            password: "dummy-anytls-pass"
            sni: anytls.example.org
          - name: "SOCKS5"
            type: socks5
            server: socks.example.org
            port: 1080
            username: user
            password: pass
          - name: "HTTP proxy"
            type: http
            server: http.example.org
            port: 8080
            username: huser
            password: hpass
            tls: false
          - name: "WireGuard"
            type: wireguard
            server: wg.example.org
            port: 51820
            ip: 172.16.0.2
            ipv6: "fd01::2"
            private-key: ISIjJCUmJygpKissLS4vMDEyMzQ1Njc4OTo7PD0+P0A=
            public-key: QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVpbXF1eX2A=
            pre-shared-key: YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXp7fH1+f4A=
            reserved: [1, 2, 3]
            mtu: 1420
        proxy-groups:
          - name: Proxy
            type: select
            proxies: [VLESS Reality, VMess WS]
        rules:
          - MATCH,Proxy
    """.trimIndent()

    @Test
    fun parsesClashYamlWithAllSupportedProxyTypes() {
        val profiles = SubscriptionParser.parseText(sampleClashYaml(), sourceId)
        assertEquals(11, profiles.size)
        assertEquals(
            listOf("vless", "vmess", "trojan", "shadowsocks", "hysteria2", "hysteria", "tuic", "anytls", "socks", "http", "wireguard"),
            profiles.map { it.type },
        )

        val vless = profiles[0].outbound!!
        assertEquals("VLESS Reality", profiles[0].name)
        assertEquals("11111111-1111-4111-8111-111111111111", vless.getString("uuid"))
        assertEquals("xtls-rprx-vision", vless.getString("flow"))
        assertTrue(vless.getJSONObject("tls").getBoolean("enabled"))
        assertEquals("AQIDBAUGBwgJCgsMDQ4PEBESExQVFhcYGRobHB0eHyA", vless.getJSONObject("tls").getJSONObject("reality").getString("public_key"))
        assertEquals("ab12", vless.getJSONObject("tls").getJSONObject("reality").getString("short_id"))
        assertEquals("chrome", vless.getJSONObject("tls").getJSONObject("utls").getString("fingerprint"))

        val vmess = profiles[1].outbound!!
        assertEquals("ws", vmess.getJSONObject("transport").getString("type"))
        assertEquals("/vmess", vmess.getJSONObject("transport").getString("path"))
        assertEquals("cdn.example.com", vmess.getJSONObject("transport").getJSONObject("headers").getString("Host"))
        assertEquals(0, vmess.getInt("alter_id"))

        val trojan = profiles[2].outbound!!
        assertTrue(trojan.getJSONObject("tls").getBoolean("insecure"))
        assertEquals("dummy-trojan-pass", trojan.getString("password"))

        val ss = profiles[3].outbound!!
        assertEquals("aes-256-gcm", ss.getString("method"))
        assertEquals("obfs-local", ss.getString("plugin"))
        assertEquals("obfs=tls;obfs-host=obfs.example.org", ss.getString("plugin_opts"))

        val hy2 = profiles[4].outbound!!
        assertEquals("salamander", hy2.getJSONObject("obfs").getString("type"))
        assertEquals("dummy-obfs-pass", hy2.getJSONObject("obfs").getString("password"))
        assertEquals(50, hy2.getInt("up_mbps"))
        assertEquals(200, hy2.getInt("down_mbps"))
        assertEquals(2, hy2.getJSONArray("server_ports").length())
        assertEquals("20000:20010", hy2.getJSONArray("server_ports").getString(0))

        val hy1 = profiles[5].outbound!!
        assertEquals("hysteria", profiles[5].type)
        assertEquals("dummy-hy1-auth", hy1.getString("auth_str"))
        assertEquals("xplus", hy1.getString("obfs"))
        assertEquals(20, hy1.getInt("up_mbps"))
        assertEquals(80, hy1.getInt("down_mbps"))

        val tuic = profiles[6].outbound!!
        assertEquals("22222222-2222-4222-8222-222222222222", tuic.getString("uuid"))
        assertEquals("bbr", tuic.getString("congestion_control"))
        assertEquals("native", tuic.getString("udp_relay_mode"))
        assertEquals("h3", tuic.getJSONObject("tls").getJSONArray("alpn").getString(0))

        val anytls = profiles[7].outbound!!
        assertEquals("dummy-anytls-pass", anytls.getString("password"))
        assertEquals("anytls.example.org", anytls.getJSONObject("tls").getString("server_name"))

        val socks = profiles[8].outbound!!
        assertEquals("socks", socks.getString("type"))
        assertEquals("5", socks.getString("version"))
        assertEquals("user", socks.getString("username"))

        val http = profiles[9].outbound!!
        assertEquals("http", http.getString("type"))
        assertEquals("huser", http.getString("username"))
        assertFalse(http.has("tls"))

        val wg = profiles[10]
        assertTrue(wg.isWireGuard)
        assertEquals("wg.example.org", wg.server)
        assertEquals(51820, wg.port)
        assertEquals("WireGuard · UDP 51820", wg.subtitle)
        val endpoint = wg.outbound!!
        assertEquals("wireguard", endpoint.getString("type"))
        assertFalse(endpoint.has("server"))
        assertFalse(endpoint.has("server_port"))
        assertEquals(2, endpoint.getJSONArray("address").length())
        assertEquals("172.16.0.2/32", endpoint.getJSONArray("address").getString(0))
        assertEquals("fd01::2/128", endpoint.getJSONArray("address").getString(1))
        assertEquals(1420, endpoint.getInt("mtu"))
        val peer = endpoint.getJSONArray("peers").getJSONObject(0)
        assertEquals("wg.example.org", peer.getString("address"))
        assertEquals(51820, peer.getInt("port"))
        assertEquals("ISIjJCUmJygpKissLS4vMDEyMzQ1Njc4OTo7PD0+P0A=", endpoint.getString("private_key"))
        assertEquals("QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVpbXF1eX2A=", peer.getString("public_key"))
        assertEquals("YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXp7fH1+f4A=", peer.getString("pre_shared_key"))
        assertEquals(3, peer.getJSONArray("reserved").length())
        assertEquals(2, peer.getJSONArray("allowed_ips").length())
    }

    @Test
    fun parsesClashStyleJsonAndSingBoxEndpoints() {
        val clashJson = JSONArray()
            .put(
                JSONObject()
                    .put("name", "JSON VLESS")
                    .put("type", "vless")
                    .put("server", "json.example.org")
                    .put("port", 443)
                    .put("uuid", "11111111-1111-4111-8111-111111111111")
                    .put("tls", true)
                    .put("servername", "json.example.org")
                    .put("network", "ws")
                    .put("ws-opts", JSONObject().put("path", "/j").put("headers", JSONObject().put("Host", "cdn.example.org"))),
            )
            .put(
                JSONObject()
                    .put("name", "JSON SS")
                    .put("type", "ss")
                    .put("server", "json-ss.example.org")
                    .put("port", 8388)
                    .put("cipher", "chacha20-ietf-poly1305")
                    .put("password", "pass"),
            )
        val clashProfiles = SubscriptionParser.parseText(clashJson.toString(), sourceId)
        assertEquals(2, clashProfiles.size)
        assertEquals("/j", clashProfiles[0].outbound!!.getJSONObject("transport").getString("path"))
        assertEquals("shadowsocks", clashProfiles[1].type)

        val singBox = JSONObject()
            .put(
                "outbounds",
                JSONArray().put(
                    JSONObject()
                        .put("type", "vless")
                        .put("tag", "vless-out")
                        .put("server", "sing.example.org")
                        .put("server_port", 443)
                        .put("uuid", "11111111-1111-4111-8111-111111111111"),
                ),
            )
            .put(
                "endpoints",
                JSONArray().put(
                    JSONObject()
                        .put("type", "wireguard")
                        .put("tag", "wg-out")
                        .put("address", JSONArray().put("10.0.0.2/32"))
                        .put("private_key", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
                        .put(
                            "peers",
                            JSONArray().put(
                                JSONObject()
                                    .put("address", "wg.example.org")
                                    .put("port", 51820)
                                    .put("public_key", "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB=")
                                    .put("allowed_ips", JSONArray().put("0.0.0.0/0")),
                            ),
                        ),
                ),
            )
        val profiles = SubscriptionParser.parseText(singBox.toString(), sourceId)
        assertEquals(listOf("vless", "wireguard"), profiles.map { it.type })
        assertEquals("wg.example.org", profiles[1].server)
        assertEquals(51820, profiles[1].port)
        assertEquals("wireguard", profiles[1].outbound!!.getString("type"))
    }

    @Test
    fun parsesNewShareLinksAndQueryAliases() {
        val hy2 = SubscriptionParser.parseText(
            "hy2://secret@vpn.example.org:8443/?sni=edge.example.org&insecure=1&obfs=salamander&obfs_password=xyz&mport=20000-20010,30000-30010#HY2%20Slash",
            sourceId,
        ).single()
        assertEquals("hysteria2", hy2.type)
        assertEquals("HY2 Slash", hy2.name)
        assertTrue(hy2.outbound!!.getJSONObject("tls").getBoolean("insecure"))
        assertEquals("xyz", hy2.outbound!!.getJSONObject("obfs").getString("password"))
        assertEquals(2, hy2.outbound!!.getJSONArray("server_ports").length())

        val hysteria = SubscriptionParser.parseText(
            "hysteria://hy1.example.org:36712?auth=dummy-auth&upmbps=25&downmbps=100&obfs=xplus&peer=hy1.example.org&insecure=1#HY1",
            sourceId,
        ).single()
        assertEquals("hysteria", hysteria.type)
        assertEquals("dummy-auth", hysteria.outbound!!.getString("auth_str"))
        assertEquals(25, hysteria.outbound!!.getInt("up_mbps"))
        assertEquals(100, hysteria.outbound!!.getInt("down_mbps"))
        assertEquals("hy1.example.org", hysteria.outbound!!.getJSONObject("tls").getString("server_name"))

        val socks = SubscriptionParser.parseText("socks5://user:pass@socks.example.org:1080#SOCKS5%20Node", sourceId).single()
        assertEquals("socks", socks.type)
        assertEquals("user", socks.outbound!!.getString("username"))
        assertEquals("pass", socks.outbound!!.getString("password"))
        assertEquals("5", socks.outbound!!.getString("version"))

        val http = SubscriptionParser.parseText("http://user:pass@http.example.org:8080#HTTP%20Proxy", sourceId).single()
        assertEquals("http", http.type)
        assertEquals("user", http.outbound!!.getString("username"))

        val socksBase64 = SubscriptionParser.parseText(
            "socks5://" + Base64.getEncoder().encodeToString("u:p".toByteArray()) + "@socks.example.org:1080#b64",
            sourceId,
        ).single()
        assertEquals("u", socksBase64.outbound!!.getString("username"))
        assertEquals("p", socksBase64.outbound!!.getString("password"))

        val ssh = SubscriptionParser.parseText("ssh://root:pw@ssh.example.org:22#SSH%20Node", sourceId).single()
        assertEquals("ssh", ssh.type)
        assertEquals("root", ssh.outbound!!.getString("user"))
        assertEquals("pw", ssh.outbound!!.getString("password"))

        val vmess = SubscriptionParser.parseText(
            "vmess://11111111-1111-4111-8111-111111111111@vmess.example.org:443?security=tls&type=ws&path=%2Fws&sni=cdn.example.org#VMess%20URI",
            sourceId,
        ).single()
        assertEquals("vmess", vmess.type)
        assertEquals("ws", vmess.outbound!!.getJSONObject("transport").getString("type"))
        assertEquals("/ws", vmess.outbound!!.getJSONObject("transport").getString("path"))
        assertEquals("cdn.example.org", vmess.outbound!!.getJSONObject("tls").getString("server_name"))

        assertTrue(SubscriptionParser.looksLikeHttpProxyLink("http://user:pass@host.example.org:8080#name"))
        assertTrue(SubscriptionParser.looksLikeHttpProxyLink("http://user:pass@host.example.org:8080"))
        assertTrue(SubscriptionParser.looksLikeHttpProxyLink("http://user:pass@host.example.org:8080/"))
        assertFalse(SubscriptionParser.looksLikeHttpProxyLink("https://vpn.example.org/sub?token=abc"))
        assertFalse(SubscriptionParser.looksLikeHttpProxyLink("https://user:pass@vpn.example.org/sub?token=abc"))
        assertEquals("http", SubscriptionParser.parseText("http://user:pass@host.example.org:8080#name", sourceId).single().type)
    }

    @Test
    fun parsesBase64EncodedClashYaml() {
        val encoded = Base64.getEncoder().encodeToString(sampleClashYaml().toByteArray(Charsets.UTF_8))
        val profiles = SubscriptionParser.parseText(encoded, sourceId)
        assertEquals(11, profiles.size)
        assertEquals("vless", profiles.first().type)
        assertEquals("wireguard", profiles.last().type)
    }

    @Test
    fun importsXrayJsonClientConfigAsProfiles() {
        val xray = """
            {
              "inbounds": [{"listen":"127.0.0.1","port":10808,"protocol":"socks","settings":{"auth":"noauth","udp":true}}],
              "outbounds": [
                {
                  "tag": "Xray VLESS Reality",
                  "protocol": "vless",
                  "settings": {"vnext": [{"address": "xray.example.org", "port": 443, "users": [{"id": "11111111-1111-4111-8111-111111111111", "encryption": "none", "flow": "xtls-rprx-vision"}]}]},
                  "streamSettings": {
                    "network": "tcp",
                    "security": "reality",
                    "realitySettings": {"serverName": "example.com", "fingerprint": "chrome", "publicKey": "AQIDBAUGBwgJCgsMDQ4PEBESExQVFhcYGRobHB0eHyA", "shortId": "ab12", "spiderX": "/"}
                  }
                },
                {
                  "tag": "Xray VMess WS",
                  "protocol": "vmess",
                  "settings": {"vnext": [{"address": "vmess.example.org", "port": 8443, "users": [{"id": "11111111-1111-4111-8111-111111111111", "alterId": 0, "security": "auto"}]}]},
                  "streamSettings": {"network": "ws", "security": "tls", "tlsSettings": {"serverName": "cdn.example.org"}, "wsSettings": {"path": "/ws", "headers": {"Host": "cdn.example.org"}}}
                },
                {"tag": "direct", "protocol": "freedom", "settings": {}}
              ]
            }
        """.trimIndent()
        val profiles = SubscriptionParser.parseText(xray, sourceId)
        assertEquals(listOf("vless", "vmess"), profiles.map { it.type })
        assertEquals(listOf("Xray VLESS Reality", "Xray VMess WS"), profiles.map { it.name })
        val vless = profiles[0].outbound!!
        assertEquals("xtls-rprx-vision", vless.getString("flow"))
        assertEquals("AQIDBAUGBwgJCgsMDQ4PEBESExQVFhcYGRobHB0eHyA", vless.getJSONObject("tls").getJSONObject("reality").getString("public_key"))
        assertEquals("ab12", vless.getJSONObject("tls").getJSONObject("reality").getString("short_id"))
        val vmess = profiles[1].outbound!!
        assertEquals("/ws", vmess.getJSONObject("transport").getString("path"))
        assertEquals("cdn.example.org", vmess.getJSONObject("transport").getJSONObject("headers").getString("Host"))
        assertEquals("cdn.example.org", vmess.getJSONObject("tls").getString("server_name"))

        val outDir = File("build/test-configs").apply { mkdirs() }
        File(outDir, "xray-import.json").writeText(
            ConfigBuilder.build(profiles.first(), profiles, AppSettings(), File("src/main/assets/rules")),
        )
    }

    @Test
    fun parsesWireGuardConfAndSip008Subscription() {
        val conf = """
            [Interface]
            PrivateKey = ISIjJCUmJygpKissLS4vMDEyMzQ1Njc4OTo7PD0+P0A=
            Address = 10.0.0.2/32, fd00::2/128
            DNS = 1.1.1.1
            MTU = 1380

            [Peer]
            PublicKey = QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVpbXF1eX2A=
            PresharedKey = YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXp7fH1+f4A=
            Endpoint = wg.example.org:51820
            PersistentKeepalive = 25
            AllowedIPs = 0.0.0.0/0, ::/0
        """.trimIndent()
        val wg = SubscriptionParser.parseText(conf, sourceId).single()
        assertEquals("wireguard", wg.type)
        assertEquals("wg.example.org", wg.server)
        assertEquals(51820, wg.port)
        val endpoint = wg.outbound!!
        assertEquals("wireguard", endpoint.getString("type"))
        assertEquals(1380, endpoint.getInt("mtu"))
        assertEquals(2, endpoint.getJSONArray("address").length())
        val peer = endpoint.getJSONArray("peers").getJSONObject(0)
        assertEquals("wg.example.org", peer.getString("address"))
        assertEquals(51820, peer.getInt("port"))
        assertEquals(25, peer.getInt("persistent_keepalive_interval"))
        assertEquals(2, peer.getJSONArray("allowed_ips").length())
        val outDir = File("build/test-configs").apply { mkdirs() }
        File(outDir, "wireguard-conf.json").writeText(
            ConfigBuilder.build(wg, listOf(wg), AppSettings(), File("src/main/assets/rules")),
        )

        val sip008 = """
            {"version":1,"servers":[
              {"id":"s1","remarks":"SS SIP008","server":"ss.example.org","server_port":8388,
               "method":"aes-256-gcm","password":"dummy-pass","udp":true}
            ]}
        """.trimIndent()
        val ss = SubscriptionParser.parseText(sip008, sourceId).single()
        assertEquals("shadowsocks", ss.type)
        assertEquals("SS SIP008", ss.name)
        assertEquals("aes-256-gcm", ss.outbound!!.getString("method"))
        assertFalse(ss.outbound!!.has("remarks"))
        assertFalse(ss.outbound!!.has("id"))
    }

    @Test
    fun rejectsUnknownClashProxiesWithClearError() {
        val yaml = """
            proxies:
              - name: Unknown
                type: snell
                server: snell.example.org
                port: 1668
                psk: secret
        """.trimIndent()
        val error = assertThrows(SubscriptionException::class.java) { SubscriptionParser.parseText(yaml, sourceId) }
        assertTrue(error.message!!.contains("поддерживаем"))
    }

    @Test
    fun buildsConfigWithWireGuardEndpointAndAllProtocols() {
        val profiles = SubscriptionParser.parseText(sampleClashYaml(), sourceId)
        val selected = profiles.first()
        val configText = ConfigBuilder.build(
            selected,
            profiles,
            AppSettings(routingMode = RoutingMode.SMART, bypassRu = true, blockAds = true),
            File("src/main/assets/rules"),
        )
        val config = JSONObject(configText)
        assertTrue(config.has("endpoints"))
        val endpoints = config.getJSONArray("endpoints")
        assertEquals(1, endpoints.length())
        assertEquals("wireguard", endpoints.getJSONObject(0).getString("type"))
        assertEquals(profiles.last().id, endpoints.getJSONObject(0).getString("tag"))
        val outboundTypes = config.getJSONArray("outbounds").let { array ->
            (0 until array.length()).map { array.getJSONObject(it).optString("type") }
        }
        assertTrue("endpoint must not be duplicated as outbound", "wireguard" !in outboundTypes)
        for (type in listOf("vless", "vmess", "trojan", "shadowsocks", "hysteria2", "hysteria", "tuic", "anytls", "socks", "http")) {
            assertTrue("missing outbound $type", type in outboundTypes)
        }
        // Saved for the optional external `sing-box check` validation in tools/scripts.
        val outDir = File("build/test-configs").apply { mkdirs() }
        File(outDir, "import-formats-all.json").writeText(configText)

        // Selecting the WireGuard endpoint itself must keep it out of the outbounds list while
        // still making it the default member of the selector (teams validated with sing-box check).
        val wgConfigText = ConfigBuilder.build(
            profiles.last(),
            profiles,
            AppSettings(routingMode = RoutingMode.GLOBAL, bypassRu = false, blockAds = false),
            File("src/main/assets/rules"),
        )
        val wgConfig = JSONObject(wgConfigText)
        assertEquals(profiles.last().id, wgConfig.getJSONArray("outbounds").getJSONObject(0).getString("default"))
        assertEquals(profiles.last().id, wgConfig.getJSONArray("endpoints").getJSONObject(0).getString("tag"))
        File(outDir, "import-formats-wireguard-selected.json").writeText(wgConfigText)
    }
}
