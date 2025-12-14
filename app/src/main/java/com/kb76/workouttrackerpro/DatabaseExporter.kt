package com.kb76.workouttrackerpro

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class DatabaseExporter(
    private val context: Context,
    private val db: WorkoutDatabase
) {

    /**
     * Export all data to JSON file
     * @return File object pointing to the exported JSON file
     */
    suspend fun exportToJson(): File = withContext(Dispatchers.IO) {
        // Gather all data from database
        val workouts = db.workoutDao().getAllWorkoutsSync()
        val exercises = db.workoutDao().getAllExercisesSync()
        val exerciseSets = db.workoutDao().getAllSetsSync()
        val exerciseNames = db.workoutDao().getAllExerciseNamesSync()
        val bodyParts = db.workoutDao().getAllBodyParts()

        // Get preferences from SharedPreferences
        val prefs = context.getSharedPreferences("LiftLoggerPrefs", Context.MODE_PRIVATE)
        val exerciseProgressPrefs = context.getSharedPreferences("ExerciseProgressPrefs", Context.MODE_PRIVATE)

        val selectedTrendLifts = prefs.getStringSet("selected_trend_lifts", emptySet()) ?: emptySet()

        // Get all BW lift states
        val bwLiftStates = mutableMapOf<String, Boolean>()
        exerciseProgressPrefs.all.forEach { (key, value) ->
            if (key.startsWith("bw_lift_") && value is Boolean) {
                val exerciseName = key.removePrefix("bw_lift_")
                bwLiftStates[exerciseName] = value
            }
        }

        // Create backup data object
        val backupPreferences = BackupPreferences(
            selectedTrendLifts = selectedTrendLifts,
            bwLiftStates = bwLiftStates
        )

        val backupData = BackupData(
            version = "1.0",
            exportDate = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date()),
            workouts = workouts,
            exercises = exercises,
            exerciseSets = exerciseSets,
            exerciseNames = exerciseNames,
            bodyParts = bodyParts,
            preferences = backupPreferences
        )

        // Convert to JSON with pretty printing
        val gson = GsonBuilder()
            .setPrettyPrinting()
            .create()
        val json = gson.toJson(backupData)

        // Create file with timestamp
        val timestamp = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.US).format(Date())
        val fileName = "liftlogger_backup_$timestamp.json"
        val file = File(context.cacheDir, fileName)

        // Write JSON to file
        file.writeText(json)

        // ALSO save to Downloads for easier testing/access
        try {
            val downloadsDir = File(context.getExternalFilesDir(null)?.parentFile?.parentFile, "Download")
            if (!downloadsDir.exists()) {
                downloadsDir.mkdirs()
            }
            val downloadFile = File(downloadsDir, fileName)
            downloadFile.writeText(json)
            android.util.Log.d("DatabaseExporter", "Also saved to: ${downloadFile.absolutePath}")
        } catch (e: Exception) {
            android.util.Log.e("DatabaseExporter", "Could not save to Downloads", e)
        }

        file
    }

    /**
     * Get summary statistics for display
     */
    suspend fun getExportSummary(): ExportSummary = withContext(Dispatchers.IO) {
        ExportSummary(
            workoutCount = db.workoutDao().getWorkoutCountSync(),
            exerciseCount = db.workoutDao().getAllExercisesSync().size,
            exerciseNameCount = db.workoutDao().getAllExerciseNamesSync().size,
            bodyPartCount = db.workoutDao().getAllBodyParts().size
        )
    }
}

/**
 * Summary of what will be exported
 */
data class ExportSummary(
    val workoutCount: Int,
    val exerciseCount: Int,
    val exerciseNameCount: Int,
    val bodyPartCount: Int
)