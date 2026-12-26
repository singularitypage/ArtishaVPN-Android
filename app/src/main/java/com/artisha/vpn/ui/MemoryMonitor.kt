package com.artisha.vpn.ui

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artisha.vpn.core.formatBytes
import com.artisha.vpn.ui.theme.Artisha
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** A point-in-time memory sample: app PSS plus total/used/available device RAM. */
data class MemorySnapshot(
    val appPssBytes: Long,
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val usedRamBytes: Long,
) {
    val usedFraction: Float
        get() = if (totalRamBytes > 0L) (usedRamBytes.toDouble() / totalRamBytes.toDouble()).toFloat().coerceIn(0f, 1f) else 0f

    val appPercentOfTotal: Float
        get() = if (totalRamBytes > 0L) (appPssBytes.toDouble() / totalRamBytes.toDouble() * 100.0).toFloat() else 0f
}

/**
 * Reads the current process PSS (which includes the Compose UI and the in-process Rust and
 * sing-box libraries) and the device-wide RAM counters. No permission is required.
 */
fun readMemorySnapshot(context: Context): MemorySnapshot? {
    return runCatching {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return null
        val info = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(info)
        if (info.totalMem <= 0L) return null
        val appPss = activityManager.getProcessMemoryInfo(intArrayOf(Process.myPid()))
            .sumOf { it.totalPss.toLong() * 1024L }
            .coerceAtLeast(0L)
        val used = (info.totalMem - info.availMem).coerceIn(0L, info.totalMem)
        MemorySnapshot(
            appPssBytes = appPss,
            totalRamBytes = info.totalMem,
            availableRamBytes = info.availMem.coerceAtLeast(0L),
            usedRamBytes = used,
        )
    }.getOrNull()
}

@Composable
private fun rememberMemorySnapshot(intervalMillis: Long = 2_000L): MemorySnapshot? {
    val context = LocalContext.current.applicationContext
    val snapshot by produceState<MemorySnapshot?>(initialValue = null, key1 = intervalMillis) {
        while (true) {
            value = withContext(Dispatchers.IO) { readMemorySnapshot(context) }
            delay(intervalMillis)
        }
    }
    return snapshot
}

/** Live monitor shown on the home screen when the user enables "Показывать ОЗУ". */
@Composable
fun MemoryUsageCard(modifier: Modifier = Modifier) {
    MemoryUsageCardContent(rememberMemorySnapshot(), modifier)
}

/**
 * Stateless version used by both the live card and deterministic screenshot tests.
 * Shows app PSS prominently and total device RAM usage underneath.
 */
@Composable
fun MemoryUsageCardContent(snapshot: MemorySnapshot?, modifier: Modifier = Modifier) {
    val colors = Artisha.colors
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.outlineSoft, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(colors.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Memory, contentDescription = null, tint = colors.accentSecondary, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("ОЗУ", style = Artisha.type.cardTitle.copy(fontSize = 14.sp), color = colors.textPrimary)
                Text(
                    "Приложение · PSS процесса, обновляется каждые 2 с",
                    style = Artisha.type.bodySmall.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                    color = colors.textTertiary,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                if (snapshot == null) "…" else formatBytes(snapshot.appPssBytes),
                style = Artisha.type.metric.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(10.dp))
        val fraction = snapshot?.usedFraction ?: 0f
        Box(
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(100.dp)).background(colors.surfaceHigh),
        ) {
            if (fraction > 0f) {
                Box(
                    Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(RoundedCornerShape(100.dp))
                        .background(Brush.horizontalGradient(listOf(colors.accentSecondary, colors.accent))),
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                if (snapshot == null) "Занято — из —" else "Занято ${formatBytes(snapshot.usedRamBytes)} из ${formatBytes(snapshot.totalRamBytes)}",
                style = Artisha.type.caption.copy(fontSize = 11.sp),
                color = colors.textSecondary,
            )
            Text(
                if (snapshot == null) "Свободно —" else "Свободно ${formatBytes(snapshot.availableRamBytes)}",
                style = Artisha.type.caption.copy(fontSize = 11.sp),
                color = colors.textTertiary,
            )
        }
    }
}
