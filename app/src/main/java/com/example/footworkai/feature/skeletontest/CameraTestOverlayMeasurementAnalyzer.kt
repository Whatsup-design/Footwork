package com.example.footworkai.feature.skeletontest

import com.example.footworkai.common.angleOrNull
import com.example.footworkai.common.distanceOrNull
import com.example.footworkai.pose.PosePoint

enum class BodyReferenceType { SHOULDER_WIDTH, HIP_WIDTH }

data class JointAngleMeasurement(
    val joint: OverlayJoint,
    val angleDegrees: Float,
    val pointAIndex: Int,
    val jointIndex: Int,
    val pointCIndex: Int
)

data class FootDistanceMeasurement(
    val normalizedDistance: Float?,
    val bodyNormalizedRatio: Float?,
    val referenceType: BodyReferenceType?,
    val midpointX: Float?,
    val midpointY: Float?
)

data class CameraTestOverlayMeasurements(
    val jointAngles: List<JointAngleMeasurement> = emptyList(),
    val footDistance: FootDistanceMeasurement? = null
)

/** Pure measurement calculator. It consumes lightweight pose snapshots and never touches Canvas. */
class CameraTestOverlayMeasurementAnalyzer {
    fun analyze(
        landmarks: Map<Int, PosePoint>,
        config: OverlayMeasurementsConfig,
        enforceConfidence: Boolean,
        confidenceThreshold: Float = DEFAULT_CONFIDENCE_THRESHOLD
    ): CameraTestOverlayMeasurements {
        if (landmarks.isEmpty()) return CameraTestOverlayMeasurements()
        val angles = if (config.showJointAngles) {
            config.selectedJoints.mapNotNull { joint ->
                val a = landmarks[joint.pointAIndex]
                val b = landmarks[joint.jointIndex]
                val c = landmarks[joint.pointCIndex]
                if (a == null || b == null || c == null ||
                    !a.isUsable(enforceConfidence, confidenceThreshold) ||
                    !b.isUsable(enforceConfidence, confidenceThreshold) ||
                    !c.isUsable(enforceConfidence, confidenceThreshold)
                ) {
                    null
                } else {
                    angleOrNull(a, b, c)?.let {
                        JointAngleMeasurement(joint, it, joint.pointAIndex, joint.jointIndex, joint.pointCIndex)
                    }
                }
            }
        } else emptyList()
        val foot = if (config.showFootDistance) footMeasurement(landmarks, enforceConfidence, confidenceThreshold) else null
        return CameraTestOverlayMeasurements(angles, foot)
    }

    private fun footMeasurement(
        landmarks: Map<Int, PosePoint>,
        enforceConfidence: Boolean,
        confidenceThreshold: Float
    ): FootDistanceMeasurement? {
        val leftAnkle = landmarks[LEFT_ANKLE]
        val rightAnkle = landmarks[RIGHT_ANKLE]
        if (leftAnkle == null || rightAnkle == null ||
            !leftAnkle.isUsable(enforceConfidence, confidenceThreshold) ||
            !rightAnkle.isUsable(enforceConfidence, confidenceThreshold)
        ) return null
        val normalized = distanceOrNull(leftAnkle, rightAnkle) ?: return null
        val shoulderWidth = referenceWidth(landmarks[LEFT_SHOULDER], landmarks[RIGHT_SHOULDER], enforceConfidence, confidenceThreshold)
        val hipWidth = referenceWidth(landmarks[LEFT_HIP], landmarks[RIGHT_HIP], enforceConfidence, confidenceThreshold)
        val reference = when {
            shoulderWidth != null -> BodyReferenceType.SHOULDER_WIDTH to shoulderWidth
            hipWidth != null -> BodyReferenceType.HIP_WIDTH to hipWidth
            else -> null
        }
        return FootDistanceMeasurement(
            normalizedDistance = normalized,
            bodyNormalizedRatio = reference?.let { normalized / it.second },
            referenceType = reference?.first,
            midpointX = (leftAnkle.x + rightAnkle.x) / 2f,
            midpointY = (leftAnkle.y + rightAnkle.y) / 2f
        )
    }

    private fun referenceWidth(
        first: PosePoint?,
        second: PosePoint?,
        enforceConfidence: Boolean,
        confidenceThreshold: Float
    ): Float? {
        if (first == null || second == null ||
            !first.isUsable(enforceConfidence, confidenceThreshold) ||
            !second.isUsable(enforceConfidence, confidenceThreshold)
        ) return null
        return distanceOrNull(first, second)?.takeIf { it >= MIN_REFERENCE_WIDTH }
    }

    private fun PosePoint?.isUsable(enforceConfidence: Boolean, threshold: Float): Boolean =
        this != null && x.isFinite() && y.isFinite() && z.isFinite() &&
            (!enforceConfidence || (visibility >= threshold && presence >= threshold))

    private companion object {
        const val LEFT_SHOULDER = 11
        const val RIGHT_SHOULDER = 12
        const val LEFT_HIP = 23
        const val RIGHT_HIP = 24
        const val LEFT_ANKLE = 27
        const val RIGHT_ANKLE = 28
        const val MIN_REFERENCE_WIDTH = 0.01f
        const val DEFAULT_CONFIDENCE_THRESHOLD = 0.2f
    }
}
