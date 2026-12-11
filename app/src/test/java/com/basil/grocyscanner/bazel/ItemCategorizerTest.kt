package com.basil.grocyscanner.bazel

import com.basil.grocyscanner.bazel.domain.model.ItemCategorizer
import com.basil.grocyscanner.bazel.domain.model.ItemCategory
import com.basil.grocyscanner.bazel.domain.model.LocationZone
import org.junit.Assert.assertEquals
import org.junit.Test

class ItemCategorizerTest {

    @Test
    fun `categorizes AA batteries into Workshop AA_CELLS`() {
        val result = ItemCategorizer.categorize(
            name = "Duracell Coppertop AA Batteries 16 Pack",
            brand = "Duracell",
        )
        assertEquals(LocationZone.WORKSHOP_BATTERIES, result.zone)
        assertEquals(ItemCategory.AA_CELLS, result.category)
    }

    @Test
    fun `categorizes CR2032 coin cells into Workshop COIN_BUTTON`() {
        val result = ItemCategorizer.categorize(
            name = "Energizer CR2032 3V Lithium Coin Battery",
            brand = "Energizer",
        )
        assertEquals(LocationZone.WORKSHOP_BATTERIES, result.zone)
        assertEquals(ItemCategory.COIN_BUTTON, result.category)
    }

    @Test
    fun `categorizes 18650 lithium cells into Workshop LITHIUM_ION`() {
        val result = ItemCategorizer.categorize(
            name = "Samsung 30Q 18650 3000mAh Li-Ion Cell",
            brand = "Samsung SDI",
        )
        assertEquals(LocationZone.WORKSHOP_BATTERIES, result.zone)
        assertEquals(ItemCategory.LITHIUM_ION, result.category)
    }

    @Test
    fun `categorizes power tool battery packs into Workshop TOOL_PACKS`() {
        val result = ItemCategorizer.categorize(
            name = "DeWalt 20V MAX XR 5.0Ah Battery Pack",
            brand = "DeWalt",
        )
        assertEquals(LocationZone.WORKSHOP_BATTERIES, result.zone)
        assertEquals(ItemCategory.TOOL_PACKS, result.category)
    }

    @Test
    fun `categorizes oat milk into House DAIRY_EGGS`() {
        val result = ItemCategorizer.categorize(
            name = "Oat Milk Barista Edition",
            brand = "Oatly",
            rawCategories = "Plant-based milks",
        )
        assertEquals(LocationZone.HOUSE_GROCERIES, result.zone)
        assertEquals(ItemCategory.DAIRY_EGGS, result.category)
    }

    @Test
    fun `categorizes pasta into House PANTRY`() {
        val result = ItemCategorizer.categorize(
            name = "Organic Penne Rigate Pasta",
            brand = "Barilla",
        )
        assertEquals(LocationZone.HOUSE_GROCERIES, result.zone)
        assertEquals(ItemCategory.PANTRY, result.category)
    }

    @Test
    fun `categorizes cold brew coffee into House BEVERAGES`() {
        val result = ItemCategorizer.categorize(
            name = "Cold Brew Coffee Concentrate",
            brand = "Chameleon",
        )
        assertEquals(LocationZone.HOUSE_GROCERIES, result.zone)
        assertEquals(ItemCategory.BEVERAGES, result.category)
    }
}
