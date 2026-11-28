package com.basil.grocyscanner

import android.app.Activity
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.view.Surface

/**
 * The Screen Orientation setting. Phones default to Portrait, as Basil always was;
 * devices whose screen is naturally landscape (tablets, a Raspberry Pi panel) default
 * to Auto, which there means landscape unless the device rotates.
 *
 * Android 16+ ignores this on large screens (smallest width 600dp and up), which
 * always follow the device; the layout adapts to the window either way.
 */
enum class ScreenOrientation(val prefValue: String, val label: String, val activityValue: Int) {
    PORTRAIT("portrait", "Portrait", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT),
    // Either way up, if the device can tell
    LANDSCAPE("landscape", "Landscape", ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE),
    // Follows the device, respecting its rotation lock
    AUTO("auto", "Auto", ActivityInfo.SCREEN_ORIENTATION_FULL_USER);

    companion object {
        const val PREF_KEY = "SCREEN_ORIENTATION"

        fun load(prefs: SharedPreferences, activity: Activity): ScreenOrientation =
            entries.firstOrNull { it.prefValue == prefs.getString(PREF_KEY, null) } ?: defaultFor(activity)

        /** Portrait for phones; Auto where the screen is landscape when held "upright". */
        fun defaultFor(activity: Activity): ScreenOrientation {
            val bounds = activity.windowManager.maximumWindowMetrics.bounds
            val rotation = activity.display?.rotation ?: Surface.ROTATION_0
            val sideways = rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270
            val naturallyLandscape = (bounds.width() > bounds.height()) != sideways
            return if (naturallyLandscape) AUTO else PORTRAIT
        }
    }
}
