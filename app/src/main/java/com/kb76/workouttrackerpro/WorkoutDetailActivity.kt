package com.kb76.workouttrackerpro

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.view.inputmethod.InputMethodManager
import android.content.Context

class WorkoutDetailActivity : AppCompatActivity() {

    private lateinit var db: WorkoutDatabase
    private lateinit var adapter: ExerciseDetailAdapter
    private lateinit var recyclerView: RecyclerView
    private var workoutId: Long = -1
    private var isNewWorkout = false

    private lateinit var workoutNotesText: TextView
    private lateinit var addWorkoutNotesBtn: TextView
    private lateinit var bodyweightButton: TextView  // NEW: Bodyweight button

    override fun onCreate(savedInstanceState: Bundle?) {
        // Force light mode
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)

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

        // Initialize workout notes views
        workoutNotesText = findViewById(R.id.workoutNotesText)
        addWorkoutNotesBtn = findViewById(R.id.addWorkoutNotesBtn)

        // NEW: Initialize bodyweight button
        bodyweightButton = findViewById(R.id.bodyweightButton)

        // Set up click listeners for workout notes
        workoutNotesText.setOnClickListener { showEditWorkoutNotesDialog() }
        addWorkoutNotesBtn.setOnClickListener { showEditWorkoutNotesDialog() }

        // Load workout to display notes and bodyweight
        loadWorkout()

        // NEW: Setup bodyweight button after loading workout
        setupBodyweightButton()

        recyclerView = findViewById<RecyclerView>(R.id.exercisesRecyclerView)
        adapter = ExerciseDetailAdapter(
            isEditable = true,
            onAddSet = { exerciseId -> showAddSetDialog(exerciseId) },
            onEditExercise = { exercise -> showEditExerciseDialog(exercise) },
            onEditSet = { set -> showEditSetDialog(set) },
            onAddComment = { exercise -> showAddCommentDialog(exercise) },
            onEditExerciseBodyParts = { exercise -> showEditBodyPartsDialog(exercise) },
            onViewHistory = { exerciseName -> showFullExerciseHistory(exerciseName) },
            onDeleteExercise = { exercise -> showDeleteExerciseDialog(exercise) },
            onCycleSetType = { set, nextType ->
                lifecycleScope.launch(Dispatchers.IO) {
                    val updatedSet = set.copy(setType = nextType)
                    db.workoutDao().updateSet(updatedSet)
                    withContext(Dispatchers.Main) {
                        loadExercises()
                    }
                }
            },
            onSaveSetComment = { set, comment ->
                lifecycleScope.launch(Dispatchers.IO) {
                    val updatedSet = set.copy(comment = comment)
                    db.workoutDao().updateSet(updatedSet)
                    withContext(Dispatchers.Main) {
                        loadExercises()
                    }
                }
            }
        )
        recyclerView.adapter = adapter
        recyclerView.layoutManager = LinearLayoutManager(this)

        loadExercises()

        // Always show add exercise button
        val fabAddExercise = findViewById<ExtendedFloatingActionButton>(R.id.fabAddExercise)
        fabAddExercise.visibility = View.VISIBLE
        fabAddExercise.setOnClickListener { showAddExerciseDialog() }

        val deleteWorkoutButton = findViewById<Button>(R.id.deleteWorkoutButton)
        deleteWorkoutButton.setOnClickListener {
            showDeleteWorkoutDialog()
        }

        val summaryButton = findViewById<TextView>(R.id.summaryButton)
        summaryButton.setOnClickListener {
            showWorkoutSummary()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }

    /**
     * Formats weight as integer (e.g., "135") if it's a whole number,
     * otherwise shows decimal (e.g., "12.5")
     */
    private fun formatWeight(weight: Float): String {
        return if (weight == weight.toInt().toFloat()) {
            weight.toInt().toString()
        } else {
            weight.toString()
        }
    }

    private fun loadExercises(scrollToBottom: Boolean = false) {
        lifecycleScope.launch {
            val exercises = withContext(Dispatchers.IO) {
                db.workoutDao().getExercisesForWorkout(workoutId).map { exercise ->
                    val sets = db.workoutDao().getSetsForExercise(exercise.id)
                    ExerciseWithSets(exercise, sets)
                }
            }
            adapter.updateExercises(exercises)

            // Scroll to bottom if requested (when adding new exercise)
            if (scrollToBottom && exercises.isNotEmpty()) {
                recyclerView.postDelayed({
                    recyclerView.smoothScrollToPosition(exercises.size - 1)
                }, 100)
            }
        }
    }

    private fun showAddExerciseDialog() {
        lifecycleScope.launch {
            // Get exercises already in this workout
            val exercisesInWorkout = withContext(Dispatchers.IO) {
                db.workoutDao().getExercisesForWorkout(workoutId).map { it.exerciseName }
            }

            // Get all available exercises
            val exercisesWithCategories = withContext(Dispatchers.IO) {
                db.workoutDao().getUniqueExerciseNamesWithCategories()
            }

            // Filter out exercises already in workout
            val availableExercises = exercisesWithCategories.filter {
                !exercisesInWorkout.contains(it.fullName)
            }

            // Build list with headers
            val displayItems = mutableListOf<String>()
            val exerciseNames = mutableListOf<String>()  // Actual exercise names (no headers)

            var lastCategory = ""
            availableExercises.forEach { item ->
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

            displayItems.add("✏️ Manage Exercises")
            exerciseNames.add("✏️ Manage Exercises")

            AlertDialog.Builder(this@WorkoutDetailActivity)
                .setTitle("Select Exercise")
                .setItems(displayItems.toTypedArray()) { _, which ->
                    val selectedName = exerciseNames[which]
                    if (selectedName.isEmpty()) {
                        // Clicked on a header, do nothing
                        return@setItems
                    } else if (selectedName == "+ Add New Exercise") {
                        showAddNewExerciseDialog()
                    } else if (selectedName == "✏️ Manage Exercises") {
                        val intent = Intent(this@WorkoutDetailActivity, ManageExercisesActivity::class.java)
                        startActivity(intent)
                    } else {
                        addExerciseToWorkout(selectedName)
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun showAddNewExerciseDialog() {
        val input = EditText(this)
        input.hint = "Exercise Name"
        input.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS

        AlertDialog.Builder(this)
            .setTitle("Add New Exercise")
            .setView(input)
            .setPositiveButton("Add") { _, _ ->
                val exerciseName = input.text.toString().trim()
                if (exerciseName.isNotEmpty()) {
                    // Save to database then add to workout
                    lifecycleScope.launch(Dispatchers.IO) {
                        // Check if exercise name already exists
                        val existing = db.workoutDao().getExerciseNameByName(exerciseName)
                        if (existing == null) {
                            val newExerciseName = ExerciseName(
                                fullName = exerciseName,
                                abbreviation = exerciseName.take(3).uppercase(),
                                defaultBodyParts = "",
                                category = "Other"
                            )
                            db.workoutDao().insertExerciseName(newExerciseName)
                        }

                        withContext(Dispatchers.Main) {
                            addExerciseToWorkout(exerciseName)
                        }
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun addExerciseToWorkout(exerciseName: String) {
        lifecycleScope.launch {
            // Get last exercise instance and its sets
            val lastExercise = withContext(Dispatchers.IO) {
                db.workoutDao().getLastExerciseInstance(exerciseName, workoutId)
            }

            val lastSets = if (lastExercise != null) {
                withContext(Dispatchers.IO) {
                    db.workoutDao().getSetsForExercise(lastExercise.id)
                }
            } else {
                emptyList()
            }

            // Build dialog
            val dialogView = layoutInflater.inflate(R.layout.dialog_new_workout, null)
            val dialog = AlertDialog.Builder(this@WorkoutDetailActivity)
                .setTitle("Add $exerciseName")
                .setView(dialogView)
                .create()

            // Find views
            val copyLastOption = dialogView.findViewById<LinearLayout>(R.id.optionCopyLast)
            val copyLastTitle = dialogView.findViewById<TextView>(R.id.copyLastTitle)
            val copyLastSubtitle = dialogView.findViewById<TextView>(R.id.copyLastSubtitle)
            val pickPastOption = dialogView.findViewById<LinearLayout>(R.id.optionPickPast)
            val startBlankOption = dialogView.findViewById<LinearLayout>(R.id.optionStartBlank)

            // Setup Copy Last option
            if (lastSets.isNotEmpty()) {
                val setsSummary = lastSets.take(3).joinToString(", ") { "${it.reps}@${it.weight.toInt()}" }
                val moreText = if (lastSets.size > 3) " + ${lastSets.size - 3} more" else ""

                copyLastSubtitle.text = "$setsSummary$moreText"
                copyLastOption.setOnClickListener {
                    dialog.dismiss()
                    createExerciseFromLast(exerciseName, lastExercise!!)
                }
            } else {
                // Gray out - no history
                copyLastOption.isEnabled = false
                copyLastOption.alpha = 0.4f
                copyLastSubtitle.text = "No history for this exercise"
            }

            // Setup Pick Past option
            if (lastSets.isNotEmpty()) {
                pickPastOption.setOnClickListener {
                    dialog.dismiss()
                    showExerciseHistoryDialog(exerciseName)
                }
            } else {
                // Gray out - no history
                pickPastOption.isEnabled = false
                pickPastOption.alpha = 0.4f
            }

            // Setup Start Blank option (always enabled)
            startBlankOption.setOnClickListener {
                dialog.dismiss()
                createBlankExercise(exerciseName)
            }

            dialog.show()
        }
    }

    private fun createExerciseFromLast(exerciseName: String, templateExercise: Exercise) {
        lifecycleScope.launch(Dispatchers.IO) {
            // Get body parts
            val bodyParts = db.workoutDao().getMostRecentBodyPartsForExerciseName(exerciseName)
                ?: db.workoutDao().getExerciseNameByName(exerciseName)?.defaultBodyParts
                ?: ""

            // Create new exercise
            val newExercise = Exercise(
                workoutId = workoutId,
                exerciseName = exerciseName,
                bodyParts = bodyParts,
                comment = ""
            )
            val exerciseId = db.workoutDao().insertExercise(newExercise)

            // Copy sets from template
            val lastSets = db.workoutDao().getSetsForExercise(templateExercise.id)
            lastSets.forEachIndexed { index, lastSet ->
                val newSet = ExerciseSet(
                    exerciseId = exerciseId,
                    setNumber = index + 1,
                    reps = lastSet.reps,
                    weight = lastSet.weight,
                    setType = lastSet.setType,
                    repsDetail = lastSet.repsDetail,
                    weightsDetail = lastSet.weightsDetail
                )
                db.workoutDao().insertSet(newSet)
            }

            withContext(Dispatchers.Main) {
                loadExercises(scrollToBottom = true)
            }
        }
    }

    private fun createBlankExercise(exerciseName: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            // Get body parts
            val bodyParts = db.workoutDao().getMostRecentBodyPartsForExerciseName(exerciseName)
                ?: db.workoutDao().getExerciseNameByName(exerciseName)?.defaultBodyParts
                ?: ""

            // Create new exercise with NO sets - user will add their own
            val newExercise = Exercise(
                workoutId = workoutId,
                exerciseName = exerciseName,
                bodyParts = bodyParts,
                comment = ""
            )
            db.workoutDao().insertExercise(newExercise)

            withContext(Dispatchers.Main) {
                loadExercises(scrollToBottom = true)
            }
        }
    }

    private fun showExerciseHistoryDialog(exerciseName: String) {
        lifecycleScope.launch {
            // Get all past workouts where this exercise was done
            val allWorkouts = withContext(Dispatchers.IO) {
                db.workoutDao().getWorkoutsInRange(0, System.currentTimeMillis())
            }

            val exerciseHistory = mutableListOf<Pair<Long, Exercise>>()

            withContext(Dispatchers.IO) {
                for (workout in allWorkouts) {
                    if (workout.id == workoutId) continue // Skip current workout

                    val exercises = db.workoutDao().getExercisesForWorkout(workout.id)
                    val matchingExercise = exercises.firstOrNull { it.exerciseName == exerciseName }
                    if (matchingExercise != null) {
                        exerciseHistory.add(workout.date to matchingExercise)
                    }
                }
            }

            if (exerciseHistory.isEmpty()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@WorkoutDetailActivity, "No history found", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }

            // Sort by most recent first
            exerciseHistory.sortByDescending { it.first }

            // Build dialog items
            val items = exerciseHistory.map { (date, exercise) ->
                val dateFormat = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                val dateStr = dateFormat.format(Date(date))

                val sets = withContext(Dispatchers.IO) {
                    db.workoutDao().getSetsForExercise(exercise.id)
                }

                val setsSummary = sets.take(3).joinToString(", ") { "${it.reps}@${it.weight.toInt()}" }
                val moreText = if (sets.size > 3) " + ${sets.size - 3} more" else ""

                "$dateStr\n$setsSummary$moreText\n"  // Double newline for visual separation
            }.toTypedArray()

            withContext(Dispatchers.Main) {
                AlertDialog.Builder(this@WorkoutDetailActivity)
                    .setTitle("Pick Past $exerciseName Workout")
                    .setItems(items) { _, which ->
                        val selectedExercise = exerciseHistory[which].second
                        createExerciseFromLast(exerciseName, selectedExercise)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
    }


    private fun showEditExerciseDialog(exercise: Exercise) {
        val input = EditText(this)
        input.setText(exercise.exerciseName)

        AlertDialog.Builder(this)
            .setTitle("Edit Exercise Name")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val newName = input.text.toString()
                if (newName.isNotEmpty()) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        val updated = exercise.copy(exerciseName = newName)
                        db.workoutDao().updateExercise(updated)
                        withContext(Dispatchers.Main) {
                            loadExercises()
                        }
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddSetDialog(exerciseId: Long) {
        lifecycleScope.launch {
            val sets = withContext(Dispatchers.IO) {
                db.workoutDao().getSetsForExercise(exerciseId)
            }

            val lastSet = sets.maxByOrNull { it.setNumber }
            val newSetNumber = (lastSet?.setNumber ?: 0) + 1

            withContext(Dispatchers.Main) {
                // Open edit dialog for the new set
                val dialogView = layoutInflater.inflate(R.layout.dialog_edit_set, null)

                val repsInput = dialogView.findViewById<EditText>(R.id.repsInput)
                val weightInput = dialogView.findViewById<EditText>(R.id.weightInput)
                val repsDetailInput = dialogView.findViewById<EditText>(R.id.repsDetailInput)
                val weightsDetailInput = dialogView.findViewById<EditText>(R.id.weightsDetailInput)
                val repsDetailLabel = dialogView.findViewById<TextView>(R.id.repsDetailLabel)
                val weightsDetailLabel = dialogView.findViewById<TextView>(R.id.weightsDetailLabel)

                // Pre-fill with last set values if it exists
                if (lastSet != null) {
                    repsInput.setText(lastSet.reps.toString())
                    weightInput.setText(formatWeight(lastSet.weight))
                    repsDetailInput.setText(lastSet.repsDetail)
                    weightsDetailInput.setText(lastSet.weightsDetail)
                } else {
                    // First set: show 0 in both fields
                    repsInput.setText("0")
                    weightInput.setText("0")
                }

                // Hide detail fields initially (they'll show based on set type cycling)
                repsDetailLabel.visibility = View.GONE
                repsDetailInput.visibility = View.GONE
                weightsDetailLabel.visibility = View.GONE
                weightsDetailInput.visibility = View.GONE

                val dialog = AlertDialog.Builder(this@WorkoutDetailActivity)
                    .setTitle("Add Set")
                    .setView(dialogView)
                    .setPositiveButton("Save") { _, _ ->
                        val reps = repsInput.text.toString().toIntOrNull() ?: 0
                        val weight = weightInput.text.toString().toFloatOrNull() ?: 0f
                        val repsDetail = repsDetailInput.text.toString()
                        val weightsDetail = weightsDetailInput.text.toString()
                        val setType = lastSet?.setType ?: "working"

                        val newSet = ExerciseSet(
                            exerciseId = exerciseId,
                            setNumber = newSetNumber,
                            reps = reps,
                            weight = weight,
                            setType = setType,
                            repsDetail = repsDetail,
                            weightsDetail = weightsDetail
                        )

                        lifecycleScope.launch(Dispatchers.IO) {
                            db.workoutDao().insertSet(newSet)
                            withContext(Dispatchers.Main) {
                                loadExercises()
                            }
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .create()

                dialog.show()

                // Auto-focus on reps input
                repsInput.requestFocus()
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                repsInput.postDelayed({
                    imm.showSoftInput(repsInput, InputMethodManager.SHOW_IMPLICIT)
                }, 100)
            }
        }
    }

    private fun showEditSetDialog(set: ExerciseSet) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_edit_set, null)

        val repsInput = dialogView.findViewById<EditText>(R.id.repsInput)
        val weightInput = dialogView.findViewById<EditText>(R.id.weightInput)
        val repsDetailInput = dialogView.findViewById<EditText>(R.id.repsDetailInput)
        val weightsDetailInput = dialogView.findViewById<EditText>(R.id.weightsDetailInput)
        val repsDetailLabel = dialogView.findViewById<TextView>(R.id.repsDetailLabel)
        val weightsDetailLabel = dialogView.findViewById<TextView>(R.id.weightsDetailLabel)

        repsInput.setText(set.reps.toString())
        weightInput.setText(formatWeight(set.weight))
        repsDetailInput.setText(set.repsDetail)
        weightsDetailInput.setText(set.weightsDetail)

        // Show/hide detail fields based on set type
        when (set.setType) {
            "myoreps" -> {
                repsDetailLabel.visibility = View.VISIBLE
                repsDetailInput.visibility = View.VISIBLE
                repsDetailLabel.text = "Additional reps (e.g., 4,3,3,2):"
                weightsDetailLabel.visibility = View.GONE
                weightsDetailInput.visibility = View.GONE
            }
            "dropset" -> {
                repsDetailLabel.visibility = View.VISIBLE
                repsDetailInput.visibility = View.VISIBLE
                repsDetailLabel.text = "Drop set reps (e.g., 7,5):"
                weightsDetailLabel.visibility = View.VISIBLE
                weightsDetailInput.visibility = View.VISIBLE
            }
            else -> {
                repsDetailLabel.visibility = View.GONE
                repsDetailInput.visibility = View.GONE
                weightsDetailLabel.visibility = View.GONE
                weightsDetailInput.visibility = View.GONE
            }
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("Edit Set")
            .setView(dialogView)
            .setPositiveButton("Save") { _, _ ->
                val newReps = repsInput.text.toString().toIntOrNull() ?: set.reps
                val newWeight = weightInput.text.toString().toFloatOrNull() ?: set.weight
                val newRepsDetail = repsDetailInput.text.toString()
                val newWeightsDetail = weightsDetailInput.text.toString()

                lifecycleScope.launch(Dispatchers.IO) {
                    val updatedSet = set.copy(
                        reps = newReps,
                        weight = newWeight,
                        repsDetail = newRepsDetail,
                        weightsDetail = newWeightsDetail
                    )
                    db.workoutDao().updateSet(updatedSet)
                    withContext(Dispatchers.Main) {
                        loadExercises()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Delete") { _, _ ->
                lifecycleScope.launch(Dispatchers.IO) {
                    db.workoutDao().deleteSet(set)
                    withContext(Dispatchers.Main) {
                        loadExercises()
                    }
                }
            }
            .create()

        dialog.show()
    }

    private fun showAddCommentDialog(exercise: Exercise) {
        val input = EditText(this)
        input.setText(exercise.comment)
        input.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
        input.minLines = 2

        AlertDialog.Builder(this)
            .setTitle("Exercise Notes")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val newComment = input.text.toString()
                lifecycleScope.launch(Dispatchers.IO) {
                    val updated = exercise.copy(comment = newComment)
                    db.workoutDao().updateExercise(updated)
                    withContext(Dispatchers.Main) {
                        loadExercises()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showEditBodyPartsDialog(exercise: Exercise) {
        lifecycleScope.launch {
            val allBodyParts = withContext(Dispatchers.IO) {
                db.workoutDao().getActiveBodyPartNames()
            }

            if (allBodyParts.isEmpty()) {
                Toast.makeText(this@WorkoutDetailActivity, "No body parts available. Add them in settings.", Toast.LENGTH_SHORT).show()
                return@launch
            }

            val currentBodyParts = exercise.bodyParts.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val selectedItems = BooleanArray(allBodyParts.size) { index ->
                allBodyParts[index] in currentBodyParts
            }

            AlertDialog.Builder(this@WorkoutDetailActivity)
                .setTitle("Select Body Parts")
                .setMultiChoiceItems(
                    allBodyParts.toTypedArray(),
                    selectedItems
                ) { _, which, isChecked ->
                    selectedItems[which] = isChecked
                }
                .setPositiveButton("Save") { _, _ ->
                    val selectedBodyParts = allBodyParts.filterIndexed { index, _ ->
                        selectedItems[index]
                    }.joinToString(", ")

                    lifecycleScope.launch(Dispatchers.IO) {
                        val updated = exercise.copy(bodyParts = selectedBodyParts)
                        db.workoutDao().updateExercise(updated)
                        withContext(Dispatchers.Main) {
                            loadExercises()
                        }
                    }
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
                val setsSummary = sets.joinToString(", ") { set ->
                    val badge = when (set.setType) {
                        "working" -> "W"
                        "myoreps" -> "M"
                        "dropset" -> "D"
                        "negative" -> "N"
                        "partial" -> "P"
                        "warmup" -> "WU"  // Warmup distinct from Working
                        else -> "W"
                    }

                    when (set.setType) {
                        "myoreps" -> {
                            if (set.repsDetail.isNotEmpty()) {
                                "$badge ${set.reps},${set.repsDetail.replace(",", ",")}@${set.weight.toInt()}"
                            } else {
                                "$badge ${set.reps}@${set.weight.toInt()}"
                            }
                        }
                        "dropset" -> {
                            if (set.weightsDetail.isNotEmpty() && set.repsDetail.isNotEmpty()) {
                                val weights = set.weightsDetail.split(",")
                                val reps = set.repsDetail.split(",")
                                val drops = weights.zip(reps).joinToString(",") { (w, r) ->
                                    "${r.trim()}@${w.trim().toDoubleOrNull()?.toInt() ?: w.trim()}"
                                }
                                "$badge ${set.reps}@${set.weight.toInt()},$drops"
                            } else {
                                "$badge ${set.reps}@${set.weight.toInt()}"
                            }
                        }
                        else -> {
                            "$badge ${set.reps}@${set.weight.toInt()}"
                        }
                    }
                }
                "$dateStr: $setsSummary"
            }.toTypedArray()

            AlertDialog.Builder(this@WorkoutDetailActivity)
                .setTitle("$exerciseName - History (tap to copy)")
                .setItems(items) { _, which ->
                    val (selectedExercise, selectedSets, _) = history[which]
                    val bodyParts = selectedExercise.bodyParts.split(",").map { it.trim() }

                    lifecycleScope.launch(Dispatchers.IO) {
                        val existingExercises = db.workoutDao().getExercisesForWorkout(workoutId)
                        val existingExercise = existingExercises.find { it.exerciseName == exerciseName }

                        if (existingExercise != null) {
                            val existingSets = db.workoutDao().getSetsForExercise(existingExercise.id)
                            val startingSetNumber = existingSets.size + 1

                            selectedSets.forEachIndexed { index, oldSet ->
                                db.workoutDao().insertSet(
                                    ExerciseSet(
                                        exerciseId = existingExercise.id,
                                        setNumber = startingSetNumber + index,
                                        reps = oldSet.reps,
                                        weight = oldSet.weight,
                                        setType = oldSet.setType,
                                        repsDetail = oldSet.repsDetail,
                                        weightsDetail = oldSet.weightsDetail
                                    )
                                )
                            }

                            withContext(Dispatchers.Main) {
                                loadExercises()
                                Toast.makeText(this@WorkoutDetailActivity, "Added ${selectedSets.size} sets", Toast.LENGTH_SHORT).show()
                            }
                        } else {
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
                                        weight = oldSet.weight,
                                        setType = oldSet.setType,
                                        repsDetail = oldSet.repsDetail,
                                        weightsDetail = oldSet.weightsDetail
                                    )
                                )
                            }

                            withContext(Dispatchers.Main) {
                                loadExercises(scrollToBottom = true)
                                Toast.makeText(this@WorkoutDetailActivity, "Copied ${selectedSets.size} sets", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
                .setNeutralButton("📊 View Progress") { _, _ ->
                    // Open analytics with this exercise pre-selected
                    val intent = Intent(this@WorkoutDetailActivity, AnalyticsActivity::class.java)
                    intent.putExtra("EXERCISE_NAME", exerciseName)
                    startActivity(intent)
                }
                .setNegativeButton("Close", null)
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

        lifecycleScope.launch {
            val workout = withContext(Dispatchers.IO) {
                db.workoutDao().getWorkoutById(workoutId)
            }

            workout?.let {
                calendar.timeInMillis = it.date

                val datePickerDialog = android.app.DatePickerDialog(
                    this@WorkoutDetailActivity,
                    { _, year, month, dayOfMonth ->
                        val timePickerDialog = android.app.TimePickerDialog(
                            this@WorkoutDetailActivity,
                            { _, hourOfDay, minute ->
                                calendar.set(year, month, dayOfMonth, hourOfDay, minute)

                                lifecycleScope.launch(Dispatchers.IO) {
                                    db.workoutDao().updateWorkout(workout.copy(date = calendar.timeInMillis))

                                    withContext(Dispatchers.Main) {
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

    private fun loadWorkout() {
        lifecycleScope.launch {
            val workout = withContext(Dispatchers.IO) {
                db.workoutDao().getWorkoutById(workoutId)
            }

            if (workout != null) {
                displayWorkoutNotes(workout.notes)
                updateBodyweightButtonText(workout)  // NEW: Update bodyweight display
            }
        }
    }

    private fun displayWorkoutNotes(notes: String) {
        val trimmedNotes = notes.trim()
        if (trimmedNotes.isNotEmpty()) {
            workoutNotesText.text = "Workout Notes: $trimmedNotes"
            workoutNotesText.visibility = View.VISIBLE
            addWorkoutNotesBtn.visibility = View.GONE
        } else {
            workoutNotesText.text = ""
            workoutNotesText.visibility = View.GONE
            addWorkoutNotesBtn.visibility = View.VISIBLE
        }
    }

    private fun showEditWorkoutNotesDialog() {
        lifecycleScope.launch {
            val workout = withContext(Dispatchers.IO) {
                db.workoutDao().getWorkoutById(workoutId)
            }

            val currentNotes = workout?.notes ?: ""

            withContext(Dispatchers.Main) {
                val input = EditText(this@WorkoutDetailActivity)
                input.setText(currentNotes)
                input.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                input.minLines = 3

                val dialog = AlertDialog.Builder(this@WorkoutDetailActivity)
                    .setTitle("Workout Notes")
                    .setView(input)
                    .setPositiveButton("Save") { _, _ ->
                        val newNotes = input.text.toString()
                        saveWorkoutNotes(newNotes)
                    }
                    .setNegativeButton("Cancel", null)

                if (currentNotes.isNotEmpty()) {
                    dialog.setNeutralButton("Delete") { _, _ ->
                        saveWorkoutNotes("")
                    }
                }

                dialog.show()
            }
        }
    }

    private fun saveWorkoutNotes(notes: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            val workout = db.workoutDao().getWorkoutById(workoutId)
            if (workout != null) {
                val updatedWorkout = workout.copy(notes = notes)
                db.workoutDao().updateWorkout(updatedWorkout)

                withContext(Dispatchers.Main) {
                    displayWorkoutNotes(notes)
                    Toast.makeText(
                        this@WorkoutDetailActivity,
                        "Workout notes saved",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun showWorkoutSummary() {
        lifecycleScope.launch {
            val exercises = withContext(Dispatchers.IO) {
                db.workoutDao().getExercisesForWorkout(workoutId).map { exercise ->
                    val sets = db.workoutDao().getSetsForExercise(exercise.id)
                    ExerciseWithSets(exercise, sets)
                }
            }

            val summaryText = StringBuilder()
            exercises.forEach { exerciseWithSets ->
                val exercise = exerciseWithSets.exercise
                summaryText.append("${exercise.exerciseName}:\n")

                // Filter out warm-up sets
                val nonWarmupSets = exerciseWithSets.sets.filter { it.setType != "warmup" }

                if (nonWarmupSets.isEmpty()) {
                    summaryText.append("  (no working sets)\n\n")
                } else {
                    val setBadges = nonWarmupSets.joinToString(", ") { set ->
                        formatSetWithBadge(set)
                    }
                    summaryText.append("  $setBadges\n\n")
                }
            }

            AlertDialog.Builder(this@WorkoutDetailActivity)
                .setTitle("Workout Summary")
                .setMessage(summaryText.toString().trim())
                .setPositiveButton("Close", null)
                .show()
        }
    }

    private fun formatSetWithBadge(set: ExerciseSet): String {
        val badge = when (set.setType) {
            "working" -> "W"
            "myoreps" -> "M"
            "dropset" -> "D"
            "negative" -> "N"
            "partial" -> "P"
            else -> "W"
        }

        return when (set.setType) {
            "myoreps" -> {
                // Format: "M 9,4,3,3,2 @ 155"
                if (set.repsDetail.isNotEmpty()) {
                    "$badge ${set.reps},${set.repsDetail.replace(",", ",")} @ ${set.weight.toInt()}"
                } else {
                    "$badge ${set.reps} @ ${set.weight.toInt()}"
                }
            }
            "dropset" -> {
                // Format: "D 9@155, 7@135, 5@115"
                if (set.weightsDetail.isNotEmpty() && set.repsDetail.isNotEmpty()) {
                    val weights = set.weightsDetail.split(",")
                    val reps = set.repsDetail.split(",")
                    val drops = weights.zip(reps).joinToString(", ") { (w, r) ->
                        "${r.trim()}@${w.trim().toDoubleOrNull()?.toInt() ?: w.trim()}"
                    }
                    "$badge ${set.reps}@${set.weight.toInt()}, $drops"
                } else {
                    "$badge ${set.reps} @ ${set.weight.toInt()}"
                }
            }
            else -> {
                // Regular format: "W 12 @ 155"
                "$badge ${set.reps} @ ${set.weight.toInt()}"
            }
        }
    }

    // ========== NEW: BODYWEIGHT DIALOG METHODS ==========

    private fun setupBodyweightButton() {
        bodyweightButton.setOnClickListener {
            showBodyweightDialog()
        }
    }

    private fun updateBodyweightButtonText(workout: Workout) {
        val bw = workout.bodyweight
        if (bw != null && bw > 0f) {
            bodyweightButton.text = "BW: ${bw.toInt()} lbs"
            bodyweightButton.setTextColor(resources.getColor(android.R.color.black, null))
        } else {
            bodyweightButton.text = "BW: ---"
            bodyweightButton.setTextColor(resources.getColor(android.R.color.darker_gray, null))
        }
    }

    private fun showBodyweightDialog() {
        lifecycleScope.launch {
            val workout = withContext(Dispatchers.IO) {
                db.workoutDao().getWorkoutById(workoutId)
            }

            if (workout == null) return@launch

            withContext(Dispatchers.Main) {
                // Create EditText programmatically for dialog
                val input = EditText(this@WorkoutDetailActivity).apply {
                    inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                    hint = "Enter bodyweight (lbs)"

                    // Pre-fill with current value if exists
                    workout.bodyweight?.let {
                        if (it > 0f) {
                            setText(it.toString())
                            setSelection(text.length) // Put cursor at end
                        }
                    }

                    setPadding(50, 40, 50, 40)
                    textSize = 18f
                    gravity = android.view.Gravity.CENTER
                }

                val dialog = AlertDialog.Builder(this@WorkoutDetailActivity)
                    .setTitle("Body Weight")
                    .setView(input)
                    .setPositiveButton("Save") { _, _ ->
                        val newWeight = input.text.toString().toFloatOrNull()
                        if (newWeight != null && newWeight > 0f) {
                            saveBodyweight(workout, newWeight)
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .setNeutralButton("Clear") { _, _ ->
                        saveBodyweight(workout, null)
                    }
                    .create()

                dialog.show()

                // Auto-show keyboard
                input.requestFocus()
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                input.postDelayed({
                    imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
                }, 100)
            }
        }
    }

    private fun saveBodyweight(workout: Workout, newWeight: Float?) {
        lifecycleScope.launch(Dispatchers.IO) {
            val updatedWorkout = workout.copy(bodyweight = newWeight)
            db.workoutDao().updateWorkout(updatedWorkout)

            withContext(Dispatchers.Main) {
                updateBodyweightButtonText(updatedWorkout)
                val message = if (newWeight != null) {
                    "Bodyweight saved: ${newWeight.toInt()} lbs"
                } else {
                    "Bodyweight cleared"
                }
                Toast.makeText(this@WorkoutDetailActivity, message, Toast.LENGTH_SHORT).show()
            }
        }
    }
}