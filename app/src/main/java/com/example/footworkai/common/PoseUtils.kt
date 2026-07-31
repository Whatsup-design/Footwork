package com.example.footworkai.common

import com.example.footworkai.pose.PoseLandmark
import com.example.footworkai.pose.PoseLandmarkData
import com.example.footworkai.pose.PosePoint

fun PoseLandmarkData.requiredPoints(): Map<PoseLandmark, PosePoint>? {
    val required = mutableMapOf<PoseLandmark, PosePoint>()
    PoseLandmark.entries.forEach { landmark ->
        val point = landmarks[landmark] ?: return null
        required[landmark] = point
    }
    return required
}
