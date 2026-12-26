package com.xplay.media.ui.components

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xplay.media.ui.theme.AccentRed

/**
 * Motion tokens aligned with emil-design-eng:
 * - Strong ease-out for responsive UI feedback
 * - GPU-only transform/alpha animations (graphicsLayer)
 * - Respects system animator duration scale
 */
val XPlayEaseOutStrong = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
val XPlayEaseInOut = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        } catch (_: Throwable) {
            false
        }
    }
}

/**
 * Subtle tactile press feedback using GPU-only scale transform (0.96f for pills/circles,
 * 0.98f for cards). Release snaps smoothly with strong ease-out.
 */
@Composable
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f,
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val reducedMotion = rememberReducedMotion()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reducedMotion) pressedScale else 1f,
        animationSpec = tween(
            durationMillis = if (isPressed) 110 else 160,
            easing = XPlayEaseOutStrong,
        ),
        label = "pressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Lightweight 3-bar equalizer indicator matching design_refs/02_swipe_blur_sheet.png.
 * Animates only while actively playing and respects reduced-motion settings.
 */
@Composable
fun AnimatedEqualizerBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = AccentRed,
    barWidth: Dp = 2.5.dp,
    maxHeight: Dp = 12.dp,
) {
    val reducedMotion = rememberReducedMotion()
    val shouldAnimate = isPlaying && !reducedMotion

    val h1: Float
    val h2: Float
    val h3: Float
    if (shouldAnimate) {
        val transition = rememberInfiniteTransition(label = "eqBars")
        val a1 by transition.animateFloat(
            initialValue = 0.30f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(
                animation = tween(420, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq1",
        )
        val a2 by transition.animateFloat(
            initialValue = 0.92f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(360, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq2",
        )
        val a3 by transition.animateFloat(
            initialValue = 0.48f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(500, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq3",
        )
        h1 = a1
        h2 = a2
        h3 = a3
    } else {
        h1 = if (isPlaying) 0.55f else 0.32f
        h2 = if (isPlaying) 0.90f else 0.32f
        h3 = if (isPlaying) 0.65f else 0.32f
    }

    Row(
        modifier = modifier.height(maxHeight),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        listOf(h1, h2, h3).forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .height(maxHeight * fraction.coerceIn(0.25f, 1f))
                    .background(color, RoundedCornerShape(1.5.dp)),
            )
        }
    }
}
