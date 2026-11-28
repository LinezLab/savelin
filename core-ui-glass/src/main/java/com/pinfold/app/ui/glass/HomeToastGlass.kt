package com.pinfold.app.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.pinfold.app.ui.glass.theme.clear

@Composable
fun Modifier.homeToastGlass(
    shape: Shape = Capsule,
    wash: Color = clear.glass,
    luminance: GlassLuminance? = null,
    flat: Boolean = false,
): Modifier {
    if (flat) return this.wash(shape, wash)
    return this.glass(
        shape = shape,
        wash = wash,
        blur = 12.dp,
        lensHeight = 12.dp,
        lensAmount = 24.dp,
        luminance = luminance,
    )
}

/** The toast's fixed reading: the theme's first guess, with no recorder or layer to restore. */
val toastLuminance: Float @Composable get() = if (clear.dark) 0.14f else 0.86f

/** The toast's ink at a fixed reading: dark over light glass, white over dark glass. */
fun toastInk(luminance: Float): Color = if (luminance > 0.5f) InkOnLight else Color.White

/** The toast's exact glass surface: adaptive effects and wash from [toastLuminance], no reading. */
@Composable
fun Modifier.toastGlass(shape: Shape = Capsule): Modifier = this.glass(
    shape = shape,
    wash = clear.glass,
    blur = 12.dp,
    lensHeight = 12.dp,
    lensAmount = 24.dp,
    luminanceValue = toastLuminance,
)
