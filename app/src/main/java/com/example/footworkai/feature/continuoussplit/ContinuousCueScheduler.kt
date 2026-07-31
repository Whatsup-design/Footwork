package com.example.footworkai.feature.continuoussplit

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Fixed rhythm scheduler: audio never waits for pose recognition or repetition correctness. */
class ContinuousCueScheduler(
    private val scope: CoroutineScope,
    private val sound: DrillSoundManager,
    private val monotonicNowMs: () -> Long,
    private val onCue: (AudioCueEvent) -> Unit,
    private val onFinish: () -> Unit
) {
    private var job: Job? = null

    fun start(config: ContinuousSplitConfig) {
        stop()
        job = scope.launch {
            val started = monotonicNowMs()
            var cueIndex = 0
            while (isActive && monotonicNowMs() - started < config.durationMs) {
                val type = when (cueIndex % 3) { 0 -> CueType.PREPARE; 1 -> CueType.SPLIT; else -> CueType.RETURN }
                val event = AudioCueEvent(type, monotonicNowMs(), cueIndex / 3 + 1)
                sound.play(type)
                onCue(event)
                cueIndex++
                delay(config.tempo.intervalMs)
            }
            if (isActive) onFinish()
        }
    }

    fun stop() { job?.cancel(); job = null }
}
