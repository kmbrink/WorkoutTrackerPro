package com.kb76.workouttrackerpro

import android.graphics.Color
import android.text.InputType
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.ItemTouchHelper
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
    private val onCycleSetType: (ExerciseSet, String) -> Unit,
    private val onSaveSetComment: (ExerciseSet, String) -> Unit,
    private val onReorderExercises: (List<Exercise>) -> Unit  // NEW: Callback for reordering
) : RecyclerView.Adapter<ExerciseDetailAdapter.ViewHolder>() {

    private var exercises = listOf<ExerciseWithSets>()
    private val collapsedStates = mutableMapOf<Long, Boolean>() // Track collapsed state by exercise ID

    // NEW: ItemTouchHelper for drag and drop
    private var itemTouchHelper: ItemTouchHelper? = null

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

    // NEW: Attach ItemTouchHelper to RecyclerView
    fun attachItemTouchHelper(recyclerView: RecyclerView) {
        if (!isEditable) return

        val callback = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN,  // Drag directions
            0  // No swipe
        ) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val fromPosition = viewHolder.adapterPosition
                val toPosition = target.adapterPosition

                // Swap items in the list
                val mutableList = exercises.toMutableList()
                val movedItem = mutableList.removeAt(fromPosition)
                mutableList.add(toPosition, movedItem)
                exercises = mutableList

                // Notify adapter
                notifyItemMoved(fromPosition, toPosition)

                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                // Not used
            }

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)

                // Update order values in exercises and save to database
                val updatedExercises = exercises.mapIndexed { index, exerciseWithSets ->
                    exerciseWithSets.exercise.copy(order = index)
                }

                // Callback to save new order
                onReorderExercises(updatedExercises)
            }

            override fun isLongPressDragEnabled(): Boolean {
                // We'll handle drag start manually via drag handle
                return false
            }
        }

        itemTouchHelper = ItemTouchHelper(callback)
        itemTouchHelper?.attachToRecyclerView(recyclerView)
    }

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val exerciseNameText: TextView = itemView.findViewById(R.id.exerciseNameText)
        private val bodyPartsText: TextView = itemView.findViewById(R.id.bodyPartsText)
        private val setsContainer: LinearLayout = itemView.findViewById(R.id.setsContainer)
        private val addSetButton: Button = itemView.findViewById(R.id.addSetButton)
        private val commentButton: Button = itemView.findViewById(R.id.commentButton)
        private val historyButton: Button = itemView.findViewById(R.id.historyButton)
        private val deleteExerciseButton: Button = itemView.findViewById(R.id.deleteExerciseButton)
        private val commentText: TextView = itemView.findViewById(R.id.commentText)
        private val minimizeButton: Button = itemView.findViewById(R.id.minimizeButton)
        private val buttonsContainer: LinearLayout = itemView.findViewById(R.id.buttonsContainer)
        private val dragHandle: TextView = itemView.findViewById(R.id.dragHandle)  // NEW

        fun bind(exerciseWithSets: ExerciseWithSets) {
            val exercise = exerciseWithSets.exercise
            exerciseNameText.text = exercise.exerciseName

            // NEW: Set up drag handle
            if (isEditable) {
                dragHandle.visibility = View.VISIBLE
                dragHandle.setOnTouchListener { _, event ->
                    if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                        itemTouchHelper?.startDrag(this)
                    }
                    false
                }
            } else {
                dragHandle.visibility = View.GONE
            }

            // Handle minimize button
            val isCollapsed = collapsedStates[exercise.id] ?: false
            if (isCollapsed) {
                minimizeButton.text = "+"
                buttonsContainer.visibility = View.GONE
            } else {
                minimizeButton.text = "−"
                buttonsContainer.visibility = View.VISIBLE
            }

            minimizeButton.setOnClickListener {
                val newState = !isCollapsed
                collapsedStates[exercise.id] = newState
                notifyItemChanged(adapterPosition)
            }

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

            if (isCollapsed) {
                // Show condensed summary when collapsed
                val condensedSummary = createCondensedSummary(exerciseWithSets.sets)
                val summaryText = TextView(itemView.context).apply {
                    text = condensedSummary
                    textSize = 14f
                    setTextColor(0xFF666666.toInt())
                    setPadding(8, 8, 8, 8)
                    setTypeface(null, android.graphics.Typeface.ITALIC)
                }
                setsContainer.addView(summaryText)
            } else {
                // Show full sets when expanded
                exerciseWithSets.sets.forEachIndexed { index, set ->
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

                    // Add "Hold to edit" hint inline with first set (right after set info)
                    if (index == 0 && isEditable) {
                        // Find the horizontal layout (first child of setView)
                        val headerRow = (setView as ViewGroup).getChildAt(0) as LinearLayout
                        val hintText = TextView(itemView.context).apply {
                            text = "  💡 Hold to edit"
                            textSize = 10f
                            setTextColor(0xFF999999.toInt())
                            setTypeface(null, android.graphics.Typeface.ITALIC)
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            )
                        }
                        // Insert at position 2 (after badge at 0 and setInfoText at 1)
                        headerRow.addView(hintText, 2)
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

                        // Click on badge to cycle set type
                        setTypeBadge.setOnClickListener {
                            cycleSetType(set)
                        }
                    }

                    setsContainer.addView(setView)
                }
            }

            if (isEditable) {
                addSetButton.setOnClickListener { onAddSet(exercise.id) }
                commentButton.setOnClickListener { onAddComment(exercise) }
                deleteExerciseButton.setOnClickListener { onDeleteExercise(exercise) }
                historyButton.setOnClickListener { onViewHistory(exercise.exerciseName) }
                exerciseNameText.setOnLongClickListener {
                    onEditExercise(exercise)
                    true
                }
            } else {
                addSetButton.visibility = View.GONE
                deleteExerciseButton.visibility = View.GONE
                commentButton.visibility = View.GONE
                historyButton.visibility = View.GONE
            }
        }

        private fun createCondensedSummary(sets: List<ExerciseSet>): String {
            // Filter out warm-ups
            val nonWarmupSets = sets.filter { it.setType != "warmup" }

            if (nonWarmupSets.isEmpty()) {
                return "(no working sets)"
            }

            return nonWarmupSets.joinToString(", ") { set ->
                val badge = when (set.setType) {
                    "working" -> "W"
                    "myoreps" -> "M"
                    "dropset" -> "D"
                    "negative" -> "N"
                    "partial" -> "P"
                    else -> "W"
                }

                when (set.setType) {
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

        /**
         * Formats weight as integer (e.g., "135") if it's a whole number,
         * otherwise shows decimal (e.g., "12.5")
         */
        private fun formatWeight(weight: Float): String {
            return if (weight == weight.toInt().toFloat()) {
                weight.toInt().toString()
            } else {
                weight.toString()
            }
        }

        private fun formatSetInfo(set: ExerciseSet): String {
            val setNumber = "Set ${set.setNumber}"

            return when (set.setType) {
                "myoreps" -> {
                    // Format: "Set 1: 15, 4, 4, 3, 2 @ 135 lbs"
                    if (set.repsDetail.isNotEmpty()) {
                        "$setNumber: ${set.reps}, ${set.repsDetail.replace(",", ", ")} @ ${formatWeight(set.weight)} lbs"
                    } else {
                        "$setNumber: ${set.reps} @ ${formatWeight(set.weight)} lbs"
                    }
                }
                "dropset" -> {
                    // Format: "Set 1: 15@135, 8@115, 9@95"
                    if (set.weightsDetail.isNotEmpty() && set.repsDetail.isNotEmpty()) {
                        val weights = set.weightsDetail.split(",")
                        val reps = set.repsDetail.split(",")
                        val drops = weights.zip(reps).joinToString(", ") { (w, r) ->
                            val weight = w.trim().toFloatOrNull() ?: 0f
                            "${r.trim()}@${formatWeight(weight)}"
                        }
                        "$setNumber: ${set.reps}@${formatWeight(set.weight)}, $drops"
                    } else {
                        "$setNumber: ${set.reps} @ ${formatWeight(set.weight)} lbs"
                    }
                }
                else -> {
                    // Regular format: "Set 1: 15 @ 135 lbs"
                    "$setNumber: ${set.reps} @ ${formatWeight(set.weight)} lbs"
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