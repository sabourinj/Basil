package com.basil.grocyscanner.ui.inventory

import com.basil.grocyscanner.ui.theme.SheetPurple
import com.basil.grocyscanner.ui.theme.SheetScrim
import com.basil.grocyscanner.ui.components.ForwardScannerKeys
import com.basil.grocyscanner.ui.sheetBelowHeader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.ui.InventoryResultView
import com.basil.grocyscanner.ui.ScreenLayout
import com.basil.grocyscanner.ui.parentStockLabel
import com.basil.grocyscanner.ui.theme.DeepPurple
import com.basil.grocyscanner.ui.theme.ErrorRed
import com.basil.grocyscanner.viewmodel.ScannerViewModel
import com.basil.grocyscanner.viewmodel.ScannerViewModel.AppState

/** Which product the Inventory tab's product sheet is for. */
sealed interface ProductTarget {
    /** Picked from the list; [productId] is Grocy's. */
    data class Picked(val productId: Int, val name: String) : ProductTarget

    /** Scanned or typed into the search. */
    data class Scanned(
        val barcode: String,
        // Scanned on the Scan screen (Scan only's Stock mode), which shows a failed
        // lookup itself: the sheet then just closes instead of repeating it
        val fromScanScreen: Boolean = false,
    ) : ProductTarget
}

/** A −/+ stepper for the product at one location. */
class SheetStock(
    val quantity: Int,
    val unit: String,
    val locationName: String?,
    val onIncrement: () -> Unit,
    val onDecrement: () -> Unit,
)

/**
 * A product's stock, batch by batch, with Basil's label, open, shopping list and
 * Grocycode actions: what the Scan tab's old Inventory mode showed, now one tap from
 * the list. [onEdit] opens the product's details for editing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductStockSheet(
    scanner: ScannerViewModel,
    target: ProductTarget,
    // Gets the Grocy product id; null hides Edit
    onEdit: ((productId: Int) -> Unit)?,
    onDismiss: () -> Unit,
    // One per location holding the product; empty when the sheet can't tell which product it is
    stock: List<SheetStock> = emptyList(),
    // Grocy's stock changed from the sheet (a due date): the lists behind it should catch up
    onStockChanged: () -> Unit = {},
) {
    val state by scanner.state.collectAsState()
    // The batch whose due date is being changed
    var dueChip by remember(target) { mutableStateOf<BatchChip?>(null) }
    val locations by scanner.locations.collectAsState()
    // When a count changes, reload the batches without the loading spinner
    val counts = stock.map { it.quantity }
    val firstCounts = remember(target) { counts }
    LaunchedEffect(counts) {
        val productId = (state as? AppState.InventoryResult)?.product?.id
        if (counts != firstCounts && productId != null) {
            scanner.refreshProductStock(productId)
        }
    }
    LaunchedEffect(target) {
        when (target) {
            is ProductTarget.Picked -> scanner.showProductStock(target.productId)
            is ProductTarget.Scanned -> scanner.showProductStockByBarcode(target.barcode)
        }
    }
    val close = {
        scanner.resetState()
        onDismiss()
    }
    val errorsOnScanScreen = (target as? ProductTarget.Scanned)?.fromScanScreen == true
    if (errorsOnScanScreen && state is AppState.Error) {
        // Closes without clearing the error, so the Scan screen's own card shows it
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    ModalBottomSheet(
        onDismissRequest = close,
        modifier = Modifier.sheetBelowHeader(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetPurple,
        scrimColor = SheetScrim,
        contentColor = Color.White,
    ) {
        ForwardScannerKeys()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (val s = state) {
                is AppState.InventoryResult -> {
                    InventoryResultView(currentState = s, viewModel = scanner, layout = ScreenLayout.Phone) {
                        BatchChipRow(
                            entries = s.labelEntries,
                            locationName = { id -> locations.firstOrNull { it.id == id }?.name },
                            onChangeDue = { dueChip = it },
                        )
                        dueChip?.let { chip ->
                            EditBatchDialog(
                                chip = chip,
                                locations = locations,
                                onSave = { date, locationId ->
                                    dueChip = null
                                    scanner.setDueDate(s.product.id, chip.entryIds, date, locationId, onDone = onStockChanged)
                                },
                                onDismiss = { dueChip = null },
                            )
                        }
                    }
                    if (stock.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        QuantitySteppers(stock = stock, productName = s.product.name)
                    }
                    // Stock of the same parent product (e.g. other tortillas), just above Edit
                    s.parentStock?.let { parent ->
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            parentStockLabel(parent),
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth().testTag("sheet_parent_stock"),
                        )
                    }
                    if (onEdit != null) {
                        Spacer(modifier = Modifier.height(if (s.parentStock != null) 8.dp else 16.dp))
                        FilledTonalButton(onClick = { scanner.resetState(); onEdit(s.product.id) }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Edit product")
                        }
                    }
                }
                is AppState.Error -> {
                    Row(
                        modifier = Modifier.padding(vertical = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(28.dp))
                        Text(s.error, style = MaterialTheme.typography.titleMedium)
                    }
                }
                else -> {
                    // Loading, or the moment before the lookup starts
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color.White.copy(alpha = 0.7f))
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                "Loading...",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuantitySteppers(stock: List<SheetStock>, productName: String) {
    Surface(
        color = Color.Black.copy(alpha = 0.18f),
        contentColor = Color.White,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            stock.forEachIndexed { index, row ->
                if (index > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.12f)),
                    )
                }
                QuantityStepperRow(row, productName, showLocationFirst = stock.size > 1)
            }
        }
    }
}

@Composable
private fun QuantityStepperRow(stock: SheetStock, productName: String, showLocationFirst: Boolean) {
    val countText = "${stock.quantity} ${stock.unit}".trim()
    val location = stock.locationName?.takeIf { it.isNotBlank() }
    Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            // With several places, lead with where; with one, lead with how many
            if (showLocationFirst && location != null) {
                Text(location, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(countText, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f))
            } else {
                Text(countText, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                location?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                }
            }
        }
        val colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = Color.White,
            contentColor = DeepPurple,
            disabledContainerColor = Color.White.copy(alpha = 0.25f),
            disabledContentColor = DeepPurple.copy(alpha = 0.6f),
        )
        val where = location?.let { " in $it" }.orEmpty()
        FilledIconButton(
            onClick = stock.onDecrement,
            enabled = stock.quantity > 0,
            colors = colors,
            modifier = Modifier.size(52.dp).testTag("sheet_qty_dec"),
        ) {
            Icon(Icons.Filled.Remove, contentDescription = "Consume one $productName$where")
        }
        Spacer(modifier = Modifier.width(12.dp))
        FilledIconButton(
            onClick = stock.onIncrement,
            colors = colors,
            modifier = Modifier.size(52.dp).testTag("sheet_qty_inc"),
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Purchase one $productName$where")
        }
    }
}
