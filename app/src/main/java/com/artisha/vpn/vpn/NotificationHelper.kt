package com.artisha.vpn.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.artisha.vpn.MainActivity
import com.artisha.vpn.R
import com.artisha.vpn.core.VpnController

object NotificationHelper {
    const val CHANNEL_ID = "artisha_vpn_status"
    const val NOTIFICATION_ID = 1001

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Состояние VPN",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Постоянное уведомление о работе защищённого соединения Artisha Connect"
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun immutableFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE else PendingIntent.FLAG_UPDATE_CURRENT

    private fun openPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(context, 1, intent, immutableFlags())
    }

    private fun stopPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, VpnActionReceiver::class.java).setAction(VpnActionReceiver.ACTION_DISCONNECT)
        return PendingIntent.getBroadcast(context, 2, intent, immutableFlags())
    }

    private fun restartPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, VpnActionReceiver::class.java).setAction(VpnActionReceiver.ACTION_RECONNECT)
        return PendingIntent.getBroadcast(context, 3, intent, immutableFlags())
    }

    fun build(context: Context, title: String, text: String): Notification {
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_artisha)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openPendingIntent(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(0, "Переподключиться", restartPendingIntent(context))
            .addAction(0, "Отключить", stopPendingIntent(context))
            .build()
    }

    fun startForeground(service: Service, title: String, text: String) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
        } else {
            0
        }
        ServiceCompat.startForeground(service, NOTIFICATION_ID, build(service, title, text), type)
    }

    fun update(context: Context, title: String, text: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, build(context, title, text))
    }

    fun remove(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancel(NOTIFICATION_ID)
    }

    fun removeForeground(service: Service) {
        ServiceCompat.stopForeground(service, ServiceCompat.STOP_FOREGROUND_REMOVE)
        remove(service)
    }
}
