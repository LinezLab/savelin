package com.pinfold.app.ui.glass.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

/** The near-black dot-matrix page and glossy neon card of the profile-style Settings screen. */
private val SettingsDarkPage = Color(0xFF08080C)
private val SettingsLightPage = Color(0xFFF4F5F9)
private val SettingsDarkCardTop = Color(0xFF191E36)
private val SettingsDarkCardBottom = Color(0xFF0E1120)
private val SettingsLightCardTop = Color(0xFFFFFFFF)
private val SettingsLightCardBottom = Color(0xFFF7F8FC)
private val SettingsDarkWellTop = Color(0xFF151A2E)
private val SettingsDarkWellBottom = Color(0xFF0F1324)
private val SettingsLightWellTop = Color(0xFFEDF0F8)
private val SettingsLightWellBottom = Color(0xFFE8ECF6)
private val SettingsDarkInk = Color(0xFFF5F5F7)
private val SettingsLightInk = Color(0xFF0A0A0B)
private val SettingsLightBanner = Color(0xFF1C1C1E)
private val SettingsGreen = Color(0xFF34C759)

/**
 * The colours of the profile-style Settings screen. [page] is the page behind the grouped cards,
 * [card] is the white card, [ink] the label colour, [banner] the dark promo card and [green] the
 * switch on-state. All three values flip together with the app's light/dark choice.
 */
data class SettingsColors(
    val dark: Boolean,
    val page: Color,
    val card: Color,
    val ink: Color,
    val inkSoft: Color,
    val hairline: Color,
    val banner: Color,
    val bannerInk: Color,
    val bannerInkSoft: Color,
    val green: Color,
    val pageDot: Color,
    val cardTop: Color,
    val cardBottom: Color,
    val wellTop: Color,
    val wellBottom: Color,
    val rimStart: Color,
    val rimMid: Color,
    val rimEnd: Color,
    val glowAlpha: Float,
)

val LightSettingsColors = SettingsColors(
    dark = false,
    page = SettingsLightPage,
    card = SettingsLightCardBottom,
    ink = SettingsLightInk,
    inkSoft = SettingsLightInk.copy(alpha = 0.56f),
    hairline = SettingsLightInk.copy(alpha = 0.08f),
    banner = SettingsLightBanner,
    bannerInk = Color(0xFFFFFFFF),
    bannerInkSoft = Color(0xFFFFFFFF).copy(alpha = 0.66f),
    green = SettingsGreen,
    pageDot = Color.Black.copy(alpha = 0.05f),
    cardTop = SettingsLightCardTop,
    cardBottom = SettingsLightCardBottom,
    wellTop = SettingsLightWellTop,
    wellBottom = SettingsLightWellBottom,
    rimStart = Color(0xFFB9A8FF),
    rimMid = Color(0xFF9DB8FF),
    rimEnd = Color(0xFF9BE3F5),
    glowAlpha = 0.14f,
)

val DarkSettingsColors = SettingsColors(
    dark = true,
    page = SettingsDarkPage,
    card = SettingsDarkCardBottom,
    ink = SettingsDarkInk,
    inkSoft = SettingsDarkInk.copy(alpha = 0.66f),
    hairline = SettingsDarkInk.copy(alpha = 0.10f),
    banner = SettingsDarkCardTop,
    bannerInk = Color(0xFFFFFFFF),
    bannerInkSoft = Color(0xFFFFFFFF).copy(alpha = 0.62f),
    green = SettingsGreen,
    pageDot = Color.White.copy(alpha = 0.05f),
    cardTop = SettingsDarkCardTop,
    cardBottom = SettingsDarkCardBottom,
    wellTop = SettingsDarkWellTop,
    wellBottom = SettingsDarkWellBottom,
    rimStart = Color(0xFF7B5CFF),
    rimMid = Color(0xFF3D7BFF),
    rimEnd = Color(0xFF35E0FF),
    glowAlpha = 0.35f,
)

val LocalSettingsColors = androidx.compose.runtime.staticCompositionLocalOf { LightSettingsColors }

val settingsColors: SettingsColors @Composable get() = LocalSettingsColors.current

/**
 * Re-tints just the settings subtree into the profile screen's neutral page: the glass palette is
 * repointed at the page grey, card white and ink black so the shared glass controls (switches,
 * sliders, pills) adopt the same look as the plain cards, while the rest of the app keeps its aurora.
 */
@Composable
fun SettingsPaletteScope(content: @Composable () -> Unit) {
    val outer = clear
    val dark = outer.dark
    val theme = if (dark) DarkSettingsColors else LightSettingsColors
    val colors = outer.copy(
        dark = dark,
        // Two stops of the same colour: wall gradients elsewhere require at least two entries.
        wall = listOf(theme.page, theme.page),
        blooms = emptyList(),
        hero = theme.ink,
        heroGlow = theme.ink.copy(alpha = 0.10f),
        ink = theme.ink,
        inkSoft = theme.inkSoft,
        onGlass = theme.ink,
        onGlassSoft = theme.inkSoft,
        inkFaint = theme.ink.copy(alpha = 0.38f),
        line = theme.hairline,
        glass = theme.cardTop,
        rim = theme.hairline,
        frost = theme.cardBottom,
        desk = theme.page,
        capsule = theme.cardBottom,
    )
    val scheme = MaterialTheme.colorScheme.copy(
        background = theme.page,
        onBackground = theme.ink,
        surface = theme.cardBottom,
        onSurface = theme.ink,
        surfaceVariant = theme.cardTop,
        secondary = theme.ink,
        primary = theme.green,
        onPrimary = Color.White,
        outline = theme.hairline,
    )
    CompositionLocalProvider(
        LocalClearColors provides colors,
        LocalSettingsColors provides theme,
    ) {
        MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, content = content)
    }
}
