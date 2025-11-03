package com.kb76.workouttrackerpro

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ManageExercisesActivity : AppCompatActivity() {

    private lateinit var db: WorkoutDatabase
    private lateinit var adapter: ManageExercisesAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_manage_exercises)

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        db = WorkoutDatabase.getDatabase(this, lifecycleScope)

        val recyclerView = findViewById<RecyclerView>(R.id.exercisesRecyclerView)
        adapter = ManageExercisesAdapter { exercise ->
            showDeleteDialog(exercise)
        }
        recyclerView.adapter = adapter
        recyclerView.layoutManager = LinearLayoutManager(this)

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

    private fun showDeleteDialog(exercise: ExerciseName) {
        lifecycleScope.launch {
            // Check if exercise is in use
            val usageCount = withContext(Dispatchers.IO) {
                db.workoutDao().countExerciseUsage(exercise.fullName)
            }

            val message = if (usageCount > 0) {
                "This exercise has been used in $usageCount workout(s). Delete anyway?"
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
        private val onDelete: (ExerciseName) -> Unit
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
                categoryText.text = exercise.category

                itemView.setOnLongClickListener {
                    onDelete(exercise)
                    true
                }
            }
        }
    }
}