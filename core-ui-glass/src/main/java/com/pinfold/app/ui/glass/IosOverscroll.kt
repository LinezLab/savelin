package com.pinfold.app.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

internal const val OVERSCROLL_MAX_FRACTION_CAP = 0.25f
internal const val OVERSCROLL_FLING_CAP_FRACTION = 0.12f

private val decay = exponentialDecay<Float>()

/**
 * Runtime tuning for the custom rubber band. The six primary values mirror Settings; the trailing
 * values carry the active Motion style and the accessibility/power state into the settle spring.
 */
data class IosOverscrollConfig(
    val enabled: Boolean = true,
    val coefficient: Float = 0.55f,
    val maxFraction: Float = 0.25f,
    val flingShare: Float = 0.28f,
    val flingCapFraction: Float = 0.12f,
    val reduceMotion: Boolean = false,
    val bounceOnFling: Boolean = true,
    val bounceShortContent: Boolean = true,
    val bounceHorizontal: Boolean = true,
    val iosMomentum: Boolean = false,
    val motionBounce: Float = 0.55f,
    val motionSpeed: Float = 1f,
)

/** Singleton factory: one effect instance per scrollable, shared configuration for all of them. */
object IosOverscrollFactory : OverscrollFactory {
    val config = mutableStateOf(IosOverscrollConfig())

    fun update(value: IosOverscrollConfig) {
        if (config.value != value) config.value = value
    }

    override fun createOverscrollEffect(): OverscrollEffect = IosOverscrollEffect(this)
    override fun hashCode(): Int = 0x494F5305
    override fun equals(other: Any?): Boolean = other === this
}

/**
 * Pure rubber-band math: d * (1 - 1 / (abs(x) * c / d + 1)) * sign(x).
 * [d] is the hard viewport-derived limit; [c] controls how quickly the curve approaches it.
 */
fun rubberBand(x: Float, d: Float, c: Float): Float {
    if (x == 0f || !x.isFinite() || d <= 0f || !d.isFinite() || c <= 0f || !c.isFinite()) return 0f
    val value = d * (1f - 1f / (abs(x) * c / d + 1f))
    return value.coerceIn(0f, d) * sign(x)
}

/** Exponential-decay projection of the unconsumed fling velocity, capped at a fraction of the viewport. */
fun flingBounceTarget(
    remainingVelocity: Float,
    viewportPx: Float,
    share: Float = 0.28f,
    capFraction: Float = 0.12f,
): Float {
    if (!remainingVelocity.isFinite() || viewportPx <= 0f || !viewportPx.isFinite()) return 0f
    val projected = decay.calculateTargetValue(0f, remainingVelocity * share.coerceIn(0f, 1f))
    val cap = viewportPx * capFraction.coerceIn(0f, OVERSCROLL_MAX_FRACTION_CAP)
    return projected.coerceIn(-cap, cap)
}

/** Soft / iOS / Bouncy anchors from MotionStyle.bounce, scaled by MotionStyle.speed. */
private fun settleSpec(config: IosOverscrollConfig): FiniteAnimationSpec<Float> {
    if (config.reduceMotion) return tween(150)
    val bounce = config.motionBounce.coerceIn(0f, 1f)
    val damping: Float
    val stiffness: Float
    if (bounce <= 0.55f) {
        val t = ((bounce - 0.2f) / 0.35f).coerceIn(0f, 1f)
        damping = 1f - 0.03f * t
        stiffness = 150f + 100f * t
    } else {
        val t = ((bounce - 0.55f) / 0.2f).coerceIn(0f, 1f)
        damping = 0.97f - 0.37f * t
        stiffness = 250f + 100f * t
    }
    return spring(
        dampingRatio = damping.coerceIn(0.6f, 1f),
        stiffness = stiffness * config.motionSpeed.coerceIn(0.4f, 2.5f),
    )
}

/**
 * Draw-only rubber band. The overscroll node translates the scrollable's content in the draw phase;
 * it never changes layout, state or touch coordinates, so nav auto-hide and scroll positions only
 * ever see the real grid fields. The axis is inferred from the larger component of the scroll delta
 * (an OverscrollEffect has no axis parameter) and reused by the draw node and fling handler.
 */
internal class IosOverscrollEffect(
    private val factory: IosOverscrollFactory,
    initialViewportPx: Float = 0f,
) : OverscrollEffect {
    private var rawPx = 0f
    private val shown = mutableFloatStateOf(0f)
    private val release = Animatable(0f)
    private val settleScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    private var settleJob: Job? = null
    private var viewportWidthPx = initialViewportPx
    private var viewportHeightPx = initialViewportPx
    private var vertical = true
    private var contentMovedThisGesture = false

    private fun config(): IosOverscrollConfig = factory.config.value

    private fun viewportPx(): Float = if (vertical) viewportHeightPx else viewportWidthPx

    private fun limitPx(): Float =
        viewportPx() * config().maxFraction.coerceIn(0f, OVERSCROLL_MAX_FRACTION_CAP)

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset {
        val c = config()
        if (!c.enabled || (delta.x == 0f && delta.y == 0f)) return performScroll(delta)

        vertical = abs(delta.y) >= abs(delta.x)
        if (!vertical && !c.bounceHorizontal) return performScroll(delta)
        val primary = if (vertical) delta.y else delta.x
        if (primary == 0f) return performScroll(delta)

        // Reverse drag first: spend the finger's delta releasing existing tension, with no jump.
        var preConsumed = 0f
        if (rawPx != 0f && sign(primary) != sign(rawPx)) {
            val next = rawPx + primary
            preConsumed = if (next == 0f || sign(next) != sign(rawPx)) -rawPx else primary
            rawPx = if (preConsumed == primary) next else 0f
            shown.floatValue = rubberBand(rawPx, limitPx(), c.coefficient)
        }

        val remaining = primary - preConsumed
        val request = if (vertical) Offset(0f, remaining) else Offset(remaining, 0f)
        val consumedOffset = performScroll(request)
        val consumed = if (vertical) consumedOffset.y else consumedOffset.x
        if (abs(consumed) > 0.5f) contentMovedThisGesture = true

        val leftover = remaining - consumed
        var overscrollConsumed = 0f
        if (source == NestedScrollSource.UserInput && abs(leftover) > 0.5f) {
            settleJob?.cancel()
            val allowBounce = c.bounceShortContent || contentMovedThisGesture
            if (allowBounce) {
                val hardLimit = limitPx() * 4f
                rawPx = (rawPx + leftover).coerceIn(-hardLimit, hardLimit)
                shown.floatValue = rubberBand(rawPx, limitPx(), c.coefficient)
                overscrollConsumed = leftover
            }
        }
        val total = preConsumed + consumed + overscrollConsumed
        return if (vertical) Offset(0f, total) else Offset(total, 0f)
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity,
    ) {
        val c = config()
        settleJob?.cancel()
        val consumed = performFling(velocity)
        val remaining = if (vertical) velocity.y - consumed.y else velocity.x - consumed.x
        contentMovedThisGesture = false

        val cap = viewportPx() * c.flingCapFraction.coerceIn(0f, OVERSCROLL_MAX_FRACTION_CAP)
        val target = when {
            !c.enabled -> 0f
            !c.bounceOnFling -> 0f
            abs(remaining) < 1f -> 0f
            else -> flingBounceTarget(remaining, viewportPx(), c.flingShare, c.flingCapFraction)
        }
        if (target == 0f) {
            rawPx = 0f
        }
        settleJob = settleScope.launch {
            try {
                val spec = settleSpec(c)
                if (target != 0f) {
                    release.snapTo(shown.floatValue)
                    val momentum = if (c.iosMomentum) remaining * c.flingShare else 0f
                    release.animateTo(
                        targetValue = target,
                        initialVelocity = momentum,
                        animationSpec = spec,
                    ) {
                        shown.floatValue = value.coerceIn(-cap, cap)
                    }
                }
                release.snapTo(shown.floatValue)
                release.animateTo(targetValue = 0f, animationSpec = spec) {
                    shown.floatValue = value
                }
                shown.floatValue = 0f
                rawPx = 0f
                settleJob = null
            } catch (cancellation: CancellationException) {
                throw cancellation
            }
        }
    }

    override val isInProgress: Boolean
        get() = rawPx != 0f || shown.floatValue != 0f || release.isRunning

    override val node: DelegatableNode = object : Modifier.Node(), DrawModifierNode {
        override fun ContentDrawScope.draw() {
            viewportWidthPx = size.width
            viewportHeightPx = size.height
            val offset = shown.floatValue
            if (offset == 0f) {
                drawContent()
            } else if (vertical) {
                translate(0f, offset) { this@draw.drawContent() }
            } else {
                translate(offset, 0f) { this@draw.drawContent() }
            }
        }
    }
}
