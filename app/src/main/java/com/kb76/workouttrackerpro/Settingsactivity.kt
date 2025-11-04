package com.kb76.workouttrackerpro

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)
        supportActionBar?.title = "Settings"

        val recyclerView = findViewById<RecyclerView>(R.id.settingsRecyclerView)

        val settings = listOf(
            // WORKING FEATURES
            SettingsSection("Workout Management"),
            SettingsItem("🏋️ Manage Exercises", "Edit your exercise library", true, ManageExercisesActivity::class.java),
            SettingsItem("💪 Manage Body Parts", "Customize body parts tracking", true, ManageBodyPartsActivity::class.java),

            // PLACEHOLDER FEATURES - Coming Soon
            SettingsSection("Display"),
            SettingsItem("🎨 Theme", "Light, Dark, or System", false, null),
            SettingsItem("📏 Units", "Pounds or Kilograms", false, null),

            SettingsSection("Data"),
            SettingsItem("📤 Export Data", "Backup your workouts", false, null),
            SettingsItem("📥 Import Data", "Restore from backup", false, null),
            SettingsItem("🗑️ Clear All Data", "Reset the app", false, null),

            SettingsSection("About"),
            SettingsItem("ℹ️ App Version", "1.0.0", false, null),
            SettingsItem("📧 Contact Support", "Get help", false, null)
        )

        recyclerView.adapter = SettingsAdapter(settings) { item ->
            if (item.isEnabled && item.targetActivity != null) {
                startActivity(Intent(this, item.targetActivity))
            } else if (!item.isEnabled) {
                Toast.makeText(this, "Coming Soon! 🔜", Toast.LENGTH_SHORT).show()
            }
        }
        recyclerView.layoutManager = LinearLayoutManager(this)
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }

    // Data classes for settings items
    sealed class SettingsItemType

    data class SettingsSection(
        val title: String
    ) : SettingsItemType()

    data class SettingsItem(
        val title: String,
        val subtitle: String,
        val isEnabled: Boolean,
        val targetActivity: Class<*>?
    ) : SettingsItemType()

    // Adapter for settings list
    class SettingsAdapter(
        private val items: List<SettingsItemType>,
        private val onClick: (SettingsItem) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        companion object {
            const val TYPE_SECTION = 0
            const val TYPE_ITEM = 1
        }

        override fun getItemViewType(position: Int): Int {
            return when (items[position]) {
                is SettingsSection -> TYPE_SECTION
                is SettingsItem -> TYPE_ITEM
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return when (viewType) {
                TYPE_SECTION -> {
                    val view = inflater.inflate(R.layout.item_settings_section, parent, false)
                    SectionViewHolder(view)
                }
                else -> {
                    val view = inflater.inflate(R.layout.item_settings_item, parent, false)
                    ItemViewHolder(view)
                }
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val item = items[position]) {
                is SettingsSection -> (holder as SectionViewHolder).bind(item)
                is SettingsItem -> (holder as ItemViewHolder).bind(item, onClick)
            }
        }

        override fun getItemCount() = items.size

        class SectionViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val titleText: TextView = itemView.findViewById(R.id.sectionTitle)

            fun bind(section: SettingsSection) {
                titleText.text = section.title
            }
        }

        class ItemViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val titleText: TextView = itemView.findViewById(R.id.itemTitle)
            private val subtitleText: TextView = itemView.findViewById(R.id.itemSubtitle)
            private val comingSoonBadge: TextView = itemView.findViewById(R.id.comingSoonBadge)

            fun bind(item: SettingsItem, onClick: (SettingsItem) -> Unit) {
                titleText.text = item.title
                subtitleText.text = item.subtitle

                // Show "Coming Soon" badge for disabled items
                if (item.isEnabled) {
                    comingSoonBadge.visibility = View.GONE
                    itemView.alpha = 1.0f
                } else {
                    comingSoonBadge.visibility = View.VISIBLE
                    itemView.alpha = 0.5f
                }

                itemView.setOnClickListener {
                    onClick(item)
                }
            }
        }
    }
}