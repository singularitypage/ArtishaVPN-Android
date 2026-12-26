package com.artisha.vpn.core

/** Chooses a fallback server after repeated tunnel health-probe failures. */
object WatchdogPolicy {
    const val PROBE_INTERVAL_MS = 30_000L
    const val FAILURE_THRESHOLD = 3
    /**
     * Must stay HTTPS: the app manifest has usesCleartextTraffic=false, so an http:// probe
     * always throws before reaching the network and makes the watchdog reconnect forever.
     */
    val PROBE_ENDPOINTS = listOf(
        "https://cp.cloudflare.com/generate_204",
        "https://connectivitycheck.gstatic.com/generate_204",
    )

    fun pickFallback(
        profiles: List<Profile>,
        backupSubscriptionId: String?,
        backupProfileIds: Set<String>,
        latencies: Map<String, Int>,
        currentId: String?,
    ): Profile? {
        val healthy = profiles.filter { it.id != currentId && (latencies[it.id] ?: 0) > 0 }
            .sortedBy { latencies[it.id] ?: Int.MAX_VALUE }
        if (backupSubscriptionId != null) {
            val backupHealthy = healthy.filter { it.id in backupProfileIds }
            if (backupHealthy.isNotEmpty()) return backupHealthy.first()
        }
        healthy.firstOrNull()?.let { return it }
        // No ping data yet: prefer any other profile from the explicit backup subscription.
        if (backupSubscriptionId != null) {
            return profiles.firstOrNull { it.id != currentId && it.id in backupProfileIds }
        }
        return null
    }
}
