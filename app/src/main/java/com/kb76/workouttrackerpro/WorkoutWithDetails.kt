package com.kb76.workouttrackerpro

data class WorkoutWithDetails(
    val workout: Workout,
    val exercises: List<ExerciseWithSets>
)

