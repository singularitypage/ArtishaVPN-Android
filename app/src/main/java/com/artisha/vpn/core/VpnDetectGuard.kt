package com.artisha.vpn.core

import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.artisha.vpn.ArtishaApp
import com.artisha.vpn.MainActivity
import com.artisha.vpn.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class VpnDetectAlert(val packageName: String, val appName: String, val detectedAt: Long, val count: Int, val evidence: String = "")

/**
 * Local VPN-detection shield. It never attacks or modifies another app and does not inspect
 * another app's memory or messages. After the user grants usage access it looks at the
 * foreground app plus that app's Android traffic counters, and only warns when a known
 * Russian/related app is actually transferring data while the VPN is connected and the app
 * is routed through the VPN. Merely installing or opening an app is not enough.
 */
object VpnDetectGuard {
    private const val CHANNEL_ID = "artisha_vpn_detect_guard"
    private const val NOTIFICATION_ID = 1002
    private const val PREFS = "artisha_vpn_detect_guard"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_PROMPT_DISMISSED = "prompt_dismissed"
    private const val NETWORK_THRESHOLD = 2048L
    private val explicit = mapOf(
        "ru.oneme.app" to "MAX",
        "com.vk.max" to "MAX",
        "com.vkontakte.android" to "VK",
        "com.vk.messenger" to "VK Мессенджер",
        "ru.ok.android" to "Одноклассники",
        "ru.mail.mailapp" to "Почта Mail",
        "ru.mail.android.mailapp" to "Mail.ru",
        "com.yandex.browser" to "Яндекс Браузер",
        "ru.yandex.searchplugin" to "Яндекс",
        "ru.yandex.yandexnavi" to "Яндекс Навигатор",
        "ru.yandex.maps" to "Яндекс Карты",
        "ru.yandex.market.pers" to "Яндекс Маркет",
        "ru.yandex.taxi" to "Яндекс Go",
        "ru.yandex.music" to "Яндекс Музыка",
        "ru.yandex.weatherchat" to "Яндекс Погода",
        "ru.vk.store" to "RuStore",
        "ru.rutube.app" to "RUTUBE",
        "ru.gosuslugi" to "Госуслуги",
        "ru.sberbankmobile" to "СберБанк",
        "com.idamob.tinkoff.android" to "Т-Банк",
        "ru.ozon.app.android" to "Ozon",
        "com.wildberries.ru" to "Wildberries",
        "com.avito.android" to "Авито",
        "ru.doublegis.gis" to "2ГИС",
        "ru.okko.app" to "Okko",
        "com.kinopoisk.app" to "Кинопоиск",
        "com.alfabank.mobile.android" to "Альфа-Банк",
        "ru.mts.mymts" to "Мой МТС",
        "ru.megafon.mlk" to "МегаФон",
        "ru.tele2.mytele2" to "t2",
        "ru.boosty.app" to "Boosty"
    )
    private val russianPrefixes = listOf("ru.", "com.vk", "com.vkontakte", "com.yandex.")
    private val _alert = MutableStateFlow<VpnDetectAlert?>(null)
    val alert: StateFlow<VpnDetectAlert?> = _alert.asStateFlow()
    private val _usageAccess = MutableStateFlow(false)
    val usageAccess: StateFlow<Boolean> = _usageAccess.asStateFlow()
    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()
    private val _promptDismissed = MutableStateFlow(false)
    val promptDismissed: StateFlow<Boolean> = _promptDismissed.asStateFlow()
    @Volatile private var started = false
    @Volatile private var appContext: Context? = null
    private var lastForeground: String? = null
    private var lastTraffic: Long = -1L
    private var triggeredForForeground = false
    private var hits = 0
    private val scheduler = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "artisha-vpn-detect-guard").apply { isDaemon = true }
    }

    fun start(context: Context) {
        if (started) return
        started = true
        appContext = context.applicationContext
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _enabled.value = prefs.getBoolean(KEY_ENABLED, false)
        _promptDismissed.value = prefs.getBoolean(KEY_PROMPT_DISMISSED, false)
        createChannel(context)
        scheduler.scheduleWithFixedDelay({ runCatching { scan(context) } }, 1500L, 2000L, TimeUnit.MILLISECONDS)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        _enabled.value = enabled
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (!enabled) { lastForeground = null; lastTraffic = -1L; triggeredForForeground = false; dismiss(context) }
    }

    fun dismissPrompt(context: Context) {
        _promptDismissed.value = true
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_PROMPT_DISMISSED, true).apply()
    }

    fun dismiss(context: Context) {
        _alert.value = null
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
    }

    fun usageAccessIntent(context: Context): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun hasUsageAccess(context: Context): Boolean {
        return try {
            val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) { false }
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(CHANNEL_ID, "VPN-детект-щит", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Предупреждения о сетевой активности приложений, проверяющих VPN"
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun scan(context: Context) {
        val access = hasUsageAccess(context)
        if (_usageAccess.value != access) _usageAccess.value = access
        if (!access || !_enabled.value) { lastForeground = null; lastTraffic = -1L; return }
        if (VpnRuntime.current().phase != ConnectionPhase.CONNECTED) { lastForeground = null; lastTraffic = -1L; return }
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? android.app.usage.UsageStatsManager ?: return
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 8000L, now) ?: return
        val event = android.app.usage.UsageEvents.Event()
        var latestPackage: String? = null
        var latestAt = 0L
        while (events.hasNextEvent()) {
            if (!events.getNextEvent(event)) continue
            val foreground = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) event.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED
                else event.eventType == android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND
            if (foreground && event.timeStamp >= latestAt) { latestAt = event.timeStamp; latestPackage = event.packageName }
        }
        val pkg = latestPackage ?: return
        val label = watchedLabel(context, pkg) ?: run { lastForeground = pkg; triggeredForForeground = false; lastTraffic = -1L; return }
        val total = trafficTotalBytes(context, pkg)
        if (pkg != lastForeground) {
            lastForeground = pkg; lastTraffic = total; triggeredForForeground = false
            return
        }
        if (triggeredForForeground || total < 0) { lastTraffic = total; return }
        val delta = if (lastTraffic >= 0 && total >= lastTraffic) total - lastTraffic else 0L
        lastTraffic = total
        if (delta < NETWORK_THRESHOLD) return
        val settings = runCatching { ArtishaApp.instance.repository.currentState().settings }.getOrNull() ?: return
        if (!routesThroughVpn(pkg, settings)) return
        triggeredForForeground = true
        trigger(context, pkg, label, delta, now)
    }

    private fun routesThroughVpn(pkg: String, settings: AppSettings): Boolean = when (settings.splitMode) {
        SplitMode.OFF -> true
        SplitMode.EXCLUDE -> pkg !in settings.splitPackages
        SplitMode.INCLUDE -> settings.splitPackages.isEmpty() || pkg in settings.splitPackages
    }

    private fun trafficTotalBytes(context: Context, pkg: String): Long {
        return try {
            val uid = context.packageManager.getApplicationInfo(pkg, 0).uid
            val rx = android.net.TrafficStats.getUidRxBytes(uid)
            val tx = android.net.TrafficStats.getUidTxBytes(uid)
            if (rx < 0 || tx < 0) -1L else rx + tx
        } catch (_: Exception) { -1L }
    }

    private fun watchedLabel(context: Context, pkg: String): String? {
        val explicitLabel = explicit[pkg]
        if (explicitLabel != null) return explicitLabel
        if (russianPrefixes.none { pkg.startsWith(it) }) return null
        return try {
            val info = context.packageManager.getApplicationInfo(pkg, 0)
            context.packageManager.getApplicationLabel(info).toString().take(80).ifBlank { pkg }
        } catch (_: Exception) { pkg }
    }

    private fun trigger(context: Context, pkg: String, label: String, bytes: Long, now: Long) {
        hits += 1
        val kb = (bytes + 1023) / 1024
        val evidence = "сетевая активность ≈ " + kb + " КБ за 2 с при включённом VPN — возможна проверка VPN-соединения"
        val value = VpnDetectAlert(pkg, label, now, hits, evidence)
        _alert.value = value
        VpnRuntime.addLog(2, "VPN-детект-щит: " + label + " · " + evidence)
        Telemetry.reportDetection(context, pkg, label, evidence)
        try {
            val intent = Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
            val pi = PendingIntent.getActivity(context, 9, intent, flags)
            val text = label + ": " + evidence + ". Не вводите платёжные и личные данные в этом приложении, пока VPN включён."
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_artisha)
                .setContentTitle("VPN-детект-щит · " + label)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setContentIntent(pi).setAutoCancel(true).setOnlyAlertOnce(false).build()
            if (NotificationManagerCompat.from(context).areNotificationsEnabled()) NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) { }
    }
}
