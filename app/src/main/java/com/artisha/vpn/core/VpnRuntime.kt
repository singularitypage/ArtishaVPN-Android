package com.artisha.vpn.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import com.artisha.vpn.rust.RustCore
import java.io.File

object VpnRuntime {
    private val _state = MutableStateFlow(VpnSnapshot())
    val state: StateFlow<VpnSnapshot> = _state.asStateFlow()

    private val _logs = MutableStateFlow<List<LogLine>>(emptyList())
    val logs: StateFlow<List<LogLine>> = _logs.asStateFlow()
    @Volatile
    private var lastLatencySampleAt = 0L
    @Volatile
    private var uiVisible = false
    private val latencySeenAt = mutableMapOf<String, Long>()

    private val secretPattern = Regex(
        "(?i)(password|passwd|uuid|public_key|private_key|short_id|secret|authorization|token)([\\s=:]+)([^\\s,;\"}]+)"
    )

    fun current(): VpnSnapshot = _state.value

    /** Whether the app UI is in the foreground; background ping rounds are skipped to save battery. */
    fun setUiVisible(visible: Boolean) { uiVisible = visible }
    fun isUiVisible(): Boolean = uiVisible

    @Synchronized
    fun markConnecting(profileId: String) {
        lastLatencySampleAt = 0L
        latencySeenAt.clear()
        _state.value = VpnSnapshot(phase = ConnectionPhase.CONNECTING, activeProfileId = profileId)
    }

    @Synchronized
    fun markConnected(profileId: String, startedAt: Long) {
        latencySeenAt.clear()
        _state.update {
            it.copy(
                phase = ConnectionPhase.CONNECTED,
                activeProfileId = profileId,
                connectedAt = startedAt,
                error = null,
                downloadTotal = 0L,
                uploadTotal = 0L,
                downloadBytesPerSec = 0L,
                uploadBytesPerSec = 0L,
                historyDown = emptyList(),
                historyUp = emptyList(),
            )
        }
    }

    @Synchronized
    fun markDisconnected() {
        lastLatencySampleAt = 0L
        latencySeenAt.clear()
        _state.value = VpnSnapshot(phase = ConnectionPhase.DISCONNECTED)
    }

    @Synchronized
    fun markError(message: String) {
        lastLatencySampleAt = 0L
        latencySeenAt.clear()
        _state.value = VpnSnapshot(phase = ConnectionPhase.ERROR, error = message)
    }

    @Synchronized
    fun markDisconnecting() {
        _state.update { it.copy(phase = ConnectionPhase.DISCONNECTING) }
    }

    fun updateStats(
        downRate: Long,
        upRate: Long,
        downTotal: Long,
        upTotal: Long,
        downHistory: List<Float>,
        upHistory: List<Float>,
    ) {
        _state.update {
            if (it.phase != ConnectionPhase.CONNECTED) it else it.copy(
                downloadBytesPerSec = downRate,
                uploadBytesPerSec = upRate,
                downloadTotal = downTotal,
                uploadTotal = upTotal,
                historyDown = downHistory,
                historyUp = upHistory,
            )
        }
    }

    fun updateLatencies(latencies: Map<String, Int>) {
        recordLatencies(latencies, System.currentTimeMillis())
    }

    /** Updates latency while VPN is disconnected. Used by DirectPing; never overwrites a live tunnel snapshot. */
    @Synchronized
    fun updateDirectLatencies(latencies: Map<String, Int>, selectedProfileId: String?) {
        if (latencies.isEmpty()) return
        val phase = _state.value.phase
        if (phase == ConnectionPhase.CONNECTED || phase == ConnectionPhase.CONNECTING || phase == ConnectionPhase.DISCONNECTING) return
        recordLatencies(latencies, System.currentTimeMillis(), selectedProfileId)
    }

    @Synchronized
    internal fun recordLatencies(latencies: Map<String, Int>, now: Long, preferredProfileId: String? = null) {
        if (latencies.isEmpty()) return
        latencies.keys.forEach { latencySeenAt[it] = now }
        _state.update { snapshot ->
            val merged = snapshot.latencies + latencies
            val selectedDelay = (if (snapshot.phase == ConnectionPhase.CONNECTED) snapshot.activeProfileId else preferredProfileId)
                ?.let { merged[it] } ?: latencies.values.firstOrNull()
            val shouldSample = selectedDelay != null && selectedDelay > 0 &&
                (snapshot.latencyHistory.isEmpty() || now - lastLatencySampleAt >= LATENCY_SAMPLE_INTERVAL_MS)
            if (shouldSample) lastLatencySampleAt = now
            snapshot.copy(
                latencies = merged,
                latencyHistory = if (shouldSample) (snapshot.latencyHistory + selectedDelay!!).takeLast(24) else snapshot.latencyHistory,
            )
        }
    }

    /**
     * Drops measurements that were not refreshed by the latest complete URL-test round.
     * Servers that timed out or disappeared no longer keep showing an obsolete low ping forever.
     */
    @Synchronized
    fun pruneStaleLatencies(notBefore: Long) {
        val snapshot = _state.value
        val kept = snapshot.latencies.filterKeys { (latencySeenAt[it] ?: 0L) >= notBefore }
        if (kept.size != snapshot.latencies.size) {
            _state.value = snapshot.copy(latencies = kept)
        }
    }

    @Synchronized
    fun clearLatencies() {
        lastLatencySampleAt = 0L
        latencySeenAt.clear()
        _state.update { it.copy(latencies = emptyMap(), latencyHistory = emptyList()) }
    }

    /** Attaches the on-device 3-day log file and restores recent entries into the UI journal. */
    @Synchronized
    fun attachLogFile(file: File) {
        val archived = LogArchive.attach(file)
        if (archived.isNotEmpty()) _logs.value = archived.takeLast(400)
    }

    /**
     * Non-blocking startup path: Application.onCreate queues the archive load on the log IO
     * thread, and merges retained rows with any events already recorded in this process.
     */
    fun attachLogFileAsync(file: File) {
        LogArchive.attachAsync(file) { archived ->
            if (archived.isEmpty()) return@attachAsync
            _logs.update { current ->
                val keys = current.mapTo(HashSet()) { "${it.timestamp}|${it.level}|${it.message}" }
                (archived.filterNot { "${it.timestamp}|${it.level}|${it.message}" in keys } + current)
                    .sortedBy { it.timestamp }.takeLast(400)
            }
        }
    }

    @Synchronized
    fun addLog(level: Int, message: String) {
        val cleaned = redact(message).trim().take(1200)
        if (cleaned.isEmpty()) return
        val entry = LogLine(System.currentTimeMillis(), level.coerceIn(0, 3), cleaned)
        _logs.update { (it + entry).takeLast(400) }
        LogArchive.appendAsync(entry)
    }

    fun addCoreLog(coreLevel: Int, message: String) {
        val lower = message.lowercase()
        val level = when {
            lower.contains("fatal") || lower.contains("panic") || lower.contains("error") -> 3
            lower.contains("warn") || coreLevel >= 3 -> 2
            else -> 1
        }
        addLog(level, message)
    }

    @Synchronized
    fun clearLogs() {
        _logs.value = emptyList()
        LogArchive.clearAsync()
    }

    fun redact(message: String): String {
        // Do not initialize the native library lazily on the main thread just to redact a log line.
        // ArtishaApp preloads it on a background thread; until then the Kotlin masker is used.
        if (RustCore.isReady) RustBridge.redactLog(message)?.let { return it }
        var result = secretPattern.replace(message) { match ->
            "${match.groupValues[1]}${match.groupValues[2]}••••"
        }
        result = result.replace(Regex("(https?://[^\\s/]+/)[^\\s]+"), "$1••••")
        return result
    }

    private const val LATENCY_SAMPLE_INTERVAL_MS = 2500L
}
