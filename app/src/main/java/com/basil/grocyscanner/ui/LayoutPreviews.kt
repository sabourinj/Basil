package com.basil.grocyscanner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.data.ParentStock
import com.basil.grocyscanner.data.ProductDetails
import com.basil.grocyscanner.data.StockEntry
import com.basil.grocyscanner.ui.theme.DarkerHeaderPurple
import com.basil.grocyscanner.ui.theme.DeepPurple
import com.basil.grocyscanner.viewmodel.AppMode
import com.basil.grocyscanner.viewmodel.ScannerViewModel

// Previews of the result screens at the sizes Basil has to fit, for reviewing the
// phone and two-pane layouts without a device. The bars are stand-ins at the real heights.

@Preview(name = "Phone portrait", widthDp = 411, heightDp = 891)
@Preview(name = "Pi 7\" 800x480 (density 120)", widthDp = 1067, heightDp = 640)
@Preview(name = "Pi 7\" portrait (density 120)", widthDp = 640, heightDp = 1067)
@Preview(name = "7\" 800x480 (density 160)", widthDp = 800, heightDp = 480)
@Preview(name = "Phone landscape", widthDp = 891, heightDp = 411)
@Preview(name = "10\" tablet landscape", widthDp = 1280, heightDp = 800)
annotation class BasilLayoutPreviews

private val previewProduct = ProductDetails(id = 12, name = "Honey Nut Cheerios", default_best_before_days = 180)

@Composable
private fun PreviewFrame(content: @Composable ColumnScope.(ScreenLayout) -> Unit) {
    val layout = rememberScreenLayout()
    MaterialTheme {
        Column(modifier = Modifier.fillMaxSize().background(DeepPurple)) {
            Box(
                modifier = Modifier.fillMaxWidth().height(if (layout.compactHeight) 48.dp else 64.dp).background(DarkerHeaderPurple).padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) { Text("Basil", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge) }
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = if (layout.compactHeight) 8.dp else 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) { content(layout) }
            Row(
                modifier = Modifier.fillMaxWidth().background(DarkerHeaderPurple)
                    .padding(horizontal = 8.dp, vertical = if (layout.compactHeight) 6.dp else 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ModeButton("Purchase", true, large = layout.roomy) {}
                ModeButton("Consume", false, large = layout.roomy) {}
                ModeButton("Inventory", false, large = layout.roomy) {}
            }
        }
    }
}

@Composable
private fun PreviewCountdown() {
    Text("8\nReady to Scan...", color = Color.White, style = MaterialTheme.typography.bodyMedium)
}

@BasilLayoutPreviews
@Composable
private fun PurchaseResultPreview() = PreviewFrame { layout ->
    SuccessResultContent(
        currentState = ScannerViewModel.AppState.Success(
            message = "Purchased: Honey Nut Cheerios",
            stockMessage = "Now in stock: 3",
            product = previewProduct,
            currentStock = 3.0,
            stockId = "abc123",
            addedAmount = 1.0,
            lastScannedBarcode = "016000275287",
            parentStock = ParentStock(name = "Cereal", otherAmount = 5.0)
        ),
        currentMode = AppMode.PURCHASE,
        layout = layout,
        actions = SuccessActions()
    ) { PreviewCountdown() }
}

@BasilLayoutPreviews
@Composable
private fun ConsumeResultPreview() = PreviewFrame { layout ->
    SuccessResultContent(
        currentState = ScannerViewModel.AppState.Success(
            message = "Consumed: Honey Nut Cheerios",
            stockMessage = "2 left",
            product = previewProduct,
            currentStock = 2.0,
            transactionId = "tx1"
        ),
        currentMode = AppMode.CONSUME,
        layout = layout,
        actions = SuccessActions()
    ) { PreviewCountdown() }
}

@BasilLayoutPreviews
@Composable
private fun InventoryResultPreview() = PreviewFrame { layout ->
    val entries = listOf(
        StockEntry(id = 1, amount = 1.0, best_before_date = "2026-11-27", open = 1),
        StockEntry(id = 2, amount = 2.0, best_before_date = "2026-12-03"),
        StockEntry(id = 3, amount = 1.0, best_before_date = "2027-02-14"),
        StockEntry(id = 4, amount = 4.0, best_before_date = "2027-05-01"),
        StockEntry(id = 5, amount = 1.0, best_before_date = "2999-12-31")
    )
    InventoryResultContent(
        currentState = ScannerViewModel.AppState.InventoryResult(
            product = previewProduct,
            entries = entries,
            canOpen = true,
            canPrint = true,
            labelEntries = entries
        ),
        layout = layout,
        onPrintLabel = {},
        onOpenEntry = {},
        onAddToList = {}
    )
}

@Preview(name = "Expiration prompt, phone", widthDp = 411, heightDp = 891)
@Preview(name = "Expiration prompt, 7\" 800x480 (density 160)", widthDp = 800, heightDp = 480)
@Composable
private fun ExpirationPromptPreview() = MaterialTheme {
    ExpirationDatePrompt(product = previewProduct, estimatedPrice = null, onSubmit = {}, onCancel = {})
}

@Preview(name = "Quantity prompt, 7\" 800x480 (density 160)", widthDp = 800, heightDp = 480)
@Composable
private fun QuantityPromptPreview() = MaterialTheme {
    QuantityPrompt(
        title = "Quantity Purchased",
        question = "How many of this item did you buy?",
        product = previewProduct,
        initialQuantity = 1.0,
        presets = listOf(2.0, 3.0, 4.0, 6.0),
        confirmLabel = "Save",
        onConfirm = {},
        onCancel = {}
    )
}
