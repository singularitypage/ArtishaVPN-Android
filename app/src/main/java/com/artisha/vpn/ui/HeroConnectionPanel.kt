package com.artisha.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.artisha.vpn.core.ConnectionPhase
import com.artisha.vpn.core.ServerLocation
import com.artisha.vpn.core.formatByteRate
import com.artisha.vpn.core.formatTimer
import com.artisha.vpn.ui.theme.Artisha

/**
 * 1.6 connection panel: live byte rates — ring button — location/instruction.
 * The ring button itself is [PowerRingOrb]; this composable only frames it and shows the small
 * context lines from the reference layout in Artisha Connect's blue palette.
 */
@Composable
fun HeroConnectionCard(
    phase: ConnectionPhase,
    error: String?,
    elapsedSeconds: Long,
    downloadBytesPerSec: Long,
    uploadBytesPerSec: Long,
    onPowerClick: () -> Unit,
    animateOrb: Boolean,
    location: ServerLocation?,
    serverLabel: String,
) {
    val colors = Artisha.colors
    val connected = phase == ConnectionPhase.CONNECTED
    val shape = RoundedCornerShape(32.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(colors.heroStart, colors.heroEnd)))
            .border(1.dp, if (connected) colors.accent.copy(alpha = 0.38f) else colors.outlineSoft, shape),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 14.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    HeroMetric(
                        icon = Icons.Rounded.ArrowUpward,
                        text = formatByteRate(uploadBytesPerSec),
                        tint = if (connected || phase == ConnectionPhase.CONNECTING) colors.accentSecondary else colors.textTertiary,
                    )
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    HeroMetric(
                        icon = Icons.Rounded.Schedule,
                        text = formatTimer(elapsedSeconds),
                        tint = if (connected || phase == ConnectionPhase.CONNECTING) colors.textSecondary else colors.textTertiary,
                    )
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    HeroMetric(
                        icon = Icons.Rounded.ArrowDownward,
                        text = formatByteRate(downloadBytesPerSec),
                        tint = if (connected || phase == ConnectionPhase.CONNECTING) colors.accentSecondary else colors.textTertiary,
                    )
                }
            }

            PowerRingOrb(
                phase = phase,
                onClick = onPowerClick,
                enabled = phase != ConnectionPhase.CONNECTING && phase != ConnectionPhase.DISCONNECTING,
                animate = animateOrb,
            )

            when (phase) {
                ConnectionPhase.CONNECTED -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (location != null) {
                        FlagImage(location.countryCode, Modifier.width(22.dp).height(15.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        location?.label ?: serverLabel,
                        style = Artisha.type.title.copy(fontSize = 20.sp, lineHeight = 25.sp),
                        color = colors.accentSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ConnectionPhase.CONNECTING -> Text(
                    "Подключаемся…",
                    style = Artisha.type.title.copy(fontSize = 19.sp),
                    color = colors.textSecondary,
                )
                ConnectionPhase.DISCONNECTING -> Text(
                    "Отключаемся…",
                    style = Artisha.type.title.copy(fontSize = 19.sp),
                    color = colors.textSecondary,
                )
                ConnectionPhase.ERROR -> Text(
                    "Не удалось подключиться",
                    style = Artisha.type.title.copy(fontSize = 19.sp),
                    color = colors.danger,
                )
                ConnectionPhase.DISCONNECTED -> Text(
                    "Нажмите для подключения",
                    style = Artisha.type.title.copy(fontSize = 19.sp),
                    color = colors.textSecondary,
                )
            }

            if (phase == ConnectionPhase.ERROR && !error.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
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
private fun HeroMetric(icon: ImageVector, text: String, tint: Color) {
    val colors = Artisha.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Text(
            text,
            style = Artisha.type.cardTitle.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold),
            color = if (tint == colors.textTertiary) colors.textTertiary else colors.textSecondary,
            maxLines = 1,
        )
    }
}
