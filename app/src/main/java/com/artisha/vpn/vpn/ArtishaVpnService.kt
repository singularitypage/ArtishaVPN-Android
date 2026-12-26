package com.artisha.vpn.vpn

import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.Process
import android.system.OsConstants
import android.util.Log
import com.artisha.vpn.ArtishaApp
import com.artisha.vpn.BuildConfig
import com.artisha.vpn.core.AppSettings
import com.artisha.vpn.core.ConfigBuilder
import com.artisha.vpn.core.ConnectionPhase
import com.artisha.vpn.core.LogLine
import com.artisha.vpn.core.Profile
import com.artisha.vpn.core.SplitMode
import com.artisha.vpn.core.AppTraffic
import com.artisha.vpn.core.TrafficUsageStore
import com.artisha.vpn.core.VpnController
import com.artisha.vpn.core.VpnRuntime
import com.artisha.vpn.core.WatchdogPolicy
import com.artisha.vpn.core.formatSpeed
import com.artisha.vpn.core.formatTimer
import io.nekohasekai.libbox.BridgeOptions
import io.nekohasekai.libbox.BridgeSession
import io.nekohasekai.libbox.CommandClient
import io.nekohasekai.libbox.CommandClientHandler
import io.nekohasekai.libbox.CommandClientOptions
import io.nekohasekai.libbox.CommandServer
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.ConnectionEvents
import io.nekohasekai.libbox.ConnectionOwner
import io.nekohasekai.libbox.InterfaceUpdateListener
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.LocalDNSTransport
import io.nekohasekai.libbox.LogIterator
import io.nekohasekai.libbox.NeighborUpdateListener
import io.nekohasekai.libbox.NetworkInterface as LibboxNetworkInterface
import io.nekohasekai.libbox.NetworkInterfaceIterator
import io.nekohasekai.libbox.OutboundGroupIterator
import io.nekohasekai.libbox.OutboundGroupItemIterator
import io.nekohasekai.libbox.OverrideOptions
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.PlatformUser
import io.nekohasekai.libbox.RoutePrefix
import io.nekohasekai.libbox.RoutePrefixIterator
import io.nekohasekai.libbox.SetupOptions
import io.nekohasekai.libbox.ShellSession
import io.nekohasekai.libbox.StatusMessage
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.SystemProxyStatus
import io.nekohasekai.libbox.TunOptions
import io.nekohasekai.libbox.WIFIState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.URL
import java.net.NetworkInterface as JavaNetworkInterface

class ArtishaVpnService : VpnService() {

    private class UserFacingException(message: String) : Exception(message)

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val commandMutex = Mutex()
    private val platform = PlatformImpl()

    @Volatile
    private var commandServer: CommandServer? = null
    @Volatile
    private var commandClient: CommandClient? = null
    private var commandClientJob: Job? = null
    private var statsJob: Job? = null
    private var watchdogJob: Job? = null

    @Volatile
    private var tunFd: ParcelFileDescriptor? = null

    private var setupComplete = false
    private var connectedAt = 0L
    private var currentIncludePackages: List<String> = emptyList()
    private var currentExcludePackages: List<String> = emptyList()
    @Volatile
    private var killSwitchEnabled = false
    @Volatile
    private var sessionAppTraffic: List<AppTraffic> = emptyList()

    private val networkLock = Any()
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var networkCallbackThread: HandlerThread? = null
    private var interfaceListener: InterfaceUpdateListener? = null
    @Volatile
    private var underlyingNetwork: Network? = null

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            VpnController.ACTION_STOP -> {
                KeepAliveController.stop(this)
                if (VpnRuntime.current().phase == ConnectionPhase.DISCONNECTED && commandServer == null && tunFd == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                NotificationHelper.startForeground(this, "Artisha Connect", "Отключение…")
                serviceScope.launch {
                    commandMutex.withLock { stopInternalLocked(removeNotification = true) }
                    stopSelf()
                }
            }

            VpnController.ACTION_RESTART, VpnController.ACTION_RELOAD -> {
                NotificationHelper.startForeground(this, "Artisha Connect", "Переподключение…")
                serviceScope.launch {
                    commandMutex.withLock {
                        stopInternalLocked(removeNotification = false)
                        delay(350)
                        startInternalLocked()
                    }
                }
            }

            VpnController.ACTION_URL_TEST -> {
                if (VpnRuntime.current().phase == ConnectionPhase.CONNECTED) {
                    serviceScope.launch {
                        var waited = 0
                        while (isActive && commandClient == null && waited < 6_000) {
                            delay(200)
                            waited += 200
                        }
                        val client = commandClient
                        if (client != null) {
                            runCatching { client.urlTest(ConfigBuilder.AUTO_TAG) }
                                .onFailure { VpnRuntime.addLog(2, "Пинг не запущен: ${VpnRuntime.redact(it.message ?: "ошибка")}") }
                        } else {
                            VpnRuntime.addLog(2, "Пинг не запущен: клиент ядра ещё не готов")
                        }
                    }
                }
            }

            else -> {
                val phase = VpnRuntime.current().phase
                if (phase == ConnectionPhase.CONNECTED || phase == ConnectionPhase.CONNECTING) {
                    NotificationHelper.startForeground(this, "Artisha Connect", "Соединение защищено")
                    return START_STICKY
                }
                NotificationHelper.startForeground(this, "Artisha Connect", "Подключение…")
                serviceScope.launch {
                    commandMutex.withLock {
                        if (VpnRuntime.current().phase != ConnectionPhase.CONNECTED) {
                            startInternalLocked()
                        }
                    }
                }
            }
        }
        return if (intent?.action == VpnController.ACTION_STOP || intent?.action == VpnController.ACTION_URL_TEST) {
            START_NOT_STICKY
        } else {
            START_STICKY
        }
    }

    private suspend fun startInternalLocked() {
        val repository = ArtishaApp.repository(this)
        val appState = repository.currentState()
        val selected = appState.selectedProfile
        if (selected == null) {
            val message = "Добавьте подписку или выберите профиль"
            VpnRuntime.markError(message)
            VpnWidgetProvider.updateAll(applicationContext)
            KeepAliveController.stop(this)
            NotificationHelper.removeForeground(this)
            stopSelf()
            return
        }
        val settings = appState.settings
        killSwitchEnabled = settings.killSwitch
        VpnRuntime.markConnecting(selected.id)
        VpnWidgetProvider.updateAll(applicationContext)
        VpnRuntime.addLog(1, if (settings.autoSelectServer) "Подключение · авто-выбор сервера…" else "Подключение к «${selected.name}»…")

        try {
            val workDir = prepareRuleFiles()
            ensureLibboxSetup(workDir)
            val config = ConfigBuilder.build(selected, appState.profiles, settings, workDir)
            Libbox.checkConfig(config)

            val (include, exclude) = effectivePackages(settings)
            currentIncludePackages = include
            currentExcludePackages = exclude
            val override = OverrideOptions().apply {
                autoRedirect = false
                includePackage = StringListIterator(include)
                excludePackage = StringListIterator(exclude)
            }

            val serverHandler = object : CommandServerHandler {
                override fun getSystemProxyStatus(): SystemProxyStatus =
                    SystemProxyStatus().apply {
                        available = false
                        enabled = false
                    }

                override fun serviceReload() {
                    VpnController.reconnect(this@ArtishaVpnService)
                }

                override fun serviceStop() {
                    VpnController.disconnect(this@ArtishaVpnService)
                }

                override fun setSystemProxyEnabled(enabled: Boolean) = Unit

                override fun writeDebugMessage(message: String?) {
                    if (!message.isNullOrBlank()) VpnRuntime.addLog(0, message)
                }

                override fun connectSSHAgent(): Int = -1

                override fun triggerNativeCrash() = Unit
            }

            val server = Libbox.newCommandServer(serverHandler, platform)
            commandServer = server
            server.start()
            server.startOrReloadService(config, override)
            if (tunFd == null) throw UserFacingException("Ядро не создало VPN-интерфейс")

            connectedAt = System.currentTimeMillis()
            VpnRuntime.markConnected(selected.id, connectedAt)
            VpnWidgetProvider.updateAll(applicationContext)
            VpnRuntime.addLog(
                1,
                "Соединение установлено: ${selected.protocolLabel} · ${if (selected.isQuic) "UDP" else "TCP"} ${selected.port}",
            )
            NotificationHelper.update(this, "Artisha Connect · Защищено", "${selected.name} · ${formatTimer(0)}")
            startStatsLoop(selected)
            startWatchdog()
            startCommandClient(selected.id)
            // Start the watch process only after a real connection exists. Previously it was started
            // on every ACTION_START (even while connecting/failing), and a stale "wanted" flag could
            // make :guard resurrect the tunnel right after the user turned it off.
            KeepAliveController.start(this)
            KeepAliveController.touchVpn(this)
        } catch (e: CancellationException) {
            stopInternalLocked(removeNotification = true)
            throw e
        } catch (e: Throwable) {
            Log.e(TAG, "Start failed: ${e.javaClass.simpleName}")
            stopInternalLocked(removeNotification = true)
            KeepAliveController.stop(this)
            val raw = when (e) {
                is UserFacingException -> e.message ?: "Не удалось подключиться"
                else -> "Не удалось подключиться: ${(e.message ?: e.javaClass.simpleName).take(220)}"
            }
            val message = VpnRuntime.redact(raw)
            VpnRuntime.addLog(3, message)
            VpnRuntime.markError(message)
            VpnWidgetProvider.updateAll(applicationContext)
            NotificationHelper.removeForeground(this)
            stopSelf()
        }
    }

    private fun effectivePackages(settings: AppSettings): Pair<List<String>, List<String>> {
        val include = ArrayList<String>()
        val exclude = ArrayList<String>()
        when (settings.splitMode) {
            SplitMode.INCLUDE -> {
                if (settings.splitPackages.isNotEmpty()) {
                    include.addAll(settings.splitPackages)
                    if (packageName !in include) include.add(packageName)
                }
            }
            SplitMode.EXCLUDE -> exclude.addAll(settings.splitPackages.filter { it != packageName })
            SplitMode.OFF -> Unit
        }
        return include to exclude
    }

    private fun prepareRuleFiles(): File {
        val workDir = File(filesDir, "sing-box")
        if (!workDir.exists()) workDir.mkdirs()
        for (name in RULE_FILES) {
            val bytes = assets.open("rules/$name").use { it.readBytes() }
            val dest = File(workDir, name)
            if (!dest.exists() || dest.length() != bytes.size.toLong()) {
                val tmp = File(workDir, "$name.tmp")
                tmp.writeBytes(bytes)
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    dest.writeBytes(bytes)
                    tmp.delete()
                }
            }
        }
        return workDir
    }

    private fun ensureLibboxSetup(workDir: File) {
        if (setupComplete) return
        val options = SetupOptions().apply {
            basePath = filesDir.absolutePath
            workingPath = workDir.absolutePath
            tempPath = cacheDir.absolutePath
            commandServerListenPort = 0
            commandServerSecret = ""
            logMaxLines = 2000L
            debug = BuildConfig.DEBUG
            crashReportSource = "Artisha Connect"
            appVersion = BuildConfig.VERSION_CODE.toString()
            appMarketingVersion = BuildConfig.VERSION_NAME
            oomKillerEnabled = false
            oomKillerDisabled = false
            powerReportEnabled = false
        }
        Libbox.setup(options)
        setupComplete = true
    }

    private fun startCommandClient(profileId: String) {
        commandClientJob?.cancel()
        commandClientJob = serviceScope.launch {
            delay(250)
            if (VpnRuntime.current().phase != ConnectionPhase.CONNECTED) return@launch
            try {
                val options = CommandClientOptions().apply {
                    addCommand(Libbox.CommandGroup)
                    addCommand(Libbox.CommandLog)
                }
                val handler = object : CommandClientHandler {
                    override fun clearLogs() = Unit
                    override fun connected() = Unit
                    override fun disconnected(message: String?) = Unit
                    override fun initializeClashMode(modeList: StringIterator?, currentMode: String?) = Unit
                    override fun setDefaultLogLevel(level: Int) = Unit
                    override fun updateClashMode(newMode: String?) = Unit
                    override fun writeConnectionEvents(events: ConnectionEvents?) = Unit
                    override fun writeOutbounds(outbounds: OutboundGroupItemIterator?) = Unit
                    override fun writeStatus(status: StatusMessage?) = Unit

                    override fun writeGroups(groups: OutboundGroupIterator?) {
                        if (groups == null) return
                        runCatching {
                            val delays = LinkedHashMap<String, Int>()
                            while (groups.hasNext()) {
                                val group = groups.next() ?: continue
                                val items = group.getItems() ?: continue
                                while (items.hasNext()) {
                                    val item = items.next() ?: continue
                                    val delayMs = item.getURLTestDelay()
                                    val tag = item.getTag()
                                    if (delayMs > 0 && !tag.isNullOrBlank()) delays[tag] = delayMs
                                }
                            }
                            if (delays.isNotEmpty()) VpnRuntime.updateLatencies(delays)
                        }
                    }

                    override fun writeLogs(logs: LogIterator?) {
                        if (logs == null) return
                        runCatching {
                            while (logs.hasNext()) {
                                val entry = logs.next() ?: continue
                                VpnRuntime.addCoreLog(entry.getLevel(), entry.getMessage().orEmpty())
                            }
                        }
                    }
                }
                val client = CommandClient(handler, options)
                commandClient = client
                client.connect()
                // Ping first, then every minute while the app is visible. The full 50+ server list test
                // runs only in the foreground (battery/data); the core's own urltest still protects
                // auto-select in background. Returning to the app triggers an immediate refresh.
                // Between rounds stale values for servers that stopped answering are pruned.
                var warmupAttempts = 0
                var roundStartedAt = 0L
                while (isActive && VpnRuntime.current().phase == ConnectionPhase.CONNECTED) {
                    if (!VpnRuntime.isUiVisible()) {
                        warmupAttempts = PING_WARMUP_ATTEMPTS
                        delay(PING_BACKGROUND_POLL_MS)
                        continue
                    }
                    if (roundStartedAt != 0L) VpnRuntime.pruneStaleLatencies(roundStartedAt)
                    roundStartedAt = System.currentTimeMillis()
                    runCatching { client.urlTest(ConfigBuilder.AUTO_TAG) }
                    if (warmupAttempts < PING_WARMUP_ATTEMPTS) {
                        delay(PING_WARMUP_INTERVAL_MS)
                        if (VpnRuntime.current().phase != ConnectionPhase.CONNECTED) break
                        val ids = ArtishaApp.repository(this@ArtishaVpnService).currentState().profiles.map { it.id }
                        val hasLatency = ids.isNotEmpty() && ids.all { (VpnRuntime.current().latencies[it] ?: 0) > 0 }
                        warmupAttempts++
                        if (hasLatency) {
                            warmupAttempts = PING_WARMUP_ATTEMPTS
                            delay(PING_REFRESH_INTERVAL_MS - PING_WARMUP_INTERVAL_MS)
                        }
                    } else {
                        delay(PING_REFRESH_INTERVAL_MS)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                VpnRuntime.addLog(2, "Диагностика ядра недоступна: ${VpnRuntime.redact(e.message ?: "ошибка")}")
            }
        }
    }

    private fun startStatsLoop(selected: Profile) {
        statsJob?.cancel()
        val uid = Process.myUid()
        fun readRx(): Long {
            val value = TrafficStatsCompat.uidRx(uid)
            return if (value >= 0L) value else TrafficStatsCompat.totalRx()
        }
        fun readTx(): Long {
            val value = TrafficStatsCompat.uidTx(uid)
            return if (value >= 0L) value else TrafficStatsCompat.totalTx()
        }
        statsJob = serviceScope.launch {
            var baseRx = readRx()
            var baseTx = readTx()
            var prevRx = baseRx
            var prevTx = baseTx
            var lastTime = System.nanoTime()
            val downHistory = ArrayList<Float>()
            val upHistory = ArrayList<Float>()
            val uidLabels = runCatching {
                packageManager.getInstalledApplications(0).filter { it.uid != uid }.associateBy({ it.uid }, { it })
            }.getOrDefault(emptyMap())
            val appPrevRx = uidLabels.keys.associateWith { TrafficStatsCompat.uidRx(it).coerceAtLeast(0L) }.toMutableMap()
            val appPrevTx = uidLabels.keys.associateWith { TrafficStatsCompat.uidTx(it).coerceAtLeast(0L) }.toMutableMap()
            val appRxAccum = HashMap<Int, Long>()
            val appTxAccum = HashMap<Int, Long>()
            var tick = 0
  while (isActive) {
  delay(1000)
  if (VpnRuntime.current().phase != ConnectionPhase.CONNECTED) break
  if (tick % 5 == 0) KeepAliveController.touchVpn(this@ArtishaVpnService)
                val now = System.nanoTime()
                val elapsed = ((now - lastTime).coerceAtLeast(1L)) / 1_000_000_000.0
                lastTime = now
                val rx = readRx()
                val tx = readTx()
                val downRate = ((rx - prevRx).coerceAtLeast(0L) / elapsed).toLong()
                val upRate = ((tx - prevTx).coerceAtLeast(0L) / elapsed).toLong()
                prevRx = rx
                prevTx = tx
                downHistory.add(downRate.toFloat())
                upHistory.add(upRate.toFloat())
                if (downHistory.size > 36) downHistory.removeAt(0)
                if (upHistory.size > 36) upHistory.removeAt(0)
                VpnRuntime.updateStats(
                    downRate = downRate,
                    upRate = upRate,
                    downTotal = (rx - baseRx).coerceAtLeast(0L),
                    upTotal = (tx - baseTx).coerceAtLeast(0L),
                    downHistory = downHistory.toList(),
                    upHistory = upHistory.toList(),
                )
                tick++
                if (tick % 10 == 0) {
                    for (appUid in uidLabels.keys) {
                        val rxNow = TrafficStatsCompat.uidRx(appUid)
                        val txNow = TrafficStatsCompat.uidTx(appUid)
                        if (rxNow >= 0L) {
                            val delta = (rxNow - (appPrevRx[appUid] ?: rxNow)).coerceAtLeast(0L)
                            if (delta > 0) appRxAccum[appUid] = (appRxAccum[appUid] ?: 0L) + delta
                            appPrevRx[appUid] = rxNow
                        }
                        if (txNow >= 0L) {
                            val delta = (txNow - (appPrevTx[appUid] ?: txNow)).coerceAtLeast(0L)
                            if (delta > 0) appTxAccum[appUid] = (appTxAccum[appUid] ?: 0L) + delta
                            appPrevTx[appUid] = txNow
                        }
                    }
                    sessionAppTraffic = appRxAccum.keys.mapNotNull { appUid ->
                        val info = uidLabels[appUid] ?: return@mapNotNull null
                        val rxBytes = appRxAccum[appUid] ?: 0L
                        val txBytes = appTxAccum[appUid] ?: 0L
                        if (rxBytes + txBytes <= 0L) null else AppTraffic(
                            label = runCatching { packageManager.getApplicationLabel(info).toString() }.getOrDefault(info.packageName),
                            packageName = info.packageName,
                            rxBytes = rxBytes,
                            txBytes = txBytes,
                        )
                    }.sortedByDescending { it.total }.take(12)
                }
                if (tick % 2 == 1) {
                    val snapshot = VpnRuntime.current()
                    val seconds = ((System.currentTimeMillis() - connectedAt) / 1000).coerceAtLeast(0)
                    NotificationHelper.update(
                        this@ArtishaVpnService,
                        "Artisha Connect · Защищено",
                        "${selected.name} · ${formatTimer(seconds)} · ↓ ${formatSpeed(snapshot.downloadBytesPerSec)}",
                    )
                }
            }
        }
    }

    /** HTTPS probes go through the active TUN (cleartext is forbidden by the manifest); 3 failed rounds trigger failover. */
    private fun startWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = serviceScope.launch(Dispatchers.IO) {
            var failures = 0
            while (isActive) {
                delay(WatchdogPolicy.PROBE_INTERVAL_MS)
                if (VpnRuntime.current().phase != ConnectionPhase.CONNECTED) break
                if (probeTunnel()) {
                    failures = 0
                    continue
                }
                failures++
                VpnRuntime.addLog(2, "Watchdog: проверка туннеля не прошла ($failures/${WatchdogPolicy.FAILURE_THRESHOLD})")
                if (failures >= WatchdogPolicy.FAILURE_THRESHOLD) {
                    val failedId = VpnRuntime.current().activeProfileId
                    val switched = tryFailover()
                    if (!switched) {
                        // A probe can be blocked on the exit node while the tunnel is fine. Never force
                        // reconnect without a confirmed alternative — that caused periodic voice-call drops.
                        VpnRuntime.addLog(2, "Watchdog: альтернативный сервер не найден — оставляем текущее подключение")
                    }
                    if (failedId != null) failures = 0
                }
            }
        }
    }

    private fun probeTunnel(): Boolean {
        for (endpoint in WatchdogPolicy.PROBE_ENDPOINTS) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    useCaches = false
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                }
                if (connection.responseCode in 200..399) return true
            } catch (_: Exception) {
                // Try the second endpoint; total failure is handled by the caller.
            } finally {
                runCatching { connection?.disconnect() }
            }
        }
        return false
    }

    private fun tryFailover(): Boolean {
        val repository = ArtishaApp.repository(this)
        val state = repository.currentState()
        val profiles = state.subscriptions.flatMap { it.profiles }.distinctBy { it.id }
        val backupIds = state.subscriptions
            .firstOrNull { it.id == state.settings.backupSubscriptionId }
            ?.profiles?.map { it.id }?.toSet().orEmpty()
        val snapshot = VpnRuntime.current()
        val next = WatchdogPolicy.pickFallback(
            profiles = profiles,
            backupSubscriptionId = state.settings.backupSubscriptionId,
            backupProfileIds = backupIds,
            latencies = snapshot.latencies,
            currentId = snapshot.activeProfileId,
        ) ?: return false
        VpnRuntime.addLog(1, "Watchdog: переключаемся на резервный сервер ${next.name}")
        repository.selectProfile(next.id)
        VpnController.reconnect(this)
        return true
    }

    private fun stopInternalLocked(removeNotification: Boolean) {
        val snapshot = VpnRuntime.current()
        if (snapshot.phase == ConnectionPhase.DISCONNECTED && commandServer == null && tunFd == null) {
            if (removeNotification) NotificationHelper.removeForeground(this)
            return
        }
        if (snapshot.phase == ConnectionPhase.CONNECTED && (snapshot.downloadTotal > 0 || snapshot.uploadTotal > 0)) {
            TrafficUsageStore.addSession(this, sessionAppTraffic, snapshot.downloadTotal, snapshot.uploadTotal)
            sessionAppTraffic = emptyList()
        }
        if (snapshot.phase == ConnectionPhase.CONNECTED) VpnRuntime.addLog(1, "Отключение…")
        VpnRuntime.markDisconnecting()

        statsJob?.cancel()
        statsJob = null
        watchdogJob?.cancel()
        watchdogJob = null
        commandClientJob?.cancel()
        commandClientJob = null
        val client = commandClient
        commandClient = null
        runCatching { client?.disconnect() }

        val fd = tunFd
        tunFd = null
        runCatching { fd?.close() }

        val server = commandServer
        commandServer = null
        if (server != null) {
            runCatching { server.closeService() }
            runCatching { server.close() }
        }

        stopNetworkMonitor()
        currentIncludePackages = emptyList()
        currentExcludePackages = emptyList()
        killSwitchEnabled = false
        if (removeNotification) {
            NotificationHelper.removeForeground(this)
        } else {
            NotificationHelper.update(this, "Artisha Connect", "Переподключение…")
        }
        VpnRuntime.clearLatencies()
        VpnRuntime.markDisconnected()
        VpnWidgetProvider.updateAll(applicationContext)
        VpnRuntime.addLog(1, "VPN отключён")
    }

    override fun onRevoke() {
        VpnRuntime.addLog(1, "VPN отключён системой")
        KeepAliveController.stop(this)
        serviceScope.launch {
            commandMutex.withLock { stopInternalLocked(removeNotification = true) }
            stopSelf()
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // ColorOS 16/17 kills the whole package when its card is swiped from recents. The VPN may
        // not get a second chance unless we ask AlarmManager to bring the watcher back immediately.
        KeepAliveController.scheduleRestart(applicationContext, 800L)
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        runCatching {
            runBlocking {
                withTimeoutOrNull(2500) {
                    commandMutex.withLock { stopInternalLocked(removeNotification = true) }
                }
            }
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun notifyInitialInterface(listener: InterfaceUpdateListener) {
        val cm = getSystemService(ConnectivityManager::class.java)
        val candidates = cm.allNetworks.filter { network ->
            !isVpnNetwork(network) && cm.getNetworkCapabilities(network)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        }
        val active = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) cm.activeNetwork else null
        val preferred = candidates.firstOrNull { it == active && !isVpnNetwork(it) }
            ?: candidates.firstOrNull { cm.getNetworkCapabilities(it)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED) == true }
            ?: candidates.firstOrNull()
        if (preferred != null) {
            underlyingNetwork = preferred
            notifyListenerForNetwork(preferred, listener)
        }
    }

    private fun notifyListenerForNetwork(network: Network, listener: InterfaceUpdateListener) {
        val cm = getSystemService(ConnectivityManager::class.java)
        for (attempt in 0 until 6) {
            val linkProperties = cm.getLinkProperties(network)
            val name = linkProperties?.interfaceName
            if (name != null) {
                val index = runCatching { JavaNetworkInterface.getByName(name).index }.getOrNull()
                if (index != null) {
                    runCatching { listener.updateDefaultInterface(name, index, false, false) }
                    return
                }
            }
            Thread.sleep(80)
        }
    }

    private fun isVpnNetwork(network: Network): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java)
        return cm.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
    }

    private fun stopNetworkMonitor() {
        synchronized(networkLock) {
            val cm = getSystemService(ConnectivityManager::class.java)
            unregisterNetworkCallbackLocked(cm)
            interfaceListener = null
            underlyingNetwork = null
        }
    }

    private fun unregisterNetworkCallbackLocked(cm: ConnectivityManager) {
        val callback = networkCallback
        networkCallback = null
        if (callback != null) runCatching { cm.unregisterNetworkCallback(callback) }
        networkCallbackThread?.quitSafely()
        networkCallbackThread = null
    }

    private inner class PlatformImpl : PlatformInterface {
        override fun usePlatformAutoDetectInterfaceControl(): Boolean = true

        override fun autoDetectInterfaceControl(fd: Int) {
            if (!protect(fd)) VpnRuntime.addLog(2, "Не удалось защитить сокет ядра")
        }

        override fun openTun(options: TunOptions): Int {
            if (prepare(this@ArtishaVpnService) != null) {
                throw IllegalStateException("Нет разрешения Android на создание VPN")
            }
            val builder = Builder()
                .setSession("Artisha Connect")
                .setMtu(options.mtu.coerceIn(1280, 9000))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) builder.setMetered(false)
            if (killSwitchEnabled) builder.setBlocking(true)

            val inet4 = options.inet4Address?.toRouteList().orEmpty()
            val inet6 = options.inet6Address?.toRouteList().orEmpty()
            for (prefix in inet4) builder.addAddress(prefix.address(), prefix.prefix())
            for (prefix in inet6) builder.addAddress(prefix.address(), prefix.prefix())
            if (inet4.isEmpty()) builder.addAddress("172.19.0.1", 30)
            if (inet6.isEmpty()) builder.addAddress("fdfe:dcba:9876::1", 126)

            if (options.autoRoute) {
                val dnsDisabled = runCatching { options.dnsMode?.value == Libbox.DNSModeDisabled }.getOrDefault(false)
                if (!dnsDisabled) {
                    val dnsServers = options.dnsServerAddress?.toStringList().orEmpty()
                    for (server in dnsServers) if (server.isNotBlank()) builder.addDnsServer(server)
                }
                val route4 = options.inet4RouteAddress?.toRouteList().orEmpty()
                if (route4.isNotEmpty()) {
                    for (prefix in route4) builder.addRoute(prefix.address(), prefix.prefix())
                } else {
                    builder.addRoute("0.0.0.0", 0)
                }
                val route6 = options.inet6RouteAddress?.toRouteList().orEmpty()
                if (route6.isNotEmpty()) {
                    for (prefix in route6) builder.addRoute(prefix.address(), prefix.prefix())
                } else {
                    builder.addRoute("::", 0)
                }

                val includeFromCore = options.includePackage?.toStringList().orEmpty()
                val excludeFromCore = options.excludePackage?.toStringList().orEmpty()
                val include = includeFromCore.ifEmpty { currentIncludePackages }
                val exclude = excludeFromCore.ifEmpty { currentExcludePackages }
                for (pkg in include) {
                    runCatching { builder.addAllowedApplication(pkg) }
                        .onFailure { if (it !is PackageManager.NameNotFoundException) Log.w(TAG, "allowed package skipped") }
                }
                for (pkg in exclude) {
                    runCatching { builder.addDisallowedApplication(pkg) }
                        .onFailure { if (it !is PackageManager.NameNotFoundException) Log.w(TAG, "disallowed package skipped") }
                }
            }

            val descriptor = builder.establish() ?: throw IllegalStateException("Android не разрешил создать VPN-интерфейс")
            val previous = tunFd
            tunFd = descriptor
            runCatching { previous?.close() }
            return descriptor.fd
        }

        override fun findConnectionOwner(
            ipProtocol: Int,
            sourceAddress: String,
            sourcePort: Int,
            destinationAddress: String,
            destinationPort: Int,
        ): ConnectionOwner {
            val uid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val cm = getSystemService(ConnectivityManager::class.java)
                    cm.getConnectionOwnerUid(
                        ipProtocol,
                        InetSocketAddress(sourceAddress, sourcePort),
                        InetSocketAddress(destinationAddress, destinationPort),
                    )
                }.getOrDefault(-1)
            } else {
                -1
            }
            val owner = ConnectionOwner()
            owner.userId = uid
            owner.userName = ""
            owner.processPath = ""
            val packages = if (uid >= 0) {
                runCatching { packageManager.getPackagesForUid(uid)?.toList().orEmpty() }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            owner.setAndroidPackageNames(StringListIterator(packages))
            return owner
        }

        override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener?) {
            if (listener == null) return
            val cm = getSystemService(ConnectivityManager::class.java)
            val handler: Handler
            synchronized(networkLock) {
                if (interfaceListener === listener && networkCallback != null) return
                unregisterNetworkCallbackLocked(cm)
                interfaceListener = listener
                val thread = HandlerThread("artisha-network").apply { start() }
                networkCallbackThread = thread
                handler = Handler(thread.looper)
                val callback = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        if (isVpnNetwork(network)) return
                        val changed = underlyingNetwork != network
                        underlyingNetwork = network
                        notifyListenerForNetwork(network, listener)
                        // Wi-Fi <-> mobile switch changes all RTTs. Drop measurements from the old
                        // path and re-run the probe soon instead of showing stale numbers for a minute.
                        if (changed && VpnRuntime.current().phase == ConnectionPhase.CONNECTED) {
                            VpnRuntime.clearLatencies()
                            serviceScope.launch {
                                delay(900)
                                if (VpnRuntime.current().phase == ConnectionPhase.CONNECTED) {
                                    VpnController.pingNow(this@ArtishaVpnService, userInitiated = false)
                                }
                            }
                        }
                    }

                    override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                        if (underlyingNetwork == network) notifyListenerForNetwork(network, listener)
                    }

                    override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                        if (underlyingNetwork == network) notifyListenerForNetwork(network, listener)
                    }

                    override fun onLost(network: Network) {
                        if (underlyingNetwork == network) {
                            underlyingNetwork = null
                            runCatching { listener.updateDefaultInterface("", -1, false, false) }
                        }
                    }
                }
                networkCallback = callback
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
                    .build()
                try {
                    when {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                            cm.registerBestMatchingNetworkCallback(request, callback, handler)
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ->
                            cm.requestNetwork(request, callback, handler)
                        else ->
                            cm.registerDefaultNetworkCallback(callback, handler)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Best matching network callback unavailable, using default")
                    runCatching { cm.registerDefaultNetworkCallback(callback, handler) }
                }
            }
            handler.post { notifyInitialInterface(listener) }
        }

        override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener?) {
            synchronized(networkLock) {
                if (listener == null || interfaceListener === listener) {
                    val cm = getSystemService(ConnectivityManager::class.java)
                    unregisterNetworkCallbackLocked(cm)
                    interfaceListener = null
                    underlyingNetwork = null
                }
            }
        }

        override fun getInterfaces(): NetworkInterfaceIterator {
            val cm = getSystemService(ConnectivityManager::class.java)
            val result = ArrayList<LibboxNetworkInterface>()
            for (network in cm.allNetworks) {
                if (isVpnNetwork(network)) continue
                val capabilities = cm.getNetworkCapabilities(network) ?: continue
                if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
                val linkProperties = cm.getLinkProperties(network) ?: continue
                val name = linkProperties.interfaceName ?: continue
                val javaInterface = runCatching { JavaNetworkInterface.getByName(name) }.getOrNull() ?: continue
                val addresses = ArrayList<String>()
                runCatching {
                    for (address in javaInterface.interfaceAddresses) {
                        val host = address.address?.hostAddress?.substringBefore('%') ?: continue
                        addresses.add("$host/${address.networkPrefixLength}")
                    }
                }
                val flags = OsConstants.IFF_UP or OsConstants.IFF_RUNNING or
                    (if (javaInterface.isLoopback) OsConstants.IFF_LOOPBACK else 0) or
                    (if (javaInterface.isPointToPoint) OsConstants.IFF_POINTOPOINT else 0) or
                    (if (runCatching { javaInterface.supportsMulticast() }.getOrDefault(false)) OsConstants.IFF_MULTICAST else 0)
                val type = when {
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Libbox.InterfaceTypeWIFI
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Libbox.InterfaceTypeCellular
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Libbox.InterfaceTypeEthernet
                    else -> Libbox.InterfaceTypeOther
                }
                val mtu = runCatching { javaInterface.mtu }.getOrDefault(1500)
                val dns = linkProperties.dnsServers.mapNotNull { it.hostAddress?.substringBefore('%') }
                val gateways = linkProperties.routes
                    .filter { it.destination.prefixLength == 0 }
                    .mapNotNull { it.gateway?.hostAddress?.substringBefore('%') }
                val item = LibboxNetworkInterface()
                item.index = javaInterface.index
                item.mtu = mtu
                item.name = name
                item.addresses = StringListIterator(addresses)
                item.flags = flags
                item.type = type
                item.dnsServer = StringListIterator(dns)
                item.gateway = StringListIterator(gateways)
                item.metered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                result.add(item)
            }
            return NetworkInterfaceListIterator(result)
        }

        override fun underNetworkExtension(): Boolean = false
        override fun underAppStore(): Boolean = false
        override fun includeAllNetworks(): Boolean = false
        override fun usePlatformBridge(): Boolean = false
        override fun usePlatformShell(): Boolean = false

        override fun clearDNSCache() = Unit
        override fun registerMyInterface(name: String) = Unit
        override fun localDNSTransport(): LocalDNSTransport? = null

        override fun readWIFIState(): WIFIState? = WIFIState("", "")

        override fun sendNotification(notification: io.nekohasekai.libbox.Notification?) = Unit

        override fun cancelNotification(identifier: String?, typeID: Int) = Unit

        override fun startNeighborMonitor(listener: NeighborUpdateListener?) = Unit
        override fun closeNeighborMonitor(listener: NeighborUpdateListener?) = Unit

        override fun checkPlatformShell() {
            throw UnsupportedOperationException("Shell is not supported")
        }

        override fun openShellSession(
            user: PlatformUser?,
            command: String?,
            environ: StringIterator?,
            term: String?,
            rows: Int,
            cols: Int,
        ): ShellSession {
            throw UnsupportedOperationException("Shell is not supported")
        }

        override fun lookupUser(username: String?): PlatformUser? = null
        override fun lookupSFTPServer(): String = throw UnsupportedOperationException("SFTP is not supported")
        override fun readSystemSSHHostKey(): String = throw UnsupportedOperationException("SSH is not supported")
        override fun tailscaleHostname(): String = ""
        override fun createBridge(options: BridgeOptions?): BridgeSession {
            throw UnsupportedOperationException("Bridge is not supported")
        }
    }

    companion object {
        private const val TAG = "ArtishaVpn"
        private const val PING_WARMUP_ATTEMPTS = 5
        private const val PING_WARMUP_INTERVAL_MS = 1_000L
    private const val PING_REFRESH_INTERVAL_MS = 60_000L
        private const val PING_BACKGROUND_POLL_MS = 1_000L
        private val RULE_FILES = listOf("geosite-ru.srs", "geoip-ru.srs", "geosite-ads.srs")
    }
}

private class StringListIterator(private val values: List<String>) : StringIterator {
    private var position = 0
    override fun hasNext(): Boolean = position < values.size
    override fun len(): Int = values.size - position
    override fun next(): String = values[position++]
}

private fun StringIterator?.toStringList(): List<String> {
    if (this == null) return emptyList()
    val result = ArrayList<String>()
    while (hasNext()) result.add(next())
    return result
}

private class RoutePrefixListIterator(private val values: List<RoutePrefix>) : RoutePrefixIterator {
    private var position = 0
    override fun hasNext(): Boolean = position < values.size
    override fun next(): RoutePrefix = values[position++]
}

private fun RoutePrefixIterator?.toRouteList(): List<RoutePrefix> {
    if (this == null) return emptyList()
    val result = ArrayList<RoutePrefix>()
    while (hasNext()) {
        val item = next()
        if (item != null) result.add(item)
    }
    return result
}

private class NetworkInterfaceListIterator(private val values: List<LibboxNetworkInterface>) : NetworkInterfaceIterator {
    private var position = 0
    override fun hasNext(): Boolean = position < values.size
    override fun next(): LibboxNetworkInterface = values[position++]
}

private object TrafficStatsCompat {
    fun uidRx(uid: Int): Long = runCatching { android.net.TrafficStats.getUidRxBytes(uid) }.getOrDefault(-1L)
    fun uidTx(uid: Int): Long = runCatching { android.net.TrafficStats.getUidTxBytes(uid) }.getOrDefault(-1L)
    fun totalRx(): Long = runCatching { android.net.TrafficStats.getTotalRxBytes() }.getOrDefault(0L).coerceAtLeast(0L)
    fun totalTx(): Long = runCatching { android.net.TrafficStats.getTotalTxBytes() }.getOrDefault(0L).coerceAtLeast(0L)
}
