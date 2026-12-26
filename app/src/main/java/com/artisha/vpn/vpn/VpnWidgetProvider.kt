package com.artisha.vpn.vpn

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.widget.RemoteViews
import com.artisha.vpn.MainActivity
import com.artisha.vpn.R
import com.artisha.vpn.core.ConnectionPhase
import com.artisha.vpn.core.VpnRuntime

/** Compact 1x1/2x1 home-screen tile: shows the tunnel phase and toggles it on tap. */
class VpnWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { update(context, appWidgetManager, it) }
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, VpnWidgetProvider::class.java))
            ids.forEach { update(context, manager, it) }
        }

        private fun update(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val phase = VpnRuntime.current().phase
            val label = when (phase) {
                ConnectionPhase.CONNECTED -> "ЗАЩИЩЕНО"
                ConnectionPhase.CONNECTING -> "ПОДКЛЮЧЕНИЕ…"
                ConnectionPhase.DISCONNECTING -> "ОТКЛЮЧЕНИЕ…"
                ConnectionPhase.ERROR -> "ОШИБКА"
                ConnectionPhase.DISCONNECTED -> "ОТКЛЮЧЕНО"
            }
            val color = when (phase) {
                ConnectionPhase.CONNECTED -> Color.parseColor("#65E6BE")
                ConnectionPhase.CONNECTING, ConnectionPhase.DISCONNECTING -> Color.parseColor("#FFD166")
                ConnectionPhase.ERROR -> Color.parseColor("#FF8A99")
                ConnectionPhase.DISCONNECTED -> Color.parseColor("#8EAFCB")
            }
            val views = RemoteViews(context.packageName, R.layout.widget_vpn)
            views.setTextViewText(R.id.widget_status, label)
            views.setTextColor(R.id.widget_status, color)
            val intent = Intent(context, MainActivity::class.java)
                .setAction(MainActivity.ACTION_WIDGET_TOGGLE)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE else PendingIntent.FLAG_UPDATE_CURRENT
            views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 900, intent, flags))
            manager.updateAppWidget(widgetId, views)
        }
    }
}
