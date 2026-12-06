package com.pinfold.app.ui.glass

import android.content.Context
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * How springy the glass moves: multipliers on the designed physics, so [Normal] is the design exactly.
 * [bounce] 0.5 is the design (higher overshoots more); [speed] scales stiffness; [press] how far a
 * control swells or dips under the finger; [wobble] the release jiggle; [stretch] the lean toward a
 * dragging finger; [bloom] how much a long-pressed control grows.
 */
@Immutable
data class MotionStyle(
    val bounce: Float = 0.5f,
    val speed: Float = 1f,
    val press: Float = 1f,
    val wobble: Float = 1f,
    val stretch: Float = 1f,
    val bloom: Float = 1f,
) {
    val label: String
        get() = when (this) {
            Calm -> "Calm"
            Normal -> "Normal"
            Ios -> "iOS"
            Bouncy -> "Bouncy"
            Jelly -> "Jelly"
            GlassSpring -> "Glass spring"
            else -> "Custom"
        }

    companion object {
        val Normal = MotionStyle()
        val Calm = MotionStyle(bounce = 0.2f, speed = 1.45f, press = 0.6f, wobble = 0f, stretch = 0.5f, bloom = 0.5f)
        val Bouncy = MotionStyle(bounce = 0.75f, speed = 0.92f, press = 1.3f, wobble = 1.6f, stretch = 1.2f, bloom = 1.2f)
        val Jelly = MotionStyle(bounce = 0.95f, speed = 0.82f, press = 1.6f, wobble = 2.2f, stretch = 1.5f, bloom = 1.5f)
        val GlassSpring = MotionStyle(bounce = 0.62f, speed = 1.12f, press = 1.15f, wobble = 1.25f, stretch = 1.1f, bloom = 1.15f)
        val Ios = MotionStyle(bounce = 0.72f, speed = 1f, press = 1.05f, wobble = 0.6f, stretch = 0.8f, bloom = 0.9f)
        val Presets = listOf(Calm, Normal, Ios, Bouncy, Jelly, GlassSpring)
        val Default = Ios
    }
}

/** A cubic-bezier easing curve from (0, 0) to (1, 1) through two handles, as CSS and Figma write it. */
@Immutable
data class EaseCurve(val x1: Float, val y1: Float, val x2: Float, val y2: Float) {
    val easing: Easing get() = CubicBezierEasing(x1, y1, x2, y2)

    companion object {
        /** UIKit's drawer curve: fast out, a long gentle landing (the app's own). */
        val Drawer = EaseCurve(0.32f, 0.72f, 0f, 1f)
        val Standard = EaseCurve(0.4f, 0f, 0.2f, 1f)
        val Emphasized = EaseCurve(0.05f, 0.7f, 0.1f, 1f)
        val EaseInOut = EaseCurve(0.42f, 0f, 0.58f, 1f)
        val Linear = EaseCurve(0f, 0f, 1f, 1f)
        val Presets = listOf(Drawer, Standard, Emphasized, EaseInOut, Linear)
    }
}

object MotionSettings {
    private const val PREFS = "glass"

    var style: MotionStyle by mutableStateOf(MotionStyle.Default)
        private set

    /** The curve screens, sheets and fades travel on (Settings ▸ Liquid glass & motion). */
    var curve: EaseCurve by mutableStateOf(EaseCurve.Drawer)
        private set

    /** Multiplies every tween's time: 1 is the design. */
    var duration: Float by mutableStateOf(1f)
        private set

    /**
     * Reduce motion (Settings ▸ Accessibility): every glass spring becomes a short, straight fade and
     * nothing overshoots, wobbles or stretches. The data layer's setting is mirrored here at runtime.
     */
    var reduceMotion: Boolean by mutableStateOf(false)
        private set

    /** Mirrors the data layer's Reduce motion switch (kept separate from the generated setter). */
    fun updateReduceMotion(value: Boolean) {
        if (reduceMotion != value) reduceMotion = value
    }

    private var cachedCurve: EaseCurve? = null
    private var cachedEasing: Easing = EaseCurve.Drawer.easing

    val easing: Easing
        get() {
            val c = curve
            if (c != cachedCurve) {
                cachedCurve = c
                cachedEasing = c.easing
            }
            return cachedEasing
        }

    fun updateCurve(context: Context, c: EaseCurve, save: Boolean = true) {
        curve = c
        if (save) context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("motion_curve", "${c.x1},${c.y1},${c.x2},${c.y2}").apply()
    }

    fun updateDuration(context: Context, d: Float) {
        duration = d
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat("motion_duration", d).apply()
    }

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.getString("motion_curve", null)?.split(',')?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 4 }?.let {
            curve = EaseCurve(it[0], it[1], it[2], it[3])
        }
        duration = p.getFloat("motion_duration", 1f)
        reduceMotion = p.getBoolean("reduce_motion", false)
        val d = MotionStyle.Default
        style = MotionStyle(
            bounce = p.getFloat("motion_bounce", d.bounce),
            speed = p.getFloat("motion_speed", d.speed),
            press = p.getFloat("motion_press", d.press),
            wobble = p.getFloat("motion_wobble", d.wobble),
            stretch = p.getFloat("motion_stretch", d.stretch),
            bloom = p.getFloat("motion_bloom", d.bloom),
        )
    }

    fun update(context: Context, s: MotionStyle) {
        style = s
        ComponentGlass.invalidate()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putFloat("motion_bounce", s.bounce)
            .putFloat("motion_speed", s.speed)
            .putFloat("motion_press", s.press)
            .putFloat("motion_wobble", s.wobble)
            .putFloat("motion_stretch", s.stretch)
            .putFloat("motion_bloom", s.bloom)
            .apply()
    }

    /** A designed damping ratio at the user's bounce: 1.6x calmer at 0, 0.4x springier at 1. */
    fun damping(designed: Float): Float = dampingFor(designed, style.bounce)

    /**
     * Higher bounce means a lower damping ratio (more overshoot). Kept pure so the mapping is tested.
     */
    fun dampingFor(designed: Float, bounce: Float): Float =
        (designed * (1f + (0.5f - bounce) * 1.2f)).coerceIn(0.12f, 0.98f)

    fun stiffness(designed: Float): Float = designed * style.speed.coerceIn(0.4f, 2.5f)
}

/**
 * The one spring vocabulary of the app. Every interactive element — press, hold, drag, release,
 * pop-up open and close, search morph, list insert — takes its spec from here, so one Motion style
 * (and its fine-tune sliders) moves all of them. Each spec is derived from [MotionSettings] at read
 * time: changing a slider takes effect on the very next animation, with no restart of a running one.
 *
 * Reduce motion swaps every spring for one short, straight fade ([ReduceMs]): no overshoot, no
 * wobble, no stretch. Haptics are independent and still play (they live in `Haptics.kt`).
 */
object SpringMotion {
    /** Length of the fade-only animation used when Reduce motion is on. */
    const val ReduceMs = 140

    /** The tween every spring is replaced with under Reduce motion. */
    fun <T> reduced(): AnimationSpec<T> = tween(ReduceMs, easing = LinearEasing)

    /** Keeps a designed spec when motion is full, swaps to a short fade when it is reduced. */
    fun <T> reduceOr(spec: AnimationSpec<T>): AnimationSpec<T> = if (MotionSettings.reduceMotion) reduced() else spec

    /** The finite form lazy-list placement/fade specs require. */
    fun <T> reduceOrFinite(spec: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> = if (MotionSettings.reduceMotion) tween(ReduceMs, easing = LinearEasing) else spec

    /** A finger landing: the control swells under it. Bouncy/Jelly overshoot; Calm/Normal stay smooth. */
    fun pressIn(): AnimationSpec<Float> = reduceOr(spring(MotionSettings.damping(0.66f), MotionSettings.stiffness(620f), 0.001f))

    /** Finger lifted: comes back with the style's wobble, or a plain fade under Reduce motion. */
    fun pressOut(): AnimationSpec<Float> = reduceOr(spring(MotionSettings.damping(0.5f), MotionSettings.stiffness(380f), 0.001f))

    /** A long hold blooming into its expanded state. */
    fun hold(): AnimationSpec<Float> = reduceOr(spring(MotionSettings.damping(0.52f), MotionSettings.stiffness(340f), 0.001f))

    /** The bloom when a held control is let go. */
    fun holdOut(): AnimationSpec<Float> = reduceOr(spring(MotionSettings.damping(0.46f), MotionSettings.stiffness(420f), 0.001f))

    /** The release jiggle; its velocity is set by [MotionStyle.wobble]. */
    fun wobble(): AnimationSpec<Float> = reduceOr(spring(MotionSettings.damping(0.42f), MotionSettings.stiffness(420f), 0.001f))

    /** A dragged lens/thumb settling on its target. */
    fun dragSettle(): AnimationSpec<Float> = reduceOr(spring(MotionSettings.damping(0.52f), MotionSettings.stiffness(520f), 0.001f))

    /** Light following a finger: never bounces, alpha must not flicker. */
    fun glowIn(): AnimationSpec<Float> = reduceOr(spring(1f, MotionSettings.stiffness(900f), 0.001f))
    fun glowOut(): AnimationSpec<Float> = reduceOr(spring(1f, MotionSettings.stiffness(380f), 0.001f))

    /** A pop-up growing out of its trigger: scale and alpha only, never layout. */
    fun popOpen(): AnimationSpec<Float> = reduceOr(spring(MotionSettings.damping(0.58f), MotionSettings.stiffness(420f), 0.0005f))

    /** Dismissal: faster and well damped, so it folds back without a step. */
    fun popClose(): AnimationSpec<Float> = reduceOr(spring(1f, MotionSettings.stiffness(900f), 0.0005f))

    /** The nav search field morphing out of the Search button (and reversing). */
    fun searchMorph(): AnimationSpec<Float> = reduceOr(spring(MotionSettings.damping(0.6f), MotionSettings.stiffness(360f), 0.0005f))

    /** A card fading into the grid. */
    fun listFade(): FiniteAnimationSpec<Float> = reduceOrFinite(spring(MotionSettings.damping(0.8f), MotionSettings.stiffness(420f), 0.0005f))

    /** A card changing place as the list inserts or removes an item. */
    fun listPlace(): FiniteAnimationSpec<IntOffset> = reduceOrFinite(spring<IntOffset>(MotionSettings.damping(0.7f), MotionSettings.stiffness(360f)))
}

/**
 * Motion for everything that is not a liquid glass control: screens, sheets, dialogs, menus, cards,
 * chips, toasts. Apple's way by default: a quick start and a long, soft landing, never past the
 * target. Its curve and pace are the user's (Settings ▸ Liquid glass & motion ▸ Screen transitions).
 */
object Fluid {
    /** The curve for pushes and sheets: UIKit's "drawer" curve unless the user drew another. */
    val Ease: Easing get() = MotionSettings.easing

    /** For small things fading or sliding a short way. */
    val Soft: Easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

    private fun ms(designed: Int): Int = if (MotionSettings.reduceMotion) SpringMotion.ReduceMs else (designed * MotionSettings.duration.coerceIn(0.3f, 3f)).roundToInt()

    /** A screen pushed in. */
    fun <T> push(): TweenSpec<T> = tween(ms(420), easing = Ease)

    /** A screen popped (Back): a touch quicker than the push. */
    fun <T> pop(): TweenSpec<T> = tween(ms(360), easing = Ease)

    /** A sheet, a dialog, a document rising. */
    fun <T> rise(): TweenSpec<T> = tween(ms(400), easing = Ease)

    /** Anything going away. */
    fun <T> dismiss(): TweenSpec<T> = tween(ms(260), easing = Ease)

    /** A sheet leaving: it eases away, then gathers speed off the edge, rather than sinking slowly out of sight. */
    fun <T> sheetLeave(): TweenSpec<T> = tween(ms(240), easing = Leave)

    private val Leave: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.5f)

    /** Small changes: a title swapping, a chip lighting, an icon turning. */
    fun <T> quick(): TweenSpec<T> = tween(ms(260), easing = Ease)

    /** Fades. */
    fun <T> fade(): TweenSpec<T> = tween(ms(200), easing = Soft)

    /** Values that follow something (an interrupted drag, a moving target): no overshoot. */
    fun <T> follow(): AnimationSpec<T> = SpringMotion.reduceOr(spring(dampingRatio = 1f, stiffness = MotionSettings.stiffness(520f)))

    /** A finger on a flat surface (cards, rows): it sinks fast, on the active Motion style. */
    fun pressIn(): AnimationSpec<Float> = SpringMotion.pressIn()

    /** ... and comes back with the style's release (a short fade under Reduce motion). */
    fun pressOut(): AnimationSpec<Float> = SpringMotion.pressOut()

    /** How far a flat pressable sinks. */
    const val PressedScale = 0.97f
}

/**
 * The liquid glass's motion: springs tuned by Settings ▸ Motion (menus, dialogs, toasts, the + fan,
 * the recorder pill, the press feel in `Press.kt`). Overshoot belongs on draw-time properties
 * (scale, translation, rotation), never on alpha (it flickers); layout values may swing only if
 * clamped. Sheets keep one well-damped spring of their own whatever the setting (`Overlays.kt`).
 */
object GlassMotion {
    /** Alpha and colour. Never bounces. */
    fun <T> settle(): AnimationSpec<T> = SpringMotion.reduceOr(spring<T>(dampingRatio = 1f, stiffness = Spring.StiffnessMedium))

    /**
     * How close to rest a glass spring runs before it is let go. The platform's default (1 % of the
     * way) cut a menu's last swing short: on a tall menu that is a jump of ten pixels or more, seen
     * as the bounce stiffening before it had finished. At a twentieth of that nothing is left to see.
     */
    private const val Rest = 0.0005f

    /** A menu unfolding: its width leads and settles with a soft overshoot (the one every entrance is judged against). */
    fun unfold(): AnimationSpec<Float> = SpringMotion.reduceOr(spring(MotionSettings.damping(0.68f), MotionSettings.stiffness(420f), Rest))

    /** The menu's height, a beat behind its width. */
    fun unfoldLag(): AnimationSpec<Float> = SpringMotion.reduceOr(spring(MotionSettings.damping(0.6f), MotionSettings.stiffness(340f), Rest))

    /** Springs open: capsules, chevrons, thumbs, dialogs, toasts. */
    fun morph(): AnimationSpec<Float> = SpringMotion.reduceOr(spring(MotionSettings.damping(0.58f), MotionSettings.stiffness(420f), Rest))

    /** A small thing popping into place: fan chips, the + glyph. */
    fun pop(): AnimationSpec<Float> = SpringMotion.reduceOr(spring(MotionSettings.damping(0.45f), MotionSettings.stiffness(500f), Rest))

    /** A glass popover folding back into its button: quick, critically damped, so it lands without a step. */
    fun fold(): AnimationSpec<Float> = SpringMotion.reduceOr(spring(1f, MotionSettings.stiffness(900f), Rest))

    /** The recorder pill growing: slow and soft, with a floor on damping so Jelly cannot ring on. */
    fun shape(): AnimationSpec<Float> = SpringMotion.reduceOr(spring(maxOf(MotionSettings.damping(0.6f), ShapeMinDamping), MotionSettings.stiffness(105f), Rest))

    /** The recorder pill shrinking back. */
    fun shapeBack(): AnimationSpec<Float> = SpringMotion.reduceOr(spring(maxOf(MotionSettings.damping(0.62f), ShapeMinDamping), MotionSettings.stiffness(125f), Rest))

    private const val ShapeMinDamping = 0.46f

    /**
     * A round glass button opening into its menu (`LiquidMorph.kt`): the whole drip, spread and pour on
     * one spring that, at the user's bounce, swings past the menu and back as jelly does (Calm barely,
     * Jelly three or four times). A floor on damping keeps Jelly from ringing on.
     */
    fun morphOpen(): AnimationSpec<Float> = SpringMotion.reduceOr(spring(maxOf(MotionSettings.damping(0.6f), MorphMinDamping), MotionSettings.stiffness(150f), Rest))

    /** The menu flowing back into its button when dismissed: unhurried, and it lands without a bounce. */
    fun morphClose(): AnimationSpec<Float> = SpringMotion.reduceOr(spring(1f, MotionSettings.stiffness(150f), 0.01f))

    /** The same after a row was chosen: quicker, done the moment it looks landed (the row's action waits on it). */
    fun morphChosen(): AnimationSpec<Float> = SpringMotion.reduceOr(spring(1f, MotionSettings.stiffness(300f), 0.03f))

    private const val MorphMinDamping = 0.3f

    /** A tap shorter than this still plays the whole press. */
    const val MinPressMillis = 90L
}


/**
 * The iOS-like spring vocabulary: a small, controlled overshoot with a smooth landing. Every spec
 * passes through [SpringMotion.reduceOr] or [SpringMotion.reduceOrFinite], so Reduce motion still
 * snaps or short-fades. Damping 1 is reserved for alpha, colour and luminance; all other values
 * use a designed damping ratio scaled by the active Motion style.
 */
object IosMotion {
    const val PressDamping = 0.55f
    const val PressStiffness = 420f
    const val LayoutDamping = 0.8f
    const val LayoutStiffness = 320f
    const val MenuDamping = 0.7f
    const val MenuStiffness = 360f

    private const val Rest = 0.0005f

    private fun resolveDamping(designed: Float): Float =
        if (designed >= 1f) 1f else MotionSettings.damping(designed)

    fun <T> spec(damping: Float, stiffness: Float, threshold: T? = null): AnimationSpec<T> =
        SpringMotion.reduceOr(spring<T>(resolveDamping(damping), MotionSettings.stiffness(stiffness), threshold))

    fun <T> finite(damping: Float, stiffness: Float, threshold: T? = null): FiniteAnimationSpec<T> =
        SpringMotion.reduceOrFinite(spring<T>(resolveDamping(damping), MotionSettings.stiffness(stiffness), threshold))

    /** Alpha, colour and luminance: critically damped, so they never overshoot. */
    fun <T> alpha(stiffness: Float = LayoutStiffness): AnimationSpec<T> = spec(1f, stiffness)

    /** The finite form of [alpha] for Crossfade and other finite-only APIs. */
    fun <T> finiteAlpha(stiffness: Float = LayoutStiffness): FiniteAnimationSpec<T> = finite(1f, stiffness)

    val Press: AnimationSpec<Float> get() = spec(PressDamping, PressStiffness, 0.001f)
    val Layout: FiniteAnimationSpec<Float> get() = finite(LayoutDamping, LayoutStiffness, Rest)
    val Place: FiniteAnimationSpec<IntOffset> get() = finite(MenuDamping, MenuStiffness)
    val Menu: AnimationSpec<Float> get() = spec(MenuDamping, MenuStiffness, Rest)
}
