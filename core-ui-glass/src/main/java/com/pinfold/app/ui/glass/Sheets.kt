package com.pinfold.app.ui.glass

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.floatingLayer
import com.pinfold.app.ui.glass.theme.Candy
import com.pinfold.app.ui.glass.theme.ClearType
import com.pinfold.app.ui.glass.theme.clear
import kotlinx.coroutines.launch

/**
 * THE SHEET SYSTEM. Every floating surface in the app is a bottom sheet built from this file: one
 * live-glass card inset from the edges, a drag handle, a title block, rows that are pressable glass
 * controls, and a footer of pill buttons. There is one way to float content now — no centred dialog
 * and no corner popover — so a pop-up reads the same wherever it is opened.
 *
 * The card rises on the glass spring and folds away on an accelerating curve. The finger can drag it
 * down to dismiss and pulling it up rubber-bands. It slides as a finished texture, so nothing behind
 * it is re-sampled while it moves.
 */
private val SheetEnter: AnimationSpec<Float> get() = IosMotion.spec(IosMotion.MenuDamping, IosMotion.PressStiffness, 0.001f)
private val SheetExit: AnimationSpec<Float> get() = IosMotion.alpha(IosMotion.PressStiffness)
private const val DragDismissFraction = 0.28f
private const val DragDismissVelocity = 1100f

@Composable
private fun Scrim(appear: Animatable<Float, AnimationVector1D>, onDismiss: () -> Unit, dismissible: Boolean) {
    val c = clear
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = appear.value.coerceIn(0f, 1f) }
            .background(Color.Black.copy(alpha = if (c.dark) 0.5f else 0.3f))
            .clickable(remember { MutableInteractionSource() }, null) { if (dismissible) onDismiss() },
    )
}

/**
 * The shared bottom sheet. [onDismiss] fires on tap-away, Back, a drag past the threshold and the
 * footer's dismiss button; set [dismissible] to false for a sheet that must be answered. [content]
 * is the scrollable body; [confirm] and [dismiss] build the footer pills when given.
 */
@Composable
fun GlassSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    dismissible: Boolean = true,
    maxHeightFraction: Float = 0.88f,
    confirm: String? = null,
    onConfirm: () -> Unit = {},
    confirmEnabled: Boolean = true,
    destructive: Boolean = false,
    dismiss: String? = null,
    onDismissButton: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val c = clear
    val latestConfirm by rememberUpdatedState(onConfirm)
    // Adaptive luminance: the sheet reads what is behind it and turns light or dark, and its
    // title, rows and footer ink follow, so text stays readable over any backdrop.
    val luminance = rememberGlassLuminance()
    val ink = adaptiveInk(luminance, c.ink)
    GlassOverlay(animatesOut = true) {
        val presence = LocalOverlayPresence.current
        val leaving = presence?.leaving == true
        BackHandler(enabled = dismissible && !leaving, onBack = onDismiss)
        val appear = rememberOverlayAppear(enter = SheetEnter, exit = SheetExit)
        val density = LocalDensity.current
        val scope = rememberCoroutineScope()
        val drag = remember { Animatable(0f) }
        var height by remember { mutableFloatStateOf(0f) }
        val overlayHeight = LocalGlassOverlayHost.current?.size?.height ?: 0
        Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.BottomCenter) {
            Scrim(appear, onDismiss, dismissible)
            val maxH = with(density) { if (overlayHeight > 0) (overlayHeight * maxHeightFraction).toDp() else 660.dp }
            Box(
                modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxH)
                    .onSizeChanged { height = it.height.toFloat() }
                    .floatingLayer {
                        val travel = size.height + 48.dp.toPx()
                        translationY = (1f - appear.value) * travel + drag.value
                        val up = (-drag.value).coerceAtLeast(0f)
                        if (up > 0f && size.height > 0f) {
                            scaleY = 1f + up / size.height * 0.45f
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        }
                    }
                    .clickable(remember { MutableInteractionSource() }, null) {}
                    .draggable(
                        rememberDraggableState { delta ->
                            val cur = drag.value
                            val next = if (cur + delta < 0f) cur + delta * 0.22f else cur + delta
                            scope.launch { drag.snapTo(next.coerceAtLeast(-with(density) { 36.dp.toPx() })) }
                        },
                        Orientation.Vertical,
                        enabled = dismissible && !leaving,
                        onDragStopped = { velocity ->
                            if (dismissible && (drag.value > height * DragDismissFraction || velocity > DragDismissVelocity)) {
                                val travel = height + with(density) { 48.dp.toPx() }
                                val from = 1f - (drag.value / travel).coerceIn(0f, 1f)
                                drag.snapTo(0f)
                                appear.snapTo(from)
                                onDismiss()
                            } else {
                                drag.animateTo(
                                    0f,
                                    IosMotion.spec(IosMotion.PressDamping, IosMotion.PressStiffness),
                                    if (MotionSettings.reduceMotion) 0f else velocity,
                                )
                            }
                        },
                    ),
            ) {
                GlassCard(
                    Modifier.fillMaxWidth().heightIn(max = maxH),
                    shape = RoundedRectangle(32.dp),
                    wash = c.frost,
                    blur = 16.dp,
                    lensHeight = 24.dp,
                    lensAmount = 36.dp,
                    luminance = luminance,
                ) {
                    CompositionLocalProvider(LocalGlassInk provides ink) {
                    SheetHandle()
                    if (title != null) {
                        Text(
                            title,
                            style = ClearType.Headline,
                            color = ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 6.dp),
                        )
                        if (subtitle != null) {
                            Text(
                                subtitle,
                                style = ClearType.Label,
                                color = ink.copy(alpha = 0.62f),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 4.dp),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                    } else {
                        Spacer(Modifier.height(8.dp))
                    }
                    Column(
                        Modifier.fillMaxWidth().glassVerticalScroll(rememberScrollState(), allowBounce = false),
                    ) { content() }
                    if (confirm != null || dismiss != null) {
                        SheetFooter(
                            confirm = confirm,
                            onConfirm = { if (confirmEnabled) latestConfirm() },
                            confirmEnabled = confirmEnabled,
                            destructive = destructive,
                            dismiss = dismiss,
                            onDismissButton = onDismissButton ?: onDismiss,
                            ink = ink,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetHandle() {
    val c = clear
    Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(36.dp, 5.dp).clip(Capsule).background(c.inkFaint.copy(alpha = 0.35f)))
    }
}

/** The footer of a sheet: a neutral pill and a confirm pill, side by side, right aligned. */
@Composable
fun SheetFooter(
    confirm: String?,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean,
    destructive: Boolean,
    dismiss: String?,
    onDismissButton: () -> Unit,
    ink: Color = clear.ink,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dismiss != null) {
            GlassPillButton(onClick = onDismissButton, height = 46.dp) {
                Text(dismiss, style = ClearType.BodyStrong, color = ink, maxLines = 1)
            }
        }
        if (confirm != null) {
            GlassPillButton(onClick = onConfirm, height = 46.dp, tap = if (confirmEnabled) Feel.Tap else null) {
                Text(
                    confirm,
                    style = ClearType.BodyStrong,
                    color = if (!confirmEnabled) ink.copy(alpha = 0.5f) else if (destructive) Candy.Tomato else ink,
                    maxLines = 1,
                )
            }
        }
    }
}

/** One tappable row of a sheet: icon, label, optional value, optional check for a chosen row. */
@Composable
fun SheetRow(
    label: String,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    @DrawableRes iconRes: Int? = null,
    value: String? = null,
    destructive: Boolean = false,
    selected: Boolean = false,
) {
    val c = clear
    val base = LocalGlassInk.current.takeIf { it != Color.Unspecified } ?: c.ink
    val tint = when {
        destructive -> Candy.Tomato
        else -> base
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .pressable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (iconRes != null) {
            androidx.compose.material3.Icon(painterResource(iconRes), null, tint = tint, modifier = Modifier.size(20.dp))
        } else if (icon != null) {
            androidx.compose.material3.Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Text(
            label,
            style = ClearType.BodyStrong,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (value != null) {
            Text(value, style = ClearType.Label, color = base.copy(alpha = 0.62f), maxLines = 1)
        }
        if (selected) {
            androidx.compose.material3.Icon(Icons.Check, "Selected", tint = base, modifier = Modifier.size(20.dp))
        }
    }
}

/** A big rounded icon block at the top of a sheet. */
@Composable
fun SheetBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, destructive: Boolean = false) {
    val ink = if (destructive) Candy.Tomato else LocalGlassInk.current.takeIf { it != Color.Unspecified } ?: SavelinGlass.ink
    Box(
        Modifier.padding(start = 22.dp, top = 8.dp).size(44.dp).clip(CircleShape).then(SavelinGlass.modifier(CircleShape)),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Icon(icon, null, tint = ink, modifier = Modifier.size(22.dp))
    }
    Spacer(Modifier.height(10.dp))
}

/** A short explanatory line inside a sheet (passphrase hints, warnings). */
@Composable
fun SheetNote(text: String, warning: Boolean = false) {
    val c = clear
    val base = LocalGlassInk.current.takeIf { it != Color.Unspecified } ?: c.ink
    Text(
        text,
        style = ClearType.Caption,
        color = if (warning) Candy.Tomato else base.copy(alpha = 0.62f),
        modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp),
    )
}

/** A section label inside a sheet body. */
@Composable
fun SheetSectionLabel(text: String) {
    val base = LocalGlassInk.current.takeIf { it != Color.Unspecified } ?: clear.ink
    Text(
        text.uppercase(),
        style = ClearType.Eyebrow,
        color = base.copy(alpha = 0.62f),
        modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 4.dp),
    )
}

/** A full-width row that picks one of several values. */
@Composable
fun SheetChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = clear
    val base = LocalGlassInk.current.takeIf { it != Color.Unspecified } ?: c.ink
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .pressable(onClick = onClick)
            .semantics { role = Role.RadioButton; contentDescription = label }
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            label,
            style = ClearType.BodyStrong,
            color = base,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            androidx.compose.material3.Icon(Icons.Check, "Selected", tint = base, modifier = Modifier.size(20.dp))
        }
    }
}

/** The explanatory paragraph of a confirmation sheet. */
@Composable
fun SheetCopy(text: String, align: TextAlign = TextAlign.Start) {
    Text(
        text,
        style = ClearType.Body,
        color = clear.inkSoft,
        textAlign = align,
        modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp),
    )
}
