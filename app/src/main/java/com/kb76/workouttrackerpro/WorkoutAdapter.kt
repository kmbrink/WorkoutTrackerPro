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

        fun bind(workoutWithDetails: WorkoutWithDetails, onClick: (Workout) -> Unit) {
            val workout = workoutWithDetails.workout
            val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
            dateText.text = dateFormat.format(Date(workout.date))

            val totalSets = workoutWithDetails.exercises.sumOf { it.sets.size }
            summaryText.text = "${workoutWithDetails.exercises.size} exercises, $totalSets sets"

            itemView.setOnClickListener { onClick(workout) }
        }
    }
}

