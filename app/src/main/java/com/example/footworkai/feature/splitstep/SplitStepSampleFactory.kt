package com.example.footworkai.feature.splitstep

import com.example.footworkai.common.distanceOrNull
import com.example.footworkai.feature.readyposition.ReadyPositionFrameEvaluation
import com.example.footworkai.pose.PosePoint

object SplitStepSampleFactory {
    fun create(evaluation: ReadyPositionFrameEvaluation, previous: SplitStepSample?): SplitStepSample {
        val p = evaluation.landmarks
        fun point(i: Int) = p[i]
        val la = point(27); val ra = point(28); val ls = point(11); val rs = point(12); val lh = point(23); val rh = point(24)
        val ankleDistance = pair(la, ra); val shoulderWidth = pair(ls, rs); val hipWidth = pair(lh, rh)
        val reference = shoulderWidth?.takeIf { it >= .01f } ?: hipWidth?.takeIf { it >= .01f }
        val hip = center(lh, rh); val ankleMid = center(la, ra)
        fun velocity(now: Float?, before: Float?) = if (now == null || before == null || previous == null) null else {
            val dt = (evaluation.timestampMs - previous.timestampMs) / 1_000f
            if (dt !in .001f.. .25f || reference == null) null else (now - before) / reference / dt
        }
        return SplitStepSample(
            timestampMs = evaluation.timestampMs,
            leftKneeAngleDeg = evaluation.leftKnee.value, rightKneeAngleDeg = evaluation.rightKnee.value,
            ankleDistanceNormalized = ankleDistance, ankleToShoulderRatio = ankleDistance?.let { distance -> shoulderWidth?.let { distance / it } },
            shoulderWidthNormalized = shoulderWidth, hipWidthNormalized = hipWidth,
            hipCenterX = hip?.x, hipCenterY = hip?.y, ankleMidpointX = ankleMid?.x, ankleMidpointY = ankleMid?.y,
            leftAnkleX = la?.x, leftAnkleY = la?.y, rightAnkleX = ra?.x, rightAnkleY = ra?.y,
            torsoLeanDeg = evaluation.bodyLean.value, balanceOffsetRatio = evaluation.balance.value,
            leftAnkleVelocityX = velocity(la?.x, previous?.leftAnkleX), leftAnkleVelocityY = velocity(la?.y, previous?.leftAnkleY),
            rightAnkleVelocityX = velocity(ra?.x, previous?.rightAnkleX), rightAnkleVelocityY = velocity(ra?.y, previous?.rightAnkleY),
            hipVelocityX = velocity(hip?.x, previous?.hipCenterX), hipVelocityY = velocity(hip?.y, previous?.hipCenterY),
            poseQualityValid = evaluation.poseQualityValid
        )
    }
    private fun pair(a: PosePoint?, b: PosePoint?) = if (a == null || b == null) null else distanceOrNull(a, b)
    private fun center(a: PosePoint?, b: PosePoint?) = if (a == null || b == null) null else PosePoint((a.x + b.x) / 2f, (a.y + b.y) / 2f)
}
