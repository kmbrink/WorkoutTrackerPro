package com.kb76.workouttrackerpro

import android.graphics.Color
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView

class ExerciseDetailAdapter(
    private val isEditable: Boolean,
    private val onAddSet: (Long) -> Unit,
    private val onEditExercise: (Exercise) -> Unit,
    private val onEditSet: (ExerciseSet) -> Unit,
    private val onAddComment: (Exercise) -> Unit,
    private val onEditExerciseBodyParts: (Exercise) -> Unit,
    private val onViewHistory: (String) -> Unit,
    private val onDeleteExercise: (Exercise) -> Unit,
    private val onCycleSetType: (ExerciseSet, String) -> Unit,  // NEW
    private val onSaveSetComment: (ExerciseSet, String) -> Unit // NEW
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
        private val historyButton: Button = itemView.findViewById(R.id.historyButton)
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

            // Exercise-level comment
            if (exercise.comment.isNotEmpty()) {
                commentText.text = exercise.comment
                commentText.visibility = View.VISIBLE
            } else {
                commentText.visibility = View.GONE
            }

            // Display sets with badges and comments
            setsContainer.removeAllViews()
            exerciseWithSets.sets.forEach { set ->
                val setView = LayoutInflater.from(itemView.context)
                    .inflate(R.layout.item_set_display, setsContainer, false)

                // Set type badge
                val setTypeBadge = setView.findViewById<TextView>(R.id.setTypeBadge)
                updateSetTypeBadge(setTypeBadge, set.setType)

                // Set info
                val setInfoText = setView.findViewById<TextView>(R.id.setInfoText)
                setInfoText.text = formatSetInfo(set)

                // Set comment
                val setCommentText = setView.findViewById<TextView>(R.id.setCommentText)
                val addNoteText = setView.findViewById<TextView>(R.id.addNoteText)

                if (set.comment.isNotEmpty()) {
                    setCommentText.text = set.comment
                    setCommentText.visibility = View.VISIBLE
                    addNoteText.visibility = View.GONE
                } else {
                    setCommentText.visibility = View.GONE
                    addNoteText.visibility = if (isEditable) View.VISIBLE else View.GONE
                }

                // Click listeners for editing (only if editable)
                if (isEditable) {
                    // Long press to edit set details (reps/weight)
                    setInfoText.setOnLongClickListener {
                        onEditSet(set)
                        true
                    }

                    // Click to add/edit comment
                    addNoteText.setOnClickListener {
                        showEditSetCommentDialog(set)
                    }
                    setCommentText.setOnClickListener {
                        showEditSetCommentDialog(set)
                    }

                    // Click badge to cycle set type
                    setTypeBadge.setOnClickListener {
                        cycleSetType(set)
                    }
                }

                setsContainer.addView(setView)
            }

            // Button visibility and listeners
            if (isEditable) {
                addSetButton.visibility = View.VISIBLE
                commentButton.visibility = View.VISIBLE
                historyButton.visibility = View.VISIBLE
                addSetButton.setOnClickListener { onAddSet(exercise.id) }
                commentButton.setOnClickListener { onAddComment(exercise) }
                historyButton.setOnClickListener { onViewHistory(exercise.exerciseName) }
                exerciseNameText.setOnLongClickListener {
                    val options = arrayOf("Edit Exercise Name", "Delete Exercise")
                    AlertDialog.Builder(itemView.context)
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
                historyButton.visibility = View.GONE
            }
        }

        private fun updateSetTypeBadge(badge: TextView, setType: String) {
            when (setType) {
                "working" -> {
                    badge.text = "WORKING ★"
                    badge.setBackgroundResource(R.drawable.badge_working)
                    badge.setTextColor(Color.WHITE)
                }
                "warmup" -> {
                    badge.text = "WARM UP"
                    badge.setBackgroundResource(R.drawable.badge_warmup)
                    badge.setTextColor(Color.WHITE)
                }
                "myoreps" -> {
                    badge.text = "MYOREPS ★"
                    badge.setBackgroundResource(R.drawable.badge_myoreps)
                    badge.setTextColor(Color.WHITE)
                }
                "dropset" -> {
                    badge.text = "DROP SET ★"
                    badge.setBackgroundResource(R.drawable.badge_dropset)
                    badge.setTextColor(Color.parseColor("#333333"))
                }
                "negative" -> {
                    badge.text = "NEGATIVE"
                    badge.setBackgroundResource(R.drawable.badge_negative)
                    badge.setTextColor(Color.WHITE)
                }
                "partial" -> {
                    badge.text = "PARTIAL"
                    badge.setBackgroundResource(R.drawable.badge_partial)
                    badge.setTextColor(Color.WHITE)
                }
            }
        }

        private fun formatSetInfo(set: ExerciseSet): String {
            val setNumber = "Set ${set.setNumber}"

            return when (set.setType) {
                "myoreps" -> {
                    // Format: "Set 1: 15, 4, 4, 3, 2 @ 135 lbs"
                    if (set.repsDetail.isNotEmpty()) {
                        "$setNumber: ${set.reps}, ${set.repsDetail.replace(",", ", ")} @ ${set.weight} lbs"
                    } else {
                        "$setNumber: ${set.reps} @ ${set.weight} lbs"
                    }
                }
                "dropset" -> {
                    // Format: "Set 1: 15@135, 8@115, 9@95"
                    if (set.weightsDetail.isNotEmpty() && set.repsDetail.isNotEmpty()) {
                        val weights = set.weightsDetail.split(",")
                        val reps = set.repsDetail.split(",")
                        val drops = weights.zip(reps).joinToString(", ") { (w, r) -> "${r.trim()}@${w.trim()}" }
                        "$setNumber: ${set.reps}@${set.weight}, $drops"
                    } else {
                        "$setNumber: ${set.reps} @ ${set.weight} lbs"
                    }
                }
                else -> {
                    // Regular format: "Set 1: 15 @ 135 lbs"
                    "$setNumber: ${set.reps} @ ${set.weight} lbs"
                }
            }
        }

        private fun cycleSetType(set: ExerciseSet) {
            val nextType = when (set.setType) {
                "working" -> "warmup"
                "warmup" -> "myoreps"
                "myoreps" -> "dropset"
                "dropset" -> "negative"
                "negative" -> "partial"
                "partial" -> "working"
                else -> "working"
            }

            // Call the callback to let Activity handle the update
            onCycleSetType(set, nextType)
        }

        private fun showEditSetCommentDialog(set: ExerciseSet) {
            val input = EditText(itemView.context)
            input.setText(set.comment)
            input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            input.minLines = 2

            AlertDialog.Builder(itemView.context)
                .setTitle("Set Comment")
                .setView(input)
                .setPositiveButton("Save") { _, _ ->
                    val newComment = input.text.toString()
                    // Call the callback to let Activity handle the save
                    onSaveSetComment(set, newComment)
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }
}