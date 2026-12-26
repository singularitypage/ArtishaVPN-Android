package com.artisha.vpn.core

/** Client-side policy for automatic subscription refresh when the app comes to the foreground. */
object SubscriptionRefreshPolicy {
    const val MIN_INTERVAL_MINUTES = 5
    const val DEFAULT_INTERVAL_MINUTES = 60
    const val MAX_INTERVAL_MINUTES = 10_080 // 7 days

    fun clampInterval(minutes: Int): Int = minutes.coerceIn(MIN_INTERVAL_MINUTES, MAX_INTERVAL_MINUTES)

    fun isDue(
        lastUpdatedAt: Long,
        now: Long,
        intervalMinutes: Int,
        enabled: Boolean,
    ): Boolean {
        if (!enabled) return false
        val intervalMs = clampInterval(intervalMinutes) * 60_000L
        return now - lastUpdatedAt >= intervalMs
    }
}
