package com.kb76.workouttrackerpro

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "body_parts")
data class BodyPart(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val isActive: Boolean = true,
    val sortOrder: Int = 0,
    val isCustom: Boolean = false,
    val category: String = "Other"  // NEW: Category field for grouping
)