package com.example.footworkai.feature.splitstep

import kotlin.math.roundToInt

/** Small, deterministic result builder. It scores a completed Split Only attempt, not pose detection. */
data class SplitStepResult(
    val score: Int?,
    val feedback: List<String>,
    val cueToInitiationMs: Long?,
    val peakExpansionRatio: Float?,
    val estimatedLandingMs: Long?,
    val recoveryMs: Long?,
    val reactionStatus: ReactionAttemptStatus?,
    val cueTimestampMs: Long?,
    val movementTimestampMs: Long?
)

object SplitStepSession {
    fun result(state: SplitStepState): SplitStepResult {
        val timeline = state.timeline
        val latency = timeline.cueMs?.let { cue -> timeline.splitInitiationMs?.minus(cue) }
        val recovery = timeline.estimatedLandingMs?.let { landing -> timeline.readyRestoredMs?.minus(landing) }
        val feedback = mutableListOf<String>()
        if (state.baseline == null) feedback += "ยังเก็บ baseline ของท่าพร้อมไม่ครบ"
        val expansion = state.peakExpansionRatio
        when {
            expansion == null -> feedback += "ยังไม่ตรวจพบการแยกเท้าที่ชัดเจน"
            expansion < 1.05f -> feedback += "ลองถีบแยกเท้าออกจากฐานเดิมให้ชัดขึ้น"
            expansion > 1.35f -> feedback += "ควบคุมระยะกางเท้าให้พอดี"
        }
        if (latency != null && latency > 800L) feedback += "ตอบสนองต่อสัญญาณให้เร็วขึ้น"
        if (timeline.estimatedLandingMs == null) feedback += "จังหวะลงเท้ายังประเมินไม่ได้"
        if (recovery != null && recovery > 1_500L) feedback += "กลับสู่ท่าพร้อมให้เร็วขึ้น"
        if (state.phase == SplitStepPhase.COMPLETED && feedback.isEmpty()) feedback += "Split Step และการกลับสู่ท่าพร้อมทำได้ดี"
        if (state.phase == SplitStepPhase.INVALID) feedback += state.invalidReason ?: "การติดตามไม่ต่อเนื่อง"

        val score = if (state.phase == SplitStepPhase.COMPLETED) {
            val ready = 20
            val timing = when { latency == null -> 0; latency <= 500L -> 25; latency <= 800L -> 18; else -> 10 }
            val stance = when { expansion == null -> 0; expansion in 1.05f..1.35f -> 25; else -> 15 }
            val landing = if (timeline.estimatedLandingMs != null) 15 else 0
            val returnScore = when { recovery == null -> 0; recovery <= 900L -> 15; recovery <= 1_500L -> 10; else -> 5 }
            (ready + timing + stance + landing + returnScore).coerceIn(0, 100)
        } else null
        return SplitStepResult(score, feedback.distinct(), latency, expansion, timeline.estimatedLandingMs, recovery, state.reactionStatus, timeline.cueMs, timeline.splitInitiationMs)
    }

    fun ratioText(value: Float?) = value?.let { "%.2f×".format(it) } ?: "—"
    fun durationText(value: Long?) = value?.let { "${it} ms" } ?: "—"
}
