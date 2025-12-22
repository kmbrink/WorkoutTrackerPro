package com.kb76.workouttrackerpro

import android.os.Bundle
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.util.*
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.view.View
import android.content.Intent
import android.widget.Toast
import java.text.SimpleDateFormat
import android.graphics.Color
import androidx.appcompat.app.AlertDialog
import androidx.cardview.widget.CardView

class AnalyticsActivity : AppCompatActivity() {

    private lateinit var db: WorkoutDatabase
    private var currentTimePeriod = 0
    private var trendsTimePeriod = 0
    private var trendsMinReps = 1

    // Auto-navigate to specific exercise if passed from intent
    private var autoOpenExerciseName: String? = null

    // Body parts/category view state
    private var showByCategory = false  // false = body parts, true = categories
    private var isStatsExpanded = false  // false = show top 5, true = show all

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_analytics)

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        db = WorkoutDatabase.getDatabase(this, lifecycleScope)

        // Check if we should auto-navigate to a specific exercise
        autoOpenExerciseName = intent.getStringExtra("EXERCISE_NAME")

        // Fix categories on first run, then load all data
        lifecycleScope.launch {
            fixCategoriesIfNeeded()
            // Now load ALL data after fix completes
            withContext(Dispatchers.Main) {
                loadTimeline()
                loadBodyPartStats()
                loadQuickStats()
                loadTrendsAndPRs()
            }
        }

        val timePeriodSpinner = findViewById<Spinner>(R.id.timePeriodSpinner)
        val periods = arrayOf("Last 7 Days", "Last 30 Days", "Last 90 Days", "Last 6 Months", "All Time")
        val spinnerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, periods)
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        timePeriodSpinner.adapter = spinnerAdapter
        timePeriodSpinner.setSelection(1)  // Default to "Last 30 Days"

        timePeriodSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                currentTimePeriod = position
                loadBodyPartStats()
                loadQuickStats()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val trendsTimePeriodSpinner = findViewById<Spinner>(R.id.trendsTimePeriodSpinner)
        val trendsPeriods = arrayOf("Last 30 Days", "Last 90 Days", "Last 6 Months", "All Time")
        val trendsSpinnerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, trendsPeriods)
        trendsSpinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        trendsTimePeriodSpinner.adapter = trendsSpinnerAdapter

        trendsTimePeriodSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                trendsTimePeriod = position
                loadTrendsAndPRs()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // Toggle buttons for body parts vs categories
        val bodyPartsButton = findViewById<TextView>(R.id.bodyPartsButton)
        val categoriesButton = findViewById<TextView>(R.id.categoriesButton)
        val statsTitle = findViewById<TextView>(R.id.statsTitle)

        bodyPartsButton.setOnClickListener {
            if (showByCategory) {
                showByCategory = false
                isStatsExpanded = false  // Reset expansion when switching
                updateToggleButtonStyles()
                statsTitle.text = "💪 Sets Per Body Part"
                // Force reload when switching views
                lifecycleScope.launch {
                    loadBodyPartStats()
                }
            }
        }

        categoriesButton.setOnClickListener {
            if (!showByCategory) {
                showByCategory = true
                isStatsExpanded = false  // Reset expansion when switching
                updateToggleButtonStyles()
                statsTitle.text = "📂 Sets Per Category"
                // Force reload when switching views
                lifecycleScope.launch {
                    loadBodyPartStats()
                }
            }
        }

        // Setup volume info icon
        val volumeInfoIcon = findViewById<TextView>(R.id.volumeInfoIcon)
        volumeInfoIcon.setOnClickListener {
            showVolumeExplanation()
        }

        // Setup Edit Lifts Shown button
        val editLiftsButton = findViewById<TextView>(R.id.editLiftsButton)
        android.util.Log.d("AnalyticsActivity", "editLiftsButton found: ${editLiftsButton != null}")

        if (editLiftsButton == null) {
            Toast.makeText(this, "ERROR: editLiftsButton not found in layout!", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, "Edit Lifts button initialized", Toast.LENGTH_SHORT).show()
        }

        editLiftsButton?.setOnClickListener {
            android.util.Log.d("AnalyticsActivity", "Edit Lifts button clicked!")
            Toast.makeText(this, "Button clicked!", Toast.LENGTH_SHORT).show()
            try {
                showLiftSelectionDialog()
            } catch (e: Exception) {
                android.util.Log.e("AnalyticsActivity", "Error showing dialog", e)
                Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }

        val editLiftsInfoIcon = findViewById<TextView>(R.id.editLiftsInfoIcon)
        android.util.Log.d("AnalyticsActivity", "editLiftsInfoIcon found: ${editLiftsInfoIcon != null}")
        editLiftsInfoIcon?.setOnClickListener {
            android.util.Log.d("AnalyticsActivity", "Info icon clicked!")
            Toast.makeText(this, "Info icon clicked!", Toast.LENGTH_SHORT).show()
            try {
                showLiftSelectionInfo()
            } catch (e: Exception) {
                android.util.Log.e("AnalyticsActivity", "Error showing info", e)
                Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }

        // Data loading happens in onCreate after fixCategoriesIfNeeded() completes
    }

    private suspend fun fixCategoriesIfNeeded() {
        try {
            val prefs = getSharedPreferences("LiftLoggerPrefs", MODE_PRIVATE)
            val hasFixedCategories = prefs.getBoolean("categories_fixed_v1", false)
            val hasPopulatedExercises = prefs.getBoolean("exercises_populated_v1", false)

            // STEP 1: Populate missing exercise_names from workout history
            if (!hasPopulatedExercises) {
                withContext(Dispatchers.IO) {
                    populateExerciseNamesFromWorkouts()
                }
                prefs.edit().putBoolean("exercises_populated_v1", true).apply()
                android.util.Log.d("CategoryFix", "Populated exercise_names from workout history")
            }

            // STEP 2: Fix wrong category names (Biceps → Arms, etc.)
            if (!hasFixedCategories) {
                withContext(Dispatchers.IO) {
                    db.workoutDao().fixArmsCategoryNames()
                    db.workoutDao().fixLegsCategoryNames()
                    db.workoutDao().fixShouldersCategoryNames()
                    db.workoutDao().fixCoreCategoryNames()
                    db.workoutDao().fixBackCategoryNames()
                }
                prefs.edit().putBoolean("categories_fixed_v1", true).apply()
                android.util.Log.d("CategoryFix", "Fixed category names")
            }
        } catch (e: Exception) {
            e.printStackTrace()
            android.util.Log.e("CategoryFix", "Error: ${e.message}", e)
        }
    }

    private suspend fun populateExerciseNamesFromWorkouts() {
        // Get all unique exercise names from actual workouts
        val allExercises = db.workoutDao().getAllExercisesFromWorkouts()

        android.util.Log.d("CategoryFix", "Found ${allExercises.size} unique exercises in workouts")

        for (exercise in allExercises) {
            val exerciseName = exercise.exerciseName
            val bodyParts = exercise.bodyParts

            // Check if already exists in exercise_names
            val existing = db.workoutDao().getExerciseNameByName(exerciseName)
            if (existing != null) {
                continue // Already exists, skip
            }

            // Determine category from primary body part (first in list)
            val primaryBodyPart = bodyParts.split(",").firstOrNull()?.trim() ?: ""
            val category = mapBodyPartToCategory(primaryBodyPart)

            // Generate abbreviation (first 3 letters of first word, uppercase)
            val abbreviation = exerciseName.split(" ").firstOrNull()?.take(3)?.uppercase() ?: "EX"

            // Create new ExerciseName entry with all required fields
            val newExerciseName = ExerciseName(
                fullName = exerciseName,
                abbreviation = abbreviation,
                defaultBodyParts = bodyParts,
                category = category,
                isBodyweightExercise = false
            )

            db.workoutDao().insertExerciseName(newExerciseName)
            android.util.Log.d("CategoryFix", "Created: $exerciseName → $category (from $primaryBodyPart)")
        }
    }

    private fun mapBodyPartToCategory(bodyPart: String): String {
        return when (bodyPart.lowercase()) {
            "chest" -> "Chest"
            "back", "lats", "traps" -> "Back"
            "biceps", "triceps", "forearms" -> "Arms"
            "front delts", "side delts", "rear delts", "delts" -> "Shoulders"
            "quads", "hamstrings", "glutes", "calves" -> "Legs"
            "abs", "obliques" -> "Core"
            else -> "Other"
        }
    }

    private fun updateToggleButtonStyles() {
        val bodyPartsButton = findViewById<TextView>(R.id.bodyPartsButton)
        val categoriesButton = findViewById<TextView>(R.id.categoriesButton)

        if (showByCategory) {
            // Categories selected
            bodyPartsButton.setBackgroundColor(0xFFE0E0E0.toInt())
            bodyPartsButton.setTextColor(0xFF666666.toInt())
            bodyPartsButton.setTypeface(null, android.graphics.Typeface.NORMAL)

            categoriesButton.setBackgroundColor(0xFF2196F3.toInt())
            categoriesButton.setTextColor(0xFFFFFFFF.toInt())
            categoriesButton.setTypeface(null, android.graphics.Typeface.BOLD)
        } else {
            // Body parts selected
            bodyPartsButton.setBackgroundColor(0xFF2196F3.toInt())
            bodyPartsButton.setTextColor(0xFFFFFFFF.toInt())
            bodyPartsButton.setTypeface(null, android.graphics.Typeface.BOLD)

            categoriesButton.setBackgroundColor(0xFFE0E0E0.toInt())
            categoriesButton.setTextColor(0xFF666666.toInt())
            categoriesButton.setTypeface(null, android.graphics.Typeface.NORMAL)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }

    private fun loadTimeline() {
        lifecycleScope.launch {
            try {
                // Today's date (end of range)
                val todayCalendar = Calendar.getInstance()
                todayCalendar.set(Calendar.HOUR_OF_DAY, 23)
                todayCalendar.set(Calendar.MINUTE, 59)
                todayCalendar.set(Calendar.SECOND, 59)
                todayCalendar.set(Calendar.MILLISECOND, 999)
                val endDate = todayCalendar.timeInMillis

                // 30 days ago (start of range)
                val startCalendar = Calendar.getInstance()
                startCalendar.add(Calendar.DAY_OF_YEAR, -29) // -29 because today is day 1 of 30
                startCalendar.set(Calendar.HOUR_OF_DAY, 0)
                startCalendar.set(Calendar.MINUTE, 0)
                startCalendar.set(Calendar.SECOND, 0)
                startCalendar.set(Calendar.MILLISECOND, 0)
                val startDate = startCalendar.timeInMillis

                // Find the Sunday on or before the start date for grid alignment
                val gridStartCalendar = Calendar.getInstance()
                gridStartCalendar.timeInMillis = startDate
                val dayOfWeek = gridStartCalendar.get(Calendar.DAY_OF_WEEK)
                val daysToSubtract = (dayOfWeek - Calendar.SUNDAY + 7) % 7
                gridStartCalendar.add(Calendar.DAY_OF_YEAR, -daysToSubtract)
                gridStartCalendar.set(Calendar.HOUR_OF_DAY, 0)
                gridStartCalendar.set(Calendar.MINUTE, 0)
                gridStartCalendar.set(Calendar.SECOND, 0)
                gridStartCalendar.set(Calendar.MILLISECOND, 0)
                val gridStartDate = gridStartCalendar.timeInMillis

                val workouts = withContext(Dispatchers.IO) {
                    db.workoutDao().getWorkoutsInRange(startDate, endDate)
                }

                val workoutsByDate = mutableMapOf<String, MutableList<Pair<Long, String>>>()
                workouts.forEach { workout ->
                    try {
                        val workoutCalendar = Calendar.getInstance()
                        workoutCalendar.timeInMillis = workout.date
                        // Normalize to start of day for consistent matching
                        workoutCalendar.set(Calendar.HOUR_OF_DAY, 0)
                        workoutCalendar.set(Calendar.MINUTE, 0)
                        workoutCalendar.set(Calendar.SECOND, 0)
                        workoutCalendar.set(Calendar.MILLISECOND, 0)
                        val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(workoutCalendar.timeInMillis))

                        val exercises = withContext(Dispatchers.IO) {
                            db.workoutDao().getExercisesForWorkout(workout.id)
                        }

                        val workoutType = determineWorkoutType(exercises)
                        workoutsByDate.getOrPut(dateKey) { mutableListOf() }.add(Pair(workout.id, workoutType))
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }

                val combinedWorkoutMap = workoutsByDate.mapValues { (_, workoutList) ->
                    val hasUpper = workoutList.any { it.second == "💪" }
                    val hasLower = workoutList.any { it.second == "🦵" }
                    val hasFullBody = workoutList.any { it.second == "🔥" }

                    val emoji = when {
                        hasFullBody || (hasUpper && hasLower) -> "🔥"
                        hasUpper -> "💪"
                        hasLower -> "🦵"
                        else -> ""
                    }

                    Pair(workoutList.size, emoji) // Return count and emoji
                }

                // Create map of workout IDs for click handling
                val workoutIdsByDate = workoutsByDate.mapValues { (_, workoutList) ->
                    workoutList.map { it.first } // Extract just the workout IDs
                }

                buildTimelineGrid(gridStartDate, startDate, endDate, combinedWorkoutMap, workoutIdsByDate)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun buildTimelineGrid(gridStartDate: Long, rangeStartDate: Long, rangeEndDate: Long, workoutMap: Map<String, Pair<Int, String>>, workoutIdsByDate: Map<String, List<Long>>) {
        val timelineGrid = findViewById<LinearLayout>(R.id.timelineGrid)
        timelineGrid.removeAllViews()

        val calendar = Calendar.getInstance()
        calendar.timeInMillis = gridStartDate

        val today = Calendar.getInstance()
        today.set(Calendar.HOUR_OF_DAY, 0)
        today.set(Calendar.MINUTE, 0)
        today.set(Calendar.SECOND, 0)
        today.set(Calendar.MILLISECOND, 0)
        val todayDate = today.timeInMillis

        // Find the Saturday of the week containing today (to know when to stop)
        val endOfWeek = Calendar.getInstance()
        endOfWeek.timeInMillis = todayDate
        val daysUntilSaturday = (Calendar.SATURDAY - endOfWeek.get(Calendar.DAY_OF_WEEK) + 7) % 7
        endOfWeek.add(Calendar.DAY_OF_YEAR, daysUntilSaturday)
        val gridEndDate = endOfWeek.timeInMillis

        var currentRow: LinearLayout? = null

        while (calendar.timeInMillis <= gridEndDate) {
            // Get day of week (Sunday = 1, Monday = 2, ..., Saturday = 7)
            val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)

            // Start a new row on Sunday (or first iteration)
            if (dayOfWeek == Calendar.SUNDAY) {
                currentRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                }
                timelineGrid.addView(currentRow)
            }

            val dayView = LayoutInflater.from(this)
                .inflate(R.layout.item_timeline_day, currentRow, false) as TextView

            // Normalize calendar date for consistent matching
            val normalizedCalendar = calendar.clone() as Calendar
            normalizedCalendar.set(Calendar.HOUR_OF_DAY, 0)
            normalizedCalendar.set(Calendar.MINUTE, 0)
            normalizedCalendar.set(Calendar.SECOND, 0)
            normalizedCalendar.set(Calendar.MILLISECOND, 0)
            val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(normalizedCalendar.timeInMillis))

            val isInRange = calendar.timeInMillis >= rangeStartDate && calendar.timeInMillis <= todayDate
            val isFuture = calendar.timeInMillis > todayDate
            val workoutData = workoutMap[dateKey]
            val workoutCount = workoutData?.first ?: 0
            val workoutEmoji = workoutData?.second ?: ""

            if (isFuture) {
                // Future day - show blank
                dayView.text = ""
                dayView.setBackgroundColor(0x00000000)
            } else if (isInRange) {
                // Day within the 30-day range
                val dayOfMonth = calendar.get(Calendar.DAY_OF_MONTH)
                if (workoutCount > 0) {
                    dayView.text = "$dayOfMonth\n$workoutEmoji"

                    // Add click listener to navigate to workout(s)
                    dayView.setOnClickListener {
                        val workoutIds = workoutIdsByDate[dateKey]
                        if (workoutIds != null && workoutIds.isNotEmpty()) {
                            if (workoutIds.size == 1) {
                                // Single workout - navigate directly
                                val intent = Intent(this, WorkoutDetailActivity::class.java)
                                intent.putExtra("WORKOUT_ID", workoutIds[0])
                                intent.putExtra("WORKOUT_DATE", normalizedCalendar.timeInMillis)
                                startActivity(intent)
                            } else {
                                // Multiple workouts - show selection dialog
                                showWorkoutSelectionDialog(workoutIds, normalizedCalendar.timeInMillis)
                            }
                        }
                    }
                } else {
                    dayView.text = dayOfMonth.toString()
                    dayView.setTextColor(0xFFCCCCCC.toInt())
                }
            } else {
                dayView.text = ""
                dayView.setBackgroundColor(0x00000000)
            }

            currentRow?.addView(dayView)
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }
    }

    private fun determineWorkoutType(exercises: List<Exercise>): String {
        val bodyParts = exercises.flatMap { it.bodyParts.split(",").map { part -> part.trim().lowercase() } }
        val upperParts = listOf("chest", "back", "shoulders", "biceps", "triceps")
        val lowerParts = listOf("quads", "hamstrings", "glutes", "calves")

        val hasUpper = bodyParts.any { it in upperParts }
        val hasLower = bodyParts.any { it in lowerParts }

        return when {
            hasUpper && hasLower -> "🔥"
            hasUpper -> "💪"
            hasLower -> "🦵"
            else -> "💪"
        }
    }

    private fun loadBodyPartStats() {
        lifecycleScope.launch {
            try {
                val calendar = Calendar.getInstance()
                val endDate = calendar.timeInMillis

                when (currentTimePeriod) {
                    0 -> calendar.add(Calendar.DAY_OF_YEAR, -7)     // Last 7 Days
                    1 -> calendar.add(Calendar.DAY_OF_YEAR, -30)    // Last 30 Days
                    2 -> calendar.add(Calendar.DAY_OF_YEAR, -90)    // Last 90 Days
                    3 -> calendar.add(Calendar.MONTH, -6)           // Last 6 Months
                    4 -> calendar.timeInMillis = 0                  // All Time
                }
                val startDate = calendar.timeInMillis

                val displayStats = if (showByCategory) {
                    // Show category stats
                    val stats = withContext(Dispatchers.IO) {
                        db.workoutDao().getCategoryStats(startDate, endDate)
                    }

                    // Convert to common format
                    stats.map {
                        DisplayStat(it.category ?: "Other", it.setCount)
                    }
                } else {
                    // Show body part stats - filter to only active body parts
                    val activeBodyParts = withContext(Dispatchers.IO) {
                        db.workoutDao().getActiveBodyPartNames()
                    }
                    val stats = withContext(Dispatchers.IO) {
                        db.workoutDao().getBodyPartStats(startDate, endDate)
                    }

                    // Convert to common format and filter to only active body parts
                    stats
                        .filter { activeBodyParts.contains(it.bodyPart) }
                        .map { DisplayStat(it.bodyPart, it.setCount) }
                }

                // Ensure we're on main thread for UI update
                withContext(Dispatchers.Main) {
                    displayStats(displayStats)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    // Common display stat for both body parts and categories
    data class DisplayStat(val name: String, val setCount: Int)

    private fun displayBodyPartStats(stats: List<WorkoutDao.BodyPartStat>) {
        // Legacy function - redirect to new displayStats
        val displayStats = stats.map { DisplayStat(it.bodyPart, it.setCount) }
        displayStats(displayStats)
    }

    private fun displayStats(stats: List<DisplayStat>) {
        val container = findViewById<LinearLayout>(R.id.bodyPartStatsContainer)
        container.removeAllViews()

        if (stats.isEmpty()) {
            val emptyText = TextView(this).apply {
                text = "No workout data for this period"
                textSize = 14f
                setTextColor(0xFF999999.toInt())
            }
            container.addView(emptyText)
            return
        }

        val maxSets = stats.maxOf { it.setCount }

        // Determine how many to show
        val itemsToShow = if (isStatsExpanded || stats.size <= 5) {
            stats
        } else {
            stats.take(5)
        }

        itemsToShow.forEach { stat ->
            val statView = LayoutInflater.from(this)
                .inflate(R.layout.item_body_part_stat, container, false)

            val bodyPartName = statView.findViewById<TextView>(R.id.bodyPartName)
            val setCountText = statView.findViewById<TextView>(R.id.setCount)
            val progressBar = statView.findViewById<android.widget.ProgressBar>(R.id.progressBar)

            bodyPartName.text = stat.name
            setCountText.text = "${stat.setCount} sets"

            val progress = (stat.setCount.toFloat() / maxSets * 100).toInt()
            progressBar.progress = progress

            container.addView(statView)
        }

        // Add expand/collapse button if there are more than 5 items
        if (stats.size > 5) {
            val expandButton = TextView(this).apply {
                text = if (isStatsExpanded) {
                    "Show Less ▲"
                } else {
                    "Show All (${stats.size}) ▼"
                }
                textSize = 14f
                setTextColor(0xFF2196F3.toInt())
                setPadding(16, 24, 16, 16)
                gravity = android.view.Gravity.CENTER
                setOnClickListener {
                    isStatsExpanded = !isStatsExpanded
                    displayStats(stats)  // Refresh display
                }
            }
            container.addView(expandButton)
        }
    }

    private fun loadQuickStats() {
        lifecycleScope.launch {
            try {
                val calendar = Calendar.getInstance()
                val endDate = calendar.timeInMillis

                // Use currentTimePeriod to determine date range
                when (currentTimePeriod) {
                    0 -> calendar.add(Calendar.DAY_OF_YEAR, -7)     // Last 7 Days
                    1 -> calendar.add(Calendar.DAY_OF_YEAR, -30)    // Last 30 Days
                    2 -> calendar.add(Calendar.DAY_OF_YEAR, -90)    // Last 90 Days
                    3 -> calendar.add(Calendar.MONTH, -6)           // Last 6 Months
                    4 -> calendar.timeInMillis = 0                  // All Time
                }
                val startDate = calendar.timeInMillis

                val workoutCount = withContext(Dispatchers.IO) {
                    db.workoutDao().getWorkoutCount(startDate, System.currentTimeMillis())
                }
                val totalSets = withContext(Dispatchers.IO) {
                    db.workoutDao().getTotalSets(startDate, System.currentTimeMillis())
                }
                val totalVolume = withContext(Dispatchers.IO) {
                    db.workoutDao().getTotalVolume(startDate, System.currentTimeMillis())
                }


                // Update Quick Stats title
                val periodTitle = when (currentTimePeriod) {
                    0 -> "Last 7 Days"
                    1 -> "Last 30 Days"
                    2 -> "Last 90 Days"
                    3 -> "Last 6 Months"
                    4 -> "All Time"
                    else -> "Last 7 Days"
                }
                findViewById<TextView>(R.id.quickStatsTitle).text = periodTitle
                findViewById<TextView>(R.id.workoutCountText).text = workoutCount.toString()
                findViewById<TextView>(R.id.totalSetsText).text = totalSets.toString()
                findViewById<TextView>(R.id.totalVolumeText).text = String.format("%,.0f", totalVolume)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun loadTrendsAndPRs() {
        lifecycleScope.launch {
            try {
                val calendar = Calendar.getInstance()
                val endDate = calendar.timeInMillis

                when (trendsTimePeriod) {
                    0 -> calendar.add(Calendar.DAY_OF_YEAR, -30)    // Last 30 Days
                    1 -> calendar.add(Calendar.DAY_OF_YEAR, -90)    // Last 90 Days
                    2 -> calendar.add(Calendar.MONTH, -6)           // Last 6 Months
                    3 -> calendar.timeInMillis = 0                  // All Time
                }
                val startDate = calendar.timeInMillis

                val trends = calculateTrendsAndPRs(startDate, endDate, trendsMinReps)

                displayTrends(trends)
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(this@AnalyticsActivity, "Error loading trends", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private suspend fun calculateTrendsAndPRs(startDate: Long, endDate: Long, minReps: Int): List<ExerciseTrend> {
        return withContext(Dispatchers.IO) {
            val trends = mutableListOf<ExerciseTrend>()

            val topExercises = db.workoutDao().getTopExercisesBySetCount(startDate, endDate, 100)

            topExercises.forEach { exercise ->
                try {
                    // Check if this exercise is a bodyweight exercise
                    val exerciseName = db.workoutDao().getExerciseNameByName(exercise.exerciseName)
                    val isBodyweightExercise = exerciseName?.isBodyweightExercise ?: false

                    val workouts = db.workoutDao().getWorkoutsInRange(startDate, endDate)
                    val exerciseWorkouts = mutableListOf<ExerciseWorkoutData>()

                    for (workout in workouts) {
                        val exercises = db.workoutDao().getExercisesForWorkout(workout.id)
                        val matchingExercise = exercises.firstOrNull { it.exerciseName == exercise.exerciseName } ?: continue

                        val sets = db.workoutDao().getSetsForExercise(matchingExercise.id)
                        // Use the set with the highest estimated 1RM, not just heaviest weight
                        val bestSet = sets
                            .filter { it.reps >= minReps }
                            .maxByOrNull {
                                val totalWeight = if (isBodyweightExercise && it.weight == 0f && workout.bodyweight != null) {
                                    // For bodyweight-only sets, use person's bodyweight
                                    workout.bodyweight
                                } else if (isBodyweightExercise && workout.bodyweight != null && it.weight > 0) {
                                    // For weighted bodyweight exercises, use bodyweight + added weight
                                    workout.bodyweight + it.weight
                                } else {
                                    // Regular weighted exercise
                                    it.weight
                                }
                                calculate1RM(totalWeight, it.reps)
                            }

                        if (bestSet != null) {
                            exerciseWorkouts.add(ExerciseWorkoutData(
                                date = workout.date,
                                weight = bestSet.weight,
                                reps = bestSet.reps,
                                bodyParts = matchingExercise.bodyParts,
                                bodyweight = workout.bodyweight
                            ))
                        }
                    }

                    if (exerciseWorkouts.isNotEmpty()) {
                        exerciseWorkouts.sortBy { it.date }

                        // Calculate 1RM for each workout
                        val oneRMs = exerciseWorkouts.map { workout ->
                            calculate1RM(workout.weight, workout.reps)
                        }

                        // Use split-max method for trend (shows peak performance improvement)
                        val trendCalc = if (exerciseWorkouts.size >= 4) {
                            val dateRangeDays = (exerciseWorkouts.last().date - exerciseWorkouts.first().date) / (1000 * 60 * 60 * 24)

                            val (olderWorkouts, recentWorkouts) = if (dateRangeDays <= 10) {
                                // Short span (≤10 days) - use workout count split
                                val splitPoint = exerciseWorkouts.size / 2
                                Pair(
                                    exerciseWorkouts.take(splitPoint),
                                    exerciseWorkouts.drop(splitPoint)
                                )
                            } else {
                                // Longer span (>10 days) - use time-based split to handle uneven frequency
                                val midpointDate = exerciseWorkouts.first().date + (dateRangeDays * 1000 * 60 * 60 * 24) / 2
                                Pair(
                                    exerciseWorkouts.filter { it.date <= midpointDate },
                                    exerciseWorkouts.filter { it.date > midpointDate }
                                )
                            }

                            // Calculate max e1RM from each half
                            if (olderWorkouts.isNotEmpty() && recentWorkouts.isNotEmpty()) {
                                // Find the workout with max e1RM in each half
                                val recentBest = recentWorkouts.maxByOrNull { workout ->
                                    val totalWeight = if (isBodyweightExercise && workout.bodyweight != null) {
                                        workout.bodyweight + workout.weight
                                    } else {
                                        workout.weight
                                    }
                                    calculate1RM(totalWeight, workout.reps)
                                }!!

                                val olderBest = olderWorkouts.maxByOrNull { workout ->
                                    val totalWeight = if (isBodyweightExercise && workout.bodyweight != null) {
                                        workout.bodyweight + workout.weight
                                    } else {
                                        workout.weight
                                    }
                                    calculate1RM(totalWeight, workout.reps)
                                }!!

                                // Calculate e1RMs
                                val recentTotalWeight = if (isBodyweightExercise && recentBest.bodyweight != null) {
                                    recentBest.bodyweight + recentBest.weight
                                } else {
                                    recentBest.weight
                                }
                                val olderTotalWeight = if (isBodyweightExercise && olderBest.bodyweight != null) {
                                    olderBest.bodyweight + olderBest.weight
                                } else {
                                    olderBest.weight
                                }

                                val recentMax = calculate1RM(recentTotalWeight, recentBest.reps)
                                val olderMax = calculate1RM(olderTotalWeight, olderBest.reps)

                                // Calculate percentage based on e1RM change for all exercises
                                val pctChange = if (olderMax > 0) ((recentMax - olderMax) / olderMax * 100) else 0f

                                // For bodyweight exercises, store the e1RM equivalent as "added" weight
                                // (e1RM - bodyweight) to display as "BW+X"
                                val olderDisplayWeight = if (isBodyweightExercise && olderBest.bodyweight != null) {
                                    olderMax - olderBest.bodyweight
                                } else {
                                    olderBest.weight
                                }

                                val recentDisplayWeight = if (isBodyweightExercise && recentBest.bodyweight != null) {
                                    recentMax - recentBest.bodyweight
                                } else {
                                    recentBest.weight
                                }

                                TrendCalculation(
                                    olderMax1RM = olderMax,
                                    recentMax1RM = recentMax,
                                    percentChange = pctChange,
                                    olderAddedWeight = olderDisplayWeight,
                                    recentAddedWeight = recentDisplayWeight
                                )
                            } else {
                                // Fallback if split resulted in empty half
                                val first = exerciseWorkouts.first()
                                val last = exerciseWorkouts.last()
                                val firstTotalWeight = if (isBodyweightExercise && first.bodyweight != null) first.bodyweight + first.weight else first.weight
                                val lastTotalWeight = if (isBodyweightExercise && last.bodyweight != null) last.bodyweight + last.weight else last.weight
                                val first1RM = calculate1RM(firstTotalWeight, first.reps)
                                val last1RM = calculate1RM(lastTotalWeight, last.reps)
                                val pctChange = if (first1RM > 0) ((last1RM - first1RM) / first1RM * 100) else 0f

                                val firstDisplayWeight = if (isBodyweightExercise && first.bodyweight != null) {
                                    first1RM - first.bodyweight
                                } else {
                                    first.weight
                                }
                                val lastDisplayWeight = if (isBodyweightExercise && last.bodyweight != null) {
                                    last1RM - last.bodyweight
                                } else {
                                    last.weight
                                }

                                TrendCalculation(first1RM, last1RM, pctChange, firstDisplayWeight, lastDisplayWeight)
                            }
                        } else {
                            // Fallback to first-to-last for small datasets (< 4 workouts)
                            val first = exerciseWorkouts.first()
                            val last = exerciseWorkouts.last()
                            val firstTotalWeight = if (isBodyweightExercise && first.bodyweight != null) first.bodyweight + first.weight else first.weight
                            val lastTotalWeight = if (isBodyweightExercise && last.bodyweight != null) last.bodyweight + last.weight else last.weight
                            val first1RM = calculate1RM(firstTotalWeight, first.reps)
                            val last1RM = calculate1RM(lastTotalWeight, last.reps)
                            val pctChange = if (first1RM > 0) ((last1RM - first1RM) / first1RM * 100) else 0f

                            val firstDisplayWeight = if (isBodyweightExercise && first.bodyweight != null) {
                                first1RM - first.bodyweight
                            } else {
                                first.weight
                            }
                            val lastDisplayWeight = if (isBodyweightExercise && last.bodyweight != null) {
                                last1RM - last.bodyweight
                            } else {
                                last.weight
                            }

                            TrendCalculation(first1RM, last1RM, pctChange, firstDisplayWeight, lastDisplayWeight)
                        }

                        val e1RMChange = trendCalc.recentMax1RM - trendCalc.olderMax1RM

                        // Check for raw weight PR
                        val allTimeBestWeight = db.workoutDao().getMaxWeightInRange(
                            exercise.exerciseName,
                            0,
                            endDate,
                            minReps
                        ) ?: 0f

                        val isRawWeightPR = exerciseWorkouts.last().weight >= allTimeBestWeight && allTimeBestWeight > 0

                        // Check for e1RM PR
                        val allTimeWorkouts = db.workoutDao().getWorkoutsInRange(0, endDate)
                        var allTimeBestE1RM = 0f
                        for (w in allTimeWorkouts) {
                            val ex = db.workoutDao().getExercisesForWorkout(w.id)
                            val matching = ex.firstOrNull { it.exerciseName == exercise.exerciseName } ?: continue
                            val s = db.workoutDao().getSetsForExercise(matching.id)
                            val best = s.filter { it.reps >= minReps }.maxByOrNull {
                                val totalWeight = if (isBodyweightExercise && w.bodyweight != null) w.bodyweight + it.weight else it.weight
                                calculate1RM(totalWeight, it.reps)
                            }
                            if (best != null) {
                                val totalWeight = if (isBodyweightExercise && w.bodyweight != null) w.bodyweight + best.weight else best.weight
                                val e1rm = calculate1RM(totalWeight, best.reps)
                                if (e1rm > allTimeBestE1RM) allTimeBestE1RM = e1rm
                            }
                        }

                        val last = exerciseWorkouts.last()
                        val lastTotalWeight = if (isBodyweightExercise && last.bodyweight != null) last.bodyweight + last.weight else last.weight
                        val lastE1RM = calculate1RM(lastTotalWeight, last.reps)
                        val isE1RMPR = lastE1RM >= allTimeBestE1RM && allTimeBestE1RM > 0

                        val daysBetween = if (exerciseWorkouts.size > 1) {
                            (exerciseWorkouts.last().date - exerciseWorkouts.first().date) / (1000 * 60 * 60 * 24)
                        } else {
                            0
                        }
                        val avgFrequency = if (exerciseWorkouts.size > 1 && daysBetween > 0) {
                            daysBetween.toFloat() / (exerciseWorkouts.size - 1)
                        } else {
                            0f
                        }

                        trends.add(ExerciseTrend(
                            exerciseName = exercise.exerciseName,
                            bodyParts = exerciseWorkouts.first().bodyParts,
                            setCount = exercise.setCount,
                            firstWeight = trendCalc.olderMax1RM,
                            lastWeight = trendCalc.recentMax1RM,
                            weightChange = e1RMChange,
                            percentChange = trendCalc.percentChange,
                            isRawWeightPR = isRawWeightPR,
                            isE1RMPR = isE1RMPR,
                            lastWorkoutDate = exerciseWorkouts.last().date,
                            avgFrequency = avgFrequency,
                            isBodyweightExercise = isBodyweightExercise,
                            firstAddedWeight = trendCalc.olderAddedWeight,
                            lastAddedWeight = trendCalc.recentAddedWeight
                        ))
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            // Sort by most recent workout first, then PRs, then % change
            trends.sortedWith(
                compareByDescending<ExerciseTrend> { it.lastWorkoutDate }
                    .thenByDescending { it.isRawWeightPR || it.isE1RMPR }
                    .thenByDescending { it.percentChange }
            )
        }
    }

    private fun displayTrends(trends: List<ExerciseTrend>) {
        val container = findViewById<LinearLayout>(R.id.trendsContainer)
        container.removeAllViews()

        // Filter trends to only show selected lifts
        val selectedLifts = getSelectedTrendLifts()
        val filteredTrends = trends.filter { trend ->
            selectedLifts.contains(trend.exerciseName)
        }

        if (filteredTrends.isEmpty()) {
            val emptyText = TextView(this).apply {
                text = "No exercise data for selected lifts in this period.\n\nTap 'Edit Lifts Shown' to select lifts."
                textSize = 14f
                setTextColor(0xFF999999.toInt())
                setPadding(0, 16, 0, 16)
                gravity = android.view.Gravity.CENTER
            }
            container.addView(emptyText)
            return
        }

        filteredTrends.forEach { trend ->
            displayTrendCard(container, trend)
        }

        // Auto-open chart for specific exercise if requested
        if (autoOpenExerciseName != null) {
            val matchingTrend = filteredTrends.find { it.exerciseName == autoOpenExerciseName }
            if (matchingTrend != null) {
                // Clear the flag so it only auto-opens once
                val exerciseName = autoOpenExerciseName
                autoOpenExerciseName = null

                // Open the chart
                val intent = Intent(this, ExerciseProgressActivity::class.java)
                intent.putExtra("EXERCISE_NAME", exerciseName)
                intent.putExtra("MIN_REPS", trendsMinReps)
                intent.putExtra("TIME_PERIOD", trendsTimePeriod)
                startActivity(intent)
            } else {
                // Exercise not found in trends - show message
                Toast.makeText(this, "Exercise '$autoOpenExerciseName' not found in current trends", Toast.LENGTH_SHORT).show()
                autoOpenExerciseName = null
            }
        }
    }

    private fun displayTrendCard(container: LinearLayout, trend: ExerciseTrend) {
        val cardView = LayoutInflater.from(this)
            .inflate(R.layout.item_trend_card, container, false) as CardView

        val exerciseNameText = cardView.findViewById<TextView>(R.id.exerciseNameText)
        val statusBadge = cardView.findViewById<TextView>(R.id.statusBadge)
        val volumeProgressionText = cardView.findViewById<TextView>(R.id.volumeProgressionText)
        val activityText = cardView.findViewById<TextView>(R.id.activityText)
        val viewChartButton = cardView.findViewById<TextView>(R.id.viewChartButton)

        val emoji = if (trend.bodyParts.lowercase().contains("leg") ||
            trend.bodyParts.lowercase().contains("quad") ||
            trend.bodyParts.lowercase().contains("glute") ||
            trend.bodyParts.lowercase().contains("hamstring") ||
            trend.bodyParts.lowercase().contains("calv")) {
            "🦵"
        } else {
            "💪"
        }

        exerciseNameText.text = "$emoji ${trend.exerciseName.uppercase()}"

        when {
            trend.isRawWeightPR && trend.isE1RMPR -> {
                statusBadge.text = "★ NEW PR (Raw + e1RM)"
                statusBadge.setTextColor(Color.parseColor("#4CAF50"))
                statusBadge.visibility = View.VISIBLE
            }
            trend.isRawWeightPR -> {
                statusBadge.text = "★ NEW RAW PR"
                statusBadge.setTextColor(Color.parseColor("#4CAF50"))
                statusBadge.visibility = View.VISIBLE
            }
            trend.isE1RMPR -> {
                statusBadge.text = "★ NEW e1RM PR"
                statusBadge.setTextColor(Color.parseColor("#4CAF50"))
                statusBadge.visibility = View.VISIBLE
            }
            trend.percentChange > 2 -> {
                statusBadge.text = "↑ +%.1f%%".format(trend.percentChange)
                statusBadge.setTextColor(Color.parseColor("#2196F3"))
                statusBadge.visibility = View.VISIBLE
            }
            trend.percentChange < -2 -> {
                statusBadge.text = "↓ %.1f%%".format(trend.percentChange)
                statusBadge.setTextColor(Color.parseColor("#F44336"))
                statusBadge.visibility = View.VISIBLE
            }
            else -> {
                statusBadge.text = "→"
                statusBadge.setTextColor(Color.parseColor("#999999"))
                statusBadge.visibility = View.VISIBLE
            }
        }

        val progressionText = if (trend.isBodyweightExercise) {
            // For bodyweight exercises, show "BW+X → BW+Y" where X and Y are e1RM - bodyweight
            if (trend.weightChange != 0f) {
                val e1rmChange = trend.lastAddedWeight - trend.firstAddedWeight
                "${trend.setCount} sets · BW+%.0f → BW+%.0f (%+.0f lbs, %+.1f%%)".format(
                    trend.firstAddedWeight,
                    trend.lastAddedWeight,
                    e1rmChange,
                    trend.percentChange
                )
            } else {
                "${trend.setCount} sets · BW+%.0f (no change)".format(trend.lastAddedWeight)
            }
        } else {
            // For regular exercises, show total weight
            if (trend.weightChange != 0f) {
                "${trend.setCount} sets · %.0f → %.0f lbs (%+.0f lbs, %+.1f%%)".format(
                    trend.firstWeight,
                    trend.lastWeight,
                    trend.weightChange,
                    trend.percentChange
                )
            } else {
                "${trend.setCount} sets · %.0f lbs (no change)".format(trend.lastWeight)
            }
        }
        volumeProgressionText.text = progressionText

        val dateFormat = SimpleDateFormat("MMM d", Locale.getDefault())
        val lastDateStr = dateFormat.format(Date(trend.lastWorkoutDate))
        val frequencyStr = if (trend.avgFrequency > 0) {
            "Every %.0f days".format(trend.avgFrequency)
        } else {
            "First time"
        }
        activityText.text = "Last: $lastDateStr · $frequencyStr"

        viewChartButton.setOnClickListener {
            val intent = Intent(this, ExerciseProgressActivity::class.java)
            intent.putExtra("EXERCISE_NAME", trend.exerciseName)
            intent.putExtra("MIN_REPS", trendsMinReps)
            intent.putExtra("TIME_PERIOD", trendsTimePeriod)
            startActivity(intent)
        }

        container.addView(cardView)
    }

    private fun showWorkoutSelectionDialog(workoutIds: List<Long>, date: Long) {
        lifecycleScope.launch {
            val workoutLabels = workoutIds.mapIndexed { index, workoutId ->
                val workout = withContext(Dispatchers.IO) {
                    db.workoutDao().getWorkoutById(workoutId)
                }
                val exercises = withContext(Dispatchers.IO) {
                    db.workoutDao().getExercisesForWorkout(workoutId)
                }
                val exerciseCount = exercises.size
                "Workout ${index + 1} ($exerciseCount exercises)"
            }.toTypedArray()

            androidx.appcompat.app.AlertDialog.Builder(this@AnalyticsActivity)
                .setTitle("Select Workout")
                .setItems(workoutLabels) { _, which ->
                    val intent = Intent(this@AnalyticsActivity, WorkoutDetailActivity::class.java)
                    intent.putExtra("WORKOUT_ID", workoutIds[which])
                    intent.putExtra("WORKOUT_DATE", date)
                    startActivity(intent)
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    data class ExerciseTrend(
        val exerciseName: String,
        val bodyParts: String,
        val setCount: Int,
        val firstWeight: Float,  // e1RM for first half
        val lastWeight: Float,   // e1RM for second half
        val weightChange: Float,
        val percentChange: Float,
        val isRawWeightPR: Boolean,
        val isE1RMPR: Boolean,
        val lastWorkoutDate: Long,
        val avgFrequency: Float,
        val isBodyweightExercise: Boolean = false,
        val firstAddedWeight: Float = 0f,  // Added weight only (for BW exercises)
        val lastAddedWeight: Float = 0f    // Added weight only (for BW exercises)
    )

    data class ExerciseWorkoutData(
        val date: Long,
        val weight: Float,
        val reps: Int,
        val bodyParts: String,
        val bodyweight: Float?
    )

    data class TrendCalculation(
        val olderMax1RM: Float,
        val recentMax1RM: Float,
        val percentChange: Float,
        val olderAddedWeight: Float,
        val recentAddedWeight: Float
    )

    // Calculate estimated 1RM using Epley formula
    private fun calculate1RM(weight: Float, reps: Int): Float {
        if (reps == 1) return weight
        return weight * (1 + reps / 30f)
    }

    private fun showVolumeExplanation() {
        AlertDialog.Builder(this)
            .setTitle("Volume Calculation")
            .setMessage("Counts weight × reps for all working sets, including the main set of drop set and myorep exercises—but not the follow-up drops or myorep clusters.\n\n" +
                    "⚠️ Doesn't distinguish between bilateral and unilateral exercises (e.g., barbell vs dumbbell curls).\n\n" +
                    "💪 Fun to track, but not a perfect training metric!")
            .setPositiveButton("Got it") { dialog, _ -> dialog.dismiss() }
            .show()
    }

    private fun getSelectedTrendLifts(): Set<String> {
        val prefs = getSharedPreferences("LiftLoggerPrefs", MODE_PRIVATE)
        val savedLifts = prefs.getStringSet("selected_trend_lifts", null)

        // Default to these lifts if nothing saved
        return savedLifts ?: setOf(
            "Bench Press",
            "Incline Bench Press",
            "Pull Up",
            "Deadlift",
            "Squat"
        )
    }

    private fun saveSelectedTrendLifts(lifts: Set<String>) {
        val prefs = getSharedPreferences("LiftLoggerPrefs", MODE_PRIVATE)
        prefs.edit().putStringSet("selected_trend_lifts", lifts).apply()
    }

    private fun showLiftSelectionDialog() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                // Get all unique exercise names with categories from the database
                // Use getAllExerciseNamesSync which returns the data sorted by category
                val allExerciseNames = db.workoutDao().getAllExerciseNamesSync()

                val liftInfoList = allExerciseNames.map { exercise ->
                    LiftSelectionDialog.LiftInfo(
                        name = exercise.fullName,
                        category = exercise.category
                    )
                }

                // Clean up selected lifts - remove any that no longer exist in database
                val currentSelectedLifts = getSelectedTrendLifts()
                val existingLiftNames = allExerciseNames.map { it.fullName }.toSet()
                val cleanedSelectedLifts = currentSelectedLifts.filter { existingLiftNames.contains(it) }.toSet()

                // Save cleaned list if anything was removed
                if (cleanedSelectedLifts.size != currentSelectedLifts.size) {
                    saveSelectedTrendLifts(cleanedSelectedLifts)
                }

                withContext(Dispatchers.Main) {
                    val dialog = LiftSelectionDialog(
                        this@AnalyticsActivity,
                        liftInfoList,
                        cleanedSelectedLifts
                    ) { newSelection: Set<String> ->
                        saveSelectedTrendLifts(newSelection)
                        loadTrendsAndPRs() // Reload with new selection
                    }

                    dialog.show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@AnalyticsActivity, "Error loading lifts", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun showLiftSelectionInfo() {
        AlertDialog.Builder(this)
            .setTitle("About Trends and PRs")
            .setMessage("Choose which lifts appear in Trends and PRs.\n\n" +
                    "Any lift (including new lifts) can be added to the Trends list by checking it in Edit Lifts Shown.\n\n" +
                    "You can always view progress for any lift from a workout using History → View Progress for that lift within a workout.")
            .setPositiveButton("Got it") { dialog, _ -> dialog.dismiss() }
            .show()
    }
}