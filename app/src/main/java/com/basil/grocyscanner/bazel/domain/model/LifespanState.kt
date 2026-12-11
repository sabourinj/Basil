package com.basil.grocyscanner.bazel.domain.model

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class LifespanStatus {
    /** Comfortably within its life */
    FRESH,

    /** Inside the "expiring soon" window */
    ENDING_SOON,

    /** On or past the due date */
    DUE,
}

/**
 * How much of an item's life, from purchase to due date, has gone by.
 * Only exists when both dates are real dates and the purchase came first.
 */
data class LifespanState(
    /** Share of the lifespan elapsed, 0..1 */
    val fraction: Float,
    /** Days until the due date; negative once overdue */
    val daysLeft: Int,
    val status: LifespanStatus,
) {
    val label: String
        get() = when {
            daysLeft > 1 -> "Due in $daysLeft days"
            daysLeft == 1 -> "Due tomorrow"
            daysLeft == 0 -> "Due today"
            daysLeft == -1 -> "1 day overdue"
            else -> "${-daysLeft} days overdue"
        }

    companion object {
        const val DEFAULT_WARNING_DAYS = 3

        fun compute(
            purchasedDate: String?,
            dueDate: String?,
            warningDays: Int = DEFAULT_WARNING_DAYS,
            today: LocalDate = LocalDate.now(),
        ): LifespanState? {
            // normalizeIsoDate drops blanks, junk and Grocy's 2999-12-31 "never expires"
            val purchased = parse(purchasedDate) ?: return null
            val due = parse(dueDate) ?: return null
            if (!purchased.isBefore(due)) return null

            val totalDays = ChronoUnit.DAYS.between(purchased, due).toFloat()
            val elapsedDays = ChronoUnit.DAYS.between(purchased, today).toFloat()
            val daysLeft = ChronoUnit.DAYS.between(today, due).toInt()
            val status = when {
                daysLeft <= 0 -> LifespanStatus.DUE
                daysLeft <= warningDays.coerceAtLeast(0) -> LifespanStatus.ENDING_SOON
                else -> LifespanStatus.FRESH
            }
            return LifespanState(
                fraction = (elapsedDays / totalDays).coerceIn(0f, 1f),
                daysLeft = daysLeft,
                status = status,
            )
        }

        private fun parse(raw: String?): LocalDate? {
            val clean = ExpirationHelper.normalizeIsoDate(raw) ?: return null
            return runCatching { LocalDate.parse(clean) }.getOrNull()
        }
    }
}
