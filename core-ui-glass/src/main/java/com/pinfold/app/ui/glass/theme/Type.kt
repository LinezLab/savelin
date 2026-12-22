package com.pinfold.app.ui.glass.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * The app's text roles without Material. [GlassTypography] is the one place semantic text styles are
 * defined; screens read it through [GlassType], which is a plain object, so a screen never depends on
 * Material's theme locals.
 */
object GlassTypography {
    val headlineLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.6).sp)
    val headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.4).sp)
    val titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp)
    val titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp)
    val bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp)
    val bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
    val bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp)
    val labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp)
    val labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp)
}

object GlassType {
    val headlineLarge: TextStyle @Composable @ReadOnlyComposable get() = withFont(GlassTypography.headlineLarge)
    val headlineMedium: TextStyle @Composable @ReadOnlyComposable get() = withFont(GlassTypography.headlineMedium)
    val titleMedium: TextStyle @Composable @ReadOnlyComposable get() = withFont(GlassTypography.titleMedium)
    val titleSmall: TextStyle @Composable @ReadOnlyComposable get() = withFont(GlassTypography.titleSmall)
    val bodyLarge: TextStyle @Composable @ReadOnlyComposable get() = withFont(GlassTypography.bodyLarge)
    val bodyMedium: TextStyle @Composable @ReadOnlyComposable get() = withFont(GlassTypography.bodyMedium)
    val bodySmall: TextStyle @Composable @ReadOnlyComposable get() = withFont(GlassTypography.bodySmall)
    val labelMedium: TextStyle @Composable @ReadOnlyComposable get() = withFont(GlassTypography.labelMedium)
    val labelSmall: TextStyle @Composable @ReadOnlyComposable get() = withFont(GlassTypography.labelSmall)
}

private fun withFont(style: TextStyle): TextStyle =
    if (style.fontFamily == null) style.copy(fontFamily = Outfit) else style
