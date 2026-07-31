package com.example.footworkai.camera

/**
 * One-way mobile fallback: after a complete two-second result window below the FPS target,
 * reduce only the analysis input. Preview resolution is unaffected and resolution never oscillates.
 */
class AdaptiveInputSizeController(
    private val converter: RgbaFrameConverter,
    initialMaxSide: Int = 640,
    private val fallbackMaxSide: Int = 480,
    private val minimumFps: Float = 20f
) {
    @Volatile
    var currentMaxSide: Int = initialMaxSide
        private set

    private var windowStartNs = 0L
    private var resultCount = 0

    @Synchronized
    fun onResult(nowNs: Long = System.nanoTime()): Boolean {
        if (currentMaxSide <= fallbackMaxSide) return false
        if (windowStartNs == 0L) {
            windowStartNs = nowNs
            resultCount = 1
            return false
        }
        resultCount++
        val elapsedNs = nowNs - windowStartNs
        if (elapsedNs < WINDOW_NS) return false
        val fps = (resultCount - 1) * 1_000_000_000f / elapsedNs.coerceAtLeast(1L)
        windowStartNs = nowNs
        resultCount = 1
        if (fps >= minimumFps) return false

        currentMaxSide = fallbackMaxSide
        converter.setMaxInputSide(fallbackMaxSide)
        return true
    }

    private companion object {
        const val WINDOW_NS = 2_000_000_000L
    }
}
