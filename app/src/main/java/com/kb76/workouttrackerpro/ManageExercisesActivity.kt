package com.kb76.workouttrackerpro

import android.os.Bundle
import android.text.InputType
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_manage_exercises)

        // Initialize database
        db = WorkoutDatabase.getDatabase(this, lifecycleScope)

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
        fab.text = "+ Exercise"
        fab.setOnClickListener {
            showAddExerciseDialog()
        }

        // Load exercises
        loadExercises()
    }

    private fun loadExercises() {
        lifecycleScope.launch(Dispatchers.IO) {
            val exercises = db.workoutDao().getAllExerciseNamesSync()

            // Sort by category then name using Java Collections
            val sortedList = ArrayList<ExerciseName>()
            sortedList.addAll(exercises)
            java.util.Collections.sort(sortedList) { e1, e2 ->
                val categoryCompare = e1.category.compareTo(e2.category)
                if (categoryCompare != 0) categoryCompare else e1.fullName.compareTo(e2.fullName)
            }
            allExercises = sortedList

            withContext(Dispatchers.Main) {
                adapter = ExercisesAdapter(
                    exercises = allExercises,
                    onLongClick = { exercise ->
                        showExerciseMenu(exercise)
                    }
                )
                findViewById<RecyclerView>(R.id.exercisesRecyclerView).adapter = adapter
            }
        }
    }

    private fun showAddExerciseDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_add_exercise, null)
        val nameInput = dialogView.findViewById<EditText>(R.id.exerciseNameInput)
        val abbrInput = dialogView.findViewById<EditText>(R.id.exerciseAbbrInput)
        val categorySpinner = dialogView.findViewById<Spinner>(R.id.categorySpinner)

        // Setup category spinner
        val categories = listOf(
            "Chest", "Back", "Shoulders", "Biceps", "Triceps",
            "Quads", "Hamstrings", "Glutes", "Calves", "Core", "Other"
        )
        categorySpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            categories
        )

        AlertDialog.Builder(this)
            .setTitle("Add Exercise")
            .setView(dialogView)
            .setPositiveButton("Add") { _, _ ->
                val name = nameInput.text.toString().trim()
                val abbr = abbrInput.text.toString().trim()
                val category = categorySpinner.selectedItem.toString()

                if (name.isNotEmpty()) {
                    addExercise(name, abbr.ifEmpty { name }, category)
                } else {
                    Toast.makeText(this, "Please enter a name", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun addExercise(name: String, abbr: String, category: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            // Check if exercise already exists
            val existing = allExercises.find {
                it.fullName.equals(name, ignoreCase = true)
            }

            if (existing != null) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@ManageExercisesActivity,
                        "Exercise '$name' already exists",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                return@launch
            }

            // Insert new exercise
            val exercise = ExerciseName(
                fullName = name,
                abbreviation = abbr,
                category = category,
                defaultBodyParts = category  // Default to category name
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

    private fun showExerciseMenu(exercise: ExerciseName) {
        val options = arrayOf("Edit", "Delete", "Cancel")

        AlertDialog.Builder(this)
            .setTitle(exercise.fullName)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showEditExerciseDialog(exercise)  // Edit
                    1 -> confirmDeleteExercise(exercise)    // Delete
                    // 2 = Cancel, do nothing
                }
            }
            .show()
    }

    private fun showEditExerciseDialog(exercise: ExerciseName) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_add_exercise, null)
        val nameInput = dialogView.findViewById<EditText>(R.id.exerciseNameInput)
        val abbrInput = dialogView.findViewById<EditText>(R.id.exerciseAbbrInput)
        val categorySpinner = dialogView.findViewById<Spinner>(R.id.categorySpinner)

        // Pre-fill current values
        nameInput.setText(exercise.fullName)
        abbrInput.setText(exercise.abbreviation)

        // Setup category spinner
        val categories = listOf(
            "Chest", "Back", "Shoulders", "Biceps", "Triceps",
            "Quads", "Hamstrings", "Glutes", "Calves", "Core", "Other"
        )
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            categories
        )
        categorySpinner.adapter = adapter
        categorySpinner.setSelection(categories.indexOf(exercise.category))

        AlertDialog.Builder(this)
            .setTitle("Edit Exercise")
            .setView(dialogView)
            .setPositiveButton("Save") { _, _ ->
                val newName = nameInput.text.toString().trim()
                val newAbbr = abbrInput.text.toString().trim()
                val newCategory = categorySpinner.selectedItem.toString()

                if (newName.isNotEmpty()) {
                    updateExercise(exercise, newName, newAbbr, newCategory)
                } else {
                    Toast.makeText(this, "Please enter a name", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun updateExercise(
        exercise: ExerciseName,
        newName: String,
        newAbbr: String,
        newCategory: String
    ) {
        lifecycleScope.launch(Dispatchers.IO) {
            val updated = ExerciseName(
                id = exercise.id,
                fullName = newName,
                abbreviation = newAbbr,
                category = newCategory,
                defaultBodyParts = exercise.defaultBodyParts
            )

            db.workoutDao().updateExerciseName(updated)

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
        private val exercises: List<ExerciseName>,
        private val onLongClick: (ExerciseName) -> Unit
    ) : RecyclerView.Adapter<ExercisesAdapter.ViewHolder>() {

        private var currentCategory = ""

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val layoutId = if (viewType == VIEW_TYPE_HEADER) {
                R.layout.item_category_header
            } else {
                R.layout.item_exercise
            }
            val view = LayoutInflater.from(parent.context).inflate(layoutId, parent, false)
            return ViewHolder(view, viewType)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val exercise = exercises[position]
            holder.bind(exercise)
        }

        override fun getItemCount() = exercises.size

        override fun getItemViewType(position: Int): Int {
            val exercise = exercises[position]
            return if (exercise.category != currentCategory) {
                currentCategory = exercise.category
                VIEW_TYPE_HEADER
            } else {
                VIEW_TYPE_EXERCISE
            }
        }

        inner class ViewHolder(
            itemView: View,
            private val viewType: Int
        ) : RecyclerView.ViewHolder(itemView) {

            fun bind(exercise: ExerciseName) {
                if (viewType == VIEW_TYPE_HEADER) {
                    // Category header
                    itemView.findViewById<TextView>(R.id.categoryName).text = exercise.category
                    // Also show the first exercise in this category
                    itemView.findViewById<TextView>(R.id.exerciseName)?.apply {
                        text = exercise.fullName
                        setOnLongClickListener {
                            onLongClick(exercise)
                            true
                        }
                    }
                } else {
                    // Regular exercise item
                    itemView.findViewById<TextView>(R.id.exerciseName).apply {
                        text = exercise.fullName
                        setOnLongClickListener {
                            onLongClick(exercise)
                            true
                        }
                    }
                }
            }
        }

        companion object {
            private const val VIEW_TYPE_HEADER = 0
            private const val VIEW_TYPE_EXERCISE = 1
        }
    }
}