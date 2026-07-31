package com.example.footworkai.feature.readyposition

import kotlin.math.roundToInt

private data class TimedEvaluation(val timestampMs: Long, val evaluation: ReadyPositionFrameEvaluation?)

/** Time-throttled aggregation so high-FPS devices do not gain additional score weight. */
class ReadyPositionSession(private val thresholds: ReadyPositionThresholds) {
    private val samples = mutableListOf<TimedEvaluation>()
    private var lastAcceptedMs = Long.MIN_VALUE

    fun record(evaluation: ReadyPositionFrameEvaluation?, timestampMs: Long) {
        if (lastAcceptedMs != Long.MIN_VALUE && timestampMs - lastAcceptedMs < SAMPLE_INTERVAL_MS) return
        lastAcceptedMs = timestampMs
        samples += TimedEvaluation(timestampMs, evaluation)
    }

    fun reset() { samples.clear(); lastAcceptedMs = Long.MIN_VALUE }

    fun result(): ReadyPositionResult {
        if (samples.isEmpty()) return ReadyPositionResult(null, 0, emptyMap(), listOf(INSUFFICIENT_DATA), false)
        val valid = samples.mapNotNull { it.evaluation?.takeIf { value -> value.poseQualityValid } }
        val coverage = valid.size.toFloat() / samples.size
        val scores = linkedMapOf(
            "Left knee" to metricScore(valid.map { it.leftKnee }),
            "Right knee" to metricScore(valid.map { it.rightKnee }),
            "Stance width" to metricScore(valid.map { it.stanceWidth }),
            "Body lean" to metricScore(valid.map { it.bodyLean }),
            "Balance" to metricScore(valid.map { it.balance }),
            "Knee symmetry" to metricScore(valid.map { it.kneeSymmetry })
        )
        if (coverage < thresholds.minimumValidFrameRatio) {
            return ReadyPositionResult(null, (coverage * 100).roundToInt(), scores, listOf(INSUFFICIENT_DATA), false)
        }
        val score = scores.entries.sumOf { (it.value * weightFor(it.key)).toDouble() }.roundToInt()
        return ReadyPositionResult(score, (coverage * 100).roundToInt(), scores, feedback(valid, score), true)
    }

    private fun metricScore(values: List<MetricEvaluation>): Int {
        val available = values.filter { it.status != ReadyMetricStatus.UNAVAILABLE }
        if (available.isEmpty()) return 0
        return (available.count { it.status == ReadyMetricStatus.GOOD } * 100f / available.size).roundToInt()
    }

    private fun weightFor(name: String) = when (name) {
        "Left knee", "Right knee" -> .20f
        "Stance width" -> .25f
        "Body lean" -> .15f
        "Balance", "Knee symmetry" -> .10f
        else -> 0f
    }

    private fun feedback(valid: List<ReadyPositionFrameEvaluation>, score: Int): List<String> {
        val all = listOf(
            "Balance" to valid.map { it.balance }, "Stance width" to valid.map { it.stanceWidth },
            "Left knee" to valid.map { it.leftKnee }, "Right knee" to valid.map { it.rightKnee },
            "Knee symmetry" to valid.map { it.kneeSymmetry }, "Body lean" to valid.map { it.bodyLean }
        ).sortedBy { (_, values) -> values.count { it.status == ReadyMetricStatus.GOOD } }
        val problems = all.filter { (_, values) -> values.any { it.status != ReadyMetricStatus.GOOD && it.status != ReadyMetricStatus.UNAVAILABLE } }
            .take(3).map { (name, values) -> "$name ต้องปรับเพิ่ม" }.toMutableList()
        if (problems.isEmpty()) problems += when {
            score >= 90 -> "ท่าพร้อมยอดเยี่ยม"
            score >= 75 -> "ท่าพร้อมดี"
            score >= 60 -> "ท่าพร้อมใช้ได้ แต่ยังควรปรับบางจุด"
            else -> "ควรปรับท่าพื้นฐานก่อนเริ่มฝึกการเคลื่อนที่"
        }
        return problems
    }

    private companion object {
        const val SAMPLE_INTERVAL_MS = 100L
        const val INSUFFICIENT_DATA = "ข้อมูลการตรวจจับไม่เพียงพอ กรุณาลองใหม่โดยให้กล้องเห็นร่างกายครบทั้งตัว"
    }
}
