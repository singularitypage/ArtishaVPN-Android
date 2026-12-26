package com.artisha.vpn.ui

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.artisha.vpn.BuildConfig
import com.artisha.vpn.core.AppRepository
import com.artisha.vpn.core.AppPalette
import com.artisha.vpn.core.AppSettings
import com.artisha.vpn.core.AppState
import com.artisha.vpn.core.ConnectionPhase
import com.artisha.vpn.core.DirectPing
import com.artisha.vpn.core.DiagnosticsReport
import com.artisha.vpn.core.LogLine
import com.artisha.vpn.core.RoutingMode
import com.artisha.vpn.core.RouteRule
import com.artisha.vpn.core.Subscription
import com.artisha.vpn.core.SubscriptionException
import com.artisha.vpn.core.SubscriptionRefreshPolicy
import com.artisha.vpn.core.SubscriptionAlertManager
import com.artisha.vpn.core.Telemetry
import com.artisha.vpn.core.VpnController
import com.artisha.vpn.core.VpnRuntime
import com.artisha.vpn.core.VpnDetectGuard
import com.artisha.vpn.core.VpnSnapshot
import com.artisha.vpn.updates.AppUpdater
import com.artisha.vpn.updates.UpdatePhase
import com.artisha.vpn.updates.UpdateUiState
import com.artisha.vpn.vpn.WifiAutoConnectJobService
import com.artisha.vpn.ui.theme.Artisha
import com.artisha.vpn.ui.theme.ArtishaTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream

private const val OVERLAY_LOGS = "logs"
private const val OVERLAY_SPLIT = "split"
private const val OVERLAY_ABOUT = "about"
private const val OVERLAY_LICENSE = "license"
private const val OVERLAY_LEGAL = "legal"
private const val OVERLAY_KEEPALIVE = "keepalive"

@Composable
fun ArtishaRoot(repository: AppRepository) {
    val state by repository.state.collectAsStateWithLifecycle()
    val vpn by VpnRuntime.state.collectAsStateWithLifecycle()
    val logs by VpnRuntime.logs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val updater = remember(context) { AppUpdater.get(context) }
    val updateState by updater.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { updater.autoCheckOnLaunch() }
    ArtishaTheme(
        themeMode = state.settings.themeMode,
        newYearTheme = state.settings.newYearTheme,
        paletteEnabled = state.settings.paletteEnabled,
        accentColor = state.settings.accentColor,
        backgroundColor = state.settings.backgroundColor,
    ) {
        ArtishaContent(repository, state, vpn, logs, updater, updateState)
    }
}

@Composable
private fun ArtishaContent(
    repository: AppRepository,
    state: AppState,
    vpn: VpnSnapshot,
    logs: List<LogLine>,
    updater: AppUpdater,
    updateState: UpdateUiState,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = Artisha.colors
    val vpnDetectAlert by VpnDetectGuard.alert.collectAsStateWithLifecycle()
    val vpnDetectUsage by VpnDetectGuard.usageAccess.collectAsStateWithLifecycle()
    val vpnDetectEnabled by VpnDetectGuard.enabled.collectAsStateWithLifecycle()
    val vpnDetectPromptDismissed by VpnDetectGuard.promptDismissed.collectAsStateWithLifecycle()
    val remoteState by Telemetry.remote.collectAsStateWithLifecycle()
    val rollbackState by updater.rollbackState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val view = LocalView.current
    // Follows the effective palette: a custom light/dark background also switches status/navigation
    // bar icon contrast, not just themeMode.
    val isDark = colors.isDark

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var overlay by rememberSaveable { mutableStateOf<String?>(null) }
    var showImport by rememberSaveable { mutableStateOf(false) }
    var showQrScanner by rememberSaveable { mutableStateOf(false) }
    var importLoading by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    var refreshingSubscriptionId by remember { mutableStateOf<String?>(null) }
    var refreshError by remember { mutableStateOf<String?>(null) }
    var ipCheckState by remember { mutableStateOf<IpCheckState?>(null) }
    var subscriptionToRemove by remember { mutableStateOf<Subscription?>(null) }
    var connectAfterNotificationPermission by remember { mutableStateOf(false) }
    var notificationPermissionAsked by rememberSaveable { mutableStateOf(false) }
    var showUpdateSheet by rememberSaveable { mutableStateOf(false) }
    var showExperimentalNotice by rememberSaveable { mutableStateOf(false) }
    var logUploadPending by remember { mutableStateOf(false) }

    fun showMessage(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    suspend fun refreshSubscriptionsOnVisit() {
        val refreshed = runCatching { repository.refreshStaleSubscriptions() }.getOrDefault(0)
        if (refreshed > 0) showMessage("Подписки обновлены автоматически: $refreshed")
    }

    fun importText(input: String, title: String) {
        if (importLoading) return
        if (input.isBlank()) {
            importError = "Вставьте ссылку, конфиг или выберите файл"
            return
        }
        importLoading = true
        importError = null
        scope.launch {
            try {
                val parsed = repository.importSubscription(input, title.ifBlank { null })
                importLoading = false
                showImport = false
                // The main screen now lists every imported server, so go straight there.
                selectedTab = MainTab.HOME
                if (VpnRuntime.current().phase == ConnectionPhase.CONNECTED) VpnController.reconnect(context)
                showMessage("Добавлено серверов: ${parsed.profiles.size}")
            } catch (e: SubscriptionException) {
                importLoading = false
                importError = e.message ?: "Не удалось добавить конфиг или подписку"
            } catch (e: Exception) {
                importLoading = false
                importError = "Не удалось добавить конфиг или подписку"
            }
        }
    }

    fun updateSettingsAndReload(transform: (AppSettings) -> AppSettings) {
        val before = repository.currentState().settings
        val after = transform(before)
        if (after == before) return
        repository.updateSettings { after }
        VpnController.reloadIfRunning(context)
    }

    val vpnConsentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            VpnController.connect(context)
        } else {
            showMessage("Без разрешения Android VPN не сможет подключиться")
        }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        if (connectAfterNotificationPermission) {
            connectAfterNotificationPermission = false
            val consent = VpnService.prepare(context)
            if (consent != null) vpnConsentLauncher.launch(consent) else VpnController.connect(context)
        }
    }
    val importFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !importLoading) {
            importLoading = true
            importError = null
            scope.launch {
                try {
                    val (fileText, fileName) = withContext(Dispatchers.IO) { readImportFile(context, uri) }
                    importLoading = false
                    importText(fileText, fileName)
                } catch (e: SubscriptionException) {
                    importLoading = false
                    importError = e.message ?: "Не удалось прочитать файл"
                } catch (e: Exception) {
                    importLoading = false
                    importError = e.message?.takeIf { it.isNotBlank() } ?: "Не удалось открыть файл"
                }
            }
        }
    }

    fun requestVpnConnection() {
        val consent = VpnService.prepare(context)
        if (consent != null) vpnConsentLauncher.launch(consent) else VpnController.connect(context)
    }

    fun refreshSubscription(subscriptionId: String) {
        if (refreshingSubscriptionId != null) return
        refreshingSubscriptionId = subscriptionId
        refreshError = null
        scope.launch {
            try {
                val count = repository.refreshSubscription(subscriptionId)
                refreshingSubscriptionId = null
                if (VpnRuntime.current().phase == ConnectionPhase.CONNECTED) VpnController.reconnect(context)
                showMessage("Подписка обновлена · профилей: $count")
            } catch (e: SubscriptionException) {
                refreshingSubscriptionId = null
                refreshError = e.message ?: "Не удалось обновить подписку"
                showMessage(refreshError ?: "Не удалось обновить подписку")
            } catch (e: Exception) {
                refreshingSubscriptionId = null
                refreshError = "Не удалось обновить подписку"
                showMessage("Не удалось обновить подписку")
            }
        }
    }

    fun runIpCheck() {
        ipCheckState = IpCheckState(loading = true)
        scope.launch {
            val result = VpnController.fetchPublicIp()
            ipCheckState = result.fold(
                onSuccess = { IpCheckState(ip = it) },
                onFailure = { IpCheckState(error = it.message ?: "Не удалось получить IP-адрес") },
            )
        }
    }

    fun openVpnSettings() {
        val opened = runCatching {
            context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!opened) {
            runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    fun openSupportLink(url: String) {
        val opened = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.isSuccess
        if (!opened) {
            showMessage("Не удалось открыть ссылку. Проверьте, есть ли браузер или почтовое приложение.")
        }
    }

    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences(ExperimentalNoticeState.PREFS_NAME, Context.MODE_PRIVATE)
        val lastSeen = prefs.getInt(ExperimentalNoticeState.KEY_LAST_SEEN_VERSION, 0)
            if (ExperimentalNoticeState.shouldShow(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, lastSeen, rustExperimental = BuildConfig.RUST_EXPERIMENTAL)) {
            showExperimentalNotice = true
        }
    }

    fun openUpdates() {
        val phase = updateState.phase
        if (phase == UpdatePhase.IDLE || phase == UpdatePhase.UP_TO_DATE ||
            (phase == UpdatePhase.ERROR && updateState.apk == null)
        ) {
            updater.checkForUpdates()
        }
        showUpdateSheet = true
    }

    val elapsedSeconds by produceState(initialValue = 0L, vpn.phase, vpn.connectedAt) {
        value = if (vpn.phase == ConnectionPhase.CONNECTED) ((System.currentTimeMillis() - vpn.connectedAt) / 1000).coerceAtLeast(0) else 0L
        while (vpn.phase == ConnectionPhase.CONNECTED) {
            delay(1000)
            value = ((System.currentTimeMillis() - vpn.connectedAt) / 1000).coerceAtLeast(0)
        }
    }

    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !isDark
        controller.isAppearanceLightNavigationBars = !isDark
    }

    LaunchedEffect(Unit) {
        val snapshot = repository.currentState()
        if (remoteState.blockedMessage == null && snapshot.settings.autoConnect && snapshot.selectedProfile != null &&
            VpnRuntime.current().phase == ConnectionPhase.DISCONNECTED &&
            VpnService.prepare(context) == null
        ) {
            VpnController.connect(context)
        }
    }

    LaunchedEffect(Unit) { refreshSubscriptionsOnVisit() }
    LaunchedEffect(state.subscriptions) {
        runCatching { SubscriptionAlertManager.check(context, state.subscriptions) }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                // The initial composition also fires ON_RESUME; refreshMutex/recheck in the
                // repository makes the duplicate call a no-op instead of a second network request.
                scope.launch { refreshSubscriptionsOnVisit() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(vpn.phase) {
        if (vpn.phase == ConnectionPhase.DISCONNECTED || vpn.phase == ConnectionPhase.ERROR) DirectPing.kick(context)
    }

    LaunchedEffect(remoteState.blockedMessage) {
        if (remoteState.blockedMessage != null) {
            overlay = null
            runCatching { VpnController.disconnect(context) }
        }
    }

    BackHandler(enabled = overlay != null) {
        val current = overlay
        if (current == OVERLAY_SPLIT) VpnController.reloadIfRunning(context)
        overlay = if (current == OVERLAY_LICENSE) OVERLAY_ABOUT else null
    }
    BackHandler(enabled = overlay == null && selectedTab != MainTab.HOME) {
        selectedTab = MainTab.HOME
    }

    val copyLogs = {
        val formatter = SimpleDateFormat("HH:mm:ss", Locale.US)
        val text = logs.joinToString("\n") { line ->
            val level = when (line.level) {
                3 -> "ERROR"
                2 -> "WARN"
                0 -> "DEBUG"
                else -> "INFO"
            }
            "${formatter.format(Date(line.timestamp))} [$level] ${line.message}"
        }
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("Artisha Connect log", text))
        showMessage("Журнал скопирован")
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                ArtishaSnackbar(data.visuals.message)
            }
        },
        bottomBar = {
            if (overlay == null && remoteState.blockedMessage == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, colors.background)))
                        .navigationBarsPadding()
                        .padding(top = 12.dp, bottom = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ArtishaBottomBar(
                        selected = selectedTab,
                        onSelect = { selectedTab = it },
                        modifier = Modifier.widthIn(max = 600.dp),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .padding(bottom = innerPadding.calculateBottomPadding()),
            contentAlignment = Alignment.TopCenter,
        ) {
            BlueprintBackdrop(Modifier.matchParentSize())
            Box(Modifier.widthIn(max = 840.dp).fillMaxSize()) {
            when (overlay) {
                OVERLAY_LOGS -> LogsScreen(
                    logs = logs,
                    onBack = { overlay = null },
                    onClear = {
                        VpnRuntime.clearLogs()
                        showMessage("Журнал очищен")
                    },
                    onCopy = copyLogs,
                    onSend = {
                        if (!logUploadPending) {
                            logUploadPending = true
                            showMessage("Отправляю журнал за 3 дня разработчику…")
                            Telemetry.uploadLogs(context) { ok ->
                                logUploadPending = false
                                showMessage(if (ok) "Журнал за 3 дня отправлен разработчику" else "Не удалось отправить журнал. Проверьте интернет")
                            }
                        }
                    },
                    sending = logUploadPending,
                )

                OVERLAY_SPLIT -> SplitTunnelRoute(
                    settings = state.settings,
                    connected = vpn.phase == ConnectionPhase.CONNECTED,
                    onModeChange = { mode -> repository.updateSettings { it.copy(splitMode = mode) } },
                    onToggleApp = { packageName ->
                        repository.updateSettings { settings ->
                            settings.copy(
                                splitPackages = if (packageName in settings.splitPackages) {
                                    settings.splitPackages - packageName
                                } else {
                                    settings.splitPackages + packageName
                                },
                            )
                        }
                    },
                    onApplyPreset = { packages, add ->
                        repository.updateSettings { settings ->
                            settings.copy(
                                splitPackages = if (add) settings.splitPackages + packages else settings.splitPackages - packages.toSet(),
                            )
                        }
                    },
                    onApply = { changed ->
                        if (changed) VpnController.reloadIfRunning(context)
                        overlay = null
                    },
                )

                OVERLAY_ABOUT -> AboutScreen(
                    onBack = { overlay = null },
                    onShowLicense = { overlay = OVERLAY_LICENSE },
                    onOpenTelegram = { openSupportLink(SupportLinks.TELEGRAM_URL) },
                    onOpenEmail = { openSupportLink(SupportLinks.EMAIL_URL) },
                    onOpenWebsite = { openSupportLink(SupportLinks.WEBSITE_URL) },
                )

                OVERLAY_LICENSE -> LicenseScreen(onBack = { overlay = OVERLAY_ABOUT })

                OVERLAY_LEGAL -> LegalAgreementScreen(onBack = { overlay = null })

                OVERLAY_KEEPALIVE -> KeepAliveScreen(onBack = { overlay = null })

                else -> Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    when (selectedTab) {
                        MainTab.HOME -> HomeScreen(
                            state = state,
                            subscriptions = state.subscriptions,
                            vpn = vpn,
                            elapsedSeconds = elapsedSeconds,
                            onPowerClick = {
                                when (vpn.phase) {
                                    ConnectionPhase.CONNECTED -> VpnController.disconnect(context)
                                    ConnectionPhase.CONNECTING, ConnectionPhase.DISCONNECTING -> Unit
                                    else -> {
                                        if (state.selectedProfile == null) {
                                            showMessage("Сначала добавьте подписку или выберите профиль")
                                            selectedTab = MainTab.LOCATIONS
                                            importError = null
                                            showImport = true
                                        } else if (Build.VERSION.SDK_INT >= 33 &&
                                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
                                            !notificationPermissionAsked
                                        ) {
                                            notificationPermissionAsked = true
                                            connectAfterNotificationPermission = true
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            requestVpnConnection()
                                        }
                                    }
                                }
                            },
                            onOpenLocations = { selectedTab = MainTab.LOCATIONS },
                            onOpenImport = {
                                importError = null
                                showImport = true
                            },
                            onOpenLogs = { overlay = OVERLAY_LOGS },
                            updateState = updateState,
                            onOpenUpdates = { openUpdates() },
                            onSelectProfile = { profile ->
                                if (!state.settings.autoSelectServer && profile.id == state.settings.selectedProfileId) {
                                    showMessage("Сервер уже выбран")
                                } else {
                                    repository.selectProfile(profile.id)
                                    if (VpnRuntime.current().phase == ConnectionPhase.CONNECTED || VpnRuntime.current().phase == ConnectionPhase.CONNECTING) VpnController.reconnect(context)
                                    showMessage("Выбран сервер: ${profile.name}")
                                }
                            },
                            onPingClick = {
                                if (vpn.phase != ConnectionPhase.CONNECTED) {
                                    showMessage("Подключите VPN, чтобы измерить пинг серверов")
                                } else if (VpnController.pingNow(context)) {
                                    showMessage("Измеряем пинг всех серверов…")
                                } else {
                                    showMessage("Не удалось запустить проверку пинга")
                                }
                            },
                            onSelectAuto = {
                                if (state.settings.autoSelectServer) {
                                    showMessage("Авто-выбор уже включён")
                                } else {
                                    repository.updateSettings { it.copy(autoSelectServer = true) }
                                    if (VpnRuntime.current().phase == ConnectionPhase.CONNECTED || VpnRuntime.current().phase == ConnectionPhase.CONNECTING) VpnController.reconnect(context)
                                    showMessage("Авто-выбор сервера включён")
                                }
                            },
                            detectAlert = vpnDetectAlert,
                            detectUsageAccess = vpnDetectUsage,
                            detectEnabled = vpnDetectEnabled,
                            detectPromptDismissed = vpnDetectPromptDismissed,
                            onDismissDetect = { VpnDetectGuard.dismiss(context) },
                            onDismissDetectPrompt = { VpnDetectGuard.dismissPrompt(context) },
                            onOpenUsageAccess = {
                                VpnDetectGuard.setEnabled(context, true)
                                try { context.startActivity(VpnDetectGuard.usageAccessIntent(context)) }
                                catch (e: Exception) { showMessage("Не удалось открыть настройки доступа к использованию") }
                            },
                        )

                        MainTab.LOCATIONS -> LocationsScreen(
                            state = state,
                            vpn = vpn,
                            onSelectProfile = { profile ->
                                repository.selectProfile(profile.id)
                                if (VpnRuntime.current().phase == ConnectionPhase.CONNECTED || VpnRuntime.current().phase == ConnectionPhase.CONNECTING) VpnController.reconnect(context)
                                showMessage("Выбран профиль: ${profile.name}")
                            },
                            onRefreshSubscription = { id -> refreshSubscription(id) },
                            onOpenImport = {
                                importError = null
                                showImport = true
                            },
                            onRemoveSubscription = { subscriptionToRemove = it },
                            refreshingSubscriptionId = refreshingSubscriptionId,
                            refreshError = refreshError,
                        )

                        MainTab.PROTECTION -> ProtectionScreen(
                            state = state,
                            vpn = vpn,
                            onRoutingModeChange = { mode ->
                                updateSettingsAndReload { it.copy(routingMode = mode) }
                            },
                            onBypassRuChange = { enabled ->
                                updateSettingsAndReload { it.copy(bypassRu = enabled) }
                            },
                            onBlockAdsChange = { enabled ->
                                updateSettingsAndReload { it.copy(blockAds = enabled) }
                            },
                            onScenarioApply = { mode, bypassRu, blockAds ->
                                updateSettingsAndReload {
                                    it.copy(routingMode = mode, bypassRu = bypassRu, blockAds = blockAds)
                                }
                            },
                            onOpenSplitTunnel = { overlay = OVERLAY_SPLIT },
                            onOpenVpnSettings = { openVpnSettings() },
                            onKillSwitchChange = { enabled ->
                                updateSettingsAndReload { it.copy(killSwitch = enabled) }
                            },
                            onDnsProviderChange = { provider ->
                                updateSettingsAndReload { it.copy(dnsProvider = provider) }
                            },
                            onCustomDnsChange = { host ->
                                updateSettingsAndReload { it.copy(customDns = host, dnsProvider = com.artisha.vpn.core.DnsProvider.CUSTOM) }
                            },
                            onAddCustomRule = { value, action ->
                                updateSettingsAndReload { settings ->
                                    settings.copy(
                                        customRules = settings.customRules.filterNot { it.value.equals(value, ignoreCase = true) } + RouteRule(value, action),
                                    )
                                }
                            },
                            onRemoveCustomRule = { rule ->
                                updateSettingsAndReload { it.copy(customRules = it.customRules - rule) }
                            },
                        )

                        MainTab.MORE -> MoreScreen(
                            state = state,
                            vpn = vpn,
                            logCount = logs.size,
                            onOpenLocations = { selectedTab = MainTab.LOCATIONS },
                            onAutoConnectChange = { enabled ->
                                repository.updateSettings { it.copy(autoConnect = enabled) }
                            },
                            onAutoConnectWifiChange = { enabled ->
                                repository.updateSettings { it.copy(autoConnectOnWifi = enabled) }
                                WifiAutoConnectJobService.sync(context, enabled)
                            },
                            onPingWithoutVpnChange = { enabled ->
                                repository.updateSettings { it.copy(pingWithoutVpn = enabled) }
                                DirectPing.onSettingChanged(context, enabled)
                            },
                            onThemeChange = { mode ->
                                repository.updateSettings { it.copy(themeMode = mode) }
                            },
                            onNewYearThemeChange = { enabled ->
                                repository.updateSettings { it.copy(newYearTheme = enabled) }
                            },
                            onPaletteEnabledChange = { enabled ->
                                repository.updateSettings { it.copy(paletteEnabled = enabled) }
                            },
                            onAccentColorChange = { hex ->
                                val normalized = AppPalette.normalizeHexColor(hex, AppPalette.DEFAULT_ACCENT)
                                repository.updateSettings { it.copy(accentColor = normalized) }
                            },
                            onBackgroundColorChange = { hex ->
                                val normalized = AppPalette.normalizeHexColor(hex, AppPalette.DEFAULT_BACKGROUND)
                                repository.updateSettings { it.copy(backgroundColor = normalized) }
                            },
                            onPaletteReset = {
                                repository.updateSettings {
                                    it.copy(
                                        paletteEnabled = false,
                                        accentColor = AppPalette.DEFAULT_ACCENT,
                                        backgroundColor = AppPalette.DEFAULT_BACKGROUND,
                                    )
                                }
                            },
                            onAppLockChange = { enabled ->
                                repository.updateSettings { it.copy(appLock = enabled) }
                            },
                            onAutoRefreshOnVisitChange = { enabled ->
                                repository.updateSettings { it.copy(autoRefreshOnVisit = enabled) }
                            },
                            onRefreshIntervalMinuteChange = { minutes ->
                                repository.updateSettings { it.copy(refreshIntervalMinutes = SubscriptionRefreshPolicy.clampInterval(minutes)) }
                            },
                            onBackupSubscriptionChange = { id ->
                                repository.updateSettings { it.copy(backupSubscriptionId = id) }
                            },
                            onCopyDiagnostics = {
                                val text = DiagnosticsReport.build(context, state, vpn, logs)
                                context.getSystemService(ClipboardManager::class.java)
                                    .setPrimaryClip(ClipData.newPlainText("Artisha Connect diagnostics", text))
                                showMessage("Диагностический отчёт скопирован")
                            },
                            onExportSettings = {
                                val text = repository.exportSettingsBackup()
                                context.getSystemService(ClipboardManager::class.java)
                                    .setPrimaryClip(ClipData.newPlainText("Artisha Connect settings", text))
                                showMessage("Настройки скопированы в буфер обмена")
                            },
                            onImportSettings = {
                                val clipboard = context.getSystemService(ClipboardManager::class.java)
                                val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                runCatching { repository.importSettingsBackup(text) }
                                    .onSuccess {
                                        WifiAutoConnectJobService.sync(context, repository.currentState().settings.autoConnectOnWifi)
                                        showMessage("Настройки импортированы")
                                    }
                                    .onFailure { showMessage(it.message ?: "Не удалось импортировать настройки") }
                            },
                            onOpenLogs = { overlay = OVERLAY_LOGS },
                            onOpenAbout = { overlay = OVERLAY_ABOUT },
                            onOpenLegal = { overlay = OVERLAY_LEGAL },
                            onOpenVpnSettings = { openVpnSettings() },
                            onOpenKeepAlive = { overlay = OVERLAY_KEEPALIVE },
                            onCheckIp = { runIpCheck() },
                            onShowMemoryUsageChange = { enabled ->
                                repository.updateSettings { it.copy(showMemoryUsage = enabled) }
                            },
                            detectGuardEnabled = vpnDetectEnabled,
                            detectGuardReady = vpnDetectEnabled && vpnDetectUsage,
                            onDetectGuardChange = { enabled ->
                                VpnDetectGuard.setEnabled(context, enabled)
                                if (enabled && !VpnDetectGuard.hasUsageAccess(context)) {
                                    try { context.startActivity(VpnDetectGuard.usageAccessIntent(context)) }
                                    catch (e: Exception) { showMessage("Не удалось открыть настройки доступа к использованию") }
                                }
                            },
                            updateState = updateState,
                            onOpenUpdates = { openUpdates() },
                            onOpenTelegram = { openSupportLink(SupportLinks.TELEGRAM_URL) },
                            onOpenEmail = { openSupportLink(SupportLinks.EMAIL_URL) },
                            onOpenWebsite = { openSupportLink(SupportLinks.WEBSITE_URL) },
                        )
                    }
                }
            }
            val blockedMessage = remoteState.blockedMessage
            if (blockedMessage != null) {
                DeviceBlockedOverlay(blockedMessage)
            } else if (!remoteState.online || remoteState.maintenance) {
                ServiceStatusBanner(
                    online = remoteState.online,
                    maintenance = remoteState.maintenance,
                    message = remoteState.maintenanceMessage,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
            }
        }
    }

    if (showImport) {
        ImportSheet(
            loading = importLoading,
            error = importError,
            onDismiss = {
                showImport = false
                importError = null
            },
            onMessage = { message -> showMessage(message) },
            onSubmit = { input, title -> importText(input, title) },
            onPickFile = {
                if (!importLoading) {
                    // Some file managers do not expose YAML/JSON MIME types, so accept any document.
                    importFileLauncher.launch(arrayOf("application/json", "application/x-yaml", "text/yaml", "text/plain", "application/octet-stream", "*/*"))
                }
            },
            onScanQr = {
                if (!importLoading) {
                    importError = null
                    showQrScanner = true
                }
            },
        )
    }

    if (showQrScanner) {
        QrScannerDialog(
            onDismiss = { showQrScanner = false },
            onDecoded = { value ->
                showQrScanner = false
                val payload = value.trim()
                if (payload.isEmpty()) {
                    importError = "QR-код пуст"
                } else {
                    importText(payload, "QR-код")
                }
            },
        )
    }

    val currentIpCheck = ipCheckState
    if (currentIpCheck != null) {
        IpCheckDialog(
            state = currentIpCheck,
            connected = vpn.phase == ConnectionPhase.CONNECTED,
            onRetry = { runIpCheck() },
            onDismiss = {
                if (!currentIpCheck.loading) ipCheckState = null
            },
        )
    }

    val pendingRemoval = subscriptionToRemove
    if (pendingRemoval != null) {
        AlertDialog(
            onDismissRequest = { subscriptionToRemove = null },
            containerColor = colors.surfaceElevated,
            shape = RoundedCornerShape(26.dp),
            title = {
                Text("Удалить подписку?", style = Artisha.type.title.copy(fontSize = 20.sp), color = colors.textPrimary)
            },
            text = {
                Text(
                    "«${pendingRemoval.title}» и ${pendingRemoval.profiles.size} профилей будут удалены с устройства. Ссылка и сохранённые ключи будут стёрты.",
                    style = Artisha.type.bodySmall,
                    color = colors.textSecondary,
                )
            },
            confirmButton = {
                PrimaryButton(
                    text = "Удалить",
                    height = 44.dp,
                    onClick = {
                        subscriptionToRemove = null
                        scope.launch {
                            val before = repository.currentState()
                            val removedSelected = before.selectedProfile?.subscriptionId == pendingRemoval.id
                            repository.removeSubscription(pendingRemoval.id)
                            if (removedSelected && VpnRuntime.current().phase == ConnectionPhase.CONNECTED) {
                                if (repository.currentState().selectedProfile != null) {
                                    VpnController.reconnect(context)
                                } else {
                                    VpnController.disconnect(context)
                                }
                            }
                            showMessage("Подписка удалена")
                        }
                    },
                )
            },
            dismissButton = {
                SecondaryButton(
                    text = "Отмена",
                    height = 44.dp,
                    onClick = { subscriptionToRemove = null },
                )
            },
        )
    }

    if (showUpdateSheet) {
        UpdateSheet(
            state = updateState,
            currentVersionName = BuildConfig.VERSION_NAME,
            onDismiss = { showUpdateSheet = false },
            onCheck = { updater.checkForUpdates() },
            onDownload = { updater.downloadUpdate() },
            onInstall = { updater.installUpdate(context) },
            rollbackState = rollbackState,
            onLoadRollbacks = { updater.loadRollbacks() },
            onRollbackDownload = { versionCode -> updater.downloadRollback(versionCode) },
            onRollbackInstall = { updater.installRollback(context) },
        )
    }

    if (showExperimentalNotice) {
        ExperimentalRustNotice(
            onDismiss = {
                context.getSharedPreferences(ExperimentalNoticeState.PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putInt(ExperimentalNoticeState.KEY_LAST_SEEN_VERSION, BuildConfig.VERSION_CODE)
                    .apply()
                showExperimentalNotice = false
            },
        )
    }
}

@Composable
private fun ServiceStatusBanner(online: Boolean, maintenance: Boolean, message: String, modifier: Modifier = Modifier) {
    val text = if (!online) "Нет связи с artishavpn.hopto.org · проверьте подключение к интернету"
        else message.ifBlank { "Технические работы Artisha VPN. Подключение может быть временно недоступно." }
    Row(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF8F1D2C))
            .border(1.dp, Color(0xFFFF6B81), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("⚠", color = Color.White, style = Artisha.type.title.copy(fontSize = 18.sp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = Artisha.type.bodySmall, color = Color.White)
    }
}

@Composable
private fun DeviceBlockedOverlay(message: String) {
    val colors = Artisha.colors
    Box(
        modifier = Modifier.fillMaxSize().background(colors.background).statusBarsPadding().navigationBarsPadding().padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(colors.surfaceElevated)
                .border(1.dp, colors.outline, RoundedCornerShape(28.dp)).padding(24.dp),
        ) {
            Text("⛔", fontSize = 46.sp)
            Spacer(Modifier.height(12.dp))
            Text("Доступ ограничен", style = Artisha.type.title.copy(fontSize = 24.sp), color = colors.textPrimary)
            Spacer(Modifier.height(12.dp))
            Text(message, style = Artisha.type.bodyMedium, color = colors.textSecondary)
            Spacer(Modifier.height(14.dp))
            Text("Смена аккаунта или переустановка приложения не обойдёт ограничение: блокировка привязана к устройству.", style = Artisha.type.caption, color = colors.textTertiary)
        }
    }
}

@Composable
private fun ArtishaSnackbar(message: String) {
    val colors = Artisha.colors
    Box(
        modifier = Modifier
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceElevated)
            .border(1.dp, colors.outline, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(message, style = Artisha.type.bodyMedium.copy(fontSize = 13.sp), color = colors.textPrimary)
    }
}

private const val IMPORT_FILE_LIMIT = 5 * 1024 * 1024

private fun InputStream.readImportBytes(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    var total = 0
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        total += count
        if (total > limit) throw SubscriptionException("Файл больше 5 МБ")
        out.write(buffer, 0, count)
    }
    return out.toByteArray()
}

/**
 * Reads a user-picked JSON / YAML / text / gzip file (up to 5 MB) and derives a subscription title
 * from its display name. The content is parsed locally; nothing is uploaded anywhere.
 */
private fun readImportFile(context: Context, uri: Uri): Pair<String, String> {
    val resolver = context.contentResolver
    var displayName = ""
    runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) displayName = cursor.getString(index).orEmpty()
            }
        }
    }
    val raw = resolver.openInputStream(uri)?.use { it.readImportBytes(IMPORT_FILE_LIMIT) }
        ?: throw SubscriptionException("Не удалось открыть выбранный файл")
    val bytes = if (raw.size >= 2 && raw[0] == 0x1f.toByte() && raw[1] == 0x8b.toByte()) {
        GZIPInputStream(ByteArrayInputStream(raw)).use { it.readImportBytes(IMPORT_FILE_LIMIT) }
    } else {
        raw
    }
    val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF").trim()
    if (text.isEmpty()) throw SubscriptionException("Файл пуст")
    val title = displayName.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').take(42).ifBlank { "Импорт из файла" }
    return text to title
}
