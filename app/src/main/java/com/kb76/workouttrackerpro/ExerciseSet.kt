package com.kb76.workouttrackerpro

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.ForeignKey

@Entity(
    tableName = "exercise_sets",
    foreignKeys = [ForeignKey(
        entity = Exercise::class,
        parentColumns = ["id"],
        childColumns = ["exerciseId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class ExerciseSet(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val exerciseId: Long,
    val setNumber: Int,
    val reps: Int,
    val weight: Float,
    val comment: String = "",
    val setType: String = "working",
    val repsDetail: String = "",      // For myoreps: "4,4,3,2" or dropsets: "8,9"
    val weightsDetail: String = ""    // For dropsets: "115,95"
)
