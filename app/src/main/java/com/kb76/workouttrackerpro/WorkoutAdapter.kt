package com.kb76.workouttrackerpro

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.*

class WorkoutAdapter(private val onWorkoutClick: (Workout) -> Unit) :
    RecyclerView.Adapter<WorkoutAdapter.WorkoutViewHolder>() {

    private var workouts = listOf<WorkoutWithDetails>()
    private val collapsedStates = mutableMapOf<Long, Boolean>() // Track collapsed state by workout ID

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

    inner class WorkoutViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val dateText: TextView = itemView.findViewById(R.id.dateText)
        private val summaryText: TextView = itemView.findViewById(R.id.summaryText)
        private val notesText: TextView = itemView.findViewById(R.id.notesText)
        private val minimizeButton: Button = itemView.findViewById(R.id.minimizeButton)

        fun bind(workoutWithDetails: WorkoutWithDetails, onClick: (Workout) -> Unit) {
            val workout = workoutWithDetails.workout
            val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
            dateText.text = dateFormat.format(Date(workout.date))

            // Handle minimize button - default to collapsed (true)
            val isCollapsed = collapsedStates[workout.id] ?: true
            minimizeButton.text = if (isCollapsed) "+" else "−"

            minimizeButton.setOnClickListener {
                val newState = !isCollapsed
                collapsedStates[workout.id] = newState
                notifyItemChanged(adapterPosition)
            }

            // Build summary based on collapsed state
            if (workoutWithDetails.exercises.isEmpty()) {
                summaryText.text = "Empty workout"
                summaryText.textSize = 14f
            } else {
                if (isCollapsed) {
                    summaryText.text = buildMinimizedSummary(workoutWithDetails.exercises)
                    summaryText.textSize = 13f
                    summaryText.setTextColor(0xFF666666.toInt())
                } else {
                    summaryText.text = buildExpandedSummary(workoutWithDetails.exercises)
                    summaryText.textSize = 14f
                    summaryText.setTextColor(0xFF000000.toInt())
                }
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

        private fun buildMinimizedSummary(exercises: List<ExerciseWithSets>): String {
            val exerciseCount = exercises.size
            val totalSets = exercises.sumOf { exerciseWithSets ->
                exerciseWithSets.sets.filter { it.setType != "warmup" }.size
            }

            val exerciseWord = if (exerciseCount == 1) "exercise" else "exercises"
            val setWord = if (totalSets == 1) "set" else "sets"

            return "$exerciseCount $exerciseWord, $totalSets $setWord"
        }

        private fun buildExpandedSummary(exercises: List<ExerciseWithSets>): android.text.SpannableStringBuilder {
            val builder = android.text.SpannableStringBuilder()

            exercises.forEachIndexed { index, exerciseWithSets ->
                if (index > 0) builder.append("\n")

                val name = exerciseWithSets.exercise.exerciseName
                // Filter out warm-up sets
                val nonWarmupSets = exerciseWithSets.sets.filter { it.setType != "warmup" }

                if (nonWarmupSets.isEmpty()) {
                    val start = builder.length
                    builder.append("$name:")
                    builder.setSpan(
                        android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                        start,
                        builder.length,
                        android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    builder.append(" (no working sets)")
                } else {
                    val start = builder.length
                    builder.append("$name:")
                    builder.setSpan(
                        android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                        start,
                        builder.length,
                        android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    val setBadges = nonWarmupSets.joinToString(", ") { set ->
                        formatSetWithBadge(set)
                    }
                    builder.append(" $setBadges")
                }
            }

            return builder
        }

        private fun formatSetWithBadge(set: ExerciseSet): String {
            val badge = when (set.setType) {
                "working" -> "W"
                "myoreps" -> "M"
                "dropset" -> "D"
                "negative" -> "N"
                "partial" -> "P"
                else -> "W" // fallback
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
}