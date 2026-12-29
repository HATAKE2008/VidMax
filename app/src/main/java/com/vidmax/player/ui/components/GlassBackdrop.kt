package com.vidmax.player.ui.components

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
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
 * Returns true on Android 12+ (API 31+), where hardware-accelerated GPU `RenderEffect`
 * backdrop blur is supported. Android 13+ (API 33+) additionally enables full AGSL
 * lens refraction and chromatic dispersion.
 */
fun isGlassEffectSupported(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * Whether Liquid Glass rendering is currently active for the UI hierarchy.
 * Automatically false on Android versions below 12 or when the user chooses Normal mode.
 */
val LocalGlassEffectEnabled = compositionLocalOf { isGlassEffectSupported() }

/**
 * Captures background content into a Prismal [PrismalGlassLayer] so floating Liquid Glass
 * surfaces outside the captured subtree can sample, blur, refract, and shade it in real time.
 * When [glassEnabled] is false, downstream components render clean solid Material surfaces
 * and offscreen backdrop recording is skipped completely.
 */
@Stable
class GlassBackdropState internal constructor(
    val prismalLayer: PrismalGlassLayer,
    val glassEnabled: Boolean,
)

/** Creates and remembers a [GlassBackdropState] backed by Prismal's [PrismalGlassLayer]. */
@Composable
fun rememberGlassBackdrop(backgroundColor: Color): GlassBackdropState {
    val currentBg by rememberUpdatedState(backgroundColor)
    val glassEnabled = LocalGlassEffectEnabled.current && isGlassEffectSupported()
    val onDraw: ContentDrawScope.() -> Unit = remember {
        {
            val bg = currentBg
            if (bg.isSpecified) drawRect(bg)
            drawContent()
        }
    }
    val layer = rememberPrismalGlassLayer(onDraw = onDraw)
    return remember(layer, glassEnabled) {
        GlassBackdropState(prismalLayer = layer, glassEnabled = glassEnabled)
    }
}

/**
 * Records this composable's content into [state] for downstream Prismal Liquid Glass surfaces.
 * Place on a sibling container behind the glass surface — never wrapping it.
 * No-ops when Normal mode is active or on devices without Android 12+ RenderEffect support.
 */
fun Modifier.glassBackdropSource(state: GlassBackdropState): Modifier =
    if (state.glassEnabled) this.prismalGlassLayer(state.prismalLayer) else this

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
 * AGSL lens refraction, chromatic dispersion, depth shadow, and directional specular rim,
 * or a clean solid Material capsule when Normal mode is active.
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
 * with AGSL lens refraction, specular rim, and depth shadow, or a clean solid
 * Material surface when Normal mode is active.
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
    if (!backdrop.glassEnabled) {
        val normalShape = if (cornerRadius.isSpecified) RoundedCornerShape(cornerRadius) else CircleShape
        return this
            .shadow(
                elevation = 6.dp,
                shape = normalShape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.22f else 0.08f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.34f else 0.14f),
            )
            .clip(normalShape)
            .background(fallbackColor)
            .border(
                width = 0.8.dp,
                color = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f),
                shape = normalShape,
            )
    }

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
 * - Android 13+ Glass mode with a [backdrop]: Prismal inverted progressive-blur AGSL shader.
 * - Normal mode with a [backdrop]: solid opaque header surface fading gently at its bottom lip.
 * - Android 12 Glass mode or status-bar-only scrim (`backdrop == null`): 5-stop vertical gradient.
 */
@Composable
fun GlassTopScrim(
    modifier: Modifier = Modifier,
    backgroundColor: Color = MaterialTheme.colorScheme.background,
    backdrop: GlassBackdropState? = null,
) {
    val glassActive = LocalGlassEffectEnabled.current && isGlassEffectSupported() && (backdrop?.glassEnabled ?: true)
    when {
        glassActive && backdrop != null && PrismalGlass.supportsAgslEffects -> {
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
        }
        !glassActive && backdrop != null -> {
            Box(
                modifier = modifier.background(
                    Brush.verticalGradient(
                        0.0f to backgroundColor,
                        0.85f to backgroundColor,
                        0.94f to backgroundColor.copy(alpha = 0.65f),
                        1.0f to Color.Transparent,
                    ),
                ),
            )
        }
        else -> {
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
}

/** Circular icon button: Liquid Glass [PrismalGlassButton] or solid Material circle in Normal mode. */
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

    if (!backdrop.glassEnabled) {
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(colors.surfaceContainerHigh)
                .border(
                    width = 0.8.dp,
                    color = colors.outlineVariant.copy(alpha = if (isDark) 0.30f else 0.45f),
                    shape = CircleShape,
                )
                .clickable(role = Role.Button, onClick = onClick)
                .semantics {
                    if (contentDescription != null) this.contentDescription = contentDescription
                },
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
        return
    }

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

/** Unified capsule toolbar pill for grouped monochrome top-bar actions (Liquid Glass or solid Material). */
@Composable
fun GlassActionGroupPill(
    backdrop: GlassBackdropState,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f

    if (!backdrop.glassEnabled) {
        Row(
            modifier = modifier
                .height(height)
                .clip(CircleShape)
                .background(colors.surfaceContainerHigh)
                .border(
                    width = 0.8.dp,
                    color = colors.outlineVariant.copy(alpha = if (isDark) 0.30f else 0.45f),
                    shape = CircleShape,
                )
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            content = content,
        )
        return
    }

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

/** Pill action/filter chip: Liquid Glass [PrismalGlassButton] or solid Material chip in Normal mode. */
@Composable
fun GlassPillChip(
    backdrop: GlassBackdropState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    height: Dp = 33.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Center,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f

    if (!backdrop.glassEnabled) {
        Row(
            modifier = modifier
                .height(height)
                .clip(CircleShape)
                .background(
                    if (selected) {
                        if (isDark) Color.White else colors.onSurface
                    } else {
                        colors.surfaceContainerHigh
                    },
                )
                .then(
                    if (!selected) {
                        Modifier.border(
                            width = 0.8.dp,
                            color = colors.outlineVariant.copy(alpha = if (isDark) 0.30f else 0.45f),
                            shape = CircleShape,
                        )
                    } else {
                        Modifier
                    },
                )
                .clickable(role = Role.Button, onClick = onClick)
                .padding(contentPadding),
            horizontalArrangement = horizontalArrangement,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
        return
    }

    val chipSurfaceUnselected = if (isDark) {
        Color(0xFF161820).copy(alpha = 0.42f)
    } else {
        colors.surfaceContainer.copy(alpha = 0.48f)
    }
    val chipShadow = Color.Black.copy(alpha = if (isDark) 0.22f else 0.09f)

    PrismalGlassButton(
        onClick = onClick,
        backdrop = backdrop.prismalLayer,
        modifier = modifier,
        height = height,
        blurRadius = 10.dp,
        refractionHeight = 8.dp,
        refractionAmount = 16.dp,
        chromaticAberration = 0.16f,
        saturation = 1.45f,
        pressLift = 2.5.dp,
        surfaceColor = if (selected) {
            if (isDark) Color.White.copy(alpha = 0.92f) else colors.onSurface
        } else {
            chipSurfaceUnselected
        },
        specular = { PrismalSpecular(width = 0.55.dp, alpha = if (isDark) 0.78f else 0.90f) },
        depthShadow = { PrismalDepthShadow(radius = 12.dp, offset = DpOffset(0.dp, 2.dp), color = chipShadow) },
        contentPadding = contentPadding,
        horizontalArrangement = horizontalArrangement,
        content = content,
    )
}

/**
 * Floating segmented mode switcher.
 *
 * Uses nested Prismal glass capture in Liquid Glass mode so the sliding 3D liquid-glass droplet
 * refracts both the underlying media backdrop and the translucent capsule shell without clipping;
 * renders a crisp solid Material 3 animated pill switcher in Normal mode.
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

    if (!backdrop.glassEnabled) {
        val count = segmentCount.coerceAtLeast(1)
        val clampedIndex = selectedIndex.coerceIn(0, count - 1)
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .height(height)
                .clip(CircleShape)
                .background(if (isDark) colors.surfaceContainer else colors.surfaceContainerHigh)
                .border(
                    width = 0.8.dp,
                    color = colors.outlineVariant.copy(alpha = if (isDark) 0.30f else 0.45f),
                    shape = CircleShape,
                )
                .padding(3.5.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val segmentWidth = maxWidth / count
            val indicatorOffset by animateDpAsState(
                targetValue = segmentWidth * clampedIndex,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                label = "normalSegOffset",
            )
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(if (isDark) colors.surfaceContainerHighest else colors.surface)
                    .border(
                        width = 0.8.dp,
                        color = if (isDark) Color.White.copy(alpha = 0.12f)
                        else colors.outlineVariant.copy(alpha = 0.38f),
                        shape = CircleShape,
                    ),
            )
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(segmentCount) { index ->
                    val isSelected = index == selectedIndex
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .selectable(
                                selected = isSelected,
                                interactionSource = null,
                                indication = null,
                                role = Role.Tab,
                                onClick = { if (!isSelected) onSelected(index) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        segmentContent(index, isSelected)
                    }
                }
            }
        }
        return
    }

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

/**
 * Morphing hero transport button (e.g. Play / Pause pill) that renders as a tinted
 * Prismal Liquid Glass control when Liquid Glass is active or a crisp elevated
 * Material 3 button in Normal mode / Android < 12.
 */
@Composable
fun GlassMorphHeroButton(
    backdrop: GlassBackdropState,
    onClick: () -> Unit,
    cornerRadius: Dp,
    accentColor: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    height: Dp = 68.dp,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f

    if (!backdrop.glassEnabled) {
        val shape = RoundedCornerShape(cornerRadius)
        Box(
            modifier = modifier
                .height(height)
                .shadow(
                    elevation = 10.dp,
                    shape = shape,
                    ambientColor = accentColor.copy(alpha = 0.35f),
                    spotColor = accentColor.copy(alpha = 0.35f),
                )
                .clip(shape)
                .background(accentColor)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics {
                    if (contentDescription != null) this.contentDescription = contentDescription
                },
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
        return
    }

    PrismalGlassButton(
        onClick = onClick,
        backdrop = backdrop.prismalLayer,
        modifier = modifier
            .height(height)
            .semantics {
                if (contentDescription != null) this.contentDescription = contentDescription
            },
        height = height,
        blurRadius = 14.dp,
        refractionHeight = 12.dp,
        refractionAmount = 22.dp,
        chromaticAberration = 0.18f,
        saturation = 1.45f,
        pressLift = 3.dp,
        shape = { PrismalRoundedRectangle(cornerRadius) },
        surfaceColor = accentColor.copy(alpha = if (isDark) 0.72f else 0.84f),
        specular = {
            PrismalSpecular(
                width = 0.7.dp,
                alpha = 0.95f,
            )
        },
        depthShadow = {
            PrismalDepthShadow(
                radius = 18.dp,
                offset = DpOffset(0.dp, 4.dp),
                color = accentColor.copy(alpha = if (isDark) 0.42f else 0.28f),
            )
        },
        contentPadding = PaddingValues(0.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

/**
 * Tactile squircle dock button for player function rails that renders as a live
 * Prismal Liquid Glass tile when Liquid Glass is active or a solid Material 3
 * squircle button in Normal mode / Android < 12.
 */
@Composable
fun GlassSquircleDockButton(
    backdrop: GlassBackdropState,
    onClick: () -> Unit,
    active: Boolean,
    activeTint: Color,
    normalActiveBg: Color,
    normalInactiveBg: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    height: Dp = 46.dp,
    cornerRadius: Dp = 15.dp,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f

    if (!backdrop.glassEnabled) {
        val shape = RoundedCornerShape(cornerRadius)
        Box(
            modifier = modifier
                .height(height)
                .clip(shape)
                .background(if (active) normalActiveBg else normalInactiveBg)
                .border(
                    width = 0.8.dp,
                    color = if (active) {
                        activeTint.copy(alpha = 0.38f)
                    } else {
                        colors.outlineVariant.copy(alpha = if (isDark) 0.30f else 0.45f)
                    },
                    shape = shape,
                )
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics {
                    if (contentDescription != null) this.contentDescription = contentDescription
                },
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
        return
    }

    PrismalGlassButton(
        onClick = { if (enabled) onClick() },
        backdrop = backdrop.prismalLayer,
        modifier = modifier
            .height(height)
            .semantics {
                if (contentDescription != null) this.contentDescription = contentDescription
            },
        height = height,
        blurRadius = 12.dp,
        refractionHeight = 9.dp,
        refractionAmount = 18.dp,
        chromaticAberration = 0.18f,
        saturation = 1.45f,
        pressLift = if (enabled) 2.5.dp else 0.dp,
        shape = { PrismalRoundedRectangle(cornerRadius) },
        surfaceColor = if (active) {
            activeTint.copy(alpha = if (isDark) 0.34f else 0.28f)
        } else {
            if (isDark) Color(0xFF161820).copy(alpha = 0.44f)
            else colors.surfaceContainer.copy(alpha = 0.50f)
        },
        specular = {
            PrismalSpecular(
                width = if (active) 0.7.dp else 0.58.dp,
                alpha = if (active) 0.96f else if (isDark) 0.82f else 0.92f,
            )
        },
        depthShadow = {
            PrismalDepthShadow(
                radius = 14.dp,
                offset = DpOffset(0.dp, 3.dp),
                color = if (active) {
                    activeTint.copy(alpha = 0.26f)
                } else {
                    Color.Black.copy(alpha = if (isDark) 0.22f else 0.09f)
                },
            )
        },
        contentPadding = PaddingValues(0.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

