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

class WorkoutDetailActivity : AppCompatActivity() {

    private lateinit var db: WorkoutDatabase
    private lateinit var adapter: ExerciseDetailAdapter
    private lateinit var recyclerView: RecyclerView
    private var workoutId: Long = -1
    private var isNewWorkout = false

    private lateinit var workoutNotesText: TextView
    private lateinit var addWorkoutNotesBtn: TextView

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

        // Set up click listeners for workout notes
        workoutNotesText.setOnClickListener { showEditWorkoutNotesDialog() }
        addWorkoutNotesBtn.setOnClickListener { showEditWorkoutNotesDialog() }

        // Load workout to display notes
        loadWorkout()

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
                        showExerciseHistoryAndAdd(selectedName)
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }


    private fun showAddNewExerciseDialog() {
        val categories = arrayOf("Chest", "Back", "Legs", "Shoulders", "Arms", "Core", "Other")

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
            hint = "Exercise Name"
        }

        AlertDialog.Builder(this)
            .setTitle("New Exercise")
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
            withContext(Dispatchers.Main) { loadExercises(scrollToBottom = true) }
        }
    }

    private fun showAddSetDialog(exerciseId: Long) {
        lifecycleScope.launch {
            // Get the exercise details and last set
            val exercise: Exercise? = withContext(Dispatchers.IO) {
                db.workoutDao().getExerciseById(exerciseId)
            }

            val lastSet = withContext(Dispatchers.IO) {
                val sets = db.workoutDao().getSetsForExercise(exerciseId)
                sets.lastOrNull()
            }

            // Check if this is a time-based exercise
            val timeBasedExercises = listOf("Plank", "Cardio Session")
            val isTimeBased = exercise?.exerciseName in timeBasedExercises

            val dialogView = LinearLayout(this@WorkoutDetailActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(50, 20, 50, 20)
            }

            // Set Type Selector
            val setTypeLabel = TextView(this@WorkoutDetailActivity).apply {
                text = "Set Type:"
                textSize = 14f
                setTextColor(0xFF666666.toInt())
                setPadding(0, 0, 0, 8)
            }
            dialogView.addView(setTypeLabel)

            val setTypes = arrayOf("Working", "Warm Up", "Myoreps", "Dropset", "Negative", "Partial")
            val setTypeValues = arrayOf("working", "warmup", "myoreps", "dropset", "negative", "partial")

            val setTypeSpinner = android.widget.Spinner(this@WorkoutDetailActivity).apply {
                adapter = ArrayAdapter(
                    this@WorkoutDetailActivity,
                    android.R.layout.simple_spinner_item,
                    setTypes
                ).apply {
                    setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                }
                val lastTypeIndex = setTypeValues.indexOf(lastSet?.setType ?: "working")
                setSelection(if (lastTypeIndex >= 0) lastTypeIndex else 0)
            }
            dialogView.addView(setTypeSpinner)

            // Spacer
            dialogView.addView(View(this@WorkoutDetailActivity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 24
                )
            })

            // Main set inputs
            val mainLabel = TextView(this@WorkoutDetailActivity).apply {
                text = "Main Set:"
                textSize = 14f
                setTextColor(0xFF666666.toInt())
            }
            dialogView.addView(mainLabel)

            val mainRepsInput = EditText(this@WorkoutDetailActivity).apply {
                hint = "Reps"
                inputType = android.text.InputType.TYPE_CLASS_NUMBER
                lastSet?.let { setText(it.reps.toString()) }
            }

            val mainWeightInput = EditText(this@WorkoutDetailActivity).apply {
                hint = "Weight (lbs)"
                inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                lastSet?.let { setText(it.weight.toString()) }
            }

            dialogView.addView(mainRepsInput)
            dialogView.addView(mainWeightInput)

            // Add hint for time-based exercises
            if (isTimeBased) {
                val timeHint = TextView(this@WorkoutDetailActivity).apply {
                    text = "💡 Tip: Track time in comment (e.g., \"2:30\") or in reps (e.g., \"150\" secs or \"2.5\" mins)"
                    textSize = 13f
                    setTextColor(0xFF2196F3.toInt())
                    setPadding(0, 12, 0, 0)
                    setTypeface(null, android.graphics.Typeface.ITALIC)
                }
                dialogView.addView(timeHint)
            }

            // Container for dynamic myoreps fields
            val myorepsContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
            }

            val myorepsLabel = TextView(this@WorkoutDetailActivity).apply {
                text = "Additional Clusters:"
                textSize = 14f
                setTextColor(0xFF666666.toInt())
                setPadding(0, 16, 0, 8)
            }
            myorepsContainer.addView(myorepsLabel)

            val myorepsClustersContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                orientation = LinearLayout.VERTICAL
            }
            myorepsContainer.addView(myorepsClustersContainer)

            val addMyorepsButton = Button(this@WorkoutDetailActivity).apply {
                text = "+ Add Cluster"
                setOnClickListener {
                    val clusterInput = EditText(this@WorkoutDetailActivity).apply {
                        hint = "Reps"
                        inputType = android.text.InputType.TYPE_CLASS_NUMBER
                    }
                    myorepsClustersContainer.addView(clusterInput)
                    clusterInput.requestFocus()
                }
            }
            myorepsContainer.addView(addMyorepsButton)

            dialogView.addView(myorepsContainer)

            // Container for dynamic dropset fields
            val dropsetContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
            }

            val dropsetLabel = TextView(this@WorkoutDetailActivity).apply {
                text = "Drops:"
                textSize = 14f
                setTextColor(0xFF666666.toInt())
                setPadding(0, 16, 0, 8)
            }
            dropsetContainer.addView(dropsetLabel)

            val dropsContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                orientation = LinearLayout.VERTICAL
            }
            dropsetContainer.addView(dropsContainer)

            val addDropButton = Button(this@WorkoutDetailActivity).apply {
                text = "+ Add Drop"
                setOnClickListener {
                    val dropRow = LinearLayout(this@WorkoutDetailActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        )
                    }

                    val dropRepsInput = EditText(this@WorkoutDetailActivity).apply {
                        hint = "Reps"
                        inputType = android.text.InputType.TYPE_CLASS_NUMBER
                        layoutParams = LinearLayout.LayoutParams(
                            0,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            1f
                        )
                    }

                    val dropWeightInput = EditText(this@WorkoutDetailActivity).apply {
                        hint = "Weight"
                        inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                        layoutParams = LinearLayout.LayoutParams(
                            0,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            1f
                        )
                    }

                    dropRow.addView(dropRepsInput)
                    dropRow.addView(dropWeightInput)
                    dropsContainer.addView(dropRow)
                    dropRepsInput.requestFocus()
                }
            }
            dropsetContainer.addView(addDropButton)

            dialogView.addView(dropsetContainer)

            // Update visibility based on selected set type
            fun updateDetailFields(selectedType: String) {
                when (selectedType) {
                    "myoreps" -> {
                        myorepsContainer.visibility = View.VISIBLE
                        dropsetContainer.visibility = View.GONE
                    }
                    "dropset" -> {
                        myorepsContainer.visibility = View.GONE
                        dropsetContainer.visibility = View.VISIBLE
                    }
                    else -> {
                        myorepsContainer.visibility = View.GONE
                        dropsetContainer.visibility = View.GONE
                    }
                }
            }

            // Set initial visibility
            updateDetailFields(setTypeValues[setTypeSpinner.selectedItemPosition])

            // Listen for set type changes
            setTypeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    // Clear containers when switching types
                    myorepsClustersContainer.removeAllViews()
                    dropsContainer.removeAllViews()
                    updateDetailFields(setTypeValues[position])
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }

            AlertDialog.Builder(this@WorkoutDetailActivity)
                .setTitle("${exercise?.exerciseName ?: "Exercise"} - Add Set")
                .setView(dialogView)
                .setPositiveButton("Add") { _, _ ->
                    val reps = mainRepsInput.text.toString().toIntOrNull() ?: 0
                    val weight = if (mainWeightInput.text.toString().trim().isEmpty()) 0f else mainWeightInput.text.toString().toFloatOrNull() ?: 0f
                    val selectedSetType = setTypeValues[setTypeSpinner.selectedItemPosition]

                    var repsDetail = ""
                    var weightsDetail = ""

                    when (selectedSetType) {
                        "myoreps" -> {
                            // Collect all cluster reps
                            val clusters = mutableListOf<String>()
                            for (i in 0 until myorepsClustersContainer.childCount) {
                                val clusterInput = myorepsClustersContainer.getChildAt(i) as? EditText
                                clusterInput?.text?.toString()?.let {
                                    if (it.isNotEmpty()) clusters.add(it)
                                }
                            }
                            repsDetail = clusters.joinToString(",")
                        }
                        "dropset" -> {
                            // Collect all drops
                            val dropReps = mutableListOf<String>()
                            val dropWeights = mutableListOf<String>()
                            for (i in 0 until dropsContainer.childCount) {
                                val dropRow = dropsContainer.getChildAt(i) as? LinearLayout
                                if (dropRow != null && dropRow.childCount == 2) {
                                    val repsInput = dropRow.getChildAt(0) as? EditText
                                    val weightInput = dropRow.getChildAt(1) as? EditText
                                    val r = repsInput?.text?.toString() ?: ""
                                    val w = weightInput?.text?.toString() ?: ""
                                    if (r.isNotEmpty() && w.isNotEmpty()) {
                                        dropReps.add(r)
                                        dropWeights.add(w)
                                    }
                                }
                            }
                            repsDetail = dropReps.joinToString(",")
                            weightsDetail = dropWeights.joinToString(",")
                        }
                    }

                    lifecycleScope.launch(Dispatchers.IO) {
                        val existingSets = db.workoutDao().getSetsForExercise(exerciseId)
                        val setNumber = existingSets.size + 1
                        db.workoutDao().insertSet(
                            ExerciseSet(
                                exerciseId = exerciseId,
                                setNumber = setNumber,
                                reps = reps,
                                weight = weight,
                                setType = selectedSetType,
                                repsDetail = repsDetail,
                                weightsDetail = weightsDetail
                            )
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
                            lifecycleScope.launch {
                                val availableBodyParts = withContext(Dispatchers.IO) {
                                    db.workoutDao().getActiveBodyPartNames()
                                }
                                BodyPartSelectorDialog(this@WorkoutDetailActivity, availableBodyParts, currentBodyParts) { newBodyParts ->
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
                        1 -> showDeleteExerciseDialog(exercise)
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun showEditSetDialog(set: ExerciseSet) {
        lifecycleScope.launch {
            // Get the exercise name
            val exercise = withContext(Dispatchers.IO) {
                db.workoutDao().getExerciseById(set.exerciseId)
            }

            val dialogView = LinearLayout(this@WorkoutDetailActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(50, 20, 50, 20)
            }

            // Set Type Selector
            val setTypeLabel = TextView(this@WorkoutDetailActivity).apply {
                text = "Set Type:"
                textSize = 14f
                setTextColor(0xFF666666.toInt())
                setPadding(0, 0, 0, 8)
            }
            dialogView.addView(setTypeLabel)

            val setTypes = arrayOf("Working", "Warm Up", "Myoreps", "Dropset", "Negative", "Partial")
            val setTypeValues = arrayOf("working", "warmup", "myoreps", "dropset", "negative", "partial")

            val setTypeSpinner = android.widget.Spinner(this@WorkoutDetailActivity).apply {
                adapter = ArrayAdapter(
                    this@WorkoutDetailActivity,
                    android.R.layout.simple_spinner_item,
                    setTypes
                ).apply {
                    setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                }
                val currentTypeIndex = setTypeValues.indexOf(set.setType)
                setSelection(if (currentTypeIndex >= 0) currentTypeIndex else 0)
            }
            dialogView.addView(setTypeSpinner)

            // Spacer
            dialogView.addView(View(this@WorkoutDetailActivity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 24
                )
            })

            // Main set inputs
            val mainLabel = TextView(this@WorkoutDetailActivity).apply {
                text = "Main Set:"
                textSize = 14f
                setTextColor(0xFF666666.toInt())
            }
            dialogView.addView(mainLabel)

            val repsInput = EditText(this@WorkoutDetailActivity).apply {
                hint = "Reps"
                inputType = android.text.InputType.TYPE_CLASS_NUMBER
                setText(set.reps.toString())
            }

            val weightInput = EditText(this@WorkoutDetailActivity).apply {
                hint = "Weight (lbs)"
                inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                setText(set.weight.toString())
            }

            dialogView.addView(repsInput)
            dialogView.addView(weightInput)

            // Container for dynamic myoreps fields
            val myorepsContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                orientation = LinearLayout.VERTICAL
                visibility = if (set.setType == "myoreps") View.VISIBLE else View.GONE
            }

            val myorepsLabel = TextView(this@WorkoutDetailActivity).apply {
                text = "Additional Clusters:"
                textSize = 14f
                setTextColor(0xFF666666.toInt())
                setPadding(0, 16, 0, 8)
            }
            myorepsContainer.addView(myorepsLabel)

            val myorepsClustersContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                orientation = LinearLayout.VERTICAL
            }
            myorepsContainer.addView(myorepsClustersContainer)

            // Pre-populate existing clusters
            if (set.setType == "myoreps" && set.repsDetail.isNotEmpty()) {
                set.repsDetail.split(",").forEach { reps ->
                    val clusterInput = EditText(this@WorkoutDetailActivity).apply {
                        hint = "Reps"
                        inputType = android.text.InputType.TYPE_CLASS_NUMBER
                        setText(reps.trim())
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            setMargins(0, 0, 0, 16)
                        }
                    }
                    myorepsClustersContainer.addView(clusterInput)
                }
            }

            val addMyorepsButton = Button(this@WorkoutDetailActivity).apply {
                text = "+ Add Cluster"
                setOnClickListener {
                    val clusterInput = EditText(this@WorkoutDetailActivity).apply {
                        hint = "Reps"
                        inputType = android.text.InputType.TYPE_CLASS_NUMBER
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            setMargins(0, 0, 0, 16)
                        }
                    }
                    myorepsClustersContainer.addView(clusterInput)
                    clusterInput.requestFocus()
                }
            }
            myorepsContainer.addView(addMyorepsButton)

            dialogView.addView(myorepsContainer)

            // Container for dynamic dropset fields
            val dropsetContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                orientation = LinearLayout.VERTICAL
                visibility = if (set.setType == "dropset") View.VISIBLE else View.GONE
            }

            val dropsetLabel = TextView(this@WorkoutDetailActivity).apply {
                text = "Drops:"
                textSize = 14f
                setTextColor(0xFF666666.toInt())
                setPadding(0, 16, 0, 8)
            }
            dropsetContainer.addView(dropsetLabel)

            val dropsContainer = LinearLayout(this@WorkoutDetailActivity).apply {
                orientation = LinearLayout.VERTICAL
            }
            dropsetContainer.addView(dropsContainer)

            // Pre-populate existing drops
            if (set.setType == "dropset" && set.repsDetail.isNotEmpty() && set.weightsDetail.isNotEmpty()) {
                val reps = set.repsDetail.split(",")
                val weights = set.weightsDetail.split(",")
                reps.zip(weights).forEach { (r, w) ->
                    val dropRow = LinearLayout(this@WorkoutDetailActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        )
                        setPadding(0, 8, 0, 8)
                    }

                    val dropRepsInput = EditText(this@WorkoutDetailActivity).apply {
                        hint = "Reps"
                        inputType = android.text.InputType.TYPE_CLASS_NUMBER
                        setText(r.trim())
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }

                    val dropWeightInput = EditText(this@WorkoutDetailActivity).apply {
                        hint = "Weight"
                        inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                        setText(w.trim())
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }

                    dropRow.addView(dropRepsInput)
                    dropRow.addView(dropWeightInput)
                    dropsContainer.addView(dropRow)
                }
            }

            val addDropButton = Button(this@WorkoutDetailActivity).apply {
                text = "+ Add Drop"
                setOnClickListener {
                    val dropRow = LinearLayout(this@WorkoutDetailActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        )
                        setPadding(0, 8, 0, 8)
                    }

                    val dropRepsInput = EditText(this@WorkoutDetailActivity).apply {
                        hint = "Reps"
                        inputType = android.text.InputType.TYPE_CLASS_NUMBER
                        layoutParams = LinearLayout.LayoutParams(
                            0,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            1f
                        )
                    }

                    val dropWeightInput = EditText(this@WorkoutDetailActivity).apply {
                        hint = "Weight"
                        inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                        layoutParams = LinearLayout.LayoutParams(
                            0,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            1f
                        )
                    }

                    dropRow.addView(dropRepsInput)
                    dropRow.addView(dropWeightInput)
                    dropsContainer.addView(dropRow)
                    dropRepsInput.requestFocus()
                }
            }
            dropsetContainer.addView(addDropButton)

            dialogView.addView(dropsetContainer)

            // Add listener to show/hide special containers based on set type selection
            setTypeSpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                    when (setTypeValues[position]) {
                        "myoreps" -> {
                            myorepsContainer.visibility = View.VISIBLE
                            dropsetContainer.visibility = View.GONE
                        }
                        "dropset" -> {
                            myorepsContainer.visibility = View.GONE
                            dropsetContainer.visibility = View.VISIBLE
                        }
                        else -> {
                            myorepsContainer.visibility = View.GONE
                            dropsetContainer.visibility = View.GONE
                        }
                    }
                }

                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            }

            AlertDialog.Builder(this@WorkoutDetailActivity)
                .setTitle("${exercise?.exerciseName ?: "Exercise"} - Edit Set ${set.setNumber}")
                .setView(dialogView)
                .setPositiveButton("Save") { _, _ ->
                    val reps = repsInput.text.toString().toIntOrNull() ?: 0
                    val weight = if (weightInput.text.toString().trim().isEmpty()) 0f else weightInput.text.toString().toFloatOrNull() ?: 0f
                    val selectedSetType = setTypeValues[setTypeSpinner.selectedItemPosition]

                    var repsDetail = ""
                    var weightsDetail = ""

                    when (selectedSetType) {
                        "myoreps" -> {
                            // Collect all cluster reps
                            val clusters = mutableListOf<String>()
                            for (i in 0 until myorepsClustersContainer.childCount) {
                                val clusterInput = myorepsClustersContainer.getChildAt(i) as? EditText
                                clusterInput?.text?.toString()?.let {
                                    if (it.isNotEmpty()) clusters.add(it)
                                }
                            }
                            repsDetail = clusters.joinToString(",")
                        }
                        "dropset" -> {
                            // Collect all drops
                            val dropReps = mutableListOf<String>()
                            val dropWeights = mutableListOf<String>()
                            for (i in 0 until dropsContainer.childCount) {
                                val dropRow = dropsContainer.getChildAt(i) as? LinearLayout
                                if (dropRow != null && dropRow.childCount == 2) {
                                    val repsInput = dropRow.getChildAt(0) as? EditText
                                    val weightInput = dropRow.getChildAt(1) as? EditText
                                    val r = repsInput?.text?.toString() ?: ""
                                    val w = weightInput?.text?.toString() ?: ""
                                    if (r.isNotEmpty() && w.isNotEmpty()) {
                                        dropReps.add(r)
                                        dropWeights.add(w)
                                    }
                                }
                            }
                            repsDetail = dropReps.joinToString(",")
                            weightsDetail = dropWeights.joinToString(",")
                        }
                    }

                    lifecycleScope.launch(Dispatchers.IO) {
                        db.workoutDao().updateSet(
                            set.copy(
                                setType = selectedSetType,
                                reps = reps,
                                weight = weight,
                                repsDetail = repsDetail,
                                weightsDetail = weightsDetail
                            )
                        )
                        withContext(Dispatchers.Main) { loadExercises() }
                    }
                }
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Delete") { _, _ ->
                    // Show confirmation dialog before deleting
                    AlertDialog.Builder(this@WorkoutDetailActivity)
                        .setTitle("Delete Set")
                        .setMessage("Delete this set?")
                        .setPositiveButton("Delete") { _, _ ->
                            lifecycleScope.launch(Dispatchers.IO) {
                                db.workoutDao().deleteSet(set)
                                withContext(Dispatchers.Main) { loadExercises() }
                            }
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
                .show()
        }
    }

    private fun showAddCommentDialog(exercise: Exercise) {
        val input = EditText(this)
        input.setText(exercise.comment)
        input.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
        input.minLines = 2

        AlertDialog.Builder(this)
            .setTitle("Exercise Comment")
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

            val availableBodyParts = withContext(Dispatchers.IO) {
                db.workoutDao().getActiveBodyPartNames()
            }

            BodyPartSelectorDialog(this@WorkoutDetailActivity, availableBodyParts, currentBodyParts) { newBodyParts ->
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
            var bodyPartsList: List<String>
            val pr: Float

            withContext(Dispatchers.IO) {
                val lastEx = db.workoutDao().getLastExerciseInstance(exerciseName, workoutId)
                lastExercise = lastEx
                lastSets = lastEx?.let { db.workoutDao().getSetsForExercise(it.id) } ?: emptyList()

                val exerciseNameObj = db.workoutDao().getExerciseNameByName(exerciseName)
                bodyPartsList = if (exerciseNameObj != null && exerciseNameObj.defaultBodyParts.isNotEmpty()) {
                    exerciseNameObj.defaultBodyParts.split(",").map { it.trim() }
                } else {
                    val bodyParts = db.workoutDao().getMostRecentBodyPartsForExerciseName(exerciseName)
                    bodyParts?.split(",")?.map { it.trim() } ?: emptyList()
                }

                val activeBodyParts = db.workoutDao().getActiveBodyPartNames()
                bodyPartsList = bodyPartsList.filter { activeBodyParts.contains(it) }

                pr = db.workoutDao().getPersonalRecord(exerciseName) ?: 0f
            }

            val dialogView = LinearLayout(this@WorkoutDetailActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(50, 40, 50, 40)
            }

            val messageText = TextView(this@WorkoutDetailActivity).apply {
                val message = if (lastSets.isNotEmpty()) {
                    val setsSummary = lastSets.joinToString(", ") { set ->
                        val hasSpecialDetails = when (set.setType) {
                            "myoreps" -> set.repsDetail.isNotEmpty()
                            "dropset" -> set.repsDetail.isNotEmpty() && set.weightsDetail.isNotEmpty()
                            else -> false
                        }
                        val asterisk = if (hasSpecialDetails) "*" else ""
                        "${set.reps}@${set.weight.toInt()}$asterisk"
                    }
                    val avgWeight = lastSets.map { it.weight }.average().toInt()
                    val maxWeight = lastSets.maxOf { it.weight }.toInt()
                    "Last time (${lastSets.size} sets):\n$setsSummary\n\n" +
                            "Avg: $avgWeight lbs | Max: $maxWeight lbs | PR: ${pr.toInt()} lbs"
                } else {
                    "First time doing this exercise!"
                }
                text = message
                textSize = 14f
                setPadding(0, 0, 0, 20)
            }
            dialogView.addView(messageText)

            val topButtonsRow = LinearLayout(this@WorkoutDetailActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            val blankButton = Button(this@WorkoutDetailActivity).apply {
                text = "Blank Entry"
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply {
                    marginEnd = 8
                }
            }
            topButtonsRow.addView(blankButton)

            val copyButton = Button(this@WorkoutDetailActivity).apply {
                text = "Copy Last"
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply {
                    marginStart = 8
                }
                isEnabled = lastSets.isNotEmpty()
            }
            topButtonsRow.addView(copyButton)

            dialogView.addView(topButtonsRow)

            dialogView.addView(View(this@WorkoutDetailActivity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 16
                )
            })

            val historyButton = Button(this@WorkoutDetailActivity).apply {
                text = "View Full History"
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                isEnabled = lastSets.isNotEmpty()
            }
            dialogView.addView(historyButton)

            val dialog = AlertDialog.Builder(this@WorkoutDetailActivity)
                .setTitle(exerciseName)
                .setView(dialogView)
                .setNegativeButton("Cancel", null)
                .create()

            blankButton.setOnClickListener {
                dialog.dismiss()
                saveExercise(exerciseName, bodyPartsList)
            }

            copyButton.setOnClickListener {
                dialog.dismiss()
                lifecycleScope.launch(Dispatchers.IO) {
                    val existingExercises = db.workoutDao().getExercisesForWorkout(workoutId)
                    val existingExercise = existingExercises.find { it.exerciseName == exerciseName }

                    if (existingExercise != null) {
                        val existingSets = db.workoutDao().getSetsForExercise(existingExercise.id)
                        val startingSetNumber = existingSets.size + 1

                        lastSets.forEachIndexed { index, oldSet ->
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
                            Toast.makeText(this@WorkoutDetailActivity, "Added ${lastSets.size} sets", Toast.LENGTH_SHORT).show()
                        }
                    } else {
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
                                    weight = oldSet.weight,
                                    setType = oldSet.setType,
                                    repsDetail = oldSet.repsDetail,
                                    weightsDetail = oldSet.weightsDetail
                                )
                            )
                        }

                        withContext(Dispatchers.Main) {
                            loadExercises(scrollToBottom = true)
                            Toast.makeText(this@WorkoutDetailActivity, "Copied ${lastSets.size} sets", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            historyButton.setOnClickListener {
                dialog.dismiss()
                showFullExerciseHistory(exerciseName)
            }

            dialog.show()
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
                    val hasSpecialDetails = when (set.setType) {
                        "myoreps" -> set.repsDetail.isNotEmpty()
                        "dropset" -> set.repsDetail.isNotEmpty() && set.weightsDetail.isNotEmpty()
                        else -> false
                    }
                    val asterisk = if (hasSpecialDetails) "*" else ""
                    "${set.reps}@${set.weight.toInt()}$asterisk"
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
}