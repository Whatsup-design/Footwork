package com.example.footworkai.feature.skeletontest

import com.example.footworkai.pose.PosePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraTestMetricsAnalyzerTest {
    @Test
    fun calculatesAnglesWidthsAndBodyNormalizedFootDistance() {
        val metrics = CameraTestMetricsAnalyzer().analyze(1_000L, pose(), null).raw

        assertEquals(90f, metrics.leftKneeAngleDeg ?: -1f, .01f)
        assertEquals(90f, metrics.rightKneeAngleDeg ?: -1f, .01f)
        assertEquals(1f, metrics.shoulderWidthNormalized ?: -1f, .01f)
        assertEquals(1f, metrics.ankleDistanceNormalized ?: -1f, .01f)
        assertEquals(1f, metrics.ankleDistanceBodyNormalized ?: -1f, .01f)
        assertEquals(.5f, metrics.hipCenterX ?: -1f, .01f)
    }

    @Test
    fun reportsUnavailableAngleForZeroLengthGeometry() {
        val invalid = pose().toMutableMap().apply { put(27, getValue(25)) }

        val metrics = CameraTestMetricsAnalyzer().analyze(1_000L, invalid, null).raw

        assertNull(metrics.leftKneeAngleDeg)
    }

    @Test
    fun clearsValuesWhenPoseIsLost() {
        val analyzer = CameraTestMetricsAnalyzer()
        analyzer.analyze(1_000L, pose(), null)

        val lost = analyzer.onNoPose(1_500L)

        assertTrue(!lost.hasPose)
        assertNull(lost.raw.leftKneeAngleDeg)
        assertNull(lost.raw.stability.hipCenterXStandardDeviation)
    }

    private fun pose() = mapOf(
        11 to PosePoint(0f, 0f), 12 to PosePoint(1f, 0f),
        23 to PosePoint(0f, 1f), 24 to PosePoint(1f, 1f),
        25 to PosePoint(0f, 2f), 26 to PosePoint(1f, 2f),
        27 to PosePoint(1f, 2f), 28 to PosePoint(0f, 2f)
    )
}
