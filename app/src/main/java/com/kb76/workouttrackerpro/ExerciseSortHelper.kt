package com.kb76.workouttrackerpro

/**
 * Helper object for consistent exercise sorting across the app.
 *
 * Sorting rules:
 * 1. Categories: Alphabetical (Arms, Back, Chest, Legs, Shoulders)
 * 2. EXCEPT: "Core" and "Other" always at the bottom
 * 3. Within each category: Alphabetical by exercise name
 */
object ExerciseSortHelper {

    /**
     * Get sort priority for a category.
     * Lower numbers appear first.
     */
    private fun getCategorySortOrder(category: String): Int {
        return when (category.lowercase()) {
            "core" -> 100   // Near bottom
            "other" -> 101  // At bottom
            else -> 0       // Alphabetical
        }
    }

    /**
     * Comparator for sorting ExerciseName objects.
     * Usage: exercises.sortedWith(ExerciseSortHelper.exerciseComparator)
     */
    val exerciseComparator = Comparator<ExerciseName> { e1, e2 ->
        val category1Priority = getCategorySortOrder(e1.category)
        val category2Priority = getCategorySortOrder(e2.category)

        when {
            // If different priority levels, sort by priority
            category1Priority != category2Priority ->
                category1Priority.compareTo(category2Priority)
            // Same priority level, sort by category name then exercise name
            else -> {
                val categoryCompare = e1.category.compareTo(e2.category, ignoreCase = true)
                if (categoryCompare != 0) categoryCompare
                else e1.fullName.compareTo(e2.fullName, ignoreCase = true)
            }
        }
    }

    /**
     * Comparator for sorting WorkoutDao.ExerciseNameCategory objects.
     * Usage: exercises.sortedWith(ExerciseSortHelper.exerciseNameCategoryComparator)
     */
    val exerciseNameCategoryComparator = Comparator<WorkoutDao.ExerciseNameCategory> { e1, e2 ->
        val category1Priority = getCategorySortOrder(e1.category)
        val category2Priority = getCategorySortOrder(e2.category)

        when {
            // If different priority levels, sort by priority
            category1Priority != category2Priority ->
                category1Priority.compareTo(category2Priority)
            // Same priority level, sort by category name then exercise name
            else -> {
                val categoryCompare = e1.category.compareTo(e2.category, ignoreCase = true)
                if (categoryCompare != 0) categoryCompare
                else e1.fullName.compareTo(e2.fullName, ignoreCase = true)
            }
        }
    }
}