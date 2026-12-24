package com.pinfold.app.ui.glass

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pinfold.app.ui.glass.theme.clear
import com.kyant.backdrop.drawBackdrop
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * A still glass surface (bars, the dock's body, panels, sheets): refracts [LocalBackdrop] through
 * [shape], washed with [wash]. No shadow, ever.
 */
@Composable
fun Modifier.glass(
    shape: Shape,
    wash: Color = clear.glass,
    blur: Dp = 8.dp,
    lensHeight: Dp = 16.dp,
    lensAmount: Dp = 24.dp,
    styleOverride: GlassStyle? = null,
    luminance: GlassLuminance? = null,
    scaleByStyle: Boolean = true,
    tintWash: Boolean = true,
    luminanceValue: Float? = null,
): Modifier {
    val backdrop = LocalBackdrop.current
    val style = styleOverride ?: GlassSettings.style
    val effectStyle = if (scaleByStyle) style else style.copy(blur = 1f, refractionHeight = 1f, refractionAmount = 1f)
    fun Color.surfaceWash(): Color = if (tintWash) glassTint(style) else this
    // adaptive: the glass answers what is behind it instead of wearing the theme's wash
    if (luminance != null) return clip(shape).drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        shadow = null,
        effects = { adaptiveGlassEffects(effectStyle, luminance.value, blur.toPx(), lensHeight.toPx(), lensAmount.toPx()) },
        highlight = { glassHighlight(style) },
        onDrawBackdrop = luminance.recorder,
        onDrawSurface = { drawRect(adaptiveWash(luminance.value).surfaceWash()) },
    )
    // The toast recipe with a fixed reading: same effects and wash, without a per-surface recorder.
    if (luminanceValue != null && luminance == null) return clip(shape).drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        shadow = null,
        effects = { adaptiveGlassEffects(effectStyle, luminanceValue, blur.toPx(), lensHeight.toPx(), lensAmount.toPx()) },
        highlight = { glassHighlight(style) },
        onDrawSurface = { drawRect(adaptiveWash(luminanceValue).glassTint(style)) },
    )
    // Adaptive luminance on: a still surface (a bar, a panel, a sheet) takes its frost and light
    // from what is around it. It keeps its own wash: what is written on it is in the theme's ink.
    val around = rememberSurroundLuminance()
    if (around != null && styleOverride == null) {
        val base = style.adaptiveBase.let { if (scaleByStyle) it else it.copy(blur = 1f, refractionHeight = 1f, refractionAmount = 1f) }
        return clip(shape).then(around.modifier).drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            shadow = null,
            effects = { adaptiveGlassEffects(base, around.value, blur.toPx(), lensHeight.toPx(), lensAmount.toPx()) },
            highlight = { glassHighlight(base) },
            onDrawSurface = { if (wash.isSpecified) drawRect(wash.surfaceWash()) },
        )
    }
    return clip(shape).drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        shadow = null,
        effects = { glassEffects(effectStyle, blur.toPx(), lensHeight.toPx(), lensAmount.toPx()) },
        highlight = { glassHighlight(style) },
        onDrawSurface = { if (wash.isSpecified) drawRect(wash.surfaceWash()) },
    )
}

/**
 * A glass card whose children refract the card itself: its surface is a sibling layer under [content],
 * so a glass button inside reads as part of the same frosted sheet, not a hole punched through it.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedRectangle(28.dp),
    wash: Color = clear.glass,
    blur: Dp = 8.dp,
    lensHeight: Dp = 16.dp,
    lensAmount: Dp = 24.dp,
    styleOverride: GlassStyle? = null,
    luminance: GlassLuminance? = null,
    scaleByStyle: Boolean = true,
    tintWash: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val below = LocalBackdrop.current
    val layer = rememberLayerBackdrop()
    val combined = rememberCombinedBackdrop(below, layer)
    Box(modifier) {
        Box(Modifier.matchParentSize().layerBackdrop(layer).glass(shape, wash, blur, lensHeight, lensAmount, styleOverride = styleOverride, luminance = luminance, scaleByStyle = scaleByStyle, tintWash = tintWash))
        CompositionLocalProvider(LocalBackdrop provides combined) { Column(content = content) }
    }
}

/**
 * A painted surface (a desk card) that glass can sit on: [paint] is drawn as a sibling layer under
 * [content], so a [GlassChip] inside refracts the card's own colour instead of the wallpaper behind it.
 * (A glass control can't refract the layer it is drawn in, hence two layers.)
 */
@Composable
fun GlassHost(
    modifier: Modifier = Modifier,
    paint: @Composable BoxScope.() -> Unit,
    opaque: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val below = LocalBackdrop.current
    val layer = rememberLayerBackdrop()
    // an opaque paint hides what's below anyway; sampling only it keeps the glass on it still while
    // the whole host scrolls (nothing to re-blur), where the wallpaper behind would move every frame
    val combined = if (opaque) layer else rememberCombinedBackdrop(below, layer)
    Box(modifier) {
        Box(Modifier.matchParentSize().layerBackdrop(layer), content = paint)
        CompositionLocalProvider(LocalBackdrop provides combined) { content() }
    }
}

/**
 * The wash panel scrolling lists use: the glass's tint and its lit rim without the backdrop pass.
 * Over the aurora's soft gradients a blur changes almost nothing, but re-sampling every panel on
 * every scrolled frame costs a lot; floating chrome keeps the real glass.
 */
@Composable
fun Modifier.wash(shape: Shape = RoundedRectangle(28.dp), tint: Color = clear.glass): Modifier {
    val dark = clear.dark
    val rimTop = Color.White.copy(alpha = if (dark) 0.16f else 0.70f)
    val rimBottom = Color.White.copy(alpha = if (dark) 0.03f else 0.18f)
    return clip(shape)
        .background(tint.glassTint(GlassSettings.style))
        .border(1.dp, Brush.verticalGradient(listOf(rimTop, rimBottom)), shape)
}

/** The [wash] of a panel (a file card, a group of rows), with its 20 dp continuous corners. */
@Composable
fun washPanel(): Modifier = Modifier.wash(RoundedRectangle(20.dp))

/** A [wash] panel holding rows. */
@Composable
fun WashPanel(modifier: Modifier = Modifier, shape: Shape = RoundedRectangle(28.dp), content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.wash(shape), content = content)
}

/** A glass panel holding rows: 28 dp continuous corners. */
@Composable
fun GlassPanel(modifier: Modifier = Modifier, shape: Shape = RoundedRectangle(28.dp), wash: Color = clear.glass, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.glass(shape, wash), content = content)
}

/**
 * A flat pressable (a row, a tile, a card): sinks under the finger and eases back (no bounce: that
 * is the glass buttons'), one haptic per tap. No ripple.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.pressable(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    pressedScale: Float = Fluid.PressedScale,
    role: Role = Role.Button,
    enabled: Boolean = true,
    feel: Feel? = Feel.Tap,
    /** A card's rim lights up with the very same pressProgress that sinks it. */
    pressedRim: Shape? = null,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val jelly = rememberJellyPress(source, pressedScale)
    val dispatch = rememberDelayedAction()
    val latestClick by rememberUpdatedState(onClick)
    val haptics = LocalHaptics.current
    val rim = if (pressedRim != null) Modifier.drawWithContent {
        drawContent()
        val p = jelly.progress
        val corner = pressedRim as? RoundedCornerShape
        if (p > 0f && corner != null) {
            val r = corner.topStart.toPx(size, this)
            drawRoundRect(
                color = Color.White.copy(alpha = 0.38f * p),
                cornerRadius = CornerRadius(r),
                style = Stroke(width = 2.dp.toPx()),
            )
        }
    } else Modifier
    return this.then(rim).graphicsLayer {
        scaleX = jelly.scale
        scaleY = jelly.scale
    }.combinedClickable(
        interactionSource = source,
        indication = null,
        enabled = enabled,
        role = role,
        onClick = { if (feel != null) haptics?.play(feel); dispatch(latestClick) },
        onLongClick = onLongClick?.let { l -> { haptics?.play(Feel.Bloom); jelly.rest(); l() } },
    )
}

/** An icon in the ink of the glass it sits on. */
@Composable
fun GlassIcon(icon: ImageVector, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = Color.Unspecified) {
    val ink = when {
        tint.isSpecified -> tint
        LocalGlassInk.current.isSpecified -> LocalGlassInk.current
        else -> clear.ink
    }
    Icon(icon, contentDescription, modifier, tint = ink)
}
