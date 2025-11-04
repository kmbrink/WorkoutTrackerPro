package com.kb76.workouttrackerpro

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.Intent
import com.google.android.material.appbar.MaterialToolbar
import android.view.Menu
import android.view.MenuItem

class MainActivity : AppCompatActivity() {

    private lateinit var db: WorkoutDatabase
    private lateinit var adapter: WorkoutAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Set up toolbar
        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)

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
        }

        // Analytics button
        val fabAnalytics = findViewById<ExtendedFloatingActionButton>(R.id.fabAnalytics)
        fabAnalytics.setOnClickListener {
            val intent = Intent(this, AnalyticsActivity::class.java)
            startActivity(intent)
        }

        // New Workout button
        val fabAdd = findViewById<ExtendedFloatingActionButton>(R.id.fabAdd)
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

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_settings -> {
                val intent = Intent(this, SettingsActivity::class.java)
                startActivity(intent)
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
}