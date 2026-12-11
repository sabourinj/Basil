package com.basil.grocyscanner.bazel

import com.basil.grocyscanner.bazel.domain.model.LifespanState
import com.basil.grocyscanner.bazel.domain.model.LifespanStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class LifespanStateTest {

    private val today = LocalDate.of(2026, 12, 10)

    private fun compute(purchased: String?, due: String?, warningDays: Int = 3) =
        LifespanState.compute(purchased, due, warningDays, today)

    @Test
    fun `fraction is the share of the lifespan elapsed`() {
        // Bought 10 days ago, due in 10 days: halfway
        val state = compute("2026-11-30", "2026-12-20")!!
        assertEquals(0.5f, state.fraction, 0.001f)
        assertEquals(10, state.daysLeft)
        assertEquals(LifespanStatus.FRESH, state.status)
        assertEquals("Due in 10 days", state.label)
    }

    @Test
    fun `turns amber inside the warning window`() {
        val state = compute("2026-12-01", "2026-12-13", warningDays = 3)!!
        assertEquals(LifespanStatus.ENDING_SOON, state.status)
        assertEquals(3, state.daysLeft)

        val tomorrow = compute("2026-12-01", "2026-12-11", warningDays = 3)!!
        assertEquals(LifespanStatus.ENDING_SOON, tomorrow.status)
        assertEquals("Due tomorrow", tomorrow.label)

        // A wider window from settings makes it amber sooner
        assertEquals(LifespanStatus.FRESH, compute("2026-12-01", "2026-12-16", warningDays = 3)!!.status)
        assertEquals(LifespanStatus.ENDING_SOON, compute("2026-12-01", "2026-12-16", warningDays = 7)!!.status)
    }

    @Test
    fun `is red and full on and after the due date`() {
        val dueToday = compute("2026-12-01", "2026-12-10")!!
        assertEquals(LifespanStatus.DUE, dueToday.status)
        assertEquals(1f, dueToday.fraction, 0.001f)
        assertEquals("Due today", dueToday.label)

        val overdue = compute("2026-12-01", "2026-12-08")!!
        assertEquals(LifespanStatus.DUE, overdue.status)
        assertEquals(1f, overdue.fraction, 0.001f)
        assertEquals(-2, overdue.daysLeft)
        assertEquals("2 days overdue", overdue.label)

        assertEquals("1 day overdue", compute("2026-12-01", "2026-12-09")!!.label)
    }

    @Test
    fun `purchase in the future clamps to an empty bar`() {
        val state = compute("2026-12-12", "2026-12-30")!!
        assertEquals(0f, state.fraction, 0.001f)
    }

    @Test
    fun `no state without two real dates in order`() {
        assertNull(compute(null, "2026-12-20"))
        assertNull(compute("2026-12-01", null))
        assertNull(compute("", "2026-12-20"))
        assertNull(compute("not-a-date", "2026-12-20"))
        assertNull(compute("2026-02-31", "2026-12-20"))
        // Grocy's "never expires" sentinel
        assertNull(compute("2026-12-01", "2999-12-31"))
        // Purchase on or after the due date
        assertNull(compute("2026-12-20", "2026-12-20"))
        assertNull(compute("2026-12-21", "2026-12-20"))
    }

    @Test
    fun `accepts Grocy timestamps with a time part`() {
        val state = compute("2026-11-30 08:15:00", "2026-12-20 00:00:00")!!
        assertEquals(0.5f, state.fraction, 0.001f)
    }
}
