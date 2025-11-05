package com.kb76.workouttrackerpro

import android.graphics.Color
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.ValueFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class ExerciseProgressActivity : AppCompatActivity() {

    private lateinit var chart: LineChart
    private lateinit var exerciseSpinner: Spinner
    private lateinit var repFilterSpinner: Spinner
    private lateinit var timePeriodSpinner: Spinner
    private lateinit var statsContainer: View
    private lateinit var maxOneRmValueText: TextView
    private lateinit var oneRmInfoIcon: TextView
    private lateinit var prValueText: TextView
    private lateinit var trendValueText: TextView
    private lateinit var trendInfoIcon: TextView
    private lateinit var chartInfoIcon: TextView
    private lateinit var frequencyValueText: TextView

    private lateinit var db: WorkoutDatabase
    private var allExercises = listOf<String>()
    private var currentExercise: String = ""
    private var currentRepFilterMin: Int = 1
    private var currentRepFilterMax: Int? = null // null means no max (e.g., "1+ Reps")
    private var currentDaysPeriod: Int = -1 // -1 = all time

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_exercise_progress)

        // Setup toolbar
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "Exercise Progress"

        // Initialize database
        db = WorkoutDatabase.getDatabase(this, lifecycleScope)

        // Initialize views
        chart = findViewById(R.id.progressChart)
        exerciseSpinner = findViewById(R.id.exerciseSpinner)
        repFilterSpinner = findViewById(R.id.repFilterSpinner)
        timePeriodSpinner = findViewById(R.id.timePeriodSpinner)
        statsContainer = findViewById(R.id.statsContainer)
        maxOneRmValueText = findViewById(R.id.maxOneRmValueText)
        oneRmInfoIcon = findViewById(R.id.oneRmInfoIcon)
        prValueText = findViewById(R.id.prValueText)
        trendValueText = findViewById(R.id.trendValueText)
        trendInfoIcon = findViewById(R.id.trendInfoIcon)
        chartInfoIcon = findViewById(R.id.chartInfoIcon)
        frequencyValueText = findViewById(R.id.frequencyValueText)

        // Setup info icon click listeners
        oneRmInfoIcon.setOnClickListener {
            show1RMExplanation()
        }
        trendInfoIcon.setOnClickListener {
            showTrendExplanation()
        }
        chartInfoIcon.setOnClickListener {
            showChartDataExplanation()
        }

        // Setup chart
        setupChart()

        // Load exercises and setup spinners
        loadExercises()
        setupSpinners()

        // Get exercise from intent if provided
        val exerciseName = intent.getStringExtra("EXERCISE_NAME")
        if (exerciseName != null && allExercises.contains(exerciseName)) {
            val position = allExercises.indexOf(exerciseName)
            exerciseSpinner.setSelection(position)
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                finish()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun setupChart() {
        chart.apply {
            description.isEnabled = false
            setTouchEnabled(true)
            isDragEnabled = true
            setScaleEnabled(true)
            setPinchZoom(true)
            setDrawGridBackground(false)

            // X-axis (dates)
            xAxis.apply {
                position = XAxis.XAxisPosition.BOTTOM
                setDrawGridLines(true)
                granularity = 1f
                textColor = Color.GRAY
            }

            // Left Y-axis (weight)
            axisLeft.apply {
                setDrawGridLines(true)
                textColor = Color.GRAY
                axisMinimum = 0f
            }

            // Right Y-axis (disable)
            axisRight.isEnabled = false

            // Legend
            legend.apply {
                isEnabled = true
                textColor = Color.GRAY
                textSize = 12f  // Increased from 10f
                form = com.github.mikephil.charting.components.Legend.LegendForm.LINE
                formSize = 16f  // Increased from 12f
                xEntrySpace = 12f  // Slightly more space
            }
        }
    }
    private fun loadExercises() {
        lifecycleScope.launch {
            allExercises = withContext(Dispatchers.IO) {
                db.workoutDao().getUniqueExerciseNames()
            }
        }
    }

    private fun setupSpinners() {
        // Exercise spinner
        lifecycleScope.launch {
            val exercises = withContext(Dispatchers.IO) {
                db.workoutDao().getUniqueExerciseNames()
            }
            allExercises = exercises

            val exerciseAdapter = ArrayAdapter(
                this@ExerciseProgressActivity,
                android.R.layout.simple_spinner_item,
                exercises
            )
            exerciseAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            exerciseSpinner.adapter = exerciseAdapter

            exerciseSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    currentExercise = allExercises[position]
                    updateChart()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }

            // Set initial selection from intent
            val exerciseName = intent.getStringExtra("EXERCISE_NAME")
            if (exerciseName != null && exercises.contains(exerciseName)) {
                val position = exercises.indexOf(exerciseName)
                exerciseSpinner.setSelection(position)
            }
        }

        // Rep filter spinner
        val repFilters = listOf("1+ Reps", "3+ Reps", "5+ Reps", "8+ Reps", "10+ Reps", "3-5 Reps", "5-8 Reps", "8-10 Reps")
        val repAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, repFilters)
        repAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        repFilterSpinner.adapter = repAdapter

        // Set initial selection from intent (passed from Trends & PRs)
        val initialMinReps = intent.getIntExtra("MIN_REPS", 1)
        val repPosition = when(initialMinReps) {
            1 -> 0
            3 -> 1
            5 -> 2
            8 -> 3
            10 -> 4
            else -> 0
        }
        repFilterSpinner.setSelection(repPosition)

        repFilterSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                when(position) {
                    0 -> { currentRepFilterMin = 1; currentRepFilterMax = null }  // 1+ Reps
                    1 -> { currentRepFilterMin = 3; currentRepFilterMax = null }  // 3+ Reps
                    2 -> { currentRepFilterMin = 5; currentRepFilterMax = null }  // 5+ Reps
                    3 -> { currentRepFilterMin = 8; currentRepFilterMax = null }  // 8+ Reps
                    4 -> { currentRepFilterMin = 10; currentRepFilterMax = null } // 10+ Reps
                    5 -> { currentRepFilterMin = 3; currentRepFilterMax = 5 }     // 3-5 Reps (strength)
                    6 -> { currentRepFilterMin = 5; currentRepFilterMax = 8 }     // 5-8 Reps (general)
                    7 -> { currentRepFilterMin = 8; currentRepFilterMax = 10 }    // 8-10 Reps (hypertrophy)
                    else -> { currentRepFilterMin = 1; currentRepFilterMax = null }
                }
                updateChart()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // Time period spinner
        val timePeriods = listOf("Last 30 Days", "Last 90 Days", "Last 6 Months", "All Time")
        val timeAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, timePeriods)
        timeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        timePeriodSpinner.adapter = timeAdapter

        // Set initial selection from intent (passed from Trends & PRs)
        val initialTimePeriod = intent.getIntExtra("TIME_PERIOD", 3)
        val timePosition = when(initialTimePeriod) {
            0 -> 0  // This Week -> Last 30 Days
            1 -> 0  // This Month -> Last 30 Days
            2 -> 1  // Last 90 Days -> Last 90 Days
            else -> 3  // Default to All Time
        }
        timePeriodSpinner.setSelection(timePosition)

        timePeriodSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                currentDaysPeriod = when(position) {
                    0 -> 30
                    1 -> 90
                    2 -> 180
                    3 -> -1 // All time
                    else -> -1
                }
                updateChart()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun updateChart() {
        if (currentExercise.isEmpty()) {
            statsContainer.visibility = View.GONE
            return
        }

        lifecycleScope.launch {
            val dataPoints = withContext(Dispatchers.IO) {
                loadExerciseData(currentExercise, currentRepFilterMin, currentRepFilterMax, currentDaysPeriod)
            }

            if (dataPoints.isEmpty()) {
                statsContainer.visibility = View.GONE
                chart.clear()
                chart.invalidate()
                return@launch
            }

            statsContainer.visibility = View.VISIBLE

            // Create chart entries
            val actualWeightEntries = mutableListOf<Entry>()
            val estimated1RMEntries = mutableListOf<Entry>()

            dataPoints.forEachIndexed { index, point ->
                actualWeightEntries.add(Entry(index.toFloat(), point.weight))
                val estimated1RM = calculate1RM(point.weight, point.reps)
                estimated1RMEntries.add(Entry(index.toFloat(), estimated1RM))
            }

            // Create datasets
            val actualDataSet = LineDataSet(actualWeightEntries, "Actual Weight").apply {
                color = Color.parseColor("#2196F3") // Blue
                setCircleColor(Color.parseColor("#2196F3"))
                lineWidth = 2f
                circleRadius = 5f
                setDrawValues(true) // Enable value labels
                valueTextSize = 10f
                valueTextColor = Color.parseColor("#2196F3")
                mode = LineDataSet.Mode.LINEAR

                // Custom formatter to show reps instead of weight
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        // Find the matching data point by index
                        val entry = actualWeightEntries.find { it.y == value }
                        if (entry != null) {
                            val index = entry.x.toInt()
                            if (index >= 0 && index < dataPoints.size) {
                                return "${dataPoints[index].reps}"
                            }
                        }
                        return ""
                    }
                }
            }

            val estimated1RMDataSet = LineDataSet(estimated1RMEntries, "Estimated 1RM").apply {
                color = Color.parseColor("#FF9800") // Orange
                setCircleColor(Color.parseColor("#FF9800"))
                lineWidth = 2f
                circleRadius = 4f
                setDrawValues(false)
                mode = LineDataSet.Mode.LINEAR
                enableDashedLine(10f, 5f, 0f)
            }

            // Calculate linear trend line for 1RM
            val trendLineEntries = calculateLinearTrendLine(estimated1RMEntries)
            val trendLineDataSet = LineDataSet(trendLineEntries, "1RM Trend").apply {
                color = Color.parseColor("#4CAF50") // Green
                lineWidth = 1.5f  // Thinner line
                setDrawCircles(false)
                setDrawValues(false)
                mode = LineDataSet.Mode.LINEAR
                enableDashedLine(10f, 5f, 0f)  // Make it dashed
            }

            val lineData = LineData(actualDataSet, estimated1RMDataSet, trendLineDataSet)
            chart.data = lineData

            // Format X-axis with dates
            chart.xAxis.valueFormatter = object : ValueFormatter() {
                private val dateFormat = SimpleDateFormat("MMM dd", Locale.getDefault())
                override fun getFormattedValue(value: Float): String {
                    val index = value.toInt()
                    return if (index >= 0 && index < dataPoints.size) {
                        dateFormat.format(Date(dataPoints[index].date))
                    } else {
                        ""
                    }
                }
            }

            chart.invalidate()

            // Update stats
            updateStats(dataPoints)
        }
    }

    private suspend fun loadExerciseData(exerciseName: String, minReps: Int, maxReps: Int?, daysPeriod: Int): List<DataPoint> {
        return withContext(Dispatchers.IO) {
            val endDate = System.currentTimeMillis()
            val startDate = if (daysPeriod > 0) {
                val calendar = Calendar.getInstance()
                calendar.add(Calendar.DAY_OF_YEAR, -daysPeriod)
                calendar.timeInMillis
            } else {
                0L // All time
            }

            // Get all workouts in range
            val workouts = db.workoutDao().getWorkoutsInRange(startDate, endDate)
            val dataPoints = mutableListOf<DataPoint>()

            for (workout in workouts) {
                val exercises = db.workoutDao().getExercisesForWorkout(workout.id)
                val matchingExercise = exercises.firstOrNull { it.exerciseName == exerciseName } ?: continue

                val sets = db.workoutDao().getSetsForExercise(matchingExercise.id)
                val bestSet = sets
                    .filter { set ->
                        if (maxReps != null) {
                            // Rep range filter: e.g., 1-5 reps
                            set.reps >= minReps && set.reps <= maxReps
                        } else {
                            // Min reps filter: e.g., 3+ reps
                            set.reps >= minReps
                        }
                    }
                    .maxByOrNull { it.weight }

                if (bestSet != null) {
                    dataPoints.add(DataPoint(workout.date, bestSet.weight, bestSet.reps))
                }
            }

            dataPoints.sortedBy { it.date }
        }
    }

    private fun calculate1RM(weight: Float, reps: Int): Float {
        // Epley formula: 1RM = weight * (1 + reps / 30)
        if (reps == 1) return weight
        return weight * (1 + reps / 30f)
    }

    private fun calculateLinearTrendLine(entries: List<Entry>): List<Entry> {
        if (entries.size < 2) return emptyList()

        // Calculate linear regression: y = mx + b
        val n = entries.size
        var sumX = 0f
        var sumY = 0f
        var sumXY = 0f
        var sumX2 = 0f

        entries.forEach { entry ->
            sumX += entry.x
            sumY += entry.y
            sumXY += entry.x * entry.y
            sumX2 += entry.x * entry.x
        }

        // Calculate slope (m) and intercept (b)
        val slope = (n * sumXY - sumX * sumY) / (n * sumX2 - sumX * sumX)
        val intercept = (sumY - slope * sumX) / n

        // Create trend line entries (start and end points)
        val firstX = entries.first().x
        val lastX = entries.last().x
        val firstY = slope * firstX + intercept
        val lastY = slope * lastX + intercept

        return listOf(
            Entry(firstX, firstY),
            Entry(lastX, lastY)
        )
    }

    private fun updateStats(dataPoints: List<DataPoint>) {
        if (dataPoints.isEmpty()) return

        // Max 1RM - highest estimated 1RM
        val max1RM = dataPoints.maxByOrNull { calculate1RM(it.weight, it.reps) }
            ?.let { calculate1RM(it.weight, it.reps) } ?: 0f
        maxOneRmValueText.text = String.format("%.1f lbs", max1RM)

        // PR (Personal Record) - highest weight with reps
        val prPoint = dataPoints.maxByOrNull { it.weight }
        if (prPoint != null) {
            prValueText.text = String.format("%d @ %.1f lbs", prPoint.reps, prPoint.weight)
        } else {
            prValueText.text = "-"
        }

        // Trend - compare recent average to older average
        val trend = if (dataPoints.size >= 4) {
            val recentPoints = dataPoints.takeLast(dataPoints.size / 2)
            val olderPoints = dataPoints.take(dataPoints.size / 2)
            val recentAvg = recentPoints.map { it.weight }.average()
            val olderAvg = olderPoints.map { it.weight }.average()
            val percentChange = ((recentAvg - olderAvg) / olderAvg * 100)
            if (percentChange > 0) {
                trendValueText.setTextColor(Color.parseColor("#4CAF50")) // Green
                "↑ %.1f%%".format(percentChange)
            } else {
                trendValueText.setTextColor(Color.parseColor("#F44336")) // Red
                "↓ %.1f%%".format(Math.abs(percentChange))
            }
        } else {
            "Not enough data"
        }
        trendValueText.text = trend

        // Frequency - average days between workouts
        val frequency = if (dataPoints.size >= 2) {
            val totalDays = (dataPoints.last().date - dataPoints.first().date) / (1000 * 60 * 60 * 24)
            val avgDays = totalDays.toFloat() / (dataPoints.size - 1)
            "Every %.1f days".format(avgDays)
        } else {
            "N/A"
        }
        frequencyValueText.text = frequency
    }

    private fun show1RMExplanation() {
        AlertDialog.Builder(this)
            .setTitle("About 1RM Projection")
            .setMessage("Estimated using the Epley formula: 1RM = weight × (1 + reps ÷ 30)\n\n" +
                    "⚠️ This is just an estimate and can vary significantly based on rep count.\n\n" +
                    "💡 Tip: Pick a consistent rep range (like 3-5 or 8-10 reps) and track progress within that range for more meaningful comparisons.")
            .setPositiveButton("Got it") { dialog, _ -> dialog.dismiss() }
            .show()
    }

    private fun showTrendExplanation() {
        AlertDialog.Builder(this)
            .setTitle("How Trend is Calculated")
            .setMessage("Compares average weight from the first half of your workouts to the second half.\n\n" +
                    "Shows if you're progressing (↑ green) or regressing (↓ red) over the selected time period.")
            .setPositiveButton("Got it") { dialog, _ -> dialog.dismiss() }
            .show()
    }

    private fun showChartDataExplanation() {
        AlertDialog.Builder(this)
            .setTitle("Chart Data")
            .setMessage("Each point on the chart shows your best set from that workout.\n\n" +
                    "For workouts with multiple sets, the set with the highest estimated 1RM is plotted.")
            .setPositiveButton("Got it") { dialog, _ -> dialog.dismiss() }
            .show()
    }

    data class DataPoint(
        val date: Long,
        val weight: Float,
        val reps: Int
    )
}