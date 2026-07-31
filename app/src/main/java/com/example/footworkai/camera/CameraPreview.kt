package com.example.footworkai.camera

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.view.PreviewView
import androidx.camera.view.TransformExperimental
import androidx.camera.view.transform.CoordinateTransform
import androidx.camera.view.transform.ImageProxyTransformFactory
import androidx.camera.view.transform.OutputTransform
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.footworkai.BuildConfig
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

/** Immutable transform from a rotated ImageAnalysis crop to PreviewView pixels. */
data class CameraFrameTransform(
    val cropLeft: Int,
    val cropTop: Int,
    val cropWidth: Int,
    val cropHeight: Int,
    val rotatedWidth: Int,
    val rotatedHeight: Int,
    val previewWidth: Int,
    val previewHeight: Int,
    val rotationDegrees: Int,
    val matrix: Matrix3x3
)

data class Matrix3x3(
    val scaleX: Float,
    val skewX: Float,
    val translateX: Float,
    val skewY: Float,
    val scaleY: Float,
    val translateY: Float,
    val perspective0: Float,
    val perspective1: Float,
    val perspective2: Float
) {
    fun map(x: Float, y: Float): Pair<Float, Float>? {
        val denominator = perspective0 * x + perspective1 * y + perspective2
        if (!denominator.isFinite() || denominator == 0f) return null
        val mappedX = (scaleX * x + skewX * y + translateX) / denominator
        val mappedY = (skewY * x + scaleY * y + translateY) / denominator
        return if (mappedX.isFinite() && mappedY.isFinite()) mappedX to mappedY else null
    }

    fun compactString(): String =
        "[%.3f %.3f %.1f; %.3f %.3f %.1f; %.4f %.4f %.2f]".format(
            scaleX, skewX, translateX,
            skewY, scaleY, translateY,
            perspective0, perspective1, perspective2
        )

    companion object {
        fun from(matrix: Matrix): Matrix3x3 {
            val values = FloatArray(9)
            matrix.getValues(values)
            return Matrix3x3(
                scaleX = values[Matrix.MSCALE_X],
                skewX = values[Matrix.MSKEW_X],
                translateX = values[Matrix.MTRANS_X],
                skewY = values[Matrix.MSKEW_Y],
                scaleY = values[Matrix.MSCALE_Y],
                translateY = values[Matrix.MTRANS_Y],
                perspective0 = values[Matrix.MPERSP_0],
                perspective1 = values[Matrix.MPERSP_1],
                perspective2 = values[Matrix.MPERSP_2]
            )
        }
    }
}

data class CameraFrameInfo(
    val number: Int,
    val width: Int,
    val height: Int,
    val format: Int,
    val rotationDegrees: Int,
    val planeCount: Int,
    val rowStride: Int,
    val pixelStride: Int,
    val cameraFps: Float,
    val transform: CameraFrameTransform?
)

@Composable
@androidx.annotation.OptIn(markerClass = [TransformExperimental::class])
fun CameraPreview(
    onFrame: (ImageProxy, CameraFrameTransform?) -> Unit,
    modifier: Modifier = Modifier,
    onFrameReceived: (CameraFrameInfo) -> Unit = {},
    onCameraError: (Throwable) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }
    if (!granted) {
        Box(modifier.background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) { Text("Camera permission is required") }
        return
    }
    val manager = remember(context) { CameraManager(context.applicationContext) }
    // AndroidView.factory runs before the async PoseDetector is ready. Keep a stable CameraX
    // analyzer, but update the lambda it forwards frames to after every recomposition.
    val latestAnalyzer = remember { AtomicReference(onFrame) }
    val latestFrameObserver = remember { AtomicReference(onFrameReceived) }
    val latestCameraError = remember { AtomicReference(onCameraError) }
    val frameCount = remember { AtomicInteger(0) }
    val previewViewRef = remember { AtomicReference<PreviewView?>(null) }
    val previewTransformRef = remember { AtomicReference<PreviewOutputSnapshot?>(null) }
    val transformRefreshPending = remember { AtomicBoolean(false) }
    val transformFactory = remember {
        ImageProxyTransformFactory().apply {
            isUsingCropRect = true
            // MediaPipe returns coordinates in the image after ImageProcessingOptions rotation.
            // OverlayMapper converts them back to this raw crop coordinate system exactly once.
            isUsingRotationDegrees = false
        }
    }
    val fpsTracker = remember { CameraFpsTracker() }
    SideEffect {
        latestAnalyzer.set(onFrame)
        latestFrameObserver.set(onFrameReceived)
        latestCameraError.set(onCameraError)
    }
    val stableAnalyzer = remember {
        ImageAnalysis.Analyzer { image ->
            val count = frameCount.incrementAndGet()
            val plane = image.planes.firstOrNull()
            val previewView = previewViewRef.get()
            if (previewView != null &&
                (previewTransformRef.get() == null || count % TRANSFORM_REFRESH_INTERVAL == 0)
            ) {
                requestPreviewTransform(
                    previewView = previewView,
                    destination = previewTransformRef,
                    refreshPending = transformRefreshPending
                )
            }
            val transform = previewTransformRef.get()?.let { previewSnapshot ->
                createFrameTransform(image, previewSnapshot, transformFactory)
            }
            latestFrameObserver.get().invoke(
                CameraFrameInfo(
                    number = count,
                    width = image.width,
                    height = image.height,
                    format = image.format,
                    rotationDegrees = image.imageInfo.rotationDegrees,
                    planeCount = image.planes.size,
                    rowStride = plane?.rowStride ?: 0,
                    pixelStride = plane?.pixelStride ?: 0,
                    cameraFps = fpsTracker.onFrame(),
                    transform = transform
                )
            )
            if (BuildConfig.DEBUG && (count == 1 || count % LOG_EVERY_FRAMES == 0)) {
                Log.d(
                    TAG,
                    "Camera frame $count: ${image.width}x${image.height}, format=${image.format}, " +
                        "rotation=${image.imageInfo.rotationDegrees}, planes=${image.planes.size}"
                )
            }
            latestAnalyzer.get().invoke(image, transform)
        }
    }
    AndroidView(
        modifier = modifier,
        factory = {
            PreviewView(it).apply {
                // TextureView keeps Compose controls above the camera surface and touchable.
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
                previewViewRef.set(this)
                // viewPort is available only after PreviewView has a non-zero layout size.
                addOnLayoutChangeListener(object : android.view.View.OnLayoutChangeListener {
                    private var bound = false

                    override fun onLayoutChange(
                        view: android.view.View,
                        left: Int,
                        top: Int,
                        right: Int,
                        bottom: Int,
                        oldLeft: Int,
                        oldTop: Int,
                        oldRight: Int,
                        oldBottom: Int
                    ) {
                        if (bound || right <= left || bottom <= top) return
                        bound = true
                        removeOnLayoutChangeListener(this)
                        manager.bind(
                            owner = lifecycleOwner,
                            previewView = this@apply,
                            onFrame = stableAnalyzer,
                            onError = { error -> latestCameraError.get().invoke(error) }
                        )
                    }
                })
            }
        }
    )
    DisposableEffect(manager) {
        onDispose {
            previewViewRef.set(null)
            previewTransformRef.set(null)
            manager.unbind()
        }
    }
}

@androidx.annotation.OptIn(markerClass = [TransformExperimental::class])
private fun createFrameTransform(
    image: ImageProxy,
    preview: PreviewOutputSnapshot,
    factory: ImageProxyTransformFactory
): CameraFrameTransform? = try {
    val crop = image.cropRect
    val rotation = image.imageInfo.rotationDegrees
    val rotatedWidth = if (rotation == 90 || rotation == 270) crop.height() else crop.width()
    val rotatedHeight = if (rotation == 90 || rotation == 270) crop.width() else crop.height()
    val coordinateTransform = CoordinateTransform(
        factory.getOutputTransform(image),
        preview.outputTransform
    )
    val matrix = Matrix()
    coordinateTransform.transform(matrix)
    CameraFrameTransform(
        cropLeft = crop.left,
        cropTop = crop.top,
        cropWidth = crop.width(),
        cropHeight = crop.height(),
        rotatedWidth = rotatedWidth,
        rotatedHeight = rotatedHeight,
        previewWidth = preview.width,
        previewHeight = preview.height,
        rotationDegrees = rotation,
        matrix = Matrix3x3.from(matrix)
    )
} catch (error: Throwable) {
    if (BuildConfig.DEBUG) Log.w(TAG, "CameraX coordinate transform unavailable", error)
    null
}

@TransformExperimental
private data class PreviewOutputSnapshot(
    val outputTransform: OutputTransform,
    val width: Int,
    val height: Int
)

@androidx.annotation.OptIn(markerClass = [TransformExperimental::class])
private fun requestPreviewTransform(
    previewView: PreviewView,
    destination: AtomicReference<PreviewOutputSnapshot?>,
    refreshPending: AtomicBoolean
) {
    if (!refreshPending.compareAndSet(false, true)) return
    previewView.post {
        try {
            previewView.outputTransform?.let { outputTransform ->
                destination.set(
                    PreviewOutputSnapshot(
                        outputTransform = outputTransform,
                        width = previewView.width,
                        height = previewView.height
                    )
                )
            }
        } finally {
            refreshPending.set(false)
        }
    }
}

private class CameraFpsTracker {
    private var windowStartNs = System.nanoTime()
    private var frames = 0
    private var lastFps = 0f

    fun onFrame(): Float {
        frames++
        val now = System.nanoTime()
        val elapsed = now - windowStartNs
        if (elapsed >= 1_000_000_000L) {
            lastFps = frames * 1_000_000_000f / elapsed
            frames = 0
            windowStartNs = now
        }
        return (lastFps * 10f).roundToInt() / 10f
    }
}

private const val TAG = "FootworkCamera"
private const val LOG_EVERY_FRAMES = 30
private const val TRANSFORM_REFRESH_INTERVAL = 30
