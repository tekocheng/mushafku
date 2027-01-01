package id.mushafku.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import id.mushafku.R
import kotlinx.coroutines.delay

/**
 * Smooth, touch-blocking opening overlay inspired by KernelSU-Next's centered emblem transition,
 * adapted with a restrained scale/fade reveal instead of continuous spinning.
 */
@Composable
fun OpeningSplash(onFinished: () -> Unit) {
    val emblemProgress = remember { Animatable(0f) }
    val titleProgress = remember { Animatable(0f) }
    val currentOnFinished by rememberUpdatedState(onFinished)
    val titleOffsetPx = with(LocalDensity.current) { 16.dp.toPx() }

    LaunchedEffect(Unit) {
        emblemProgress.animateTo(1f, tween(durationMillis = 360, easing = FastOutSlowInEasing))
        titleProgress.animateTo(1f, tween(durationMillis = 220, easing = FastOutSlowInEasing))
        delay(120L)
        currentOnFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            // Consume all pointer events and hide from TalkBack while the intro overlay is shown.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
            }
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_mushafku_mark),
                contentDescription = null,
                modifier = Modifier
                    .size(80.dp)
                    .graphicsLayer {
                        val p = emblemProgress.value
                        alpha = p
                        val scale = 0.84f + 0.16f * p
                        scaleX = scale
                        scaleY = scale
                    },
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "Mushafku",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.graphicsLayer {
                    val p = titleProgress.value
                    alpha = p
                    translationY = (1f - p) * titleOffsetPx
                },
            )
        }
    }
}
