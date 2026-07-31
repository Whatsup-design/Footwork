package com.example.footworkai.pose

import com.example.footworkai.camera.CameraFrameTransform
import com.example.footworkai.camera.Matrix3x3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OverlayMapperTest {
    private val identity = Matrix3x3(
        scaleX = 1f,
        skewX = 0f,
        translateX = 0f,
        skewY = 0f,
        scaleY = 1f,
        translateY = 0f,
        perspective0 = 0f,
        perspective1 = 0f,
        perspective2 = 1f
    )

    private val frame = PoseFrameMetadata(
        processedWidth = 640,
        processedHeight = 480,
        rotationDegrees = 0,
        cameraTransform = CameraFrameTransform(
            cropLeft = 0,
            cropTop = 0,
            cropWidth = 640,
            cropHeight = 480,
            rotatedWidth = 640,
            rotatedHeight = 480,
            previewWidth = 640,
            previewHeight = 480,
            rotationDegrees = 0,
            matrix = identity
        )
    )

    @Test
    fun mapsNormalizedRotatedCropToCanvasOnce() {
        val mapped = OverlayMapper.map(PosePoint(0.25f, 0.5f), frame, 640f, 480f)

        assertEquals(160f, mapped?.x ?: Float.NaN, 0f)
        assertEquals(240f, mapped?.y ?: Float.NaN, 0f)
    }

    @Test
    fun rejectsProjectedPointOutsideCanvas() {
        assertNull(OverlayMapper.map(PosePoint(2f, 0.5f), frame, 640f, 480f))
    }

    @Test
    fun convertsClockwise90ResultBackToRawCropOnce() {
        val raw = OverlayMapper.rotatedToRawCrop(
            x = 100f,
            y = 200f,
            rawWidth = 640f,
            rawHeight = 480f,
            rotationDegrees = 90
        )

        assertEquals(200f, raw?.x ?: Float.NaN, 0f)
        assertEquals(380f, raw?.y ?: Float.NaN, 0f)
    }

    @Test
    fun convertsClockwise270ResultBackToRawCropOnce() {
        val raw = OverlayMapper.rotatedToRawCrop(
            x = 100f,
            y = 200f,
            rawWidth = 640f,
            rawHeight = 480f,
            rotationDegrees = 270
        )

        assertEquals(440f, raw?.x ?: Float.NaN, 0f)
        assertEquals(100f, raw?.y ?: Float.NaN, 0f)
    }
}
