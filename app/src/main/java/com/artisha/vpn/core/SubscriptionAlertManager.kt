package com.artisha.vpn.core

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.artisha.vpn.MainActivity
import com.artisha.vpn.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Local expiration / remaining-traffic notices, at most one per subscription per day. */
object SubscriptionAlertManager {
    private const val CHANNEL_ID = "artisha_subscription_alerts"
    private const val PREFS = "artisha_subscription_alerts"

    fun check(context: Context, subscriptions: List<Subscription>) {
        if (subscriptions.isEmpty()) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Подписка и трафик", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Истечение срока, остаток трафика и проблемы обновления подписки"
                },
            )
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        subscriptions.forEach { subscription ->
            val reasons = ArrayList<String>()
            if (subscription.expiresAt > 0L) {
                val days = ((subscription.expiresAt - now) / 86_400_000.0).let { if (it < 0) -1L else it.toLong() }
                when {
                    days < 0 -> reasons.add("Подписка истекла")
                    days <= 3 -> reasons.add(if (days == 0L) "Подписка истекает сегодня" else "Подписка истекает через $days дн.")
                }
            }
            if (subscription.totalBytes > 0L) {
                val remaining = (subscription.totalBytes - subscription.usedBytes).coerceAtLeast(0L)
                val percent = (remaining * 100.0 / subscription.totalBytes).roundToInt()
                if (percent <= 10) reasons.add("Осталось ${percent}% трафика (${formatBytes(remaining)})")
            }
            if (reasons.isEmpty()) return@forEach
            val signature = today + "|" + reasons.joinToString("|")
            if (prefs.getString(subscription.id, "") == signature) return@forEach
            val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE else PendingIntent.FLAG_UPDATE_CURRENT
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_artisha)
                .setContentTitle(subscription.title.ifBlank { "Artisha Connect" })
                .setContentText(reasons.joinToString(" · "))
                .setStyle(NotificationCompat.BigTextStyle().bigText(reasons.joinToString("\n")))
                .setContentIntent(PendingIntent.getActivity(context, 3100, open, flags))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            runCatching { manager.notify(3000 + (subscription.id.hashCode() and 0x7fff), notification) }
            prefs.edit().putString(subscription.id, signature).apply()
        }
    }
}
