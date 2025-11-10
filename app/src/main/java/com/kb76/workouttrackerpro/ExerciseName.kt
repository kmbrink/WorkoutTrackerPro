package com.kb76.workouttrackerpro

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "exercise_names")
data class ExerciseName(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val fullName: String,
    val abbreviation: String,
    val defaultBodyParts: String,
    val category: String = "Other",
    val isBodyweightExercise: Boolean = false  // NEW FIELD - true for Pull Up, Dips, etc.
)