package com.basil.grocyscanner.domain.model

/**
 * One product on the Stock list, however many locations it's spread across. Grocy keeps
 * a row per location (an opened bottle Grocy moved to the fridge is its own row), but
 * it's one thing on the shelf: one card, its total, where it is and what's opened.
 */
data class StockGroup(
    val rows: List<InventoryItem>,
) {
    init {
        require(rows.isNotEmpty()) { "A stock group needs at least one row" }
    }

    /** The row the card's name, picture and group come from: the product's own location first. */
    val primary: InventoryItem = rows.firstOrNull { !it.id.contains('@') } ?: rows.first()

    val productKey: String get() = primary.productKey

    val quantity: Int = rows.sumOf { it.quantity }

    val openedQuantity: Int = rows.sumOf { it.openedQuantity }

    val unit: String get() = primary.unitFor(quantity)

    val isLowStock: Boolean get() = rows.any { it.isLowStock }

    val isOutOfStock: Boolean get() = quantity <= 0

    val doNotBuy: Boolean get() = rows.any { it.doNotBuy }

    /** The row due soonest, which the card's due date and lifespan come from. */
    val soonestDue: InventoryItem? = rows
        .filter { ExpirationHelper.isValidExpirationDate(it.bestBeforeDate) }
        .minByOrNull { ExpirationHelper.normalizeIsoDate(it.bestBeforeDate)!! }

    /** Where it is, with each place's count when there's more than one. */
    val locationSummary: String? = when {
        rows.size == 1 -> rows.single().locationName?.takeIf { it.isNotBlank() }
        else -> rows
            .sortedByDescending { it.quantity }
            .joinToString(" · ") { "${it.effectiveLocationName} ${it.quantity}" }
    }

    companion object {
        /** Groups rows by product, keeping the order the first row of each product had. */
        fun of(items: List<InventoryItem>): List<StockGroup> =
            items.groupBy { it.productKey }.values.map { StockGroup(it) }

        /**
         * Products to offer while [query] is typed in the Stock search, best first: names
         * starting with it, then names with a word starting with it, then names holding it
         * anywhere, then products whose barcode starts with it. Each set is A-Z.
         */
        fun suggest(items: List<InventoryItem>, query: String, limit: Int = 6): List<StockGroup> {
            val q = query.trim()
            if (q.isEmpty()) return emptyList()
            return of(items)
                .mapNotNull { group ->
                    val name = group.primary.name
                    val at = name.indexOf(q, ignoreCase = true)
                    val rank = when {
                        at == 0 -> 0
                        at > 0 && !name[at - 1].isLetterOrDigit() -> 1
                        at > 0 -> 2
                        group.rows.any { it.barcode?.startsWith(q) == true } -> 3
                        else -> return@mapNotNull null
                    }
                    rank to group
                }
                .sortedWith(compareBy({ it.first }, { it.second.primary.name.lowercase() }))
                .take(limit)
                .map { it.second }
        }
    }
}
