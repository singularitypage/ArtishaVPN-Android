package com.artisha.vpn.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artisha.vpn.core.latencyJitter
import com.artisha.vpn.core.latencyMedian
import com.artisha.vpn.core.pingResponseLossPercent
import com.artisha.vpn.ui.theme.Artisha

@Composable
fun PingQualityDialog(
    history: List<Int>,
    latencies: Map<String, Int>,
    totalProfiles: Int,
    onDismiss: () -> Unit,
) {
    val colors = Artisha.colors
    val positive = history.filter { it > 0 }
    val jitter = latencyJitter(history)
    val median = latencyMedian(history)
    val loss = pingResponseLossPercent(totalProfiles, latencies)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Качество пинга") },
        text = {
            Column {
                Text(
                    "Медиана: ${median?.let { "$it мс" } ?: "—"} · jitter: ${jitter?.let { "±$it мс" } ?: "—"}",
                    style = Artisha.type.bodyMedium,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Ответили серверы: ${latencies.values.count { it > 0 }} из $totalProfiles" + (loss?.let { " · без отклика $it%" } ?: ""),
                    style = Artisha.type.bodySmall,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(10.dp))
                if (positive.size < 2) {
                    Text("История появится после нескольких измерений пинга.", style = Artisha.type.bodySmall, color = colors.textSecondary)
                } else {
                    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                        val values = positive.takeLast(24)
                        val min = values.minOrNull() ?: 1
                        val max = (values.maxOrNull() ?: min).coerceAtLeast(min + 1)
                        val stepX = size.width / (values.size - 1).coerceAtLeast(1)
                        val path = Path()
                        values.forEachIndexed { index, value ->
                            val x = index * stepX
                            val y = size.height - (value - min).toFloat() / (max - min) * size.height
                            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawLine(colors.outlineSoft, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
                        drawPath(path, color = colors.accent, style = Stroke(width = 3.dp.toPx()))
                    }
                    Spacer(Modifier.height(4.dp))
                    val recent = positive.takeLast(24)
                    Text("Последние ${recent.size} измерений · ${recent.minOrNull() ?: 0}–${recent.maxOrNull() ?: 0} мс", style = Artisha.type.caption.copy(fontSize = 10.5.sp), color = colors.textTertiary)
                }
                Spacer(Modifier.height(8.dp))
                Text("«Без отклика» — доля профилей, не ответивших на последний URLTest; это не потеря пакетов внутри TCP-соединения.", style = Artisha.type.caption.copy(fontSize = 10.5.sp, lineHeight = 14.sp), color = colors.textTertiary)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}
