package com.kb76.workouttrackerpro

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.Intent
import android.widget.Button

class MainActivity : AppCompatActivity() {

    private lateinit var db: WorkoutDatabase
    private lateinit var adapter: WorkoutAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Initialize database
        db = WorkoutDatabase.getDatabase(this, lifecycleScope)

        // Set up RecyclerView
        adapter = WorkoutAdapter { workout ->
            val intent = Intent(this, WorkoutDetailActivity::class.java)
            intent.putExtra("WORKOUT_ID", workout.id)
            intent.putExtra("WORKOUT_DATE", workout.date)
            startActivity(intent)
        }

        val recyclerView = findViewById<RecyclerView>(R.id.recyclerView)
        recyclerView.adapter = adapter
        recyclerView.layoutManager = LinearLayoutManager(this)

        // Observe workouts
        lifecycleScope.launch {
            db.workoutDao().getAllWorkouts().collect { workouts ->
                val workoutsWithDetails = workouts.map { workout ->
                    val exercises = withContext(Dispatchers.IO) {
                        db.workoutDao().getExercisesForWorkout(workout.id).map { exercise ->
                            val sets = db.workoutDao().getSetsForExercise(exercise.id)
                            ExerciseWithSets(exercise, sets)
                        }
                    }
                    WorkoutWithDetails(workout, exercises)
                }
                adapter.updateWorkouts(workoutsWithDetails)
            }
        }  // <-- Close the lifecycleScope here!

        // Analytics button - MOVED OUTSIDE
        val analyticsButton = findViewById<Button>(R.id.analyticsButton)
        analyticsButton.setOnClickListener {
            val intent = Intent(this, AnalyticsActivity::class.java)
            startActivity(intent)
        }

        // Add workout button
        val fabAdd = findViewById<FloatingActionButton>(R.id.fabAdd)
        fabAdd.setOnClickListener {
            lifecycleScope.launch(Dispatchers.IO) {
                val workoutId = db.workoutDao().insertWorkout(
                    Workout(date = System.currentTimeMillis(), notes = "")
                )
                withContext(Dispatchers.Main) {
                    val intent = Intent(this@MainActivity, WorkoutDetailActivity::class.java)
                    intent.putExtra("WORKOUT_ID", workoutId)
                    intent.putExtra("WORKOUT_DATE", System.currentTimeMillis())
                    intent.putExtra("IS_NEW_WORKOUT", true)
                    startActivity(intent)
                }
            }
        }
    }

    private fun addTestWorkout() {
        lifecycleScope.launch(Dispatchers.IO) {
            val workoutId = db.workoutDao().insertWorkout(
                Workout(date = System.currentTimeMillis(), notes = "Test workout")
            )

            val exerciseId = db.workoutDao().insertExercise(
                Exercise(workoutId = workoutId, exerciseName = "Bench Press", bodyParts = "Chest,Tricep")
            )

            db.workoutDao().insertSet(ExerciseSet(exerciseId = exerciseId, setNumber = 1, reps = 10, weight = 135f))
            db.workoutDao().insertSet(ExerciseSet(exerciseId = exerciseId, setNumber = 2, reps = 8, weight = 145f))

            withContext(Dispatchers.Main) {
                Toast.makeText(this@MainActivity, "Workout added!", Toast.LENGTH_SHORT).show()
            }
        }
    }
}