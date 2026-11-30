package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Smooth, non-blocking staggered entrance animation for DRIPZ screen sections and cards.
 * Keeps existing colors untouched while adding a subtle vertical glide, scale, and fade-in.
 */
@Composable
fun DripzStaggeredEntrance(
    index: Int,
    modifier: Modifier = Modifier,
    triggerKey: Any? = Unit,
    maxStaggerItems: Int = 6,
    content: @Composable () -> Unit
) {
    val cappedIndex = index.coerceIn(0, maxStaggerItems)
    val startOffsetPx = with(LocalDensity.current) { 14.dp.toPx() }
    val alphaAnim = remember(triggerKey) { Animatable(0f) }
    val offsetAnim = remember(triggerKey) { Animatable(startOffsetPx) }
    val scaleAnim = remember(triggerKey) { Animatable(0.985f) }

    LaunchedEffect(triggerKey) {
        val delayMs = cappedIndex * 32L
        if (delayMs > 0L) {
            delay(delayMs)
        }
        val specFloat = tween<Float>(durationMillis = 250, easing = FastOutSlowInEasing)
        launch { alphaAnim.animateTo(1f, animationSpec = tween(220, easing = FastOutSlowInEasing)) }
        launch { offsetAnim.animateTo(0f, animationSpec = specFloat) }
        launch { scaleAnim.animateTo(1f, animationSpec = specFloat) }
    }

    Box(
        modifier = modifier.graphicsLayer {
            alpha = alphaAnim.value
            translationY = offsetAnim.value
            scaleX = scaleAnim.value
            scaleY = scaleAnim.value
        }
    ) {
        content()
    }
}
