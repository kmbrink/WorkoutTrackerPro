package com.kb76.workouttrackerpro

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.io.File

class ExportImportActivity : AppCompatActivity() {

    private lateinit var db: WorkoutDatabase
    private lateinit var progressBar: ProgressBar
    private lateinit var statusText: TextView

    // File picker for import
    private val importFilePicker = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { importFromUri(it) }
    }

    companion object {
        const val ACTION_EXPORT = "export"
        const val ACTION_IMPORT = "import"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_export_import)

        db = WorkoutDatabase.getDatabase(this, lifecycleScope)

        progressBar = findViewById(R.id.progressBar)
        statusText = findViewById(R.id.statusText)
        val exportButton = findViewById<Button>(R.id.exportButton)
        val importButton = findViewById<Button>(R.id.importButton)

        exportButton.setOnClickListener { startExport() }
        importButton.setOnClickListener { startImport() }

        // Handle direct action if launched with intent
        val action = intent.getStringExtra("action")
        if (action != null) {
            // Hide the UI when launched with direct action
            exportButton.visibility = Button.GONE
            importButton.visibility = Button.GONE
            findViewById<TextView>(R.id.titleText)?.visibility = TextView.GONE

            when (action) {
                ACTION_EXPORT -> startExport()
                ACTION_IMPORT -> startImport()
            }
        }
    }

    /**
     * Start export process
     */
    private fun startExport() {
        lifecycleScope.launch {
            try {
                progressBar.visibility = ProgressBar.VISIBLE
                statusText.text = "Exporting data..."

                // Get export summary first
                val exporter = DatabaseExporter(this@ExportImportActivity, db)
                val summary = exporter.getExportSummary()

                // Show confirmation
                val message = buildString {
                    append("Export ${summary.workoutCount} workouts")
                    append("\n${summary.exerciseCount} exercises")
                    append("\n${summary.exerciseNameCount} exercise names")
                    append("\n${summary.bodyPartCount} body parts")
                    append("\n\nThis will create a backup file you can save or share.")
                }

                AlertDialog.Builder(this@ExportImportActivity)
                    .setTitle("Export Data")
                    .setMessage(message)
                    .setPositiveButton("Export") { _, _ ->
                        performExport()
                    }
                    .setNegativeButton("Cancel") { _, _ ->
                        progressBar.visibility = ProgressBar.GONE
                        statusText.text = ""
                        // Close activity if launched with direct action
                        if (intent.getStringExtra("action") != null) {
                            finish()
                        }
                    }
                    .show()

            } catch (e: Exception) {
                progressBar.visibility = ProgressBar.GONE
                statusText.text = ""
                Toast.makeText(this@ExportImportActivity, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    /**
     * Perform the actual export
     */
    private fun performExport() {
        lifecycleScope.launch {
            try {
                progressBar.visibility = ProgressBar.VISIBLE
                statusText.text = "Creating backup file..."

                val exporter = DatabaseExporter(this@ExportImportActivity, db)
                val file = exporter.exportToJson()

                // Share the file using FileProvider
                val uri = FileProvider.getUriForFile(
                    this@ExportImportActivity,
                    "${packageName}.fileprovider",
                    file
                )

                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TITLE, file.name) // Preserve the timestamped filename
                    putExtra(Intent.EXTRA_SUBJECT, "LiftLogger Backup")
                    putExtra(Intent.EXTRA_TEXT, "LiftLogger workout data backup")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                progressBar.visibility = ProgressBar.GONE
                statusText.text = "Export complete!"

                // Launch share sheet
                startActivity(Intent.createChooser(shareIntent, "Save backup file"))

                // If launched with direct action, close this activity after sharing
                if (intent.getStringExtra("action") != null) {
                    finish()
                }

            } catch (e: Exception) {
                progressBar.visibility = ProgressBar.GONE
                statusText.text = ""
                Toast.makeText(
                    this@ExportImportActivity,
                    "Export failed: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    /**
     * Start import process
     */
    private fun startImport() {
        // Show warning before opening file picker
        AlertDialog.Builder(this)
            .setTitle("⚠️ Import Data")
            .setMessage(
                "This will REPLACE ALL existing data with data from the backup file.\n\n" +
                        "Your current workouts, exercises, and settings will be deleted.\n\n" +
                        "Make sure you have exported your current data first!"
            )
            .setPositiveButton("Continue") { _, _ ->
                // Launch file picker
                importFilePicker.launch("application/json")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /**
     * Import from selected URI
     */
    private fun importFromUri(uri: Uri) {
        lifecycleScope.launch {
            try {
                progressBar.visibility = ProgressBar.VISIBLE
                statusText.text = "Reading backup file..."

                // Open input stream and validate
                val inputStream = contentResolver.openInputStream(uri)
                    ?: throw Exception("Cannot open file")

                val importer = DatabaseImporter(this@ExportImportActivity, db)
                val validation = importer.validateBackupFile(inputStream)
                inputStream.close()

                when (validation) {
                    is ValidationResult.Valid -> {
                        // Show preview and confirm
                        showImportConfirmation(uri, validation)
                    }
                    is ValidationResult.Invalid -> {
                        progressBar.visibility = ProgressBar.GONE
                        statusText.text = ""
                        Toast.makeText(
                            this@ExportImportActivity,
                            validation.message,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }

            } catch (e: Exception) {
                progressBar.visibility = ProgressBar.GONE
                statusText.text = ""
                Toast.makeText(
                    this@ExportImportActivity,
                    "Failed to read file: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    /**
     * Show confirmation with backup preview
     */
    private fun showImportConfirmation(uri: Uri, validation: ValidationResult.Valid) {
        val message = buildString {
            append("Backup from: ${validation.exportDate}")
            append("\n\nContains:")
            append("\n• ${validation.workoutCount} workouts")
            append("\n• ${validation.exerciseCount} exercises")
            append("\n\nThis will replace all your current data!")
        }

        AlertDialog.Builder(this)
            .setTitle("Confirm Import")
            .setMessage(message)
            .setPositiveButton("Import") { _, _ ->
                performImport(uri)
            }
            .setNegativeButton("Cancel") { _, _ ->
                progressBar.visibility = ProgressBar.GONE
                statusText.text = ""
            }
            .show()
    }

    /**
     * Perform the actual import
     */
    private fun performImport(uri: Uri) {
        lifecycleScope.launch {
            try {
                progressBar.visibility = ProgressBar.VISIBLE
                statusText.text = "Importing data..."

                val inputStream = contentResolver.openInputStream(uri)
                    ?: throw Exception("Cannot open file")

                val importer = DatabaseImporter(this@ExportImportActivity, db)
                val result = importer.importFromJson(inputStream)
                inputStream.close()

                when (result) {
                    is ImportResult.Success -> {
                        progressBar.visibility = ProgressBar.GONE

                        val message = buildString {
                            append("Import successful!")
                            append("\n\nRestored:")
                            append("\n• ${result.workoutCount} workouts")
                            append("\n• ${result.exerciseCount} exercises")
                            append("\n• ${result.exerciseNameCount} exercise names")
                            append("\n• ${result.bodyPartCount} body parts")
                            append("\n\nApp will restart to reload data.")
                        }

                        AlertDialog.Builder(this@ExportImportActivity)
                            .setTitle("Import Complete")
                            .setMessage(message)
                            .setCancelable(false)
                            .setPositiveButton("Restart") { _, _ ->
                                // Restart app
                                val intent = packageManager.getLaunchIntentForPackage(packageName)
                                intent?.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                startActivity(intent)
                                finishAffinity()
                            }
                            .show()
                    }
                    is ImportResult.Error -> {
                        progressBar.visibility = ProgressBar.GONE
                        statusText.text = ""
                        Toast.makeText(
                            this@ExportImportActivity,
                            result.message,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }

            } catch (e: Exception) {
                progressBar.visibility = ProgressBar.GONE
                statusText.text = ""
                Toast.makeText(
                    this@ExportImportActivity,
                    "Import failed: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}