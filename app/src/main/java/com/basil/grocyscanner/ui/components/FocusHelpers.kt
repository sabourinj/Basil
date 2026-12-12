package com.basil.grocyscanner.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager

/**
 * For a text field: when the on-screen keyboard goes away (Back, or its own hide button)
 * the field lets go of focus too, rather than keeping its cursor with no keyboard. A
 * hardware keyboard or barcode scanner never brings the on-screen one up, so typing or
 * scanning from one keeps the field focused for the next code.
 */
@OptIn(ExperimentalLayoutApi::class)
fun Modifier.clearFocusOnKeyboardClose(): Modifier = composed {
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    var keyboardShown by remember { mutableStateOf(false) }
    val imeVisible = WindowInsets.isImeVisible
    LaunchedEffect(focused, imeVisible) {
        when {
            !focused -> keyboardShown = false
            imeVisible -> keyboardShown = true
            keyboardShown -> {
                keyboardShown = false
                focusManager.clearFocus()
            }
        }
    }
    onFocusChanged { focused = it.isFocused }
}

/** A tap on this area's empty space (not on a button or field) takes focus out of any field. */
fun Modifier.clearFocusOnTap(): Modifier = composed {
    val focusManager = LocalFocusManager.current
    pointerInput(Unit) { detectTapGestures(onTap = { focusManager.clearFocus() }) }
}
