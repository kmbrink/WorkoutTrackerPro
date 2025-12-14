package com.kb76.workouttrackerpro

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

class DatabaseImporter(
    private val context: Context,
    private val db: WorkoutDatabase
) {

    /**
     * Import data from JSON file, replacing all existing data
     * @param inputStream InputStream from the selected JSON file
     * @return ImportResult with success status and statistics
     */
    suspend fun importFromJson(inputStream: InputStream): ImportResult = withContext(Dispatchers.IO) {
        try {
            // Read and parse JSON
            val json = inputStream.bufferedReader().use { it.readText() }
            val gson = Gson()
            val backupData = gson.fromJson(json, BackupData::class.java)

            // Validate version
            if (backupData.version != "1.0") {
                return@withContext ImportResult.Error("Unsupported backup version: ${backupData.version}")
            }

            // Clear all existing data
            db.clearAllTables()

            // Import all data in transaction
            db.runInTransaction {
                // Import workouts - using ForImport methods to preserve IDs
                backupData.workouts.forEach { workout ->
                    db.workoutDao().insertWorkoutForImport(workout)
                }

                // Import exercises
                backupData.exercises.forEach { exercise ->
                    db.workoutDao().insertExerciseForImport(exercise)
                }

                // Import exercise sets
                backupData.exerciseSets.forEach { set ->
                    db.workoutDao().insertSetForImport(set)
                }

                // Import exercise names
                backupData.exerciseNames.forEach { name ->
                    db.workoutDao().insertExerciseNameForImport(name)
                }

                // Import body parts
                backupData.bodyParts.forEach { bodyPart ->
                    db.workoutDao().insertBodyPartForImport(bodyPart)
                }
            }

            // Restore preferences
            restorePreferences(backupData.preferences)

            // Return success with statistics
            ImportResult.Success(
                workoutCount = backupData.workouts.size,
                exerciseCount = backupData.exercises.size,
                exerciseNameCount = backupData.exerciseNames.size,
                bodyPartCount = backupData.bodyParts.size
            )

        } catch (e: Exception) {
            ImportResult.Error("Failed to import: ${e.message}")
        }
    }

    /**
     * Restore preferences from backup
     */
    private fun restorePreferences(preferences: BackupPreferences) {
        // Restore selected trend lifts
        val prefs = context.getSharedPreferences("LiftLoggerPrefs", Context.MODE_PRIVATE)
        prefs.edit().apply {
            putStringSet("selected_trend_lifts", preferences.selectedTrendLifts)
            apply()
        }

        // Restore BW lift states
        val exerciseProgressPrefs = context.getSharedPreferences("ExerciseProgressPrefs", Context.MODE_PRIVATE)
        exerciseProgressPrefs.edit().apply {
            preferences.bwLiftStates.forEach { (exerciseName, isBodyweight) ->
                putBoolean("bw_lift_$exerciseName", isBodyweight)
            }
            apply()
        }
    }

    /**
     * Validate JSON file before import
     */
    suspend fun validateBackupFile(inputStream: InputStream): ValidationResult = withContext(Dispatchers.IO) {
        try {
            val json = inputStream.bufferedReader().use { it.readText() }
            val gson = Gson()
            val backupData = gson.fromJson(json, BackupData::class.java)

            // Check version
            if (backupData.version != "1.0") {
                return@withContext ValidationResult.Invalid("Unsupported backup version: ${backupData.version}")
            }

            // Return valid with preview data
            ValidationResult.Valid(
                workoutCount = backupData.workouts.size,
                exerciseCount = backupData.exercises.size,
                exportDate = backupData.exportDate
            )

        } catch (e: Exception) {
            ValidationResult.Invalid("Invalid JSON file: ${e.message}")
        }
    }
}

/**
 * Result of import operation
 */
sealed class ImportResult {
    data class Success(
        val workoutCount: Int,
        val exerciseCount: Int,
        val exerciseNameCount: Int,
        val bodyPartCount: Int
    ) : ImportResult()

    data class Error(val message: String) : ImportResult()
}

/**
 * Result of validation
 */
sealed class ValidationResult {
    data class Valid(
        val workoutCount: Int,
        val exerciseCount: Int,
        val exportDate: String
    ) : ValidationResult()

    data class Invalid(val message: String) : ValidationResult()
}