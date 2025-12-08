package com.kb76.workouttrackerpro

/**
 * Helper for consistent category ordering across the app.
 * Puts Core and Other at the bottom of lists.
 */
object CategoryOrderHelper {

    private val categoryOrder = mapOf(
        "Chest" to 1,
        "Back" to 2,
        "Legs" to 3,
        "Shoulders" to 4,
        "Arms" to 5,
        "Core" to 6,
        "Other" to 7
    )

    /**
     * Comparator for sorting categories in the preferred order
     */
    val categoryComparator: Comparator<String> = compareBy { categoryOrder[it] ?: 99 }

    /**
     * Get the sort order for a category
     */
    fun getSortOrder(category: String): Int = categoryOrder[category] ?: 99
}