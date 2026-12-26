package com.artisha.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artisha.vpn.BuildConfig
import com.artisha.vpn.core.AppPalette
import com.artisha.vpn.core.AppSettings
import com.artisha.vpn.core.AppState
import com.artisha.vpn.core.ConnectionPhase
import com.artisha.vpn.core.LogLine
import com.artisha.vpn.core.Profile
import com.artisha.vpn.core.RoutingMode
import com.artisha.vpn.core.SplitMode
import com.artisha.vpn.core.Subscription
import com.artisha.vpn.core.ThemeMode
import com.artisha.vpn.core.VpnSnapshot
import com.artisha.vpn.updates.UpdateApk
import com.artisha.vpn.updates.UpdateManifest
import com.artisha.vpn.updates.UpdatePhase
import com.artisha.vpn.updates.UpdateUiState
import com.artisha.vpn.updates.RollbackPhase
import com.artisha.vpn.updates.RollbackRelease
import com.artisha.vpn.updates.RollbackUiState
import com.artisha.vpn.ui.theme.Artisha
import com.artisha.vpn.ui.theme.ArtishaTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class ScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val outputDir = File("build/screenshots").apply { mkdirs() }

    private fun capture(name: String) {
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = File(outputDir, name).absolutePath)
    }

    private fun demoProfile(
        id: String,
        name: String,
        type: String,
        port: Int,
        reality: Boolean,
    ): Profile {
        val tls = JSONObject().put("enabled", true)
        if (reality) {
            tls.put(
                "reality",
                JSONObject().put("enabled", true).put("public_key", "demo-only-not-a-real-key").put("short_id", "0000"),
            )
        }
        val outbound = JSONObject()
            .put("type", type)
            .put("tag", id)
            .put("server", "artishavpn.hopto.org")
            .put("server_port", port)
            .put("tls", tls)
            .put("uuid", "00000000-0000-4000-8000-000000000000")
            .put("password", "demo-only-not-a-real-password")
        return Profile(id, name, type, "artishavpn.hopto.org", port, outbound.toString(), "sub-demo")
    }

    private fun demoProfiles(): List<Profile> = listOf(
        demoProfile("demo-hy2", "Протокол Hysteria2 v1", "hysteria2", 447, reality = false),
        demoProfile("demo-tuic", "Протокол TUIC v1", "tuic", 446, reality = false),
        demoProfile("demo-vless-tls", "Протокол VLESS v2", "vless", 7443, reality = false),
        demoProfile("demo-vless-v1", "Протокол VLESS v1", "vless", 9443, reality = true),
        demoProfile("demo-bypass-1", "ОБХОД № 1 [БЕТА]", "vless", 8443, reality = true),
        demoProfile("demo-bypass-2", "ОБХОД № 2 [БЕТА]", "vless", 8450, reality = true),
        demoProfile("demo-trojan", "Протокол Trojan v1", "trojan", 449, reality = true),
    )

    private fun demoState(empty: Boolean = false): AppState {
        if (empty) return AppState(loaded = true)
        val profiles = demoProfiles()
        val now = System.currentTimeMillis()
        val subscription = Subscription(
            id = "sub-demo",
            title = "Artisha Connect",
            url = "https://demo.invalid/sub/demo-not-a-real-token",
            updatedAt = now - 42 * 60 * 1000,
            profiles = profiles,
            usedBytes = 32_600_000_000L,
            totalBytes = 100_000_000_000L,
            expiresAt = now + 9L * 24 * 60 * 60 * 1000,
            updateIntervalHours = 12,
        )
        return AppState(
            subscriptions = listOf(subscription),
            settings = AppSettings(
                selectedProfileId = "demo-vless-v1",
                routingMode = RoutingMode.SMART,
                bypassRu = true,
                blockAds = true,
                splitMode = SplitMode.EXCLUDE,
                splitPackages = setOf("org.telegram.messenger", "com.spotify.music"),
                autoConnect = false,
                themeMode = ThemeMode.DARK,
            ),
            loaded = true,
        )
    }

    private fun demoConnected(): VpnSnapshot {
        val down = listOf(0.12f, 0.17f, 0.22f, 0.20f, 0.30f, 0.37f, 0.33f, 0.43f, 0.49f, 0.45f, 0.56f, 0.52f, 0.65f, 0.61f, 0.72f, 0.67f, 0.82f, 0.76f, 0.70f, 0.78f, 0.73f, 0.84f, 0.77f, 0.71f)
        val up = listOf(0.04f, 0.06f, 0.05f, 0.09f, 0.08f, 0.10f, 0.07f, 0.12f, 0.10f, 0.14f, 0.11f, 0.13f, 0.16f, 0.12f, 0.18f, 0.15f, 0.17f, 0.14f, 0.16f, 0.12f, 0.15f, 0.13f, 0.14f, 0.12f)
        return VpnSnapshot(
            phase = ConnectionPhase.CONNECTED,
            activeProfileId = "demo-vless-v1",
            connectedAt = System.currentTimeMillis() - 22_998_000L,
            downloadBytesPerSec = 5_350_000L,
            uploadBytesPerSec = 1_037_500L,
            downloadTotal = 734_003_200L,
            uploadTotal = 146_800_640L,
            latencies = mapOf(
                "demo-hy2" to 52,
                "demo-tuic" to 64,
                "demo-vless-tls" to 58,
                "demo-vless-v1" to 46,
                "demo-bypass-1" to 71,
                "demo-bypass-2" to 63,
                "demo-trojan" to 69,
            ),
            latencyHistory = listOf(53, 51, 48, 50, 47, 49, 46, 45, 47, 46, 45, 44, 46, 45, 46, 46),
            historyDown = down.map { it * 5_500_000f },
            historyUp = up.map { it * 1_200_000f },
        )
    }

    private fun demoDisconnected() = VpnSnapshot(phase = ConnectionPhase.DISCONNECTED)

    private fun demoUpdateManifest(): UpdateManifest {
        val sha = "a".repeat(64)
        return UpdateManifest(
            versionName = "1.6.1",
            versionCode = BuildConfig.VERSION_CODE + 1,
            publishedAt = "2026-12-28T09:00:00Z",
            notes = "• Новый экран подключения: минималистичная кнопка со щитом\n• Авто-выбор сервера подключает самый быстрый узел\n• Kill switch блокирует трафик при обрыве VPN",
            apks = mapOf(
                "arm64-v8a" to UpdateApk("arm64-v8a", "https://github.com/singularitypage/ArtishaVPN-updates/releases/download/v1.6.1/ArtishaConnect-1.6.1-arm64-v8a.apk", sha, 29_030_000L),
                "universal" to UpdateApk("universal", "https://github.com/singularitypage/ArtishaVPN-updates/releases/download/v1.6.1/ArtishaConnect-1.6.1-universal.apk", sha, 86_270_000L),
            ),
        )
    }

    private fun demoUpdateAvailable(): UpdateUiState {
        val manifest = demoUpdateManifest()
        return UpdateUiState(
            phase = UpdatePhase.AVAILABLE,
            manifest = manifest,
            apk = manifest.apks["arm64-v8a"],
            totalBytes = 29_030_000L,
            lastCheckedAt = System.currentTimeMillis(),
        )
    }

    private fun demoUpdateUpToDate(): UpdateUiState = UpdateUiState(
        phase = UpdatePhase.UP_TO_DATE,
        manifest = UpdateManifest(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            publishedAt = "2026-12-21T09:00:00Z",
            notes = null,
            apks = emptyMap(),
        ),
        lastCheckedAt = System.currentTimeMillis(),
    )

    @Composable
    private fun Shell(
        selectedTab: MainTab,
        paletteEnabled: Boolean = false,
        accentColor: String = AppPalette.DEFAULT_ACCENT,
        backgroundColor: String = AppPalette.DEFAULT_BACKGROUND,
        content: @Composable () -> Unit,
    ) {
        ArtishaTheme(
            themeMode = ThemeMode.DARK,
            paletteEnabled = paletteEnabled,
            accentColor = accentColor,
            backgroundColor = backgroundColor,
        ) {
            val colors = Artisha.colors
            Box(Modifier.fillMaxSize().background(colors.background)) {
                BlueprintBackdrop(Modifier.matchParentSize())
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxWidth().statusBarsPadding()) { content() }
                    ArtishaBottomBar(
                        selected = selectedTab,
                        onSelect = {},
                        modifier = Modifier.padding(top = 6.dp, bottom = 8.dp),
                    )
                }
            }
        }
    }

    @Test
    fun homeConnected() {
        composeRule.setContent {
            Shell(MainTab.HOME) {
                HomeScreen(
                    state = demoState(),
                    vpn = demoConnected(),
                    elapsedSeconds = 22_998L,
                    onPowerClick = {},
                    onOpenLocations = {},
                    onOpenImport = {},
                    onOpenLogs = {},
                    animateOrb = false,
                )
            }
        }
        capture("01-home-connected.png")
    }

    @Test
    fun homeDisconnected() {
        composeRule.setContent {
            Shell(MainTab.HOME) {
                HomeScreen(
                    state = demoState(),
                    vpn = demoDisconnected(),
                    elapsedSeconds = 0L,
                    onPowerClick = {},
                    onOpenLocations = {},
                    onOpenImport = {},
                    onOpenLogs = {},
                    animateOrb = false,
                )
            }
        }
        capture("02-home-disconnected.png")
    }

    @Test
    fun homeEmpty() {
        composeRule.setContent {
            Shell(MainTab.HOME) {
                HomeScreen(
                    state = demoState(empty = true),
                    vpn = demoDisconnected(),
                    elapsedSeconds = 0L,
                    onPowerClick = {},
                    onOpenLocations = {},
                    onOpenImport = {},
                    onOpenLogs = {},
                    animateOrb = false,
                )
            }
        }
        capture("03-home-empty.png")
    }

    @Test
    fun locations() {
        composeRule.setContent {
            Shell(MainTab.LOCATIONS) {
                LocationsScreen(
                    state = demoState(),
                    vpn = demoConnected(),
                    onSelectProfile = {},
                    onRefreshSubscription = {},
                    onOpenImport = {},
                )
            }
        }
        capture("04-locations.png")
    }

    @Test
    fun protection() {
        composeRule.setContent {
            Shell(MainTab.PROTECTION) {
                ProtectionScreen(
                    state = demoState(),
                    vpn = demoConnected(),
                    onRoutingModeChange = {},
                    onBypassRuChange = {},
                    onBlockAdsChange = {},
                    onScenarioApply = { _, _, _ -> },
                    onOpenSplitTunnel = {},
                    onOpenVpnSettings = {},
                )
            }
        }
        capture("05-protection.png")
    }

    @Test
    fun more() {
        composeRule.setContent {
            Shell(MainTab.MORE) {
                MoreScreen(
                    state = demoState(),
                    vpn = demoConnected(),
                    logCount = 14,
                    onOpenLocations = {},
                    onAutoConnectChange = {},
                    onThemeChange = {},
                    onOpenLogs = {},
                    onOpenAbout = {},
                    onOpenVpnSettings = {},
                    onCheckIp = {},
                    updateState = demoUpdateUpToDate(),
                    onOpenUpdates = {},
                    onOpenTelegram = {},
                    onOpenEmail = {},
                    onOpenWebsite = {},
                )
            }
        }
        capture("06-more.png")
    }

    @Test
    fun splitTunnel() {
        val apps = listOf(
            InstalledApp("com.google.android.youtube", "YouTube"),
            InstalledApp("org.telegram.messenger", "Telegram"),
            InstalledApp("com.android.chrome", "Chrome"),
            InstalledApp("com.spotify.music", "Spotify"),
            InstalledApp("ru.sberbankmobile", "СберБанк"),
            InstalledApp("ru.yandex.yandexmaps", "Яндекс Карты"),
            InstalledApp("com.google.android.gm", "Gmail"),
            InstalledApp("com.whatsapp", "WhatsApp"),
            InstalledApp("com.discord", "Discord"),
            InstalledApp("ru.ozon.app.android", "Ozon"),
        )
        composeRule.setContent {
            ArtishaTheme(ThemeMode.DARK) {
                SplitTunnelScreen(
                    settings = demoState().settings.copy(splitMode = SplitMode.EXCLUDE),
                    apps = apps,
                    connected = true,
                    onModeChange = {},
                    onToggleApp = {},
                    onBack = {},
                    onDone = {},
                )
            }
        }
        capture("07-split-tunnel.png")
    }

    @Test
    fun logs() {
        val now = System.currentTimeMillis()
        val lines = listOf(
            LogLine(now - 65_000, 1, "Подключение к «Протокол VLESS v1»…"),
            LogLine(now - 64_000, 1, "Соединение установлено: VLESS · TCP 9443"),
            LogLine(now - 63_000, 1, "Маршрутизация: Умная · РФ напрямую"),
            LogLine(now - 62_500, 1, "DNS: DoH 1.1.1.1 через VPN, bootstrap напрямую"),
            LogLine(now - 61_000, 1, "Туннель tun0 поднят, MTU 9000, стек mixed"),
            LogLine(now - 59_000, 1, "Тест задержки группы auto запущен"),
            LogLine(now - 58_000, 1, "Протокол VLESS v1 · 46 мс"),
            LogLine(now - 58_000, 1, "Протокол Hysteria2 v1 · 52 мс"),
            LogLine(now - 57_000, 1, "Протокол VLESS v2 · 58 мс"),
            LogLine(now - 56_000, 2, "Профиль ОБХОД № 1 [БЕТА] ответил медленнее обычного: 71 мс"),
        )
        composeRule.setContent {
            ArtishaTheme(ThemeMode.DARK) { LogsScreen(logs = lines, onBack = {}, onClear = {}, onCopy = {}) }
        }
        capture("08-logs.png")
    }

    @Test
    fun about() {
        composeRule.setContent {
            ArtishaTheme(ThemeMode.DARK) {
                AboutScreen(
                    onBack = {},
                    onShowLicense = {},
                    onOpenTelegram = {},
                    onOpenEmail = {},
                    onOpenWebsite = {},
                )
            }
        }
        capture("09-about.png")
        composeRule.onNodeWithText("Собственное ядро, а не тонкая обёртка").performScrollTo()
        capture("09b-about-core.png")
        composeRule.onNodeWithText("Artisha Studio · Сделано с любовью к приватности").performScrollTo()
        capture("09c-about-bottom.png")
    }

    @Test
    fun importSheet() {
        composeRule.setContent {
            ArtishaTheme(ThemeMode.DARK) {
                val colors = Artisha.colors
                Box(Modifier.fillMaxSize().background(colors.background)) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                            .background(colors.surfaceElevated)
                            .padding(top = 14.dp),
                    ) {
                        Box(
                            Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = 8.dp)
                                .size(width = 38.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(colors.outline),
                        )
                        ImportSheet(
                            loading = false,
                            error = null,
                            onSubmit = { _, _ -> },
                            onDismiss = {},
                            onMessage = {},
                            embedded = true,
                        )
                    }
                }
            }
        }
        capture("10-import-sheet.png")
    }

    @Test
    fun updateSheet() {
        composeRule.setContent {
            ArtishaTheme(ThemeMode.DARK) {
                val colors = Artisha.colors
                Box(Modifier.fillMaxSize().background(colors.background)) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                            .background(colors.surfaceElevated)
                            .padding(top = 8.dp),
                    ) {
                        Box(
                            Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = 4.dp)
                                .size(width = 38.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(colors.outline),
                        )
                        UpdateSheet(
                            state = demoUpdateAvailable(),
                            currentVersionName = BuildConfig.VERSION_NAME,
                            onDismiss = {},
                            onCheck = {},
                            onDownload = {},
                            onInstall = {},
                            embedded = true,
                        )
                    }
                }
            }
        }
        capture("11-update-sheet.png")
    }

    @Test
    fun homeUpdateAvailable() {
        composeRule.setContent {
            Shell(MainTab.HOME) {
                HomeScreen(
                    state = demoState(),
                    vpn = demoConnected(),
                    elapsedSeconds = 22_998L,
                    onPowerClick = {},
                    onOpenLocations = {},
                    onOpenImport = {},
                    onOpenLogs = {},
                    animateOrb = false,
                    updateState = demoUpdateAvailable(),
                    onOpenUpdates = {},
                )
            }
        }
        capture("12-home-update-banner.png")
    }

    @Test
    fun brandLogo() {
        composeRule.setContent {
            ArtishaTheme(ThemeMode.DARK) {
                val colors = Artisha.colors
                Box(
                    modifier = Modifier.fillMaxSize().background(colors.background),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ArtishaMark(Modifier.size(220.dp))
                        Text(
                            "Artisha Connect",
                            style = Artisha.type.headline.copy(fontSize = 38.sp),
                            color = colors.textPrimary,
                            modifier = Modifier.padding(top = 26.dp),
                        )
                        Text(
                            "Fluent Design · монограмма A",
                            style = Artisha.type.bodySmall.copy(fontSize = 13.sp),
                            color = colors.textTertiary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }
        capture("13-brand-logo.png")
    }

    @Test
    fun homeConnectedMeasuringPing() {
        val measuring = demoConnected().copy(latencies = emptyMap(), latencyHistory = emptyList())
        composeRule.setContent {
            Shell(MainTab.HOME) {
                HomeScreen(
                    state = demoState(),
                    vpn = measuring,
                    elapsedSeconds = 1L,
                    onPowerClick = {},
                    onOpenLocations = {},
                    onOpenImport = {},
                    onOpenLogs = {},
                    animateOrb = false,
                )
            }
        }
        capture("14-home-ping-measuring.png")
    }

    @Test
    fun homeFinlandSelectedShowsFinnishFlagAndLocation() {
        val base = demoState()
        val finland = demoProfile("demo-finland", "Финляндия", "vless", 443, reality = true)
            .copy(server = "fi.example.org")
        val subscription = base.subscriptions.first().copy(profiles = listOf(finland) + base.subscriptions.first().profiles)
        val selectedState = base.copy(
            subscriptions = listOf(subscription),
            settings = base.settings.copy(selectedProfileId = finland.id),
        )
        val vpn = demoConnected().copy(
            activeProfileId = finland.id,
            latencies = demoConnected().latencies + (finland.id to 38),
        )
        composeRule.setContent {
            Shell(MainTab.HOME) {
                HomeScreen(
                    state = selectedState,
                    vpn = vpn,
                    elapsedSeconds = 22_998L,
                    onPowerClick = {},
                    onOpenLocations = {},
                    onOpenImport = {},
                    onOpenLogs = {},
                    animateOrb = false,
                )
            }
        }
        capture("15-home-finland-selected.png")
    }

    @Test
    fun qrScannerChrome() {
        composeRule.setContent {
            ArtishaTheme(ThemeMode.DARK) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color(0xFF0C1F33), Color(0xFF1D3F58), Color(0xFF091927)))),
                ) {
                    QrScannerOverlay(onClose = {})
                }
            }
        }
        capture("16-qr-scanner.png")
    }

    @Test
    fun homeAutoServerSelected() {
        val base = demoState()
        val autoState = base.copy(settings = base.settings.copy(autoSelectServer = true))
        composeRule.setContent {
            Shell(MainTab.HOME) {
                HomeScreen(
                    state = autoState,
                    vpn = demoConnected(),
                    elapsedSeconds = 22_998L,
                    onPowerClick = {},
                    onOpenLocations = {},
                    onOpenImport = {},
                    onOpenLogs = {},
                    animateOrb = false,
                )
            }
        }
        capture("17-home-auto-selected.png")
    }

    @Test
    fun legalAgreementScreen() {
        composeRule.setContent {
            ArtishaTheme(ThemeMode.DARK) {
                LegalAgreementScreen(onBack = {})
            }
        }
        capture("18-legal-agreement.png")
    }

    @Test
    fun memoryUsageCard() {
        composeRule.setContent {
            ArtishaTheme(ThemeMode.DARK) {
                Box(
                    Modifier.fillMaxSize().background(Artisha.colors.background).statusBarsPadding().padding(20.dp),
                ) {
                    MemoryUsageCardContent(
                        MemorySnapshot(
                            appPssBytes = 184L * 1024L * 1024L,
                            totalRamBytes = 8L * 1024L * 1024L * 1024L,
                            availableRamBytes = 3_200L * 1024L * 1024L,
                            usedRamBytes = 4_800L * 1024L * 1024L,
                        ),
                    )
                }
            }
        }
        capture("19-memory-monitor.png")
    }

    @Test
    fun rollbackVersionList() {
        val sha = "a".repeat(64)
        val releases = listOf(
            RollbackRelease(
                tag = "v${BuildConfig.VERSION_NAME}",
                versionName = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE,
                publishedAt = "2026-12-22T00:00:00Z",
                apk = UpdateApk("arm64-v8a", "https://example.org/current.apk", sha, 33_500_000L),
                prerelease = false,
            ),
            RollbackRelease(
                tag = "v1.7.2",
                versionName = "1.7.2",
                versionCode = 14,
                publishedAt = "2026-12-22T00:00:00Z",
                apk = UpdateApk("arm64-v8a", "https://example.org/1.7.2.apk", sha, 33_578_010L),
                prerelease = false,
            ),
            RollbackRelease(
                tag = "v1.5.0-experimental",
                versionName = "1.5.0-experimental",
                versionCode = 8,
                publishedAt = "2026-12-20T00:00:00Z",
                apk = UpdateApk("arm64-v8a", "https://example.org/1.5.0.apk", sha, 32_000_000L),
                prerelease = true,
            ),
        )
        val update = UpdateUiState(
            phase = UpdatePhase.UP_TO_DATE,
            manifest = UpdateManifest(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, null, null, emptyMap()),
            lastCheckedAt = 1L,
        )
        composeRule.setContent {
            ArtishaTheme(ThemeMode.DARK) {
                Box(Modifier.fillMaxSize().background(Artisha.colors.background).statusBarsPadding()) {
                    UpdateSheet(
                        state = update,
                        currentVersionName = BuildConfig.VERSION_NAME,
                        onDismiss = {},
                        onCheck = {},
                        onDownload = {},
                        onInstall = {},
                        rollbackState = RollbackUiState(phase = RollbackPhase.READY, releases = releases),
                        onLoadRollbacks = {},
                        onRollbackDownload = {},
                        onRollbackInstall = {},
                        embedded = true,
                        initialRollbacksExpanded = true,
                    )
                }
            }
        }
        capture("20-rollback-list.png")
    }

    @Test
    fun keepAliveScreen() {
        composeRule.setContent {
            ArtishaTheme(ThemeMode.DARK) {
                KeepAliveScreen(onBack = {})
            }
        }
        capture("23-keepalive-coloros.png")
    }

    @Test
    fun subscriptionRefreshSettings() {
        composeRule.setContent {
            Shell(MainTab.MORE) {
                MoreScreen(
                    state = demoState(),
                    vpn = demoConnected(),
                    logCount = 14,
                    onOpenLocations = {},
                    onAutoConnectChange = {},
                    onThemeChange = {},
                    onAutoRefreshOnVisitChange = {},
                    onRefreshIntervalMinuteChange = {},
                    onOpenLogs = {},
                    onOpenAbout = {},
                    onOpenVpnSettings = {},
                    onCheckIp = {},
                    updateState = demoUpdateUpToDate(),
                    onOpenUpdates = {},
                    onOpenTelegram = {},
                    onOpenEmail = {},
                    onOpenWebsite = {},
                )
            }
        }
        composeRule.onNodeWithText("Обновлять подписку при заходе").performScrollTo()
        capture("26-subscription-refresh-settings.png")
    }

    @Test
    fun newYearModeSettings() {
        composeRule.setContent {
            Shell(MainTab.MORE) {
                MoreScreen(
                    state = demoState(),
                    vpn = demoConnected(),
                    logCount = 14,
                    onOpenLocations = {},
                    onAutoConnectChange = {},
                    onThemeChange = {},
                    onAutoRefreshOnVisitChange = {},
                    onRefreshIntervalMinuteChange = {},
                    onNewYearThemeChange = {},
                    onOpenLogs = {},
                    onOpenAbout = {},
                    onOpenVpnSettings = {},
                    onCheckIp = {},
                    updateState = demoUpdateUpToDate(),
                    onOpenUpdates = {},
                    onOpenTelegram = {},
                    onOpenEmail = {},
                    onOpenWebsite = {},
                )
            }
        }
        composeRule.onNodeWithText("Новогодний режим").performScrollTo()
        capture("27-new-year-mode.png")
    }

    @Test
    fun dnsCenter() {
        composeRule.setContent {
            Shell(MainTab.PROTECTION) {
                ProtectionScreen(
                    state = demoState(),
                    vpn = demoConnected(),
                    onRoutingModeChange = {},
                    onBypassRuChange = {},
                    onBlockAdsChange = {},
                    onScenarioApply = { _, _, _ -> },
                    onOpenSplitTunnel = {},
                    onOpenVpnSettings = {},
                    onDnsProviderChange = {},
                    onCustomDnsChange = {},
                )
            }
        }
        composeRule.onNodeWithText("Сейчас:", substring = true).performScrollTo()
        capture("28-dns-center.png")
    }

    @Test
    fun appLockSetting() {
        composeRule.setContent {
            Shell(MainTab.MORE) {
                MoreScreen(
                    state = demoState(),
                    vpn = demoConnected(),
                    logCount = 14,
                    onOpenLocations = {},
                    onAutoConnectChange = {},
                    onThemeChange = {},
                    onOpenLogs = {},
                    onOpenAbout = {},
                    onOpenVpnSettings = {},
                    onCheckIp = {},
                    updateState = demoUpdateUpToDate(),
                    onOpenUpdates = {},
                    onOpenTelegram = {},
                    onOpenEmail = {},
                    onOpenWebsite = {},
                )
            }
        }
        composeRule.onNodeWithText("Защита приложения").performScrollTo()
        capture("29-app-lock.png")
    }

    @Test
    fun customRoutingRules() {
        composeRule.setContent {
            Shell(MainTab.PROTECTION) {
                ProtectionScreen(
                    state = demoState().let { s ->
                        s.copy(settings = s.settings.copy(
                            customRules = listOf(
                                com.artisha.vpn.core.RouteRule("example.com", com.artisha.vpn.core.RouteAction.PROXY),
                                com.artisha.vpn.core.RouteRule("443", com.artisha.vpn.core.RouteAction.BLOCK),
                            ),
                        ))
                    },
                    vpn = demoConnected(),
                    onRoutingModeChange = {},
                    onBypassRuChange = {},
                    onBlockAdsChange = {},
                    onScenarioApply = { _, _, _ -> },
                    onOpenSplitTunnel = {},
                    onOpenVpnSettings = {},
                    onAddCustomRule = { _, _ -> },
                    onRemoveCustomRule = {},
                )
            }
        }
        composeRule.onNodeWithText("Свои правила маршрутизации").performScrollTo()
        capture("30-custom-rules.png")
    }

    @Test
    fun diagnosticsAndBackupTools() {
        composeRule.setContent {
            Shell(MainTab.MORE) {
                MoreScreen(
                    state = demoState(),
                    vpn = demoConnected(),
                    logCount = 14,
                    onOpenLocations = {},
                    onAutoConnectChange = {},
                    onThemeChange = {},
                    onOpenLogs = {},
                    onOpenAbout = {},
                    onOpenVpnSettings = {},
                    onCheckIp = {},
                    updateState = demoUpdateUpToDate(),
                    onOpenUpdates = {},
                    onOpenTelegram = {},
                    onOpenEmail = {},
                    onOpenWebsite = {},
                )
            }
        }
        composeRule.onNodeWithText("Диагностический отчёт").performScrollTo()
        capture("31-diagnostics-tools.png")
    }

    @Test
    fun experimentalPaletteSettings() {
        val base = demoState()
        val custom = base.copy(
            settings = base.settings.copy(
                paletteEnabled = true,
                accentColor = "#FF6FB5",
                backgroundColor = "#1A1024",
            ),
        )
        composeRule.setContent {
            Shell(MainTab.MORE, paletteEnabled = true, accentColor = "#FF6FB5", backgroundColor = "#1A1024") {
                MoreScreen(
                    state = custom,
                    vpn = demoConnected(),
                    logCount = 14,
                    onOpenLocations = {},
                    onAutoConnectChange = {},
                    onThemeChange = {},
                    onPaletteEnabledChange = {},
                    onAccentColorChange = {},
                    onBackgroundColorChange = {},
                    onPaletteReset = {},
                    onOpenLogs = {},
                    onOpenAbout = {},
                    onOpenVpnSettings = {},
                    onCheckIp = {},
                    updateState = demoUpdateUpToDate(),
                    onOpenUpdates = {},
                    onOpenTelegram = {},
                    onOpenEmail = {},
                    onOpenWebsite = {},
                )
            }
        }
        composeRule.onNodeWithText("Сбросить").performScrollTo()
        capture("32-custom-palette-settings.png")
    }

    @Test
    fun customPaletteLightHome() {
        composeRule.setContent {
            Shell(MainTab.HOME, paletteEnabled = true, accentColor = "#7C83FF", backgroundColor = "#F8F1E7") {
                HomeScreen(
                    state = demoState(),
                    vpn = demoConnected(),
                    elapsedSeconds = 22_998L,
                    onPowerClick = {},
                    onOpenLocations = {},
                    onOpenImport = {},
                    onOpenLogs = {},
                    animateOrb = false,
                )
            }
        }
        capture("33-custom-palette-home-light.png")
    }
}
