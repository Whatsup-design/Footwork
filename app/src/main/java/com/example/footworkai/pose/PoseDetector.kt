package com.example.footworkai.pose

import android.content.Context
import androidx.camera.core.ImageProxy
import com.example.footworkai.camera.CameraFrameTransform

/**
 * Ready Position adapter over the shared PosePipeline. It owns only eight-point validation and
 * its own smoothing state; Camera/MediaPipe/buffer ownership live in PosePipeline.
 */
class PoseDetector(
    context: Context,
    private val onLandmarks: (PoseLandmarkData) -> Unit,
    private val onNoPose: () -> Unit = {},
    private val onError: (Throwable) -> Unit = {}
) : AutoCloseable {
    private val closed = java.util.concurrent.atomic.AtomicBoolean(false)
    private val smoother = PoseSmoother<PoseLandmark>()
    private val dispatcher = LatestResultDispatcher<PoseLandmarkData>(
        isActive = { !closed.get() },
        onEvent = { event ->
            when (event) {
                is PoseUiEvent.PoseFound -> onLandmarks(event.value)
                PoseUiEvent.NoPose -> onNoPose()
                is PoseUiEvent.Error -> onError(event.throwable)
                PoseUiEvent.Closed -> Unit
            }
        }
    )
    private val pipeline: PosePipeline

    init {
        try {
            pipeline = PosePipeline(
                context = context,
                config = READY_POSITION_CONFIG,
                onResult = ::onPipelineResult,
                onError = { dispatcher.dispatch(PoseUiEvent.Error(it)) }
            )
        } catch (error: Throwable) {
            dispatcher.dispatch(PoseUiEvent.Error(error))
            throw error
        }
    }

    fun process(image: ImageProxy, cameraTransform: CameraFrameTransform?) {
        pipeline.process(image, cameraTransform)
    }

    private fun onPipelineResult(result: ValidatedPoseFrameResult) {
        val raw = result.raw
        if (raw.bodyCount == 0 || raw.rawLandmarkCount < PoseResultValidator.EXPECTED_LANDMARK_COUNT) {
            smoother.noteNoPose(raw.callbackTimestampNs / 1_000_000L)
            dispatcher.dispatch(PoseUiEvent.NoPose)
            return
        }
        val selected = REQUIRED_INDICES.mapNotNull { (landmark, index) ->
            result.landmarksByIndex[index]
                ?.takeIf { it.visibility >= MIN_LANDMARK_CONFIDENCE && it.presence >= MIN_LANDMARK_CONFIDENCE }
                ?.let { landmark to it }
        }.toMap()
        if (selected.size != REQUIRED_INDICES.size) {
            smoother.noteNoPose(raw.callbackTimestampNs / 1_000_000L)
            dispatcher.dispatch(PoseUiEvent.NoPose)
            return
        }
        val smoothed = smoother.filter(selected, raw.callbackTimestampNs / 1_000_000L)
        dispatcher.dispatch(PoseUiEvent.PoseFound(PoseLandmarkData(smoothed, raw.frame)))
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        smoother.reset()
        dispatcher.clear()
        pipeline.close()
    }

    private companion object {
        val READY_POSITION_CONFIG = PosePipelineConfig(
            minDetectionConfidence = 0.5f,
            minPresenceConfidence = 0.5f,
            minTrackingConfidence = 0.5f
        )
        const val MIN_LANDMARK_CONFIDENCE = 0.2f
        val REQUIRED_INDICES = mapOf(
            PoseLandmark.LEFT_SHOULDER to 11, PoseLandmark.RIGHT_SHOULDER to 12,
            PoseLandmark.LEFT_HIP to 23, PoseLandmark.RIGHT_HIP to 24,
            PoseLandmark.LEFT_KNEE to 25, PoseLandmark.RIGHT_KNEE to 26,
            PoseLandmark.LEFT_ANKLE to 27, PoseLandmark.RIGHT_ANKLE to 28
        )
    }
}
