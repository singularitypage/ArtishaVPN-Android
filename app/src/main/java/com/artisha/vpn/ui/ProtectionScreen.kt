package com.artisha.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artisha.vpn.core.AppSettings
import com.artisha.vpn.core.AppState
import com.artisha.vpn.core.ConfigBuilder
import com.artisha.vpn.core.DnsProvider
import com.artisha.vpn.core.RoutingMode
import com.artisha.vpn.core.RouteAction
import com.artisha.vpn.core.RouteRule
import com.artisha.vpn.core.SplitMode
import com.artisha.vpn.core.VpnSnapshot
import com.artisha.vpn.ui.theme.Artisha

@Composable
fun ProtectionScreen(
    state: AppState,
    vpn: VpnSnapshot,
    onRoutingModeChange: (RoutingMode) -> Unit,
    onBypassRuChange: (Boolean) -> Unit,
    onBlockAdsChange: (Boolean) -> Unit,
    onScenarioApply: (RoutingMode, Boolean, Boolean) -> Unit = { _, _, _ -> },
    onOpenSplitTunnel: () -> Unit,
    onOpenVpnSettings: () -> Unit,
    onKillSwitchChange: (Boolean) -> Unit = {},
    onDnsProviderChange: (DnsProvider) -> Unit = {},
    onCustomDnsChange: (String) -> Unit = {},
    onAddCustomRule: (String, RouteAction) -> Unit = { _, _ -> },
    onRemoveCustomRule: (RouteRule) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = Artisha.colors
    val settings = state.settings
    val activeScenario = remember(settings.routingMode, settings.bypassRu, settings.blockAds) {
        ProtectionScenario.entries.firstOrNull {
            it.routingMode == settings.routingMode && it.bypassRu == settings.bypassRu && it.blockAds == settings.blockAds
        }
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Защита", style = Artisha.type.headline, color = colors.textPrimary)
                Spacer(Modifier.height(3.dp))
                Text("Маршрутизация и правила соединения", style = Artisha.type.bodySmall, color = colors.textSecondary)
            }
            if (vpn.phase == com.artisha.vpn.core.ConnectionPhase.CONNECTED) {
                ArtishaPill("Активно", colors.connected, colors.connectedSoft, leadingDot = colors.connected)
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("СЦЕНАРИИ", Modifier.weight(1f))
            if (activeScenario == null) {
                ArtishaPill("Свой режим", colors.textSecondary, colors.surface, modifier = Modifier.padding(bottom = 8.dp))
            } else {
                Text(
                    "одно касание",
                    style = Artisha.type.caption.copy(fontSize = 10.5.sp),
                    color = colors.textTertiary,
                    modifier = Modifier.padding(end = 4.dp, bottom = 9.dp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ProtectionScenario.entries.forEach { scenario ->
                ScenarioCard(
                    scenario = scenario,
                    selected = scenario == activeScenario,
                    onClick = { onScenarioApply(scenario.routingMode, scenario.bypassRu, scenario.blockAds) },
                )
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionLabel("РЕЖИМ МАРШРУТИЗАЦИИ")
        ModeCard(
            selected = settings.routingMode == RoutingMode.SMART,
            icon = Icons.Rounded.Bolt,
            title = "Умная маршрутизация",
            subtitle = "Российские сайты и локальная сеть — напрямую. Остальной трафик — через VPS.",
            accent = colors.connected,
            onClick = { onRoutingModeChange(RoutingMode.SMART) },
        )
        Spacer(Modifier.height(10.dp))
        ModeCard(
            selected = settings.routingMode == RoutingMode.GLOBAL,
            icon = Icons.Rounded.Public,
            title = "Весь трафик через VPN",
            subtitle = "Весь интернет идёт через Artisha VPS. Локальная сеть остаётся доступной.",
            accent = colors.accent,
            onClick = { onRoutingModeChange(RoutingMode.GLOBAL) },
        )

        Spacer(Modifier.height(22.dp))
        SectionLabel("ПРАВИЛА")
        ArtishaCard(contentPadding = PaddingValues(vertical = 2.dp)) {
            SettingToggleRow(
                icon = Icons.Rounded.Public,
                title = "Обходить российские сайты",
                subtitle = "Домены и IP-адреса из гео-базы РФ открываются напрямую",
                checked = settings.bypassRu,
                onCheckedChange = onBypassRuChange,
                enabled = settings.routingMode == RoutingMode.SMART,
                iconTint = colors.connected,
            )
            CardDivider()
            SettingToggleRow(
                icon = Icons.Rounded.Shield,
                title = "Блокировать рекламу и трекеры",
                subtitle = "Список AdGuard для рекламных и аналитических доменов",
                checked = settings.blockAds,
                onCheckedChange = onBlockAdsChange,
                iconTint = colors.accent,
            )
            CardDivider()
            SettingToggleRow(
                icon = Icons.Rounded.Shield,
                title = "Kill switch при обрыве VPN",
                subtitle = "Пока служба VPN активна, трафик вне туннеля блокируется",
                checked = settings.killSwitch,
                onCheckedChange = onKillSwitchChange,
                iconTint = colors.accentSecondary,
            )
        }

        Spacer(Modifier.height(22.dp))
        SectionLabel("DNS")
        DnsCard(
            settings = settings,
            onProviderChange = onDnsProviderChange,
            onCustomDnsChange = onCustomDnsChange,
        )

        Spacer(Modifier.height(22.dp))
        SectionLabel("СВОИ ПРАВИЛА")
        CustomRulesCard(
            rules = settings.customRules,
            onAdd = onAddCustomRule,
            onRemove = onRemoveCustomRule,
        )

        Spacer(Modifier.height(22.dp))
        SectionLabel("ПРИЛОЖЕНИЯ")
        ArtishaCard(contentPadding = PaddingValues(vertical = 2.dp)) {
            SettingRow(
                icon = Icons.Rounded.Apps,
                title = "Раздельное туннелирование",
                subtitle = "Выберите, какие приложения используют VPN",
                trailingText = splitSummary(settings),
                onClick = onOpenSplitTunnel,
            )
        }

        Spacer(Modifier.height(22.dp))
        SectionLabel("СИСТЕМНАЯ ЗАЩИТА")
        ArtishaCard(contentPadding = PaddingValues(vertical = 2.dp)) {
            SettingRow(
                icon = Icons.Rounded.VerifiedUser,
                title = "Always-on VPN",
                subtitle = "Постоянная защита и блокировка трафика без VPN — в настройках Android",
                trailingText = "Открыть",
                onClick = onOpenVpnSettings,
            )
        }

        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surface.copy(alpha = 0.55f))
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(16.dp))
            Text(
                "Изменения правил применяются сразу. Если VPN уже подключён, приложение на секунду переподключит туннель.",
                style = Artisha.type.bodySmall.copy(fontSize = 12.sp),
                color = colors.textTertiary,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(26.dp))
    }
}

@Composable
private fun DnsCard(
    settings: AppSettings,
    onProviderChange: (DnsProvider) -> Unit,
    onCustomDnsChange: (String) -> Unit,
) {
    val colors = Artisha.colors
    var draft by remember(settings.customDns) { mutableStateOf(settings.customDns) }
    var error by remember { mutableStateOf<String?>(null) }
    ArtishaCard(contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SettingIconBox(Icons.Rounded.Lock, tint = colors.connected, background = colors.connectedSoft)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("DNS через VPN", style = Artisha.type.cardTitle.copy(fontSize = 15.sp), color = colors.textPrimary)
                Spacer(Modifier.height(2.dp))
                Text(
                    "DoH-запросы идут через выбранный узел — DNS оператора не видит ваши домены.",
                    style = Artisha.type.bodySmall.copy(fontSize = 12.sp),
                    color = colors.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DnsProvider.entries.forEach { provider ->
                DnsChip(
                    text = provider.title,
                    selected = settings.dnsProvider == provider,
                    onClick = {
                        error = null
                        onProviderChange(provider)
                    },
                )
            }
        }
        if (settings.dnsProvider == DnsProvider.CUSTOM) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it; error = null },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("DoH-сервер: hostname или IP") },
                placeholder = { Text("dns.example.com") },
                shape = RoundedCornerShape(14.dp),
                isError = error != null,
                supportingText = error?.let { message -> { Text(message, color = colors.danger) } },
            )
            Spacer(Modifier.height(8.dp))
            PrimaryButton(
                text = "Применить DNS",
                icon = Icons.Rounded.Lock,
                modifier = Modifier.fillMaxWidth(),
                height = 46.dp,
                onClick = {
                    val host = ConfigBuilder.normalizeDnsHost(draft)
                    if (host.isBlank()) {
                        error = "Укажите корректный IP или hostname без пути и параметров."
                    } else {
                        draft = host
                        error = null
                        onCustomDnsChange(host)
                    }
                },
            )
        }
        Spacer(Modifier.height(9.dp))
        val currentServer = ConfigBuilder.dnsServer(settings)
        val method = if (currentServer.contains(':')) "DoH · IP" else if (currentServer.all { it.isDigit() || it == '.' }) "DoH · IP" else "DoH · hostname"
        Text(
            "Сейчас: ${settings.dnsProvider.title} · $currentServer · $method через VPN. Bootstrap-запросы — 1.1.1.1 напрямую.",
            style = Artisha.type.caption.copy(fontSize = 10.5.sp, lineHeight = 15.sp),
            color = colors.textTertiary,
        )
    }
}

@Composable
private fun DnsChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = Artisha.colors
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) colors.accent else colors.surfaceHigh)
            .then(if (selected) Modifier else Modifier.border(1.dp, colors.outlineSoft, shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = Artisha.type.caption.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp),
            color = if (selected) colors.onAccent else colors.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun CustomRulesCard(
    rules: List<RouteRule>,
    onAdd: (String, RouteAction) -> Unit,
    onRemove: (RouteRule) -> Unit,
) {
    val colors = Artisha.colors
    var showDialog by remember { mutableStateOf(false) }
    ArtishaCard(contentPadding = PaddingValues(16.dp)) {
        Text("Свои правила маршрутизации", style = Artisha.type.cardTitle.copy(fontSize = 15.sp), color = colors.textPrimary)
        Spacer(Modifier.height(3.dp))
        Text(
            "Приоритет выше встроенных правил. Домен — для домена и поддоменов, например example.com; full:example.com — точное совпадение; также можно указать IP, CIDR или порт.",
            style = Artisha.type.caption.copy(fontSize = 10.5.sp, lineHeight = 15.sp),
            color = colors.textTertiary,
        )
        Spacer(Modifier.height(10.dp))
        if (rules.isEmpty()) {
            Text("Пока нет своих правил", style = Artisha.type.bodySmall.copy(fontSize = 12.sp), color = colors.textSecondary)
        } else {
            rules.forEach { rule ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(rule.value, style = Artisha.type.bodyMedium.copy(fontSize = 13.sp), color = colors.textPrimary)
                        Text(rule.action.title, style = Artisha.type.caption.copy(fontSize = 10.5.sp), color = colors.textTertiary)
                    }
                    TextButton(onClick = { onRemove(rule) }) { Text("Удалить", color = colors.danger) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        PrimaryButton(
            text = "Добавить правило",
            icon = Icons.Rounded.Add,
            modifier = Modifier.fillMaxWidth(),
            height = 46.dp,
            onClick = { showDialog = true },
        )
    }
    if (showDialog) {
        var draft by remember { mutableStateOf("") }
        var action by remember { mutableStateOf(RouteAction.PROXY) }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Новое правило") },
            text = {
                Column {
                    Text(
                        "Домен, IP/CIDR или порт. Домен вида example.com действует и на поддомены.",
                        style = Artisha.type.bodySmall.copy(fontSize = 12.sp),
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it; error = null },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Домен, IP/CIDR или порт") },
                        placeholder = { Text("example.com · 203.0.113.0/24 · 443") },
                        isError = error != null,
                        supportingText = error?.let { message -> { Text(message, color = colors.danger) } },
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RouteAction.entries.forEach { item ->
                            DnsChip(text = item.title, selected = action == item, onClick = { action = item })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val value = draft.trim()
                    if (!ConfigBuilder.isValidRouteRule(value)) {
                        error = "Неверный формат. Примеры: example.com, full:example.com, 203.0.113.0/24, 443."
                    } else {
                        onAdd(value.lowercase(), action)
                        showDialog = false
                    }
                }) { Text("Добавить") }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Отмена") } },
        )
    }
}

private enum class ProtectionScenario(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val routingMode: RoutingMode,
    val bypassRu: Boolean,
    val blockAds: Boolean,
) {
    FAST("Быстрый старт", "РФ — напрямую, без фильтрации", Icons.Rounded.Bolt, RoutingMode.SMART, true, false),
    CLEAN("Чистый веб", "Умный маршрут + защита от рекламы", Icons.Rounded.Shield, RoutingMode.SMART, true, true),
    PRIVATE("Максимум приватности", "Весь трафик через VPS + блокировка рекламы", Icons.Rounded.Lock, RoutingMode.GLOBAL, true, true),
}

@Composable
private fun ScenarioCard(
    scenario: ProtectionScenario,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = Artisha.colors
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .width(164.dp)
            .clip(shape)
            .background(if (selected) colors.accentSoft else colors.surface)
            .border(1.dp, if (selected) colors.accent.copy(alpha = 0.72f) else colors.outlineSoft, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (selected) colors.accent.copy(alpha = 0.20f) else colors.surfaceHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    scenario.icon,
                    contentDescription = null,
                    tint = if (selected) colors.accentSecondary else colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            SelectDot(selected = selected, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.height(11.dp))
        Text(scenario.title, style = Artisha.type.cardTitle.copy(fontSize = 15.sp), color = colors.textPrimary, maxLines = 1)
        Spacer(Modifier.height(3.dp))
        Text(
            scenario.subtitle,
            style = Artisha.type.caption.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
            color = colors.textSecondary,
            minLines = 2,
            maxLines = 2,
        )
    }
}

@Composable
private fun ModeCard(
    selected: Boolean,
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
) {
    val colors = Artisha.colors
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) colors.surfaceElevated else colors.surface)
            .border(1.dp, if (selected) accent.copy(alpha = 0.60f) else colors.outlineSoft, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Artisha.type.cardTitle, color = colors.textPrimary)
            Spacer(Modifier.height(3.dp))
            Text(subtitle, style = Artisha.type.bodySmall.copy(fontSize = 12.sp), color = colors.textSecondary)
        }
        Spacer(Modifier.width(10.dp))
        SelectDot(selected = selected)
    }
}

fun splitSummary(settings: AppSettings): String {
    val count = settings.splitPackages.size
    return when (settings.splitMode) {
        SplitMode.OFF -> "Выкл."
        SplitMode.EXCLUDE -> if (count == 0) "Не выбрано" else "Исключено: $count"
        SplitMode.INCLUDE -> if (count == 0) "Не выбрано" else "Выбрано: $count"
    }
}
