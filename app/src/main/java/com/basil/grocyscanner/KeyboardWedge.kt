package com.basil.grocyscanner

/**
 * Picks barcode scans out of keyboard input, for USB and Bluetooth scanners that act as
 * a keyboard ("keyboard wedge"): they type the whole barcode in a burst, then press Enter.
 *
 * A person typing on a real keyboard is far slower than that, so a burst counts as a scan
 * only when every key comes within [maxGapMs] of the one before, it is at least
 * [minLength] characters long, and it ends with Enter (or Tab). Anything slower is dropped.
 *
 * Plain Kotlin with no Android types, so it can be unit tested; [MainActivity] turns each
 * KeyEvent into a [Key] and passes it in.
 */
class KeyboardWedge(
    private val maxGapMs: Long = MAX_KEY_GAP_MS,
    private val minLength: Int = MIN_LENGTH,
    private val onScan: (String) -> Unit,
) {
    sealed interface Key {
        /** A key that types a character, already shifted (so `G`, `:`, `|` come through). */
        data class Char(val char: kotlin.Char) : Key
        /** Enter, numpad Enter or Tab: what scanners send after the barcode. */
        data object End : Key
        /** Anything else: Shift, arrows, volume keys. Never touched. */
        data object Other : Key
    }

    private val buffer = StringBuilder()
    private var lastKeyTime = 0L
    private var endDownConsumed = false

    /**
     * Handles one key press or release. Returns true when the event was used here and
     * should go no further (so the characters don't move Compose focus around).
     *
     * @param textFieldFocused true while someone can type into a text field; keys then
     * pass straight through and nothing is collected.
     */
    fun onKey(key: Key, isDown: Boolean, eventTime: Long, textFieldFocused: Boolean): Boolean {
        if (textFieldFocused) {
            reset()
            endDownConsumed = false
            return false
        }
        return when (key) {
            is Key.Char -> {
                if (isDown) addChar(key.char, eventTime)
                true
            }
            Key.End -> if (isDown) finish(eventTime) else endDownConsumed.also { endDownConsumed = false }
            Key.Other -> false
        }
    }

    /** Forget anything half typed, e.g. when scanning stops being listened for. */
    fun reset() {
        buffer.clear()
    }

    private fun addChar(char: kotlin.Char, eventTime: Long) {
        // Too long since the last key: a person typing, not a scanner. Start over from here.
        if (buffer.isNotEmpty() && eventTime - lastKeyTime > maxGapMs) buffer.clear()
        buffer.append(char)
        lastKeyTime = eventTime
    }

    private fun finish(eventTime: Long): Boolean {
        val isScan = buffer.length >= minLength && eventTime - lastKeyTime <= maxGapMs
        val code = buffer.toString().trim()
        buffer.clear()
        endDownConsumed = isScan && code.isNotEmpty()
        if (endDownConsumed) onScan(code)
        // Not a scan: let Enter or Tab do its usual job (press a button, move focus)
        return endDownConsumed
    }

    companion object {
        /** Longest pause between keys that still counts as a scanner. People type slower. */
        const val MAX_KEY_GAP_MS = 50L
        /** Shortest burst taken as a barcode. */
        const val MIN_LENGTH = 4
    }
}
