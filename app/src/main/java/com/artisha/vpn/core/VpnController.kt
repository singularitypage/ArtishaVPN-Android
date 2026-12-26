package com.artisha.vpn.core

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.artisha.vpn.BuildConfig
import com.artisha.vpn.vpn.ArtishaVpnService
import com.artisha.vpn.vpn.KeepAliveController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

object VpnController {
    const val ACTION_START = "com.artisha.vpn.action.START"
    const val ACTION_STOP = "com.artisha.vpn.action.STOP"
    const val ACTION_RESTART = "com.artisha.vpn.action.RESTART"
    const val ACTION_RELOAD = "com.artisha.vpn.action.RELOAD"
    const val ACTION_URL_TEST = "com.artisha.vpn.action.URL_TEST"

    fun connect(context: Context) {
        val intent = Intent(context, ArtishaVpnService::class.java).setAction(ACTION_START)
        ContextCompat.startForegroundService(context, intent)
    }

    fun disconnect(context: Context) {
        // Clearing here (not only in the service's ACTION_STOP handler) makes sure the guard cannot
        // bring the tunnel back if startService(ACTION_STOP) is blocked by the OS and we fall back to
        // stopService below.
        KeepAliveController.stop(context)
        val intent = Intent(context, ArtishaVpnService::class.java).setAction(ACTION_STOP)
        runCatching { context.startService(intent) }.onFailure {
            context.stopService(Intent(context, ArtishaVpnService::class.java))
        }
    }

    fun reconnect(context: Context) {
        val phase = VpnRuntime.current().phase
        if (phase == ConnectionPhase.CONNECTED || phase == ConnectionPhase.CONNECTING) {
            val intent = Intent(context, ArtishaVpnService::class.java).setAction(ACTION_RESTART)
            ContextCompat.startForegroundService(context, intent)
        }
    }

    fun reloadIfRunning(context: Context) {
        if (VpnRuntime.current().phase == ConnectionPhase.CONNECTED) {
            val intent = Intent(context, ArtishaVpnService::class.java).setAction(ACTION_RELOAD)
            runCatching { context.startService(intent) }
        }
    }

    /**
     * Asks the running sing-box core to re-run URL latency tests for every server in the auto group.
     * Requires an active VPN connection (the latency is measured by the core through the tunnel).
     */
    fun pingNow(context: Context, userInitiated: Boolean = true): Boolean {
        if (VpnRuntime.current().phase != ConnectionPhase.CONNECTED) return false
        val requested = runCatching {
            context.startService(Intent(context, ArtishaVpnService::class.java).setAction(ACTION_URL_TEST))
        }.isSuccess
        if (requested && userInitiated) VpnRuntime.addLog(1, "Ручной пинг всех серверов запущен")
        return requested
    }

    suspend fun fetchPublicIp(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL("https://api.ipify.org").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "ArtishaConnect/${BuildConfig.VERSION_NAME}")
            }
            try {
                if (connection.responseCode !in 200..299) error("Сервис проверки IP ответил HTTP ${connection.responseCode}")
                val text = connection.inputStream.bufferedReader().use { it.readText() }.trim()
                if (!text.matches(Regex("[0-9a-fA-F:.]{3,45}"))) error("Сервис вернул неожиданный ответ")
                text
            } finally {
                connection.disconnect()
            }
        }
    }
}
