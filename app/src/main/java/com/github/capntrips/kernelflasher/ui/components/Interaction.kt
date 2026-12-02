package com.github.capntrips.kernelflasher.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.github.capntrips.kernelflasher.AppSettings

/**
 * Press feel: the element shrinks a little while it is pressed and springs back with a small bounce.
 * Pass the same [interactionSource] that the clickable uses.
 */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "pressScale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** A light tick, if the user has haptics turned on in Settings. */
fun HapticFeedback.tick() {
    if (AppSettings.haptics) performHapticFeedback(HapticFeedbackType.TextHandleMove)
}

/** Remembers a haptic helper that respects the Settings switch: `val tick = rememberTick()`. */
@Composable
fun rememberTick(): () -> Unit {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) { { haptic.tick() } }
}

/** Clickable with press scale and a haptic tick. Use it for custom tappable surfaces. */
fun Modifier.tropsiClickable(
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val tick = rememberTick()
    pressScale(source).clickable(
        interactionSource = source,
        indication = LocalIndication.current,
        enabled = enabled
    ) {
        tick()
        onClick()
    }
}
