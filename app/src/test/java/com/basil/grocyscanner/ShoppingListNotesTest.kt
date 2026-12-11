package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.GrocyMapper
import com.basil.grocyscanner.data.remote.GrocyShoppingListDto
import com.basil.grocyscanner.domain.model.ShoppingListNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShoppingListNotesTest {

    @Test
    fun `every list comes through, in id order, with empty notes marked empty`() {
        val notes = GrocyMapper.toShoppingListNotes(
            listOf(
                GrocyShoppingListDto(id = 2, name = "Hardware", description = "<p><br></p>"),
                GrocyShoppingListDto(id = 1, name = "Shopping list", description = "<p>Costco on <b>Saturday</b></p>"),
                GrocyShoppingListDto(id = 3, name = "Pharmacy", description = null),
                GrocyShoppingListDto(id = 4, name = "Party", description = " <p>&nbsp;</p> "),
            ),
        )
        assertEquals(listOf(1, 2, 3, 4), notes.map { it.listId })
        assertEquals(listOf(false, true, true, true), notes.map { it.isEmpty })
    }

    @Test
    fun `Grocy's HTML reads as plain lines`() {
        val note = ShoppingListNote(1, "Shopping list", "<p>Costco on <b>Saturday</b></p><p><br></p><p>Milk &amp; eggs</p><ul><li>Coupons</li></ul>")
        assertEquals("Costco on Saturday\n\nMilk & eggs\n• Coupons", note.plainText)
    }

    @Test
    fun `plain text goes back as Grocy paragraphs and round-trips`() {
        val html = ShoppingListNote.plainTextToHtml("Costco <Sat>\n\nMilk & eggs\n")
        assertEquals("<p>Costco &lt;Sat&gt;</p><p><br></p><p>Milk &amp; eggs</p>", html)
        assertEquals("Costco <Sat>\n\nMilk & eggs", ShoppingListNote(1, "", html).plainText)
    }

    @Test
    fun `clearing the notes saves nothing`() {
        assertEquals("", ShoppingListNote.plainTextToHtml("  \n "))
        assertTrue(ShoppingListNote(1, "", "").isEmpty)
        assertFalse(ShoppingListNote(1, "", "<p>x</p>").isEmpty)
    }
}
