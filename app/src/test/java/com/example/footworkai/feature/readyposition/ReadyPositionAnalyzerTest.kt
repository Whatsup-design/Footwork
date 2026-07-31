package com.example.footworkai.feature.readyposition

import com.example.footworkai.pose.PosePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadyPositionAnalyzerTest {
    private val analyzer = ReadyPositionAnalyzer()

    @Test
    fun classifiesDefaultKneeBoundaries() {
        assertEquals(ReadyMetricStatus.TOO_HIGH, analyzer.evaluate(pose(166f)).leftKnee.status)
        assertEquals(ReadyMetricStatus.GOOD, analyzer.evaluate(pose(165f)).leftKnee.status)
        assertEquals(ReadyMetricStatus.GOOD, analyzer.evaluate(pose(140f)).leftKnee.status)
        assertEquals(ReadyMetricStatus.TOO_LOW, analyzer.evaluate(pose(139f)).leftKnee.status)
    }

    @Test
    fun classifiesStanceBalanceAndUnavailable() {
        assertEquals(ReadyMetricStatus.TOO_LOW, analyzer.evaluate(pose(150f, stance = 1.5f)).stanceWidth.status)
        assertEquals(ReadyMetricStatus.GOOD, analyzer.evaluate(pose(150f, stance = 2f)).stanceWidth.status)
        assertEquals(ReadyMetricStatus.TOO_HIGH, analyzer.evaluate(pose(150f, stance = 2.5f)).stanceWidth.status)
        assertEquals(ReadyMetricStatus.UNAVAILABLE, analyzer.evaluate(pose(150f).toMutableMap().apply { remove(27) }).balance.status)
    }

    @Test
    fun sessionUsesTimeThrottledGoodRatios() {
        val session = ReadyPositionSession(ReadyPositionThresholds())
        repeat(200) { index -> session.record(analyzer.evaluate(pose(150f)), index * 10L) }
        val result = session.result()
        assertTrue(result.confident)
        assertTrue((result.score ?: 0) >= 95)
    }

    private fun pose(kneeAngle: Float, stance: Float = 2f): Map<Int, PosePoint> {
        val radians = Math.toRadians(kneeAngle.toDouble())
        val ankleX = .2f * kotlin.math.sin(radians).toFloat()
        val ankleY = .5f - .2f * kotlin.math.cos(radians).toFloat()
        val footDistance = .2f + 2f * ankleX
        val shoulderHalfWidth = footDistance / stance / 2f
        return mapOf(
            11 to PosePoint(.5f - shoulderHalfWidth, 0f), 12 to PosePoint(.5f + shoulderHalfWidth, 0f),
            23 to PosePoint(.4f, .3f), 24 to PosePoint(.6f, .3f),
            25 to PosePoint(.4f, .5f), 26 to PosePoint(.6f, .5f),
            27 to PosePoint(.4f - ankleX, ankleY), 28 to PosePoint(.6f + ankleX, ankleY)
        )
    }
}
