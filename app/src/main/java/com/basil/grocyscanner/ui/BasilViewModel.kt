package com.basil.grocyscanner.ui

import com.basil.grocyscanner.domain.model.ProductDueRules
import com.basil.grocyscanner.domain.model.ShoppingListNote
import com.basil.grocyscanner.data.local.UnknownBarcodeLookup
import com.basil.grocyscanner.notifications.MealIdeasNotifier
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.basil.grocyscanner.data.local.BasilSettings
import com.basil.grocyscanner.data.local.DatabaseBackendMode
import com.basil.grocyscanner.data.remote.GrocyConnectionTestResult
import com.basil.grocyscanner.data.repository.InventoryRepository
import com.basil.grocyscanner.domain.model.ExpirationHelper
import com.basil.grocyscanner.domain.model.InventoryCategoryOption
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.InventoryLocationOption
import com.basil.grocyscanner.domain.model.ItemCategorizer
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.LookupSource
import com.basil.grocyscanner.domain.model.NewItemDraft
import com.basil.grocyscanner.domain.model.ScanEvent
import com.basil.grocyscanner.domain.model.ScanMode
import com.basil.grocyscanner.domain.model.ScanOutcome
import com.basil.grocyscanner.domain.model.ShoppingListItem
import com.basil.grocyscanner.domain.model.UNGROUPED_CATEGORY_ID
import com.basil.grocyscanner.notifications.LowStockCheckWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.basil.grocyscanner.domain.model.MealPlanWeek
import com.basil.grocyscanner.domain.model.MealPlanEntry
import com.basil.grocyscanner.domain.model.StockAudit
import com.basil.grocyscanner.domain.model.MealRequest
import kotlinx.coroutines.flow.first
import com.basil.grocyscanner.work.MealIdeasWorker
import com.basil.grocyscanner.domain.model.MealSuggestion
import com.basil.grocyscanner.domain.model.MealSuggestions
import com.basil.grocyscanner.data.GeminiConfig
import com.basil.grocyscanner.data.GeminiImages
import com.basil.grocyscanner.data.SecurePrefs
import com.basil.grocyscanner.work.EnrichmentWorker
import com.basil.grocyscanner.domain.model.StockAuditOutcome
import java.time.LocalDate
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
import kotlinx.coroutines.async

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

data class BasilUiState(
    val allItems: List<InventoryItem> = emptyList(),
    val filteredItems: List<InventoryItem> = emptyList(),
    val lowStockItems: List<InventoryItem> = emptyList(),
    val expiringSoonItems: List<InventoryItem> = emptyList(),
    val shoppingListItems: List<ShoppingListItem> = emptyList(),
    val locations: List<InventoryLocationOption> = emptyList(),
    val categories: List<InventoryCategoryOption> = emptyList(),
    val recentScanEvents: List<ScanEvent> = emptyList(),
    val settings: BasilSettings = BasilSettings(),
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
/** Gemini's meal ideas: shown while any of these is set; [added] holds the titles already planned. */
data class MealIdeasUiState(
    val isLoading: Boolean = false,
    val suggestions: List<MealSuggestion> = emptyList(),
    val error: String? = null,
    val adding: String? = null,
    // What the meal being added is waiting on, e.g. "Drawing the dish…"
    val addingStep: String? = null,
    val added: Set<String> = emptySet(),
    // Swiped away while Gemini was still working: the work goes on, the sheet waits
    val hidden: Boolean = false,
    // Asking which meal and for whom, before Gemini is
    val asking: Boolean = false,
    // What the ideas are for; "New ideas" asks again for the same
    val request: MealRequest? = null,
    // The open meal on the plan they were asked from, where they go by default
    val slot: com.basil.grocyscanner.domain.model.MealSlot? = null,
) {
    val isOpen: Boolean get() = !hidden && (asking || isLoading || suggestions.isNotEmpty() || error != null)
}

/** The stock audit: no session until one starts; an outcome once the review is applied. */
data class StockAuditUiState(
    val session: StockAudit? = null,
    // The Stock screen's location and product group when the audit began, e.g.
    // "Fridge · Dairy"; null when it covers everything
    val scope: String? = null,
    val isApplying: Boolean = false,
    val outcome: StockAuditOutcome? = null,
)

data class MealPlanUiState(
    // The first of the 7 days on screen: today, unless swiped away from it
    val start: LocalDate,
    val week: MealPlanWeek? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
)


class BasilViewModel(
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

    /** The shopping lists' Notes from Grocy, shown on Shop. */
    val shoppingListNotes: StateFlow<List<ShoppingListNote>> = repository.observeShoppingListNotes()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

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

    val uiState: StateFlow<BasilUiState> = combine(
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

        BasilUiState(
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
        initialValue = BasilUiState(),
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

    /** Stock with nothing hidden: no location, group, low-stock or search filter, out of stock shown. */
    fun showAllItems() {
        filterState.update { it.copy(selectedLocationId = null, selectedCategoryId = null, query = "", lowStockOnly = false, showOutOfStock = true) }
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

    fun updateDraftText(name: String, notes: String) {
        val current = sheetState.value.activeDraft ?: return
        val manualOverride = sheetState.value.manualCategoryOverride
        val state = uiState.value
        val settings = state.settings
        val isGrocy = settings.backendMode == DatabaseBackendMode.GROCY

        val updated = if (!manualOverride) {
            val cat = ItemCategorizer.categorize(
                name = name,
                notes = notes,
            )
            val suggestedGroup = if (isGrocy) {
                suggestCategoryOption(state.categories, cat.category, name)
            } else {
                null
            }
            current.copy(
                name = name,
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
            current.copy(name = name, notes = notes)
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

    /** The product's due date rules, for the Edit product sheet; null if Basil doesn't have them. */
    /** [item] with the product's default location in place of its stock row's, for Edit product. */
    fun withProductDefaultLocation(item: InventoryItem): InventoryItem {
        val defaultId = item.productKey.toIntOrNull()?.let(repository::productDefaultLocationId) ?: return item
        val name = uiState.value.locations.firstOrNull { it.id == defaultId.toString() }?.name ?: item.locationName
        return item.copy(locationId = defaultId.toString(), locationName = name)
    }

    fun productDueRules(item: InventoryItem): ProductDueRules? =
        item.productKey.toIntOrNull()?.let(repository::productDueRules)

    /** Saves the edited product, and its due date [rules] when they changed. */
    fun saveEditedItem(item: InventoryItem, rules: ProductDueRules? = null) {
        if (sheetState.value.isSavingItem) return
        viewModelScope.launch {
            sheetState.update { it.copy(isSavingItem = true, sheetErrorMessage = null) }
            val productId = item.productKey.toIntOrNull()
            if (rules != null && productId != null && rules != repository.productDueRules(productId)) {
                val saved = repository.saveProductDueRules(productId, rules)
                saved.exceptionOrNull()?.let { error ->
                    sheetState.update {
                        it.copy(isSavingItem = false, sheetErrorMessage = error.message ?: "Couldn't save the due date rules")
                    }
                    return@launch
                }
            }
            val result = repository.saveItem(
                userId = currentUserId,
                id = item.id,
                barcode = item.barcode,
                name = item.name,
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

    fun saveShoppingListNotes(listId: Int, text: String) {
        viewModelScope.launch {
            repository.updateShoppingListNotes(listId, text)
                .onSuccess { sheetState.update { it.copy(snackbarMessage = "Notes saved to Grocy") } }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Couldn't save the notes: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun addLowStockItemToShoppingList(item: InventoryItem) =
        addItemToShoppingList(item, item.restockAmount.toDouble())

    /** An expiring product goes on the list to be replaced: one of it, as nothing says how many. */
    fun addExpiringItemToShoppingList(item: InventoryItem) = addItemToShoppingList(item, 1.0)

    private fun addItemToShoppingList(item: InventoryItem, needed: Double) {
        val productId = item.id.substringBefore('@').toIntOrNull() ?: return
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

    /**
     * Puts every low-stock product that isn't on the shopping list yet onto it, each with
     * enough to get back above its minimum. Basil does this itself rather than through
     * Grocy's "add missing products", which skips products sitting exactly at their
     * minimum; Basil counts those as low, so the button would seem to do nothing.
     * Products marked Do Not Buy are left off.
     */
    fun addMissingLowStockToShoppingList() {
        val state = uiState.value
        val onList = state.shoppingListItems.filter { !it.isDone }.mapNotNull { it.productId }.toSet()
        val missing = state.lowStockItems
            .filter { !it.doNotBuy }
            .mapNotNull { item -> item.productKey.toIntOrNull()?.let { it to item.restockAmount.toDouble() } }
            .filter { (productId, _) -> productId !in onList }
            .distinctBy { it.first }
        if (missing.isEmpty()) {
            sheetState.update { it.copy(snackbarMessage = "Every low-stock product is already on the list") }
            return
        }
        viewModelScope.launch {
            repository.addProductsToShoppingList(missing)
                .onSuccess { count ->
                    sheetState.update {
                        it.copy(snackbarMessage = if (count == 1) "Added 1 product to the shopping list" else "Added $count products to the shopping list")
                    }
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

    fun setUnknownBarcodeLookup(lookup: UnknownBarcodeLookup) {
        viewModelScope.launch { repository.updateUnknownBarcodeLookup(lookup) }
    }

    // ---- Product photos ----

    private val pictureQueue by lazy { com.basil.grocyscanner.work.EnrichmentScheduler(appContext) }

    /** A photo taken in the Edit sheet goes up to Grocy in the background, as a scan's would. */
    fun addProductPhoto(productId: Int, photoPath: String) {
        pictureQueue.enqueueProductPicture(productId, photoPath = photoPath)
    }

    // ---- Meal ideas from stock ----

    private val _mealIdeas = MutableStateFlow(MealIdeasUiState())
    val mealIdeas: StateFlow<MealIdeasUiState> = _mealIdeas.asStateFlow()
    private var mealIdeasJob: Job? = null

    // The last meal asked about, offered first next time
    private var lastMealRequest: MealRequest? = null
    private var mealIdeasSlot: com.basil.grocyscanner.domain.model.MealSlot? = null

    /** Opens meal ideas on their question, answered for [slot]'s meal when there is one. */
    fun askMealIdeas(slot: com.basil.grocyscanner.domain.model.MealSlot? = mealIdeasSlot) {
        val ideas = _mealIdeas.value
        if (ideas.isLoading) {
            // Already asked: bring the sheet back to wait for the answer
            _mealIdeas.update { it.copy(hidden = false) }
            return
        }
        mealIdeasJob?.cancel()
        mealIdeasSlot = slot
        val request = slot?.section?.let { MealRequest.forSection(it.name, lastMealRequest) } ?: lastMealRequest
        _mealIdeas.value = MealIdeasUiState(slot = mealIdeasSlot, asking = true, request = request)
    }

    /** Asks Gemini for [request]'s meals from what's in stock, expiring items first. */
    fun suggestMeals(request: MealRequest) {
        lastMealRequest = request
        val prefs = SecurePrefs.get(appContext)
        val key = prefs.getString("GEMINI_KEY", null)?.takeIf { prefs.getBoolean("AI_ENABLED", false) && it.isNotBlank() }
        if (key == null) {
            _mealIdeas.value = MealIdeasUiState(slot = mealIdeasSlot, request = request, error = "Turn on Gemini AI in Settings to get meal ideas.")
            return
        }
        val state = uiState.value
        if (state.allItems.none { it.quantity > 0 }) {
            _mealIdeas.value = MealIdeasUiState(slot = mealIdeasSlot, request = request, error = "Nothing in stock to cook from yet.")
            return
        }
        val prompt = MealSuggestions.buildPrompt(state.allItems, state.settings.expiringSoonDays, request = request)
        mealIdeasJob?.cancel()
        _mealIdeas.value = MealIdeasUiState(slot = mealIdeasSlot, request = request, isLoading = true)
        // As work, so it keeps going when Basil leaves the screen; the worker says when it's done
        val workId = MealIdeasWorker.enqueue(appContext, prompt)
        awaitMealIdeas(workId, request)
    }

    // Shows the worker's answer once it has one; while Basil is closed, the notification does
    private fun awaitMealIdeas(workId: java.util.UUID, request: MealRequest?) {
        mealIdeasJob?.cancel()
        mealIdeasJob = viewModelScope.launch {
            val info = androidx.work.WorkManager.getInstance(appContext)
                .getWorkInfoByIdFlow(workId)
                .first { it == null || it.state.isFinished }
            when (info?.state) {
                androidx.work.WorkInfo.State.SUCCEEDED -> {
                    val suggestions = withContext(Dispatchers.IO) { MealIdeasWorker.lastReply(appContext) }
                        ?.let { runCatching { MealSuggestions.parse(it) }.getOrNull() }
                        .orEmpty()
                    _mealIdeas.value = if (suggestions.isEmpty()) {
                        MealIdeasUiState(slot = mealIdeasSlot, request = request, error = "Gemini didn't come up with anything. Try again.")
                    } else {
                        MealIdeasUiState(slot = mealIdeasSlot, request = request, suggestions = suggestions)
                    }
                }
                androidx.work.WorkInfo.State.FAILED -> _mealIdeas.value = MealIdeasUiState(slot = mealIdeasSlot, 
                    request = request,
                    error = info.outputData.getString(MealIdeasWorker.KEY_ERROR) ?: "Couldn't get meal ideas. Try again.",
                )
                // Cancelled or gone: a newer ask took over, or the sheet was closed
                else -> Unit
            }
        }
    }

    /**
     * Back to the ideas from their notification: the sheet as it was, or, after Basil was
     * closed, the ask still going or the last answer.
     */
    fun reopenMealIdeas() {
        val ideas = _mealIdeas.value
        if (ideas.isLoading || ideas.suggestions.isNotEmpty() || ideas.error != null) {
            _mealIdeas.update { it.copy(hidden = false) }
            return
        }
        viewModelScope.launch {
            val running = withContext(Dispatchers.IO) { runCatching { MealIdeasWorker.runningId(appContext) }.getOrNull() }
            if (running != null) {
                _mealIdeas.value = MealIdeasUiState(slot = mealIdeasSlot, request = lastMealRequest, isLoading = true)
                awaitMealIdeas(running, lastMealRequest)
                return@launch
            }
            val suggestions = withContext(Dispatchers.IO) { MealIdeasWorker.lastReply(appContext) }
                ?.let { runCatching { MealSuggestions.parse(it) }.getOrNull() }
                .orEmpty()
            if (suggestions.isNotEmpty()) _mealIdeas.value = MealIdeasUiState(slot = mealIdeasSlot, request = lastMealRequest, suggestions = suggestions)
        }
    }

    /**
     * Plans [suggestion] on [day] in [sectionId] (null: no section): Gemini draws the dish
     * first, then it goes in Grocy as a note with its instructions and picture.
     */
    fun addMealIdeaToPlan(suggestion: MealSuggestion, day: LocalDate, sectionId: Int?, sectionName: String?) {
        if (_mealIdeas.value.adding != null) return
        _mealIdeas.update { it.copy(adding = suggestion.title, addingStep = "Drawing the dish…") }
        viewModelScope.launch {
            val prefs = SecurePrefs.get(appContext)
            val key = prefs.getString("GEMINI_KEY", null)?.takeIf { prefs.getBoolean("AI_ENABLED", false) && it.isNotBlank() }
            // A picture is a nicety: the meal is planned without one if Gemini can't draw it
            val picture = key?.let {
                try {
                    GeminiImages.drawDish(it, suggestion.title, suggestion.summary)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    Log.w(TAG, "Dish picture failed: ${e.message}")
                    null
                }
            }
            _mealIdeas.update { it.copy(addingStep = "Adding to the plan…") }
            repository.addMealPlanIdea(day, sectionId, suggestion.title, suggestion.asInstructions(), picture, aiGenerated = true)
                .onSuccess { outcome ->
                    _mealIdeas.update { it.copy(adding = null, addingStep = null, added = it.added + suggestion.title) }
                    val today = LocalDate.now()
                    val dayName = when (day) {
                        today -> "today"
                        today.plusDays(1) -> "tomorrow"
                        else -> day.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
                    }
                    val where = listOfNotNull(dayName, sectionName?.lowercase()).joinToString(" ")
                    val note = if (!outcome.pictureSaved) " (no picture this time)" else ""
                    val message = "Planned ${suggestion.title} for $where$note"
                    sheetState.update { it.copy(snackbarMessage = message) }
                    if (!planOnScreen) mealNotifier.mealPlanned(message)
                    loadMealPlan()
                }
                .onFailure { error ->
                    _mealIdeas.update { it.copy(adding = null, addingStep = null) }
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to add to the meal plan: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun dismissMealIdeas() {
        val ideas = _mealIdeas.value
        if (ideas.isLoading || ideas.adding != null) {
            // Still working: keep going out of sight, and say so when it's done
            _mealIdeas.update { it.copy(hidden = true) }
            return
        }
        mealIdeasJob?.cancel()
        MealIdeasWorker.cancel(appContext)
        _mealIdeas.value = MealIdeasUiState()
    }

    // Plan is on screen with Basil in front: news about meal ideas shows there, not as a notification
    private var planOnScreen = false
    private val mealNotifier by lazy { MealIdeasNotifier(appContext) }

    fun setPlanOnScreen(onScreen: Boolean) {
        planOnScreen = onScreen
        MealIdeasWorker.planOnScreen = onScreen
        if (onScreen) {
            mealNotifier.clear()
            val today = LocalDate.now()
            if (_mealPlan.value.start == upcomingFrom && upcomingFrom != today) loadMealPlan(today)
        }
    }

    // ---- Stock audit ----

    private val _audit = MutableStateFlow(StockAuditUiState())
    val audit: StateFlow<StockAuditUiState> = _audit.asStateFlow()

    /** Deals a fresh deck from what's in stock now. */
    /**
     * Deals the audit from what the Stock screen is narrowed to: its location and product
     * group, as they are now. Search and the low-stock chip don't narrow it.
     */
    fun startAudit() {
        val state = uiState.value
        val locationId = state.selectedLocationId
        val categoryId = state.selectedCategoryId
        val isGrocy = state.settings.backendMode == DatabaseBackendMode.GROCY
        val items = state.allItems.filter { item ->
            val inLocation = locationId == null || item.locationId.orEmpty() == locationId
            val inGroup = categoryId == null || when {
                !isGrocy -> item.category.name == categoryId
                categoryId == UNGROUPED_CATEGORY_ID -> item.productGroupId == null
                else -> item.productGroupId == categoryId
            }
            inLocation && inGroup
        }
        val scope = listOfNotNull(
            state.selectedLocationFilter?.name,
            categoryId?.let { id -> state.categories.firstOrNull { it.id == id }?.name },
        ).joinToString(" · ").ifEmpty { null }
        _audit.value = StockAuditUiState(session = StockAudit(deck = StockAudit.deal(items)), scope = scope)
    }

    fun auditSwipe(gone: Boolean) = _audit.update { state ->
        val session = state.session ?: return@update state
        val next = session.swipe(gone)
        // The last card leads straight to the review
        state.copy(session = if (next.isFinished && next.goneCount > 0) next.copy(reviewing = true) else next)
    }

    fun auditUndo() = _audit.update { state ->
        val session = state.session ?: return@update state
        state.copy(session = session.undo().copy(reviewing = false))
    }

    fun auditReview(reviewing: Boolean) = _audit.update { state ->
        state.copy(session = state.session?.copy(reviewing = reviewing))
    }

    fun auditToggle(itemId: String) = _audit.update { state ->
        state.copy(session = state.session?.toggleExcluded(itemId))
    }

    /** Removes what's left ticked in the review from Grocy. */
    fun applyAudit() {
        val session = _audit.value.session ?: return
        if (_audit.value.isApplying) return
        val items = session.toRemove
        _audit.update { it.copy(isApplying = true) }
        viewModelScope.launch {
            repository.removeStockForAudit(items)
                .onSuccess { outcome -> _audit.update { it.copy(isApplying = false, outcome = outcome) } }
                .onFailure { error ->
                    _audit.update { it.copy(isApplying = false) }
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to update Grocy: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun endAudit() {
        _audit.value = StockAuditUiState()
    }

    private val _mealPlan = MutableStateFlow(MealPlanUiState(start = LocalDate.now()))
    val mealPlan: StateFlow<MealPlanUiState> = _mealPlan.asStateFlow()
    private var mealPlanJob: Job? = null

    /** Loads the 7 days from [start], the days already showing by default; [announce] says when it's done. */
    /**
     * Plan's pull-down: the meal plan and stock together, since the leftovers Plan offers come
     * from stock (and a stock sync clears away leftovers eaten elsewhere). One message after both.
     */
    fun refreshMealPlan() = loadMealPlan(announce = true, withStock = true)

    fun loadMealPlan(start: LocalDate = _mealPlan.value.start, announce: Boolean = false, withStock: Boolean = false) {
        mealPlanJob?.cancel()
        if (start == LocalDate.now()) upcomingFrom = start
        _mealPlan.update {
            // Keep the old week on screen while the same week reloads; clear it for a new one
            it.copy(
                start = start,
                week = it.week?.takeIf { week -> week.start == start },
                isLoading = true,
                error = null,
            )
        }
        mealPlanJob = viewModelScope.launch {
            val stock = if (withStock) async { repository.refreshFromBackend() } else null
            // The week as Basil last saw it, from disk, while Grocy is asked again
            if (_mealPlan.value.week == null) {
                repository.cachedMealPlanWeek(start)?.let { cached ->
                    _mealPlan.update { if (it.start == start && it.week == null) it.copy(week = cached) else it }
                }
            }
            repository.fetchMealPlanWeek(start)
                .onSuccess { week ->
                    _mealPlan.update { it.copy(week = week) }
                    // Done once stock is in too, so the leftovers shown are current
                    val stockError = stock?.await()?.exceptionOrNull()
                    _mealPlan.update { it.copy(isLoading = false) }
                    if (announce) {
                        val message = if (stockError == null) {
                            "Meal plan synced with Grocy"
                        } else {
                            "Meal plan synced, but stock didn't: ${stockError.localizedMessage ?: "Error"}"
                        }
                        sheetState.update { it.copy(snackbarMessage = message) }
                    }
                }
                .onFailure { e ->
                    stock?.await()
                    _mealPlan.update { it.copy(isLoading = false, error = e.message ?: "Couldn't load the meal plan.") }
                }
        }
    }

    fun shiftMealPlanWeek(weeks: Long) = loadMealPlan(_mealPlan.value.start.plusWeeks(weeks))

    /** Back to the 7 days from today. */
    fun showUpcomingMeals() = loadMealPlan(LocalDate.now())

    // The day the upcoming days were last loaded from: when Plan comes back on another
    // day while still showing them, they move on to start from the new today
    private var upcomingFrom: LocalDate = LocalDate.now()

    /** Marks [entry] done or not; the card changes at once and Grocy follows. */
    /**
     * Puts a leftover in Grocy and prints its label. [onDone] gets null once it's in,
     * or what went wrong so the prompt can say.
     */
    fun addLeftover(name: String, days: Int, onDone: (String?) -> Unit) {
        viewModelScope.launch {
            repository.createLeftover(name, days)
                .onSuccess { made ->
                    val due = made.due.format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d", java.util.Locale.getDefault()))
                    val label = if (made.labelPrinted) "label printing" else "the label didn't print"
                    sheetState.update { it.copy(snackbarMessage = "Added ${made.name}, due $due · $label") }
                    onDone(null)
                }
                .onFailure { error -> onDone(error.localizedMessage ?: "Couldn't add the leftover") }
        }
    }

    /** Puts a leftover on the plan at [slot], as a plain note with its name. */
    fun planLeftover(item: InventoryItem, slot: com.basil.grocyscanner.domain.model.MealSlot) {
        viewModelScope.launch {
            repository.addMealPlanIdea(slot.date, slot.section?.id, item.name, "", null)
                .onSuccess {
                    val today = LocalDate.now()
                    val day = when (slot.date) {
                        today -> "today"
                        today.plusDays(1) -> "tomorrow"
                        else -> slot.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
                    }
                    val where = listOfNotNull(day, slot.section?.name?.lowercase()).joinToString(" ")
                    sheetState.update { it.copy(snackbarMessage = "Planned ${item.name} for $where") }
                }
                .onFailure { error ->
                    sheetState.update { it.copy(snackbarMessage = "Couldn't plan ${item.name}: ${error.localizedMessage ?: "Error"}") }
                }
            loadMealPlan()
        }
    }

    fun setMealDone(entry: MealPlanEntry, done: Boolean) {
        editMealPlanLocally { e -> if (e.id == entry.id) e.copy(done = done) else e }
        writeMeal(entry, suspend { repository.updateMealPlanEntry(entry.id, mapOf("done" to if (done) 1 else 0)) }, null)
    }

    fun deleteMeal(entry: MealPlanEntry) {
        editMealPlanLocally { e -> e.takeIf { it.id != entry.id } }
        writeMeal(entry, suspend { repository.deleteMealPlanEntry(entry.id) }, "Deleted ${entry.title}")
    }

    /** Moves [entry] to [day], in [sectionId] when one is given. */
    fun moveMeal(entry: MealPlanEntry, day: LocalDate, sectionId: Int?) {
        val fields = buildMap<String, Any?> {
            put("day", day.toString())
            if (sectionId != null) put("section_id", sectionId)
        }
        val dayName = day.format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d", java.util.Locale.getDefault()))
        writeMeal(entry, suspend { repository.updateMealPlanEntry(entry.id, fields) }, "Moved ${entry.title} to $dayName")
    }

    private fun writeMeal(entry: MealPlanEntry, write: suspend () -> Result<Unit>, doneMessage: String?) {
        viewModelScope.launch {
            write()
                .onSuccess { doneMessage?.let { msg -> sheetState.update { it.copy(snackbarMessage = msg) } } }
                .onFailure { error ->
                    sheetState.update { it.copy(snackbarMessage = "${entry.title}: ${error.localizedMessage ?: "Couldn't save"}") }
                }
            // Grocy's word on it either way, which also undoes a change that failed
            loadMealPlan()
        }
    }

    // Changes the week on screen before Grocy answers; [edit] returns null to drop an entry
    private fun editMealPlanLocally(edit: (MealPlanEntry) -> MealPlanEntry?) {
        _mealPlan.update { state ->
            val week = state.week ?: return@update state
            val editDay: (com.basil.grocyscanner.domain.model.MealPlanDay) -> com.basil.grocyscanner.domain.model.MealPlanDay = { day ->
                day.copy(
                    sections = day.sections
                        .map { section -> section.copy(entries = section.entries.mapNotNull(edit)) }
                        .filter { it.entries.isNotEmpty() },
                )
            }
            state.copy(week = week.copy(days = week.days.map(editDay), dayBefore = week.dayBefore?.let(editDay)))
        }
    }

    /**
     * Re-reads Grocy. [silent] skips the "Synced" message, for refreshes Basil starts itself;
     * [what] names what was refreshed in it, e.g. "Stock".
     */
    fun refreshBackend(silent: Boolean = false, what: String? = null) {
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
                            snackbarMessage = if (silent) null else what?.let { "$it synced with Grocy" } ?: "Synced with Grocy",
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
        val settings: BasilSettings,
    )

    companion object {
        private const val TAG = "BasilVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L

        fun factory(
            repository: InventoryRepository,
            currentUserId: String,
            appContext: Context,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return BasilViewModel(repository, currentUserId, appContext) as T
                }
            }
    }
}
