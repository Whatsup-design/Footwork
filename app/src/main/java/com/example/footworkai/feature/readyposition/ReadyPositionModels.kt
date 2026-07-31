package com.example.footworkai.feature.readyposition

import com.example.footworkai.pose.PoseFrameMetadata
import com.example.footworkai.pose.PosePoint

enum class ReadyMetricStatus { GOOD, TOO_LOW, TOO_HIGH, UNAVAILABLE }

data class MetricEvaluation(
    val value: Float? = null,
    val minimum: Float? = null,
    val maximum: Float? = null,
    val status: ReadyMetricStatus = ReadyMetricStatus.UNAVAILABLE
)

data class ReadyPositionFrameEvaluation(
    val timestampMs: Long,
    val leftKnee: MetricEvaluation,
    val rightKnee: MetricEvaluation,
    val stanceWidth: MetricEvaluation,
    val bodyLean: MetricEvaluation,
    val kneeSymmetry: MetricEvaluation,
    val balance: MetricEvaluation,
    val poseQualityValid: Boolean,
    val setupMessage: String? = null,
    val landmarks: Map<Int, PosePoint> = emptyMap(),
    val frame: PoseFrameMetadata? = null
)

data class ReadyPositionThresholds(
    val leftKneeMinDeg: Float = 140f,
    val leftKneeMaxDeg: Float = 165f,
    val rightKneeMinDeg: Float = 140f,
    val rightKneeMaxDeg: Float = 165f,
    val footToShoulderRatioMin: Float = 1.6f,
    val footToShoulderRatioMax: Float = 2.4f,
    val calibratedStanceToHeightMin: Float = .40f,
    val calibratedStanceToHeightMax: Float = .60f,
    val bodyLeanAbsMaxDeg: Float = 10f,
    val kneeSymmetryMaxDeg: Float = 12f,
    val balanceOffsetRatioMax: Float = .10f,
    val minVisibility: Float = .5f,
    val minPresence: Float = .5f,
    val minimumValidFrameRatio: Float = .70f,
    val poseLossPauseMs: Long = 1_000L,
    val preparationStableMs: Long = 800L,
    val assessmentDurationMs: Long = 20_000L,
    val statusHysteresisMs: Long = 250L
)

enum class ReferenceSource { APP_DEFAULT, COACH_RECORDED, TEAM, AGE_GROUP, PERSONALIZED }
data class ReadyPositionReferenceTolerances(val kneeDegrees: Float, val stanceRatio: Float, val leanDegrees: Float, val balanceRatio: Float)
data class ReadyPositionReferenceProfile(
    val source: ReferenceSource = ReferenceSource.APP_DEFAULT,
    val kneeAngleTargetLeft: Float = 152.5f,
    val kneeAngleTargetRight: Float = 152.5f,
    val stanceRatioTarget: Float = 2f,
    val bodyLeanTarget: Float = 0f,
    val balanceTarget: Float = 0f,
    val tolerances: ReadyPositionReferenceTolerances = ReadyPositionReferenceTolerances(12.5f, .4f, 10f, .1f)
)

data class ReadyPositionPoseFrame(
    val landmarks: Map<Int, PosePoint>,
    val frame: PoseFrameMetadata,
    val timestampMs: Long
)

enum class ReadyPositionPhase { INSTRUCTION, COUNTDOWN, ASSESSING, PAUSED, RESULT }

data class ReadyPositionResult(
    val score: Int?,
    val validTrackingPercent: Int,
    val metricScores: Map<String, Int>,
    val feedback: List<String>,
    val confident: Boolean
)
