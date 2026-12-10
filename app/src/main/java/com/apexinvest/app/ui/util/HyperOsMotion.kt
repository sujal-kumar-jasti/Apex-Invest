package com.apexinvest.app.ui.util

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer


object HyperOsMotion {
    // HyperOS 4 Fluid Curves
    val Easing = CubicBezierEasing(0.2f, 0.9f, 0.1f, 1.0f)
    val BounceEasing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1.0f)

    // HyperOS 4 Spring Specs
    val PressSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )

    val PageSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    // Standard HyperOS 4 Page Transitions
    val enterTransition = slideInHorizontally(
        initialOffsetX = { fullWidth -> fullWidth },
        animationSpec = tween(380, easing = Easing)
    ) + fadeIn(animationSpec = tween(280))

    val exitTransition = slideOutHorizontally(
        targetOffsetX = { fullWidth -> -fullWidth / 3 },
        animationSpec = tween(380, easing = Easing)
    ) + fadeOut(animationSpec = tween(280))

    val popEnterTransition = slideInHorizontally(
        initialOffsetX = { fullWidth -> -fullWidth / 3 },
        animationSpec = tween(380, easing = Easing)
    ) + fadeIn(animationSpec = tween(280))

    val popExitTransition = slideOutHorizontally(
        targetOffsetX = { fullWidth -> fullWidth },
        animationSpec = tween(380, easing = Easing)
    ) + fadeOut(animationSpec = tween(280))
}

/**
 * HyperOS 4 Press Scale Modifier
 * Compresses items to 0.96x on press and bounces back smoothly on release.
 */
@Composable
fun Modifier.hyperOsClickable(
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale = remember { Animatable(1f) }

    LaunchedEffect(isPressed) {
        if (isPressed) {
            scale.animateTo(
                targetValue = 0.96f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessHigh
                )
            )
        } else {
            scale.animateTo(
                targetValue = 1f,
                animationSpec = HyperOsMotion.PressSpring
            )
        }
    }

    return this
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

/**
 * HyperOS 4 Touch Feedback scale-only modifier (when click listener is handled separately)
 */
@Composable
fun Modifier.hyperOsPressScale(isPressed: Boolean): Modifier {
    val scale = remember { Animatable(1f) }

    LaunchedEffect(isPressed) {
        if (isPressed) {
            scale.animateTo(0.96f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessHigh))
        } else {
            scale.animateTo(1f, HyperOsMotion.PressSpring)
        }
    }

    return this.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}
