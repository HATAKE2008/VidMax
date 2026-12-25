package com.vidmax.player.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Captures background content into a [GraphicsLayer] so floating glass surfaces
 * outside the captured subtree can sample, blur and shade it in real time.
 */
@Stable
class GlassBackdropState internal constructor(
    val graphicsLayer: GraphicsLayer,
    internal val backgroundColor: () -> Color,
) {
    internal var sourceCoordinates: LayoutCoordinates? by mutableStateOf(null)
    internal var isRecording: Boolean = false
}

/** Creates and remembers a [GlassBackdropState] backed by a Compose [GraphicsLayer]. */
@Composable
fun rememberGlassBackdrop(backgroundColor: Color): GlassBackdropState {
    val graphicsLayer = rememberGraphicsLayer()
    val currentBg by rememberUpdatedState(backgroundColor)
    return remember(graphicsLayer) {
        GlassBackdropState(
            graphicsLayer = graphicsLayer,
            backgroundColor = { currentBg },
        )
    }
}

/**
 * Records this composable's content into [state] for downstream glass surfaces.
 * Place on a sibling container behind the glass surface — never wrapping it.
 */
fun Modifier.glassBackdropSource(state: GlassBackdropState): Modifier =
    this then GlassBackdropSourceElement(state)

private class GlassBackdropSourceElement(
    val state: GlassBackdropState,
) : ModifierNodeElement<GlassBackdropSourceNode>() {
    override fun create(): GlassBackdropSourceNode = GlassBackdropSourceNode(state)

    override fun update(node: GlassBackdropSourceNode) {
        node.updateState(state)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glassBackdropSource"
        properties["state"] = state
    }

    override fun equals(other: Any?): Boolean =
        this === other || (other is GlassBackdropSourceElement && other.state === state)

    override fun hashCode(): Int = state.hashCode()
}

private class GlassBackdropSourceNode(
    private var state: GlassBackdropState,
) : Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode {

    private var ownCoordinates: LayoutCoordinates? = null

    fun updateState(newState: GlassBackdropState) {
        if (state === newState) return
        if (state.sourceCoordinates === ownCoordinates) {
            state.sourceCoordinates = null
        }
        state = newState
        state.sourceCoordinates = ownCoordinates?.takeIf { it.isAttached }
        invalidateDraw()
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        ownCoordinates = coordinates
        if (coordinates.isAttached) {
            state.sourceCoordinates = coordinates
        }
    }

    override fun onDetach() {
        if (state.sourceCoordinates === ownCoordinates) {
            state.sourceCoordinates = null
        }
        ownCoordinates = null
    }

    override fun ContentDrawScope.draw() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || size.width <= 0f || size.height <= 0f) {
            drawContent()
            return
        }
        state.isRecording = true
        try {
            val outerDensity = drawContext.density
            state.graphicsLayer.record {
                drawContext.density = outerDensity
                val bg = state.backgroundColor()
                if (bg.isSpecified) drawRect(bg)
                this@draw.drawContent()
            }
        } finally {
            state.isRecording = false
        }
        drawLayer(state.graphicsLayer)
    }
}

/** Directional light contributing to a glass surface's hemispheric specular rim. */
@Immutable
data class GlassEdgeLight(
    val x: Float,
    val y: Float,
    val z: Float,
    val color: Color = Color.White,
    val intensity: Float = 1f,
)

/** Specular rim configuration tuned for iPhone Liquid Glass edge refraction. */
@Immutable
data class GlassEdgeStrokeConfig(
    val width: Dp,
    val bevel: Dp,
    val color: Color,
    val primary: GlassEdgeLight,
    val secondary: GlassEdgeLight,
)

/** Preset edge strokes for floating glass capsules, rounded cards, controls, and selection pills. */
object GlassEdgeStrokes {
    val CapsuleDark = GlassEdgeStrokeConfig(
        width = 0.95.dp,
        bevel = 1.6.dp,
        color = Color.White.copy(alpha = 0.18f),
        primary = GlassEdgeLight(0.18f, 0.44f, 0f, Color.White.copy(alpha = 0.72f)),
        secondary = GlassEdgeLight(0.76f, 0.88f, 0f, Color.White.copy(alpha = 0.44f)),
    )

    val CapsuleLight = GlassEdgeStrokeConfig(
        width = 0.95.dp,
        bevel = 1.6.dp,
        color = Color.White.copy(alpha = 0.30f),
        primary = GlassEdgeLight(0.18f, 0.44f, 0f, Color.White.copy(alpha = 0.85f)),
        secondary = GlassEdgeLight(0.76f, 0.88f, 0f, Color.White.copy(alpha = 0.48f)),
    )

    val IndicatorDark = GlassEdgeStrokeConfig(
        width = 0.80.dp,
        bevel = 1.3.dp,
        color = Color.White.copy(alpha = 0.14f),
        primary = GlassEdgeLight(0.18f, 0.44f, 0f, Color.White.copy(alpha = 0.48f)),
        secondary = GlassEdgeLight(0.76f, 0.88f, 0f, Color.White.copy(alpha = 0.26f)),
    )

    val IndicatorLight = GlassEdgeStrokeConfig(
        width = 0.80.dp,
        bevel = 1.3.dp,
        color = Color.White.copy(alpha = 0.22f),
        primary = GlassEdgeLight(0.18f, 0.44f, 0f, Color.White.copy(alpha = 0.72f)),
        secondary = GlassEdgeLight(0.76f, 0.88f, 0f, Color.White.copy(alpha = 0.36f)),
    )

    val ControlDark = GlassEdgeStrokeConfig(
        width = 0.90.dp,
        bevel = 1.4.dp,
        color = Color.White.copy(alpha = 0.17f),
        primary = GlassEdgeLight(0.18f, 0.44f, 0f, Color.White.copy(alpha = 0.62f)),
        secondary = GlassEdgeLight(0.76f, 0.88f, 0f, Color.White.copy(alpha = 0.36f)),
    )

    val ControlLight = GlassEdgeStrokeConfig(
        width = 0.90.dp,
        bevel = 1.4.dp,
        color = Color.Black.copy(alpha = 0.08f),
        primary = GlassEdgeLight(0.18f, 0.44f, 0f, Color.White.copy(alpha = 0.82f)),
        secondary = GlassEdgeLight(0.76f, 0.88f, 0f, Color.White.copy(alpha = 0.44f)),
    )
}

/** Draws a directional specular glass rim on top of a capsule or rounded-rect composable. */
fun Modifier.glassEdgeRim(
    config: GlassEdgeStrokeConfig,
    alpha: Float = 1f,
    isDark: Boolean = true,
    cornerRadius: Dp = Dp.Unspecified,
): Modifier = this then GlassEdgeRimElement(
    config = config,
    alpha = alpha,
    isDark = isDark,
    cornerRadius = cornerRadius,
)

private class GlassEdgeRimElement(
    val config: GlassEdgeStrokeConfig,
    val alpha: Float,
    val isDark: Boolean,
    val cornerRadius: Dp,
) : ModifierNodeElement<GlassEdgeRimNode>() {
    override fun create(): GlassEdgeRimNode = GlassEdgeRimNode(config, alpha, isDark, cornerRadius)

    override fun update(node: GlassEdgeRimNode) {
        node.config = config
        node.alpha = alpha
        node.isDark = isDark
        node.cornerRadius = cornerRadius
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glassEdgeRim"
        properties["config"] = config
        properties["alpha"] = alpha
        properties["isDark"] = isDark
        properties["cornerRadius"] = cornerRadius
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GlassEdgeRimElement) return false
        return config == other.config &&
            alpha == other.alpha &&
            isDark == other.isDark &&
            cornerRadius == other.cornerRadius
    }

    override fun hashCode(): Int {
        var result = config.hashCode()
        result = 31 * result + alpha.hashCode()
        result = 31 * result + isDark.hashCode()
        result = 31 * result + cornerRadius.hashCode()
        return result
    }
}

private class GlassEdgeRimNode(
    var config: GlassEdgeStrokeConfig,
    var alpha: Float,
    var isDark: Boolean,
    var cornerRadius: Dp,
) : Modifier.Node(),
    DrawModifierNode {

    private var rimShaderHolder: Any? = null

    private fun obtainRimHolder(): Any? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return rimShaderHolder ?: GlassRimShaderHolder().also { rimShaderHolder = it }
    }

    override fun onDetach() {
        rimShaderHolder = null
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        drawGlassEdgeRim(
            config = config,
            alpha = alpha,
            isDark = isDark,
            cornerRadius = cornerRadius,
            rimHolder = obtainRimHolder(),
        )
    }
}

/**
 * Renders a live blurred, iPhone Liquid Glass-shaded backdrop clipped to a capsule shape,
 * then draws a directional specular rim on top of the composable's content.
 */
fun Modifier.glassCapsuleBackdrop(
    backdrop: GlassBackdropState,
    isDark: Boolean,
    fallbackColor: Color,
    blurRadius: Dp = 22.dp,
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
 * Renders a live blurred, iPhone Liquid Glass-shaded backdrop clipped to a capsule
 * ([cornerRadius] = [Dp.Unspecified]) or rounded rectangle, with curved interior sheen
 * and a directional specular rim.
 */
fun Modifier.glassSurfaceBackdrop(
    backdrop: GlassBackdropState,
    isDark: Boolean,
    fallbackColor: Color,
    cornerRadius: Dp = Dp.Unspecified,
    blurRadius: Dp = 22.dp,
    stroke: GlassEdgeStrokeConfig,
    glossAlpha: Float = 1f,
): Modifier = this then GlassSurfaceBackdropElement(
    backdrop = backdrop,
    isDark = isDark,
    fallbackColor = fallbackColor,
    cornerRadius = cornerRadius,
    blurRadius = blurRadius,
    stroke = stroke,
    glossAlpha = glossAlpha,
)

private class GlassSurfaceBackdropElement(
    val backdrop: GlassBackdropState,
    val isDark: Boolean,
    val fallbackColor: Color,
    val cornerRadius: Dp,
    val blurRadius: Dp,
    val stroke: GlassEdgeStrokeConfig,
    val glossAlpha: Float,
) : ModifierNodeElement<GlassSurfaceBackdropNode>() {
    override fun create(): GlassSurfaceBackdropNode = GlassSurfaceBackdropNode(
        backdrop = backdrop,
        isDark = isDark,
        fallbackColor = fallbackColor,
        cornerRadius = cornerRadius,
        blurRadius = blurRadius,
        stroke = stroke,
        glossAlpha = glossAlpha,
    )

    override fun update(node: GlassSurfaceBackdropNode) {
        node.backdrop = backdrop
        node.isDark = isDark
        node.fallbackColor = fallbackColor
        node.cornerRadius = cornerRadius
        node.blurRadius = blurRadius
        node.stroke = stroke
        node.glossAlpha = glossAlpha
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glassSurfaceBackdrop"
        properties["backdrop"] = backdrop
        properties["isDark"] = isDark
        properties["fallbackColor"] = fallbackColor
        properties["cornerRadius"] = cornerRadius
        properties["blurRadius"] = blurRadius
        properties["stroke"] = stroke
        properties["glossAlpha"] = glossAlpha
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GlassSurfaceBackdropElement) return false
        return backdrop === other.backdrop &&
            isDark == other.isDark &&
            fallbackColor == other.fallbackColor &&
            cornerRadius == other.cornerRadius &&
            blurRadius == other.blurRadius &&
            stroke == other.stroke &&
            glossAlpha == other.glossAlpha
    }

    override fun hashCode(): Int {
        var result = backdrop.hashCode()
        result = 31 * result + isDark.hashCode()
        result = 31 * result + fallbackColor.hashCode()
        result = 31 * result + cornerRadius.hashCode()
        result = 31 * result + blurRadius.hashCode()
        result = 31 * result + stroke.hashCode()
        result = 31 * result + glossAlpha.hashCode()
        return result
    }
}

private class GlassSurfaceBackdropNode(
    var backdrop: GlassBackdropState,
    var isDark: Boolean,
    var fallbackColor: Color,
    var cornerRadius: Dp,
    var blurRadius: Dp,
    var stroke: GlassEdgeStrokeConfig,
    var glossAlpha: Float,
) : Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode {

    private var blurLayer: GraphicsLayer? = null
    private var consumerCoordinates: LayoutCoordinates? = null
    private var cachedShapePath: Path? = null
    private var cachedWidth: Float = -1f
    private var cachedHeight: Float = -1f
    private var cachedCornerRadiusPx: Float = -1f
    private var cachedRenderEffect: RenderEffect? = null
    private var cachedBlurRadiusPx: Float = -1f
    private var cachedIsDark: Boolean? = null
    private var cachedDensity: Float = -1f
    private var rimShaderHolder: Any? = null

    private fun obtainShapePath(width: Float, height: Float, radiusPx: Float): Path {
        val existing = cachedShapePath
        if (existing != null &&
            cachedWidth == width &&
            cachedHeight == height &&
            cachedCornerRadiusPx == radiusPx
        ) {
            return existing
        }
        val path = (existing ?: Path()).apply {
            reset()
            addRoundRect(
                RoundRect(
                    rect = Rect(0f, 0f, width, height),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                ),
            )
        }
        cachedShapePath = path
        cachedWidth = width
        cachedHeight = height
        cachedCornerRadiusPx = radiusPx
        return path
    }

    private fun obtainRimHolder(): Any? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return rimShaderHolder ?: GlassRimShaderHolder().also { rimShaderHolder = it }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun obtainRenderEffect(radiusPx: Float, dark: Boolean, density: Float): RenderEffect {
        val cached = cachedRenderEffect
        if (cached != null && cachedBlurRadiusPx == radiusPx && cachedIsDark == dark && cachedDensity == density) {
            return cached
        }
        val effect = GlassEffectFactory.buildBackdropEffect(radiusPx = radiusPx, isDark = dark)
        cachedRenderEffect = effect
        cachedBlurRadiusPx = radiusPx
        cachedIsDark = dark
        cachedDensity = density
        return effect
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        consumerCoordinates = coordinates
        invalidateDraw()
    }

    override fun onDetach() {
        blurLayer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        blurLayer = null
        consumerCoordinates = null
        cachedShapePath = null
        cachedRenderEffect = null
        rimShaderHolder = null
    }

    override fun ContentDrawScope.draw() {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) {
            drawContent()
            return
        }

        val maxRadius = min(w, h) * 0.5f
        val radiusPx = if (cornerRadius.isSpecified) {
            cornerRadius.toPx().coerceIn(0f, maxRadius)
        } else {
            maxRadius
        }
        val shapePath = obtainShapePath(w, h, radiusPx)
        val clampedGloss = glossAlpha.coerceIn(0f, 1.5f)
        val srcCoords = backdrop.sourceCoordinates?.takeIf { it.isAttached }
        val dstCoords = consumerCoordinates?.takeIf { it.isAttached }
        val canSample = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !backdrop.isRecording &&
            srcCoords != null &&
            dstCoords != null

        if (canSample) {
            val offset = try {
                srcCoords.localPositionOf(dstCoords, Offset.Zero)
            } catch (_: Exception) {
                dstCoords.positionInWindow() - srcCoords.positionInWindow()
            }
            val blurPx = blurRadius.toPx().coerceAtLeast(1f)
            val padPx = ceil(blurPx * 1.5f).toInt().coerceIn(0, 192)
            val layerW = (ceil(w).toInt() + padPx * 2).coerceIn(1, MAX_GLASS_LAYER_PX)
            val layerH = (ceil(h).toInt() + padPx * 2).coerceIn(1, MAX_GLASS_LAYER_PX)
            val layer = blurLayer ?: requireGraphicsContext().createGraphicsLayer().also { blurLayer = it }

            layer.record(
                density = this,
                layoutDirection = layoutDirection,
                size = IntSize(layerW, layerH),
            ) {
                val bg = backdrop.backgroundColor()
                if (bg.isSpecified) drawRect(bg)
                translate(-offset.x + padPx, -offset.y + padPx) {
                    drawLayer(backdrop.graphicsLayer)
                }
            }
            layer.renderEffect = obtainRenderEffect(blurPx, isDark, density)

            clipPath(shapePath) {
                translate(-padPx.toFloat(), -padPx.toFloat()) {
                    drawLayer(layer)
                }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    // API 31–32 has Gaussian blur without AGSL vibrancy shaders.
                    drawRect(
                        color = if (isDark) {
                            Color(0xFF101217).copy(alpha = 0.44f)
                        } else {
                            Color(0xFFF7F8FB).copy(alpha = 0.62f)
                        },
                    )
                }
                if (clampedGloss > 0f) {
                    drawGlassInteriorGloss(isDark = isDark, glossAlpha = clampedGloss)
                }
            }
        } else {
            clipPath(shapePath) {
                drawRect(
                    color = if (isDark) {
                        Color(0xFF15171D).copy(alpha = 0.82f)
                    } else {
                        fallbackColor.copy(alpha = 0.90f)
                    },
                )
                if (clampedGloss > 0f) {
                    drawGlassInteriorGloss(isDark = isDark, glossAlpha = clampedGloss)
                }
            }
        }

        drawContent()

        drawGlassEdgeRim(
            config = stroke,
            alpha = 1f,
            isDark = isDark,
            cornerRadius = cornerRadius,
            rimHolder = obtainRimHolder(),
        )
    }
}

private fun DrawScope.drawGlassInteriorGloss(isDark: Boolean, glossAlpha: Float) {
    drawRect(
        brush = if (isDark) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.14f * glossAlpha),
                0.16f to Color.White.copy(alpha = 0.045f * glossAlpha),
                0.46f to Color.Transparent,
                0.86f to Color.Transparent,
                1.0f to Color.White.copy(alpha = 0.055f * glossAlpha),
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.52f * glossAlpha),
                0.22f to Color.White.copy(alpha = 0.15f * glossAlpha),
                0.55f to Color.Transparent,
                1.0f to Color.White.copy(alpha = 0.24f * glossAlpha),
            )
        },
    )
}

private fun DrawScope.drawGlassEdgeRim(
    config: GlassEdgeStrokeConfig,
    alpha: Float,
    isDark: Boolean,
    cornerRadius: Dp,
    rimHolder: Any?,
) {
    val clampedAlpha = alpha.coerceIn(0f, 1f)
    if (clampedAlpha <= 0f || size.width <= 0f || size.height <= 0f) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && rimHolder is GlassRimShaderHolder) {
        if (rimHolder.draw(this, config, clampedAlpha, cornerRadius)) return
    }
    val strokeWidthPx = config.width.toPx()
    val inset = strokeWidthPx * 0.5f
    val maxCorner = (min(size.width, size.height) - strokeWidthPx).coerceAtLeast(0f) * 0.5f
    val resolvedRadius = if (cornerRadius.isSpecified) {
        (cornerRadius.toPx() - inset).coerceIn(0f, maxCorner)
    } else {
        maxCorner
    }
    val strokeColors = if (isDark) {
        listOf(
            Color.White.copy(alpha = 0.50f * clampedAlpha),
            Color.White.copy(alpha = 0.12f * clampedAlpha),
            Color.White.copy(alpha = 0.30f * clampedAlpha),
        )
    } else {
        listOf(
            Color.White.copy(alpha = 0.88f * clampedAlpha),
            Color.White.copy(alpha = 0.18f * clampedAlpha),
            Color.White.copy(alpha = 0.52f * clampedAlpha),
        )
    }
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = strokeColors,
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        ),
        topLeft = Offset(inset, inset),
        size = Size(
            (size.width - strokeWidthPx).coerceAtLeast(0f),
            (size.height - strokeWidthPx).coerceAtLeast(0f),
        ),
        cornerRadius = CornerRadius(resolvedRadius, resolvedRadius),
        style = Stroke(width = strokeWidthPx),
    )
}

/**
 * Non-interactive 5-stop eased vertical scrim so scrolling content melts cleanly
 * behind the transparent status bar and floating glass header controls.
 */
@Composable
fun GlassTopScrim(
    modifier: Modifier = Modifier,
    backgroundColor: Color = MaterialTheme.colorScheme.background,
) {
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

/** Circular Liquid Glass icon button with live backdrop blur and tactile press scale. */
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
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "glassCircleScale",
    )

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = 8.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.24f else 0.08f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.36f else 0.14f),
            )
            .clip(CircleShape)
            .glassCapsuleBackdrop(
                backdrop = backdrop,
                isDark = isDark,
                fallbackColor = colors.surfaceContainer,
                blurRadius = 20.dp,
                stroke = if (isDark) GlassEdgeStrokes.ControlDark else GlassEdgeStrokes.ControlLight,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                if (contentDescription != null) this.contentDescription = contentDescription
            },
        contentAlignment = Alignment.Center,
    ) {
        if (pressed) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        if (isDark) Color.White.copy(alpha = 0.12f)
                        else Color.Black.copy(alpha = 0.07f),
                    ),
            )
        }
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
            .shadow(
                elevation = 8.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.24f else 0.08f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.36f else 0.14f),
            )
            .clip(CircleShape)
            .glassCapsuleBackdrop(
                backdrop = backdrop,
                isDark = isDark,
                fallbackColor = colors.surfaceContainer,
                blurRadius = 20.dp,
                stroke = if (isDark) GlassEdgeStrokes.ControlDark else GlassEdgeStrokes.ControlLight,
            )
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@RequiresApi(Build.VERSION_CODES.S)
private object GlassEffectFactory {
    fun buildBackdropEffect(radiusPx: Float, isDark: Boolean): RenderEffect {
        val blurEffect = AndroidRenderEffect.createBlurEffect(
            radiusPx,
            radiusPx,
            Shader.TileMode.CLAMP,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val blendEffect = GlassColorBlendBuilder.build(isDark)
            if (blendEffect != null) {
                // Inner effect (blur) runs first; outer effect (vibrancy tint) shades blurred pixels.
                return AndroidRenderEffect.createChainEffect(blendEffect, blurEffect).asComposeRenderEffect()
            }
        }
        return blurEffect.asComposeRenderEffect()
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object GlassColorBlendBuilder {
    fun build(isDark: Boolean): AndroidRenderEffect? {
        val shader = runCatching { RuntimeShader(GLASS_COLOR_BLEND_AGSL) }.getOrNull() ?: return null
        if (isDark) {
            // Deep cool sapphire-obsidian crystal preserving colorful media beneath.
            shader.setFloatUniform("in_tint", 0.062f, 0.066f, 0.080f, 1f)
            shader.setFloatUniform("in_params", 1.26f, 0.72f, 0.30f, 0.005f)
        } else {
            shader.setFloatUniform("in_tint", 0.965f, 0.972f, 0.990f, 1f)
            shader.setFloatUniform("in_params", 1.18f, 1.0f, 0.56f, 0.004f)
        }
        return runCatching {
            AndroidRenderEffect.createRuntimeShaderEffect(shader, "child")
        }.getOrNull()
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class GlassRimShaderHolder {
    private val shader: RuntimeShader? = runCatching { RuntimeShader(GLASS_EDGE_RIM_AGSL) }.getOrNull()
    private val brush: ShaderBrush? = shader?.let { ShaderBrush(it) }

    fun draw(
        scope: DrawScope,
        config: GlassEdgeStrokeConfig,
        alpha: Float,
        cornerRadius: Dp,
    ): Boolean {
        val rt = shader ?: return false
        val sb = brush ?: return false
        val widthPx = scope.size.width
        val heightPx = scope.size.height
        val maxRadius = min(widthPx, heightPx) * 0.5f
        val radius = if (cornerRadius.isSpecified) {
            with(scope) { cornerRadius.toPx() }.coerceIn(0f, maxRadius)
        } else {
            maxRadius
        }
        val bandPx = with(scope) { config.width.toPx() }
        val bevelPx = with(scope) { config.bevel.toPx() }

        rt.setFloatUniform("in_size", widthPx, heightPx)
        rt.setFloatUniform("in_radius", radius)
        rt.setFloatUniform("in_halfViewFloor", floor(widthPx * 0.5f), floor(heightPx * 0.5f))
        rt.setFloatUniform("in_strokeBand", (bandPx + 0.5f).coerceAtMost(radius.coerceAtLeast(0.5f)), bevelPx + 0.5f)
        rt.setFloatUniform(
            "in_strokeColor",
            config.color.red,
            config.color.green,
            config.color.blue,
            config.color.alpha,
        )
        rt.setFloatUniform("in_strokeAlpha", alpha)
        rt.setEdgeLight("in_light1", "in_light1Color", config.primary)
        rt.setEdgeLight("in_light2", "in_light2Color", config.secondary)

        scope.drawRect(brush = sb, blendMode = BlendMode.Plus)
        return true
    }

    private fun RuntimeShader.setEdgeLight(
        dirName: String,
        colorName: String,
        light: GlassEdgeLight,
    ) {
        val dx = light.x - LIGHT_REF_X
        val dy = light.y - LIGHT_REF_Y
        val dz = light.z
        val length = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
        setFloatUniform(
            dirName,
            dx / length,
            dy / length,
            dz / length,
            light.color.alpha * light.intensity,
        )
        setFloatUniform(colorName, light.color.red, light.color.green, light.color.blue, 0f)
    }
}

private const val MAX_GLASS_LAYER_PX = 4096
private const val LIGHT_REF_X = 0.5f
private const val LIGHT_REF_Y = 0.7f

private const val GLASS_COLOR_BLEND_AGSL = """
uniform shader child;

uniform float4 in_tint;
uniform float4 in_params;

const float3 kLumWeights = float3(0.2126, 0.7152, 0.0722);

float ditherHash(float2 p) {
    return fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453);
}

half4 main(float2 coord) {
    half4 src = child.eval(coord);
    float a = float(src.a);
    if (a <= 0.0) return src;
    float3 d = float3(src.rgb) / a;
    float lum = dot(d, kLumWeights);
    d = clamp(mix(float3(lum), d, in_params.x) * in_params.y, 0.0, 1.0);
    d = mix(d, in_tint.rgb, in_params.z);
    d = clamp(d + (ditherHash(coord) - 0.5) * in_params.w, 0.0, 1.0);
    return half4(half3(d * a), src.a);
}
"""

private const val GLASS_EDGE_RIM_AGSL = """
uniform float2 in_size;
uniform float in_radius;
uniform float2 in_halfViewFloor;
uniform float2 in_strokeBand;
uniform float4 in_strokeColor;
uniform float in_strokeAlpha;
uniform float4 in_light1;
uniform float4 in_light1Color;
uniform float4 in_light2;
uniform float4 in_light2Color;

float roundedBoxSdf(float2 p, float2 b, float r) {
    float2 d = p - b + r;
    return min(max(d.x, d.y), 0.0) + length(max(d, float2(0.0))) - r;
}

float3 rimNormal(float2 coord, float2 half2d, float sdf, float radius, float inner) {
    float2 offset = coord - in_halfViewFloor;
    float2 folded = abs(offset);
    float depth = smoothstep(-inner, 0.0, sdf);
    float3 point = float3(folded, -sqrt(max(inner * inner - depth * depth, 0.0)));

    float bevel = max(radius, inner);
    float2 reference = half2d - bevel;
    reference.x = min(reference.x, folded.x);
    reference.y = min(reference.y, folded.y);
    float2 toPoint = point.xy - reference;
    float len = length(toPoint);
    reference += ((len > 0.0001) ? toPoint / len : float2(0.0, 1.0)) * (bevel - inner);

    if (folded.x < reference.x || folded.y < reference.y) return float3(0.0, 0.0, -1.0);

    float3 normal = normalize(point - float3(reference, 0.0));
    normal.xy *= sign(offset);
    return normal;
}

half4 main(float2 coord) {
    float2 half2d = in_size * 0.5;
    float2 folded = abs(coord - half2d);
    float radius = min(in_radius, min(half2d.x, half2d.y));
    float inner = max(in_strokeBand.y, 0.5);
    float bevel = max(radius, inner);

    if (folded.x < half2d.x - bevel && folded.y < half2d.y - bevel) return half4(0.0);

    float sdf = roundedBoxSdf(folded, half2d, radius);
    float width = max(in_strokeBand.x, 0.75);
    float band = smoothstep(-width, -width + 1.0, sdf);
    float3 rgb = in_strokeColor.rgb * (in_strokeColor.a * band * band);

    float3 normal = rimNormal(coord, half2d, sdf, radius, inner);
    float lit1 = clamp(dot(normal, in_light1.xyz) * (-normal.y), 0.0, 1.0);
    rgb += in_light1Color.rgb * (lit1 * lit1 * in_light1.w);
    float lit2 = clamp(dot(normal, in_light2.xyz) * normal.y, 0.0, 1.0);
    rgb += in_light2Color.rgb * (lit2 * lit2 * in_light2.w);

    float coverage = clamp(0.5 - sdf, 0.0, 1.0);
    float3 light = rgb * (in_strokeAlpha * coverage);
    return half4(half3(light), half(clamp(max(max(light.r, light.g), light.b), 0.0, 1.0)));
}
"""
