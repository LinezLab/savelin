package com.pinfold.app.ui.glass.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pinfold.app.ui.glass.Fluid
import com.pinfold.app.ui.glass.MotionSettings
import com.pinfold.app.ui.glass.R
import com.pinfold.app.ui.glass.SpringMotion

object Candy {
    val Tomato = Color(0xFFFF5B4F)
    val Tangerine = Color(0xFFFF9F0A)
    val Lemon = Color(0xFFFFC21A)
    val Lime = Color(0xFF34C759)
    val Mint = Color(0xFF00BFB3)
    val Sky = Color(0xFF0A84FF)
    val Grape = Color(0xFF5E5CE6)
    val Bubblegum = Color(0xFFFF4F8B)
}

@Immutable
data class ClearColors(
    val dark: Boolean,
    val wall: List<Color>,
    val blooms: List<Pair<Color, Float>>,
    val hero: Color,
    val heroGlow: Color,
    val ink: Color,
    val inkSoft: Color,
    val onGlass: Color,
    val onGlassSoft: Color,
    val inkFaint: Color,
    val line: Color,
    val glass: Color,
    val rim: Color,
    val frost: Color,
    val desk: Color,
    val capsule: Color,
)

private val InkLight = Color(0xFF172033)
private val InkDark = Color(0xFFEEF1FF)

val LightClear = ClearColors(
    dark = false,
    wall = listOf(Color(0xFF9AB4DC), Color(0xFFB3C5E8), Color(0xFFA8BEE3)),
    blooms = listOf(
        Color(0xFFCDF2F3) to 0.62f,
        Color(0xFFD9C3F4) to 0.58f,
        Color(0xFFF7BEDD) to 0.36f,
        Color(0xFF8AA4D7) to 0.42f,
        Color(0xFFFFFFFF) to 0.20f,
    ),
    hero = Color.White,
    heroGlow = Color(0xFF3A527E).copy(alpha = 0.22f),
    ink = InkLight,
    inkSoft = InkLight.copy(alpha = 0.64f),
    onGlass = InkLight,
    onGlassSoft = InkLight.copy(alpha = 0.72f),
    inkFaint = InkLight.copy(alpha = 0.40f),
    line = InkLight.copy(alpha = 0.08f),
    glass = Color.White.copy(alpha = 0.26f),
    rim = Color.White.copy(alpha = 0.70f),
    frost = Color(0xFFF3F6FC).copy(alpha = 0.82f),
    desk = Color(0xFFDCE3EE),
    capsule = Color(0xFF26324A).copy(alpha = 0.34f),
)

val DarkClear = ClearColors(
    dark = true,
    wall = listOf(Color(0xFF0A0B1E), Color(0xFF14123A), Color(0xFF0B1030)),
    blooms = listOf(
        Color(0xFF1E6FD9) to 0.46f,
        Color(0xFF7C3AED) to 0.52f,
        Color(0xFFD62C86) to 0.26f,
        Color(0xFF3B4FD8) to 0.42f,
        Color(0xFFA5B4FF) to 0.07f,
    ),
    hero = Color.White,
    heroGlow = Color(0xFF05061A).copy(alpha = 0.45f),
    ink = InkDark,
    inkSoft = InkDark.copy(alpha = 0.68f),
    onGlass = InkDark,
    onGlassSoft = InkDark.copy(alpha = 0.76f),
    inkFaint = InkDark.copy(alpha = 0.44f),
    line = InkDark.copy(alpha = 0.10f),
    glass = Color(0xFFC9D2FF).copy(alpha = 0.11f),
    rim = Color.White.copy(alpha = 0.26f),
    frost = Color(0xFF1A1B3C).copy(alpha = 0.90f),
    desk = Color(0xFF090A18),
    capsule = Color(0xFF0B0C22).copy(alpha = 0.46f),
)

val LocalClearColors = staticCompositionLocalOf { LightClear }

val clear: ClearColors @Composable get() = LocalClearColors.current

@Composable
fun ProvideGlassTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalClearColors provides if (dark) DarkClear else LightClear, content = content)
}

private val LightScheme = lightColorScheme(
    // The app's primary: deep evergreen in light mode.
    primary = Color(0xFF01210A),
    onPrimary = Color.White,
    secondary = Candy.Mint,
    onSecondary = Color.White,
    tertiary = Candy.Grape,
    onTertiary = Color.White,
    background = LightClear.wall[LightClear.wall.lastIndex],
    onBackground = LightClear.ink,
    surface = LightClear.frost,
    onSurface = LightClear.ink,
    surfaceVariant = LightClear.glass,
    onSurfaceVariant = LightClear.inkSoft,
    outline = LightClear.line,
    outlineVariant = LightClear.line,
    error = Candy.Tomato,
    onError = Color.White,
)

private val DarkScheme = darkColorScheme(
    // The app's primary: luminous signal green in dark mode; its own ink is the deep evergreen.
    primary = Color(0xFFA8FF00),
    onPrimary = Color(0xFF01210A),
    secondary = Candy.Mint,
    onSecondary = Color.White,
    tertiary = Candy.Grape,
    onTertiary = Color.White,
    background = DarkClear.wall[DarkClear.wall.lastIndex],
    onBackground = DarkClear.ink,
    surface = DarkClear.frost,
    onSurface = DarkClear.ink,
    surfaceVariant = DarkClear.glass,
    onSurfaceVariant = DarkClear.inkSoft,
    outline = DarkClear.line,
    outlineVariant = DarkClear.line,
    error = Candy.Tomato,
    onError = Color.White,
)

private fun lerp(start: Float, stop: Float, fraction: Float): Float = start + (stop - start) * fraction

/**
 * A theme halfway between light and dark: every glass colour is interpolated, and the wall/bloom
 * lists are matched index by index (a shorter list repeats its last entry). [darkMode] comes from
 * the requested mode rather than from [t], so branches that read it switch immediately instead of
 * flipping halfway through the morph.
 */
internal fun lerpClear(light: ClearColors, dark: ClearColors, t: Float, darkMode: Boolean): ClearColors {
    val wall = List(maxOf(light.wall.size, dark.wall.size)) { i ->
        lerpColor(
            light.wall.getOrElse(i) { light.wall.lastOrNull() ?: Color.Transparent },
            dark.wall.getOrElse(i) { dark.wall.lastOrNull() ?: Color.Transparent },
            t,
        )
    }
    val blooms = List(maxOf(light.blooms.size, dark.blooms.size)) { i ->
        val a = light.blooms.getOrElse(i) { light.blooms.lastOrNull() ?: (Color.Transparent to 0f) }
        val b = dark.blooms.getOrElse(i) { dark.blooms.lastOrNull() ?: (Color.Transparent to 0f) }
        lerpColor(a.first, b.first, t) to lerp(a.second, b.second, t)
    }
    return ClearColors(
        dark = darkMode,
        wall = wall,
        blooms = blooms,
        hero = lerpColor(light.hero, dark.hero, t),
        heroGlow = lerpColor(light.heroGlow, dark.heroGlow, t),
        ink = lerpColor(light.ink, dark.ink, t),
        inkSoft = lerpColor(light.inkSoft, dark.inkSoft, t),
        onGlass = lerpColor(light.onGlass, dark.onGlass, t),
        onGlassSoft = lerpColor(light.onGlassSoft, dark.onGlassSoft, t),
        inkFaint = lerpColor(light.inkFaint, dark.inkFaint, t),
        line = lerpColor(light.line, dark.line, t),
        glass = lerpColor(light.glass, dark.glass, t),
        rim = lerpColor(light.rim, dark.rim, t),
        frost = lerpColor(light.frost, dark.frost, t),
        desk = lerpColor(light.desk, dark.desk, t),
        capsule = lerpColor(light.capsule, dark.capsule, t),
    )
}

/**
 * Interpolates every role [SavelinTheme] sets explicitly; the remaining roles come from the target
 * scheme, so a half-morphed theme is always a complete, valid [ColorScheme].
 */
internal fun lerpScheme(light: ColorScheme, dark: ColorScheme, t: Float, darkMode: Boolean): ColorScheme {
    val base = if (darkMode) dark else light
    return base.copy(
        primary = lerpColor(light.primary, dark.primary, t),
        onPrimary = lerpColor(light.onPrimary, dark.onPrimary, t),
        secondary = lerpColor(light.secondary, dark.secondary, t),
        onSecondary = lerpColor(light.onSecondary, dark.onSecondary, t),
        tertiary = lerpColor(light.tertiary, dark.tertiary, t),
        onTertiary = lerpColor(light.onTertiary, dark.onTertiary, t),
        background = lerpColor(light.background, dark.background, t),
        onBackground = lerpColor(light.onBackground, dark.onBackground, t),
        surface = lerpColor(light.surface, dark.surface, t),
        onSurface = lerpColor(light.onSurface, dark.onSurface, t),
        surfaceVariant = lerpColor(light.surfaceVariant, dark.surfaceVariant, t),
        onSurfaceVariant = lerpColor(light.onSurfaceVariant, dark.onSurfaceVariant, t),
        outline = lerpColor(light.outline, dark.outline, t),
        outlineVariant = lerpColor(light.outlineVariant, dark.outlineVariant, t),
        error = lerpColor(light.error, dark.error, t),
        onError = lerpColor(light.onError, dark.onError, t),
    )
}

/**
 * The single theme entry point for the app: glass colours and Material 3 colours share the same
 * ink, so text on cards, fields, dialogs and toggles stays legible over the aurora in both themes.
 * Switching light/dark morphs every colour over 420 ms instead of recreating the activity.
 */
@Composable
fun SavelinTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val t by animateFloatAsState(
        targetValue = if (dark) 1f else 0f,
        animationSpec = if (MotionSettings.reduceMotion) tween(SpringMotion.ReduceMs, easing = LinearEasing) else tween(420, easing = Fluid.Ease),
        label = "themeMorph",
    )
    val colors = lerpClear(LightClear, DarkClear, t, dark)
    val scheme = lerpScheme(LightScheme, DarkScheme, t, dark)
    CompositionLocalProvider(LocalClearColors provides colors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography(fontFamily = Outfit),
            content = content,
        )
    }
}

/** Outfit is bundled in this module so every consumer shares one typographic voice. */
internal val Outfit: FontFamily = FontFamily(
    Font(R.font.outfit_regular, FontWeight.Normal),
    Font(R.font.outfit_medium, FontWeight.Medium),
    Font(R.font.outfit_semibold, FontWeight.SemiBold),
    Font(R.font.outfit_bold, FontWeight.Bold),
)

private val type: TextStyle
    get() = TextStyle(fontFamily = Outfit)

object ClearType {
    val Hero = type.copy(fontWeight = FontWeight.Bold, fontSize = 54.sp, lineHeight = 56.sp, letterSpacing = (-1.4).sp)
    val Display = type.copy(fontWeight = FontWeight.SemiBold, fontSize = 42.sp, lineHeight = 46.sp, letterSpacing = (-1.0).sp)
    val Headline = type.copy(fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = (-0.5).sp)
    val Title = type.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 22.sp, letterSpacing = (-0.2).sp)
    val Tile = type.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 20.sp, letterSpacing = (-0.2).sp)
    val Number = type.copy(fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 24.sp)
    val CardTitle = type.copy(fontWeight = FontWeight.ExtraBold, fontSize = 27.sp, lineHeight = 29.sp, letterSpacing = (-0.6).sp)
    val SerifWord = type.copy(fontSize = 52.sp, lineHeight = 52.sp, letterSpacing = (-1.2).sp)
    val DotTitle = type.copy(fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 32.sp)
    val DeskAll = type.copy(fontWeight = FontWeight.Medium, fontSize = 44.sp, lineHeight = 50.sp, letterSpacing = (-1.0).sp)
    val DeskTitleSize = 44.sp
    val DeskTitleLine = 50.sp
    val DeskNotes = DeskAll
    val DeskTodo = DeskAll
    val DeskPdfs = DeskAll
    val DeskImages = DeskAll
    val DeskAudio = DeskAll
    val ToolsTitle = DeskAll
    val ToolWord = type.copy(fontSize = 31.sp, lineHeight = 33.sp, letterSpacing = (-0.6).sp)
    val Eyebrow = type.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp, lineHeight = 14.sp, letterSpacing = 1.4.sp)
    val Body = type.copy(fontSize = 15.sp, lineHeight = 22.sp)
    val BodyStrong = Body.copy(fontWeight = FontWeight.SemiBold)
    val Label = type.copy(fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp)
    val Caption = type.copy(fontSize = 11.5.sp, lineHeight = 15.sp)
    val RecentTitle = Tile
    val RecentWhen = Caption
    val RecentChip = Label
}
