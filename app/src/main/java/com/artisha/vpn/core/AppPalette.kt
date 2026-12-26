package com.artisha.vpn.core

import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Every colour token of the experimental custom palette, derived from the chosen accent and
 * background. All values are opaque ARGB ints (0xAARRGGBB), except [scrim] which is translucent.
 */
data class DerivedColors(
    val isDark: Boolean,
    val background: Int,
    val surface: Int,
    val surfaceElevated: Int,
    val surfaceHigh: Int,
    val outline: Int,
    val outlineSoft: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val textTertiary: Int,
    val accent: Int,
    val accentSecondary: Int,
    val accentDeep: Int,
    val accentSoft: Int,
    val connected: Int,
    val connectedSoft: Int,
    val warning: Int,
    val danger: Int,
    val dangerSoft: Int,
    val info: Int,
    val infoSoft: Int,
    val heroStart: Int,
    val heroEnd: Int,
    val navBar: Int,
    val scrim: Int,
    val onAccent: Int,
)

/**
 * Pure-Kotlin colour maths for the experimental custom palette (no Android/Compose types, so it is
 * covered by plain JVM unit tests).
 *
 * The derivation mirrors the desktop `Theme.applyCustomPalette`: surfaces, outlines, hero colours
 * and text are mixed from the chosen background, the accent and the dark/light direction. On top of
 * that, text and semantic colours (connected, warning, danger, info) are lifted toward white/black
 * just enough to stay readable on every surface of the custom palette, for any valid #RRGGBB.
 */
object AppPalette {
    const val DEFAULT_ACCENT = "#2D9BFF"
    const val DEFAULT_BACKGROUND = "#0B1D2F"

    /** The 12 accent presets of the desktop Artisha Connect palette editor, in the same order. */
    val ACCENT_PRESETS: List<String> = listOf(
        "#2D9BFF", "#61D8FF", "#7C83FF", "#B172FF", "#FF6FB5", "#FF6A78",
        "#FF9A4D", "#FFD24A", "#4ADE80", "#2ED9B4", "#F0F7FF", "#FFB54D",
    )

    /** The 10 background presets of the desktop Artisha Connect palette editor, in the same order. */
    val BACKGROUND_PRESETS: List<String> = listOf(
        "#0B1D2F", "#06111F", "#0D1A16", "#1A1024", "#0D1B2A", "#2A1720",
        "#F7F9FC", "#EEF4FB", "#F8F1E7", "#0A0A0A",
    )

    private val OPAQUE = 0xFF000000.toInt()
    private val WHITE = 0xFFFFFFFF.toInt()
    private val BLACK = 0xFF000000.toInt()
    private val LIGHT_TEXT = 0xFFF0F7FF.toInt()
    private val DARK_TEXT = 0xFF10253B.toInt()
    private val INK_ON_ACCENT = 0xFF03101C.toInt()

    private val CONNECTED_DARK = 0xFF4CDEAA.toInt()
    private val CONNECTED_LIGHT = 0xFF0B9A76.toInt()
    private val WARNING_DARK = 0xFFF7C35A.toInt()
    private val WARNING_LIGHT = 0xFF9D6A0D.toInt()
    private val DANGER_DARK = 0xFFFF6E80.toInt()
    private val DANGER_LIGHT = 0xFFD24054.toInt()
    private val INFO_DARK = 0xFF6BAEFF.toInt()
    private val INFO_LIGHT = 0xFF2E6FDB.toInt()
    private val SCRIM_DARK = 0xB3000610.toInt()
    private val SCRIM_LIGHT = 0x8007111F.toInt()

    private const val MIN_TEXT_CONTRAST = 4.5f
    private const val MIN_SEMANTIC_CONTRAST = 4.5f
    private const val MIN_TERTIARY_CONTRAST = 3.0f

    /** Parses `#RRGGBB` (or `RRGGBB`, surrounding spaces allowed) into 0xRRGGBB, or null. */
    fun parseHexColor(value: String?): Int? {
        val text = value?.trim().orEmpty()
        val hex = if (text.startsWith("#")) text.substring(1) else text
        if (hex.length != 6) return null
        var rgb = 0
        for (ch in hex) {
            val digit = when (ch) {
                in '0'..'9' -> ch - '0'
                in 'a'..'f' -> ch - 'a' + 10
                in 'A'..'F' -> ch - 'A' + 10
                else -> return null
            }
            rgb = (rgb shl 4) or digit
        }
        return rgb
    }

    fun toHexColor(rgb: Int): String = String.format(Locale.US, "#%06X", rgb and 0xFFFFFF)

    /** Uppercase `#RRGGBB` for a valid value, otherwise [fallback]. */
    fun normalizeHexColor(value: String?, fallback: String): String =
        parseHexColor(value)?.let(::toHexColor) ?: fallback

    /**
     * Derives the complete palette. Returns null when either colour is empty or invalid, so the
     * caller can keep the standard Artisha palette unchanged.
     */
    fun derive(accentHex: String?, backgroundHex: String?): DerivedColors? {
        val accent = parseHexColor(accentHex) ?: return null
        val background = parseHexColor(backgroundHex) ?: return null
        return deriveRgb(accent, background)
    }

    /** Same as [derive] but for already parsed 0xRRGGBB values. */
    fun deriveRgb(accent: Int, background: Int): DerivedColors {
        val ac = accent and 0xFFFFFF
        val bg = background and 0xFFFFFF

        // Direction: whichever of the two stock text colours has the better worst-case contrast on
        // the background and on the lightest/darkest derived surface. This keeps mid-tone
        // backgrounds usable, where the desktop raw-luminance threshold is not enough on its own.
        val surfaceHighIfLight = mix(bg, WHITE, 0.42f)
        val surfaceHighIfDark = mix(bg, WHITE, 0.14f)
        val lightTextWorst = min(contrastRatio(LIGHT_TEXT, bg), contrastRatio(LIGHT_TEXT, surfaceHighIfDark))
        val darkTextWorst = min(contrastRatio(DARK_TEXT, bg), contrastRatio(DARK_TEXT, surfaceHighIfLight))
        val lightBackground = darkTextWorst >= lightTextWorst
        val toward = if (lightBackground) WHITE else BLACK

        // Surfaces, borders and text: desktop applyCustomPalette fractions.
        val surface = mix(bg, toward, if (lightBackground) 0.22f else 0.055f)
        val surfaceElevated = mix(bg, toward, if (lightBackground) 0.30f else 0.085f)
        val surfaceHigh = mix(bg, toward, if (lightBackground) 0.42f else 0.14f)
        val outline = mix(bg, ac, if (lightBackground) 0.32f else 0.34f)
        val outlineSoft = mix(bg, ac, if (lightBackground) 0.20f else 0.19f)
        val textSurfaces = listOf(bg, surface, surfaceElevated, surfaceHigh)
        val preferredText = if (lightBackground) DARK_TEXT else LIGHT_TEXT
        val textPrimary = ensureContrast(preferredText, textSurfaces, MIN_TEXT_CONTRAST)
        val textSecondary = ensureContrast(mix(textPrimary, bg, 0.36f), textSurfaces, MIN_TEXT_CONTRAST)
        val textTertiary = ensureContrast(mix(textPrimary, bg, 0.54f), textSurfaces, MIN_TERTIARY_CONTRAST)

        // Accent tokens.
        val accentSecondary = lighten(ac, if (lightBackground) 0.12f else 0.35f)
        val accentDeep = mix(ac, toward, if (lightBackground) 0.10f else 0.12f)
        val accentSoft = mix(bg, ac, if (lightBackground) 0.20f else 0.28f)

        // Status colours keep their stock hue but are nudged only as far as needed for readability
        // on the background, every surface and their own soft tint.
        val connectedBase = if (lightBackground) CONNECTED_LIGHT else CONNECTED_DARK
        val connectedSoft = mix(bg, connectedBase, 0.16f)
        val connected = ensureContrast(connectedBase, textSurfaces + connectedSoft, MIN_SEMANTIC_CONTRAST)
        val dangerBase = if (lightBackground) DANGER_LIGHT else DANGER_DARK
        val dangerSoft = mix(bg, dangerBase, 0.16f)
        val danger = ensureContrast(dangerBase, textSurfaces + dangerSoft, MIN_SEMANTIC_CONTRAST)
        val infoBase = if (lightBackground) INFO_LIGHT else INFO_DARK
        val infoSoft = mix(bg, infoBase, 0.16f)
        val info = ensureContrast(infoBase, textSurfaces + infoSoft, MIN_SEMANTIC_CONTRAST)
        val warningBase = if (lightBackground) WARNING_LIGHT else WARNING_DARK
        val warning = ensureContrast(warningBase, textSurfaces, MIN_SEMANTIC_CONTRAST)

        // Text/icon colour for the accent gradient (accentSecondary -> accent -> accentDeep).
        val gradientStops = listOf(accentSecondary, ac, accentDeep)
        val onAccent = if (worstContrast(WHITE, gradientStops) >= worstContrast(INK_ON_ACCENT, gradientStops)) WHITE else INK_ON_ACCENT

        return DerivedColors(
            isDark = !lightBackground,
            background = opaque(bg),
            surface = opaque(surface),
            surfaceElevated = opaque(surfaceElevated),
            surfaceHigh = opaque(surfaceHigh),
            outline = opaque(outline),
            outlineSoft = opaque(outlineSoft),
            textPrimary = opaque(textPrimary),
            textSecondary = opaque(textSecondary),
            textTertiary = opaque(textTertiary),
            accent = opaque(ac),
            accentSecondary = opaque(accentSecondary),
            accentDeep = opaque(accentDeep),
            accentSoft = opaque(accentSoft),
            connected = opaque(connected),
            connectedSoft = opaque(connectedSoft),
            warning = opaque(warning),
            danger = opaque(danger),
            dangerSoft = opaque(dangerSoft),
            info = opaque(info),
            infoSoft = opaque(infoSoft),
            heroStart = opaque(surfaceElevated),
            heroEnd = opaque(surface),
            navBar = opaque(mix(bg, toward, 0.14f)),
            scrim = if (lightBackground) SCRIM_LIGHT else SCRIM_DARK,
            onAccent = onAccent,
        )
    }

    /** WCAG relative luminance of an sRGB colour (alpha ignored). */
    fun relativeLuminance(color: Int): Float {
        val r = linear((color ushr 16) and 0xFF)
        val g = linear((color ushr 8) and 0xFF)
        val b = linear(color and 0xFF)
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    /** WCAG contrast ratio (1.0–21.0) of two opaque colours. */
    fun contrastRatio(foreground: Int, background: Int): Float {
        val a = relativeLuminance(foreground)
        val b = relativeLuminance(background)
        return (max(a, b) + 0.05f) / (min(a, b) + 0.05f)
    }

    private fun linear(channel: Int): Float {
        val s = channel / 255f
        return if (s <= 0.04045f) s / 12.92f else ((s + 0.055f) / 1.055f).pow(2.4f)
    }

    private fun worstContrast(color: Int, backgrounds: List<Int>): Float =
        backgrounds.minOf { contrastRatio(color, it) }

    /** Returns [color], or the closest mix toward white/black that reaches [minRatio] on all [backgrounds]. */
    private fun ensureContrast(color: Int, backgrounds: List<Int>, minRatio: Float): Int {
        if (worstContrast(color, backgrounds) >= minRatio) return color
        val towardWhite = solveMix(color, WHITE, backgrounds, minRatio)
        val towardBlack = solveMix(color, BLACK, backgrounds, minRatio)
        return when {
            towardWhite != null && towardBlack != null -> mix(color, if (towardWhite <= towardBlack) WHITE else BLACK, min(towardWhite, towardBlack))
            towardWhite != null -> mix(color, WHITE, towardWhite)
            towardBlack != null -> mix(color, BLACK, towardBlack)
            worstContrast(WHITE, backgrounds) >= worstContrast(BLACK, backgrounds) -> WHITE
            else -> BLACK
        }
    }

    /** Minimal mix amount toward [toward] reaching [minRatio], or null when even pure [toward] cannot. */
    private fun solveMix(color: Int, toward: Int, backgrounds: List<Int>, minRatio: Float): Float? {
        if (worstContrast(toward, backgrounds) < minRatio) return null
        var low = 0f
        var high = 1f
        repeat(20) {
            val middle = (low + high) / 2f
            if (worstContrast(mix(color, toward, middle), backgrounds) >= minRatio) high = middle else low = middle
        }
        return high
    }

    private fun opaque(rgb: Int): Int = OPAQUE or (rgb and 0xFFFFFF)

    private fun lighten(color: Int, amount: Float): Int = mix(color, WHITE, amount)

    private fun mix(a: Int, b: Int, amount: Float): Int {
        val k = amount.coerceIn(0f, 1f)
        val ar = (a ushr 16) and 0xFF
        val ag = (a ushr 8) and 0xFF
        val ab = a and 0xFF
        val br = (b ushr 16) and 0xFF
        val bg = (b ushr 8) and 0xFF
        val bb = b and 0xFF
        val r = (ar + (br - ar) * k).roundToInt().coerceIn(0, 255)
        val g = (ag + (bg - ag) * k).roundToInt().coerceIn(0, 255)
        val bl = (ab + (bb - ab) * k).roundToInt().coerceIn(0, 255)
        return (r shl 16) or (g shl 8) or bl
    }
}
