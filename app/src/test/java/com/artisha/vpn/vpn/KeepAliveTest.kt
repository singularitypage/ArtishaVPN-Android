package com.artisha.vpn.vpn

import android.content.ComponentName
import android.content.Context
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import com.artisha.vpn.core.VpnController
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KeepAliveTest {
    @Test
    fun guardServiceRunsInDedicatedProcessAndIsNotStoppedWithTask() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = context.packageManager.getServiceInfo(ComponentName(context, KeepAliveService::class.java), 0)
        assertTrue("guard must use :guard process, was ${info.processName}", info.processName.endsWith(":guard"))
        assertFalse("swiping the recents task must not stop the guard service", (info.flags and ServiceInfo.FLAG_STOP_WITH_TASK) != 0)
        assertTrue("guard must be a foreground service", (info.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) != 0)
    }

    @Test
    fun wantedAndHeartbeatSurviveAcrossTheControllerStateFile() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        KeepAliveController.stop(context)
        assertFalse(KeepAliveStore.wanted(context))
        KeepAliveController.start(context)
        assertTrue("KeepAliveController.start must persist the user's wish to stay connected", KeepAliveStore.wanted(context))
        KeepAliveController.touchVpn(context)
        assertTrue("VPN heartbeat must be readable by the :guard process", KeepAliveStore.lastVpnBeat(context) > 0L)
        KeepAliveController.stop(context)
        assertFalse("explicit stop must silence the watchdog", KeepAliveStore.wanted(context))
    }

    @Test
    fun disconnectClearsWantedBeforeTheServiceStopIntentIsDelivered() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        KeepAliveController.start(context)
        assertTrue(KeepAliveStore.wanted(context))
        VpnController.disconnect(context)
        assertFalse("the guard must never resurrect a VPN after the user pressed disconnect", KeepAliveStore.wanted(context))
    }
}
