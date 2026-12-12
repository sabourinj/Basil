package com.basil.grocyscanner.data.repository

import android.util.Log
import com.basil.grocyscanner.data.remote.GrocyClientFactory
import com.basil.grocyscanner.data.remote.GrocyLocationDto
import com.basil.grocyscanner.data.remote.GrocyLocationStockEntryDto
import com.basil.grocyscanner.data.remote.GrocyMealPlanEntryDto
import com.basil.grocyscanner.data.remote.GrocyMealPlanSectionDto
import com.basil.grocyscanner.data.remote.GrocyProductBarcodeDto
import com.basil.grocyscanner.data.remote.GrocyProductDto
import com.basil.grocyscanner.data.remote.GrocyProductGroupDto
import com.basil.grocyscanner.data.remote.GrocyQuantityUnitDto
import com.basil.grocyscanner.data.remote.GrocyRecipeDto
import com.basil.grocyscanner.data.remote.GrocyRecipeFulfillmentDto
import com.basil.grocyscanner.data.remote.GrocyShoppingListDto
import com.basil.grocyscanner.data.remote.GrocyShoppingListItemDto
import com.basil.grocyscanner.data.remote.GrocyStockEntryDto
import java.io.File

/** Grocy's replies behind Stock and Shop, as last fetched from [serverUrl]. */
data class InventoryCacheBundle(
    val serverUrl: String,
    val stock: List<GrocyStockEntryDto>,
    val products: List<GrocyProductDto>,
    val locations: List<GrocyLocationDto>,
    val groups: List<GrocyProductGroupDto>,
    val units: List<GrocyQuantityUnitDto>,
    val barcodes: List<GrocyProductBarcodeDto>,
    val shoppingListEntries: List<GrocyShoppingListItemDto>,
    val shoppingLists: List<GrocyShoppingListDto>,
    val locationStockEntries: List<GrocyLocationStockEntryDto>,
)

/** Grocy's replies behind one week of the Plan tab, starting [start] (yyyy-MM-dd). */
data class MealPlanCacheBundle(
    val serverUrl: String,
    val start: String,
    val entries: List<GrocyMealPlanEntryDto>,
    val sections: List<GrocyMealPlanSectionDto>,
    val recipes: List<GrocyRecipeDto>,
    val fulfillment: List<GrocyRecipeFulfillmentDto>,
    val products: List<GrocyProductDto>,
    val units: List<GrocyQuantityUnitDto>,
)

/**
 * Keeps the last Grocy replies on disk, so Stock, Shop and Plan show what they showed
 * last time the moment Basil opens, and then update from Grocy behind it. Replies are
 * kept raw and mapped again on load, so a cache from an older Basil still reads. A
 * cache from another server than the one Basil is set to is ignored. Nothing here
 * throws: a missing or unreadable cache is just no cache.
 */
class GrocyCache(private val dir: File?) {

    private val inventoryAdapter by lazy { GrocyClientFactory.moshi.adapter(InventoryCacheBundle::class.java) }
    private val mealPlanAdapter by lazy { GrocyClientFactory.moshi.adapter(MealPlanCacheBundle::class.java) }

    fun readInventory(serverUrl: String): InventoryCacheBundle? =
        read(INVENTORY_FILE) { inventoryAdapter.fromJson(it) }?.takeIf { it.serverUrl == serverUrl }

    fun writeInventory(bundle: InventoryCacheBundle) =
        write(INVENTORY_FILE) { inventoryAdapter.toJson(bundle) }

    fun readMealPlan(serverUrl: String, start: String): MealPlanCacheBundle? =
        read(mealPlanFile(start)) { mealPlanAdapter.fromJson(it) }?.takeIf { it.serverUrl == serverUrl }

    fun writeMealPlan(bundle: MealPlanCacheBundle) {
        write(mealPlanFile(bundle.start)) { mealPlanAdapter.toJson(bundle) }
        // Only the most recent weeks are worth keeping
        dir?.listFiles { f -> f.name.startsWith(MEAL_PLAN_PREFIX) }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(MEAL_PLAN_WEEKS_KEPT)
            ?.forEach { it.delete() }
    }

    private fun mealPlanFile(start: String) = "$MEAL_PLAN_PREFIX$start.json"

    private fun <T> read(name: String, parse: (String) -> T?): T? {
        val file = dir?.let { File(it, name) }?.takeIf { it.isFile } ?: return null
        return try {
            parse(file.readText())
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't read cached $name: ${e.message}")
            file.delete()
            null
        }
    }

    private fun write(name: String, json: () -> String) {
        val folder = dir ?: return
        try {
            folder.mkdirs()
            // Written beside it, then swapped in, so a half-written file is never read
            val temp = File(folder, "$name.tmp")
            temp.writeText(json())
            if (!temp.renameTo(File(folder, name))) {
                File(folder, name).delete()
                temp.renameTo(File(folder, name))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't cache $name: ${e.message}")
        }
    }

    private companion object {
        const val TAG = "GrocyCache"
        const val INVENTORY_FILE = "inventory.json"
        const val MEAL_PLAN_PREFIX = "meal_plan_"
        const val MEAL_PLAN_WEEKS_KEPT = 4
    }
}
