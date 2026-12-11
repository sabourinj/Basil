package com.basil.grocyscanner.bazel.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * The Stock tab's icon: a cereal box beside a can, the pantry Basil keeps count of.
 * Material has no such icon, so it's drawn here on the usual 24-unit grid, filled for
 * the selected tab and outlined for the rest, like the other tab icons.
 */
object StockIcons {

    val Filled: ImageVector by lazy {
        ImageVector.Builder(name = "Stock.Filled", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            // Box, with a round label cut out of its front
            .path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
                roundRect(2.6f, 4.5f, 8f, 16.2f, 1.2f)
                ellipse(6.6f, 10.4f, 2.1f, 2.1f)
            }
            // Can lid
            .path(fill = SolidColor(Color.Black)) {
                ellipse(16.8f, 10.9f, 3.8f, 1.3f)
            }
            // Can body: its top follows the lid's curve, a little below it
            .path(fill = SolidColor(Color.Black)) {
                moveTo(13f, 12.8f)
                arcTo(3.8f, 1.3f, 0f, isMoreThanHalf = false, isPositiveArc = false, x1 = 20.6f, y1 = 12.8f)
                lineTo(20.6f, 19.4f)
                arcTo(3.8f, 1.3f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 13f, y1 = 19.4f)
                close()
            }
            .build()
    }

    val Outlined: ImageVector by lazy {
        ImageVector.Builder(name = "Stock.Outlined", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.6f,
                strokeLineJoin = StrokeJoin.Round,
                strokeLineCap = StrokeCap.Round,
            ) {
                // Box and its round label
                roundRect(3.4f, 5.3f, 6.4f, 14.6f, 1f)
                ellipse(6.6f, 10.3f, 1.7f, 1.7f)
                // Can: lid, sides and curved bottom, and a label band round its middle
                ellipse(16.8f, 11.3f, 3.4f, 1.2f)
                moveTo(13.4f, 11.3f)
                lineTo(13.4f, 18.9f)
                arcTo(3.4f, 1.2f, 0f, isMoreThanHalf = false, isPositiveArc = false, x1 = 20.2f, y1 = 18.9f)
                lineTo(20.2f, 11.3f)
                moveTo(13.4f, 15.1f)
                arcTo(3.4f, 1.2f, 0f, isMoreThanHalf = false, isPositiveArc = false, x1 = 20.2f, y1 = 15.1f)
            }
            .build()
    }
}

/** A closed rounded rectangle from its top-left corner, width, height and corner radius. */
private fun PathBuilder.roundRect(x: Float, y: Float, w: Float, h: Float, r: Float) {
    moveTo(x + r, y)
    lineTo(x + w - r, y)
    arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = x + w, y1 = y + r)
    lineTo(x + w, y + h - r)
    arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = x + w - r, y1 = y + h)
    lineTo(x + r, y + h)
    arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = x, y1 = y + h - r)
    lineTo(x, y + r)
    arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = x + r, y1 = y)
    close()
}

/** A closed ellipse around its centre. */
private fun PathBuilder.ellipse(cx: Float, cy: Float, rx: Float, ry: Float) {
    moveTo(cx - rx, cy)
    arcTo(rx, ry, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = cx + rx, y1 = cy)
    arcTo(rx, ry, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = cx - rx, y1 = cy)
    close()
}
