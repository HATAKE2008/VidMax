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

/**
 * Handcrafted Joyride dark palette: pure OLED black canvas with #222225 panels
 * and electric Joyride blue (#459DFF) accents.
 */
val JoyrideDarkColorScheme: ColorScheme = darkColorScheme(
    primary = JoyrideBlue,
    onPrimary = Color(0xFF001B3E),
    primaryContainer = Color(0xFF0E2A57),
    onPrimaryContainer = Color(0xFFD6EBFF),
    secondary = JoyrideCyan,
    onSecondary = Color(0xFF002336),
    secondaryContainer = Color(0xFF132C44),
    onSecondaryContainer = Color(0xFFCBEFFF),
    tertiary = JoyridePearl,
    onTertiary = Color(0xFF161B33),
    tertiaryContainer = Color(0xFF242A45),
    onTertiaryContainer = JoyridePearlLight,
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF3D0A0E),
    errorContainer = Color(0xFF5C1116),
    onErrorContainer = Color(0xFFFFDAD6),
    background = JoyrideDarkBg,
    onBackground = JoyrideDarkInk,
    surface = JoyrideDarkBg,
    onSurface = JoyrideDarkInk,
    surfaceVariant = JoyrideDarkPanel,
    onSurfaceVariant = JoyrideDarkMuted,
    outline = Color(0xFF6E6E75),
    outlineVariant = JoyrideDarkDivider,
    inverseSurface = JoyrideLightSurface,
    inverseOnSurface = JoyrideLightInk,
    inversePrimary = JoyrideBlueLight,
    surfaceContainerLowest = JoyrideDarkBg,
    surfaceContainerLow = JoyrideDarkSurfaceLow,
    surfaceContainer = JoyrideDarkSurface,
    surfaceContainerHigh = JoyrideDarkPanel,
    surfaceContainerHighest = JoyrideDarkSurfaceHighest,
)

/**
 * Companion studio-light palette for Joyride with high-contrast electric blue
 * (#006BE6) and crisp neutral surfaces.
 */
val JoyrideLightColorScheme: ColorScheme = lightColorScheme(
    primary = JoyrideBlueLight,
    onPrimary = White,
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = Color(0xFF052659),
    secondary = JoyrideRoyal,
    onSecondary = White,
    secondaryContainer = Color(0xFFDFF4FF),
    onSecondaryContainer = Color(0xFF083048),
    tertiary = Color(0xFF4A5A96),
    onTertiary = White,
    tertiaryContainer = JoyridePearlLight,
    onTertiaryContainer = JoyrideLightInk,
    error = Color(0xFFBA1A1A),
    onError = White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    background = JoyrideLightBg,
    onBackground = JoyrideLightInk,
    surface = JoyrideLightBg,
    onSurface = JoyrideLightInk,
    surfaceVariant = JoyrideLightSurfaceHigh,
    onSurfaceVariant = JoyrideLightMuted,
    outline = Color(0xFF7A8090),
    outlineVariant = JoyrideLightDivider,
    inverseSurface = JoyrideDarkPanel,
    inverseOnSurface = JoyrideDarkInk,
    inversePrimary = JoyrideBlue,
    surfaceContainerLowest = JoyrideLightSurface,
    surfaceContainerLow = JoyrideLightSurfaceLow,
    surfaceContainer = JoyrideLightSurface,
    surfaceContainerHigh = JoyrideLightSurfaceHigh,
    surfaceContainerHighest = JoyrideLightSurfaceHighest,
)

/**
 * VidMax now offers two curated themes — Joyride (default) and Dynamic (Material You on Android 12+).
 * All legacy stored theme names gracefully migrate to [Joyride].
 */
enum class AppTheme(val isDynamic: Boolean = false) {
    Joyride(isDynamic = false),
    Dynamic(isDynamic = true);

    fun getDarkColorScheme(): ColorScheme = JoyrideDarkColorScheme
    fun getLightColorScheme(): ColorScheme = JoyrideLightColorScheme

    companion object {
        fun fromStoredName(raw: String?): AppTheme = when (raw) {
            Dynamic.name -> Dynamic
            else -> Joyride
        }
    }
}

@Composable
private fun ColorScheme.animateJoyride(): ColorScheme {
    val spec = JoyrideMotion.ColorGlideSpec
    val primary by animateColorAsState(this.primary, spec, label = "joy_primary")
    val onPrimary by animateColorAsState(this.onPrimary, spec, label = "joy_onPrimary")
    val primaryContainer by animateColorAsState(this.primaryContainer, spec, label = "joy_primaryContainer")
    val onPrimaryContainer by animateColorAsState(this.onPrimaryContainer, spec, label = "joy_onPrimaryContainer")
    val secondary by animateColorAsState(this.secondary, spec, label = "joy_secondary")
    val onSecondary by animateColorAsState(this.onSecondary, spec, label = "joy_onSecondary")
    val secondaryContainer by animateColorAsState(this.secondaryContainer, spec, label = "joy_secondaryContainer")
    val onSecondaryContainer by animateColorAsState(this.onSecondaryContainer, spec, label = "joy_onSecondaryContainer")
    val tertiary by animateColorAsState(this.tertiary, spec, label = "joy_tertiary")
    val onTertiary by animateColorAsState(this.onTertiary, spec, label = "joy_onTertiary")
    val tertiaryContainer by animateColorAsState(this.tertiaryContainer, spec, label = "joy_tertiaryContainer")
    val onTertiaryContainer by animateColorAsState(this.onTertiaryContainer, spec, label = "joy_onTertiaryContainer")
    val background by animateColorAsState(this.background, spec, label = "joy_background")
    val onBackground by animateColorAsState(this.onBackground, spec, label = "joy_onBackground")
    val surface by animateColorAsState(this.surface, spec, label = "joy_surface")
    val onSurface by animateColorAsState(this.onSurface, spec, label = "joy_onSurface")
    val surfaceVariant by animateColorAsState(this.surfaceVariant, spec, label = "joy_surfaceVariant")
    val onSurfaceVariant by animateColorAsState(this.onSurfaceVariant, spec, label = "joy_onSurfaceVariant")
    val surfaceContainerLowest by animateColorAsState(this.surfaceContainerLowest, spec, label = "joy_surfLowest")
    val surfaceContainerLow by animateColorAsState(this.surfaceContainerLow, spec, label = "joy_surfLow")
    val surfaceContainer by animateColorAsState(this.surfaceContainer, spec, label = "joy_surfContainer")
    val surfaceContainerHigh by animateColorAsState(this.surfaceContainerHigh, spec, label = "joy_surfHigh")
    val surfaceContainerHighest by animateColorAsState(this.surfaceContainerHighest, spec, label = "joy_surfHighest")
    val outline by animateColorAsState(this.outline, spec, label = "joy_outline")
    val outlineVariant by animateColorAsState(this.outlineVariant, spec, label = "joy_outlineVariant")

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
 * Single Shapes token set tuned to Joyride's clean panels (18dp menus, 24dp dialogs/sheets, pills).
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
 * Keeps Liquid Glass / Prismal rendering intact across Dark, Light, and Dynamic modes.
 */
@Composable
fun VidMaxTheme(
    appTheme: AppTheme = AppTheme.Joyride,
    useDarkTheme: Boolean = isSystemInDarkTheme(),
    useGlassEffect: Boolean = isGlassEffectSupported(),
    appFontFamily: FontFamily = FontFamily.Default,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current

    val targetScheme = when {
        appTheme.isDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (useDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        useDarkTheme -> JoyrideDarkColorScheme
        else -> JoyrideLightColorScheme
    }
    val colorScheme = targetScheme.animateJoyride()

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
