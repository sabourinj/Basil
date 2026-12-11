package com.basil.grocyscanner.bazel

import com.basil.grocyscanner.bazel.domain.model.InventoryItem
import com.basil.grocyscanner.bazel.domain.model.ItemCategory
import com.basil.grocyscanner.bazel.domain.model.StockGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StockGroupTest {

    private fun row(
        id: String,
        location: String,
        quantity: Int,
        opened: Int = 0,
        productQuantity: Int = -1,
        threshold: Int = 0,
        due: String? = null,
    ) = InventoryItem(
        id = id,
        name = "Maple Syrup",
        category = ItemCategory.entries.first(),
        quantity = quantity,
        unit = if (quantity == 1) "Bottle" else "Bottles",
        unitSingular = "Bottle",
        unitPlural = "Bottles",
        lowStockThreshold = threshold,
        locationName = location,
        openedQuantity = opened,
        productQuantity = productQuantity,
        bestBeforeDate = due,
    )

    @Test
    fun `rows of one product become one group, in first-seen order`() {
        val groups = StockGroup.of(
            listOf(
                row("7@3", "Fridge", 1),
                row("9", "Pantry", 4).copy(name = "Rice"),
                row("7", "Basement", 1),
            ),
        )
        assertEquals(listOf("7", "9"), groups.map { it.productKey })
        assertEquals(2, groups[0].rows.size)
    }

    @Test
    fun `the group totals its rows and uses the plural for the total`() {
        val group = StockGroup.of(listOf(row("7", "Basement", 1), row("7@3", "Fridge", 1, opened = 1))).single()
        assertEquals(2, group.quantity)
        assertEquals("Bottles", group.unit)
        assertEquals(1, group.openedQuantity)
    }

    @Test
    fun `the product's own location row is primary`() {
        val group = StockGroup.of(listOf(row("7@3", "Fridge", 1), row("7", "Basement", 1))).single()
        assertEquals("7", group.primary.id)
    }

    @Test
    fun `several places list each with its count, most first`() {
        val group = StockGroup.of(listOf(row("7", "Basement", 1), row("7@3", "Fridge", 3))).single()
        assertEquals("Fridge 3 · Basement 1", group.locationSummary)
        val single = StockGroup.of(listOf(row("7", "Basement", 2))).single()
        assertEquals("Basement", single.locationSummary)
    }

    @Test
    fun `due date comes from the row due soonest`() {
        val group = StockGroup.of(
            listOf(
                row("7", "Basement", 1, due = "2027-05-01"),
                row("7@3", "Fridge", 1, due = "2026-12-20"),
                row("7@4", "Garage", 1, due = null),
            ),
        ).single()
        assertEquals("7@3", group.soonestDue?.id)
    }

    @Test
    fun `low stock is judged on the product's total, not each row`() {
        // Min stock 2, one bottle in each of two places: 2 on hand is not low
        val notLow = StockGroup.of(
            listOf(
                row("7", "Basement", 1, productQuantity = 2, threshold = 1),
                row("7@3", "Fridge", 1, productQuantity = 2, threshold = 1),
            ),
        ).single()
        assertFalse(notLow.isLowStock)
        val low = row("8", "Pantry", 1, productQuantity = 1, threshold = 2)
        assertTrue(low.isLowStock)
    }

    @Test
    fun `a row without a known product total falls back to its own count`() {
        assertTrue(row("8", "Pantry", 1, threshold = 1).isLowStock)
        assertFalse(row("8", "Pantry", 3, threshold = 1).isLowStock)
    }
}
