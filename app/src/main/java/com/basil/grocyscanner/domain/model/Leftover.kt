package com.basil.grocyscanner.domain.model

import java.time.LocalDate

/** A leftover Basil just put in Grocy: its product's name, when it's due, and whether its label printed. */
data class LeftoverOutcome(
    val name: String,
    val due: LocalDate,
    val labelPrinted: Boolean,
)

object Leftovers {
    /** How long leftovers keep, to pick from. */
    val DAYS = listOf(3, 5, 7)

    /** The note on a leftover's stock entry, which a label can show in place of "Purchased". */
    const val STOCK_NOTE = "Leftover"

    /**
     * [wanted], or with the date (then a number) after it when a product already has that
     * name: Grocy's product names are unique.
     */
    /**
     * Leftovers in stock that are still good on [day] (no date counts as good), one per
     * product, soonest due first, leaving out any whose name is in [planned].
     */
    fun stillGood(items: List<InventoryItem>, day: LocalDate, planned: Collection<String> = emptyList()): List<InventoryItem> {
        val plannedNames = planned.map { it.trim().lowercase() }.toSet()
        return items
            .filter { it.leftover && it.quantity > 0 && it.name.trim().lowercase() !in plannedNames }
            .filter { item -> dueDate(item)?.let { !it.isBefore(day) } ?: true }
            .groupBy { it.productKey }
            .values
            .map { rows -> rows.minByOrNull { dueDate(it) ?: LocalDate.MAX } ?: rows.first() }
            .sortedWith(compareBy<InventoryItem> { dueDate(it) ?: LocalDate.MAX }.thenBy { it.name.lowercase() })
    }

    fun dueDate(item: InventoryItem): LocalDate? =
        ExpirationHelper.normalizeIsoDate(item.bestBeforeDate)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun uniqueName(wanted: String, taken: Collection<String>, today: LocalDate): String {
        val names = taken.map { it.trim().lowercase() }.toSet()
        if (wanted.lowercase() !in names) return wanted
        val dated = "$wanted (${today.format(java.time.format.DateTimeFormatter.ofPattern("MMM d", java.util.Locale.US))})"
        if (dated.lowercase() !in names) return dated
        return (2..99).map { "$dated $it" }.firstOrNull { it.lowercase() !in names } ?: "$dated ${System.currentTimeMillis()}"
    }
}
