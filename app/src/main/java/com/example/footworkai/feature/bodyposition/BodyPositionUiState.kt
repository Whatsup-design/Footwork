package com.example.footworkai.feature.bodyposition

import androidx.compose.ui.graphics.Color
import com.example.footworkai.pose.PoseLandmarkData

enum class MetricStatus { GREEN, YELLOW, RED }
enum class BodyPositionPhase { READY, COUNTDOWN, MEASURING, FINISHED }

data class MetricValue(val name: String, val value: String, val status: MetricStatus)

data class BodyPositionMetrics(
    val footWidth: Float,
    val footWidthRatio: Float,
    val hipHeight: Float,
    val leftKneeAngle: Float,
    val rightKneeAngle: Float,
    val bodySway: Float,
    val bodyLeanAngle: Float,
    val values: List<MetricValue>
)

data class BodyPositionUiState(
    val phase: BodyPositionPhase = BodyPositionPhase.READY,
    val remainingSeconds: Int = 20,
    val landmarks: PoseLandmarkData? = null,
    val metrics: BodyPositionMetrics? = null,
    val score: ReadyPositionScore? = null,
    val feedback: List<String> = emptyList(),
    val error: String? = null
)

fun MetricStatus.color(): Color = when (this) {
    MetricStatus.GREEN -> Color(0xFF62E6B4)
    MetricStatus.YELLOW -> Color(0xFFFFD166)
    MetricStatus.RED -> Color(0xFFFF6B76)
}
