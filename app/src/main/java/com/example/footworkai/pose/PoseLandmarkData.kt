package com.example.footworkai.pose

import com.example.footworkai.camera.CameraFrameTransform

enum class PoseLandmark {
    LEFT_SHOULDER, RIGHT_SHOULDER,
    LEFT_HIP, RIGHT_HIP,
    LEFT_KNEE, RIGHT_KNEE,
    LEFT_ANKLE, RIGHT_ANKLE
}

data class PosePoint(
    val x: Float,
    val y: Float,
    val z: Float = 0f,
    val visibility: Float = 1f,
    val presence: Float = 1f
)

/** Metadata of the image coordinate system that produced the normalized landmarks. */
data class PoseFrameMetadata(
    val processedWidth: Int,
    val processedHeight: Int,
    val rotationDegrees: Int,
    val cameraTransform: CameraFrameTransform?
)

data class PoseLandmarkData(
    val landmarks: Map<PoseLandmark, PosePoint>,
    val frame: PoseFrameMetadata
)
