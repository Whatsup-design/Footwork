package com.example.footworkai.camera

import android.content.Context
import android.util.Log
import android.util.Size
import com.example.footworkai.BuildConfig
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Binds the front CameraX preview and frame analysis to a lifecycle. */
class CameraManager(private val context: Context) {
    private var provider: ProcessCameraProvider? = null
    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    fun bind(
        owner: LifecycleOwner,
        previewView: PreviewView,
        onFrame: ImageAnalysis.Analyzer,
        onError: (Throwable) -> Unit
    ) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val cameraProvider = future.get()
                provider = cameraProvider
                val preview = Preview.Builder().build()
                    .also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(ANALYSIS_RESOLUTION_SELECTOR)
                    // Pose Landmarker accepts RGBA input. Requesting it here avoids passing YUV
                    // ImageProxy data into MediaPipe and avoids a per-frame Bitmap conversion.
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { it.setAnalyzer(cameraExecutor, onFrame) }
                val viewPort = requireNotNull(previewView.viewPort) {
                    "PreviewView must be laid out before CameraX binding"
                }
                val useCaseGroup = UseCaseGroup.Builder()
                    .setViewPort(viewPort)
                    .addUseCase(preview)
                    .addUseCase(analysis)
                    .build()
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, useCaseGroup)
                if (BuildConfig.DEBUG) {
                    Log.d(
                        TAG,
                        "Front camera bound with shared ViewPort ${viewPort.aspectRatio} " +
                            "rotation=${viewPort.rotation}"
                    )
                }
            } catch (error: Throwable) {
                Log.e(TAG, "CameraX binding failed", error)
                onError(error)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun unbind() {
        provider?.unbindAll()
        cameraExecutor.shutdown()
    }
}

private const val TAG = "FootworkCamera"
private val ANALYSIS_SIZE = Size(640, 480)
private val ANALYSIS_RESOLUTION_SELECTOR = ResolutionSelector.Builder()
    .setResolutionStrategy(
        ResolutionStrategy(
            ANALYSIS_SIZE,
            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
        )
    )
    .build()
