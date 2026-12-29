package com.xplay.media.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xplay.media.ui.theme.InterFontFamily
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SplashRedDot = Color(0xFFFF1717)
private val SplashRedGlow = Color(0x66FF1717)
private val SplashTaglineColor = Color(0xFFB0B3BE)

/**
 * Seamless pure-black opening splash animation ("Red Dot Pulse", ~1600ms total).
 * Renders resolution-independently with Compose Canvas and consumes all touches while visible.
 * Invoke [onFinished] to remove it completely from composition.
 */
@Composable
fun XPlaySplashOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnFinished by rememberUpdatedState(onFinished)

    val triangleAlpha = remember { Animatable(0f) }
    val triangleScale = remember { Animatable(0.84f) }

    val dotScale = remember { Animatable(0f) }
    val dotGlowAlpha = remember { Animatable(0f) }
    val dotGlowScale = remember { Animatable(0.8f) }
    val rippleProgress = remember { Animatable(0f) }

    val wordmarkAlpha = remember { Animatable(0f) }
    val wordmarkOffsetYDp = remember { Animatable(10f) }

    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            // 0ms – 320ms: White Play triangle fades & scales in
            launch {
                triangleAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                )
            }
            launch {
                triangleScale.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                )
            }

            // 180ms – 650ms: Red dot spring bounce + expanding crimson ripple + glow settle
            launch {
                delay(180L)
                coroutineScope {
                    launch {
                        dotScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                        )
                    }
                    launch {
                        dotGlowAlpha.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                        )
                    }
                    launch {
                        dotGlowScale.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                        )
                    }
                    launch {
                        rippleProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 470, easing = FastOutSlowInEasing),
                        )
                    }
                }
            }

            // 380ms – 820ms: Wordmark + tagline fade in and slide up 10dp -> 0dp
            launch {
                delay(380L)
                launch {
                    wordmarkAlpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 440, easing = FastOutSlowInEasing),
                    )
                }
                launch {
                    wordmarkOffsetYDp.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 440, easing = FastOutSlowInEasing),
                    )
                }
            }

            // 820ms – 1320ms: Clean hold with gentle breathing red glow
            launch {
                delay(820L)
                launch {
                    dotGlowAlpha.animateTo(
                        targetValue = 0.58f,
                        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                    )
                    dotGlowAlpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                    )
                }
                launch {
                    dotGlowScale.animateTo(
                        targetValue = 1.32f,
                        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                    )
                    dotGlowScale.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                    )
                }
            }

            // 1320ms – 1600ms: Smooth fade + subtle zoom-out exit
            launch {
                delay(1320L)
                launch {
                    exitAlpha.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    )
                }
                launch {
                    exitScale.animateTo(
                        targetValue = 1.03f,
                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    )
                }
            }
        }
        currentOnFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = exitAlpha.value
                scaleX = exitScale.value
                scaleY = exitScale.value
            }
            .background(Color.Black)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Canvas(
                modifier = Modifier.size(116.dp),
            ) {
                // Match ic_launcher_foreground.xml 108x108 optical proportions seamlessly on black
                val s = size.minDimension / 108f
                val pivot = Offset(54f * s, 54f * s)

                // Rounded-vertex white Play triangle (slightly right-shifted for optical center)
                val triAlpha = triangleAlpha.value.coerceIn(0f, 1f)
                val triScale = triangleScale.value
                if (triAlpha > 0.001f) {
                    val trianglePath = Path().apply {
                        moveTo(44.5f * s, 38.5f * s)
                        lineTo(68.5f * s, 54f * s)
                        lineTo(44.5f * s, 69.5f * s)
                        close()
                    }
                    withTransform(
                        transformBlock = {
                            scale(scaleX = triScale, scaleY = triScale, pivot = pivot)
                        },
                    ) {
                        val triColor = Color.White.copy(alpha = triAlpha)
                        drawPath(
                            path = trianglePath,
                            color = triColor,
                        )
                        drawPath(
                            path = trianglePath,
                            color = triColor,
                            style = Stroke(
                                width = 6.2f * s,
                                join = StrokeJoin.Round,
                                cap = StrokeCap.Round,
                            ),
                        )
                    }
                }

                val dotCenter = Offset(73f * s, 34f * s)
                val dotBaseRadius = 5.2f * s

                // Expanding crimson ripple ring (radius 1x -> 3.2x, alpha 0.55f -> 0f)
                val rippleP = rippleProgress.value
                if (rippleP > 0.001f && rippleP < 0.999f) {
                    val rippleRadius = dotBaseRadius * (1f + 2.2f * rippleP)
                    val rippleAlpha = 0.55f * (1f - rippleP)
                    drawCircle(
                        color = SplashRedDot.copy(alpha = rippleAlpha),
                        radius = rippleRadius,
                        center = dotCenter,
                        style = Stroke(width = (2.2f - 1.0f * rippleP) * s),
                    )
                }

                // Soft breathing crimson radial glow behind the red dot
                val glowAlpha = dotGlowAlpha.value.coerceIn(0f, 1f)
                if (glowAlpha > 0.001f) {
                    val glowRadius = dotBaseRadius * 3.6f * dotGlowScale.value.coerceAtLeast(0.1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                SplashRedGlow.copy(alpha = SplashRedGlow.alpha * glowAlpha),
                                Color.Transparent,
                            ),
                            center = dotCenter,
                            radius = glowRadius,
                        ),
                        radius = glowRadius,
                        center = dotCenter,
                    )
                }

                // Signature top-right red dot with spring bounce
                val currentDotScale = dotScale.value.coerceAtLeast(0f)
                if (currentDotScale > 0.001f) {
                    drawCircle(
                        color = SplashRedDot,
                        radius = dotBaseRadius * currentDotScale,
                        center = dotCenter,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier.graphicsLayer {
                    alpha = wordmarkAlpha.value.coerceIn(0f, 1f)
                    translationY = wordmarkOffsetYDp.value.dp.toPx()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "XPlay",
                    color = Color.White,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = InterFontFamily,
                    letterSpacing = (-0.6).sp,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "video, music & more",
                    color = SplashTaglineColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal,
                    fontFamily = InterFontFamily,
                    letterSpacing = 0.6.sp,
                )
            }
        }
    }
}
