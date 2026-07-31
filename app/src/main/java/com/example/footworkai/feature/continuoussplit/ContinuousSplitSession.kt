package com.example.footworkai.feature.continuoussplit

/** Matches independently scheduled audio cues with confirmed pose states. No camera or audio code lives here. */
class ContinuousSplitSession(private val config: ContinuousSplitConfig) {
    private val normalCalibration = ArrayDeque<Float>()
    private val splitCalibration = ArrayDeque<Float>()
    private val repetitions = mutableListOf<MutableRepetition>()
    private var calibrationStartedMs: Long? = null
    private var lastPoseSeenMs: Long? = null
    private var currentState = SplitPoseState.UNKNOWN
    private var stateChangedMs = 0L
    var calibration: ContinuousSplitCalibration? = null; private set

    fun beginNormalCalibration(nowMs: Long) { clearAttempt(); calibrationStartedMs = nowMs; normalCalibration.clear() }
    fun beginSplitCalibration(nowMs: Long) { calibrationStartedMs = nowMs; splitCalibration.clear() }

    /** Returns true after enough stable samples have been captured for the active calibration stage. */
    fun recordCalibration(sample: ContinuousPoseSample, split: Boolean): Boolean {
        if (!sample.poseValid || sample.normalizedFootWidth == null) return false
        (if (split) splitCalibration else normalCalibration).addLast(sample.normalizedFootWidth)
        val started = calibrationStartedMs ?: sample.timestampMs.also { calibrationStartedMs = it }
        return sample.timestampMs - started >= config.calibrationDurationMs && (if (split) splitCalibration else normalCalibration).size >= 8
    }

    fun completeCalibration(): Result<Unit> {
        val normal = normalCalibration.median() ?: return Result.failure(IllegalStateException("เก็บท่าปกติไม่เพียงพอ"))
        val split = splitCalibration.median() ?: return Result.failure(IllegalStateException("เก็บท่า Split ไม่เพียงพอ"))
        if (split < normal * config.splitCalibrationMinimumRatio) return Result.failure(IllegalStateException("ท่า Split กว้างกว่าท่าปกติไม่พอ ลองกางเท้าเพิ่ม"))
        calibration = ContinuousSplitCalibration(normal, split, config.normalThresholdFraction, config.splitThresholdFraction)
        return Result.success(Unit)
    }

    fun beginTraining() { repetitions.clear(); currentState = SplitPoseState.UNKNOWN; stateChangedMs = 0L; lastPoseSeenMs = null }

    fun onCue(cue: AudioCueEvent) {
        when (cue.cueType) {
            CueType.PREPARE -> repetitions += MutableRepetition(cue.repetitionIndex, cue.timestampMs)
            CueType.SPLIT -> repetitions.lastOrNull()?.splitCueMs = cue.timestampMs
            CueType.RETURN -> repetitions.lastOrNull()?.returnCueMs = cue.timestampMs
        }
    }

    fun onPose(sample: ContinuousPoseSample, state: SplitPoseState) {
        if (sample.poseValid) lastPoseSeenMs = sample.timestampMs
        val rep = repetitions.lastOrNull() ?: return
        if (!sample.poseValid) { if (lastPoseSeenMs == null || sample.timestampMs - lastPoseSeenMs!! >= config.poseLossWarningMs) rep.poseWasVisible = false; return }
        if (state != currentState) { currentState = state; stateChangedMs = sample.timestampMs }
        val splitCue = rep.splitCueMs
        if (state == SplitPoseState.MOVING_OUT && splitCue == null) rep.movedBeforeSplitCue = true
        if (state == SplitPoseState.MOVING_OUT && splitCue != null && sample.timestampMs >= splitCue && rep.movementStartMs == null) rep.movementStartMs = stateChangedMs
        if (state == SplitPoseState.SPLIT && splitCue != null && sample.timestampMs >= splitCue && rep.splitReachedMs == null) rep.splitReachedMs = stateChangedMs
        val returnCue = rep.returnCueMs
        if (state == SplitPoseState.MOVING_IN && returnCue != null && sample.timestampMs >= returnCue && rep.returnStartedMs == null) rep.returnStartedMs = stateChangedMs
        if (state == SplitPoseState.NORMAL && returnCue != null && sample.timestampMs >= returnCue && rep.normalReachedMs == null) rep.normalReachedMs = stateChangedMs
    }

    fun result(): ContinuousSplitSessionResult {
        val finished = repetitions.map { it.freeze() }
        val valid = finished.filter { it.valid }
        val splitRate = if (finished.isEmpty()) 0f else finished.count { it.reachedValidSplit }.toFloat() / finished.size
        val returnRate = if (finished.isEmpty()) 0f else finished.count { it.returnedToNormal }.toFloat() / finished.size
        val cueRate = if (finished.isEmpty()) 0f else finished.count { !it.movedBeforeSplitCue }.toFloat() / finished.size
        val consistency = if (finished.isEmpty()) 0f else valid.size.toFloat() / finished.size
        val score = (cueRate * 40 + splitRate * 30 + returnRate * 20 + consistency * 10).toInt().coerceIn(0, 100)
        val reactions = valid.mapNotNull { it.reactionTimeMs }
        return ContinuousSplitSessionResult(config.durationMs, config.tempo, finished, score,
            reactions.takeIf { it.isNotEmpty() }?.average()?.toLong(), reactions.minOrNull(), reactions.maxOrNull())
    }

    private fun clearAttempt() { calibration = null; normalCalibration.clear(); splitCalibration.clear(); repetitions.clear() }
    private fun ArrayDeque<Float>.median(): Float? = takeIf { it.isNotEmpty() }?.sorted()?.let { it[it.size / 2] }
    private data class MutableRepetition(val index: Int, val prepareCueMs: Long, var splitCueMs: Long? = null, var returnCueMs: Long? = null, var movementStartMs: Long? = null, var splitReachedMs: Long? = null, var returnStartedMs: Long? = null, var normalReachedMs: Long? = null, var movedBeforeSplitCue: Boolean = false, var poseWasVisible: Boolean = true) {
        fun freeze() = SplitRepetitionResult(index, prepareCueMs, splitCueMs, returnCueMs, movementStartMs, splitReachedMs, returnStartedMs, normalReachedMs, movedBeforeSplitCue, poseWasVisible)
    }
}
