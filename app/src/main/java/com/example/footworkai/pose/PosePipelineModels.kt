package com.example.footworkai.pose

import com.example.footworkai.camera.CameraChannelOrder

/** Immutable settings for one independent MediaPipe pipeline instance. */
data class PosePipelineConfig(
    val modelAssetPath: String = "pose_landmarker_lite.task",
    val minDetectionConfidence: Float,
    val minPresenceConfidence: Float,
    val minTrackingConfidence: Float,
    val initialInputMaxSide: Int = 640,
    val fallbackInputMaxSide: Int = 480
) {
    init {
        require(modelAssetPath.isNotBlank())
        require(initialInputMaxSide > 0)
        require(fallbackInputMaxSide > 0)
        require(fallbackInputMaxSide <= initialInputMaxSide)
        listOf(minDetectionConfidence, minPresenceConfidence, minTrackingConfidence).forEach {
            require(it in 0f..1f)
        }
    }
}

/** Direct 33-point MediaPipe output for exactly one camera frame. */
data class RawPoseFrameResult(
    val bodyCount: Int,
    val rawLandmarkCount: Int,
    val landmarks: List<PosePoint>,
    val frame: PoseFrameMetadata,
    val sourceChannelOrder: CameraChannelOrder,
    val captureTimestampNs: Long,
    val submittedTimestampNs: Long,
    val callbackTimestampNs: Long
)

/** Raw result after only transport-level validation; it contains no sport/domain rules. */
data class ValidatedPoseFrameResult(
    val raw: RawPoseFrameResult,
    val landmarksByIndex: Map<Int, PosePoint>
)

data class PosePipelineMetrics(
    val attempts: Int = 0,
    val results: Int = 0,
    val droppedFrames: Int = 0,
    val inferenceFps: Float = 0f,
    val averageInferenceLatencyMs: Float = 0f,
    val p95InferenceLatencyMs: Float = 0f,
    val averageConversionMs: Float = 0f,
    val p95ConversionMs: Float = 0f,
    val averageEndToEndLatencyMs: Float = 0f,
    val p95EndToEndLatencyMs: Float = 0f,
    val inputMaxSide: Int = 640
)

/** Keeps invalid transport data out of adapters without applying feature-specific confidence rules. */
object PoseResultValidator {
    const val EXPECTED_LANDMARK_COUNT = 33
    private const val NORMALIZED_MIN = -0.25f
    private const val NORMALIZED_MAX = 1.25f

    fun validate(raw: RawPoseFrameResult): ValidatedPoseFrameResult {
        val valid = raw.landmarks.mapIndexedNotNull { index, point ->
            if (
                point.x.isFinite() && point.y.isFinite() && point.z.isFinite() &&
                point.visibility.isFinite() && point.presence.isFinite() &&
                point.x in NORMALIZED_MIN..NORMALIZED_MAX &&
                point.y in NORMALIZED_MIN..NORMALIZED_MAX
            ) {
                index to point
            } else {
                null
            }
        }.toMap()
        return ValidatedPoseFrameResult(raw = raw, landmarksByIndex = valid)
    }
}
