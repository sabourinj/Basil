package com.basil.grocyscanner

/**
 * Picks barcode scans out of keyboard input, for USB and Bluetooth scanners that act as
 * a keyboard ("keyboard wedge"): they type the whole barcode in a burst, then press Enter.
 *
 * A person typing on a real keyboard is far slower than that, so a burst counts as a scan
 * only when every key comes within [maxGapMs] of the one before, it is at least
 * [minLength] characters long, and it ends with Enter (or Tab). Anything slower is dropped.
 *
 * Many scanners send more than one key after the code (Tab then Enter, or CR then LF).
 * Those extra keys must not reach the screen: with a keyboard plugged in, a stray Tab
 * moves focus to the first button and a stray Enter presses it. So any Enter or Tab within
 * [trailingEndMs] of a scan is swallowed, and Tab never gets through at all (Basil is a
 * touch app; Tab focus moves only cause trouble). A lone Enter still works as usual.
 *
 * Plain Kotlin with no Android types, so it can be unit tested; [MainActivity] turns each
 * KeyEvent into a [Key] and passes it in.
 */
class KeyboardWedge(
    private val maxGapMs: Long = MAX_KEY_GAP_MS,
    private val minLength: Int = MIN_LENGTH,
    private val trailingEndMs: Long = TRAILING_END_MS,
    private val onScan: (String) -> Unit,
) {
    sealed interface Key {
        /** A key that types a character, already shifted (so `G`, `:`, `|` come through). */
        data class Char(val char: kotlin.Char) : Key
        /** Enter or numpad Enter: what scanners send after the barcode. */
        data object End : Key
        /** Tab: some scanners send it after the barcode, alone or with Enter. */
        data object Tab : Key
        /** Anything else: Shift, arrows, volume keys. Never touched. */
        data object Other : Key
    }

    private val buffer = StringBuilder()
    private var lastKeyTime = 0L
    /** When the last scan, or a terminator swallowed after it, came in. */
    private var lastScanEndTime: Long? = null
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
            // The scan may have just opened a text field; its trailing Enter mustn't submit it
            if (isDown && (key == Key.End || key == Key.Tab) && isTrailing(eventTime)) {
                lastScanEndTime = eventTime
                endDownConsumed = key == Key.End
                return true
            }
            val consumeUp = !isDown && key == Key.End && endDownConsumed
            if (key == Key.End) endDownConsumed = false
            return consumeUp
        }
        return when (key) {
            is Key.Char -> {
                if (isDown) addChar(key.char, eventTime)
                true
            }
            Key.End -> if (isDown) {
                endDownConsumed = finish(eventTime)
                endDownConsumed
            } else {
                endDownConsumed.also { endDownConsumed = false }
            }
            Key.Tab -> {
                if (isDown) finish(eventTime)
                true
            }
            Key.Other -> false
        }
    }

    /** Forget anything half typed, e.g. when scanning stops being listened for. */
    fun reset() {
        buffer.clear()
    }

    private fun isTrailing(eventTime: Long): Boolean =
        lastScanEndTime?.let { eventTime - it <= trailingEndMs } == true

    private fun addChar(char: kotlin.Char, eventTime: Long) {
        // Too long since the last key: a person typing, not a scanner. Start over from here.
        if (buffer.isNotEmpty() && eventTime - lastKeyTime > maxGapMs) buffer.clear()
        buffer.append(char)
        lastKeyTime = eventTime
    }

    /** An Enter or Tab press: fires the scan if there is one. True if the key was used. */
    private fun finish(eventTime: Long): Boolean {
        if (buffer.isEmpty() && isTrailing(eventTime)) {
            // Second half of a two-key suffix (Tab+Enter, CR+LF): swallow it
            lastScanEndTime = eventTime
            return true
        }
        val isScan = buffer.length >= minLength && eventTime - lastKeyTime <= maxGapMs
        val code = buffer.toString().trim()
        buffer.clear()
        if (!isScan || code.isEmpty()) return false // let Enter press a button as usual
        lastScanEndTime = eventTime
        onScan(code)
        return true
    }

    companion object {
        /** Longest pause between keys that still counts as a scanner. People type slower. */
        const val MAX_KEY_GAP_MS = 50L
        /** Shortest burst taken as a barcode. */
        const val MIN_LENGTH = 4
        /** How long after a scan extra Enter/Tab keys from the scanner's suffix are swallowed. */
        const val TRAILING_END_MS = 150L
    }
}
