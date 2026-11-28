package com.basil.grocyscanner

import com.basil.grocyscanner.data.GrocyLocation
import com.basil.grocyscanner.data.ProductDetails
import com.basil.grocyscanner.data.DeviceLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceLocationTest {

    private val freezer = GrocyLocation(id = 7, name = "Garage Freezer", is_freezer = 1)
    private val pantry = GrocyLocation(id = 3, name = "Pantry", is_freezer = 0)
    private val homeFreezerId = 9

    private fun product(
        days: Int = 10,
        frozenDays: Int = 0,
        shouldNotFreeze: Int = 0,
        defaultLocation: Int? = null
    ) = ProductDetails(
        id = 1,
        name = "Ground Beef",
        location_id = defaultLocation,
        default_best_before_days = days,
        default_best_before_days_after_freezing = frozenDays,
        should_not_be_frozen = shouldNotFreeze
    )

    @Test
    fun itemDefaultsSendNoLocationAndNormalDays() {
        val choice = DeviceLocation.forPurchase(product(days = 10, frozenDays = 120), deviceLocation = null)
        assertNull(choice.locationId)
        assertEquals(10, choice.shelfLifeDays)
        assertFalse(choice.inFreezer)
        assertFalse(choice.freezeWarning)
    }

    @Test
    fun freezerOverrideUsesDaysAfterFreezing() {
        val choice = DeviceLocation.forPurchase(product(days = 10, frozenDays = 120), freezer)
        assertEquals(7, choice.locationId)
        assertEquals(120, choice.shelfLifeDays)
        assertTrue(choice.inFreezer)
    }

    @Test
    fun freezerWithoutFreezingDaysFallsBackToNormalDays() {
        val choice = DeviceLocation.forPurchase(product(days = 10, frozenDays = 0), freezer)
        assertEquals(7, choice.locationId)
        assertEquals(10, choice.shelfLifeDays)
    }

    @Test
    fun nonFreezerOverrideUsesNormalDays() {
        val choice = DeviceLocation.forPurchase(product(days = 10, frozenDays = 120), pantry)
        assertEquals(3, choice.locationId)
        assertEquals(10, choice.shelfLifeDays)
        assertFalse(choice.inFreezer)
    }

    @Test
    fun nonFreezerOverrideUsesNormalDaysEvenIfProductLivesInAFreezer() {
        val choice = DeviceLocation.forPurchase(product(days = 10, frozenDays = 120, defaultLocation = homeFreezerId), pantry)
        assertEquals(10, choice.shelfLifeDays)
        assertEquals(3, choice.locationId)
    }

    @Test
    fun shouldNotBeFrozenWarnsButStillBooksIntoTheFreezer() {
        val choice = DeviceLocation.forPurchase(product(shouldNotFreeze = 1), freezer)
        assertEquals(7, choice.locationId)
        assertTrue(choice.freezeWarning)
    }

    @Test
    fun shouldNotBeFrozenDoesNotWarnOutsideAFreezer() {
        assertFalse(DeviceLocation.forPurchase(product(shouldNotFreeze = 1), pantry).freezeWarning)
        assertFalse(DeviceLocation.forPurchase(product(shouldNotFreeze = 1), null).freezeWarning)
    }

    @Test
    fun noShelfLifeStaysUnknown() {
        assertEquals(0, DeviceLocation.forPurchase(product(days = 0, frozenDays = 0), freezer).shelfLifeDays)
    }
}

class DeviceLocationConsumeTest {

    private val garage = 7
    private val pantry = 3

    private fun entry(location: Int?, amount: Double) =
        com.basil.grocyscanner.data.StockEntry(id = 0, amount = amount, location_id = location)

    @Test
    fun stockAtDeviceLocationIsUsed() {
        val entries = listOf(entry(pantry, 2.0), entry(garage, 1.0))
        assertEquals(garage, DeviceLocation.forConsume(entries, garage, 1.0))
    }

    @Test
    fun entriesAtDeviceLocationAddUp() {
        val entries = listOf(entry(garage, 1.0), entry(garage, 1.0), entry(pantry, 5.0))
        assertEquals(garage, DeviceLocation.forConsume(entries, garage, 2.0))
    }

    @Test
    fun noStockThereFallsBack() {
        val entries = listOf(entry(pantry, 2.0))
        assertNull(DeviceLocation.forConsume(entries, garage, 1.0))
    }

    @Test
    fun notEnoughThereFallsBackForTheWholeAmount() {
        val entries = listOf(entry(garage, 1.0), entry(pantry, 5.0))
        assertNull(DeviceLocation.forConsume(entries, garage, 2.0))
    }

    @Test
    fun itemDefaultsNeverSendALocation() {
        val entries = listOf(entry(garage, 3.0))
        assertNull(DeviceLocation.forConsume(entries, null, 1.0))
    }

    @Test
    fun noEntriesFallsBack() {
        assertNull(DeviceLocation.forConsume(emptyList(), garage, 1.0))
    }
}
