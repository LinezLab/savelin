package com.pinfold.app.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import com.pinfold.app.ui.glass.theme.clear

@Composable
fun Modifier.homeToastGlass(
    shape: Shape = Capsule,
    wash: Color = clear.glass,
    luminance: GlassLuminance? = null,
    flat: Boolean = false,
): Modifier {
    val engine = glassEngineFor(android.os.Build.VERSION.SDK_INT)
    val recipe = resolveGlassRecipe(
        preset = GlassSettings.style,
        component = GlassComponent.SNACKBARS_TOOLTIPS,
        shape = shape,
        engine = engine,
        reading = if (flat) Reading.NONE else if (luminance != null) Reading.RECORDER else Reading.NONE,
        wash = wash,
    ).copy(kind = if (flat) SurfaceKind.TINT_RIM_ONLY else SurfaceKind.LENS_GLASS)
    return this.glassSurface(recipe, luminance)
}

/** The toast's fixed reading: the theme's first guess, with no recorder or layer to restore. */
val toastLuminance: Float @Composable get() = if (clear.dark) 0.14f else 0.86f

/** The toast's ink at a fixed reading: dark over light glass, white over dark glass. */
fun toastInk(luminance: Float): Color = if (luminance > 0.5f) InkOnLight else Color.White

/** The toast's exact glass surface: adaptive effects and wash from [toastLuminance], no reading. */
@Composable
fun Modifier.toastGlass(shape: Shape = Capsule): Modifier = this.glassSurface(GlassRecipes.toastFixed(shape))
