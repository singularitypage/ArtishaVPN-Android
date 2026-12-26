package com.artisha.vpn.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat
import com.artisha.vpn.core.AppRepository
import com.artisha.vpn.core.ConnectionPhase
import com.artisha.vpn.core.VpnController
import com.artisha.vpn.core.VpnRuntime

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val state = AppRepository.get(context).currentState()
        val wasProtecting = KeepAliveStore.wanted(context)
        if ((!state.settings.autoConnect && !wasProtecting) || state.selectedProfile == null) return
        if (VpnRuntime.current().phase == ConnectionPhase.CONNECTED || VpnRuntime.current().phase == ConnectionPhase.CONNECTING) return
        if (VpnService.prepare(context) != null) return
        runCatching {
            val serviceIntent = Intent(context, ArtishaVpnService::class.java).setAction(VpnController.ACTION_START)
            ContextCompat.startForegroundService(context, serviceIntent)
        }
    }
}
