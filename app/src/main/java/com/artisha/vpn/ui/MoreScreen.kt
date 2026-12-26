package com.artisha.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artisha.vpn.BuildConfig
import com.artisha.vpn.core.AppPalette
import com.artisha.vpn.core.AppState
import com.artisha.vpn.core.SubscriptionRefreshPolicy
import com.artisha.vpn.core.ThemeMode
import com.artisha.vpn.core.TrafficUsageStore
import com.artisha.vpn.core.VpnSnapshot
import com.artisha.vpn.core.formatBytes
import com.artisha.vpn.core.formatUpdatedAt
import com.artisha.vpn.updates.UpdatePhase
import com.artisha.vpn.updates.UpdateUiState
import com.artisha.vpn.ui.theme.Artisha

@Composable
fun MoreScreen(
    state: AppState,
    vpn: VpnSnapshot,
    logCount: Int,
    onOpenLocations: () -> Unit,
    onAutoConnectChange: (Boolean) -> Unit,
    onAutoConnectWifiChange: (Boolean) -> Unit = {},
    onPingWithoutVpnChange: (Boolean) -> Unit = {},
    onThemeChange: (ThemeMode) -> Unit,
    onNewYearThemeChange: (Boolean) -> Unit = {},
    onPaletteEnabledChange: (Boolean) -> Unit = {},
    onAccentColorChange: (String) -> Unit = {},
    onBackgroundColorChange: (String) -> Unit = {},
    onPaletteReset: () -> Unit = {},
    onAppLockChange: (Boolean) -> Unit = {},
    onAutoRefreshOnVisitChange: (Boolean) -> Unit = {},
    onRefreshIntervalMinuteChange: (Int) -> Unit = {},
    onBackupSubscriptionChange: (String?) -> Unit = {},
    onCopyDiagnostics: () -> Unit = {},
    onExportSettings: () -> Unit = {},
    onImportSettings: () -> Unit = {},
    onOpenLogs: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenLegal: () -> Unit = {},
    onOpenVpnSettings: () -> Unit,
    onOpenKeepAlive: () -> Unit = {},
    onCheckIp: () -> Unit,
    onShowMemoryUsageChange: (Boolean) -> Unit = {},
    detectGuardEnabled: Boolean = false,
    detectGuardReady: Boolean = false,
    onDetectGuardChange: (Boolean) -> Unit = {},
    updateState: UpdateUiState,
    onOpenUpdates: () -> Unit,
    onOpenTelegram: () -> Unit,
    onOpenEmail: () -> Unit,
    onOpenWebsite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Artisha.colors
    val subscription = state.selectedSubscription ?: state.subscriptions.firstOrNull()
    val settings = state.settings
    var showRefreshIntervalDialog by rememberSaveable { mutableStateOf(false) }
    var showTrafficDialog by rememberSaveable { mutableStateOf(false) }
    var showImportDialog by rememberSaveable { mutableStateOf(false) }
    var showPingDialog by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(Unit) { TrafficUsageStore.load(context) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Text("Ещё", style = Artisha.type.headline, color = colors.textPrimary)
        Spacer(Modifier.height(3.dp))
        Text("Настройки и информация", style = Artisha.type.bodySmall, color = colors.textSecondary)
        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(colors.surface)
                .border(1.dp, colors.outlineSoft, RoundedCornerShape(24.dp))
                .clickable(onClick = onOpenLocations)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArtishaMark(Modifier.size(42.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    subscription?.title ?: "Подписка не добавлена",
                    style = Artisha.type.cardTitle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (subscription != null) {
                        val count = state.profiles.size
                        "$count ${pluralProfiles(count)} · обновлено ${formatUpdatedAt(subscription.updatedAt)}"
                    } else {
                        "Нажмите, чтобы добавить ссылку на подписку"
                    },
                    style = Artisha.type.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(22.dp))
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("ОБНОВЛЕНИЯ")
        ArtishaCard(contentPadding = PaddingValues(vertical = 2.dp)) {
            SettingRow(
                icon = updateRowIcon(updateState),
                iconTint = when (updateState.phase) {
                    UpdatePhase.READY_TO_INSTALL -> colors.connected
                    UpdatePhase.ERROR -> colors.warning
                    UpdatePhase.AVAILABLE, UpdatePhase.DOWNLOADING -> colors.accentSecondary
                    else -> colors.accent
                },
                title = "Обновления по воздуху",
                subtitle = updateRowSummary(updateState, BuildConfig.VERSION_NAME),
                trailingText = updateRowAction(updateState),
                onClick = onOpenUpdates,
            )
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("БЕЗОПАСНОСТЬ")
        ArtishaCard(contentPadding = PaddingValues(vertical = 2.dp)) {
            SettingToggleRow(
                icon = Icons.Rounded.Shield,
                title = "VPN-детект-щит",
                subtitle = when {
                    !detectGuardEnabled -> "Выключен. Включите, чтобы получать предупреждения о VPN-детекте"
                    !detectGuardReady -> "Нужен доступ к статистике использования — нажмите, чтобы открыть настройки"
                    else -> "Включён: предупреждает о реальной сетевой активности российских приложений через VPN"
                },
                checked = detectGuardEnabled,
                onCheckedChange = onDetectGuardChange,
            )
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("ПОДДЕРЖКА")
        SupportCard(
            onTelegram = onOpenTelegram,
            onEmail = onOpenEmail,
            onWebsite = onOpenWebsite,
        )

        Spacer(Modifier.height(18.dp))
        SectionLabel("СОЕДИНЕНИЕ")
        ArtishaCard(contentPadding = PaddingValues(vertical = 2.dp)) {
            SettingToggleRow(
                icon = Icons.Rounded.Autorenew,
                title = "Автоподключение",
                subtitle = "При запуске приложения и после перезагрузки устройства",
                checked = settings.autoConnect,
                onCheckedChange = onAutoConnectChange,
            )
            CardDivider()
            SettingToggleRow(
                icon = Icons.Rounded.Wifi,
                title = "Автоподключение по Wi‑Fi",
                subtitle = "Подключать VPN при появлении Wi‑Fi, если разрешение VPN уже выдано",
                checked = settings.autoConnectOnWifi,
                onCheckedChange = onAutoConnectWifiChange,
            )
            CardDivider()
            SettingToggleRow(
                icon = Icons.Rounded.Speed,
                title = "Пинг без VPN",
                subtitle = "Показывать задержку серверов сразу при запуске, даже когда VPN ещё выключен (обновление раз в 15 секунд)",
                checked = settings.pingWithoutVpn,
                onCheckedChange = onPingWithoutVpnChange,
            )
            CardDivider()
            SettingRow(
                icon = Icons.Rounded.Shield,
                title = "Always-on VPN",
                subtitle = "Постоянная защита и блокировка трафика без VPN",
                trailingText = "Открыть",
                onClick = onOpenVpnSettings,
            )
            CardDivider()
            SettingRow(
                icon = Icons.Rounded.Bolt,
                title = "Живучесть в системе",
                subtitle = "ColorOS / Oppo / OnePlus: страж процесса, автозапуск и защита от свайпа в недавних",
                trailingText = "Настроить",
                onClick = onOpenKeepAlive,
            )
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("ОФОРМЛЕНИЕ")
        ArtishaCard(contentPadding = PaddingValues(16.dp)) {
            Text("Тема интерфейса", style = Artisha.type.cardTitle.copy(fontSize = 15.sp), color = colors.textPrimary)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeChip("Тёмная", settings.themeMode == ThemeMode.DARK, Modifier.weight(1f)) { onThemeChange(ThemeMode.DARK) }
                ThemeChip("Светлая", settings.themeMode == ThemeMode.LIGHT, Modifier.weight(1f)) { onThemeChange(ThemeMode.LIGHT) }
                ThemeChip("Система", settings.themeMode == ThemeMode.SYSTEM, Modifier.weight(1f)) { onThemeChange(ThemeMode.SYSTEM) }
            }
        }
        Spacer(Modifier.height(10.dp))
        ArtishaCard(contentPadding = PaddingValues(vertical = 2.dp)) {
            SettingToggleRow(
                icon = Icons.Rounded.AcUnit,
                title = "Новогодний режим",
                subtitle = "Ускоренный снегопад на всех экранах · работает в любой сезон",
                checked = settings.newYearTheme,
                onCheckedChange = onNewYearThemeChange,
            )
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("ПОДПИСКИ")
        ArtishaCard(contentPadding = PaddingValues(vertical = 2.dp)) {
            SettingToggleRow(
                icon = Icons.Rounded.Autorenew,
                title = "Обновлять подписку при заходе",
                subtitle = "При каждом открытии приложения, если прошёл выбранный интервал",
                checked = settings.autoRefreshOnVisit,
                onCheckedChange = onAutoRefreshOnVisitChange,
            )
            CardDivider()
            SettingRow(
                icon = Icons.Rounded.Schedule,
                title = "Интервал автообновления",
                subtitle = "Клиентский интервал · минимум 5 минут",
                trailingText = "${settings.refreshIntervalMinutes} мин",
                onClick = { showRefreshIntervalDialog = true },
            )
            CardDivider()
            val backupTitle = state.subscriptions.firstOrNull { it.id == settings.backupSubscriptionId }?.title ?: "Нет"
            SettingRow(
                icon = Icons.Rounded.Shield,
                title = "Резервная подписка",
                subtitle = "Из неё watchdog выберет сервер, если текущее подключение перестало работать",
                trailingText = backupTitle,
                onClick = {
                    if (state.subscriptions.isNotEmpty()) {
                        val index = state.subscriptions.indexOfFirst { it.id == settings.backupSubscriptionId }
                        val options: List<String?> = state.subscriptions.map { it.id } + listOf(null)
                        onBackupSubscriptionChange(options.getOrElse(index + 1) { options.first() })
                    } else {
                        onBackupSubscriptionChange(null)
                    }
                },
            )
        }
        if (showRefreshIntervalDialog) {
            SubscriptionRefreshIntervalDialog(
                currentMinutes = settings.refreshIntervalMinutes,
                onDismiss = { showRefreshIntervalDialog = false },
                onSave = { minutes ->
                    onRefreshIntervalMinuteChange(SubscriptionRefreshPolicy.clampInterval(minutes))
                    showRefreshIntervalDialog = false
                },
            )
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("ДИАГНОСТИКА")
        ArtishaCard(contentPadding = PaddingValues(vertical = 2.dp)) {
            SettingRow(
                icon = Icons.Rounded.BugReport,
                title = "Журнал подключений",
                subtitle = "События VPN и ядра sing-box",
                trailingText = if (logCount > 0) logCount.toString() else null,
                onClick = onOpenLogs,
            )
            CardDivider()
            SettingRow(
                icon = Icons.Rounded.BugReport,
                title = "Диагностический отчёт",
                subtitle = "Версия, настройки, пинг и последние события — без ключей и ссылок",
                trailingText = "Копировать",
                onClick = onCopyDiagnostics,
            )
            CardDivider()
            SettingRow(
                icon = Icons.Rounded.Shield,
                title = "Экспорт настроек",
                subtitle = "Скопировать настройки в буфер обмена — без подписок и ключей",
                trailingText = "Экспорт",
                onClick = onExportSettings,
            )
            CardDivider()
            SettingRow(
                icon = Icons.Rounded.Shield,
                title = "Импорт настроек",
                subtitle = "Вставить резервную копию Artisha из буфера обмена",
                trailingText = "Импорт",
                onClick = { showImportDialog = true },
            )
            CardDivider()
            SettingRow(
                icon = Icons.Rounded.Speed,
                title = "Трафик и история",
                subtitle = "Последняя сессия по приложениям и расход по дням",
                trailingText = "Открыть",
                onClick = { showTrafficDialog = true },
            )
            CardDivider()
            SettingRow(
                icon = Icons.Rounded.Speed,
                title = "Качество пинга",
                subtitle = "Медиана, jitter, отклик серверов и график истории",
                trailingText = "Открыть",
                onClick = { showPingDialog = true },
            )
            CardDivider()
            SettingRow(
                icon = Icons.Rounded.Public,
                title = "Проверить IP-адрес",
                subtitle = "Какой адрес видит интернет прямо сейчас",
                trailingText = "Проверить",
                onClick = onCheckIp,
            )
            CardDivider()
            SettingRow(
                icon = Icons.Rounded.Speed,
                title = "Пинг серверов",
                subtitle = "HTTP 204 через выбранный узел · без TLS-рукопожатия · раз в минуту на переднем плане",
                trailingText = "Cloudflare",
            )
            CardDivider()
            SettingToggleRow(
                icon = Icons.Rounded.Memory,
                title = "Показывать ОЗУ",
                subtitle = "Память приложения и устройства на главной",
                checked = settings.showMemoryUsage,
                onCheckedChange = onShowMemoryUsageChange,
            )
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("БЕЗОПАСНОСТЬ")
        ArtishaCard(contentPadding = PaddingValues(vertical = 2.dp)) {
            SettingToggleRow(
                icon = Icons.Rounded.Lock,
                title = "Защита приложения",
                subtitle = "Запрашивать PIN, графический ключ или биометрию при запуске",
                checked = settings.appLock,
                onCheckedChange = onAppLockChange,
            )
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("ДОКУМЕНТЫ")
        ArtishaCard(contentPadding = PaddingValues(vertical = 2.dp)) {
            SettingRow(
                icon = Icons.Rounded.VerifiedUser,
                title = "Пользовательское соглашение",
                subtitle = "Для пользователей в Российской Федерации · редакция 1.0",
                trailingText = "Открыть",
                onClick = onOpenLegal,
            )
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("О ПРИЛОЖЕНИИ")
        ArtishaCard(contentPadding = PaddingValues(vertical = 2.dp)) {
            SettingRow(
                icon = Icons.Rounded.Info,
                title = "Artisha Connect ${BuildConfig.VERSION_NAME}",
                subtitle = "Kotlin + Compose · ArtishaCore ${BuildConfig.ARTISHA_CORE_VERSION} · sing-box ${BuildConfig.SING_BOX_VERSION}",
                trailingText = "Подробнее",
                onClick = onOpenAbout,
            )
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("ЭКСПЕРИМЕНТАЛЬНО")
        ArtishaCard(contentPadding = PaddingValues(vertical = 2.dp)) {
            SettingToggleRow(
                icon = Icons.Rounded.Palette,
                title = "Цветовая палитра",
                subtitle = "Разрешить менять акцент и задний фон всего приложения",
                checked = settings.paletteEnabled,
                onCheckedChange = onPaletteEnabledChange,
            )
        }
        Spacer(Modifier.height(10.dp))
        if (settings.paletteEnabled) {
            PaletteEditorCard(
                accentColor = settings.accentColor,
                backgroundColor = settings.backgroundColor,
                onAccentColorChange = onAccentColorChange,
                onBackgroundColorChange = onBackgroundColorChange,
                onReset = onPaletteReset,
            )
        } else {
            ArtishaCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                Text(
                    "Включите «Цветовая палитра», чтобы выбрать акцент и задний фон, а также панели, рамки и текст. Пока выключено — действует обычная тема Artisha.",
                    style = Artisha.type.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        Text(
            "Личный VPN для вашего сервера.\nБез аккаунтов, аналитики и рекламы.",
            style = Artisha.type.bodySmall.copy(fontSize = 12.sp),
            color = colors.textTertiary,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(28.dp))
    }
    if (showTrafficDialog) {
        TrafficStatsDialog(onDismiss = { showTrafficDialog = false })
    }
    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Импортировать настройки?") },
            text = { Text("Текущие настройки будут заменены данными из буфера обмена. Подписки и выбранный сервер сохранятся.") },
            confirmButton = {
                TextButton(onClick = {
                    showImportDialog = false
                    onImportSettings()
                }) { Text("Импортировать") }
            },
            dismissButton = { TextButton(onClick = { showImportDialog = false }) { Text("Отмена") } },
        )
    }
    if (showPingDialog) {
        PingQualityDialog(
            history = vpn.latencyHistory,
            latencies = vpn.latencies,
            totalProfiles = state.profiles.size,
            onDismiss = { showPingDialog = false },
        )
    }
}

@Composable
private fun TrafficStatsDialog(onDismiss: () -> Unit) {
    val days = TrafficUsageStore.days
    val apps = TrafficUsageStore.lastSessionApps
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Трафик и история") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Последняя сессия по приложениям", style = Artisha.type.cardTitle.copy(fontSize = 14.sp), color = Artisha.colors.textPrimary)
                Spacer(Modifier.height(4.dp))
                if (apps.isEmpty()) {
                    Text("Статистика появится после VPN-сессии.", style = Artisha.type.bodySmall, color = Artisha.colors.textSecondary)
                } else {
                    apps.forEach { app ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(app.label.take(26), style = Artisha.type.bodySmall, color = Artisha.colors.textPrimary, modifier = Modifier.weight(1f))
                            Text(formatBytes(app.total), style = Artisha.type.bodySmall, color = Artisha.colors.textSecondary)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("Расход по дням", style = Artisha.type.cardTitle.copy(fontSize = 14.sp), color = Artisha.colors.textPrimary)
                Spacer(Modifier.height(4.dp))
                if (days.isEmpty()) {
                    Text("История пока пуста.", style = Artisha.type.bodySmall, color = Artisha.colors.textSecondary)
                } else {
                    days.take(7).forEach { day ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(day.day, style = Artisha.type.bodySmall, color = Artisha.colors.textPrimary, modifier = Modifier.weight(1f))
                            Text("↓ ${formatBytes(day.rxBytes)} · ↑ ${formatBytes(day.txBytes)}", style = Artisha.type.caption.copy(fontSize = 10.5.sp), color = Artisha.colors.textSecondary)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}

private fun pluralProfiles(count: Int): String = when {
    count % 10 == 1 && count % 100 != 11 -> "профиль"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "профиля"
    else -> "профилей"
}

@Composable
private fun ThemeChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = Artisha.colors
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (selected) colors.accent else colors.surfaceHigh)
            .then(if (selected) Modifier else Modifier.border(1.dp, colors.outlineSoft, shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = Artisha.type.caption.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, fontSize = 12.sp),
            color = if (selected) colors.onAccent else colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun PaletteEditorCard(
    accentColor: String,
    backgroundColor: String,
    onAccentColorChange: (String) -> Unit,
    onBackgroundColorChange: (String) -> Unit,
    onReset: () -> Unit,
) {
    val colors = Artisha.colors
    ArtishaCard(contentPadding = PaddingValues(16.dp)) {
        Text("НАСТРОЙКА ПАЛИТРЫ", style = Artisha.type.overline, color = colors.textTertiary)
        Spacer(Modifier.height(12.dp))
        Text("Цвет акцента", style = Artisha.type.cardTitle.copy(fontSize = 14.sp), color = colors.textPrimary)
        Spacer(Modifier.height(8.dp))
        PaletteSwatchGrid(
            presets = AppPalette.ACCENT_PRESETS,
            selectedColor = accentColor,
            isBackground = false,
            label = "Акцент",
            onPick = onAccentColorChange,
        )
        Spacer(Modifier.height(14.dp))
        Text("Цвет фона и поверхностей", style = Artisha.type.cardTitle.copy(fontSize = 14.sp), color = colors.textPrimary)
        Spacer(Modifier.height(8.dp))
        PaletteSwatchGrid(
            presets = AppPalette.BACKGROUND_PRESETS,
            selectedColor = backgroundColor,
            isBackground = true,
            label = "Фон",
            onPick = onBackgroundColorChange,
        )
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaletteHexField(
                label = "Акцент",
                color = accentColor,
                onColorChange = onAccentColorChange,
                modifier = Modifier.weight(1f).testTag("palette-accent-hex"),
            )
            PaletteHexField(
                label = "Фон",
                color = backgroundColor,
                onColorChange = onBackgroundColorChange,
                modifier = Modifier.weight(1f).testTag("palette-background-hex"),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Можно ввести любой цвет в формате #RRGGBB. Палитра применяется ко всему приложению: фон, панели, рамки, акценты и текст.",
            style = Artisha.type.caption.copy(fontSize = 10.5.sp, lineHeight = 15.sp),
            color = colors.textTertiary,
        )
        Spacer(Modifier.height(12.dp))
        SecondaryButton(
            text = "Сбросить",
            onClick = onReset,
            modifier = Modifier.fillMaxWidth(),
            height = 44.dp,
        )
    }
}

@Composable
private fun PaletteSwatchGrid(
    presets: List<String>,
    selectedColor: String,
    isBackground: Boolean,
    label: String,
    onPick: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        presets.chunked(6).forEach { rowColors ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowColors.forEach { hex ->
                    PaletteSwatch(
                        hex = hex,
                        selected = hex.equals(selectedColor, ignoreCase = true),
                        isBackground = isBackground,
                        description = "$label $hex",
                        onClick = { onPick(hex) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PaletteSwatch(
    hex: String,
    selected: Boolean,
    isBackground: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    val colors = Artisha.colors
    val shape = if (isBackground) RoundedCornerShape(11.dp) else CircleShape
    val fill = AppPalette.parseHexColor(hex)?.let { Color(0xFF000000.toInt() or it) } ?: colors.surfaceHigh
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) colors.textPrimary else colors.outline, shape)
            .padding(if (selected) 4.dp else 3.dp)
            .clip(shape)
            .background(fill)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = description
                this.selected = selected
            },
    )
}

@Composable
private fun PaletteHexField(
    label: String,
    color: String,
    onColorChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Artisha.colors
    var text by remember(color) { mutableStateOf(color) }
    val valid = AppPalette.parseHexColor(text) != null
    OutlinedTextField(
        value = text,
        onValueChange = { input ->
            text = input.take(7)
            AppPalette.parseHexColor(text)?.let { onColorChange(AppPalette.toHexColor(it)) }
        },
        label = { Text(label, style = Artisha.type.caption.copy(fontSize = 11.sp)) },
        singleLine = true,
        isError = !valid,
        supportingText = if (!valid) {
            { Text("Формат #RRGGBB", style = Artisha.type.caption.copy(fontSize = 10.sp), color = colors.danger) }
        } else {
            null
        },
        textStyle = Artisha.type.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accentSecondary,
            unfocusedBorderColor = colors.outline,
            errorBorderColor = colors.danger,
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary,
            errorTextColor = colors.textPrimary,
            focusedLabelColor = colors.accentSecondary,
            unfocusedLabelColor = colors.textSecondary,
            errorLabelColor = colors.danger,
            cursorColor = colors.accentSecondary,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            errorContainerColor = Color.Transparent,
        ),
        modifier = modifier,
    )
}
