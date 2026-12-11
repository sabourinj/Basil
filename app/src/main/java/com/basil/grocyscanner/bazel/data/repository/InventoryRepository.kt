package com.basil.grocyscanner.bazel.data.repository

import com.basil.grocyscanner.bazel.data.local.BazelSettings
import com.basil.grocyscanner.bazel.data.local.DatabaseBackendMode
import com.basil.grocyscanner.bazel.data.local.SettingsDataStore
import com.basil.grocyscanner.bazel.data.remote.BarcodeLookupRepository
import com.basil.grocyscanner.bazel.data.remote.GrocyConnectionTestResult
import com.basil.grocyscanner.bazel.domain.model.InventoryCategoryOption
import com.basil.grocyscanner.bazel.domain.model.InventoryItem
import com.basil.grocyscanner.bazel.domain.model.InventoryLocationOption
import com.basil.grocyscanner.bazel.domain.model.ItemCategory
import com.basil.grocyscanner.bazel.domain.model.LocationZone
import com.basil.grocyscanner.bazel.domain.model.NewItemDraft
import com.basil.grocyscanner.bazel.domain.model.ScanEvent
import com.basil.grocyscanner.bazel.domain.model.ScanMode
import com.basil.grocyscanner.bazel.domain.model.ScanOutcome
import com.basil.grocyscanner.bazel.domain.model.ShoppingListItem
import com.basil.grocyscanner.bazel.notifications.LowStockNotifier
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalCoroutinesApi::class)
// Basil's Bazel UI talks to Grocy only. The userId parameters are kept so the
// view model's calls stay as they were; Grocy ignores them.
class InventoryRepository(
    private val lookupRepository: BarcodeLookupRepository,
    private val settingsStore: SettingsDataStore,
    lowStockNotifier: LowStockNotifier,
) {

    private val grocyDataSource = GrocyInventoryDataSource(
        lookupRepository = lookupRepository,
        settingsStore = settingsStore,
        lowStockNotifier = lowStockNotifier,
    )

    val settingsFlow: Flow<BazelSettings> = settingsStore.settingsFlow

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
        val settings = settingsStore.getCurrentSettings()
        return lookupRepository.lookupBarcode(
            barcode = barcode.trim().take(64),
            defaultGroceryThreshold = settings.defaultGroceryThreshold,
            defaultBatteryThreshold = settings.defaultBatteryThreshold,
        )
    }

    suspend fun saveItem(
        userId: String,
        id: String = "",
        barcode: String?,
        name: String,
        brand: String,
        zone: LocationZone,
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
                brand = brand,
                zone = zone,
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

    suspend fun undoScanEvent(userId: String, event: ScanEvent): Result<Unit> {
        return grocyDataSource.undoScanEvent(event)
    }

    suspend fun clearScanHistory(userId: String): Result<Unit> {
        return grocyDataSource.clearScanHistory()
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

    suspend fun addMissingLowStockToShoppingList(): Result<Unit> {
        return grocyDataSource.addMissingLowStockToShoppingList()
    }

    suspend fun updateNotificationsEnabled(enabled: Boolean) {
        settingsStore.setNotificationsEnabled(enabled)
    }

    suspend fun updateExpiringAlertsEnabled(enabled: Boolean) {
        settingsStore.setExpiringAlertsEnabled(enabled)
    }

    suspend fun updateExpiringSoonDays(days: Int) {
        settingsStore.setExpiringSoonDays(days)
    }

    suspend fun updateDefaultGroceryThreshold(threshold: Int) {
        settingsStore.setDefaultGroceryThreshold(threshold)
    }

    suspend fun updateDefaultBatteryThreshold(threshold: Int) {
        settingsStore.setDefaultBatteryThreshold(threshold)
    }

    suspend fun updateAutoLookupUnknown(enabled: Boolean) {
        settingsStore.setAutoLookupUnknown(enabled)
    }
}
