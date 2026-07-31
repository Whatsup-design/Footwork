package com.example.footworkai.feature.continuoussplit

enum class ContinuousSplitTempo(val intervalMs: Long, val label: String) {
    SLOW(1_000L, "Slow"), NORMAL(800L, "Normal"), FAST(600L, "Fast")
}
enum class CueType { PREPARE, SPLIT, RETURN }
enum class SplitPoseState { NORMAL, MOVING_OUT, SPLIT, MOVING_IN, UNKNOWN }

data class ContinuousSplitConfig(
    val durationMs: Long = 30_000L,
    val tempo: ContinuousSplitTempo = ContinuousSplitTempo.NORMAL,
    val calibrationDurationMs: Long = 2_000L,
    val splitCalibrationMinimumRatio: Float = 1.20f,
    val normalThresholdFraction: Float = .20f,
    val splitThresholdFraction: Float = .70f,
    val candidateFramesRequired: Int = 3,
    val poseLossWarningMs: Long = 750L
) {
    init {
        require(durationMs in setOf(15_000L, 30_000L, 45_000L, 60_000L))
        require(splitCalibrationMinimumRatio > 1f)
        require(normalThresholdFraction in 0f..1f && splitThresholdFraction in 0f..1f && normalThresholdFraction < splitThresholdFraction)
        require(candidateFramesRequired in 2..5)
    }
}

data class ContinuousSplitCalibration(
    val normalFootWidth: Float,
    val splitFootWidth: Float,
    val normalThresholdFraction: Float = .20f,
    val splitThresholdFraction: Float = .70f
) {
    val normalThreshold: Float get() = normalFootWidth + (splitFootWidth - normalFootWidth) * normalThresholdFraction
    val splitThreshold: Float get() = normalFootWidth + (splitFootWidth - normalFootWidth) * splitThresholdFraction
}

data class ContinuousPoseSample(val timestampMs: Long, val normalizedFootWidth: Float?, val poseValid: Boolean)
data class AudioCueEvent(val cueType: CueType, val timestampMs: Long, val repetitionIndex: Int)

data class SplitRepetitionResult(
    val repetitionIndex: Int,
    val prepareCueTimestampMs: Long,
    val splitCueTimestampMs: Long?,
    val returnCueTimestampMs: Long?,
    val movementStartTimestampMs: Long? = null,
    val splitReachedTimestampMs: Long? = null,
    val returnStartedTimestampMs: Long? = null,
    val normalReachedTimestampMs: Long? = null,
    val movedBeforeSplitCue: Boolean = false,
    val poseWasVisible: Boolean = true
) {
    val reactionTimeMs: Long? get() = splitCueTimestampMs?.let { split -> movementStartTimestampMs?.minus(split)?.takeIf { it >= 0L } }
    val reachedValidSplit: Boolean get() = splitReachedTimestampMs != null
    val returnedToNormal: Boolean get() = normalReachedTimestampMs != null
    val valid: Boolean get() = poseWasVisible && !movedBeforeSplitCue && reachedValidSplit && returnedToNormal
}

data class ContinuousSplitSessionResult(
    val durationMs: Long,
    val tempo: ContinuousSplitTempo,
    val repetitions: List<SplitRepetitionResult>,
    val score: Int,
    val averageReactionMs: Long?,
    val fastestReactionMs: Long?,
    val slowestReactionMs: Long?
) {
    val validRepetitions get() = repetitions.count { it.valid }
    val earlySplits get() = repetitions.count { it.movedBeforeSplitCue }
    val failedReturns get() = repetitions.count { it.reachedValidSplit && !it.returnedToNormal }
    val poseLostRepetitions get() = repetitions.count { !it.poseWasVisible }
}

sealed interface ContinuousSplitSessionState {
    data object Setup : ContinuousSplitSessionState
    data object CalibratingNormal : ContinuousSplitSessionState
    data object CalibratingSplit : ContinuousSplitSessionState
    data object Ready : ContinuousSplitSessionState
    data class Running(val remainingTimeMs: Long, val currentCue: CueType, val repetitionIndex: Int) : ContinuousSplitSessionState
    data class Finished(val result: ContinuousSplitSessionResult) : ContinuousSplitSessionState
    data class Error(val message: String) : ContinuousSplitSessionState
}
