package com.pinfold.app.ui.glass.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

/** The neutral page grey and card white of the profile-style Settings screen. */
private val SettingsDarkPage = Color(0xFF0B0B0C)
private val SettingsLightPage = Color(0xFFF2F2F4)
private val SettingsDarkCard = Color(0xFF1C1C1E)
private val SettingsLightCard = Color(0xFFFFFFFF)
private val SettingsDarkInk = Color(0xFFF5F5F7)
private val SettingsLightInk = Color(0xFF0A0A0B)
private val SettingsDarkBanner = Color(0xFF2C2C2E)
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
)

val LightSettingsColors = SettingsColors(
    dark = false,
    page = SettingsLightPage,
    card = SettingsLightCard,
    ink = SettingsLightInk,
    inkSoft = SettingsLightInk.copy(alpha = 0.55f),
    hairline = SettingsLightInk.copy(alpha = 0.08f),
    banner = SettingsLightBanner,
    bannerInk = Color(0xFFFFFFFF),
    bannerInkSoft = Color(0xFFFFFFFF).copy(alpha = 0.66f),
    green = SettingsGreen,
)

val DarkSettingsColors = SettingsColors(
    dark = true,
    page = SettingsDarkPage,
    card = SettingsDarkCard,
    ink = SettingsDarkInk,
    inkSoft = SettingsDarkInk.copy(alpha = 0.55f),
    hairline = SettingsDarkInk.copy(alpha = 0.10f),
    banner = SettingsDarkBanner,
    bannerInk = Color(0xFFFFFFFF),
    bannerInkSoft = Color(0xFFFFFFFF).copy(alpha = 0.62f),
    green = SettingsGreen,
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
        glass = theme.card,
        rim = theme.hairline,
        frost = theme.card,
        desk = theme.page,
        capsule = theme.card,
    )
    val scheme = MaterialTheme.colorScheme.copy(
        background = theme.page,
        onBackground = theme.ink,
        surface = theme.card,
        onSurface = theme.ink,
        surfaceVariant = theme.card,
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
