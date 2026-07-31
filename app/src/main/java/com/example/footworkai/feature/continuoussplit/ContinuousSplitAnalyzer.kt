package com.example.footworkai.feature.continuoussplit

import com.example.footworkai.common.distanceOrNull
import com.example.footworkai.feature.readyposition.ReadyPositionFrameEvaluation
import kotlin.math.abs

/** Converts the existing pose snapshot into one normalized stance-width measurement. */
class ContinuousSplitAnalyzer(private val config: ContinuousSplitConfig) {
    private val recentWidths = ArrayDeque<Float>()
    private var candidate: SplitPoseState = SplitPoseState.UNKNOWN
    private var candidateCount = 0
    private var confirmed = SplitPoseState.UNKNOWN
    private var previousWidth: Float? = null

    fun sample(frame: ReadyPositionFrameEvaluation): ContinuousPoseSample {
        val p = frame.landmarks
        val leftAnkle = p[27]; val rightAnkle = p[28]; val leftHip = p[23]; val rightHip = p[24]
        val ankleDistance = if (leftAnkle != null && rightAnkle != null) distanceOrNull(leftAnkle, rightAnkle) else null
        val hipWidth = if (leftHip != null && rightHip != null) distanceOrNull(leftHip, rightHip) else null
        val width = ankleDistance?.let { distance -> hipWidth?.takeIf { it > .01f }?.let { distance / it } }
        return ContinuousPoseSample(frame.timestampMs, width, frame.poseQualityValid && width?.isFinite() == true)
    }

    fun classify(sample: ContinuousPoseSample, calibration: ContinuousSplitCalibration): SplitPoseState {
        val raw = sample.normalizedFootWidth
        if (!sample.poseValid || raw == null) return resetUnknown()
        recentWidths.addLast(raw); while (recentWidths.size > 5) recentWidths.removeFirst()
        val width = recentWidths.sorted()[recentWidths.size / 2]
        val direction = width - (previousWidth ?: width)
        previousWidth = width
        val next = when {
            width >= calibration.splitThreshold -> SplitPoseState.SPLIT
            width <= calibration.normalThreshold -> SplitPoseState.NORMAL
            direction > .01f -> SplitPoseState.MOVING_OUT
            direction < -.01f -> SplitPoseState.MOVING_IN
            else -> confirmed
        }
        if (next == candidate) candidateCount++ else { candidate = next; candidateCount = 1 }
        if (candidateCount >= config.candidateFramesRequired) confirmed = candidate
        return confirmed
    }

    fun reset() { recentWidths.clear(); candidate = SplitPoseState.UNKNOWN; candidateCount = 0; confirmed = SplitPoseState.UNKNOWN; previousWidth = null }
    private fun resetUnknown(): SplitPoseState { reset(); return SplitPoseState.UNKNOWN }
}
