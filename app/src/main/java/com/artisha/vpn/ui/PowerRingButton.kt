package com.artisha.vpn.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.artisha.vpn.core.ConnectionPhase
import com.artisha.vpn.ui.theme.Artisha

/**
 * Minimal VPN button inspired by the reference: one thick ring, a centered shield/power glyph,
 * live speed/timer around it. Only the state colour and a soft breathing
 * pulse animate while protected; the connecting state gets a short rotating highlight.
 */
@Composable
fun PowerRingOrb(
    phase: ConnectionPhase,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    animate: Boolean = true,
) {
    val colors = Artisha.colors
    val connected = phase == ConnectionPhase.CONNECTED
    val connecting = phase == ConnectionPhase.CONNECTING || phase == ConnectionPhase.DISCONNECTING
    val error = phase == ConnectionPhase.ERROR

    val lit by animateFloatAsState(
        targetValue = when (phase) {
            ConnectionPhase.CONNECTED -> 1f
            ConnectionPhase.CONNECTING -> 0.55f
            ConnectionPhase.DISCONNECTING -> 0.3f
            else -> 0f
        },
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "power-ring-lit",
    )

    val pulse = if (animate && connected) {
        val transition = rememberInfiniteTransition(label = "power-ring-breathe")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "power-ring-breathe-value",
        )
        value
    } else {
        0f
    }

    val spin = if (animate && connecting) {
        val transition = rememberInfiniteTransition(label = "power-ring-connect")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 1500, easing = LinearEasing)),
            label = "power-ring-connect-angle",
        )
        value
    } else {
        0f
    }

    Box(
        modifier = modifier
            .size(236.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val center = Offset(w / 2f, h / 2f)
            val radius = 82.dp.toPx()
            val ringWidth = 17.dp.toPx()
            val ringColor = lerp(colors.outline.copy(alpha = 0.95f), colors.accentSecondary, lit)

            // A very quiet halo: it never extends beyond the button canvas.
            if (lit > 0.02f) {
                val haloAlpha = (0.08f + 0.05f * pulse) * lit
                drawCircle(
                    brush = Brush.radialGradient(
                        0.56f to Color.Transparent,
                        0.76f to colors.accentSecondary.copy(alpha = haloAlpha),
                        1f to Color.Transparent,
                        center = center,
                        radius = w * 0.495f,
                    ),
                    radius = w * 0.495f,
                    center = center,
                )
            }

            // Inner disc stays dark and flat; the ring is the only strong shape.
            drawCircle(
                color = colors.background.copy(alpha = if (colors.isDark) 0.62f else 0.38f),
                radius = radius - ringWidth * 0.42f,
                center = center,
            )
            drawCircle(
                color = ringColor.copy(alpha = 0.74f + 0.12f * pulse * lit),
                radius = radius,
                center = center,
                style = Stroke(width = ringWidth),
            )

            // Thin highlight arc. It rotates only while connecting; when protected it rests at the top.
            // Disconnected/error state stays a single muted ring with no lit arc.
            if (lit > 0.02f) {
                val arcColor = lerp(colors.accent, colors.accentSecondary, lit)
                rotate(spin, center) {
                    drawArc(
                        color = arcColor.copy(alpha = 0.86f + 0.10f * pulse * lit),
                        startAngle = -132f,
                        sweepAngle = 104f,
                        useCenter = false,
                        topLeft = Offset(center.x - radius, center.y - radius),
                        size = Size(radius * 2f, radius * 2f),
                        style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = colors.accent.copy(alpha = 0.35f + 0.15f * lit),
                        startAngle = 64f,
                        sweepAngle = 44f,
                        useCenter = false,
                        topLeft = Offset(center.x - radius, center.y - radius),
                        size = Size(radius * 2f, radius * 2f),
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }

            // A few tiny stars echo the reference, while staying in the app's blueprint language.
            val stars = listOf(Offset(-104f, -58f), Offset(93f, 55f), Offset(-72f, 86f), Offset(73f, -89f))
            stars.forEach { offset ->
                drawCircle(
                    color = Color.White.copy(alpha = 0.14f + 0.11f * lit),
                    radius = 1.3.dp.toPx(),
                    center = Offset(center.x + offset.x * density, center.y + offset.y * density),
                )
            }

        }

        Icon(
            imageVector = if (connected || connecting) Icons.Outlined.Shield else Icons.Rounded.PowerSettingsNew,
            contentDescription = "Подключить или отключить VPN",
            tint = when {
                error -> colors.danger.copy(alpha = 0.90f)
                else -> lerp(colors.textSecondary.copy(alpha = 0.68f), colors.accentSecondary, lit)
            },
            modifier = Modifier.size(64.dp),
        )
    }
}
