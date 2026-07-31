package com.example.footworkai.pose

import com.example.footworkai.camera.CameraChannelOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PoseResultValidatorTest {
    @Test
    fun keepsOnlyFiniteNormalizedLandmarks() {
        val raw = frame(
            listOf(
                PosePoint(.5f, .5f),
                PosePoint(Float.NaN, .5f),
                PosePoint(2f, .5f),
                PosePoint(.5f, .5f, visibility = Float.POSITIVE_INFINITY)
            )
        )

        val validated = PoseResultValidator.validate(raw)

        assertEquals(setOf(0), validated.landmarksByIndex.keys)
    }

    @Test
    fun preservesRawFrameMetadataAndNoPose() {
        val raw = frame(emptyList(), bodyCount = 0)

        val validated = PoseResultValidator.validate(raw)

        assertTrue(validated.landmarksByIndex.isEmpty())
        assertEquals(0, validated.raw.bodyCount)
        assertEquals(123L, validated.raw.captureTimestampNs)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsFallbackLargerThanInitialInput() {
        PosePipelineConfig(
            minDetectionConfidence = .3f,
            minPresenceConfidence = .3f,
            minTrackingConfidence = .3f,
            initialInputMaxSide = 480,
            fallbackInputMaxSide = 640
        )
    }

    private fun frame(points: List<PosePoint>, bodyCount: Int = 1) = RawPoseFrameResult(
        bodyCount = bodyCount,
        rawLandmarkCount = points.size,
        landmarks = points,
        frame = PoseFrameMetadata(480, 640, 90, null),
        sourceChannelOrder = CameraChannelOrder.ARGB,
        captureTimestampNs = 123L,
        submittedTimestampNs = 456L,
        callbackTimestampNs = 789L
    )
}
