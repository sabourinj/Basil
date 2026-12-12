package com.basil.grocyscanner.data.repository

import com.basil.grocyscanner.domain.model.ShoppingListNote
import com.basil.grocyscanner.data.local.UnknownBarcodeLookup
import com.basil.grocyscanner.data.local.BasilSettings
import com.basil.grocyscanner.data.local.DatabaseBackendMode
import com.basil.grocyscanner.data.local.SettingsDataStore
import com.basil.grocyscanner.data.remote.BarcodeLookupRepository
import com.basil.grocyscanner.data.remote.GrocyConnectionTestResult
import com.basil.grocyscanner.domain.model.InventoryCategoryOption
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.InventoryLocationOption
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.NewItemDraft
import com.basil.grocyscanner.domain.model.ScanEvent
import com.basil.grocyscanner.domain.model.ScanMode
import com.basil.grocyscanner.domain.model.ScanOutcome
import com.basil.grocyscanner.domain.model.ShoppingListItem
import com.basil.grocyscanner.notifications.LowStockNotifier
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalCoroutinesApi::class)
// Basil talks to Grocy only. The userId parameters are kept so the
// view model's calls stay as they were; Grocy ignores them.
class InventoryRepository(
    private val lookupRepository: BarcodeLookupRepository,
    private val settingsStore: SettingsDataStore,
    lowStockNotifier: LowStockNotifier,
    cacheDir: java.io.File? = null,
) : UnknownProductLookup {

    private val grocyDataSource = GrocyInventoryDataSource(
        lookupRepository = lookupRepository,
        settingsStore = settingsStore,
        lowStockNotifier = lowStockNotifier,
        cache = GrocyCache(cacheDir),
    )

    val settingsFlow: Flow<BasilSettings> = settingsStore.settingsFlow

    fun observeItems(userId: String): Flow<List<InventoryItem>> {
        return settingsStore.settingsFlow
            .map { it.grocyServerUrl }
            .distinctUntilChanged()
            .flatMapLatest {
                grocyDataSource.observeItems()
            }
    }

    fun observeLocations(): Flow<List<InventoryLocationOption>> {
        return settingsStore.settingsFlow
            .map { it.grocyServerUrl }
            .distinctUntilChanged()
            .flatMapLatest {
                grocyDataSource.observeLocations()
            }
    }

    fun observeCategories(): Flow<List<InventoryCategoryOption>> {
        return settingsStore.settingsFlow
            .map { it.grocyServerUrl }
            .distinctUntilChanged()
            .flatMapLatest {
                grocyDataSource.observeCategories()
            }
    }

    fun observeShoppingList(): Flow<List<ShoppingListItem>> {
        return settingsStore.settingsFlow
            .map { it.grocyServerUrl }
            .distinctUntilChanged()
            .flatMapLatest {
                grocyDataSource.observeShoppingList()
            }
    }

    fun observeShoppingListNotes(): Flow<List<ShoppingListNote>> {
        return settingsStore.settingsFlow
            .map { it.grocyServerUrl }
            .distinctUntilChanged()
            .flatMapLatest {
                grocyDataSource.observeShoppingListNotes()
            }
    }

    fun observeRecentScanEvents(userId: String): Flow<List<ScanEvent>> {
        return settingsStore.settingsFlow
            .map { it.grocyServerUrl }
            .distinctUntilChanged()
            .flatMapLatest {
                grocyDataSource.observeRecentScanEvents()
            }
    }

    suspend fun refreshFromBackend(): Result<Unit> {
        val settings = settingsStore.getCurrentSettings()
        return grocyDataSource.refresh()
    }

    suspend fun testGrocyConnection(serverUrl: String, apiKey: String): Result<GrocyConnectionTestResult> {
        return grocyDataSource.testConnection(serverUrl, apiKey)
    }

    suspend fun saveGrocyConfigAndSwitch(
        normalizedUrl: String,
        apiKey: String,
    ): Result<Unit> {
        settingsStore.saveGrocyConfig(
            serverUrl = normalizedUrl,
            apiKey = apiKey,
            switchToGrocy = true,
        )
        return grocyDataSource.refresh()
    }

    suspend fun switchToGrocyIfConfigured(): Result<Unit> {
        val settings = settingsStore.getCurrentSettings()
        if (!settings.isGrocyConfigured) {
            return Result.failure(IllegalStateException("Configure your Grocy server URL and API key first."))
        }
        settingsStore.setBackendMode(DatabaseBackendMode.GROCY)
        return grocyDataSource.refresh()
    }

    suspend fun clearGrocyConfig() {
        settingsStore.clearGrocyConfig()
    }

    suspend fun handleBarcodeScanned(
        userId: String,
        barcode: String,
        mode: ScanMode,
    ): Result<ScanOutcome> {
        return grocyDataSource.handleBarcodeScanned(barcode, mode)
    }

    suspend fun lookupForDraft(barcode: String): NewItemDraft {
        return lookupRepository.lookupBarcode(barcode = barcode.trim().take(64))
    }

    suspend fun saveItem(
        userId: String,
        id: String = "",
        barcode: String?,
        name: String,
        category: ItemCategory,
        quantity: Int,
        unit: String,
        lowStockThreshold: Int,
        imageUrl: String?,
        notes: String,
        autoCategorizedReason: String,
        locationId: String? = null,
        productGroupId: String? = null,
    ): Result<InventoryItem> {
        return grocyDataSource.saveItem(
                id = id,
                barcode = barcode,
                name = name,
                category = category,
                quantity = quantity,
                unit = unit,
                lowStockThreshold = lowStockThreshold,
                notes = notes,
                locationId = locationId,
                productGroupId = productGroupId,
            )
    }

    suspend fun adjustQuantity(
        userId: String,
        item: InventoryItem,
        delta: Int,
    ): Result<InventoryItem> {
        return grocyDataSource.adjustQuantity(item, delta)
    }

    suspend fun deleteItem(userId: String, itemId: String): Result<Unit> {
        return grocyDataSource.deleteItem(itemId)
    }

    suspend fun sendLowStockDigestNow(userId: String): Result<Int> {
        return grocyDataSource.sendLowStockDigestNow()
    }

    suspend fun sendExpiringSoonDigestNow(userId: String): Result<Int> {
        return grocyDataSource.sendExpiringSoonDigestNow()
    }

    suspend fun toggleShoppingListItemDone(item: ShoppingListItem): Result<Unit> {
        return grocyDataSource.toggleShoppingListItemDone(item)
    }

    suspend fun updateShoppingListNotes(listId: Int, text: String): Result<Unit> =
        grocyDataSource.updateShoppingListNotes(listId, text)

    suspend fun updateShoppingListItem(
        item: ShoppingListItem,
        amount: Double,
        note: String,
    ): Result<Unit> {
        return grocyDataSource.updateShoppingListItem(item, amount, note)
    }

    suspend fun addProductToShoppingList(
        productId: Int,
        amount: Double = 1.0,
        note: String? = null,
        listId: Int = 1,
    ): Result<Unit> {
        return grocyDataSource.addProductToShoppingList(productId, amount, note, listId)
    }

    suspend fun addNoteToShoppingList(
        note: String,
        amount: Double = 1.0,
        listId: Int = 1,
    ): Result<Unit> {
        return grocyDataSource.addNoteToShoppingList(note, amount, listId)
    }

    suspend fun removeShoppingListItem(shoppingListItemId: Int): Result<Unit> {
        return grocyDataSource.removeShoppingListItem(shoppingListItemId)
    }

    suspend fun clearDoneShoppingListItems(): Result<Unit> {
        return grocyDataSource.clearDoneShoppingListItems()
    }

    suspend fun fetchMealPlanWeek(start: java.time.LocalDate) = grocyDataSource.fetchMealPlanWeek(start)

    suspend fun cachedMealPlanWeek(start: java.time.LocalDate) = grocyDataSource.cachedMealPlanWeek(start)

    suspend fun updateMealPlanEntry(entryId: Int, fields: Map<String, Any?>) = grocyDataSource.updateMealPlanEntry(entryId, fields)

    suspend fun deleteMealPlanEntry(entryId: Int) = grocyDataSource.deleteMealPlanEntry(entryId)

    fun productDueRules(productId: Int) = grocyDataSource.productDueRules(productId)

    fun productDefaultLocationId(productId: Int) = grocyDataSource.productDefaultLocationId(productId)

    suspend fun createLeftover(name: String, days: Int) = grocyDataSource.createLeftover(name, days)

    suspend fun saveProductDueRules(productId: Int, rules: com.basil.grocyscanner.domain.model.ProductDueRules) =
        grocyDataSource.saveProductDueRules(productId, rules)

    suspend fun addMealPlanIdea(
        day: java.time.LocalDate,
        sectionId: Int?,
        title: String,
        instructions: String,
        picture: ByteArray?,
        aiGenerated: Boolean = false,
    ) = grocyDataSource.addMealPlanIdea(day, sectionId, title, instructions, picture, aiGenerated)

    suspend fun addProductsToShoppingList(products: List<Pair<Int, Double>>): Result<Int> =
        grocyDataSource.addProductsToShoppingList(products)

    suspend fun removeStockForAudit(items: List<InventoryItem>) = grocyDataSource.removeStockForAudit(items)

    suspend fun updateNotificationsEnabled(enabled: Boolean) {
        settingsStore.setNotificationsEnabled(enabled)
    }

    suspend fun updateExpiringAlertsEnabled(enabled: Boolean) {
        settingsStore.setExpiringAlertsEnabled(enabled)
    }

    suspend fun updateExpiringSoonDays(days: Int) {
        settingsStore.setExpiringSoonDays(days)
    }

    suspend fun updateUnknownBarcodeLookup(lookup: UnknownBarcodeLookup) {
        settingsStore.setUnknownBarcodeLookup(lookup)
    }

    // The Scan screen's side of the setting: which lookup to use, and Basil's own
    override suspend fun unknownBarcodeLookup(): UnknownBarcodeLookup =
        settingsStore.getCurrentSettings().unknownBarcodeLookup

    override suspend fun createProductFromBasilLookup(barcode: String): BasilLookupProduct? =
        grocyDataSource.createProductFromBasilLookup(barcode)
}
