package com.kb76.workouttrackerpro

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "workouts")
data class Workout(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val date: Long,
    val notes: String = "",
    val bodyweight: Float? = null  // NEW FIELD - bodyweight in pounds
)