package com.kb76.workouttrackerpro

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
            SettingsSection("Data"),
            SettingsItem("📤 Export Data", "Backup your workouts", true, null),
            SettingsItem("📥 Import Data", "Restore from backup", true, null),
            SettingsItem("🗑️ Clear All Data", "Reset the app", true, null),

            SettingsSection("About"),
            SettingsItem("ℹ️ About This App", "Learn about LiftLogger", true, null),
            SettingsItem("📧 Contact", "liftloggerapp@gmail.com", true, null)
        )

        recyclerView.adapter = SettingsAdapter(settings) { item ->
            when {
                item.title == "📤 Export Data" -> launchExport()
                item.title == "📥 Import Data" -> launchImport()
                item.title == "🗑️ Clear All Data" -> confirmClearAllData()
                item.title == "📧 Contact" -> openEmailApp()
                item.isEnabled && item.targetActivity != null -> startActivity(Intent(this, item.targetActivity))
                !item.isEnabled -> Toast.makeText(this, "Coming Soon! 🔜", Toast.LENGTH_SHORT).show()
            }
        }
        recyclerView.layoutManager = LinearLayoutManager(this)
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }

    private fun showAboutDialog() {
        val aboutText = """
🏋️ What This App Is

A minimalist workout tracker focused on fast logging and basic analytics. Built for lifters who want to track their progress without the bloat.

💪 What We Do:

• Simple, fast entry - Get in, log your sets, get out
• Smart analytics - Track volume, PRs, and trends that matter
• Easily edit exercises - Add or modify exercises and body parts lists in settings
• Customize workouts - Modify individual lift details (e.g., body parts tracked) within a workout
• Your data stays yours - Local database, no cloud sync required

⏱️ What We Don't Do (On Purpose)

• No built-in timers - Use your phone's timer/watch. One less thing draining your battery
• No social features - This is about YOUR progress, not likes and followers
• No workout templates - You know your routine. Log what you actually did
• No coaching - We're not here to tell you how to lift

💬 About

I built this to track my home gym workouts. The default exercise list is intentionally limited to my most common lifts, but I've tried to make it easy for you to tailor exercises and muscle groups to whatever level of detail works for you. I hope you like it.

Open to feedback and suggestions for improvements if I make an updated version.
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("About LiftLogger")
            .setMessage(aboutText)
            .setPositiveButton("Got it") { dialog, _ -> dialog.dismiss() }
            .show()
    }

    private fun openEmailApp() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "message/rfc822"
            putExtra(Intent.EXTRA_EMAIL, arrayOf("liftloggerapp@gmail.com"))
            putExtra(Intent.EXTRA_SUBJECT, "LiftLogger Feedback")
        }

        try {
            startActivity(Intent.createChooser(intent, "Send email via..."))
        } catch (e: Exception) {
            Toast.makeText(this, "No email app found", Toast.LENGTH_SHORT).show()
        }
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

    /**
     * Confirm before clearing all data
     */
    private fun confirmClearAllData() {
        AlertDialog.Builder(this)
            .setTitle("⚠️ Clear All Data")
            .setMessage("This will permanently delete ALL your workouts, exercises, and settings.\n\nThis CANNOT be undone!\n\nMake sure you've exported your data first if you want to keep it.")
            .setPositiveButton("Delete Everything") { _, _ ->
                clearAllData()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /**
     * Clear all data from the database
     */
    private fun clearAllData() {
        val db = WorkoutDatabase.getDatabase(this, lifecycleScope)
        lifecycleScope.launch {
            // Run on IO dispatcher
            withContext(Dispatchers.IO) {
                db.clearAllTables()
            }

            // Show toast on main thread
            Toast.makeText(this@SettingsActivity, "All data cleared. Restarting app...", Toast.LENGTH_SHORT).show()

            // Restart the app
            val intent = packageManager.getLaunchIntentForPackage(packageName)
            intent?.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            finishAffinity()
        }
    }

    /**
     * Launch export/import activity for data export
     */
    private fun launchExport() {
        val intent = Intent(this, ExportImportActivity::class.java)
        intent.putExtra("action", ExportImportActivity.ACTION_EXPORT)
        startActivity(intent)
    }

    /**
     * Launch export/import activity for data import
     */
    private fun launchImport() {
        val intent = Intent(this, ExportImportActivity::class.java)
        intent.putExtra("action", ExportImportActivity.ACTION_IMPORT)
        startActivity(intent)
    }

    /**
     * Or launch the activity without a specific action (shows both buttons)
     */
    private fun launchBackupRestore() {
        val intent = Intent(this, ExportImportActivity::class.java)
        startActivity(intent)
    }

// Example button click handlers:
// exportButton.setOnClickListener { launchExport() }
// importButton.setOnClickListener { launchImport() }
// backupButton.setOnClickListener { launchBackupRestore() }

}