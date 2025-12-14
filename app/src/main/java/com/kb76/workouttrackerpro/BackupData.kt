package com.kb76.workouttrackerpro

import com.google.gson.annotations.SerializedName

/**
 * Root data class for backup/export JSON
 */
data class BackupData(
    @SerializedName("version")
    val version: String = "1.0",

    @SerializedName("exportDate")
    val exportDate: String,

    @SerializedName("workouts")
    val workouts: List<Workout>,

    @SerializedName("exercises")
    val exercises: List<Exercise>,

    @SerializedName("exercise_sets")
    val exerciseSets: List<ExerciseSet>,

    @SerializedName("exercise_names")
    val exerciseNames: List<ExerciseName>,

    @SerializedName("body_parts")
    val bodyParts: List<BodyPart>,

    @SerializedName("preferences")
    val preferences: BackupPreferences
)

/**
 * Preferences data for backup
 */
data class BackupPreferences(
    @SerializedName("selected_trend_lifts")
    val selectedTrendLifts: Set<String>,

    @SerializedName("bw_lift_states")
    val bwLiftStates: Map<String, Boolean>
)
