package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.GrocyMealPlanEntryDto
import com.basil.grocyscanner.data.remote.GrocyMealPlanSectionDto
import com.basil.grocyscanner.data.remote.MealPlanMapper
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.MealRequest
import com.basil.grocyscanner.ui.screens.placeOpenMeals
import com.basil.grocyscanner.domain.model.parseMealTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class NextOpenMealTest {

    private val sunday = LocalDate.of(2026, 12, 6)
    private val sections = listOf(
        GrocyMealPlanSectionDto(id = 1, name = "Breakfast", sortNumber = 1, timeInfo = "08:00"),
        GrocyMealPlanSectionDto(id = 2, name = "Dinner", sortNumber = 2, timeInfo = "18:00"),
    )

    private fun note(id: Int, day: LocalDate, sectionId: Int?) =
        GrocyMealPlanEntryDto(id = id, day = day.toString(), type = "note", note = "Meal $id", sectionId = sectionId)

    private fun week(entries: List<GrocyMealPlanEntryDto>, withSections: Boolean = true) = MealPlanMapper.toWeek(
        start = sunday,
        entries = entries,
        sections = if (withSections) sections else emptyList(),
        recipes = emptyList(),
        fulfillment = emptyList(),
        products = emptyList(),
        quantityUnits = emptyList(),
        serverUrl = "",
    )

    @Test
    fun `the day before keeps its meals nobody marked done`() {
        val done = note(2, sunday.minusDays(1), 1).copy(done = 1)
        val w = week(listOf(note(1, sunday.minusDays(1), 2), done, note(3, sunday, 1)))
        assertEquals(sunday.minusDays(1), w.dayBefore?.date)
        assertEquals(listOf(1), w.unfinishedBefore.map { it.id })
        // The day before isn't one of the 7
        assertEquals(1, w.mealCount)
    }

    @Test
    fun `open meals come one after another`() {
        val today = sunday.plusDays(2)
        val open = week(listOf(note(1, today.plusDays(1), 1))).openMeals(today, LocalTime.of(12, 0)).take(2).toList()
        assertEquals(listOf(today to "Dinner", today.plusDays(1) to "Dinner"), open.map { it.date to it.section?.name })
    }

    @Test
    fun `leftovers and meal ideas take separate meals`() {
        val today = sunday.plusDays(2)
        val open = week(emptyList()).openMeals(today, LocalTime.of(12, 0)).take(2).toList()
        val chili = InventoryItem(id = "1", name = "Chili", category = ItemCategory.entries.first(), quantity = 1, unit = "", lowStockThreshold = 0, leftover = true)

        val both = placeOpenMeals(open) { listOf(chili) }
        assertEquals(listOf(listOf("Chili") to false, emptyList<String>() to true), both.map { c -> c.leftovers.map { it.name } to c.suggest })
        assertEquals(open, both.map { it.slot })

        // No leftovers: ideas stay in the first open meal
        assertEquals(listOf(open[0] to true), placeOpenMeals(open) { emptyList() }.map { it.slot to it.suggest })
        // Only one open meal: they share it
        val alone = placeOpenMeals(open.take(1)) { listOf(chili) }.single()
        assertEquals(true, alone.suggest && alone.leftovers.isNotEmpty())
    }

    @Test
    fun `today's meals that have gone by are skipped`() {
        val today = sunday.plusDays(2)
        val slot = week(emptyList()).nextOpenMeal(today, LocalTime.of(12, 0))
        assertEquals(today, slot?.date)
        assertEquals("Dinner", slot?.section?.name)
    }

    @Test
    fun `a planned meal is passed over for the next empty one`() {
        val today = sunday.plusDays(2)
        val slot = week(listOf(note(1, today, 2))).nextOpenMeal(today, LocalTime.of(12, 0))
        assertEquals(today.plusDays(1), slot?.date)
        assertEquals("Breakfast", slot?.section?.name)
    }

    @Test
    fun `without sections the next empty day is the slot`() {
        val today = sunday.plusDays(1)
        val slot = week(listOf(note(1, today, null)), withSections = false).nextOpenMeal(today, LocalTime.NOON)
        assertEquals(today.plusDays(1), slot?.date)
        assertNull(slot?.section)
    }

    @Test
    fun `a week that's over has no slot`() {
        assertNull(week(emptyList()).nextOpenMeal(sunday.plusWeeks(1), LocalTime.NOON))
    }

    @Test
    fun `entries keep their day and section for moving`() {
        val entry = week(listOf(note(7, sunday.plusDays(3), 2))).days[3].sections.single().entries.single()
        assertEquals(sunday.plusDays(3), entry.day)
        assertEquals(2, entry.sectionId)
    }

    @Test
    fun `meal times read from Grocy's free text`() {
        assertEquals(LocalTime.of(18, 0), parseMealTime("18:00"))
        assertEquals(LocalTime.of(18, 30), parseMealTime("6:30 pm"))
        assertEquals(LocalTime.of(19, 0), parseMealTime("around 7pm"))
        assertEquals(LocalTime.of(0, 15), parseMealTime("12:15am"))
        assertNull(parseMealTime("for 4 people"))
        assertNull(parseMealTime("late"))
    }

    @Test
    fun `a section answers the meal question`() {
        assertEquals(MealRequest("Dinner", MealRequest.EVERYONE), MealRequest.forSection("Dinner", MealRequest("Lunch", "Kids")))
        assertEquals(MealRequest("Breakfast", "Kids"), MealRequest.forSection("Kids Breakfast"))
        assertEquals(MealRequest("Lunch", "Adults", "quick"), MealRequest.forSection("adult lunch", MealRequest("Dinner", note = "quick")))
        assertEquals(MealRequest("Brunch", "Kids"), MealRequest.forSection("Brunch", MealRequest("Dinner", "Kids")))
    }
}
