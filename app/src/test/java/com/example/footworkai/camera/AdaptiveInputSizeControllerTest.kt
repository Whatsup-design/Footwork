package com.example.footworkai.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveInputSizeControllerTest {
    @Test
    fun fallsBackAfterTwoSecondWindowBelowTwentyFps() {
        val controller = AdaptiveInputSizeController(RgbaFrameConverter())
        val start = 1_000_000_000L
        assertFalse(controller.onResult(start))

        var changed = false
        repeat(20) { index ->
            changed = controller.onResult(start + (index + 1) * 100_000_000L) || changed
        }

        assertTrue(changed)
        assertEquals(480, controller.currentMaxSide)
    }

    @Test
    fun keeps640WhenResultRateMeetsTarget() {
        val controller = AdaptiveInputSizeController(RgbaFrameConverter())
        val start = 1_000_000_000L
        controller.onResult(start)

        repeat(50) { index ->
            controller.onResult(start + (index + 1) * 40_000_000L)
        }

        assertEquals(640, controller.currentMaxSide)
    }
}
