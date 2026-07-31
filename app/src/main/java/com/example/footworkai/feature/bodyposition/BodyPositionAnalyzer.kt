package com.example.footworkai.feature.bodyposition

import com.example.footworkai.common.angle
import com.example.footworkai.common.angleFromVertical
import com.example.footworkai.common.bodySway
import com.example.footworkai.common.distance
import com.example.footworkai.common.midpoint
import com.example.footworkai.common.requiredPoints
import com.example.footworkai.pose.PoseLandmark
import com.example.footworkai.pose.PoseLandmarkData
import com.example.footworkai.pose.PosePoint
import java.util.Locale

/**
 * Calculates all ready-position metrics from the eight permitted 2D landmarks.
 * Assessment hip-center history is kept here because body sway is a posture metric, not UI state.
 */
class BodyPositionAnalyzer {
    private val hipCenters = mutableListOf<PosePoint>()

    fun resetAssessment() = hipCenters.clear()

    fun analyze(data: PoseLandmarkData, trackAssessment: Boolean): BodyPositionMetrics? {
        val p = data.requiredPoints() ?: return null
        val leftShoulder = p.getValue(PoseLandmark.LEFT_SHOULDER)
        val rightShoulder = p.getValue(PoseLandmark.RIGHT_SHOULDER)
        val leftHip = p.getValue(PoseLandmark.LEFT_HIP)
        val rightHip = p.getValue(PoseLandmark.RIGHT_HIP)
        val leftKnee = p.getValue(PoseLandmark.LEFT_KNEE)
        val rightKnee = p.getValue(PoseLandmark.RIGHT_KNEE)
        val leftAnkle = p.getValue(PoseLandmark.LEFT_ANKLE)
        val rightAnkle = p.getValue(PoseLandmark.RIGHT_ANKLE)

        val hipCenter = midpoint(leftHip, rightHip)
        val shoulderCenter = midpoint(leftShoulder, rightShoulder)
        if (trackAssessment) hipCenters += hipCenter

        // Raw ankle distance is retained for display; ratio to hip width reduces camera-distance bias.
        val footWidth = distance(leftAnkle, rightAnkle)
        val hipWidth = distance(leftHip, rightHip).coerceAtLeast(ReadyPositionThresholds.MIN_BODY_WIDTH)
        val footWidthRatio = footWidth / hipWidth
        // In normalized image coordinates, a greater Y value means the hips are lower in the frame.
        val hipHeight = (leftHip.y + rightHip.y) / 2f
        val leftKneeAngle = angle(leftHip, leftKnee, leftAnkle)
        val rightKneeAngle = angle(rightHip, rightKnee, rightAnkle)
        val sway = bodySway(hipCenters) / hipWidth
        val leanAngle = angleFromVertical(shoulderCenter, hipCenter)

        return BodyPositionMetrics(
            footWidth = footWidth,
            footWidthRatio = footWidthRatio,
            hipHeight = hipHeight,
            leftKneeAngle = leftKneeAngle,
            rightKneeAngle = rightKneeAngle,
            bodySway = sway,
            bodyLeanAngle = leanAngle,
            values = listOf(
                MetricValue("Foot Width", "${one(footWidthRatio)}× hip width", status(footWidthRatio, ReadyPositionThresholds.FOOT_WIDTH)),
                MetricValue("Knee Left", "${one(leftKneeAngle)}°", status(leftKneeAngle, ReadyPositionThresholds.KNEE_ANGLE)),
                MetricValue("Knee Right", "${one(rightKneeAngle)}°", status(rightKneeAngle, ReadyPositionThresholds.KNEE_ANGLE)),
                MetricValue("Hip Height", one(hipHeight), status(hipHeight, ReadyPositionThresholds.HIP_HEIGHT)),
                MetricValue("Body Sway", one(sway), status(sway, ReadyPositionThresholds.BODY_SWAY)),
                MetricValue("Body Lean", "${one(leanAngle)}°", status(leanAngle, ReadyPositionThresholds.BODY_LEAN))
            )
        )
    }

    private fun status(value: Float, range: MetricRange): MetricStatus = when {
        value in range.goodMin..range.goodMax -> MetricStatus.GREEN
        value in range.cautionMin..range.cautionMax -> MetricStatus.YELLOW
        else -> MetricStatus.RED
    }

    private fun one(value: Float) = String.format(Locale.US, "%.1f", value)
}

data class MetricRange(val goodMin: Float, val goodMax: Float, val cautionMin: Float, val cautionMax: Float)

/** MVP threshold values for a front-view badminton ready position. */
object ReadyPositionThresholds {
    const val MIN_BODY_WIDTH = 0.01f
    val FOOT_WIDTH = MetricRange(goodMin = 1.1f, goodMax = 2.0f, cautionMin = 0.85f, cautionMax = 2.3f)
    val KNEE_ANGLE = MetricRange(goodMin = 120f, goodMax = 165f, cautionMin = 105f, cautionMax = 175f)
    val HIP_HEIGHT = MetricRange(goodMin = 0.46f, goodMax = 0.68f, cautionMin = 0.38f, cautionMax = 0.76f)
    val BODY_SWAY = MetricRange(goodMin = 0f, goodMax = 0.06f, cautionMin = 0f, cautionMax = 0.14f)
    val BODY_LEAN = MetricRange(goodMin = 0f, goodMax = 10f, cautionMin = 0f, cautionMax = 20f)
    const val KNEE_CONSISTENCY_SD = 12f
    const val HIP_CONSISTENCY_SD = 0.04f
    const val SWAY_CONSISTENCY_SD = 0.04f
    const val LEAN_CONSISTENCY_SD = 6f
}
