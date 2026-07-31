package com.example.footworkai.pose

/** Canonical MediaPipe pose connections shared by Camera Test and training overlays. */
val PoseSkeletonConnections = listOf(
    0 to 11, 0 to 12,
    11 to 12,
    11 to 13, 13 to 15,
    12 to 14, 14 to 16,
    11 to 23, 12 to 24,
    23 to 24,
    23 to 25, 25 to 27, 27 to 29, 29 to 31, 27 to 31,
    24 to 26, 26 to 28, 28 to 30, 30 to 32, 28 to 32
)
