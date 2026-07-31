package com.example.footworkai.feature.skeletontest

import com.example.footworkai.pose.PoseLandmark

enum class CameraTestMetricMode { RAW, SMOOTHED, BOTH }

enum class CameraTestMetricGroup(val title: String) {
    JOINT_ANGLES("Joint angles"),
    BODY_DIMENSIONS("Body dimensions"),
    BODY_POSITION("Body position"),
    LANDMARK_POSITIONS("Landmark positions"),
    LANDMARK_CONFIDENCE("Landmark confidence"),
    STABILITY("Stability diagnostics"),
    PIPELINE_PERFORMANCE("Pipeline performance")
}

data class LandmarkMetric(
    val x: Float,
    val y: Float,
    val visibility: Float,
    val presence: Float
)

data class LandmarkConfidence(val visibility: Float, val presence: Float)

data class PoseStabilityMetrics(
    val hipCenterXStandardDeviation: Float? = null,
    val hipCenterYStandardDeviation: Float? = null,
    val leftKneeAngleStandardDeviation: Float? = null,
    val rightKneeAngleStandardDeviation: Float? = null,
    val bodyLeanAngleStandardDeviation: Float? = null
)

/** One path of diagnostic data. All values are normalized image-space values unless labelled °. */
data class CameraTestMetricValues(
    val leftKneeAngleDeg: Float? = null,
    val rightKneeAngleDeg: Float? = null,
    val ankleDistanceNormalized: Float? = null,
    val ankleDistanceBodyNormalized: Float? = null,
    val hipCenterX: Float? = null,
    val hipCenterY: Float? = null,
    /** Vertical position from shoulder centre (0) toward ankle centre (1); not physical height. */
    val hipVerticalBodyRelative: Float? = null,
    val shoulderCenterX: Float? = null,
    val bodyLeanDeg: Float? = null,
    val shoulderWidthNormalized: Float? = null,
    val hipWidthNormalized: Float? = null,
    val leftAnkle: LandmarkMetric? = null,
    val rightAnkle: LandmarkMetric? = null,
    val coreLandmarkConfidence: Map<PoseLandmark, LandmarkConfidence> = emptyMap(),
    val stability: PoseStabilityMetrics = PoseStabilityMetrics()
)

data class CameraTestMetrics(
    val timestampMs: Long,
    val raw: CameraTestMetricValues,
    val smoothed: CameraTestMetricValues? = null,
    val hasPose: Boolean
)
