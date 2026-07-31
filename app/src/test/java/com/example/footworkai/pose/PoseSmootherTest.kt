package com.example.footworkai.pose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PoseSmootherTest {
    @Test
    fun filtersSmallFrameToFrameJump() {
        val smoother = PoseSmoother<Int>()
        smoother.filter(mapOf(23 to PosePoint(0.5f, 0.5f)), 1_000L)

        val filtered = smoother.filter(mapOf(23 to PosePoint(0.7f, 0.7f)), 1_033L).getValue(23)

        assertTrue(filtered.x > 0.5f)
        assertTrue(filtered.x < 0.7f)
        assertTrue(filtered.y > 0.5f)
        assertTrue(filtered.y < 0.7f)
    }

    @Test
    fun resetsAfterPoseGap() {
        val smoother = PoseSmoother<Int>()
        smoother.filter(mapOf(23 to PosePoint(0.5f, 0.5f)), 1_000L)
        smoother.noteNoPose(1_301L)

        val reacquired = smoother.filter(mapOf(23 to PosePoint(0.9f, 0.8f)), 1_320L).getValue(23)

        assertEquals(0.9f, reacquired.x, 0f)
        assertEquals(0.8f, reacquired.y, 0f)
    }
}
