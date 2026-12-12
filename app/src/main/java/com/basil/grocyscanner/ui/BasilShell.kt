package com.basil.grocyscanner.ui

import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.SoupKitchen
import com.basil.grocyscanner.ui.components.LeftoverSheet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import com.basil.grocyscanner.ui.screens.AuditScreen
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
import kotlinx.coroutines.launch
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import com.basil.grocyscanner.ui.components.BasilSnackbar
import com.basil.grocyscanner.ui.components.BasilSnackbarVisuals
import com.basil.grocyscanner.ui.components.LocalBasilMessage
import com.basil.grocyscanner.ui.components.isErrorMessage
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
    // Opened from the Stock tab's header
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
    // Volume presses on Stock: each opens the search camera (and the next closes it)
    searchCameraOpens: Flow<Unit>? = null,
    // Scans in Scan only's Stock mode: they open the product's stock sheet, on any tab
    stockScans: Flow<String>? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var productTarget by remember { mutableStateOf<ProductTarget?>(null) }
    // A scanned barcode searches, and opens its product when Grocy knows it
    fun searchFromScan(code: String) {
        viewModel.setSearchQuery(code)
        productTarget = ProductTarget.Scanned(code)
    }
    LaunchedEffect(inventoryScans) { inventoryScans?.collect { searchFromScan(it) } }
    LaunchedEffect(stockScans) { stockScans?.collect { productTarget = ProductTarget.Scanned(it, fromScanScreen = true) } }
    var showTransferPicker by remember { mutableStateOf(false) }
    var showLeftover by remember { mutableStateOf(false) }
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
    val openSearchCamera = rememberCameraScanner(onScan = { searchFromScan(it) }, closeOnVolumeKeys = searchCameraOpens != null)
    LaunchedEffect(searchCameraOpens, cameraSearch) {
        if (cameraSearch) searchCameraOpens?.collect { openSearchCamera() }
    }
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
    val shoppingNotes by viewModel.shoppingListNotes.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        val isError = isErrorMessage(msg)
        snackbarHostState.showSnackbar(
            message = msg,
            duration = if (isError) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        viewModel.consumeSnackbar()
    }

    // What is still to buy: items on the shopping list not yet ticked off
    val restockBadge = uiState.shoppingListItems.count { !it.isDone }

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

    // Messages from deeper in (the camera) land in the same snackbar as everything else
    val snackbarScope = rememberCoroutineScope()
    val showMessage: (String, Boolean) -> Unit = remember(snackbarHostState) {
        { message, isError -> snackbarScope.launch { snackbarHostState.showSnackbar(BasilSnackbarVisuals(message, isError)) } }
    }
    CompositionLocalProvider(LocalBasilMessage provides showMessage) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            // Scan only (a dedicated scanner): no tab bar or rail, just Scan and Settings
            val showTabs = !deviceSettings.isScanOnly
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) { data -> BasilSnackbar(data) } },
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
                    if (showTabs && !useRail) {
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
                    if (showTabs && useRail) {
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
                                    IconButton(onClick = { onSelectTab(BasilTab.SETTINGS) }, modifier = Modifier.testTag("header_settings")) {
                                        Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.nav_settings))
                                    }
                                }
                            }
                        }
                        // Each screen's own tool, beside the gear: Transfer on Scan, the audit on Stock
                        val transferAction: @Composable RowScope.() -> Unit = {
                            IconButton(onClick = { showTransferPicker = true }, modifier = Modifier.testTag("header_transfer")) {
                                Icon(Icons.Default.MoveDown, contentDescription = "Transfer mode")
                            }
                        }
                        val leftoverAction: @Composable RowScope.() -> Unit = {
                            IconButton(onClick = { showLeftover = true }, modifier = Modifier.testTag("header_leftover")) {
                                Icon(Icons.Outlined.SoupKitchen, contentDescription = "Add leftovers")
                            }
                        }
                        val auditAction: @Composable RowScope.() -> Unit = {
                            IconButton(
                                onClick = {
                                    viewModel.startAudit()
                                    onSelectTab(BasilTab.AUDIT)
                                },
                                modifier = Modifier.testTag("header_audit"),
                            ) {
                                Icon(Icons.Outlined.Style, contentDescription = "Stock audit")
                            }
                        }
                        val title = stringResource(tab = selectedTab)
                        BasilHeader(
                            screenTitle = title,
                            actions = {
                                when (selectedTab) {
                                    // Stock, Shop and Plan refresh with a pull down, so no sync button
                                    BasilTab.INVENTORY -> auditAction()
                                    BasilTab.SCAN -> {
                                        scanActions()
                                        leftoverAction()
                                        transferAction()
                                    }
                                    BasilTab.RESTOCK, BasilTab.PLAN, BasilTab.SETTINGS, BasilTab.AUDIT -> Unit
                                }
                                settingsAction()
                            },
                        )
                    Box(modifier = Modifier.weight(1f)) {
                        when (selectedTab) {
                            BasilTab.INVENTORY -> PullToRefresh(uiState.isRefreshingBackend, { viewModel.refreshBackend(what = "Stock") }) { InventoryScreen(
                                uiState = uiState,
                                onSelectLocation = viewModel::setLocationFilter,
                                onSelectCategory = viewModel::setCategoryFilter,
                                onSearchQueryChange = viewModel::setSearchQuery,
                                onToggleLowStockOnly = viewModel::toggleLowStockOnly,
                                onToggleShowOutOfStock = viewModel::toggleShowOutOfStock,
                                onShowAllItems = viewModel::showAllItems,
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
                            ) }

                            BasilTab.SCAN -> scanContent()

                            BasilTab.PLAN -> PullToRefresh(mealPlan.isLoading, { viewModel.loadMealPlan(announce = true) }) { PlanScreen(
                                state = mealPlan,
                                onPreviousWeek = { viewModel.shiftMealPlanWeek(-1) },
                                onNextWeek = { viewModel.shiftMealPlanWeek(1) },
                                onThisWeek = viewModel::showThisWeeksMealPlan,
                                onRetry = { viewModel.loadMealPlan() },
                                mealIdeas = mealIdeas,
                                aiAvailable = deviceSettings.isAiEnabled && deviceSettings.hasGeminiKey,
                                onSuggestMeals = viewModel::askMealIdeas,
                                onRequestMeals = viewModel::suggestMeals,
                                stock = uiState.allItems,
                                onPlanLeftover = viewModel::planLeftover,
                                onAddMealIdea = { suggestion, day, section ->
                                    viewModel.addMealIdeaToPlan(suggestion, day, section?.id, section?.name)
                                },
                                onDismissMealIdeas = viewModel::dismissMealIdeas,
                                onPlanOnScreen = viewModel::setPlanOnScreen,
                                onSetMealDone = viewModel::setMealDone,
                                onDeleteMeal = viewModel::deleteMeal,
                                onMoveMeal = viewModel::moveMeal,
                            ) }

                            BasilTab.RESTOCK -> PullToRefresh(uiState.isRefreshingBackend, { viewModel.refreshBackend(what = "Shopping list") }) { RestockScreen(
                                uiState = uiState,
                                shoppingNotes = shoppingNotes,
                                onSaveShoppingNotes = viewModel::saveShoppingListNotes,
                                onEditItem = viewModel::openEditItem,
                                onToggleShoppingItemDone = viewModel::toggleShoppingListItemDone,
                                onRemoveShoppingItem = viewModel::removeShoppingListItem,
                                onAddNoteToShoppingList = viewModel::addNoteToShoppingList,
                                onAddLowStockItemToShoppingList = viewModel::addLowStockItemToShoppingList,
                                onAddExpiringItemToShoppingList = viewModel::addExpiringItemToShoppingList,
                                onAddMissingLowStockToShoppingList = viewModel::addMissingLowStockToShoppingList,
                                onClearDoneShoppingListItems = viewModel::clearDoneShoppingListItems,
                                onOpenShoppingItemProduct = viewModel::openShoppingListProductDetails,
                                onRefreshBackend = { viewModel.refreshBackend() },
                            ) }

                            BasilTab.SETTINGS -> SettingsScreen(
                                uiState = uiState,
                                onRefreshBackend = { viewModel.refreshBackend() },
                                device = deviceSettings,
                                onToggleNotifications = viewModel::setNotificationsEnabled,
                                onToggleExpiringAlerts = viewModel::setExpiringAlertsEnabled,
                                onChangeExpiringSoonDays = viewModel::setExpiringSoonDays,
                                onUnknownLookupChange = viewModel::setUnknownBarcodeLookup,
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
            item = remember(item.id, uiState.locations) { viewModel.withProductDefaultLocation(item) },
            availableLocations = uiState.locations,
            availableCategories = uiState.categories,
            isGrocyMode = true,
            isSaving = uiState.isSavingItem,
            errorMessage = uiState.sheetErrorMessage,
            dueRules = remember(item.id) { viewModel.productDueRules(item) },
            onSave = viewModel::saveEditedItem,
            onDelete = viewModel::deleteItem,
            onDismiss = viewModel::dismissEditItem,
            onPhotoTaken = viewModel::addProductPhoto,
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

    if (showLeftover) {
        LeftoverSheet(
            onAdd = viewModel::addLeftover,
            onDismiss = { showLeftover = false },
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

/**
 * Pull down to re-read Grocy, on every tab with a sync button. [refreshing] is that
 * button's spinner state; the pull's own spinner shows from the pull until the refresh
 * it started ends, not for the refreshes Basil starts by itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PullToRefresh(refreshing: Boolean, onRefresh: () -> Unit, content: @Composable () -> Unit) {
    var pulled by remember { mutableStateOf(false) }
    val isRefreshing by rememberUpdatedState(refreshing)
    LaunchedEffect(refreshing) { if (!refreshing) pulled = false }
    // A pull that never started a refresh (nothing to do) lets go on its own
    LaunchedEffect(pulled) {
        if (pulled) {
            delay(600)
            if (!isRefreshing) pulled = false
        }
    }
    PullToRefreshBox(
        isRefreshing = pulled,
        onRefresh = {
            pulled = true
            onRefresh()
        },
        modifier = Modifier.fillMaxSize(),
    ) { content() }
}
