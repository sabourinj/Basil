package com.basil.grocyscanner.bazel.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.basil.grocyscanner.R
import com.basil.grocyscanner.bazel.ui.components.EditItemSheet
import com.basil.grocyscanner.bazel.ui.components.NewItemDraftSheet
import com.basil.grocyscanner.bazel.ui.screens.InventoryScreen
import com.basil.grocyscanner.bazel.ui.screens.RestockScreen
import com.basil.grocyscanner.bazel.ui.screens.SettingsScreen

/** The four tabs. Saved by name, so the open tab survives turning the device. */
enum class BazelTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    INVENTORY(R.string.nav_inventory, Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
    SCAN(R.string.nav_scan, Icons.Filled.QrCodeScanner, Icons.Outlined.QrCodeScanner),
    RESTOCK(R.string.nav_restock, Icons.Filled.ShoppingCart, Icons.Outlined.ShoppingCart),
    SETTINGS(R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings),
}

/**
 * Bazel's tabbed layout around Basil. Inventory, Shop and Settings are Bazel's screens,
 * reading Grocy through [viewModel]; Scan is Basil's own scanner, passed in as [scanContent].
 */
@Composable
fun BazelShell(
    viewModel: BazelViewModel,
    selectedTab: BazelTab,
    onSelectTab: (BazelTab) -> Unit,
    onOpenScannerSettings: () -> Unit,
    scanContent: @Composable () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Scans change stock behind Bazel's back: re-read Grocy when its screens come up
    LaunchedEffect(selectedTab) {
        if (selectedTab != BazelTab.SCAN) viewModel.refreshBackend(silent = true)
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        val isError = msg.contains("failed", ignoreCase = true) ||
            msg.contains("error", ignoreCase = true) ||
            msg.contains("HTTP ", ignoreCase = false) ||
            msg.contains("could not", ignoreCase = true) ||
            msg.contains("rejected", ignoreCase = true)
        snackbarHostState.showSnackbar(
            message = msg,
            duration = if (isError) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        viewModel.consumeSnackbar()
    }

    val restockBadge = (uiState.lowStockItems.map { it.id } + uiState.expiringSoonItems.map { it.id })
        .distinct()
        .size

    @Composable
    fun TabIcon(tab: BazelTab, selected: Boolean) {
        val badge = if (tab == BazelTab.RESTOCK) restockBadge else 0
        BadgedBox(badge = { if (badge > 0) Badge { Text(badge.toString()) } }) {
            Icon(
                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                contentDescription = stringResource(tab.labelRes),
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                if (selectedTab == BazelTab.INVENTORY) {
                    FloatingActionButton(
                        onClick = { viewModel.openBlankNewItemSheet(uiState.selectedLocationId) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("inventory_add_fab"),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add item manually")
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        BazelTab.entries.forEach { tab ->
                            val selected = tab == selectedTab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { onSelectTab(tab) },
                                icon = { TabIcon(tab, selected) },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    // Basil's scanner has its own top bar; don't let it pad for the status bar twice
                    .consumeWindowInsets(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail {
                        BazelTab.entries.forEach { tab ->
                            val selected = tab == selectedTab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { onSelectTab(tab) },
                                icon = { TabIcon(tab, selected) },
                                label = { Text(stringResource(tab.labelRes)) },
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        BazelTab.INVENTORY -> InventoryScreen(
                            uiState = uiState,
                            onSelectLocation = viewModel::setLocationFilter,
                            onSelectCategory = viewModel::setCategoryFilter,
                            onSearchQueryChange = viewModel::setSearchQuery,
                            onToggleLowStockOnly = viewModel::toggleLowStockOnly,
                            onToggleShowOutOfStock = viewModel::toggleShowOutOfStock,
                            onAdjustQuantity = viewModel::adjustItemQuantity,
                            onEditItem = viewModel::openEditItem,
                            onOpenScanner = { onSelectTab(BazelTab.SCAN) },
                            onAddManualItem = viewModel::openBlankNewItemSheet,
                            onRefreshBackend = { viewModel.refreshBackend() },
                        )

                        BazelTab.SCAN -> scanContent()

                        BazelTab.RESTOCK -> RestockScreen(
                            uiState = uiState,
                            onRestockItem = viewModel::restockItemToSafeLevel,
                            onConsumeItem = { item -> viewModel.adjustItemQuantity(item.id, -1) },
                            onEditItem = viewModel::openEditItem,
                            onUndoScanEvent = viewModel::undoScanEvent,
                            onTriggerNotificationNow = viewModel::triggerLowStockCheckNotificationNow,
                            onTriggerExpiringNotificationNow = viewModel::triggerExpiringCheckNotificationNow,
                            onToggleShoppingItemDone = viewModel::toggleShoppingListItemDone,
                            onRemoveShoppingItem = viewModel::removeShoppingListItem,
                            onAddNoteToShoppingList = viewModel::addNoteToShoppingList,
                            onAddLowStockItemToShoppingList = viewModel::addLowStockItemToShoppingList,
                            onAddMissingLowStockToShoppingList = viewModel::addMissingLowStockToShoppingList,
                            onClearDoneShoppingListItems = viewModel::clearDoneShoppingListItems,
                            onOpenShoppingItemProduct = viewModel::openShoppingListProductDetails,
                            onRefreshBackend = { viewModel.refreshBackend() },
                        )

                        BazelTab.SETTINGS -> SettingsScreen(
                            uiState = uiState,
                            onRefreshBackend = { viewModel.refreshBackend() },
                            onOpenScannerSettings = onOpenScannerSettings,
                            onToggleNotifications = viewModel::setNotificationsEnabled,
                            onToggleExpiringAlerts = viewModel::setExpiringAlertsEnabled,
                            onChangeExpiringSoonDays = viewModel::setExpiringSoonDays,
                            onToggleAutoLookup = viewModel::setAutoLookupUnknown,
                            onChangeGroceryThreshold = viewModel::setDefaultGroceryThreshold,
                            onChangeBatteryThreshold = viewModel::setDefaultBatteryThreshold,
                            onTriggerNotificationTest = viewModel::triggerLowStockCheckNotificationNow,
                            onTriggerExpiringNotificationTest = viewModel::triggerExpiringCheckNotificationNow,
                            onClearHistory = viewModel::clearScanHistory,
                        )
                    }
                }
            }
        }
    }

    uiState.activeDraft?.let { draft ->
        NewItemDraftSheet(
            draft = draft,
            availableLocations = uiState.locations,
            availableCategories = uiState.categories,
            isGrocyMode = true,
            isSaving = uiState.isSavingItem,
            errorMessage = uiState.sheetErrorMessage,
            onTextChange = viewModel::updateDraftText,
            onLocationChange = viewModel::updateDraftLocation,
            onCategoryChange = viewModel::updateDraftCategory,
            onProductGroupChange = viewModel::updateDraftProductGroup,
            onNumbersChange = viewModel::updateDraftNumbers,
            onSave = viewModel::saveActiveDraft,
            onDismiss = viewModel::dismissDraft,
        )
    }

    uiState.editingItem?.let { item ->
        EditItemSheet(
            item = item,
            availableLocations = uiState.locations,
            availableCategories = uiState.categories,
            isGrocyMode = true,
            isSaving = uiState.isSavingItem,
            errorMessage = uiState.sheetErrorMessage,
            onSave = viewModel::saveEditedItem,
            onDelete = viewModel::deleteItem,
            onDismiss = viewModel::dismissEditItem,
        )
    }

    // A +1 on the Inventory tab for a product marked Do Not Buy in Grocy
    uiState.pendingDoNotBuyPurchase?.let { pending ->
        AlertDialog(
            onDismissRequest = viewModel::dismissDoNotBuyPurchase,
            icon = { Icon(Icons.Default.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Do Not Buy") },
            text = {
                Text("${pending.item.name} is marked Do Not Buy in Grocy. Purchase ${pending.delta} ${pending.item.unit} anyway?")
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissDoNotBuyPurchase) { Text(stringResource(R.string.cancel_action)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::confirmDoNotBuyPurchase) {
                    Text("Purchase Anyway", color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
}
