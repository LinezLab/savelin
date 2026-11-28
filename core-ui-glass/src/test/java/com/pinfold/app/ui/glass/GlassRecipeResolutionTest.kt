package com.pinfold.app.ui.glass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassRecipeResolutionTest {

    @After
    fun restoreComponentModes() {
        GlassComponent.entries.forEach { ComponentGlass.seedForTest(it, ComponentStyleMode.GLOBAL) }
    }

    @Test
    fun toastRecipePreservesTheExactLegacyNumbers() {
        val live = resolveGlassRecipe(
            preset = GlassStyle.Default,
            component = GlassComponent.SNACKBARS_TOOLTIPS,
            shape = Capsule,
            engine = GlassEngine.FULL_33,
            reading = Reading.RECORDER,
        )
        assertSame(Capsule, live.shape)
        assertEquals(SurfaceKind.LENS_GLASS, live.kind)
        assertEquals(GlassEngine.FULL_33, live.engine)
        assertSame(Reading.RECORDER, live.reading)
        assertEquals(GlassRecipeNumbers.ToastBlur, live.blur)
        assertEquals(GlassRecipeNumbers.ToastRefractionHeight, live.refractionHeight)
        assertEquals(GlassRecipeNumbers.ToastRefractionAmount, live.refractionAmount)
        assertEquals(12.dp, live.blur)
        assertEquals(12.dp, live.refractionHeight)
        assertEquals(24.dp, live.refractionAmount)
        assertNull(live.luminanceValue)
        assertTrue(!live.pressBoost)
        assertNotNull(live.highlight)
        assertEquals(1.5f, live.saturation, 0f)
        assertEquals(1f, live.tint, 0f)

        val fixed = resolveGlassRecipe(
            preset = GlassStyle.Default,
            component = GlassComponent.SNACKBARS_TOOLTIPS,
            shape = Capsule,
            engine = GlassEngine.FULL_33,
            reading = Reading.FIXED_TOAST,
            luminanceValue = 0.86f,
            ink = InkOnLight,
        )
        assertEquals(12.dp, fixed.blur)
        assertEquals(12.dp, fixed.refractionHeight)
        assertEquals(24.dp, fixed.refractionAmount)
        assertEquals(0.86f, fixed.luminanceValue ?: 0f, 0f)
        assertEquals(InkOnLight, fixed.ink)

        assertEquals(8f, GlassRecipeNumbers.RecorderDownsample, 0f)
        assertEquals(6, GlassRecipeNumbers.RecorderSamples)
        assertEquals(220L, GlassRecipeNumbers.RecorderIntervalMs)
        assertEquals(0.44f, GlassRecipeNumbers.RecorderDarkHysteresis, 0f)
        assertEquals(0.56f, GlassRecipeNumbers.RecorderLightHysteresis, 0f)
        assertEquals(80f, GlassRecipeNumbers.ToastDismissPx, 0f)
        assertEquals(24f, GlassRecipeNumbers.ToastEnterTranslationDp, 0f)
    }

    @Test
    fun everyNamedPresetScalesTheRecipe() {
        GlassStyle.Named.forEach { (_, preset) ->
            val recipe = resolveGlassRecipe(
                preset = preset,
                component = GlassComponent.SNACKBARS_TOOLTIPS,
                shape = Capsule,
                engine = GlassEngine.FULL_33,
                reading = Reading.FIXED_TOAST,
                luminanceValue = 0.86f,
            )
            assertEquals(12.dp * preset.blur, recipe.blur)
            assertEquals(12.dp * preset.refractionHeight, recipe.refractionHeight)
            assertEquals(24.dp * preset.refractionAmount, recipe.refractionAmount)
            assertEquals(preset.saturation, recipe.saturation, 0f)
            assertEquals(preset.tint, recipe.tint, 0f)
            assertEquals(luminanceBrightness(0.86f, preset.brightness), recipe.brightness, 0f)
            assertEquals(luminanceContrast(0.86f), recipe.contrast, 0f)
            assertEquals(preset.depthEffect, recipe.depthEffect)
            assertEquals(preset.chromaticAberration, recipe.chromaticAberration)
            if (preset == GlassStyle.Solid) {
                assertEquals(SurfaceKind.OPAQUE_NEUTRAL, recipe.kind)
                assertEquals(GlassEngine.OPAQUE, recipe.engine)
                assertNull(recipe.highlight)
            } else {
                assertEquals(SurfaceKind.LENS_GLASS, recipe.kind)
                assertNotNull(recipe.highlight)
            }
        }
    }

    @Test
    fun globalCustomAndMatchButtonsResolveThroughComponentGlass() {
        GlassComponent.entries.forEach { ComponentGlass.seedForTest(it, ComponentStyleMode.GLOBAL) }
        val global = ComponentGlass.resolve(GlassComponent.BUTTONS)
        assertEquals(GlassSettings.style.blur, global.blur, 0f)
        assertEquals("Main theme", ComponentGlass.source(GlassComponent.BUTTONS))

        val custom = ComponentGlassStyle(blur = 2f, refractionHeight = 1.7f, tintOpacity = 0.5f)
        ComponentGlass.seedForTest(GlassComponent.CHIPS, ComponentStyleMode.CUSTOM, custom)
        assertEquals("Custom values", ComponentGlass.source(GlassComponent.CHIPS))
        assertEquals(2f, ComponentGlass.resolve(GlassComponent.CHIPS).blur, 0f)
        assertTrue(ComponentGlass.resolve(GlassComponent.CHIPS).photoThrough)
        val customRecipe = resolveGlassRecipe(
            preset = GlassSettings.style,
            component = GlassComponent.CHIPS,
            shape = Capsule,
            engine = GlassEngine.FULL_33,
            reading = Reading.THEME,
            componentStyle = ComponentGlass.resolve(GlassComponent.CHIPS),
            wash = Color.White,
            chipEffect = "FULL",
        )
        assertEquals(16.dp, customRecipe.blur)
        assertEquals(0.5f, customRecipe.tint, 0f)

        ComponentGlass.seedForTest(GlassComponent.POPUPS, ComponentStyleMode.MATCH_BUTTONS)
        assertEquals("Match buttons", ComponentGlass.source(GlassComponent.POPUPS))
        assertEquals(global.blur, ComponentGlass.resolve(GlassComponent.POPUPS).blur, 0f)

        val override = ComponentGlassStyle(blur = 3f)
        assertSame(override, ComponentGlass.resolve(GlassComponent.NAVIGATION, override))
    }

    @Test
    fun chipEffectLightIsTintRimOnlyAndFullIsLensGlass() {
        assertEquals("LIGHT", ComponentGlass.resolve(GlassComponent.CHIPS).chipEffect)
        val light = resolveGlassRecipe(
            preset = GlassStyle.Default,
            component = GlassComponent.CHIPS,
            shape = Capsule,
            engine = GlassEngine.FULL_33,
            reading = Reading.THEME,
            chipEffect = "LIGHT",
        )
        assertEquals(SurfaceKind.TINT_RIM_ONLY, light.kind)
        assertEquals(0.dp, light.blur)
        assertEquals(0.dp, light.refractionAmount)

        val full = resolveGlassRecipe(
            preset = GlassStyle.Default,
            component = GlassComponent.CHIPS,
            shape = Capsule,
            engine = GlassEngine.FULL_33,
            reading = Reading.THEME,
            chipEffect = "FULL",
        )
        assertEquals(SurfaceKind.LENS_GLASS, full.kind)
        assertEquals(8.dp, full.blur)
        assertEquals(24.dp, full.refractionAmount)
    }

    @Test
    fun capabilityLadderIsExplicit() {
        val args = { engine: GlassEngine ->
            resolveGlassRecipe(
                preset = GlassStyle.Default,
                component = GlassComponent.BUTTONS,
                shape = Capsule,
                engine = engine,
                reading = Reading.THEME,
            )
        }
        val full = args(GlassEngine.FULL_33)
        assertEquals(SurfaceKind.LENS_GLASS, full.kind)
        assertEquals(16.dp, full.refractionHeight)
        assertEquals(24.dp, full.refractionAmount)

        val blur = args(GlassEngine.BLUR_31)
        assertEquals(SurfaceKind.LENS_GLASS, blur.kind)
        assertEquals(8.dp, blur.blur)
        assertEquals(0.dp, blur.refractionHeight)
        assertEquals(0.dp, blur.refractionAmount)
        assertNotNull(blur.highlight)

        val flat = args(GlassEngine.FLAT_29)
        assertEquals(SurfaceKind.TINT_RIM_ONLY, flat.kind)
        assertEquals(0.dp, flat.blur)
        assertNotNull(flat.highlight)

        val opaque = args(GlassEngine.OPAQUE)
        assertEquals(SurfaceKind.OPAQUE_NEUTRAL, opaque.kind)
        assertNull(opaque.highlight)

        assertEquals(GlassEngine.FULL_33, glassEngineFor(33))
        assertEquals(GlassEngine.BLUR_31, glassEngineFor(31))
        assertEquals(GlassEngine.FLAT_29, glassEngineFor(29))
        assertEquals(GlassEngine.OPAQUE, glassEngineFor(33, opaque = true))
        assertEquals(GlassEngine.OPAQUE, glassEngineFor(33, solid = true))
    }

    @Test
    fun engineNamesAndReasonsAreExplicit() {
        assertEquals("Full glass", GlassEngine.FULL_33.label)
        assertEquals("Blur and tint", GlassEngine.BLUR_31.label)
        assertEquals("Tint and rim", GlassEngine.FLAT_29.label)
        assertEquals("Neutral opaque", GlassEngine.OPAQUE.label)
        assertTrue(glassEngineReason(GlassEngine.FULL_33, false, false, false, 34).startsWith("Android 34:"))
        assertTrue(glassEngineReason(GlassEngine.BLUR_31, false, false, false, 32).contains("no lens"))
        assertTrue(glassEngineReason(GlassEngine.FLAT_29, false, false, false, 30).contains("rim only"))
        assertTrue(glassEngineReason(GlassEngine.OPAQUE, false, false, true, 34).startsWith("Solid preset"))
        assertTrue(glassEngineReason(GlassEngine.OPAQUE, false, true, false, 34).startsWith("Reduce transparency"))
        assertTrue(glassEngineReason(GlassEngine.OPAQUE, true, false, false, 34).startsWith("Battery Saver"))
    }

    @Test
    fun solidAndPowerSaveForceOpaque() {
        val solid = resolveGlassRecipe(
            preset = GlassStyle.Solid,
            component = GlassComponent.BUTTONS,
            shape = Capsule,
            engine = GlassEngine.FULL_33,
            reading = Reading.THEME,
        )
        assertEquals(GlassEngine.OPAQUE, solid.engine)
        assertEquals(SurfaceKind.OPAQUE_NEUTRAL, solid.kind)
        assertNull(solid.highlight)

        val reduced = resolveGlassRecipe(
            preset = GlassStyle.Default,
            component = GlassComponent.BUTTONS,
            shape = Capsule,
            engine = GlassEngine.FULL_33,
            reading = Reading.THEME,
            opaque = true,
        )
        assertEquals(GlassEngine.OPAQUE, reduced.engine)
        assertEquals(SurfaceKind.OPAQUE_NEUTRAL, reduced.kind)
        assertEquals(0.dp, reduced.blur)
        assertEquals(0.dp, reduced.refractionHeight)
        assertNull(reduced.highlight)
    }
}
