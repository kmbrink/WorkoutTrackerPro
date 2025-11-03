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
    entities = [Workout::class, Exercise::class, ExerciseSet::class, ExerciseName::class, ExerciseBodyPart::class],
    version = 5,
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

        fun getDatabase(context: Context, scope: CoroutineScope): WorkoutDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    WorkoutDatabase::class.java,
                    "workout_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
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
                    scope.launch { populateDatabase(database.workoutDao()) }
                }
            }

            suspend fun populateDatabase(dao: WorkoutDao) {
                // Common chest exercises
                dao.insertExerciseName(ExerciseName(fullName = "Bench Press", abbreviation = "BP", defaultBodyParts = "Chest,Triceps", category = "Chest"))
                dao.insertExerciseName(ExerciseName(fullName = "Incline Bench Press", abbreviation = "IBP", defaultBodyParts = "Chest,Triceps", category = "Chest"))
                dao.insertExerciseName(ExerciseName(fullName = "DB Bench Press", abbreviation = "DBB", defaultBodyParts = "Chest,Triceps", category = "Chest"))
                dao.insertExerciseName(ExerciseName(fullName = "Incline DB Bench Press", abbreviation = "IDBP", defaultBodyParts = "Chest,Triceps", category = "Chest"))

                // Back exercises
                dao.insertExerciseName(ExerciseName(fullName = "Pull Up", abbreviation = "PU", defaultBodyParts = "Back,Biceps", category = "Back"))

                // Leg exercises
                dao.insertExerciseName(ExerciseName(fullName = "Squat", abbreviation = "SQ", defaultBodyParts = "Quads,Glutes", category = "Legs"))
                dao.insertExerciseName(ExerciseName(fullName = "Deadlift", abbreviation = "DL", defaultBodyParts = "Back,Glutes,Hamstrings", category = "Legs"))

                // Bicep exercises
                dao.insertExerciseName(ExerciseName(fullName = "Barbell Curl", abbreviation = "BC", defaultBodyParts = "Biceps", category = "Arms - Biceps"))
                dao.insertExerciseName(ExerciseName(fullName = "Seated Curl", abbreviation = "SC", defaultBodyParts = "Biceps", category = "Arms - Biceps"))
                dao.insertExerciseName(ExerciseName(fullName = "Hammer Curl", abbreviation = "HC", defaultBodyParts = "Biceps", category = "Arms - Biceps"))

                // Tricep exercises
                dao.insertExerciseName(ExerciseName(fullName = "Tricep Pushdown", abbreviation = "TPD", defaultBodyParts = "Triceps", category = "Arms - Triceps"))
                dao.insertExerciseName(ExerciseName(fullName = "Tricep Extension", abbreviation = "TE", defaultBodyParts = "Triceps", category = "Arms - Triceps"))
            }
        }
    }
}