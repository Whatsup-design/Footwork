package com.example.footworkai.feature.skeletontest

import com.example.footworkai.common.angleOrNull
import com.example.footworkai.common.distanceOrNull
import com.example.footworkai.pose.PoseLandmark
import com.example.footworkai.pose.PosePoint
import kotlin.math.atan2
import kotlin.math.abs
import kotlin.math.sqrt

/** Lightweight, feature-local raw/smoothed metric calculator. It has no UI or scoring rules. */
class CameraTestMetricsAnalyzer(
    private val stabilityWindowMs: Long = 1_000L,
    private val poseLossResetMs: Long = 400L,
    private val maxSamples: Int = 120
) {
    private val rawHistory = StabilityHistory(stabilityWindowMs, maxSamples)
    private val smoothedHistory = StabilityHistory(stabilityWindowMs, maxSamples)
    private var lastPoseTimestampMs: Long? = null

    fun analyze(
        timestampMs: Long,
        rawLandmarks: Map<Int, PosePoint>,
        smoothedLandmarks: Map<Int, PosePoint>?
    ): CameraTestMetrics {
        if (rawLandmarks.isEmpty()) return onNoPose(timestampMs)
        lastPoseTimestampMs = timestampMs
        return CameraTestMetrics(
            timestampMs = timestampMs,
            raw = calculate(rawLandmarks, rawHistory, timestampMs),
            smoothed = smoothedLandmarks?.let { calculate(it, smoothedHistory, timestampMs) },
            hasPose = true
        )
    }

    fun onNoPose(timestampMs: Long): CameraTestMetrics {
        val lastPose = lastPoseTimestampMs
        if (lastPose == null || timestampMs - lastPose >= poseLossResetMs) {
            rawHistory.clear()
            smoothedHistory.clear()
        }
        return CameraTestMetrics(timestampMs, CameraTestMetricValues(), null, hasPose = false)
    }

    fun reset() {
        lastPoseTimestampMs = null
        rawHistory.clear()
        smoothedHistory.clear()
    }

    private fun calculate(
        points: Map<Int, PosePoint>,
        history: StabilityHistory,
        timestampMs: Long
    ): CameraTestMetricValues {
        fun point(index: Int) = points[index]
        val leftShoulder = point(LEFT_SHOULDER)
        val rightShoulder = point(RIGHT_SHOULDER)
        val leftHip = point(LEFT_HIP)
        val rightHip = point(RIGHT_HIP)
        val leftKnee = point(LEFT_KNEE)
        val rightKnee = point(RIGHT_KNEE)
        val leftAnkle = point(LEFT_ANKLE)
        val rightAnkle = point(RIGHT_ANKLE)

        val leftKneeAngle = tripleAngle(leftHip, leftKnee, leftAnkle)
        val rightKneeAngle = tripleAngle(rightHip, rightKnee, rightAnkle)
        val shoulderWidth = pairDistance(leftShoulder, rightShoulder)
        val hipWidth = pairDistance(leftHip, rightHip)
        val ankleDistance = pairDistance(leftAnkle, rightAnkle)
        val bodyReference = shoulderWidth?.takeIf {
            it >= MIN_BODY_REFERENCE && leftShoulder.isReliable() && rightShoulder.isReliable()
        } ?: hipWidth?.takeIf {
            it >= MIN_BODY_REFERENCE && leftHip.isReliable() && rightHip.isReliable()
        }
        val hipCenter = center(leftHip, rightHip)
        val shoulderCenter = center(leftShoulder, rightShoulder)
        val ankleCenter = center(leftAnkle, rightAnkle)
        val verticalBodyReference = if (shoulderCenter != null && ankleCenter != null) {
            (ankleCenter.y - shoulderCenter.y).takeIf { abs(it) >= MIN_BODY_REFERENCE }
        } else null
        // Positive means the shoulder centre is right of the hip centre in the mirrored preview.
        // Zero is upright. The sign is calculated once from landmark coordinates; no extra mirror.
        val lean = if (hipCenter != null && shoulderCenter != null) {
            Math.toDegrees(atan2((shoulderCenter.x - hipCenter.x).toDouble(),
                (hipCenter.y - shoulderCenter.y).toDouble())).toFloat().takeIf { it.isFinite() }
        } else null

        history.add(
            StabilitySample(timestampMs, hipCenter?.x, hipCenter?.y, leftKneeAngle, rightKneeAngle, lean)
        )
        return CameraTestMetricValues(
            leftKneeAngleDeg = leftKneeAngle,
            rightKneeAngleDeg = rightKneeAngle,
            ankleDistanceNormalized = ankleDistance,
            ankleDistanceBodyNormalized = if (ankleDistance != null && bodyReference != null) ankleDistance / bodyReference else null,
            hipCenterX = hipCenter?.x,
            hipCenterY = hipCenter?.y,
            hipVerticalBodyRelative = if (hipCenter != null && shoulderCenter != null && verticalBodyReference != null) {
                (hipCenter.y - shoulderCenter.y) / verticalBodyReference
            } else null,
            shoulderCenterX = shoulderCenter?.x,
            bodyLeanDeg = lean,
            shoulderWidthNormalized = shoulderWidth,
            hipWidthNormalized = hipWidth,
            leftAnkle = leftAnkle?.toLandmarkMetric(),
            rightAnkle = rightAnkle?.toLandmarkMetric(),
            coreLandmarkConfidence = CORE_INDICES.mapNotNull { (landmark, index) ->
                point(index)?.let { landmark to LandmarkConfidence(it.visibility, it.presence) }
            }.toMap(),
            stability = history.metrics()
        )
    }

    private fun tripleAngle(a: PosePoint?, b: PosePoint?, c: PosePoint?): Float? =
        if (a == null || b == null || c == null) null else angleOrNull(a, b, c)
    private fun pairDistance(a: PosePoint?, b: PosePoint?): Float? =
        if (a == null || b == null) null else distanceOrNull(a, b)
    private fun center(a: PosePoint?, b: PosePoint?): PosePoint? =
        if (a == null || b == null) null else PosePoint((a.x + b.x) / 2f, (a.y + b.y) / 2f)
    private fun PosePoint.toLandmarkMetric() = LandmarkMetric(x, y, visibility, presence)
    private fun PosePoint?.isReliable() = this != null && visibility >= MIN_REFERENCE_CONFIDENCE && presence >= MIN_REFERENCE_CONFIDENCE

    private companion object {
        const val LEFT_SHOULDER = 11
        const val RIGHT_SHOULDER = 12
        const val LEFT_HIP = 23
        const val RIGHT_HIP = 24
        const val LEFT_KNEE = 25
        const val RIGHT_KNEE = 26
        const val LEFT_ANKLE = 27
        const val RIGHT_ANKLE = 28
        const val MIN_BODY_REFERENCE = 0.01f
        const val MIN_REFERENCE_CONFIDENCE = 0.2f
        val CORE_INDICES = mapOf(
            PoseLandmark.LEFT_SHOULDER to LEFT_SHOULDER,
            PoseLandmark.RIGHT_SHOULDER to RIGHT_SHOULDER,
            PoseLandmark.LEFT_HIP to LEFT_HIP,
            PoseLandmark.RIGHT_HIP to RIGHT_HIP,
            PoseLandmark.LEFT_KNEE to LEFT_KNEE,
            PoseLandmark.RIGHT_KNEE to RIGHT_KNEE,
            PoseLandmark.LEFT_ANKLE to LEFT_ANKLE,
            PoseLandmark.RIGHT_ANKLE to RIGHT_ANKLE
        )
    }
}

private data class StabilitySample(
    val timestampMs: Long,
    val hipX: Float?,
    val hipY: Float?,
    val leftKnee: Float?,
    val rightKnee: Float?,
    val lean: Float?
)

private class StabilityHistory(private val windowMs: Long, private val maxSamples: Int) {
    private val samples = ArrayDeque<StabilitySample>()

    fun add(sample: StabilitySample) {
        samples.addLast(sample)
        while (samples.size > maxSamples || samples.first().timestampMs < sample.timestampMs - windowMs) samples.removeFirst()
    }

    fun clear() = samples.clear()

    fun metrics() = PoseStabilityMetrics(
        hipCenterXStandardDeviation = standardDeviation(samples.mapNotNull { it.hipX }),
        hipCenterYStandardDeviation = standardDeviation(samples.mapNotNull { it.hipY }),
        leftKneeAngleStandardDeviation = standardDeviation(samples.mapNotNull { it.leftKnee }),
        rightKneeAngleStandardDeviation = standardDeviation(samples.mapNotNull { it.rightKnee }),
        bodyLeanAngleStandardDeviation = standardDeviation(samples.mapNotNull { it.lean })
    )

    private fun standardDeviation(values: List<Float>): Float? {
        if (values.size < 2) return null
        val mean = values.average().toFloat()
        return sqrt(values.sumOf { ((it - mean) * (it - mean)).toDouble() / values.size }).toFloat()
    }
}
