package com.pinfold.app.ui.glass

import androidx.compose.ui.draw.drawWithContent

import androidx.compose.runtime.setValue

import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.ui.layout.boundsInWindow

import androidx.compose.ui.layout.onGloballyPositioned

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pinfold.app.ui.glass.theme.clear
import com.kyant.backdrop.drawBackdrop
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.util.fastCoerceIn

/** The ink drawn on a glass control: white on a candy tint, else the theme's ink. */
val LocalGlassInk = androidx.compose.runtime.compositionLocalOf { Color.Unspecified }

@Composable
internal fun rememberDelayedAction(): (() -> Unit) -> Unit {
    val scope = rememberCoroutineScope()
    val pending = remember { booleanArrayOf(false) }
    return remember(scope) {
        { action ->
            // A double tap is one action: the guard lasts for the delay and a short beat after it,
            // so a second tap during the beat (or an instant action's debounce window) is ignored.
            val millis = InteractionSettings.delayMillis
            if (!pending[0]) {
                pending[0] = true
                scope.launch {
                    if (millis > 0L) delay(millis)
                    action()
                    delay(TapGuardMillis)
                    pending[0] = false
                }
            }
        }
    }
}

/** How long a press keeps the action guard after it runs; also the debounce for instant actions. */
private const val TapGuardMillis = 250L

/**
 * The pressable glass both buttons share: refracts [LocalBackdrop], swells, leans, blooms and jiggles,
 * ticks once. A long-press only arms [onLongClick]; it runs when the finger lifts.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.glassControl(
    shape: Shape,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    tint: Color,
    surface: Color,
    blur: Dp,
    label: String?,
    fill: (() -> Color)? = null,
    tap: Feel? = Feel.Tap,
    bloom: Boolean = true,
    tintAt: (() -> Color)? = null,
    candyBase: Boolean = true,
    adaptWash: Boolean = true,
    /** Told the control's surround reading (the morph that grows out of a round button carries it on). */
    aroundOut: ((SurroundLuminance?) -> Unit)? = null,
    flatWash: Boolean = false,
    toastSurface: Boolean = false,
    enabled: Boolean = true,
    /** A draft material for a settings preview; null uses the applied app material. */
    styleOverride: GlassStyle? = null,
): Modifier {
    val backdrop = LocalBackdrop.current
    // Adaptive luminance on: the glass reads the screen around it and turns to suit, its frost,
    // colour and tint set by that instead of the glass preset. [adaptWash] false keeps the milk or
    // smoke off a control whose ink is the caller's (a chip's label), where only the glass adapts.
    val around = rememberSurroundLuminance()
    aroundOut?.invoke(around)
    val scope = rememberCoroutineScope()
    val dispatch = rememberDelayedAction()
    val latestClick by rememberUpdatedState(onClick)
    val haptics = LocalHaptics.current
    val currentHaptics by rememberUpdatedState(haptics)
    val hasLongClick by rememberUpdatedState(onLongClick != null)
    val touchHold = LocalTouchHold.current
    val holdEnabled = bloom && touchHold.enabled
    val highlight = remember(scope, holdEnabled, touchHold.delayMs, touchHold.effect) {
        InteractiveHighlight(
            scope,
            longPressExpand = holdEnabled,
            holdDelayMs = touchHold.delayMs,
            holdEffect = touchHold.effect,
            onLongPressExpand = {
                if (!hasLongClick) currentHaptics?.play(Feel.Bloom)
            },
        )
    }
    // an overlay opening (often by this very press) settles the press at once, so the scene under the
    // overlay stops changing and isn't redrawn under it frame after frame
    val overlays = LocalGlassOverlayHost.current
    if (overlays != null) LaunchedEffect(overlays, highlight) {
        androidx.compose.runtime.snapshotFlow { overlays.entries.isNotEmpty() }.collect { if (it) highlight.settle() }
    }
    val source = remember { MutableInteractionSource() }
    val armed = remember { booleanArrayOf(false) }
    val currentLongClick by rememberUpdatedState(onLongClick)
    LaunchedEffect(source) {
        source.interactions.collect { i ->
            when (i) {
                is PressInteraction.Release -> if (armed[0]) { armed[0] = false; currentLongClick?.invoke() }
                is PressInteraction.Cancel -> armed[0] = false
            }
        }
    }
    // The user's glass material always drives the frost, tint and rim; adaptive luminance only
    // layers its light/dark response on top, so changing the material is visibly reflected here.
    val style = styleOverride ?: GlassSettings.style
    // a toast surface answers the toast's fixed reading, not a recorded one (no layer to restore)
    val toastLum = toastLuminance
    val toastStyle = GlassSettings.style
    if (flatWash) {
        return this
            .then(around?.modifier ?: Modifier)
            .graphicsLayer { liquidPressTransform(highlight) }
            .wash(shape, if (surface.isSpecified) surface else clear.glass)
            .combinedClickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = { if (tap != null && highlight.expandProgress < 0.5f) haptics?.play(tap); dispatch(latestClick) },
                onLongClick = if (onLongClick != null) ({ armed[0] = true; haptics?.play(Feel.Bloom) }) else null,
            )
            .then(highlight.modifier)
            .then(highlight.gestureModifier)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
    }
    return this
        .then(around?.modifier ?: Modifier)
        .drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            shadow = null,
            effects = {
                if (toastSurface) {
                    // the toast's own lens and blur, not the control's press-grown ones
                    adaptiveGlassEffects(toastStyle, toastLum, 12.dp.toPx(), 12.dp.toPx(), 24.dp.toPx())
                } else {
                    // the same pressProgress that swells the control thickens its lens while held
                    val p = (highlight.pressProgress + highlight.expandProgress * 0.6f).fastCoerceIn(0f, 1.6f)
                    val lensH = (12f + 6f * p).dp.toPx()
                    val lensA = (24f + 14f * p).dp.toPx()
                    if (around != null) adaptiveGlassEffects(style, around.value, blur.toPx(), lensH, lensA)
                    else glassEffects(style, blur.toPx(), lensH, lensA)
                }
            },
            highlight = {
                val p = (highlight.pressProgress + highlight.expandProgress).fastCoerceIn(0f, 1f)
                glassHighlight(if (toastSurface) toastStyle else style)?.let { h -> h.copy(alpha = (h.alpha * (1f + 0.8f * p)).coerceIn(0f, 1f)) }
            },
            layerBlock = { liquidPressTransform(highlight) },
            onDrawSurface = {
                if (toastSurface) {
                    drawRect(adaptiveWash(toastLum).glassTint(toastStyle))
                } else {
                    // tintAt is read here, while drawing, so a colour that follows a pager recomposes nothing
                    val t = tintAt?.invoke() ?: tint
                    if (t.isSpecified) {
                        // a soft white base first, so the candy comes out vivid over dark and light alike
                        if (candyBase) drawRect(Color.White.copy(alpha = 0.42f))
                        drawRect(t, blendMode = BlendMode.Hue)
                        drawRect(t.copy(alpha = if (candyBase) 0.8f else 0.75f))
                    } else if (around != null && adaptWash) {
                        drawRect(adaptiveWash(around.value).let { it.copy(alpha = it.alpha * 0.7f) }.glassTint(style))
                    }
                    if (surface.isSpecified) drawRect(surface.glassTint(style))
                    // read here, while drawing, so a colour animating in changes pixels and recomposes nothing
                    val f = fill?.invoke()
                    if (f != null && f.alpha > 0f) drawRect(f)
                }
            },
        )
        .combinedClickable(
            interactionSource = source,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = { if (tap != null && highlight.expandProgress < 0.5f) haptics?.play(tap); dispatch(latestClick) },
            onLongClick = if (onLongClick != null) ({ armed[0] = true; haptics?.play(Feel.Bloom) }) else null,
        )
        .then(highlight.modifier)
        .then(highlight.gestureModifier)
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
}

/** How long Back's glass plays before its screen goes: the press shows, then it springs back. */
const val BackBeatMillis = 300L

/**
 * [action] a beat after the tap, so a glass button's press and spring-back are seen before its screen
 * goes (Back). A second tap in the beat does nothing.
 */
@Composable
fun rememberBeat(action: () -> Unit, millis: Long = BackBeatMillis): () -> Unit {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(action)
    val going = remember { booleanArrayOf(false) }
    return remember(scope, millis) {
        {
            if (!going[0]) {
                going[0] = true
                scope.launch {
                    delay(millis)
                    going[0] = false
                    latest()
                }
            }
        }
    }
}

/**
 * A glass bar or capsule that holds buttons of its own (a toolbar, a group of bar buttons): the glass
 * of every glass control, swelling, leaning and jiggling under the finger by Settings ▸ Motion as iOS
 * 26's bars do, while the buttons inside take the taps. Its tint and blur are the glass style's
 * (Settings ▸ liquid glass), so it shows what's under it, the page in the viewer.
 */
@Composable
fun Modifier.glassBar(shape: Shape = ChromeCapsule, surface: Color = Color.Unspecified, blur: Dp = 2.dp): Modifier {
    val backdrop = LocalBackdrop.current
    val scope = rememberCoroutineScope()
    val highlight = remember(scope) { InteractiveHighlight(scope) }
    val around = rememberSurroundLuminance()
    val style = GlassSettings.style
    return this
        .then(around?.modifier ?: Modifier)
        .drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            shadow = null,
            effects = {
                val p = highlight.pressProgress.fastCoerceIn(0f, 1f)
                val lensH = (12f + 6f * p).dp.toPx()
                val lensA = (24f + 14f * p).dp.toPx()
                if (around != null) adaptiveGlassEffects(style, around.value, blur.toPx(), lensH, lensA)
                else glassEffects(style, blur.toPx(), lensH, lensA)
            },
            highlight = {
                val p = highlight.pressProgress.fastCoerceIn(0f, 1f)
                glassHighlight(style)?.let { h -> h.copy(alpha = (h.alpha * (1f + 0.8f * p)).coerceIn(0f, 1f)) }
            },
            layerBlock = { liquidPressTransform(highlight) },
            onDrawSurface = {
                if (around != null) drawRect(adaptiveWash(around.value).let { it.copy(alpha = it.alpha * 0.7f) }.glassTint(style))
                if (surface.isSpecified) drawRect(surface.glassTint(style))
            },
        )
        .then(highlight.modifier)
        .then(highlight.gestureModifier)
}

/**
 * A glass capsule. With [tint] it's the vivid candy button (white ink); without, a neutral pill.
 */
@Composable
fun GlassPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    surface: Color = SavelinGlass.wash,
    height: Dp = 48.dp,
    blur: Dp = 12.dp,
    horizontalPadding: Dp = 16.dp,
    onLongClick: (() -> Unit)? = null,
    label: String? = null,
    tintAt: (() -> Color)? = null,
    tap: Feel? = Feel.Tap,
    flatWash: Boolean = false,
    toastSurface: Boolean = false,
    enabled: Boolean = true,
    styleOverride: GlassStyle? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val candy = tint.isSpecified || tintAt != null
    val probe = if (candy) InkProbe(Modifier, Color.White)
        else if (toastSurface) InkProbe(Modifier, toastInk(toastLuminance))
        else rememberGlassInk(clear.ink)
    CompositionLocalProvider(LocalGlassInk provides probe.color) {
        Row(
            modifier
                .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
                .then(probe.modifier)
                .glassControl(ChromeCapsule, onClick, onLongClick, tint, if (tintAt != null) Color.Unspecified else surface, blur, label, tap = tap, bloom = true, tintAt = tintAt, flatWash = flatWash, toastSurface = toastSurface, enabled = enabled, styleOverride = styleOverride)
                .height(height)
                .padding(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/**
 * A small glass capsule that holds anything (a filter, a count, a checklist row, a fan item): the very
 * glass of [GlassPill], Back and the menu buttons, so it swells, leans and blooms the same way.
 * [fill] is an optional colour over the glass (a chosen chip's lemon, a ticked row), read while
 * drawing so it can animate for free. [tap] is the haptic on a tap; null leaves it to the caller.
 * [bloom] false keeps a long press from growing a control that has no long-press job.
 */
@Composable
fun GlassChip(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    // the toast's low-alpha neutral wash and lens, so every chip reads straight through
    surface: Color = SavelinGlass.wash,
    fill: (() -> Color)? = null,
    blur: Dp = 12.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    tap: Feel? = Feel.Tap,
    bloom: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    label: String? = null,
    ink: Color = clear.ink,
    flatWash: Boolean = false,
    toastSurface: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    CompositionLocalProvider(LocalGlassInk provides if (toastSurface) toastInk(toastLuminance) else ink) {
        Row(
            modifier
                .glassControl(Capsule, onClick, onLongClick, Color.Unspecified, surface, blur, label, fill, tap, bloom, adaptWash = false, flatWash = flatWash, toastSurface = toastSurface)
                .height(height)
                .padding(contentPadding),
            horizontalArrangement = horizontalArrangement,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/**
 * The old app's capsule, continuous corners and all, for chrome that stays put (pills, bars): a path
 * clip costs nothing there. Chips and cards that scroll use the circular [Capsule].
 */
val ChromeCapsule = com.kyant.shapes.Capsule

/** The old app's header circle: 40 dp of natural glass (no wash), so every header reads the same. */
val HeaderButtonSize = 40.dp

/** The round glass button of a screen's header (Back, More, the desk's menu). */
@Composable
fun HeaderGlassButton(onClick: () -> Unit, label: String, modifier: Modifier = Modifier, size: Dp = HeaderButtonSize, content: @Composable () -> Unit) {
    GlassCircle(onClick = onClick, modifier = modifier, size = size, label = label, ink = clear.ink) { content() }
}

/** Material's rounded arrow_back_ios_new, the old app's Back glyph. */
val BackArrow: ImageVector by lazy {
    ImageVector.Builder("BackArrow", 24.dp, 24.dp, 24f, 24f).addPath(
        PathParser().parsePathString(
            "M16.62,2.99c-0.49,-0.49 -1.28,-0.49 -1.77,0L6.54,11.3c-0.39,0.39 -0.39,1.02 0,1.41l8.31,8.31c0.49,0.49 1.28,0.49 1.77,0 0.49,-0.49 0.49,-1.28 0,-1.77L9.38,12l7.25,-7.25c0.48,-0.48 0.48,-1.28 -0.01,-1.76z"
        ).toNodes(),
        fill = SolidColor(Color.Black),
    ).build()
}

/** Back, as the old app's: a 40 dp glass circle, a 16 dp arrow, leaving a beat after the press. */
@Composable
fun GlassBackButton(onBack: () -> Unit, modifier: Modifier = Modifier, label: String? = null, immediate: Boolean = false) {
    val beat = rememberBeat(onBack)
    GlassCircle(
        onClick = if (immediate) onBack else beat,
        modifier = modifier,
        size = HeaderButtonSize,
        label = label ?: "Back",
    ) {
        GlassIcon(BackArrow, null, Modifier.size(16.dp))
    }
}

/**
 * An icon button inside a glass bar or capsule: no glass of its own (glass on glass reads as two
 * buttons stacked), just the glyph in the bar's ink and a soft press.
 */
@Composable
fun BarGlyphButton(onClick: () -> Unit, label: String, modifier: Modifier = Modifier, size: Dp = 40.dp, enabled: Boolean = true, content: @Composable () -> Unit) {
    Box(
        modifier.size(size).clip(CircleShape).pressable(onClick, enabled = enabled, pressedScale = 0.88f).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** A round glass button, usually an icon. */
@Composable
fun GlassCircle(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = HeaderButtonSize,
    tint: Color = Color.Unspecified,
    surface: Color = SavelinGlass.wash,
    onLongClick: (() -> Unit)? = null,
    label: String? = null,
    ink: Color = Color.Unspecified,
    tap: Feel? = Feel.Tap,
    flatWash: Boolean = false,
    toastSurface: Boolean = false,
    content: @Composable () -> Unit,
) {
    // over a document the glyph takes dark or white ink from the page around it, as the old app's
    val probe = if (tint.isSpecified) InkProbe(Modifier, Color.White)
        else if (toastSurface) InkProbe(Modifier, toastInk(toastLuminance))
        else rememberGlassInk(if (ink.isSpecified) ink else clear.ink)
    // where it is, so a menu it opens can grow out of it (MorphButtonSurface) and it can step aside meanwhile
    var at by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val glyph by androidx.compose.runtime.rememberUpdatedState(content)
    val inkNow = probe.color
    // its adaptive reading, for the morph to wear the very same glass at the button's end
    val around = androidx.compose.runtime.remember { arrayOfNulls<SurroundLuminance>(1) }
    androidx.compose.runtime.DisposableEffect(at, GlassSettings.adaptive) {
        val r = at
        if (r != null) {
            MorphAnchors.register(r) { CompositionLocalProvider(LocalGlassInk provides inkNow) { glyph() } }
            MorphAnchors.setTint(r, tint)
            MorphAnchors.setSurround(r, around[0])
        }
        onDispose { if (r != null) { MorphAnchors.unregister(r); MorphAnchors.setSurround(r, null) } }
    }
    CompositionLocalProvider(LocalGlassInk provides probe.color) {
        Box(
            modifier.then(probe.modifier)
                .onGloballyPositioned { at = it.boundsInWindow() }
                // stepped aside while its glass is a menu: not drawn at all (a layer's alpha alone left it in
                // the copy of the screen the menu's glass bends, where the lens smeared its glyph)
                .drawWithContent { if (at?.let { MorphAnchors.hides(it) } != true) drawContent() }
                .size(size).glassControl(CircleShape, onClick, onLongClick, tint, surface, 2.dp, label, tap = tap, bloom = true, candyBase = false, aroundOut = { around[0] = it }, flatWash = flatWash, toastSurface = toastSurface),
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}
