package com.example.footworkai.camera

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer

class RgbaRotationTest {
    @Test
    fun copiesArgbWithPaddingForEveryRotation() {
        val source = createPlane(
            width = 3,
            height = 2,
            rowStride = 16,
            order = CameraChannelOrder.ARGB
        )

        assertArrayEquals(
            intArrayOf(0, 1, 2, 3, 4, 5),
            copyIds(source, 3, 2, 16, CameraChannelOrder.ARGB, 0)
        )
        assertArrayEquals(
            intArrayOf(3, 0, 4, 1, 5, 2),
            copyIds(source, 3, 2, 16, CameraChannelOrder.ARGB, 90)
        )
        assertArrayEquals(
            intArrayOf(5, 4, 3, 2, 1, 0),
            copyIds(source, 3, 2, 16, CameraChannelOrder.ARGB, 180)
        )
        assertArrayEquals(
            intArrayOf(2, 5, 1, 4, 0, 3),
            copyIds(source, 3, 2, 16, CameraChannelOrder.ARGB, 270)
        )
    }

    @Test
    fun respectsCropAndRgbaChannelOrder() {
        val rowStride = 20
        val source = createPlane(
            width = 4,
            height = 3,
            rowStride = rowStride,
            order = CameraChannelOrder.RGBA
        )
        val output = RgbaPixelCopier().copy(
            input = source,
            cropLeft = 1,
            cropTop = 1,
            sourceWidth = 2,
            sourceHeight = 2,
            scaledWidth = 2,
            scaledHeight = 2,
            rotationDegrees = 0,
            rowStride = rowStride,
            pixelStride = 4,
            order = CameraChannelOrder.RGBA
        )

        assertArrayEquals(intArrayOf(5, 6, 9, 10), rgbaIds(output, 4))
        assertRgbaPixel(output, pixel = 0, id = 5)
    }

    @Test
    fun usesCachedNearestNeighborLookupWhenDownscaling() {
        val source = createPlane(
            width = 4,
            height = 4,
            rowStride = 16,
            order = CameraChannelOrder.ARGB
        )
        val output = RgbaPixelCopier().copy(
            input = source,
            cropLeft = 0,
            cropTop = 0,
            sourceWidth = 4,
            sourceHeight = 4,
            scaledWidth = 2,
            scaledHeight = 2,
            rotationDegrees = 0,
            rowStride = 16,
            pixelStride = 4,
            order = CameraChannelOrder.ARGB
        )

        assertArrayEquals(intArrayOf(0, 2, 8, 10), rgbaIds(output, 4))
    }

    private fun copyIds(
        source: ByteBuffer,
        width: Int,
        height: Int,
        rowStride: Int,
        order: CameraChannelOrder,
        rotation: Int
    ): IntArray {
        source.position(0)
        val output = RgbaPixelCopier().copy(
            input = source,
            cropLeft = 0,
            cropTop = 0,
            sourceWidth = width,
            sourceHeight = height,
            scaledWidth = width,
            scaledHeight = height,
            rotationDegrees = rotation,
            rowStride = rowStride,
            pixelStride = 4,
            order = order
        )
        return rgbaIds(output, width * height)
    }

    private fun createPlane(
        width: Int,
        height: Int,
        rowStride: Int,
        order: CameraChannelOrder
    ): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(rowStride * height)
        repeat(height) { y ->
            repeat(width) { x ->
                val id = y * width + x
                val offset = y * rowStride + x * 4
                if (order == CameraChannelOrder.ARGB) {
                    buffer.put(offset, 0xFF.toByte())
                    buffer.put(offset + 1, id.toByte())
                    buffer.put(offset + 2, (id + 40).toByte())
                    buffer.put(offset + 3, (id + 80).toByte())
                } else {
                    buffer.put(offset, id.toByte())
                    buffer.put(offset + 1, (id + 40).toByte())
                    buffer.put(offset + 2, (id + 80).toByte())
                    buffer.put(offset + 3, 0xFF.toByte())
                }
            }
        }
        return buffer
    }

    private fun rgbaIds(output: ByteArray, pixelCount: Int): IntArray =
        IntArray(pixelCount) { index -> output[index * 4].toInt() and 0xFF }

    private fun assertRgbaPixel(output: ByteArray, pixel: Int, id: Int) {
        val offset = pixel * 4
        assertEquals(id, output[offset].toInt() and 0xFF)
        assertEquals(id + 40, output[offset + 1].toInt() and 0xFF)
        assertEquals(id + 80, output[offset + 2].toInt() and 0xFF)
        assertEquals(255, output[offset + 3].toInt() and 0xFF)
    }
}
