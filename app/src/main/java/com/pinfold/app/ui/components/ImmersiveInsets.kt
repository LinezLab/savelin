package com.pinfold.app.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
private fun statusBarFallbackPx(): Int {
    val context = LocalContext.current
    val density = LocalDensity.current
    return remember(context, density) {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        if (id > 0) {
            context.resources.getDimensionPixelSize(id)
        } else {
            with(density) { 28.dp.toPx() }.toInt()
        }
    }
}

/**
 * Top insets that keep their size while immersive mode hides the status bar: when the live
 * insets report nothing, fall back to the system's status-bar height so buttons hold position.
 */
@Composable
fun stableTopInsets(immersive: Boolean): WindowInsets {
    val base = WindowInsets.statusBars.union(WindowInsets.displayCutout)
    if (!immersive) return base
    val fallback = statusBarFallbackPx()
    return base.union(WindowInsets(top = fallback))
}

/** The same fallback as a dp value, for scroll containers that pad content instead of layout. */
@Composable
fun rememberImmersiveTopPadding(): Dp {
    val density = LocalDensity.current
    val fallback = statusBarFallbackPx()
    return remember(fallback) { with(density) { fallback.toDp() } }
}
