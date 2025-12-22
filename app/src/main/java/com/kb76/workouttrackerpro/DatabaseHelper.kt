package com.kb76.workouttrackerpro

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Helper function to ensure database is populated with default exercises.
 * Call this from MainActivity.onCreate() to check and populate if needed.
 */
suspend fun ensureDatabasePopulated(db: WorkoutDatabase) {
    withContext(Dispatchers.IO) {
        val dao = db.workoutDao()
        val exerciseCount = dao.getAllExerciseNamesSync().size

        if (exerciseCount == 0) {
            // Populate exercises
            populateDefaultExercises(dao)
        }
    }
}

private suspend fun populateDefaultExercises(dao: WorkoutDao) {
    // ========== BODY PARTS ==========
    val bodyPartsWithCategories = listOf(
        "Chest" to "Chest",
        "Back" to "Back",
        "Traps" to "Back",
        "Lats" to "Back",
        "Front Delts" to "Shoulders",
        "Side Delts" to "Shoulders",
        "Rear Delts" to "Shoulders",
        "Biceps" to "Arms",
        "Triceps" to "Arms",
        "Forearms" to "Arms",
        "Quads" to "Legs",
        "Hamstrings" to "Legs",
        "Glutes" to "Legs",
        "Calves" to "Legs",
        "Abs" to "Core"
    )
    bodyPartsWithCategories.forEachIndexed { index, (name, category) ->
        dao.insertBodyPart(BodyPart(
            name = name,
            isActive = true,
            sortOrder = index,
            isCustom = false,
            category = category
        ))
    }

    // ========== CHEST ==========
    dao.insertExerciseName(ExerciseName(fullName = "Bench Press", abbreviation = "BP", defaultBodyParts = "Chest", category = "Chest"))
    dao.insertExerciseName(ExerciseName(fullName = "Incline Bench Press", abbreviation = "IBP", defaultBodyParts = "Chest", category = "Chest"))
    dao.insertExerciseName(ExerciseName(fullName = "DB Bench Press", abbreviation = "DBBP", defaultBodyParts = "Chest", category = "Chest"))
    dao.insertExerciseName(ExerciseName(fullName = "Incline DB Bench Press", abbreviation = "IDBP", defaultBodyParts = "Chest", category = "Chest"))
    dao.insertExerciseName(ExerciseName(fullName = "Push-Up", abbreviation = "PU", defaultBodyParts = "Chest, Triceps", category = "Chest", isBodyweightExercise = true))
    dao.insertExerciseName(ExerciseName(fullName = "Dips", abbreviation = "DIP", defaultBodyParts = "Chest, Triceps", category = "Chest", isBodyweightExercise = true))

    // ========== BACK ==========
    dao.insertExerciseName(ExerciseName(fullName = "Pull Up", abbreviation = "PU", defaultBodyParts = "Back", category = "Back", isBodyweightExercise = true))
    dao.insertExerciseName(ExerciseName(fullName = "Chin Up", abbreviation = "CU", defaultBodyParts = "Back, Biceps", category = "Back", isBodyweightExercise = true))
    dao.insertExerciseName(ExerciseName(fullName = "Barbell Row", abbreviation = "BR", defaultBodyParts = "Back", category = "Back"))
    dao.insertExerciseName(ExerciseName(fullName = "DB Row", abbreviation = "DBR", defaultBodyParts = "Back, Biceps", category = "Back"))

    // ========== LEGS ==========
    dao.insertExerciseName(ExerciseName(fullName = "Squat", abbreviation = "SQ", defaultBodyParts = "Quads, Glutes", category = "Legs"))
    dao.insertExerciseName(ExerciseName(fullName = "Front Squat", abbreviation = "FS", defaultBodyParts = "Quads, Glutes", category = "Legs"))
    dao.insertExerciseName(ExerciseName(fullName = "Deadlift", abbreviation = "DL", defaultBodyParts = "Glutes, Hamstrings, Back", category = "Legs"))
    dao.insertExerciseName(ExerciseName(fullName = "Romanian Deadlift", abbreviation = "RDL", defaultBodyParts = "Hamstrings, Glutes", category = "Legs"))
    dao.insertExerciseName(ExerciseName(fullName = "Bulgarian Split Squat", abbreviation = "BSS", defaultBodyParts = "Quads, Glutes", category = "Legs"))
    dao.insertExerciseName(ExerciseName(fullName = "Calf Raise", abbreviation = "CR", defaultBodyParts = "Calves", category = "Legs"))
    dao.insertExerciseName(ExerciseName(fullName = "Lunges", abbreviation = "LUN", defaultBodyParts = "Quads, Glutes", category = "Legs"))

    // ========== SHOULDERS ==========
    dao.insertExerciseName(ExerciseName(fullName = "Overhead Press", abbreviation = "OHP", defaultBodyParts = "Front Delts, Triceps", category = "Shoulders"))
    dao.insertExerciseName(ExerciseName(fullName = "DB Shoulder Press", abbreviation = "DBSP", defaultBodyParts = "Side Delts", category = "Shoulders"))
    dao.insertExerciseName(ExerciseName(fullName = "Lateral Raise", abbreviation = "LR", defaultBodyParts = "Side Delts", category = "Shoulders"))
    dao.insertExerciseName(ExerciseName(fullName = "Front Raise", abbreviation = "FR", defaultBodyParts = "Front Delts", category = "Shoulders"))
    dao.insertExerciseName(ExerciseName(fullName = "Reverse Fly", abbreviation = "RF", defaultBodyParts = "Rear Delts", category = "Shoulders"))

    // ========== ARMS ==========
    dao.insertExerciseName(ExerciseName(fullName = "Barbell Curl", abbreviation = "BC", defaultBodyParts = "Biceps", category = "Arms"))
    dao.insertExerciseName(ExerciseName(fullName = "DB Curl", abbreviation = "DBC", defaultBodyParts = "Biceps", category = "Arms"))
    dao.insertExerciseName(ExerciseName(fullName = "Hammer Curl", abbreviation = "HC", defaultBodyParts = "Biceps, Forearms", category = "Arms"))
    dao.insertExerciseName(ExerciseName(fullName = "Tricep Pushdown", abbreviation = "TPD", defaultBodyParts = "Triceps", category = "Arms"))
    dao.insertExerciseName(ExerciseName(fullName = "Overhead Tricep Extension", abbreviation = "OTE", defaultBodyParts = "Triceps", category = "Arms"))

    // ========== CORE ==========
    dao.insertExerciseName(ExerciseName(fullName = "Plank", abbreviation = "PLK", defaultBodyParts = "Abs", category = "Core"))
    dao.insertExerciseName(ExerciseName(fullName = "Crunch", abbreviation = "CRN", defaultBodyParts = "Abs", category = "Core"))

    // ========== OTHER ==========
    dao.insertExerciseName(ExerciseName(fullName = "Cardio Session", abbreviation = "CAR", defaultBodyParts = "", category = "Other"))
}