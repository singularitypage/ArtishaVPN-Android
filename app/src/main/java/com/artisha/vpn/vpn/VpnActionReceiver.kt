package com.artisha.vpn.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.artisha.vpn.core.VpnController

/** Notification actions: route through VpnController so keep-alive state is reset correctly. */
class VpnActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_DISCONNECT -> VpnController.disconnect(context)
            ACTION_RECONNECT -> VpnController.reconnect(context)
        }
    }

    companion object {
        const val ACTION_DISCONNECT = "com.artisha.vpn.action.NOTIFICATION_DISCONNECT"
        const val ACTION_RECONNECT = "com.artisha.vpn.action.NOTIFICATION_RECONNECT"
    }
}
