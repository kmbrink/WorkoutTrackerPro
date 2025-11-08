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

            // Build condensed summary per exercise
            if (workoutWithDetails.exercises.isEmpty()) {
                summaryText.text = "Empty workout"
            } else {
                val exerciseSummaries = workoutWithDetails.exercises.map { exerciseWithSets ->
                    val name = exerciseWithSets.exercise.exerciseName
                    val condensedSets = exerciseWithSets.sets.joinToString(", ") { set ->
                        val hasSpecialDetails = when (set.setType) {
                            "myoreps" -> set.repsDetail.isNotEmpty()
                            "dropset" -> set.repsDetail.isNotEmpty() && set.weightsDetail.isNotEmpty()
                            else -> false
                        }
                        val asterisk = if (hasSpecialDetails) "*" else ""
                        "${set.reps}@${set.weight.toInt()}$asterisk"
                    }
                    "$name: $condensedSets"
                }
                summaryText.text = exerciseSummaries.joinToString("\n")
            }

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