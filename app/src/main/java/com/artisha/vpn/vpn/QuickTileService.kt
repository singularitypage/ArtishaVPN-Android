package com.artisha.vpn.vpn

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.artisha.vpn.MainActivity
import com.artisha.vpn.R
import com.artisha.vpn.core.ConnectionPhase
import com.artisha.vpn.core.VpnController
import com.artisha.vpn.core.VpnRuntime

/**
 * Quick Settings tile: shows the VPN state and connects/disconnects with one tap.
 * First-time VPN consent is finished in MainActivity, where an Activity Result launcher is available.
 */
class QuickTileService : TileService() {
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = Runnable { updateTile() }

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onStopListening() {
        handler.removeCallbacks(refresh)
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val toggle = Runnable { toggleConnection() }
        if (isLocked) unlockAndRun(toggle) else toggle.run()
        handler.removeCallbacks(refresh)
        handler.postDelayed(refresh, 450)
        handler.postDelayed(refresh, 1400)
    }

    private fun toggleConnection() {
        when (VpnRuntime.current().phase) {
            ConnectionPhase.CONNECTED, ConnectionPhase.CONNECTING -> VpnController.disconnect(this)
            else -> {
                if (VpnService.prepare(this) == null) {
                    VpnController.connect(this)
                } else {
                    val intent = Intent(this, MainActivity::class.java)
                        .setAction(MainActivity.ACTION_TILE_CONNECT)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        val pending = PendingIntent.getActivity(
                            this,
                            7911,
                            intent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        )
                        startActivityAndCollapse(pending)
                    } else {
                        @Suppress("DEPRECATION")
                        startActivityAndCollapse(intent)
                    }
                }
            }
        }
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val phase = VpnRuntime.current().phase
        val active = phase == ConnectionPhase.CONNECTED || phase == ConnectionPhase.CONNECTING
        tile.label = "Artisha Connect"
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when (phase) {
                ConnectionPhase.CONNECTED -> "Защищено"
                ConnectionPhase.CONNECTING -> "Подключение…"
                ConnectionPhase.DISCONNECTING -> "Отключение…"
                ConnectionPhase.ERROR -> "Ошибка"
                ConnectionPhase.DISCONNECTED -> "Подключить"
            }
        }
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_artisha)
        tile.updateTile()
    }
}
