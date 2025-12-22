package com.kb76.workouttrackerpro

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.room.migration.Migration

@Database(
    entities = [Workout::class, Exercise::class, ExerciseSet::class, ExerciseName::class, ExerciseBodyPart::class, BodyPart::class],
    version = 10,  // UPDATED VERSION FOR BODY PART CATEGORIES
    exportSchema = false
)
abstract class WorkoutDatabase : RoomDatabase() {
    abstract fun workoutDao(): WorkoutDao

    companion object {
        @Volatile
        private var INSTANCE: WorkoutDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS exercise_body_parts (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, exerciseId INTEGER NOT NULL, bodyPart TEXT NOT NULL, FOREIGN KEY(exerciseId) REFERENCES exercises(id) ON DELETE CASCADE)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE exercise_names ADD COLUMN category TEXT NOT NULL DEFAULT 'Other'")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Add comment column to exercise_sets
                database.execSQL(
                    "ALTER TABLE exercise_sets ADD COLUMN comment TEXT NOT NULL DEFAULT ''"
                )
                // Add setType column to exercise_sets
                database.execSQL(
                    "ALTER TABLE exercise_sets ADD COLUMN setType TEXT NOT NULL DEFAULT 'working'"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Add repsDetail column for myoreps/dropset additional reps
                database.execSQL(
                    "ALTER TABLE exercise_sets ADD COLUMN repsDetail TEXT NOT NULL DEFAULT ''"
                )
                // Add weightsDetail column for dropset weights
                database.execSQL(
                    "ALTER TABLE exercise_sets ADD COLUMN weightsDetail TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Create body_parts table
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS body_parts (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        isActive INTEGER NOT NULL DEFAULT 1,
                        sortOrder INTEGER NOT NULL DEFAULT 0,
                        isCustom INTEGER NOT NULL DEFAULT 0
                    )
                """)

                // Seed default body parts (14 items - expanded list)
                val defaults = listOf(
                    "Chest", "Back", "Front Delts", "Side Delts", "Rear Delts",
                    "Biceps", "Triceps", "Forearms",
                    "Quads", "Hamstrings", "Glutes", "Calves",
                    "Abs", "Obliques"
                )
                defaults.forEachIndexed { index, name ->
                    database.execSQL(
                        "INSERT INTO body_parts (name, sortOrder, isCustom, isActive) VALUES (?, ?, 0, 1)",
                        arrayOf(name, index)
                    )
                }
            }
        }

        // MIGRATION FOR BODYWEIGHT
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Add bodyweight column to workouts table
                database.execSQL(
                    "ALTER TABLE workouts ADD COLUMN bodyweight REAL"
                )
            }
        }

        // MIGRATION FOR BODYWEIGHT EXERCISE FLAG
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Add isBodyweightExercise column to exercise_names table
                database.execSQL(
                    "ALTER TABLE exercise_names ADD COLUMN isBodyweightExercise INTEGER NOT NULL DEFAULT 0"
                )

                // Mark common bodyweight exercises
                val bodyweightExercises = listOf(
                    "Pull Up", "Chin Up", "Dips", "Push-Up"
                )
                bodyweightExercises.forEach { exerciseName ->
                    database.execSQL(
                        "UPDATE exercise_names SET isBodyweightExercise = 1 WHERE fullName = ?",
                        arrayOf(exerciseName)
                    )
                }
            }
        }

        // NEW: MIGRATION FOR EXERCISE ORDER (DRAG-AND-DROP)
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Add order column to exercises table for drag-and-drop reordering
                database.execSQL(
                    "ALTER TABLE exercises ADD COLUMN `order` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        // NEW: MIGRATION FOR BODY PART CATEGORIES
        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Add category column to body_parts table
                database.execSQL(
                    "ALTER TABLE body_parts ADD COLUMN category TEXT NOT NULL DEFAULT 'Other'"
                )

                // Auto-categorize existing body parts based on their names
                val categoryMapping = mapOf(
                    "Biceps" to "Arms",
                    "Triceps" to "Arms",
                    "Forearms" to "Arms",
                    "Back" to "Back",
                    "Lats" to "Back",
                    "Traps" to "Back",
                    "Chest" to "Chest",
                    "Front Delts" to "Shoulders",
                    "Side Delts" to "Shoulders",
                    "Rear Delts" to "Shoulders",
                    "Quads" to "Legs",
                    "Hamstrings" to "Legs",
                    "Glutes" to "Legs",
                    "Calves" to "Legs",
                    "Abs" to "Core",
                    "Obliques" to "Core"
                )

                // Update each body part with its category
                categoryMapping.forEach { (name, category) ->
                    database.execSQL(
                        "UPDATE body_parts SET category = ? WHERE name = ?",
                        arrayOf(category, name)
                    )
                }

                // Any body parts not in the mapping stay as "Other" (the default)
            }
        }

        fun getDatabase(context: Context, scope: CoroutineScope): WorkoutDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    WorkoutDatabase::class.java,
                    "workout_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10)
                    .addCallback(WorkoutDatabaseCallback(scope))
                    .build()

                INSTANCE = instance
                instance
            }
        }

        private class WorkoutDatabaseCallback(private val scope: CoroutineScope) :
            RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                INSTANCE?.let { database ->
                    scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        populateDatabase(database.workoutDao())
                    }
                }
            }

            suspend fun populateDatabase(dao: WorkoutDao) {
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

                // ========== CHEST (7 exercises) ==========
                dao.insertExerciseName(ExerciseName(fullName = "Bench Press", abbreviation = "BP", defaultBodyParts = "Chest", category = "Chest"))
                dao.insertExerciseName(ExerciseName(fullName = "Incline Bench Press", abbreviation = "IBP", defaultBodyParts = "Chest", category = "Chest"))
                dao.insertExerciseName(ExerciseName(fullName = "DB Bench Press", abbreviation = "DBBP", defaultBodyParts = "Chest", category = "Chest"))
                dao.insertExerciseName(ExerciseName(fullName = "Incline DB Bench Press", abbreviation = "IDBP", defaultBodyParts = "Chest", category = "Chest"))
                dao.insertExerciseName(ExerciseName(fullName = "Push-Up", abbreviation = "PU", defaultBodyParts = "Chest, Triceps", category = "Chest", isBodyweightExercise = true))
                dao.insertExerciseName(ExerciseName(fullName = "Dips", abbreviation = "DIP", defaultBodyParts = "Chest, Triceps", category = "Chest", isBodyweightExercise = true))

                // ========== BACK (8 exercises) ==========
                dao.insertExerciseName(ExerciseName(fullName = "Pull Up", abbreviation = "PU", defaultBodyParts = "Back", category = "Back", isBodyweightExercise = true))
                dao.insertExerciseName(ExerciseName(fullName = "Chin Up", abbreviation = "CU", defaultBodyParts = "Back, Biceps", category = "Back", isBodyweightExercise = true))
                dao.insertExerciseName(ExerciseName(fullName = "Barbell Row", abbreviation = "BR", defaultBodyParts = "Back", category = "Back"))
                dao.insertExerciseName(ExerciseName(fullName = "DB Row", abbreviation = "DBR", defaultBodyParts = "Back, Biceps", category = "Back"))

                // ========== LEGS (10 exercises) ==========
                dao.insertExerciseName(ExerciseName(fullName = "Squat", abbreviation = "SQ", defaultBodyParts = "Quads, Glutes", category = "Legs"))
                dao.insertExerciseName(ExerciseName(fullName = "Front Squat", abbreviation = "FS", defaultBodyParts = "Quads, Glutes", category = "Legs"))
                dao.insertExerciseName(ExerciseName(fullName = "Deadlift", abbreviation = "DL", defaultBodyParts = "Glutes, Hamstrings, Back", category = "Legs"))
                dao.insertExerciseName(ExerciseName(fullName = "Romanian Deadlift", abbreviation = "RDL", defaultBodyParts = "Hamstrings, Glutes", category = "Legs"))
                dao.insertExerciseName(ExerciseName(fullName = "Bulgarian Split Squat", abbreviation = "BSS", defaultBodyParts = "Quads, Glutes", category = "Legs"))
                dao.insertExerciseName(ExerciseName(fullName = "Calf Raise", abbreviation = "CR", defaultBodyParts = "Calves", category = "Legs"))
                dao.insertExerciseName(ExerciseName(fullName = "Lunges", abbreviation = "LUN", defaultBodyParts = "Quads, Glutes", category = "Legs"))

                // ========== SHOULDERS (8 exercises) ==========
                dao.insertExerciseName(ExerciseName(fullName = "Overhead Press", abbreviation = "OHP", defaultBodyParts = "Front Delts, Triceps", category = "Shoulders"))
                dao.insertExerciseName(ExerciseName(fullName = "DB Shoulder Press", abbreviation = "DBSP", defaultBodyParts = "Side Delts", category = "Shoulders"))
                dao.insertExerciseName(ExerciseName(fullName = "Lateral Raise", abbreviation = "LR", defaultBodyParts = "Side Delts", category = "Shoulders"))
                dao.insertExerciseName(ExerciseName(fullName = "Front Raise", abbreviation = "FR", defaultBodyParts = "Front Delts", category = "Shoulders"))
                dao.insertExerciseName(ExerciseName(fullName = "Reverse Fly", abbreviation = "RF", defaultBodyParts = "Rear Delts", category = "Shoulders"))

                // ========== ARMS (10 exercises) ==========
                dao.insertExerciseName(ExerciseName(fullName = "Barbell Curl", abbreviation = "BC", defaultBodyParts = "Biceps", category = "Arms"))
                dao.insertExerciseName(ExerciseName(fullName = "DB Curl", abbreviation = "DBC", defaultBodyParts = "Biceps", category = "Arms"))
                dao.insertExerciseName(ExerciseName(fullName = "Hammer Curl", abbreviation = "HC", defaultBodyParts = "Biceps, Forearms", category = "Arms"))
                dao.insertExerciseName(ExerciseName(fullName = "Tricep Pushdown", abbreviation = "TPD", defaultBodyParts = "Triceps", category = "Arms"))
                dao.insertExerciseName(ExerciseName(fullName = "Overhead Tricep Extension", abbreviation = "OTE", defaultBodyParts = "Triceps", category = "Arms"))

                // ========== CORE (6 exercises) ==========
                dao.insertExerciseName(ExerciseName(fullName = "Plank", abbreviation = "PLK", defaultBodyParts = "Abs", category = "Core"))
                dao.insertExerciseName(ExerciseName(fullName = "Crunch", abbreviation = "CRN", defaultBodyParts = "Abs", category = "Core"))

                // ========== OTHER (2 exercises) ==========
                dao.insertExerciseName(ExerciseName(fullName = "Cardio Session", abbreviation = "CAR", defaultBodyParts = "", category = "Other"))
            }
        }
    }
}