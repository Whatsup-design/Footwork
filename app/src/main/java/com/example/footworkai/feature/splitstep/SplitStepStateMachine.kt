package com.example.footworkai.feature.splitstep

import com.example.footworkai.feature.readyposition.ReadyPositionFrameEvaluation
import com.example.footworkai.feature.readyposition.ReadyMetricStatus
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

/** Deterministic Split Only MVP state machine; all intervals use monotonic pose timestamps. */
class SplitStepStateMachine(
    private val thresholds: SplitStepThresholds = SplitStepThresholds(),
    private val externalCueControl: Boolean = false,
    private val falseStartDetectionEnabled: Boolean = true
) {
    private val baselineSamples = ArrayDeque<SplitStepSample>()
    private val recentSamples = ArrayDeque<SplitStepSample>()
    private var phaseStartedMs = 0L
    private var readyStartedMs: Long? = null
    private var cueAtMs = 0L
    private var movementStartedMs: Long? = null
    private var waitingMovementStartedMs: Long? = null
    private var recoveryStartedMs: Long? = null
    private var peakRatio = 1f
    private var timeline = SplitStepTimeline()
    private var baseline: SplitStepBaseline? = null
    var state: SplitStepState = SplitStepState(); private set

    /** Starts a fresh attempt without recreating the shared camera / pose pipeline. */
    fun reset() {
        baselineSamples.clear(); recentSamples.clear(); phaseStartedMs = 0L; readyStartedMs = null; cueAtMs = 0L
        movementStartedMs = null; waitingMovementStartedMs = null; recoveryStartedMs = null; peakRatio = 1f
        timeline = SplitStepTimeline(); baseline = null; state = SplitStepState()
    }

    fun onSample(sample: SplitStepSample, ready: ReadyPositionFrameEvaluation) {
        recentSamples.addLast(sample)
        while (recentSamples.size > 120 || (recentSamples.isNotEmpty() && sample.timestampMs - recentSamples.first().timestampMs > 4_000L)) recentSamples.removeFirst()
        trimBaseline(sample.timestampMs)
        if (!sample.poseQualityValid) { invalidateIfTimedOut(sample.timestampMs, "ไม่พบร่างกายครบส่วน"); return }
        when (state.phase) {
            SplitStepPhase.ACQUIRING_POSE, SplitStepPhase.VALIDATING_READY -> validateReady(sample, ready)
            SplitStepPhase.CAPTURING_BASELINE -> captureBaseline(sample, ready)
            SplitStepPhase.ARMED -> {
                if (!ready.poseQualityValid || !readyIsGood(ready)) resetReady()
                else if (externalCueControl) detectFalseStart(sample)
                else if (sample.timestampMs >= cueAtMs) cue(sample.timestampMs)
            }
            SplitStepPhase.CUE_GIVEN, SplitStepPhase.SPLIT_INITIATION, SplitStepPhase.SPLIT_EXPANSION -> detectSplit(sample)
            SplitStepPhase.ESTIMATED_LANDING, SplitStepPhase.RECOVERY -> detectRecovery(sample, ready)
            else -> Unit
        }
    }

    private fun validateReady(sample: SplitStepSample, ready: ReadyPositionFrameEvaluation) {
        if (!ready.poseQualityValid || !readyIsGood(ready)) { resetReady(); return }
        val start = readyStartedMs ?: sample.timestampMs.also { readyStartedMs = it }
        state = state.copy(phase = SplitStepPhase.VALIDATING_READY, message = "รักษาท่าพร้อมไว้")
        if (sample.timestampMs - start >= thresholds.readyStableDurationMs) {
            phaseStartedMs = sample.timestampMs; baselineSamples.clear()
            state = state.copy(phase = SplitStepPhase.CAPTURING_BASELINE, message = "กำลังบันทึกท่าพร้อม")
        }
    }

    private fun captureBaseline(sample: SplitStepSample, ready: ReadyPositionFrameEvaluation) {
        if (!ready.poseQualityValid || !readyIsGood(ready)) { resetReady(); return }
        baselineSamples.addLast(sample)
        if (sample.timestampMs - phaseStartedMs < thresholds.baselineDurationMs || baselineSamples.size < 5) return
        baseline = baselineSamples.toBaseline(sample.timestampMs) ?: run { resetReady(); return }
        val delay = Random.nextLong(thresholds.cueDelayMinMs, thresholds.cueDelayMaxMs + 1)
        cueAtMs = sample.timestampMs + delay
        state = SplitStepState(SplitStepPhase.ARMED, "พร้อม", baseline = baseline)
    }

    /** Called by the lifecycle-safe visual cue scheduler. Timestamp uses the pose pipeline monotonic base. */
    fun cue(timestamp: Long) {
        if (state.phase != SplitStepPhase.ARMED) return
        timeline = timeline.copy(cueMs = timestamp); phaseStartedMs = timestamp
        state = state.copy(phase = SplitStepPhase.CUE_GIVEN, message = "ทำ Split Step", timeline = timeline)
    }

    fun noReaction(timestamp: Long) {
        if (state.phase == SplitStepPhase.CUE_GIVEN) invalidate("ไม่พบการตอบสนอง", ReactionAttemptStatus.NO_REACTION)
    }

    private fun detectFalseStart(sample: SplitStepSample) {
        if (!falseStartDetectionEnabled) return
        val movement = max(abs(sample.leftAnkleVelocityX ?: 0f), abs(sample.rightAnkleVelocityX ?: 0f))
        if (movement < thresholds.movementOnsetVelocityThreshold) { waitingMovementStartedMs = null; return }
        val started = waitingMovementStartedMs ?: sample.timestampMs.also { waitingMovementStartedMs = it }
        if (sample.timestampMs - started >= thresholds.movementPersistenceMs) {
            invalidate("ออกตัวก่อนสัญญาณ", ReactionAttemptStatus.FALSE_START)
        }
    }

    private fun detectSplit(sample: SplitStepSample) {
        val base = baseline ?: return invalidate("ไม่สามารถสร้าง baseline ได้")
        val ratio = sample.ankleDistanceNormalized?.let { it / base.ankleDistance } ?: return
        val motion = max(abs(sample.leftAnkleVelocityX ?: 0f), abs(sample.rightAnkleVelocityX ?: 0f))
        if (state.phase == SplitStepPhase.CUE_GIVEN && motion >= thresholds.movementOnsetVelocityThreshold) {
            movementStartedMs = movementStartedMs ?: sample.timestampMs
            if (sample.timestampMs - movementStartedMs!! >= thresholds.movementPersistenceMs) {
                timeline = timeline.copy(splitInitiationMs = movementStartedMs)
                state = state.copy(phase = SplitStepPhase.SPLIT_INITIATION, message = "กำลังแยกเท้า", timeline = timeline, reactionStatus = ReactionAttemptStatus.VALID)
            }
        }
        peakRatio = max(peakRatio, ratio)
        if (state.phase == SplitStepPhase.SPLIT_INITIATION && ratio >= thresholds.stanceIncreaseMinRatio) {
            timeline = timeline.copy(peakSplitMs = sample.timestampMs)
            state = state.copy(phase = SplitStepPhase.SPLIT_EXPANSION, message = "Split", timeline = timeline, peakExpansionRatio = peakRatio)
        }
        if (state.phase == SplitStepPhase.SPLIT_EXPANSION && ratio <= peakRatio - .01f && sample.timestampMs - (timeline.peakSplitMs ?: sample.timestampMs) >= 120L) {
            timeline = timeline.copy(estimatedLandingMs = sample.timestampMs)
            phaseStartedMs = sample.timestampMs
            state = state.copy(phase = SplitStepPhase.ESTIMATED_LANDING, message = "จังหวะลงเท้าโดยประมาณ", timeline = timeline, peakExpansionRatio = peakRatio)
        }
        if (sample.timestampMs - (timeline.cueMs ?: sample.timestampMs) > thresholds.attemptTimeoutMs) invalidate("ไม่พบการ Split Step ที่ชัดเจน")
    }

    private fun detectRecovery(sample: SplitStepSample, ready: ReadyPositionFrameEvaluation) {
        if (state.phase == SplitStepPhase.ESTIMATED_LANDING) {
            recoveryStartedMs = sample.timestampMs; state = state.copy(phase = SplitStepPhase.RECOVERY, message = "กลับสู่ท่าพร้อม")
        }
        if (ready.poseQualityValid && readyIsGood(ready)) {
            val start = recoveryStartedMs ?: sample.timestampMs.also { recoveryStartedMs = it }
            if (sample.timestampMs - start >= thresholds.recoveryStableDurationMs) {
                timeline = timeline.copy(readyRestoredMs = sample.timestampMs)
                state = state.copy(phase = SplitStepPhase.COMPLETED, message = "กลับสู่ท่าพร้อมได้ดี", timeline = timeline)
            }
        } else recoveryStartedMs = null
        if (sample.timestampMs - phaseStartedMs > thresholds.recoveryTimeoutMs) invalidate("กลับสู่ท่าพร้อมไม่ทันเวลา")
    }

    private fun readyIsGood(e: ReadyPositionFrameEvaluation) = listOf(e.leftKnee, e.rightKnee, e.stanceWidth, e.bodyLean, e.balance, e.kneeSymmetry).all { it.status == ReadyMetricStatus.GOOD }
    private fun resetReady() { readyStartedMs = null; baselineSamples.clear(); state = SplitStepState(SplitStepPhase.VALIDATING_READY, "จัดท่าพร้อมให้ถูกต้อง") }
    private fun invalidateIfTimedOut(now: Long, reason: String) { if (phaseStartedMs > 0 && now - phaseStartedMs > thresholds.poseLossPauseMs) invalidate(reason, ReactionAttemptStatus.TRACKING_LOST) }
    private fun invalidate(reason: String, status: ReactionAttemptStatus = ReactionAttemptStatus.INVALID_START_POSE) { state = state.copy(phase = SplitStepPhase.INVALID, invalidReason = reason, message = reason, reactionStatus = status) }
    private fun trimBaseline(now: Long) { while (baselineSamples.isNotEmpty() && now - baselineSamples.first().timestampMs > 4_000L) baselineSamples.removeFirst() }
}

private fun ArrayDeque<SplitStepSample>.toBaseline(timestamp: Long): SplitStepBaseline? {
    fun values(block: (SplitStepSample) -> Float?) = mapNotNull(block).sorted()
    fun median(block: (SplitStepSample) -> Float?) = values(block).let { if (it.isEmpty()) null else it[it.size / 2] }
    val left = median { it.leftKneeAngleDeg } ?: return null; val right = median { it.rightKneeAngleDeg } ?: return null
    val ankles = median { it.ankleDistanceNormalized } ?: return null; val hx = median { it.hipCenterX } ?: return null; val hy = median { it.hipCenterY } ?: return null
    val ax = median { it.ankleMidpointX } ?: return null; val ay = median { it.ankleMidpointY } ?: return null; val lean = median { it.torsoLeanDeg } ?: return null
    return SplitStepBaseline(left, right, ankles, median { it.ankleToShoulderRatio }, hx, hy, ax, ay, lean, median { it.balanceOffsetRatio }, median { it.shoulderWidthNormalized }, median { it.hipWidthNormalized }, timestamp)
}
