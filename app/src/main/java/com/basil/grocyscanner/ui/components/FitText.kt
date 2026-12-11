package com.basil.grocyscanner.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight

/**
 * One line of [text] that shrinks, a step at a time, until it fits, rather than being
 * cut off or wrapping mid-word: for button and choice labels on small screens (a 480px
 * PDA). It never goes below [minScale] of the style's size; past that it's clipped.
 */
@Composable
fun FitText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    minScale: Float = 0.7f,
) {
    var scale by remember(text, style) { mutableFloatStateOf(1f) }
    var settled by remember(text, style) { mutableStateOf(false) }
    Text(
        text = text,
        color = color,
        fontWeight = fontWeight,
        maxLines = 1,
        softWrap = false,
        style = style.copy(fontSize = style.fontSize * scale),
        onTextLayout = { layout ->
            if (layout.didOverflowWidth && scale > minScale) {
                scale = (scale - 0.06f).coerceAtLeast(minScale)
            } else {
                settled = true
            }
        },
        // Hidden while it's still finding its size, so it doesn't flicker
        modifier = modifier.drawWithContent { if (settled) drawContent() },
    )
}
