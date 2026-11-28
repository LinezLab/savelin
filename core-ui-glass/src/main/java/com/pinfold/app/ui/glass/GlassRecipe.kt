package com.pinfold.app.ui.glass

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.highlight.Highlight
import com.pinfold.app.ui.glass.theme.clear

/** The capabilities the installed Android version (or power save) actually give a glass surface. */
@Immutable
enum class GlassEngine(val label: String) {
    FULL_33("Full glass"),
    BLUR_31("Blur and tint"),
    FLAT_29("Tint and rim"),
    OPAQUE("Neutral opaque"),
}

/**
 * The one runtime capability state. App computes it from the SDK level, Battery Saver and the stored
 * Reduce transparency setting; every recipe reads it during composition, so a tier change reaches all
 * surfaces in the same frame instead of silently falling back inside the vendor library.
 */
object GlassCapability {
    private val sdk = android.os.Build.VERSION.SDK_INT
    var engine: GlassEngine by mutableStateOf(glassEngineFor(sdk))
        private set
    var powerSave: Boolean by mutableStateOf(false)
        private set
    var reduceTransparency: Boolean by mutableStateOf(false)
        private set

    fun update(powerSave: Boolean, reduceTransparency: Boolean, preset: GlassStyle = GlassSettings.style) {
        this.powerSave = powerSave
        this.reduceTransparency = reduceTransparency
        engine = glassEngineFor(sdk, opaque = powerSave || reduceTransparency, solid = preset == GlassStyle.Solid)
    }

    val reason: String @Composable get() = glassEngineReason(
        engine = engine,
        powerSave = powerSave,
        reduceTransparency = reduceTransparency,
        solid = GlassSettings.style == GlassStyle.Solid,
        sdkInt = sdk,
    )
}

/** A read-only explanation of why a tier is active; no surface may fall back without saying so. */
fun glassEngineReason(
    engine: GlassEngine,
    powerSave: Boolean,
    reduceTransparency: Boolean,
    solid: Boolean,
    sdkInt: Int,
): String = when {
    solid -> "Solid preset: neutral solid fills, no backdrop pass"
    reduceTransparency -> "Reduce transparency: neutral solid fills, no backdrop pass"
    powerSave -> "Battery Saver: neutral solid fills, no backdrop pass"
    engine == GlassEngine.FULL_33 -> "Android $sdkInt: colour, blur, lens and lit rim"
    engine == GlassEngine.BLUR_31 -> "Android $sdkInt: colour and blur, no lens"
    engine == GlassEngine.FLAT_29 -> "Android $sdkInt: neutral tint and rim only"
    else -> "Neutral solid fills, no backdrop pass"
}

/** Where a surface gets its luminance reading. */
@Immutable
enum class Reading { RECORDER, FIXED_TOAST, THEME, NONE }

/** How a surface is painted: a real lens, a tint with a lit rim, or a neutral solid fill. */
@Immutable
enum class SurfaceKind { LENS_GLASS, TINT_RIM_ONLY, OPAQUE_NEUTRAL }

/** The exact, immutable surface recipe resolved before composition draws anything. */
@Immutable
data class GlassRecipe(
    val shape: Shape,
    val kind: SurfaceKind,
    val engine: GlassEngine,
    val blur: Dp,
    val refractionHeight: Dp,
    val refractionAmount: Dp,
    val wash: Color,
    val highlight: Highlight?,
    val reading: Reading,
    val luminanceValue: Float?,
    val ink: Color,
    val pressBoost: Boolean,
    val depthEffect: Boolean,
    val chromaticAberration: Boolean,
    val brightness: Float,
    val contrast: Float,
    val saturation: Float,
    val tint: Float,
)

/** The designed numbers of the toast surface, before the preset's multipliers are applied. */
object GlassRecipeNumbers {
    val ToastBlur = 12.dp
    val ToastRefractionHeight = 12.dp
    val ToastRefractionAmount = 24.dp
    const val RecorderDownsample = 8f
    const val RecorderSamples = 6
    const val RecorderIntervalMs = 220L
    const val RecorderDarkHysteresis = 0.44f
    const val RecorderLightHysteresis = 0.56f
    const val ToastDismissPx = 80f
    const val ToastEnterTranslationDp = 24f
    const val PressRimBoost = 0.8f
}

fun glassEngineFor(sdkInt: Int, opaque: Boolean = false, solid: Boolean = false): GlassEngine = when {
    opaque || solid -> GlassEngine.OPAQUE
    sdkInt >= 33 -> GlassEngine.FULL_33
    sdkInt >= 31 -> GlassEngine.BLUR_31
    else -> GlassEngine.FLAT_29
}

private fun signedLuminance(luminance: Float): Float {
    val s = luminance.coerceIn(0f, 1f) * 2f - 1f
    return kotlin.math.sign(s) * s * s
}

fun luminanceBlurFactor(luminance: Float): Float {
    val l = signedLuminance(luminance)
    return if (l > 0f) androidx.compose.ui.util.lerp(1f, 1.5f, l) else androidx.compose.ui.util.lerp(1f, 0.6f, -l)
}

fun luminanceBrightness(luminance: Float, presetBrightness: Float): Float {
    val l = signedLuminance(luminance)
    return (if (l > 0f) androidx.compose.ui.util.lerp(0.08f, 0.42f, l) else androidx.compose.ui.util.lerp(0.08f, -0.2f, -l)) + presetBrightness
}

fun luminanceContrast(luminance: Float): Float {
    val l = signedLuminance(luminance)
    return if (l > 0f) androidx.compose.ui.util.lerp(1f, 0.25f, l) else 1f
}

/**
 * Pure resolution of a surface recipe. No Android runtime and no Compose runtime: every input is an
 * immutable value, so capability, preset, component and chip-effect rules can be verified on the JVM.
 */
fun resolveGlassRecipe(
    preset: GlassStyle,
    component: GlassComponent,
    shape: Shape,
    engine: GlassEngine,
    reading: Reading,
    componentStyle: ComponentGlassStyle = ComponentGlassStyle(),
    luminanceValue: Float? = null,
    wash: Color = Color.Unspecified,
    ink: Color = Color.Unspecified,
    pressBoost: Boolean = false,
    chipEffect: String = "LIGHT",
    opaque: Boolean = false,
): GlassRecipe {
    val effectiveEngine = if (opaque || preset == GlassStyle.Solid) GlassEngine.OPAQUE else engine
    val isChip = component == GlassComponent.CHIPS
    val fullChip = !isChip || chipEffect == "FULL"
    val kind = when (effectiveEngine) {
        GlassEngine.OPAQUE -> SurfaceKind.OPAQUE_NEUTRAL
        GlassEngine.FLAT_29 -> SurfaceKind.TINT_RIM_ONLY
        GlassEngine.BLUR_31, GlassEngine.FULL_33 -> if (fullChip) SurfaceKind.LENS_GLASS else SurfaceKind.TINT_RIM_ONLY
    }
    val toast = component == GlassComponent.SNACKBARS_TOOLTIPS
    val blurBase = if (toast) GlassRecipeNumbers.ToastBlur else 8.dp
    val heightBase = if (toast) GlassRecipeNumbers.ToastRefractionHeight else 16.dp
    val amountBase = if (toast) GlassRecipeNumbers.ToastRefractionAmount else 24.dp
    val lens = effectiveEngine == GlassEngine.FULL_33 && kind == SurfaceKind.LENS_GLASS
    val lum = (luminanceValue ?: 0.5f).coerceIn(0f, 1f)
    val rimStrength = preset.highlight * componentStyle.rimLight *
        (if (pressBoost) 1f + GlassRecipeNumbers.PressRimBoost else 1f)
    return GlassRecipe(
        shape = shape,
        kind = kind,
        engine = effectiveEngine,
        blur = if (kind == SurfaceKind.LENS_GLASS) blurBase * preset.blur * componentStyle.blur else 0.dp,
        refractionHeight = if (lens) heightBase * preset.refractionHeight * componentStyle.refractionHeight else 0.dp,
        refractionAmount = if (lens) amountBase * preset.refractionAmount * componentStyle.refractionAmount else 0.dp,
        wash = wash,
        highlight = if (effectiveEngine == GlassEngine.OPAQUE) null else glassHighlight(preset.copy(highlight = rimStrength)),
        reading = reading,
        luminanceValue = luminanceValue,
        ink = ink,
        pressBoost = pressBoost,
        depthEffect = lens && preset.depthEffect,
        chromaticAberration = lens && preset.chromaticAberration,
        brightness = luminanceBrightness(lum, preset.brightness),
        contrast = luminanceContrast(lum),
        saturation = preset.saturation,
        tint = preset.tint * componentStyle.tintOpacity,
    )
}

object GlassRecipes {
    @Composable
    fun toast(luminance: GlassLuminance?): GlassRecipe = rememberToastRecipe(luminance)

    @Composable
    fun toastFixed(shape: Shape = Capsule): GlassRecipe {
        val preset = GlassSettings.style
        val lum = toastLuminance
        return resolveGlassRecipe(
            preset = preset,
            component = GlassComponent.SNACKBARS_TOOLTIPS,
            shape = shape,
            engine = GlassCapability.engine,
            reading = Reading.FIXED_TOAST,
            luminanceValue = lum,
            wash = clear.glass,
            ink = toastInk(lum),
        )
    }

    @Composable
    fun forComponent(
        component: GlassComponent,
        shape: Shape,
        override: ComponentGlassStyle? = null,
        luminanceValue: Float? = null,
        ink: Color = SavelinGlass.ink,
        pressBoost: Boolean = false,
        opaque: Boolean = false,
    ): GlassRecipe {
        val style = ComponentGlass.resolve(component, override)
        // A free-standing control has no recorder of its own: it uses the toast's fixed reading so
        // its colour and tint answer the same luminance as the toast beside it.
        val fixed = luminanceValue ?: toastLuminance
        return resolveGlassRecipe(
            preset = GlassSettings.style,
            component = component,
            shape = shape,
            engine = GlassCapability.engine,
            reading = Reading.FIXED_TOAST,
            componentStyle = style,
            luminanceValue = fixed,
            wash = clear.glass,
            ink = if (style.contentColor == 0L) ink else style.contentColorOr(ink),
            pressBoost = pressBoost,
            chipEffect = ComponentGlass.chipEffect,
            opaque = opaque,
        )
    }
}

@Composable
fun rememberToastRecipe(luminance: GlassLuminance?): GlassRecipe {
    val preset = GlassSettings.style
    val lum = luminance?.value ?: toastLuminance
    return resolveGlassRecipe(
        preset = preset,
        component = GlassComponent.SNACKBARS_TOOLTIPS,
        shape = Capsule,
        engine = GlassCapability.engine,
        reading = if (luminance != null) Reading.RECORDER else Reading.FIXED_TOAST,
        luminanceValue = if (luminance != null) lum else toastLuminance,
        wash = clear.glass,
        ink = adaptiveInk(luminance, clear.ink),
    )
}

/** Draws an immutable recipe. The luminance instance is supplied by the call site that created it. */
@Composable
fun Modifier.glassSurface(recipe: GlassRecipe, luminance: GlassLuminance? = null): Modifier = when (recipe.kind) {
    SurfaceKind.OPAQUE_NEUTRAL -> this.background(if (clear.dark) Color.Black else Color.White)
    SurfaceKind.TINT_RIM_ONLY -> this.wash(recipe.shape, recipe.wash)
    SurfaceKind.LENS_GLASS -> this.glass(
        shape = recipe.shape,
        wash = recipe.wash,
        blur = recipe.blur,
        lensHeight = recipe.refractionHeight,
        lensAmount = recipe.refractionAmount,
        luminance = if (recipe.reading == Reading.RECORDER) luminance else null,
        luminanceValue = if (recipe.reading == Reading.FIXED_TOAST) recipe.luminanceValue else null,
        scaleByStyle = false,
    )
}

/** A resolved surface for a control floating over a page: no recorder, no tap handling of its own. */
@Composable
fun Modifier.freeStandingGlass(component: GlassComponent, shape: Shape = Capsule): Modifier =
    this.glassSurface(GlassRecipes.forComponent(component, shape))
