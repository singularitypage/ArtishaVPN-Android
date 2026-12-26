package com.artisha.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.artisha.vpn.core.SubscriptionRefreshPolicy
import com.artisha.vpn.ui.theme.Artisha

@Composable
fun SubscriptionRefreshIntervalDialog(
    currentMinutes: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit,
) {
    val colors = Artisha.colors
    var text by remember(currentMinutes) { mutableStateOf(currentMinutes.toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    fun save() {
        val minutes = text.toIntOrNull()
        when {
            minutes == null -> error = "Введите целое число минут"
            minutes < SubscriptionRefreshPolicy.MIN_INTERVAL_MINUTES -> error = "Минимум 5 минут"
            minutes > SubscriptionRefreshPolicy.MAX_INTERVAL_MINUTES -> error = "Максимум 10080 минут (7 дней)"
            else -> onSave(minutes)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().padding(22.dp), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.outline, RoundedCornerShape(24.dp))
                    .padding(18.dp),
            ) {
                Text("Интервал обновления", style = Artisha.type.title, color = colors.textPrimary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "При каждом заходе в приложение подписки будут обновляться автоматически, если с прошлого обновления прошло не меньше указанного времени. Минимум — 5 минут.",
                    style = Artisha.type.bodySmall,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(15.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { value ->
                        if (value.length <= 5 && value.all { it.isDigit() }) {
                            text = value
                            error = null
                        }
                    },
                    label = { Text("Минут") },
                    singleLine = true,
                    isError = error != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentSecondary,
                        unfocusedBorderColor = colors.outline,
                        errorBorderColor = colors.danger,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedLabelColor = colors.accentSecondary,
                        unfocusedLabelColor = colors.textSecondary,
                        cursorColor = colors.accentSecondary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(error ?: "", style = Artisha.type.caption, color = colors.danger)
                }
                Spacer(Modifier.height(14.dp))
                Text("БЫСТРЫЙ ВЫБОР", style = Artisha.type.overline, color = colors.textTertiary)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf(5, 15, 30).forEach { minutes ->
                        IntervalQuickChip(minutes, text == minutes.toString(), Modifier.weight(1f)) {
                            text = minutes.toString()
                            error = null
                        }
                    }
                }
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf(60, 180, 360).forEach { minutes ->
                        IntervalQuickChip(minutes, text == minutes.toString(), Modifier.weight(1f)) {
                            text = minutes.toString()
                            error = null
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(
                        text = "Отмена",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        height = 48.dp,
                    )
                    PrimaryButton(
                        text = "Сохранить",
                        onClick = { save() },
                        modifier = Modifier.weight(1f),
                        height = 48.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun IntervalQuickChip(minutes: Int, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = Artisha.colors
    val shape = RoundedCornerShape(11.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) colors.accent else colors.surfaceHigh)
            .then(if (selected) Modifier else Modifier.border(1.dp, colors.outlineSoft, shape))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            labelForMinutes(minutes),
            style = Artisha.type.caption.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
            color = if (selected) colors.onAccent else colors.textSecondary,
            maxLines = 1,
        )
    }
}

private fun labelForMinutes(minutes: Int): String = when {
    minutes % 1440 == 0 -> "${minutes / 1440} д"
    minutes % 60 == 0 -> "${minutes / 60} ч"
    else -> "$minutes мин"
}
