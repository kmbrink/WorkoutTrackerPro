package com.kb76.workouttrackerpro

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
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
import androidx.appcompat.app.AlertDialog
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var db: WorkoutDatabase
    private lateinit var adapter: WorkoutAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        // Force light mode
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)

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
            showNewWorkoutDialog()
        }
    }

    override fun onResume() {
        super.onResume()
        // Reload workout list when returning to this activity
        // This ensures the list updates after editing a workout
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
    }

    private fun showNewWorkoutDialog() {
        lifecycleScope.launch {
            val lastWorkout = withContext(Dispatchers.IO) {
                db.workoutDao().getLastWorkoutSummary()
            }

            // Build dialog
            val dialogView = layoutInflater.inflate(R.layout.dialog_new_workout, null)
            val dialog = AlertDialog.Builder(this@MainActivity)
                .setTitle("Start New Workout")
                .setView(dialogView)
                .create()

            // Find views
            val copyLastOption = dialogView.findViewById<LinearLayout>(R.id.optionCopyLast)
            val copyLastTitle = dialogView.findViewById<TextView>(R.id.copyLastTitle)
            val copyLastSubtitle = dialogView.findViewById<TextView>(R.id.copyLastSubtitle)
            val pickPastOption = dialogView.findViewById<LinearLayout>(R.id.optionPickPast)
            val startBlankOption = dialogView.findViewById<LinearLayout>(R.id.optionStartBlank)

            // Setup Copy Last option
            if (lastWorkout != null && lastWorkout.exerciseCount > 0) {
                val exercises = withContext(Dispatchers.IO) {
                    db.workoutDao().getExerciseNamesFromWorkout(lastWorkout.id)
                }
                val dateFormat = SimpleDateFormat("MMM d", Locale.getDefault())
                val exerciseList = exercises.take(3).joinToString(", ")
                val moreText = if (exercises.size > 3) " + ${exercises.size - 3} more" else ""

                copyLastSubtitle.text = "$exerciseList$moreText (${dateFormat.format(Date(lastWorkout.date))})"
                copyLastOption.setOnClickListener {
                    dialog.dismiss()
                    createWorkoutFromTemplate(lastWorkout.id)
                }
            } else {
                // Gray out - no history
                copyLastOption.isEnabled = false
                copyLastOption.alpha = 0.4f
                copyLastSubtitle.text = "No workout history yet"
            }

            // Setup Pick Past option
            if (lastWorkout != null) {
                pickPastOption.setOnClickListener {
                    dialog.dismiss()
                    showWorkoutHistoryDialog()
                }
            } else {
                // Gray out - no history
                pickPastOption.isEnabled = false
                pickPastOption.alpha = 0.4f
            }

            // Setup Start Blank option (always enabled)
            startBlankOption.setOnClickListener {
                dialog.dismiss()
                createBlankWorkout()
            }

            dialog.show()
        }
    }

    private fun showWorkoutHistoryDialog() {
        lifecycleScope.launch {
            val workoutHistory = withContext(Dispatchers.IO) {
                db.workoutDao().getWorkoutHistoryForSelection()
            }

            val items = workoutHistory.map { workout ->
                val dateFormat = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                val date = dateFormat.format(Date(workout.date))

                // Get detailed exercise and sets data for condensed format
                val exercises = withContext(Dispatchers.IO) {
                    db.workoutDao().getExercisesForWorkout(workout.id).map { exercise ->
                        val sets = db.workoutDao().getSetsForExercise(exercise.id)
                        exercise to sets
                    }
                }

                if (exercises.isEmpty()) {
                    "$date - Empty workout"
                } else {
                    // Build condensed format for each exercise
                    val exerciseSummaries = exercises.take(3).map { (exercise, sets) ->
                        val condensedSets = sets.joinToString(", ") { set ->
                            val hasSpecialDetails = when (set.setType) {
                                "myoreps" -> set.repsDetail.isNotEmpty()
                                "dropset" -> set.repsDetail.isNotEmpty() && set.weightsDetail.isNotEmpty()
                                else -> false
                            }
                            val asterisk = if (hasSpecialDetails) "*" else ""
                            "${set.reps}@${set.weight.toInt()}$asterisk"
                        }
                        "${exercise.exerciseName}: $condensedSets"
                    }

                    val summary = if (exercises.size <= 3) {
                        exerciseSummaries.joinToString("; ")
                    } else {
                        "${exerciseSummaries.joinToString("; ")}; +${exercises.size - 3} more"
                    }

                    "$date\n$summary\n"  // Added extra newline for spacing
                }
            }.toTypedArray()

            AlertDialog.Builder(this@MainActivity)
                .setTitle("Pick a Past Workout")
                .setItems(items) { _, which ->
                    createWorkoutFromTemplate(workoutHistory[which].id)
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun createWorkoutFromTemplate(templateWorkoutId: Long) {
        lifecycleScope.launch(Dispatchers.IO) {
            // Get most recent bodyweight
            val recentBodyweight = getMostRecentBodyweight()

            // Create new workout with most recent bodyweight
            val workoutId = db.workoutDao().insertWorkout(
                Workout(date = System.currentTimeMillis(), notes = "", bodyweight = recentBodyweight)
            )

            // Copy exercise names (but not sets) from template
            val exerciseNames = db.workoutDao().getExerciseNamesFromWorkout(templateWorkoutId)

            // Get body parts for each exercise from the template
            val templateExercises = db.workoutDao().getExercisesForWorkout(templateWorkoutId)
            val bodyPartsMap = templateExercises.associate { it.exerciseName to it.bodyParts }

            // Insert exercises into new workout
            exerciseNames.forEachIndexed { index, exerciseName ->
                db.workoutDao().insertExercise(
                    Exercise(
                        workoutId = workoutId,
                        exerciseName = exerciseName,
                        bodyParts = bodyPartsMap[exerciseName] ?: ""
                    )
                )
            }

            withContext(Dispatchers.Main) {
                val intent = Intent(this@MainActivity, WorkoutDetailActivity::class.java)
                intent.putExtra("WORKOUT_ID", workoutId)
                intent.putExtra("WORKOUT_DATE", System.currentTimeMillis())
                intent.putExtra("IS_NEW_WORKOUT", true)
                startActivity(intent)
            }
        }
    }

    private fun createBlankWorkout() {
        lifecycleScope.launch(Dispatchers.IO) {
            // Get most recent bodyweight
            val recentBodyweight = getMostRecentBodyweight()

            // Create new workout with most recent bodyweight
            val workoutId = db.workoutDao().insertWorkout(
                Workout(date = System.currentTimeMillis(), notes = "", bodyweight = recentBodyweight)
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

    /**
     * Gets the most recent bodyweight from any previous workout.
     * Returns null if no bodyweight has been recorded yet.
     */
    private suspend fun getMostRecentBodyweight(): Float? {
        return db.workoutDao().getMostRecentBodyweight()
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