package com.basil.grocyscanner.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.TakeoutDining
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.basil.grocyscanner.ui.theme.DeepPurple
import com.basil.grocyscanner.ui.theme.SuccessGreen
import com.basil.grocyscanner.viewmodel.AppMode
import com.basil.grocyscanner.viewmodel.ScannerViewModel

/** What the buttons on a Purchase or Consume result do. */
class SuccessActions(
    val onChangeQuantity: () -> Unit = {},
    val onPrint: () -> Unit = {},
    val onOpen: () -> Unit = {},
    val onLinkChild: () -> Unit = {},
    val onUndo: () -> Unit = {},
    val onAddToList: () -> Unit = {},
    val onDoNotBuy: () -> Unit = {}
)

/**
 * A Purchase or Consume result: the message, stock, and that mode's buttons, then
 * [footer] (the countdown). On a phone it's one column, as it always was. With room for
 * two panes, the product picture, name and stock sit on the left and the buttons and
 * countdown on the right.
 */
@Composable
fun ColumnScope.SuccessResultContent(
    currentState: ScannerViewModel.AppState.Success,
    currentMode: AppMode,
    layout: ScreenLayout,
    actions: SuccessActions,
    footer: @Composable ColumnScope.() -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "blink")
    val blinkAlpha by infiniteTransition.animateFloat(
        initialValue = 1f, targetValue = 0.2f,
        animationSpec = infiniteRepeatable(animation = tween(400, easing = LinearEasing), repeatMode = RepeatMode.Reverse),
        label = "blinkAlpha"
    )
    val product = currentState.product

    if (layout.twoPane && product != null) {
        TwoPane(
            modifier = Modifier.weight(1f),
            start = { paneHeight ->
                // Roomy screens: a picture about half the pane tall, as wide as it allows
                BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val imageSize = if (layout.roomy) minOf(maxWidth * 0.8f, paneHeight * 0.55f).coerceIn(96.dp, 400.dp)
                        else (paneHeight * 0.4f).coerceIn(72.dp, 220.dp)
                    ProductImage(product, size = imageSize, placeholder = true)
                }
                Spacer(modifier = Modifier.height(16.dp))
                SuccessSummary(currentState, large = layout.roomy)
            },
            end = {
                // Bigger buttons when there's room: the Pi panel draws everything at 0.75 scale
                SuccessButtons(currentState, currentMode, actions, blinkAlpha, wrap = true, buttonSize = if (layout.compactHeight) 64.dp else 80.dp)
                Spacer(modifier = Modifier.height(32.dp))
                footer()
            }
        )
    } else {
        SuccessSummary(currentState)
        if (product != null) {
            SuccessButtons(currentState, currentMode, actions, blinkAlpha, wrap = false, topGap = 32.dp)
        }
        Spacer(modifier = Modifier.height(32.dp))
        footer()
    }
}

@Composable
private fun ColumnScope.SuccessSummary(currentState: ScannerViewModel.AppState.Success, large: Boolean = false) {
    Text(currentState.message, style = if (large) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium, color = SuccessGreen, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)

    if (currentState.stockMessage.isNotEmpty()) {
        Spacer(modifier = Modifier.height(16.dp))
        Text(text = currentState.stockMessage, style = if (large) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium, color = Color.LightGray, textAlign = TextAlign.Center)
    }

    currentState.parentStock?.let {
        Spacer(modifier = Modifier.height(8.dp))
        ParentStockBadge(it)
    }

    // Purchase location setting: where this stock went
    currentState.stockLocationName?.let { LocationChip(it, large = large) }
    if (currentState.freezeWarning) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = Icons.Filled.WarningAmber, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                "This product is marked \"should not be frozen\"",
                style = MaterialTheme.typography.bodyMedium,
                color = WarningAmber,
                textAlign = TextAlign.Center
            )
        }
    }
}

private val WarningAmber = Color(0xFFFFC107)

/** "→ Garage Freezer": where purchases go (or went) under the Purchase location setting. */
@Composable
fun LocationChip(name: String, large: Boolean = false) {
    Spacer(modifier = Modifier.height(12.dp))
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.12f),
        contentColor = Color.White
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Purchases go to",
                tint = SuccessGreen,
                modifier = Modifier.size(if (large) 22.dp else 18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                name,
                style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/**
 * The mode's buttons in a row. [wrap]: may break onto two rows when the pane is
 * narrow (two-pane layouts); otherwise a single row, as on phones.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.SuccessButtons(
    currentState: ScannerViewModel.AppState.Success,
    currentMode: AppMode,
    actions: SuccessActions,
    blinkAlpha: Float,
    wrap: Boolean,
    topGap: Dp = 0.dp,
    buttonSize: Dp = 64.dp
) {
    val iconSize = buttonSize / 2
    val buttons: List<@Composable () -> Unit> = when {
        currentMode == AppMode.PURCHASE && currentState.currentStock > 0.0 -> buildList {
            // How many identical items were bought; only for a fresh purchase
            // (a linked multipack has no single stock entry to change)
            if (currentState.stockId != null) add {
                FilledIconButton(
                    onClick = actions.onChangeQuantity,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = DeepPurple),
                    modifier = Modifier.size(buttonSize)
                ) {
                    val qty = currentState.addedAmount
                    Text(
                        text = "×" + (if (qty % 1.0 == 0.0) qty.toInt().toString() else qty.toString()),
                        fontSize = if (buttonSize > 64.dp) 24.sp else 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { contentDescription = "Change quantity" }
                    )
                }
            }
            add {
                FilledIconButton(
                    onClick = actions.onPrint,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (currentState.isPrinting) Color.White.copy(alpha = blinkAlpha) else Color.White,
                        contentColor = DeepPurple
                    ),
                    modifier = Modifier.size(buttonSize)
                ) { Icon(imageVector = Icons.Filled.Print, contentDescription = "Print Label", modifier = Modifier.size(iconSize)) }
            }
            add {
                FilledIconButton(
                    onClick = actions.onOpen,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (currentState.isOpened) Color.White.copy(alpha = blinkAlpha) else Color.White,
                        contentColor = DeepPurple
                    ),
                    modifier = Modifier.size(buttonSize)
                ) { Icon(imageVector = Icons.Filled.TakeoutDining, contentDescription = "Mark Opened", modifier = Modifier.size(iconSize)) }
            }
            if (currentState.lastScannedBarcode != null) add {
                FilledIconButton(
                    onClick = actions.onLinkChild,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = DeepPurple),
                    modifier = Modifier.size(buttonSize)
                ) { Icon(imageVector = Icons.Filled.AddLink, contentDescription = "Link Child", modifier = Modifier.size(iconSize)) }
            }
        }
        currentMode == AppMode.CONSUME && !currentState.isUndone -> buildList {
            if (currentState.transactionId != null) add {
                FilledIconButton(
                    onClick = actions.onUndo,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = DeepPurple),
                    modifier = Modifier.size(buttonSize)
                ) { Icon(imageVector = Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo Consume", modifier = Modifier.size(iconSize)) }
            }
            add {
                FilledIconButton(
                    onClick = actions.onAddToList,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (currentState.isAddingToList) Color.White.copy(alpha = blinkAlpha) else Color.White,
                        contentColor = DeepPurple
                    ),
                    modifier = Modifier.size(buttonSize)
                ) { Icon(imageVector = Icons.Filled.AddShoppingCart, contentDescription = "Add to Shopping List", modifier = Modifier.size(iconSize)) }
            }
            add {
                FilledIconButton(
                    onClick = actions.onDoNotBuy,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (currentState.isDoNotBuySet) Color.White.copy(alpha = blinkAlpha) else Color.White,
                        contentColor = DeepPurple
                    ),
                    modifier = Modifier.size(buttonSize)
                ) { Icon(imageVector = Icons.Filled.Block, contentDescription = "Mark Do Not Buy", modifier = Modifier.size(iconSize)) }
            }
        }
        else -> return
    }
    // Purchase buttons sit closer together than Consume's, as before
    val gap = if (currentMode == AppMode.PURCHASE) 16.dp else 24.dp

    if (topGap > 0.dp) Spacer(modifier = Modifier.height(topGap))
    if (wrap) {
        // Four buttons need about 300-400dp; split two and two on narrower panes
        val fitsOneRow = (LocalConfiguration.current.screenWidthDp - 72) / 2 >= buttons.size * (buttonSize.value.toInt() + gap.value.toInt())
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            maxItemsInEachRow = if (fitsOneRow) buttons.size else 2
        ) { buttons.forEach { it() } }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) { buttons.forEach { it() } }
    }
}
