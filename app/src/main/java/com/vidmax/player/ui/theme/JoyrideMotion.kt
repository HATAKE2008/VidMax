package com.vidmax.player.ui.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import kotlin.math.PI
import kotlin.math.sin

/**
 * Shared motion tokens and GPU-accelerated interaction helpers adapted from
 * fundotinc/joyride (glide curve, smoothstep, 80ms press / overshoot release,
 * cover slides, critically damped springs, and dual-harmonic idle sway).
 */
object JoyrideMotion {
    /** From SkydivePointer.kt: PathInterpolator(.2f, 0f, .15f, 1f). */
    val GlideEasing: Easing = CubicBezierEasing(0.20f, 0f, 0.15f, 1f)

    /** From UnwrapMotion.java & CursorIdle.kt: smoothstep cubic easing. */
    val SmoothstepEasing: Easing = Easing { x ->
        val t = x.coerceIn(0f, 1f)
        t * t * (3f - 2f * t)
    }

    const val PRESS_DOWN_MS = 80
    const val PAGE_SLIDE_MS = 300
    const val REVEAL_MS = 420
    const val GLOW_PULSE_MS = 1600
    const val IDLE_ROCK_PERIOD_MS = 4800

    val PressDownFloatSpec = tween<Float>(PRESS_DOWN_MS, easing = LinearOutSlowInEasing)

    /** Matches Joyride's OvershootInterpolator release (~200-240ms lively settle). */
    val OvershootReleaseFloatSpec = spring<Float>(dampingRatio = 0.58f, stiffness = 440f)

    /** Critically damped spring matching Joyride VoiceBars.kt. */
    val SmoothFloatSpring = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 360f)

    val SpatialOffsetSpring = spring<IntOffset>(dampingRatio = 0.86f, stiffness = 360f)
    val ItemPlacementSpring = spring<IntOffset>(dampingRatio = 0.85f, stiffness = 400f)

    val ColorGlideSpec = tween<Color>(260, easing = GlideEasing)

    /** Exact radial wash stops from Joyride's joy_wash.xml. */
    val WashColors = listOf(
        Color(0xFF8BEFFF),
        Color(0xFF37ABFF),
        Color(0xFF206DF3),
        Color(0xFF163DAF),
        Color(0xFF102578),
    )

    fun coverSlide(forward: Boolean): ContentTransform = if (forward) {
        (slideInHorizontally(tween(PAGE_SLIDE_MS, easing = GlideEasing)) { it / 3 } +
            fadeIn(tween(220, easing = GlideEasing)))
            .togetherWith(
                slideOutHorizontally(tween(PAGE_SLIDE_MS, easing = GlideEasing)) { -it / 6 } +
                    fadeOut(tween(180, easing = GlideEasing)) +
                    scaleOut(targetScale = 0.975f, animationSpec = tween(PAGE_SLIDE_MS, easing = GlideEasing))
            )
    } else {
        (slideInHorizontally(tween(PAGE_SLIDE_MS, easing = GlideEasing)) { -it / 4 } +
            fadeIn(tween(220, easing = GlideEasing)) +
            scaleIn(initialScale = 0.975f, animationSpec = tween(PAGE_SLIDE_MS, easing = GlideEasing)))
            .togetherWith(
                slideOutHorizontally(tween(PAGE_SLIDE_MS, easing = GlideEasing)) { it / 3 } +
                    fadeOut(tween(180, easing = GlideEasing))
            )
    }

    fun tabGlide(forward: Boolean): ContentTransform = if (forward) {
        (slideInHorizontally(tween(280, easing = GlideEasing)) { it / 8 } +
            fadeIn(tween(220, easing = GlideEasing)) +
            scaleIn(initialScale = 0.975f, animationSpec = tween(280, easing = GlideEasing)))
            .togetherWith(
                fadeOut(tween(170, easing = GlideEasing)) +
                    slideOutHorizontally(tween(260, easing = GlideEasing)) { -it / 10 }
            )
    } else {
        (slideInHorizontally(tween(280, easing = GlideEasing)) { -it / 8 } +
            fadeIn(tween(220, easing = GlideEasing)) +
            scaleIn(initialScale = 0.975f, animationSpec = tween(280, easing = GlideEasing)))
            .togetherWith(
                fadeOut(tween(170, easing = GlideEasing)) +
                    slideOutHorizontally(tween(260, easing = GlideEasing)) { it / 10 }
            )
    }

    fun scaleFade(): ContentTransform =
        (fadeIn(tween(240, easing = GlideEasing)) +
            scaleIn(initialScale = 0.965f, animationSpec = tween(240, easing = GlideEasing)))
            .togetherWith(
                fadeOut(tween(180, easing = GlideEasing)) +
                    scaleOut(targetScale = 0.98f, animationSpec = tween(180, easing = GlideEasing))
            )

    fun sheetEnter(): EnterTransition =
        slideInVertically(tween(340, easing = GlideEasing)) { it } +
            fadeIn(tween(220, easing = GlideEasing)) +
            scaleIn(initialScale = 0.965f, animationSpec = tween(340, easing = GlideEasing))

    fun sheetExit(): ExitTransition =
        slideOutVertically(tween(280, easing = GlideEasing)) { it } +
            fadeOut(tween(200, easing = GlideEasing))

    fun horizontalOverlayEnter(): EnterTransition =
        slideInHorizontally(tween(PAGE_SLIDE_MS, easing = GlideEasing)) { it } +
            fadeIn(tween(200, easing = GlideEasing))

    fun horizontalOverlayExit(): ExitTransition =
        slideOutHorizontally(tween(260, easing = GlideEasing)) { it } +
            fadeOut(tween(180, easing = GlideEasing))
}

/**
 * GPU-only tactile press scale & alpha matching Joyride's SetupViews pill/button physics
 * (80ms press down, overshoot spring release). Zero layout passes.
 */
@Composable
fun Modifier.joyridePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.965f,
    pressedAlpha: Float = 0.90f,
    enabled: Boolean = true,
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) pressedScale else 1f,
        animationSpec = if (isPressed) JoyrideMotion.PressDownFloatSpec else JoyrideMotion.OvershootReleaseFloatSpec,
        label = "joyrideScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (enabled && isPressed) pressedAlpha else 1f,
        animationSpec = if (isPressed) JoyrideMotion.PressDownFloatSpec else tween(180, easing = JoyrideMotion.GlideEasing),
        label = "joyrideAlpha",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
        this.alpha = alpha
    }
}

fun Modifier.joyrideBounceClickable(
    enabled: Boolean = true,
    role: Role? = Role.Button,
    pressedScale: Float = 0.965f,
    pressedAlpha: Float = 0.90f,
    showIndication: Boolean = true,
    onClick: () -> Unit,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    this
        .joyridePressScale(
            interactionSource = interactionSource,
            pressedScale = pressedScale,
            pressedAlpha = pressedAlpha,
            enabled = enabled,
        )
        .clickable(
            interactionSource = interactionSource,
            indication = if (showIndication) LocalIndication.current else null,
            enabled = enabled,
            role = role,
            onClick = onClick,
        )
}

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.joyrideCombinedBounceClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    pressedAlpha: Float = 0.92f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    this
        .joyridePressScale(
            interactionSource = interactionSource,
            pressedScale = pressedScale,
            pressedAlpha = pressedAlpha,
            enabled = enabled,
        )
        .combinedClickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            enabled = enabled,
            onClick = onClick,
            onLongClick = onLongClick,
        )
}

/**
 * Dual-harmonic idle sway angle from Joyride's CursorIdle.kt:
 * angle(t) = -3.5 * sin(2πt) - 0.75 * sin(4πt) degrees over 4800ms.
 */
@Composable
fun rememberJoyrideIdleRockAngle(enabled: Boolean = true): State<Float> {
    if (!enabled) {
        return remember { mutableFloatStateOf(0f) }
    }
    val transition = rememberInfiniteTransition(label = "joyrideIdleRock")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(JoyrideMotion.IDLE_ROCK_PERIOD_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "joyrideIdlePhase",
    )
    return remember {
        derivedStateOf {
            val radians = phase * 2.0 * PI
            (-3.5 * sin(radians) - 0.75 * sin(2.0 * radians)).toFloat()
        }
    }
}
