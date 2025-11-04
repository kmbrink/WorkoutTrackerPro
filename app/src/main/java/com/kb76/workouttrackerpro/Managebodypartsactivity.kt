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

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)
        supportActionBar?.title = "Manage Body Parts"

        db = WorkoutDatabase.getDatabase(this, lifecycleScope)

        val recyclerView = findViewById<RecyclerView>(R.id.bodyPartsRecyclerView)
        adapter = BodyPartsAdapter(
            onToggle = { bodyPart: BodyPart -> toggleBodyPart(bodyPart) },
            onDelete = { bodyPart: BodyPart -> showDeleteDialog(bodyPart) }
        )
        recyclerView.adapter = adapter
        recyclerView.layoutManager = LinearLayoutManager(this)

        val fabAdd = findViewById<ExtendedFloatingActionButton>(R.id.fabAddBodyPart)
        fabAdd.setOnClickListener {
            showAddBodyPartDialog()
        }

        loadBodyParts()
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }

    private fun loadBodyParts() {
        lifecycleScope.launch {
            val bodyParts: List<BodyPart> = withContext(Dispatchers.IO) {
                db.workoutDao().getAllBodyParts()
            }

            // Auto-seed if empty
            if (bodyParts.isEmpty()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@ManageBodyPartsActivity,
                        "Body parts list empty. Seeding defaults...",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                withContext(Dispatchers.IO) {
                    seedDefaultBodyParts()
                }
                // Reload after seeding
                val newBodyParts = withContext(Dispatchers.IO) {
                    db.workoutDao().getAllBodyParts()
                }
                adapter.updateBodyParts(newBodyParts)
            } else {
                adapter.updateBodyParts(bodyParts)
            }
        }
    }

    private suspend fun seedDefaultBodyParts() {
        val defaults = listOf(
            "Chest", "Back", "Front Delts", "Side Delts", "Rear Delts",
            "Biceps", "Triceps", "Forearms",
            "Quads", "Hamstrings", "Glutes", "Calves",
            "Abs", "Obliques"
        )
        defaults.forEachIndexed { index, name ->
            db.workoutDao().insertBodyPart(
                BodyPart(
                    name = name,
                    isActive = true,
                    sortOrder = index,
                    isCustom = false
                )
            )
        }
    }

    private fun showAddBodyPartDialog() {
        val input = EditText(this).apply {
            hint = "Body part name"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setPadding(40, 40, 40, 40)
        }

        AlertDialog.Builder(this)
            .setTitle("Add Body Part")
            .setView(input)
            .setPositiveButton("Add") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        // Get max sort order
                        val maxSort = db.workoutDao().getMaxBodyPartSortOrder() ?: 0
                        db.workoutDao().insertBodyPart(
                            BodyPart(
                                name = name,
                                isActive = true,
                                sortOrder = maxSort + 1,
                                isCustom = true
                            )
                        )
                        withContext(Dispatchers.Main) {
                            loadBodyParts()
                            Toast.makeText(
                                this@ManageBodyPartsActivity,
                                "Added $name",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun toggleBodyPart(bodyPart: BodyPart) {
        lifecycleScope.launch(Dispatchers.IO) {
            db.workoutDao().updateBodyPart(
                bodyPart.copy(isActive = !bodyPart.isActive)
            )
            withContext(Dispatchers.Main) {
                loadBodyParts()
            }
        }
    }

    private fun showDeleteDialog(bodyPart: BodyPart) {
        if (!bodyPart.isCustom) {
            Toast.makeText(
                this,
                "Cannot delete default body parts. You can hide them instead.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Delete Body Part")
            .setMessage("Delete ${bodyPart.name}?")
            .setPositiveButton("Delete") { _, _ ->
                lifecycleScope.launch(Dispatchers.IO) {
                    db.workoutDao().deleteBodyPart(bodyPart)
                    withContext(Dispatchers.Main) {
                        loadBodyParts()
                        Toast.makeText(
                            this@ManageBodyPartsActivity,
                            "Deleted ${bodyPart.name}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    class BodyPartsAdapter(
        private val onToggle: (BodyPart) -> Unit,
        private val onDelete: (BodyPart) -> Unit
    ) : RecyclerView.Adapter<BodyPartsAdapter.ViewHolder>() {

        private var bodyParts = listOf<BodyPart>()

        fun updateBodyParts(newBodyParts: List<BodyPart>) {
            bodyParts = newBodyParts
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_body_part, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(bodyParts[position], onToggle, onDelete)
        }

        override fun getItemCount() = bodyParts.size

        class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val nameText: TextView = itemView.findViewById(R.id.bodyPartName)
            private val checkbox: CheckBox = itemView.findViewById(R.id.bodyPartCheckbox)
            private val deleteButton: ImageButton = itemView.findViewById(R.id.bodyPartDelete)
            private val customBadge: TextView = itemView.findViewById(R.id.customBadge)

            fun bind(
                bodyPart: BodyPart,
                onToggle: (BodyPart) -> Unit,
                onDelete: (BodyPart) -> Unit
            ) {
                nameText.text = bodyPart.name

                // CRITICAL FIX: Clear listener before updating state
                checkbox.setOnCheckedChangeListener(null)
                checkbox.isChecked = bodyPart.isActive

                // Set listener to toggle - simplified, no conditional check
                checkbox.setOnCheckedChangeListener { _, _ ->
                    onToggle(bodyPart)
                }

                // Show "CUSTOM" badge for user-added body parts
                if (bodyPart.isCustom) {
                    customBadge.visibility = View.VISIBLE
                } else {
                    customBadge.visibility = View.GONE
                }

                // Can only delete custom body parts
                deleteButton.isEnabled = bodyPart.isCustom
                deleteButton.alpha = if (bodyPart.isCustom) 1.0f else 0.3f

                deleteButton.setOnClickListener {
                    if (bodyPart.isCustom) {
                        onDelete(bodyPart)
                    }
                }
            }
        }
    }
}