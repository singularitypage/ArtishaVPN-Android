package com.artisha.vpn.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.artisha.vpn.R
import com.artisha.vpn.core.AppPalette
import com.artisha.vpn.core.DerivedColors
import com.artisha.vpn.core.ThemeMode
import com.artisha.vpn.ui.SnowfallOverlay

@Immutable
data class ArtishaColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceHigh: Color,
    val outline: Color,
    val outlineSoft: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentSecondary: Color,
    val accentDeep: Color,
    val accentSoft: Color,
    val connected: Color,
    val connectedSoft: Color,
    val warning: Color,
    val danger: Color,
    val dangerSoft: Color,
    val info: Color,
    val infoSoft: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val navBar: Color,
    val scrim: Color,
    /** Text and icons drawn on `accent` / accent-gradient surfaces. White for the stock palettes. */
    val onAccent: Color = Color.White,
)

private val DarkColors = ArtishaColors(
    isDark = true,
    background = Color(0xFF050E19),
    surface = Color(0xFF091828),
    surfaceElevated = Color(0xFF0D2034),
    surfaceHigh = Color(0xFF112B44),
    outline = Color(0xFF18405E),
    outlineSoft = Color(0xFF0F2A42),
    textPrimary = Color(0xFFE6F3FF),
    textSecondary = Color(0xFF9AB5CC),
    textTertiary = Color(0xFF62809A),
    accent = Color(0xFF1C9CF2),
    accentSecondary = Color(0xFF63D8FF),
    accentDeep = Color(0xFF1760E8),
    accentSoft = Color(0xFF0E2B47),
    connected = Color(0xFF4CDEAA),
    connectedSoft = Color(0xFF0B2D29),
    warning = Color(0xFFF7C35A),
    danger = Color(0xFFFF6E80),
    dangerSoft = Color(0xFF341823),
    info = Color(0xFF6BAEFF),
    infoSoft = Color(0xFF102B4A),
    heroStart = Color(0xFF0C2036),
    heroEnd = Color(0xFF06111F),
    navBar = Color(0xFF071422),
    scrim = Color(0xB3000610),
    onAccent = Color.White,
)

private val LightColors = ArtishaColors(
    isDark = false,
    background = Color(0xFFF2F8FE),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFE7F2FB),
    outline = Color(0xFFC7DDEE),
    outlineSoft = Color(0xFFDDEBF7),
    textPrimary = Color(0xFF0A2036),
    textSecondary = Color(0xFF536F89),
    textTertiary = Color(0xFF8198AD),
    accent = Color(0xFF0B84E3),
    accentSecondary = Color(0xFF18AAE0),
    accentDeep = Color(0xFF1355C8),
    accentSoft = Color(0xFFDCEFFF),
    connected = Color(0xFF0B9A76),
    connectedSoft = Color(0xFFDDF7EF),
    warning = Color(0xFF9D6A0D),
    danger = Color(0xFFD24054),
    dangerSoft = Color(0xFFFFE4E9),
    info = Color(0xFF2E6FDB),
    infoSoft = Color(0xFFE1ECFF),
    heroStart = Color(0xFFFFFFFF),
    heroEnd = Color(0xFFEEF7FF),
    navBar = Color(0xFFFFFFFF),
    scrim = Color(0x8007111F),
    onAccent = Color.White,
)

private val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

@Immutable
data class ArtishaTypography(
    val display: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-1.2).sp),
    val headline: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.7).sp),
    val title: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.3).sp),
    val cardTitle: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = (-0.1).sp),
    val body: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    val bodyMedium: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    val bodySmall: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    val label: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    val caption: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    val overline: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.3.sp),
    val button: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.1).sp),
    val metric: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = (-0.4).sp),
    val timer: TextStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.6.sp),
    val mono: TextStyle = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Normal, fontSize = 11.sp, lineHeight = 16.sp),
)

private val LocalArtishaColors = staticCompositionLocalOf { DarkColors }
private val LocalArtishaTypography = staticCompositionLocalOf { ArtishaTypography() }

object Artisha {
    val colors: ArtishaColors
        @Composable
        @ReadOnlyComposable
        get() = LocalArtishaColors.current

    val type: ArtishaTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalArtishaTypography.current

}

/** Maps the pure-Kotlin derived palette onto Compose colours. */
private fun DerivedColors.toArtishaColors(): ArtishaColors = ArtishaColors(
    isDark = isDark,
    background = Color(background),
    surface = Color(surface),
    surfaceElevated = Color(surfaceElevated),
    surfaceHigh = Color(surfaceHigh),
    outline = Color(outline),
    outlineSoft = Color(outlineSoft),
    textPrimary = Color(textPrimary),
    textSecondary = Color(textSecondary),
    textTertiary = Color(textTertiary),
    accent = Color(accent),
    accentSecondary = Color(accentSecondary),
    accentDeep = Color(accentDeep),
    accentSoft = Color(accentSoft),
    connected = Color(connected),
    connectedSoft = Color(connectedSoft),
    warning = Color(warning),
    danger = Color(danger),
    dangerSoft = Color(dangerSoft),
    info = Color(info),
    infoSoft = Color(infoSoft),
    heroStart = Color(heroStart),
    heroEnd = Color(heroEnd),
    navBar = Color(navBar),
    scrim = Color(scrim),
    onAccent = Color(onAccent),
)

@Composable
fun ArtishaTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    newYearTheme: Boolean = true,
    paletteEnabled: Boolean = false,
    accentColor: String = AppPalette.DEFAULT_ACCENT,
    backgroundColor: String = AppPalette.DEFAULT_BACKGROUND,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    // Fluent Bento is the single, permanent design language. With the experimental palette switch
    // off (the default) the colours are the exact original Artisha dark/light palettes. When it is
    // on, a valid accent + background derive every token like the desktop applyCustomPalette; an
    // empty or invalid value keeps the standard palette untouched.
    val baseColors = if (dark) DarkColors else LightColors
    val customColors = if (paletteEnabled) AppPalette.derive(accentColor, backgroundColor)?.toArtishaColors() else null
    val colors = customColors ?: baseColors
    // Modern Minimalism + Fluent Design + Bento: airy type scale, semibold controls, no oversized
    // display faces. Only the colour tokens above can be replaced by the experimental palette.
    val typography = ArtishaTypography().copy(
        display = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, lineHeight = 39.sp, letterSpacing = (-0.8).sp),
        headline = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 33.sp, letterSpacing = (-0.5).sp),
        title = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 25.sp, letterSpacing = (-0.15).sp),
        cardTitle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp, lineHeight = 21.sp),
        body = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 23.sp),
        bodyMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
        label = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
        caption = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 17.sp),
        overline = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 1.25.sp),
        button = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, lineHeight = 20.sp),
        metric = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
        timer = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.3.sp),
    )
    val material = if (colors.isDark) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            secondary = colors.connected,
            onSecondary = Color(0xFF05201A),
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.surface,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceElevated,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.outline,
            error = colors.danger,
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            secondary = colors.connected,
            onSecondary = Color.White,
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.surface,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceElevated,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.outline,
            error = colors.danger,
        )
    }
    CompositionLocalProvider(
        LocalArtishaColors provides colors,
        LocalArtishaTypography provides typography,
    ) {
        MaterialTheme(colorScheme = material, typography = MaterialTheme.typography) {
            // New Year mode is a global, non-interactive snowfall above every screen, in every
            // design variant (including the default Fluent Bento). It is controlled by the
            // dedicated in-app switch rather than by the calendar.
            Box(Modifier.fillMaxSize()) {
                content()
                if (newYearTheme) {
                    SnowfallOverlay(Modifier.matchParentSize())
                }
            }
        }
    }
}
