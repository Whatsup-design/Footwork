package com.example.footworkai.feature.splitstep

enum class SplitStepMode { SPLIT_ONLY, SPLIT_AND_MOVE }
enum class SplitStepDirection { LEFT, RIGHT, FRONT, BACK, FRONT_LEFT, FRONT_RIGHT, BACK_LEFT, BACK_RIGHT }
enum class SplitStepPhase { ACQUIRING_POSE, VALIDATING_READY, CAPTURING_BASELINE, ARMED, CUE_GIVEN, SPLIT_INITIATION, SPLIT_EXPANSION, ESTIMATED_LANDING, DEPARTURE, RECOVERY, READY_RESTORED, COMPLETED, INVALID }
enum class SplitVisualCueState { INACTIVE, PREPARING, WAITING_RED, CUE_GREEN, MOVEMENT_DETECTED, ATTEMPT_COMPLETE, INVALID }
enum class ReactionAttemptStatus { VALID, FALSE_START, NO_REACTION, TRACKING_LOST, INVALID_START_POSE }

/** All reaction-cue timing and appearance defaults live here, not in Compose. */
data class ReactionCueConfig(
    val minimumRandomDelayMs: Long = 1_500L,
    val maximumRandomDelayMs: Long = 4_000L,
    val noReactionTimeoutMs: Long = 2_000L,
    val waitingOverlayAlpha: Float = .34f,
    val cueOverlayAlpha: Float = .48f,
    val cueTransitionDurationMs: Int = 0,
    val greenDismissDurationMs: Int = 100,
    val showCueText: Boolean = true,
    val waitingText: String = "รอสัญญาณ",
    val cueText: String = "SPLIT!",
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = false,
    val falseStartDetectionEnabled: Boolean = true
) {
    init {
        require(minimumRandomDelayMs >= 0L) { "minimumRandomDelayMs must be non-negative" }
        require(maximumRandomDelayMs > minimumRandomDelayMs) { "maximumRandomDelayMs must exceed minimumRandomDelayMs" }
        require(noReactionTimeoutMs > 0L) { "noReactionTimeoutMs must be positive" }
        require(waitingOverlayAlpha in 0f..1f && cueOverlayAlpha in 0f..1f) { "Cue alpha must be within 0..1" }
        require(cueTransitionDurationMs in 0..100) { "Cue transition must be at most 100ms" }
        require(greenDismissDurationMs in 0..200) { "Green dismiss must be at most 200ms" }
    }
}

data class SplitStepThresholds(
    val readyStableDurationMs: Long = 750L,
    val baselineDurationMs: Long = 800L,
    val cueDelayMinMs: Long = 1_500L,
    val cueDelayMaxMs: Long = 3_000L,
    val movementOnsetVelocityThreshold: Float = .35f,
    val movementPersistenceMs: Long = 150L,
    val stanceIncreaseMinRatio: Float = 1.05f,
    val stanceIncreaseMaxRatio: Float = 1.35f,
    val maxVerticalMovementRatio: Float = .30f,
    val ankleSynchronyMaxMs: Long = 100L,
    val recoveryTimeoutMs: Long = 3_000L,
    val recoveryStableDurationMs: Long = 600L,
    val poseLossPauseMs: Long = 1_000L,
    val attemptTimeoutMs: Long = 8_000L,
    val minimumTrackingQuality: Float = .70f
)

data class SplitStepSample(
    val timestampMs: Long,
    val leftKneeAngleDeg: Float?, val rightKneeAngleDeg: Float?,
    val ankleDistanceNormalized: Float?, val ankleToShoulderRatio: Float?,
    val shoulderWidthNormalized: Float?, val hipWidthNormalized: Float?,
    val hipCenterX: Float?, val hipCenterY: Float?,
    val ankleMidpointX: Float?, val ankleMidpointY: Float?,
    /** Raw normalized points retained only for velocity calculation on the next frame. */
    val leftAnkleX: Float?, val leftAnkleY: Float?,
    val rightAnkleX: Float?, val rightAnkleY: Float?,
    val torsoLeanDeg: Float?, val balanceOffsetRatio: Float?,
    val leftAnkleVelocityX: Float?, val leftAnkleVelocityY: Float?,
    val rightAnkleVelocityX: Float?, val rightAnkleVelocityY: Float?,
    val hipVelocityX: Float?, val hipVelocityY: Float?,
    val poseQualityValid: Boolean
)

data class SplitStepBaseline(
    val leftKneeAngleDeg: Float, val rightKneeAngleDeg: Float,
    val ankleDistance: Float, val ankleToShoulderRatio: Float?,
    val hipCenterX: Float, val hipCenterY: Float,
    val ankleMidpointX: Float, val ankleMidpointY: Float,
    val torsoLeanDeg: Float, val balanceOffsetRatio: Float?,
    val shoulderWidth: Float?, val hipWidth: Float?, val capturedAtMs: Long
)

data class SplitStepTimeline(
    val cueMs: Long? = null, val splitInitiationMs: Long? = null, val peakSplitMs: Long? = null,
    val estimatedLandingMs: Long? = null, val recoveryStartMs: Long? = null, val readyRestoredMs: Long? = null
)

data class SplitStepState(
    val phase: SplitStepPhase = SplitStepPhase.ACQUIRING_POSE,
    val message: String = "ยืนในท่าพร้อมให้กล้องเห็นร่างกายครบทั้งตัว",
    val timeline: SplitStepTimeline = SplitStepTimeline(),
    val baseline: SplitStepBaseline? = null,
    val peakExpansionRatio: Float? = null,
    val invalidReason: String? = null,
    val reactionStatus: ReactionAttemptStatus? = null
)

fun SplitStepState.visualCueState(): SplitVisualCueState = when (phase) {
    SplitStepPhase.ACQUIRING_POSE, SplitStepPhase.VALIDATING_READY, SplitStepPhase.CAPTURING_BASELINE -> SplitVisualCueState.PREPARING
    SplitStepPhase.ARMED -> SplitVisualCueState.WAITING_RED
    SplitStepPhase.CUE_GIVEN -> SplitVisualCueState.CUE_GREEN
    SplitStepPhase.SPLIT_INITIATION -> SplitVisualCueState.MOVEMENT_DETECTED
    SplitStepPhase.COMPLETED -> SplitVisualCueState.ATTEMPT_COMPLETE
    SplitStepPhase.INVALID -> SplitVisualCueState.INVALID
    else -> SplitVisualCueState.INACTIVE
}
