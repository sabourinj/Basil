package com.basil.grocyscanner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.MoveDown
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import com.basil.grocyscanner.ui.screens.AuditScreen
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.basil.grocyscanner.R
import com.basil.grocyscanner.ui.components.BasilHeader
import com.basil.grocyscanner.ui.components.EditItemSheet
import com.basil.grocyscanner.ui.components.NewItemDraftSheet
import com.basil.grocyscanner.ui.screens.InventoryScreen
import com.basil.grocyscanner.ui.screens.RestockScreen
import com.basil.grocyscanner.ui.screens.PlanScreen
import com.basil.grocyscanner.ui.components.StockIcons
import com.basil.grocyscanner.ui.screens.DeviceSettings
import com.basil.grocyscanner.ui.inventory.ProductTarget
import com.basil.grocyscanner.ui.inventory.SheetStock
import com.basil.grocyscanner.domain.model.StockGroup
import com.basil.grocyscanner.ui.rememberCameraScanner
import kotlinx.coroutines.flow.Flow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.basil.grocyscanner.ui.screens.SettingsScreen

/** The tabs. Saved by name, so the open tab survives turning the device. */
enum class BasilTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    // Settings isn't in the tab bar: the header's gear opens it
    val inBar: Boolean = true,
) {
    // Scan first: scanning is what Basil is for, and the tab it opens on
    SCAN(R.string.nav_scan, Icons.Filled.QrCodeScanner, Icons.Outlined.QrCodeScanner),
    INVENTORY(R.string.nav_inventory, StockIcons.Filled, StockIcons.Outlined),
    PLAN(R.string.nav_plan, Icons.Filled.Restaurant, Icons.Outlined.Restaurant),
    RESTOCK(R.string.nav_restock, Icons.Filled.ShoppingCart, Icons.Outlined.ShoppingCart),
    SETTINGS(R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, inBar = false),
    // Opened from the header's Tools menu
    AUDIT(R.string.nav_audit, Icons.Filled.Style, Icons.Outlined.Style, inBar = false),
    ;

    companion object {
        val barTabs: List<BasilTab> = entries.filter { it.inBar }
    }
}

/**
 * Basil's tabbed layout. Inventory, Shop and Settings read Grocy through [viewModel];
 * Scan is the scanner, passed in as [scanContent] with its header actions in [scanActions].
 * Every tab shares one Basil header.
 */
@Composable
fun BasilShell(
    viewModel: BasilViewModel,
    selectedTab: BasilTab,
    onSelectTab: (BasilTab) -> Unit,
    // Where Settings' close button goes back to
    onCloseSettings: () -> Unit,
    deviceSettings: DeviceSettings,
    scanActions: @Composable RowScope.() -> Unit = {},
    scanContent: @Composable () -> Unit,
    // The product sheet with Basil's stock actions, for a product picked or scanned on Inventory
    productSheet: @Composable (target: ProductTarget, stock: List<SheetStock>, onEdit: (productId: Int) -> Unit, onDismiss: () -> Unit) -> Unit,
    // Scans from a hardware scanner while Inventory is open: they search
    inventoryScans: Flow<String>? = null,
    // Whether the Inventory search offers the camera
    cameraSearch: Boolean = false,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var productTarget by remember { mutableStateOf<ProductTarget?>(null) }
    // A scanned barcode searches, and opens its product when Grocy knows it
    fun searchFromScan(code: String) {
        viewModel.setSearchQuery(code)
        productTarget = ProductTarget.Scanned(code)
    }
    LaunchedEffect(inventoryScans) { inventoryScans?.collect { searchFromScan(it) } }
    var showToolsMenu by remember { mutableStateOf(false) }
    var showTransferPicker by remember { mutableStateOf(false) }
    var confirmDiscardAudit by remember { mutableStateOf(false) }
    val audit by viewModel.audit.collectAsStateWithLifecycle()
    // Leaving an audit with swipes not yet applied asks first
    fun closeAudit() {
        val session = audit.session
        if (session != null && audit.outcome == null && session.goneCount > 0) {
            confirmDiscardAudit = true
        } else {
            viewModel.endAudit()
            onCloseSettings()
        }
    }
    BackHandler(enabled = selectedTab == BasilTab.AUDIT) { closeAudit() }
    // After the app was closed in the middle of one, there's no audit left to show
    LaunchedEffect(selectedTab, audit.session) {
        if (selectedTab == BasilTab.AUDIT && audit.session == null) onCloseSettings()
    }
    val openSearchCamera = rememberCameraScanner(onScan = { searchFromScan(it) })
    val snackbarHostState = remember { SnackbarHostState() }

    // Scans change stock behind these screens' backs: re-read Grocy when they come up
    LaunchedEffect(selectedTab) {
        when (selectedTab) {
            BasilTab.INVENTORY, BasilTab.RESTOCK -> viewModel.refreshBackend(silent = true)
            BasilTab.PLAN -> viewModel.loadMealPlan()
            else -> Unit
        }
    }
    val mealPlan by viewModel.mealPlan.collectAsStateWithLifecycle()
    val mealIdeas by viewModel.mealIdeas.collectAsStateWithLifecycle()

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
    fun TabIcon(tab: BasilTab, selected: Boolean) {
        val badge = if (tab == BasilTab.RESTOCK) restockBadge else 0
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
                if (selectedTab == BasilTab.INVENTORY) {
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
                        BasilTab.barTabs.forEach { tab ->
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
                    // The shared header already sits below the status bar
                    .consumeWindowInsets(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail {
                        BasilTab.barTabs.forEach { tab ->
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

                Column(modifier = Modifier.weight(1f)) {
                    val syncAction: @Composable RowScope.() -> Unit = {
                        IconButton(
                            onClick = { viewModel.refreshBackend() },
                            enabled = !uiState.isRefreshingBackend,
                        ) {
                            if (uiState.isRefreshingBackend) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Sync, contentDescription = "Sync with Grocy")
                            }
                        }
                    }
                    // Settings lives behind the gear at the top right of every tab
                    val settingsAction: @Composable RowScope.() -> Unit = {
                        when (selectedTab) {
                            BasilTab.SETTINGS -> IconButton(onClick = onCloseSettings, modifier = Modifier.testTag("header_close_settings")) {
                                Icon(Icons.Default.Close, contentDescription = "Close settings")
                            }
                            BasilTab.AUDIT -> IconButton(onClick = { closeAudit() }, modifier = Modifier.testTag("header_close_audit")) {
                                Icon(Icons.Default.Close, contentDescription = "Close the audit")
                            }
                            else -> {
                                // Tools: things to do that aren't a tab of their own
                                Box {
                                    IconButton(onClick = { showToolsMenu = true }, modifier = Modifier.testTag("header_tools")) {
                                        Icon(Icons.Outlined.Handyman, contentDescription = stringResource(R.string.nav_tools))
                                    }
                                    DropdownMenu(expanded = showToolsMenu, onDismissRequest = { showToolsMenu = false }) {
                                        DropdownMenuItem(
                                            text = { Text("Stock audit") },
                                            leadingIcon = { Icon(Icons.Outlined.Style, contentDescription = null) },
                                            onClick = {
                                                showToolsMenu = false
                                                viewModel.startAudit()
                                                onSelectTab(BasilTab.AUDIT)
                                            },
                                            modifier = Modifier.testTag("tools_audit"),
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Transfer mode") },
                                            leadingIcon = { Icon(Icons.Default.MoveDown, contentDescription = null) },
                                            onClick = {
                                                showToolsMenu = false
                                                showTransferPicker = true
                                            },
                                            modifier = Modifier.testTag("tools_transfer"),
                                        )
                                    }
                                }
                                IconButton(onClick = { onSelectTab(BasilTab.SETTINGS) }, modifier = Modifier.testTag("header_settings")) {
                                    Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.nav_settings))
                                }
                            }
                        }
                    }
                    val title = stringResource(tab = selectedTab)
                    BasilHeader(
                        screenTitle = title,
                        actions = {
                            when (selectedTab) {
                                BasilTab.INVENTORY, BasilTab.RESTOCK -> syncAction()
                                BasilTab.SCAN -> scanActions()
                                BasilTab.PLAN -> IconButton(onClick = { viewModel.loadMealPlan() }, enabled = !mealPlan.isLoading) {
                                    if (mealPlan.isLoading) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.Sync, contentDescription = "Reload the meal plan")
                                    }
                                }
                                BasilTab.SETTINGS, BasilTab.AUDIT -> Unit
                            }
                            settingsAction()
                        },
                    )
                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        BasilTab.INVENTORY -> InventoryScreen(
                            uiState = uiState,
                            onSelectLocation = viewModel::setLocationFilter,
                            onSelectCategory = viewModel::setCategoryFilter,
                            onSearchQueryChange = viewModel::setSearchQuery,
                            onToggleLowStockOnly = viewModel::toggleLowStockOnly,
                            onToggleShowOutOfStock = viewModel::toggleShowOutOfStock,
                            onOpenProduct = { group ->
                                val productId = group.productKey.toIntOrNull()
                                if (productId != null) {
                                    productTarget = ProductTarget.Picked(productId, group.primary.name)
                                } else {
                                    viewModel.openEditItem(group.primary)
                                }
                            },
                            onScanSearch = if (cameraSearch) openSearchCamera else null,
                            onOpenScanner = { onSelectTab(BasilTab.SCAN) },
                            onAddManualItem = viewModel::openBlankNewItemSheet,
                            onRefreshBackend = { viewModel.refreshBackend() },
                        )

                        BasilTab.SCAN -> scanContent()

                        BasilTab.PLAN -> PlanScreen(
                            state = mealPlan,
                            onPreviousWeek = { viewModel.shiftMealPlanWeek(-1) },
                            onNextWeek = { viewModel.shiftMealPlanWeek(1) },
                            onThisWeek = viewModel::showThisWeeksMealPlan,
                            onRetry = { viewModel.loadMealPlan() },
                            mealIdeas = mealIdeas,
                            aiAvailable = deviceSettings.isAiEnabled && deviceSettings.hasGeminiKey,
                            onSuggestMeals = viewModel::suggestMeals,
                            onAddMealIdea = viewModel::addMealIdeaToPlan,
                            onDismissMealIdeas = viewModel::dismissMealIdeas,
                        )

                        BasilTab.RESTOCK -> RestockScreen(
                            uiState = uiState,
                            onRestockItem = viewModel::restockItemToSafeLevel,
                            onConsumeItem = { item -> viewModel.adjustItemQuantity(item.id, -1) },
                            onEditItem = viewModel::openEditItem,
                            onToggleShoppingItemDone = viewModel::toggleShoppingListItemDone,
                            onRemoveShoppingItem = viewModel::removeShoppingListItem,
                            onAddNoteToShoppingList = viewModel::addNoteToShoppingList,
                            onAddLowStockItemToShoppingList = viewModel::addLowStockItemToShoppingList,
                            onAddMissingLowStockToShoppingList = viewModel::addMissingLowStockToShoppingList,
                            onClearDoneShoppingListItems = viewModel::clearDoneShoppingListItems,
                            onOpenShoppingItemProduct = viewModel::openShoppingListProductDetails,
                            onRefreshBackend = { viewModel.refreshBackend() },
                        )

                        BasilTab.SETTINGS -> SettingsScreen(
                            uiState = uiState,
                            onRefreshBackend = { viewModel.refreshBackend() },
                            device = deviceSettings,
                            onToggleNotifications = viewModel::setNotificationsEnabled,
                            onToggleExpiringAlerts = viewModel::setExpiringAlertsEnabled,
                            onChangeExpiringSoonDays = viewModel::setExpiringSoonDays,
                            onToggleAutoLookup = viewModel::setAutoLookupUnknown,
                            onTriggerNotificationTest = viewModel::triggerLowStockCheckNotificationNow,
                            onTriggerExpiringNotificationTest = viewModel::triggerExpiringCheckNotificationNow,
                        )

                        BasilTab.AUDIT -> AuditScreen(
                            state = audit,
                            onSwipe = viewModel::auditSwipe,
                            onUndo = viewModel::auditUndo,
                            onReview = viewModel::auditReview,
                            onToggle = viewModel::auditToggle,
                            onApply = viewModel::applyAudit,
                            onClose = { closeAudit() },
                        )
                    }
                }
                }
            }
        }
    }

    productTarget?.let { target ->
        // Every location holding the product, kept live so the counts follow each tap
        val productKey = when (target) {
            is ProductTarget.Picked -> target.productId.toString()
            is ProductTarget.Scanned -> uiState.allItems
                .filter { it.barcode == target.barcode }
                .map { it.productKey }
                .distinct()
                .singleOrNull()
        }
        val rows = productKey?.let { key -> StockGroup.of(uiState.allItems.filter { it.productKey == key }).singleOrNull() }
            ?.let { group -> listOf(group.primary) + (group.rows - group.primary) }
            .orEmpty()
            // Places that ran out drop off, unless it's the product's only place
            .let { list -> if (list.size > 1) list.filter { it.quantity > 0 }.ifEmpty { list.take(1) } else list }
        productSheet(
            target,
            rows.map { item ->
                SheetStock(
                    quantity = item.quantity,
                    unit = item.unit,
                    locationName = item.locationName,
                    onIncrement = { viewModel.adjustItemQuantity(item.id, 1) },
                    onDecrement = { viewModel.adjustItemQuantity(item.id, -1) },
                )
            },
            { productId ->
                productTarget = null
                uiState.allItems.firstOrNull { it.productKey == productId.toString() }
                    ?.let(viewModel::openEditItem)
            },
            {
                productTarget = null
                // Opening or printing changes what Grocy holds
                viewModel.refreshBackend(silent = true)
            },
        )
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

    if (showTransferPicker) {
        BatchMoveModal(
            locations = deviceSettings.locations,
            onConfirm = { id, name ->
                showTransferPicker = false
                deviceSettings.onStartBatchMove(id, name)
            },
            onDismiss = { showTransferPicker = false },
        )
    }

    if (confirmDiscardAudit) {
        AlertDialog(
            onDismissRequest = { confirmDiscardAudit = false },
            title = { Text("Leave the audit?") },
            text = { Text("You've swiped ${audit.session?.goneCount ?: 0} gone. Nothing has changed in Grocy yet, and leaving drops them.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscardAudit = false
                    viewModel.auditReview(true)
                }) { Text("Review them") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        confirmDiscardAudit = false
                        viewModel.endAudit()
                        onCloseSettings()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Leave") }
            },
        )
    }

    // A +1 on the Inventory tab for a product marked Do Not Buy in Grocy
    uiState.pendingDoNotBuyPurchase?.let { pending ->
        DoNotBuyWarningDialog(
            productName = pending.item.name,
            message = "${pending.item.name} is marked Do Not Buy in Grocy. Purchase ${pending.delta} ${pending.item.unit} anyway?",
            onConfirm = viewModel::confirmDoNotBuyPurchase,
            onCancel = viewModel::dismissDoNotBuyPurchase,
        )
    }
}

@Composable
private fun stringResource(tab: BasilTab): String = stringResource(tab.labelRes)
