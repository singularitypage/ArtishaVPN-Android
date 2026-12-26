package com.artisha.vpn.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExperimentalNoticeTest {
    @Test
    fun showsOncePerExperimentalVersionCode() {
        assertTrue(ExperimentalNoticeState.shouldShow("1.4.0-experimental", 7, 0))
        assertTrue(ExperimentalNoticeState.shouldShow("1.4.0-experimental", 7, 6))
        assertFalse(ExperimentalNoticeState.shouldShow("1.4.0-experimental", 7, 7))
        assertTrue(ExperimentalNoticeState.shouldShow("1.5.0-experimental", 8, 7))
        assertTrue(ExperimentalNoticeState.shouldShow("1.5.1", 9, 8, rustExperimental = true))
        assertFalse(ExperimentalNoticeState.shouldShow("1.5.1", 9, 9, rustExperimental = true))
    }

    @Test
    fun neverShowsForStableVersions() {
        assertFalse(ExperimentalNoticeState.shouldShow("1.3.2", 6, 0))
        assertFalse(ExperimentalNoticeState.shouldShow("1.4.0", 7, 6))
    }
}
