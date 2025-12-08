package com.kb76.workouttrackerpro

import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ManageBodyPartsActivity : AppCompatActivity() {

    private lateinit var db: WorkoutDatabase
    private lateinit var adapter: BodyPartsAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_manage_body_parts)

        // Initialize database
        db = WorkoutDatabase.getDatabase(this, lifecycleScope)

        // Setup toolbar
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            title = "Manage Body Parts"
        }

        // Setup RecyclerView
        val recyclerView = findViewById<RecyclerView>(R.id.bodyPartsRecyclerView)
        recyclerView.layoutManager = LinearLayoutManager(this)

        // Setup FAB
        val fab = findViewById<ExtendedFloatingActionButton>(R.id.addBodyPartFab)
        fab.setOnClickListener {
            showAddBodyPartDialog()
        }

        // Load body parts
        loadBodyParts()
    }

    private fun loadBodyParts() {
        lifecycleScope.launch(Dispatchers.IO) {
            val bodyParts = db.workoutDao().getAllBodyParts()

            // Group by category
            val categoryMap = bodyParts.groupBy { it.category }

            // Build display list with categories
            val displayList = mutableListOf<BodyPartDisplayItem>()

            // Add instructions
            displayList.add(BodyPartDisplayItem.Instructions)

            // Get ordered categories
            val orderedCategories = categoryMap.keys.sortedWith(CategoryOrderHelper.categoryComparator)

            // Add each category
            orderedCategories.forEach { category ->
                val partsInCategory = categoryMap[category] ?: emptyList()

                // Sort within category: active first, then by sortOrder
                val sortedParts = partsInCategory.sortedWith(compareBy<BodyPart> { !it.isActive }.thenBy { it.sortOrder })

                val activeCount = sortedParts.count { it.isActive }
                val hiddenCount = sortedParts.count { !it.isActive }

                // Add category header
                displayList.add(
                    BodyPartDisplayItem.CategoryHeader(
                        category = category,
                        activeCount = activeCount,
                        hiddenCount = hiddenCount,
                        isExpanded = false
                    )
                )
            }

            withContext(Dispatchers.Main) {
                adapter = BodyPartsAdapter(
                    items = displayList,
                    allBodyParts = categoryMap,
                    onLongClick = { bodyPart ->
                        showEditBodyPartDialog(bodyPart)
                    },
                    onToggle = { bodyPart ->
                        toggleBodyPart(bodyPart)
                    },
                    onCategoryClick = { position ->
                        // Toggle expand/collapse
                        adapter.toggleCategory(position)
                    }
                )
                findViewById<RecyclerView>(R.id.bodyPartsRecyclerView).adapter = adapter
            }
        }
    }

    // Sealed class for different item types
    sealed class BodyPartDisplayItem {
        object Instructions : BodyPartDisplayItem()
        data class CategoryHeader(
            val category: String,
            val activeCount: Int,
            val hiddenCount: Int,
            var isExpanded: Boolean = false
        ) : BodyPartDisplayItem()
        data class SectionHeader(val title: String) : BodyPartDisplayItem()
        data class BodyPartItem(val bodyPart: BodyPart) : BodyPartDisplayItem()
    }

    private fun showAddBodyPartDialog() {
        val input = EditText(this).apply {
            hint = "Body part name"
            inputType = InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }

        AlertDialog.Builder(this)
            .setTitle("Add Body Part")
            .setView(input)
            .setPositiveButton("Add") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    addBodyPart(name)
                } else {
                    Toast.makeText(this, "Please enter a name", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun addBodyPart(name: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            // Check if body part already exists with smart comparison
            val existing = db.workoutDao().getAllBodyParts().find {
                it.name.normalize() == name.normalize()
            }

            if (existing != null) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@ManageBodyPartsActivity,
                        "Body part '${existing.name}' already exists",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                return@launch
            }

            // Get max sort order
            val maxSortOrder = db.workoutDao().getMaxBodyPartSortOrder() ?: -1

            // Insert new body part
            val bodyPart = BodyPart(
                name = name,
                isActive = true,
                sortOrder = maxSortOrder + 1,
                isCustom = true
            )

            db.workoutDao().insertBodyPart(bodyPart)

            withContext(Dispatchers.Main) {
                Toast.makeText(this@ManageBodyPartsActivity, "Added '$name'", Toast.LENGTH_SHORT).show()
                loadBodyParts()
            }
        }
    }

    private fun toggleBodyPart(bodyPart: BodyPart) {
        lifecycleScope.launch(Dispatchers.IO) {
            val updated = bodyPart.copy(isActive = !bodyPart.isActive)
            db.workoutDao().updateBodyPart(updated)
            // Don't reload - let user check/uncheck multiple without list jumping around
        }
    }

    // Helper function to normalize strings for comparison
    private fun String.normalize(): String {
        return this.trim()
            .replace("\\s+".toRegex(), " ")  // Multiple spaces → single space
            .lowercase()
    }

    private fun showEditBodyPartDialog(bodyPart: BodyPart) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_edit_body_part, null)
        val nameInput = dialogView.findViewById<EditText>(R.id.bodyPartNameInput)
        val mergeButton = dialogView.findViewById<Button>(R.id.mergeButton)

        // Pre-fill name
        nameInput.setText(bodyPart.name)

        // Disable editing for default body parts
        if (!bodyPart.isCustom) {
            nameInput.isEnabled = false
            nameInput.alpha = 0.5f
        }

        // Setup merge button
        mergeButton.setOnClickListener {
            showMergeBodyPartPicker(bodyPart)
        }

        val builder = AlertDialog.Builder(this)
            .setTitle("Edit Body Part")
            .setView(dialogView)
            .setNegativeButton("Cancel", null)

        // Add save/delete buttons for custom body parts
        if (bodyPart.isCustom) {
            builder.setPositiveButton("Save") { _, _ ->
                val newName = nameInput.text.toString().trim()
                if (newName.isNotEmpty() && newName != bodyPart.name) {
                    updateBodyPartName(bodyPart, newName)
                }
            }
            builder.setNeutralButton("Delete") { _, _ ->
                deleteBodyPart(bodyPart)
            }
        }

        builder.show()
    }

    private fun updateBodyPartName(bodyPart: BodyPart, newName: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            // Check if new name already exists
            val existing = db.workoutDao().getAllBodyParts().find {
                it.name.normalize() == newName.normalize() && it.id != bodyPart.id
            }

            if (existing != null) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@ManageBodyPartsActivity,
                        "Body part '${existing.name}' already exists",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                return@launch
            }

            // Update all exercise_names that reference this body part
            val allExerciseNames = db.workoutDao().getAllExerciseNamesSync()
            allExerciseNames.forEach { exerciseName ->
                val bodyParts = exerciseName.defaultBodyParts
                    .split(",")
                    .map { it.trim() }
                    .toMutableList()

                if (bodyParts.contains(bodyPart.name)) {
                    val index = bodyParts.indexOf(bodyPart.name)
                    bodyParts[index] = newName
                    val updatedBodyParts = bodyParts.joinToString(", ")
                    val updated = exerciseName.copy(defaultBodyParts = updatedBodyParts)
                    db.workoutDao().updateExerciseName(updated)
                }
            }

            // Update the body part
            val updated = bodyPart.copy(name = newName)
            db.workoutDao().updateBodyPart(updated)

            withContext(Dispatchers.Main) {
                Toast.makeText(
                    this@ManageBodyPartsActivity,
                    "Renamed to '$newName'",
                    Toast.LENGTH_SHORT
                ).show()
                loadBodyParts()
            }
        }
    }

    private fun showMergeBodyPartPicker(source: BodyPart) {
        lifecycleScope.launch(Dispatchers.IO) {
            // Get current states from adapter
            val currentStates = adapter.getCurrentActiveStates()

            // Get all body parts, filtering out the source
            val allBodyParts = db.workoutDao().getAllBodyParts()
                .filter { it.id != source.id }
                .filter { currentStates[it.id] == true }  // Only show active
                .sortedBy { it.sortOrder }

            if (allBodyParts.isEmpty()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@ManageBodyPartsActivity,
                        "No other active body parts available",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                return@launch
            }

            val names = allBodyParts.map { it.name }.toTypedArray()

            withContext(Dispatchers.Main) {
                AlertDialog.Builder(this@ManageBodyPartsActivity)
                    .setTitle("Merge '${source.name}' into...")
                    .setItems(names) { _, which ->
                        val target = allBodyParts[which]
                        confirmMerge(source, target)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
    }

    private fun confirmMerge(source: BodyPart, target: BodyPart) {
        AlertDialog.Builder(this)
            .setTitle("Confirm Merge")
            .setMessage(
                "Merge '${source.name}' into '${target.name}'?\n\n" +
                        "This will:\n" +
                        "• Update all exercises using '${source.name}' to use '${target.name}'\n" +
                        if (source.isCustom) "• Delete '${source.name}'" else "• Hide '${source.name}'"
            )
            .setPositiveButton("Merge") { _, _ ->
                mergeBodyParts(source, target)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun mergeBodyParts(source: BodyPart, target: BodyPart) {
        lifecycleScope.launch(Dispatchers.IO) {
            // Update all exercise_names that reference source
            val allExerciseNames = db.workoutDao().getAllExerciseNamesSync()
            var updatedCount = 0

            allExerciseNames.forEach { exerciseName ->
                val bodyParts = exerciseName.defaultBodyParts
                    .split(",")
                    .map { it.trim() }
                    .toMutableList()

                if (bodyParts.contains(source.name)) {
                    // Replace source with target
                    val index = bodyParts.indexOf(source.name)
                    bodyParts[index] = target.name

                    // Remove duplicates and rejoin
                    val updatedBodyParts = bodyParts.distinct().joinToString(", ")
                    val updated = exerciseName.copy(defaultBodyParts = updatedBodyParts)
                    db.workoutDao().updateExerciseName(updated)
                    updatedCount++
                }
            }

            // Handle source body part based on type
            if (source.isCustom) {
                // Delete custom body parts
                db.workoutDao().deleteBodyPart(source)
            } else {
                // Hide default body parts
                val hidden = source.copy(isActive = false)
                db.workoutDao().updateBodyPart(hidden)
            }

            withContext(Dispatchers.Main) {
                Toast.makeText(
                    this@ManageBodyPartsActivity,
                    "Merged into '${target.name}'. $updatedCount exercises updated.",
                    Toast.LENGTH_LONG
                ).show()
                loadBodyParts()
            }
        }
    }

    private fun deleteBodyPart(bodyPart: BodyPart) {
        if (!bodyPart.isCustom) {
            Toast.makeText(this, "Cannot delete default body parts", Toast.LENGTH_SHORT).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Delete Body Part")
            .setMessage("Delete '${bodyPart.name}'?\n\nThis will not affect existing workout data.")
            .setPositiveButton("Delete") { _, _ ->
                lifecycleScope.launch(Dispatchers.IO) {
                    db.workoutDao().deleteBodyPart(bodyPart)
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            this@ManageBodyPartsActivity,
                            "'${bodyPart.name}' deleted",
                            Toast.LENGTH_SHORT
                        ).show()
                        loadBodyParts()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }

    // RecyclerView Adapter
    class BodyPartsAdapter(
        private var items: List<BodyPartDisplayItem>,
        private val allBodyParts: Map<String, List<BodyPart>>,
        private val onLongClick: (BodyPart) -> Unit,
        private val onToggle: (BodyPart) -> Unit,
        private val onCategoryClick: (Int) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        // Track current checkbox states (id -> isActive)
        private val currentActiveStates = mutableMapOf<Long, Boolean>()

        // Mutable list for expand/collapse
        private val displayItems = items.toMutableList()

        // Track which categories are expanded
        private val expandedCategories = mutableSetOf<String>()

        init {
            // Initialize with current database state
            allBodyParts.values.flatten().forEach {
                currentActiveStates[it.id] = it.isActive
            }
        }

        // Expose current states for merge picker
        fun getCurrentActiveStates(): Map<Long, Boolean> = currentActiveStates.toMap()

        fun toggleCategory(position: Int) {
            val item = displayItems[position] as? BodyPartDisplayItem.CategoryHeader ?: return

            val category = item.category
            val isExpanded = expandedCategories.contains(category)

            if (isExpanded) {
                // Collapse - remove body part items and section headers
                expandedCategories.remove(category)

                // Find all items to remove (everything between this category and the next category/end)
                val itemsToRemove = mutableListOf<Int>()
                var i = position + 1
                while (i < displayItems.size) {
                    val currentItem = displayItems[i]
                    when (currentItem) {
                        is BodyPartDisplayItem.CategoryHeader -> break  // Stop at next category
                        is BodyPartDisplayItem.Instructions -> break    // Stop at instructions
                        else -> {
                            itemsToRemove.add(i)
                            i++
                        }
                    }
                }

                // Remove in reverse order to maintain indices
                for (idx in itemsToRemove.reversed()) {
                    displayItems.removeAt(idx)
                }

                notifyItemChanged(position)
                if (itemsToRemove.isNotEmpty()) {
                    notifyItemRangeRemoved(position + 1, itemsToRemove.size)
                }
            } else {
                // Expand - add body part items with section headers
                expandedCategories.add(category)
                val partsInCategory = allBodyParts[category] ?: emptyList()
                val sortedParts = partsInCategory.sortedWith(compareBy<BodyPart> { !it.isActive }.thenBy { it.sortOrder })

                val activeParts = sortedParts.filter { it.isActive }
                val hiddenParts = sortedParts.filter { !it.isActive }

                val newItems = mutableListOf<BodyPartDisplayItem>()

                // Add active section
                if (activeParts.isNotEmpty()) {
                    newItems.add(BodyPartDisplayItem.SectionHeader("ACTIVE"))
                    activeParts.forEach { newItems.add(BodyPartDisplayItem.BodyPartItem(it)) }
                }

                // Add hidden section
                if (hiddenParts.isNotEmpty()) {
                    newItems.add(BodyPartDisplayItem.SectionHeader("HIDDEN"))
                    hiddenParts.forEach { newItems.add(BodyPartDisplayItem.BodyPartItem(it)) }
                }

                displayItems.addAll(position + 1, newItems)
                notifyItemChanged(position)
                if (newItems.isNotEmpty()) {
                    notifyItemRangeInserted(position + 1, newItems.size)
                }
            }
        }

        companion object {
            const val VIEW_TYPE_INSTRUCTIONS = 0
            const val VIEW_TYPE_CATEGORY_HEADER = 1
            const val VIEW_TYPE_SECTION_HEADER = 2
            const val VIEW_TYPE_BODY_PART = 3
        }

        override fun getItemViewType(position: Int): Int {
            return when (displayItems[position]) {
                is BodyPartDisplayItem.Instructions -> VIEW_TYPE_INSTRUCTIONS
                is BodyPartDisplayItem.CategoryHeader -> VIEW_TYPE_CATEGORY_HEADER
                is BodyPartDisplayItem.SectionHeader -> VIEW_TYPE_SECTION_HEADER
                is BodyPartDisplayItem.BodyPartItem -> VIEW_TYPE_BODY_PART
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            return when (viewType) {
                VIEW_TYPE_INSTRUCTIONS -> {
                    val view = LayoutInflater.from(parent.context)
                        .inflate(R.layout.item_body_part_instructions, parent, false)
                    InstructionsViewHolder(view)
                }
                VIEW_TYPE_CATEGORY_HEADER -> {
                    val view = LayoutInflater.from(parent.context)
                        .inflate(R.layout.item_body_part_category_header, parent, false)
                    CategoryHeaderViewHolder(view)
                }
                VIEW_TYPE_SECTION_HEADER -> {
                    val view = LayoutInflater.from(parent.context)
                        .inflate(R.layout.item_body_part_section_header, parent, false)
                    SectionHeaderViewHolder(view)
                }
                else -> {
                    val view = LayoutInflater.from(parent.context)
                        .inflate(R.layout.item_body_part, parent, false)
                    BodyPartViewHolder(view)
                }
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val item = displayItems[position]) {
                is BodyPartDisplayItem.Instructions -> {
                    // No binding needed
                }
                is BodyPartDisplayItem.CategoryHeader -> {
                    (holder as CategoryHeaderViewHolder).bind(item, position)
                }
                is BodyPartDisplayItem.SectionHeader -> {
                    (holder as SectionHeaderViewHolder).bind(item.title)
                }
                is BodyPartDisplayItem.BodyPartItem -> {
                    (holder as BodyPartViewHolder).bind(item.bodyPart)
                }
            }
        }

        override fun getItemCount() = displayItems.size

        // ViewHolder for instructions
        class InstructionsViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)

        // ViewHolder for category headers
        inner class CategoryHeaderViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val categoryName: TextView = itemView.findViewById(R.id.categoryName)
            private val categoryCount: TextView = itemView.findViewById(R.id.categoryCount)
            private val expandIcon: ImageView = itemView.findViewById(R.id.expandIcon)

            fun bind(item: BodyPartDisplayItem.CategoryHeader, position: Int) {
                categoryName.text = item.category

                val totalCount = item.activeCount + item.hiddenCount
                categoryCount.text = "$totalCount (${item.activeCount} active, ${item.hiddenCount} hidden)"

                // Check the expandedCategories set, not item.isExpanded
                val isExpanded = expandedCategories.contains(item.category)
                expandIcon.rotation = if (isExpanded) 180f else 0f

                itemView.setOnClickListener {
                    // Use bindingAdapterPosition to get current position after list changes
                    val currentPosition = bindingAdapterPosition
                    if (currentPosition != RecyclerView.NO_POSITION) {
                        onCategoryClick(currentPosition)
                    }
                }
            }
        }

        // ViewHolder for section headers
        class SectionHeaderViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val titleText: TextView = itemView.findViewById(R.id.sectionTitle)

            fun bind(title: String) {
                titleText.text = title
            }
        }

        // ViewHolder for body parts
        inner class BodyPartViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val checkbox: CheckBox = itemView.findViewById(R.id.bodyPartCheckbox)
            private val nameText: TextView = itemView.findViewById(R.id.bodyPartName)
            private val customBadge: TextView = itemView.findViewById(R.id.customBadge)

            fun bind(bodyPart: BodyPart) {
                nameText.text = bodyPart.name

                // Use tracked state, not bodyPart.isActive
                val currentState = currentActiveStates[bodyPart.id] ?: bodyPart.isActive
                checkbox.isChecked = currentState

                // Show custom badge for custom body parts
                customBadge.visibility = if (bodyPart.isCustom) View.VISIBLE else View.GONE

                // Toggle active state
                checkbox.setOnCheckedChangeListener { _, isChecked ->
                    // Update tracked state immediately
                    currentActiveStates[bodyPart.id] = isChecked

                    // Update database in background
                    onToggle(bodyPart)

                    // Update UI alpha immediately
                    val alpha = if (isChecked) 1.0f else 0.5f
                    nameText.alpha = alpha
                    customBadge.alpha = alpha
                }

                // Long-press to edit
                itemView.setOnLongClickListener {
                    onLongClick(bodyPart)
                    true
                }

                // Grey out inactive body parts based on current checkbox state
                val alpha = if (currentState) 1.0f else 0.5f
                nameText.alpha = alpha
                customBadge.alpha = alpha
            }
        }
    }
}