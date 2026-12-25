package com.vidmax.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.styropyr0.prismal.PrismalGlass
import com.styropyr0.prismal.components.LocalPrismalParentGlassLayer
import com.styropyr0.prismal.components.PrismalGlassButton
import com.styropyr0.prismal.components.PrismalSegmentedControl
import com.styropyr0.prismal.depth.PrismalDepthInset
import com.styropyr0.prismal.depth.PrismalDepthShadow
import com.styropyr0.prismal.drawPlainPrismalGlass
import com.styropyr0.prismal.drawPrismalGlass
import com.styropyr0.prismal.effects.applyPrismalGlassEffects
import com.styropyr0.prismal.effects.prismalGradientGlass
import com.styropyr0.prismal.shapes.PrismalCapsule
import com.styropyr0.prismal.shapes.PrismalRoundedRectangle
import com.styropyr0.prismal.sources.PrismalGlassLayer
import com.styropyr0.prismal.sources.prismalGlassLayer
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer
import com.styropyr0.prismal.specular.PrismalSpecular

/**
 * Captures background content into a Prismal [PrismalGlassLayer] so floating Liquid Glass
 * surfaces outside the captured subtree can sample, blur, refract, and shade it in real time.
 */
@Stable
class GlassBackdropState internal constructor(
    val prismalLayer: PrismalGlassLayer,
)

/** Creates and remembers a [GlassBackdropState] backed by Prismal's [PrismalGlassLayer]. */
@Composable
fun rememberGlassBackdrop(backgroundColor: Color): GlassBackdropState {
    val currentBg by rememberUpdatedState(backgroundColor)
    val onDraw: ContentDrawScope.() -> Unit = remember {
        {
            val bg = currentBg
            if (bg.isSpecified) drawRect(bg)
            drawContent()
        }
    }
    val layer = rememberPrismalGlassLayer(onDraw = onDraw)
    return remember(layer) { GlassBackdropState(prismalLayer = layer) }
}

/**
 * Records this composable's content into [state] for downstream Prismal Liquid Glass surfaces.
 * Place on a sibling container behind the glass surface — never wrapping it.
 */
fun Modifier.glassBackdropSource(state: GlassBackdropState): Modifier =
    this.prismalGlassLayer(state.prismalLayer)

/** Specular and lens refraction configuration for Prismal Liquid Glass surfaces. */
@Immutable
data class GlassEdgeStrokeConfig(
    val width: Dp,
    val specularAlpha: Float,
    val refractionHeight: Dp,
    val refractionAmount: Dp,
    val chromaticAberration: Float,
)

/** Preset Prismal optical tokens for floating glass capsules, cards, controls, and pills. */
object GlassEdgeStrokes {
    val CapsuleDark = GlassEdgeStrokeConfig(
        width = 0.65.dp,
        specularAlpha = 0.85f,
        refractionHeight = 13.dp,
        refractionAmount = 24.dp,
        chromaticAberration = 0.16f,
    )

    val CapsuleLight = GlassEdgeStrokeConfig(
        width = 0.65.dp,
        specularAlpha = 0.95f,
        refractionHeight = 13.dp,
        refractionAmount = 24.dp,
        chromaticAberration = 0.16f,
    )

    val IndicatorDark = GlassEdgeStrokeConfig(
        width = 0.55.dp,
        specularAlpha = 0.65f,
        refractionHeight = 10.dp,
        refractionAmount = 18.dp,
        chromaticAberration = 0.22f,
    )

    val IndicatorLight = GlassEdgeStrokeConfig(
        width = 0.55.dp,
        specularAlpha = 0.80f,
        refractionHeight = 10.dp,
        refractionAmount = 18.dp,
        chromaticAberration = 0.22f,
    )

    val ControlDark = GlassEdgeStrokeConfig(
        width = 0.60.dp,
        specularAlpha = 0.80f,
        refractionHeight = 11.dp,
        refractionAmount = 22.dp,
        chromaticAberration = 0.18f,
    )

    val ControlLight = GlassEdgeStrokeConfig(
        width = 0.60.dp,
        specularAlpha = 0.92f,
        refractionHeight = 11.dp,
        refractionAmount = 22.dp,
        chromaticAberration = 0.18f,
    )
}

/**
 * Renders a live Prismal Liquid Glass backdrop clipped to a capsule shape with
 * AGSL lens refraction, chromatic dispersion, depth shadow, and directional specular rim.
 */
fun Modifier.glassCapsuleBackdrop(
    backdrop: GlassBackdropState,
    isDark: Boolean,
    fallbackColor: Color,
    blurRadius: Dp = 20.dp,
    stroke: GlassEdgeStrokeConfig,
    glossAlpha: Float = 1f,
): Modifier = glassSurfaceBackdrop(
    backdrop = backdrop,
    isDark = isDark,
    fallbackColor = fallbackColor,
    cornerRadius = Dp.Unspecified,
    blurRadius = blurRadius,
    stroke = stroke,
    glossAlpha = glossAlpha,
)

/**
 * Renders a live Prismal Liquid Glass backdrop clipped to a capsule
 * ([cornerRadius] = [Dp.Unspecified]) or continuous-curvature rounded rectangle,
 * with AGSL lens refraction, specular rim, and depth shadow.
 */
fun Modifier.glassSurfaceBackdrop(
    backdrop: GlassBackdropState,
    isDark: Boolean,
    fallbackColor: Color,
    cornerRadius: Dp = Dp.Unspecified,
    blurRadius: Dp = 20.dp,
    stroke: GlassEdgeStrokeConfig,
    glossAlpha: Float = 1f,
): Modifier {
    val clampedGloss = glossAlpha.coerceIn(0f, 1.5f)
    val effectiveBlur = (blurRadius * 0.58f).coerceIn(6.dp, 16.dp)
    val shape = if (cornerRadius.isSpecified) {
        PrismalRoundedRectangle(cornerRadius)
    } else {
        PrismalCapsule()
    }
    val surfaceFill = if (isDark) {
        Color(0xFF161820).copy(alpha = (0.44f * clampedGloss).coerceIn(0.18f, 0.72f))
    } else {
        fallbackColor.copy(alpha = (0.50f * clampedGloss).coerceIn(0.24f, 0.76f))
    }
    val shadowColor = Color.Black.copy(alpha = if (isDark) 0.24f else 0.10f)

    return this.drawPrismalGlass(
        backdrop = backdrop.prismalLayer,
        shape = { shape },
        effects = {
            applyPrismalGlassEffects(
                density = this,
                adaptiveLuminance = false,
                luminance = 0.5f,
                blurRadiusPx = effectiveBlur.toPx(),
                refractionHeightPx = stroke.refractionHeight.toPx(),
                refractionAmountPx = stroke.refractionAmount.toPx(),
                saturation = 1.45f,
                chromaticAberration = stroke.chromaticAberration,
                useVibrancy = true,
            )
        },
        specular = {
            PrismalSpecular(
                width = stroke.width,
                alpha = stroke.specularAlpha,
            )
        },
        depthShadow = {
            PrismalDepthShadow(
                radius = 18.dp,
                offset = DpOffset(0.dp, 4.dp),
                color = shadowColor,
            )
        },
        depthInset = {
            PrismalDepthInset(
                radius = 10.dp,
                color = if (isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.22f),
                alpha = 0.55f,
            )
        },
        onDrawSurface = {
            drawRect(surfaceFill)
        },
    )
}

/**
 * Progressive Liquid Glass top scrim so scrolling content melts cleanly behind
 * the transparent status bar and floating header controls.
 *
 * On Android 13+ with a [backdrop], uses Prismal's inverted progressive-blur AGSL shader
 * paired with a gentle readability veil; falls back to an eased 5-stop vertical scrim on
 * older Android versions or when [backdrop] is null.
 */
@Composable
fun GlassTopScrim(
    modifier: Modifier = Modifier,
    backgroundColor: Color = MaterialTheme.colorScheme.background,
    backdrop: GlassBackdropState? = null,
) {
    if (backdrop != null && PrismalGlass.supportsAgslEffects) {
        Box(modifier = modifier) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawPlainPrismalGlass(
                        backdrop = backdrop.prismalLayer,
                        shape = { RectangleShape },
                        effects = {
                            prismalGradientGlass(
                                density = this,
                                adaptiveLuminance = false,
                                luminance = 0.5f,
                                blurRadiusPx = 18.dp.toPx(),
                                refractionHeightPx = 0f,
                                refractionAmountPx = 0f,
                                blurFadeStart = 0f,
                                blurFadeEnd = 0.72f,
                                tint = backgroundColor.copy(alpha = 0.50f),
                                tintIntensity = 0.65f,
                                invertVertical = true,
                            )
                        },
                    ),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to backgroundColor.copy(alpha = 0.58f),
                            0.42f to backgroundColor.copy(alpha = 0.30f),
                            0.78f to backgroundColor.copy(alpha = 0.08f),
                            1.0f to Color.Transparent,
                        ),
                    ),
            )
        }
    } else {
        Box(
            modifier = modifier.background(
                Brush.verticalGradient(
                    0.0f to backgroundColor.copy(alpha = 0.86f),
                    0.36f to backgroundColor.copy(alpha = 0.66f),
                    0.68f to backgroundColor.copy(alpha = 0.30f),
                    0.88f to backgroundColor.copy(alpha = 0.08f),
                    1.0f to Color.Transparent,
                ),
            ),
        )
    }
}

/** Circular Liquid Glass icon button powered by [PrismalGlassButton] with live refraction & press lift. */
@Composable
fun GlassCircleButton(
    backdrop: GlassBackdropState,
    onClick: () -> Unit,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f

    PrismalGlassButton(
        onClick = onClick,
        backdrop = backdrop.prismalLayer,
        modifier = modifier
            .size(size)
            .semantics {
                if (contentDescription != null) this.contentDescription = contentDescription
            },
        height = null,
        blurRadius = 12.dp,
        refractionHeight = 10.dp,
        refractionAmount = 20.dp,
        chromaticAberration = 0.18f,
        saturation = 1.45f,
        pressLift = 3.dp,
        shape = { PrismalCapsule() },
        surfaceColor = if (isDark) {
            Color(0xFF161820).copy(alpha = 0.42f)
        } else {
            colors.surfaceContainer.copy(alpha = 0.48f)
        },
        specular = {
            PrismalSpecular(
                width = 0.6.dp,
                alpha = if (isDark) 0.82f else 0.94f,
            )
        },
        depthShadow = {
            PrismalDepthShadow(
                radius = 14.dp,
                offset = DpOffset(0.dp, 3.dp),
                color = Color.Black.copy(alpha = if (isDark) 0.24f else 0.10f),
            )
        },
        contentPadding = PaddingValues(0.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

/** Unified capsule Liquid Glass toolbar pill for grouped monochrome top-bar actions. */
@Composable
fun GlassActionGroupPill(
    backdrop: GlassBackdropState,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f

    Row(
        modifier = modifier
            .height(height)
            .drawPrismalGlass(
                backdrop = backdrop.prismalLayer,
                shape = { PrismalCapsule() },
                effects = {
                    applyPrismalGlassEffects(
                        density = this,
                        adaptiveLuminance = false,
                        luminance = 0.5f,
                        blurRadiusPx = 12.dp.toPx(),
                        refractionHeightPx = 11.dp.toPx(),
                        refractionAmountPx = 22.dp.toPx(),
                        saturation = 1.45f,
                        chromaticAberration = 0.18f,
                        useVibrancy = true,
                    )
                },
                specular = {
                    PrismalSpecular(
                        width = 0.6.dp,
                        alpha = if (isDark) 0.82f else 0.94f,
                    )
                },
                depthShadow = {
                    PrismalDepthShadow(
                        radius = 14.dp,
                        offset = DpOffset(0.dp, 3.dp),
                        color = Color.Black.copy(alpha = if (isDark) 0.24f else 0.10f),
                    )
                },
                onDrawSurface = {
                    drawRect(
                        if (isDark) Color(0xFF161820).copy(alpha = 0.42f)
                        else colors.surfaceContainer.copy(alpha = 0.48f),
                    )
                },
            )
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        content = content,
    )
}

/**
 * Floating Liquid Glass segmented mode switcher powered by [PrismalSegmentedControl].
 *
 * Uses nested Prismal glass capture so the sliding 3D liquid-glass droplet refracts
 * both the underlying media backdrop and the translucent capsule shell without clipping.
 */
@Composable
fun PrismalLiquidSegmentedBar(
    backdrop: GlassBackdropState,
    segmentCount: Int,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    segmentContent: @Composable (index: Int, isSelected: Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val panelLayer = rememberPrismalGlassLayer()
    panelLayer.readSamplingState()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawPrismalGlass(
                    backdrop = backdrop.prismalLayer,
                    shape = { PrismalCapsule() },
                    effects = {
                        applyPrismalGlassEffects(
                            density = this,
                            adaptiveLuminance = false,
                            luminance = 0.5f,
                            blurRadiusPx = 12.dp.toPx(),
                            refractionHeightPx = 13.dp.toPx(),
                            refractionAmountPx = 24.dp.toPx(),
                            saturation = 1.45f,
                            chromaticAberration = 0.16f,
                            useVibrancy = true,
                        )
                    },
                    specular = {
                        PrismalSpecular(
                            width = 0.65.dp,
                            alpha = if (isDark) 0.85f else 0.95f,
                        )
                    },
                    depthShadow = {
                        PrismalDepthShadow(
                            radius = 18.dp,
                            offset = DpOffset(0.dp, 4.dp),
                            color = Color.Black.copy(alpha = if (isDark) 0.24f else 0.10f),
                        )
                    },
                    nestedGlassSource = panelLayer,
                    onDrawSurface = {
                        drawRect(
                            if (isDark) Color(0xFF161820).copy(alpha = 0.44f)
                            else colors.surfaceContainer.copy(alpha = 0.50f),
                        )
                    },
                ),
        )

        CompositionLocalProvider(LocalPrismalParentGlassLayer provides panelLayer) {
            PrismalSegmentedControl(
                segmentCount = segmentCount,
                selectedIndex = selectedIndex,
                onSelected = onSelected,
                backdrop = backdrop.prismalLayer,
                trackColor = Color.Transparent,
                thumbColor = if (isDark) {
                    Color.White.copy(alpha = 0.16f)
                } else {
                    Color.White.copy(alpha = 0.85f)
                },
                height = height,
                magnification = 1.12f,
                dropletTrackScale = 0.92f,
                chromaticAberration = 0.32f,
                segmentContent = segmentContent,
            )
        }
    }
}
