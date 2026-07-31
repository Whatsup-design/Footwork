package com.example.footworkai.feature.skeletontest

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

data class CameraTestDebugConfig(
    val visibleGroups: Set<CameraTestMetricGroup> = DEFAULT_GROUPS,
    val metricMode: CameraTestMetricMode = CameraTestMetricMode.BOTH,
    val showOverlayLabels: Boolean = false,
    val overlayMeasurements: OverlayMeasurementsConfig = OverlayMeasurementsConfig()
) {
    companion object {
        val DEFAULT_GROUPS = setOf(
            CameraTestMetricGroup.JOINT_ANGLES,
            CameraTestMetricGroup.BODY_DIMENSIONS,
            CameraTestMetricGroup.BODY_POSITION,
            CameraTestMetricGroup.PIPELINE_PERFORMANCE
        )
    }
}

enum class FootDistanceFormat { NORMALIZED, BODY_RATIO, BOTH }

enum class OverlayJoint(
    val label: String,
    val pointAIndex: Int,
    val jointIndex: Int,
    val pointCIndex: Int,
    val lowerBody: Boolean
) {
    LEFT_KNEE("Left knee", 23, 25, 27, true),
    RIGHT_KNEE("Right knee", 24, 26, 28, true),
    LEFT_HIP("Left hip", 11, 23, 25, true),
    RIGHT_HIP("Right hip", 12, 24, 26, true),
    LEFT_ANKLE("Left ankle", 25, 27, 31, true),
    RIGHT_ANKLE("Right ankle", 26, 28, 32, true),
    LEFT_ELBOW("Left elbow", 11, 13, 15, false),
    RIGHT_ELBOW("Right elbow", 12, 14, 16, false),
    LEFT_SHOULDER("Left shoulder", 13, 11, 23, false),
    RIGHT_SHOULDER("Right shoulder", 14, 12, 24, false)
}

data class OverlayMeasurementsConfig(
    val showJointAngles: Boolean = true,
    val selectedJoints: Set<OverlayJoint> = setOf(OverlayJoint.LEFT_KNEE, OverlayJoint.RIGHT_KNEE),
    val showFootDistance: Boolean = true,
    val footDistanceFormat: FootDistanceFormat = FootDistanceFormat.BODY_RATIO,
    val showAngleArcs: Boolean = false,
    val showMeasurementBackgrounds: Boolean = true,
    val showDecimalValues: Boolean = false
) {
    fun selectAllJoints() = copy(selectedJoints = OverlayJoint.entries.toSet())
    fun clearJoints() = copy(selectedJoints = emptySet())
    fun lowerBodyOnly() = copy(selectedJoints = OverlayJoint.entries.filter { it.lowerBody }.toSet())
    fun upperBodyOnly() = copy(selectedJoints = OverlayJoint.entries.filterNot { it.lowerBody }.toSet())
}

/** In-memory only: survives navigation during this process, intentionally not app restarts. */
object CameraTestDebugPreferences {
    var config by mutableStateOf(CameraTestDebugConfig())
}
