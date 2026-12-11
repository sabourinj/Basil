package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.StockGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StockSearchSuggestionsTest {

    private fun item(id: String, name: String, barcode: String? = null, location: String = "Pantry") = InventoryItem(
        id = id,
        name = name,
        barcode = barcode,
        category = ItemCategory.entries.first(),
        quantity = 1,
        unit = "Piece",
        lowStockThreshold = 0,
        locationName = location,
    )

    private val stock = listOf(
        item("1", "Brown Rice"),
        item("2", "Rice Krispies Treats"),
        item("3", "Licorice"),
        item("4", "Rice Vinegar"),
        item("5", "Maple Syrup", barcode = "0123456789"),
        item("2@7", "Rice Krispies Treats", location = "Basement"),
    )

    private fun names(query: String) = StockGroup.suggest(stock, query).map { it.primary.name }

    @Test
    fun `names starting with the text come first, then word starts, then anywhere`() {
        assertEquals(
            listOf("Rice Krispies Treats", "Rice Vinegar", "Brown Rice", "Licorice"),
            names("rice"),
        )
    }

    @Test
    fun `a product in two places is offered once`() {
        assertEquals(listOf("2"), StockGroup.suggest(stock, "krisp").map { it.productKey })
    }

    @Test
    fun `a barcode prefix finds its product`() {
        assertEquals(listOf("Maple Syrup"), names("01234"))
    }

    @Test
    fun `blank text offers nothing and the list is capped`() {
        assertTrue(names("  ").isEmpty())
        assertEquals(2, StockGroup.suggest(stock, "r", limit = 2).size)
    }
}
