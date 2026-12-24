package com.pinfold.app.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.pinfold.app.ui.glass.theme.SettingsColors
import com.pinfold.app.ui.glass.theme.SettingsPaletteScope
import com.pinfold.app.ui.glass.theme.clear
import com.pinfold.app.ui.glass.theme.LightSettingsColors
import com.pinfold.app.ui.glass.theme.settingsColors

internal fun displayOption(raw: String): String =
    raw.replace('_', ' ').replaceFirstChar { it.uppercase() }

/**
 * The profile-style page every settings screen sits on: a neutral grey page, a top bar with a round
 * back button and a centred title, then grouped white cards. [trailing] adds the round action on the
 * right of the bar (search on Settings itself).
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
        Box(Modifier.fillMaxSize().background(theme.page)) {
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

/** The profile card at the top: an avatar, a name, a subtitle, and a chevron. */
@Composable
fun SettingsProfileCard(name: String, subtitle: String, onClick: () -> Unit) {
    val theme = settingsColors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(theme.card)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(46.dp).clip(CircleShape)
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Candy.Lemon, Candy.Bubblegum, Candy.Sky))),
            contentAlignment = Alignment.Center,
        ) {
            AppIcons.Icon(AppIcons.Person, null, tint = Color.White, size = 22.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(name, style = ClearType.BodyStrong, color = theme.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = ClearType.Caption, color = theme.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        AppIcons.Icon(AppIcons.Chevron, null, tint = theme.inkSoft, size = 18.dp)
    }
}

/**
 * The dark promo band of the reference screen, kept here for parity though Settings does not use it:
 * a bold line, a soft line, and a pill action on the right.
 */
@Composable
fun SettingsPromoBanner(title: String, body: String, action: String, onClick: () -> Unit) {
    val theme = settingsColors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(theme.banner)
            .padding(horizontal = 16.dp, vertical = 16.dp),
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
            Text(action, style = ClearType.Caption.copy(fontWeight = FontWeight.SemiBold), color = theme.bannerInk, maxLines = 1)
        }
    }
}

/** One white card of grouped rows, with hairlines drawn between them. */
@Composable
fun SettingsCard(
    modifier: Modifier = Modifier,
    contentPadding: androidx.compose.foundation.layout.PaddingValues =
        androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 4.dp),
    verticalArrangement: Arrangement.Vertical? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val theme = settingsColors
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(theme.card)
            .padding(contentPadding),
        verticalArrangement = verticalArrangement ?: Arrangement.Top,
        content = content,
    )
}

/** A section header with a body below it, for the screens that group several cards. */
@Composable
fun SettingsSection(header: String, content: @Composable () -> Unit) {
    SettingsSectionHeader(header)
    content()
}

/** A hairline between two rows of the same card. */
@Composable
fun SettingsDivider() {
    val theme = settingsColors
    Box(
        Modifier.fillMaxWidth().padding(start = 52.dp, end = 14.dp).height(1.dp)
            .background(theme.hairline),
    )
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

/**
 * A collapsible Settings category. Every category starts folded so the whole page fits in a few
 * rows; opening and closing use a timed slide, never a spring, so the page never bounces.
 */
@Composable
fun SettingsCategory(
    title: String,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val theme = settingsColors
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(theme.card)
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = ClearType.BodyStrong, color = theme.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(subtitle, style = ClearType.Caption, color = theme.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            enter = expandVertically(
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                expandFrom = Alignment.Top,
            ) + fadeIn(tween(160, easing = FastOutSlowInEasing)),
            exit = shrinkVertically(
                animationSpec = tween(180, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(tween(120, easing = FastOutSlowInEasing)),
        ) {
            Column(Modifier.padding(top = 8.dp)) { content() }
        }
    }
}

/**
 * A row: optional leading icon, a title and optional subtitle, and a trailing slot (chevron, value,
 * or a switch). Rows are pressable only when [onClick] is given or a [trailing] control is present.
 */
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
        AppIcons.Icon(icon, null, tint = theme.ink, size = 20.dp)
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
    SettingsRow(icon = icon, tileColor = tileColor, title = title, subtitle = displayOption(subtitle), onClick = { open = true })
    if (open) {
        GlassSheet(
            title = title,
            onDismiss = { open = false },
            dismiss = "Close",
        ) {
            options.forEach { option ->
                SheetChoiceRow(label = displayOption(option), selected = option == subtitle, onClick = { onSelect(option); open = false })
            }
        }
    }
}

@Composable
fun Chevron() {
    AppIcons.Icon(AppIcons.Chevron, null, tint = settingsColors.inkSoft, size = 18.dp)
}

/** The green iOS-style switch of the reference screen. */
@Composable
fun GlassSwitch(checked: Boolean, onChange: (Boolean) -> Unit, accent: Color = settingsColors.green, enabled: Boolean = true) {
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

/** A row whose trailing value is plain text (for read-only settings). */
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
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.width(116.dp).heightIn(min = 134.dp)
            .clip(shape)
            .background(theme.card)
            .border(1.dp, if (selected) theme.ink else theme.hairline, shape)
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
        if (selected) {
            AppIcons.Icon(AppIcons.Selected, "Selected", tint = theme.ink, size = 16.dp)
        }
    }
}

@Composable
fun ExpandableRow(title: String, icon: Int, expanded: Boolean, onToggle: () -> Unit) {
    SettingsRow(icon = icon, tileColor = Candy.Grape, title = title, onClick = onToggle, trailing = {
        AppIcons.Icon(AppIcons.Expand, null, tint = settingsColors.inkSoft, size = 18.dp)
    })
}

/** Two decimal places at most, trailing zeros trimmed: 1.5, 0.25, 2 (never a truncated 1.49). */
internal fun formatSliderValue(value: Float): String =
    String.format(java.util.Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')

@Composable
fun FineSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean = true, onChange: (Float) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .alpha(if (enabled) 1f else 0.45f),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "$label: ${formatSliderValue(value)}",
            style = ClearType.Caption,
            color = settingsColors.ink,
        )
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
