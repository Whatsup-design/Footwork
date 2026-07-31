package com.example.footworkai.feature.continuoussplit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContinuousSplitSessionTest {
    private val config = ContinuousSplitConfig(durationMs = 15_000L)

    @Test
    fun calibrationUsesSeveralSamplesAndPersonalThresholds() {
        val session = ContinuousSplitSession(config)
        session.beginNormalCalibration(0L)
        (0L..2_000L step 250L).forEach { session.recordCalibration(ContinuousPoseSample(it, 1f, true), split = false) }
        session.beginSplitCalibration(3_000L)
        (3_000L..5_000L step 250L).forEach { session.recordCalibration(ContinuousPoseSample(it, 1.3f, true), split = true) }
        assertTrue(session.completeCalibration().isSuccess)
        assertEquals(1.06f, session.calibration!!.normalThreshold, .001f)
        assertEquals(1.21f, session.calibration!!.splitThreshold, .001f)
    }

    @Test
    fun requiresTemporalConfirmationForPoseState() {
        val analyzer = ContinuousSplitAnalyzer(config)
        val calibration = ContinuousSplitCalibration(1f, 1.3f)
        assertEquals(SplitPoseState.UNKNOWN, analyzer.classify(ContinuousPoseSample(1L, 1f, true), calibration))
        analyzer.classify(ContinuousPoseSample(2L, 1f, true), calibration)
        assertEquals(SplitPoseState.NORMAL, analyzer.classify(ContinuousPoseSample(3L, 1f, true), calibration))
        analyzer.classify(ContinuousPoseSample(4L, 1.3f, true), calibration)
        analyzer.classify(ContinuousPoseSample(5L, 1.3f, true), calibration)
        analyzer.classify(ContinuousPoseSample(6L, 1.3f, true), calibration)
        analyzer.classify(ContinuousPoseSample(7L, 1.3f, true), calibration)
        assertEquals(SplitPoseState.SPLIT, analyzer.classify(ContinuousPoseSample(8L, 1.3f, true), calibration))
    }
}
