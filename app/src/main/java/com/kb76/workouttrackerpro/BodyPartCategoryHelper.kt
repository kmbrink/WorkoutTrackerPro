package com.kb76.workouttrackerpro

/**
 * Helper for mapping body parts to anatomical categories
 */
object BodyPartCategoryHelper {

    private val categoryMapping = mapOf(
        // Arms
        "Biceps" to "Arms",
        "Triceps" to "Arms",
        "Forearms" to "Arms",

        // Back
        "Back" to "Back",
        "Lats" to "Back",
        "Traps" to "Back",

        // Chest
        "Chest" to "Chest",

        // Shoulders
        "Shoulders" to "Shoulders",
        "Front Delts" to "Shoulders",
        "Side Delts" to "Shoulders",
        "Rear Delts" to "Shoulders",
        "Delts" to "Shoulders",

        // Legs
        "Quads" to "Legs",
        "Hamstrings" to "Legs",
        "Glutes" to "Legs",
        "Calves" to "Legs",

        // Core
        "Core" to "Core",
        "Abs" to "Core",
        "Obliques" to "Core"
    )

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
     * Get the category for a body part name
     */
    fun getCategory(bodyPartName: String): String {
        return categoryMapping[bodyPartName] ?: "Other"
    }

    /**
     * Comparator for sorting categories
     */
    val categoryComparator: Comparator<String> = compareBy { categoryOrder[it] ?: 99 }

    /**
     * Group body parts by category
     */
    fun groupByCategory(bodyParts: List<BodyPart>): Map<String, List<BodyPart>> {
        return bodyParts
            .groupBy { getCategory(it.name) }
            .toSortedMap(categoryComparator)
    }
}