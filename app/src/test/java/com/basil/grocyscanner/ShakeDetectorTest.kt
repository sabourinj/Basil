package com.basil.grocyscanner

import com.basil.grocyscanner.ui.components.ShakeDetector
import org.junit.Assert.assertEquals
import org.junit.Test

class ShakeDetectorTest {

    private val hard = 9.81f * 3f
    private val still = 9.81f

    @Test
    fun `two hard jolts close together are a shake`() {
        var shakes = 0
        val detector = ShakeDetector { shakes++ }
        detector.onAcceleration(0f, hard, 0f, 1_000)
        detector.onAcceleration(0f, still, 0f, 1_100)
        detector.onAcceleration(0f, -hard, 0f, 1_300)
        assertEquals(1, shakes)
    }

    @Test
    fun `one bump, or resting still, isn't`() {
        var shakes = 0
        val detector = ShakeDetector { shakes++ }
        detector.onAcceleration(0f, still, 0f, 1_000)
        detector.onAcceleration(0f, hard, 0f, 2_000)
        detector.onAcceleration(0f, hard, 0f, 4_000)
        assertEquals(0, shakes)
    }

    @Test
    fun `a long shake fires once, then rests`() {
        var shakes = 0
        val detector = ShakeDetector { shakes++ }
        (0 until 10).forEach { i -> detector.onAcceleration(hard, 0f, 0f, 1_000L + i * 150L) }
        assertEquals(1, shakes)
    }
}
