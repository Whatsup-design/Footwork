package com.example.footworkai.feature.readyposition

import com.example.footworkai.common.angleOrNull
import com.example.footworkai.common.distanceOrNull
import com.example.footworkai.pose.PoseFrameMetadata
import com.example.footworkai.pose.PosePoint
import kotlin.math.abs
import kotlin.math.atan2

/** Pure badminton ready-stance evaluator. It consumes pose snapshots only. */
class ReadyPositionAnalyzer(private val thresholds: ReadyPositionThresholds = ReadyPositionThresholds()) {
    fun evaluate(frame: ReadyPositionPoseFrame): ReadyPositionFrameEvaluation =
        evaluate(frame.landmarks, frame.frame, frame.timestampMs)

    fun evaluate(
        points: Map<Int, PosePoint>,
        frame: PoseFrameMetadata? = null,
        timestampMs: Long = 0L
    ): ReadyPositionFrameEvaluation {
        val required = CORE_INDICES.mapValues { points[it.value] }
        val qualityMessage = poseQualityMessage(required)
        if (qualityMessage != null) return unavailable(timestampMs, qualityMessage, points, frame)
        val ls = required.getValue("ls")!!; val rs = required.getValue("rs")!!
        val lh = required.getValue("lh")!!; val rh = required.getValue("rh")!!
        val lk = required.getValue("lk")!!; val rk = required.getValue("rk")!!
        val la = required.getValue("la")!!; val ra = required.getValue("ra")!!
        val leftKnee = angleOrNull(lh, lk, la)
        val rightKnee = angleOrNull(rh, rk, ra)
        val shoulderWidth = distanceOrNull(ls, rs)?.takeIf { it >= MIN_REFERENCE }
        val hipWidth = distanceOrNull(lh, rh)?.takeIf { it >= MIN_REFERENCE }
        val ankleDistance = distanceOrNull(la, ra)
        val stance = if (ankleDistance != null) {
            val reference = shoulderWidth ?: hipWidth
            reference?.let { ankleDistance / it }
        } else null
        val shoulderCenter = center(ls, rs)
        val hipCenter = center(lh, rh)
        val ankleCenter = center(la, ra)
        // Positive = shoulder centre is right of hip centre in the already-mirrored preview.
        val lean = Math.toDegrees(atan2((shoulderCenter.x - hipCenter.x).toDouble(), (hipCenter.y - shoulderCenter.y).toDouble())).toFloat()
        val symmetry = if (leftKnee != null && rightKnee != null) abs(leftKnee - rightKnee) else null
        val balance = ankleDistance?.takeIf { it >= MIN_REFERENCE }?.let { abs(hipCenter.x - ankleCenter.x) / it }
        return ReadyPositionFrameEvaluation(
            timestampMs = timestampMs,
            leftKnee = range(leftKnee, thresholds.leftKneeMinDeg, thresholds.leftKneeMaxDeg),
            rightKnee = range(rightKnee, thresholds.rightKneeMinDeg, thresholds.rightKneeMaxDeg),
            stanceWidth = range(stance, thresholds.footToShoulderRatioMin, thresholds.footToShoulderRatioMax),
            bodyLean = range(lean, -thresholds.bodyLeanAbsMaxDeg, thresholds.bodyLeanAbsMaxDeg),
            kneeSymmetry = range(symmetry, 0f, thresholds.kneeSymmetryMaxDeg),
            balance = range(balance, 0f, thresholds.balanceOffsetRatioMax),
            poseQualityValid = true,
            landmarks = points,
            frame = frame
        )
    }

    private fun poseQualityMessage(points: Map<String, PosePoint?>): String? {
        if (points.values.any { it == null }) return "ให้กล้องเห็นไหล่ สะโพก เข่า และข้อเท้าครบ"
        if (points.values.any { it == null || it.visibility < thresholds.minVisibility || it.presence < thresholds.minPresence }) {
            return "ให้กล้องเห็นร่างกายครบทั้งตัวและเพิ่มแสง"
        }
        val hips = listOf(points.getValue("lh")!!, points.getValue("rh")!!)
        if (hips.map { it.x }.average() !in .18.. .82) return "ยืนตรงกลางภาพ"
        val ankles = listOf(points.getValue("la")!!, points.getValue("ra")!!)
        if (ankles.any { it.y > 1.15f }) return "ถอยออกจากกล้องอีกเล็กน้อย"
        return null
    }

    private fun unavailable(timestampMs: Long, message: String, points: Map<Int, PosePoint>, frame: PoseFrameMetadata?) =
        ReadyPositionFrameEvaluation(timestampMs, MetricEvaluation(), MetricEvaluation(), MetricEvaluation(), MetricEvaluation(), MetricEvaluation(), MetricEvaluation(), false, message, points, frame)

    private fun range(value: Float?, min: Float, max: Float): MetricEvaluation = when {
        value == null || !value.isFinite() -> MetricEvaluation(null, min, max, ReadyMetricStatus.UNAVAILABLE)
        value < min - COMPARISON_EPSILON -> MetricEvaluation(value, min, max, ReadyMetricStatus.TOO_LOW)
        value > max + COMPARISON_EPSILON -> MetricEvaluation(value, min, max, ReadyMetricStatus.TOO_HIGH)
        else -> MetricEvaluation(value, min, max, ReadyMetricStatus.GOOD)
    }

    private fun center(a: PosePoint, b: PosePoint) = PosePoint((a.x + b.x) / 2f, (a.y + b.y) / 2f)

    private companion object {
        const val MIN_REFERENCE = .01f
        const val COMPARISON_EPSILON = .02f
        val CORE_INDICES = mapOf("ls" to 11, "rs" to 12, "lh" to 23, "rh" to 24, "lk" to 25, "rk" to 26, "la" to 27, "ra" to 28)
    }
}
