package com.example.footworkai.camera

import android.graphics.PixelFormat
import androidx.camera.core.ImageProxy
import java.nio.ByteBuffer

enum class CameraChannelOrder { ARGB, RGBA }

data class RgbaFrameBuffer(
    val buffer: ByteBuffer,
    val width: Int,
    val height: Int,
    val sourceOrder: CameraChannelOrder
)

/**
 * Copies CameraX pixels into a reusable, physically-rotated RGBA buffer.
 *
 * The hot path performs no per-pixel division, coordinate packing, random direct-buffer reads or
 * allocations. It bulk-copies one source row, then fuses downscale, channel reorder and rotation.
 */
class RgbaFrameConverter(initialMaxInputSide: Int = 640) {
    @Volatile private var maxInputSide = initialMaxInputSide
    private var reusableBuffer: ByteBuffer? = null
    private var detectedOrder: CameraChannelOrder? = null
    private val pixelCopier = RgbaPixelCopier()

    init {
        require(initialMaxInputSide > 0)
    }

    fun setMaxInputSide(value: Int) {
        require(value > 0)
        maxInputSide = value
    }

    fun convert(image: ImageProxy, rotationDegrees: Int = 0): RgbaFrameBuffer {
        require(image.format == PixelFormat.RGBA_8888) {
            "Expected CameraX RGBA_8888 (${PixelFormat.RGBA_8888}), received ${image.format}"
        }
        val plane = image.planes.singleOrNull() ?: error("Expected one CameraX RGBA plane")
        require(plane.pixelStride >= RGBA_BYTES) {
            "Invalid RGBA pixel stride: ${plane.pixelStride}"
        }

        val crop = image.cropRect
        val sourceWidth = crop.width()
        val sourceHeight = crop.height()
        val scale = minOf(1f, maxInputSide.toFloat() / maxOf(sourceWidth, sourceHeight))
        val scaledWidth = (sourceWidth * scale).toInt().coerceAtLeast(1)
        val scaledHeight = (sourceHeight * scale).toInt().coerceAtLeast(1)
        val rotation = normalizeQuarterTurn(rotationDegrees)
        val outputWidth = if (rotation.isQuarterTurn()) scaledHeight else scaledWidth
        val outputHeight = if (rotation.isQuarterTurn()) scaledWidth else scaledHeight
        val requiredBytes = outputWidth * outputHeight * RGBA_BYTES
        // ByteBufferImageBuilder validates buffer capacity, not only its current limit.
        // When adaptive input changes 640 -> 480, a larger old buffer is therefore invalid even
        // if flip() exposes only the new frame bytes. Reallocate only on a dimension change.
        val output = reusableBuffer?.takeIf { it.capacity() == requiredBytes }
            ?: ByteBuffer.allocateDirect(requiredBytes).also { reusableBuffer = it }
        val input = plane.buffer
        val order = detectedOrder ?: detectChannelOrder(
            input = input,
            width = sourceWidth,
            height = sourceHeight,
            cropLeft = crop.left,
            cropTop = crop.top,
            rowStride = plane.rowStride,
            pixelStride = plane.pixelStride
        ).also { detectedOrder = it }

        val bytes = pixelCopier.copy(
            input = input,
            cropLeft = crop.left,
            cropTop = crop.top,
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            scaledWidth = scaledWidth,
            scaledHeight = scaledHeight,
            rotationDegrees = rotation,
            rowStride = plane.rowStride,
            pixelStride = plane.pixelStride,
            order = order
        )
        output.clear()
        output.put(bytes, 0, requiredBytes)
        output.flip()
        return RgbaFrameBuffer(output, outputWidth, outputHeight, order)
    }

    private fun detectChannelOrder(
        input: ByteBuffer,
        width: Int,
        height: Int,
        cropLeft: Int,
        cropTop: Int,
        rowStride: Int,
        pixelStride: Int
    ): CameraChannelOrder {
        var firstOpaque = 0
        var lastOpaque = 0
        var samples = 0
        val stepX = (width / SAMPLE_GRID).coerceAtLeast(1)
        val stepY = (height / SAMPLE_GRID).coerceAtLeast(1)
        var y = cropTop
        while (y < cropTop + height) {
            var x = cropLeft
            while (x < cropLeft + width) {
                val index = y * rowStride + x * pixelStride
                if (input.get(index).toUnsignedInt() >= OPAQUE_THRESHOLD) firstOpaque++
                if (input.get(index + 3).toUnsignedInt() >= OPAQUE_THRESHOLD) lastOpaque++
                samples++
                x += stepX
            }
            y += stepY
        }
        if (samples == 0) return CameraChannelOrder.ARGB
        return if (lastOpaque > firstOpaque) CameraChannelOrder.RGBA else CameraChannelOrder.ARGB
    }

    private fun Byte.toUnsignedInt() = toInt() and 0xFF
    private fun Int.isQuarterTurn() = this == 90 || this == 270

    private companion object {
        const val RGBA_BYTES = 4
        const val SAMPLE_GRID = 12
        const val OPAQUE_THRESHOLD = 250
    }
}

/**
 * Testable pixel-copy core. Arrays and lookup tables are retained and resized only when needed.
 */
internal class RgbaPixelCopier {
    private var inputRow = ByteArray(0)
    private var outputBytes = ByteArray(0)
    private var xOffsets = IntArray(0)
    private var yOffsets = IntArray(0)

    private var cachedCropLeft = -1
    private var cachedCropTop = -1
    private var cachedSourceWidth = -1
    private var cachedSourceHeight = -1
    private var cachedScaledWidth = -1
    private var cachedScaledHeight = -1
    private var cachedRowStride = -1
    private var cachedPixelStride = -1

    fun copy(
        input: ByteBuffer,
        cropLeft: Int,
        cropTop: Int,
        sourceWidth: Int,
        sourceHeight: Int,
        scaledWidth: Int,
        scaledHeight: Int,
        rotationDegrees: Int,
        rowStride: Int,
        pixelStride: Int,
        order: CameraChannelOrder
    ): ByteArray {
        require(sourceWidth > 0 && sourceHeight > 0)
        require(scaledWidth > 0 && scaledHeight > 0)
        require(pixelStride >= RGBA_BYTES)
        val outputSize = scaledWidth * scaledHeight * RGBA_BYTES
        if (outputBytes.size < outputSize) outputBytes = ByteArray(outputSize)
        if (inputRow.size < rowStride) inputRow = ByteArray(rowStride)
        ensureLookups(
            cropLeft = cropLeft,
            cropTop = cropTop,
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            scaledWidth = scaledWidth,
            scaledHeight = scaledHeight,
            rowStride = rowStride,
            pixelStride = pixelStride
        )

        if (
            rotationDegrees == 0 &&
            sourceWidth == scaledWidth &&
            sourceHeight == scaledHeight &&
            pixelStride == RGBA_BYTES
        ) {
            copyUnscaledRotation0(input, scaledWidth, scaledHeight, order)
            return outputBytes
        }

        when (rotationDegrees) {
            0 -> copyRows(input, scaledWidth, scaledHeight, order, ROTATION_0)
            90 -> copyRows(input, scaledWidth, scaledHeight, order, ROTATION_90)
            180 -> copyRows(input, scaledWidth, scaledHeight, order, ROTATION_180)
            270 -> copyRows(input, scaledWidth, scaledHeight, order, ROTATION_270)
            else -> error("Unsupported rotation: $rotationDegrees")
        }
        return outputBytes
    }

    private fun copyUnscaledRotation0(
        input: ByteBuffer,
        width: Int,
        height: Int,
        order: CameraChannelOrder
    ) {
        val rowBytes = width * RGBA_BYTES
        var outputIndex = 0
        repeat(height) { row ->
            input.position(yOffsets[row] + xOffsets[0])
            if (order == CameraChannelOrder.RGBA) {
                input.get(outputBytes, outputIndex, rowBytes)
                outputIndex += rowBytes
            } else {
                input.get(inputRow, 0, rowBytes)
                var inputIndex = 0
                val end = outputIndex + rowBytes
                while (outputIndex < end) {
                    outputBytes[outputIndex] = inputRow[inputIndex + 1]
                    outputBytes[outputIndex + 1] = inputRow[inputIndex + 2]
                    outputBytes[outputIndex + 2] = inputRow[inputIndex + 3]
                    outputBytes[outputIndex + 3] = inputRow[inputIndex]
                    outputIndex += RGBA_BYTES
                    inputIndex += RGBA_BYTES
                }
            }
        }
    }

    private fun copyRows(
        input: ByteBuffer,
        width: Int,
        height: Int,
        order: CameraChannelOrder,
        rotation: Int
    ) {
        val rotatedRowStride = height * RGBA_BYTES
        repeat(height) { sourceY ->
            input.position(yOffsets[sourceY])
            input.get(inputRow, 0, rowStrideBytes(input, yOffsets[sourceY]))
            val destinationStart: Int
            val destinationStep: Int
            when (rotation) {
                ROTATION_0 -> {
                    destinationStart = sourceY * width * RGBA_BYTES
                    destinationStep = RGBA_BYTES
                }
                ROTATION_90 -> {
                    destinationStart = (height - 1 - sourceY) * RGBA_BYTES
                    destinationStep = rotatedRowStride
                }
                ROTATION_180 -> {
                    destinationStart =
                        ((height - 1 - sourceY) * width + width - 1) * RGBA_BYTES
                    destinationStep = -RGBA_BYTES
                }
                else -> {
                    destinationStart =
                        ((width - 1) * height + sourceY) * RGBA_BYTES
                    destinationStep = -rotatedRowStride
                }
            }
            copySampledRow(width, destinationStart, destinationStep, order)
        }
    }

    private fun copySampledRow(
        width: Int,
        destinationStart: Int,
        destinationStep: Int,
        order: CameraChannelOrder
    ) {
        var destination = destinationStart
        var x = 0
        if (order == CameraChannelOrder.ARGB) {
            while (x < width) {
                val source = xOffsets[x]
                outputBytes[destination] = inputRow[source + 1]
                outputBytes[destination + 1] = inputRow[source + 2]
                outputBytes[destination + 2] = inputRow[source + 3]
                outputBytes[destination + 3] = inputRow[source]
                destination += destinationStep
                x++
            }
        } else {
            while (x < width) {
                val source = xOffsets[x]
                outputBytes[destination] = inputRow[source]
                outputBytes[destination + 1] = inputRow[source + 1]
                outputBytes[destination + 2] = inputRow[source + 2]
                outputBytes[destination + 3] = inputRow[source + 3]
                destination += destinationStep
                x++
            }
        }
    }

    private fun rowStrideBytes(input: ByteBuffer, rowStart: Int): Int =
        minOf(cachedRowStride, input.limit() - rowStart)

    private fun ensureLookups(
        cropLeft: Int,
        cropTop: Int,
        sourceWidth: Int,
        sourceHeight: Int,
        scaledWidth: Int,
        scaledHeight: Int,
        rowStride: Int,
        pixelStride: Int
    ) {
        if (
            cachedCropLeft == cropLeft &&
            cachedCropTop == cropTop &&
            cachedSourceWidth == sourceWidth &&
            cachedSourceHeight == sourceHeight &&
            cachedScaledWidth == scaledWidth &&
            cachedScaledHeight == scaledHeight &&
            cachedRowStride == rowStride &&
            cachedPixelStride == pixelStride
        ) {
            return
        }
        if (xOffsets.size < scaledWidth) xOffsets = IntArray(scaledWidth)
        if (yOffsets.size < scaledHeight) yOffsets = IntArray(scaledHeight)
        var x = 0
        while (x < scaledWidth) {
            xOffsets[x] = (cropLeft + x * sourceWidth / scaledWidth) * pixelStride
            x++
        }
        var y = 0
        while (y < scaledHeight) {
            yOffsets[y] = (cropTop + y * sourceHeight / scaledHeight) * rowStride
            y++
        }
        cachedCropLeft = cropLeft
        cachedCropTop = cropTop
        cachedSourceWidth = sourceWidth
        cachedSourceHeight = sourceHeight
        cachedScaledWidth = scaledWidth
        cachedScaledHeight = scaledHeight
        cachedRowStride = rowStride
        cachedPixelStride = pixelStride
    }

    private companion object {
        const val RGBA_BYTES = 4
        const val ROTATION_0 = 0
        const val ROTATION_90 = 90
        const val ROTATION_180 = 180
        const val ROTATION_270 = 270
    }
}

private fun normalizeQuarterTurn(rotationDegrees: Int): Int {
    val normalized = (rotationDegrees % 360 + 360) % 360
    require(normalized == 0 || normalized == 90 || normalized == 180 || normalized == 270) {
        "Rotation must be a multiple of 90°, received $rotationDegrees"
    }
    return normalized
}
