package com.basil.grocyscanner.bazel

import com.basil.grocyscanner.bazel.domain.model.ItemCategorizer
import com.basil.grocyscanner.bazel.domain.model.ItemCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class ItemCategorizerTest {

    @Test
    fun `categorizes oat milk into DAIRY_EGGS`() {
        val result = ItemCategorizer.categorize(
            name = "Oat Milk Barista Edition",
            brand = "Oatly",
            rawCategories = "Plant-based milks",
        )
        assertEquals(ItemCategory.DAIRY_EGGS, result.category)
    }

    @Test
    fun `categorizes pasta into PANTRY`() {
        val result = ItemCategorizer.categorize(
            name = "Organic Penne Rigate Pasta",
            brand = "Barilla",
        )
        assertEquals(ItemCategory.PANTRY, result.category)
    }

    @Test
    fun `categorizes cold brew coffee into BEVERAGES`() {
        val result = ItemCategorizer.categorize(
            name = "Cold Brew Coffee Concentrate",
            brand = "Chameleon",
        )
        assertEquals(ItemCategory.BEVERAGES, result.category)
    }

    @Test
    fun `suggests the category's own unit and low-stock threshold`() {
        val result = ItemCategorizer.categorize(name = "Greek Yogurt")
        assertEquals(ItemCategory.DAIRY_EGGS, result.category)
        assertEquals(ItemCategory.DAIRY_EGGS.defaultUnit, result.suggestedUnit)
        assertEquals(ItemCategory.DAIRY_EGGS.defaultLowThreshold, result.suggestedThreshold)
    }

    @Test
    fun `falls back to Other Groceries when nothing matches`() {
        val blank = ItemCategorizer.categorize(name = "")
        assertEquals(ItemCategory.OTHER_GROCERY, blank.category)
        assertEquals(ItemCategory.OTHER_GROCERY.defaultLowThreshold, blank.suggestedThreshold)

        val unknown = ItemCategorizer.categorize(name = "Mystery Widget")
        assertEquals(ItemCategory.OTHER_GROCERY, unknown.category)
    }
}
