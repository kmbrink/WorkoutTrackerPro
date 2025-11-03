package com.kb76.workouttrackerpro

import android.os.Bundle
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.*
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.view.View
import android.content.Intent
import android.widget.Toast
import java.text.SimpleDateFormat
import android.graphics.Color
import androidx.cardview.widget.CardView

class AnalyticsActivity : AppCompatActivity() {

    private lateinit var db: WorkoutDatabase
    private var currentTimePeriod = 0
    private var trendsTimePeriod = 0
    private var trendsMinReps = 8

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_analytics)

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        db = WorkoutDatabase.getDatabase(this, lifecycleScope)

        loadTimeline()

        val timePeriodSpinner = findViewById<Spinner>(R.id.timePeriodSpinner)
        val periods = arrayOf("This Week", "This Month", "Last 90 Days")
        val spinnerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, periods)
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        timePeriodSpinner.adapter = spinnerAdapter

        timePeriodSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                currentTimePeriod = position
                loadBodyPartStats()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val trendsTimePeriodSpinner = findViewById<Spinner>(R.id.trendsTimePeriodSpinner)
        val trendsSpinnerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, periods)
        trendsSpinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        trendsTimePeriodSpinner.adapter = trendsSpinnerAdapter

        trendsTimePeriodSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                trendsTimePeriod = position
                loadTrendsAndPRs()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val trendsMinRepsSpinner = findViewById<Spinner>(R.id.trendsMinRepsSpinner)
        val repOptions = arrayOf("1+ reps", "3+ reps", "5+ reps", "8+ reps", "10+ reps")
        val repsSpinnerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, repOptions)
        repsSpinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        trendsMinRepsSpinner.adapter = repsSpinnerAdapter
        trendsMinRepsSpinner.setSelection(3)

        trendsMinRepsSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                trendsMinReps = when (position) {
                    0 -> 1
                    1 -> 3
                    2 -> 5
                    3 -> 8
                    4 -> 10
                    else -> 8
                }
                loadTrendsAndPRs()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        loadBodyPartStats()
        loadQuickStats()
        loadTrendsAndPRs()
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }

    private fun loadTimeline() {
        lifecycleScope.launch {
            try {
                val endCalendar = Calendar.getInstance()
                endCalendar.set(Calendar.HOUR_OF_DAY, 23)
                endCalendar.set(Calendar.MINUTE, 59)
                endCalendar.set(Calendar.SECOND, 59)
                endCalendar.set(Calendar.MILLISECOND, 999)
                val endDate = endCalendar.timeInMillis

                val startCalendar = Calendar.getInstance()
                startCalendar.add(Calendar.DAY_OF_YEAR, -29)
                startCalendar.set(Calendar.HOUR_OF_DAY, 0)
                startCalendar.set(Calendar.MINUTE, 0)
                startCalendar.set(Calendar.SECOND, 0)
                startCalendar.set(Calendar.MILLISECOND, 0)
                val startDate = startCalendar.timeInMillis

                val gridStartCalendar = Calendar.getInstance()
                gridStartCalendar.timeInMillis = startDate
                gridStartCalendar.set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY)
                gridStartCalendar.set(Calendar.HOUR_OF_DAY, 0)
                gridStartCalendar.set(Calendar.MINUTE, 0)
                gridStartCalendar.set(Calendar.SECOND, 0)
                gridStartCalendar.set(Calendar.MILLISECOND, 0)
                val gridStartDate = gridStartCalendar.timeInMillis

                val workouts = withContext(Dispatchers.IO) {
                    db.workoutDao().getWorkoutsInRange(startDate, endDate)
                }

                val workoutsByDate = mutableMapOf<String, MutableList<String>>()
                workouts.forEach { workout ->
                    try {
                        val workoutCalendar = Calendar.getInstance()
                        workoutCalendar.timeInMillis = workout.date
                        val dateKey = "${workoutCalendar.get(Calendar.YEAR)}-${workoutCalendar.get(Calendar.DAY_OF_YEAR)}"

                        val exercises = withContext(Dispatchers.IO) {
                            db.workoutDao().getExercisesForWorkout(workout.id)
                        }

                        val workoutType = determineWorkoutType(exercises)
                        workoutsByDate.getOrPut(dateKey) { mutableListOf() }.add(workoutType)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }

                val combinedWorkoutMap = workoutsByDate.mapValues { (_, types) ->
                    val hasUpper = types.contains("💪")
                    val hasLower = types.contains("🦵")
                    val hasFullBody = types.contains("🔥")

                    when {
                        hasFullBody || (hasUpper && hasLower) -> "🔥"
                        hasUpper -> "💪"
                        hasLower -> "🦵"
                        else -> ""
                    }
                }

                buildTimelineGrid(gridStartDate, startDate, endDate, combinedWorkoutMap)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun buildTimelineGrid(gridStartDate: Long, rangeStartDate: Long, rangeEndDate: Long, workoutMap: Map<String, String>) {
        val timelineGrid = findViewById<LinearLayout>(R.id.timelineGrid)
        timelineGrid.removeAllViews()

        val calendar = Calendar.getInstance()
        calendar.timeInMillis = gridStartDate

        var currentRow: LinearLayout? = null
        var dayCount = 0

        while (calendar.timeInMillis <= rangeEndDate) {
            if (dayCount % 7 == 0) {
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

            val dateKey = "${calendar.get(Calendar.YEAR)}-${calendar.get(Calendar.DAY_OF_YEAR)}"
            val isInRange = calendar.timeInMillis >= rangeStartDate
            val workoutEmoji = workoutMap[dateKey] ?: ""

            if (isInRange) {
                val dayOfMonth = calendar.get(Calendar.DAY_OF_MONTH)
                if (workoutEmoji.isNotEmpty()) {
                    dayView.text = "$dayOfMonth\n$workoutEmoji"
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
            dayCount++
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
                    0 -> calendar.add(Calendar.DAY_OF_YEAR, -7)
                    1 -> calendar.add(Calendar.DAY_OF_YEAR, -30)
                    2 -> calendar.add(Calendar.DAY_OF_YEAR, -90)
                }
                val startDate = calendar.timeInMillis

                val stats = withContext(Dispatchers.IO) {
                    db.workoutDao().getBodyPartStats(startDate, endDate)
                }

                val container = findViewById<LinearLayout>(R.id.bodyPartStatsContainer)
                container?.removeAllViews()

                if (container == null) return@launch

                if (stats.isEmpty()) {
                    val emptyView = TextView(this@AnalyticsActivity).apply {
                        text = "No workout data for this period"
                        setPadding(16, 16, 16, 16)
                        setTextColor(0xFF666666.toInt())
                    }
                    container.addView(emptyView)
                } else {
                    val maxSets = stats.maxOfOrNull { it.setCount } ?: 1
                    stats.forEach { stat ->
                        displayBodyPartStat(container, stat, maxSets)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun displayBodyPartStat(container: LinearLayout, stat: WorkoutDao.BodyPartStat, maxSets: Int) {
        val itemView = LayoutInflater.from(this)
            .inflate(R.layout.item_body_part_stat, container, false)

        val nameText = itemView.findViewById<TextView>(R.id.bodyPartName)
        val countText = itemView.findViewById<TextView>(R.id.setCount)
        val progressBar = itemView.findViewById<android.widget.ProgressBar>(R.id.progressBar)

        nameText.text = stat.bodyPart
        countText.text = "${stat.setCount} sets"

        // Calculate progress as percentage (0-100)
        val progressPercent = ((stat.setCount.toFloat() / maxSets) * 100).toInt()
        progressBar.progress = progressPercent

        container.addView(itemView)
    }

    private fun loadQuickStats() {
        lifecycleScope.launch {
            try {
                val calendar = Calendar.getInstance()
                val endDate = calendar.timeInMillis
                calendar.add(Calendar.DAY_OF_YEAR, -7)
                val startDate = calendar.timeInMillis

                val workoutCount = withContext(Dispatchers.IO) {
                    db.workoutDao().getWorkoutCount(startDate, endDate)
                }

                val totalSets = withContext(Dispatchers.IO) {
                    db.workoutDao().getTotalSets(startDate, endDate)
                }

                val totalVolume = withContext(Dispatchers.IO) {
                    db.workoutDao().getTotalVolume(startDate, endDate)
                }

                findViewById<TextView>(R.id.workoutCountText)?.text = workoutCount.toString()
                findViewById<TextView>(R.id.totalSetsText)?.text = totalSets.toString()
                findViewById<TextView>(R.id.totalVolumeText)?.text = String.format("%,d", totalVolume.toInt())

            } catch (e: Exception) {
                e.printStackTrace()
                findViewById<TextView>(R.id.workoutCountText)?.text = "-"
                findViewById<TextView>(R.id.totalSetsText)?.text = "-"
                findViewById<TextView>(R.id.totalVolumeText)?.text = "-"
            }
        }
    }

    private fun loadTrendsAndPRs() {
        lifecycleScope.launch {
            try {
                val calendar = Calendar.getInstance()
                val endDate = calendar.timeInMillis

                when (trendsTimePeriod) {
                    0 -> calendar.add(Calendar.DAY_OF_YEAR, -7)
                    1 -> calendar.add(Calendar.DAY_OF_YEAR, -30)
                    2 -> calendar.add(Calendar.DAY_OF_YEAR, -90)
                }
                val startDate = calendar.timeInMillis

                val trends = withContext(Dispatchers.IO) {
                    calculateTrendsAndPRs(startDate, endDate, trendsMinReps)
                }

                val container = findViewById<LinearLayout>(R.id.trendsContainer)
                container?.removeAllViews()

                if (container == null) return@launch

                if (trends.isEmpty()) {
                    val emptyView = TextView(this@AnalyticsActivity).apply {
                        text = "No exercises tracked in this period. Start a workout to see your trends!"
                        setPadding(16, 16, 16, 16)
                        setTextColor(0xFF666666.toInt())
                        textSize = 14f
                    }
                    container.addView(emptyView)
                } else {
                    trends.forEach { trend ->
                        displayTrendCard(container, trend)
                    }
                }

            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(this@AnalyticsActivity, "Error loading trends", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private suspend fun calculateTrendsAndPRs(startDate: Long, endDate: Long, minReps: Int): List<ExerciseTrend> {
        return withContext(Dispatchers.IO) {
            val trends = mutableListOf<ExerciseTrend>()

            val topExercises = db.workoutDao().getTopExercisesBySetCount(startDate, endDate, 10)

            topExercises.forEach { exercise ->
                try {
                    val workouts = db.workoutDao().getWorkoutsInRange(startDate, endDate)
                    val exerciseWorkouts = mutableListOf<ExerciseWorkoutData>()

                    for (workout in workouts) {
                        val exercises = db.workoutDao().getExercisesForWorkout(workout.id)
                        val matchingExercise = exercises.firstOrNull { it.exerciseName == exercise.exerciseName } ?: continue

                        val sets = db.workoutDao().getSetsForExercise(matchingExercise.id)
                        val bestSet = sets.filter { it.reps >= minReps }.maxByOrNull { it.weight }

                        if (bestSet != null) {
                            exerciseWorkouts.add(ExerciseWorkoutData(
                                date = workout.date,
                                weight = bestSet.weight,
                                reps = bestSet.reps,
                                bodyParts = matchingExercise.bodyParts
                            ))
                        }
                    }

                    if (exerciseWorkouts.isNotEmpty()) {
                        exerciseWorkouts.sortBy { it.date }

                        val firstWeight = exerciseWorkouts.first().weight
                        val lastWeight = exerciseWorkouts.last().weight
                        val weightChange = lastWeight - firstWeight
                        val percentChange = if (firstWeight > 0) (weightChange / firstWeight * 100) else 0f

                        val allTimeBest = db.workoutDao().getMaxWeightInRange(
                            exercise.exerciseName,
                            0,
                            endDate,
                            minReps
                        ) ?: 0f

                        val isNewPR = lastWeight >= allTimeBest && allTimeBest > 0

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
                            firstWeight = firstWeight,
                            lastWeight = lastWeight,
                            weightChange = weightChange,
                            percentChange = percentChange,
                            isNewPR = isNewPR,
                            lastWorkoutDate = exerciseWorkouts.last().date,
                            avgFrequency = avgFrequency
                        ))
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            trends.sortedWith(
                compareByDescending<ExerciseTrend> { it.isNewPR }
                    .thenByDescending { it.percentChange }
            )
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
            trend.isNewPR -> {
                statusBadge.text = "★ NEW PR"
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

        val progressionText = if (trend.weightChange != 0f) {
            "${trend.setCount} sets · %.0f → %.0f lbs (%+.0f lbs, %+.1f%%)".format(
                trend.firstWeight,
                trend.lastWeight,
                trend.weightChange,
                trend.percentChange
            )
        } else {
            "${trend.setCount} sets · %.0f lbs (no change)".format(trend.lastWeight)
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

    data class ExerciseTrend(
        val exerciseName: String,
        val bodyParts: String,
        val setCount: Int,
        val firstWeight: Float,
        val lastWeight: Float,
        val weightChange: Float,
        val percentChange: Float,
        val isNewPR: Boolean,
        val lastWorkoutDate: Long,
        val avgFrequency: Float
    )

    data class ExerciseWorkoutData(
        val date: Long,
        val weight: Float,
        val reps: Int,
        val bodyParts: String
    )
}