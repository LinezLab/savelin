package com.pinfold.app.ui.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionDampingTest {
    @Test
    fun higherBounceMeansLowerDamping() {
        val calm = MotionSettings.dampingFor(0.66f, 0.2f)
        val ios = MotionSettings.dampingFor(0.66f, MotionStyle.Ios.bounce)
        val bouncy = MotionSettings.dampingFor(0.66f, MotionStyle.Bouncy.bounce)
        assertTrue(calm > ios)
        assertTrue(ios > bouncy)
    }

    @Test
    fun iosPresetProducesRealOvershoot() {
        // Press, layout and menu designs must all resolve below ~0.8 damping so they visibly spring.
        val press = MotionSettings.dampingFor(0.66f, MotionStyle.Ios.bounce)
        val layout = MotionSettings.dampingFor(0.8f, MotionStyle.Ios.bounce)
        val menu = MotionSettings.dampingFor(0.7f, MotionStyle.Ios.bounce)
        assertTrue("press=$press", press < 0.65f)
        assertTrue("layout=$layout", layout < 0.8f)
        assertTrue("menu=$menu", menu < 0.72f)
    }

    @Test
    fun dampingStaysWithinSafetyClamp() {
        assertEquals(0.98f, MotionSettings.dampingFor(2f, 0f), 0f)
        assertEquals(0.12f, MotionSettings.dampingFor(0.01f, 1f), 0f)
    }

    @Test
    fun normalStyleIsDesignExactly() {
        assertEquals(0.66f, MotionSettings.dampingFor(0.66f, MotionStyle.Normal.bounce), 0.001f)
    }
}
