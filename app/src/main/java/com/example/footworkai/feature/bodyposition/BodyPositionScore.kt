package com.example.footworkai.feature.bodyposition

import com.example.footworkai.common.standardDeviation
import kotlin.math.roundToInt

data class ReadyPositionScore(
    val kneeScore: Int,
    val balanceScore: Int,
    val hipScore: Int,
    val leanScore: Int,
    val consistencyScore: Int,
    val overallScore: Int
)

/** Aggregates per-frame posture measurements into weighted assessment scores. */
object BodyPositionScore {
    fun fromSamples(samples: List<BodyPositionMetrics>): ReadyPositionScore {
        if (samples.isEmpty()) return ReadyPositionScore(0, 0, 0, 0, 0, 0)
        val knee = samples.map { rangeScore(it.leftKneeAngle, ReadyPositionThresholds.KNEE_ANGLE).averageWith(rangeScore(it.rightKneeAngle, ReadyPositionThresholds.KNEE_ANGLE)) }.average().roundToInt()
        val balance = samples.map { rangeScore(it.bodySway, ReadyPositionThresholds.BODY_SWAY) }.average().roundToInt()
        val hip = samples.map { rangeScore(it.hipHeight, ReadyPositionThresholds.HIP_HEIGHT) }.average().roundToInt()
        val lean = samples.map { rangeScore(it.bodyLeanAngle, ReadyPositionThresholds.BODY_LEAN) }.average().roundToInt()
        val consistency = consistencyScore(samples)
        val overall = (knee * KNEE_WEIGHT + balance * BALANCE_WEIGHT + hip * HIP_WEIGHT + lean * LEAN_WEIGHT + consistency * CONSISTENCY_WEIGHT).roundToInt()
        return ReadyPositionScore(knee, balance, hip, lean, consistency, overall)
    }

    fun feedback(samples: List<BodyPositionMetrics>, score: ReadyPositionScore): List<String> {
        if (samples.isEmpty()) return listOf("No stable pose was detected during the assessment.")
        val averageHipHeight = samples.map { it.hipHeight }.average().toFloat()
        val feedback = mutableListOf<Pair<Int, String>>()
        if (score.kneeScore < GOOD_SCORE) feedback += score.kneeScore to "Try bending your knees slightly more."
        if (score.balanceScore < GOOD_SCORE) feedback += score.balanceScore to "Reduce unnecessary body sway."
        if (score.hipScore < GOOD_SCORE) {
            val text = if (averageHipHeight < ReadyPositionThresholds.HIP_HEIGHT.goodMin) "Lower your center of gravity." else "Avoid sitting too low in your ready position."
            feedback += score.hipScore to text
        }
        if (score.leanScore < GOOD_SCORE) feedback += score.leanScore to "Keep your torso more upright."
        if (score.consistencyScore < GOOD_SCORE) feedback += score.consistencyScore to "Hold your posture more consistently."
        return if (feedback.isEmpty()) listOf("Excellent ready position.") else feedback.sortedBy { it.first }.take(MAX_FEEDBACK).map { it.second }
    }

    private fun consistencyScore(samples: List<BodyPositionMetrics>): Int {
        val kneeSd = standardDeviation(samples.map { (it.leftKneeAngle + it.rightKneeAngle) / 2f })
        val hipSd = standardDeviation(samples.map { it.hipHeight })
        val swaySd = standardDeviation(samples.map { it.bodySway })
        val leanSd = standardDeviation(samples.map { it.bodyLeanAngle })
        return listOf(
            variationScore(kneeSd, ReadyPositionThresholds.KNEE_CONSISTENCY_SD),
            variationScore(hipSd, ReadyPositionThresholds.HIP_CONSISTENCY_SD),
            variationScore(swaySd, ReadyPositionThresholds.SWAY_CONSISTENCY_SD),
            variationScore(leanSd, ReadyPositionThresholds.LEAN_CONSISTENCY_SD)
        ).average().roundToInt()
    }

    private fun rangeScore(value: Float, range: MetricRange): Int = when {
        value in range.goodMin..range.goodMax -> MAX_SCORE
        value in range.cautionMin..range.cautionMax -> CAUTION_SCORE
        else -> NEEDS_WORK_SCORE
    }
    private fun variationScore(value: Float, maximumVariation: Float): Int = (MAX_SCORE * (1f - value / maximumVariation)).coerceIn(0f, MAX_SCORE.toFloat()).roundToInt()
    private fun Int.averageWith(other: Int) = (this + other) / 2.0

    private const val KNEE_WEIGHT = 0.30f
    private const val BALANCE_WEIGHT = 0.25f
    private const val HIP_WEIGHT = 0.20f
    private const val LEAN_WEIGHT = 0.15f
    private const val CONSISTENCY_WEIGHT = 0.10f
    private const val MAX_SCORE = 10
    private const val CAUTION_SCORE = 7
    private const val NEEDS_WORK_SCORE = 3
    private const val GOOD_SCORE = 8
    private const val MAX_FEEDBACK = 3
}
