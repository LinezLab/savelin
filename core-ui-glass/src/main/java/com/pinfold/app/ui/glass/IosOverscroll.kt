package com.pinfold.app.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

data class IosOverscrollFactory(
    val config: IosOverscrollConfig,
    val scope: CoroutineScope,
) : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = IosOverscrollEffect(this)
    override fun hashCode(): Int = config.hashCode() * 31 + scope.hashCode()
    override fun equals(other: Any?): Boolean =
        other is IosOverscrollFactory && config == other.config && scope == other.scope
}

@Composable
fun rememberIosOverscrollFactory(config: IosOverscrollConfig): OverscrollFactory {
    val scope = rememberCoroutineScope()
    return remember(config, scope) { IosOverscrollFactory(config, scope) }
}

internal fun returnSpring(config: IosOverscrollConfig): SpringSpec<Float> = when (config.returnSpring) {
    "SOFT" -> spring(dampingRatio = 1f, stiffness = 150f)
    "BOUNCY" -> spring(dampingRatio = 0.5f, stiffness = 380f)
    "GLASS_SPRING" -> spring(
        dampingRatio = MotionSettings.damping(0.62f).coerceIn(0.5f, 0.72f),
        stiffness = MotionSettings.stiffness(340f),
    )
    else -> spring(dampingRatio = 0.98f, stiffness = 250f)
}

internal class IosOverscrollEffect(
    private val factory: IosOverscrollFactory,
) : OverscrollEffect {
    private val config get() = factory.config
    private var axis = 0 // 0 unknown, 1 vertical, 2 horizontal
    private var rawPx = 0f
    private val shown = mutableFloatStateOf(0f)
    private var viewportPx = 0f
    private val settleAnim = Animatable(0f)
    private var settleJob: Job? = null

    val shownOffset: MutableFloatState = shown
    val axisIsHorizontal: Boolean get() = axis == 2

    private val drawNode = object : Modifier.Node(), DrawModifierNode {
        override fun ContentDrawScope.draw() {
            viewportPx = if (axis == 2) size.width else size.height
            drawContent()
        }

        override fun onDetach() {
            settleJob?.cancel()
            settleJob = null
            super.onDetach()
        }
    }

    override val node: DelegatableNode get() = drawNode

    override val isInProgress: Boolean
        get() = shown.floatValue != 0f || settleJob?.isActive == true

    private fun updateShown() {
        val limit = viewportPx * config.maxFraction
        shown.floatValue = rubberBand(rawPx, limit, config.strength)
    }

    private fun limitPx(): Float = viewportPx * config.maxFraction

    /**
     * A spring settle hands its value to the finger: the pull that would draw [value] becomes rawPx,
     * so a new drag continues from the visible offset instead of jumping back to the old pull.
     */
    private fun adoptShown(value: Float) {
        rawPx = inverseRubberBand(value, limitPx(), config.strength)
    }

    private fun mainComponent(value: Offset): Float = if (axis == 2) value.x else value.y
    private fun mainOffset(value: Float): Offset = if (axis == 2) Offset(value, 0f) else Offset(0f, value)

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset {
        if (!config.enabled) return performScroll(delta)
        if (axis == 0) axis = if (abs(delta.x) > abs(delta.y)) 2 else 1
        // A finger that lands mid-settle takes the spring's visible offset as its starting pull, so the
        // content follows the touch from where it is drawn instead of snapping to the frozen pull.
        if (source == NestedScrollSource.UserInput && settleJob?.isActive == true) {
            settleJob?.cancel()
            settleJob = null
            adoptShown(shown.floatValue)
        }

        val requested = mainComponent(delta)
        var preConsumed = 0f
        var toScroll = requested

        if (rawPx != 0f && sign(requested) != sign(rawPx) && source == NestedScrollSource.UserInput) {
            val next = rawPx + requested
            if (next == 0f || sign(next) != sign(rawPx)) {
                preConsumed = requested - next
                rawPx = 0f
                toScroll = next
                updateShown()
            } else {
                rawPx = next
                preConsumed = requested
                toScroll = 0f
                updateShown()
            }
        }

        val consumedByScroll = mainComponent(performScroll(mainOffset(toScroll)))
        val leftover = toScroll - consumedByScroll
        if (abs(leftover) > 0.5f && source == NestedScrollSource.UserInput) {
            settleJob?.cancel()
            settleJob = null
            val hardLimit = viewportPx * config.maxFraction * 4f
            rawPx = (rawPx + leftover).coerceIn(-hardLimit, hardLimit)
            updateShown()
        }
        return mainOffset(preConsumed + consumedByScroll)
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity,
    ) {
        val consumed = performFling(velocity)
        val remaining = velocity - consumed
        val leftover = mainComponent(Offset(remaining.x, remaining.y))
        if (!config.enabled || !config.bounceOnFling || abs(leftover) < 1f) {
            settle(0f)
            return
        }
        val target = flingBounceTarget(
            leftover,
            viewportPx,
            config.flingShare,
            config.flingCapFraction,
        )
        rawPx = target
        updateShown()
        settle(leftover * config.flingShare)
    }

    /**
     * Springs the visible offset back to rest. The animated value is written straight to [shown]: the
     * old code re-derived it from the frozen pull, so the spring ran but the screen never moved and the
     * bounce read as dead. rawPx is now only the pull estimate, kept in step for a grab mid-settle.
     */
    private fun settle(initialVelocity: Float) {
        settleJob?.cancel()
        settleJob = factory.scope.launch {
            try {
                settleAnim.snapTo(shown.floatValue)
                val onFrame: (Float) -> Unit = { value ->
                    shown.floatValue = value
                    adoptShown(value)
                }
                if (config.reduceMotion) {
                    settleAnim.animateTo(0f, tween(150), block = { onFrame(value) })
                } else {
                    settleAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = returnSpring(config),
                        initialVelocity = initialVelocity,
                        block = { onFrame(value) },
                    )
                }
                rawPx = 0f
                shown.floatValue = 0f
            } catch (e: CancellationException) {
                throw e
            } finally {
                settleJob = null
            }
        }
    }
}
