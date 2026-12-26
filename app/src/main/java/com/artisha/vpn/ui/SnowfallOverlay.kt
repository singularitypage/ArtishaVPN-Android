package com.artisha.vpn.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.artisha.vpn.ui.theme.Artisha
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * The seasonal snow effect is intentionally clock-driven so it switches itself off without an
 * app update: it is active every December and January 1–19, and stops on January 20 at 00:00
 * in the device's local time zone (for the 2026/27 season: 20 January 2027).
 */
object SnowfallSeason {
    fun isActive(nowMillis: Long = System.currentTimeMillis(), timeZone: TimeZone = TimeZone.getDefault()): Boolean {
        val calendar = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val month = calendar.get(Calendar.MONTH)
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        return month == Calendar.DECEMBER || (month == Calendar.JANUARY && day < 20)
    }

    /** Epoch millis of the next boundary at which [isActive] flips. */
    fun nextChangeMillis(nowMillis: Long = System.currentTimeMillis(), timeZone: TimeZone = TimeZone.getDefault()): Long {
        val calendar = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val year = calendar.get(Calendar.YEAR)
        val targetYear: Int
        val targetMonth: Int
        val targetDay: Int
        if (isActive(nowMillis, timeZone)) {
            targetYear = if (calendar.get(Calendar.MONTH) == Calendar.DECEMBER) year + 1 else year
            targetMonth = Calendar.JANUARY
            targetDay = 20
        } else {
            targetYear = year
            targetMonth = Calendar.DECEMBER
            targetDay = 1
        }
        return Calendar.getInstance(timeZone).apply {
            clear()
            set(targetYear, targetMonth, targetDay, 0, 0, 0)
        }.timeInMillis
    }
}

private data class Snowflake(
    val x: Float,
    val phase: Float,
    val speed: Float,
    val radiusDp: Float,
    val swayDp: Float,
    val swayCycles: Float,
    val swayPhase: Float,
    val alpha: Float,
    val star: Boolean,
)

// New Year mode: a light, festive snowfall. Twenty flakes fall ~3x faster than the old calm
// winter effect, so the animation reads as falling snow rather than slowly drifting specks.
private val snowflakes: List<Snowflake> = List(20) { index ->
    val random = Random(20261222 + index * 97)
    Snowflake(
        x = random.nextFloat(),
        phase = random.nextFloat(),
        speed = 0.60f + random.nextFloat() * 0.55f,
        radiusDp = 0.70f + random.nextFloat() * 1.05f,
        swayDp = 7f + random.nextFloat() * 12f,
        swayCycles = 0.7f + random.nextFloat() * 1.2f,
        swayPhase = random.nextFloat(),
        alpha = 0.17f + random.nextFloat() * 0.17f,
        star = index % 4 == 0,
    )
}

/**
 * Festive falling snow drawn above the app design without intercepting touches.
 * Visibility is controlled by [ArtishaTheme]'s `newYearTheme` switch. Set [animate] to false
 * for still screenshots.
 */
@Composable
fun SnowfallOverlay(
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val colors = Artisha.colors
    val snowColor = if (colors.isDark) Color(0xFFE6F5FF) else colors.accent
    val transition = rememberInfiniteTransition(label = "snowfall")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "snowfall-progress",
    )
    Canvas(modifier.fillMaxSize()) {
        val t = if (animate) progress else 0.37f
        val w = size.width
        val h = size.height
        val travel = h + 32.dp.toPx()
        for (flake in snowflakes) {
            val cycle = (flake.phase + t * flake.speed) % 1f
            val y = cycle * travel - 16.dp.toPx()
            val sway = sin(t * flake.swayCycles * 2f * PI.toFloat() + flake.swayPhase * 2f * PI.toFloat()) * flake.swayDp.dp.toPx()
            val x = (((flake.x * w + sway) % w) + w) % w
            val radius = flake.radiusDp.dp.toPx()
            val color = snowColor.copy(alpha = flake.alpha)
            if (flake.star) {
                // Soft halo plus a simple six-arm snowflake.
                drawCircle(color.copy(alpha = flake.alpha * 0.12f), radius = radius * 1.8f, center = Offset(x, y))
                val arm = radius * 1.5f
                for (armIndex in 0 until 3) {
                    val angle = (armIndex * 60.0 + 30.0) * PI / 180.0
                    val dx = cos(angle).toFloat() * arm
                    val dy = sin(angle).toFloat() * arm
                    drawLine(
                        color = color,
                        start = Offset(x - dx, y - dy),
                        end = Offset(x + dx, y + dy),
                        strokeWidth = 0.8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            } else {
                drawCircle(color, radius = radius * 0.78f, center = Offset(x, y))
            }
        }
    }
}
