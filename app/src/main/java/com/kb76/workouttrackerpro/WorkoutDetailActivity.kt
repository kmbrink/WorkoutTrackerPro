package com.kb76.workouttrackerpro

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent

class WorkoutDetailActivity : AppCompatActivity() {

    private lateinit var db: WorkoutDatabase
    private lateinit var adapter: ExerciseDetailAdapter
    private var workoutId: Long = -1
    private var isNewWorkout = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_workout_detail)

        // Enable back button
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        workoutId = intent.getLongExtra("WORKOUT_ID", -1)
        val workoutDate = intent.getLongExtra("WORKOUT_DATE", 0)
        isNewWorkout = intent.getBooleanExtra("IS_NEW_WORKOUT", false)

        val dateText = findViewById<TextView>(R.id.dateText)
        val dateFormat = SimpleDateFormat("MMMM dd, yyyy h:mm a", Locale.getDefault())
        dateText.text = dateFormat.format(Date(workoutDate))

        // Make date editable
        dateText.setOnClickListener {
            showEditDateDialog()
        }

        db = WorkoutDatabase.getDatabase(this, lifecycleScope)

        val recyclerView = findViewById<RecyclerView>(R.id.exercisesRecyclerView)
        adapter = ExerciseDetailAdapter(
            isEditable = true,
            onAddSet = { exerciseId -> showAddSetDialog(exerciseId) },
            onEditExercise = { exercise -> showEditExerciseDialog(exercise) },
            onEditSet = { set -> showEditSetDialog(set) },
            onAddComment = { exercise -> showAddCommentDialog(exercise) },
            onEditExerciseBodyParts = { exercise -> showEditBodyPartsDialog(exercise) },
            onViewHistory = { exerciseName -> showFullExerciseHistory(exerciseName) },
            onDeleteExercise = { exercise -> showDeleteExerciseDialog(exercise) }  // NEW
        )
        recyclerView.adapter = adapter
        recyclerView.layoutManager = LinearLayoutManager(this)

        loadExercises()

        // Always show add exercise button
        val fabAddExercise = findViewById<FloatingActionButton>(R.id.fabAddExercise)
        fabAddExercise.visibility = View.VISIBLE
        fabAddExercise.setOnClickListener { showAddExerciseDialog() }

        val deleteWorkoutButton = findViewById<Button>(R.id.deleteWorkoutButton)
        deleteWorkoutButton.setOnClickListener {
            showDeleteWorkoutDialog()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }

    private fun loadExercises() {
        lifecycleScope.launch {
            val exercises = withContext(Dispatchers.IO) {
                db.workoutDao().getExercisesForWorkout(workoutId).map { exercise ->
                    val sets = db.workoutDao().getSetsForExercise(exercise.id)
                    ExerciseWithSets(exercise, sets)
                }
            }
            adapter.updateExercises(exercises)
        }
    }

    private fun showAddExerciseDialog() {
        lifecycleScope.launch {
            val exercisesWithCategories = withContext(Dispatchers.IO) {
                db.workoutDao().getUniqueExerciseNamesWithCategories()
            }

            // Build list with headers
            val displayItems = mutableListOf<String>()
            val exerciseNames = mutableListOf<String>()  // Actual exercise names (no headers)

            var lastCategory = ""
            exercisesWithCategories.forEach { item ->
                if (item.category != lastCategory) {
                    // Add category header
                    displayItems.add("--- ${item.category.uppercase()} ---")
                    exerciseNames.add("")  // Placeholder for header (won't be clicked)
                    lastCategory = item.category
                }
                displayItems.add("  ${item.fullName}")
                exerciseNames.add(item.fullName)
            }

            displayItems.add("+ Add New Exercise")
            exerciseNames.add("+ Add New Exercise")

            displayItems.add("✏️ Manage Exercises")  // ADD THIS
            exerciseNames.add("✏️ Manage Exercises")  // ADD THIS

            AlertDialog.Builder(this@WorkoutDetailActivity)
                .setTitle("Select Exercise")
                .setItems(displayItems.toTypedArray()) { _, which ->
                    val selectedName = exerciseNames[which]
                    if (selectedName.isEmpty()) {
                        // Clicked on a header, do nothing
                        return@setItems
                    } else if (selectedName == "+ Add New Exercise") {
                        showAddNewExerciseDialog()
                    } else if (selectedName == "✏️ Manage Exercises") {  // ADD THIS
                        val intent = Intent(this@WorkoutDetailActivity, ManageExercisesActivity::class.java)
                        startActivity(intent)
                    } else {
                        showExerciseHistoryAndAdd(selectedName)
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }


    private fun showAddNewExerciseDialog() {
        val categories = arrayOf("Chest", "Back", "Legs", "Shoulders", "Arms - Biceps", "Arms - Triceps", "Core", "Cardio", "Other")

        AlertDialog.Builder(this)
            .setTitle("Select Category")
            .setItems(categories) { _, which ->
                val selectedCategory = categories[which]
                showExerciseNameInput(selectedCategory)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showExerciseNameInput(category: String) {
        val input = EditText(this).apply {
            hint = "Exercise name"
        }

        AlertDialog.Builder(this)
            .setTitle("New Exercise - $category")
            .setView(input)
            .setPositiveButton("Add") { _, _ ->
                val name = input.text.toString()
                if (name.isNotEmpty()) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        db.workoutDao().insertExerciseName(
                            ExerciseName(
                                fullName = name,
                                abbreviation = name.take(3).uppercase(),
                                defaultBodyParts = "",
                                category = category
                            )
                        )

                        // Add with empty body parts - NO DIALOG
                        saveExercise(name, emptyList())
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun saveExercise(name: String, bodyParts: List<String>) {
        lifecycleScope.launch(Dispatchers.IO) {
            val exerciseId = db.workoutDao().insertExercise(
                Exercise(workoutId = workoutId, exerciseName = name, bodyParts = bodyParts.joinToString(","))
            )
            bodyParts.forEach { bodyPart ->
                db.workoutDao().insertBodyPart(ExerciseBodyPart(exerciseId = exerciseId, bodyPart = bodyPart))
            }
            withContext(Dispatchers.Main) { loadExercises() }
        }
    }

    private fun showAddSetDialog(exerciseId: Long) {
        lifecycleScope.launch {
            // Get the last set to pre-fill values
            val lastSet = withContext(Dispatchers.IO) {
                val sets = db.workoutDao().getSetsForExercise(exerciseId)
                sets.lastOrNull()  // Get the most recent set
            }

            val dialogView = LinearLayout(this@WorkoutDetailActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(50, 20, 50, 20)
            }

            val repsInput = EditText(this@WorkoutDetailActivity).apply {
                hint = "Reps"
                inputType = android.text.InputType.TYPE_CLASS_NUMBER
                // Pre-fill with last set's reps
                lastSet?.let { setText(it.reps.toString()) }
            }

            val weightInput = EditText(this@WorkoutDetailActivity).apply {
                hint = "Weight (lbs)"
                inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                // Pre-fill with last set's weight
                lastSet?.let { setText(it.weight.toString()) }
            }

            dialogView.addView(repsInput)
            dialogView.addView(weightInput)

            AlertDialog.Builder(this@WorkoutDetailActivity)
                .setTitle("Add Set")
                .setView(dialogView)
                .setPositiveButton("Add") { _, _ ->
                    val reps = repsInput.text.toString().toIntOrNull() ?: 0
                    val weight = weightInput.text.toString().toFloatOrNull() ?: 0f
                    lifecycleScope.launch(Dispatchers.IO) {
                        val existingSets = db.workoutDao().getSetsForExercise(exerciseId)
                        val setNumber = existingSets.size + 1
                        db.workoutDao().insertSet(
                            ExerciseSet(exerciseId = exerciseId, setNumber = setNumber, reps = reps, weight = weight)
                        )
                        withContext(Dispatchers.Main) { loadExercises() }
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun showEditExerciseDialog(exercise: Exercise) {
        lifecycleScope.launch {
            val currentBodyParts = withContext(Dispatchers.IO) {
                db.workoutDao().getBodyPartsForExercise(exercise.id).map { it.bodyPart }
            }

            AlertDialog.Builder(this@WorkoutDetailActivity)
                .setTitle("Edit: ${exercise.exerciseName}")
                .setItems(arrayOf("Change Body Parts", "Delete Exercise")) { _, which ->
                    when (which) {
                        0 -> {
                            BodyPartSelectorDialog(this@WorkoutDetailActivity, currentBodyParts) { newBodyParts ->
                                lifecycleScope.launch(Dispatchers.IO) {
                                    db.workoutDao().deleteBodyPartsForExercise(exercise.id)
                                    newBodyParts.forEach { bodyPart ->
                                        db.workoutDao().insertBodyPart(ExerciseBodyPart(exerciseId = exercise.id, bodyPart = bodyPart))
                                    }
                                    db.workoutDao().updateExercise(exercise.copy(bodyParts = newBodyParts.joinToString(",")))
                                    withContext(Dispatchers.Main) { loadExercises() }
                                }
                            }.show()
                        }
                        1 -> {
                            AlertDialog.Builder(this@WorkoutDetailActivity)
                                .setTitle("Delete Exercise?")
                                .setMessage("This will delete all sets too.")
                                .setPositiveButton("Delete") { _, _ ->
                                    lifecycleScope.launch(Dispatchers.IO) {
                                        db.workoutDao().deleteExercise(exercise)
                                        withContext(Dispatchers.Main) { loadExercises() }
                                    }
                                }
                                .setNegativeButton("Cancel", null)
                                .show()
                        }
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun showEditSetDialog(set: ExerciseSet) {
        val dialogView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 20, 50, 20)
        }
        val repsInput = EditText(this).apply { setText(set.reps.toString()) }
        val weightInput = EditText(this).apply { setText(set.weight.toString()) }
        dialogView.addView(repsInput)
        dialogView.addView(weightInput)

        AlertDialog.Builder(this)
            .setTitle("Edit Set ${set.setNumber}")
            .setView(dialogView)
            .setPositiveButton("Save") { _, _ ->
                lifecycleScope.launch(Dispatchers.IO) {
                    db.workoutDao().updateSet(
                        set.copy(
                            reps = repsInput.text.toString().toIntOrNull() ?: set.reps,
                            weight = weightInput.text.toString().toFloatOrNull() ?: set.weight
                        )
                    )
                    withContext(Dispatchers.Main) { loadExercises() }
                }
            }
            .setNeutralButton("Delete") { _, _ ->
                lifecycleScope.launch(Dispatchers.IO) {
                    db.workoutDao().deleteSet(set)
                    withContext(Dispatchers.Main) { loadExercises() }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddCommentDialog(exercise: Exercise) {
        val input = EditText(this).apply {
            setText(exercise.comment)
            hint = "Add comment"
        }
        AlertDialog.Builder(this)
            .setTitle("Comment")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                lifecycleScope.launch(Dispatchers.IO) {
                    db.workoutDao().updateExercise(
                        exercise.copy(comment = input.text.toString())
                    )
                    withContext(Dispatchers.Main) { loadExercises() }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showEditBodyPartsDialog(exercise: Exercise) {
        lifecycleScope.launch {
            val currentBodyParts = withContext(Dispatchers.IO) {
                db.workoutDao().getBodyPartsForExercise(exercise.id).map { it.bodyPart }
            }

            BodyPartSelectorDialog(this@WorkoutDetailActivity, currentBodyParts) { newBodyParts ->
                lifecycleScope.launch(Dispatchers.IO) {
                    db.workoutDao().deleteBodyPartsForExercise(exercise.id)

                    newBodyParts.forEach { bodyPart ->
                        db.workoutDao().insertBodyPart(ExerciseBodyPart(exerciseId = exercise.id, bodyPart = bodyPart))
                    }

                    db.workoutDao().updateExercise(exercise.copy(bodyParts = newBodyParts.joinToString(",")))

                    withContext(Dispatchers.Main) { loadExercises() }
                }
            }.show()
        }
    }

    private fun showExerciseHistoryAndAdd(exerciseName: String) {
        lifecycleScope.launch {
            val lastExercise: Exercise?
            val lastSets: List<ExerciseSet>
            val bodyPartsList: List<String>
            val pr: Float

            withContext(Dispatchers.IO) {
                val lastEx = db.workoutDao().getLastExerciseInstance(exerciseName, workoutId)
                lastExercise = lastEx
                lastSets = lastEx?.let { db.workoutDao().getSetsForExercise(it.id) } ?: emptyList()
                val bodyParts = db.workoutDao().getMostRecentBodyPartsForExerciseName(exerciseName)
                bodyPartsList = bodyParts?.split(",")?.map { it.trim() } ?: emptyList()
                pr = db.workoutDao().getPersonalRecord(exerciseName) ?: 0f
            }

            val message = if (lastSets.isNotEmpty()) {
                val setsSummary = lastSets.joinToString("\n") { set ->
                    "  Set ${set.setNumber}: ${set.reps} reps @ ${set.weight} lbs"
                }
                val avgWeight = lastSets.map { it.weight }.average().toFloat()
                val maxWeight = lastSets.maxOf { it.weight }
                "Last time (${lastSets.size} sets):\n$setsSummary\n\n" +
                        "Avg: $avgWeight lbs | Max: $maxWeight lbs\n" +
                        "PR: $pr lbs"
            } else {
                "First time doing this exercise!"
            }

            AlertDialog.Builder(this@WorkoutDetailActivity)
                .setTitle(exerciseName)
                .setMessage(message)
                .setPositiveButton("Copy Last Workout") { _, _ ->
                    lifecycleScope.launch(Dispatchers.IO) {
                        // Check if exercise already exists in this workout
                        val existingExercises = db.workoutDao().getExercisesForWorkout(workoutId)
                        val existingExercise = existingExercises.find { it.exerciseName == exerciseName }

                        if (existingExercise != null) {
                            // Exercise exists - just add sets to it
                            val existingSets = db.workoutDao().getSetsForExercise(existingExercise.id)
                            val startingSetNumber = existingSets.size + 1

                            lastSets.forEachIndexed { index, oldSet ->
                                db.workoutDao().insertSet(
                                    ExerciseSet(
                                        exerciseId = existingExercise.id,
                                        setNumber = startingSetNumber + index,
                                        reps = oldSet.reps,
                                        weight = oldSet.weight
                                    )
                                )
                            }

                            withContext(Dispatchers.Main) {
                                loadExercises()
                                Toast.makeText(this@WorkoutDetailActivity, "Added ${lastSets.size} sets", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            // Exercise doesn't exist - create it with sets
                            val newExerciseId = db.workoutDao().insertExercise(
                                Exercise(
                                    workoutId = workoutId,
                                    exerciseName = exerciseName,
                                    bodyParts = bodyPartsList.joinToString(",")
                                )
                            )

                            bodyPartsList.forEach { bodyPart ->
                                db.workoutDao().insertBodyPart(
                                    ExerciseBodyPart(exerciseId = newExerciseId, bodyPart = bodyPart)
                                )
                            }

                            lastSets.forEachIndexed { index, oldSet ->
                                db.workoutDao().insertSet(
                                    ExerciseSet(
                                        exerciseId = newExerciseId,
                                        setNumber = index + 1,
                                        reps = oldSet.reps,
                                        weight = oldSet.weight
                                    )
                                )
                            }

                            withContext(Dispatchers.Main) {
                                loadExercises()
                                Toast.makeText(this@WorkoutDetailActivity, "Copied ${lastSets.size} sets", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
                .setNeutralButton("Add Empty") { _, _ ->
                    // Add empty - NO DIALOG
                    saveExercise(exerciseName, bodyPartsList)
                }
                .setNeutralButton("View Full History") { _, _ ->
                    showFullExerciseHistory(exerciseName)
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun showFullExerciseHistory(exerciseName: String) {
        lifecycleScope.launch {
            val history = withContext(Dispatchers.IO) {
                db.workoutDao().getExerciseHistory(exerciseName).map { exercise ->
                    val sets = db.workoutDao().getSetsForExercise(exercise.id)
                    val workout = db.workoutDao().getWorkoutById(exercise.workoutId)
                    Triple(exercise, sets, workout?.date ?: 0L)
                }
            }

            if (history.isEmpty()) {
                AlertDialog.Builder(this@WorkoutDetailActivity)
                    .setTitle("$exerciseName - History")
                    .setMessage("No history found")
                    .setPositiveButton("Close", null)
                    .show()
                return@launch
            }

            val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())

            val items = history.map { (exercise, sets, date) ->
                val dateStr = dateFormat.format(Date(date))
                val setsSummary = sets.joinToString(", ") { "${it.reps}@${it.weight.toInt()}" }
                "$dateStr: $setsSummary"
            }.toTypedArray()

            AlertDialog.Builder(this@WorkoutDetailActivity)
                .setTitle("$exerciseName - History (tap to copy)")
                .setItems(items) { _, which ->
                    val (selectedExercise, selectedSets, _) = history[which]
                    val bodyParts = selectedExercise.bodyParts.split(",").map { it.trim() }

                    lifecycleScope.launch(Dispatchers.IO) {
                        // Check if exercise already exists
                        val existingExercises = db.workoutDao().getExercisesForWorkout(workoutId)
                        val existingExercise = existingExercises.find { it.exerciseName == exerciseName }

                        if (existingExercise != null) {
                            // Add sets to existing exercise
                            val existingSets = db.workoutDao().getSetsForExercise(existingExercise.id)
                            val startingSetNumber = existingSets.size + 1

                            selectedSets.forEachIndexed { index, oldSet ->
                                db.workoutDao().insertSet(
                                    ExerciseSet(
                                        exerciseId = existingExercise.id,
                                        setNumber = startingSetNumber + index,
                                        reps = oldSet.reps,
                                        weight = oldSet.weight
                                    )
                                )
                            }

                            withContext(Dispatchers.Main) {
                                loadExercises()
                                Toast.makeText(this@WorkoutDetailActivity, "Added ${selectedSets.size} sets", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            // Create new exercise with sets
                            val newExerciseId = db.workoutDao().insertExercise(
                                Exercise(
                                    workoutId = workoutId,
                                    exerciseName = exerciseName,
                                    bodyParts = bodyParts.joinToString(",")
                                )
                            )

                            bodyParts.forEach { bodyPart ->
                                db.workoutDao().insertBodyPart(
                                    ExerciseBodyPart(exerciseId = newExerciseId, bodyPart = bodyPart)
                                )
                            }

                            selectedSets.forEachIndexed { index, oldSet ->
                                db.workoutDao().insertSet(
                                    ExerciseSet(
                                        exerciseId = newExerciseId,
                                        setNumber = index + 1,
                                        reps = oldSet.reps,
                                        weight = oldSet.weight
                                    )
                                )
                            }

                            withContext(Dispatchers.Main) {
                                loadExercises()
                                Toast.makeText(this@WorkoutDetailActivity, "Copied ${selectedSets.size} sets", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
                .setNeutralButton("Add Empty") { _, _ ->
                    lifecycleScope.launch(Dispatchers.IO) {
                        val bodyParts = db.workoutDao().getMostRecentBodyPartsForExerciseName(exerciseName)
                        val bodyPartsList = bodyParts?.split(",")?.map { it.trim() } ?: emptyList()
                        saveExercise(exerciseName, bodyPartsList)
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun showDeleteExerciseDialog(exercise: Exercise) {
        AlertDialog.Builder(this)
            .setTitle("Delete Exercise")
            .setMessage("Delete ${exercise.exerciseName} and all its sets?")
            .setPositiveButton("Delete") { _, _ ->
                lifecycleScope.launch(Dispatchers.IO) {
                    db.workoutDao().deleteExercise(exercise.id)
                    withContext(Dispatchers.Main) {
                        loadExercises()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDeleteWorkoutDialog() {
        AlertDialog.Builder(this)
            .setTitle("Delete Workout")
            .setMessage("Delete this entire workout? This cannot be undone.")
            .setPositiveButton("Delete") { _, _ ->
                lifecycleScope.launch(Dispatchers.IO) {
                    db.workoutDao().deleteWorkout(workoutId)
                    withContext(Dispatchers.Main) {
                        finish()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showEditDateDialog() {
        val calendar = Calendar.getInstance()

        // Get current workout date
        lifecycleScope.launch {
            val workout = withContext(Dispatchers.IO) {
                db.workoutDao().getWorkoutById(workoutId)
            }

            workout?.let {
                calendar.timeInMillis = it.date

                // Show date picker
                val datePickerDialog = android.app.DatePickerDialog(
                    this@WorkoutDetailActivity,
                    { _, year, month, dayOfMonth ->
                        // After date is picked, show time picker
                        val timePickerDialog = android.app.TimePickerDialog(
                            this@WorkoutDetailActivity,
                            { _, hourOfDay, minute ->
                                // Update calendar with selected date and time
                                calendar.set(year, month, dayOfMonth, hourOfDay, minute)

                                // Save updated date
                                lifecycleScope.launch(Dispatchers.IO) {
                                    db.workoutDao().updateWorkout(workout.copy(date = calendar.timeInMillis))

                                    withContext(Dispatchers.Main) {
                                        // Update displayed date
                                        val dateText = findViewById<TextView>(R.id.dateText)
                                        val dateFormat = SimpleDateFormat("MMMM dd, yyyy h:mm a", Locale.getDefault())
                                        dateText.text = dateFormat.format(Date(calendar.timeInMillis))

                                        Toast.makeText(this@WorkoutDetailActivity, "Date updated!", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            calendar.get(Calendar.HOUR_OF_DAY),
                            calendar.get(Calendar.MINUTE),
                            false
                        )
                        timePickerDialog.show()
                    },
                    calendar.get(Calendar.YEAR),
                    calendar.get(Calendar.MONTH),
                    calendar.get(Calendar.DAY_OF_MONTH)
                )
                datePickerDialog.show()
            }
        }
    }


}  // <-- This is the class closing brace