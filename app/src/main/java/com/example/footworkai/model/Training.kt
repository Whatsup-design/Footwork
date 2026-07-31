package com.example.footworkai.model

data class Training(
    val title: String,
    val difficulty: String,
    val duration: String,
    val description: String
)

val badmintonTrainings = listOf(
    Training("Ready Position", "Beginner", "5 min", "Build a stable athletic base"),
    Training("Split Step Basics", "Beginner", "8 min", "React faster to every shot"),
    Training("Front Movement", "Intermediate", "10 min", "Move confidently to the net"),
    Training("Back Movement", "Intermediate", "10 min", "Cover the rear court efficiently"),
    Training("Side Shuffle", "Intermediate", "8 min", "Stay balanced across the court"),
    Training("Random Direction", "Advanced", "12 min", "Challenge your court awareness")
)
