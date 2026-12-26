package com.artisha.vpn.core

import org.json.JSONObject

enum class ConnectionPhase { DISCONNECTED, CONNECTING, CONNECTED, DISCONNECTING, ERROR }
enum class RoutingMode { SMART, GLOBAL }
enum class SplitMode { OFF, EXCLUDE, INCLUDE }
enum class ThemeMode { DARK, LIGHT, SYSTEM }
enum class DnsProvider(val title: String) {
    CLOUDFLARE("Cloudflare"),
    QUAD9("Quad9"),
    ADGUARD("AdGuard DNS"),
    GOOGLE("Google DNS"),
    CUSTOM("Свой"),
}
enum class RouteAction(val title: String) { PROXY("Через VPN"), DIRECT("Напрямую"), BLOCK("Блокировать") }
data class RouteRule(val value: String, val action: RouteAction)

data class Profile(
    val id: String,
    val name: String,
    val type: String,
    val server: String,
    val port: Int,
    val outboundJson: String,
    val subscriptionId: String,
) {
    val outbound: JSONObject? by lazy { runCatching { JSONObject(outboundJson) }.getOrNull() }

    val securityLabel: String
        get() {
            val tls = outbound?.optJSONObject("tls") ?: return ""
            if (!tls.optBoolean("enabled", false)) return ""
            val reality = tls.optJSONObject("reality")
            return if (reality != null && reality.optBoolean("enabled", false)) "Reality" else "TLS"
        }

    val isReality: Boolean get() = securityLabel == "Reality"
    val isQuic: Boolean get() = type == "hysteria2" || type == "tuic" || type == "hysteria"
    val isWireGuard: Boolean get() = type.equals("wireguard", ignoreCase = true)

    val protocolLabel: String
        get() = when (type.lowercase()) {
            "vless" -> "VLESS"
            "vmess" -> "VMess"
            "trojan" -> "Trojan"
            "hysteria2" -> "Hysteria2"
            "hysteria" -> "Hysteria"
            "tuic" -> "TUIC"
            "shadowsocks" -> "Shadowsocks"
            "anytls" -> "AnyTLS"
            "wireguard" -> "WireGuard"
            "socks" -> "SOCKS"
            "http" -> "HTTP"
            "ssh" -> "SSH"
            else -> type.replaceFirstChar { it.uppercase() }
        }

    val protocolShort: String
        get() = when (type.lowercase()) {
            "vless" -> "VLESS"
            "vmess" -> "VMESS"
            "trojan" -> "TROJ"
            "hysteria2" -> "HY2"
            "hysteria" -> "HY"
            "tuic" -> "TUIC"
            "shadowsocks" -> "SS"
            "anytls" -> "ANY"
            "wireguard" -> "WG"
            "socks" -> "SOCKS"
            "http" -> "HTTP"
            "ssh" -> "SSH"
            else -> type.take(5).uppercase()
        }

    val subtitle: String
        get() = when {
            isWireGuard -> "WireGuard · UDP $port"
            isQuic -> "QUIC · UDP $port"
            securityLabel.isNotBlank() -> "$securityLabel · TCP $port"
            else -> "TCP $port"
        }

    val filterCategory: String
        get() = when {
            isReality -> "Reality"
            isQuic -> "QUIC"
            securityLabel.isNotBlank() -> "TLS"
            else -> "Другие"
        }
}

data class Subscription(
    val id: String,
    val title: String,
    val url: String?,
    val updatedAt: Long,
    val profiles: List<Profile>,
    val isLocal: Boolean = false,
    val usedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val expiresAt: Long = 0L,
    val updateIntervalHours: Int = 0,
)

data class AppSettings(
    val selectedProfileId: String? = null,
    val routingMode: RoutingMode = RoutingMode.SMART,
    val bypassRu: Boolean = true,
    val blockAds: Boolean = false,
    val splitMode: SplitMode = SplitMode.OFF,
    val splitPackages: Set<String> = emptySet(),
    val autoConnect: Boolean = false,
    val autoSelectServer: Boolean = false,
    val killSwitch: Boolean = false,
    val showMemoryUsage: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val newYearTheme: Boolean = true,
    val dnsProvider: DnsProvider = DnsProvider.CLOUDFLARE,
    val customDns: String = "",
    val appLock: Boolean = false,
    val customRules: List<RouteRule> = emptyList(),
    val autoConnectOnWifi: Boolean = false,
    val backupSubscriptionId: String? = null,
    val autoRefreshOnVisit: Boolean = true,
    val refreshIntervalMinutes: Int = SubscriptionRefreshPolicy.DEFAULT_INTERVAL_MINUTES,
    val pingWithoutVpn: Boolean = true,
    val paletteEnabled: Boolean = false,
    val accentColor: String = AppPalette.DEFAULT_ACCENT,
    val backgroundColor: String = AppPalette.DEFAULT_BACKGROUND,
)

data class VpnSnapshot(
    val phase: ConnectionPhase = ConnectionPhase.DISCONNECTED,
    val activeProfileId: String? = null,
    val connectedAt: Long = 0L,
    val error: String? = null,
    val downloadBytesPerSec: Long = 0L,
    val uploadBytesPerSec: Long = 0L,
    val downloadTotal: Long = 0L,
    val uploadTotal: Long = 0L,
    val latencies: Map<String, Int> = emptyMap(),
    val latencyHistory: List<Int> = emptyList(),
    val historyDown: List<Float> = emptyList(),
    val historyUp: List<Float> = emptyList(),
)

data class LogLine(
    val timestamp: Long,
    val level: Int,
    val message: String,
)

data class AppState(
    val subscriptions: List<Subscription> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val loaded: Boolean = false,
) {
    val profiles: List<Profile> get() = subscriptions.flatMap { it.profiles }
    val selectedProfile: Profile? get() = profiles.firstOrNull { it.id == settings.selectedProfileId }
    val selectedSubscription: Subscription? get() = subscriptions.firstOrNull { sub -> sub.profiles.any { it.id == settings.selectedProfileId } }
    val allProfilesCount: Int get() = profiles.size
}

data class ParsedSubscription(
    val title: String,
    val url: String?,
    val profiles: List<Profile>,
    val isLocal: Boolean,
    val remote: SubscriptionRemoteMeta = SubscriptionRemoteMeta(updateIntervalHours = 0),
)

/** Optional quota/expiry metadata supplied by a subscription panel in its HTTP headers. */
data class SubscriptionRemoteMeta(
    val usedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val expiresAt: Long = 0L,
    val updateIntervalHours: Int = 24,
)
