package com.example.footworkai.pose

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import android.util.Log
import com.example.footworkai.BuildConfig
import java.util.concurrent.atomic.AtomicInteger

@Composable
fun PoseOverlay(data: PoseLandmarkData?, modifier: Modifier = Modifier) {
    val labelPaint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 28f
            isAntiAlias = true
            setShadowLayer(5f, 1f, 1f, android.graphics.Color.BLACK)
        }
    }
    Canvas(modifier) {
        if (data == null) return@Canvas
        val drawCount = overlayDrawCount.incrementAndGet()
        if (BuildConfig.DEBUG && drawCount % LOG_EVERY_DRAWS == 0) {
            Log.d(TAG, "Canvas drawing skeleton with ${data.landmarks.size} landmarks")
        }

        val transform = data.frame.cameraTransform ?: return@Canvas
        if (transform.rotatedWidth <= 0 || transform.rotatedHeight <= 0) return@Canvas
        val connections = listOf(
            PoseLandmark.LEFT_SHOULDER to PoseLandmark.LEFT_HIP,
            PoseLandmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_HIP,
            PoseLandmark.LEFT_HIP to PoseLandmark.LEFT_KNEE,
            PoseLandmark.RIGHT_HIP to PoseLandmark.RIGHT_KNEE,
            PoseLandmark.LEFT_KNEE to PoseLandmark.LEFT_ANKLE,
            PoseLandmark.RIGHT_KNEE to PoseLandmark.RIGHT_ANKLE,
            PoseLandmark.LEFT_SHOULDER to PoseLandmark.RIGHT_SHOULDER,
            PoseLandmark.LEFT_HIP to PoseLandmark.RIGHT_HIP
        )
        val points = data.landmarks.mapNotNull { (landmark, point) ->
            OverlayMapper.map(point, data.frame, size.width, size.height)?.let {
                landmark to Offset(it.x, it.y)
            }
        }.toMap()
        connections.forEach { (from, to) ->
            val start = points[from] ?: return@forEach
            val end = points[to] ?: return@forEach
            drawLine(Color(0xFF55D6BE), start, end, strokeWidth = 5f, cap = StrokeCap.Round)
        }
        val labels = mapOf(
            PoseLandmark.LEFT_SHOULDER to "11 L Shoulder", PoseLandmark.RIGHT_SHOULDER to "12 R Shoulder",
            PoseLandmark.LEFT_HIP to "23 L Hip", PoseLandmark.RIGHT_HIP to "24 R Hip",
            PoseLandmark.LEFT_KNEE to "25 L Knee", PoseLandmark.RIGHT_KNEE to "26 R Knee",
            PoseLandmark.LEFT_ANKLE to "27 L Ankle", PoseLandmark.RIGHT_ANKLE to "28 R Ankle"
        )
        points.forEach { (landmark, point) ->
            drawCircle(Color.White, radius = 9f, center = point)
            drawCircle(Color(0xFF3DA5FF), radius = 6f, center = point, style = Stroke(2f))
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawText(
                    labels.getValue(landmark),
                    point.x + 12f,
                    point.y - 12f,
                    labelPaint
                )
            }
        }
    }
}

private const val TAG = "FootworkPose"
private const val LOG_EVERY_DRAWS = 30
private val overlayDrawCount = AtomicInteger(0)
