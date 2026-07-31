package com.example.footworkai.feature.readyposition

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import com.example.footworkai.pose.OverlayMapper
import com.example.footworkai.pose.PoseSkeletonConnections
import kotlin.math.roundToInt

@Composable
fun ReadyPositionOverlay(evaluation: ReadyPositionFrameEvaluation?, modifier: Modifier = Modifier) {
    val paint = remember {
        android.graphics.Paint().apply { color = android.graphics.Color.WHITE; textSize = 28f; isAntiAlias = true; setShadowLayer(4f, 1f, 1f, android.graphics.Color.BLACK) }
    }
    Canvas(modifier) {
        val data = evaluation ?: return@Canvas
        val frame = data.frame ?: return@Canvas
        val points = data.landmarks.mapNotNull { (index, point) -> OverlayMapper.map(point, frame, size.width, size.height)?.let { index to Offset(it.x, it.y) } }.toMap()
        fun color(status: ReadyMetricStatus) = when (status) {
            ReadyMetricStatus.GOOD -> Color(0xFF28D17C)
            ReadyMetricStatus.TOO_LOW, ReadyMetricStatus.TOO_HIGH -> Color(0xFFFF4D5F)
            ReadyMetricStatus.UNAVAILABLE -> Color(0xFF9AA4B2)
        }
        fun connectionColor(from: Int, to: Int): Color = when {
            from in setOf(23, 25, 27) && to in setOf(23, 25, 27) -> color(data.leftKnee.status)
            from in setOf(24, 26, 28) && to in setOf(24, 26, 28) -> color(data.rightKnee.status)
            else -> Color(0xFFB8D8F0)
        }
        PoseSkeletonConnections.forEach { (from, to) ->
            val start = points[from] ?: return@forEach; val end = points[to] ?: return@forEach
            drawLine(connectionColor(from, to), start, end, strokeWidth = 6f, cap = StrokeCap.Round)
        }
        points.forEach { (index, point) ->
            val pointColor = when (index) {
                25 -> color(data.leftKnee.status); 26 -> color(data.rightKnee.status)
                27, 28 -> color(data.stanceWidth.status)
                else -> Color.White
            }
            drawCircle(pointColor, 7f, point)
        }
        fun label(text: String, anchor: Offset, tone: Color) {
            if (anchor.x !in 0f..size.width || anchor.y !in 0f..size.height) return
            val x = anchor.x + 10f; val y = anchor.y - 14f; val width = paint.measureText(text)
            drawRoundRect(Color(0xCC081521), Offset((x - 5f).coerceAtLeast(0f), (y - 30f).coerceAtLeast(0f)), Size((width + 10f).coerceAtMost(size.width - x + 5f), 36f), androidx.compose.ui.geometry.CornerRadius(8f, 8f))
            paint.color = tone.toArgb()
            drawContext.canvas.nativeCanvas.drawText(text, x, y, paint)
        }
        points[25]?.let { label("L ${data.leftKnee.value.degrees()}", it, color(data.leftKnee.status)) }
        points[26]?.let { label("R ${data.rightKnee.value.degrees()}", it, color(data.rightKnee.status)) }
        val leftAnkle = points[27]; val rightAnkle = points[28]
        if (leftAnkle != null && rightAnkle != null) {
            val tone = color(data.stanceWidth.status); drawLine(tone, leftAnkle, rightAnkle, 5f, StrokeCap.Round)
            label("Feet ${data.stanceWidth.value.ratio()}", Offset((leftAnkle.x + rightAnkle.x) / 2f, (leftAnkle.y + rightAnkle.y) / 2f), tone)
        }
        val shoulder = midpoint(points[11], points[12]); val hip = midpoint(points[23], points[24]); val ankle = midpoint(leftAnkle, rightAnkle)
        if (shoulder != null && hip != null) {
            val tone = color(data.bodyLean.status); drawLine(tone, shoulder, hip, 4f, StrokeCap.Round)
            label("Lean ${data.bodyLean.value.signedDegrees()}", Offset((shoulder.x + hip.x) / 2f, (shoulder.y + hip.y) / 2f), tone)
        }
        if (hip != null && ankle != null) {
            val tone = color(data.balance.status); drawLine(tone, hip, ankle, 3f, StrokeCap.Round)
            drawCircle(tone, 9f, hip); drawCircle(tone, 8f, ankle)
            label("Balance ${data.balance.value.ratio()}", hip, tone)
        }
        label("Sym ${data.kneeSymmetry.value.degrees()}", Offset(size.width - 150f, 80f), color(data.kneeSymmetry.status))
    }
}

private fun midpoint(a: Offset?, b: Offset?): Offset? = if (a == null || b == null) null else Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
private fun Float?.degrees() = if (this == null || !isFinite()) "—" else "${roundToInt()}°"
private fun Float?.signedDegrees() = if (this == null || !isFinite()) "—" else "%+.0f°".format(this)
private fun Float?.ratio() = if (this == null || !isFinite()) "—" else "%.2f×".format(this)
private fun Color.toArgb() = android.graphics.Color.argb((alpha * 255).roundToInt(), (red * 255).roundToInt(), (green * 255).roundToInt(), (blue * 255).roundToInt())
