package com.pinfold.app.ui.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IosOverscrollMathTest {
    @Test
    fun rubberBandZeroAndMonotonic() {
        assertEquals(0f, rubberBand(0f, 100f, 0.55f), 0f)
        val a = rubberBand(25f, 100f, 0.55f)
        val b = rubberBand(75f, 100f, 0.55f)
        assertTrue(a > 0f && b > a)
        assertTrue(b <= 100f)
    }

    @Test
    fun rubberBandNeverReachesViewportAndIsOdd() {
        assertTrue(rubberBand(1e9f, 100f, 0.55f) <= 100f)
        assertEquals(-rubberBand(80f, 100f, 0.55f), rubberBand(-80f, 100f, 0.55f), 0f)
    }

    @Test
    fun rubberBandInitialSlopeApproachesResistance() {
        val slope = rubberBand(0.01f, 1000f, 0.55f) / 0.01f
        assertEquals(0.55f, slope, 0.01f)
    }

    @Test
    fun degenerateInputsAreSafe() {
        assertEquals(0f, rubberBand(10f, 0f, 0.55f), 0f)
        assertEquals(0f, rubberBand(10f, 100f, 0f), 0f)
        assertEquals(100f, rubberBand(Float.MAX_VALUE, 100f, 0.55f), 0f)
        assertEquals(0f, flingBounceTarget(Float.NaN, 100f, 0.28f, 0.12f), 0f)
    }

    @Test
    fun flingTargetIsCapped() {
        assertEquals(12f, flingBounceTarget(1e6f, 100f, 0.28f, 0.12f), 0f)
        assertEquals(-12f, flingBounceTarget(-1e6f, 100f, 0.28f, 0.12f), 0f)
        assertEquals(0f, flingBounceTarget(0f, 100f, 0.28f, 0.12f), 0f)
    }

    @Test
    fun v1StyleDecodesWithScrollDefaults() {
        val v1 = listOf(
            "v1", "LIQUID", "1.0", "1.0", "1.0", "1.0", "1.0", "1.0", "AUTOMATIC",
            "1.5", "1.0", "1.0", "0.0", "1.0", "1.0", "1.0", "0", "NORMAL", "MAGNIFY",
            "true", "LIGHT", "false", "false", "false",
        ).joinToString("|")
        val decoded = ComponentGlassStyle.decode(v1)
        assertNotNull(decoded)
        assertEquals("IOS", decoded!!.bounceStyle)
        assertEquals(0.55f, decoded.bounceStrength, 0f)
        assertEquals(0.25f, decoded.bounceMaxFraction, 0f)
        assertTrue(decoded.bounceOnFling)
    }

    @Test
    fun v2RoundTripPreservesScrollValues() {
        val style = ComponentGlassStyle(bounceStyle = "BOUNCY", bounceStrength = 0.7f, bounceMaxFraction = 0.3f, iosMomentum = true)
        val decoded = ComponentGlassStyle.decode(style.encode())!!
        assertEquals(style, decoded)
    }

    @Test
    fun scrollConfigRespectsReduceMotionAndPowerSave() {
        val style = ComponentGlassStyle()
        val normal = scrollConfigFromStyle(style, false, false)
        assertTrue(normal.enabled && normal.bounceOnFling)
        val reduced = scrollConfigFromStyle(style, true, false)
        assertFalse(reduced.bounceOnFling)
        assertTrue(reduced.reduceMotion)
        val saver = scrollConfigFromStyle(style, false, true)
        assertTrue(saver.maxFraction < normal.maxFraction)
        assertTrue(saver.powerSave)
    }
}
