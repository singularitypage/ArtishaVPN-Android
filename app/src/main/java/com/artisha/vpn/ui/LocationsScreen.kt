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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artisha.vpn.core.AppState
import com.artisha.vpn.core.ConnectionPhase
import com.artisha.vpn.core.Profile
import com.artisha.vpn.core.Subscription
import com.artisha.vpn.core.VpnSnapshot
import com.artisha.vpn.core.serverLocation
import com.artisha.vpn.core.formatBytes
import com.artisha.vpn.core.formatUpdatedAt
import com.artisha.vpn.core.formatUpdatedShort
import com.artisha.vpn.ui.theme.Artisha
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LocationsScreen(
    state: AppState,
    vpn: VpnSnapshot,
    onSelectProfile: (Profile) -> Unit,
    onRefreshSubscription: (String) -> Unit,
    onOpenImport: () -> Unit,
    onRemoveSubscription: (Subscription) -> Unit = {},
    modifier: Modifier = Modifier,
    refreshingSubscriptionId: String? = null,
    refreshError: String? = null,
) {
    val colors = Artisha.colors
    val allProfiles = state.profiles
    val categories = remember(allProfiles) {
        val order = listOf("Все", "Reality", "QUIC", "TLS", "Другие")
        order.filter { category -> category == "Все" || allProfiles.any { it.filterCategory == category } }
    }
    var selectedFilter by rememberSaveable { mutableStateOf("Все") }
    val activeFilter = if (selectedFilter in categories) selectedFilter else "Все"

    val groups = state.subscriptions.map { subscription ->
        subscription to subscription.profiles.filter { activeFilter == "Все" || it.filterCategory == activeFilter }
    }.filter { it.second.isNotEmpty() }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "header") {
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Локации", style = Artisha.type.headline, color = colors.textPrimary)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        if (allProfiles.isEmpty()) "Здесь появятся ваши серверы" else "Все серверы и профили",
                        style = Artisha.type.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                if (allProfiles.isNotEmpty()) {
                    ArtishaPill(
                        text = "${allProfiles.size} ${profileWord(allProfiles.size)}",
                        contentColor = colors.textSecondary,
                        background = colors.surface,
                    )
                }
            }
        }

        if (allProfiles.isEmpty()) {
            item(key = "empty") {
                LocationsEmptyCard(onOpenImport = onOpenImport)
            }
        } else {
            item(key = "filters") {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (category in categories) {
                        val selected = category == activeFilter
                        val count = if (category == "Все") allProfiles.size else allProfiles.count { it.filterCategory == category }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .background(if (selected) colors.accent else colors.surface)
                                .border(1.dp, if (selected) colors.accent else colors.outlineSoft, RoundedCornerShape(100.dp))
                                .clickable { selectedFilter = category }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                category,
                                style = Artisha.type.label.copy(fontSize = 12.5.sp),
                                color = if (selected) colors.onAccent else colors.textSecondary,
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                count.toString(),
                                style = Artisha.type.caption.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) colors.onAccent.copy(alpha = 0.76f) else colors.textTertiary,
                            )
                        }
                    }
                }
            }
            if (!refreshError.isNullOrBlank()) {
                item(key = "refresh-error") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.dangerSoft)
                            .border(1.dp, colors.danger.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 13.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
                        Text(refreshError, style = Artisha.type.bodySmall, color = colors.danger, modifier = Modifier.weight(1f))
                    }
                }
            }

            for ((subscription, profiles) in groups) {
                val isCurrentSubscription = state.selectedSubscription?.id == subscription.id
                item(key = "sub-${subscription.id}") {
                    SubscriptionHeader(
                        subscription = subscription,
                        isCurrent = isCurrentSubscription,
                        refreshing = refreshingSubscriptionId == subscription.id,
                        onRefresh = { onRefreshSubscription(subscription.id) },
                        onRemove = { onRemoveSubscription(subscription) },
                    )
                }
                if (profiles.isEmpty()) {
                    item(key = "empty-${subscription.id}") {
                        ArtishaCard(modifier = Modifier.fillMaxWidth()) {
                            Text("В этой категории нет профилей", style = Artisha.type.bodySmall, color = colors.textSecondary)
                        }
                    }
                } else {
                    items(profiles, key = { it.id }) { profile ->
                        ProfileRow(
                            profile = profile,
                            selected = !state.settings.autoSelectServer && state.settings.selectedProfileId == profile.id,
                            active = vpn.phase == ConnectionPhase.CONNECTED && vpn.activeProfileId == profile.id,
                            delayMs = vpn.latencies[profile.id],
                            showPing = vpn.phase == ConnectionPhase.CONNECTED || vpn.latencies[profile.id] != null,
                            onClick = { onSelectProfile(profile) },
                        )
                    }
                }
            }

            item(key = "add") {
                SecondaryButton(
                    text = "Добавить конфиг или подписку",
                    onClick = onOpenImport,
                    icon = Icons.Rounded.Add,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
            item(key = "hint") {
                Text(
                    "Нажмите на профиль, чтобы выбрать его. Если VPN уже подключён, приложение переподключится автоматически.",
                    style = Artisha.type.bodySmall.copy(fontSize = 12.sp),
                    color = colors.textTertiary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
        }
    }
}

internal fun profileWord(count: Int): String = when {
    count % 10 == 1 && count % 100 != 11 -> "профиль"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "профиля"
    else -> "профилей"
}

@Composable
private fun SubscriptionHeader(
    subscription: Subscription,
    isCurrent: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = Artisha.colors
    ArtishaCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (isCurrent) colors.accent.copy(alpha = 0.30f) else colors.outlineSoft,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ArtishaMark(Modifier.size(40.dp))
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    subscription.title,
                    style = Artisha.type.cardTitle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${subscription.profiles.size} ${profileWord(subscription.profiles.size)} · ${formatUpdatedShort(subscription.updatedAt)}",
                    style = Artisha.type.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                subscriptionQuotaSummary(subscription)?.let { quota ->
                    Spacer(Modifier.height(3.dp))
                    Text(
                        quota,
                        style = Artisha.type.caption.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            if (refreshing) {
                Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = colors.accent,
                        strokeWidth = 2.2.dp,
                        trackColor = colors.outlineSoft,
                    )
                }
            } else {
                if (subscription.url != null) {
                    SoftIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Обновить подписку",
                        onClick = onRefresh,
                        size = 36.dp,
                        tint = colors.textSecondary,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                SoftIconButton(
                    icon = Icons.Rounded.DeleteOutline,
                    contentDescription = "Удалить подписку",
                    onClick = onRemove,
                    size = 36.dp,
                    tint = colors.textTertiary,
                )
            }
        }
    }
}

private fun subscriptionQuotaSummary(subscription: Subscription): String? {
    if (subscription.totalBytes <= 0L && subscription.expiresAt <= 0L) return null
    val parts = ArrayList<String>()
    if (subscription.totalBytes > 0L) {
        val remaining = (subscription.totalBytes - subscription.usedBytes).coerceAtLeast(0L)
        parts.add("Осталось ${formatBytes(remaining)} из ${formatBytes(subscription.totalBytes)}")
    }
    if (subscription.expiresAt > 0L) {
        if (subscription.expiresAt <= System.currentTimeMillis()) {
            parts.add("срок истёк")
        } else {
            parts.add("до ${SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(subscription.expiresAt))}")
        }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

@Composable
private fun ProfileRow(
    profile: Profile,
    selected: Boolean,
    active: Boolean,
    delayMs: Int?,
    showPing: Boolean,
    onClick: () -> Unit,
) {
    val colors = Artisha.colors
    val shape = RoundedCornerShape(22.dp)
    val location = profile.serverLocation
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) colors.surfaceElevated else colors.surface)
            .border(1.dp, if (selected) colors.accent.copy(alpha = 0.65f) else colors.outlineSoft, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ServerIcon(profile = profile, location = location, size = 46.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    profile.name,
                    style = Artisha.type.cardTitle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (location != null) {
                    Spacer(Modifier.width(6.dp))
                    InlineBadge(profile.protocolShort, colors.accent)
                }
                if (active) {
                    Spacer(Modifier.width(7.dp))
                    Box(Modifier.size(7.dp).clip(CircleShape).background(colors.connected))
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                profile.subtitle,
                style = Artisha.type.bodySmall.copy(fontSize = 12.sp),
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
        if (showPing) {
            Spacer(Modifier.width(8.dp))
            PingBadge(delayMs = delayMs, measuring = delayMs == null || delayMs <= 0)
        }
        Spacer(Modifier.width(10.dp))
        SelectDot(selected = selected)
    }
}

@Composable
private fun LocationsEmptyCard(onOpenImport: () -> Unit) {
    val colors = Artisha.colors
    ArtishaCard(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), contentPadding = PaddingValues(22.dp)) {
        Box(
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(17.dp)).background(colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            ArtishaMark(Modifier.size(34.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text("Подключите сервер или подписку", style = Artisha.type.title, color = colors.textPrimary)
        Spacer(Modifier.height(7.dp))
        Text(
            "Вставьте HTTPS-подписку, share-ссылку, JSON или Clash YAML — или выберите файл. Поддерживаются VLESS, VMess, Trojan, Shadowsocks, Hysteria2, TUIC, AnyTLS, SOCKS, HTTP, SSH и WireGuard.",
            style = Artisha.type.bodySmall,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(18.dp))
        PrimaryButton(
            text = "Добавить конфиг или подписку",
            onClick = onOpenImport,
            icon = Icons.Rounded.Add,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
