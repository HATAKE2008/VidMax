package com.vidmax.player.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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

/** Directional light contributing to a capsule's hemispheric specular rim. */
@Immutable
data class GlassEdgeLight(
    val x: Float,
    val y: Float,
    val z: Float,
    val color: Color = Color.White,
    val intensity: Float = 1f,
)

/** Specular rim configuration matching Miuix HyperOS 4 glass edge strokes. */
@Immutable
data class GlassEdgeStrokeConfig(
    val width: Dp,
    val bevel: Dp,
    val color: Color,
    val primary: GlassEdgeLight,
    val secondary: GlassEdgeLight,
)

/** Preset edge strokes tuned for floating glass capsules and selection pills. */
object GlassEdgeStrokes {
    val CapsuleDark = GlassEdgeStrokeConfig(
        width = 0.85.dp,
        bevel = 1.4.dp,
        color = Color.White.copy(alpha = 0.11f),
        primary = GlassEdgeLight(0.2f, 0.5f, 0f, Color.White.copy(alpha = 0.42f)),
        secondary = GlassEdgeLight(0.7f, 0.85f, 0f, Color.White.copy(alpha = 0.28f)),
    )

    val CapsuleLight = GlassEdgeStrokeConfig(
        width = 0.85.dp,
        bevel = 1.4.dp,
        color = Color.White.copy(alpha = 0.18f),
        primary = GlassEdgeLight(0.2f, 0.5f, 0f, Color.White.copy(alpha = 0.60f)),
        secondary = GlassEdgeLight(0.7f, 0.85f, 0f, Color.White.copy(alpha = 0.35f)),
    )

    val IndicatorDark = GlassEdgeStrokeConfig(
        width = 0.75.dp,
        bevel = 1.2.dp,
        color = Color.White.copy(alpha = 0.08f),
        primary = GlassEdgeLight(0.2f, 0.5f, 0f, Color.White.copy(alpha = 0.24f)),
        secondary = GlassEdgeLight(0.7f, 0.85f, 0f, Color.White.copy(alpha = 0.16f)),
    )

    val IndicatorLight = GlassEdgeStrokeConfig(
        width = 0.75.dp,
        bevel = 1.2.dp,
        color = Color.White.copy(alpha = 0.14f),
        primary = GlassEdgeLight(0.2f, 0.5f, 0f, Color.White.copy(alpha = 0.48f)),
        secondary = GlassEdgeLight(0.7f, 0.85f, 0f, Color.White.copy(alpha = 0.25f)),
    )
}

/** Draws a directional specular glass rim on top of a capsule composable. */
fun Modifier.glassEdgeRim(
    config: GlassEdgeStrokeConfig,
    alpha: Float = 1f,
    isDark: Boolean = true,
): Modifier = this then GlassEdgeRimElement(config = config, alpha = alpha, isDark = isDark)

private class GlassEdgeRimElement(
    val config: GlassEdgeStrokeConfig,
    val alpha: Float,
    val isDark: Boolean,
) : ModifierNodeElement<GlassEdgeRimNode>() {
    override fun create(): GlassEdgeRimNode = GlassEdgeRimNode(config, alpha, isDark)

    override fun update(node: GlassEdgeRimNode) {
        node.config = config
        node.alpha = alpha
        node.isDark = isDark
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glassEdgeRim"
        properties["config"] = config
        properties["alpha"] = alpha
        properties["isDark"] = isDark
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GlassEdgeRimElement) return false
        return config == other.config && alpha == other.alpha && isDark == other.isDark
    }

    override fun hashCode(): Int {
        var result = config.hashCode()
        result = 31 * result + alpha.hashCode()
        result = 31 * result + isDark.hashCode()
        return result
    }
}

private class GlassEdgeRimNode(
    var config: GlassEdgeStrokeConfig,
    var alpha: Float,
    var isDark: Boolean,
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
        drawCapsuleEdgeRim(
            config = config,
            alpha = alpha,
            isDark = isDark,
            rimHolder = obtainRimHolder(),
        )
    }
}

/**
 * Renders a live blurred, Miuix `PuredThinGlass`-shaded backdrop clipped to a capsule
 * shape, then draws a directional specular rim on top of the composable's content.
 */
fun Modifier.glassCapsuleBackdrop(
    backdrop: GlassBackdropState,
    isDark: Boolean,
    fallbackColor: Color,
    blurRadius: Dp = 20.dp,
    stroke: GlassEdgeStrokeConfig,
): Modifier = this then GlassCapsuleBackdropElement(
    backdrop = backdrop,
    isDark = isDark,
    fallbackColor = fallbackColor,
    blurRadius = blurRadius,
    stroke = stroke,
)

private class GlassCapsuleBackdropElement(
    val backdrop: GlassBackdropState,
    val isDark: Boolean,
    val fallbackColor: Color,
    val blurRadius: Dp,
    val stroke: GlassEdgeStrokeConfig,
) : ModifierNodeElement<GlassCapsuleBackdropNode>() {
    override fun create(): GlassCapsuleBackdropNode = GlassCapsuleBackdropNode(
        backdrop = backdrop,
        isDark = isDark,
        fallbackColor = fallbackColor,
        blurRadius = blurRadius,
        stroke = stroke,
    )

    override fun update(node: GlassCapsuleBackdropNode) {
        node.backdrop = backdrop
        node.isDark = isDark
        node.fallbackColor = fallbackColor
        node.blurRadius = blurRadius
        node.stroke = stroke
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glassCapsuleBackdrop"
        properties["backdrop"] = backdrop
        properties["isDark"] = isDark
        properties["fallbackColor"] = fallbackColor
        properties["blurRadius"] = blurRadius
        properties["stroke"] = stroke
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GlassCapsuleBackdropElement) return false
        return backdrop === other.backdrop &&
            isDark == other.isDark &&
            fallbackColor == other.fallbackColor &&
            blurRadius == other.blurRadius &&
            stroke == other.stroke
    }

    override fun hashCode(): Int {
        var result = backdrop.hashCode()
        result = 31 * result + isDark.hashCode()
        result = 31 * result + fallbackColor.hashCode()
        result = 31 * result + blurRadius.hashCode()
        result = 31 * result + stroke.hashCode()
        return result
    }
}

private class GlassCapsuleBackdropNode(
    var backdrop: GlassBackdropState,
    var isDark: Boolean,
    var fallbackColor: Color,
    var blurRadius: Dp,
    var stroke: GlassEdgeStrokeConfig,
) : Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode {

    private var blurLayer: GraphicsLayer? = null
    private var consumerCoordinates: LayoutCoordinates? = null
    private var cachedCapsulePath: Path? = null
    private var cachedWidth: Float = -1f
    private var cachedHeight: Float = -1f
    private var cachedRenderEffect: RenderEffect? = null
    private var cachedBlurRadiusPx: Float = -1f
    private var cachedIsDark: Boolean? = null
    private var cachedDensity: Float = -1f
    private var rimShaderHolder: Any? = null

    private fun obtainCapsulePath(width: Float, height: Float): Path {
        val existing = cachedCapsulePath
        if (existing != null && cachedWidth == width && cachedHeight == height) {
            return existing
        }
        val radius = min(width, height) * 0.5f
        val path = (existing ?: Path()).apply {
            reset()
            addRoundRect(
                RoundRect(
                    rect = Rect(0f, 0f, width, height),
                    cornerRadius = CornerRadius(radius, radius),
                ),
            )
        }
        cachedCapsulePath = path
        cachedWidth = width
        cachedHeight = height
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
        cachedCapsulePath = null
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

        val capsulePath = obtainCapsulePath(w, h)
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
            val radiusPx = blurRadius.toPx().coerceAtLeast(1f)
            val padPx = ceil(radiusPx * 1.5f).toInt().coerceIn(0, 192)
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
            layer.renderEffect = obtainRenderEffect(radiusPx, isDark, density)

            clipPath(capsulePath) {
                translate(-padPx.toFloat(), -padPx.toFloat()) {
                    drawLayer(layer)
                }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    // API 31–32 has Gaussian blur without AGSL color blend shaders.
                    drawRect(
                        color = if (isDark) {
                            Color(0xFF1A1A1E).copy(alpha = 0.56f)
                        } else {
                            Color(0xFFF6F6F9).copy(alpha = 0.66f)
                        },
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = if (isDark) {
                                listOf(
                                    Color.White.copy(alpha = 0.08f),
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.04f),
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = 0.35f),
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.18f),
                                )
                            },
                        ),
                    )
                }
            }
        } else {
            clipPath(capsulePath) {
                drawRect(color = fallbackColor.copy(alpha = if (isDark) 0.88f else 0.93f))
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = if (isDark) {
                            listOf(
                                Color.White.copy(alpha = 0.09f),
                                Color.White.copy(alpha = 0.01f),
                                Color.White.copy(alpha = 0.05f),
                            )
                        } else {
                            listOf(
                                Color.White.copy(alpha = 0.50f),
                                Color.White.copy(alpha = 0.10f),
                                Color.White.copy(alpha = 0.28f),
                            )
                        },
                    ),
                )
            }
        }

        drawContent()

        drawCapsuleEdgeRim(
            config = stroke,
            alpha = 1f,
            isDark = isDark,
            rimHolder = obtainRimHolder(),
        )
    }
}

private fun DrawScope.drawCapsuleEdgeRim(
    config: GlassEdgeStrokeConfig,
    alpha: Float,
    isDark: Boolean,
    rimHolder: Any?,
) {
    val clampedAlpha = alpha.coerceIn(0f, 1f)
    if (clampedAlpha <= 0f || size.width <= 0f || size.height <= 0f) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && rimHolder is GlassRimShaderHolder) {
        if (rimHolder.draw(this, config, clampedAlpha)) return
    }
    val strokeWidthPx = config.width.toPx()
    val inset = strokeWidthPx * 0.5f
    val cornerRadius = (size.height - strokeWidthPx).coerceAtLeast(0f) * 0.5f
    val strokeColors = if (isDark) {
        listOf(
            Color.White.copy(alpha = 0.32f * clampedAlpha),
            Color.White.copy(alpha = 0.09f * clampedAlpha),
            Color.White.copy(alpha = 0.22f * clampedAlpha),
        )
    } else {
        listOf(
            Color.White.copy(alpha = 0.85f * clampedAlpha),
            Color.White.copy(alpha = 0.12f * clampedAlpha),
            Color.White.copy(alpha = 0.50f * clampedAlpha),
        )
    }
    drawRoundRect(
        brush = Brush.verticalGradient(strokeColors),
        topLeft = Offset(inset, inset),
        size = Size(
            (size.width - strokeWidthPx).coerceAtLeast(0f),
            (size.height - strokeWidthPx).coerceAtLeast(0f),
        ),
        cornerRadius = CornerRadius(cornerRadius, cornerRadius),
        style = Stroke(width = strokeWidthPx),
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
                // Inner effect (blur) runs first; outer effect (color blend) shades the blurred pixels.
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
            // Miuix PuredThinGlassDark: PlusDarker + Luminosity + Overlay
            shader.setColorLayer("in_blend0", Color(0x1A000000))
            shader.setColorLayer("in_blend1", Color(0x66565656))
            shader.setColorLayer("in_blend2", Color(0x993F3F3F))
            shader.setFloatUniform("in_blendMode", 1f, 6f, 5f, 3f)
        } else {
            // Miuix PuredThinGlassLight: PlusDarker + SoftLight + HardLight
            shader.setColorLayer("in_blend0", Color(0x05000000))
            shader.setColorLayer("in_blend1", Color(0x99FFFFFF))
            shader.setColorLayer("in_blend2", Color(0x66FFFFFF))
            shader.setFloatUniform("in_blendMode", 1f, 3f, 4f, 3f)
        }
        return runCatching {
            AndroidRenderEffect.createRuntimeShaderEffect(shader, "child")
        }.getOrNull()
    }

    private fun RuntimeShader.setColorLayer(name: String, color: Color) {
        setFloatUniform(name, color.red, color.green, color.blue, color.alpha)
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class GlassRimShaderHolder {
    private val shader: RuntimeShader? = runCatching { RuntimeShader(GLASS_EDGE_RIM_AGSL) }.getOrNull()
    private val brush: ShaderBrush? = shader?.let { ShaderBrush(it) }

    fun draw(scope: DrawScope, config: GlassEdgeStrokeConfig, alpha: Float): Boolean {
        val rt = shader ?: return false
        val sb = brush ?: return false
        val widthPx = scope.size.width
        val heightPx = scope.size.height
        val radius = min(widthPx, heightPx) * 0.5f
        val bandPx = with(scope) { config.width.toPx() }
        val bevelPx = with(scope) { config.bevel.toPx() }

        rt.setFloatUniform("in_size", widthPx, heightPx)
        rt.setFloatUniform("in_radius", radius)
        rt.setFloatUniform("in_halfViewFloor", floor(widthPx * 0.5f), floor(heightPx * 0.5f))
        rt.setFloatUniform("in_strokeBand", (bandPx + 0.5f).coerceAtMost(radius), bevelPx + 0.5f)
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

uniform float4 in_blend0;
uniform float4 in_blend1;
uniform float4 in_blend2;
uniform float4 in_blendMode;

const float3 kLumWeights = float3(0.3, 0.59, 0.11);

float lumOf(float3 c) {
    return dot(c, kLumWeights);
}

float3 clipColor(float3 c) {
    float l = lumOf(c);
    float n = min(min(c.r, c.g), c.b);
    float x = max(max(c.r, c.g), c.b);
    if (n < 0.0) c = l + (c - l) * l / max(l - n, 0.0001);
    if (x > 1.0) c = l + (c - l) * (1.0 - l) / max(x - l, 0.0001);
    return c;
}

float3 setLum(float3 c, float l) {
    return clipColor(c + (l - lumOf(c)));
}

float softLightChannel(float d, float s) {
    float dd = (d <= 0.25) ? ((16.0 * d - 12.0) * d + 4.0) * d : sqrt(d);
    return (s <= 0.5)
        ? d - (1.0 - 2.0 * s) * d * (1.0 - d)
        : d + (2.0 * s - 1.0) * (dd - d);
}

float3 blendLayer(float3 d, float4 layer, float mode) {
    float3 s = layer.rgb;
    float a = layer.a;
    int m = int(mode + 0.5);
    float3 b;
    if (m == 1) {
        return clamp(d - a * (1.0 - s), 0.0, 1.0);
    } else if (m == 3) {
        b = float3(
            softLightChannel(d.r, s.r),
            softLightChannel(d.g, s.g),
            softLightChannel(d.b, s.b)
        );
    } else if (m == 4) {
        b = mix(1.0 - 2.0 * (1.0 - s) * (1.0 - d), 2.0 * s * d, step(s, float3(0.5)));
    } else if (m == 5) {
        b = mix(1.0 - 2.0 * (1.0 - d) * (1.0 - s), 2.0 * d * s, step(d, float3(0.5)));
    } else if (m == 6) {
        b = setLum(d, lumOf(s));
    } else {
        b = s;
    }
    return clamp(mix(d, b, a), 0.0, 1.0);
}

float ditherHash(float2 p) {
    return fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453);
}

half4 main(float2 coord) {
    half4 src = child.eval(coord);
    float a = float(src.a);
    if (a <= 0.0) return src;
    float3 d = float3(src.rgb) / a;
    d = blendLayer(d, in_blend0, in_blendMode.x);
    if (in_blendMode.w > 1.5) d = blendLayer(d, in_blend1, in_blendMode.y);
    if (in_blendMode.w > 2.5) d = blendLayer(d, in_blend2, in_blendMode.z);
    d = clamp(d + (ditherHash(coord) - 0.5) * 0.008, 0.0, 1.0);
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
