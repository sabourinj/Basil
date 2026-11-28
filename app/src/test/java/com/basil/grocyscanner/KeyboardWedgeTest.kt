package com.basil.grocyscanner

import com.basil.grocyscanner.KeyboardWedge.Key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class KeyboardWedgeTest {

    private val scans = mutableListOf<String>()
    private lateinit var wedge: KeyboardWedge
    private var now = 1_000L

    @Before
    fun setUp() {
        wedge = KeyboardWedge(onScan = { scans += it })
    }

    /** Presses and releases each character, [gapMs] apart, then Enter. Returns what each event returned. */
    private fun type(text: String, gapMs: Long, textFieldFocused: Boolean = false, end: Boolean = true): List<Boolean> {
        val results = mutableListOf<Boolean>()
        for (c in text) {
            now += gapMs
            results += wedge.onKey(Key.Char(c), isDown = true, eventTime = now, textFieldFocused = textFieldFocused)
            results += wedge.onKey(Key.Char(c), isDown = false, eventTime = now + 1, textFieldFocused = textFieldFocused)
        }
        if (end) {
            now += gapMs
            results += wedge.onKey(Key.End, isDown = true, eventTime = now, textFieldFocused = textFieldFocused)
            results += wedge.onKey(Key.End, isDown = false, eventTime = now + 1, textFieldFocused = textFieldFocused)
        }
        return results
    }

    @Test
    fun fastSequenceThenEnterIsAScan() {
        val results = type("012345678905", gapMs = 8)
        assertEquals(listOf("012345678905"), scans)
        // Every key, Enter included, is kept from the rest of the app
        assertTrue(results.all { it })
    }

    @Test
    fun slowTypingIsIgnored() {
        val results = type("hello world", gapMs = 180)
        assertTrue(scans.isEmpty())
        // Enter isn't swallowed, so it can still press a focused button
        assertFalse(results[results.size - 2])
    }

    @Test
    fun pauseBeforeEnterIsIgnored() {
        type("0123456789", gapMs = 5, end = false)
        now += 500
        assertFalse(wedge.onKey(Key.End, isDown = true, eventTime = now, textFieldFocused = false))
        assertTrue(scans.isEmpty())
    }

    @Test
    fun slowStartThenFastBurstScansOnlyTheBurst() {
        type("ab", gapMs = 300, end = false)
        now += 300
        type("4006381333931", gapMs = 10)
        assertEquals(listOf("4006381333931"), scans)
    }

    @Test
    fun tooShortIsIgnored() {
        type("123", gapMs = 5)
        assertTrue(scans.isEmpty())
    }

    @Test
    fun textFieldFocusPassesEverythingThrough() {
        val results = type("012345678905", gapMs = 5, textFieldFocused = true)
        assertTrue(scans.isEmpty())
        assertTrue(results.none { it })
    }

    @Test
    fun focusMovingToTextFieldMidScanDropsIt() {
        type("012345", gapMs = 5, end = false)
        type("678905", gapMs = 5, textFieldFocused = true, end = false)
        now += 5
        wedge.onKey(Key.End, isDown = true, eventTime = now, textFieldFocused = false)
        assertTrue(scans.isEmpty())
    }

    @Test
    fun shiftedCharactersComeThrough() {
        // Shift presses arrive as Other between characters and must not break the burst
        val code = "grcy:p:12:5f3A|https://Grocy.example/api"
        for (c in code) {
            now += 6
            if (c.isUpperCase() || c in ":|") {
                assertFalse(wedge.onKey(Key.Other, isDown = true, eventTime = now, textFieldFocused = false))
            }
            wedge.onKey(Key.Char(c), isDown = true, eventTime = now + 1, textFieldFocused = false)
            wedge.onKey(Key.Char(c), isDown = false, eventTime = now + 2, textFieldFocused = false)
        }
        now += 6
        assertTrue(wedge.onKey(Key.End, isDown = true, eventTime = now, textFieldFocused = false))
        assertEquals(listOf(code), scans)
    }

    @Test
    fun enterOnItsOwnPassesThrough() {
        now += 100
        assertFalse(wedge.onKey(Key.End, isDown = true, eventTime = now, textFieldFocused = false))
        assertFalse(wedge.onKey(Key.End, isDown = false, eventTime = now + 1, textFieldFocused = false))
    }

    @Test
    fun otherKeysPassThrough() {
        assertFalse(wedge.onKey(Key.Other, isDown = true, eventTime = now, textFieldFocused = false))
    }

    @Test
    fun backToBackScans() {
        type("11112222", gapMs = 5)
        now += 1000
        type("33334444", gapMs = 5)
        assertEquals(listOf("11112222", "33334444"), scans)
    }
}
