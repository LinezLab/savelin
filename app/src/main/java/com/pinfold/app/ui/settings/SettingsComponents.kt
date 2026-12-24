package com.pinfold.app.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pinfold.app.ui.components.AppIcons
import com.pinfold.app.ui.components.rememberIosFlingBehavior
import com.pinfold.app.ui.components.rememberIosOverscrollEffect
import com.pinfold.app.ui.glass.GlassBackButton
import com.pinfold.app.ui.glass.GlassSheet
import com.pinfold.app.ui.glass.SheetChoiceRow
import com.pinfold.app.ui.glass.pressable
import com.pinfold.app.ui.glass.theme.Candy
import com.pinfold.app.ui.glass.theme.ClearType
import com.pinfold.app.ui.glass.theme.SettingsPaletteScope
import com.pinfold.app.ui.glass.theme.settingsColors

internal fun displayOption(raw: String): String =
    raw.replace('_', ' ').replaceFirstChar { it.uppercase() }

/** The corner radius every neon card shares. */
private val NeonShape = RoundedCornerShape(22.dp)

/**
 * One glossy card: a soft accent halo bleeding past the edge, a 1dp gradient rim, and a body that
 * runs from the lighter top stop to the darker bottom stop. Brushes are remembered so scrolling
 * only re-runs cheap draws.
 */
@Composable
private fun NeonSurface(
    accent: Color,
    modifier: Modifier = Modifier,
    shape: Shape = NeonShape,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val theme = settingsColors
    val halo = remember(accent, theme.glowAlpha) {
        Brush.radialGradient(
            0f to accent.copy(alpha = theme.glowAlpha),
            0.70f to accent.copy(alpha = theme.glowAlpha * 0.35f),
            1f to Color.Transparent,
        )
    }
    val rim = remember(accent, theme.rimStart, theme.rimMid, theme.rimEnd) {
        Brush.linearGradient(listOf(theme.rimStart, accent, theme.rimMid, theme.rimEnd))
    }
    val body = remember(theme.cardTop, theme.cardBottom) {
        Brush.verticalGradient(listOf(theme.cardTop, theme.cardBottom))
    }
    Column(
        modifier
            .drawBehind {
                val inset = 9.dp.toPx()
                drawRoundRect(
                    brush = halo,
                    topLeft = Offset(-inset, -inset),
                    size = Size(size.width + inset * 2f, size.height + inset * 2f),
                    cornerRadius = CornerRadius(22.dp.toPx() + inset),
                )
            }
            .border(1.dp, rim, shape)
            .clip(shape)
            .background(body)
            .padding(contentPadding),
        content = content,
    )
}

/** The glowing rounded-square icon tile of the reference cards. */
@Composable
private fun GlowTile(
    icon: Int,
    accent: Color,
    size: Dp,
    glyph: Dp,
    description: String? = null,
) {
    val theme = settingsColors
    val tileShape = RoundedCornerShape(size / 3)
    Box(
        Modifier.size(size).clip(tileShape)
            .background(accent.copy(alpha = if (theme.dark) 0.20f else 0.14f))
            .border(1.dp, accent.copy(alpha = 0.55f), tileShape),
        contentAlignment = Alignment.Center,
    ) {
        AppIcons.Icon(icon, description, tint = if (theme.dark) Color.White else theme.ink, size = glyph)
    }
}

/** A hairline that fades out at both ends. */
@Composable
private fun FadingHairline(modifier: Modifier = Modifier) {
    val hairline = settingsColors.hairline
    Box(
        modifier.fillMaxWidth().height(1.dp)
            .background(Brush.horizontalGradient(listOf(Color.Transparent, hairline, Color.Transparent))),
    )
}

/**
 * The profile-style page every settings screen sits on: a page fill with a static dot matrix, a top
 * bar with a round back button and a centred title, then the neon cards. [trailing] adds the round
 * action on the right of the bar (search on Settings itself).
 */
@Composable
fun SettingsScaffold(
    title: String,
    onBack: () -> Unit,
    topInsets: WindowInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout),
    flingBehavior: FlingBehavior = rememberIosFlingBehavior(),
    overscrollEffect: OverscrollEffect? = rememberIosOverscrollEffect(),
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollState = rememberScrollState()
    SettingsPaletteScope {
        val theme = settingsColors
        Box(
            Modifier.fillMaxSize().background(theme.page).drawWithCache {
                // The dots are baked into one path here: the draw itself is a single drawPath call.
                val step = 22.dp.toPx()
                val radius = 1.1.dp.toPx()
                val dots = Path()
                var y = step / 2f
                while (y < size.height) {
                    var x = step / 2f
                    while (x < size.width) {
                        dots.addOval(Rect(x - radius, y - radius, x + radius, y + radius))
                        x += step
                    }
                    y += step
                }
                onDrawBehind { drawPath(dots, theme.pageDot) }
            },
        ) {
            Column(
                Modifier.fillMaxWidth().windowInsetsPadding(topInsets)
                    .verticalScroll(scrollState, overscrollEffect = overscrollEffect, flingBehavior = flingBehavior)
                    .padding(bottom = 120.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassBackButton(onBack = onBack)
                    Spacer(Modifier.size(8.dp))
                    Text(
                        title,
                        style = ClearType.Title.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                        color = theme.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    Spacer(Modifier.size(8.dp))
                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                        trailing?.invoke()
                    }
                }
                Spacer(Modifier.height(6.dp))
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
                }
            }
        }
    }
}

/** The hero card at the top: a glowing avatar tile, the name, and a caption band beneath. */
@Composable
fun SettingsProfileCard(name: String, subtitle: String, onClick: () -> Unit) {
    val theme = settingsColors
    NeonSurface(
        accent = Candy.Bubblegum,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            GlowTile(AppIcons.Person, Candy.Bubblegum, size = 46.dp, glyph = 22.dp)
            Column(Modifier.weight(1f)) {
                Text(name, style = ClearType.BodyStrong, color = theme.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "Local vault",
                    style = ClearType.Caption,
                    color = theme.inkSoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AppIcons.Icon(AppIcons.Chevron, null, tint = theme.inkSoft, size = 18.dp)
        }
        FadingHairline()
        Box(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(theme.wellTop, theme.wellBottom)))
                .padding(horizontal = 16.dp, vertical = 9.dp),
        ) {
            Text(subtitle, style = ClearType.Caption, color = theme.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A bold neon promo band with a pill action on the right. */
@Composable
fun SettingsPromoBanner(title: String, body: String, action: String, onClick: () -> Unit) {
    val theme = settingsColors
    NeonSurface(accent = Candy.Grape, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcons.Icon(AppIcons.Selected, null, tint = theme.bannerInk, size = 22.dp)
            Column(Modifier.weight(1f)) {
                Text(title, style = ClearType.BodyStrong, color = theme.bannerInk, maxLines = 1)
                Spacer(Modifier.height(2.dp))
                Text(body, style = ClearType.Caption, color = theme.bannerInkSoft, maxLines = 3)
            }
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f))
                    .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    action,
                    style = ClearType.Caption.copy(fontWeight = FontWeight.SemiBold),
                    color = theme.bannerInk,
                    maxLines = 1,
                )
            }
        }
    }
}

/** One card of grouped rows. */
@Composable
fun SettingsCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
    verticalArrangement: Arrangement.Vertical? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    NeonSurface(accent = settingsColors.rimMid, modifier = modifier, contentPadding = contentPadding) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = verticalArrangement ?: Arrangement.Top) { content() }
    }
}

/** A section header with a body below it. */
@Composable
fun SettingsSection(header: String, content: @Composable () -> Unit) {
    SettingsSectionHeader(header)
    content()
}

/** A hairline between two rows of the same card. */
@Composable
fun SettingsDivider() {
    Box(Modifier.padding(start = 52.dp, end = 14.dp)) { FadingHairline() }
}

/** A plain section header above a card group. */
@Composable
fun SettingsSectionHeader(text: String) {
    Text(
        text.uppercase(),
        style = ClearType.Caption.copy(letterSpacing = 1.2.sp, fontWeight = FontWeight.Medium),
        color = settingsColors.inkSoft,
        modifier = Modifier.padding(start = 18.dp, top = 4.dp, bottom = 2.dp),
    )
}

/** A collapsible category: one neon card, folded by default, timed slide (never a spring). */
@Composable
fun SettingsCategory(
    title: String,
    subtitle: String? = null,
    accent: Color = Candy.Grape,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val theme = settingsColors
    NeonSurface(accent = accent, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = ClearType.BodyStrong, color = theme.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        subtitle,
                        style = ClearType.Caption,
                        color = theme.inkSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            AppIcons.Icon(
                AppIcons.Expand,
                if (expanded) "Collapse $title" else "Expand $title",
                modifier = Modifier.rotate(if (expanded) 180f else 0f),
                tint = theme.inkSoft,
                size = 18.dp,
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(220, easing = FastOutSlowInEasing), Alignment.Top) +
                fadeIn(tween(160, easing = FastOutSlowInEasing)),
            exit = shrinkVertically(tween(180, easing = FastOutSlowInEasing), Alignment.Top) +
                fadeOut(tween(120, easing = FastOutSlowInEasing)),
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(theme.wellTop, theme.wellBottom)))
                    .padding(vertical = 4.dp),
            ) { content() }
        }
    }
}

/** A row: glowing icon tile, title, optional subtitle, trailing slot. */
@Composable
fun SettingsRow(
    icon: Int,
    tileColor: Color,
    title: String,
    subtitle: String? = null,
    trailing: @Composable () -> Unit = { Chevron() },
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit = {},
) {
    val theme = settingsColors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp)
            .pressable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        GlowTile(icon, tileColor, size = 32.dp, glyph = 18.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = ClearType.BodyStrong, color = theme.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, style = ClearType.Caption, color = theme.inkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing()
    }
}

/** A row that opens a bottom sheet with every option and a check on the current one. */
@Composable
fun SettingsChoiceRow(
    icon: Int,
    tileColor: Color,
    title: String,
    subtitle: String,
    options: List<String>,
    onSelect: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    SettingsRow(
        icon = icon,
        tileColor = tileColor,
        title = title,
        subtitle = displayOption(subtitle),
        onClick = { open = true },
    )
    if (open) {
        GlassSheet(title = title, onDismiss = { open = false }, dismiss = "Close") {
            options.forEach { option ->
                SheetChoiceRow(
                    label = displayOption(option),
                    selected = option == subtitle,
                    onClick = { onSelect(option); open = false },
                )
            }
        }
    }
}

@Composable
fun Chevron() {
    AppIcons.Icon(AppIcons.Chevron, null, tint = settingsColors.inkSoft, size = 18.dp)
}

/** The green iOS-style switch. */
@Composable
fun GlassSwitch(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    accent: Color = settingsColors.green,
    enabled: Boolean = true,
) {
    SettingsSwitch(checked = checked, onChange = onChange, enabled = enabled)
}

@Composable
internal fun SettingsSwitch(checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val theme = settingsColors
    val track = if (checked) theme.green else theme.ink.copy(alpha = 0.16f)
    Box(
        Modifier.size(width = 52.dp, height = 31.dp).clip(RoundedCornerShape(50)).background(track)
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled) { if (enabled) onChange(!checked) }
            .padding(2.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier.size(27.dp).clip(CircleShape).background(Color.White)
                .border(0.5.dp, Color.Black.copy(alpha = 0.06f), CircleShape),
        )
    }
}

/** A row whose trailing value is plain text. */
@Composable
fun SettingsValueRow(icon: Int, title: String, value: String) {
    SettingsRow(icon = icon, tileColor = Candy.Sky, title = title, trailing = {
        Text(value, style = ClearType.Caption, color = settingsColors.inkSoft, maxLines = 1)
    })
}

@Composable
fun ChoiceTile(
    label: String,
    selected: Boolean,
    preview: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = settingsColors
    Column(
        modifier.width(116.dp).heightIn(min = 134.dp)
            .clip(NeonShape)
            .background(theme.cardBottom)
            .border(1.dp, if (selected) theme.rimMid else theme.hairline, NeonShape)
            .pressable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.height(82.dp).fillMaxWidth()) { preview() }
        Spacer(Modifier.size(6.dp))
        Text(
            label,
            style = ClearType.Caption.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
            color = theme.ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) AppIcons.Icon(AppIcons.Selected, "Selected", tint = theme.ink, size = 16.dp)
    }
}

@Composable
fun ExpandableRow(title: String, icon: Int, expanded: Boolean, onToggle: () -> Unit) {
    SettingsRow(icon = icon, tileColor = Candy.Grape, title = title, onClick = onToggle, trailing = {
        AppIcons.Icon(
            AppIcons.Expand,
            if (expanded) "Collapse $title" else "Expand $title",
            modifier = Modifier.rotate(if (expanded) 180f else 0f),
            tint = settingsColors.inkSoft,
            size = 18.dp,
        )
    })
}

/** Two decimals at most, trailing zeros trimmed. */
internal fun formatSliderValue(value: Float): String =
    String.format(java.util.Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')

@Composable
fun FineSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    onChange: (Float) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).alpha(if (enabled) 1f else 0.45f),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("$label: ${formatSliderValue(value)}", style = ClearType.Caption, color = settingsColors.ink)
        com.pinfold.app.ui.glass.GlassSlider(
            value = value.coerceIn(range),
            onChange = onChange,
            range = range,
            modifier = Modifier.fillMaxWidth(),
            accent = settingsColors.ink,
            enabled = enabled,
        )
    }
}
