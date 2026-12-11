package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.MealSuggestion
import com.basil.grocyscanner.domain.model.MealSuggestions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MealSuggestionsTest {

    private val today = LocalDate.of(2026, 12, 11)

    private fun item(id: String, name: String, quantity: Int = 1, due: String? = null) = InventoryItem(
        id = id,
        name = name,
        category = ItemCategory.entries.first(),
        quantity = quantity,
        unit = "Piece",
        lowStockThreshold = 0,
        bestBeforeDate = due,
    )

    @Test
    fun `the prompt lists expiring items apart, soonest first, and leaves out empty stock`() {
        val prompt = MealSuggestions.buildPrompt(
            listOf(
                item("1", "Rice", due = "2027-06-01"),
                item("2", "Spinach", due = "2026-12-12"),
                item("3", "Chicken", due = "2026-12-10"),
                item("4", "Eggs", quantity = 0, due = "2026-12-12"),
            ),
            expiringSoonDays = 3,
            today = today,
        )
        val expiring = prompt.substringAfter("Expiring soon or already expired:").substringBefore("Everything else in stock:")
        val others = prompt.substringAfter("Everything else in stock:").substringBefore("Answer only")
        assertTrue(expiring.indexOf("Chicken") in 0 until expiring.indexOf("Spinach"))
        assertTrue("expired 1 days ago" in expiring)
        assertTrue("due tomorrow" in expiring)
        assertTrue("Rice" in others)
        assertFalse("Eggs" in prompt)
    }

    @Test
    fun `a product in two places is listed once, by its soonest due row`() {
        val prompt = MealSuggestions.buildPrompt(
            listOf(
                item("5", "Milk", due = "2027-01-20"),
                item("5@2", "Milk", due = "2026-12-12"),
            ),
            expiringSoonDays = 3,
            today = today,
        )
        assertEquals(1, Regex("Milk").findAll(prompt).count())
        assertTrue("due tomorrow" in prompt)
    }

    @Test
    fun `parse reads the reply and drops suggestions without a title`() {
        val reply = """
            {"suggestions": [
              {"title": "Chicken fried rice", "summary": "Uses the chicken today.", "uses": ["Chicken", " Rice ", ""],
               "uses_expiring": ["Chicken"], "missing": [], "steps": ["Cook rice", "Fry it all"]},
              {"title": "  ", "uses": ["Rice"]}
            ]}
        """.trimIndent()
        val suggestions = MealSuggestions.parse(reply)
        assertEquals(1, suggestions.size)
        val first = suggestions.single()
        assertEquals("Chicken fried rice", first.title)
        assertEquals(listOf("Chicken", "Rice"), first.uses)
        assertEquals(listOf("Chicken"), first.usesExpiring)
        assertEquals(listOf("Cook rice", "Fry it all"), first.steps)
    }

    @Test
    fun `parse copes with a reply wrapped in a code fence`() {
        val suggestions = MealSuggestions.parse("```json\n{\"suggestions\": [{\"title\": \"Omelette\"}]}\n```")
        assertEquals(listOf("Omelette"), suggestions.map { it.title })
    }

    @Test
    fun `the instructions give what it is and uses, then the steps after a blank line`() {
        val instructions = MealSuggestion(
            title = "Omelette",
            summary = "A quick omelette that uses up the spinach.",
            uses = listOf("Eggs", "Spinach"),
            missing = listOf("Feta"),
            steps = listOf("Whisk the eggs", "Cook with spinach"),
        ).asInstructions()
        assertEquals(
            "A quick omelette that uses up the spinach.\nUses: Eggs, Spinach\nAlso needs: Feta\n\n" +
                "1. Whisk the eggs\n2. Cook with spinach",
            instructions,
        )
    }

    @Test
    fun `instructions with only steps have no leading blank line`() {
        val instructions = MealSuggestion(title = "Toast", steps = listOf("Toast the bread")).asInstructions()
        assertEquals("1. Toast the bread", instructions)
    }
}
