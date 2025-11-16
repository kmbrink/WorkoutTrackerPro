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

            // Sort: Active first, then by sortOrder
            val sortedList = ArrayList<BodyPart>()
            sortedList.addAll(bodyParts)
            java.util.Collections.sort(sortedList) { bp1, bp2 ->
                // First sort by isActive (true first)
                val activeCompare = bp2.isActive.compareTo(bp1.isActive)
                if (activeCompare != 0) {
                    activeCompare
                } else {
                    // Then by sortOrder
                    bp1.sortOrder.compareTo(bp2.sortOrder)
                }
            }

            // Build display list with headers
            val displayList = mutableListOf<BodyPartDisplayItem>()

            // Add instructions
            displayList.add(BodyPartDisplayItem.Instructions)

            // Add active section
            val activeItems = sortedList.filter { it.isActive }
            if (activeItems.isNotEmpty()) {
                displayList.add(BodyPartDisplayItem.SectionHeader("ACTIVE"))
                activeItems.forEach { displayList.add(BodyPartDisplayItem.BodyPartItem(it)) }
            }

            // Add hidden section
            val hiddenItems = sortedList.filter { !it.isActive }
            if (hiddenItems.isNotEmpty()) {
                displayList.add(BodyPartDisplayItem.SectionHeader("HIDDEN"))
                hiddenItems.forEach { displayList.add(BodyPartDisplayItem.BodyPartItem(it)) }
            }

            withContext(Dispatchers.Main) {
                adapter = BodyPartsAdapter(
                    items = displayList,
                    onLongClick = { bodyPart ->
                        showEditBodyPartDialog(bodyPart)
                    },
                    onToggle = { bodyPart ->
                        toggleBodyPart(bodyPart)
                    }
                )
                findViewById<RecyclerView>(R.id.bodyPartsRecyclerView).adapter = adapter
            }
        }
    }

    // Sealed class for different item types
    sealed class BodyPartDisplayItem {
        object Instructions : BodyPartDisplayItem()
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

        // Only show Save button for custom body parts
        if (bodyPart.isCustom) {
            builder.setPositiveButton("Save") { _, _ ->
                val newName = nameInput.text.toString().trim()
                if (newName.isNotEmpty() && newName != bodyPart.name) {
                    renameBodyPart(bodyPart, newName)
                } else if (newName.isEmpty()) {
                    Toast.makeText(this, "Name cannot be empty", Toast.LENGTH_SHORT).show()
                }
            }
            builder.setNeutralButton("Delete") { _, _ ->
                deleteBodyPart(bodyPart)
            }
        }

        builder.show()
    }

    private fun renameBodyPart(bodyPart: BodyPart, newName: String) {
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

            // Update body part name
            val updated = bodyPart.copy(name = newName)
            db.workoutDao().updateBodyPart(updated)

            // Update all exercise_names that reference this body part
            val allExerciseNames = db.workoutDao().getAllExerciseNamesSync()
            var updatedCount = 0

            allExerciseNames.forEach { exerciseName ->
                val bodyParts = exerciseName.defaultBodyParts
                    .split(",")
                    .map { it.trim() }
                    .toMutableList()

                if (bodyParts.contains(bodyPart.name)) {
                    val index = bodyParts.indexOf(bodyPart.name)
                    bodyParts[index] = newName
                    val updatedBodyParts = bodyParts.joinToString(", ")
                    val updatedExerciseName = exerciseName.copy(defaultBodyParts = updatedBodyParts)
                    db.workoutDao().updateExerciseName(updatedExerciseName)
                    updatedCount++
                }
            }

            withContext(Dispatchers.Main) {
                Toast.makeText(
                    this@ManageBodyPartsActivity,
                    "Renamed to '$newName'. $updatedCount exercises updated.",
                    Toast.LENGTH_SHORT
                ).show()
                loadBodyParts()
            }
        }
    }

    private fun showMergeBodyPartPicker(sourceBodyPart: BodyPart) {
        lifecycleScope.launch(Dispatchers.IO) {
            // Get current checkbox states from the adapter
            val currentActiveStates = adapter.getCurrentActiveStates()

            // Get all body parts except the source, filtered by CURRENT checkbox state
            val targetBodyParts = adapter.items
                .filterIsInstance<BodyPartDisplayItem.BodyPartItem>()
                .map { it.bodyPart }
                .filter { it.id != sourceBodyPart.id }
                .filter { currentActiveStates[it.id] == true }  // Use current checkbox state
                .sortedBy { it.name }

            if (targetBodyParts.isEmpty()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@ManageBodyPartsActivity,
                        "No active body parts available to merge into",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                return@launch
            }

            withContext(Dispatchers.Main) {
                val bodyPartNames = targetBodyParts.map { it.name }.toTypedArray()
                AlertDialog.Builder(this@ManageBodyPartsActivity)
                    .setTitle("Select Target Body Part")
                    .setItems(bodyPartNames) { _, which ->
                        val targetBodyPart = targetBodyParts[which]
                        confirmMerge(sourceBodyPart, targetBodyPart)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
    }

    private fun confirmMerge(source: BodyPart, target: BodyPart) {
        AlertDialog.Builder(this)
            .setTitle("Merge Body Parts?")
            .setMessage(
                "Merge '${source.name}' into '${target.name}'?\n\n" +
                        "This will update all exercises.\n\n" +
                        if (source.isCustom) {
                            "• '${source.name}' will be deleted"
                        } else {
                            "• '${source.name}' will be hidden"
                        }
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
        val items: List<BodyPartDisplayItem>,
        private val onLongClick: (BodyPart) -> Unit,
        private val onToggle: (BodyPart) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        // Track current checkbox states (id -> isActive)
        private val currentActiveStates = mutableMapOf<Long, Boolean>()

        init {
            // Initialize with current database state
            items.filterIsInstance<BodyPartDisplayItem.BodyPartItem>().forEach {
                currentActiveStates[it.bodyPart.id] = it.bodyPart.isActive
            }
        }

        // Expose current states for merge picker
        fun getCurrentActiveStates(): Map<Long, Boolean> = currentActiveStates.toMap()

        companion object {
            const val VIEW_TYPE_INSTRUCTIONS = 0
            const val VIEW_TYPE_SECTION_HEADER = 1
            const val VIEW_TYPE_BODY_PART = 2
        }

        override fun getItemViewType(position: Int): Int {
            return when (items[position]) {
                is BodyPartDisplayItem.Instructions -> VIEW_TYPE_INSTRUCTIONS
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
            when (val item = items[position]) {
                is BodyPartDisplayItem.Instructions -> {
                    // No binding needed
                }
                is BodyPartDisplayItem.SectionHeader -> {
                    (holder as SectionHeaderViewHolder).bind(item.title)
                }
                is BodyPartDisplayItem.BodyPartItem -> {
                    (holder as BodyPartViewHolder).bind(item.bodyPart)
                }
            }
        }

        override fun getItemCount() = items.size

        // ViewHolder for instructions
        class InstructionsViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)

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