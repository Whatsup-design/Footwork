package com.example.footworkai.pose

/**
 * The only landmark-to-screen projection in the app.
 *
 * Contract:
 * - PosePoint x/y are normalized against MediaPipe's rotated, cropped input.
 * - This mapper converts the rotated coordinates back to raw crop pixels exactly once.
 * - CameraFrameTransform maps raw crop pixels to PreviewView pixels.
 * - CameraX owns crop, PreviewView rotation, FILL_CENTER and front-camera mirroring.
 */
object OverlayMapper {
    data class ScreenPoint(val x: Float, val y: Float)

    fun map(
        point: PosePoint,
        frame: PoseFrameMetadata,
        canvasWidth: Float,
        canvasHeight: Float
    ): ScreenPoint? {
        val transform = frame.cameraTransform ?: return null
        if (
            transform.rotatedWidth <= 0 ||
            transform.rotatedHeight <= 0 ||
            transform.previewWidth <= 0 ||
            transform.previewHeight <= 0 ||
            canvasWidth <= 0f ||
            canvasHeight <= 0f
        ) {
            return null
        }

        val rotatedX = point.x * transform.rotatedWidth
        val rotatedY = point.y * transform.rotatedHeight
        val raw = rotatedToRawCrop(
            x = rotatedX,
            y = rotatedY,
            rawWidth = transform.cropWidth.toFloat(),
            rawHeight = transform.cropHeight.toFloat(),
            rotationDegrees = transform.rotationDegrees
        ) ?: return null
        val mapped = transform.matrix.map(raw.x, raw.y) ?: return null
        val canvasX = mapped.first * canvasWidth / transform.previewWidth
        val canvasY = mapped.second * canvasHeight / transform.previewHeight
        return if (
            canvasX.isFinite() && canvasY.isFinite() &&
            canvasX in 0f..canvasWidth &&
            canvasY in 0f..canvasHeight
        ) {
            ScreenPoint(canvasX, canvasY)
        } else {
            null
        }
    }

    internal fun rotatedToRawCrop(
        x: Float,
        y: Float,
        rawWidth: Float,
        rawHeight: Float,
        rotationDegrees: Int
    ): ScreenPoint? {
        if (!x.isFinite() || !y.isFinite() || rawWidth <= 0f || rawHeight <= 0f) return null
        return when ((rotationDegrees % 360 + 360) % 360) {
            0 -> ScreenPoint(x, y)
            90 -> ScreenPoint(y, rawHeight - x)
            180 -> ScreenPoint(rawWidth - x, rawHeight - y)
            270 -> ScreenPoint(rawWidth - y, x)
            else -> null
        }
    }
}
