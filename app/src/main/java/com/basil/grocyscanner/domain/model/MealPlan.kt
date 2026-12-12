package com.basil.grocyscanner.domain.model

import java.time.LocalDate
import java.time.LocalTime

/** One week of Grocy's meal planner, every day present even when nothing is planned. */
data class MealPlanWeek(
    val start: LocalDate,
    val days: List<MealPlanDay>,
    // Grocy's named meal plan sections (Breakfast, Dinner...), in its order: user config
    val sections: List<MealPlanSection> = emptyList(),
    // The day before [start], read for its meals nobody marked done
    val dayBefore: MealPlanDay? = null,
) {
    val mealCount: Int get() = days.sumOf { day -> day.sections.sumOf { it.entries.size } }

    /** The day before's meals that aren't marked done. */
    val unfinishedBefore: List<MealPlanEntry>
        get() = dayBefore?.sections.orEmpty().flatMap { it.entries }.filter { !it.done }

    /**
     * The first meal from [today] on with nothing planned: a section of a day, or a whole
     * empty day when Grocy has no sections. Today's meals whose time has gone by are skipped.
     */
    fun nextOpenMeal(today: LocalDate, now: LocalTime): MealSlot? = openMeals(today, now).firstOrNull()

    /** Every meal [nextOpenMeal] could give, in order: the first, then the next, and so on. */
    fun openMeals(today: LocalDate, now: LocalTime): Sequence<MealSlot> = sequence {
        days.filter { !it.date.isBefore(today) }.forEach { day ->
            if (sections.isEmpty()) {
                if (day.isEmpty) yield(MealSlot(day.date, null))
                return@forEach
            }
            sections.forEach { section ->
                val time = section.timeInfo?.let(::parseMealTime)
                val past = day.date == today && time != null && now.isAfter(time)
                val planned = day.sections.any { it.id == section.id && it.entries.isNotEmpty() }
                if (!past && !planned) yield(MealSlot(day.date, section))
            }
        }
    }
}

/** A meal with nothing in it yet: [section] of [date], or the whole day when null. */
data class MealSlot(val date: LocalDate, val section: MealPlanSection?)

// Grocy's time info is free text; "18:00", "6:30 pm" and "7pm" all read as a time
internal fun parseMealTime(text: String): LocalTime? {
    val match = Regex("""(\d{1,2})(?::(\d{2}))?\s*([ap])?\.?m?\b""", RegexOption.IGNORE_CASE).find(text) ?: return null
    var hour = match.groupValues[1].toInt()
    val minute = match.groupValues[2].ifEmpty { "0" }.toInt()
    val half = match.groupValues[3].lowercase()
    // A bare number with no minutes or am/pm isn't a time
    if (match.groupValues[2].isEmpty() && half.isEmpty()) return null
    if (half == "p" && hour < 12) hour += 12
    if (half == "a" && hour == 12) hour = 0
    if (hour > 23 || minute > 59) return null
    return LocalTime.of(hour, minute)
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
    // Grocy's section id; null holds entries without a named section
    val id: Int? = null,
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
    // The AI Generated userfield: Basil's meal ideas (Gemini) came up with it
    val aiGenerated: Boolean = false,
    // Where it is in the plan, for moving it
    val day: LocalDate? = null,
    val sectionId: Int? = null,
)

/** What made it into Grocy when a meal idea was planned. */
data class MealPlanIdeaOutcome(
    // In the Instructions userfield, or in the note on a Grocy without it
    val instructionsSaved: Boolean,
    val pictureSaved: Boolean,
)
