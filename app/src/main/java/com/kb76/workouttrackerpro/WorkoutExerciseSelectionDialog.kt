package com.kb76.workouttrackerpro

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * Expandable exercise selection dialog for adding exercises to a workout.
 * Shows exercises grouped by category with expand/collapse functionality.
 */
class WorkoutExerciseSelectionDialog(
    context: Context,
    private val allExercises: List<ExerciseInfo>,
    private val onExerciseSelected: (String) -> Unit
) : Dialog(context) {

    private val expandedCategories = mutableSetOf<String>()
    private lateinit var adapter: WorkoutExerciseAdapter

    data class ExerciseInfo(
        val name: String,
        val category: String
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.dialog_exercise_selection)

        setTitle("Select Exercise")

        val recyclerView = findViewById<RecyclerView>(R.id.exercisesRecyclerView)
        recyclerView.layoutManager = LinearLayoutManager(context)

        adapter = WorkoutExerciseAdapter(
            items = buildDisplayItems(),
            onCategoryClick = { category ->
                if (expandedCategories.contains(category)) {
                    expandedCategories.remove(category)
                } else {
                    expandedCategories.add(category)
                }
                adapter.updateItems(buildDisplayItems())
            },
            onExerciseClick = { exerciseName ->
                onExerciseSelected(exerciseName)
                dismiss()
            }
        )

        recyclerView.adapter = adapter

        findViewById<TextView>(R.id.btnCancel).setOnClickListener { dismiss() }
    }

    private fun buildDisplayItems(): List<DisplayItem> {
        val items = mutableListOf<DisplayItem>()

        // Group exercises by category and sort by custom order
        val exercisesByCategory = allExercises
            .groupBy { it.category }
            .toSortedMap(CategoryOrderHelper.categoryComparator)

        exercisesByCategory.forEach { (category, exercises) ->
            items.add(DisplayItem.Category(
                name = category,
                isExpanded = expandedCategories.contains(category)
            ))

            if (expandedCategories.contains(category)) {
                exercises.sortedBy { it.name }.forEach { exercise ->
                    items.add(DisplayItem.Exercise(name = exercise.name))
                }
            }
        }

        // Add footer items
        items.add(DisplayItem.Footer("+ Add New Exercise"))
        items.add(DisplayItem.Footer("✏️ Manage Exercises"))

        return items
    }

    sealed class DisplayItem {
        data class Category(
            val name: String,
            val isExpanded: Boolean
        ) : DisplayItem()

        data class Exercise(
            val name: String
        ) : DisplayItem()

        data class Footer(
            val text: String
        ) : DisplayItem()
    }
}

class WorkoutExerciseAdapter(
    private var items: List<WorkoutExerciseSelectionDialog.DisplayItem>,
    private val onCategoryClick: (String) -> Unit,
    private val onExerciseClick: (String) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_CATEGORY = 0
        private const val TYPE_EXERCISE = 1
        private const val TYPE_FOOTER = 2
    }

    fun updateItems(newItems: List<WorkoutExerciseSelectionDialog.DisplayItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int {
        return when (items[position]) {
            is WorkoutExerciseSelectionDialog.DisplayItem.Category -> TYPE_CATEGORY
            is WorkoutExerciseSelectionDialog.DisplayItem.Exercise -> TYPE_EXERCISE
            is WorkoutExerciseSelectionDialog.DisplayItem.Footer -> TYPE_FOOTER
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            TYPE_CATEGORY -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_lift_category, parent, false)
                CategoryViewHolder(view)
            }
            TYPE_FOOTER -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_exercise_footer, parent, false)
                FooterViewHolder(view)
            }
            else -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_exercise_simple, parent, false)
                ExerciseViewHolder(view)
            }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is WorkoutExerciseSelectionDialog.DisplayItem.Category -> {
                (holder as CategoryViewHolder).bind(item, onCategoryClick)
            }
            is WorkoutExerciseSelectionDialog.DisplayItem.Exercise -> {
                (holder as ExerciseViewHolder).bind(item, onExerciseClick)
            }
            is WorkoutExerciseSelectionDialog.DisplayItem.Footer -> {
                (holder as FooterViewHolder).bind(item, onExerciseClick)
            }
        }
    }

    override fun getItemCount() = items.size

    class CategoryViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val categoryName: TextView = view.findViewById(R.id.categoryName)
        private val expandIcon: TextView = view.findViewById(R.id.expandIcon)

        fun bind(category: WorkoutExerciseSelectionDialog.DisplayItem.Category, onClick: (String) -> Unit) {
            categoryName.text = category.name
            expandIcon.text = if (category.isExpanded) "▾" else "▸"

            itemView.setOnClickListener {
                onClick(category.name)
            }
        }
    }

    class ExerciseViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val exerciseName: TextView = view.findViewById(R.id.exerciseName)

        fun bind(exercise: WorkoutExerciseSelectionDialog.DisplayItem.Exercise, onClick: (String) -> Unit) {
            exerciseName.text = exercise.name

            itemView.setOnClickListener {
                onClick(exercise.name)
            }
        }
    }

    class FooterViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val footerText: TextView = view.findViewById(R.id.footerText)

        fun bind(footer: WorkoutExerciseSelectionDialog.DisplayItem.Footer, onClick: (String) -> Unit) {
            footerText.text = footer.text

            itemView.setOnClickListener {
                onClick(footer.text)
            }
        }
    }
}