package com.pinfold.app.ui.settings

import androidx.compose.foundation.OverscrollEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.layout.onSizeChanged
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.pinfold.app.ui.glass.GlassComponent
import com.pinfold.app.ui.glass.LocalBackdrop
import com.pinfold.app.ui.glass.SavelinGlass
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp as lerpColor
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
 * Height of a card's header block (title row plus caption band). The seam glow is pinned to this
 * fixed offset rather than the card's measured height, so opening a category grows the card
 * downwards without the light sliding around.
 */
private val CardSeamY = 108.dp

/**
 * One card of the reference screen: a deep blue glass body whose glow pools from the seam between
 * the title and the caption band, brightest at the centre and falling off to the corners, with a
 * hairline rim that lightens along the top edge. The glow colour is the card's accent, so a violet
 * card, a cyan card and a green card share one structure and differ only in hue.
 */
@Composable
private fun GlowCard(
    accent: Color,
    modifier: Modifier = Modifier,
    shape: Shape = NeonShape,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val theme = settingsColors
    // Each category owns its colour: the accent washes the top of the card and settles into the
    // theme body below, so the stack reads as a colour-coded column like the reference.
    val body = remember(theme.cardTop, theme.cardBottom, accent) {
        val topWash = if (theme.dark) 0.56f else 0.24f
        val bottomWash = if (theme.dark) 0.18f else 0.08f
        Brush.verticalGradient(
            listOf(
                lerpColor(theme.cardTop, accent, topWash),
                lerpColor(theme.cardBottom, accent, bottomWash),
                theme.cardBottom,
            ),
        )
    }
    // Stops for the seam glow. The core is a hot, near-white version of the accent so the light
    // reads as a lamp behind the hairline, exactly like the reference cards.
    val glowStops: Array<Pair<Float, Color>> = remember(accent, theme.dark) {
        val hot = lerpColor(accent, Color.White, 0.42f)
        if (theme.dark) {
            arrayOf<Pair<Float, Color>>(
                0.00f to hot.copy(alpha = 1.00f),
                0.10f to hot.copy(alpha = 0.88f),
                0.26f to accent.copy(alpha = 0.72f),
                0.46f to accent.copy(alpha = 0.46f),
                0.68f to accent.copy(alpha = 0.20f),
                0.86f to accent.copy(alpha = 0.07f),
                1.00f to Color.Transparent,
            )
        } else {
            arrayOf<Pair<Float, Color>>(
                0.00f to hot.copy(alpha = 0.62f),
                0.14f to accent.copy(alpha = 0.40f),
                0.38f to accent.copy(alpha = 0.20f),
                0.68f to accent.copy(alpha = 0.07f),
                1.00f to Color.Transparent,
            )
        }
    }
    val rim = remember(accent, theme.dark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (theme.dark) 0.20f else 0.85f),
                accent.copy(alpha = if (theme.dark) 0.30f else 0.20f),
                Color.White.copy(alpha = if (theme.dark) 0.05f else 0.55f),
            ),
        )
    }
    Column(
        modifier
            .clip(shape)
            .background(body)
            .drawWithCache {
                // Pinned to a fixed offset, never to `size.height`, so the light stays put while a
                // category expands below it.
                val seamY = CardSeamY.toPx()
                val shader = RadialGradientShader(
                    center = Offset(size.width / 2f, seamY),
                    radius = size.width * 0.62f,
                    colors = glowStops.map { it.second },
                    colorStops = glowStops.map { it.first },
                )
                val glow: Brush = ShaderBrush(shader)
                val seam = Brush.horizontalGradient(
                    0.00f to Color.Transparent,
                    0.18f to accent.copy(alpha = if (theme.dark) 0.55f else 0.35f),
                    0.50f to lerpColor(accent, Color.White, 0.55f).copy(alpha = if (theme.dark) 1f else 0.75f),
                    0.82f to accent.copy(alpha = if (theme.dark) 0.55f else 0.35f),
                    1.00f to Color.Transparent,
                )
                onDrawBehind {
                    drawRect(glow)
                    // The hot line itself: a thin core with a soft band bleeding around it.
                    val core = 1.5.dp.toPx()
                    val band = 9.dp.toPx()
                    drawRect(
                        brush = seam,
                        topLeft = Offset(0f, seamY - band),
                        size = androidx.compose.ui.geometry.Size(size.width, band * 2f),
                        alpha = 0.28f,
                    )
                    drawRect(
                        brush = seam,
                        topLeft = Offset(0f, seamY - core / 2f),
                        size = androidx.compose.ui.geometry.Size(size.width, core),
                    )
                }
            }
            .border(1.dp, rim, shape)
            .padding(contentPadding),
        content = content,
    )
}

/**
 * The rounded-square badge of the reference cards: a glass tile with the glyph in white and its own
 * accent halo, so the icon glows the same way the seam line does.
 */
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
    val hot = lerpColor(accent, Color.White, 0.35f)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxSize().drawBehind {
                val spread = size.toPx() * 0.45f
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(
                            accent.copy(alpha = if (theme.dark) 0.70f else 0.28f),
                            accent.copy(alpha = if (theme.dark) 0.22f else 0.10f),
                            Color.Transparent,
                        ),
                    ),
                    radius = size.toPx() * 0.5f + spread,
                    center = Offset(this.size.width / 2f, this.size.height / 2f),
                )
            },
        )
        Box(
            Modifier.fillMaxSize().clip(tileShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            hot.copy(alpha = if (theme.dark) 0.42f else 0.26f),
                            accent.copy(alpha = if (theme.dark) 0.30f else 0.14f),
                        ),
                    ),
                )
                .border(1.dp, accent.copy(alpha = if (theme.dark) 0.70f else 0.38f), tileShape),
            contentAlignment = Alignment.Center,
        ) {
            AppIcons.Icon(icon, description, tint = if (theme.dark) Color.White else theme.ink, size = glyph)
        }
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
                        textAlign = androidx.compose.ui.text.style.TextAlign.Start,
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
    GlowCard(
        accent = Candy.Grape,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 22.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                name,
                style = ClearType.Title.copy(fontSize = 26.sp, fontWeight = FontWeight.Bold),
                color = theme.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            GlowTile(AppIcons.Person, Candy.Grape, size = 46.dp, glyph = 22.dp)
        }
        FadingHairline()
        Box(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(theme.wellTop, theme.wellBottom)))
                .padding(horizontal = 20.dp, vertical = 13.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    subtitle,
                    style = ClearType.Caption.copy(fontSize = 13.sp),
                    color = theme.inkSoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                AppIcons.Icon(AppIcons.Chevron, null, tint = theme.inkSoft, size = 16.dp)
            }
        }
    }
}

/** A bold neon promo band with a pill action on the right. */
@Composable
fun SettingsPromoBanner(title: String, body: String, action: String, onClick: () -> Unit) {
    val theme = settingsColors
    GlowCard(accent = Candy.Grape, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                title,
                style = ClearType.Title.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                color = theme.ink,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            GlowTile(AppIcons.Selected, Candy.Grape, size = 44.dp, glyph = 22.dp)
        }
        FadingHairline()
        Row(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(theme.wellTop, theme.wellBottom)))
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                body,
                style = ClearType.Caption.copy(fontSize = 13.sp),
                color = theme.inkSoft,
                maxLines = 3,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f))
                    .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text(
                    action,
                    style = ClearType.Caption.copy(fontWeight = FontWeight.SemiBold),
                    color = theme.ink,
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
    GlowCard(accent = settingsColors.rimMid, modifier = modifier, contentPadding = contentPadding) {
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

/**
 * A category navigation card: title and badge over a wide pool of light, a bright beam, then the
 * caption on a quiet navy (or pale) band. Tapping it opens that category's full screen.
 */
@Composable
fun SettingsCategory(
    title: String,
    subtitle: String? = null,
    accent: Color = Candy.Grape,
    categoryIcon: Int = AppIcons.Settings,
    onClick: () -> Unit,
) {
    val theme = settingsColors
    val dark = theme.dark
    val shape = RoundedCornerShape(32.dp)
    val base = if (dark) Color(0xFF12173A) else theme.cardTop
    val top = lerpColor(base, accent, if (dark) 0.16f else 0.08f)
    val hot = lerpColor(accent, Color.White, 0.85f)
    val rim = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (dark) 0.26f else 0.90f),
            Color.White.copy(alpha = if (dark) 0.05f else 0.50f),
        ),
    )
    // The card's own light is recorded as a layer, so the ribbon's glass has something to frost and bend.
    val light = rememberLayerBackdrop()
    val combined = rememberCombinedBackdrop(LocalBackdrop.current, light)
    var seamY by remember { mutableStateOf(0) }
    val lower = if (dark) Color(0xFF0E1130) else theme.cardBottom
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .border(1.dp, rim, shape)
            .clickable(onClick = onClick),
    ) {
        Box(
            Modifier.matchParentSize().layerBackdrop(light).drawBehind {
                drawRect(lower)
                drawRect(top, size = size.copy(height = seamY.toFloat()))
                val seam = Offset(size.width * 0.54f, seamY.toFloat())
                fun pool(colors: List<Color>, radius: Float, squash: Float) =
                    scale(scaleX = 1f, scaleY = squash, pivot = seam) {
                        drawCircle(Brush.radialGradient(colors, seam, radius), radius, seam)
                    }
                pool(listOf(accent.copy(alpha = if (dark) 0.95f else 0.40f), Color.Transparent), size.width * 0.62f, 0.55f)
                pool(listOf(hot, hot.copy(alpha = 0.45f), Color.Transparent), size.width * 0.34f, 0.32f)
            },
        )
        CompositionLocalProvider(LocalBackdrop provides combined) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 108.dp)
                        .onSizeChanged { seamY = it.height }
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        title,
                        style = ClearType.Title.copy(fontSize = 25.sp, fontWeight = FontWeight.Normal),
                        color = theme.ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    GlowTile(categoryIcon, accent, size = 58.dp, glyph = 28.dp)
                }
                // The beam: a thin white-hot line that fades out at both ends.
                val beam = if (dark) hot else accent
                Box(
                    Modifier.fillMaxWidth().height(2.dp).background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, beam.copy(alpha = 0.6f), beam, beam.copy(alpha = 0.6f), Color.Transparent),
                        ),
                    ),
                )
                // The ribbon wears the app's liquid glass, so the main glass settings drive it.
                Box(
                    Modifier.fillMaxWidth()
                        .then(
                            SavelinGlass.modifierFor(
                                GlassComponent.SETTINGS_SURFACES,
                                RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp),
                            ),
                        )
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                ) {
                    Text(
                        subtitle.orEmpty(),
                        style = ClearType.Caption.copy(fontSize = 14.sp),
                        color = theme.inkSoft,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** A plain grouped card used on category detail screens, matching the reference's quiet surfaces. */
@Composable
fun SettingsPlainCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(vertical = 4.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val theme = settingsColors
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.fillMaxWidth().clip(shape)
            .background(Brush.verticalGradient(listOf(theme.cardTop, theme.cardBottom)))
            .border(1.dp, theme.hairline, shape)
            .padding(contentPadding),
        content = content,
    )
}

/** A detail-screen section title and its plain card. */
@Composable
fun SettingsDetailGroup(
    title: String,
    accent: Color,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            title,
            style = ClearType.Caption.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
            color = accent,
            modifier = Modifier.padding(start = 18.dp, bottom = 8.dp),
        )
        SettingsPlainCard { content() }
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
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.height(82.dp).fillMaxWidth()) { preview() }
        Spacer(Modifier.size(6.dp))
        Text(
            label,
            style = ClearType.Caption.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
            color = theme.ink,
            textAlign = androidx.compose.ui.text.style.TextAlign.Start,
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
