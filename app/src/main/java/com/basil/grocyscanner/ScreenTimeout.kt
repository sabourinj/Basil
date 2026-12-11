package com.basil.grocyscanner

import android.content.SharedPreferences

/**
 * The Screen timeout setting: how long Basil keeps the screen on without being used,
 * when that should be longer than the device's own timeout (a scanner on a counter).
 * Basil holds the screen on while it's open and has been used (a touch, a key or a
 * scan) within [holdMillis]; after that the device's own timeout takes over again.
 * Device setting holds nothing; Never holds it for as long as Basil is open.
 */
enum class ScreenTimeout(val prefValue: String, val label: String, val holdMillis: Long?) {
    DEVICE("device", "Device setting", null),
    MIN_5("5m", "5 minutes", 5 * 60_000L),
    MIN_10("10m", "10 minutes", 10 * 60_000L),
    MIN_30("30m", "30 minutes", 30 * 60_000L),
    HOUR_1("1h", "1 hour", 60 * 60_000L),
    NEVER("never", "Never", Long.MAX_VALUE);

    companion object {
        const val PREF_KEY = "SCREEN_TIMEOUT"

        fun load(prefs: SharedPreferences): ScreenTimeout =
            entries.firstOrNull { it.prefValue == prefs.getString(PREF_KEY, null) } ?: DEVICE
    }
}
