package com.pinfold.app.ui.glass

import kotlin.math.abs
import kotlin.math.sign

data class IosOverscrollConfig(
    val enabled: Boolean = true,
    val bounceStyle: String = "IOS",
    val strength: Float = 0.55f,
    val maxFraction: Float = 0.25f,
    val flingShare: Float = 0.28f,
    val flingCapFraction: Float = 0.12f,
    val returnSpring: String = "GLASS_SPRING",
    val bounceOnFling: Boolean = true,
    val bounceShortContent: Boolean = true,
    val bounceHorizontal: Boolean = true,
    val iosMomentum: Boolean = false,
    val reduceMotion: Boolean = false,
    val powerSave: Boolean = false,
)

internal fun rubberBand(x: Float, d: Float, c: Float): Float {
    if (!x.isFinite() || d <= 0f || c <= 0f || x == 0f) return 0f
    val magnitude = d * (1f - 1f / (abs(x) * c / d + 1f))
    return magnitude.coerceIn(0f, d) * sign(x)
}

/** The pull that [rubberBand] would have turned into [shown], so a spring settle can hand the rest back to the finger. */
internal fun inverseRubberBand(shown: Float, d: Float, c: Float): Float {
    if (!shown.isFinite() || d <= 0f || c <= 0f || shown == 0f) return 0f
    val magnitude = abs(shown).coerceAtMost(d * 0.999f)
    val pull = d / c * (d / (d - magnitude) - 1f)
    return if (pull.isFinite()) pull * sign(shown) else 0f
}

internal fun flingBounceTarget(
    remainingVelocity: Float,
    viewportPx: Float,
    share: Float,
    capFraction: Float,
): Float {
    if (!remainingVelocity.isFinite() || viewportPx <= 0f || share <= 0f || capFraction <= 0f) return 0f
    val cap = viewportPx * capFraction
    val projected = remainingVelocity * share * 0.16f
    return projected.coerceIn(-cap, cap)
}

fun scrollConfigFromStyle(
    style: ComponentGlassStyle,
    reduceMotion: Boolean = false,
    powerSave: Boolean = false,
): IosOverscrollConfig {
    val styleName = style.bounceStyle.ifBlank { "IOS" }
    val reduced = reduceMotion || powerSave
    val scale = if (powerSave) 0.5f else 1f
    return IosOverscrollConfig(
        enabled = styleName != "OFF",
        bounceStyle = styleName,
        strength = style.bounceStrength.coerceIn(0.35f, 0.75f),
        maxFraction = (style.bounceMaxFraction.coerceIn(0.10f, 0.35f) * scale).coerceAtMost(0.35f),
        flingShare = style.bounceFlingShare.coerceIn(0.10f, 0.40f) * scale,
        flingCapFraction = style.bounceFlingCapFraction.coerceIn(0.04f, 0.20f) * scale,
        returnSpring = style.bounceReturnSpring.ifBlank { "GLASS_SPRING" },
        bounceOnFling = style.bounceOnFling && !reduced,
        bounceShortContent = style.bounceShortContent,
        bounceHorizontal = style.bounceHorizontal,
        iosMomentum = style.iosMomentum && !reduced,
        reduceMotion = reduced,
        powerSave = powerSave,
    )
}
