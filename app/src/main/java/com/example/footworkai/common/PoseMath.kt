package com.example.footworkai.common

import com.example.footworkai.pose.PosePoint
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

fun distance(a: PosePoint, b: PosePoint): Float = hypot(a.x - b.x, a.y - b.y)

fun angle(a: PosePoint, vertex: PosePoint, c: PosePoint): Float {
    val abX = a.x - vertex.x
    val abY = a.y - vertex.y
    val cbX = c.x - vertex.x
    val cbY = c.y - vertex.y
    val denominator = hypot(abX, abY) * hypot(cbX, cbY)
    if (denominator == 0f) return 0f
    val cosine = ((abX * cbX + abY * cbY) / denominator).coerceIn(-1f, 1f)
    return Math.toDegrees(acos(cosine).toDouble()).toFloat()
}

/** Safe angle at [vertex]. Returns null instead of inventing a value for invalid geometry. */
fun angleOrNull(a: PosePoint, vertex: PosePoint, c: PosePoint): Float? {
    val abX = a.x - vertex.x
    val abY = a.y - vertex.y
    val cbX = c.x - vertex.x
    val cbY = c.y - vertex.y
    val denominator = hypot(abX, abY) * hypot(cbX, cbY)
    if (!denominator.isFinite() || denominator <= 0f) return null
    val cosine = (abX * cbX + abY * cbY) / denominator
    if (!cosine.isFinite()) return null
    return Math.toDegrees(acos(cosine.coerceIn(-1f, 1f)).toDouble())
        .toFloat()
        .takeIf { it.isFinite() && it in 0f..180f }
}

/** Safe normalized-image distance. It never implies a physical unit such as centimetres. */
fun distanceOrNull(a: PosePoint, b: PosePoint): Float? =
    hypot(a.x - b.x, a.y - b.y).takeIf { it.isFinite() }

fun midpoint(a: PosePoint, b: PosePoint): PosePoint = PosePoint((a.x + b.x) / 2f, (a.y + b.y) / 2f, (a.z + b.z) / 2f)

/** Angle of a torso axis relative to the image's vertical axis, in degrees. */
fun angleFromVertical(top: PosePoint, bottom: PosePoint): Float =
    Math.toDegrees(atan2(kotlin.math.abs(bottom.x - top.x), kotlin.math.abs(bottom.y - top.y)).toDouble()).toFloat()

/**
 * Body sway combines endpoint displacement and the positional variance of the hip center.
 * The result is in normalized image-coordinate units.
 */
fun bodySway(points: List<PosePoint>): Float {
    if (points.size < 2) return 0f
    val meanX = points.map { it.x }.average().toFloat()
    val meanY = points.map { it.y }.average().toFloat()
    val variance = points.map { (it.x - meanX) * (it.x - meanX) + (it.y - meanY) * (it.y - meanY) }.average().toFloat()
    return sqrt(variance) + distance(points.first(), points.last())
}

fun standardDeviation(values: List<Float>): Float {
    if (values.size < 2) return 0f
    val mean = values.average().toFloat()
    return sqrt(values.map { (it - mean) * (it - mean) }.average()).toFloat()
}
