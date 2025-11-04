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
    private lateinit var adapter: ManageExercisesAdapter

    private val CATEGORIES = arrayOf(
        "Chest", "Back", "Legs", "Shoulders",
        "Arms", "Core", "Other"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_manage_exercises)

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)
        supportActionBar?.title = "Manage Exercises"

        db = WorkoutDatabase.getDatabase(this, lifecycleScope)

        val recyclerView = findViewById<RecyclerView>(R.id.exercisesRecyclerView)
        adapter = ManageExercisesAdapter(
            onEdit = { exercise -> showEditExerciseDialog(exercise) },
            onLongClick = { exercise -> showOptionsDialog(exercise) }
        )
        recyclerView.adapter = adapter
        recyclerView.layoutManager = LinearLayoutManager(this)

        val fabAdd = findViewById<ExtendedFloatingActionButton>(R.id.fabAddExercise)
        fabAdd.setOnClickListener {
            showAddExerciseDialog()
        }

        loadExercises()
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }

    private fun loadExercises() {
        lifecycleScope.launch {
            val exercises = withContext(Dispatchers.IO) {
                db.workoutDao().getAllExerciseNamesSync()
            }
            adapter.updateExercises(exercises)
        }
    }

    private fun showAddExerciseDialog() {
        val dialogView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 40, 50, 40)
        }

        // Exercise Name
        val nameLabel = TextView(this).apply {
            text = "Exercise Name:"
            textSize = 14f
            setTextColor(0xFF666666.toInt())
        }
        dialogView.addView(nameLabel)

        val nameInput = EditText(this).apply {
            hint = "Exercise Name"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        dialogView.addView(nameInput)

        // Spacer
        dialogView.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 24
            )
        })

        // Category
        val categoryLabel = TextView(this).apply {
            text = "Category:"
            textSize = 14f
            setTextColor(0xFF666666.toInt())
        }
        dialogView.addView(categoryLabel)

        val categorySpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@ManageExercisesActivity,
                android.R.layout.simple_spinner_item,
                CATEGORIES
            ).apply {
                setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
            setSelection(CATEGORIES.size - 1) // Default to "Other"
        }
        dialogView.addView(categorySpinner)

        // Spacer
        dialogView.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 24
            )
        })

        // Default Body Parts
        val bodyPartsLabel = TextView(this).apply {
            text = "Default Body Parts:"
            textSize = 14f
            setTextColor(0xFF666666.toInt())
        }
        dialogView.addView(bodyPartsLabel)

        val selectedBodyParts = mutableListOf<String>()

        val bodyPartsText = TextView(this).apply {
            text = "None selected"
            textSize = 16f
            setPadding(20, 20, 20, 20)
            setBackgroundResource(android.R.drawable.edit_text)
        }
        dialogView.addView(bodyPartsText)

        val selectBodyPartsButton = Button(this).apply {
            text = "Select Body Parts"
            setOnClickListener {
                BodyPartSelectorDialog(this@ManageExercisesActivity, selectedBodyParts) { newParts ->
                    selectedBodyParts.clear()
                    selectedBodyParts.addAll(newParts)
                    bodyPartsText.text = if (selectedBodyParts.isEmpty()) "None selected" else selectedBodyParts.joinToString(", ")
                }.show()
            }
        }
        dialogView.addView(selectBodyPartsButton)

        AlertDialog.Builder(this)
            .setTitle("Add Exercise")
            .setView(dialogView)
            .setPositiveButton("Add") { _, _ ->
                val newName = nameInput.text.toString().trim()
                val newCategory = CATEGORIES[categorySpinner.selectedItemPosition]
                val newBodyParts = selectedBodyParts.joinToString(",")

                if (newName.isNotEmpty()) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        db.workoutDao().insertExerciseName(
                            ExerciseName(
                                fullName = newName,
                                abbreviation = newName.take(3).uppercase(),
                                category = newCategory,
                                defaultBodyParts = newBodyParts
                            )
                        )
                        withContext(Dispatchers.Main) {
                            loadExercises()
                            Toast.makeText(
                                this@ManageExercisesActivity,
                                "Added $newName",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showOptionsDialog(exercise: ExerciseName) {
        val options = arrayOf("Edit", "Delete", "Cancel")

        AlertDialog.Builder(this)
            .setTitle(exercise.fullName)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showEditExerciseDialog(exercise) // Edit
                    1 -> showDeleteDialog(exercise) // Delete
                    // 2 is Cancel - do nothing
                }
            }
            .show()
    }

    private fun showEditExerciseDialog(exercise: ExerciseName) {
        val dialogView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 40, 50, 40)
        }

        // Exercise Name
        val nameLabel = TextView(this).apply {
            text = "Exercise Name:"
            textSize = 14f
            setTextColor(0xFF666666.toInt())
        }
        dialogView.addView(nameLabel)

        val nameInput = EditText(this).apply {
            setText(exercise.fullName)
            hint = "Exercise Name"
            inputType = InputType.TYPE_CLASS_TEXT
        }
        dialogView.addView(nameInput)

        // Spacer
        dialogView.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 24
            )
        })

        // Category
        val categoryLabel = TextView(this).apply {
            text = "Category:"
            textSize = 14f
            setTextColor(0xFF666666.toInt())
        }
        dialogView.addView(categoryLabel)

        val categorySpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@ManageExercisesActivity,
                android.R.layout.simple_spinner_item,
                CATEGORIES
            ).apply {
                setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
            val currentCategoryIndex = CATEGORIES.indexOf(exercise.category)
            setSelection(if (currentCategoryIndex >= 0) currentCategoryIndex else CATEGORIES.size - 1)
        }
        dialogView.addView(categorySpinner)

        // Spacer
        dialogView.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 24
            )
        })

        // Default Body Parts
        val bodyPartsLabel = TextView(this).apply {
            text = "Default Body Parts:"
            textSize = 14f
            setTextColor(0xFF666666.toInt())
        }
        dialogView.addView(bodyPartsLabel)

        val currentBodyParts = exercise.defaultBodyParts.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val selectedBodyParts = mutableListOf<String>().apply { addAll(currentBodyParts) }

        val bodyPartsText = TextView(this).apply {
            text = if (selectedBodyParts.isEmpty()) "None selected" else selectedBodyParts.joinToString(", ")
            textSize = 16f
            setPadding(20, 20, 20, 20)
            setBackgroundResource(android.R.drawable.edit_text)
        }
        dialogView.addView(bodyPartsText)

        val selectBodyPartsButton = Button(this).apply {
            text = "Select Body Parts"
            setOnClickListener {
                BodyPartSelectorDialog(this@ManageExercisesActivity, selectedBodyParts) { newParts ->
                    selectedBodyParts.clear()
                    selectedBodyParts.addAll(newParts)
                    bodyPartsText.text = if (selectedBodyParts.isEmpty()) "None selected" else selectedBodyParts.joinToString(", ")
                }.show()
            }
        }
        dialogView.addView(selectBodyPartsButton)

        AlertDialog.Builder(this)
            .setTitle("Edit Exercise")
            .setView(dialogView)
            .setPositiveButton("Save") { _, _ ->
                val newName = nameInput.text.toString().trim()
                val newCategory = CATEGORIES[categorySpinner.selectedItemPosition]
                val newBodyParts = selectedBodyParts.joinToString(",")

                if (newName.isNotEmpty()) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        db.workoutDao().updateExerciseName(
                            exercise.copy(
                                fullName = newName,
                                abbreviation = newName.take(3).uppercase(),
                                category = newCategory,
                                defaultBodyParts = newBodyParts
                            )
                        )
                        withContext(Dispatchers.Main) {
                            loadExercises()
                            Toast.makeText(
                                this@ManageExercisesActivity,
                                "Exercise updated",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDeleteDialog(exercise: ExerciseName) {
        lifecycleScope.launch {
            // Check if exercise is in use
            val usageCount = withContext(Dispatchers.IO) {
                db.workoutDao().countExerciseUsage(exercise.fullName)
            }

            val message = if (usageCount > 0) {
                "This exercise has been used in $usageCount workout(s).\n\nDeleting it won't affect your past workouts, but it will remove it from the exercise list.\n\nDelete anyway?"
            } else {
                "Delete ${exercise.fullName}?"
            }

            AlertDialog.Builder(this@ManageExercisesActivity)
                .setTitle("Delete Exercise")
                .setMessage(message)
                .setPositiveButton("Delete") { _, _ ->
                    lifecycleScope.launch(Dispatchers.IO) {
                        db.workoutDao().deleteExerciseName(exercise)
                        withContext(Dispatchers.Main) {
                            loadExercises()
                            Toast.makeText(
                                this@ManageExercisesActivity,
                                "Deleted ${exercise.fullName}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    inner class ManageExercisesAdapter(
        private val onEdit: (ExerciseName) -> Unit,
        private val onLongClick: (ExerciseName) -> Unit
    ) : RecyclerView.Adapter<ManageExercisesAdapter.ViewHolder>() {

        private var exercises = listOf<ExerciseName>()

        fun updateExercises(newExercises: List<ExerciseName>) {
            exercises = newExercises
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_manage_exercise, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(exercises[position])
        }

        override fun getItemCount() = exercises.size

        inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val nameText: TextView = itemView.findViewById(R.id.exerciseName)
            private val categoryText: TextView = itemView.findViewById(R.id.exerciseCategory)

            fun bind(exercise: ExerciseName) {
                nameText.text = exercise.fullName

                // Show category and default body parts
                val details = if (exercise.defaultBodyParts.isNotEmpty()) {
                    "${exercise.category} • ${exercise.defaultBodyParts}"
                } else {
                    exercise.category
                }
                categoryText.text = details

                // Click to edit
                itemView.setOnClickListener {
                    onEdit(exercise)
                }

                // Long press for options (Edit/Delete/Cancel)
                itemView.setOnLongClickListener {
                    onLongClick(exercise)
                    true
                }
            }
        }
    }
}