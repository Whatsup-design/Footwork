package com.example.footworkai.feature.bodyposition

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.footworkai.pose.PoseLandmarkData
import com.example.footworkai.BuildConfig
import android.util.Log
import java.util.concurrent.atomic.AtomicInteger

/** Small screen-scoped state holder. It coordinates timing, while analysis stays in BodyPositionAnalyzer. */
class BodyPositionViewModel {
    var state by mutableStateOf(BodyPositionUiState())
        private set
    private val analyzer = BodyPositionAnalyzer()
    private val samples = mutableListOf<BodyPositionMetrics>()

    fun onPose(data: PoseLandmarkData) {
        val metrics = analyzer.analyze(data, trackAssessment = state.phase == BodyPositionPhase.MEASURING) ?: return
        val update = updateCount.incrementAndGet()
        if (BuildConfig.DEBUG && (update == 1 || update % LOG_EVERY_UPDATES == 0)) {
            Log.d(TAG, "UI state received ${data.landmarks.size} landmarks; updating Compose overlay")
        }
        if (state.phase == BodyPositionPhase.MEASURING) samples += metrics
        state = state.copy(landmarks = data, metrics = metrics)
    }

    fun onNoPose() {
        state = state.copy(landmarks = null, metrics = null)
    }

    fun startCountdown() {
        samples.clear()
        analyzer.resetAssessment()
        state = state.copy(phase = BodyPositionPhase.COUNTDOWN, remainingSeconds = 3, score = null, feedback = emptyList(), error = null)
    }

    fun nextCountdown() {
        state = state.copy(remainingSeconds = (state.remainingSeconds - 1).coerceAtLeast(0))
    }

    fun beginMeasurement() { state = state.copy(phase = BodyPositionPhase.MEASURING, remainingSeconds = 20) }

    fun tickMeasurement() { state = state.copy(remainingSeconds = (state.remainingSeconds - 1).coerceAtLeast(0)) }

    fun finish() {
        val score = BodyPositionScore.fromSamples(samples)
        state = state.copy(phase = BodyPositionPhase.FINISHED, remainingSeconds = 0, score = score, feedback = BodyPositionScore.feedback(samples, score))
    }

    fun setError(message: String) { state = state.copy(error = message) }
}

private const val TAG = "FootworkPose"
private const val LOG_EVERY_UPDATES = 30
private val updateCount = AtomicInteger(0)
