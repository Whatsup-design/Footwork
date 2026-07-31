package com.example.footworkai.feature.skeletontest

import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.camera.core.ImageProxy
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.footworkai.camera.CameraFrameInfo
import com.example.footworkai.camera.CameraPreview
import com.example.footworkai.BuildConfig
import com.example.footworkai.pose.PoseLandmark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference

/**
 * A deliberately minimal diagnostic screen. It does no scoring or posture analysis: its only
 * responsibility is to prove the CameraX -> MediaPipe -> Compose skeleton path on a real device.
 */
@Composable
fun SkeletonTestScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var detector by remember { mutableStateOf<SkeletonTestDetector?>(null) }
    var result by remember { mutableStateOf<SkeletonTestResult?>(null) }
    var cameraFrames by remember { mutableIntStateOf(0) }
    var cameraFps by remember { mutableFloatStateOf(0f) }
    var canvasFps by remember { mutableFloatStateOf(0f) }
    var metrics by remember { mutableStateOf(SkeletonInferenceMetrics()) }
    var latestFrame by remember { mutableStateOf<CameraFrameInfo?>(null) }
    var status by remember { mutableStateOf(SkeletonDetectorStatus.LOADING_MODEL) }
    var error by remember { mutableStateOf<String?>(null) }
    var overlayMode by remember { mutableStateOf(SkeletonOverlayMode.SKELETON) }
    var smoothingEnabled by remember { mutableStateOf(true) }
    var confidenceFilterEnabled by remember { mutableStateOf(true) }
    var debugPanelVisible by remember { mutableStateOf(true) }
    var showMetricsConfig by remember { mutableStateOf(false) }
    var bodyMetrics by remember { mutableStateOf<CameraTestMetrics?>(null) }
    var overlayMeasurements by remember { mutableStateOf(CameraTestOverlayMeasurements()) }
    var lastMetricsUiUpdateMs by remember { mutableStateOf(0L) }
    val metricsAnalyzer = remember { CameraTestMetricsAnalyzer() }
    val overlayMeasurementAnalyzer = remember { CameraTestOverlayMeasurementAnalyzer() }
    val debugConfig = CameraTestDebugPreferences.config
    val latestOverlayConfig = remember { AtomicReference(debugConfig.overlayMeasurements) }
    val latestConfidenceFilter = remember { AtomicReference(confidenceFilterEnabled) }
    SideEffect {
        latestOverlayConfig.set(debugConfig.overlayMeasurements)
        latestConfidenceFilter.set(confidenceFilterEnabled)
    }

    LaunchedEffect(Unit) {
        status = SkeletonDetectorStatus.LOADING_MODEL
        try {
            detector = withContext(Dispatchers.Default) {
                SkeletonTestDetector(
                    context = context.applicationContext,
                    onStatus = { status = it },
                    onResult = { data ->
                        result = data
                        val analyzed = metricsAnalyzer.analyze(
                            timestampMs = data.timestampMs,
                            rawLandmarks = data.rawLandmarks,
                            smoothedLandmarks = data.smoothedLandmarks
                        )
                        // Skeleton state stays at inference rate. Text is deliberately capped at
                        // 8 Hz so the panel cannot steal render time from the overlay.
                        if (!analyzed.hasPose || data.timestampMs - lastMetricsUiUpdateMs >= METRICS_UI_INTERVAL_MS) {
                            bodyMetrics = analyzed
                            lastMetricsUiUpdateMs = data.timestampMs
                        }
                        overlayMeasurements = overlayMeasurementAnalyzer.analyze(
                            landmarks = data.landmarks,
                            config = latestOverlayConfig.get(),
                            enforceConfidence = latestConfidenceFilter.get()
                        )
                        if (BuildConfig.DEBUG) {
                            Log.d(
                                UI_TAG,
                                "UI received result: bodies=${data.bodyCount}, landmarks=${data.landmarks.size}"
                            )
                        }
                    },
                    onMetrics = { metrics = it },
                    onError = { throwable -> error = throwable.message ?: "MediaPipe error" }
                )
            }
            status = SkeletonDetectorStatus.READY
        } catch (throwable: Throwable) {
            status = SkeletonDetectorStatus.ERROR
            error = "Model initialization failed: ${throwable.message ?: throwable::class.java.simpleName}"
        }
    }
    // Keying this effect by detector used to close the newly-created instance during the
    // null -> ready recomposition. Keep one screen-scoped disposer instead.
    DisposableEffect(Unit) { onDispose { detector?.close(); metricsAnalyzer.reset() } }
    LaunchedEffect(detector, smoothingEnabled) {
        detector?.setSmoothingEnabled(smoothingEnabled)
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CameraPreview(
            onFrame = { image: ImageProxy, transform ->
                val activeDetector = detector
                if (activeDetector != null && transform != null) {
                    activeDetector.process(image, transform)
                } else {
                    image.close()
                }
            },
            modifier = Modifier.fillMaxSize(),
            onFrameReceived = { info ->
                if (info.number == 1 || info.number % UI_FRAME_UPDATE_INTERVAL == 0) {
                    mainHandler.post {
                        cameraFrames = info.number
                        cameraFps = info.cameraFps
                        latestFrame = info
                    }
                }
            },
            onCameraError = { throwable ->
                mainHandler.post {
                    status = SkeletonDetectorStatus.ERROR
                    error = "Camera error: ${throwable.message ?: throwable::class.java.simpleName}"
                }
            }
        )
        // It is intentionally declared after CameraPreview so the Canvas is always the top layer.
        SkeletonTestOverlay(
            result = result,
            modifier = Modifier.fillMaxSize(),
            mode = overlayMode,
            confidenceFilterEnabled = confidenceFilterEnabled,
            showDebugLabels = debugConfig.showOverlayLabels,
            measurements = overlayMeasurements,
            measurementConfig = debugConfig.overlayMeasurements,
            onDrawFps = { canvasFps = it }
        )

        if (debugPanelVisible) {
            Column(
                modifier = Modifier.align(Alignment.TopCenter).padding(16.dp)
                    .fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)).padding(14.dp)
                    .heightIn(max = 470.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Camera Skeleton Test", style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { showMetricsConfig = true }) { Text("Metrics") }
                        Button(onClick = { debugPanelVisible = false }) { Text("Hide") }
                    }
                }
            Text(
                text = status.label(),
                color = if (status == SkeletonDetectorStatus.BODY_DETECTED) MaterialTheme.colorScheme.primary
                else if (status == SkeletonDetectorStatus.ERROR) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            if (CameraTestMetricGroup.PIPELINE_PERFORMANCE in debugConfig.visibleGroups) {
                PipelinePerformancePanel(cameraFrames, cameraFps, canvasFps, metrics)
            }
            Text(
                "Bodies: ${result?.bodyCount ?: 0}  •  MediaPipe: ${result?.rawLandmarkCount ?: 0}/33  •  " +
                    "Valid coordinates: ${result?.landmarks?.size ?: 0}",
                style = MaterialTheme.typography.labelMedium
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SkeletonOverlayMode.entries.forEach { candidate ->
                    FilterChip(
                        selected = overlayMode == candidate,
                        onClick = { overlayMode = candidate },
                        label = { Text(candidate.label()) }
                    )
                }
                FilterChip(
                    selected = smoothingEnabled,
                    onClick = { smoothingEnabled = !smoothingEnabled },
                    label = { Text("Smooth") }
                )
                FilterChip(
                    selected = confidenceFilterEnabled,
                    onClick = { confidenceFilterEnabled = !confidenceFilterEnabled },
                    label = { Text("Confidence") }
                )
            }
            CameraTestMetricGroups(bodyMetrics, debugConfig)
            result?.let {
                Text(
                    "Pixel conversion: ${it.sourceChannelOrder} → RGBA",
                    style = MaterialTheme.typography.labelSmall
                )
            }
            latestFrame?.let { frame ->
                Text(
                    "Input: ${frame.width}×${frame.height}, ${frame.format.formatName()}, rot=${frame.rotationDegrees}°, " +
                        "planes=${frame.planeCount}, row=${frame.rowStride}, pixel=${frame.pixelStride}",
                    style = MaterialTheme.typography.labelSmall
                )
                frame.transform?.let { transform ->
                    Text(
                        "Crop: (${transform.cropLeft},${transform.cropTop}) " +
                            "${transform.cropWidth}×${transform.cropHeight}  •  " +
                            "Preview: ${transform.previewWidth}×${transform.previewHeight}  •  " +
                            "Transform: CAMERAX",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        "Matrix: ${transform.matrix.compactString()}",
                        style = MaterialTheme.typography.labelSmall
                    )
                } ?: Text(
                    "Transform: waiting for PreviewView output",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(onClick = onBack, modifier = Modifier.align(Alignment.End)) { Text("Back") }
            }
        } else {
            Button(
                onClick = { debugPanelVisible = true },
                modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)
            ) { Text("Show debug") }
        }

        Text(
            "Stand 2–3 m away and keep shoulders, hips, knees and ankles in frame.",
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp)
                .clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)).padding(12.dp),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodySmall
        )
    }
    if (showMetricsConfig) {
        MetricsConfigurationSheet(
            config = debugConfig,
            onConfigChange = { CameraTestDebugPreferences.config = it },
            onDismiss = { showMetricsConfig = false }
        )
    }
}

@Composable
private fun PipelinePerformancePanel(cameraFrames: Int, cameraFps: Float, canvasFps: Float, metrics: SkeletonInferenceMetrics) {
    Text("Pipeline performance", style = MaterialTheme.typography.titleSmall)
    Text("Camera: $cameraFrames (${cameraFps.oneDecimal()} FPS) • Canvas: ${canvasFps.oneDecimal()} FPS", style = MaterialTheme.typography.labelMedium)
    Text("Attempts: ${metrics.attempts} • Results: ${metrics.results} • Dropped: ${metrics.droppedFrames}", style = MaterialTheme.typography.labelMedium)
    Text("AI: ${metrics.inferenceFps.oneDecimal()} FPS • inference avg/p95: ${metrics.averageLatencyMs.oneDecimal()}/${metrics.p95LatencyMs.oneDecimal()} ms", style = MaterialTheme.typography.labelMedium)
    Text("Convert avg/p95: ${metrics.averageConversionMs.oneDecimal()}/${metrics.p95ConversionMs.oneDecimal()} ms • input: ${metrics.inputMaxSide}px", style = MaterialTheme.typography.labelMedium)
    Text("End-to-end avg/p95: ${metrics.averageEndToEndLatencyMs.oneDecimal()}/${metrics.p95EndToEndLatencyMs.oneDecimal()} ms", style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun CameraTestMetricGroups(metrics: CameraTestMetrics?, config: CameraTestDebugConfig) {
    val raw = metrics?.raw ?: CameraTestMetricValues()
    val smooth = metrics?.smoothed
    if (CameraTestMetricGroup.JOINT_ANGLES in config.visibleGroups) MetricSection("Joint angles") {
        MetricValueLine("Left knee", raw.leftKneeAngleDeg, smooth?.leftKneeAngleDeg, config.metricMode, "°", 1)
        MetricValueLine("Right knee", raw.rightKneeAngleDeg, smooth?.rightKneeAngleDeg, config.metricMode, "°", 1)
        MetricValueLine("Body lean (+: right)", raw.bodyLeanDeg, smooth?.bodyLeanDeg, config.metricMode, "°", 1)
    }
    if (CameraTestMetricGroup.BODY_DIMENSIONS in config.visibleGroups) MetricSection("Body dimensions (normalized image space)") {
        MetricValueLine("Foot width", raw.ankleDistanceNormalized, smooth?.ankleDistanceNormalized, config.metricMode, " frame", 3)
        MetricValueLine("Foot/body ratio", raw.ankleDistanceBodyNormalized, smooth?.ankleDistanceBodyNormalized, config.metricMode, "", 3)
        MetricValueLine("Shoulder width", raw.shoulderWidthNormalized, smooth?.shoulderWidthNormalized, config.metricMode, "", 3)
        MetricValueLine("Hip width", raw.hipWidthNormalized, smooth?.hipWidthNormalized, config.metricMode, "", 3)
    }
    if (CameraTestMetricGroup.BODY_POSITION in config.visibleGroups) MetricSection("Body position (Y: smaller = higher)") {
        MetricValueLine("Hip center X", raw.hipCenterX, smooth?.hipCenterX, config.metricMode, "", 3)
        MetricValueLine("Hip center Y", raw.hipCenterY, smooth?.hipCenterY, config.metricMode, "", 3)
        MetricValueLine("Hip vertical body ratio", raw.hipVerticalBodyRelative, smooth?.hipVerticalBodyRelative, config.metricMode, "", 3)
        MetricValueLine("Shoulder center X", raw.shoulderCenterX, smooth?.shoulderCenterX, config.metricMode, "", 3)
    }
    if (CameraTestMetricGroup.LANDMARK_POSITIONS in config.visibleGroups) MetricSection("Landmark positions") {
        LandmarkPositionLines("Left ankle", raw.leftAnkle, smooth?.leftAnkle, config.metricMode)
        LandmarkPositionLines("Right ankle", raw.rightAnkle, smooth?.rightAnkle, config.metricMode)
    }
    if (CameraTestMetricGroup.LANDMARK_CONFIDENCE in config.visibleGroups) MetricSection("Core landmark confidence (raw)") {
        PoseLandmark.entries.forEach { landmark ->
            val confidence = raw.coreLandmarkConfidence[landmark]
            Text("${landmark.name}: vis ${confidence?.visibility.confidence()} • pres ${confidence?.presence.confidence()}", style = MaterialTheme.typography.labelSmall)
        }
    }
    if (CameraTestMetricGroup.STABILITY in config.visibleGroups) MetricSection("Stability diagnostics (rolling 1 s)") {
        MetricValueLine("Hip center X SD", raw.stability.hipCenterXStandardDeviation, smooth?.stability?.hipCenterXStandardDeviation, config.metricMode, "", 3)
        MetricValueLine("Hip center Y SD", raw.stability.hipCenterYStandardDeviation, smooth?.stability?.hipCenterYStandardDeviation, config.metricMode, "", 3)
        MetricValueLine("Left knee SD", raw.stability.leftKneeAngleStandardDeviation, smooth?.stability?.leftKneeAngleStandardDeviation, config.metricMode, "°", 1)
        MetricValueLine("Right knee SD", raw.stability.rightKneeAngleStandardDeviation, smooth?.stability?.rightKneeAngleStandardDeviation, config.metricMode, "°", 1)
        MetricValueLine("Lean SD", raw.stability.bodyLeanAngleStandardDeviation, smooth?.stability?.bodyLeanAngleStandardDeviation, config.metricMode, "°", 1)
    }
}

@Composable
private fun MetricSection(title: String, content: @Composable () -> Unit) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }
}

@Composable
private fun LandmarkPositionLines(label: String, raw: LandmarkMetric?, smooth: LandmarkMetric?, mode: CameraTestMetricMode) {
    MetricValueLine("$label X", raw?.x, smooth?.x, mode, "", 3)
    MetricValueLine("$label Y", raw?.y, smooth?.y, mode, "", 3)
    if (mode != CameraTestMetricMode.SMOOTHED) Text("$label vis ${raw?.visibility.confidence()} • pres ${raw?.presence.confidence()}", style = MaterialTheme.typography.labelSmall)
}

@Composable
private fun MetricValueLine(label: String, raw: Float?, smooth: Float?, mode: CameraTestMetricMode, unit: String, decimals: Int) {
    val text = when (mode) {
        CameraTestMetricMode.RAW -> "$label: ${raw.metric(decimals)}$unit"
        CameraTestMetricMode.SMOOTHED -> "$label: ${smooth.metric(decimals)}$unit"
        CameraTestMetricMode.BOTH -> "$label: Raw ${raw.metric(decimals)}$unit • Smooth ${smooth.metric(decimals)}$unit"
    }
    Text(text, style = MaterialTheme.typography.labelSmall)
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun MetricsConfigurationSheet(config: CameraTestDebugConfig, onConfigChange: (CameraTestDebugConfig) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp).verticalScroll(rememberScrollState())) {
            Text("Debug metrics", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onConfigChange(config.copy(visibleGroups = CameraTestMetricGroup.entries.toSet())) }) { Text("Show all") }
                TextButton(onClick = { onConfigChange(config.copy(visibleGroups = emptySet())) }) { Text("Hide all") }
                TextButton(onClick = { onConfigChange(CameraTestDebugConfig()) }) { Text("Reset defaults") }
            }
            Text("Value source", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CameraTestMetricMode.entries.forEach { mode ->
                    FilterChip(selected = config.metricMode == mode, onClick = { onConfigChange(config.copy(metricMode = mode)) }, label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) })
                }
            }
            CameraTestMetricGroup.entries.forEach { group ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = group in config.visibleGroups, onCheckedChange = { checked -> onConfigChange(config.copy(visibleGroups = if (checked) config.visibleGroups + group else config.visibleGroups - group)) })
                    Text(group.title)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = config.showOverlayLabels, onCheckedChange = { onConfigChange(config.copy(showOverlayLabels = it)) })
                Text("Overlay labels (LK, RK, LA, RA, LH, RH)")
            }
            OverlayMeasurementsSection(config, onConfigChange)
            Text("Raw values are normalized image coordinates, not centimetres.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun OverlayMeasurementsSection(config: CameraTestDebugConfig, onConfigChange: (CameraTestDebugConfig) -> Unit) {
    val overlay = config.overlayMeasurements
    fun update(value: OverlayMeasurementsConfig) = onConfigChange(config.copy(overlayMeasurements = value))
    Text("Overlay measurements", style = MaterialTheme.typography.titleMedium)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = overlay.showJointAngles, onCheckedChange = { update(overlay.copy(showJointAngles = it)) })
        Text("Show joint angles")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = overlay.showFootDistance, onCheckedChange = { update(overlay.copy(showFootDistance = it)) })
        Text("Show foot-distance measurement")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = overlay.showAngleArcs, onCheckedChange = { update(overlay.copy(showAngleArcs = it)) })
        Text("Show angle arcs")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = overlay.showMeasurementBackgrounds, onCheckedChange = { update(overlay.copy(showMeasurementBackgrounds = it)) })
        Text("Show measurement backgrounds")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = overlay.showDecimalValues, onCheckedChange = { update(overlay.copy(showDecimalValues = it)) })
        Text("Show decimal values")
    }
    Text("Foot-distance format", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FootDistanceFormat.entries.forEach { format ->
            FilterChip(
                selected = overlay.footDistanceFormat == format,
                onClick = { update(overlay.copy(footDistanceFormat = format)) },
                label = { Text(format.label()) }
            )
        }
    }
    Text("Individual joints", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = { update(overlay.selectAllJoints()) }) { Text("All") }
        TextButton(onClick = { update(overlay.clearJoints()) }) { Text("Clear") }
        TextButton(onClick = { update(overlay.lowerBodyOnly()) }) { Text("Lower") }
        TextButton(onClick = { update(overlay.upperBodyOnly()) }) { Text("Upper") }
    }
    OverlayJoint.entries.forEach { joint ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = joint in overlay.selectedJoints,
                onCheckedChange = { checked ->
                    update(overlay.copy(selectedJoints = if (checked) overlay.selectedJoints + joint else overlay.selectedJoints - joint))
                }
            )
            Text(joint.label)
        }
    }
}

private fun SkeletonDetectorStatus.label(): String = when (this) {
    SkeletonDetectorStatus.LOADING_MODEL -> "MediaPipe: loading model…"
    SkeletonDetectorStatus.READY -> "MediaPipe: ready — waiting for camera frame"
    SkeletonDetectorStatus.PROCESSING -> "MediaPipe: processing"
    SkeletonDetectorStatus.NO_BODY -> "MediaPipe: frame processed — no body"
    SkeletonDetectorStatus.BODY_DETECTED -> "MediaPipe: BODY DETECTED"
    SkeletonDetectorStatus.ERROR -> "MediaPipe: ERROR"
}

private fun Int.formatName(): String =
    if (this == PixelFormat.RGBA_8888) "RGBA_8888" else "format=$this"

private fun Float.oneDecimal(): String = "%.1f".format(this)

private fun Float?.metric(decimals: Int): String =
    if (this == null || !isFinite()) "—" else "%.${decimals}f".format(this)

private fun Float?.confidence(): String =
    if (this == null || !isFinite()) "—" else "%.2f".format(this)

private fun FootDistanceFormat.label(): String = when (this) {
    FootDistanceFormat.NORMALIZED -> "Normalized"
    FootDistanceFormat.BODY_RATIO -> "Body ratio"
    FootDistanceFormat.BOTH -> "Both"
}

private fun SkeletonOverlayMode.label(): String = when (this) {
    SkeletonOverlayMode.LEFT_HIP -> "Left hip"
    SkeletonOverlayMode.POINTS_WITH_INDEX -> "Points + index"
    SkeletonOverlayMode.SKELETON -> "Skeleton"
}

private const val UI_TAG = "FootworkUI"
private const val UI_FRAME_UPDATE_INTERVAL = 8
private const val METRICS_UI_INTERVAL_MS = 125L
