package com.artisha.vpn.core

import com.artisha.vpn.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionRefreshPolicyTest {
    private val now = 2_000_000_000_000L
    private val minute = 60_000L

    @Test
    fun intervalIsClampedToFiveMinutesMinimum() {
        assertEquals(5, SubscriptionRefreshPolicy.clampInterval(0))
        assertEquals(5, SubscriptionRefreshPolicy.clampInterval(4))
        assertEquals(5, SubscriptionRefreshPolicy.clampInterval(-10))
        assertEquals(15, SubscriptionRefreshPolicy.clampInterval(15))
        assertEquals(10_080, SubscriptionRefreshPolicy.clampInterval(999_999))
        assertEquals(5, SubscriptionRefreshPolicy.MIN_INTERVAL_MINUTES)
    }

    @Test
    fun dueDependsOnChosenIntervalAndToggle() {
        assertFalse(SubscriptionRefreshPolicy.isDue(now - 4 * minute, now, 5, true))
        assertTrue(SubscriptionRefreshPolicy.isDue(now - 5 * minute, now, 5, true))
        assertFalse(SubscriptionRefreshPolicy.isDue(now - 24 * 60 * minute, now, 5, false))
        // Values below the minimum are treated as five minutes, never shorter.
        assertFalse(SubscriptionRefreshPolicy.isDue(now - 4 * minute, now, 1, true))
    }

    @Test
    fun defaultsEnableVisitRefreshAtSixtyMinutesAndVariantTwo() {
        val settings = AppSettings()
        assertTrue(settings.autoRefreshOnVisit)
        assertEquals(60, settings.refreshIntervalMinutes)
        assertTrue("New Year mode is available by default", settings.newYearTheme)
        assertFalse("app lock is opt-in", settings.appLock)
        assertEquals(DnsProvider.CLOUDFLARE, settings.dnsProvider)
        assertFalse("stable release version must not contain 'experimental'", BuildConfig.VERSION_NAME.contains("experimental", ignoreCase = true))
    }
}
