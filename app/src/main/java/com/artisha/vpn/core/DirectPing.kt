package com.artisha.vpn.core

import android.content.Context
import com.artisha.vpn.ArtishaApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Measures server reachability over the direct internet connection while the VPN is OFF.
 * The normal sing-box HTTP URL-test can only run when a tunnel exists; this pinger gives
 * Home/Locations a fresh ping immediately after app start without connecting.
 * Foreground-only; pauses when the VPN starts (tunnel URL-test then takes over).
 */
object DirectPing {
    private const val INTERVAL_MS = 15_000L
    private const val TIMEOUT_MS = 1_500
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(8)
    @Volatile private var uiVisible = false
    @Volatile private var loopRunning = false
    private val udpOnlyTypes = setOf("hysteria", "hysteria2", "tuic", "wireguard")

    fun onUiStarted(context: Context) {
        uiVisible = true
        startLoop(context.applicationContext)
    }

    fun onUiStopped() { uiVisible = false }

    fun kick(context: Context) { if (uiVisible) startLoop(context.applicationContext) }

    fun onSettingChanged(context: Context, enabled: Boolean) {
        if (!enabled && VpnRuntime.current().phase != ConnectionPhase.CONNECTED) VpnRuntime.clearLatencies()
        kick(context)
    }

    @Synchronized
    private fun startLoop(context: Context) {
        if (loopRunning) return
        loopRunning = true
        scope.launch {
            try { loop(context) } catch (_: CancellationException) { } finally { loopRunning = false }
        }
    }

    private suspend fun loop(context: Context) {
        while (true) {
            val app = context.applicationContext as? ArtishaApp
            if (app == null) { delay(1000); continue }
            val state = app.repository.currentState()
            val phase = VpnRuntime.current().phase
            if (!uiVisible || !state.settings.pingWithoutVpn || phase == ConnectionPhase.CONNECTED ||
                phase == ConnectionPhase.CONNECTING || phase == ConnectionPhase.DISCONNECTING || state.profiles.isEmpty()) {
                delay(1000); continue
            }
            val roundStarted = System.currentTimeMillis()
            try {
                pingRound(state.profiles, state.selectedProfile?.id ?: state.settings.selectedProfileId)
                val after = VpnRuntime.current().phase
                if (after == ConnectionPhase.DISCONNECTED || after == ConnectionPhase.ERROR) VpnRuntime.pruneStaleLatencies(roundStarted)
            } catch (ce: CancellationException) { throw ce }
            catch (t: Throwable) {
                VpnRuntime.addLog(2, "Прямой пинг без VPN: " + VpnRuntime.redact(t.message ?: "ошибка"))
            }
            delay(INTERVAL_MS)
        }
    }

    private suspend fun pingRound(profiles: List<Profile>, selectedProfileId: String?) = coroutineScope {
        profiles.forEach { profile ->
            launch {
                gate.withPermit {
                    val ms = probe(profile) ?: return@withPermit
                    VpnRuntime.updateDirectLatencies(mapOf(profile.id to ms), selectedProfileId)
                }
            }
        }
    }

    private fun probe(profile: Profile): Int? {
        val host = profile.server.trim().removePrefix("[").removeSuffix("]")
        if (host.isEmpty()) return null
        val type = profile.type.lowercase()
        val ports = if (type in udpOnlyTypes) listOf(443, 80) else listOf(profile.port).filter { it in 1..65535 }
        for (port in ports) {
            if (port !in 1..65535) continue
            val address = runCatching { InetSocketAddress(host, port) }.getOrNull() ?: continue
            if (address.isUnresolved) continue
            val started = System.nanoTime()
            try {
                Socket().use { socket ->
                    socket.tcpNoDelay = true
                    socket.connect(address, TIMEOUT_MS)
                }
                val ms = ((System.nanoTime() - started) / 1_000_000L).toInt()
                return if (ms > 0) ms else 1
            } catch (_: Exception) { /* try next port */ }
        }
        return null
    }
}
