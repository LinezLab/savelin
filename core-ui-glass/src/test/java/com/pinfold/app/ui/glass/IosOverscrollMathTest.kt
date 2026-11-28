package com.pinfold.app.ui.glass

import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class IosOverscrollMathTest {

    @Before
    fun resetFactory() {
        IosOverscrollFactory.update(IosOverscrollConfig())
    }

    @Test
    fun zeroInputIsZero() {
        assertEquals(0f, rubberBand(0f, 100f, 0.55f), 0f)
        assertEquals(0f, rubberBand(-0f, 100f, 0.55f), 0f)
    }

    @Test
    fun rubberBandIsMonotonicAndNeverExceedsCap() {
        val small = rubberBand(20f, 100f, 0.55f)
        val medium = rubberBand(100f, 100f, 0.55f)
        val large = rubberBand(1000f, 100f, 0.55f)
        assertTrue(small > 0f)
        assertTrue(medium > small)
        assertTrue(large > medium)
        assertTrue(large <= 100f)
        assertTrue(rubberBand(1e9f, 100f, 0.55f) <= 100f)
    }

    @Test
    fun rubberBandIsOdd() {
        val positive = rubberBand(80f, 100f, 0.55f)
        val negative = rubberBand(-80f, 100f, 0.55f)
        assertEquals(-positive, negative, 0f)
    }

    @Test
    fun degenerateInputsAreGuarded() {
        assertEquals(0f, rubberBand(10f, 0f, 0.55f), 0f)
        assertEquals(0f, rubberBand(10f, -100f, 0.55f), 0f)
        assertEquals(0f, rubberBand(10f, 100f, 0f), 0f)
        assertEquals(0f, rubberBand(10f, 100f, -0.55f), 0f)
        assertEquals(0f, rubberBand(Float.NaN, 100f, 0.55f), 0f)
        assertEquals(0f, rubberBand(Float.POSITIVE_INFINITY, 100f, 0.55f), 0f)
        assertEquals(0f, rubberBand(10f, Float.NaN, 0.55f), 0f)
    }

    @Test
    fun flingTargetIsCappedAtConfiguredFraction() {
        assertEquals(12f, flingBounceTarget(1e7f, 100f, 0.28f, 0.12f), 0.01f)
        assertEquals(-12f, flingBounceTarget(-1e7f, 100f, 0.28f, 0.12f), 0.01f)
        assertEquals(0f, flingBounceTarget(1000f, 0f), 0f)
        assertEquals(0f, flingBounceTarget(Float.NaN, 100f), 0f)
        assertEquals(0f, flingBounceTarget(Float.POSITIVE_INFINITY, 100f), 0f)
    }

    @Test
    fun configDefaultsMatchTheSpec() {
        val c = IosOverscrollConfig()
        assertTrue(c.enabled)
        assertEquals(0.55f, c.coefficient, 0f)
        assertEquals(0.25f, c.maxFraction, 0f)
        assertEquals(0.28f, c.flingShare, 0f)
        assertEquals(0.12f, c.flingCapFraction, 0f)
        assertEquals(false, c.reduceMotion)
    }

    @Test
    fun reverseDragReleasesTensionBeforeContentMoves() {
        IosOverscrollFactory.update(
            IosOverscrollConfig(coefficient = 0.55f, maxFraction = 0.25f),
        )
        val effect = IosOverscrollEffect(IosOverscrollFactory, initialViewportPx = 1000f)
        val scope = FakeScrollScope(0f)

        val first = effect.applyToScroll(Offset(0f, 100f), NestedScrollSource.UserInput, scope::consume)
        assertEquals(100f, first.y, 0f)
        assertEquals(100f, scope.lastRequest, 0f)
        assertEquals(1, scope.calls)

        val second = effect.applyToScroll(Offset(0f, -40f), NestedScrollSource.UserInput, scope::consume)
        assertEquals(-40f, second.y, 0f)
        assertEquals(0f, scope.lastRequest, 0f)
        assertEquals(2, scope.calls)

        scope.max = Float.MAX_VALUE
        val third = effect.applyToScroll(Offset(0f, -80f), NestedScrollSource.UserInput, scope::consume)
        assertEquals(-80f, third.y, 0f)
        assertEquals(-20f, scope.lastRequest, 0f)
        assertEquals(3, scope.calls)
    }

    @Test
    fun performScrollIsCalledExactlyOncePerScroll() {
        IosOverscrollFactory.update(IosOverscrollConfig())
        val effect = IosOverscrollEffect(IosOverscrollFactory, initialViewportPx = 800f)
        val scope = FakeScrollScope(Float.MAX_VALUE)
        effect.applyToScroll(Offset(0f, 30f), NestedScrollSource.UserInput, scope::consume)
        assertEquals(1, scope.calls)
        effect.applyToScroll(Offset(0f, 10f), NestedScrollSource.Fling, scope::consume)
        assertEquals(2, scope.calls)
    }

    @Test
    fun disabledEffectDoesNotAccumulateOverscroll() {
        IosOverscrollFactory.update(IosOverscrollConfig(enabled = false))
        val effect = IosOverscrollEffect(IosOverscrollFactory, initialViewportPx = 800f)
        val scope = FakeScrollScope(Float.MAX_VALUE)
        val consumed = effect.applyToScroll(Offset(0f, 100f), NestedScrollSource.UserInput, scope::consume)
        assertEquals(100f, consumed.y, 0f)
        assertEquals(100f, scope.lastRequest, 0f)
        assertTrue(!effect.isInProgress)
    }
}

private class FakeScrollScope(var max: Float) : ScrollScope {
    var offset = 0f
        private set
    var calls = 0
        private set
    var lastRequest = 0f
        private set

    fun consume(offset: Offset): Offset = Offset(offset.x, scrollBy(offset.y))

    override fun scrollBy(pixels: Float): Float {
        calls++
        lastRequest = pixels
        val next = (offset + pixels).coerceIn(-max, max)
        val consumed = next - offset
        offset = next
        return consumed
    }
}
