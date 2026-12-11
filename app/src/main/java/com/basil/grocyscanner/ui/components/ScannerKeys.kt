package com.basil.grocyscanner.ui.components

import android.content.Context
import android.content.ContextWrapper
import android.view.KeyEvent
import android.view.View
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider

/**
 * Where keyboard-style scanners (USB and Bluetooth scanners that type the barcode) are
 * listened for: the activity. Takes keys that arrive in another window, a sheet's or a
 * dialog's, with whether a text field there has focus. True when the key was used for a scan.
 */
interface ScannerKeyHost {
    fun onWindowKey(event: KeyEvent, inTextField: Boolean): Boolean
}

/**
 * Lets a keyboard-style scanner scan while this sheet or dialog is open.
 *
 * Sheets and dialogs are windows of their own, so while one is open the keys go to it and
 * never reach the activity, where scans are picked out. This puts the window's keys through
 * the [ScannerKeyHost] first. Call it once inside the sheet's or dialog's content.
 */
@Composable
fun ForwardScannerKeys() {
    val host = LocalContext.current.findScannerKeyHost() ?: return
    val view = LocalView.current
    DisposableEffect(view, host) {
        val window = dialogWindow(view)
        val original = window?.callback
        if (window == null || original == null) return@DisposableEffect onDispose { }
        val forwarding = object : Window.Callback by original {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean =
                host.onWindowKey(event, inTextField = window.currentFocus?.onCheckIsTextEditor() == true) ||
                    original.dispatchKeyEvent(event)
        }
        window.callback = forwarding
        onDispose {
            if (window.callback === forwarding) window.callback = original
        }
    }
}

private fun Context.findScannerKeyHost(): ScannerKeyHost? {
    var context: Context? = this
    while (context != null) {
        if (context is ScannerKeyHost) return context
        context = (context as? ContextWrapper)?.baseContext
    }
    return null
}

/** The window of the dialog or sheet this view is in, or null in the activity's own. */
private fun dialogWindow(view: View): Window? {
    var parent = view.parent
    while (parent != null) {
        if (parent is DialogWindowProvider) return parent.window
        parent = parent.parent
    }
    return null
}
