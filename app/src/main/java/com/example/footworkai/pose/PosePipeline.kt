package com.example.footworkai.pose

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageProxy
import com.example.footworkai.BuildConfig
import com.example.footworkai.camera.AdaptiveInputSizeController
import com.example.footworkai.camera.CameraFrameTransform
import com.example.footworkai.camera.RgbaFrameConverter
import com.google.mediapipe.framework.image.ByteBufferImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Shared CameraX-to-MediaPipe ownership boundary.
 *
 * ImageProxy is copied then closed on the analyzer thread. Exactly one MPImage-backed RGBA
 * buffer may be in flight; its direct buffer is never reused until MediaPipe calls success/error.
 */
class PosePipeline(
    context: Context,
    private val config: PosePipelineConfig,
    private val onResult: (ValidatedPoseFrameResult) -> Unit,
    private val onMetrics: (PosePipelineMetrics) -> Unit = {},
    private val onError: (Throwable) -> Unit = {}
) : AutoCloseable {
    private data class PendingFrame(
        val image: MPImage,
        val frame: PoseFrameMetadata,
        val sourceOrder: com.example.footworkai.camera.CameraChannelOrder,
        val captureTimestampNs: Long,
        val submittedTimestampNs: Long
    )

    private val closed = AtomicBoolean(false)
    private val detectorClosed = AtomicBoolean(false)
    private val frameInFlight = AtomicBoolean(false)
    private val lastTimestampMs = AtomicLong(0L)
    private val attempts = AtomicInteger(0)
    private val results = AtomicInteger(0)
    private val dropped = AtomicInteger(0)
    private val converter = RgbaFrameConverter(config.initialInputMaxSide)
    private val adaptiveInput = AdaptiveInputSizeController(
        converter = converter,
        initialMaxSide = config.initialInputMaxSide,
        fallbackMaxSide = config.fallbackInputMaxSide
    )
    private val performance = PosePipelinePerformance()

    @Volatile private var pending: PendingFrame? = null
    @Volatile private var closeWhenIdle = false

    private val landmarker = PoseLandmarker.createFromOptions(
        context.applicationContext,
        PoseLandmarker.PoseLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath(config.modelAssetPath).build())
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumPoses(1)
            .setMinPoseDetectionConfidence(config.minDetectionConfidence)
            .setMinPosePresenceConfidence(config.minPresenceConfidence)
            .setMinTrackingConfidence(config.minTrackingConfidence)
            .setResultListener { result, _ -> handleResult(result) }
            .setErrorListener(::handleError)
            .build()
    )

    init {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "PosePipeline initialized: ${config.modelAssetPath}, LIVE_STREAM, CPU")
        }
    }

    fun process(image: ImageProxy, cameraTransform: CameraFrameTransform?) {
        if (closed.get()) {
            image.close()
            return
        }
        if (!frameInFlight.compareAndSet(false, true)) {
            dropped.incrementAndGet()
            image.close()
            publishMetrics()
            return
        }

        try {
            val conversionStartedNs = System.nanoTime()
            val rgba = converter.convert(image, image.imageInfo.rotationDegrees)
            val conversionMs = (System.nanoTime() - conversionStartedNs) / NANOS_PER_MILLISECOND
            performance.recordConversion(conversionMs)
            val submittedNs = System.nanoTime()
            val mpImage = ByteBufferImageBuilder(
                rgba.buffer,
                rgba.width,
                rgba.height,
                MPImage.IMAGE_FORMAT_RGBA
            ).build()
            pending = PendingFrame(
                image = mpImage,
                frame = PoseFrameMetadata(
                    processedWidth = rgba.width,
                    processedHeight = rgba.height,
                    rotationDegrees = image.imageInfo.rotationDegrees,
                    cameraTransform = cameraTransform
                ),
                sourceOrder = rgba.sourceOrder,
                captureTimestampNs = image.imageInfo.timestamp,
                submittedTimestampNs = submittedNs
            )
            attempts.incrementAndGet()
            landmarker.detectAsync(
                mpImage,
                ImageProcessingOptions.builder().setRotationDegrees(0).build(),
                nextTimestampMs()
            )
        } catch (error: Throwable) {
            Log.e(TAG, "PosePipeline frame submission failed", error)
            releaseInFlight()
            onError(error)
        } finally {
            // CameraX ownership ends here; MediaPipe owns only the copied RGBA buffer.
            image.close()
        }
    }

    private fun handleResult(result: PoseLandmarkerResult) {
        val submitted = pending
        try {
            val callbackNs = System.nanoTime()
            val body = result.landmarks().firstOrNull().orEmpty()
            val raw = RawPoseFrameResult(
                bodyCount = result.landmarks().size,
                rawLandmarkCount = body.size,
                landmarks = body.map { landmark ->
                    PosePoint(
                        x = landmark.x(),
                        y = landmark.y(),
                        z = landmark.z(),
                        visibility = landmark.visibility().orElse(1f),
                        presence = landmark.presence().orElse(1f)
                    )
                },
                frame = submitted?.frame ?: return,
                sourceChannelOrder = submitted.sourceOrder,
                captureTimestampNs = submitted.captureTimestampNs,
                submittedTimestampNs = submitted.submittedTimestampNs,
                callbackTimestampNs = callbackNs
            )
            performance.recordResult(
                inferenceMs = (callbackNs - raw.submittedTimestampNs) / NANOS_PER_MILLISECOND,
                endToEndMs = (callbackNs - raw.captureTimestampNs)
                    .takeIf { it >= 0L }
                    ?.div(NANOS_PER_MILLISECOND)
                    ?: (callbackNs - raw.submittedTimestampNs) / NANOS_PER_MILLISECOND
            )
            results.incrementAndGet()
            adaptiveInput.onResult()
            onResult(PoseResultValidator.validate(raw))
            publishMetrics()
        } catch (error: Throwable) {
            Log.e(TAG, "PosePipeline result processing failed", error)
            onError(error)
        } finally {
            releaseInFlight()
        }
    }

    private fun handleError(error: Throwable) {
        Log.e(TAG, "PosePipeline MediaPipe error", error)
        releaseInFlight()
        onError(error)
    }

    private fun publishMetrics() {
        performance.publishIfDue { snapshot ->
            onMetrics(
                PosePipelineMetrics(
                    attempts = attempts.get(),
                    results = results.get(),
                    droppedFrames = dropped.get(),
                    inferenceFps = snapshot.fps,
                    averageInferenceLatencyMs = snapshot.averageInferenceMs,
                    p95InferenceLatencyMs = snapshot.p95InferenceMs,
                    averageConversionMs = snapshot.averageConversionMs,
                    p95ConversionMs = snapshot.p95ConversionMs,
                    averageEndToEndLatencyMs = snapshot.averageEndToEndMs,
                    p95EndToEndLatencyMs = snapshot.p95EndToEndMs,
                    inputMaxSide = adaptiveInput.currentMaxSide
                )
            )
        }
    }

    private fun releaseInFlight() {
        pending?.image?.close()
        pending = null
        frameInFlight.set(false)
        if (closeWhenIdle) closeLandmarker()
    }

    override fun close() {
        closed.set(true)
        if (frameInFlight.get()) closeWhenIdle = true else closeLandmarker()
    }

    private fun closeLandmarker() {
        if (detectorClosed.compareAndSet(false, true)) landmarker.close()
    }

    private fun nextTimestampMs(): Long {
        while (true) {
            val previous = lastTimestampMs.get()
            val next = maxOf(SystemClock.uptimeMillis(), previous + 1L)
            if (lastTimestampMs.compareAndSet(previous, next)) return next
        }
    }

    private companion object {
        const val TAG = "FootworkPose"
        const val NANOS_PER_MILLISECOND = 1_000_000f
    }
}

private data class PipelinePerformanceSnapshot(
    val fps: Float,
    val averageInferenceMs: Float,
    val p95InferenceMs: Float,
    val averageConversionMs: Float,
    val p95ConversionMs: Float,
    val averageEndToEndMs: Float,
    val p95EndToEndMs: Float
)

private class PosePipelinePerformance {
    private val lock = Any()
    private val resultTimesNs = ArrayDeque<Long>()
    private val inferenceMs = ArrayDeque<Float>()
    private val conversionMs = ArrayDeque<Float>()
    private val endToEndMs = ArrayDeque<Float>()
    private var lastPublishNs = 0L

    fun recordConversion(value: Float) = synchronized(lock) { conversionMs.addSample(value) }

    fun recordResult(inferenceMs: Float, endToEndMs: Float) = synchronized(lock) {
        val now = System.nanoTime()
        resultTimesNs.addLast(now)
        while (resultTimesNs.isNotEmpty() && now - resultTimesNs.first() > FPS_WINDOW_NS) resultTimesNs.removeFirst()
        this.inferenceMs.addSample(inferenceMs)
        this.endToEndMs.addSample(endToEndMs)
    }

    fun publishIfDue(publish: (PipelinePerformanceSnapshot) -> Unit) {
        val snapshot = synchronized(lock) {
            val now = System.nanoTime()
            if (now - lastPublishNs < PUBLISH_INTERVAL_NS) return
            lastPublishNs = now
            PipelinePerformanceSnapshot(
                fps = if (resultTimesNs.size < 2) 0f else (resultTimesNs.size - 1) * 1_000_000_000f /
                    (resultTimesNs.last() - resultTimesNs.first()).coerceAtLeast(1L),
                averageInferenceMs = inferenceMs.averageValue(),
                p95InferenceMs = inferenceMs.p95Value(),
                averageConversionMs = conversionMs.averageValue(),
                p95ConversionMs = conversionMs.p95Value(),
                averageEndToEndMs = endToEndMs.averageValue(),
                p95EndToEndMs = endToEndMs.p95Value()
            )
        }
        publish(snapshot)
    }

    private fun ArrayDeque<Float>.addSample(value: Float) {
        addLast(value)
        while (size > SAMPLE_COUNT) removeFirst()
    }
    private fun ArrayDeque<Float>.averageValue(): Float = if (isEmpty()) 0f else average().toFloat()
    private fun ArrayDeque<Float>.p95Value(): Float = if (isEmpty()) 0f else sorted()[((size - 1) * 0.95f).toInt()]

    private companion object {
        const val FPS_WINDOW_NS = 2_000_000_000L
        const val PUBLISH_INTERVAL_NS = 250_000_000L
        const val SAMPLE_COUNT = 120
    }
}
