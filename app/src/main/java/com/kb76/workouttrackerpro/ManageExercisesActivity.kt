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
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ManageExercisesActivity : AppCompatActivity() {

    private lateinit var db: WorkoutDatabase
    private lateinit var adapter: ExercisesAdapter
    private var allExercises = listOf<ExerciseName>()
    private val expandedCategories = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_manage_exercises)

        // Initialize database
        db = WorkoutDatabase.getDatabase(this, lifecycleScope)

        // Fix any incorrect categories (one-time cleanup)
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                db.workoutDao().fixArmsCategoryNames()
                db.workoutDao().fixLegsCategoryNames()
                db.workoutDao().fixShouldersCategoryNames()
                db.workoutDao().fixCoreCategoryNames()
                db.workoutDao().fixBackCategoryNames()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // Setup toolbar
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            title = "Manage Exercises"
        }

        // Setup RecyclerView
        val recyclerView = findViewById<RecyclerView>(R.id.exercisesRecyclerView)
        recyclerView.layoutManager = LinearLayoutManager(this)

        // Setup FAB
        val fab = findViewById<ExtendedFloatingActionButton>(R.id.addExerciseFab)
        fab.setOnClickListener {
            showAddExerciseDialog()
        }

        // Load exercises
        loadExercises()
    }

    private fun loadExercises() {
        lifecycleScope.launch(Dispatchers.IO) {
            val exercises = db.workoutDao().getAllExerciseNamesSync()

            // Sort using custom order (Core and Other at bottom)
            val sortedList = exercises.sortedWith(ExerciseSortHelper.exerciseComparator)
            allExercises = sortedList

            withContext(Dispatchers.Main) {
                adapter = ExercisesAdapter(
                    items = buildDisplayItems(),
                    onCategoryClick = { category ->
                        if (expandedCategories.contains(category)) {
                            expandedCategories.remove(category)
                        } else {
                            expandedCategories.add(category)
                        }
                        adapter.updateItems(buildDisplayItems())
                    },
                    onExerciseLongClick = { exercise ->
                        showEditExerciseDialog(exercise)
                    }
                )
                findViewById<RecyclerView>(R.id.exercisesRecyclerView).adapter = adapter
            }
        }
    }

    private fun buildDisplayItems(): List<DisplayItem> {
        val items = mutableListOf<DisplayItem>()

        // Group exercises by category and sort by custom order
        val exercisesByCategory = allExercises
            .groupBy { it.category }
            .toSortedMap(CategoryOrderHelper.categoryComparator)

        exercisesByCategory.forEach { (category, exercises) ->
            items.add(DisplayItem.Category(
                name = category,
                isExpanded = expandedCategories.contains(category)
            ))

            if (expandedCategories.contains(category)) {
                exercises.forEach { exercise ->
                    items.add(DisplayItem.Exercise(exercise = exercise))
                }
            }
        }

        return items
    }

    sealed class DisplayItem {
        data class Category(
            val name: String,
            val isExpanded: Boolean
        ) : DisplayItem()

        data class Exercise(
            val exercise: ExerciseName
        ) : DisplayItem()
    }

    /**
     * Normalize exercise name for duplicate detection
     * Trims whitespace, replaces multiple spaces with single space, and converts to lowercase
     */
    private fun normalizeExerciseName(name: String): String {
        return name.trim()
            .replace("\\s+".toRegex(), " ")
            .lowercase()
    }

    private fun showAddExerciseDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_add_exercise, null)
        val nameInput = dialogView.findViewById<EditText>(R.id.exerciseNameInput)
        val categorySpinner = dialogView.findViewById<Spinner>(R.id.categorySpinner)
        val bodyPartsDisplay = dialogView.findViewById<TextView>(R.id.bodyPartsDisplay)
        val selectBodyPartsButton = dialogView.findViewById<Button>(R.id.selectBodyPartsButton)
        val bodyweightCheckbox = dialogView.findViewById<CheckBox>(R.id.bodyweightCheckbox)
        val mergeButton = dialogView.findViewById<Button>(R.id.mergeButton)

        // Hide merge button in add mode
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
                        this@ManageExercisesActivity,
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
            .setTitle("Add Exercise")
            .setView(dialogView)
            .setPositiveButton("Add") { _, _ ->
                val name = nameInput.text.toString().trim()
                val category = categorySpinner.selectedItem.toString()
                val bodyParts = selectedBodyParts.joinToString(", ")
                val isBodyweight = bodyweightCheckbox.isChecked

                if (name.isNotEmpty()) {
                    addExercise(name, category, bodyParts, isBodyweight)
                } else {
                    Toast.makeText(this, "Please enter a name", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun addExercise(name: String, category: String, bodyParts: String, isBodyweight: Boolean) {
        lifecycleScope.launch(Dispatchers.IO) {
            // Check if exercise already exists (case and space insensitive)
            val normalized = normalizeExerciseName(name)
            val existing = allExercises.find {
                normalizeExerciseName(it.fullName) == normalized
            }

            if (existing != null) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@ManageExercisesActivity,
                        "An exercise with this name already exists",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                return@launch
            }

            // Insert new exercise
            val exercise = ExerciseName(
                fullName = name,
                abbreviation = name,  // Use full name as abbreviation
                category = category,
                defaultBodyParts = bodyParts,
                isBodyweightExercise = isBodyweight
            )

            db.workoutDao().insertExerciseName(exercise)

            withContext(Dispatchers.Main) {
                Toast.makeText(
                    this@ManageExercisesActivity,
                    "Added '$name'",
                    Toast.LENGTH_SHORT
                ).show()
                loadExercises()
            }
        }
    }

    private fun showEditExerciseDialog(exercise: ExerciseName) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_add_exercise, null)
        val nameInput = dialogView.findViewById<EditText>(R.id.exerciseNameInput)
        val categorySpinner = dialogView.findViewById<Spinner>(R.id.categorySpinner)
        val bodyPartsDisplay = dialogView.findViewById<TextView>(R.id.bodyPartsDisplay)
        val selectBodyPartsButton = dialogView.findViewById<Button>(R.id.selectBodyPartsButton)
        val bodyweightCheckbox = dialogView.findViewById<CheckBox>(R.id.bodyweightCheckbox)
        val mergeButton = dialogView.findViewById<Button>(R.id.mergeButton)

        // Show merge button in edit mode
        mergeButton.visibility = View.VISIBLE

        // Pre-fill current values
        nameInput.setText(exercise.fullName)
        bodyweightCheckbox.isChecked = exercise.isBodyweightExercise

        // Setup category spinner
        val categories = listOf(
            "Chest", "Back", "Legs", "Shoulders", "Arms", "Core", "Other"
        )
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            categories
        )
        categorySpinner.adapter = adapter
        categorySpinner.setSelection(categories.indexOf(exercise.category))

        // Body parts selection
        var selectedBodyParts = exercise.defaultBodyParts.split(", ").filter { it.isNotEmpty() }
        bodyPartsDisplay.text = if (selectedBodyParts.isEmpty()) {
            "None selected"
        } else {
            selectedBodyParts.joinToString(", ")
        }

        selectBodyPartsButton.setOnClickListener {
            lifecycleScope.launch(Dispatchers.IO) {
                val activeBodyParts = db.workoutDao().getActiveBodyPartNames()
                // Also include any body parts already assigned (even if inactive)
                val allRelevantBodyParts = (activeBodyParts + selectedBodyParts).distinct().sorted()

                withContext(Dispatchers.Main) {
                    BodyPartSelectorDialog(
                        this@ManageExercisesActivity,
                        allRelevantBodyParts,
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

        // Merge button handler
        mergeButton.setOnClickListener {
            showMergeTargetSelector(exercise)
        }


        val dialog = AlertDialog.Builder(this)
            .setTitle("Edit Exercise")
            .setView(dialogView)
            .setNeutralButton("Delete") { _, _ ->
                confirmDeleteExercise(exercise)
            }
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val newName = nameInput.text.toString().trim()
                val newCategory = categorySpinner.selectedItem.toString()
                val newBodyParts = selectedBodyParts.joinToString(", ")
                val newIsBodyweight = bodyweightCheckbox.isChecked

                if (newName.isNotEmpty()) {
                    updateExercise(exercise, newName, newCategory, newBodyParts, newIsBodyweight)
                } else {
                    Toast.makeText(this, "Please enter a name", Toast.LENGTH_SHORT).show()
                }
            }
            .create()

        dialog.show()
    }

    private fun updateExercise(
        exercise: ExerciseName,
        newName: String,
        newCategory: String,
        newBodyParts: String,
        newIsBodyweight: Boolean
    ) {
        lifecycleScope.launch(Dispatchers.IO) {
            // Check for duplicates if name changed (case and space insensitive)
            if (newName != exercise.fullName) {
                val normalized = normalizeExerciseName(newName)
                val existing = allExercises.find {
                    normalizeExerciseName(it.fullName) == normalized && it.id != exercise.id
                }

                if (existing != null) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            this@ManageExercisesActivity,
                            "An exercise with this name already exists",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    return@launch
                }
            }

            val updated = ExerciseName(
                id = exercise.id,
                fullName = newName,
                abbreviation = newName,  // Use full name as abbreviation
                category = newCategory,
                defaultBodyParts = newBodyParts,
                isBodyweightExercise = newIsBodyweight
            )

            db.workoutDao().updateExerciseName(updated)

            // If name changed, update all historical references
            if (newName != exercise.fullName) {
                db.workoutDao().renameExerciseInWorkouts(exercise.fullName, newName)
            }

            withContext(Dispatchers.Main) {
                Toast.makeText(
                    this@ManageExercisesActivity,
                    "Updated '$newName'",
                    Toast.LENGTH_SHORT
                ).show()
                loadExercises()
            }
        }
    }

    private fun showMergeTargetSelector(sourceExercise: ExerciseName) {
        lifecycleScope.launch(Dispatchers.IO) {
            // Get all exercises except the current one
            val targetExercises = db.workoutDao().getAllExerciseNamesExcept(sourceExercise.fullName)

            withContext(Dispatchers.Main) {
                // Group by category for display
                val categories = targetExercises.groupBy { it.category }
                val items = mutableListOf<String>()
                val exerciseMap = mutableMapOf<Int, ExerciseName>()

                categories.forEach { (category, exercises) ->
                    items.add("[$category]")  // Category header
                    exercises.forEach { exercise ->
                        items.add("  ${exercise.fullName}")
                        exerciseMap[items.size - 1] = exercise  // Map to the position we just added
                    }
                }

                AlertDialog.Builder(this@ManageExercisesActivity)
                    .setTitle("Select Target Exercise")
                    .setItems(items.toTypedArray()) { dialog, which ->
                        if (exerciseMap.containsKey(which)) {
                            // Clicked an exercise - proceed with merge
                            exerciseMap[which]?.let { targetExercise ->
                                confirmMergeExercises(sourceExercise, targetExercise)
                            }
                        } else {
                            // Clicked a category header - reshow dialog (appears to do nothing)
                            dialog.dismiss()
                            showMergeTargetSelector(sourceExercise)
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
    }

    private fun confirmMergeExercises(source: ExerciseName, target: ExerciseName) {
        lifecycleScope.launch(Dispatchers.IO) {
            // Count workouts that will be affected
            val usageCount = db.workoutDao().countExerciseUsage(source.fullName)

            withContext(Dispatchers.Main) {
                AlertDialog.Builder(this@ManageExercisesActivity)
                    .setTitle("Merge Exercises?")
                    .setMessage(
                        "Merge \"${source.fullName}\" into \"${target.fullName}\"?\n\n" +
                                "This will:\n" +
                                "• Update $usageCount workout${if (usageCount != 1) "s" else ""}\n" +
                                "• Preserve all sets & history\n" +
                                "• Delete \"${source.fullName}\" from library"
                    )
                    .setPositiveButton("Merge") { _, _ ->
                        performMerge(source, target, usageCount)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
    }

    private fun performMerge(source: ExerciseName, target: ExerciseName, usageCount: Int) {
        lifecycleScope.launch(Dispatchers.IO) {
            // Update all exercises to use target name
            db.workoutDao().renameExerciseInWorkouts(source.fullName, target.fullName)

            // Delete source exercise from library
            db.workoutDao().deleteExerciseName(source)

            withContext(Dispatchers.Main) {
                Toast.makeText(
                    this@ManageExercisesActivity,
                    "Merged into ${target.fullName} ($usageCount workout${if (usageCount != 1) "s" else ""} updated)",
                    Toast.LENGTH_LONG
                ).show()
                loadExercises()
            }
        }
    }

    private fun confirmDeleteExercise(exercise: ExerciseName) {
        AlertDialog.Builder(this)
            .setTitle("Delete Exercise")
            .setMessage(
                "Delete '${exercise.fullName}'?\n\n" +
                        "This will not affect existing workout data, but the exercise will no longer appear in the exercise picker."
            )
            .setPositiveButton("Delete") { _, _ ->
                deleteExercise(exercise)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun deleteExercise(exercise: ExerciseName) {
        lifecycleScope.launch(Dispatchers.IO) {
            db.workoutDao().deleteExerciseName(exercise)

            withContext(Dispatchers.Main) {
                Toast.makeText(
                    this@ManageExercisesActivity,
                    "'${exercise.fullName}' deleted",
                    Toast.LENGTH_SHORT
                ).show()
                loadExercises()
            }
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }

    // RecyclerView Adapter
    class ExercisesAdapter(
        private var items: List<DisplayItem>,
        private val onCategoryClick: (String) -> Unit,
        private val onExerciseLongClick: (ExerciseName) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        companion object {
            private const val TYPE_CATEGORY = 0
            private const val TYPE_EXERCISE = 1
        }

        fun updateItems(newItems: List<DisplayItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int): Int {
            return when (items[position]) {
                is DisplayItem.Category -> TYPE_CATEGORY
                is DisplayItem.Exercise -> TYPE_EXERCISE
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            return when (viewType) {
                TYPE_CATEGORY -> {
                    val view = LayoutInflater.from(parent.context)
                        .inflate(R.layout.item_lift_category, parent, false)
                    CategoryViewHolder(view)
                }
                else -> {
                    val view = LayoutInflater.from(parent.context)
                        .inflate(R.layout.item_exercise, parent, false)
                    ExerciseViewHolder(view)
                }
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val item = items[position]) {
                is DisplayItem.Category -> {
                    (holder as CategoryViewHolder).bind(item, onCategoryClick)
                }
                is DisplayItem.Exercise -> {
                    (holder as ExerciseViewHolder).bind(item.exercise, onExerciseLongClick)
                }
            }
        }

        override fun getItemCount() = items.size

        class CategoryViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            private val categoryName: TextView = view.findViewById(R.id.categoryName)
            private val expandIcon: TextView = view.findViewById(R.id.expandIcon)

            fun bind(category: DisplayItem.Category, onClick: (String) -> Unit) {
                categoryName.text = category.name
                expandIcon.text = if (category.isExpanded) "▾" else "▸"

                itemView.setOnClickListener {
                    onClick(category.name)
                }
            }
        }

        class ExerciseViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            private val exerciseName: TextView = view.findViewById(R.id.exerciseName)
            private val exerciseBodyParts: TextView = view.findViewById(R.id.exerciseBodyParts)

            fun bind(exercise: ExerciseName, onLongClick: (ExerciseName) -> Unit) {
                exerciseName.text = exercise.fullName
                exerciseBodyParts.text = if (exercise.defaultBodyParts.isNotEmpty()) {
                    " - ${exercise.defaultBodyParts}"
                } else {
                    ""
                }

                itemView.setOnLongClickListener {
                    onLongClick(exercise)
                    true
                }
            }
        }
    }
}