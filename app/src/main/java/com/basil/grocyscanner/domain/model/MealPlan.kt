package com.basil.grocyscanner.domain.model

import java.time.LocalDate

/** One week of Grocy's meal planner, every day present even when nothing is planned. */
data class MealPlanWeek(
    val start: LocalDate,
    val days: List<MealPlanDay>,
    // Grocy's named meal plan sections (Breakfast, Dinner...), in its order: user config
    val sections: List<MealPlanSection> = emptyList(),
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

data class MealPlanSection(
    val id: Int,
    val name: String,
    val timeInfo: String?,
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
    // A note's Instructions userfield, e.g. a meal idea's steps
    val instructions: String? = null,
)

/** What made it into Grocy when a meal idea was planned. */
data class MealPlanIdeaOutcome(
    // In the Instructions userfield, or in the note on a Grocy without it
    val instructionsSaved: Boolean,
    val pictureSaved: Boolean,
)
