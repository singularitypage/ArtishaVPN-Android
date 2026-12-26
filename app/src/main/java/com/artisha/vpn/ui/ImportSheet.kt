package com.artisha.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artisha.vpn.ui.theme.Artisha

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportSheet(
    loading: Boolean,
    error: String?,
    onSubmit: (String, String) -> Unit,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit,
    onPickFile: () -> Unit = {},
    onScanQr: () -> Unit = {},
    embedded: Boolean = false,
) {
    val colors = Artisha.colors
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        disabledTextColor = colors.textSecondary,
        cursorColor = colors.accent,
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.outline,
        disabledBorderColor = colors.outlineSoft,
        focusedContainerColor = colors.surface,
        unfocusedContainerColor = colors.surface,
        disabledContainerColor = colors.surface,
        focusedPlaceholderColor = colors.textTertiary,
        unfocusedPlaceholderColor = colors.textTertiary,
    )

    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 22.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text("Добавить конфиг или подписку", style = Artisha.type.title.copy(fontSize = 21.sp), color = colors.textPrimary)
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "Ссылка на подписку, share-ссылка, JSON или Clash YAML — формат определится сам. Можно вставить, выбрать файл или отсканировать QR-код.",
                        style = Artisha.type.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                Spacer(Modifier.width(8.dp))
                SoftIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Закрыть",
                    onClick = { if (!loading) onDismiss() },
                    tint = colors.textSecondary,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    "Подписка", "VLESS", "VMess", "Trojan", "Shadowsocks", "Hysteria2", "TUIC",
                    "AnyTLS", "WireGuard", "SOCKS / HTTP", "Clash YAML", "sing-box JSON", "Файл", "QR-код",
                ).forEach {
                    ArtishaPill(it, colors.textSecondary, colors.surface)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("ССЫЛКА, ПОДПИСКА ИЛИ КОНФИГ", style = Artisha.type.overline, color = colors.textTertiary)
            Spacer(Modifier.height(7.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { if (!loading) text = it },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                minLines = 4,
                maxLines = 7,
                shape = RoundedCornerShape(18.dp),
                textStyle = Artisha.type.bodyMedium.copy(fontSize = 13.sp, lineHeight = 19.sp),
                placeholder = {
                    Text(
                        "https://vpn.example.org/sub/…\nvless://… · vmess://… · trojan://… · hy2://… · ss://…\nили вставьте sing-box JSON / Clash YAML",
                        style = Artisha.type.bodyMedium.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                        color = colors.textTertiary,
                    )
                },
                colors = fieldColors,
            )
            Spacer(Modifier.height(11.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { if (!loading) name = it.take(42) },
                enabled = !loading,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                textStyle = Artisha.type.bodyMedium,
                placeholder = { Text("Название подписки (необязательно)", style = Artisha.type.bodyMedium, color = colors.textTertiary) },
                colors = fieldColors,
            )
            if (!error.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.dangerSoft)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
                    Text(error, style = Artisha.type.bodySmall, color = colors.danger, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(
                    text = "Вставить",
                    onClick = {
                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                        if (pasted.isEmpty()) {
                            onMessage("Буфер обмена пуст")
                        } else {
                            text = pasted
                            onMessage("Вставлено из буфера")
                        }
                    },
                    icon = Icons.Rounded.ContentPaste,
                    enabled = !loading,
                    modifier = Modifier.weight(1f),
                    height = 50.dp,
                    contentPadding = 6.dp,
                    iconSize = 17.dp,
                    iconSpacing = 4.dp,
                )
                SecondaryButton(
                    text = "Из файла",
                    onClick = onPickFile,
                    icon = Icons.Rounded.FolderOpen,
                    enabled = !loading,
                    modifier = Modifier.weight(1f),
                    height = 50.dp,
                    contentPadding = 6.dp,
                    iconSize = 17.dp,
                    iconSpacing = 4.dp,
                )
                SecondaryButton(
                    text = "QR-код",
                    onClick = onScanQr,
                    icon = Icons.Rounded.QrCodeScanner,
                    enabled = !loading,
                    modifier = Modifier.weight(1f),
                    height = 50.dp,
                    contentPadding = 6.dp,
                    iconSize = 17.dp,
                    iconSpacing = 4.dp,
                )
            }
            Spacer(Modifier.height(10.dp))
            PrimaryButton(
                text = if (loading) "Добавляем…" else "Добавить",
                onClick = { onSubmit(text.trim(), name.trim()) },
                icon = if (loading) null else Icons.Rounded.Add,
                enabled = !loading && text.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                height = 54.dp,
            )
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(14.dp))
                Text(
                    "Ссылки, файлы и QR-коды содержат секреты и сохраняются только на этом устройстве. Подписки загружаются только по HTTPS, share-ссылки, файлы и QR обрабатываются локально; камера используется только для распознавания кода.",
                    style = Artisha.type.bodySmall.copy(fontSize = 11.5.sp),
                    color = colors.textTertiary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (embedded) {
        content()
    } else {
        ModalBottomSheet(
            onDismissRequest = { if (!loading) onDismiss() },
            sheetState = sheetState,
            containerColor = colors.surfaceElevated,
            contentColor = colors.textPrimary,
            tonalElevation = 0.dp,
            scrimColor = colors.scrim,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = {
                Box(
                    Modifier
                        .padding(top = 11.dp, bottom = 4.dp)
                        .size(width = 38.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(colors.outline),
                )
            },
        ) {
            content()
        }
    }
}
