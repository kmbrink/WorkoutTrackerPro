package com.kb76.workouttrackerpro

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.ValueFormatter
import com.github.mikephil.charting.listener.OnChartValueSelectedListener
import com.github.mikephil.charting.highlight.Highlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import android.content.Intent

class ExerciseProgressActivity : AppCompatActivity() {

    private lateinit var chart: LineChart
    private lateinit var exerciseSelectButton: Button
    private lateinit var repFilterSpinner: Spinner
    private lateinit var timePeriodSpinner: Spinner
    private lateinit var viewWeightButton: TextView
    private lateinit var viewPercentBWButton: TextView
    private lateinit var bwLiftCheckbox: CheckBox
    private lateinit var statsContainer: View
    private lateinit var maxOneRmValueText: TextView
    private lateinit var oneRmInfoIcon: TextView
    private lateinit var prValueText: TextView
    private lateinit var trendValueText: TextView
    private lateinit var trendInfoIcon: TextView
    private lateinit var chartInfoIcon: TextView
    private lateinit var frequencyValueText: TextView

    private lateinit var db: WorkoutDatabase
    private var allExercises = listOf<ExerciseName>()
    private val expandedCategories = mutableSetOf<String>()
    private var currentExercise: String = ""
    private var currentExerciseName: ExerciseName? = null
    private var currentRepFilterMin: Int = 1
    private var currentRepFilterMax: Int? = null // null means no max (e.g., "1+ Reps")
    private var currentDaysPeriod: Int = -1 // -1 = all time
    private var isBodyweightPercentView: Boolean = false // Toggle between 1RM (false) and BW% (true)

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
        exerciseSelectButton = findViewById(R.id.exerciseSelectButton)
        repFilterSpinner = findViewById(R.id.repFilterSpinner)
        timePeriodSpinner = findViewById(R.id.timePeriodSpinner)
        viewWeightButton = findViewById(R.id.viewWeightButton)
        viewPercentBWButton = findViewById(R.id.viewPercentBWButton)
        bwLiftCheckbox = findViewById(R.id.bwLiftCheckbox)
        statsContainer = findViewById(R.id.statsContainer)
        maxOneRmValueText = findViewById(R.id.maxOneRmValueText)
        oneRmInfoIcon = findViewById(R.id.oneRmInfoIcon)
        prValueText = findViewById(R.id.prValueText)
        trendValueText = findViewById(R.id.trendValueText)
        trendInfoIcon = findViewById(R.id.trendInfoIcon)
        chartInfoIcon = findViewById(R.id.chartInfoIcon)
        frequencyValueText = findViewById(R.id.frequencyValueText)

        // Setup toggle buttons
        viewWeightButton.setOnClickListener {
            if (isBodyweightPercentView) {
                isBodyweightPercentView = false
                updateToggleButtonStyles()
                updateChart()
            }
        }

        viewPercentBWButton.setOnClickListener {
            if (!isBodyweightPercentView) {
                isBodyweightPercentView = true
                updateToggleButtonStyles()
                updateChart()
            }
        }

        bwLiftCheckbox.setOnCheckedChangeListener { _, isChecked ->
            // TODO: Filter to only show BW exercises when checked
            // For now, just update the chart
            // Save checkbox state for this exercise
            val prefs = getSharedPreferences("ExerciseProgressPrefs", MODE_PRIVATE)
            prefs.edit().putBoolean("bw_lift_$currentExercise", isChecked).apply()

            updateChart()
        }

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
        setupSpinners()

        updateToggleButtonStyles()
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

    private fun updateToggleButtonStyles() {
        if (isBodyweightPercentView) {
            // % BW selected
            viewWeightButton.setBackgroundColor(0xFFE0E0E0.toInt())
            viewWeightButton.setTextColor(0xFF666666.toInt())
            viewWeightButton.setTypeface(null, android.graphics.Typeface.NORMAL)

            viewPercentBWButton.setBackgroundColor(0xFF2196F3.toInt())
            viewPercentBWButton.setTextColor(0xFFFFFFFF.toInt())
            viewPercentBWButton.setTypeface(null, android.graphics.Typeface.BOLD)
        } else {
            // Weight selected
            viewWeightButton.setBackgroundColor(0xFF2196F3.toInt())
            viewWeightButton.setTextColor(0xFFFFFFFF.toInt())
            viewWeightButton.setTypeface(null, android.graphics.Typeface.BOLD)

            viewPercentBWButton.setBackgroundColor(0xFFE0E0E0.toInt())
            viewPercentBWButton.setTextColor(0xFF666666.toInt())
            viewPercentBWButton.setTypeface(null, android.graphics.Typeface.NORMAL)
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
                textColor = Color.GRAY
                // Granularity will be dynamic based on data
            }

            // Left Y-axis (weight in lbs OR bodyweight %)
            axisLeft.apply {
                setDrawGridLines(true)
                textColor = Color.GRAY
                axisMinimum = 0f
            }

            // Right Y-axis (disable by default)
            axisRight.isEnabled = false

            // Legend
            legend.apply {
                isEnabled = true
                textColor = Color.GRAY
                textSize = 12f
                form = com.github.mikephil.charting.components.Legend.LegendForm.LINE
                formSize = 16f
                xEntrySpace = 12f
            }
        }
    }

    private fun setupSpinners() {
        // Set initial button text
        exerciseSelectButton.text = "Loading..."

        // Load exercises and setup button
        lifecycleScope.launch {
            val exerciseNames = withContext(Dispatchers.IO) {
                db.workoutDao().getAllExerciseNamesSync()
            }
            allExercises = exerciseNames.sortedWith(ExerciseSortHelper.exerciseComparator)

            // Set initial exercise from intent or default to first
            val exerciseName = intent.getStringExtra("EXERCISE_NAME")
            if (exerciseName != null && allExercises.any { it.fullName == exerciseName }) {
                selectExercise(exerciseName)
            } else if (allExercises.isNotEmpty()) {
                selectExercise(allExercises.first().fullName)
            } else {
                // No exercises found
                exerciseSelectButton.text = "No exercises found"
            }

            // Setup button click listener
            exerciseSelectButton.setOnClickListener {
                showExerciseSelectionDialog()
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
                    0 -> { currentRepFilterMin = 1; currentRepFilterMax = null }
                    1 -> { currentRepFilterMin = 3; currentRepFilterMax = null }
                    2 -> { currentRepFilterMin = 5; currentRepFilterMax = null }
                    3 -> { currentRepFilterMin = 8; currentRepFilterMax = null }
                    4 -> { currentRepFilterMin = 10; currentRepFilterMax = null }
                    5 -> { currentRepFilterMin = 3; currentRepFilterMax = 5 }
                    6 -> { currentRepFilterMin = 5; currentRepFilterMax = 8 }
                    7 -> { currentRepFilterMin = 8; currentRepFilterMax = 10 }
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

        // Set initial time period from intent or default to All Time
        val initialDays = intent.getIntExtra("DAYS_PERIOD", -1)
        val timePosition = when(initialDays) {
            30 -> 0
            90 -> 1
            180 -> 2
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

        val isBodyweightExercise = currentExerciseName?.isBodyweightExercise ?: false
        val isBWLiftMode = bwLiftCheckbox.isChecked && isBodyweightExercise

        lifecycleScope.launch {
            val dataPoints = withContext(Dispatchers.IO) {
                loadExerciseData(currentExercise, currentRepFilterMin, currentRepFilterMax, currentDaysPeriod, isBodyweightExercise)
            }

            if (dataPoints.isEmpty()) {
                statsContainer.visibility = View.GONE
                chart.clear()
                chart.invalidate()
                return@launch
            }

            statsContainer.visibility = View.VISIBLE

            // Get first date for X-axis scaling
            val firstDate = dataPoints.first().date
            val millisecondsPerDay = 24 * 60 * 60 * 1000L

            // Create chart entries based on view mode
            val actualWeightEntries = mutableListOf<Entry>()
            val estimated1RMEntries = mutableListOf<Entry>()

            dataPoints.forEach { point ->
                // Calculate X value as days since first workout (for proper date spacing)
                val daysSinceFirst = ((point.date - firstDate).toFloat() / millisecondsPerDay)

                if (isBodyweightPercentView) {
                    // BW% View - show as percentage of bodyweight
                    if (point.bodyweight != null && point.bodyweight > 0) {
                        val displayWeight = point.displayWeight  // This is added weight only for bodyweight exercises
                        val totalWeight = if (isBodyweightExercise) {
                            point.bodyweight + displayWeight
                        } else {
                            displayWeight
                        }
                        val estimated1RM = calculate1RM(totalWeight, point.reps)

                        // When BW Lift is checked, show added weight as % of BW
                        if (isBWLiftMode) {
                            actualWeightEntries.add(Entry(daysSinceFirst, (displayWeight / point.bodyweight) * 100))
                            val added1RM = estimated1RM - point.bodyweight
                            estimated1RMEntries.add(Entry(daysSinceFirst, (added1RM / point.bodyweight) * 100))
                        } else {
                            actualWeightEntries.add(Entry(daysSinceFirst, (totalWeight / point.bodyweight) * 100))
                            estimated1RMEntries.add(Entry(daysSinceFirst, (estimated1RM / point.bodyweight) * 100))
                        }
                    }
                } else {
                    // Weight View - show absolute values in lbs
                    val displayWeight = point.displayWeight
                    val totalWeight = if (isBodyweightExercise && point.bodyweight != null) {
                        point.bodyweight + displayWeight
                    } else {
                        displayWeight
                    }

                    // When BW Lift is checked, show only added weight (zero baseline = bodyweight)
                    if (isBWLiftMode) {
                        actualWeightEntries.add(Entry(daysSinceFirst, displayWeight))
                        val estimated1RM = calculate1RM(totalWeight, point.reps)
                        val added1RM = if (point.bodyweight != null) estimated1RM - point.bodyweight else estimated1RM
                        estimated1RMEntries.add(Entry(daysSinceFirst, added1RM))
                    } else {
                        actualWeightEntries.add(Entry(daysSinceFirst, totalWeight))
                        val estimated1RM = calculate1RM(totalWeight, point.reps)
                        estimated1RMEntries.add(Entry(daysSinceFirst, estimated1RM))
                    }
                }
            }

            // Create datasets with dynamic labels
            val actualWeightLabel = when {
                isBWLiftMode && isBodyweightPercentView -> "Added Weight (% BW)"
                isBWLiftMode -> "Added Weight"
                isBodyweightPercentView -> "Actual Weight (% BW)"
                else -> "Actual Weight"
            }

            val estimated1RMLabel = when {
                isBWLiftMode && isBodyweightPercentView -> "Added 1RM (% BW)"
                isBWLiftMode -> "Added 1RM"
                isBodyweightPercentView -> "Estimated 1RM (% BW)"
                else -> "Estimated 1RM"
            }

            val actualDataSet = LineDataSet(actualWeightEntries, actualWeightLabel).apply {
                color = Color.parseColor("#2196F3") // Blue
                setCircleColor(Color.parseColor("#2196F3"))
                lineWidth = 2f
                circleRadius = 5f

                // Show rep numbers only when there are 15 or fewer data points
                if (dataPoints.size <= 15) {
                    setDrawValues(true)
                    valueTextSize = 10f
                    valueTextColor = Color.parseColor("#2196F3")

                    // Custom formatter to show reps instead of weight
                    valueFormatter = object : ValueFormatter() {
                        override fun getPointLabel(entry: Entry?): String {
                            if (entry != null) {
                                // Find matching data point by date (X value = days since first)
                                val millisecondsPerDay = 24 * 60 * 60 * 1000L
                                val targetDate = firstDate + (entry.x * millisecondsPerDay).toLong()
                                val matchingPoint = dataPoints.find {
                                    kotlin.math.abs(it.date - targetDate) < millisecondsPerDay / 2
                                }
                                return matchingPoint?.reps?.toString() ?: ""
                            }
                            return ""
                        }
                    }
                } else {
                    setDrawValues(false)
                }

                mode = LineDataSet.Mode.LINEAR
                axisDependency = com.github.mikephil.charting.components.YAxis.AxisDependency.LEFT
            }

            val estimated1RMDataSet = LineDataSet(estimated1RMEntries, estimated1RMLabel).apply {
                color = Color.parseColor("#FF9800") // Orange
                setCircleColor(Color.parseColor("#FF9800"))
                lineWidth = 2f
                circleRadius = 4f
                setDrawValues(false)
                mode = LineDataSet.Mode.LINEAR
                enableDashedLine(10f, 5f, 0f)
                axisDependency = com.github.mikephil.charting.components.YAxis.AxisDependency.LEFT
            }

            // Calculate linear trend line for 1RM
            val trendLineEntries = calculateLinearTrendLine(estimated1RMEntries)
            val trendLineDataSet = LineDataSet(trendLineEntries, "1RM Trend").apply {
                color = Color.parseColor("#4CAF50") // Green
                lineWidth = 1.5f
                setDrawCircles(false)
                setDrawValues(false)
                mode = LineDataSet.Mode.LINEAR
                enableDashedLine(10f, 5f, 0f)
                axisDependency = com.github.mikephil.charting.components.YAxis.AxisDependency.LEFT
            }

            val dataSets = mutableListOf<com.github.mikephil.charting.interfaces.datasets.ILineDataSet>(
                actualDataSet, estimated1RMDataSet, trendLineDataSet
            )

            val lineData = LineData(dataSets)
            chart.data = lineData

            // Update Y-axis (zero baseline shifts when BW Lift is checked - 0 = bodyweight only)
            chart.axisLeft.apply {
                setDrawLabels(true)
                axisMinimum = 0f  // Zero baseline
            }

            // Format X-axis with dates - skip labels when there are too many points
            chart.xAxis.valueFormatter = object : ValueFormatter() {
                private val dateFormat = SimpleDateFormat("MMM dd", Locale.getDefault())
                private val millisecondsPerDay = 24 * 60 * 60 * 1000L

                override fun getFormattedValue(value: Float): String {
                    // Convert days since first workout back to actual date
                    val dateMillis = firstDate + (value * millisecondsPerDay).toLong()
                    return dateFormat.format(Date(dateMillis))
                }
            }

            // Smart label count - show fewer labels when there are many data points
            chart.xAxis.apply {
                setLabelCount(when {
                    dataPoints.size <= 5 -> dataPoints.size
                    dataPoints.size <= 10 -> 5
                    dataPoints.size <= 20 -> 6
                    else -> 8
                }, false)
            }

            // Add click listener to navigate to workout
            chart.setOnChartValueSelectedListener(object : OnChartValueSelectedListener {
                override fun onValueSelected(e: Entry?, h: Highlight?) {
                    if (e != null) {
                        // Find matching data point by date (X value = days since first)
                        val millisecondsPerDay = 24 * 60 * 60 * 1000L
                        val targetDate = firstDate + (e.x * millisecondsPerDay).toLong()
                        val matchingPoint = dataPoints.find {
                            kotlin.math.abs(it.date - targetDate) < millisecondsPerDay / 2
                        }

                        if (matchingPoint != null && matchingPoint.workoutId != -1L) {
                            // Navigate to the workout
                            val intent = Intent(this@ExerciseProgressActivity, WorkoutDetailActivity::class.java)
                            intent.putExtra("WORKOUT_ID", matchingPoint.workoutId)
                            startActivity(intent)
                        }
                    }
                }

                override fun onNothingSelected() {
                    // Do nothing
                }
            })

            chart.invalidate()

            // Update stats with BW Lift mode
            updateStats(dataPoints, isBodyweightExercise, isBWLiftMode)
        }
    }


    private suspend fun loadExerciseData(
        exerciseName: String,
        minReps: Int,
        maxReps: Int?,
        daysPeriod: Int,
        isBodyweightExercise: Boolean
    ): List<DataPoint> {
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
                        // Only include working, myoreps, and dropset (exclude warmup, partial, negative)
                        (set.setType == "working" || set.setType == "myoreps" || set.setType == "dropset") &&
                                // Filter by rep range
                                if (maxReps != null) {
                                    set.reps >= minReps && set.reps <= maxReps
                                } else {
                                    set.reps >= minReps
                                }
                    }
                    .maxByOrNull { set ->
                        // Calculate 1RM for THIS specific set's weight and reps
                        val totalWeight = if (isBodyweightExercise && workout.bodyweight != null) {
                            workout.bodyweight + set.weight
                        } else {
                            set.weight
                        }
                        calculate1RM(totalWeight, set.reps)
                    }

                if (bestSet != null) {
                    // Store display weight (for bodyweight exercises, this is just the added weight)
                    dataPoints.add(DataPoint(
                        date = workout.date,
                        displayWeight = bestSet.weight,  // Added weight only
                        reps = bestSet.reps,
                        bodyweight = workout.bodyweight,  // May be null
                        workoutId = workout.id,
                        setId = bestSet.id
                    ))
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

    private fun updateStats(dataPoints: List<DataPoint>, isBodyweightExercise: Boolean, isBWLiftMode: Boolean = false) {
        if (dataPoints.isEmpty()) return

        // Calculate 1RMs for all points
        val oneRMs = dataPoints.map { point ->
            val totalWeight = if (isBodyweightExercise && point.bodyweight != null) {
                point.bodyweight + point.displayWeight
            } else {
                point.displayWeight
            }
            calculate1RM(totalWeight, point.reps)
        }

        // Max 1RM - find highest 1RM, use LATEST occurrence if tied
        val max1RM = oneRMs.maxOrNull() ?: 0f
        val maxIndex = oneRMs.indexOfLast { it == max1RM }  // indexOfLast gives most recent

        // Get the set that achieved this max 1RM
        val max1RMPoint = if (maxIndex >= 0) dataPoints[maxIndex] else null

        maxOneRmValueText.text = when {
            isBWLiftMode && isBodyweightPercentView && dataPoints.firstOrNull()?.bodyweight != null -> {
                val avgBW = dataPoints.mapNotNull { it.bodyweight }.average().toFloat()
                val added1RM = max1RM - avgBW
                val setInfo = if (max1RMPoint != null) " (${max1RMPoint.reps}@%.1f)".format(max1RMPoint.displayWeight) else ""
                "%.1f%% BW".format((added1RM / avgBW) * 100) + setInfo
            }
            isBWLiftMode && dataPoints.firstOrNull()?.bodyweight != null -> {
                val avgBW = dataPoints.mapNotNull { it.bodyweight }.average().toFloat()
                val added1RM = max1RM - avgBW
                val setInfo = if (max1RMPoint != null) " (${max1RMPoint.reps}@%.1f)".format(max1RMPoint.displayWeight) else ""
                "%.1f lbs".format(added1RM) + setInfo
            }
            isBodyweightPercentView && dataPoints.firstOrNull()?.bodyweight != null -> {
                val avgBW = dataPoints.mapNotNull { it.bodyweight }.average().toFloat()
                val totalWeight = if (max1RMPoint != null && isBodyweightExercise && max1RMPoint.bodyweight != null) {
                    max1RMPoint.bodyweight + max1RMPoint.displayWeight
                } else {
                    max1RMPoint?.displayWeight ?: 0f
                }
                val setInfo = if (max1RMPoint != null) " (${max1RMPoint.reps}@%.1f)".format(totalWeight) else ""
                "%.1f%% BW".format((max1RM / avgBW) * 100) + setInfo
            }
            else -> {
                val totalWeight = if (max1RMPoint != null && isBodyweightExercise && max1RMPoint.bodyweight != null) {
                    max1RMPoint.bodyweight + max1RMPoint.displayWeight
                } else {
                    max1RMPoint?.displayWeight ?: 0f
                }
                val setInfo = if (max1RMPoint != null) " (${max1RMPoint.reps}@%.1f)".format(totalWeight) else ""
                "%.1f lbs".format(max1RM) + setInfo
            }
        }

        // PR (Max Actual Weight) - highest weight, then most reps if tied
        val prPoint = dataPoints.maxWithOrNull(compareBy<DataPoint> { point ->
            if (isBodyweightExercise && point.bodyweight != null) {
                point.bodyweight + point.displayWeight
            } else {
                point.displayWeight
            }
        }.thenBy { it.reps })

        if (prPoint != null) {
            val totalWeight = if (isBodyweightExercise && prPoint.bodyweight != null) {
                prPoint.bodyweight + prPoint.displayWeight
            } else {
                prPoint.displayWeight
            }

            // In BW Lift mode, show added weight only
            val displayWeight = if (isBWLiftMode && prPoint.bodyweight != null) {
                prPoint.displayWeight
            } else {
                totalWeight
            }
            prValueText.text = String.format("%d @ %.1f lbs", prPoint.reps, displayWeight)
        } else {
            prValueText.text = "-"
        }

        // Trend - split data and compare max e1RM from each half
        val trend = if (dataPoints.size >= 4) {
            val dateRangeDays = (dataPoints.last().date - dataPoints.first().date) / (1000 * 60 * 60 * 24)

            val (olderPoints, recentPoints) = if (dateRangeDays <= 10) {
                // Short span (≤10 days) - use workout count split
                val splitPoint = dataPoints.size / 2
                Pair(
                    dataPoints.take(splitPoint),
                    dataPoints.drop(splitPoint)
                )
            } else {
                // Longer span (>10 days) - use time-based split to handle uneven frequency
                val midpointDate = dataPoints.first().date + (dateRangeDays * 1000 * 60 * 60 * 24) / 2
                Pair(
                    dataPoints.filter { it.date <= midpointDate },
                    dataPoints.filter { it.date > midpointDate }
                )
            }

            // Calculate max e1RM from each half
            if (olderPoints.isNotEmpty() && recentPoints.isNotEmpty()) {
                val recentMax = recentPoints.maxOf { point ->
                    val totalWeight = if (isBodyweightExercise && point.bodyweight != null) {
                        point.bodyweight + point.displayWeight
                    } else {
                        point.displayWeight
                    }
                    calculate1RM(totalWeight, point.reps)
                }

                val olderMax = olderPoints.maxOf { point ->
                    val totalWeight = if (isBodyweightExercise && point.bodyweight != null) {
                        point.bodyweight + point.displayWeight
                    } else {
                        point.displayWeight
                    }
                    calculate1RM(totalWeight, point.reps)
                }

                val percentChange = ((recentMax - olderMax) / olderMax * 100)
                if (percentChange > 0) {
                    trendValueText.setTextColor(Color.parseColor("#4CAF50"))
                    "↑ %.1f%%".format(percentChange)
                } else {
                    trendValueText.setTextColor(Color.parseColor("#F44336"))
                    "↓ %.1f%%".format(Math.abs(percentChange))
                }
            } else {
                "Not enough data"
            }
        } else {
            "Not enough data"
        }
        trendValueText.text = trend

        // Frequency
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
            .setTitle("About Your Stats")
            .setMessage("📊 Max 1RM Projection: Estimated using the Epley formula: 1RM = weight × (1 + reps ÷ 30)\n" +
                    "Shows your highest estimated 1RM and the most recent set that achieved it.\n\n" +
                    "💪 Max Actual Weight: Your heaviest weight lifted (prioritizes weight over reps).\n" +
                    "If tied on weight, shows the set with more reps.\n\n" +
                    "⚠️ The 1RM estimate can vary significantly based on rep count.\n\n" +
                    "💡 Tip: Pick a consistent rep range (like 3-5 or 8-10 reps) and track progress within that range for more meaningful comparisons.\n\n" +
                    "For bodyweight exercises: Total weight = Your bodyweight + added weight (plates, vest, etc.)")
            .setPositiveButton("Got it") { dialog, _ -> dialog.dismiss() }
            .show()
    }

    private fun showTrendExplanation() {
        AlertDialog.Builder(this)
            .setTitle("How Trend is Calculated")
            .setMessage("Compares max 1RM from the first half of your workouts to the second half.\n\n" +
                    "Shows if your peak performance is improving (↑ green) or declining (↓ red) over the selected time period.")
            .setPositiveButton("Got it") { dialog, _ -> dialog.dismiss() }
            .show()
    }

    private fun showChartDataExplanation() {
        AlertDialog.Builder(this)
            .setTitle("Chart Data")
            .setMessage("Each point on the chart shows your best set from that workout.\n\n" +
                    "For workouts with multiple sets, the set with the highest estimated 1RM is plotted.\n\n" +
                    "Toggle between '1RM View' (absolute pounds) and 'BW% View' (as percentage of bodyweight).")
            .setPositiveButton("Got it") { dialog, _ -> dialog.dismiss() }
            .show()
    }

    private fun selectExercise(exerciseName: String) {
        currentExercise = exerciseName

        // Ensure button text is set on main thread
        runOnUiThread {
            exerciseSelectButton.text = exerciseName
        }

        // Load saved BW lift checkbox state for this exercise
        val prefs = getSharedPreferences("ExerciseProgressPrefs", MODE_PRIVATE)
        val savedCheckboxState = prefs.getBoolean("bw_lift_$currentExercise", false)

        // Temporarily remove listener to prevent double updateChart call
        bwLiftCheckbox.setOnCheckedChangeListener(null)
        bwLiftCheckbox.isChecked = savedCheckboxState
        // Re-attach listener
        bwLiftCheckbox.setOnCheckedChangeListener { _, isChecked ->
            val prefs = getSharedPreferences("ExerciseProgressPrefs", MODE_PRIVATE)
            prefs.edit().putBoolean("bw_lift_$currentExercise", isChecked).apply()
            updateChart()
        }

        // Load exercise name info
        lifecycleScope.launch {
            currentExerciseName = withContext(Dispatchers.IO) {
                db.workoutDao().getExerciseNameByName(currentExercise)
            }
            updateChart()
        }
    }

    private fun showExerciseSelectionDialog() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_exercise_selection, null)
        val recyclerView = dialogView.findViewById<RecyclerView>(R.id.exercisesRecyclerView)
        val cancelButton = dialogView.findViewById<TextView>(R.id.btnCancel)
        recyclerView.layoutManager = LinearLayoutManager(this)

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .create()

        cancelButton.setOnClickListener {
            dialog.dismiss()
        }

        val displayItems = buildDisplayItems()
        val adapter = ExerciseSelectorAdapter(
            items = displayItems,
            onCategoryClick = { category ->
                if (expandedCategories.contains(category)) {
                    expandedCategories.remove(category)
                } else {
                    expandedCategories.add(category)
                }
                val updatedItems = buildDisplayItems()
                (recyclerView.adapter as? ExerciseSelectorAdapter)?.updateItems(updatedItems)
            },
            onExerciseClick = { exercise ->
                selectExercise(exercise.fullName)
                dialog.dismiss()
            }
        )
        recyclerView.adapter = adapter
        dialog.show()
    }

    private fun buildDisplayItems(): List<DisplayItem> {
        val items = mutableListOf<DisplayItem>()

        // Group exercises by category and sort by custom order
        val exercisesByCategory = allExercises
            .groupBy { it.category }
            .toSortedMap(CategoryOrderHelper.categoryComparator)

        exercisesByCategory.forEach { (category, exercises) ->
            items.add(DisplayItem.Category(
                name = category,
                isExpanded = expandedCategories.contains(category)
            ))

            if (expandedCategories.contains(category)) {
                exercises.forEach { exercise ->
                    items.add(DisplayItem.Exercise(exercise = exercise))
                }
            }
        }

        return items
    }

    sealed class DisplayItem {
        data class Category(
            val name: String,
            val isExpanded: Boolean
        ) : DisplayItem()

        data class Exercise(
            val exercise: ExerciseName
        ) : DisplayItem()
    }

    class ExerciseSelectorAdapter(
        private var items: List<DisplayItem>,
        private val onCategoryClick: (String) -> Unit,
        private val onExerciseClick: (ExerciseName) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        companion object {
            private const val TYPE_CATEGORY = 0
            private const val TYPE_EXERCISE = 1
        }

        fun updateItems(newItems: List<DisplayItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int): Int {
            return when (items[position]) {
                is DisplayItem.Category -> TYPE_CATEGORY
                is DisplayItem.Exercise -> TYPE_EXERCISE
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            return when (viewType) {
                TYPE_CATEGORY -> {
                    val view = LayoutInflater.from(parent.context)
                        .inflate(R.layout.item_lift_category, parent, false)
                    CategoryViewHolder(view)
                }
                else -> {
                    val view = LayoutInflater.from(parent.context)
                        .inflate(R.layout.item_exercise, parent, false)
                    ExerciseViewHolder(view)
                }
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val item = items[position]) {
                is DisplayItem.Category -> {
                    (holder as CategoryViewHolder).bind(item, onCategoryClick)
                }
                is DisplayItem.Exercise -> {
                    (holder as ExerciseViewHolder).bind(item.exercise, onExerciseClick)
                }
            }
        }

        override fun getItemCount() = items.size

        class CategoryViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            private val categoryName: TextView = view.findViewById(R.id.categoryName)
            private val expandIcon: TextView = view.findViewById(R.id.expandIcon)

            fun bind(category: DisplayItem.Category, onClick: (String) -> Unit) {
                categoryName.text = category.name
                expandIcon.text = if (category.isExpanded) "▾" else "▸"

                itemView.setOnClickListener {
                    onClick(category.name)
                }
            }
        }

        class ExerciseViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            private val exerciseName: TextView = view.findViewById(R.id.exerciseName)
            private val exerciseBodyParts: TextView = view.findViewById(R.id.exerciseBodyParts)

            fun bind(exercise: ExerciseName, onClick: (ExerciseName) -> Unit) {
                exerciseName.text = exercise.fullName
                // Hide body parts in this selector - just show exercise name
                exerciseBodyParts.visibility = View.GONE

                itemView.setOnClickListener {
                    onClick(exercise)
                }
            }
        }
    }

    data class DataPoint(
        val date: Long,
        val displayWeight: Float,  // For bodyweight exercises, this is ONLY the added weight
        val reps: Int,
        val bodyweight: Float? = null,  // User's bodyweight on this date (may be null)
        val workoutId: Long = -1,  // ID of the workout
        val setId: Long = -1  // ID of the specific set
    )
}