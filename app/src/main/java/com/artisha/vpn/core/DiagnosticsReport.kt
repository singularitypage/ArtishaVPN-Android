package com.artisha.vpn.core

import android.content.Context
import android.os.Build
import com.artisha.vpn.BuildConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Human-readable, secret-free support report for copying to the clipboard. */
object DiagnosticsReport {
    fun build(context: Context, state: AppState, vpn: VpnSnapshot, logs: List<LogLine>): String {
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date())
        val selected = state.selectedProfile
        val settings = state.settings
        return buildString {
            appendLine("Artisha Connect ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Время: $date")
            appendLine("Устройство: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Ядро: sing-box ${BuildConfig.SING_BOX_VERSION}")
            appendLine("VPN: ${vpn.phase}, сервер: ${selected?.name ?: "—"}, тип: ${selected?.type ?: "—"}")
            appendLine("DNS: ${settings.dnsProvider.title} (${ConfigBuilder.dnsServer(settings)}), маршрут: ${settings.routingMode}, РФ напрямую: ${settings.bypassRu}, блок рекламы: ${settings.blockAds}")
            appendLine("Kill switch: ${settings.killSwitch}, раздельный туннель: ${settings.splitMode} (${settings.splitPackages.size}), свои правила: ${settings.customRules.joinToString { it.value + "=" + it.action }}")
            appendLine("Watchdog: 30 с, порог ${WatchdogPolicy.FAILURE_THRESHOLD}; резервная подписка: ${settings.backupSubscriptionId?.let { id -> state.subscriptions.firstOrNull { it.id == id }?.title } ?: "—"}")
            appendLine("Пинг: " + vpn.latencies.entries.filter { it.value > 0 }.sortedBy { it.value }.joinToString { "${state.profiles.firstOrNull { p -> p.id == it.key }?.name ?: it.key}=${it.value}мс" }.ifBlank { "нет данных" })
            appendLine("Трафик сессии: ↓ ${formatBytes(vpn.downloadTotal)} · ↑ ${formatBytes(vpn.uploadTotal)}; jitter: ${latencyJitter(vpn.latencyHistory)?.let { "±$it мс" } ?: "—"}")
            appendLine()
            appendLine("Последние события (${minOf(logs.size, 80)}):")
            val time = SimpleDateFormat("HH:mm:ss", Locale.US)
            logs.takeLast(80).forEach { line ->
                val level = when (line.level) { 3 -> "ERROR"; 2 -> "WARN"; 1 -> "INFO"; else -> "DEBUG" }
                appendLine("${time.format(Date(line.timestamp))} [$level] ${VpnRuntime.redact(line.message)}")
            }
        }
    }
}
