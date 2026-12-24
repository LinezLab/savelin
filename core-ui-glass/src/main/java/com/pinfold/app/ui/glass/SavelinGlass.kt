package com.pinfold.app.ui.glass

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pinfold.app.ui.glass.theme.ClearType
import com.pinfold.app.ui.glass.theme.clear

/**
 * The one glass vocabulary of the app. Every chip, button, floating pill, pop-up, menu, dialog and
 * container reads its surface, wash, rim and ink from here, so they all wear exactly the same glass
 * as the home navigation bar and all answer a Settings change in the same frame.
 *
 * Nothing here owns a look of its own: [modifier] is the nav pill's effect stack (the shared
 * [glass], [glassEffects] and [glassHighlight] with the neutral [clear.glass] wash), the pressable
 * parts are [GlassPill]/[GlassCircle]/[glassControl] (the shared liquid press), and every value
 * comes from [GlassSettings]/[MotionSettings] and [clear].
 */
object SavelinGlass {
    /** The neutral tint of every surface: the same glass the nav pill wears, never an accent fill. */
    val wash: Color @Composable get() = clear.glass

    /** Content colour of every label and glyph on glass. */
    val ink: Color @Composable get() = clear.onGlass

    /** Secondary content colour on glass: captions, placeholders, values. */
    val inkSoft: Color @Composable get() = clear.onGlassSoft

    /** The specular edge, at the user's rim-light strength (drawn by [glassHighlight]). */
    val rim: Color @Composable get() = clear.rim

    /**
     * The lens/blur of the shared glass, read from the live preset on every recomposition. Nothing is
     * capped or remembered: the effect stack applies these once, so every preset and slider moves the
     * open search field and the pill in exactly the same frame.
     */
    @Composable
    fun metrics(): GlassMetrics {
        val style = GlassSettings.style
        return GlassMetrics(
            blur = 8.dp * style.blur,
            lensHeight = 16.dp * style.refractionHeight,
            lensAmount = 24.dp * style.refractionAmount,
        )
    }

    /** The canonical still-glass modifier: blur + lens/refraction + rim + neutral wash. */
    @Composable
    fun modifier(
        shape: Shape = Capsule,
        wash: Color = SavelinGlass.wash,
    ): Modifier {
        val m = metrics()
        return Modifier.glass(
            shape = shape,
            wash = wash,
            blur = m.blur,
            lensHeight = m.lensHeight,
            lensAmount = m.lensAmount,
            scaleByStyle = false,
        )
    }

    /**
     * The heavier glass of pop-ups: the same live preset, the same neutral wash and the same rim as
     * the nav pill, with a stronger frost so rows stay readable. Every value is read from
     * [GlassSettings] here, so a preset or any slider moves a pop-up in the very same frame.
     */
    @Composable
    fun popupModifier(shape: Shape = RoundedRectangle(24.dp)): Modifier {
        val style = GlassSettings.style
        return Modifier.glass(
            shape = shape,
            wash = clear.frost,
            blur = 10.dp + 4.dp * style.blur,
            lensHeight = 14.dp * style.refractionHeight,
            lensAmount = 20.dp * style.refractionAmount,
            scaleByStyle = false,
        )
    }

    /** The canonical container modifier for a style group: every value comes from the resolver. */
    
    @Composable
    fun modifierFor(
        component: GlassComponent,
        shape: Shape = Capsule,
        wash: Color? = null,
    ): Modifier {
        val s = ComponentGlass.resolve(component)
        val base = wash ?: SavelinGlass.wash
        val neutral = when (s.tint) {
            TintChoice.WHITE -> Color.White
            TintChoice.BLACK -> Color.Black
            TintChoice.AUTOMATIC -> base
        }
        val pill = component == GlassComponent.CHIPS ||
            component == GlassComponent.NAVIGATION ||
            component == GlassComponent.BUTTONS ||
            component == GlassComponent.SNACKBARS_TOOLTIPS
        return Modifier.glass(
            shape = shape,
            wash = neutral.copy(alpha = (base.alpha * s.tintOpacity * s.opacity).coerceIn(0f, 1f)),
            blur = if (pill) 12.dp else 8.dp * s.blur,
            lensHeight = if (pill) 12.dp else 16.dp * s.refractionHeight,
            lensAmount = if (pill) 24.dp else 24.dp * s.refractionAmount,
            scaleByStyle = false,
        )
    }
}

/** The nav pill's glass geometry, in dp, read from the active preset. */
@Immutable
data class GlassMetrics(val blur: Dp, val lensHeight: Dp, val lensAmount: Dp)

/** A still glass surface in the global system (chrome, cards, panels). */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = Capsule,
    wash: Color = SavelinGlass.wash,
    content: @Composable () -> Unit = {},
) {
    Box(modifier.then(SavelinGlass.modifier(shape, wash))) { content() }
}

/** A light-glass label (a card's platform/important/reminder chip): neutral tint and rim only. */
@Composable
fun LightGlassChip(
    modifier: Modifier = Modifier,
    shape: Shape = Capsule,
    wash: Color? = null,
    label: String? = null,
    contentDescription: String? = null,
    icon: (@Composable () -> Unit)? = null,
    flat: Boolean = false,
    toast: Boolean = false,
    content: (@Composable RowScope.() -> Unit)? = null,
) {
    val desc = contentDescription
    val ink = if (toast) toastInk(toastLuminance) else SavelinGlass.ink
    Row(
        modifier
            .then(
                if (toast) Modifier.toastGlass(shape)
                else if (flat) Modifier.homeToastGlass(shape, wash ?: SavelinGlass.wash, flat = true)
                else if (wash != null) Modifier.homeToastGlass(shape, wash)
                else SavelinGlass.modifierFor(GlassComponent.CHIPS, shape)
            )
            .border(1.dp, clear.rim.copy(alpha = 0.7f), shape)
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .then(if (desc != null) Modifier.semantics { this.contentDescription = desc } else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CompositionLocalProvider(LocalGlassInk provides ink) {
            icon?.invoke()
            if (label != null) {
                Text(label, color = ink, style = ClearType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            content?.invoke(this)
        }
    }
}

/** A neutral glass pill button: no candy fill, the theme's ink, the shared liquid press and haptics. */
@Composable
fun GlassPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    label: String? = null,
    onLongClick: (() -> Unit)? = null,
    tap: Feel? = Feel.Tap,
    enabled: Boolean = true,
    styleOverride: GlassStyle? = null,
    content: @Composable RowScope.() -> Unit,
) {
    GlassPill(onClick = onClick, modifier = modifier, height = height, label = label, onLongClick = onLongClick, tap = tap, enabled = enabled, styleOverride = styleOverride, content = content)
}

/** A neutral glass circle button: no candy fill, the theme's ink, the shared liquid press and haptics. */
@Composable
fun GlassCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = HeaderButtonSize,
    label: String? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    GlassCircle(onClick = onClick, modifier = modifier, size = size, label = label, onLongClick = onLongClick, ink = SavelinGlass.ink, content = content)
}

/** A floating glass popover container (menus, dropdowns) in the global system. */
@Composable
fun GlassPopover(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedRectangle(24.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.then(SavelinGlass.popupModifier(shape)), content = content)
}

/**
 * The app's pop-up: a bottom sheet in the screen's own overlay portal, never a Material grey panel
 * and never a centred card. Its surface, rim, buttons and motion all come from the global system,
 * so changing the glass preset or Motion in Settings changes it at once. Adaptive luminance reads
 * what is behind the sheet and picks the ink to match, so text stays readable over any backdrop.
 * Accent is never a fill: buttons are neutral glass with the sheet's ink; [destructive] only
 * colours the confirm text.
 */
@Composable
fun SavelinGlassDialog(
    onDismiss: () -> Unit,
    title: String? = null,
    confirm: String? = null,
    onConfirm: () -> Unit = {},
    dismiss: String? = null,
    onDismissButton: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    destructive: Boolean = false,
    dismissible: Boolean = true,
    ink: Color? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    GlassSheet(
        onDismiss = onDismiss,
        title = title,
        confirm = confirm,
        onConfirm = onConfirm,
        dismiss = dismiss,
        onDismissButton = onDismissButton,
        confirmEnabled = confirmEnabled,
        destructive = destructive,
        dismissible = dismissible,
        content = content,
    )
}