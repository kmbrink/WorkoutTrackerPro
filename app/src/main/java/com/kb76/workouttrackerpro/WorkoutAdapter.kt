package com.kb76.workouttrackerpro

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.*

class WorkoutAdapter(private val onWorkoutClick: (Workout) -> Unit) :
    RecyclerView.Adapter<WorkoutAdapter.WorkoutViewHolder>() {

    private var workouts = listOf<WorkoutWithDetails>()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): WorkoutViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_workout, parent, false)
        return WorkoutViewHolder(view)
    }

    override fun onBindViewHolder(holder: WorkoutViewHolder, position: Int) {
        holder.bind(workouts[position], onWorkoutClick)
    }

    override fun getItemCount() = workouts.size

    fun updateWorkouts(newWorkouts: List<WorkoutWithDetails>) {
        workouts = newWorkouts
        notifyDataSetChanged()
    }

    class WorkoutViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val dateText: TextView = itemView.findViewById(R.id.dateText)
        private val summaryText: TextView = itemView.findViewById(R.id.summaryText)
        private val notesText: TextView = itemView.findViewById(R.id.notesText)

        fun bind(workoutWithDetails: WorkoutWithDetails, onClick: (Workout) -> Unit) {
            val workout = workoutWithDetails.workout
            val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
            dateText.text = dateFormat.format(Date(workout.date))

            // Build exercise names summary
            val exerciseNames = workoutWithDetails.exercises.map { it.exercise.exerciseName }
            val totalSets = workoutWithDetails.exercises.sumOf { it.sets.size }
            val totalExercises = workoutWithDetails.exercises.size

            val summary = when {
                exerciseNames.isEmpty() -> "Empty workout"
                exerciseNames.size <= 2 -> {
                    // Show all exercise names if 2 or fewer
                    "${exerciseNames.joinToString(", ")} • $totalSets sets"
                }
                else -> {
                    // Show first 2 exercises and indicate there are more
                    val firstTwo = exerciseNames.take(2).joinToString(", ")
                    val remaining = exerciseNames.size - 2
                    "$firstTwo, +$remaining more • $totalSets sets"
                }
            }

            summaryText.text = summary

            // Display first line of notes if they exist
            if (workout.notes.isNotBlank()) {
                notesText.text = workout.notes.lines().first().trim()
                notesText.visibility = View.VISIBLE
            } else {
                notesText.visibility = View.GONE
            }

            itemView.setOnClickListener { onClick(workout) }
        }
    }
}