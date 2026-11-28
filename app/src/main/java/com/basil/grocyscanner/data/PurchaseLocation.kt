package com.basil.grocyscanner.data

/**
 * Where this device's purchases go, and the shelf life that follows from it.
 *
 * With no override ("Item defaults"), Basil sends no location, so Grocy uses the
 * product's default location, and the normal shelf life applies, as always.
 *
 * With an override, the stock goes there. A freezer works like it does in Grocy's own
 * purchase page: the product's days-after-freezing count when set (> 0), otherwise its
 * normal days. Products marked "should not be frozen" are still booked, with a warning.
 * Only the stock entry is affected, never the product's own default location.
 */
object PurchaseLocation {

    data class Choice(
        /** location_id for the add call; null leaves it to the product's default */
        val locationId: Int?,
        /** Days from today to the due date; 0 or less means none known */
        val shelfLifeDays: Int,
        /** The stock is going into a freezer (for the background date fill) */
        val inFreezer: Boolean,
        /** Being frozen, though the product says it shouldn't be */
        val freezeWarning: Boolean
    )

    fun choose(product: ProductDetails, override: GrocyLocation?): Choice {
        if (override == null) {
            return Choice(locationId = null, shelfLifeDays = product.default_best_before_days, inFreezer = false, freezeWarning = false)
        }
        val freezer = override.is_freezer == 1
        val days = if (freezer) {
            product.default_best_before_days_after_freezing.takeIf { it > 0 } ?: product.default_best_before_days
        } else {
            product.default_best_before_days
        }
        return Choice(
            locationId = override.id,
            shelfLifeDays = days,
            inFreezer = freezer,
            freezeWarning = freezer && product.should_not_be_frozen == 1
        )
    }
}
