package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.StockAudit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StockAuditTest {

    private val today = LocalDate.of(2026, 12, 11)

    private fun item(
        id: String,
        name: String = "Item $id",
        quantity: Int = 1,
        purchased: String? = null,
        due: String? = null,
    ) = InventoryItem(
        id = id,
        name = name,
        category = ItemCategory.entries.first(),
        quantity = quantity,
        unit = "Piece",
        lowStockThreshold = 0,
        purchasedDate = purchased,
        bestBeforeDate = due,
    )

    @Test
    fun `deal puts expired stock first, longest overdue first`() {
        val deck = StockAudit.deal(
            listOf(
                item("fresh", purchased = "2025-01-01", due = "2027-01-01"),
                item("recent-expiry", purchased = "2026-12-01", due = "2026-12-10"),
                item("long-expired", purchased = "2026-11-01", due = "2026-11-15"),
            ),
            today,
        )
        assertEquals(listOf("long-expired", "recent-expiry", "fresh"), deck.map { it.id })
    }

    @Test
    fun `deal orders the rest by purchase date, oldest first, unknown purchases last`() {
        val deck = StockAudit.deal(
            listOf(
                item("no-date", due = "2027-03-01"),
                item("new", purchased = "2026-12-01"),
                item("old", purchased = "2025-06-01"),
                // Grocy's never-expires sentinel isn't a real date, so it isn't expired either
                item("never", purchased = "2026-01-01", due = "2999-12-31"),
            ),
            today,
        )
        assertEquals(listOf("old", "never", "new", "no-date"), deck.map { it.id })
    }

    @Test
    fun `deal leaves out stock that has run out`() {
        val deck = StockAudit.deal(listOf(item("gone", quantity = 0), item("here")), today)
        assertEquals(listOf("here"), deck.map { it.id })
    }

    @Test
    fun `swipes move through the deck and count kept and gone`() {
        val audit = StockAudit(deck = listOf(item("a"), item("b"), item("c")))
            .swipe(isGone = true)
            .swipe(isGone = false)
        assertEquals("c", audit.current?.id)
        assertEquals(1, audit.goneCount)
        assertEquals(1, audit.keptCount)
        assertEquals(listOf("a"), audit.goneItems.map { it.id })
        assertFalse(audit.isFinished)

        val finished = audit.swipe(isGone = true)
        assertTrue(finished.isFinished)
        assertNull(finished.current)
        // Past the end, nothing more is counted
        assertEquals(finished, finished.swipe(isGone = true))
    }

    @Test
    fun `undo brings back the last card and its untick`() {
        val audit = StockAudit(deck = listOf(item("a"), item("b")))
            .swipe(isGone = false)
            .swipe(isGone = true)
            .toggleExcluded("b")
        val undone = audit.undo()
        assertEquals("b", undone.current?.id)
        assertTrue(undone.excluded.isEmpty())
        assertEquals(0, undone.goneCount)
    }

    @Test
    fun `the review removes only what is still ticked`() {
        val audit = StockAudit(deck = listOf(item("a"), item("b"), item("c")))
            .swipe(isGone = true)
            .swipe(isGone = true)
            .swipe(isGone = false)
            .toggleExcluded("a")
        assertEquals(listOf("b"), audit.toRemove.map { it.id })
        // Ticking it again puts it back
        assertEquals(listOf("a", "b"), audit.toggleExcluded("a").toRemove.map { it.id })
    }
}
