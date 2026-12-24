package com.pinfold.app.ui.settings

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pinfold.app.ui.components.AppIcons
import com.pinfold.app.ui.components.GlassDropdown
import com.pinfold.app.ui.glass.GlassPillButton
import com.pinfold.app.ui.glass.GlassSettings
import com.pinfold.app.ui.glass.GlassSheet
import com.pinfold.app.ui.glass.GlassStyle
import com.pinfold.app.ui.glass.InteractionSettings
import com.pinfold.app.ui.glass.LocalBackdrop
import com.pinfold.app.ui.glass.LocalTouchHold
import com.pinfold.app.ui.glass.MotionSettings
import com.pinfold.app.ui.glass.MotionStyle
import com.pinfold.app.ui.glass.SpringMotion
import com.pinfold.app.ui.glass.TouchHoldStyle
import com.pinfold.app.ui.glass.glass
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.pinfold.app.ui.glass.theme.Candy
import com.pinfold.app.ui.glass.theme.clear
import com.pinfold.app.ui.home.HomeViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The luminance the preview reports: the bright pattern behind the panel. */
private const val PreviewLuminance = 0.62f

@Composable
fun GlassMotionScreen(viewModel: HomeViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()

    // Glass and adaptive luminance are a draft: they change the preview only until Apply.
    val appliedGlass = GlassSettings.style
    val appliedAdaptive = settings.adaptiveLuminance
    var draftGlass by remember { mutableStateOf(appliedGlass) }
    var draftAdaptive by remember { mutableStateOf(appliedAdaptive) }
    var draftHoldEnabled by remember { mutableStateOf(settings.touchHoldEffect) }
    var draftHoldDelayMs by remember { mutableIntStateOf(settings.holdDelayMs) }
    var draftHoldEffect by remember { mutableStateOf(settings.holdEffect) }
    var glassFine by remember { mutableStateOf(false) }
    var motionFine by remember { mutableStateOf(false) }
    var leavePrompt by remember { mutableStateOf(false) }
    var resetPrompt by remember { mutableStateOf(false) }
    var appliedPulse by remember { mutableIntStateOf(0) }
    var showApplied by remember { mutableStateOf(false) }

    val appliedHold = TouchHoldStyle(settings.touchHoldEffect, settings.holdDelayMs, settings.holdEffect)
    val draftHold = TouchHoldStyle(draftHoldEnabled, draftHoldDelayMs, draftHoldEffect)
    val dirty = draftGlass != appliedGlass || draftAdaptive != appliedAdaptive || draftHold != appliedHold

    val applyDraft: () -> Unit = {
        if (draftGlass != appliedGlass) GlassSettings.update(context, draftGlass)
        if (draftAdaptive != appliedAdaptive) viewModel.setSetting("adaptiveLuminance", draftAdaptive)
        if (draftHold.enabled != appliedHold.enabled) viewModel.setSetting("touchHoldEffect", draftHold.enabled)
        if (draftHold.delayMs != appliedHold.delayMs) viewModel.setSetting("holdDelayMs", draftHold.delayMs)
        if (draftHold.effect != appliedHold.effect) viewModel.setSetting("holdEffect", draftHold.effect)
        appliedPulse++
    }

    val resetAll: () -> Unit = {
        draftGlass = GlassStyle.Default
        draftAdaptive = true
        GlassSettings.update(context, GlassStyle.Default)
        MotionSettings.update(context, MotionStyle.Default)
        viewModel.setSetting("adaptiveLuminance", true)
        viewModel.setSetting("touchHoldEffect", true)
        viewModel.setSetting("holdDelayMs", 350)
        viewModel.setSetting("holdEffect", "MAGNIFY")
        draftHoldEnabled = true
        draftHoldDelayMs = 350
        draftHoldEffect = "MAGNIFY"
        InteractionSettings.setEnabled(context, true)
        InteractionSettings.setPreset(context, InteractionSettings.Preset.SNAPPY)
        appliedPulse++
    }

    LaunchedEffect(appliedPulse) {
        if (appliedPulse > 0) {
            showApplied = true
            delay(1600)
            showApplied = false
        }
    }

    val requestLeave: () -> Unit = {
        if (dirty) leavePrompt = true else viewModel.closeSettingsPage()
    }
    BackHandler(enabled = dirty) { leavePrompt = true }

    val motion = MotionSettings.style
    val materialName = GlassStyle.Named.firstOrNull { it.second == draftGlass }?.first ?: "Custom"
    val materialOptions = GlassStyle.Named.map { it.first }.let { if (it.contains(materialName)) it else it + materialName }
    val motionName = motion.label
    val motionOptions = MotionStyle.Presets.map { it.label }.let { if (it.contains(motionName)) it else it + motionName }

    SettingsScaffold("Liquid glass & motion", onBack = requestLeave) {
        SettingsSection("GLASS MATERIAL") {
            SettingsCard(contentPadding = PaddingValues(vertical = 8.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassLivePreview(
                        glass = draftGlass,
                        adaptive = draftAdaptive,
                        touchHold = draftHold,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    GlassDropdown(
                        label = "Material",
                        options = materialOptions,
                        selected = materialName,
                        onSelect = { name ->
                            GlassStyle.Named.firstOrNull { it.first == name }?.second?.let { draftGlass = it }
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    )
                    ExpandableRow(
                        title = "Fine tune glass",
                        icon = AppIcons.Filter,
                        expanded = glassFine,
                        onToggle = { glassFine = !glassFine },
                    )
                    if (glassFine) {
                        FineSlider("Intensity", draftGlass.tint, 0f..3f) { draftGlass = draftGlass.copy(tint = it) }
                        FineSlider("Blur", draftGlass.blur, 0f..4f) { draftGlass = draftGlass.copy(blur = it) }
                        FineSlider("Refraction", draftGlass.refractionAmount, 0f..3f) {
                            draftGlass = draftGlass.copy(refractionHeight = it, refractionAmount = it)
                        }
                        FineSlider("Saturation", draftGlass.saturation, 0f..3f) { draftGlass = draftGlass.copy(saturation = it) }
                        FineSlider("Rim light", draftGlass.highlight, 0f..2f) { draftGlass = draftGlass.copy(highlight = it) }
                    }
                    SettingsRow(
                        icon = AppIcons.Appearance,
                        tileColor = Candy.Lemon,
                        title = "Adaptive luminance",
                        subtitle = "Glass adapts to what is behind it",
                        trailing = {
                            GlassSwitch(checked = draftAdaptive, onChange = { draftAdaptive = it })
                        },
                    )
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        GlassPillButton(
                            onClick = { if (dirty) applyDraft() },
                            enabled = dirty,
                            modifier = Modifier.fillMaxWidth(),
                            height = 46.dp,
                        ) {
                            if (showApplied) AppIcons.Icon(AppIcons.Selected, null, tint = clear.onGlass, size = 16.dp)
                            Text(
                                if (showApplied) "Applied" else "Apply",
                                style = MaterialTheme.typography.titleSmall,
                                color = clear.onGlass,
                            )
                        }
                    }
                }
            }
        }

        SettingsSection("BUTTON MOTION") {
            SettingsCard(contentPadding = PaddingValues(vertical = 8.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassDropdown(
                        label = "Button motion",
                        options = motionOptions,
                        selected = motionName,
                        onSelect = { name ->
                            MotionStyle.Presets.firstOrNull { it.label == name }?.let { MotionSettings.update(context, it) }
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    )
                    MotionLivePreview(
                        glass = draftGlass,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    ExpandableRow(
                        title = "Fine tune glass spring",
                        icon = AppIcons.Motion,
                        expanded = motionFine,
                        onToggle = { motionFine = !motionFine },
                    )
                    if (motionFine) {
                        FineSlider("Bounce", motion.bounce, 0f..1f) { MotionSettings.update(context, motion.copy(bounce = it)) }
                        FineSlider("Speed", motion.speed, 0.4f..2.5f) { MotionSettings.update(context, motion.copy(speed = it)) }
                        FineSlider("Press", motion.press, 0f..2f) { MotionSettings.update(context, motion.copy(press = it)) }
                        FineSlider("Wobble", motion.wobble, 0f..3f) { MotionSettings.update(context, motion.copy(wobble = it)) }
                        FineSlider("Stretch", motion.stretch, 0f..2f) { MotionSettings.update(context, motion.copy(stretch = it)) }
                        FineSlider("Bloom", motion.bloom, 0f..2f) { MotionSettings.update(context, motion.copy(bloom = it)) }
                    }
                }
            }
        }

        SettingsSection("TOUCH AND HOLD") {
            SettingsCard(contentPadding = PaddingValues(vertical = 8.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingsRow(
                        icon = AppIcons.Haptics,
                        tileColor = Candy.Mint,
                        title = "Touch and hold effect",
                        subtitle = "Swell the glass while a finger rests on it",
                        trailing = {
                            GlassSwitch(
                                checked = draftHoldEnabled,
                                onChange = { draftHoldEnabled = it },
                            )
                        },
                    )
                    if (draftHoldEnabled) {
                        GlassDropdown(
                            label = "Hold effect",
                            options = TouchHoldStyle.EffectOptions,
                            selected = draftHoldEffect,
                            onSelect = { draftHoldEffect = it },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        )
                        FineSlider("Hold delay", draftHoldDelayMs.toFloat(), 100f..1000f) {
                            draftHoldDelayMs = it.toInt()
                        }
                        Text(
                            "Hold the glass in the live preview to feel the effect. ${draftHoldDelayMs} ms delay.",
                            modifier = Modifier.padding(start = 50.dp, end = 16.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = clear.onGlassSoft,
                        )
                    }
                }
            }
        }

        SettingsSection("ACTION DELAY") {
            SettingsCard(contentPadding = PaddingValues(vertical = 8.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingsRow(
                        icon = AppIcons.Haptics,
                        tileColor = Candy.Mint,
                        title = "Show effect before action",
                        subtitle = "Wait a beat so the press is visible",
                        trailing = {
                            GlassSwitch(
                                checked = InteractionSettings.enabled,
                                onChange = { InteractionSettings.setEnabled(context, it) },
                            )
                        },
                    )
                    GlassDropdown(
                        label = "Delay preset",
                        options = InteractionSettings.Preset.entries.map { it.label },
                        selected = InteractionSettings.preset.label,
                        onSelect = { name ->
                            InteractionSettings.Preset.entries.firstOrNull { it.label == name }?.let {
                                InteractionSettings.setPreset(context, it)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        enabled = InteractionSettings.enabled,
                    )
                    if (InteractionSettings.enabled) {
                        Text(
                            "${InteractionSettings.delayMillis} ms before the action runs",
                            modifier = Modifier.padding(start = 50.dp, end = 16.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = clear.onGlassSoft,
                        )
                    }
                }
            }
        }

        SettingsCard {
            SettingsRow(
                icon = AppIcons.Undo,
                tileColor = Candy.Tomato,
                title = "Reset to defaults",
                onClick = { resetPrompt = true },
            )
        }
    }

    if (leavePrompt) {
        GlassSheet(
            onDismiss = { leavePrompt = false },
            title = "Apply your changes?",
            subtitle = "Your glass changes are only in the preview.",
            confirm = "Apply",
            onConfirm = {
                leavePrompt = false
                applyDraft()
                viewModel.closeSettingsPage()
            },
            dismiss = "Discard",
            onDismissButton = {
                leavePrompt = false
                viewModel.closeSettingsPage()
            },
        ) {
            Text(
                "Apply saves the glass material and adaptive luminance, then closes this screen. Discard leaves your applied settings untouched.",
                style = MaterialTheme.typography.bodyMedium,
                color = clear.onGlassSoft,
            )
        }
    }

    if (resetPrompt) {
        GlassSheet(
            onDismiss = { resetPrompt = false },
            title = "Reset to defaults?",
            subtitle = "Glass, motion and action delay return to their defaults.",
            confirm = "Reset",
            onConfirm = {
                resetPrompt = false
                resetAll()
            },
            dismiss = "Cancel",
            onDismissButton = { resetPrompt = false },
        ) {
            Text(
                "This applies and saves the Liquid material, iOS button motion, adaptive luminance, touch and hold effects, and the Snappy action delay.",
                style = MaterialTheme.typography.bodyMedium,
                color = clear.onGlassSoft,
            )
        }
    }
}

/** The whole glass recipe over a busy, colourful pattern: the same renderer the app uses. */
@Composable
private fun GlassLivePreview(
    glass: GlassStyle,
    adaptive: Boolean,
    touchHold: TouchHoldStyle,
    modifier: Modifier = Modifier,
) {
    val panelShape = RoundedCornerShape(24.dp)
    val ink = Color.White
    // The preview must refract its own pattern, never the app behind the settings card: capture the
    // patterned layer locally and hand that backdrop to the glass children.
    val below = LocalBackdrop.current
    val layer = rememberLayerBackdrop()
    val combined = rememberCombinedBackdrop(below, layer)
    Box(
        modifier.fillMaxWidth().height(232.dp).clip(RoundedCornerShape(22.dp)),
    ) {
        Box(Modifier.matchParentSize().layerBackdrop(layer)) {
            Box(
                Modifier.matchParentSize()
                    .background(Brush.linearGradient(listOf(Candy.Bubblegum, Candy.Sky, Candy.Mint, Candy.Lemon))),
            )
            Canvas(Modifier.matchParentSize()) {
                drawCircle(Candy.Lemon.copy(alpha = 0.85f), size.minDimension * 0.36f, Offset(size.width * 0.16f, size.height * 0.18f))
                drawCircle(Candy.Sky.copy(alpha = 0.70f), size.minDimension * 0.30f, Offset(size.width * 0.86f, size.height * 0.26f))
                drawCircle(Candy.Bubblegum.copy(alpha = 0.80f), size.minDimension * 0.30f, Offset(size.width * 0.22f, size.height * 0.88f))
                drawCircle(Candy.Mint.copy(alpha = 0.80f), size.minDimension * 0.32f, Offset(size.width * 0.82f, size.height * 0.86f))
                val stripe = 9.dp.toPx()
                var x = -size.height
                while (x < size.width) {
                    drawLine(
                        Color.White.copy(alpha = 0.16f),
                        Offset(x, 0f),
                        Offset(x + size.height, size.height),
                        strokeWidth = stripe,
                    )
                    x += stripe * 3
                }
            }
            Text(
                "Sonil",
                Modifier.align(Alignment.TopStart).padding(16.dp),
                style = MaterialTheme.typography.headlineMedium,
                color = ink.copy(alpha = 0.92f),
            )
        }
        CompositionLocalProvider(LocalBackdrop provides combined, LocalTouchHold provides touchHold) {
            Column(
                Modifier.align(Alignment.Center)
                    .padding(horizontal = 26.dp, vertical = 30.dp)
                    .fillMaxWidth()
                    .glass(
                        shape = panelShape,
                        wash = clear.glass,
                        blur = 8.dp,
                        lensHeight = 16.dp,
                        lensAmount = 24.dp,
                        styleOverride = glass,
                        luminanceValue = if (adaptive) PreviewLuminance else null,
                    )
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text("Glass preview", style = MaterialTheme.typography.titleMedium, color = ink)
                Text("A real surface, updated as you tune.", style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.82f))
            }
            GlassPillButton(
                onClick = {},
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
                height = 44.dp,
                styleOverride = glass,
            ) {
                Text("Touch and hold the glass", style = MaterialTheme.typography.labelLarge, color = ink)
            }
        }
        previewFallbackLabel(glass)?.let { label ->
            Text(
                label,
                Modifier.align(Alignment.TopEnd).padding(12.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
        }
    }
}
/** What this device cannot draw, said plainly instead of silently dropping the effect. */
private fun previewFallbackLabel(style: GlassStyle): String? {
    val wantsLens = (style.refractionHeight > 0f && style.refractionAmount > 0f) ||
        style.depthEffect || style.chromaticAberration
    return when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S && style.blur > 0f ->
            "Blur needs Android 12 — showing tint only"
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && wantsLens ->
            "Refraction needs Android 13 — showing blur and tint"
        else -> null
    }
}

/**
 * One always-live glass card showing the selected button spring: it swells under an imagined finger,
 * springs back, and jiggles on release. It restarts when the motion is changed, so edits show at once.
 */
@Composable
private fun MotionLivePreview(
    glass: GlassStyle,
    modifier: Modifier = Modifier,
) {
    val motion = MotionSettings.style
    val reduceMotion = MotionSettings.reduceMotion
    val press = remember { Animatable(0f, 0.001f) }
    val wobble = remember { Animatable(0f, 0.001f) }
    val wobbleKick = 34f * motion.wobble.coerceIn(0f, 2.5f)

    LaunchedEffect(motion, reduceMotion) {
        press.snapTo(0f)
        wobble.snapTo(0f)
        if (reduceMotion) return@LaunchedEffect
        while (true) {
            press.animateTo(1f, SpringMotion.pressIn())
            delay(220)
            launch {
                wobble.animateTo(0f, SpringMotion.wobble(), initialVelocity = wobbleKick)
            }
            press.animateTo(0f, SpringMotion.pressOut())
            delay(1000)
        }
    }

    val ink = Color.White
    // Like the material card, the preview refracts its own pattern rather than the settings behind it.
    val below = LocalBackdrop.current
    val layer = rememberLayerBackdrop()
    val combined = rememberCombinedBackdrop(below, layer)
    Box(
        modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(22.dp)),
    ) {
        Box(Modifier.matchParentSize().layerBackdrop(layer)) {
            Box(
                Modifier.matchParentSize()
                    .background(Brush.linearGradient(listOf(Candy.Bubblegum, Candy.Sky, Candy.Mint, Candy.Lemon))),
            )
            Canvas(Modifier.matchParentSize()) {
                drawCircle(Candy.Lemon.copy(alpha = 0.85f), size.minDimension * 0.36f, Offset(size.width * 0.16f, size.height * 0.18f))
                drawCircle(Candy.Sky.copy(alpha = 0.70f), size.minDimension * 0.30f, Offset(size.width * 0.86f, size.height * 0.26f))
                drawCircle(Candy.Bubblegum.copy(alpha = 0.80f), size.minDimension * 0.30f, Offset(size.width * 0.22f, size.height * 0.88f))
                drawCircle(Candy.Mint.copy(alpha = 0.80f), size.minDimension * 0.32f, Offset(size.width * 0.82f, size.height * 0.86f))
                val stripe = 9.dp.toPx()
                var x = -size.height
                while (x < size.width) {
                    drawLine(
                        Color.White.copy(alpha = 0.16f),
                        Offset(x, 0f),
                        Offset(x + size.height, size.height),
                        strokeWidth = stripe,
                    )
                    x += stripe * 3
                }
            }
        }
        CompositionLocalProvider(LocalBackdrop provides combined) {
            Text(
                "Live button motion",
                Modifier.align(Alignment.TopStart).padding(16.dp),
                style = MaterialTheme.typography.titleMedium,
                color = ink.copy(alpha = 0.92f),
            )
            Box(
                Modifier.align(Alignment.Center)
                    .graphicsLayer {
                        if (size.width > 0f && size.height > 0f) {
                            val scale = 1f + (4f.dp.toPx() * motion.press.coerceIn(0f, 2.5f) * press.value) / size.height
                            val wobbleX = wobble.value * (2.5f.dp.toPx() / size.width).coerceAtMost(0.045f)
                            val wobbleY = wobble.value * (2.5f.dp.toPx() / size.height).coerceAtMost(0.045f)
                            scaleX = scale + wobbleX
                            scaleY = scale - wobbleY
                        }
                    },
            ) {
                GlassPillButton(
                    onClick = {},
                    height = 48.dp,
                    styleOverride = glass,
                ) {
                    Text("Press and release", style = MaterialTheme.typography.labelLarge, color = ink)
                }
            }
        }
    }
}