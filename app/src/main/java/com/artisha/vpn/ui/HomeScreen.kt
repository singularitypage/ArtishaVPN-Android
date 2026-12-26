package com.artisha.vpn.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artisha.vpn.core.AppState
import com.artisha.vpn.core.ConnectionPhase
import com.artisha.vpn.core.Profile
import com.artisha.vpn.core.ServerLocation
import com.artisha.vpn.core.Subscription
import com.artisha.vpn.core.VpnSnapshot
import com.artisha.vpn.core.VpnDetectAlert
import com.artisha.vpn.core.formatTimer
import com.artisha.vpn.core.latencyJitter
import com.artisha.vpn.core.serverLocation
import com.artisha.vpn.updates.UpdateUiState
import com.artisha.vpn.ui.theme.Artisha

@Composable
fun HomeScreen(
    state: AppState,
    vpn: VpnSnapshot,
    elapsedSeconds: Long,
    onPowerClick: () -> Unit,
    onOpenLocations: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenLogs: () -> Unit,
    modifier: Modifier = Modifier,
    animateOrb: Boolean = true,
    updateState: UpdateUiState? = null,
    onOpenUpdates: () -> Unit = {},
    onSelectProfile: (Profile) -> Unit = {},
    onPingClick: () -> Unit = {},
    onSelectAuto: () -> Unit = {},
    detectAlert: VpnDetectAlert? = null,
    detectUsageAccess: Boolean = true,
    detectEnabled: Boolean = false,
    detectPromptDismissed: Boolean = true,
    onDismissDetect: () -> Unit = {},
    onDismissDetectPrompt: () -> Unit = {},
    onOpenUsageAccess: () -> Unit = {},
    subscriptions: List<Subscription> = state.subscriptions,
) {
    val groups = homeSubscriptionGroups(subscriptions, state.profiles)
    val allProfiles = groups.flatMap { it.profiles }
    if (allProfiles.isEmpty()) {
        HomeEmptyState(
            onOpenImport = onOpenImport,
            onOpenLogs = onOpenLogs,
            modifier = modifier,
            updateState = updateState,
            onOpenUpdates = onOpenUpdates,
        )
        return
    }
    val colors = Artisha.colors
    val selected = allProfiles.firstOrNull { it.id == state.settings.selectedProfileId } ?: allProfiles.first()
    val selectedLocation = selected.serverLocation
    val autoSelect = state.settings.autoSelectServer
    val bestLatency = vpn.latencies.values.filter { it > 0 }.minOrNull()
    val connected = vpn.phase == ConnectionPhase.CONNECTED
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BrandLockup(Modifier.weight(1f), showVersion = true)
            SoftIconButton(
                icon = Icons.Rounded.History,
                contentDescription = "Журнал подключений",
                onClick = onOpenLogs,
            )
        }
        Spacer(Modifier.height(12.dp))
        val latency = if (autoSelect) bestLatency else vpn.latencies[selected.id]
        val locationLabel = if (autoSelect) "Авто · лучший сервер" else selectedLocation?.label ?: selected.server
        BentoOverviewGrid(
            phase = vpn.phase,
            latencyMs = latency,
            latencyHistory = vpn.latencyHistory,
            elapsedSeconds = elapsedSeconds,
            locationLabel = locationLabel,
        )
        Spacer(Modifier.height(10.dp))
        if (updateState?.updateOffered == true) {
            UpdateBanner(state = updateState, onClick = onOpenUpdates)
            Spacer(Modifier.height(10.dp))
        }
        if (state.settings.showMemoryUsage) {
            MemoryUsageCard()
            Spacer(Modifier.height(10.dp))
        }
        if (detectAlert != null) {
            VpnDetectBanner(detectAlert, onDismissDetect)
            Spacer(Modifier.height(10.dp))
        } else if (connected && !detectUsageAccess && !detectEnabled && !detectPromptDismissed) {
            VpnDetectPermissionCard(onOpenUsageAccess, onDismissDetectPrompt)
            Spacer(Modifier.height(10.dp))
        }
        HeroConnectionCard(
            phase = vpn.phase,
            error = vpn.error,
            elapsedSeconds = elapsedSeconds,
            downloadBytesPerSec = vpn.downloadBytesPerSec,
            uploadBytesPerSec = vpn.uploadBytesPerSec,
            onPowerClick = onPowerClick,
            animateOrb = animateOrb,
            location = if (autoSelect) null else selectedLocation,
            serverLabel = if (autoSelect) "Авто · лучший сервер" else selected.server,
        )
        Spacer(Modifier.height(14.dp))
        HomeServersSection(
            groups = groups,
            selectedProfile = selected,
            connected = connected,
            latencies = vpn.latencies,
            onSelectProfile = onSelectProfile,
            onAdd = onOpenImport,
            onPing = onPingClick,
            autoSelected = autoSelect,
            onSelectAuto = onSelectAuto,
        )
        Spacer(Modifier.height(14.dp))
        TrafficCard(vpn = vpn, connected = connected, elapsedSeconds = elapsedSeconds)
        Spacer(Modifier.height(24.dp))
    }
}

internal data class HomeSubscriptionGroup(
    val key: String,
    val title: String,
    val profiles: List<Profile>,
)

internal fun homeSubscriptionTitle(subscription: Subscription): String {
    val title = subscription.title.trim()
    return title.ifEmpty {
        if (subscription.isLocal || subscription.url == null) "Локальные профили" else "Подписка"
    }
}

/**
 * Keeps server groups in the same order as [subscriptions]. Legacy callers that only have a flat
 * profile list still get a local group instead of losing the profiles on the home screen.
 */
internal fun homeSubscriptionGroups(
    subscriptions: List<Subscription>,
    fallbackProfiles: List<Profile> = emptyList(),
): List<HomeSubscriptionGroup> {
    if (subscriptions.isEmpty()) {
        return if (fallbackProfiles.isEmpty()) {
            emptyList()
        } else {
            listOf(HomeSubscriptionGroup("local-profiles", "Локальные профили", fallbackProfiles))
        }
    }
    return subscriptions.mapIndexed { index, subscription ->
        HomeSubscriptionGroup(
            key = subscription.id.ifBlank { "untitled-${index + 1}" },
            title = homeSubscriptionTitle(subscription),
            profiles = subscription.profiles,
        )
    }
}

internal fun homeSubscriptionSummary(
    group: HomeSubscriptionGroup,
    selectedProfile: Profile?,
    autoSelected: Boolean,
): String {
    if (group.profiles.isEmpty()) return "Нет профилей"
    if (autoSelected) return "Авто · лучший сервер"
    val ownSelected = selectedProfile?.takeIf { selected -> group.profiles.any { it.id == selected.id } }
    if (ownSelected != null) return "Выбран: ${ownSelected.name.ifBlank { ownSelected.server }}"
    val server = group.profiles.firstNotNullOfOrNull { it.server.takeIf { host -> host.isNotBlank() } }
    return if (server != null) "Сервер: $server" else "Выберите сервер"
}

/**
 * Variant 2 · Modern Minimalism + Fluent Bento: four airy tiles with varied spans. Uses only the
 * original Artisha colour tokens (no new palette).
 */
@Composable
private fun BentoOverviewGrid(
    phase: ConnectionPhase,
    latencyMs: Int?,
    latencyHistory: List<Int> = emptyList(),
    elapsedSeconds: Long,
    locationLabel: String,
) {
    val colors = Artisha.colors
    val jitter = latencyJitter(latencyHistory)
    val statusText = when (phase) {
        ConnectionPhase.CONNECTED -> "ЗАЩИЩЕНО"
        ConnectionPhase.CONNECTING -> "ПОДКЛЮЧЕНИЕ"
        ConnectionPhase.DISCONNECTING -> "ОТКЛЮЧЕНИЕ"
        ConnectionPhase.ERROR -> "ОШИБКА"
        ConnectionPhase.DISCONNECTED -> "ГОТОВО"
    }
    val statusColor = when (phase) {
        ConnectionPhase.CONNECTED -> colors.connected
        ConnectionPhase.CONNECTING, ConnectionPhase.DISCONNECTING -> colors.accentSecondary
        ConnectionPhase.ERROR -> colors.danger
        ConnectionPhase.DISCONNECTED -> colors.textSecondary
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BentoMetricTile(
                modifier = Modifier.weight(1.4f),
                title = "ЗАЩИТА",
                value = statusText,
                subtitle = if (phase == ConnectionPhase.CONNECTED) "трафик шифруется" else "Artisha Connect",
                valueColor = statusColor,
            )
            BentoMetricTile(
                modifier = Modifier.weight(0.6f),
                title = "ПИНГ",
                value = latencyMs?.takeIf { it > 0 }?.let { "$it мс" } ?: "—",
                subtitle = if (latencyMs != null && latencyMs > 0 && jitter != null) "±$jitter мс · " + (if (phase == ConnectionPhase.CONNECTED) "HTTP" else "TCP") else (if (phase == ConnectionPhase.CONNECTED) "HTTP-пинг" else "Прямой TCP-пинг"),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BentoMetricTile(
                modifier = Modifier.weight(0.6f),
                title = "СЕССИЯ",
                value = formatTimer(elapsedSeconds),
                subtitle = "таймер",
            )
            BentoMetricTile(
                modifier = Modifier.weight(1.4f),
                title = "ЛОКАЦИЯ",
                value = locationLabel,
                subtitle = "выбранный маршрут",
                smallValue = true,
            )
        }
    }
}

@Composable
private fun BentoMetricTile(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Artisha.colors.textPrimary,
    smallValue: Boolean = false,
) {
    val colors = Artisha.colors
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .height(94.dp)
            .clip(shape)
            .background(colors.surface.copy(alpha = if (colors.isDark) 0.86f else 0.94f))
            .border(1.dp, colors.outlineSoft, shape)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = Artisha.type.overline, color = colors.accentSecondary)
        Text(
            value,
            style = if (smallValue) Artisha.type.bodyMedium.copy(fontWeight = FontWeight.SemiBold) else Artisha.type.cardTitle.copy(fontWeight = FontWeight.Bold),
            color = valueColor,
            maxLines = if (smallValue) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(subtitle, style = Artisha.type.caption.copy(fontSize = 10.5.sp), color = colors.textTertiary, maxLines = 1)
    }
}

@Composable
private fun LegacyHeroConnectionCard(
    phase: ConnectionPhase,
    error: String?,
    elapsedSeconds: Long,
    onPowerClick: () -> Unit,
    animateOrb: Boolean,
    location: ServerLocation?,
    serverLabel: String,
) {
    val colors = Artisha.colors
    val connected = phase == ConnectionPhase.CONNECTED
    val shape = RoundedCornerShape(32.dp)
    val glow = when (phase) {
        ConnectionPhase.CONNECTED -> colors.accentSecondary
        ConnectionPhase.CONNECTING -> colors.accent
        ConnectionPhase.ERROR -> colors.danger
        else -> colors.accent
    }
    val headline: String
    val subtitle: String
    when (phase) {
        ConnectionPhase.CONNECTED -> {
            headline = "Соединение защищено"
            subtitle = "Трафик зашифрован и идёт через ваш VPS"
        }
        ConnectionPhase.CONNECTING -> {
            headline = "Подключаемся…"
            subtitle = "Устанавливаем защищённый туннель"
        }
        ConnectionPhase.DISCONNECTING -> {
            headline = "Отключаемся…"
            subtitle = "Закрываем защищённое соединение"
        }
        ConnectionPhase.ERROR -> {
            headline = "Не удалось подключиться"
            subtitle = "Проверьте профиль и попробуйте ещё раз"
        }
        ConnectionPhase.DISCONNECTED -> {
            headline = "Готовы подключиться?"
            subtitle = "Одно касание — и трафик под защитой"
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(colors.heroStart, colors.heroEnd)))
            .border(1.dp, if (connected) colors.accent.copy(alpha = 0.38f) else colors.outlineSoft, shape),
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glow.copy(alpha = 0.13f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.38f),
                    radius = size.width * 0.60f,
                ),
                radius = size.width * 0.60f,
                center = Offset(size.width * 0.5f, size.height * 0.38f),
            )
            drawCircle(
                color = colors.outline.copy(alpha = 0.20f),
                radius = size.width * 0.36f,
                center = Offset(size.width * 0.92f, size.height * 0.06f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("СОЕДИНЕНИЕ", style = Artisha.type.overline, color = colors.textTertiary, modifier = Modifier.weight(1f))
                StatusPill(phase)
            }
            Spacer(Modifier.height(2.dp))
            PowerOrb(
                phase = phase,
                onClick = onPowerClick,
                enabled = phase != ConnectionPhase.CONNECTING && phase != ConnectionPhase.DISCONNECTING,
                animate = animateOrb,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                headline,
                style = Artisha.type.headline.copy(fontSize = 25.sp, lineHeight = 30.sp),
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                subtitle,
                style = Artisha.type.bodySmall.copy(fontSize = 13.sp),
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            if (connected) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .background(colors.background.copy(alpha = if (colors.isDark) 0.55f else 0.45f))
                        .border(1.dp, colors.outlineSoft, RoundedCornerShape(100.dp))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = colors.accentSecondary, modifier = Modifier.size(15.dp))
                    Text(formatTimer(elapsedSeconds), style = Artisha.type.timer.copy(fontSize = 14.sp), color = colors.textPrimary)
                    Box(Modifier.size(3.dp).clip(CircleShape).background(colors.textTertiary))
                    if (location != null) {
                        FlagImage(location.countryCode, Modifier.width(19.dp).height(13.dp))
                    }
                    Text(
                        location?.label ?: serverLabel,
                        style = Artisha.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (phase == ConnectionPhase.ERROR && !error.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.dangerSoft)
                        .border(1.dp, colors.danger.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = colors.danger, modifier = Modifier.size(17.dp))
                    Text(
                        error,
                        style = Artisha.type.bodySmall.copy(fontSize = 12.sp),
                        color = colors.danger,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeServersSection(
    groups: List<HomeSubscriptionGroup>,
    selectedProfile: Profile,
    connected: Boolean,
    latencies: Map<String, Int>,
    onSelectProfile: (Profile) -> Unit,
    onAdd: () -> Unit,
    onPing: () -> Unit,
    autoSelected: Boolean,
    onSelectAuto: () -> Unit,
) {
    val colors = Artisha.colors
    val totalProfiles = groups.sumOf { it.profiles.size }
    // Local, saveable UI state: collapsing a group never touches the selected server or settings.
    var collapsedIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "СЕРВЕРЫ ПОДКЛЮЧЕНИЯ · $totalProfiles",
            style = Artisha.type.overline.copy(fontSize = 10.sp, letterSpacing = 0.65.sp),
            color = colors.textTertiary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(100.dp))
                .clickable(onClick = onPing)
                .padding(horizontal = 5.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Speed,
                contentDescription = null,
                tint = colors.accentSecondary,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(2.dp))
            Text(
                "Пинг",
                style = Artisha.type.caption.copy(fontWeight = FontWeight.Bold, fontSize = 10.5.sp),
                color = colors.accentSecondary,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(2.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(100.dp))
                .clickable(onClick = onAdd)
                .padding(horizontal = 5.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Add,
                contentDescription = null,
                tint = colors.accentSecondary,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(2.dp))
            Text(
                "Добавить",
                style = Artisha.type.caption.copy(fontWeight = FontWeight.Bold, fontSize = 10.5.sp),
                color = colors.accentSecondary,
                maxLines = 1,
            )
        }
    }
    Spacer(Modifier.height(7.dp))
    ArtishaCard(contentPadding = PaddingValues(vertical = 5.dp)) {
        val bestLatency = latencies.values.filter { it > 0 }.minOrNull()
        HomeAutoRow(
            selected = autoSelected,
            connected = connected,
            delayMs = bestLatency,
            onClick = onSelectAuto,
        )
        groups.forEach { group ->
            val expanded = group.key !in collapsedIds
            HomeRowDivider()
            HomeSubscriptionHeader(
                group = group,
                selectedProfile = selectedProfile,
                autoSelected = autoSelected,
                expanded = expanded,
                onToggle = {
                    collapsedIds = if (group.key in collapsedIds) {
                        collapsedIds - group.key
                    } else {
                        collapsedIds + group.key
                    }
                },
            )
            if (expanded) {
                if (group.profiles.isEmpty()) {
                    Text(
                        "В этой подписке пока нет профилей",
                        style = Artisha.type.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 16.sp),
                        color = colors.textTertiary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 54.dp, end = 14.dp, top = 2.dp, bottom = 9.dp),
                    )
                } else {
                    group.profiles.forEach { profile ->
                        HomeRowDivider()
                        HomeServerRow(
                            profile = profile,
                            selected = !autoSelected && profile.id == selectedProfile.id,
                            connected = connected,
                            delayMs = latencies[profile.id],
                            onClick = { onSelectProfile(profile) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeRowDivider() {
    val colors = Artisha.colors
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 54.dp, end = 12.dp)
            .height(1.dp)
            .background(colors.outlineSoft.copy(alpha = 0.65f)),
    )
}

@Composable
private fun HomeSubscriptionHeader(
    group: HomeSubscriptionGroup,
    selectedProfile: Profile?,
    autoSelected: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val colors = Artisha.colors
    val shape = RoundedCornerShape(15.dp)
    val containsSelected = !autoSelected && selectedProfile != null &&
        group.profiles.any { it.id == selectedProfile.id }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .clip(shape)
            .background(if (containsSelected) colors.accentSoft.copy(alpha = 0.60f) else Color.Transparent)
            .testTag("home-subscription-${group.key}")
            .clickable(
                onClickLabel = if (expanded) "Свернуть подписку" else "Развернуть подписку",
                onClick = onToggle,
            )
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (containsSelected) colors.accent.copy(alpha = 0.20f) else colors.surfaceHigh)
                .border(
                    1.dp,
                    colors.accent.copy(alpha = if (containsSelected) 0.50f else 0.20f),
                    RoundedCornerShape(12.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (expanded) Icons.Rounded.FolderOpen else Icons.Rounded.Folder,
                contentDescription = null,
                tint = if (containsSelected) colors.accentSecondary else colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    group.title,
                    style = Artisha.type.cardTitle.copy(fontSize = 13.5.sp, lineHeight = 17.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "${group.profiles.size} ${profileWord(group.profiles.size)}",
                    style = Artisha.type.caption.copy(fontSize = 10.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(1.dp))
            Text(
                homeSubscriptionSummary(group, selectedProfile, autoSelected),
                style = Artisha.type.bodySmall.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                color = if (containsSelected) colors.accentSecondary else colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = if (expanded) {
                "Свернуть подписку «${group.title}»"
            } else {
                "Развернуть подписку «${group.title}»"
            },
            tint = colors.textSecondary,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun HomeAutoRow(
    selected: Boolean,
    connected: Boolean,
    delayMs: Int?,
    onClick: () -> Unit,
) {
    val colors = Artisha.colors
    val shape = RoundedCornerShape(15.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .clip(shape)
            .background(if (selected) colors.accentSoft else Color.Transparent)
            .then(if (selected) Modifier.border(1.dp, colors.accent.copy(alpha = 0.42f), shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) colors.accent.copy(alpha = 0.20f) else colors.surfaceHigh)
                .border(1.dp, colors.accent.copy(alpha = if (selected) 0.50f else 0.20f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Bolt, contentDescription = null, tint = colors.accentSecondary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Авто · лучший сервер",
                    style = Artisha.type.cardTitle.copy(fontSize = 13.5.sp, lineHeight = 17.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(5.dp))
                InlineBadge("AUTO", colors.accentSecondary)
            }
            Spacer(Modifier.height(1.dp))
            Text(
                "Выбирает лучший узел автоматически",
                style = Artisha.type.bodySmall.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (connected) {
            Spacer(Modifier.width(5.dp))
            PingBadge(delayMs = delayMs, measuring = delayMs == null || delayMs <= 0)
        }
        Spacer(Modifier.width(6.dp))
        SelectDot(selected = selected)
    }
}

@Composable
private fun HomeServerRow(
    profile: Profile,
    selected: Boolean,
    connected: Boolean,
    delayMs: Int?,
    onClick: () -> Unit,
) {
    val colors = Artisha.colors
    val shape = RoundedCornerShape(15.dp)
    val location = profile.serverLocation
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .clip(shape)
            .background(if (selected) colors.accentSoft else Color.Transparent)
            .then(if (selected) Modifier.border(1.dp, colors.accent.copy(alpha = 0.42f), shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ServerIcon(profile = profile, location = location, size = 38.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    profile.name,
                    style = Artisha.type.cardTitle.copy(fontSize = 13.5.sp, lineHeight = 17.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (location != null) {
                    Spacer(Modifier.width(5.dp))
                    InlineBadge(profile.protocolShort, colors.accent)
                }
            }
            Spacer(Modifier.height(1.dp))
            Text(
                "${profile.server} · ${profile.subtitle}",
                style = Artisha.type.bodySmall.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (connected) {
            Spacer(Modifier.width(5.dp))
            PingBadge(delayMs = delayMs, measuring = delayMs == null || delayMs <= 0)
        }
        Spacer(Modifier.width(6.dp))
        SelectDot(selected = selected)
    }
}

@Composable
private fun HomeEmptyState(
    onOpenImport: () -> Unit,
    onOpenLogs: () -> Unit,
    modifier: Modifier = Modifier,
    updateState: UpdateUiState? = null,
    onOpenUpdates: () -> Unit = {},
) {
    val colors = Artisha.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandLockup(showVersion = true)
            Spacer(Modifier.weight(1f))
            SoftIconButton(Icons.Rounded.History, "Журнал подключений", onOpenLogs)
        }
        if (updateState?.updateOffered == true) {
            Spacer(Modifier.height(14.dp))
            UpdateBanner(state = updateState, onClick = onOpenUpdates)
        }
        Spacer(Modifier.height(44.dp))
        Box(modifier = Modifier.size(104.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(colors.accent.copy(alpha = 0.24f), Color.Transparent),
                        center = center,
                        radius = size.minDimension / 2f,
                    ),
                    radius = size.minDimension / 2f,
                )
                drawCircle(
                    color = colors.accent.copy(alpha = 0.38f),
                    radius = size.minDimension * 0.46f,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2.dp.toPx()),
                )
            }
            ArtishaMark(Modifier.size(64.dp))
        }
        Spacer(Modifier.height(22.dp))
        Text(
            "Ваш сервер.\nВаш VPN.",
            style = Artisha.type.display.copy(fontSize = 38.sp, lineHeight = 43.sp),
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            "Artisha Connect подключает телефон к вашему серверу или подписке. Подписки, share-ссылки и конфиги — в одном месте.",
            style = Artisha.type.body,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(28.dp))
        PrimaryButton(
            text = "Добавить конфиг или подписку",
            onClick = onOpenImport,
            icon = Icons.Rounded.Add,
            modifier = Modifier.fillMaxWidth(),
            height = 56.dp,
        )
        Spacer(Modifier.height(22.dp))
        ArtishaCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            OnboardingRow(number = "01", title = "Ссылка, конфиг или файл", subtitle = "HTTPS-подписка, share-ссылка, JSON, Clash YAML или файл")
            Box(Modifier.fillMaxWidth().padding(start = 39.dp).height(1.dp).background(colors.outlineSoft))
            OnboardingRow(number = "02", title = "Серверы — на главной", subtitle = "Все подключения видны сразу, переключение одним касанием")
            Box(Modifier.fillMaxWidth().padding(start = 39.dp).height(1.dp).background(colors.outlineSoft))
            OnboardingRow(number = "03", title = "Одно касание", subtitle = "Разрешите VPN и подключитесь")
        }
        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(7.dp))
            Text(
                "Данные идут только между вашим устройством и вашим VPS. Ключи хранятся локально.",
                style = Artisha.type.bodySmall.copy(fontSize = 12.sp),
                color = colors.textTertiary,
            )
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun OnboardingRow(number: String, title: String, subtitle: String) {
    val colors = Artisha.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(28.dp).clip(CircleShape).background(colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Text(number, style = Artisha.type.caption.copy(fontWeight = FontWeight.ExtraBold, fontSize = 10.sp), color = colors.accent)
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Artisha.type.cardTitle.copy(fontSize = 15.sp), color = colors.textPrimary)
            Spacer(Modifier.height(1.dp))
            Text(subtitle, style = Artisha.type.bodySmall.copy(fontSize = 12.sp), color = colors.textSecondary)
        }
    }
}


@Composable
private fun VpnDetectBanner(alert: VpnDetectAlert, onDismiss: () -> Unit) {
    val colors = Artisha.colors
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier.fillMaxWidth().clip(shape)
            .background(colors.warning.copy(alpha = 0.12f))
            .border(1.dp, colors.warning.copy(alpha = 0.55f), shape)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = colors.warning, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("VPN-ДЕТЕКТ-ЩИТ · " + alert.appName, style = Artisha.type.caption.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp), color = colors.warning)
            Spacer(Modifier.height(3.dp))
            Text(alert.appName + ": " + alert.evidence + ". Не вводите платёжные и личные данные в этом приложении, пока VPN включён.", style = Artisha.type.bodySmall, color = colors.textPrimary)
        }
        Spacer(Modifier.width(8.dp))
        SoftIconButton(icon = Icons.Rounded.Close, contentDescription = "Скрыть предупреждение", onClick = onDismiss)
    }
}

@Composable
private fun VpnDetectPermissionCard(onEnable: () -> Unit, onDismiss: () -> Unit) {
    val colors = Artisha.colors
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier.fillMaxWidth().clip(shape).background(colors.surface)
            .border(1.dp, colors.outline, shape).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("VPN-ДЕТЕКТ-ЩИТ", modifier = Modifier.weight(1f), style = Artisha.type.caption.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp), color = colors.info)
            SoftIconButton(icon = Icons.Rounded.Close, contentDescription = "Больше не предлагать", onClick = onDismiss)
        }
        Spacer(Modifier.height(3.dp))
        Text("Artisha следит за сетевой активностью российских приложений, когда VPN включён. Сработает только при реальной передаче данных, а не просто при открытии приложения. Нужен доступ к статистике использования.", style = Artisha.type.bodySmall, color = colors.textSecondary)
        Spacer(Modifier.height(10.dp))
        PrimaryButton(text = "Включить VPN-детект-щит", onClick = onEnable, modifier = Modifier.fillMaxWidth(), height = 44.dp)
    }
}
