package com.vidmax.player.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.styropyr0.prismal.LocalPrismalDarkTheme
import com.vidmax.player.ui.components.LocalGlassEffectEnabled
import com.vidmax.player.ui.components.isGlassEffectSupported
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Extension functions for color manipulation.
 */
fun Color.darken(factor: Float): Color {
    return Color(
        red = (red * (1 - factor)).coerceIn(0f, 1f),
        green = (green * (1 - factor)).coerceIn(0f, 1f),
        blue = (blue * (1 - factor)).coerceIn(0f, 1f),
        alpha = alpha
    )
}

fun Color.lighten(factor: Float): Color {
    return Color(
        red = (red + (1 - red) * factor).coerceIn(0f, 1f),
        green = (green + (1 - green) * factor).coerceIn(0f, 1f),
        blue = (blue + (1 - blue) * factor).coerceIn(0f, 1f),
        alpha = alpha
    )
}

fun Color.compositeOver(background: Color): Color {
    val bgAlpha = background.alpha
    val fgAlpha = alpha
    val a = fgAlpha + bgAlpha * (1f - fgAlpha)
    return if (a == 0f) {
        Color.Transparent
    } else {
        Color(
            red = (red * fgAlpha + background.red * bgAlpha * (1f - fgAlpha)) / a,
            green = (green * fgAlpha + background.green * bgAlpha * (1f - fgAlpha)) / a,
            blue = (blue * fgAlpha + background.blue * bgAlpha * (1f - fgAlpha)) / a,
            alpha = a
        )
    }
}

/**
 * ---------------------------------------------------------------------------------
 * Studio-tuned tonal color system
 * ---------------------------------------------------------------------------------
 * Derives monotonic surface hierarchies subtly tinted by each theme's accent and
 * guarantees crisp WCAG contrast ratios across all 26 light/dark/AMOLED palettes.
 */

private data class Hsl(val h: Float, val s: Float, val l: Float)

private fun Color.toHsl(): Hsl {
    val r = red
    val g = green
    val b = blue
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val l = (maxC + minC) / 2f
    if (maxC == minC) return Hsl(0f, 0f, l)
    val d = maxC - minC
    val s = if (l > 0.5f) d / (2f - maxC - minC) else d / (maxC + minC)
    val h = when (maxC) {
        r -> ((g - b) / d + (if (g < b) 6f else 0f))
        g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    } / 6f
    return Hsl(h, s, l)
}

private fun hslToColor(h: Float, s: Float, l: Float, alpha: Float = 1f): Color {
    if (s == 0f) return Color(l, l, l, alpha)
    fun hue2rgb(p: Float, q: Float, tIn: Float): Float {
        var t = tIn
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 1f / 2f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }
    val q = if (l < 0.5f) l * (1f + s) else l + s - l * s
    val p = 2f * l - q
    val r = hue2rgb(p, q, h + 1f / 3f)
    val g = hue2rgb(p, q, h)
    val b = hue2rgb(p, q, h - 1f / 3f)
    return Color(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f), alpha)
}

/** Relative luminance per WCAG 2.1 (sRGB). */
private fun Color.relativeLuminance(): Float {
    fun lin(c: Float) = if (c <= 0.03928f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
    return 0.2126f * lin(red) + 0.7152f * lin(green) + 0.0722f * lin(blue)
}

/** WCAG contrast ratio between two colors. Always >= 1f. */
fun Color.contrastRatioWith(other: Color): Float {
    val l1 = relativeLuminance() + 0.05f
    val l2 = other.relativeLuminance() + 0.05f
    return max(l1, l2) / min(l1, l2)
}

/** Re-lights color to an absolute lightness [tone]. */
fun Color.tone(tone: Float, saturationMultiplier: Float = 1f): Color {
    val hsl = toHsl()
    val newS = if (hsl.s > 0.02f) (hsl.s * saturationMultiplier).coerceIn(0f, 1f) else hsl.s
    return hslToColor(hsl.h, newS, tone.coerceIn(0f, 1f), alpha)
}

/**
 * Harmonizes [base] slightly toward [accent], caps chroma to [maxChroma],
 * and places the result at an exact HSL lightness [tone] so cards and panels
 * always feel cohesive and refined without neon oversaturation.
 */
private fun blendHueAndTone(
    base: Color,
    accent: Color,
    tone: Float,
    maxChroma: Float,
    accentWeight: Float = 0.32f,
): Color {
    val blended = lerp(base, accent, accentWeight.coerceIn(0f, 1f))
    val hsl = blended.toHsl()
    val cappedS = hsl.s.coerceIn(0f, maxChroma.coerceIn(0f, 1f))
    return hslToColor(hsl.h, cappedS, tone.coerceIn(0f, 1f), 1f)
}

/** Nudges color lightness to guarantee minimum contrast ratio. */
private fun Color.ensureContrast(
    background: Color,
    minRatio: Float,
    darken: Boolean,
    saturationFloor: Float = 0.35f
): Color {
    if (contrastRatioWith(background) >= minRatio) return this
    val hsl = toHsl()
    val s = if (hsl.s > 0.02f) hsl.s.coerceAtLeast(saturationFloor) else hsl.s
    var lo = if (darken) 0f else hsl.l
    var hi = if (darken) hsl.l else 1f
    repeat(30) {
        val mid = (lo + hi) / 2f
        val candidate = hslToColor(hsl.h, s, mid, alpha)
        val ok = candidate.contrastRatioWith(background) >= minRatio
        if (darken) {
            if (ok) lo = mid else hi = mid
        } else {
            if (ok) hi = mid else lo = mid
        }
    }
    return hslToColor(hsl.h, s, if (darken) lo else hi, alpha)
}

private fun bestOnColor(seedLight: Color, seedDark: Color, against: Color, minRatio: Float = 4.5f): Color {
    val darkCandidate = seedLight.tone(0.14f)
    val lightCandidate = seedDark.tone(0.96f)
    return if (darkCandidate.contrastRatioWith(against) >= lightCandidate.contrastRatioWith(against)) {
        darkCandidate.ensureContrast(against, minRatio, darken = true)
    } else {
        lightCandidate.ensureContrast(against, minRatio, darken = false)
    }
}

/**
 * All 26 curated VidMax themes with studio-tuned Material 3 light & dark palettes.
 */
enum class AppTheme(
    val displayName: String,
    val primaryLight: Color,
    val primaryDark: Color,
    val secondaryLight: Color,
    val secondaryDark: Color,
    val tertiaryLight: Color,
    val tertiaryDark: Color,
    val backgroundLight: Color,
    val backgroundDark: Color,
    val isDynamic: Boolean = false,
) {
    Default(
        displayName = "Default",
        primaryLight = Color(0xFF7B4397),
        primaryDark = Color(0xFFE9B6F6),
        secondaryLight = Color(0xFF6B5673),
        secondaryDark = Color(0xFFD9C1E0),
        tertiaryLight = Color(0xFF9C5468),
        tertiaryDark = Color(0xFFF7B8C6),
        backgroundLight = Color(0xFFFCF8FC),
        backgroundDark = Color(0xFF120F15),
    ),
    Dynamic(
        displayName = "Dynamic",
        primaryLight = Color(0xFF6750A4),
        primaryDark = Color(0xFFD0BCFF),
        secondaryLight = Color(0xFF625B71),
        secondaryDark = Color(0xFFCCC2DC),
        tertiaryLight = Color(0xFF7D5260),
        tertiaryDark = Color(0xFFEFB8C8),
        backgroundLight = Color(0xFFFCF9FF),
        backgroundDark = Color(0xFF131218),
        isDynamic = true,
    ),
    Cloudflare(
        displayName = "Cloudflare",
        primaryLight = Color(0xFFD96408),
        primaryDark = Color(0xFFFFB471),
        secondaryLight = Color(0xFF6E5B4B),
        secondaryDark = Color(0xFFE0CBB8),
        tertiaryLight = Color(0xFF2F7A59),
        tertiaryDark = Color(0xFF8FD9B4),
        backgroundLight = Color(0xFFFFFAF6),
        backgroundDark = Color(0xFF14110E),
    ),
    CottonCandy(
        displayName = "Cotton Candy",
        primaryLight = Color(0xFFC84B89),
        primaryDark = Color(0xFFFFA8D2),
        secondaryLight = Color(0xFF2E7BA6),
        secondaryDark = Color(0xFF8FD3F8),
        tertiaryLight = Color(0xFF834FA3),
        tertiaryDark = Color(0xFFDBA9F5),
        backgroundLight = Color(0xFFFFF8FB),
        backgroundDark = Color(0xFF151015),
    ),
    Doom(
        displayName = "Doom",
        primaryLight = Color(0xFFC62828),
        primaryDark = Color(0xFFFF6B63),
        secondaryLight = Color(0xFF525866),
        secondaryDark = Color(0xFFBEC5D4),
        tertiaryLight = Color(0xFF8C6249),
        tertiaryDark = Color(0xFFE6BA9E),
        backgroundLight = Color(0xFFFCF6F6),
        backgroundDark = Color(0xFF110B0C),
    ),
    GreenApple(
        displayName = "Green Apple",
        primaryLight = Color(0xFF1E7E3E),
        primaryDark = Color(0xFF7BE099),
        secondaryLight = Color(0xFF43752B),
        secondaryDark = Color(0xFFB3E396),
        tertiaryLight = Color(0xFF00736B),
        tertiaryDark = Color(0xFF66D9CF),
        backgroundLight = Color(0xFFF5FAF6),
        backgroundDark = Color(0xFF0C130E),
    ),
    Gruvbox(
        displayName = "Gruvbox",
        primaryLight = Color(0xFFC3520A),
        primaryDark = Color(0xFFFE8A2A),
        secondaryLight = Color(0xFF7E7C12),
        secondaryDark = Color(0xFFD2D44C),
        tertiaryLight = Color(0xFF36777A),
        tertiaryDark = Color(0xFF8EC07C),
        backgroundLight = Color(0xFFFAF3DC),
        backgroundDark = Color(0xFF1D2021),
    ),
    Kanagawa(
        displayName = "Kanagawa",
        primaryLight = Color(0xFF3D64A8),
        primaryDark = Color(0xFF8BAEF7),
        secondaryLight = Color(0xFF8F7638),
        secondaryDark = Color(0xFFE6C987),
        tertiaryLight = Color(0xFF7659A3),
        tertiaryDark = Color(0xFFC4AEEC),
        backgroundLight = Color(0xFFF7F4E8),
        backgroundDark = Color(0xFF16161D),
    ),
    Midnight(
        displayName = "Midnight",
        primaryLight = Color(0xFF243B9A),
        primaryDark = Color(0xFF8DA2FF),
        secondaryLight = Color(0xFF455A6A),
        secondaryDark = Color(0xFFA9C0D1),
        tertiaryLight = Color(0xFF007482),
        tertiaryDark = Color(0xFF5CE1E6),
        backgroundLight = Color(0xFFF5F7FB),
        backgroundDark = Color(0xFF0A0E16),
    ),
    Mocha(
        displayName = "Mocha",
        primaryLight = Color(0xFF6D4534),
        primaryDark = Color(0xFFD9AE98),
        secondaryLight = Color(0xFF826253),
        secondaryDark = Color(0xFFE6C9BC),
        tertiaryLight = Color(0xFFB86214),
        tertiaryDark = Color(0xFFFFBC75),
        backgroundLight = Color(0xFFFCF8F5),
        backgroundDark = Color(0xFF14100E),
    ),
    Strawberry(
        displayName = "Strawberry",
        primaryLight = Color(0xFFC2185B),
        primaryDark = Color(0xFFFF7AA8),
        secondaryLight = Color(0xFF9E4768),
        secondaryDark = Color(0xFFF9B8CE),
        tertiaryLight = Color(0xFF7B2FA1),
        tertiaryDark = Color(0xFFD28EF2),
        backgroundLight = Color(0xFFFFF6F8),
        backgroundDark = Color(0xFF150C10),
    ),
    Tidal(
        displayName = "Tidal",
        primaryLight = Color(0xFF006D64),
        primaryDark = Color(0xFF55DBC9),
        secondaryLight = Color(0xFF007B8A),
        secondaryDark = Color(0xFF7AE5F5),
        tertiaryLight = Color(0xFF3949AB),
        tertiaryDark = Color(0xFF99A7FF),
        backgroundLight = Color(0xFFF3FAFA),
        backgroundDark = Color(0xFF0A1313),
    ),
    Nord(
        displayName = "Nord",
        primaryLight = Color(0xFF426B99),
        primaryDark = Color(0xFF88C0D0),
        secondaryLight = Color(0xFF4C566A),
        secondaryDark = Color(0xFFD8DEE9),
        tertiaryLight = Color(0xFF96678E),
        tertiaryDark = Color(0xFFD09EC8),
        backgroundLight = Color(0xFFF2F4F8),
        backgroundDark = Color(0xFF1E222A),
    ),
    RosePine(
        displayName = "Rosé Pine",
        primaryLight = Color(0xFF795FA3),
        primaryDark = Color(0xFFC4A7E7),
        secondaryLight = Color(0xFFB4637A),
        secondaryDark = Color(0xFFEBBCBA),
        tertiaryLight = Color(0xFF286983),
        tertiaryDark = Color(0xFF9CCFD8),
        backgroundLight = Color(0xFFFAF6F0),
        backgroundDark = Color(0xFF191724),
    ),
    TokyoNight(
        displayName = "Tokyo Night",
        primaryLight = Color(0xFF2E59B8),
        primaryDark = Color(0xFF7AA2F7),
        secondaryLight = Color(0xFF6B4FA8),
        secondaryDark = Color(0xFFBB9AF7),
        tertiaryLight = Color(0xFF2E7D5B),
        tertiaryDark = Color(0xFF73DACA),
        backgroundLight = Color(0xFFF3F4F9),
        backgroundDark = Color(0xFF16161E),
    ),
    Violet(
        displayName = "Violet",
        primaryLight = Color(0xFF5B2EC4),
        primaryDark = Color(0xFFB394FF),
        secondaryLight = Color(0xFFB82568),
        secondaryDark = Color(0xFFFF7EB3),
        tertiaryLight = Color(0xFF3347B0),
        tertiaryDark = Color(0xFF92A2FF),
        backgroundLight = Color(0xFFF9F6FF),
        backgroundDark = Color(0xFF110B18),
    ),
    Amber(
        displayName = "Amber",
        primaryLight = Color(0xFFB86800),
        primaryDark = Color(0xFFFFCA3A),
        secondaryLight = Color(0xFFC74E08),
        secondaryDark = Color(0xFFFFA566),
        tertiaryLight = Color(0xFF3A7828),
        tertiaryDark = Color(0xFF9FE084),
        backgroundLight = Color(0xFFFFFAF0),
        backgroundDark = Color(0xFF141009),
    ),
    Dracula(
        displayName = "Dracula",
        primaryLight = Color(0xFF6649B8),
        primaryDark = Color(0xFFBD93F9),
        secondaryLight = Color(0xFFB8337A),
        secondaryDark = Color(0xFFFF79C6),
        tertiaryLight = Color(0xFF1F8249),
        tertiaryDark = Color(0xFF50FA7B),
        backgroundLight = Color(0xFFF7F7FB),
        backgroundDark = Color(0xFF1E1F29),
    ),
    NeonLime(
        displayName = "Neon Lime",
        primaryLight = Color(0xFF4D7C0F),
        primaryDark = Color(0xFFC4F564),
        secondaryLight = Color(0xFF0F766E),
        secondaryDark = Color(0xFF64DFD3),
        tertiaryLight = Color(0xFFC2410C),
        tertiaryDark = Color(0xFFFF946B),
        backgroundLight = Color(0xFFF8FBF2),
        backgroundDark = Color(0xFF0E130B),
    ),
    DeepIndigo(
        displayName = "Deep Indigo",
        primaryLight = Color(0xFF3B38B0),
        primaryDark = Color(0xFF9E9BFF),
        secondaryLight = Color(0xFF4A5F8C),
        secondaryDark = Color(0xFFB4C8F5),
        tertiaryLight = Color(0xFF844EB8),
        tertiaryDark = Color(0xFFDFB5FF),
        backgroundLight = Color(0xFFF5F5FB),
        backgroundDark = Color(0xFF0D0D15),
    ),
    Monochrome(
        displayName = "Monochrome",
        primaryLight = Color(0xFF18181B),
        primaryDark = Color(0xFFF0F0F3),
        secondaryLight = Color(0xFF52525B),
        secondaryDark = Color(0xFFA1A1AA),
        tertiaryLight = Color(0xFF71717A),
        tertiaryDark = Color(0xFFD4D4D8),
        backgroundLight = Color(0xFFFAFAFA),
        backgroundDark = Color(0xFF0B0B0D),
    ),
    ChartreuseGunMetal(
        displayName = "Chartreuse",
        primaryLight = Color(0xFF0A5C66),
        primaryDark = Color(0xFFD4F857),
        secondaryLight = Color(0xFF526E11),
        secondaryDark = Color(0xFF5FA8B2),
        tertiaryLight = Color(0xFF2B6F78),
        tertiaryDark = Color(0xFF93D3DC),
        backgroundLight = Color(0xFFF7FAF6),
        backgroundDark = Color(0xFF0C1416),
    ),
    MaroonXanthous(
        displayName = "Maroon Gold",
        primaryLight = Color(0xFF8A0E26),
        primaryDark = Color(0xFFFF8292),
        secondaryLight = Color(0xFFB87908),
        secondaryDark = Color(0xFFFFCC5C),
        tertiaryLight = Color(0xFF855046),
        tertiaryDark = Color(0xFFE8B7AD),
        backgroundLight = Color(0xFFFFF6F6),
        backgroundDark = Color(0xFF170B0D),
    ),
    ButtermilkMidBlue(
        displayName = "Mid Blue",
        primaryLight = Color(0xFF2356C7),
        primaryDark = Color(0xFF85AEFF),
        secondaryLight = Color(0xFF9E771B),
        secondaryDark = Color(0xFFF5DFA0),
        tertiaryLight = Color(0xFF4A6899),
        tertiaryDark = Color(0xFFB2CAFA),
        backgroundLight = Color(0xFFFCFAF2),
        backgroundDark = Color(0xFF0E121A),
    ),
    LavenderVelvet(
        displayName = "Lavender Velvet",
        primaryLight = Color(0xFF4E3388),
        primaryDark = Color(0xFFD2C0FA),
        secondaryLight = Color(0xFF7B5EA7),
        secondaryDark = Color(0xFFB59CE6),
        tertiaryLight = Color(0xFF8C4F7E),
        tertiaryDark = Color(0xFFEBB5DD),
        backgroundLight = Color(0xFFF9F7FE),
        backgroundDark = Color(0xFF130F1C),
    ),
    SalmonMidGreen(
        displayName = "Coral Teal",
        primaryLight = Color(0xFFC84E35),
        primaryDark = Color(0xFFFF967D),
        secondaryLight = Color(0xFF06636B),
        secondaryDark = Color(0xFF5CD4DE),
        tertiaryLight = Color(0xFF4B7D76),
        tertiaryDark = Color(0xFFA2D9D1),
        backgroundLight = Color(0xFFFFF8F6),
        backgroundDark = Color(0xFF0D1516),
    );

    fun getLightColorScheme(): ColorScheme {
        val bg = backgroundLight
        val bgL = bg.toHsl().l.coerceIn(0.92f, 0.995f)

        val primary = primaryLight.ensureContrast(bg, 4.5f, darken = true)
        val onPrimary = bestOnColor(primaryLight, primaryDark, primary)
        val primaryContainer = primaryLight.tone(0.91f, saturationMultiplier = 0.56f)
        val onPrimaryContainer = primaryLight.tone(0.22f).ensureContrast(primaryContainer, 4.5f, darken = true)

        val secondary = secondaryLight.ensureContrast(bg, 4.5f, darken = true)
        val onSecondary = bestOnColor(secondaryLight, secondaryDark, secondary)
        val secondaryContainer = secondaryLight.tone(0.91f, saturationMultiplier = 0.50f)
        val onSecondaryContainer = secondaryLight.tone(0.22f).ensureContrast(secondaryContainer, 4.5f, darken = true)

        val tertiary = tertiaryLight.ensureContrast(bg, 4.5f, darken = true)
        val onTertiary = bestOnColor(tertiaryLight, tertiaryDark, tertiary)
        val tertiaryContainer = tertiaryLight.tone(0.91f, saturationMultiplier = 0.55f)
        val onTertiaryContainer = tertiaryLight.tone(0.22f).ensureContrast(tertiaryContainer, 4.5f, darken = true)

        val surfaceContainerLowest = Color.White
        val surfaceContainerLow = blendHueAndTone(bg, primaryLight, (bgL - 0.022f).coerceIn(0.90f, 0.975f), 0.10f)
        val surfaceContainer = blendHueAndTone(bg, primaryLight, (bgL - 0.042f).coerceIn(0.88f, 0.955f), 0.12f)
        val surfaceContainerHigh = blendHueAndTone(bg, primaryLight, (bgL - 0.064f).coerceIn(0.85f, 0.935f), 0.14f)
        val surfaceContainerHighest = blendHueAndTone(bg, primaryLight, (bgL - 0.088f).coerceIn(0.82f, 0.915f), 0.15f)
        val surfaceVariant = blendHueAndTone(bg, primaryLight, (bgL - 0.068f).coerceIn(0.85f, 0.93f), 0.15f)
        val outlineVariant = blendHueAndTone(bg, primaryLight, (bgL - 0.155f).coerceIn(0.76f, 0.86f), 0.16f)

        val onBackground = Color(0xFF19181D).ensureContrast(bg, 7f, darken = true)
        val onSurfaceVariant = Color(0xFF47444F).ensureContrast(surfaceVariant, 4.5f, darken = true)
        val outline = secondaryLight.tone(0.45f, saturationMultiplier = 0.28f).ensureContrast(bg, 3f, darken = true)

        return lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            error = Color(0xFFBA1A1A),
            onError = Color.White,
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF93000A),
            background = bg,
            onBackground = onBackground,
            surface = bg,
            onSurface = onBackground,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            outline = outline,
            outlineVariant = outlineVariant,
            inverseSurface = backgroundDark,
            inverseOnSurface = Color(0xFFF4EFF4),
            inversePrimary = primaryDark,
            surfaceContainerLowest = surfaceContainerLowest,
            surfaceContainerLow = surfaceContainerLow,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHighest,
        )
    }

    fun getDarkColorScheme(): ColorScheme {
        val bg = backgroundDark
        val bgL = bg.toHsl().l.coerceIn(0.03f, 0.20f)

        val primary = primaryDark.ensureContrast(bg, 4.5f, darken = false)
        val onPrimary = bestOnColor(primaryLight, primaryDark, primary)
        val primaryContainer = primaryDark.tone(0.24f, saturationMultiplier = 0.68f)
        val onPrimaryContainer = primaryDark.tone(0.92f).ensureContrast(primaryContainer, 4.5f, darken = false)

        val secondary = secondaryDark.ensureContrast(bg, 4.5f, darken = false)
        val onSecondary = bestOnColor(secondaryLight, secondaryDark, secondary)
        val secondaryContainer = secondaryDark.tone(0.23f, saturationMultiplier = 0.64f)
        val onSecondaryContainer = secondaryDark.tone(0.92f).ensureContrast(secondaryContainer, 4.5f, darken = false)

        val tertiary = tertiaryDark.ensureContrast(bg, 4.5f, darken = false)
        val onTertiary = bestOnColor(tertiaryLight, tertiaryDark, tertiary)
        val tertiaryContainer = tertiaryDark.tone(0.24f, saturationMultiplier = 0.68f)
        val onTertiaryContainer = tertiaryDark.tone(0.92f).ensureContrast(tertiaryContainer, 4.5f, darken = false)

        val surfaceContainerLowest = blendHueAndTone(bg, primaryDark, (bgL - 0.025f).coerceAtLeast(0.02f), 0.10f)
        val surfaceContainerLow = blendHueAndTone(bg, primaryDark, bgL + 0.030f, 0.11f)
        val surfaceContainer = blendHueAndTone(bg, primaryDark, bgL + 0.055f, 0.12f)
        val surfaceContainerHigh = blendHueAndTone(bg, primaryDark, bgL + 0.085f, 0.13f)
        val surfaceContainerHighest = blendHueAndTone(bg, primaryDark, bgL + 0.120f, 0.14f)
        val surfaceVariant = blendHueAndTone(bg, primaryDark, bgL + 0.095f, 0.15f)
        val outlineVariant = blendHueAndTone(bg, primaryDark, bgL + 0.165f, 0.14f)

        val onBackground = Color(0xFFECEAEF).ensureContrast(bg, 7f, darken = false)
        val onSurfaceVariant = Color(0xFFC9C5D0).ensureContrast(surfaceVariant, 4.5f, darken = false)
        val outline = secondaryDark.tone(0.60f, saturationMultiplier = 0.25f).ensureContrast(bg, 3f, darken = false)

        return darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
            background = bg,
            onBackground = onBackground,
            surface = bg,
            onSurface = onBackground,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            outline = outline,
            outlineVariant = outlineVariant,
            inverseSurface = backgroundLight,
            inverseOnSurface = Color(0xFF2E2D32),
            inversePrimary = primaryLight,
            surfaceContainerLowest = surfaceContainerLowest,
            surfaceContainerLow = surfaceContainerLow,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHighest,
        )
    }

    companion object {
        fun fromStoredName(raw: String?): AppTheme =
            entries.firstOrNull { it.name == raw } ?: Default
    }
}

/**
 * Applies a pure OLED black canvas with delicately stepped obsidian surface
 * containers subtly tinted by [primary] so elevated cards remain distinct.
 */
fun ColorScheme.withAmoledHierarchy(): ColorScheme {
    val obsidianBase = Color.Black
    val low = blendHueAndTone(obsidianBase, primary, tone = 0.062f, maxChroma = 0.09f)
    val base = blendHueAndTone(obsidianBase, primary, tone = 0.096f, maxChroma = 0.09f)
    val high = blendHueAndTone(obsidianBase, primary, tone = 0.132f, maxChroma = 0.09f)
    val highest = blendHueAndTone(obsidianBase, primary, tone = 0.172f, maxChroma = 0.09f)
    val variant = blendHueAndTone(obsidianBase, primary, tone = 0.140f, maxChroma = 0.09f)
    val outlineVar = blendHueAndTone(obsidianBase, primary, tone = 0.205f, maxChroma = 0.09f)
    return copy(
        background = obsidianBase,
        surface = obsidianBase,
        surfaceContainerLowest = obsidianBase,
        surfaceContainerLow = low,
        surfaceContainer = base,
        surfaceContainerHigh = high,
        surfaceContainerHighest = highest,
        surfaceVariant = variant,
        outlineVariant = outlineVar,
    )
}

@Composable
private fun ColorScheme.animateSmooth(): ColorScheme {
    val spec = VidMaxMotion.ColorGlideSpec
    val primary by animateColorAsState(this.primary, spec, label = "theme_primary")
    val onPrimary by animateColorAsState(this.onPrimary, spec, label = "theme_onPrimary")
    val primaryContainer by animateColorAsState(this.primaryContainer, spec, label = "theme_primaryContainer")
    val onPrimaryContainer by animateColorAsState(this.onPrimaryContainer, spec, label = "theme_onPrimaryContainer")
    val secondary by animateColorAsState(this.secondary, spec, label = "theme_secondary")
    val onSecondary by animateColorAsState(this.onSecondary, spec, label = "theme_onSecondary")
    val secondaryContainer by animateColorAsState(this.secondaryContainer, spec, label = "theme_secondaryContainer")
    val onSecondaryContainer by animateColorAsState(this.onSecondaryContainer, spec, label = "theme_onSecondaryContainer")
    val tertiary by animateColorAsState(this.tertiary, spec, label = "theme_tertiary")
    val onTertiary by animateColorAsState(this.onTertiary, spec, label = "theme_onTertiary")
    val tertiaryContainer by animateColorAsState(this.tertiaryContainer, spec, label = "theme_tertiaryContainer")
    val onTertiaryContainer by animateColorAsState(this.onTertiaryContainer, spec, label = "theme_onTertiaryContainer")
    val background by animateColorAsState(this.background, spec, label = "theme_background")
    val onBackground by animateColorAsState(this.onBackground, spec, label = "theme_onBackground")
    val surface by animateColorAsState(this.surface, spec, label = "theme_surface")
    val onSurface by animateColorAsState(this.onSurface, spec, label = "theme_onSurface")
    val surfaceVariant by animateColorAsState(this.surfaceVariant, spec, label = "theme_surfaceVariant")
    val onSurfaceVariant by animateColorAsState(this.onSurfaceVariant, spec, label = "theme_onSurfaceVariant")
    val surfaceContainerLowest by animateColorAsState(this.surfaceContainerLowest, spec, label = "theme_surfLowest")
    val surfaceContainerLow by animateColorAsState(this.surfaceContainerLow, spec, label = "theme_surfLow")
    val surfaceContainer by animateColorAsState(this.surfaceContainer, spec, label = "theme_surfContainer")
    val surfaceContainerHigh by animateColorAsState(this.surfaceContainerHigh, spec, label = "theme_surfHigh")
    val surfaceContainerHighest by animateColorAsState(this.surfaceContainerHighest, spec, label = "theme_surfHighest")
    val outline by animateColorAsState(this.outline, spec, label = "theme_outline")
    val outlineVariant by animateColorAsState(this.outlineVariant, spec, label = "theme_outlineVariant")

    return this.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        onTertiary = onTertiary,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        surfaceContainerLowest = surfaceContainerLowest,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        outline = outline,
        outlineVariant = outlineVariant,
    )
}

/**
 * Builds a [Typography] that overrides the font family of every Material 3
 * text style while keeping sizes, weights and spacing intact.
 */
private fun typographyWithFontFamily(fontFamily: FontFamily): Typography {
    val base = Typography()
    return base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = fontFamily),
        displayMedium = base.displayMedium.copy(fontFamily = fontFamily),
        displaySmall = base.displaySmall.copy(fontFamily = fontFamily),
        headlineLarge = base.headlineLarge.copy(fontFamily = fontFamily),
        headlineMedium = base.headlineMedium.copy(fontFamily = fontFamily),
        headlineSmall = base.headlineSmall.copy(fontFamily = fontFamily),
        titleLarge = base.titleLarge.copy(fontFamily = fontFamily),
        titleMedium = base.titleMedium.copy(fontFamily = fontFamily),
        titleSmall = base.titleSmall.copy(fontFamily = fontFamily),
        bodyLarge = base.bodyLarge.copy(fontFamily = fontFamily),
        bodyMedium = base.bodyMedium.copy(fontFamily = fontFamily),
        bodySmall = base.bodySmall.copy(fontFamily = fontFamily),
        labelLarge = base.labelLarge.copy(fontFamily = fontFamily),
        labelMedium = base.labelMedium.copy(fontFamily = fontFamily),
        labelSmall = base.labelSmall.copy(fontFamily = fontFamily),
    )
}

/**
 * Single Shapes token set tuned to clean modern panels (18dp menus, 24dp dialogs/sheets, pills).
 */
val VidMaxShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/**
 * Main App Theme Component.
 * Keeps Liquid Glass / Prismal rendering and smooth animated theme transitions intact
 * across all 26 themes, Light/Dark modes, Dynamic color, and AMOLED Black mode.
 */
@Composable
fun VidMaxTheme(
    appTheme: AppTheme = AppTheme.Default,
    useDarkTheme: Boolean = isSystemInDarkTheme(),
    amoledMode: Boolean = false,
    useGlassEffect: Boolean = isGlassEffectSupported(),
    appFontFamily: FontFamily = FontFamily.Default,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current

    val baseScheme = when {
        appTheme.isDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (useDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        useDarkTheme -> appTheme.getDarkColorScheme()
        else -> appTheme.getLightColorScheme()
    }
    val targetScheme = if (useDarkTheme && amoledMode) baseScheme.withAmoledHierarchy() else baseScheme
    val colorScheme = targetScheme.animateSmooth()

    val effectiveGlass = useGlassEffect && isGlassEffectSupported()
    CompositionLocalProvider(
        LocalPrismalDarkTheme provides useDarkTheme,
        LocalGlassEffectEnabled provides effectiveGlass
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typographyWithFontFamily(appFontFamily),
            shapes = VidMaxShapes,
            content = content
        )
    }
}
