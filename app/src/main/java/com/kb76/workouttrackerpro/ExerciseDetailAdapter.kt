package com.kb76.workouttrackerpro

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class ExerciseDetailAdapter(
    private val isEditable: Boolean,
    private val onAddSet: (Long) -> Unit,
    private val onEditExercise: (Exercise) -> Unit,
    private val onEditSet: (ExerciseSet) -> Unit,
    private val onAddComment: (Exercise) -> Unit,
    private val onEditExerciseBodyParts: (Exercise) -> Unit,
    private val onViewHistory: (String) -> Unit,
    private val onDeleteExercise: (Exercise) -> Unit  // NEW
) : RecyclerView.Adapter<ExerciseDetailAdapter.ViewHolder>() {


    private var exercises = listOf<ExerciseWithSets>()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_exercise_detail, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(exercises[position])
    }

    override fun getItemCount() = exercises.size

    fun updateExercises(newExercises: List<ExerciseWithSets>) {
        exercises = newExercises
        notifyDataSetChanged()
    }

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val exerciseNameText: TextView = itemView.findViewById(R.id.exerciseNameText)
        private val bodyPartsText: TextView = itemView.findViewById(R.id.bodyPartsText)
        private val setsContainer: LinearLayout = itemView.findViewById(R.id.setsContainer)
        private val addSetButton: Button = itemView.findViewById(R.id.addSetButton)
        private val commentButton: Button = itemView.findViewById(R.id.commentButton)
        private val historyButton: Button = itemView.findViewById(R.id.historyButton)  // NEW
        private val commentText: TextView = itemView.findViewById(R.id.commentText)

        fun bind(exerciseWithSets: ExerciseWithSets) {
            val exercise = exerciseWithSets.exercise
            exerciseNameText.text = exercise.exerciseName

            // Show body parts with edit option
            if (exercise.bodyParts.isNotEmpty()) {
                bodyPartsText.text = exercise.bodyParts
                bodyPartsText.visibility = View.VISIBLE
                bodyPartsText.setTextColor(0xFF666666.toInt())
                bodyPartsText.setTypeface(null, android.graphics.Typeface.NORMAL)
            } else {
                bodyPartsText.text = "+ Add body parts"
                bodyPartsText.visibility = View.VISIBLE
                bodyPartsText.setTextColor(0xFF999999.toInt())
                bodyPartsText.setTypeface(null, android.graphics.Typeface.ITALIC)
            }

            // Make body parts text clickable to edit
            if (isEditable) {
                bodyPartsText.setOnClickListener {
                    onEditExerciseBodyParts(exercise)
                }
            }

            if (exercise.comment.isNotEmpty()) {
                commentText.text = exercise.comment
                commentText.visibility = View.VISIBLE
            } else {
                commentText.visibility = View.GONE
            }

            setsContainer.removeAllViews()
            exerciseWithSets.sets.forEach { set ->
                val setView = LayoutInflater.from(itemView.context)
                    .inflate(R.layout.item_set_display, setsContainer, false) as TextView
                setView.text = "Set ${set.setNumber}: ${set.reps} @ ${set.weight} lbs"
                if (isEditable) {
                    setView.setOnLongClickListener {
                        onEditSet(set)
                        true
                    }
                }
                setsContainer.addView(setView)
            }

            if (isEditable) {
                addSetButton.visibility = View.VISIBLE
                commentButton.visibility = View.VISIBLE
                historyButton.visibility = View.VISIBLE  // NEW
                addSetButton.setOnClickListener { onAddSet(exercise.id) }
                commentButton.setOnClickListener { onAddComment(exercise) }
                historyButton.setOnClickListener { onViewHistory(exercise.exerciseName) }  // NEW
                exerciseNameText.setOnLongClickListener {
                    val options = arrayOf("Edit Exercise Name", "Delete Exercise")
                    android.app.AlertDialog.Builder(itemView.context)
                        .setTitle(exercise.exerciseName)
                        .setItems(options) { _, which ->
                            when (which) {
                                0 -> onEditExercise(exercise)
                                1 -> onDeleteExercise(exercise)
                            }
                        }
                        .show()
                    true
                }
            } else {
                addSetButton.visibility = View.GONE
                commentButton.visibility = View.GONE
                historyButton.visibility = View.GONE  // NEW
            }
        }
    }
}
