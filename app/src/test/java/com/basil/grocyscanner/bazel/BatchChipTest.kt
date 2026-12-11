package com.basil.grocyscanner.bazel

import com.basil.grocyscanner.bazel.ui.inventory.BatchChip
import com.basil.grocyscanner.bazel.ui.inventory.BatchUrgency
import com.basil.grocyscanner.data.StockEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class BatchChipTest {
    private val today = LocalDate.of(2026, 12, 10) // a Thursday

    @Test
    fun foldsEntriesWithSameDueOpenAndLocation() {
        val chips = BatchChip.of(
            listOf(
                StockEntry(id = 1, amount = 1.0, best_before_date = "2027-01-05", location_id = 2),
                StockEntry(id = 2, amount = 2.0, best_before_date = "2027-01-05 00:00:00", location_id = 2),
                StockEntry(id = 3, amount = 1.0, best_before_date = "2027-01-05", location_id = 3),
                StockEntry(id = 4, amount = 1.0, best_before_date = "2027-01-05", open = 1, location_id = 2),
            ),
        )
        assertEquals(3, chips.size)
        assertEquals(3.0, chips.first { !it.isOpen && it.locationId == 2 }.amount, 0.0)
    }

    @Test
    fun soonestFirstOpenedBeforeSealedNeverLast() {
        val chips = BatchChip.of(
            listOf(
                StockEntry(id = 1, amount = 1.0, best_before_date = "2999-12-31"),
                StockEntry(id = 2, amount = 1.0, best_before_date = "2026-12-20"),
                StockEntry(id = 3, amount = 1.0, best_before_date = "2026-12-20", open = 1),
                StockEntry(id = 4, amount = 1.0, best_before_date = "2026-12-01"),
            ),
        )
        assertEquals(LocalDate.of(2026, 12, 1), chips[0].due)
        assertEquals(true, chips[1].isOpen)
        assertEquals(false, chips[2].isOpen)
        assertNull(chips[3].due)
    }

    @Test
    fun dueLabels() {
        fun label(due: LocalDate?) = BatchChip(1.0, false, due, null).dueLabel(today, Locale.US)
        assertEquals("Expired 35d ago", label(today.minusDays(35)))
        assertEquals("Due today", label(today))
        assertEquals("Due tomorrow", label(today.plusDays(1)))
        assertEquals("Due Tue", label(today.plusDays(5)))
        assertEquals("Due Dec 25", label(LocalDate.of(2026, 12, 25)))
        assertEquals("Due Jan 5, 2027", label(LocalDate.of(2027, 1, 5)))
        assertEquals("No due date", label(null))
    }

    @Test
    fun urgencyAndAmount() {
        assertEquals(BatchUrgency.EXPIRED, BatchChip(1.0, false, today.minusDays(1), null).urgency(today))
        assertEquals(BatchUrgency.SOON, BatchChip(1.0, false, today.plusDays(3), null).urgency(today))
        assertEquals(BatchUrgency.LATER, BatchChip(1.0, false, today.plusDays(4), null).urgency(today))
        assertEquals(BatchUrgency.NEVER, BatchChip(1.0, false, null, null).urgency(today))
        assertEquals("2 sealed", BatchChip(2.0, false, null, null).amountLabel)
        assertEquals("0.5 opened", BatchChip(0.5, true, null, null).amountLabel)
    }
}
