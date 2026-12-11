package com.basil.grocyscanner.bazel.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.SubcomposeAsyncImage
import com.basil.grocyscanner.R
import com.basil.grocyscanner.bazel.data.local.DatabaseBackendMode
import com.basil.grocyscanner.bazel.domain.model.ExpirationHelper
import com.basil.grocyscanner.bazel.domain.model.InventoryItem
import com.basil.grocyscanner.bazel.domain.model.ScanEvent
import com.basil.grocyscanner.bazel.domain.model.ShoppingListItem
import com.basil.grocyscanner.bazel.ui.BazelUiState
import com.basil.grocyscanner.bazel.ui.components.QuantityStepperBox
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RestockScreen(
    uiState: BazelUiState,
    onRestockItem: (InventoryItem) -> Unit,
    onConsumeItem: (InventoryItem) -> Unit,
    onEditItem: (InventoryItem) -> Unit,
    onUndoScanEvent: (ScanEvent) -> Unit,
    onTriggerNotificationNow: () -> Unit,
    onTriggerExpiringNotificationNow: () -> Unit,
    onToggleShoppingItemDone: (ShoppingListItem) -> Unit,
    onRemoveShoppingItem: (ShoppingListItem) -> Unit,
    onAddNoteToShoppingList: (note: String, amount: Double) -> Unit,
    onAddLowStockItemToShoppingList: (InventoryItem) -> Unit,
    onAddMissingLowStockToShoppingList: () -> Unit,
    onClearDoneShoppingListItems: () -> Unit,
    onOpenShoppingItemProduct: (ShoppingListItem) -> Unit,
    onRefreshBackend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isGrocy = uiState.settings.backendMode == DatabaseBackendMode.GROCY
    var showAddShoppingItemDialog by remember { mutableStateOf(false) }

    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            },
        )
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = granted
    }

    val shoppingListItems = uiState.shoppingListItems
    val remainingShoppingCount = remember(shoppingListItems) { shoppingListItems.count { !it.isDone } }
    val doneShoppingCount = remember(shoppingListItems) { shoppingListItems.count { it.isDone } }
    val productIdsOnShoppingList = remember(shoppingListItems) {
        shoppingListItems.filter { !it.isDone }.mapNotNull { it.productId }.toSet()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "restock_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Shop",
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        val lowCount = uiState.lowStockItems.size
                        val expiringCount = uiState.expiringSoonItems.size
                        val subtitle = buildList {
                            if (isGrocy) add("$remainingShoppingCount to buy")
                            add("$lowCount low stock")
                            if (expiringCount > 0) add("$expiringCount expiring soon")
                        }.joinToString(" • ")
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (isGrocy) {
                            IconButton(
                                onClick = onRefreshBackend,
                                enabled = !uiState.isRefreshingBackend,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("restock_grocy_refresh_button"),
                            ) {
                                if (uiState.isRefreshingBackend) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Sync shopping list from Grocy",
                                    )
                                }
                            }
                        }
                        if (hasNotificationPermission) {
                            OutlinedButton(
                                onClick = onTriggerNotificationNow,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("restock_notify_now_button"),
                            ) {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Notify")
                            }
                        }
                    }
                }
            }

            if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item(key = "notification_permission_card") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    text = stringResource(R.string.notification_permission_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                            Text(
                                text = stringResource(R.string.notification_permission_rationale),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Button(
                                onClick = {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("enable_notifications_permission_button"),
                            ) {
                                Text(stringResource(R.string.enable_notifications))
                            }
                        }
                    }
                }
            }

            // 1. Grocy Shopping List section (first!)
            if (isGrocy) {
                item(key = "shopping_list_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ShoppingCart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    text = "Grocy Shopping List",
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                if (shoppingListItems.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                    ) {
                                        Text(
                                            text = "$remainingShoppingCount",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            TextButton(
                                onClick = { showAddShoppingItemDialog = true },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("shopping_list_add_button"),
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add")
                            }
                        }

                        if (uiState.lowStockItems.isNotEmpty() || doneShoppingCount > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (uiState.lowStockItems.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = onAddMissingLowStockToShoppingList,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("shopping_list_add_missing_button"),
                                    ) {
                                        Icon(
                                            Icons.Default.PlaylistAdd,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Add missing stock")
                                    }
                                }
                                if (doneShoppingCount > 0) {
                                    OutlinedButton(
                                        onClick = onClearDoneShoppingListItems,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("shopping_list_clear_done_button"),
                                    ) {
                                        Icon(
                                            Icons.Default.DoneAll,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Clear done ($doneShoppingCount)")
                                    }
                                }
                            }
                        }
                    }
                }

                if (shoppingListItems.isEmpty()) {
                    item(key = "shopping_list_empty") {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ShoppingCart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Your Grocy shopping list is empty",
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        text = "Add items manually or send low-stock alerts below straight to your list.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(
                        items = shoppingListItems,
                        key = { "shop_${it.id}" },
                    ) { shoppingItem ->
                        ShoppingListItemCard(
                            item = shoppingItem,
                            onToggleDone = { onToggleShoppingItemDone(shoppingItem) },
                            onRemove = { onRemoveShoppingItem(shoppingItem) },
                            onClick = if (shoppingItem.productId != null) {
                                { onOpenShoppingItemProduct(shoppingItem) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }

            // 2. Expiring Soon Alerts section
            if (uiState.expiringSoonItems.isNotEmpty()) {
                item(key = "expiring_soon_header") {
                    if (isGrocy) {
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Event,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "Expiring Soon",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                            ) {
                                Text(
                                    text = "${uiState.expiringSoonItems.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (hasNotificationPermission) {
                            TextButton(
                                onClick = onTriggerExpiringNotificationNow,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("restock_expiring_notify_button"),
                            ) {
                                Icon(
                                    Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Alert")
                            }
                        }
                    }
                }

                items(
                    items = uiState.expiringSoonItems,
                    key = { "exp_${it.id}" },
                ) { item ->
                    ExpiringSoonCard(
                        item = item,
                        onConsume = { onConsumeItem(item) },
                        onClick = { onEditItem(item) },
                    )
                }
            }

            // 3. Low Stock Alerts section
            item(key = "low_stock_header") {
                if (isGrocy || uiState.expiringSoonItems.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = if (uiState.lowStockItems.isNotEmpty()) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Low Stock Alerts",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (uiState.lowStockItems.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = "${uiState.lowStockItems.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }

            if (uiState.lowStockItems.isEmpty()) {
                item(key = "all_stocked") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(30.dp),
                            )
                            Column {
                                Text(
                                    text = "Everything is well stocked",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "Tracked items with a defined minimum are all above their low-stock thresholds.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            } else {
                items(
                    items = uiState.lowStockItems,
                    key = { "low_${it.id}" },
                ) { item ->
                    val productId = item.id.substringBefore('@').toIntOrNull()
                    val isAlreadyOnList = isGrocy && productId != null && productId in productIdsOnShoppingList
                    LowStockCard(
                        item = item,
                        isGrocyMode = isGrocy,
                        isOnShoppingList = isAlreadyOnList,
                        onAddToShoppingList = { onAddLowStockItemToShoppingList(item) },
                        onRestock = { onRestockItem(item) },
                        onClick = { onEditItem(item) },
                    )
                }
            }

            if (uiState.recentScanEvents.isNotEmpty()) {
                item(key = "activity_header") {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Recent Scan Activity",
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                }

                items(
                    items = uiState.recentScanEvents.take(15),
                    key = { "event_${it.id}" },
                ) { event ->
                    ScanEventRow(
                        event = event,
                        onUndo = { onUndoScanEvent(event) },
                    )
                }
            }
        }
    }

    if (showAddShoppingItemDialog) {
        AddShoppingListItemDialog(
            onDismiss = { showAddShoppingItemDialog = false },
            onAdd = { note, qty ->
                showAddShoppingItemDialog = false
                onAddNoteToShoppingList(note, qty.toDouble())
            },
        )
    }
}

@Composable
private fun ShoppingListItemCard(
    item: ShoppingListItem,
    onToggleDone: () -> Unit,
    onRemove: () -> Unit,
    onClick: (() -> Unit)?,
) {
    val contentAlpha = if (item.isDone) 0.58f else 1f
    val borderColor = when {
        item.isDone -> MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
        item.doNotBuy -> MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag("shopping_list_card_${item.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Checkbox(
                checked = item.isDone,
                onCheckedChange = { onToggleDone() },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("shopping_list_checkbox_${item.id}"),
            )

            if (!item.imageUrl.isNullOrBlank()) {
                SubcomposeAsyncImage(
                    model = item.imageUrl,
                    contentDescription = item.displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .alpha(contentAlpha)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Spacer(modifier = Modifier.width(4.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .alpha(contentAlpha),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.displayTitle,
                    style = MaterialTheme.typography.titleMedium.copy(
                        textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                val metaParts = buildList {
                    add(item.formattedAmount)
                    if (!item.shoppingListName.isNullOrBlank()) add(item.shoppingListName)
                    if (item.currentStock != null) add("In stock: ${item.currentStock}")
                    if (!item.locationName.isNullOrBlank()) add(item.locationName)
                }
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (item.doNotBuy) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = stringResource(R.string.do_not_buy_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }

                if (!item.productName.isNullOrBlank() && item.note.isNotBlank()) {
                    Text(
                        text = item.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("shopping_list_remove_${item.id}"),
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Remove ${item.displayTitle} from shopping list",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AddShoppingListItemDialog(
    onDismiss: () -> Unit,
    onAdd: (note: String, quantity: Int) -> Unit,
) {
    var note by remember { mutableStateOf("") }
    var quantity by remember { mutableIntStateOf(1) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to Shopping List") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Item or Note") },
                    placeholder = { Text("e.g., Paper towels or AA batteries") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (note.isNotBlank()) {
                                onAdd(note.trim(), quantity.coerceAtLeast(1))
                            }
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_shopping_item_note_input"),
                )
                QuantityStepperBox(
                    label = "Amount",
                    value = quantity,
                    onValueChange = { quantity = it.coerceAtLeast(1) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(note.trim(), quantity.coerceAtLeast(1)) },
                enabled = note.isNotBlank(),
                modifier = Modifier.testTag("add_shopping_item_confirm_button"),
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_action))
            }
        },
    )
}

@Composable
private fun LowStockCard(
    item: InventoryItem,
    isGrocyMode: Boolean,
    isOnShoppingList: Boolean,
    onAddToShoppingList: () -> Unit,
    onRestock: () -> Unit,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (item.doNotBuy || item.isOutOfStock) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val warningBadge: @Composable () -> Unit = {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (item.isOutOfStock) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = if (item.isOutOfStock) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                if (!item.imageUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = item.imageUrl,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        loading = { warningBadge() },
                        error = { warningBadge() },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                } else {
                    warningBadge()
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${item.effectiveLocationName} • ${item.quantity} ${item.unit} left (min ${item.lowStockThreshold})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (item.doNotBuy) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = stringResource(R.string.do_not_buy_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }
                if (!isGrocyMode) {
                    Button(
                        onClick = onRestock,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("restock_item_button_${item.id}"),
                    ) {
                        Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Purchase")
                    }
                }
            }

            if (isGrocyMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onAddToShoppingList,
                        enabled = !isOnShoppingList,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("low_stock_add_to_list_${item.id}"),
                    ) {
                        Icon(
                            imageVector = if (isOnShoppingList) Icons.Default.Check else Icons.Default.PlaylistAdd,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isOnShoppingList) "On List" else "Add to List")
                    }
                    Button(
                        onClick = onRestock,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("restock_item_button_${item.id}"),
                    ) {
                        Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Purchase")
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpiringSoonCard(
    item: InventoryItem,
    onConsume: () -> Unit,
    onClick: () -> Unit,
) {
    val daysUntil = remember(item.bestBeforeDate) {
        ExpirationHelper.daysUntilExpiration(item.bestBeforeDate)
    }
    val isExpired = (daysUntil ?: 0) < 0
    val statusLabel = daysUntil?.let { ExpirationHelper.formatExpirationLabel(it) } ?: "Expiring soon"

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (isExpired) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("expiring_soon_card_${item.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val fallbackBadge: @Composable () -> Unit = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isExpired) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Event,
                        contentDescription = null,
                        tint = if (isExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            if (!item.imageUrl.isNullOrBlank()) {
                SubcomposeAsyncImage(
                    model = item.imageUrl,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    loading = { fallbackBadge() },
                    error = { fallbackBadge() },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
            } else {
                fallbackBadge()
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildList {
                        add(item.effectiveLocationName)
                        add("${item.quantity} ${item.unit}")
                        if (!item.bestBeforeDate.isNullOrBlank()) add(item.bestBeforeDate)
                    }.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(
                    color = if (isExpired) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = statusLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isExpired) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            OutlinedButton(
                onClick = onConsume,
                enabled = item.quantity > 0,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("expiring_consume_button_${item.id}"),
            ) {
                Icon(Icons.Default.Remove, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Consume")
            }
        }
    }
}

@Composable
private fun ScanEventRow(
    event: ScanEvent,
    onUndo: () -> Unit,
) {
    val timeLabel = remember(event.timestamp) {
        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(event.timestamp))
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val deltaText = when {
                    event.delta > 0 -> "+${event.delta}"
                    event.delta < 0 -> "${event.delta}"
                    else -> "Updated"
                }
                Text(
                    text = "$deltaText · ${event.itemName}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    text = "${event.effectiveLocationName} • Stock: ${event.resultingQuantity} • $timeLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (event.delta != 0) {
                TextButton(
                    onClick = onUndo,
                    modifier = Modifier.testTag("undo_event_${event.id}"),
                ) {
                    Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.undo_action))
                }
            }
        }
    }
}
