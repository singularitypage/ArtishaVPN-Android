package com.artisha.vpn.vpn

import android.app.Activity
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.artisha.vpn.MainActivity
import com.artisha.vpn.R
import com.artisha.vpn.core.VpnController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * Small cross-process state used by the VPN process and the :guard process.
 * SharedPreferences are not coherent between processes, so this intentionally uses tiny files in
 * filesDir (shared by every process of the app) with atomic rename.
 */
object KeepAliveStore {
    private const val STATE = "keepalive.state"
    private const val BEAT = "keepalive.beat"

    private fun stateFile(context: Context) = File(context.filesDir, STATE)
    private fun beatFile(context: Context) = File(context.filesDir, BEAT)

    private fun writeAtomic(file: File, value: String) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(value)
            if (!tmp.renameTo(file)) {
                file.writeText(value)
                tmp.delete()
            }
        }
    }

    fun wanted(context: Context): Boolean =
        runCatching { stateFile(context.applicationContext).readText().trim() == "1" }.getOrDefault(false)

    fun setWanted(context: Context, wanted: Boolean) =
        writeAtomic(stateFile(context.applicationContext), if (wanted) "1" else "0")

    fun touchVpn(context: Context) =
        writeAtomic(beatFile(context.applicationContext), SystemClock.elapsedRealtime().toString())

    fun lastVpnBeat(context: Context): Long =
        runCatching { beatFile(context.applicationContext).readText().trim().toLong() }.getOrDefault(0L)
}

/**
 * Best-effort "don't swipe me away" machinery for Chinese OEM builds (ColorOS 16/17 on Oppo,
 * OnePlus, Realme; also MIUI/HyperOS/OriginOS where their activity names match).
 *
 * Android itself cannot prevent a user from force-stopping an app. On many global builds a foreground
 * VpnService with START_STICKY survives a recents swipe; on Chinese ColorOS builds the launcher often
 * kills the whole package anyway. We therefore run an additional foreground watch process (:guard),
 * schedule an alarm on task removal, and deep-link the user to battery/autostart/OEM settings.
 */
object KeepAliveController {
    const val ACTION_RESTART_GUARD = "com.artisha.vpn.action.RESTART_GUARD"
    private const val ALARM_REQUEST = 4401
    private const val GUARD_CHANNEL = "artisha_keepalive"
    private const val GUARD_NOTIFICATION = 1002

    private fun vpnServiceIntent(context: Context) =
        Intent(context, ArtishaVpnService::class.java).setAction(VpnController.ACTION_START)

    /** User asked for protection: remember it and bring up the watch process. */
    fun start(context: Context) {
        KeepAliveStore.setWanted(context, true)
        startGuard(context)
    }

    /** Does not change the wanted flag; used by the restart receiver and boot receiver. */
    fun startGuard(context: Context) {
        runCatching {
            ContextCompat.startForegroundService(context, Intent(context, KeepAliveService::class.java))
        }
    }

    fun touchVpn(context: Context) = KeepAliveStore.touchVpn(context)

    /** Explicit user/system stop. The watch process must stay quiet until the next connect. */
    fun stop(context: Context) {
        val app = context.applicationContext
        KeepAliveStore.setWanted(app, false)
        cancelRestart(app)
        runCatching { app.stopService(Intent(app, KeepAliveService::class.java)) }
    }

    fun isVpnRunning(context: Context): Boolean {
        val app = context.applicationContext
        val manager = app.getSystemService(ActivityManager::class.java)
        val listed = runCatching {
            manager?.getRunningServices(100)?.any {
                it.service?.className == ArtishaVpnService::class.java.name
            } == true
        }.getOrDefault(false)
        if (listed) return true
        val beat = KeepAliveStore.lastVpnBeat(app)
        return beat > 0L && SystemClock.elapsedRealtime() - beat in 0..30_000L
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(PowerManager::class.java) ?: return false
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)
    }

    fun notificationsEnabled(context: Context): Boolean =
        runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }.getOrDefault(true)

    fun openBatterySettings(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val direct = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${activity.packageName}"),
            )
            if (runCatching { activity.startActivity(direct) }.isSuccess) return
            val list = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            if (runCatching { activity.startActivity(list) }.isSuccess) return
        }
        openAppDetails(activity)
    }

    fun openAppDetails(activity: Activity) {
        runCatching {
            activity.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${activity.packageName}")),
            )
        }
    }

    /**
     * ColorOS hides autostart and background-activity permissions under several different activity
     * names depending on version/region (ColorOS 12, 13, 14, 15, 16, 17). Try all known entry points;
     * if none exists, fall back to the standard app details screen.
     */
    fun openAutoStartSettings(activity: Activity): Boolean {
        val candidates = listOf(
            // Oppo / OnePlus / Realme ColorOS
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
            ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
            ComponentName("com.oplus.battery", "com.oplus.battery.StartupAppListActivity"),
            ComponentName("com.oplus.battery", "com.oplus.battery.powerconsumption.PowerConsumptionActivity"),
            ComponentName("com.coloros.oppoguardelf", "com.coloros.oppoguardelf.powerconsumption.PowerConsumptionActivity"),
            ComponentName("com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"),
            // Xiaomi / HyperOS
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            // Vivo / OriginOS
            ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
            ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
        )
        for (component in candidates) {
            val intent = Intent().setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val exists = runCatching {
                activity.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null
            }.getOrDefault(false)
            if (!exists) continue
            if (runCatching { activity.startActivity(intent) }.isSuccess) return true
        }
        openAppDetails(activity)
        return false
    }

    fun openRecentAppsSupportPage(activity: Activity) {
        openAppDetails(activity)
    }

    fun scheduleRestart(context: Context, delayMs: Long = 900L) {
        val app = context.applicationContext
        if (!KeepAliveStore.wanted(app)) return
        runCatching {
            val am = app.getSystemService(AlarmManager::class.java) ?: return
            val intent = Intent(app, KeepAliveReceiver::class.java).setAction(ACTION_RESTART_GUARD)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
            val pending = PendingIntent.getBroadcast(app, ALARM_REQUEST, intent, flags)
            val trigger = SystemClock.elapsedRealtime() + delayMs.coerceAtLeast(250L)
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && am.canScheduleExactAlarms() ->
                    am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, trigger, pending)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ->
                    am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, trigger, pending)
                else -> am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, trigger, pending)
            }
        }
    }

    fun cancelRestart(context: Context) {
        runCatching {
            val app = context.applicationContext
            val am = app.getSystemService(AlarmManager::class.java) ?: return
            val intent = Intent(app, KeepAliveReceiver::class.java).setAction(ACTION_RESTART_GUARD)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
            val pending = PendingIntent.getBroadcast(app, ALARM_REQUEST, intent, flags)
            am.cancel(pending)
            pending.cancel()
        }
    }

    internal fun ensureForegroundNotification(service: Service) {
        val manager = service.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val old = manager?.getNotificationChannel(GUARD_CHANNEL)
            if (old == null) {
                val channel = NotificationChannel(
                    GUARD_CHANNEL,
                    "Artisha Connect · защита процесса",
                    NotificationManager.IMPORTANCE_MIN,
                ).apply {
                    description = "Служба, которая возвращает VPN после закрытия приложения в недавних. Без звука."
                    setShowBadge(false)
                    enableLights(false)
                    enableVibration(false)
                    setSound(null, null)
                    lockscreenVisibility = Notification.VISIBILITY_SECRET
                }
                manager?.createNotificationChannel(channel)
            }
        }
        val open = PendingIntent.getActivity(
            service,
            4411,
            Intent(service, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0),
        )
        val notification = NotificationCompat.Builder(service, GUARD_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_artisha)
            .setContentTitle("Artisha Connect · защита процесса")
            .setContentText("Соединение восстанавливается после свайпа в недавних")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else 0
        ServiceCompat.startForeground(service, GUARD_NOTIFICATION, notification, type)
    }
}

/**
 * Separate-process foreground watcher. It does not hold any VPN state; it only checks whether the
 * real VpnService is alive and asks it to reconnect if ColorOS killed the main process.
 */
class KeepAliveService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var watchJob: Job? = null

    override fun onCreate() {
        super.onCreate()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!KeepAliveStore.wanted(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        runCatching { KeepAliveController.ensureForegroundNotification(this) }
        if (watchJob?.isActive != true) {
            watchJob = scope.launch {
                var lastAttempt = 0L
                while (isActive) {
                    if (!KeepAliveStore.wanted(this@KeepAliveService)) {
                        stopSelf()
                        break
                    }
                    // Persistent watchdog: if ColorOS kills the whole package before onTaskRemoved
                    // gets a chance to run, this pending alarm brings :guard back within 30 s.
                    KeepAliveController.scheduleRestart(this@KeepAliveService, 30_000L)
                    val now = SystemClock.elapsedRealtime()
                    if (!KeepAliveController.isVpnRunning(this@KeepAliveService) && now - lastAttempt > 8_000L) {
                        lastAttempt = now
                        runCatching {
                            ContextCompat.startForegroundService(
                                this@KeepAliveService,
                                Intent(this@KeepAliveService, ArtishaVpnService::class.java)
                                    .setAction(VpnController.ACTION_START),
                            )
                        }
                    }
                    delay(3_000L)
                }
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        KeepAliveController.scheduleRestart(this, 700L)
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        watchJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

class KeepAliveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != KeepAliveController.ACTION_RESTART_GUARD) return
        val app = context.applicationContext
        if (!KeepAliveStore.wanted(app)) return
        KeepAliveController.startGuard(app)
        if (!KeepAliveController.isVpnRunning(app)) {
            runCatching {
                ContextCompat.startForegroundService(app, Intent(app, ArtishaVpnService::class.java).setAction(VpnController.ACTION_START))
            }
            KeepAliveController.scheduleRestart(app, 2_500L)
        } else {
            // Healthy again: only keep a sparse 30-second watchdog, not a busy alarm loop.
            KeepAliveController.scheduleRestart(app, 30_000L)
        }
    }
}
