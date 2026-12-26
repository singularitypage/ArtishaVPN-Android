package com.artisha.vpn.ui

import com.artisha.vpn.R
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artisha.vpn.core.ConnectionPhase
import com.artisha.vpn.core.Profile
import com.artisha.vpn.BuildConfig
import com.artisha.vpn.ui.theme.Artisha
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ArtishaMark(modifier: Modifier = Modifier) {
    // Artisha Connect sign: the website's white-and-blue A on a dark navy tile (from drawable-nodpi).
    Image(
        painter = painterResource(R.drawable.artisha_mark),
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.Fit,
    )
}

@Composable
fun BlueprintBackdrop(modifier: Modifier = Modifier) {
    val colors = Artisha.colors
    Canvas(modifier) {
        // Fluent Bento: calm background with two soft accent blooms and no engineering grid.
        drawRect(colors.background)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colors.accent.copy(alpha = if (colors.isDark) 0.12f else 0.08f), Color.Transparent),
                center = Offset(size.width * 0.86f, size.height * 0.06f),
                radius = size.width * 0.72f,
            ),
            radius = size.width * 0.72f,
            center = Offset(size.width * 0.86f, size.height * 0.06f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colors.accentSecondary.copy(alpha = if (colors.isDark) 0.055f else 0.045f), Color.Transparent),
                center = Offset(size.width * 0.08f, size.height * 0.82f),
                radius = size.width * 0.68f,
            ),
            radius = size.width * 0.68f,
            center = Offset(size.width * 0.08f, size.height * 0.82f),
        )
    }
}

@Composable
fun BrandLockup(modifier: Modifier = Modifier, compact: Boolean = false, showVersion: Boolean = false) {
    val colors = Artisha.colors
    val text = buildAnnotatedString {
        withStyle(SpanStyle(color = colors.textPrimary)) { append("Artisha") }
        withStyle(SpanStyle(color = colors.accentSecondary)) { append(" Connect") }
    }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        ArtishaMark(Modifier.size(if (compact) 30.dp else 36.dp))
        Spacer(Modifier.width(if (compact) 8.dp else 10.dp))
        Text(
            text = text,
            style = Artisha.type.title.copy(
                fontSize = if (compact) 19.sp else 22.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
            ),
            maxLines = 1,
        )
        if (showVersion) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = BuildConfig.VERSION_NAME,
                style = Artisha.type.caption.copy(
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.sp,
                ),
                color = colors.textTertiary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun SwedenFlag(modifier: Modifier = Modifier, rounded: Dp = 9.dp) {
    Canvas(modifier.clip(RoundedCornerShape(rounded))) {
        val w = size.width
        val h = size.height
        drawRect(Color(0xFF0065C6))
        drawRect(
            color = Color(0xFFFFCE00),
            topLeft = Offset(w * 0.30f, 0f),
            size = androidx.compose.ui.geometry.Size(w * 0.16f, h),
        )
        drawRect(
            color = Color(0xFFFFCE00),
            topLeft = Offset(0f, h * 0.41f),
            size = androidx.compose.ui.geometry.Size(w, h * 0.18f),
        )
    }
}

@Composable
fun ArtishaPill(
    text: String,
    contentColor: Color,
    background: Color,
    modifier: Modifier = Modifier,
    leadingDot: Color? = null,
    icon: ImageVector? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leadingDot != null) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(leadingDot))
        }
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(13.dp))
        }
        Text(text, style = Artisha.type.caption.copy(fontWeight = FontWeight.Bold), color = contentColor, maxLines = 1)
    }
}

@Composable
fun StatusPill(phase: ConnectionPhase, modifier: Modifier = Modifier) {
    val colors = Artisha.colors
    val (text, fg, bg) = when (phase) {
        ConnectionPhase.CONNECTED -> Triple("ЗАЩИЩЕНО", colors.connected, colors.connectedSoft)
        ConnectionPhase.CONNECTING -> Triple("ПОДКЛЮЧЕНИЕ", colors.warning, colors.surfaceHigh)
        ConnectionPhase.DISCONNECTING -> Triple("ОТКЛЮЧЕНИЕ", colors.textSecondary, colors.surfaceHigh)
        ConnectionPhase.ERROR -> Triple("ОШИБКА", colors.danger, colors.dangerSoft)
        ConnectionPhase.DISCONNECTED -> Triple("ГОТОВО К РАБОТЕ", colors.textSecondary, colors.surfaceHigh)
    }
    ArtishaPill(text = text, contentColor = fg, background = bg, modifier = modifier, leadingDot = fg)
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 54.dp,
    maxLines: Int = 1,
    textStyle: TextStyle? = null,
) {
    val colors = Artisha.colors
    val buttonShape = RoundedCornerShape(14.dp)
    val fill: Brush = Brush.horizontalGradient(listOf(colors.accentSecondary, colors.accent, colors.accentDeep))
    Row(
        modifier = modifier
            .height(height)
            .alpha(if (enabled) 1f else 0.5f)
            .clip(buttonShape)
            .background(fill)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            style = textStyle ?: Artisha.type.button,
            color = colors.onAccent,
            maxLines = maxLines,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 52.dp,
    contentPadding: Dp = 20.dp,
    iconSize: Dp = 19.dp,
    iconSpacing: Dp = 8.dp,
) {
    val colors = Artisha.colors
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .height(height)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(colors.surface)
            .border(BorderStroke(1.dp, colors.outline), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(iconSize))
            Spacer(Modifier.width(iconSpacing))
        }
        Text(text, style = Artisha.type.button, color = colors.textPrimary, maxLines = 1)
    }
}

@Composable
fun SoftIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Artisha.colors.textSecondary,
    size: Dp = 42.dp,
    enabled: Boolean = true,
) {
    val colors = Artisha.colors
    val radius = 14.dp
    Box(
        modifier = modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(radius))
            .background(colors.surface)
            .border(1.dp, colors.outlineSoft, RoundedCornerShape(radius))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(size * 0.48f))
    }
}

@Composable
fun ArtishaCard(
    modifier: Modifier = Modifier,
    background: Color = Artisha.colors.surface,
    borderColor: Color = Artisha.colors.outlineSoft,
    cornerRadius: Dp = 24.dp,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val radius = if (cornerRadius > 12.dp) 20.dp else cornerRadius
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(radius))
            .background(background)
            .border(1.dp, borderColor, RoundedCornerShape(radius))
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = Artisha.type.overline,
        color = Artisha.colors.textTertiary,
        modifier = modifier.padding(start = 4.dp, bottom = 10.dp),
    )
}

@Composable
fun SettingIconBox(icon: ImageVector, tint: Color = Artisha.colors.accent, background: Color = Artisha.colors.surfaceHigh) {
    Box(
        modifier = Modifier.size(40.dp).clip(
            RoundedCornerShape(
                14.dp,
            ),
        ).background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun SettingToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconTint: Color = Artisha.colors.accent,
) {
    val colors = Artisha.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clip(
                RoundedCornerShape(
                    14.dp,
                ),
            )
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingIconBox(icon = icon, tint = iconTint)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Artisha.type.cardTitle.copy(fontSize = 15.sp), color = colors.textPrimary)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = Artisha.type.bodySmall, color = colors.textSecondary)
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.connected,
                checkedBorderColor = colors.connected,
                uncheckedThumbColor = colors.textSecondary,
                uncheckedTrackColor = colors.surfaceHigh,
                uncheckedBorderColor = colors.outline,
                disabledCheckedTrackColor = colors.connected.copy(alpha = 0.4f),
                disabledUncheckedTrackColor = colors.surfaceHigh,
            ),
        )
    }
}

@Composable
fun SettingRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = Artisha.colors.accent,
    trailingText: String? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    showChevron: Boolean = onClick != null,
) {
    val colors = Artisha.colors
    val base = modifier
        .fillMaxWidth()
        .clip(
            RoundedCornerShape(
                14.dp,
            ),
        )
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = 16.dp, vertical = 13.dp)
    Row(modifier = base, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            SettingIconBox(icon = icon, tint = iconTint)
            Spacer(Modifier.width(13.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Artisha.type.cardTitle.copy(fontSize = 15.sp), color = colors.textPrimary)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = Artisha.type.bodySmall, color = colors.textSecondary)
            }
        }
        if (trailingText != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                trailingText,
                style = Artisha.type.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showChevron) {
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.textTertiary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun CardDivider(modifier: Modifier = Modifier, startPadding: Dp = 16.dp) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = startPadding, end = 16.dp)
            .height(1.dp)
            .background(Artisha.colors.outlineSoft),
    )
}

@Composable
fun ProtocolTile(profile: Profile, modifier: Modifier = Modifier, size: Dp = 46.dp) {
    val colors = Artisha.colors
    val (tint, bg) = when {
        profile.isReality -> colors.accent to colors.accentSoft
        profile.isQuic -> colors.info to colors.infoSoft
        profile.securityLabel.isNotBlank() -> colors.connected to colors.connectedSoft
        else -> colors.warning to colors.surfaceHigh
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(15.dp))
            .background(bg)
            .border(1.dp, tint.copy(alpha = 0.22f), RoundedCornerShape(15.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            profile.protocolShort,
            style = Artisha.type.caption.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = when {
                    profile.protocolShort.length >= 5 -> 9.5.sp
                    profile.protocolShort.length == 4 -> 11.sp
                    else -> 13.sp
                },
                letterSpacing = 0.1.sp,
            ),
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
fun PingBadge(delayMs: Int?, modifier: Modifier = Modifier, measuring: Boolean = false) {
    val colors = Artisha.colors
    val fg: Color
    val bg: Color
    when {
        delayMs == null || delayMs <= 0 -> {
            fg = if (measuring) colors.accentSecondary else colors.textTertiary
            bg = if (measuring) colors.accentSoft else colors.surfaceHigh
        }
        delayMs < 120 -> {
            fg = colors.connected
            bg = colors.connectedSoft
        }
        delayMs < 300 -> {
            fg = colors.warning
            bg = colors.surfaceHigh
        }
        else -> {
            fg = colors.danger
            bg = colors.dangerSoft
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(100.dp))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = when {
                delayMs != null && delayMs > 0 -> "$delayMs мс"
                measuring -> "… мс"
                else -> "—"
            },
            style = Artisha.type.caption.copy(fontWeight = FontWeight.Bold),
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
fun SelectDot(selected: Boolean, modifier: Modifier = Modifier) {
    val colors = Artisha.colors
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (selected) colors.accent else Color.Transparent)
            .border(1.5.dp, if (selected) colors.accent else colors.outline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                tint = colors.onAccent,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
fun InlineBadge(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = Artisha.type.caption.copy(fontWeight = FontWeight.Bold),
        color = color,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        maxLines = 1,
    )
}

@Composable
fun TopBarBack(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    val colors = Artisha.colors
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SoftIconButton(
            icon = Icons.Rounded.ArrowBack,
            contentDescription = "Назад",
            onClick = onBack,
        )
        Spacer(Modifier.width(14.dp))
        Text(
            title,
            style = Artisha.type.title.copy(fontSize = 22.sp),
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailing != null) trailing()
    }
}

@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Text(text, style = Artisha.type.bodySmall, color = Artisha.colors.textTertiary, modifier = modifier)
}
