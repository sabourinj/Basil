package com.basil.grocyscanner.bazel.domain.model

enum class LocationZone(
    val displayName: String,
    val shortLabel: String,
    val description: String,
) {
    HOUSE_GROCERIES(
        displayName = "House · Groceries",
        shortLabel = "House",
        description = "Kitchen pantry, fridge & household staples",
    ),
    WORKSHOP_BATTERIES(
        displayName = "Workshop · Batteries",
        shortLabel = "Workshop",
        description = "Bench cells, coin cells & power tool packs",
    ),
}

enum class ItemCategory(
    val displayName: String,
    val zone: LocationZone,
    val defaultUnit: String,
    val defaultLowThreshold: Int,
) {
    // House · Groceries
    PANTRY("Pantry & Dry Goods", LocationZone.HOUSE_GROCERIES, "item", 2),
    DAIRY_EGGS("Dairy & Eggs", LocationZone.HOUSE_GROCERIES, "item", 1),
    PRODUCE("Fresh Produce", LocationZone.HOUSE_GROCERIES, "item", 2),
    BEVERAGES("Beverages", LocationZone.HOUSE_GROCERIES, "bottle", 2),
    SNACKS("Snacks & Bars", LocationZone.HOUSE_GROCERIES, "pack", 2),
    FROZEN("Frozen", LocationZone.HOUSE_GROCERIES, "box", 1),
    CONDIMENTS("Condiments & Spices", LocationZone.HOUSE_GROCERIES, "jar", 1),
    OTHER_GROCERY("Other Groceries", LocationZone.HOUSE_GROCERIES, "item", 2),

    // Workshop · Batteries
    AA_CELLS("AA Batteries", LocationZone.WORKSHOP_BATTERIES, "cells", 4),
    AAA_CELLS("AAA Batteries", LocationZone.WORKSHOP_BATTERIES, "cells", 4),
    NINE_VOLT("9V Batteries", LocationZone.WORKSHOP_BATTERIES, "cells", 2),
    COIN_BUTTON("Coin & Button Cells", LocationZone.WORKSHOP_BATTERIES, "cells", 2),
    LITHIUM_ION("18650 / Li-Ion Cells", LocationZone.WORKSHOP_BATTERIES, "cells", 2),
    C_D_CELLS("C & D Cells", LocationZone.WORKSHOP_BATTERIES, "cells", 2),
    TOOL_PACKS("Power Tool Packs", LocationZone.WORKSHOP_BATTERIES, "packs", 1),
    OTHER_BATTERY("Other Batteries", LocationZone.WORKSHOP_BATTERIES, "cells", 2);

    companion object {
        fun forZone(zone: LocationZone): List<ItemCategory> =
            entries.filter { it.zone == zone }
    }
}

enum class ScanMode(val label: String) {
    ADD("Purchase (+1)"),
    REMOVE("Consume (-1)"),
}

const val UNGROUPED_CATEGORY_ID = "__ungrouped__"

data class InventoryCategoryOption(
    val id: String,
    val name: String,
    val zoneHint: LocationZone? = null,
    val itemCount: Int = 0,
)

data class InventoryLocationOption(
    val id: String,
    val name: String,
    val description: String = "",
    val itemCount: Int = 0,
    val lowCount: Int = 0,
    val zoneHint: LocationZone = LocationZone.HOUSE_GROCERIES,
)

data class ShoppingListItem(
    val id: Int,
    val productId: Int? = null,
    val productName: String? = null,
    val note: String = "",
    val amount: Double = 1.0,
    val unit: String = "",
    val shoppingListId: Int = 1,
    val shoppingListName: String? = null,
    val isDone: Boolean = false,
    val imageUrl: String? = null,
    val currentStock: Int? = null,
    val locationName: String? = null,
    val doNotBuy: Boolean = false,
) {
    val displayTitle: String
        get() = productName?.takeIf { it.isNotBlank() }
            ?: note.takeIf { it.isNotBlank() }
            ?: "Shopping Item #$id"

    val formattedAmount: String
        get() {
            val rounded = kotlin.math.round(amount)
            val numberText = if (kotlin.math.abs(amount - rounded) < 0.001) {
                rounded.toInt().toString()
            } else {
                String.format(java.util.Locale.US, "%.1f", amount)
            }
            return if (unit.isNotBlank()) "$numberText $unit" else numberText
        }
}

data class InventoryItem(
    val id: String = "",
    val barcode: String? = null,
    val name: String,
    val brand: String = "",
    val zone: LocationZone,
    val category: ItemCategory,
    val quantity: Int,
    val unit: String,
    val lowStockThreshold: Int,
    val locationId: String? = null,
    val locationName: String? = null,
    val productGroupId: String? = null,
    val productGroupName: String? = null,
    val imageUrl: String? = null,
    val notes: String = "",
    val autoCategorizedReason: String = "",
    val doNotBuy: Boolean = false,
    val bestBeforeDate: String? = null,
    val lastScannedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val effectiveLocationName: String
        get() = locationName?.takeIf { it.isNotBlank() } ?: zone.shortLabel

    val effectiveCategoryName: String
        get() = productGroupName?.takeIf { it.isNotBlank() } ?: category.displayName

    val hasDefinedMinimum: Boolean
        get() = lowStockThreshold > 0

    val isOutOfStock: Boolean
        get() = quantity <= 0

    val isLowStock: Boolean
        get() = lowStockThreshold > 0 && quantity <= lowStockThreshold
}

object ExpirationHelper {
    private val ISO_DATE_REGEX = Regex("^(\\d{4})-(\\d{2})-(\\d{2}).*")
    private const val MILLIS_PER_DAY = 86_400_000L

    fun normalizeIsoDate(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val match = ISO_DATE_REGEX.matchEntire(trimmed) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        // Grocy uses 2999-12-31 as a "never expires" sentinel.
        if (year < 1970 || year >= 2900 || month !in 1..12 || day !in 1..31) return null
        return "%04d-%02d-%02d".format(java.util.Locale.US, year, month, day)
    }

    fun isValidExpirationDate(isoDate: String?): Boolean = normalizeIsoDate(isoDate) != null

    fun earliestValidDate(dates: Iterable<String?>): String? {
        return dates
            .mapNotNull { normalizeIsoDate(it) }
            .minOrNull()
    }

    fun daysUntilExpiration(
        isoDate: String?,
        todayMillis: Long = System.currentTimeMillis(),
    ): Int? {
        val clean = normalizeIsoDate(isoDate) ?: return null
        val parts = clean.split('-')
        val year = parts[0].toInt()
        val month = parts[1].toInt()
        val day = parts[2].toInt()

        val targetCal = java.util.Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day, 12, 0, 0)
        }
        val todayCal = java.util.Calendar.getInstance().apply {
            timeInMillis = todayMillis
            val y = get(java.util.Calendar.YEAR)
            val m = get(java.util.Calendar.MONTH)
            val d = get(java.util.Calendar.DAY_OF_MONTH)
            clear()
            set(y, m, d, 12, 0, 0)
        }

        val diffMillis = targetCal.timeInMillis - todayCal.timeInMillis
        return kotlin.math.round(diffMillis.toDouble() / MILLIS_PER_DAY).toInt()
    }

    fun isExpiringSoon(
        item: InventoryItem,
        windowDays: Int,
        todayMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        if (item.quantity <= 0) return false
        val days = daysUntilExpiration(item.bestBeforeDate, todayMillis) ?: return false
        return days <= windowDays.coerceIn(0, 365)
    }

    fun isExpired(
        item: InventoryItem,
        todayMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        if (item.quantity <= 0) return false
        val days = daysUntilExpiration(item.bestBeforeDate, todayMillis) ?: return false
        return days < 0
    }

    fun formatExpirationLabel(daysUntil: Int): String = when {
        daysUntil < -1 -> "Expired ${-daysUntil}d ago"
        daysUntil == -1 -> "Expired yesterday"
        daysUntil == 0 -> "Expires today"
        daysUntil == 1 -> "Expires tomorrow"
        else -> "Expires in ${daysUntil}d"
    }

    fun formatCompactBadge(daysUntil: Int): String = when {
        daysUntil < 0 -> "EXPIRED"
        daysUntil == 0 -> "TODAY"
        daysUntil == 1 -> "1D LEFT"
        else -> "${daysUntil}D LEFT"
    }
}

data class ScanEvent(
    val id: String = "",
    val itemId: String,
    val itemName: String,
    val barcode: String?,
    val delta: Int,
    val resultingQuantity: Int,
    val zone: LocationZone,
    val timestamp: Long,
    val locationName: String? = null,
) {
    val effectiveLocationName: String
        get() = locationName?.takeIf { it.isNotBlank() } ?: zone.shortLabel
}

data class CategorizationResult(
    val zone: LocationZone,
    val category: ItemCategory,
    val suggestedUnit: String,
    val suggestedThreshold: Int,
    val reason: String,
)

sealed interface LookupSource {
    data object LocalDatabase : LookupSource
    data object OpenFoodFacts : LookupSource
    data object OpenProductsFacts : LookupSource
    data object UpcItemDb : LookupSource
    data object ManualEntry : LookupSource
}

data class NewItemDraft(
    val barcode: String?,
    val name: String,
    val brand: String,
    val zone: LocationZone,
    val category: ItemCategory,
    val quantity: Int,
    val unit: String,
    val lowStockThreshold: Int,
    val imageUrl: String?,
    val notes: String,
    val categorizationReason: String,
    val source: LookupSource,
    val lookupWarning: String? = null,
    val locationId: String? = null,
    val locationName: String? = null,
    val productGroupId: String? = null,
    val productGroupName: String? = null,
)

sealed interface ScanOutcome {
    data class Incremented(val item: InventoryItem) : ScanOutcome
    data class Decremented(val item: InventoryItem, val triggeredLowStock: Boolean) : ScanOutcome
    data class DoNotBuyWarning(val item: InventoryItem) : ScanOutcome
    data class UnknownForRemove(val barcode: String) : ScanOutcome
    data class NewItemDraftReady(val draft: NewItemDraft) : ScanOutcome
}
