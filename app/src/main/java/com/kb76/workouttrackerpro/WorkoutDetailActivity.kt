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
            },
            onReorderExercises = { exercises ->  // NEW: Handle reordering
                lifecycleScope.launch(Dispatchers.IO) {
                    db.workoutDao().updateExercises(exercises)
                }
            }
        )
        recyclerView.adapter = adapter
        recyclerView.layoutManager = LinearLayoutManager(this)
        adapter.attachItemTouchHelper(recyclerView)  // NEW: Enable drag and drop

        ensureExerciseOrder()  // NEW: Ensure old data has order values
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
     * One-time migration: Assign order values to exercises that don't have them.
     * This ensures exercises added before the order field was added get proper ordering.
     * Called once when viewing a workout.
     */
    private fun ensureExerciseOrder() {
        lifecycleScope.launch(Dispatchers.IO) {
            val exercises = db.workoutDao().getExercisesForWorkout(workoutId)

            // Check if any exercise has order = 0 (default for old data)
            val needsMigration = exercises.any { it.order == 0 }

            if (needsMigration && exercises.isNotEmpty()) {
                // Assign sequential order based on current ID order
                val updatedExercises = exercises.mapIndexed { index, exercise ->
                    exercise.copy(order = index)
                }
                db.workoutDao().updateExercises(updatedExercises)
            }
        }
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

            // Filter out exercises already in workout and sort with custom order
            val availableExercises = exercisesWithCategories
                .filter { !exercisesInWorkout.contains(it.fullName) }
                .sortedWith(ExerciseSortHelper.exerciseNameCategoryComparator)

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
        val dialogView = layoutInflater.inflate(R.layout.dialog_add_exercise, null)
        val nameInput = dialogView.findViewById<EditText>(R.id.exerciseNameInput)
        val categorySpinner = dialogView.findViewById<Spinner>(R.id.categorySpinner)
        val bodyPartsDisplay = dialogView.findViewById<TextView>(R.id.bodyPartsDisplay)
        val selectBodyPartsButton = dialogView.findViewById<Button>(R.id.selectBodyPartsButton)
        val bodyweightCheckbox = dialogView.findViewById<CheckBox>(R.id.bodyweightCheckbox)
        val mergeButton = dialogView.findViewById<Button>(R.id.mergeButton)

        // Hide merge buttons in add mode (these are for editing existing exercises)
        mergeButton.visibility = View.GONE

        // Setup category spinner
        val categories = listOf(
            "Chest", "Back", "Legs", "Shoulders", "Arms", "Core", "Other"
        )
        categorySpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            categories
        )

        // Body parts selection
        var selectedBodyParts = listOf<String>()
        bodyPartsDisplay.text = "None selected"

        selectBodyPartsButton.setOnClickListener {
            lifecycleScope.launch(Dispatchers.IO) {
                val activeBodyParts = db.workoutDao().getActiveBodyPartNames()
                withContext(Dispatchers.Main) {
                    BodyPartSelectorDialog(
                        this@WorkoutDetailActivity,
                        activeBodyParts,
                        selectedBodyParts
                    ) { selected ->
                        selectedBodyParts = selected
                        bodyPartsDisplay.text = if (selected.isEmpty()) {
                            "None selected"
                        } else {
                            selected.joinToString(", ")
                        }
                    }.show()
                }
            }
        }

        AlertDialog.Builder(this)
            .setTitle("Add New Exercise")
            .setView(dialogView)
            .setPositiveButton("Add") { _, _ ->
                val exerciseName = nameInput.text.toString().trim()
                val category = categorySpinner.selectedItem.toString()
                val bodyParts = selectedBodyParts.joinToString(", ")
                val isBodyweight = bodyweightCheckbox.isChecked

                if (exerciseName.isNotEmpty()) {
                    // Save to database then add to workout
                    lifecycleScope.launch(Dispatchers.IO) {
                        // Check if exercise name already exists
                        val existing = db.workoutDao().getExerciseNameByName(exerciseName)
                        if (existing == null) {
                            val newExerciseName = ExerciseName(
                                fullName = exerciseName,
                                abbreviation = exerciseName.split(" ").firstOrNull()?.take(3)?.uppercase() ?: "EX",
                                defaultBodyParts = bodyParts,
                                category = category,
                                isBodyweightExercise = isBodyweight
                            )
                            db.workoutDao().insertExerciseName(newExerciseName)
                        }

                        withContext(Dispatchers.Main) {
                            addExerciseToWorkout(exerciseName)
                        }
                    }
                } else {
                    Toast.makeText(this, "Please enter a name", Toast.LENGTH_SHORT).show()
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

            // Determine order so this exercise is appended at the bottom
            val currentExercises = db.workoutDao().getExercisesForWorkout(workoutId)
            val maxOrder = currentExercises.maxOfOrNull { it.order } ?: -1

            // Create new exercise with order = max + 1
            val newExercise = Exercise(
                workoutId = workoutId,
                exerciseName = exerciseName,
                bodyParts = bodyParts,
                comment = "",
                order = maxOrder + 1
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

            // 🔁 RELOAD LIST DIRECTLY AFTER INSERT
            // 🔁 RELOAD LIST DIRECTLY AFTER INSERT
            val updatedExercises = db.workoutDao().getExercisesForWorkout(workoutId)
            val exerciseIds = updatedExercises.map { it.id }
            val setsMap = exerciseIds.associateWith { id ->
                db.workoutDao().getSetsForExercise(id)
            }

            withContext(Dispatchers.Main) {
                val exercisesWithSets = updatedExercises.map { exercise ->
                    ExerciseWithSets(
                        exercise = exercise,
                        sets = setsMap[exercise.id].orEmpty()
                    )
                }
                adapter.updateExercises(exercisesWithSets)
                recyclerView.scrollToPosition(exercisesWithSets.size - 1)
            }
        }
    }





    private fun createBlankExercise(exerciseName: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            // Get body parts
            val bodyParts = db.workoutDao().getMostRecentBodyPartsForExerciseName(exerciseName)
                ?: db.workoutDao().getExerciseNameByName(exerciseName)?.defaultBodyParts
                ?: ""

            // Determine order so this exercise is appended at the bottom
            val currentExercises = db.workoutDao().getExercisesForWorkout(workoutId)
            val maxOrder = currentExercises.maxOfOrNull { it.order } ?: -1

            // Create new exercise with NO sets - user will add their own
            val newExercise = Exercise(
                workoutId = workoutId,
                exerciseName = exerciseName,
                bodyParts = bodyParts,
                comment = "",
                order = maxOrder + 1
            )
            db.workoutDao().insertExercise(newExercise)

            // 🔁 RELOAD LIST DIRECTLY AFTER INSERT
            val updatedExercises = db.workoutDao().getExercisesForWorkout(workoutId)
            val exerciseIds = updatedExercises.map { it.id }
            val setsMap = exerciseIds.associateWith { id ->
                db.workoutDao().getSetsForExercise(id)
            }

            withContext(Dispatchers.Main) {
                val exercisesWithSets = updatedExercises.map { exercise ->
                    ExerciseWithSets(
                        exercise = exercise,
                        sets = setsMap[exercise.id].orEmpty()
                    )
                }
                adapter.updateExercises(exercisesWithSets)
                recyclerView.scrollToPosition(exercisesWithSets.size - 1)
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
        lifecycleScope.launch(Dispatchers.IO) {
            // Get all available exercises from the library, sorted with custom order
            val allExercises = db.workoutDao().getAllExerciseNamesSync()
            val sortedExercises = allExercises.sortedWith(ExerciseSortHelper.exerciseComparator)

            withContext(Dispatchers.Main) {
                // Build list with category headers
                val displayItems = mutableListOf<String>()
                val exerciseNames = mutableListOf<String>()  // Actual names (no headers)

                var lastCategory = ""
                sortedExercises.forEach { item ->
                    if (item.category != lastCategory) {
                        // Add category header
                        displayItems.add("--- ${item.category.uppercase()} ---")
                        exerciseNames.add("")  // Placeholder for header
                        lastCategory = item.category
                    }
                    displayItems.add("  ${item.fullName}")
                    exerciseNames.add(item.fullName)
                }

                // Find current exercise index in the exerciseNames list (not displayItems)
                val currentIndex = exerciseNames.indexOf(exercise.exerciseName).coerceAtLeast(0)

                AlertDialog.Builder(this@WorkoutDetailActivity)
                    .setTitle("Change Exercise")
                    .setSingleChoiceItems(
                        displayItems.toTypedArray(),
                        currentIndex
                    ) { dialog, which ->
                        val selectedName = exerciseNames[which]

                        if (selectedName.isEmpty()) {
                            // Clicked on a header, do nothing
                            return@setSingleChoiceItems
                        }

                        // Update the exercise with new name and body parts
                        lifecycleScope.launch(Dispatchers.IO) {
                            // Get the selected exercise's default body parts
                            val selectedExercise = allExercises.find { it.fullName == selectedName }
                            val bodyParts = selectedExercise?.defaultBodyParts ?: exercise.bodyParts

                            // Update the exercise
                            val updated = exercise.copy(
                                exerciseName = selectedName,
                                bodyParts = bodyParts
                            )
                            db.workoutDao().updateExercise(updated)

                            withContext(Dispatchers.Main) {
                                loadExercises()
                                dialog.dismiss()
                            }
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
    }

    private fun showAddSetDialog(exerciseId: Long) {
        lifecycleScope.launch {
            val sets = withContext(Dispatchers.IO) {
                db.workoutDao().getSetsForExercise(exerciseId)
            }

            val exercise = withContext(Dispatchers.IO) {
                db.workoutDao().getExerciseById(exerciseId)
            }

            val lastSet = sets.maxByOrNull { it.setNumber }
            val newSetNumber = (lastSet?.setNumber ?: 0) + 1
            val setType = lastSet?.setType ?: "working"

            withContext(Dispatchers.Main) {
                // Create main container
                val scrollView = ScrollView(this@WorkoutDetailActivity)
                val mainLayout = LinearLayout(this@WorkoutDetailActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(50, 40, 50, 40)
                }
                scrollView.addView(mainLayout)

                // Set type dropdown
                val setTypeLabel = TextView(this@WorkoutDetailActivity).apply {
                    text = "Set Type:"
                    setPadding(0, 0, 0, 8)
                }
                val setTypeSpinner = Spinner(this@WorkoutDetailActivity)
                val setTypes = listOf("WU (Warmup)", "W (Working)", "M (Myoreps)", "D (Dropset)", "N (Negative)", "P (Partial)")
                val setTypeValues = listOf("warmup", "working", "myoreps", "dropset", "negative", "partial")
                val spinnerAdapter = ArrayAdapter(this@WorkoutDetailActivity, android.R.layout.simple_spinner_item, setTypes)
                spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                setTypeSpinner.adapter = spinnerAdapter

                // Set initial selection
                val initialIndex = setTypeValues.indexOf(setType)
                if (initialIndex >= 0) {
                    setTypeSpinner.setSelection(initialIndex)
                }

                mainLayout.addView(setTypeLabel)
                mainLayout.addView(setTypeSpinner)

                // Add some spacing
                val spacer1 = View(this@WorkoutDetailActivity).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 20)
                }
                mainLayout.addView(spacer1)

                // Main set row (reps and weight side by side with labels)
                val mainSetLayout = LinearLayout(this@WorkoutDetailActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                }

                // Left side: Reps label + input
                val repsContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = 20
                    }
                }

                val repsLabel = TextView(this@WorkoutDetailActivity).apply {
                    text = "Reps: "
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                }

                val repsInput = EditText(this@WorkoutDetailActivity).apply {
                    inputType = android.text.InputType.TYPE_CLASS_NUMBER
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    if (lastSet != null) setText(lastSet.reps.toString()) else setText("0")
                }

                repsContainer.addView(repsLabel)
                repsContainer.addView(repsInput)

                // Right side: Weight label + input
                val weightContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }

                val weightLabel = TextView(this@WorkoutDetailActivity).apply {
                    text = "Weight: "
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                }

                val weightInput = EditText(this@WorkoutDetailActivity).apply {
                    inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    if (lastSet != null) setText(formatWeight(lastSet.weight)) else setText("0")
                }

                weightContainer.addView(weightLabel)
                weightContainer.addView(weightInput)

                mainSetLayout.addView(repsContainer)
                mainSetLayout.addView(weightContainer)
                mainLayout.addView(mainSetLayout)

                // Dynamic fields for dropsets/myoreps
                val dropClusterContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, 30, 0, 10)
                }

                val dropClusterRows = mutableListOf<View>()
                var currentSetType = setType

                val header = TextView(this@WorkoutDetailActivity).apply {
                    textSize = 16f
                    setPadding(0, 20, 0, 10)
                }
                val addButton = Button(this@WorkoutDetailActivity)

                fun setupForSetType(selectedType: String) {
                    currentSetType = selectedType
                    dropClusterContainer.removeAllViews()
                    dropClusterRows.clear()

                    when (selectedType) {
                        "dropset" -> {
                            header.visibility = View.VISIBLE
                            header.text = "Drops:"
                            addButton.visibility = View.VISIBLE
                            addButton.text = "+ Drop"

                            // Parse existing drops if copying from last set
                            val existingReps = if (selectedType == setType) lastSet?.repsDetail?.split(",") else null
                            val existingWeights = if (selectedType == setType) lastSet?.weightsDetail?.split(",") else null

                            fun addDropRow(reps: String = "", weight: String = "") {
                                val dropRow = LinearLayout(this@WorkoutDetailActivity).apply {
                                    orientation = LinearLayout.HORIZONTAL
                                    setPadding(0, 5, 0, 5)
                                }

                                // Left side: Reps label + input
                                val repsContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                                    orientation = LinearLayout.HORIZONTAL
                                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                                        marginEnd = 20
                                    }
                                }

                                val repsLabel = TextView(this@WorkoutDetailActivity).apply {
                                    text = "Reps: "
                                }

                                val dropReps = EditText(this@WorkoutDetailActivity).apply {
                                    inputType = android.text.InputType.TYPE_CLASS_NUMBER
                                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                    setText(reps)
                                }

                                repsContainer.addView(repsLabel)
                                repsContainer.addView(dropReps)

                                // Right side: Weight label + input
                                val weightContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                                    orientation = LinearLayout.HORIZONTAL
                                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                }

                                val weightLabel = TextView(this@WorkoutDetailActivity).apply {
                                    text = "Weight: "
                                }

                                val dropWeight = EditText(this@WorkoutDetailActivity).apply {
                                    inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                    setText(weight)
                                }

                                weightContainer.addView(weightLabel)
                                weightContainer.addView(dropWeight)

                                dropRow.addView(repsContainer)
                                dropRow.addView(weightContainer)
                                dropClusterContainer.addView(dropRow)
                                dropClusterRows.add(dropRow)
                            }

                            // Add existing drops if any
                            if (existingReps != null) {
                                for (i in existingReps.indices) {
                                    addDropRow(existingReps[i].trim(), existingWeights?.getOrNull(i)?.trim() ?: "")
                                }
                            }

                            addButton.setOnClickListener { addDropRow() }
                        }
                        "myoreps" -> {
                            header.visibility = View.VISIBLE
                            header.text = "Clusters:"
                            addButton.visibility = View.VISIBLE
                            addButton.text = "+ Cluster"

                            // Parse existing clusters if copying from last set
                            val existingClusters = if (selectedType == setType) lastSet?.repsDetail?.split(",") else null

                            fun addClusterRow(reps: String = "") {
                                val clusterRow = LinearLayout(this@WorkoutDetailActivity).apply {
                                    orientation = LinearLayout.HORIZONTAL
                                    setPadding(0, 5, 0, 5)
                                }

                                val repsLabel = TextView(this@WorkoutDetailActivity).apply {
                                    text = "Reps: "
                                }

                                val clusterReps = EditText(this@WorkoutDetailActivity).apply {
                                    inputType = android.text.InputType.TYPE_CLASS_NUMBER
                                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                    setText(reps)
                                }

                                clusterRow.addView(repsLabel)
                                clusterRow.addView(clusterReps)
                                dropClusterContainer.addView(clusterRow)
                                dropClusterRows.add(clusterRow)
                            }

                            // Add existing clusters if any
                            existingClusters?.forEach { addClusterRow(it.trim()) }

                            addButton.setOnClickListener { addClusterRow() }
                        }
                        else -> {
                            header.visibility = View.GONE
                            addButton.visibility = View.GONE
                        }
                    }
                }

                // Listen for set type changes
                setTypeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                        setupForSetType(setTypeValues[position])
                    }
                    override fun onNothingSelected(parent: AdapterView<*>?) {}
                }

                mainLayout.addView(header)
                mainLayout.addView(dropClusterContainer)
                mainLayout.addView(addButton)

                // Initialize for current set type
                setupForSetType(setType)

                val dialogTitle = "${exercise?.exerciseName ?: "Exercise"} - Set $newSetNumber"
                val dialog = AlertDialog.Builder(this@WorkoutDetailActivity)
                    .setTitle(dialogTitle)
                    .setView(scrollView)
                    .setPositiveButton("Save") { _, _ ->
                        val reps = repsInput.text.toString().toIntOrNull() ?: 0
                        val weight = weightInput.text.toString().toFloatOrNull() ?: 0f

                        var repsDetail = ""
                        var weightsDetail = ""

                        when (currentSetType) {
                            "dropset" -> {
                                val dropReps = mutableListOf<String>()
                                val dropWeights = mutableListOf<String>()
                                dropClusterRows.forEach { row ->
                                    val layout = row as LinearLayout
                                    val repsContainer = layout.getChildAt(0) as LinearLayout
                                    val weightContainer = layout.getChildAt(1) as LinearLayout
                                    val repsEdit = repsContainer.getChildAt(1) as EditText
                                    val weightEdit = weightContainer.getChildAt(1) as EditText
                                    dropReps.add(repsEdit.text.toString())
                                    dropWeights.add(weightEdit.text.toString())
                                }
                                repsDetail = dropReps.joinToString(",")
                                weightsDetail = dropWeights.joinToString(",")
                            }
                            "myoreps" -> {
                                val clusterReps = mutableListOf<String>()
                                dropClusterRows.forEach { row ->
                                    val layout = row as LinearLayout
                                    val repsEdit = layout.getChildAt(1) as EditText
                                    clusterReps.add(repsEdit.text.toString())
                                }
                                repsDetail = clusterReps.joinToString(",")
                            }
                        }

                        val newSet = ExerciseSet(
                            exerciseId = exerciseId,
                            setNumber = newSetNumber,
                            reps = reps,
                            weight = weight,
                            setType = currentSetType,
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
        lifecycleScope.launch {
            val exercise = withContext(Dispatchers.IO) {
                db.workoutDao().getExerciseById(set.exerciseId)
            }

            withContext(Dispatchers.Main) {
                // Create main container
                val scrollView = ScrollView(this@WorkoutDetailActivity)
                val mainLayout = LinearLayout(this@WorkoutDetailActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(50, 40, 50, 40)
                }
                scrollView.addView(mainLayout)

                // Set type dropdown
                val setTypeLabel = TextView(this@WorkoutDetailActivity).apply {
                    text = "Set Type:"
                    setPadding(0, 0, 0, 8)
                }
                val setTypeSpinner = Spinner(this@WorkoutDetailActivity)
                val setTypes = listOf("WU (Warmup)", "W (Working)", "M (Myoreps)", "D (Dropset)", "N (Negative)", "P (Partial)")
                val setTypeValues = listOf("warmup", "working", "myoreps", "dropset", "negative", "partial")
                val spinnerAdapter = ArrayAdapter(this@WorkoutDetailActivity, android.R.layout.simple_spinner_item, setTypes)
                spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                setTypeSpinner.adapter = spinnerAdapter

                // Set initial selection
                val initialIndex = setTypeValues.indexOf(set.setType)
                if (initialIndex >= 0) {
                    setTypeSpinner.setSelection(initialIndex)
                }

                mainLayout.addView(setTypeLabel)
                mainLayout.addView(setTypeSpinner)

                // Add some spacing
                val spacer1 = View(this@WorkoutDetailActivity).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 20)
                }
                mainLayout.addView(spacer1)

                // Main set row (reps and weight side by side with labels)
                val mainSetLayout = LinearLayout(this@WorkoutDetailActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                }

                // Left side: Reps label + input
                val repsContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = 20
                    }
                }

                val repsLabel = TextView(this@WorkoutDetailActivity).apply {
                    text = "Reps: "
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                }

                val repsInput = EditText(this@WorkoutDetailActivity).apply {
                    inputType = android.text.InputType.TYPE_CLASS_NUMBER
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setText(set.reps.toString())
                }

                repsContainer.addView(repsLabel)
                repsContainer.addView(repsInput)

                // Right side: Weight label + input
                val weightContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }

                val weightLabel = TextView(this@WorkoutDetailActivity).apply {
                    text = "Weight: "
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                }

                val weightInput = EditText(this@WorkoutDetailActivity).apply {
                    inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setText(formatWeight(set.weight))
                }

                weightContainer.addView(weightLabel)
                weightContainer.addView(weightInput)

                mainSetLayout.addView(repsContainer)
                mainSetLayout.addView(weightContainer)
                mainLayout.addView(mainSetLayout)

                // Dynamic fields for dropsets/myoreps
                val dropClusterContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, 30, 0, 10)
                }

                val dropClusterRows = mutableListOf<View>()
                var currentSetType = set.setType

                val header = TextView(this@WorkoutDetailActivity).apply {
                    textSize = 16f
                    setPadding(0, 20, 0, 10)
                }
                val addButton = Button(this@WorkoutDetailActivity)

                fun setupForSetType(selectedType: String) {
                    currentSetType = selectedType
                    dropClusterContainer.removeAllViews()
                    dropClusterRows.clear()

                    when (selectedType) {
                        "dropset" -> {
                            header.visibility = View.VISIBLE
                            header.text = "Drops:"
                            addButton.visibility = View.VISIBLE
                            addButton.text = "+ Drop"

                            // Parse existing drops
                            val existingReps = if (selectedType == set.setType) set.repsDetail.split(",").filter { it.isNotBlank() } else listOf()
                            val existingWeights = if (selectedType == set.setType) set.weightsDetail.split(",").filter { it.isNotBlank() } else listOf()

                            fun addDropRow(reps: String = "", weight: String = "") {
                                val dropRow = LinearLayout(this@WorkoutDetailActivity).apply {
                                    orientation = LinearLayout.HORIZONTAL
                                    setPadding(0, 5, 0, 5)
                                }

                                // Left side: Reps label + input
                                val repsContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                                    orientation = LinearLayout.HORIZONTAL
                                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                                        marginEnd = 20
                                    }
                                }

                                val repsLabel = TextView(this@WorkoutDetailActivity).apply {
                                    text = "Reps: "
                                }

                                val dropReps = EditText(this@WorkoutDetailActivity).apply {
                                    inputType = android.text.InputType.TYPE_CLASS_NUMBER
                                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                    setText(reps)
                                }

                                repsContainer.addView(repsLabel)
                                repsContainer.addView(dropReps)

                                // Right side: Weight label + input
                                val weightContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                                    orientation = LinearLayout.HORIZONTAL
                                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                }

                                val weightLabel = TextView(this@WorkoutDetailActivity).apply {
                                    text = "Weight: "
                                }

                                val dropWeight = EditText(this@WorkoutDetailActivity).apply {
                                    inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                    setText(weight)
                                }

                                weightContainer.addView(weightLabel)
                                weightContainer.addView(dropWeight)

                                dropRow.addView(repsContainer)
                                dropRow.addView(weightContainer)
                                dropClusterContainer.addView(dropRow)
                                dropClusterRows.add(dropRow)
                            }

                            // Add existing drops
                            for (i in existingReps.indices) {
                                addDropRow(existingReps[i].trim(), existingWeights.getOrNull(i)?.trim() ?: "")
                            }

                            addButton.setOnClickListener { addDropRow() }
                        }
                        "myoreps" -> {
                            header.visibility = View.VISIBLE
                            header.text = "Clusters:"
                            addButton.visibility = View.VISIBLE
                            addButton.text = "+ Cluster"

                            // Parse existing clusters
                            val existingClusters = if (selectedType == set.setType) set.repsDetail.split(",").filter { it.isNotBlank() } else listOf()

                            fun addClusterRow(reps: String = "") {
                                val clusterRow = LinearLayout(this@WorkoutDetailActivity).apply {
                                    orientation = LinearLayout.HORIZONTAL
                                    setPadding(0, 5, 0, 5)
                                }

                                val repsLabel = TextView(this@WorkoutDetailActivity).apply {
                                    text = "Reps: "
                                }

                                val clusterReps = EditText(this@WorkoutDetailActivity).apply {
                                    inputType = android.text.InputType.TYPE_CLASS_NUMBER
                                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                    setText(reps)
                                }

                                clusterRow.addView(repsLabel)
                                clusterRow.addView(clusterReps)
                                dropClusterContainer.addView(clusterRow)
                                dropClusterRows.add(clusterRow)
                            }

                            // Add existing clusters
                            existingClusters.forEach { addClusterRow(it.trim()) }

                            addButton.setOnClickListener { addClusterRow() }
                        }
                        else -> {
                            header.visibility = View.GONE
                            addButton.visibility = View.GONE
                        }
                    }
                }

                // Listen for set type changes
                setTypeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                        setupForSetType(setTypeValues[position])
                    }
                    override fun onNothingSelected(parent: AdapterView<*>?) {}
                }

                mainLayout.addView(header)
                mainLayout.addView(dropClusterContainer)
                mainLayout.addView(addButton)

                // Initialize for current set type
                setupForSetType(set.setType)

                val dialogTitle = "${exercise?.exerciseName ?: "Exercise"} - Set ${set.setNumber}"
                val dialog = AlertDialog.Builder(this@WorkoutDetailActivity)
                    .setTitle(dialogTitle)
                    .setView(scrollView)
                    .setPositiveButton("Save") { _, _ ->
                        val newReps = repsInput.text.toString().toIntOrNull() ?: set.reps
                        val newWeight = weightInput.text.toString().toFloatOrNull() ?: set.weight

                        var newRepsDetail = ""
                        var newWeightsDetail = ""

                        when (currentSetType) {
                            "dropset" -> {
                                val dropReps = mutableListOf<String>()
                                val dropWeights = mutableListOf<String>()
                                dropClusterRows.forEach { row ->
                                    val layout = row as LinearLayout
                                    val repsContainer = layout.getChildAt(0) as LinearLayout
                                    val weightContainer = layout.getChildAt(1) as LinearLayout
                                    val repsEdit = repsContainer.getChildAt(1) as EditText
                                    val weightEdit = weightContainer.getChildAt(1) as EditText
                                    dropReps.add(repsEdit.text.toString())
                                    dropWeights.add(weightEdit.text.toString())
                                }
                                newRepsDetail = dropReps.joinToString(",")
                                newWeightsDetail = dropWeights.joinToString(",")
                            }
                            "myoreps" -> {
                                val clusterReps = mutableListOf<String>()
                                dropClusterRows.forEach { row ->
                                    val layout = row as LinearLayout
                                    val repsEdit = layout.getChildAt(1) as EditText
                                    clusterReps.add(repsEdit.text.toString())
                                }
                                newRepsDetail = clusterReps.joinToString(",")
                            }
                        }

                        lifecycleScope.launch(Dispatchers.IO) {
                            val updatedSet = set.copy(
                                reps = newReps,
                                weight = newWeight,
                                repsDetail = newRepsDetail,
                                weightsDetail = newWeightsDetail,
                                setType = currentSetType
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
        }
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