package com.basil.grocyscanner.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp

/**
 * Widens a child past its parent's side padding by [amount] on each side, so a sideways-scrolling
 * row runs to the screen edge rather than being cut short of it. Pair with an inner
 * `padding(horizontal = amount)` so its first item still lines up with everything else.
 */
fun Modifier.bleedHorizontally(amount: Dp): Modifier = layout { measurable, constraints ->
    val extra = amount.roundToPx()
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = constraints.minWidth + extra * 2,
            maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + extra * 2 else constraints.maxWidth,
        ),
    )
    layout(placeable.width - extra * 2, placeable.height) { placeable.place(-extra, 0) }
}

/**
 * Takes [amount] off the top and bottom of a child's layout without moving what's drawn. Material
 * chips pad themselves to a 48dp touch target around a 32dp chip; trimming that 8dp keeps the
 * touch target but lets the gaps around a chip row match the rest of the screen.
 */
fun Modifier.trimVertically(amount: Dp): Modifier = layout { measurable, constraints ->
    val trim = amount.roundToPx()
    val placeable = measurable.measure(constraints)
    layout(placeable.width, (placeable.height - trim * 2).coerceAtLeast(0)) { placeable.place(0, -trim) }
}
