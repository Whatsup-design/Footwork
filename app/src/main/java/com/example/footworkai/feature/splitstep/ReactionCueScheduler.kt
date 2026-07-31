package com.example.footworkai.feature.splitstep

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

fun interface ReactionRandom { fun nextLong(fromInclusive: Long, untilExclusive: Long): Long }

/**
 * Owns exactly one delayed cue and one no-reaction timeout. It never knows about Compose,
 * CameraX, or MediaPipe. Call [cancel] on every attempt transition or screen disposal.
 */
class ReactionCueScheduler(
    private val scope: CoroutineScope,
    private val config: ReactionCueConfig,
    private val random: ReactionRandom = ReactionRandom { from, until -> Random.nextLong(from, until) },
    private val monotonicNowMs: () -> Long,
    private val onCue: (Long) -> Unit,
    private val onNoReaction: (Long) -> Unit
) {
    private var job: Job? = null
    private var activeAttemptId = 0L

    fun arm(attemptId: Long) {
        if (job?.isActive == true && activeAttemptId == attemptId) return
        cancel(); activeAttemptId = attemptId
        val waitMs = random.nextLong(config.minimumRandomDelayMs, config.maximumRandomDelayMs + 1L)
        job = scope.launch {
            delay(waitMs)
            if (activeAttemptId != attemptId) return@launch
            onCue(monotonicNowMs())
            delay(config.noReactionTimeoutMs)
            if (activeAttemptId == attemptId) onNoReaction(monotonicNowMs())
        }
    }

    fun cancel() { activeAttemptId++; job?.cancel(); job = null }
}
