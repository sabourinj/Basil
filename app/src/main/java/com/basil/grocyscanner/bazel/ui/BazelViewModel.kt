package com.basil.grocyscanner.bazel.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.basil.grocyscanner.bazel.data.local.BazelSettings
import com.basil.grocyscanner.bazel.data.local.DatabaseBackendMode
import com.basil.grocyscanner.bazel.data.remote.GrocyConnectionTestResult
import com.basil.grocyscanner.bazel.data.repository.InventoryRepository
import com.basil.grocyscanner.bazel.domain.model.ExpirationHelper
import com.basil.grocyscanner.bazel.domain.model.InventoryCategoryOption
import com.basil.grocyscanner.bazel.domain.model.InventoryItem
import com.basil.grocyscanner.bazel.domain.model.InventoryLocationOption
import com.basil.grocyscanner.bazel.domain.model.ItemCategorizer
import com.basil.grocyscanner.bazel.domain.model.ItemCategory
import com.basil.grocyscanner.bazel.domain.model.LookupSource
import com.basil.grocyscanner.bazel.domain.model.NewItemDraft
import com.basil.grocyscanner.bazel.domain.model.ScanEvent
import com.basil.grocyscanner.bazel.domain.model.ScanMode
import com.basil.grocyscanner.bazel.domain.model.ScanOutcome
import com.basil.grocyscanner.bazel.domain.model.ShoppingListItem
import com.basil.grocyscanner.bazel.domain.model.UNGROUPED_CATEGORY_ID
import com.basil.grocyscanner.bazel.notifications.LowStockCheckWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Job
import com.basil.grocyscanner.bazel.domain.model.MealPlanWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ScanFeedbackBanner(
    val title: String,
    val subtitle: String,
    val isRemoval: Boolean,
    val isLowStockWarning: Boolean,
)

data class PendingDoNotBuyPurchase(
    val item: InventoryItem,
    val delta: Int,
    val fromScanner: Boolean = false,
)

data class BazelUiState(
    val allItems: List<InventoryItem> = emptyList(),
    val filteredItems: List<InventoryItem> = emptyList(),
    val lowStockItems: List<InventoryItem> = emptyList(),
    val expiringSoonItems: List<InventoryItem> = emptyList(),
    val shoppingListItems: List<ShoppingListItem> = emptyList(),
    val locations: List<InventoryLocationOption> = emptyList(),
    val categories: List<InventoryCategoryOption> = emptyList(),
    val recentScanEvents: List<ScanEvent> = emptyList(),
    val settings: BazelSettings = BazelSettings(),
    val isLoadingInventory: Boolean = true,
    val isRefreshingBackend: Boolean = false,
    val syncError: String? = null,
    val selectedLocationId: String? = null,
    val selectedLocationFilter: InventoryLocationOption? = null,
    val selectedCategoryId: String? = null,
    val searchQuery: String = "",
    val showLowStockOnly: Boolean = false,
    val showOutOfStock: Boolean = false,
    val outOfStockCount: Int = 0,
    val visibleScopeCount: Int = 0,
    // The Stock tab's location cards: the counts narrow to what the search matches
    val stockLocations: List<InventoryLocationOption> = emptyList(),
    val searchScopeCount: Int = 0,
    val searchLowCount: Int = 0,
    val scanMode: ScanMode = ScanMode.ADD,
    val isLookingUpBarcode: Boolean = false,
    val activeDraft: NewItemDraft? = null,
    val draftManualCategoryOverride: Boolean = false,
    val editingItem: InventoryItem? = null,
    val isSavingItem: Boolean = false,
    val sheetErrorMessage: String? = null,
    val unknownRemoveBarcode: String? = null,
    val pendingDoNotBuyPurchase: PendingDoNotBuyPurchase? = null,
    val scanFeedbackBanner: ScanFeedbackBanner? = null,
    val snackbarMessage: String? = null,
)

private sealed interface StreamState<out T> {
    data object Loading : StreamState<Nothing>
    data class Ready<T>(val data: T) : StreamState<T>
    data class Error(val message: String) : StreamState<Nothing>
}

private data class FilterState(
    val selectedLocationId: String? = null,
    val selectedCategoryId: String? = null,
    val query: String = "",
    val lowStockOnly: Boolean = false,
    val showOutOfStock: Boolean = false,
    val scanMode: ScanMode = ScanMode.ADD,
)

private data class SheetAndFeedbackState(
    val isLookingUp: Boolean = false,
    val isRefreshingBackend: Boolean = false,
    val activeDraft: NewItemDraft? = null,
    val manualCategoryOverride: Boolean = false,
    val manualLocationOverride: Boolean = false,
    val editingItem: InventoryItem? = null,
    val isSavingItem: Boolean = false,
    val sheetErrorMessage: String? = null,
    val unknownRemoveBarcode: String? = null,
    val pendingDoNotBuyPurchase: PendingDoNotBuyPurchase? = null,
    val scanFeedbackBanner: ScanFeedbackBanner? = null,
    val snackbarMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
/** The Plan tab: which week is showing and what Grocy has planned for it. */
data class MealPlanUiState(
    val weekStart: LocalDate,
    val week: MealPlanWeek? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
)

/** The first day of this week, by the device's locale (Monday or Sunday). */
fun currentWeekStart(today: LocalDate = LocalDate.now()): LocalDate =
    today.with(TemporalAdjusters.previousOrSame(WeekFields.of(Locale.getDefault()).firstDayOfWeek))

class BazelViewModel(
    private val repository: InventoryRepository,
    private val currentUserId: String,
    private val appContext: Context,
) : ViewModel() {

    private val filterState = MutableStateFlow(FilterState())
    private val sheetState = MutableStateFlow(SheetAndFeedbackState())
    private val reloadTrigger = MutableStateFlow(0)

    private val itemsStream = reloadTrigger.flatMapLatest {
        repository.observeItems(currentUserId)
            .map<List<InventoryItem>, StreamState<List<InventoryItem>>> { StreamState.Ready(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing inventory items", error)
                emit(StreamState.Error(error.message ?: "Failed to sync inventory"))
            }
    }

    private val locationsStream = reloadTrigger.flatMapLatest {
        repository.observeLocations()
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing locations", error)
                emit(emptyList())
            }
    }

    private val categoriesStream = reloadTrigger.flatMapLatest {
        repository.observeCategories()
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing categories", error)
                emit(emptyList())
            }
    }

    private val shoppingListStream = reloadTrigger.flatMapLatest {
        repository.observeShoppingList()
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing shopping list", error)
                emit(emptyList())
            }
    }

    private val eventsStream = repository.observeRecentScanEvents(currentUserId)
        .map<List<ScanEvent>, List<ScanEvent>> { it }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing scan events", error)
            emit(emptyList())
        }

    private val inventoryMetaFlow = combine(
        itemsStream,
        locationsStream,
        categoriesStream,
    ) { itemsState, locations, categories ->
        Triple(itemsState, locations, categories)
    }

    private val secondaryDataFlow = combine(
        shoppingListStream,
        eventsStream,
        repository.settingsFlow,
    ) { shoppingList, events, settings ->
        Triple(shoppingList, events, settings)
    }

    private val coreDataFlow = combine(
        inventoryMetaFlow,
        secondaryDataFlow,
    ) { (itemsState, locations, categories), (shoppingList, events, settings) ->
        CoreDataBundle(
            itemsState = itemsState,
            locations = locations,
            categories = categories,
            shoppingList = shoppingList,
            recentEvents = events,
            settings = settings,
        )
    }

    val uiState: StateFlow<BazelUiState> = combine(
        coreDataFlow,
        filterState,
        sheetState,
    ) { core, filters, sheets ->
        val allItems = (core.itemsState as? StreamState.Ready)?.data.orEmpty()
        // One entry per product: Grocy's min stock is the product's, wherever its stock sits
        val lowStockItems = allItems
            .filter { it.isLowStock }
            .groupBy { it.productKey }
            .values
            .map { rows -> rows.firstOrNull { !it.id.contains('@') } ?: rows.first() }
            .sortedWith(compareBy<InventoryItem> { it.productQuantity.takeIf { q -> q >= 0 } ?: it.quantity }.thenByDescending { it.updatedAt })
        val expiringSoonItems = allItems
            .filter { ExpirationHelper.isExpiringSoon(it, core.settings.expiringSoonDays) }
            .sortedWith(
                compareBy<InventoryItem> {
                    ExpirationHelper.daysUntilExpiration(it.bestBeforeDate) ?: Int.MAX_VALUE
                }.thenBy { it.name.lowercase() },
            )
        val isLoading = core.itemsState is StreamState.Loading
        val syncError = (core.itemsState as? StreamState.Error)?.message
        val isGrocy = core.settings.backendMode == DatabaseBackendMode.GROCY

        val visibleScopeItems = if (filters.showOutOfStock) allItems else allItems.filter { it.quantity > 0 }
        val itemLocationKey: (InventoryItem) -> String = { item -> item.locationId.orEmpty() }

        val queryTrimmed = filters.query.trim().lowercase()
        val matchesQuery: (InventoryItem) -> Boolean = { item ->
            queryTrimmed.isBlank() ||
                item.name.lowercase().contains(queryTrimmed) ||
                item.brand.lowercase().contains(queryTrimmed) ||
                item.effectiveCategoryName.lowercase().contains(queryTrimmed) ||
                item.effectiveLocationName.lowercase().contains(queryTrimmed) ||
                item.barcode?.lowercase()?.contains(queryTrimmed) == true ||
                item.notes.lowercase().contains(queryTrimmed)
        }
        val searchScopeItems = visibleScopeItems.filter(matchesQuery)
        val searchLowItems = allItems.filter { it.isLowStock && matchesQuery(it) }

        val enrichedLocations = core.locations.map { loc ->
            loc.copy(
                itemCount = visibleScopeItems.count { itemLocationKey(it) == loc.id },
                lowCount = allItems.filter { it.isLowStock && itemLocationKey(it) == loc.id }.distinctBy { it.productKey }.size,
            )
        }

        val stockLocations = enrichedLocations.map { loc ->
            loc.copy(
                itemCount = searchScopeItems.count { itemLocationKey(it) == loc.id },
                lowCount = searchLowItems.filter { itemLocationKey(it) == loc.id }.distinctBy { it.productKey }.size,
            )
        }

        val activeLocationId = filters.selectedLocationId?.takeIf { id ->
            enrichedLocations.isEmpty() || enrichedLocations.any { it.id == id }
        }
        val selectedLocationOption = activeLocationId?.let { id ->
            enrichedLocations.firstOrNull { it.id == id }
        }
        val locationScopedVisibleItems = if (activeLocationId == null) {
            visibleScopeItems
        } else {
            visibleScopeItems.filter { itemLocationKey(it) == activeLocationId }
        }

        val enrichedCategories = if (isGrocy) {
            val baseCategories = core.categories.map { cat ->
                cat.copy(itemCount = locationScopedVisibleItems.count { it.productGroupId == cat.id })
            }
            val ungroupedCount = locationScopedVisibleItems.count { it.productGroupId == null }
            if (ungroupedCount > 0) {
                baseCategories + InventoryCategoryOption(
                    id = UNGROUPED_CATEGORY_ID,
                    name = "Ungrouped",
                    itemCount = ungroupedCount,
                )
            } else {
                baseCategories
            }
        } else {
            core.categories
                .map { cat ->
                    cat.copy(itemCount = locationScopedVisibleItems.count { it.category.name == cat.id })
                }
        }

        val activeCategoryId = filters.selectedCategoryId?.takeIf { id ->
            enrichedCategories.isEmpty() || enrichedCategories.any { it.id == id }
        }

        val filtered = allItems.filter { item ->
            val matchesLocation = activeLocationId == null || itemLocationKey(item) == activeLocationId
            val matchesCategory = activeCategoryId == null || if (isGrocy) {
                if (activeCategoryId == UNGROUPED_CATEGORY_ID) {
                    item.productGroupId == null
                } else {
                    item.productGroupId == activeCategoryId
                }
            } else {
                item.category.name == activeCategoryId
            }
            val matchesLow = !filters.lowStockOnly || item.isLowStock
            val matchesInStock = filters.showOutOfStock || filters.lowStockOnly || item.quantity > 0
            matchesLocation && matchesCategory && matchesLow && matchesInStock && matchesQuery(item)
        }

        BazelUiState(
            allItems = allItems,
            filteredItems = filtered,
            lowStockItems = lowStockItems,
            expiringSoonItems = expiringSoonItems,
            shoppingListItems = core.shoppingList,
            locations = enrichedLocations,
            categories = enrichedCategories,
            recentScanEvents = core.recentEvents,
            settings = core.settings,
            isLoadingInventory = isLoading,
            isRefreshingBackend = sheets.isRefreshingBackend,
            syncError = syncError,
            selectedLocationId = activeLocationId,
            selectedLocationFilter = selectedLocationOption,
            selectedCategoryId = activeCategoryId,
            searchQuery = filters.query,
            showLowStockOnly = filters.lowStockOnly,
            showOutOfStock = filters.showOutOfStock,
            outOfStockCount = allItems.count { it.quantity <= 0 },
            // Products, not location rows: a product in two places is one
            visibleScopeCount = visibleScopeItems.distinctBy { it.productKey }.size,
            stockLocations = stockLocations,
            searchScopeCount = searchScopeItems.distinctBy { it.productKey }.size,
            searchLowCount = searchLowItems.distinctBy { it.productKey }.size,
            scanMode = filters.scanMode,
            isLookingUpBarcode = sheets.isLookingUp,
            activeDraft = sheets.activeDraft,
            draftManualCategoryOverride = sheets.manualCategoryOverride,
            editingItem = sheets.editingItem,
            isSavingItem = sheets.isSavingItem,
            sheetErrorMessage = sheets.sheetErrorMessage,
            unknownRemoveBarcode = sheets.unknownRemoveBarcode,
            pendingDoNotBuyPurchase = sheets.pendingDoNotBuyPurchase,
            scanFeedbackBanner = sheets.scanFeedbackBanner,
            snackbarMessage = sheets.snackbarMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = BazelUiState(),
    )

    fun setLocationFilter(locationId: String?) {
        filterState.update { it.copy(selectedLocationId = locationId) }
    }

    fun setCategoryFilter(categoryId: String?) {
        filterState.update { it.copy(selectedCategoryId = categoryId) }
    }

    fun setSearchQuery(query: String) {
        filterState.update { it.copy(query = query) }
    }

    fun toggleLowStockOnly() {
        filterState.update { it.copy(lowStockOnly = !it.lowStockOnly) }
    }

    fun toggleShowOutOfStock() {
        filterState.update { it.copy(showOutOfStock = !it.showOutOfStock) }
    }

    fun setScanMode(mode: ScanMode) {
        filterState.update { it.copy(scanMode = mode) }
    }

    fun onBarcodeDetected(rawBarcode: String) {
        val clean = rawBarcode.trim()
        if (clean.isBlank()) return
        val currentSheets = sheetState.value
        if (
            currentSheets.isLookingUp ||
            currentSheets.activeDraft != null ||
            currentSheets.unknownRemoveBarcode != null ||
            currentSheets.pendingDoNotBuyPurchase != null
        ) {
            return
        }

        val currentMode = filterState.value.scanMode
        viewModelScope.launch {
            sheetState.update { it.copy(isLookingUp = true, unknownRemoveBarcode = null) }
            val result = repository.handleBarcodeScanned(currentUserId, clean, currentMode)
            result.onSuccess { outcome ->
                when (outcome) {
                    is ScanOutcome.Incremented -> {
                        val item = outcome.item
                        sheetState.update {
                            it.copy(
                                isLookingUp = false,
                                scanFeedbackBanner = ScanFeedbackBanner(
                                    title = "Purchased +1 · ${item.name}",
                                    subtitle = "${item.effectiveLocationName} • Now ${item.quantity} ${item.unit}",
                                    isRemoval = false,
                                    isLowStockWarning = false,
                                ),
                            )
                        }
                    }

                    is ScanOutcome.Decremented -> {
                        val item = outcome.item
                        sheetState.update {
                            it.copy(
                                isLookingUp = false,
                                scanFeedbackBanner = ScanFeedbackBanner(
                                    title = "Consumed -1 · ${item.name}",
                                    subtitle = if (item.isLowStock) {
                                        "Low stock! Only ${item.quantity} ${item.unit} left (min ${item.lowStockThreshold})"
                                    } else {
                                        "${item.effectiveLocationName} • ${item.quantity} ${item.unit} remaining"
                                    },
                                    isRemoval = true,
                                    isLowStockWarning = item.isLowStock,
                                ),
                            )
                        }
                    }

                    is ScanOutcome.UnknownForRemove -> {
                        sheetState.update {
                            it.copy(
                                isLookingUp = false,
                                unknownRemoveBarcode = outcome.barcode,
                            )
                        }
                    }

                    is ScanOutcome.DoNotBuyWarning -> {
                        sheetState.update {
                            it.copy(
                                isLookingUp = false,
                                pendingDoNotBuyPurchase = PendingDoNotBuyPurchase(
                                    item = outcome.item,
                                    delta = 1,
                                    fromScanner = true,
                                ),
                            )
                        }
                    }

                    is ScanOutcome.NewItemDraftReady -> {
                        sheetState.update {
                            it.copy(
                                isLookingUp = false,
                                activeDraft = outcome.draft,
                                sheetErrorMessage = null,
                                manualCategoryOverride = false,
                                manualLocationOverride = false,
                            )
                        }
                    }
                }
            }.onFailure { error ->
                sheetState.update {
                    it.copy(
                        isLookingUp = false,
                        snackbarMessage = "Scan error: ${error.localizedMessage ?: "Unable to sync"}",
                    )
                }
            }
        }
    }

    fun lookupAndAddUnknownBarcode(barcode: String) {
        viewModelScope.launch {
            sheetState.update { it.copy(isLookingUp = true, unknownRemoveBarcode = null) }
            try {
                val rawDraft = repository.lookupForDraft(barcode)
                val stateSnapshot = uiState.value
                val locations = stateSnapshot.locations
                val isGrocy = stateSnapshot.settings.backendMode == DatabaseBackendMode.GROCY
                val suggestedLoc = if (isGrocy) {
                    locations.firstOrNull()
                } else {
                    null
                }
                val suggestedGroup = if (isGrocy) {
                    suggestCategoryOption(stateSnapshot.categories, rawDraft.category, rawDraft.name)
                } else {
                    null
                }
                val draft = rawDraft.copy(
                    locationId = suggestedLoc?.id ?: rawDraft.locationId,
                    locationName = suggestedLoc?.name ?: rawDraft.locationName,
                    productGroupId = suggestedGroup?.id,
                    productGroupName = suggestedGroup?.name,
                )
                sheetState.update {
                    it.copy(
                        isLookingUp = false,
                        activeDraft = draft,
                        manualCategoryOverride = false,
                        manualLocationOverride = false,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                sheetState.update {
                    it.copy(
                        isLookingUp = false,
                        snackbarMessage = "Could not look up barcode: ${e.message}",
                    )
                }
            }
        }
    }

    fun openBlankNewItemSheet(defaultLocationId: String? = uiState.value.selectedLocationId) {
        val state = uiState.value
        val selectedLoc = defaultLocationId?.let { id ->
            state.locations.firstOrNull { it.id == id }
        } ?: state.locations.firstOrNull()
        val defaultCategory = ItemCategory.PANTRY
        val preselectedGroup = if (state.settings.backendMode == DatabaseBackendMode.GROCY) {
            state.selectedCategoryId
                ?.takeIf { it != UNGROUPED_CATEGORY_ID }
                ?.let { id -> state.categories.firstOrNull { it.id == id } }
        } else {
            null
        }
        sheetState.update {
            it.copy(
                activeDraft = NewItemDraft(
                    barcode = null,
                    name = "",
                    brand = "",
                    category = defaultCategory,
                    quantity = 1,
                    unit = defaultCategory.defaultUnit,
                    lowStockThreshold = defaultCategory.defaultLowThreshold,
                    imageUrl = null,
                    notes = "",
                    categorizationReason = "Will auto-categorize as you type",
                    source = LookupSource.ManualEntry,
                    locationId = selectedLoc?.id,
                    locationName = selectedLoc?.name,
                    productGroupId = preselectedGroup?.id,
                    productGroupName = preselectedGroup?.name,
                ),
                manualCategoryOverride = preselectedGroup != null,
                manualLocationOverride = defaultLocationId != null && selectedLoc != null,
                sheetErrorMessage = null,
            )
        }
    }

    fun updateDraftText(name: String, brand: String, notes: String) {
        val current = sheetState.value.activeDraft ?: return
        val manualOverride = sheetState.value.manualCategoryOverride
        val state = uiState.value
        val settings = state.settings
        val isGrocy = settings.backendMode == DatabaseBackendMode.GROCY

        val updated = if (!manualOverride) {
            val cat = ItemCategorizer.categorize(
                name = name,
                brand = brand,
                notes = notes,
            )
            val suggestedGroup = if (isGrocy) {
                suggestCategoryOption(state.categories, cat.category, name)
            } else {
                null
            }
            current.copy(
                name = name,
                brand = brand,
                notes = notes,
                category = cat.category,
                unit = cat.suggestedUnit,
                lowStockThreshold = cat.suggestedThreshold,
                categorizationReason = if (suggestedGroup != null) {
                    "Matched Grocy group: ${suggestedGroup.name}"
                } else {
                    cat.reason
                },
                productGroupId = suggestedGroup?.id ?: current.productGroupId,
                productGroupName = suggestedGroup?.name ?: current.productGroupName,
            )
        } else {
            current.copy(name = name, brand = brand, notes = notes)
        }
        sheetState.update { it.copy(activeDraft = updated) }
    }

    fun updateDraftLocation(location: InventoryLocationOption) {
        val current = sheetState.value.activeDraft ?: return
        sheetState.update {
            it.copy(
                activeDraft = current.copy(
                    locationId = location.id,
                    locationName = location.name,
                ),
                manualLocationOverride = true,
            )
        }
    }

    fun updateDraftCategory(category: ItemCategory) {
        val current = sheetState.value.activeDraft ?: return
        sheetState.update {
            it.copy(
                activeDraft = current.copy(
                    category = category,
                    unit = category.defaultUnit,
                    categorizationReason = "Manually selected: ${category.displayName}",
                ),
                manualCategoryOverride = true,
            )
        }
    }

    fun updateDraftProductGroup(group: InventoryCategoryOption?) {
        val current = sheetState.value.activeDraft ?: return
        sheetState.update {
            it.copy(
                activeDraft = current.copy(
                    productGroupId = group?.id ?: UNGROUPED_CATEGORY_ID,
                    productGroupName = group?.name,
                    categorizationReason = if (group != null) {
                        "Grocy group: ${group.name}"
                    } else {
                        "Grocy group: Ungrouped"
                    },
                ),
                manualCategoryOverride = true,
            )
        }
    }

    fun updateDraftNumbers(quantity: Int, unit: String, threshold: Int, barcode: String?) {
        val current = sheetState.value.activeDraft ?: return
        sheetState.update {
            it.copy(
                activeDraft = current.copy(
                    quantity = quantity.coerceAtLeast(0),
                    unit = unit,
                    lowStockThreshold = threshold.coerceAtLeast(0),
                    barcode = barcode?.takeIf { b -> b.isNotBlank() },
                ),
            )
        }
    }

    fun saveActiveDraft() {
        val currentState = sheetState.value
        val draft = currentState.activeDraft ?: return
        if (currentState.isSavingItem || draft.name.isBlank()) return
        viewModelScope.launch {
            sheetState.update { it.copy(isSavingItem = true, sheetErrorMessage = null) }
            val result = repository.saveItem(
                userId = currentUserId,
                barcode = draft.barcode,
                name = draft.name,
                brand = draft.brand,
                category = draft.category,
                quantity = draft.quantity,
                unit = draft.unit,
                lowStockThreshold = draft.lowStockThreshold,
                imageUrl = draft.imageUrl,
                notes = draft.notes,
                autoCategorizedReason = draft.categorizationReason,
                locationId = draft.locationId,
                productGroupId = draft.productGroupId,
            )
            result.onSuccess { saved ->
                sheetState.update {
                    it.copy(
                        isSavingItem = false,
                        sheetErrorMessage = null,
                        activeDraft = null,
                        manualCategoryOverride = false,
                        manualLocationOverride = false,
                        scanFeedbackBanner = ScanFeedbackBanner(
                            title = "Saved · ${saved.name}",
                            subtitle = "${saved.effectiveCategoryName} • ${saved.quantity} ${saved.unit}",
                            isRemoval = false,
                            isLowStockWarning = saved.isLowStock,
                        ),
                        snackbarMessage = "Added ${saved.name} to ${saved.effectiveLocationName}",
                    )
                }
            }.onFailure { error ->
                val message = error.localizedMessage ?: "Unable to save item."
                sheetState.update {
                    it.copy(
                        isSavingItem = false,
                        sheetErrorMessage = message,
                    )
                }
            }
        }
    }

    fun dismissDraft() {
        if (sheetState.value.isSavingItem) return
        sheetState.update {
            it.copy(
                activeDraft = null,
                sheetErrorMessage = null,
                manualCategoryOverride = false,
                manualLocationOverride = false,
            )
        }
    }

    fun dismissUnknownRemove() {
        sheetState.update { it.copy(unknownRemoveBarcode = null) }
    }

    fun dismissScanBanner() {
        sheetState.update { it.copy(scanFeedbackBanner = null) }
    }

    fun openEditItem(item: InventoryItem) {
        sheetState.update {
            it.copy(
                editingItem = item,
                isSavingItem = false,
                sheetErrorMessage = null,
            )
        }
    }

    fun dismissEditItem() {
        if (sheetState.value.isSavingItem) return
        sheetState.update { it.copy(editingItem = null, sheetErrorMessage = null) }
    }

    fun saveEditedItem(item: InventoryItem) {
        if (sheetState.value.isSavingItem) return
        viewModelScope.launch {
            sheetState.update { it.copy(isSavingItem = true, sheetErrorMessage = null) }
            val result = repository.saveItem(
                userId = currentUserId,
                id = item.id,
                barcode = item.barcode,
                name = item.name,
                brand = item.brand,
                category = item.category,
                quantity = item.quantity,
                unit = item.unit,
                lowStockThreshold = item.lowStockThreshold,
                imageUrl = item.imageUrl,
                notes = item.notes,
                autoCategorizedReason = item.autoCategorizedReason,
                locationId = item.locationId,
                productGroupId = item.productGroupId ?: UNGROUPED_CATEGORY_ID,
            )
            result.onSuccess {
                sheetState.update {
                    it.copy(
                        isSavingItem = false,
                        sheetErrorMessage = null,
                        editingItem = null,
                        snackbarMessage = "Updated ${item.name}",
                    )
                }
            }.onFailure { error ->
                val message = error.localizedMessage ?: "Unable to save changes."
                sheetState.update {
                    it.copy(
                        isSavingItem = false,
                        sheetErrorMessage = message,
                    )
                }
            }
        }
    }

    fun deleteItem(item: InventoryItem) {
        if (sheetState.value.isSavingItem) return
        viewModelScope.launch {
            sheetState.update { it.copy(isSavingItem = true, sheetErrorMessage = null) }
            val result = repository.deleteItem(currentUserId, item.id)
            result.onSuccess {
                sheetState.update {
                    it.copy(
                        isSavingItem = false,
                        sheetErrorMessage = null,
                        editingItem = null,
                        snackbarMessage = "Removed ${item.name} from inventory",
                    )
                }
            }.onFailure { error ->
                val message = error.localizedMessage ?: "Unable to delete item."
                sheetState.update {
                    it.copy(
                        isSavingItem = false,
                        sheetErrorMessage = message,
                    )
                }
            }
        }
    }

    fun adjustItemQuantity(itemId: String, delta: Int) {
        val targetItem = uiState.value.allItems.firstOrNull { it.id == itemId } ?: return
        if (delta > 0 && targetItem.doNotBuy) {
            sheetState.update {
                it.copy(
                    pendingDoNotBuyPurchase = PendingDoNotBuyPurchase(
                        item = targetItem,
                        delta = delta,
                        fromScanner = false,
                    ),
                )
            }
            return
        }
        executeAdjustItemQuantity(targetItem = targetItem, delta = delta, showScanBanner = false)
    }

    fun confirmDoNotBuyPurchase() {
        val pending = sheetState.value.pendingDoNotBuyPurchase ?: return
        sheetState.update { it.copy(pendingDoNotBuyPurchase = null) }
        val latestItem = uiState.value.allItems.firstOrNull { it.id == pending.item.id } ?: pending.item
        executeAdjustItemQuantity(
            targetItem = latestItem,
            delta = pending.delta,
            showScanBanner = pending.fromScanner,
        )
    }

    fun dismissDoNotBuyPurchase() {
        sheetState.update { it.copy(pendingDoNotBuyPurchase = null) }
    }

    private fun executeAdjustItemQuantity(
        targetItem: InventoryItem,
        delta: Int,
        showScanBanner: Boolean,
    ) {
        viewModelScope.launch {
            val result = repository.adjustQuantity(currentUserId, targetItem, delta)
            result.onSuccess { updated ->
                if (showScanBanner && delta > 0) {
                    sheetState.update {
                        it.copy(
                            scanFeedbackBanner = ScanFeedbackBanner(
                                title = "Purchased +$delta · ${updated.name}",
                                subtitle = "${updated.effectiveLocationName} • Now ${updated.quantity} ${updated.unit}",
                                isRemoval = false,
                                isLowStockWarning = false,
                            ),
                        )
                    }
                } else if (delta < 0 && updated.isLowStock) {
                    sheetState.update {
                        it.copy(
                            snackbarMessage = "Low stock alert: ${updated.name} (${updated.quantity} ${updated.unit} left)",
                        )
                    }
                }
            }.onFailure { error ->
                sheetState.update {
                    it.copy(snackbarMessage = "Failed to update quantity: ${error.localizedMessage ?: "Error"}")
                }
            }
        }
    }

    fun restockItemToSafeLevel(item: InventoryItem) {
        val targetDelta = ((item.lowStockThreshold * 2).coerceAtLeast(item.lowStockThreshold + 2)) - item.quantity
        if (targetDelta > 0) {
            adjustItemQuantity(item.id, targetDelta)
        }
    }

    fun toggleShoppingListItemDone(item: ShoppingListItem) {
        viewModelScope.launch {
            repository.toggleShoppingListItemDone(item)
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Shopping list error: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun updateShoppingListItem(item: ShoppingListItem, amount: Double, note: String) {
        viewModelScope.launch {
            repository.updateShoppingListItem(item, amount, note)
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to update shopping list item: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun addLowStockItemToShoppingList(item: InventoryItem) {
        val productId = item.id.substringBefore('@').toIntOrNull() ?: return
        val needed = (item.lowStockThreshold - item.quantity).coerceAtLeast(1).toDouble()
        viewModelScope.launch {
            repository.addProductToShoppingList(productId = productId, amount = needed)
                .onSuccess {
                    sheetState.update {
                        it.copy(snackbarMessage = "Added ${item.name} to Grocy shopping list")
                    }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to add to shopping list: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun addProductToShoppingList(productId: Int, amount: Double, note: String?) {
        viewModelScope.launch {
            repository.addProductToShoppingList(productId = productId, amount = amount, note = note)
                .onSuccess {
                    sheetState.update { it.copy(snackbarMessage = "Added to Grocy shopping list") }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to add to shopping list: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun addNoteToShoppingList(note: String, amount: Double) {
        viewModelScope.launch {
            repository.addNoteToShoppingList(note = note, amount = amount)
                .onSuccess {
                    sheetState.update { it.copy(snackbarMessage = "Added \"$note\" to Grocy shopping list") }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to add item: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun removeShoppingListItem(item: ShoppingListItem) {
        viewModelScope.launch {
            repository.removeShoppingListItem(item.id)
                .onSuccess {
                    sheetState.update { it.copy(snackbarMessage = "Removed ${item.displayTitle} from shopping list") }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to remove item: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun clearDoneShoppingListItems() {
        viewModelScope.launch {
            repository.clearDoneShoppingListItems()
                .onSuccess {
                    sheetState.update { it.copy(snackbarMessage = "Cleared checked shopping list items") }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to clear checked items: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun addMissingLowStockToShoppingList() {
        viewModelScope.launch {
            repository.addMissingLowStockToShoppingList()
                .onSuccess {
                    sheetState.update { it.copy(snackbarMessage = "Added missing low-stock products to shopping list") }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to add missing products: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun openShoppingListProductDetails(item: ShoppingListItem) {
        val pid = item.productId ?: return
        val matched = uiState.value.allItems.firstOrNull {
            it.id.substringBefore('@').toIntOrNull() == pid
        } ?: return
        openEditItem(matched)
    }

    fun undoScanEvent(event: ScanEvent) {
        viewModelScope.launch {
            repository.undoScanEvent(currentUserId, event)
                .onSuccess {
                    sheetState.update { it.copy(snackbarMessage = "Undid scan for ${event.itemName}") }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to undo: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun clearScanHistory() {
        viewModelScope.launch {
            repository.clearScanHistory(currentUserId)
                .onSuccess {
                    sheetState.update { it.copy(snackbarMessage = "Scan history cleared") }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to clear history: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateNotificationsEnabled(enabled)
            val expiringEnabled = uiState.value.settings.expiringAlertsEnabled
            if (enabled || expiringEnabled) {
                LowStockCheckWorker.schedule(appContext)
            } else {
                LowStockCheckWorker.cancel(appContext)
            }
        }
    }

    fun setExpiringAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateExpiringAlertsEnabled(enabled)
            val lowEnabled = uiState.value.settings.notificationsEnabled
            if (enabled || lowEnabled) {
                LowStockCheckWorker.schedule(appContext)
            } else {
                LowStockCheckWorker.cancel(appContext)
            }
        }
    }

    fun setExpiringSoonDays(days: Int) {
        viewModelScope.launch { repository.updateExpiringSoonDays(days) }
    }

    fun setAutoLookupUnknown(enabled: Boolean) {
        viewModelScope.launch { repository.updateAutoLookupUnknown(enabled) }
    }

    fun triggerLowStockCheckNotificationNow() {
        viewModelScope.launch {
            repository.sendLowStockDigestNow(currentUserId)
                .onSuccess { count ->
                    val message = if (count == 0) {
                        "All tracked items with a minimum are well stocked!"
                    } else {
                        "Sent low-stock notification for $count item${if (count == 1) "" else "s"}"
                    }
                    sheetState.update { it.copy(snackbarMessage = message) }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to check stock: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun triggerExpiringCheckNotificationNow() {
        viewModelScope.launch {
            val windowDays = uiState.value.settings.expiringSoonDays
            repository.sendExpiringSoonDigestNow(currentUserId)
                .onSuccess { count ->
                    val message = if (count == 0) {
                        "No items expiring within the next ${windowDays}d!"
                    } else {
                        "Sent expiring-soon alert for $count item${if (count == 1) "" else "s"}"
                    }
                    sheetState.update { it.copy(snackbarMessage = message) }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to check expiring items: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    private val _mealPlan = MutableStateFlow(MealPlanUiState(weekStart = currentWeekStart()))
    val mealPlan: StateFlow<MealPlanUiState> = _mealPlan.asStateFlow()
    private var mealPlanJob: Job? = null

    /** Loads the meal plan for [weekStart], the week already showing by default. */
    fun loadMealPlan(weekStart: LocalDate = _mealPlan.value.weekStart) {
        mealPlanJob?.cancel()
        _mealPlan.update {
            // Keep the old week on screen while the same week reloads; clear it for a new one
            it.copy(
                weekStart = weekStart,
                week = it.week?.takeIf { week -> week.start == weekStart },
                isLoading = true,
                error = null,
            )
        }
        mealPlanJob = viewModelScope.launch {
            repository.fetchMealPlanWeek(weekStart)
                .onSuccess { week -> _mealPlan.update { it.copy(week = week, isLoading = false) } }
                .onFailure { e -> _mealPlan.update { it.copy(isLoading = false, error = e.message ?: "Couldn't load the meal plan.") } }
        }
    }

    fun shiftMealPlanWeek(weeks: Long) = loadMealPlan(_mealPlan.value.weekStart.plusWeeks(weeks))

    fun showThisWeeksMealPlan() = loadMealPlan(currentWeekStart())

    /** Re-reads Grocy. [silent] skips the "Synced" message, for refreshes Basil starts itself. */
    fun refreshBackend(silent: Boolean = false) {
        viewModelScope.launch {
            if (uiState.value.syncError != null) {
                reloadTrigger.update { it + 1 }
                return@launch
            }
            sheetState.update { it.copy(isRefreshingBackend = true) }
            repository.refreshFromBackend()
                .onSuccess {
                    sheetState.update {
                        it.copy(
                            isRefreshingBackend = false,
                            snackbarMessage = if (silent) null else "Synced inventory with Grocy",
                        )
                    }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(
                            isRefreshingBackend = false,
                            snackbarMessage = error.localizedMessage ?: "Failed to sync with Grocy",
                        )
                    }
                }
        }
    }

    suspend fun testGrocyConnection(serverUrl: String, apiKey: String): Result<GrocyConnectionTestResult> {
        return repository.testGrocyConnection(serverUrl, apiKey)
    }

    suspend fun saveGrocyConfigAndSwitch(
        normalizedUrl: String,
        apiKey: String,
    ): Result<Unit> {
        val result = repository.saveGrocyConfigAndSwitch(
            normalizedUrl = normalizedUrl,
            apiKey = apiKey,
        )
        result.onSuccess {
            filterState.update { it.copy(selectedLocationId = null, selectedCategoryId = null) }
            reloadTrigger.update { count -> count + 1 }
            sheetState.update { it.copy(snackbarMessage = "Connected to Grocy server") }
        }
        return result
    }

    fun switchToGrocyIfConfigured(onNeedConfig: () -> Unit) {
        viewModelScope.launch {
            val result = repository.switchToGrocyIfConfigured()
            result.onSuccess {
                filterState.update { it.copy(selectedLocationId = null, selectedCategoryId = null) }
                reloadTrigger.update { count -> count + 1 }
                sheetState.update { it.copy(snackbarMessage = "Switched database to Grocy server") }
            }.onFailure {
                onNeedConfig()
            }
        }
    }

    fun disconnectGrocy() {
        viewModelScope.launch {
            repository.clearGrocyConfig()
            filterState.update { it.copy(selectedLocationId = null, selectedCategoryId = null) }
            reloadTrigger.update { it + 1 }
            sheetState.update { it.copy(snackbarMessage = "Disconnected Grocy server") }
        }
    }

    fun consumeSnackbar() {
        sheetState.update { it.copy(snackbarMessage = null) }
    }

    private fun suggestCategoryOption(
        categories: List<InventoryCategoryOption>,
        category: ItemCategory,
        itemName: String,
    ): InventoryCategoryOption? {
        val realGroups = categories.filter { it.id != UNGROUPED_CATEGORY_ID }
        if (realGroups.isEmpty()) return null
        realGroups.firstOrNull { it.name.equals(category.displayName, ignoreCase = true) }?.let { return it }
        val tokens = category.displayName.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in setOf("and", "other", "dry", "goods", "fresh") }
        for (token in tokens) {
            realGroups.firstOrNull { it.name.lowercase().contains(token) }?.let { return it }
        }
        val lowerName = itemName.lowercase()
        return realGroups.firstOrNull { group ->
            val gName = group.name.trim().lowercase()
            gName.length >= 3 && lowerName.contains(gName)
        }
    }

    private data class CoreDataBundle(
        val itemsState: StreamState<List<InventoryItem>>,
        val locations: List<InventoryLocationOption>,
        val categories: List<InventoryCategoryOption>,
        val shoppingList: List<ShoppingListItem>,
        val recentEvents: List<ScanEvent>,
        val settings: BazelSettings,
    )

    companion object {
        private const val TAG = "BazelVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L

        fun factory(
            repository: InventoryRepository,
            currentUserId: String,
            appContext: Context,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return BazelViewModel(repository, currentUserId, appContext) as T
                }
            }
    }
}
