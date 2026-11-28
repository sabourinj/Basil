package com.basil.grocyscanner.data

/**
 * The Device Location setting: where this device is (say, the garage freezer), so its
 * purchases go there and its consumes come from there first.
 *
 * With no device location ("Item defaults"), Basil sends no location at all and Grocy
 * behaves as it always has. Only stock entries are affected, never products' own
 * default locations.
 */
object DeviceLocation {

    data class PurchaseChoice(
        /** location_id for the add call; null leaves it to the product's default */
        val locationId: Int?,
        /** Days from today to the due date; 0 or less means none known */
        val shelfLifeDays: Int,
        /** The stock is going into a freezer (for the background date fill) */
        val inFreezer: Boolean,
        /** Being frozen, though the product says it shouldn't be */
        val freezeWarning: Boolean
    )

    /**
     * Where a purchase goes. A freezer works like Grocy's own purchase page: the product's
     * days-after-freezing count when set (> 0), otherwise its normal days. Products marked
     * "should not be frozen" are still booked, with a warning.
     */
    fun forPurchase(product: ProductDetails, deviceLocation: GrocyLocation?): PurchaseChoice {
        if (deviceLocation == null) {
            return PurchaseChoice(locationId = null, shelfLifeDays = product.default_best_before_days, inFreezer = false, freezeWarning = false)
        }
        val freezer = deviceLocation.is_freezer == 1
        val days = if (freezer) {
            product.default_best_before_days_after_freezing.takeIf { it > 0 } ?: product.default_best_before_days
        } else {
            product.default_best_before_days
        }
        return PurchaseChoice(
            locationId = deviceLocation.id,
            shelfLifeDays = days,
            inFreezer = freezer,
            freezeWarning = freezer && product.should_not_be_frozen == 1
        )
    }

    /**
     * Where a consume should come from: the device location when it holds enough of the
     * product for the whole [amount]; otherwise null, so Grocy picks as it normally does
     * (never split across locations in a surprising way).
     */
    fun forConsume(entries: List<StockEntry>, deviceLocationId: Int?, amount: Double): Int? {
        if (deviceLocationId == null) return null
        val here = entries.filter { it.location_id == deviceLocationId }.sumOf { it.amount }
        return deviceLocationId.takeIf { here > 0.0 && here + 1e-9 >= amount }
    }
}
