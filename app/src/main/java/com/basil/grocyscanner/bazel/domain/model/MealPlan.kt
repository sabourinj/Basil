package com.basil.grocyscanner.bazel.domain.model

import java.time.LocalDate

/** One week of Grocy's meal planner, every day present even when nothing is planned. */
data class MealPlanWeek(
    val start: LocalDate,
    val days: List<MealPlanDay>,
) {
    val mealCount: Int get() = days.sumOf { day -> day.sections.sumOf { it.entries.size } }
}

data class MealPlanDay(
    val date: LocalDate,
    // In Grocy's section order; a null section holds entries without one
    val sections: List<MealPlanSectionEntries>,
) {
    val isEmpty: Boolean get() = sections.isEmpty()
}

data class MealPlanSectionEntries(
    val name: String?,
    val timeInfo: String?,
    val entries: List<MealPlanEntry>,
)

enum class MealPlanKind { RECIPE, PRODUCT, NOTE }

data class MealPlanEntry(
    val id: Int,
    val kind: MealPlanKind,
    val title: String,
    // Servings for a recipe, amount and unit for a product, the note's own text is the title
    val detail: String?,
    val imageUrl: String?,
    // Recipes only: how many ingredients stock can't cover; 0 is everything on hand, null unknown
    val missingCount: Int?,
    val done: Boolean,
)
