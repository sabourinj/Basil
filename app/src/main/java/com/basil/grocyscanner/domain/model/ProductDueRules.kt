package com.basil.grocyscanner.domain.model

/**
 * A Grocy product's due date rules, from its master data (not a stock entry): how long
 * it keeps, and how opening, freezing and thawing change that. Days of 0 leave that rule
 * off, as in Grocy.
 */
data class ProductDueRules(
    // Days until a new purchase is due; NEVER for never due
    val days: Int = 0,
    val daysAfterOpen: Int = 0,
    val daysAfterFreezing: Int = 0,
    val daysAfterThawing: Int = 0,
    // A use-by date (expires) rather than a best-before date (only "due")
    val expires: Boolean = false,
    val doNotFreeze: Boolean = false,
) {
    val neverDue: Boolean get() = days == NEVER

    /** The fields Grocy's product object takes for these rules. */
    fun toGrocyFields(): Map<String, Any?> = linkedMapOf(
        "default_best_before_days" to days,
        "default_best_before_days_after_open" to daysAfterOpen,
        "default_best_before_days_after_freezing" to daysAfterFreezing,
        "default_best_before_days_after_thawing" to daysAfterThawing,
        "due_type" to if (expires) DUE_TYPE_EXPIRES else DUE_TYPE_BEST_BEFORE,
        "should_not_be_frozen" to if (doNotFreeze) 1 else 0,
    )

    companion object {
        const val NEVER = -1
        const val DUE_TYPE_BEST_BEFORE = 1
        const val DUE_TYPE_EXPIRES = 2
    }
}
