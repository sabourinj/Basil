package com.basil.grocyscanner.ui.screens

import androidx.compose.material.icons.filled.Edit
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.basil.grocyscanner.ui.PromptDialog
import androidx.compose.material.icons.filled.EditNote
import com.basil.grocyscanner.domain.model.ShoppingListNote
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingCart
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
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
import com.basil.grocyscanner.data.local.DatabaseBackendMode
import com.basil.grocyscanner.domain.model.ExpirationHelper
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ShoppingListItem
import com.basil.grocyscanner.ui.BasilUiState
import com.basil.grocyscanner.ui.components.QuantityStepperBox
import com.basil.grocyscanner.ui.components.bleedHorizontally

@Composable
fun RestockScreen(
    uiState: BasilUiState,
    // Each Grocy shopping list's Notes, empty or not, and saving them
    shoppingNotes: List<ShoppingListNote> = emptyList(),
    onSaveShoppingNotes: (listId: Int, text: String) -> Unit = { _, _ -> },
    onEditItem: (InventoryItem) -> Unit,
    onToggleShoppingItemDone: (ShoppingListItem) -> Unit,
    onRemoveShoppingItem: (ShoppingListItem) -> Unit,
    onAddNoteToShoppingList: (note: String, amount: Double) -> Unit,
    onAddLowStockItemToShoppingList: (InventoryItem) -> Unit,
    onAddExpiringItemToShoppingList: (InventoryItem) -> Unit,
    onAddMissingLowStockToShoppingList: () -> Unit,
    onClearDoneShoppingListItems: () -> Unit,
    onOpenShoppingItemProduct: (ShoppingListItem) -> Unit,
    onRefreshBackend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isGrocy = uiState.settings.backendMode == DatabaseBackendMode.GROCY
    var showAddShoppingItemDialog by remember { mutableStateOf(false) }
    var editingNotes by remember { mutableStateOf<ShoppingListNote?>(null) }
    // Low stock and expiring soon fold away until asked for
    var lowStockExpanded by rememberSaveable { mutableStateOf(false) }
    var expiringExpanded by rememberSaveable { mutableStateOf(false) }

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
                                    text = "Shopping List",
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
                        }

                        // One row that scrolls sideways; it runs into the list's side padding so
                        // chips slide off the screen edge rather than being cut 16dp short of it
                        Row(
                            modifier = Modifier
                                .bleedHorizontally(16.dp)
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                                OutlinedButton(
                                    onClick = { showAddShoppingItemDialog = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("shopping_list_add_button"),
                                ) {
                                    Icon(
                                        Icons.Default.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add item")
                                }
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
                                        Text("Add low stock")
                                    }
                                }
                                // Always shown so it's easy to find; greyed out until something is ticked
                                OutlinedButton(
                                    onClick = onClearDoneShoppingListItems,
                                    enabled = doneShoppingCount > 0,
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
                                    Text(if (doneShoppingCount > 0) "Clear done ($doneShoppingCount)" else "Clear done")
                                }
                                shoppingNotes.forEach { note ->
                                    OutlinedButton(
                                        onClick = { editingNotes = note },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("shopping_note_${note.listId}"),
                                    ) {
                                        Icon(
                                            Icons.Default.EditNote,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (shoppingNotes.size > 1) "Notes · ${note.listName}" else "Notes")
                                        // A dot says there's something written without showing it
                                        if (!note.isEmpty) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary),
                                            )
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
                    // By product group, A to Z; notes and ungrouped products last, under Other
                    val grouped = shoppingListItems
                        .groupBy { it.productGroupName }
                        .entries
                        .sortedWith(compareBy({ it.key == null }, { it.key?.lowercase() }))
                    val showGroupLabels = grouped.any { it.key != null }
                    grouped.forEach { (groupName, groupItems) ->
                        if (showGroupLabels) {
                            item(key = "shop_group_${groupName ?: "other"}") {
                                Text(
                                    text = (groupName ?: "Other").uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.padding(start = 6.dp, top = 4.dp),
                                )
                            }
                        }
                        items(
                            items = groupItems,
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
            }

            // 2. Low stock: what to buy next, folded away until asked for
            item(key = "low_stock_header") {
                if (isGrocy) {
                    Spacer(modifier = Modifier.height(6.dp))
                }
                CollapsibleSectionHeader(
                    icon = Icons.Default.WarningAmber,
                    iconTint = if (uiState.lowStockItems.isNotEmpty()) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    title = "Low Stock",
                    count = uiState.lowStockItems.size,
                    countContainer = MaterialTheme.colorScheme.secondaryContainer,
                    countContent = MaterialTheme.colorScheme.onSecondaryContainer,
                    expanded = lowStockExpanded,
                    onToggle = { lowStockExpanded = !lowStockExpanded },
                    testTag = "low_stock_toggle",
                )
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
            } else if (lowStockExpanded) {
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
                        onClick = { onEditItem(item) },
                    )
                }
            }

            // 3. Expiring soon: folded away until asked for
            if (uiState.expiringSoonItems.isNotEmpty()) {
                item(key = "expiring_soon_header") {
                    Spacer(modifier = Modifier.height(6.dp))
                    CollapsibleSectionHeader(
                        icon = Icons.Default.Event,
                        iconTint = MaterialTheme.colorScheme.error,
                        title = "Expiring Soon",
                        count = uiState.expiringSoonItems.size,
                        countContainer = MaterialTheme.colorScheme.errorContainer,
                        countContent = MaterialTheme.colorScheme.onErrorContainer,
                        expanded = expiringExpanded,
                        onToggle = { expiringExpanded = !expiringExpanded },
                        testTag = "expiring_soon_toggle",
                    )
                }

                if (expiringExpanded) {
                    items(
                        items = uiState.expiringSoonItems,
                        key = { "exp_${it.id}" },
                    ) { item ->
                        val productId = item.id.substringBefore('@').toIntOrNull()
                        ExpiringSoonCard(
                            item = item,
                            isGrocyMode = isGrocy,
                            isOnShoppingList = isGrocy && productId != null && productId in productIdsOnShoppingList,
                            onAddToShoppingList = { onAddExpiringItemToShoppingList(item) },
                            onClick = { onEditItem(item) },
                        )
                    }
                }
            }
        }
    }

    editingNotes?.let { note ->
        ShoppingNotesEditor(
            note = note,
            onSave = { text ->
                onSaveShoppingNotes(note.listId, text)
                editingNotes = null
            },
            onDismiss = { editingNotes = null },
        )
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
                    placeholder = { Text("e.g., Paper towels or olive oil") },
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
                }
            }
        }
    }
}

@Composable
private fun ExpiringSoonCard(
    item: InventoryItem,
    isGrocyMode: Boolean,
    isOnShoppingList: Boolean,
    onAddToShoppingList: () -> Unit,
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
            }

            // Same as Low Stock: put it on the list to replace, rather than eat it from here
            if (isGrocyMode) {
                OutlinedButton(
                    onClick = onAddToShoppingList,
                    enabled = !isOnShoppingList,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("expiring_add_to_list_${item.id}"),
                ) {
                    Icon(
                        imageVector = if (isOnShoppingList) Icons.Default.Check else Icons.Default.PlaylistAdd,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isOnShoppingList) "On List" else "Add to List")
                }
            }
        }
    }
}

/**
 * Edits a shopping list's Notes as plain text; saving writes them back to Grocy as
 * paragraphs. Unchanged notes aren't saved, so Grocy's own formatting stays until edited.
 */
@Composable
private fun ShoppingNotesEditor(
    note: ShoppingListNote,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val original = remember(note) { note.plainText }
    var text by rememberSaveable(note.listId) { mutableStateOf(original) }
    var confirmClear by rememberSaveable(note.listId) { mutableStateOf(false) }
    if (confirmClear) {
        ClearNotesPrompt(
            listName = note.listName,
            onConfirm = {
                confirmClear = false
                onSave("")
            },
            onCancel = { confirmClear = false },
        )
        return
    }
    PromptDialog(
        onDismissRequest = onDismiss,
        padding = 20.dp,
        top = {
            Text(
                if (note.isEmpty) "Add notes" else "Edit notes",
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                "Saved to ${note.listName.ifBlank { "the shopping list" }} in Grocy",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("Store hours, coupons, who's buying what…") },
                minLines = 5,
                maxLines = 12,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("shopping_note_editor"),
            )
            // Clearing saves straight to Grocy, so it only shows when there's something saved to clear
            if (!note.isEmpty) {
                TextButton(
                    onClick = { confirmClear = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .align(Alignment.End)
                        .testTag("shopping_note_clear"),
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Clear notes")
                }
            }
        },
        bottom = { sideBySide ->
            if (!sideBySide) Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) { Text("Cancel") }
                Button(
                    onClick = { onSave(text) },
                    enabled = text.trim() != original.trim(),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("shopping_note_save"),
                ) { Text("Save") }
            }
        },
    )
}

/** Asks before wiping a shopping list's Notes in Grocy. */
@Composable
private fun ClearNotesPrompt(
    listName: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val warning = MaterialTheme.colorScheme.error
    PromptDialog(
        onDismissRequest = onCancel,
        padding = 20.dp,
        highlight = warning,
        top = {
            Icon(
                Icons.Default.Delete,
                contentDescription = null,
                tint = warning,
                modifier = Modifier.size(48.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Clear the notes?",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "This empties the Notes on ${listName.ifBlank { "the shopping list" }} in Grocy. It can't be undone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        },
        bottom = { sideBySide ->
            if (!sideBySide) Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("shopping_note_clear_cancel"),
                ) { Text("Cancel") }
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = warning,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("shopping_note_clear_confirm"),
                ) { Text("Clear") }
            }
        },
    )
}

/** A Shop section's title, its count, and Expand/Collapse: the whole row toggles it. */
@Composable
private fun CollapsibleSectionHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    title: String,
    count: Int,
    countContainer: androidx.compose.ui.graphics.Color,
    countContent: androidx.compose.ui.graphics.Color,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = count > 0, onClick = onToggle)
            .heightIn(min = 48.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            Text(text = title, style = MaterialTheme.typography.titleLarge)
            if (count > 0) {
                Surface(shape = RoundedCornerShape(10.dp), color = countContainer) {
                    Text(
                        text = "$count",
                        style = MaterialTheme.typography.labelMedium,
                        color = countContent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
        if (count > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (expanded) "Collapse" else "Expand",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
