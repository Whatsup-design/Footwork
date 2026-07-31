package com.example.footworkai.feature.skeletontest

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import android.util.Log
import com.example.footworkai.BuildConfig
import com.example.footworkai.pose.OverlayMapper
import com.example.footworkai.pose.PoseSkeletonConnections
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.atan2
import kotlin.math.roundToInt

enum class SkeletonOverlayMode { LEFT_HIP, POINTS_WITH_INDEX, SKELETON }

@Composable
fun SkeletonTestOverlay(
    result: SkeletonTestResult?,
    modifier: Modifier = Modifier,
    mode: SkeletonOverlayMode = SkeletonOverlayMode.SKELETON,
    confidenceFilterEnabled: Boolean = true,
    showDebugLabels: Boolean = false,
    measurements: CameraTestOverlayMeasurements = CameraTestOverlayMeasurements(),
    measurementConfig: OverlayMeasurementsConfig = OverlayMeasurementsConfig(),
    onDrawFps: (Float) -> Unit = {}
) {
    val drawTracker = remember { DrawFpsTracker() }
    val latestOnDrawFps = rememberUpdatedState(onDrawFps)
    val indexPaint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 24f
            isAntiAlias = true
            setShadowLayer(4f, 1f, 1f, android.graphics.Color.BLACK)
        }
    }
    val measurementPaint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 28f
            isAntiAlias = true
            setShadowLayer(3f, 1f, 1f, android.graphics.Color.BLACK)
        }
    }
    Canvas(modifier) {
        val data = result ?: return@Canvas
        val transform = data.frame.cameraTransform ?: return@Canvas
        if (transform.rotatedWidth <= 0 || transform.rotatedHeight <= 0) return@Canvas

        // MediaPipe coordinates are normalized in the rotated analysis crop. CameraX's immutable
        // matrix maps those rotated crop pixels directly into PreviewView coordinates, including
        // the front-camera mirror and FILL_CENTER crop.
        val points = data.landmarks.mapNotNull { (index, landmark) ->
            if (mode == SkeletonOverlayMode.LEFT_HIP && index != LEFT_HIP_INDEX) {
                return@mapNotNull null
            }
            if (
                confidenceFilterEnabled &&
                minOf(landmark.visibility, landmark.presence) < MIN_DRAW_CONFIDENCE
            ) {
                return@mapNotNull null
            }
            OverlayMapper.map(landmark, data.frame, size.width, size.height)?.let {
                index to Offset(it.x, it.y)
            }
        }.toMap()
        val drawNumber = overlayDrawCount.incrementAndGet()
        drawTracker.onDraw()?.let(latestOnDrawFps.value)
        if (BuildConfig.DEBUG && (drawNumber == 1 || drawNumber % LOG_EVERY_DRAWS == 0)) {
            Log.d(
                OVERLAY_TAG,
                "Canvas draw: canvas=${size.width}x${size.height}, " +
                    "processed=${data.frame.processedWidth}x${data.frame.processedHeight}, " +
                    "crop=${transform.cropWidth}x${transform.cropHeight}, points=${points.size}, " +
                    "connections=${PoseSkeletonConnections.count { points[it.first] != null && points[it.second] != null }}"
            )
        }

        if (mode == SkeletonOverlayMode.SKELETON) {
            PoseSkeletonConnections.forEach { (from, to) ->
                val start = points[from] ?: return@forEach
                val end = points[to] ?: return@forEach
                drawLine(
                    color = Color(0xFF00F5A0),
                    start = start,
                    end = end,
                    strokeWidth = 7f,
                    cap = StrokeCap.Round
                )
            }
        }
        points.forEach { (index, point) ->
            if (point.x in 0f..size.width && point.y in 0f..size.height) {
                drawCircle(Color.White, radius = 8f, center = point)
                drawCircle(Color(0xFF006CFF), radius = 5f, center = point)
                if (mode != SkeletonOverlayMode.SKELETON) {
                    drawContext.canvas.nativeCanvas.drawText(
                        index.toString(),
                        point.x + 10f,
                        point.y - 10f,
                        indexPaint
                    )
                }
            }
        }
        if (mode == SkeletonOverlayMode.SKELETON) {
            fun drawMeasurementLabel(text: String, anchor: Offset, yOffset: Float = -18f) {
                val x = anchor.x + 12f
                val y = anchor.y + yOffset
                if (x !in 0f..size.width || y !in 0f..size.height) return
                val width = measurementPaint.measureText(text)
                if (measurementConfig.showMeasurementBackgrounds) {
                    drawRoundRect(
                        color = Color(0xCC0A1A2F),
                        topLeft = Offset((x - 5f).coerceAtLeast(0f), (y - 30f).coerceAtLeast(0f)),
                        size = Size((width + 10f).coerceAtMost(size.width - x + 5f), 36f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f)
                    )
                }
                drawContext.canvas.nativeCanvas.drawText(text, x, y, measurementPaint)
            }

            measurements.footDistance?.let { foot ->
                val left = points[LEFT_ANKLE_INDEX]
                val right = points[RIGHT_ANKLE_INDEX]
                if (left != null && right != null) {
                    drawLine(Color(0xFFFFC857), left, right, strokeWidth = 5f, cap = StrokeCap.Round)
                    val midpoint = Offset((left.x + right.x) / 2f, (left.y + right.y) / 2f)
                    foot.measurementText(measurementConfig)?.let { drawMeasurementLabel(it, midpoint, -12f) }
                }
            }
            measurements.jointAngles.forEach { measurement ->
                val joint = points[measurement.jointIndex] ?: return@forEach
                if (measurementConfig.showAngleArcs) {
                    val a = points[measurement.pointAIndex]
                    val c = points[measurement.pointCIndex]
                    if (a != null && c != null) {
                        val start = Math.toDegrees(atan2((a.y - joint.y).toDouble(), (a.x - joint.x).toDouble())).toFloat()
                        val end = Math.toDegrees(atan2((c.y - joint.y).toDouble(), (c.x - joint.x).toDouble())).toFloat()
                        val sweep = ((end - start + 540f) % 360f) - 180f
                        drawArc(
                            color = Color(0xFFFF8C42),
                            startAngle = start,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = Offset(joint.x - ANGLE_ARC_RADIUS, joint.y - ANGLE_ARC_RADIUS),
                            size = Size(ANGLE_ARC_RADIUS * 2f, ANGLE_ARC_RADIUS * 2f),
                            style = Stroke(width = 3f)
                        )
                    }
                }
                drawMeasurementLabel(measurement.angleText(measurementConfig.showDecimalValues), joint)
            }
        }
        if (showDebugLabels && mode == SkeletonOverlayMode.SKELETON) {
            DEBUG_LABELS.forEach { (index, label) ->
                points[index]?.let { point ->
                    drawContext.canvas.nativeCanvas.drawText(
                        label,
                        point.x + 10f,
                        point.y - 10f,
                        indexPaint
                    )
                }
            }
        }
        // Keep LEFT_HIP distinct during real-device alignment verification.
        points[LEFT_HIP_INDEX]?.let { leftHip ->
            if (leftHip.x in 0f..size.width && leftHip.y in 0f..size.height) {
                drawCircle(Color.Yellow, radius = 15f, center = leftHip)
            }
        }
    }
}

private class DrawFpsTracker {
    private var windowStartNs = System.nanoTime()
    private var frames = 0

    fun onDraw(): Float? {
        frames++
        val now = System.nanoTime()
        val elapsed = now - windowStartNs
        if (elapsed < FPS_WINDOW_NS) return null
        val fps = frames * 1_000_000_000f / elapsed
        frames = 0
        windowStartNs = now
        return fps
    }

    private companion object {
        const val FPS_WINDOW_NS = 1_000_000_000L
    }
}

private const val OVERLAY_TAG = "FootworkOverlay"
private const val LOG_EVERY_DRAWS = 30
private const val MIN_DRAW_CONFIDENCE = 0.2f
private const val LEFT_HIP_INDEX = 23
private const val LEFT_ANKLE_INDEX = 27
private const val RIGHT_ANKLE_INDEX = 28
private const val ANGLE_ARC_RADIUS = 28f
private val overlayDrawCount = AtomicInteger(0)
private val DEBUG_LABELS = mapOf(25 to "LK", 26 to "RK", 27 to "LA", 28 to "RA", 23 to "LH", 24 to "RH")

private fun JointAngleMeasurement.angleText(decimals: Boolean): String =
    if (decimals) "%.1f°".format(angleDegrees) else "${angleDegrees.roundToInt()}°"

private fun FootDistanceMeasurement.measurementText(config: OverlayMeasurementsConfig): String? = when (config.footDistanceFormat) {
    FootDistanceFormat.NORMALIZED -> normalizedDistance?.let { "Feet: %.3f".format(it) }
    FootDistanceFormat.BODY_RATIO -> bodyNormalizedRatio?.let { "Feet/%s: %.2f×".format(referenceType?.label(), it) }
    FootDistanceFormat.BOTH -> when {
        normalizedDistance != null && bodyNormalizedRatio != null -> "Feet: %.3f • %.2f×".format(normalizedDistance, bodyNormalizedRatio)
        normalizedDistance != null -> "Feet: %.3f".format(normalizedDistance)
        else -> null
    }
}

private fun BodyReferenceType?.label(): String = when (this) {
    BodyReferenceType.SHOULDER_WIDTH -> "shoulder"
    BodyReferenceType.HIP_WIDTH -> "hip"
    null -> "body"
}
