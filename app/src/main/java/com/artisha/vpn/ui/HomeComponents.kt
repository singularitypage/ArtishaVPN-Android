package com.artisha.vpn.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artisha.vpn.core.ConnectionPhase
import com.artisha.vpn.core.VpnSnapshot
import com.artisha.vpn.core.formatBytes
import com.artisha.vpn.core.formatSpeed
import com.artisha.vpn.core.formatTimer
import com.artisha.vpn.ui.theme.Artisha
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Composable
fun PowerOrb(
    phase: ConnectionPhase,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    animate: Boolean = true,
) {
    val colors = Artisha.colors
    val connected = phase == ConnectionPhase.CONNECTED
    val connecting = phase == ConnectionPhase.CONNECTING || phase == ConnectionPhase.DISCONNECTING

    // 0 = cold navy surface, 1 = fully lit cyan-blue glass. The whole orb — not just an outline —
    // glides between the two states so connect/disconnect never snaps.
    val litTarget = when (phase) {
        ConnectionPhase.CONNECTED -> 1f
        ConnectionPhase.CONNECTING -> 0.56f
        ConnectionPhase.DISCONNECTING -> 0.24f
        ConnectionPhase.DISCONNECTED, ConnectionPhase.ERROR -> 0f
    }
    val lit by animateFloatAsState(
        targetValue = litTarget,
        animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
        label = "power-orb-lit",
    )

    // Slow breathing bloom while protected; a faster orbit while the tunnel is coming up.
    val live = animate && connected
    val pulse = if (live) {
        val transition = rememberInfiniteTransition(label = "orb-breathe")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "orb-breathe-value",
        )
        value
    } else {
        0.55f
    }
    val rotation = when {
        animate && connecting -> {
            val transition = rememberInfiniteTransition(label = "orb-spin")
            val value by transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
                label = "orb-spin-angle",
            )
            value
        }
        live -> {
            val transition = rememberInfiniteTransition(label = "orb-aura")
            val value by transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart),
                label = "orb-aura-angle",
            )
            value
        }
        else -> 0f
    }

    // A single soft specular sweep crosses the glass when it lights up.
    val shine = remember { Animatable(2f) }
    LaunchedEffect(phase, animate) {
        if (!animate) {
            shine.snapTo(2f)
        } else if (phase == ConnectionPhase.CONNECTED) {
            shine.snapTo(-0.35f)
            shine.animateTo(
                targetValue = 1.35f,
                animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            )
        } else if (phase == ConnectionPhase.DISCONNECTED || phase == ConnectionPhase.ERROR) {
            shine.snapTo(2f)
        }
    }

    Box(
        modifier = modifier
            .size(244.dp)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(244.dp)) {
            val w = size.width
            val h = size.height
            val center = Offset(w / 2f, h / 2f)

            // Soft bloom. Every stop fades to zero alpha INSIDE the 244 dp canvas (radius 0.493 w),
            // so the glow never hits a hard canvas/card boundary and never shows a cut-off edge.
            val haloFactor = lit * (0.70f + 0.30f * pulse)
            val haloRadius = w * 0.493f
            if (haloFactor > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        0.46f to Color.Transparent,
                        0.61f to colors.accentSecondary.copy(alpha = 0.27f * haloFactor),
                        0.77f to colors.accent.copy(alpha = 0.12f * haloFactor),
                        1.0f to Color.Transparent,
                        center = center,
                        radius = haloRadius,
                    ),
                    radius = haloRadius,
                    center = center,
                )
            }

            val outerTickRadius = w * 0.455f
            val tickCount = 72
            for (i in 0 until tickCount) {
                val angle = (i * 360.0 / tickCount - 90.0) * PI / 180.0
                val major = i % 6 == 0
                val inner = outerTickRadius - if (major) w * 0.028f else w * 0.015f
                val outer = outerTickRadius
                val baseColor = lerp(colors.outline, colors.accentSecondary, lit)
                val highlightBoost = if (i in 8..30) 0.44f * lit else 0f
                val strength = 0.46f + highlightBoost
                drawLine(
                    color = baseColor.copy(alpha = strength * if (major) 1f else 0.65f),
                    start = Offset(center.x + cos(angle).toFloat() * inner, center.y + sin(angle).toFloat() * inner),
                    end = Offset(center.x + cos(angle).toFloat() * outer, center.y + sin(angle).toFloat() * outer),
                    strokeWidth = if (major) 2.1.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            drawCircle(
                color = lerp(colors.outline.copy(alpha = 0.65f), colors.accentSecondary.copy(alpha = 0.26f), lit),
                radius = w * 0.382f,
                center = center,
                style = Stroke(width = 1.2.dp.toPx()),
            )

            val arcColor = lerp(colors.accent.copy(alpha = 0.72f), colors.accentSecondary, lit)
            rotate(rotation, center) {
                drawArc(
                    color = arcColor,
                    startAngle = -72f,
                    sweepAngle = 58f + 36f * lit,
                    useCenter = false,
                    topLeft = Offset(center.x - w * 0.382f, center.y - w * 0.382f),
                    size = Size(w * 0.764f, w * 0.764f),
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    color = arcColor.copy(alpha = 0.55f + 0.12f * lit),
                    startAngle = 118f,
                    sweepAngle = 32f + 24f * lit,
                    useCenter = false,
                    topLeft = Offset(center.x - w * 0.382f, center.y - w * 0.382f),
                    size = Size(w * 0.764f, w * 0.764f),
                    style = Stroke(width = (2.0f + 1.2f * lit).dp.toPx(), cap = StrokeCap.Round),
                )
                if (lit > 0.05f) {
                    drawCircle(
                        color = arcColor.copy(alpha = lit),
                        radius = (2.4f + 0.8f * lit).dp.toPx(),
                        center = Offset(center.x + w * 0.382f, center.y),
                    )
                }
            }

            val buttonRadius = w * (0.281f + 0.005f * lit + 0.004f * pulse * lit)
            drawCircle(
                color = Color.Black.copy(alpha = if (colors.isDark) 0.34f else 0.10f),
                radius = buttonRadius + 7.dp.toPx(),
                center = Offset(center.x, center.y + 7.dp.toPx()),
            )
            val coldStart = colors.surfaceHigh
            val coldMid = lerp(colors.surfaceHigh, colors.surfaceElevated, 0.5f)
            val coldEnd = colors.surfaceElevated
            val buttonBrush: Brush = Brush.linearGradient(
                colors = listOf(
                    lerp(coldStart, colors.accentSecondary, lit),
                    lerp(coldMid, colors.accent, lit),
                    lerp(coldEnd, colors.accentDeep, lit),
                ),
                start = Offset(center.x - buttonRadius, center.y - buttonRadius),
                end = Offset(center.x + buttonRadius, center.y + buttonRadius),
            )
            drawCircle(brush = buttonBrush, radius = buttonRadius, center = center)

            // Glassy inner light: clipped to the button, fades smoothly to transparent.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.05f * lit + 0.17f * lit + 0.05f * pulse * lit),
                        Color.Transparent,
                    ),
                    center = Offset(center.x - buttonRadius * 0.30f, center.y - buttonRadius * 0.36f),
                    radius = buttonRadius * 1.25f,
                ),
                radius = buttonRadius,
                center = center,
            )

            val currentShine = shine.value
            if (currentShine in -0.5f..1.5f) {
                val buttonClip = Path().apply {
                    addOval(Rect(center.x - buttonRadius, center.y - buttonRadius, center.x + buttonRadius, center.y + buttonRadius))
                }
                clipPath(buttonClip) {
                    rotate(degrees = -28f, pivot = center) {
                        val bandWidth = w * 0.23f
                        val bandCenter = center.x + (-0.62f + currentShine * 1.30f) * w
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.27f), Color.Transparent),
                                startX = bandCenter - bandWidth / 2f,
                                endX = bandCenter + bandWidth / 2f,
                            ),
                            topLeft = Offset(bandCenter - bandWidth / 2f, center.y - h * 0.75f),
                            size = Size(bandWidth, h * 1.5f),
                        )
                    }
                }
            }

            drawCircle(
                color = lerp(colors.outline.copy(alpha = 0.8f), Color.White.copy(alpha = 0.52f), lit),
                radius = buttonRadius,
                center = center,
                style = Stroke(width = 1.4.dp.toPx()),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.04f + 0.15f * lit + 0.04f * pulse * lit),
                radius = buttonRadius - 6.dp.toPx(),
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
            drawArc(
                color = Color.White.copy(alpha = 0.09f + 0.31f * lit + 0.06f * pulse * lit),
                startAngle = 200f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = Offset(center.x - buttonRadius + 10.dp.toPx(), center.y - buttonRadius + 10.dp.toPx()),
                size = Size((buttonRadius - 10.dp.toPx()) * 2, (buttonRadius - 10.dp.toPx()) * 2),
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
            )
        }
        Icon(
            imageVector = Icons.Rounded.PowerSettingsNew,
            contentDescription = "Подключить или отключить VPN",
            tint = lerp(colors.textPrimary, Color.White, lit),
            modifier = Modifier.size(58.dp),
        )
    }
}

@Composable
fun Sparkline(
    down: List<Float>,
    up: List<Float>,
    modifier: Modifier = Modifier,
    active: Boolean = true,
) {
    val colors = Artisha.colors
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val downColor = if (active) colors.connected else colors.textTertiary.copy(alpha = 0.45f)
        val upColor = if (active) colors.accent else colors.textTertiary.copy(alpha = 0.30f)
        for (i in 0..2) {
            val y = h * (0.18f + i * 0.32f)
            drawLine(
                color = colors.outline.copy(alpha = 0.35f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.dp.toPx(),
            )
        }
        val maxValue = max(1f, max(down.maxOrNull() ?: 0f, up.maxOrNull() ?: 0f))
        fun points(values: List<Float>): List<Offset> {
            if (values.size < 2) return emptyList()
            val step = w / (values.size - 1).toFloat()
            return values.mapIndexed { index, value ->
                val normalized = (value / maxValue).coerceIn(0f, 1f)
                Offset(index * step, h - (normalized * h * 0.82f) - h * 0.05f)
            }
        }
        fun smoothPath(pts: List<Offset>): Path {
            val path = Path()
            if (pts.isEmpty()) return path
            path.moveTo(pts.first().x, pts.first().y)
            if (pts.size == 1) return path
            for (i in 0 until pts.size - 1) {
                val p0 = pts[max(0, i - 1)]
                val p1 = pts[i]
                val p2 = pts[i + 1]
                val p3 = pts[min(pts.size - 1, i + 2)]
                val cp1 = Offset(p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f)
                val cp2 = Offset(p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f)
                path.cubicTo(cp1.x, cp1.y, cp2.x, cp2.y, p2.x, p2.y)
            }
            return path
        }
        val downPoints = points(down)
        val upPoints = points(up)
        if (downPoints.size >= 2) {
            val line = smoothPath(downPoints)
            val area = Path().apply {
                addPath(line)
                lineTo(downPoints.last().x, h)
                lineTo(downPoints.first().x, h)
                close()
            }
            drawPath(
                path = area,
                brush = Brush.verticalGradient(
                    colors = listOf(downColor.copy(alpha = if (active) 0.24f else 0.10f), Color.Transparent),
                    startY = 0f,
                    endY = h,
                ),
            )
            drawPath(
                path = line,
                color = downColor,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        if (upPoints.size >= 2) {
            drawPath(
                path = smoothPath(upPoints),
                color = upColor,
                style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        if (downPoints.size < 2) {
            drawLine(
                color = downColor.copy(alpha = 0.4f),
                start = Offset(0f, h * 0.86f),
                end = Offset(w, h * 0.86f),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
fun TrafficCard(
    vpn: VpnSnapshot,
    connected: Boolean,
    elapsedSeconds: Long,
    modifier: Modifier = Modifier,
) {
    val colors = Artisha.colors
    ArtishaCard(modifier = modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("ТРАФИК СЕССИИ", style = Artisha.type.overline, color = colors.textTertiary, modifier = Modifier.weight(1f))
            if (connected) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .background(colors.surfaceHigh)
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = colors.accentSecondary, modifier = Modifier.size(13.dp))
                    Text(
                        formatTimer(elapsedSeconds),
                        style = Artisha.type.caption.copy(fontWeight = FontWeight.Bold),
                        color = colors.textSecondary,
                    )
                }
            } else {
                Text("нет активной сессии", style = Artisha.type.caption, color = colors.textTertiary)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ArrowDownward, contentDescription = null, tint = if (connected) colors.connected else colors.textTertiary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        formatSpeed(if (connected) vpn.downloadBytesPerSec else 0),
                        style = Artisha.type.metric.copy(fontSize = 20.sp),
                        color = if (connected) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = if (connected) colors.accent else colors.textTertiary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        formatSpeed(if (connected) vpn.uploadBytesPerSec else 0),
                        style = Artisha.type.label.copy(fontSize = 13.sp),
                        color = if (connected) colors.accent else colors.textSecondary,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(7.dp))
                Text(
                    "Всего  ${formatBytes(if (connected) vpn.downloadTotal else 0)}  ·  ${formatBytes(if (connected) vpn.uploadTotal else 0)}",
                    style = Artisha.type.caption,
                    color = colors.textTertiary,
                    maxLines = 1,
                )
            }
            Sparkline(
                down = if (connected) vpn.historyDown else emptyList(),
                up = if (connected) vpn.historyUp else emptyList(),
                active = connected,
                modifier = Modifier.width(128.dp).height(62.dp),
            )
        }
    }
}

enum class MainTab(val key: String, val label: String, val icon: ImageVector) {
    HOME("home", "Главная", Icons.Rounded.Home),
    LOCATIONS("locations", "Локации", Icons.Rounded.Public),
    PROTECTION("protection", "Защита", Icons.Rounded.Shield),
    MORE("more", "Ещё", Icons.Rounded.MoreHoriz),
}

@Composable
fun ArtishaBottomBar(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Artisha.colors
    val barShape = RoundedCornerShape(20.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .clip(barShape)
            .background(colors.navBar)
            .border(1.dp, colors.outlineSoft, barShape)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        MainTab.entries.forEach { tab ->
            val isSelected = tab == selected
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(15.dp))
                    .clickable { onSelect(tab) }
                    .padding(vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(29.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) colors.accentSoft else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        tab.icon,
                        contentDescription = tab.label,
                        tint = if (isSelected) colors.accentSecondary else colors.textTertiary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    tab.label,
                    style = Artisha.type.caption.copy(
                        fontSize = 10.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (isSelected) colors.textPrimary else colors.textTertiary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun NodeStatusPill(
    connected: Boolean,
    delayMs: Int?,
    latencyHistory: List<Int>,
    nodeName: String = "ARTISHA-01",
    modifier: Modifier = Modifier,
) {
    val colors = Artisha.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(100.dp))
            .background(colors.surface)
            .border(
                1.dp,
                if (connected) colors.accent.copy(alpha = 0.36f) else colors.outlineSoft,
                RoundedCornerShape(100.dp),
            )
            .padding(start = 11.dp, end = 9.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (connected) colors.connected else colors.textTertiary),
        )
        Text(
            nodeName,
            style = Artisha.type.caption.copy(fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, letterSpacing = 0.5.sp),
            color = colors.textPrimary,
            maxLines = 1,
        )
        Text(
            if (connected) "ONLINE" else "STANDBY",
            style = Artisha.type.caption.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 0.7.sp),
            color = if (connected) colors.connected else colors.textTertiary,
            maxLines = 1,
        )
        if (connected) {
            val hasDelay = delayMs != null && delayMs > 0
            Box(Modifier.width(1.dp).height(11.dp).background(colors.outline))
            Text(
                if (hasDelay) "$delayMs мс" else "… мс",
                style = Artisha.type.caption.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp),
                color = if (hasDelay) colors.textSecondary else colors.accentSecondary,
                maxLines = 1,
            )
            MiniPulse(
                history = if (hasDelay) latencyHistory else emptyList(),
                color = colors.accentSecondary,
                modifier = Modifier.width(30.dp).height(13.dp),
            )
        }
    }
}

@Composable
fun MiniPulse(
    history: List<Int>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        if (history.size < 2) {
            drawLine(
                color = color.copy(alpha = 0.45f),
                start = Offset(0f, size.height * 0.55f),
                end = Offset(size.width, size.height * 0.55f),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            return@Canvas
        }
        val minValue = history.minOrNull()?.toFloat() ?: 0f
        val maxValue = history.maxOrNull()?.toFloat() ?: 1f
        val span = maxValue - minValue
        val points = history.mapIndexed { index, value ->
            val x = index * size.width / (history.size - 1).toFloat()
            val normalized = if (span < 1f) 0.5f else (value - minValue) / span
            Offset(x, size.height * 0.84f - normalized * size.height * 0.66f)
        }
        val path = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (index in 1 until points.size) lineTo(points[index].x, points[index].y)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 1.55.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawCircle(color = color, radius = 2.0.dp.toPx(), center = points.last())
    }
}
