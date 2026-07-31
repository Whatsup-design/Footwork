package com.example.footworkai.pose

import kotlin.math.PI
import kotlin.math.abs

/**
 * Timestamp-aware One Euro filter. It removes landmark jitter while retaining fast body motion.
 * One instance can smooth either all 33 test points or the eight Ready Position points.
 */
class PoseSmoother<K>(
    // Tuned for live sports feedback. The previous 1.7 Hz baseline was visually smooth but
    // retained slow body movement for several frames. These values preserve jitter reduction
    // while allowing a pose to catch up within roughly 2–3 inference frames on a 20 FPS phone.
    private val minCutoff: Float = 4.5f,
    private val beta: Float = 0.8f,
    private val derivativeCutoff: Float = 1.5f,
    private val resetAfterMs: Long = 300L
) {
    private data class AxisState(
        val raw: Float,
        val filtered: Float,
        val filteredDerivative: Float
    )

    private data class PointState(
        val x: AxisState,
        val y: AxisState,
        val z: AxisState
    )

    private var states = emptyMap<K, PointState>()
    private var lastTimestampMs: Long? = null

    fun filter(points: Map<K, PosePoint>, timestampMs: Long): Map<K, PosePoint> {
        val previousTimestamp = lastTimestampMs
        if (points.isEmpty() ||
            previousTimestamp == null ||
            timestampMs <= previousTimestamp ||
            timestampMs - previousTimestamp > resetAfterMs
        ) {
            reset()
            if (points.isEmpty()) return emptyMap()
            states = points.mapValues { (_, point) -> point.toState() }
            lastTimestampMs = timestampMs
            return points
        }

        val deltaSeconds = ((timestampMs - previousTimestamp) / 1_000f).coerceIn(0.001f, 0.1f)
        val nextStates = HashMap<K, PointState>(points.size)
        val filteredPoints = HashMap<K, PosePoint>(points.size)
        points.forEach { (key, point) ->
            val previous = states[key]
            if (previous == null) {
                nextStates[key] = point.toState()
                filteredPoints[key] = point
            } else {
                val x = filterAxis(point.x, previous.x, deltaSeconds)
                val y = filterAxis(point.y, previous.y, deltaSeconds)
                val z = filterAxis(point.z, previous.z, deltaSeconds)
                nextStates[key] = PointState(x, y, z)
                filteredPoints[key] = point.copy(x = x.filtered, y = y.filtered, z = z.filtered)
            }
        }
        states = nextStates
        lastTimestampMs = timestampMs
        return filteredPoints
    }

    fun noteNoPose(timestampMs: Long) {
        val last = lastTimestampMs
        if (last != null && timestampMs - last > resetAfterMs) reset()
    }

    fun reset() {
        states = emptyMap()
        lastTimestampMs = null
    }

    private fun filterAxis(value: Float, previous: AxisState, deltaSeconds: Float): AxisState {
        val derivative = (value - previous.raw) / deltaSeconds
        val derivativeAlpha = alpha(derivativeCutoff, deltaSeconds)
        val filteredDerivative =
            derivativeAlpha * derivative + (1f - derivativeAlpha) * previous.filteredDerivative
        val cutoff = minCutoff + beta * abs(filteredDerivative)
        val valueAlpha = alpha(cutoff, deltaSeconds)
        val filtered = valueAlpha * value + (1f - valueAlpha) * previous.filtered
        return AxisState(value, filtered, filteredDerivative)
    }

    private fun alpha(cutoff: Float, deltaSeconds: Float): Float {
        val timeConstant = 1f / (2f * PI.toFloat() * cutoff.coerceAtLeast(0.001f))
        return 1f / (1f + timeConstant / deltaSeconds)
    }

    private fun PosePoint.toState() = PointState(
        AxisState(x, x, 0f),
        AxisState(y, y, 0f),
        AxisState(z, z, 0f)
    )
}
