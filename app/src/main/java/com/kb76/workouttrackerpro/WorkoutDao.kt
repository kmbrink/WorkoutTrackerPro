package com.kb76.workouttrackerpro

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {
    @Insert
    suspend fun insertWorkout(workout: Workout): Long

    @Insert
    suspend fun insertExercise(exercise: Exercise): Long

    @Insert
    suspend fun insertSet(set: ExerciseSet)

    @Insert
    suspend fun insertExerciseName(name: ExerciseName)

    @Query("SELECT * FROM workouts ORDER BY date DESC")
    fun getAllWorkouts(): Flow<List<Workout>>

    @Query("SELECT * FROM exercises WHERE workoutId = :workoutId ORDER BY `order`, id")
    suspend fun getExercisesForWorkout(workoutId: Long): List<Exercise>

    // Flow version for reactive UI updates
    @Query("SELECT * FROM exercises WHERE workoutId = :workoutId ORDER BY `order`, id")
    fun observeExercisesForWorkout(workoutId: Long): Flow<List<Exercise>>

    @Query("SELECT * FROM exercises WHERE id = :exerciseId")
    suspend fun getExerciseById(exerciseId: Long): Exercise?

    @Query("SELECT * FROM exercise_sets WHERE exerciseId = :exerciseId ORDER BY setNumber")
    suspend fun getSetsForExercise(exerciseId: Long): List<ExerciseSet>

    // Flow version for reactive UI updates
    @Query("SELECT * FROM exercise_sets WHERE exerciseId = :exerciseId ORDER BY setNumber")
    fun observeSetsForExercise(exerciseId: Long): Flow<List<ExerciseSet>>

    @Query("SELECT * FROM exercise_names ORDER BY fullName")
    fun getAllExerciseNames(): Flow<List<ExerciseName>>

    @Delete
    suspend fun deleteWorkout(workout: Workout)

    @Delete
    suspend fun deleteExerciseName(name: ExerciseName)

    @Update
    suspend fun updateExercise(exercise: Exercise)

    @Update
    suspend fun updateSet(set: ExerciseSet)

    @Update
    suspend fun updateWorkout(workout: Workout)

    // NEW: Bulk update exercises (for drag-and-drop reordering)
    @Update
    suspend fun updateExercises(exercises: List<Exercise>)

    @Delete
    suspend fun deleteExercise(exercise: Exercise)

    @Delete
    suspend fun deleteSet(set: ExerciseSet)

    @Transaction
    suspend fun deleteSetAndReorder(setId: Long, exerciseId: Long) {
        // Delete the set by ID
        deleteSetById(setId)

        // Renumber remaining sets
        val remainingSets = getSetsForExercise(exerciseId)
        remainingSets.forEachIndexed { index, set ->
            updateSet(set.copy(setNumber = index + 1))
        }
    }

    @Query("DELETE FROM exercise_sets WHERE id = :setId")
    suspend fun deleteSetById(setId: Long)

    @Query("DELETE FROM exercises WHERE id = :exerciseId")
    suspend fun deleteExercise(exerciseId: Long)

    @Query("DELETE FROM workouts WHERE id = :workoutId")
    suspend fun deleteWorkout(workoutId: Long)

    // Body parts
    @Insert
    suspend fun insertBodyPart(bodyPart: ExerciseBodyPart)

    @Query("SELECT * FROM exercise_body_parts WHERE exerciseId = :exerciseId")
    suspend fun getBodyPartsForExercise(exerciseId: Long): List<ExerciseBodyPart>

    @Query("DELETE FROM exercise_body_parts WHERE exerciseId = :exerciseId")
    suspend fun deleteBodyPartsForExercise(exerciseId: Long)

    // Get unique exercise names from history
    @Query("""
        SELECT DISTINCT fullName FROM exercise_names
        UNION
        SELECT DISTINCT exerciseName FROM exercises
        ORDER BY fullName
    """)
    suspend fun getUniqueExerciseNames(): List<String>

    @Query("SELECT bodyParts FROM exercises WHERE exerciseName = :exerciseName ORDER BY id DESC LIMIT 1")
    suspend fun getMostRecentBodyPartsForExerciseName(exerciseName: String): String?

    // Get exercise name details (for default body parts)
    @Query("SELECT * FROM exercise_names WHERE fullName = :exerciseName LIMIT 1")
    suspend fun getExerciseNameByName(exerciseName: String): ExerciseName?

    // Get all unique exercises from workouts (for populating exercise_names)
    @Query("""
        SELECT exerciseName, bodyParts
        FROM exercises 
        GROUP BY exerciseName 
        HAVING id = MAX(id)
    """)
    suspend fun getAllExercisesFromWorkouts(): List<ExerciseBasicInfo>

    // ========== BODY PARTS MANAGEMENT ==========

    @Query("SELECT * FROM body_parts ORDER BY sortOrder, name")
    suspend fun getAllBodyParts(): List<BodyPart>

    @Query("SELECT * FROM body_parts WHERE isActive = 1 ORDER BY sortOrder, name")
    suspend fun getActiveBodyParts(): List<BodyPart>

    @Query("SELECT name FROM body_parts WHERE isActive = 1 ORDER BY sortOrder, name")
    suspend fun getActiveBodyPartNames(): List<String>

    @Insert
    suspend fun insertBodyPart(bodyPart: BodyPart): Long

    @Update
    suspend fun updateBodyPart(bodyPart: BodyPart)

    @Delete
    suspend fun deleteBodyPart(bodyPart: BodyPart)

    @Query("SELECT MAX(sortOrder) FROM body_parts")
    suspend fun getMaxBodyPartSortOrder(): Int?

    // Update exercise name
    @Update
    suspend fun updateExerciseName(exerciseName: ExerciseName)

    // Get exercise history
    @Query("""
        SELECT e.* FROM exercises e
        INNER JOIN workouts w ON e.workoutId = w.id
        WHERE e.exerciseName = :exerciseName
        ORDER BY w.date DESC
        LIMIT 10
    """)
    suspend fun getExerciseHistory(exerciseName: String): List<Exercise>

    // Get last exercise instance (excluding current workout)
    @Query("""
        SELECT e.* FROM exercises e
        INNER JOIN workouts w ON e.workoutId = w.id
        WHERE e.exerciseName = :exerciseName 
        AND w.id != :currentWorkoutId
        ORDER BY w.date DESC
        LIMIT 1
    """)
    suspend fun getLastExerciseInstance(exerciseName: String, currentWorkoutId: Long): Exercise?

    // Get top weight for an exercise (for PR tracking)
    @Query("""
        SELECT MAX(s.weight) FROM exercise_sets s
        INNER JOIN exercises e ON s.exerciseId = e.id
        WHERE e.exerciseName = :exerciseName
    """)
    suspend fun getPersonalRecord(exerciseName: String): Float?

    // Get workout by ID (for history display)
    @Query("SELECT * FROM workouts WHERE id = :workoutId")
    suspend fun getWorkoutById(workoutId: Long): Workout?

    // Get workouts in date range
    @Query("SELECT * FROM workouts WHERE date >= :startDate AND date <= :endDate ORDER BY date ASC")
    suspend fun getWorkoutsInRange(startDate: Long, endDate: Long): List<Workout>

    // Get unique exercise names with categories
    @Query("""
        SELECT fullName, category FROM exercise_names
        ORDER BY 
            CASE category
                WHEN 'Chest' THEN 1
                WHEN 'Back' THEN 2
                WHEN 'Legs' THEN 3
                WHEN 'Shoulders' THEN 4
                WHEN 'Arms' THEN 5
                WHEN 'Core' THEN 6
                WHEN 'Other' THEN 7
                ELSE 8
            END,
            fullName
    """)
    suspend fun getUniqueExerciseNamesWithCategories(): List<ExerciseNameCategory>

    // Get sets per body part by parsing comma-separated bodyParts field
    @Query("""
        SELECT e.bodyParts, COUNT(es.id) as setCount
        FROM exercises e
        INNER JOIN workouts w ON e.workoutId = w.id
        INNER JOIN exercise_sets es ON e.id = es.exerciseId
        WHERE w.date >= :startDate AND w.date <= :endDate
        AND e.bodyParts IS NOT NULL AND e.bodyParts != ''
        AND es.setType != 'warmup'
        GROUP BY e.id
    """)
    suspend fun getBodyPartStatsRaw(startDate: Long, endDate: Long): List<BodyPartStatRaw>

    // Helper function to process raw stats into aggregated stats
    suspend fun getBodyPartStats(startDate: Long, endDate: Long): List<BodyPartStat> {
        val rawStats = getBodyPartStatsRaw(startDate, endDate)
        val bodyPartCounts = mutableMapOf<String, Int>()

        rawStats.forEach { stat ->
            val parts = stat.bodyParts.split(",").map { it.trim() }
            parts.forEach { part ->
                if (part.isNotEmpty()) {
                    bodyPartCounts[part] = (bodyPartCounts[part] ?: 0) + stat.setCount
                }
            }
        }

        return bodyPartCounts.map { (bodyPart, count) ->
            BodyPartStat(bodyPart, count)
        }.sortedByDescending { it.setCount }
    }

    // Get sets per category
    @Query("""
        SELECT en.category, COUNT(es.id) as setCount
        FROM exercises e
        INNER JOIN workouts w ON e.workoutId = w.id
        INNER JOIN exercise_sets es ON e.id = es.exerciseId
        LEFT JOIN exercise_names en ON e.exerciseName = en.fullName
        WHERE w.date >= :startDate AND w.date <= :endDate
        AND en.category IS NOT NULL
        AND es.setType != 'warmup'
        GROUP BY en.category
        ORDER BY setCount DESC
    """)
    suspend fun getCategoryStats(startDate: Long, endDate: Long): List<CategoryStat>

    // Get exercise progression summary (first and last workout dates)
    @Query("""
        SELECT 
            e.exerciseName,
            MIN(w.date) as firstDate,
            MAX(w.date) as lastDate
        FROM exercises e
        INNER JOIN workouts w ON e.workoutId = w.id
        WHERE e.exerciseName = :exerciseName
    """)
    suspend fun getExerciseProgressionSummary(exerciseName: String): ExerciseProgressionSummary?

    // Get set count for an exercise in a date range
    @Query("""
        SELECT e.exerciseName, COUNT(es.id) as setCount
        FROM exercises e
        INNER JOIN workouts w ON e.workoutId = w.id
        INNER JOIN exercise_sets es ON e.id = es.exerciseId
        WHERE e.exerciseName = :exerciseName
        AND w.date >= :startDate AND w.date <= :endDate
        AND es.setType != 'warmup'
        GROUP BY e.exerciseName
    """)
    suspend fun getExerciseSetCount(exerciseName: String, startDate: Long, endDate: Long): ExerciseSetCount?

    // Get date range for an exercise
    @Query("""
        SELECT MIN(w.date) as firstDate, MAX(w.date) as lastDate
        FROM exercises e
        INNER JOIN workouts w ON e.workoutId = w.id
        WHERE e.exerciseName = :exerciseName
    """)
    suspend fun getExerciseDateRange(exerciseName: String): ExerciseDateRange?

    // Get all sets for an exercise within a date range
    @Query("""
        SELECT es.*, w.date as workoutDate
        FROM exercise_sets es
        INNER JOIN exercises e ON es.exerciseId = e.id
        INNER JOIN workouts w ON e.workoutId = w.id
        WHERE e.exerciseName = :exerciseName
        AND w.date >= :startDate AND w.date <= :endDate
        ORDER BY w.date ASC, es.setNumber ASC
    """)
    suspend fun getSetsForExerciseInRange(exerciseName: String, startDate: Long, endDate: Long): List<ExerciseSet>

    // Get maximum weight lifted in a date range (for a specific rep range)
    @Query("""
        SELECT MAX(es.weight)
        FROM exercise_sets es
        INNER JOIN exercises e ON es.exerciseId = e.id
        INNER JOIN workouts w ON e.workoutId = w.id
        WHERE e.exerciseName = :exerciseName
        AND w.date >= :startDate AND w.date <= :endDate
        AND es.reps >= :minReps
    """)
    suspend fun getMaxWeightInRange(exerciseName: String, startDate: Long, endDate: Long, minReps: Int): Float?

    @Query("""
        SELECT es.id, es.exerciseId, es.setNumber, es.reps, es.weight, w.date as workoutDate
        FROM exercise_sets es
        INNER JOIN exercises e ON es.exerciseId = e.id
        INNER JOIN workouts w ON e.workoutId = w.id
        WHERE e.exerciseName = :exerciseName
        AND w.date >= :startDate AND w.date <= :endDate
        AND es.reps >= :minReps
        ORDER BY es.weight DESC, es.reps DESC
        LIMIT 1
    """)
    suspend fun getBestSetInRange(exerciseName: String, startDate: Long, endDate: Long, minReps: Int): SetWithDate?

    @Query("""
        SELECT DISTINCT
            e.exerciseName,
            e.bodyParts,
            w.date as date
        FROM exercises e
        INNER JOIN workouts w ON e.workoutId = w.id
        WHERE w.date >= :startDate AND w.date <= :endDate
        GROUP BY e.exerciseName
        ORDER BY w.date DESC
    """)
    suspend fun getExercisesInRange(startDate: Long, endDate: Long): List<ExerciseInRange>

    // ========== EXERCISE MANAGEMENT ==========

    @Query("SELECT COUNT(*) FROM exercises WHERE exerciseName = :exerciseName")
    suspend fun countExerciseUsage(exerciseName: String): Int

    // Update all exercises with old name to use new name (for merge)
    @Query("UPDATE exercises SET exerciseName = :newName WHERE exerciseName = :oldName")
    suspend fun renameExerciseInWorkouts(oldName: String, newName: String)

    // Get all exercise names except a specific one (for merge target selection)
    @Query("SELECT * FROM exercise_names WHERE fullName != :excludeName ORDER BY category, fullName")
    suspend fun getAllExerciseNamesExcept(excludeName: String): List<ExerciseName>

    // ========== CATEGORY FIX FUNCTIONS ==========

    // Fix categories - convert body part names to proper categories
    @Query("UPDATE exercise_names SET category = 'Arms' WHERE category IN ('Biceps', 'Triceps', 'Forearms')")
    suspend fun fixArmsCategoryNames()

    @Query("UPDATE exercise_names SET category = 'Legs' WHERE category IN ('Quads', 'Hamstrings', 'Glutes', 'Calves')")
    suspend fun fixLegsCategoryNames()

    @Query("UPDATE exercise_names SET category = 'Shoulders' WHERE category IN ('Front Delts', 'Side Delts', 'Rear Delts', 'Delts')")
    suspend fun fixShouldersCategoryNames()

    @Query("UPDATE exercise_names SET category = 'Core' WHERE category IN ('Abs', 'Obliques')")
    suspend fun fixCoreCategoryNames()

    @Query("UPDATE exercise_names SET category = 'Back' WHERE category IN ('Lats', 'Traps')")
    suspend fun fixBackCategoryNames()

    // ========== ANALYTICS QUERIES ==========

    @Query("SELECT COUNT(*) FROM workouts WHERE date >= :startDate AND date <= :endDate")
    suspend fun getWorkoutCount(startDate: Long, endDate: Long): Int

    @Query("""
        SELECT COUNT(*) FROM exercise_sets es
        INNER JOIN exercises e ON es.exerciseId = e.id
        INNER JOIN workouts w ON e.workoutId = w.id
        WHERE w.date >= :startDate AND w.date <= :endDate
    """)
    suspend fun getTotalSets(startDate: Long, endDate: Long): Int

    @Query("""
        SELECT COALESCE(SUM(es.reps * es.weight), 0) FROM exercise_sets es
        INNER JOIN exercises e ON es.exerciseId = e.id
        INNER JOIN workouts w ON e.workoutId = w.id
        WHERE w.date >= :startDate AND w.date <= :endDate
    """)
    suspend fun getTotalVolume(startDate: Long, endDate: Long): Float

    @Query("""
        SELECT e.exerciseName, COUNT(es.id) as setCount
        FROM exercises e
        INNER JOIN workouts w ON e.workoutId = w.id
        INNER JOIN exercise_sets es ON e.id = es.exerciseId
        WHERE w.date >= :startDate AND w.date <= :endDate
        GROUP BY e.exerciseName
        ORDER BY setCount DESC
        LIMIT :limit
    """)
    suspend fun getTopExercisesBySetCount(startDate: Long, endDate: Long, limit: Int): List<ExerciseSetCount>

    // ========== DATA CLASSES ==========

    data class ExerciseBasicInfo(
        val exerciseName: String,
        val bodyParts: String
    )

    data class ExerciseNameCategory(
        val fullName: String,
        val category: String
    )

    data class BodyPartStatRaw(
        val bodyParts: String,
        val setCount: Int
    )

    data class BodyPartStat(
        val bodyPart: String,
        val setCount: Int
    )

    data class CategoryStat(
        val category: String,
        val setCount: Int
    )

    data class ExerciseProgressionSummary(
        val exerciseName: String,
        val firstDate: Long,
        val lastDate: Long
    )

    data class ExerciseSetCount(
        val exerciseName: String,
        val setCount: Int
    )

    data class ExerciseDateRange(
        val firstDate: Long,
        val lastDate: Long
    )

    data class SetWithDate(
        val id: Long,
        val exerciseId: Long,
        val setNumber: Int,
        val reps: Int,
        val weight: Float,
        val workoutDate: Long
    )

    data class ExerciseInRange(
        val exerciseName: String,
        val bodyParts: String?,
        val date: Long
    )

    data class ExercisePR(
        val exerciseName: String,
        val bodyParts: String?,
        val weight: Float,
        val reps: Int,
        val date: Long,
        val estimated1RM: Int
    )

    // ========== NEW WORKOUT STARTER QUERIES ==========

    // Get the most recent workout with its date and exercise count
    @Query("""
        SELECT w.id, w.date, w.notes, COUNT(e.id) as exerciseCount
        FROM workouts w
        LEFT JOIN exercises e ON w.id = e.workoutId
        GROUP BY w.id
        ORDER BY w.date DESC
        LIMIT 1
    """)
    suspend fun getLastWorkoutSummary(): LastWorkoutSummary?

    // Get exercise names from a specific workout (for copying template)
    @Query("""
        SELECT DISTINCT exerciseName
        FROM exercises
        WHERE workoutId = :workoutId
        ORDER BY `order`, id
    """)
    suspend fun getExerciseNamesFromWorkout(workoutId: Long): List<String>

    // Get past workouts with exercise summaries for selection dialog
    @Query("""
        SELECT w.id, w.date, 
               GROUP_CONCAT(e.exerciseName, ', ') as exerciseNames,
               COUNT(e.id) as exerciseCount
        FROM workouts w
        LEFT JOIN exercises e ON w.id = e.workoutId
        GROUP BY w.id
        ORDER BY w.date DESC
        LIMIT 20
    """)
    suspend fun getWorkoutHistoryForSelection(): List<WorkoutHistorySummary>

    data class LastWorkoutSummary(
        val id: Long,
        val date: Long,
        val notes: String,
        val exerciseCount: Int
    )

    data class WorkoutHistorySummary(
        val id: Long,
        val date: Long,
        val exerciseNames: String?,
        val exerciseCount: Int
    )

    // ========== BODYWEIGHT TRACKING ==========

    @Query("""
        SELECT date, bodyweight
        FROM workouts
        WHERE bodyweight IS NOT NULL
        AND date >= :startDate AND date <= :endDate
        ORDER BY date ASC
    """)
    suspend fun getBodyweightData(startDate: Long, endDate: Long): List<BodyweightDataPoint>

    /**
     * Gets the most recent bodyweight value from any workout.
     * Returns null if no bodyweight has been recorded yet.
     * Used to auto-fill bodyweight when creating new workouts.
     */
    @Query("""
        SELECT bodyweight 
        FROM workouts 
        WHERE bodyweight IS NOT NULL 
        ORDER BY date DESC 
        LIMIT 1
    """)
    suspend fun getMostRecentBodyweight(): Float?

    data class BodyweightDataPoint(
        val date: Long,
        val bodyweight: Float
    )

    // ============================================
    // SYNCHRONOUS QUERY METHODS FOR EXPORT/IMPORT
    // ============================================

    /**
     * Get all workouts synchronously (for export)
     */
    @Query("SELECT * FROM workouts ORDER BY date DESC")
    fun getAllWorkoutsSync(): List<Workout>

    /**
     * Get all exercises synchronously (for export)
     */
    @Query("SELECT * FROM exercises ORDER BY workoutId, `order`")
    fun getAllExercisesSync(): List<Exercise>

    /**
     * Get all sets synchronously (for export)
     */
    @Query("SELECT * FROM exercise_sets ORDER BY exerciseId, setNumber")
    fun getAllSetsSync(): List<ExerciseSet>

    /**
     * Get all exercise names synchronously (for export)
     */
    @Query("SELECT * FROM exercise_names ORDER BY fullName")
    fun getAllExerciseNamesSync(): List<ExerciseName>

    /**
     * Get workout count synchronously
     */
    @Query("SELECT COUNT(*) FROM workouts")
    fun getWorkoutCountSync(): Int

    // ============================================
    // INSERT METHODS FOR IMPORT - PRESERVE IDs FROM BACKUP
    // ============================================

    /**
     * Insert workout for import (preserves ID from backup)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertWorkoutForImport(workout: Workout): Long

    /**
     * Insert exercise for import (preserves ID from backup)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertExerciseForImport(exercise: Exercise): Long

    /**
     * Insert set for import (preserves ID from backup)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertSetForImport(set: ExerciseSet): Long

    /**
     * Insert exercise name for import (preserves all fields)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertExerciseNameForImport(exerciseName: ExerciseName): Long

    /**
     * Insert body part for import
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertBodyPartForImport(bodyPart: BodyPart): Long
}