package com.caudal.emmanuelmx.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay

/**
 * Motion and haptic feedback primitives (EPIC-002 Task 2.15).
 * Respects system reduced-motion preference (`ANIMATOR_DURATION_SCALE == 0`).
 */
@Composable
fun rememberReducedMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
}

class CaudalHaptics(private val delegate: HapticFeedback) {
    fun tap() {
        delegate.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun confirm() {
        delegate.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun reject() {
        delegate.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

@Composable
fun rememberCaudalHaptics(): CaudalHaptics {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) { CaudalHaptics(haptic) }
}

@Composable
fun Modifier.caudalPressScale(
    interactionSource: MutableInteractionSource,
    reducedMotion: Boolean = rememberReducedMotionEnabled(),
    pressedScale: Float = 0.975f
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reducedMotion) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "caudal_press_scale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun CaudalStaggeredSection(
    index: Int,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = rememberReducedMotionEnabled(),
    content: @Composable () -> Unit
) {
    val alpha = remember(reducedMotion) { Animatable(if (reducedMotion) 1f else 0.25f) }
    val offsetY = remember(reducedMotion) { Animatable(if (reducedMotion) 0f else 18f) }

    LaunchedEffect(index, reducedMotion) {
        if (reducedMotion) {
            alpha.snapTo(1f)
            offsetY.snapTo(0f)
        } else {
            val staggerMs = (index.coerceIn(0, 6) * 32L)
            if (staggerMs > 0L) delay(staggerMs)
            alpha.animateTo(1f, animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
            offsetY.animateTo(0f, animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f))
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha.value
            this.translationY = offsetY.value
        }
    ) {
        content()
    }
}
