package com.example.footworkai.feature.skeletontest

import android.content.Context
import androidx.camera.core.ImageProxy
import com.example.footworkai.camera.CameraChannelOrder
import com.example.footworkai.camera.CameraFrameTransform
import com.example.footworkai.pose.LatestResultDispatcher
import com.example.footworkai.pose.PoseFrameMetadata
import com.example.footworkai.pose.PosePipeline
import com.example.footworkai.pose.PosePipelineConfig
import com.example.footworkai.pose.PosePipelineMetrics
import com.example.footworkai.pose.PosePoint
import com.example.footworkai.pose.PoseResultValidator
import com.example.footworkai.pose.PoseSmoother
import com.example.footworkai.pose.PoseUiEvent
import com.example.footworkai.pose.ValidatedPoseFrameResult
import java.util.concurrent.atomic.AtomicBoolean

data class SkeletonTestResult(
    val rawLandmarks: Map<Int, PosePoint>,
    val smoothedLandmarks: Map<Int, PosePoint>?,
    val smoothingEnabled: Boolean,
    val frame: PoseFrameMetadata,
    val bodyCount: Int,
    val rawLandmarkCount: Int,
    val sourceChannelOrder: CameraChannelOrder,
    val timestampMs: Long
) {
    /** Keeps the existing overlay behaviour: it follows the selected Smooth toggle. */
    val landmarks: Map<Int, PosePoint>
        get() = if (smoothingEnabled) smoothedLandmarks.orEmpty() else rawLandmarks
}

data class SkeletonInferenceMetrics(
    val attempts: Int = 0,
    val results: Int = 0,
    val droppedFrames: Int = 0,
    val inferenceFps: Float = 0f,
    val averageLatencyMs: Float = 0f,
    val p95LatencyMs: Float = 0f,
    val averageConversionMs: Float = 0f,
    val p95ConversionMs: Float = 0f,
    val averageEndToEndLatencyMs: Float = 0f,
    val p95EndToEndLatencyMs: Float = 0f,
    val inputMaxSide: Int = 640
)

enum class SkeletonDetectorStatus {
    LOADING_MODEL, READY, PROCESSING, NO_BODY, BODY_DETECTED, ERROR
}

/** Diagnostic adapter. All CameraX, MediaPipe and native-buffer ownership live in PosePipeline. */
class SkeletonTestDetector(
    context: Context,
    private val onStatus: (SkeletonDetectorStatus) -> Unit,
    private val onResult: (SkeletonTestResult) -> Unit,
    private val onMetrics: (SkeletonInferenceMetrics) -> Unit,
    private val onError: (Throwable) -> Unit
) : AutoCloseable {
    private data class UiUpdate(
        val result: SkeletonTestResult? = null,
        val status: SkeletonDetectorStatus
    )

    private val closed = AtomicBoolean(false)
    private val started = AtomicBoolean(false)
    private val smoothingEnabled = AtomicBoolean(true)
    private val smoother = PoseSmoother<Int>()
    private val updates = LatestResultDispatcher<UiUpdate>(
        isActive = { !closed.get() },
        onEvent = { event ->
            when (event) {
                is PoseUiEvent.PoseFound -> {
                    event.value.result?.let(onResult)
                    onStatus(event.value.status)
                }
                PoseUiEvent.NoPose -> onStatus(SkeletonDetectorStatus.NO_BODY)
                is PoseUiEvent.Error -> {
                    onStatus(SkeletonDetectorStatus.ERROR)
                    onError(event.throwable)
                }
                PoseUiEvent.Closed -> Unit
            }
        }
    )
    private val metricsUpdates = LatestResultDispatcher<SkeletonInferenceMetrics>(
        isActive = { !closed.get() },
        onEvent = { event -> if (event is PoseUiEvent.PoseFound) onMetrics(event.value) }
    )
    private val pipeline = PosePipeline(
        context = context,
        config = TEST_CONFIG,
        onResult = ::onPipelineResult,
        onMetrics = { metricsUpdates.dispatch(PoseUiEvent.PoseFound(it.toSkeletonMetrics())) },
        onError = { updates.dispatch(PoseUiEvent.Error(it)) }
    )

    fun process(image: ImageProxy, cameraTransform: CameraFrameTransform?) {
        if (started.compareAndSet(false, true)) {
            updates.dispatch(PoseUiEvent.PoseFound(UiUpdate(status = SkeletonDetectorStatus.PROCESSING)))
        }
        pipeline.process(image, cameraTransform)
    }

    fun setSmoothingEnabled(enabled: Boolean) {
        if (smoothingEnabled.getAndSet(enabled) != enabled) smoother.reset()
    }

    private fun onPipelineResult(result: ValidatedPoseFrameResult) {
        val raw = result.raw
        val timestampMs = raw.callbackTimestampNs / 1_000_000L
        val rawPoints = result.landmarksByIndex
        val smoothedPoints = when {
            raw.bodyCount == 0 -> {
                smoother.noteNoPose(timestampMs)
                null
            }
            !smoothingEnabled.get() -> {
                smoother.reset()
                null
            }
            else -> smoother.filter(rawPoints, timestampMs)
        }
        updates.dispatch(
            PoseUiEvent.PoseFound(
                UiUpdate(
                    result = SkeletonTestResult(
                        rawLandmarks = rawPoints,
                        smoothedLandmarks = smoothedPoints,
                        smoothingEnabled = smoothingEnabled.get(),
                        frame = raw.frame,
                        bodyCount = raw.bodyCount,
                        rawLandmarkCount = raw.rawLandmarkCount,
                        sourceChannelOrder = raw.sourceChannelOrder,
                        timestampMs = timestampMs
                    ),
                    status = if (raw.bodyCount == 0) {
                        SkeletonDetectorStatus.NO_BODY
                    } else {
                        SkeletonDetectorStatus.BODY_DETECTED
                    }
                )
            )
        )
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        smoother.reset()
        updates.clear()
        metricsUpdates.clear()
        pipeline.close()
    }

    private fun PosePipelineMetrics.toSkeletonMetrics() = SkeletonInferenceMetrics(
        attempts = attempts,
        results = results,
        droppedFrames = droppedFrames,
        inferenceFps = inferenceFps,
        averageLatencyMs = averageInferenceLatencyMs,
        p95LatencyMs = p95InferenceLatencyMs,
        averageConversionMs = averageConversionMs,
        p95ConversionMs = p95ConversionMs,
        averageEndToEndLatencyMs = averageEndToEndLatencyMs,
        p95EndToEndLatencyMs = p95EndToEndLatencyMs,
        inputMaxSide = inputMaxSide
    )

    private companion object {
        val TEST_CONFIG = PosePipelineConfig(
            minDetectionConfidence = 0.3f,
            minPresenceConfidence = 0.3f,
            minTrackingConfidence = 0.3f
        )
    }
}
