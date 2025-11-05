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
            onToggle = { bodyPart -> toggleBodyPart(bodyPart) },
            onDelete = { bodyPart -> showDeleteDialog(bodyPart) }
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
            val bodyParts = withContext(Dispatchers.IO) {
                db.workoutDao().getAllBodyParts()
            }
            adapter.updateBodyParts(bodyParts)
        }
    }

    private fun showAddBodyPartDialog() {
        val dialogView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 40, 50, 40)
        }

        val nameLabel = TextView(this).apply {
            text = "Body Part Name:"
            textSize = 14f
            setTextColor(0xFF666666.toInt())
        }
        dialogView.addView(nameLabel)

        val nameInput = EditText(this).apply {
            hint = "e.g., Upper Chest, Lower Back"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        dialogView.addView(nameInput)

        AlertDialog.Builder(this)
            .setTitle("Add Body Part")
            .setView(dialogView)
            .setPositiveButton("Add") { _, _ ->
                val newName = nameInput.text.toString().trim()
                if (newName.isNotEmpty()) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        // Get max sort order and add 1
                        val maxSortOrder = db.workoutDao().getMaxBodyPartSortOrder() ?: 0

                        db.workoutDao().insertBodyPart(
                            BodyPart(
                                name = newName,
                                isActive = true,
                                sortOrder = maxSortOrder + 1,
                                isCustom = true
                            )
                        )

                        withContext(Dispatchers.Main) {
                            loadBodyParts()
                            Toast.makeText(
                                this@ManageBodyPartsActivity,
                                "Added $newName",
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
                "Cannot delete default body parts",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Delete Body Part")
            .setMessage("Delete ${bodyPart.name}?\n\nThis won't affect your workout history.")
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

    inner class BodyPartsAdapter(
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
            holder.bind(bodyParts[position])
        }

        override fun getItemCount() = bodyParts.size

        inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val checkbox: CheckBox = itemView.findViewById(R.id.bodyPartCheckbox)
            private val nameText: TextView = itemView.findViewById(R.id.bodyPartName)
            private val customBadge: TextView = itemView.findViewById(R.id.customBadge)
            private val deleteButton: ImageButton = itemView.findViewById(R.id.bodyPartDelete)

            fun bind(bodyPart: BodyPart) {
                nameText.text = bodyPart.name

                // CRITICAL: Remove listener before setting checked state to prevent triggering on recycled views
                checkbox.setOnCheckedChangeListener(null)
                checkbox.isChecked = bodyPart.isActive

                // Show custom badge for custom body parts
                customBadge.visibility = if (bodyPart.isCustom) View.VISIBLE else View.GONE

                // Only show delete button for custom body parts
                deleteButton.visibility = if (bodyPart.isCustom) View.VISIBLE else View.INVISIBLE

                // Toggle active state - set listener AFTER setting checked state
                checkbox.setOnCheckedChangeListener { _, _ ->
                    onToggle(bodyPart)
                }

                // Delete custom body part
                deleteButton.setOnClickListener {
                    if (bodyPart.isCustom) {
                        onDelete(bodyPart)
                    }
                }

                // Grey out inactive body parts
                val alpha = if (bodyPart.isActive) 1.0f else 0.5f
                nameText.alpha = alpha
                customBadge.alpha = alpha
            }
        }
    }
}