package com.basil.grocyscanner

import com.basil.grocyscanner.data.GrocyLocation
import com.basil.grocyscanner.data.ProductDetails
import com.basil.grocyscanner.data.PurchaseLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PurchaseLocationTest {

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
        val choice = PurchaseLocation.choose(product(days = 10, frozenDays = 120), override = null)
        assertNull(choice.locationId)
        assertEquals(10, choice.shelfLifeDays)
        assertFalse(choice.inFreezer)
        assertFalse(choice.freezeWarning)
    }

    @Test
    fun freezerOverrideUsesDaysAfterFreezing() {
        val choice = PurchaseLocation.choose(product(days = 10, frozenDays = 120), freezer)
        assertEquals(7, choice.locationId)
        assertEquals(120, choice.shelfLifeDays)
        assertTrue(choice.inFreezer)
    }

    @Test
    fun freezerWithoutFreezingDaysFallsBackToNormalDays() {
        val choice = PurchaseLocation.choose(product(days = 10, frozenDays = 0), freezer)
        assertEquals(7, choice.locationId)
        assertEquals(10, choice.shelfLifeDays)
    }

    @Test
    fun nonFreezerOverrideUsesNormalDays() {
        val choice = PurchaseLocation.choose(product(days = 10, frozenDays = 120), pantry)
        assertEquals(3, choice.locationId)
        assertEquals(10, choice.shelfLifeDays)
        assertFalse(choice.inFreezer)
    }

    @Test
    fun nonFreezerOverrideUsesNormalDaysEvenIfProductLivesInAFreezer() {
        val choice = PurchaseLocation.choose(product(days = 10, frozenDays = 120, defaultLocation = homeFreezerId), pantry)
        assertEquals(10, choice.shelfLifeDays)
        assertEquals(3, choice.locationId)
    }

    @Test
    fun shouldNotBeFrozenWarnsButStillBooksIntoTheFreezer() {
        val choice = PurchaseLocation.choose(product(shouldNotFreeze = 1), freezer)
        assertEquals(7, choice.locationId)
        assertTrue(choice.freezeWarning)
    }

    @Test
    fun shouldNotBeFrozenDoesNotWarnOutsideAFreezer() {
        assertFalse(PurchaseLocation.choose(product(shouldNotFreeze = 1), pantry).freezeWarning)
        assertFalse(PurchaseLocation.choose(product(shouldNotFreeze = 1), null).freezeWarning)
    }

    @Test
    fun noShelfLifeStaysUnknown() {
        assertEquals(0, PurchaseLocation.choose(product(days = 0, frozenDays = 0), freezer).shelfLifeDays)
    }
}
