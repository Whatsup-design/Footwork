package com.example.footworkai.feature.skeletontest

import com.example.footworkai.pose.PosePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraTestOverlayMeasurementAnalyzerTest {
    private val analyzer = CameraTestOverlayMeasurementAnalyzer()

    @Test
    fun calculatesStraightAndBentKneeAngles() {
        val straight = analyzer.analyze(
            landmarks = basePose(leftAnkle = PosePoint(0f, 3f)),
            config = OverlayMeasurementsConfig(selectedJoints = setOf(OverlayJoint.LEFT_KNEE), showFootDistance = false),
            enforceConfidence = true
        )
        val bent = analyzer.analyze(
            landmarks = basePose(leftAnkle = PosePoint(1f, 2f)),
            config = OverlayMeasurementsConfig(selectedJoints = setOf(OverlayJoint.LEFT_KNEE), showFootDistance = false),
            enforceConfidence = true
        )

        assertEquals(180f, straight.jointAngles.single().angleDegrees, .01f)
        assertEquals(90f, bent.jointAngles.single().angleDegrees, .01f)
    }

    @Test
    fun hidesOnlyAngleWithMissingLandmark() {
        val pose = basePose().toMutableMap().apply { remove(15) }
        val result = analyzer.analyze(
            pose,
            OverlayMeasurementsConfig(selectedJoints = setOf(OverlayJoint.LEFT_KNEE, OverlayJoint.LEFT_ELBOW), showFootDistance = false),
            enforceConfidence = true
        )

        assertEquals(listOf(OverlayJoint.LEFT_KNEE), result.jointAngles.map { it.joint })
    }

    @Test
    fun rejectsInvalidJointAndUnreliableFootIndex() {
        val invalidJoint = basePose().toMutableMap().apply { put(27, getValue(25)) }
        val invalidResult = analyzer.analyze(
            invalidJoint,
            OverlayMeasurementsConfig(selectedJoints = setOf(OverlayJoint.LEFT_KNEE), showFootDistance = false),
            enforceConfidence = true
        )
        assertTrue(invalidResult.jointAngles.isEmpty())

        val unreliableFoot = basePose().toMutableMap().apply { put(31, PosePoint(1.1f, 2f, visibility = .1f, presence = .1f)) }
        val ankleResult = analyzer.analyze(
            unreliableFoot,
            OverlayMeasurementsConfig(selectedJoints = setOf(OverlayJoint.LEFT_ANKLE), showFootDistance = false),
            enforceConfidence = true
        )
        assertTrue(ankleResult.jointAngles.isEmpty())
    }

    @Test
    fun calculatesFootDistanceMidpointAndShoulderRatio() {
        val result = analyzer.analyze(basePose(), OverlayMeasurementsConfig(showJointAngles = false), enforceConfidence = true)
        val foot = result.footDistance ?: error("expected foot metric")

        assertEquals(1f, foot.normalizedDistance ?: -1f, .01f)
        assertEquals(1f, foot.bodyNormalizedRatio ?: -1f, .01f)
        assertEquals(.5f, foot.midpointX ?: -1f, .01f)
        assertEquals(2f, foot.midpointY ?: -1f, .01f)
        assertEquals(BodyReferenceType.SHOULDER_WIDTH, foot.referenceType)
    }

    @Test
    fun fallsBackToHipWidthAndRejectsZeroReference() {
        val fallback = basePose().toMutableMap().apply { put(12, getValue(11)) }
        val fallbackFoot = analyzer.analyze(fallback, OverlayMeasurementsConfig(showJointAngles = false), true).footDistance
        assertEquals(BodyReferenceType.HIP_WIDTH, fallbackFoot?.referenceType)

        val invalid = fallback.toMutableMap().apply { put(24, getValue(23)) }
        val invalidFoot = analyzer.analyze(invalid, OverlayMeasurementsConfig(showJointAngles = false), true).footDistance
        assertNull(invalidFoot?.bodyNormalizedRatio)
    }

    @Test
    fun defaultAndPresetsSelectExpectedJoints() {
        val defaults = OverlayMeasurementsConfig()
        assertEquals(setOf(OverlayJoint.LEFT_KNEE, OverlayJoint.RIGHT_KNEE), defaults.selectedJoints)
        assertEquals(OverlayJoint.entries.toSet(), defaults.selectAllJoints().selectedJoints)
        assertTrue(defaults.clearJoints().selectedJoints.isEmpty())
        assertTrue(defaults.lowerBodyOnly().selectedJoints.all { it.lowerBody })
        assertTrue(defaults.upperBodyOnly().selectedJoints.none { it.lowerBody })
        assertEquals(OverlayMeasurementsConfig(), CameraTestDebugConfig().overlayMeasurements)
    }

    @Test
    fun poseLossProducesNoMeasurements() {
        val result = analyzer.analyze(emptyMap(), OverlayMeasurementsConfig(), enforceConfidence = true)
        assertTrue(result.jointAngles.isEmpty())
        assertNull(result.footDistance)
    }

    private fun basePose(leftAnkle: PosePoint = PosePoint(1f, 2f)) = mapOf(
        11 to PosePoint(0f, 0f), 12 to PosePoint(1f, 0f),
        13 to PosePoint(0f, .5f), 14 to PosePoint(1f, .5f),
        15 to PosePoint(0f, 1f), 16 to PosePoint(1f, 1f),
        23 to PosePoint(0f, 1f), 24 to PosePoint(1f, 1f),
        25 to PosePoint(0f, 2f), 26 to PosePoint(1f, 2f),
        27 to leftAnkle, 28 to PosePoint(0f, 2f),
        31 to PosePoint(1.1f, 2f), 32 to PosePoint(-.1f, 2f)
    )
}
