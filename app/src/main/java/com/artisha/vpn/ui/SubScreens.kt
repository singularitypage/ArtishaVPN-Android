package com.artisha.vpn.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import com.artisha.vpn.BuildConfig
import com.artisha.vpn.rust.RustCore
import com.artisha.vpn.core.AppSettings
import com.artisha.vpn.core.appPresets
import com.artisha.vpn.core.LogLine
import com.artisha.vpn.core.SplitMode
import com.artisha.vpn.ui.theme.Artisha
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class InstalledApp(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap? = null,
)

data class IpCheckState(
    val loading: Boolean = false,
    val ip: String? = null,
    val error: String? = null,
)

fun loadInstalledApps(context: Context): List<InstalledApp> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .map { it.activityInfo.packageName to it }
        .distinctBy { it.first }
        .filter { it.first != context.packageName && it.first != "com.artisha.vpn" && it.first != "com.artisha.vpn.debug" }
        .map { (packageName, info) ->
            val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(packageName)
            val icon = runCatching { info.loadIcon(pm).toBitmap(96, 96).asImageBitmap() }.getOrNull()
            InstalledApp(packageName, label, icon)
        }
        .sortedBy { it.label.lowercase(Locale.getDefault()) }
}

@Composable
fun LogsScreen(
    logs: List<LogLine>,
    onBack: () -> Unit,
    onClear: () -> Unit,
    onCopy: () -> Unit,
    onSend: () -> Unit = {},
    sending: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = Artisha.colors
    Column(modifier.fillMaxSize().background(colors.background).statusBarsPadding().navigationBarsPadding()) {
        TopBarBack(title = "Журнал", onBack = onBack) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftIconButton(
                    icon = Icons.Rounded.ContentCopy,
                    contentDescription = "Скопировать журнал",
                    onClick = onCopy,
                    enabled = logs.isNotEmpty(),
                )
                SoftIconButton(
                    icon = Icons.Rounded.DeleteOutline,
                    contentDescription = "Очистить журнал",
                    onClick = onClear,
                    enabled = logs.isNotEmpty(),
                )
            }
        }
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            PrimaryButton(
                text = if (sending) "Отправляю журнал…" else "Отправить лог разработчику",
                onClick = onSend,
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Rounded.CloudUpload,
                enabled = !sending,
                height = 46.dp,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                "Лог-файл за последние 3 дня · секреты замаскированы. Отправляется только по вашему нажатию.",
                style = Artisha.type.bodySmall.copy(fontSize = 11.5.sp),
                color = colors.textTertiary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        if (logs.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(21.dp)).background(colors.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.height(16.dp))
                Text("Журнал пока пуст", style = Artisha.type.title.copy(fontSize = 18.sp), color = colors.textPrimary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Здесь появятся события подключения и сообщения ядра sing-box. Секреты и ссылки подписки маскируются. Журнал хранится на устройстве 3 дня.",
                    style = Artisha.type.bodySmall,
                    color = colors.textSecondary,
                )
            }
        } else {
            Text(
                "События VPN и ядра за последние 3 дня. Секреты автоматически маскируются.",
                style = Artisha.type.bodySmall.copy(fontSize = 12.sp),
                color = colors.textTertiary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
            val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(logs.asReversed(), key = { index, line -> "${line.timestamp}-$index-${line.message.hashCode()}" }) { _, line ->
                    val tint = when (line.level) {
                        3 -> colors.danger
                        2 -> colors.warning
                        else -> colors.info
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surface.copy(alpha = 0.65f))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(tint))
                            Spacer(Modifier.width(6.dp))
                            Text(formatter.format(Date(line.timestamp)), style = Artisha.type.caption.copy(fontWeight = FontWeight.Bold), color = colors.textTertiary)
                            Spacer(Modifier.weight(1f))
                            Text(
                                when (line.level) {
                                    3 -> "ОШИБКА"
                                    2 -> "ВНИМАНИЕ"
                                    0 -> "ОТЛАДКА"
                                    else -> "ИНФО"
                                },
                                style = Artisha.type.caption.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                                color = tint,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(line.message, style = Artisha.type.mono.copy(fontSize = 11.5.sp, lineHeight = 17.sp), color = colors.textPrimary)
                    }
                }
            }
        }
    }
}

@Composable
fun SplitTunnelRoute(
    settings: AppSettings,
    connected: Boolean,
    onModeChange: (SplitMode) -> Unit,
    onToggleApp: (String) -> Unit,
    onApplyPreset: (List<String>, Boolean) -> Unit = { _, _ -> },
    onApply: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val apps by produceState<List<InstalledApp>?>(initialValue = null, context) {
        value = withContext(Dispatchers.IO) { runCatching { loadInstalledApps(context) }.getOrDefault(emptyList()) }
    }
    val original = remember { settings.copy() }
    val latest by rememberUpdatedState(settings)
    val close = {
        val changed = latest.splitMode != original.splitMode || latest.splitPackages != original.splitPackages
        onApply(changed)
    }
    SplitTunnelScreen(
        settings = settings,
        apps = apps,
        connected = connected,
        onModeChange = onModeChange,
        onToggleApp = onToggleApp,
        onApplyPreset = onApplyPreset,
        onBack = close,
        onDone = close,
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
    )
    BackHandler(onBack = close)
}

@Composable
fun SplitTunnelScreen(
    settings: AppSettings,
    apps: List<InstalledApp>?,
    connected: Boolean,
    onModeChange: (SplitMode) -> Unit,
    onToggleApp: (String) -> Unit,
    onApplyPreset: (List<String>, Boolean) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Artisha.colors
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(apps, query) {
        val list = apps.orEmpty()
        if (query.isBlank()) list else list.filter {
            it.label.contains(query.trim(), ignoreCase = true) || it.packageName.contains(query.trim(), ignoreCase = true)
        }
    }
    Column(modifier.fillMaxSize().imePadding().background(colors.background)) {
        TopBarBack(title = "Раздельный туннель", onBack = onBack)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
        ) {
            item(key = "intro") {
                Text(
                    "Выберите, какие приложения должны ходить через Artisha Connect, а какие — напрямую.",
                    style = Artisha.type.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            item(key = "modes") {
                ArtishaCard(contentPadding = PaddingValues(vertical = 2.dp)) {
                    SplitModeRow(
                        mode = SplitMode.OFF,
                        selected = settings.splitMode == SplitMode.OFF,
                        icon = Icons.Rounded.Public,
                        title = "Все приложения",
                        subtitle = "VPN используется для всего трафика",
                        onClick = { onModeChange(SplitMode.OFF) },
                    )
                    CardDivider(startPadding = 14.dp)
                    SplitModeRow(
                        mode = SplitMode.EXCLUDE,
                        selected = settings.splitMode == SplitMode.EXCLUDE,
                        icon = Icons.Rounded.Apps,
                        title = "Кроме выбранных",
                        subtitle = "Отмеченные приложения работают напрямую, без VPN",
                        onClick = { onModeChange(SplitMode.EXCLUDE) },
                    )
                    CardDivider(startPadding = 14.dp)
                    SplitModeRow(
                        mode = SplitMode.INCLUDE,
                        selected = settings.splitMode == SplitMode.INCLUDE,
                        icon = Icons.Rounded.FilterAlt,
                        title = "Только выбранные",
                        subtitle = "VPN используется только отмеченными приложениями",
                        onClick = { onModeChange(SplitMode.INCLUDE) },
                    )
                }
            }
            if (settings.splitMode != SplitMode.OFF) {
                item(key = "presets") {
                    val installed = remember(apps) { apps.orEmpty().map { it.packageName }.toSet() }
                    val available = appPresets.mapNotNull { preset ->
                        val targets = preset.packages.filter { it in installed }
                        if (targets.isEmpty()) null else preset to targets
                    }
                    if (available.isNotEmpty()) {
                        Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                            Text("Шаблоны приложений", style = Artisha.type.caption.copy(fontSize = 11.sp), color = colors.textTertiary)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                available.forEach { (preset, targets) ->
                                    val selected = targets.all { it in settings.splitPackages }
                                    PresetChip(
                                        text = preset.title,
                                        selected = selected,
                                        onClick = { onApplyPreset(targets, !selected) },
                                    )
                                }
                            }
                        }
                    }
                }
                item(key = "search") {
                    SearchField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp),
                    )
                }
                if (apps == null) {
                    item(key = "loading") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = colors.accent, strokeWidth = 2.2.dp, trackColor = colors.outlineSoft)
                            Spacer(Modifier.width(10.dp))
                            Text("Загружаем приложения…", style = Artisha.type.bodySmall, color = colors.textSecondary)
                        }
                    }
                } else if (filtered.isEmpty()) {
                    item(key = "no-apps") {
                        Text(
                            if (query.isBlank()) "На устройстве не найдено приложений с интерфейсом" else "Приложения не найдены",
                            style = Artisha.type.bodySmall,
                            color = colors.textSecondary,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 28.dp),
                        )
                    }
                } else {
                    items(filtered, key = { it.packageName }) { app ->
                        AppRow(
                            app = app,
                            selected = app.packageName in settings.splitPackages,
                            onClick = { onToggleApp(app.packageName) },
                        )
                    }
                }
                item(key = "note") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, start = 4.dp, end = 4.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(16.dp))
                        Text(
                            if (connected) "VPN сейчас активен. Нажмите «Готово», чтобы применить правила — туннель переподключится." else "Правила сохранятся и будут действовать при следующем подключении.",
                            style = Artisha.type.bodySmall.copy(fontSize = 12.sp),
                            color = colors.textTertiary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp)) {
            PrimaryButton(
                text = "Готово",
                onClick = onDone,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
            )
        }
    }
}

@Composable
private fun PresetChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = Artisha.colors
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) colors.accent else colors.surfaceHigh)
            .then(if (selected) Modifier else Modifier.border(1.dp, colors.outlineSoft, shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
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
private fun SplitModeRow(
    mode: SplitMode,
    selected: Boolean,
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = Artisha.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(colors.surfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (selected) colors.accent else colors.textSecondary, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Artisha.type.cardTitle.copy(fontSize = 15.sp), color = colors.textPrimary)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = Artisha.type.bodySmall.copy(fontSize = 12.sp), color = colors.textSecondary)
        }
        Spacer(Modifier.width(8.dp))
        SelectDot(selected = selected)
    }
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Artisha.colors
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.outlineSoft, shape)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(9.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text("Поиск приложений", style = Artisha.type.bodyMedium, color = colors.textTertiary)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = Artisha.type.bodyMedium.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "Очистить поиск",
                tint = colors.textTertiary,
                modifier = Modifier.size(18.dp).clip(CircleShape).clickable { onValueChange("") },
            )
        }
    }
}

@Composable
private fun AppRow(app: InstalledApp, selected: Boolean, onClick: () -> Unit) {
    val colors = Artisha.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, style = Artisha.type.cardTitle.copy(fontSize = 15.sp), color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (selected) "Будет учитываться в правиле" else app.packageName,
                style = Artisha.type.caption.copy(fontSize = 10.5.sp),
                color = if (selected) colors.accent else colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (selected) "Выбрано" else "Не выбрано",
            tint = if (selected) colors.accent else colors.outline,
            modifier = Modifier.size(23.dp),
        )
    }
}

@Composable
private fun AppIcon(app: InstalledApp, size: Dp) {
    val colors = Artisha.colors
    val palettes = listOf(
        colors.accent to colors.accentSoft,
        colors.connected to colors.connectedSoft,
        colors.info to colors.infoSoft,
        colors.warning to colors.surfaceHigh,
        colors.accentDeep to colors.accentSoft,
    )
    val pair = palettes[abs(app.packageName.hashCode()) % palettes.size]
    Box(
        modifier = Modifier.size(size).clip(RoundedCornerShape(size * 0.29f)).background(pair.second),
        contentAlignment = Alignment.Center,
    ) {
        if (app.icon != null) {
            Image(
                bitmap = app.icon,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                app.label.trim().take(1).uppercase().ifBlank { "A" },
                style = Artisha.type.title.copy(fontSize = (size.value * 0.40f).sp, fontWeight = FontWeight.ExtraBold),
                color = pair.first,
            )
        }
    }
}

@Composable
fun LicenseScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = Artisha.colors
    val text = remember {
        runCatching {
            context.assets.open("licenses/GPL-3.0.txt").bufferedReader().use { it.readText() }
        }.getOrDefault("Текст лицензии недоступен.")
    }
    Column(modifier.fillMaxSize().background(colors.background).statusBarsPadding().navigationBarsPadding()) {
        TopBarBack(title = "Лицензия", onBack = onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("GNU General Public License v3.0", style = Artisha.type.title.copy(fontSize = 18.sp), color = colors.textPrimary)
            Spacer(Modifier.height(6.dp))
            Text(
                "Ядро sing-box и libbox: © SagerNet contributors. Исходный код: github.com/SagerNet/sing-box, тег v${BuildConfig.SING_BOX_VERSION}.",
                style = Artisha.type.bodySmall,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(14.dp))
            Text(text, style = Artisha.type.mono.copy(fontSize = 10.5.sp, lineHeight = 16.sp), color = colors.textSecondary)
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
fun IpCheckDialog(
    state: IpCheckState,
    connected: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Artisha.colors
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(colors.surfaceElevated)
                .border(1.dp, colors.outlineSoft, RoundedCornerShape(28.dp))
                .padding(22.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(colors.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Public, contentDescription = null, tint = colors.accent, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Проверка IP-адреса", style = Artisha.type.title.copy(fontSize = 19.sp), color = colors.textPrimary)
                    Text("Какой адрес видит интернет", style = Artisha.type.bodySmall.copy(fontSize = 12.sp), color = colors.textSecondary)
                }
            }
            Spacer(Modifier.height(20.dp))
            when {
                state.loading -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = colors.accent, strokeWidth = 2.4.dp, trackColor = colors.outlineSoft)
                        Spacer(Modifier.width(12.dp))
                        Text("Запрашиваем адрес…", style = Artisha.type.bodyMedium, color = colors.textSecondary)
                    }
                }
                state.error != null -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.dangerSoft).padding(13.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
                        Text(state.error, style = Artisha.type.bodySmall, color = colors.danger, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(16.dp))
                    SecondaryButton("Повторить", onRetry, Modifier.fillMaxWidth())
                }
                state.ip != null -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surface).border(1.dp, colors.outlineSoft, RoundedCornerShape(18.dp)).padding(vertical = 18.dp, horizontal = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(state.ip, style = Artisha.type.metric.copy(fontSize = 27.sp, letterSpacing = 0.4.sp), color = colors.textPrimary)
                        Spacer(Modifier.height(10.dp))
                        ArtishaPill(
                            text = if (connected) "VPN активен — запрос идёт через туннель" else "VPN выключен — запрос идёт напрямую",
                            contentColor = if (connected) colors.connected else colors.textSecondary,
                            background = if (connected) colors.connectedSoft else colors.surfaceHigh,
                            leadingDot = if (connected) colors.connected else colors.textTertiary,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Адрес получен от api.ipify.org", style = Artisha.type.caption, color = colors.textTertiary)
                }
            }
            Spacer(Modifier.height(18.dp))
            PrimaryButton(
                text = if (state.loading) "Проверяем…" else "Закрыть",
                onClick = onDismiss,
                enabled = !state.loading,
                modifier = Modifier.fillMaxWidth(),
                height = 48.dp,
            )
        }
    }
}
