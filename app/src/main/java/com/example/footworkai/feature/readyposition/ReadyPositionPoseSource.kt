package com.example.footworkai.feature.readyposition

import android.content.Context
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import com.example.footworkai.camera.CameraFrameTransform
import com.example.footworkai.pose.LatestResultDispatcher
import com.example.footworkai.pose.PosePipeline
import com.example.footworkai.pose.PosePipelineConfig
import com.example.footworkai.pose.PoseSmoother
import com.example.footworkai.pose.PoseUiEvent
import com.example.footworkai.pose.ValidatedPoseFrameResult
import java.util.concurrent.atomic.AtomicBoolean

/** Ready Position adapter over canonical PosePipeline; it creates no CameraX or MediaPipe logic. */
class ReadyPositionPoseSource(
    context: Context,
    private val onPose: (ReadyPositionPoseFrame) -> Unit,
    private val onNoPose: (Long) -> Unit,
    private val onError: (Throwable) -> Unit
) : AutoCloseable {
    private val closed = AtomicBoolean(false)
    private val smoother = PoseSmoother<Int>()
    private val dispatcher = LatestResultDispatcher<ReadyPositionPoseFrame>(
        isActive = { !closed.get() },
        onEvent = { event ->
            when (event) {
                is PoseUiEvent.PoseFound -> onPose(event.value)
                PoseUiEvent.NoPose -> onNoPose(SystemClock.uptimeMillis())
                is PoseUiEvent.Error -> onError(event.throwable)
                PoseUiEvent.Closed -> Unit
            }
        }
    )
    private val pipeline = PosePipeline(
        context = context,
        config = PosePipelineConfig(
            minDetectionConfidence = .5f,
            minPresenceConfidence = .5f,
            minTrackingConfidence = .5f
        ),
        onResult = ::accept,
        onError = { dispatcher.dispatch(PoseUiEvent.Error(it)) }
    )

    fun process(image: ImageProxy, transform: CameraFrameTransform?) = pipeline.process(image, transform)

    private fun accept(result: ValidatedPoseFrameResult) {
        val timestamp = result.raw.callbackTimestampNs / 1_000_000L
        if (result.raw.bodyCount == 0 || result.raw.rawLandmarkCount < 33) {
            smoother.noteNoPose(timestamp)
            dispatcher.dispatch(PoseUiEvent.NoPose)
            return
        }
        val points = smoother.filter(result.landmarksByIndex, timestamp)
        dispatcher.dispatch(PoseUiEvent.PoseFound(ReadyPositionPoseFrame(points, result.raw.frame, timestamp)))
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        smoother.reset(); dispatcher.clear(); pipeline.close()
    }
}
