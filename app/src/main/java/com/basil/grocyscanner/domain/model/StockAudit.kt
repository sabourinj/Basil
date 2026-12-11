package com.basil.grocyscanner.domain.model

import java.time.LocalDate

/**
 * The stock audit: every row of stock dealt out one card at a time, swiped "still here"
 * or "gone". Nothing reaches Grocy until the review at the end, where the gone pile can
 * be checked over and only what's left ticked is removed.
 *
 * @property deck every card, in the order dealt
 * @property gone for each card swiped so far, in order: true when swiped gone
 * @property excluded cards swiped gone, then unticked in the review
 */
data class StockAudit(
    val deck: List<InventoryItem>,
    val gone: List<Boolean> = emptyList(),
    val excluded: Set<String> = emptySet(),
    val reviewing: Boolean = false,
) {
    val position: Int get() = gone.size
    val current: InventoryItem? get() = deck.getOrNull(position)
    val next: InventoryItem? get() = deck.getOrNull(position + 1)
    val isFinished: Boolean get() = position >= deck.size
    val keptCount: Int get() = gone.count { !it }
    val goneCount: Int get() = gone.count { it }

    /** Every card swiped gone, in the order swiped, unticked ones included. */
    val goneItems: List<InventoryItem>
        get() = gone.indices.filter { gone[it] }.map { deck[it] }

    /** What the review will remove: the gone pile minus anything unticked. */
    val toRemove: List<InventoryItem>
        get() = goneItems.filter { it.id !in excluded }

    fun swipe(isGone: Boolean): StockAudit = if (isFinished) this else copy(gone = gone + isGone)

    fun undo(): StockAudit {
        if (gone.isEmpty()) return this
        val undone = deck[gone.lastIndex]
        return copy(gone = gone.dropLast(1), excluded = excluded - undone.id)
    }

    fun toggleExcluded(itemId: String): StockAudit =
        copy(excluded = if (itemId in excluded) excluded - itemId else excluded + itemId)

    companion object {
        /**
         * Everything in stock, likeliest ghosts first: expired stock (longest overdue
         * first), then the rest by purchase date, oldest first. Stock with no known
         * purchase date goes last, by due date, then name.
         */
        fun deal(items: List<InventoryItem>, today: LocalDate = LocalDate.now()): List<InventoryItem> {
            fun date(raw: String?): LocalDate? =
                ExpirationHelper.normalizeIsoDate(raw)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

            val inStock = items.filter { it.quantity > 0 }
            val (expired, rest) = inStock.partition { item -> date(item.bestBeforeDate)?.isBefore(today) == true }
            return expired.sortedWith(compareBy<InventoryItem> { date(it.bestBeforeDate) }.thenBy { it.name.lowercase() }) +
                rest.sortedWith(
                    compareBy<InventoryItem, LocalDate?>(nullsLast()) { date(it.purchasedDate) }
                        .thenBy(nullsLast()) { date(it.bestBeforeDate) }
                        .thenBy { it.name.lowercase() },
                )
        }
    }
}

/** How the review's removals went: what Grocy took, and the names of any it didn't. */
data class StockAuditOutcome(
    val removed: Int,
    val failed: List<String>,
)
