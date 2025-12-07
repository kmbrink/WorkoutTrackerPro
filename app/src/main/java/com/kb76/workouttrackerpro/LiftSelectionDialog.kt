package com.kb76.workouttrackerpro

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class LiftSelectionDialog(
    context: Context,
    private val allLifts: List<LiftInfo>,
    private val selectedLiftNames: Set<String>,
    private val onSelectionChanged: (Set<String>) -> Unit
) : Dialog(context) {

    private val selectedNames = selectedLiftNames.toMutableSet()
    private val expandedCategories = mutableSetOf<String>()
    private lateinit var adapter: LiftSelectionAdapter

    data class LiftInfo(
        val name: String,
        val category: String
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.dialog_lift_selection)

        setTitle("Choose Lifts Shown")

        val recyclerView = findViewById<RecyclerView>(R.id.liftsRecyclerView)
        recyclerView.layoutManager = LinearLayoutManager(context)

        adapter = LiftSelectionAdapter(
            items = buildDisplayItems(),
            onCategoryClick = { category ->
                if (expandedCategories.contains(category)) {
                    expandedCategories.remove(category)
                } else {
                    expandedCategories.add(category)
                }
                adapter.updateItems(buildDisplayItems())
            },
            onLiftToggle = { liftName ->
                if (selectedNames.contains(liftName)) {
                    selectedNames.remove(liftName)
                } else {
                    selectedNames.add(liftName)
                }
                adapter.updateItems(buildDisplayItems())
            }
        )

        recyclerView.adapter = adapter

        findViewById<TextView>(R.id.btnCancel).setOnClickListener { dismiss() }
        findViewById<TextView>(R.id.btnOk).setOnClickListener {
            onSelectionChanged(selectedNames)
            dismiss()
        }

        findViewById<TextView>(R.id.infoIcon).setOnClickListener {
            showInfoDialog()
        }
    }

    private fun buildDisplayItems(): List<DisplayItem> {
        val items = mutableListOf<DisplayItem>()

        // Define custom category order (Core and Other at bottom)
        val categoryOrder = mapOf(
            "Chest" to 1,
            "Back" to 2,
            "Legs" to 3,
            "Shoulders" to 4,
            "Arms" to 5,
            "Core" to 6,
            "Other" to 7
        )

        // Group lifts by category and sort by custom order
        val liftsByCategory = allLifts
            .groupBy { it.category }
            .toSortedMap(compareBy { categoryOrder[it] ?: 99 })

        liftsByCategory.forEach { (category, lifts) ->
            items.add(DisplayItem.Category(
                name = category,
                isExpanded = expandedCategories.contains(category)
            ))

            if (expandedCategories.contains(category)) {
                lifts.sortedBy { it.name }.forEach { lift ->
                    items.add(DisplayItem.Lift(
                        name = lift.name,
                        isSelected = selectedNames.contains(lift.name)
                    ))
                }
            }
        }

        return items
    }

    private fun showInfoDialog() {
        androidx.appcompat.app.AlertDialog.Builder(context)
            .setTitle("About Trends and PRs")
            .setMessage("Choose which lifts appear in Trends and PRs.\n\n" +
                    "Any lift (including new lifts) can be added to the Trends list by checking it in Edit Lifts Shown.\n\n" +
                    "You can always view progress for any lift from a workout using History → View Progress for that lift within a workout.")
            .setPositiveButton("Got it") { dialog, _ -> dialog.dismiss() }
            .show()
    }

    sealed class DisplayItem {
        data class Category(
            val name: String,
            val isExpanded: Boolean
        ) : DisplayItem()

        data class Lift(
            val name: String,
            val isSelected: Boolean
        ) : DisplayItem()
    }
}

class LiftSelectionAdapter(
    private var items: List<LiftSelectionDialog.DisplayItem>,
    private val onCategoryClick: (String) -> Unit,
    private val onLiftToggle: (String) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_CATEGORY = 0
        private const val TYPE_LIFT = 1
    }

    fun updateItems(newItems: List<LiftSelectionDialog.DisplayItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int {
        return when (items[position]) {
            is LiftSelectionDialog.DisplayItem.Category -> TYPE_CATEGORY
            is LiftSelectionDialog.DisplayItem.Lift -> TYPE_LIFT
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            TYPE_CATEGORY -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_lift_category, parent, false)
                CategoryViewHolder(view)
            }
            else -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_lift_checkbox, parent, false)
                LiftViewHolder(view)
            }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is LiftSelectionDialog.DisplayItem.Category -> {
                (holder as CategoryViewHolder).bind(item, onCategoryClick)
            }
            is LiftSelectionDialog.DisplayItem.Lift -> {
                (holder as LiftViewHolder).bind(item, onLiftToggle)
            }
        }
    }

    override fun getItemCount() = items.size

    class CategoryViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val categoryName: TextView = view.findViewById(R.id.categoryName)
        private val expandIcon: TextView = view.findViewById(R.id.expandIcon)

        fun bind(category: LiftSelectionDialog.DisplayItem.Category, onClick: (String) -> Unit) {
            categoryName.text = category.name
            expandIcon.text = if (category.isExpanded) "▾" else "▸"

            itemView.setOnClickListener {
                onClick(category.name)
            }
        }
    }

    class LiftViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val checkbox: CheckBox = view.findViewById(R.id.liftCheckbox)

        fun bind(lift: LiftSelectionDialog.DisplayItem.Lift, onToggle: (String) -> Unit) {
            checkbox.text = lift.name
            checkbox.isChecked = lift.isSelected

            // Prevent double-toggle by handling click on the whole item
            itemView.setOnClickListener {
                onToggle(lift.name)
            }

            checkbox.setOnClickListener {
                onToggle(lift.name)
            }
        }
    }
}