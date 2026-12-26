package com.artisha.vpn.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.artisha.vpn.core.ConnectionPhase
import com.artisha.vpn.core.VpnController
import com.artisha.vpn.core.VpnRuntime

/**
 * Public task automation entry point (Tasker, MacroDroid, adb):
 *   adb shell am broadcast -a com.artisha.vpn.action.CONNECT -n com.artisha.vpn/.vpn.AutomationReceiver
 * Disconnect/Toggle work without special permissions; Connect needs the VPN consent granted earlier.
 */
class AutomationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_CONNECT -> VpnController.connect(context)
            ACTION_DISCONNECT -> VpnController.disconnect(context)
            ACTION_RECONNECT -> VpnController.reconnect(context)
            ACTION_TOGGLE -> {
                val phase = VpnRuntime.current().phase
                if (phase == ConnectionPhase.CONNECTED || phase == ConnectionPhase.CONNECTING || phase == ConnectionPhase.DISCONNECTING) {
                    VpnController.disconnect(context)
                } else {
                    VpnController.connect(context)
                }
            }
        }
    }

    companion object {
        const val ACTION_CONNECT = "com.artisha.vpn.action.CONNECT"
        const val ACTION_DISCONNECT = "com.artisha.vpn.action.DISCONNECT"
        const val ACTION_RECONNECT = "com.artisha.vpn.action.RECONNECT"
        const val ACTION_TOGGLE = "com.artisha.vpn.action.TOGGLE"
    }
}
