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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artisha.vpn.BuildConfig
import com.artisha.vpn.core.formatBytes
import com.artisha.vpn.updates.UpdatePhase
import com.artisha.vpn.updates.UpdateUiState
import com.artisha.vpn.updates.RollbackPhase
import com.artisha.vpn.updates.RollbackRelease
import com.artisha.vpn.updates.RollbackUiState
import com.artisha.vpn.updates.rollbackDateLabel
import com.artisha.vpn.ui.theme.Artisha
import kotlin.math.roundToInt

internal fun updatePercent(state: UpdateUiState): Int =
    (state.progress * 100f).roundToInt().coerceIn(0, 100)

internal fun updateRowSummary(state: UpdateUiState, currentVersionName: String): String = when (state.phase) {
    UpdatePhase.IDLE -> "Проверить наличие обновления"
    UpdatePhase.CHECKING -> "Проверяем…"
    UpdatePhase.UP_TO_DATE -> "$currentVersionName · последняя версия"
    UpdatePhase.AVAILABLE -> "Доступна ${state.manifest?.versionName ?: "новая"}${state.apk?.sizeBytes?.let { " · ${formatBytes(it)}" } ?: ""}"
    UpdatePhase.DOWNLOADING -> "Загрузка ${state.manifest?.versionName ?: "обновления"} · ${updatePercent(state)}%"
    UpdatePhase.READY_TO_INSTALL -> "${state.manifest?.versionName ?: "Обновление"} готова к установке"
    UpdatePhase.ERROR -> when {
        state.canRetryDownload -> "Загрузка прервана · повторить"
        state.manifest?.isNewerThan(BuildConfig.VERSION_CODE) == true -> "Обновление ${state.manifest.versionName} · повторить"
        else -> "Ошибка проверки · повторить"
    }
}

internal fun updateRowAction(state: UpdateUiState): String = when (state.phase) {
    UpdatePhase.IDLE, UpdatePhase.UP_TO_DATE -> "Проверить"
    UpdatePhase.CHECKING -> "…"
    UpdatePhase.AVAILABLE -> "Открыть"
    UpdatePhase.DOWNLOADING -> "Открыть"
    UpdatePhase.READY_TO_INSTALL -> "Установить"
    UpdatePhase.ERROR -> "Повторить"
}

internal fun updateRowIcon(state: UpdateUiState): ImageVector = when (state.phase) {
    UpdatePhase.READY_TO_INSTALL -> Icons.Rounded.SystemUpdate
    UpdatePhase.DOWNLOADING -> Icons.Rounded.CloudDownload
    UpdatePhase.AVAILABLE -> Icons.Rounded.NewReleases
    UpdatePhase.ERROR -> Icons.Rounded.ErrorOutline
    UpdatePhase.UP_TO_DATE -> Icons.Rounded.CheckCircle
    UpdatePhase.IDLE, UpdatePhase.CHECKING -> Icons.Rounded.SystemUpdate
}

@Composable
fun UpdateBanner(
    state: UpdateUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Artisha.colors
    val manifest = state.manifest ?: return
    val newVersion = manifest.versionName
    val shape = RoundedCornerShape(20.dp)
    val accent: Color
    val icon: ImageVector
    val title: String
    val subtitle: String
    val action: String
    when (state.phase) {
        UpdatePhase.DOWNLOADING -> {
            accent = colors.accentSecondary
            icon = Icons.Rounded.CloudDownload
            title = "Загружаем обновление $newVersion"
            subtitle = "${formatBytes(state.downloadedBytes)} из ${formatBytes(state.totalBytes)}"
            action = "${updatePercent(state)}%"
        }
        UpdatePhase.READY_TO_INSTALL -> {
            accent = colors.connected
            icon = Icons.Rounded.SystemUpdate
            title = "Обновление $newVersion готово"
            subtitle = "Нажмите, чтобы открыть установщик Android"
            action = "Установить"
        }
        UpdatePhase.ERROR -> {
            accent = colors.warning
            icon = Icons.Rounded.ErrorOutline
            title = "Загрузка не завершена"
            subtitle = state.error ?: "Нажмите, чтобы повторить"
            action = "Повторить"
        }
        else -> {
            accent = colors.accentSecondary
            icon = Icons.Rounded.NewReleases
            title = "Доступно обновление, версия клиента $newVersion"
            subtitle = "${formatBytes(state.apk?.sizeBytes ?: 0L)} · что нового — внутри"
            action = "Открыть"
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.11f), colors.surface)))
            .border(1.dp, accent.copy(alpha = 0.26f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = Artisha.type.cardTitle.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = colors.textPrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            if (state.phase == UpdatePhase.DOWNLOADING) {
                UpdateProgressBar(state.progress)
                Spacer(Modifier.height(5.dp))
            }
            Text(
                subtitle,
                style = Artisha.type.bodySmall.copy(fontSize = 11.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            action,
            style = Artisha.type.caption.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp),
            color = accent,
            maxLines = 1,
        )
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = accent.copy(alpha = 0.8f),
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun UpdateProgressBar(progress: Float, modifier: Modifier = Modifier) {
    val colors = Artisha.colors
    val shape = RoundedCornerShape(100.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(shape)
            .background(colors.surfaceHigh),
    ) {
        if (progress > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(shape)
                    .background(Brush.horizontalGradient(listOf(colors.accentSecondary, colors.accent))),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSheet(
    state: UpdateUiState,
    currentVersionName: String,
    onDismiss: () -> Unit,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    rollbackState: RollbackUiState = RollbackUiState(),
    onLoadRollbacks: () -> Unit = {},
    onRollbackDownload: (Int) -> Unit = {},
    onRollbackInstall: () -> Unit = {},
    embedded: Boolean = false,
    initialRollbacksExpanded: Boolean = false,
) {
    val colors = Artisha.colors
    var rollbacksExpanded by rememberSaveable { mutableStateOf(initialRollbacksExpanded) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val offeredVersion = state.manifest?.versionName
    val subtitle = when (state.phase) {
        UpdatePhase.AVAILABLE, UpdatePhase.DOWNLOADING, UpdatePhase.READY_TO_INSTALL ->
            if (offeredVersion != null) "GitHub Releases · обновление по воздуху" else "GitHub Releases"
        else -> "$currentVersionName · GitHub Releases"
    }
    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Обновление Artisha Connect",
                        style = Artisha.type.title.copy(fontSize = 20.sp),
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(subtitle, style = Artisha.type.bodySmall.copy(fontSize = 12.sp), color = colors.textSecondary)
                }
                Spacer(Modifier.width(8.dp))
                SoftIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Закрыть",
                    onClick = onDismiss,
                    tint = colors.textSecondary,
                    size = 38.dp,
                )
            }
            Spacer(Modifier.height(12.dp))
            when (state.phase) {
                UpdatePhase.IDLE, UpdatePhase.CHECKING, UpdatePhase.UP_TO_DATE, UpdatePhase.ERROR ->
                    UpdateIdleContent(state, currentVersionName, onCheck, onDownload)
                UpdatePhase.AVAILABLE, UpdatePhase.DOWNLOADING, UpdatePhase.READY_TO_INSTALL ->
                    UpdateOfferContent(state, currentVersionName, onDownload, onInstall, onDismiss)
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    "HTTPS · SHA-256 · подпись APK · GitHub Releases",
                    style = Artisha.type.bodySmall.copy(fontSize = 10.sp, lineHeight = 14.sp),
                    color = colors.textTertiary,
                )
            }
            Spacer(Modifier.height(10.dp))
            RollbackSection(
                state = rollbackState,
                currentVersionCode = BuildConfig.VERSION_CODE,
                expanded = rollbacksExpanded,
                onToggle = {
                    val opening = !rollbacksExpanded
                    rollbacksExpanded = opening
                    if (opening && rollbackState.phase == RollbackPhase.IDLE) onLoadRollbacks()
                },
                onRetryList = onLoadRollbacks,
                onDownload = onRollbackDownload,
                onInstall = onRollbackInstall,
            )
        }
    }
    if (embedded) {
        content()
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = colors.surfaceElevated,
            contentColor = colors.textPrimary,
            tonalElevation = 0.dp,
            scrimColor = colors.scrim,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            dragHandle = {
                Box(
                    Modifier
                        .padding(top = 8.dp, bottom = 2.dp)
                        .size(width = 34.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(colors.outline),
                )
            },
        ) {
            content()
        }
    }
}

@Composable
private fun UpdateIdleContent(
    state: UpdateUiState,
    currentVersionName: String,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
) {
    val colors = Artisha.colors
    val failed = state.phase == UpdatePhase.ERROR
    val tint = when (state.phase) {
        UpdatePhase.UP_TO_DATE -> colors.connected
        UpdatePhase.ERROR -> colors.warning
        else -> colors.accentSecondary
    }
    val title = when (state.phase) {
        UpdatePhase.IDLE -> "Проверить обновления"
        UpdatePhase.CHECKING -> "Проверяем…"
        UpdatePhase.UP_TO_DATE -> "У вас последняя версия"
        UpdatePhase.ERROR -> if (state.canRetryDownload) "Не удалось скачать" else "Не удалось проверить"
        else -> ""
    }
    val description = when (state.phase) {
        UpdatePhase.IDLE -> "Сверим установленную версию с подписанным релизом на GitHub."
        UpdatePhase.CHECKING -> "Соединяемся с GitHub…"
        UpdatePhase.UP_TO_DATE -> "Версия $currentVersionName актуальна. Сообщим, когда выйдет следующая."
        UpdatePhase.ERROR -> state.error ?: "Попробуйте ещё раз."
        else -> ""
    }
    ArtishaCard(
        modifier = Modifier.fillMaxWidth(),
        background = colors.surface,
        borderColor = if (failed) colors.warning.copy(alpha = 0.28f) else colors.outlineSoft,
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(15.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(tint.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center,
            ) {
                when (state.phase) {
                    UpdatePhase.CHECKING -> CircularProgressIndicator(
                        color = tint,
                        strokeWidth = 2.2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                    UpdatePhase.UP_TO_DATE -> Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                    UpdatePhase.ERROR -> Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                    else -> Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                }
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = Artisha.type.title.copy(fontSize = 18.sp, lineHeight = 23.sp), color = colors.textPrimary)
                Spacer(Modifier.height(2.dp))
                Text(
                    description,
                    style = Artisha.type.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                    color = colors.textSecondary,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    when (state.phase) {
        UpdatePhase.IDLE -> PrimaryButton(
            text = "Проверить обновления",
            onClick = onCheck,
            icon = Icons.Rounded.Refresh,
            modifier = Modifier.fillMaxWidth(),
            height = 48.dp,
        )
        UpdatePhase.CHECKING -> PrimaryButton(
            text = "Проверяем…",
            onClick = {},
            enabled = false,
            modifier = Modifier.fillMaxWidth(),
            height = 48.dp,
        )
        UpdatePhase.UP_TO_DATE -> SecondaryButton(
            text = "Проверить ещё раз",
            onClick = onCheck,
            icon = Icons.Rounded.Refresh,
            modifier = Modifier.fillMaxWidth(),
            height = 46.dp,
        )
        UpdatePhase.ERROR -> PrimaryButton(
            text = if (state.canRetryDownload) "Повторить загрузку" else "Проверить ещё раз",
            onClick = if (state.canRetryDownload) onDownload else onCheck,
            icon = Icons.Rounded.Refresh,
            modifier = Modifier.fillMaxWidth(),
            height = 48.dp,
        )
        else -> Unit
    }
}

@Composable
private fun UpdateOfferContent(
    state: UpdateUiState,
    currentVersionName: String,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Artisha.colors
    val manifest = state.manifest ?: return
    val apk = state.apk
    val shape = RoundedCornerShape(22.dp)
    val downloading = state.phase == UpdatePhase.DOWNLOADING
    val ready = state.phase == UpdatePhase.READY_TO_INSTALL
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(colors.accentSoft, colors.surface)))
            .border(1.dp, colors.accent.copy(alpha = 0.30f), shape),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Brush.linearGradient(listOf(colors.accentSecondary, colors.accent, colors.accentDeep))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.RocketLaunch, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "ДОСТУПНО ОБНОВЛЕНИЕ",
                        style = Artisha.type.overline.copy(fontSize = 9.sp, letterSpacing = 1.0.sp, lineHeight = 12.sp),
                        color = colors.accentSecondary,
                    )
                    Text(
                        "Artisha Connect ${manifest.versionName}",
                        style = Artisha.type.title.copy(fontSize = 20.sp, lineHeight = 25.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "У вас $currentVersionName  →  новая ${manifest.versionName}",
                        style = Artisha.type.bodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                        color = colors.textSecondary,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "ЧТО НОВОГО",
                style = Artisha.type.overline.copy(fontSize = 9.sp, letterSpacing = 1.0.sp, lineHeight = 12.sp),
                color = colors.textTertiary,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                manifest.notes?.takeIf { it.isNotBlank() } ?: "Улучшения стабильности и исправления ошибок.",
                style = Artisha.type.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(9.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val size = apk?.sizeBytes ?: state.totalBytes.takeIf { it > 0L }
                if (size != null) {
                    ArtishaPill(formatBytes(size), colors.textSecondary, colors.surfaceHigh)
                }
                if (!apk?.abi.isNullOrBlank()) {
                    Text(
                        apk?.abi ?: "",
                        style = Artisha.type.caption.copy(fontSize = 10.5.sp),
                        color = colors.textTertiary,
                        maxLines = 1,
                    )
                }
            }
            if (downloading) {
                Spacer(Modifier.height(11.dp))
                UpdateProgressBar(state.progress)
                Spacer(Modifier.height(5.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Загрузка…",
                        style = Artisha.type.caption.copy(fontWeight = FontWeight.Bold, fontSize = 11.5.sp),
                        color = colors.accentSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${updatePercent(state)}% · ${formatBytes(state.downloadedBytes)} из ${formatBytes(state.totalBytes)}",
                        style = Artisha.type.caption.copy(fontSize = 11.sp),
                        color = colors.textTertiary,
                    )
                }
            }
            if (ready) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.connectedSoft)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Verified, contentDescription = null, tint = colors.connected, modifier = Modifier.size(15.dp))
                    Text(
                        "SHA-256 и подпись APK проверены",
                        style = Artisha.type.caption.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp),
                        color = colors.connected,
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    when {
        downloading -> {
            PrimaryButton(
                text = "Загружаем… ${updatePercent(state)}%",
                onClick = {},
                enabled = false,
                modifier = Modifier.fillMaxWidth(),
                height = 48.dp,
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                text = "Свернуть",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                height = 44.dp,
            )
            Spacer(Modifier.height(7.dp))
            Text(
                "Загрузка продолжится в фоне.",
                style = Artisha.type.bodySmall.copy(fontSize = 11.5.sp),
                color = colors.textSecondary,
            )
        }
        ready -> {
            PrimaryButton(
                text = "Установить",
                onClick = onInstall,
                icon = Icons.Rounded.SystemUpdate,
                modifier = Modifier.fillMaxWidth(),
                height = 50.dp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Android запросит подтверждение. Данные и подписка сохранятся.",
                style = Artisha.type.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 16.sp),
                color = colors.textSecondary,
            )
        }
        else -> {
            PrimaryButton(
                text = "Скачать и установить",
                onClick = onDownload,
                icon = Icons.Rounded.Download,
                modifier = Modifier.fillMaxWidth(),
                height = 50.dp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "После загрузки нажмите «Установить» — Android запросит подтверждение.",
                style = Artisha.type.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 16.sp),
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun RollbackSection(
    state: RollbackUiState,
    currentVersionCode: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    onRetryList: () -> Unit,
    onDownload: (Int) -> Unit,
    onInstall: () -> Unit,
) {
    val colors = Artisha.colors
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onToggle)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(colors.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = colors.accentSecondary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Откат версий по OTA", style = Artisha.type.cardTitle.copy(fontSize = 14.sp), color = colors.textPrimary)
                Spacer(Modifier.height(2.dp))
                Text(
                    "Только версии с поддержкой OTA · начиная с 1.3.0",
                    style = Artisha.type.bodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                    color = colors.textSecondary,
                )
            }
            Icon(
                if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Свернуть список версий" else "Развернуть список версий",
                tint = colors.textSecondary,
                modifier = Modifier.size(23.dp),
            )
        }
        if (!expanded) return@Column

        Spacer(Modifier.height(4.dp))
        when (state.phase) {
            RollbackPhase.IDLE, RollbackPhase.LOADING -> Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = colors.accentSecondary,
                    strokeWidth = 2.dp,
                )
                Text("Загружаем список версий с OTA…", style = Artisha.type.bodySmall.copy(fontSize = 12.5.sp), color = colors.textSecondary)
            }

            else -> {
                if (state.releases.isEmpty()) {
                    Text(
                        state.error ?: "Версий с поддержкой OTA пока нет",
                        style = Artisha.type.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                        color = if (state.phase == RollbackPhase.ERROR) colors.danger else colors.textSecondary,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    )
                    SecondaryButton("Повторить", onRetryList, Modifier.fillMaxWidth(), height = 42.dp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.releases.forEach { release ->
                            RollbackReleaseRow(
                                release = release,
                                currentVersionCode = currentVersionCode,
                                state = state,
                                onDownload = onDownload,
                            )
                        }
                    }
                    val selected = state.selected
                    if (state.phase == RollbackPhase.ERROR && state.error != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            state.error,
                            style = Artisha.type.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 16.sp),
                            color = colors.danger,
                        )
                        if (selected != null && selected.versionCode < currentVersionCode) {
                            Spacer(Modifier.height(6.dp))
                            SecondaryButton(
                                "Повторить загрузку ${selected.versionName}",
                                { onDownload(selected.versionCode) },
                                Modifier.fillMaxWidth(),
                                height = 42.dp,
                            )
                        }
                    }
                    if (selected != null && selected.versionCode < currentVersionCode) {
                        when (state.phase) {
                            RollbackPhase.DOWNLOADING -> {
                                Spacer(Modifier.height(10.dp))
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "Загрузка ${selected.versionName} · ${(state.progress * 100f).roundToInt().coerceIn(0, 99)}%",
                                        style = Artisha.type.bodySmall.copy(fontSize = 12.sp),
                                        color = colors.textSecondary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        "${formatBytes(state.downloadedBytes)} из ${formatBytes(state.totalBytes)}",
                                        style = Artisha.type.caption.copy(fontSize = 10.5.sp),
                                        color = colors.textTertiary,
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                UpdateProgressBar(state.progress)
                            }
                            RollbackPhase.READY_TO_INSTALL -> {
                                Spacer(Modifier.height(10.dp))
                                PrimaryButton(
                                    text = "Установить ${selected.versionName}",
                                    onClick = onInstall,
                                    icon = Icons.Rounded.Download,
                                    modifier = Modifier.fillMaxWidth(),
                                    height = 46.dp,
                                )
                            }
                            else -> Unit
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Откат — это установка более старой версии. Android может запретить её поверх новой без удаления приложения; тогда понадобится удалить Artisha Connect (данные будут потеряны) и установить APK выбранной версии с GitHub Releases вручную. Перед откатом сохраните нужные подписки.",
                        style = Artisha.type.bodySmall.copy(fontSize = 10.5.sp, lineHeight = 15.sp),
                        color = colors.textTertiary,
                    )
                }
            }
        }
    }
}

@Composable
private fun RollbackReleaseRow(
    release: RollbackRelease,
    currentVersionCode: Int,
    state: RollbackUiState,
    onDownload: (Int) -> Unit,
) {
    val colors = Artisha.colors
    val older = release.versionCode < currentVersionCode
    val selected = state.selectedVersionCode == release.versionCode
    val busy = state.phase == RollbackPhase.DOWNLOADING
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) colors.accent.copy(alpha = 0.10f) else colors.surface)
            .border(1.dp, if (selected) colors.accent.copy(alpha = 0.30f) else colors.outlineSoft, shape)
            .clickable(enabled = older && !busy) { onDownload(release.versionCode) }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "Версия ${release.versionName}",
                style = Artisha.type.cardTitle.copy(fontSize = 13.sp),
                color = if (older) colors.textPrimary else colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                buildString {
                    if (release.prerelease) append("EXP · ")
                    append(rollbackDateLabel(release.publishedAt))
                    append(" · код ")
                    append(release.versionCode)
                    release.apk?.sizeBytes?.let { append(" · "); append(formatBytes(it)) }
                },
                style = Artisha.type.bodySmall.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                color = colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        when {
            release.versionCode == currentVersionCode -> Text(
                "установлена",
                style = Artisha.type.caption.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                color = colors.connected,
            )
            release.versionCode > currentVersionCode -> Text(
                "новее",
                style = Artisha.type.caption.copy(fontSize = 10.5.sp),
                color = colors.textTertiary,
            )
            selected && busy -> Text(
                "${(state.progress * 100f).roundToInt().coerceIn(0, 99)}%",
                style = Artisha.type.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                color = colors.accentSecondary,
            )
            selected && state.phase == RollbackPhase.READY_TO_INSTALL -> Text(
                "готово",
                style = Artisha.type.caption.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                color = colors.connected,
            )
            older -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (selected && state.phase == RollbackPhase.ERROR) "повторить" else "скачать",
                    style = Artisha.type.caption.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                    color = colors.accentSecondary,
                )
                Spacer(Modifier.width(3.dp))
                Icon(Icons.Rounded.Download, contentDescription = null, tint = colors.accentSecondary, modifier = Modifier.size(15.dp))
            }
        }
    }
}
