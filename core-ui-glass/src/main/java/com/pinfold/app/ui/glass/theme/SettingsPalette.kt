package com.pinfold.app.ui.glass.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

/** The one green/black pair: dark mode is black with lime ink, light mode the exact inverse. */
private val SettingsDarkBackground = Color(0xFF01210A)
private val SettingsLime = Color(0xFFA8FF00)
private val SettingsLightBackground = Color(0xFFA8FF00)
private val SettingsInk = Color(0xFF01210A)

/**
 * Re-tints just the settings subtree: every [ClearColors] field the glass controls read and the
 * matching Material roles are overridden here, so Settings, Liquid glass & motion, Laptop access
 * and Components turn green/black while the rest of the app keeps the aurora.
 */
@Composable
fun SettingsPaletteScope(content: @Composable () -> Unit) {
    val outer = clear
    val dark = outer.dark
    val background = if (dark) SettingsDarkBackground else SettingsLightBackground
    val ink = if (dark) SettingsLime else SettingsInk
    val frost = if (dark) Color(0xFF02290D) else Color(0xFFC6FF4D)
    val line = ink.copy(alpha = 0.18f)
    val colors = outer.copy(
        dark = dark,
        // Two stops of the same colour: wall gradients elsewhere require at least two entries.
        wall = listOf(background, background),
        blooms = emptyList(),
        hero = ink,
        heroGlow = ink.copy(alpha = 0.12f),
        ink = ink,
        inkSoft = ink.copy(alpha = 0.72f),
        onGlass = ink,
        onGlassSoft = ink.copy(alpha = 0.72f),
        inkFaint = ink.copy(alpha = 0.40f),
        line = line,
        glass = ink.copy(alpha = 0.08f),
        rim = ink.copy(alpha = 0.30f),
        frost = frost,
        desk = background,
        capsule = background,
    )
    val scheme = MaterialTheme.colorScheme.copy(
        background = background,
        onBackground = ink,
        surface = frost,
        onSurface = ink,
        surfaceVariant = ink,
        secondary = ink,
        primary = ink,
        onPrimary = background,
        outline = line,
    )
    CompositionLocalProvider(LocalClearColors provides colors) {
        MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, content = content)
    }
}
