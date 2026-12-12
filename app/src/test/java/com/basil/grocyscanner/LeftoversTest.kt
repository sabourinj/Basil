package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.Leftovers
import com.basil.grocyscanner.domain.model.MealSuggestions
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class LeftoversTest {
    private val today = LocalDate.of(2026, 12, 11)

    @Test
    fun `a new name is kept`() {
        assertEquals("Chili", Leftovers.uniqueName("Chili", listOf("Rice"), today))
    }

    @Test
    fun `a taken name gets the date`() {
        assertEquals("Chili (Dec 11)", Leftovers.uniqueName("Chili", listOf("chili "), today))
    }

    @Test
    fun `a taken dated name gets a number`() {
        assertEquals(
            "Chili (Dec 11) 3",
            Leftovers.uniqueName("Chili", listOf("Chili", "Chili (Dec 11)", "Chili (Dec 11) 2"), today),
        )
    }

    private fun item(id: String, name: String, due: String?, leftover: Boolean = true, qty: Int = 1) = InventoryItem(
        id = id, name = name, category = ItemCategory.entries.first(), quantity = qty, unit = "serving",
        lowStockThreshold = 0, leftover = leftover, bestBeforeDate = due,
    )

    @Test
    fun `still good leftovers, soonest first`() {
        val items = listOf(
            item("1", "Curry", "2026-12-15"),
            item("2", "Chili", "2026-12-12"),
            item("3", "Soup", "2026-12-10"),
            item("4", "Milk", "2026-12-12", leftover = false),
            item("5", "Rice", "2026-12-14", qty = 0),
            item("6", "Stew", "2026-12-13"),
        )
        assertEquals(listOf("Chili", "Stew", "Curry"), Leftovers.stillGood(items, today, planned = emptyList()).map { it.name })
        // Not good on Sunday any more, and Stew is already planned
        assertEquals(listOf("Curry"), Leftovers.stillGood(items, today.plusDays(2), planned = listOf("stew")).map { it.name })
    }

    @Test
    fun `gemini hears about leftovers, not expired ones`() {
        val prompt = MealSuggestions.buildPrompt(
            listOf(item("1", "Curry", "2026-12-13"), item("2", "Soup", "2026-12-09")),
            expiringSoonDays = 3,
            today = today,
        )
        assertTrue(prompt.contains("Curry (1 serving, a cooked leftover)"))
        assertTrue(prompt.contains("cooked leftover are dishes already made"))
        assertFalse(prompt.contains("Soup"))
    }
}
