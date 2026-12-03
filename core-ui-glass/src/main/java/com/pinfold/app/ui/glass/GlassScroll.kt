package com.pinfold.app.ui.glass

import androidx.compose.animation.core.FloatExponentialDecaySpec
import androidx.compose.animation.core.animateDecay
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.abs

private const val GLASS_FLING_FRICTION = 0.48f
private const val GLASS_FLING_MAX_VELOCITY = 12_000f
private const val GLASS_BOUND_EPSILON = 0.5f

private class DecayAtBound : RuntimeException("scroll container reached its bound")

private class GlassDecayFlingBehavior : FlingBehavior {
    override suspend fun androidx.compose.foundation.gestures.ScrollScope.performFling(initialVelocity: Float): Float {
        if (abs(initialVelocity) <= 1f) return initialVelocity
        var applied = 0f
        var leftover = initialVelocity
        try {
            animateDecay(
                initialValue = 0f,
                initialVelocity = initialVelocity.coerceIn(-GLASS_FLING_MAX_VELOCITY, GLASS_FLING_MAX_VELOCITY),
                animationSpec = FloatExponentialDecaySpec(GLASS_FLING_FRICTION),
            ) { value, velocity ->
                val delta = value - applied
                val consumed = scrollBy(delta)
                applied += consumed
                leftover = velocity
                if (abs(delta - consumed) > GLASS_BOUND_EPSILON) throw DecayAtBound()
            }
        } catch (_: DecayAtBound) {
        }
        return leftover
    }
}

@Composable
fun rememberGlassFlingBehavior(reduceMotion: Boolean = MotionSettings.reduceMotion): FlingBehavior {
    val plain = ScrollableDefaults.flingBehavior()
    return remember(reduceMotion) { if (reduceMotion) plain else GlassDecayFlingBehavior() }
}

@Composable
fun rememberGlassOverscrollEffect(): OverscrollEffect? {
    val factory = LocalOverscrollFactory.current
    return if (factory is IosOverscrollFactory) {
        remember(factory) { factory.createOverscrollEffect() }
    } else {
        rememberOverscrollEffect()
    }
}

@Composable
fun Modifier.glassOverscrollLayer(effect: OverscrollEffect?): Modifier {
    val offset = (effect as? IosOverscrollEffect)?.shownOffset
        ?: return this
    return this.graphicsLayer {
        translationX = if (effect.isHorizontal()) offset.floatValue else 0f
        translationY = if (effect.isHorizontal()) 0f else offset.floatValue
    }
}

private fun OverscrollEffect.isHorizontal(): Boolean = this is IosOverscrollEffect && axisIsHorizontal

@Composable
fun Modifier.glassVerticalScroll(
    state: ScrollState,
    reduceMotion: Boolean = MotionSettings.reduceMotion,
    allowBounce: Boolean = true,
): Modifier {
    val effect = rememberGlassOverscrollEffect()
    val fling = rememberGlassFlingBehavior(reduceMotion)
    return this
        .glassOverscrollLayer(if (allowBounce) effect else null)
        .verticalScroll(
            state = state,
            overscrollEffect = if (allowBounce) effect else null,
            flingBehavior = fling,
        )
}

@Composable
fun Modifier.glassHorizontalScroll(
    state: ScrollState,
    reduceMotion: Boolean = MotionSettings.reduceMotion,
    allowBounce: Boolean = ComponentGlass.resolveScrollConfig().bounceHorizontal,
): Modifier {
    val effect = rememberGlassOverscrollEffect()
    val fling = rememberGlassFlingBehavior(reduceMotion)
    return this
        .glassOverscrollLayer(if (allowBounce) effect else null)
        .horizontalScroll(
            state = state,
            overscrollEffect = if (allowBounce) effect else null,
            flingBehavior = fling,
        )
}
