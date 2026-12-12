package com.basil.grocyscanner.data.repository

import com.basil.grocyscanner.domain.model.ProductDueRules
import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import com.basil.grocyscanner.data.remote.GrocyShoppingListNotesRequest
import com.basil.grocyscanner.domain.model.ShoppingListNote
import org.json.JSONObject
import com.basil.grocyscanner.data.local.UnknownBarcodeLookup
import android.util.Log
import com.basil.grocyscanner.data.local.BasilSettings
import com.basil.grocyscanner.data.local.SettingsDataStore
import com.basil.grocyscanner.data.remote.BarcodeLookupRepository
import com.basil.grocyscanner.data.remote.GrocyApi
import com.basil.grocyscanner.data.remote.GrocyClientFactory
import com.basil.grocyscanner.data.remote.GrocyConnectionTestResult
import com.basil.grocyscanner.data.remote.GrocyCreateBarcodeRequest
import com.basil.grocyscanner.data.remote.GrocyCreatedObjectResponse
import com.basil.grocyscanner.data.remote.GrocyMapper
import com.basil.grocyscanner.data.remote.GrocyMealPlanNoteRequest
import com.basil.grocyscanner.data.remote.GrocyProductDto
import com.basil.grocyscanner.data.remote.GrocyLocationStockEntryDto
import com.basil.grocyscanner.data.remote.GrocyShoppingListAddProductRequest
import com.basil.grocyscanner.data.remote.GrocyShoppingListClearRequest
import com.basil.grocyscanner.data.remote.GrocyShoppingListCreateRequest
import com.basil.grocyscanner.data.remote.GrocyShoppingListUpdateRequest
import com.basil.grocyscanner.data.remote.GrocySnapshot
import com.basil.grocyscanner.data.remote.GrocyStockAddRequest
import com.basil.grocyscanner.data.remote.GrocyStockConsumeRequest
import com.basil.grocyscanner.data.remote.GrocyStockInventoryRequest
import com.basil.grocyscanner.data.remote.GrocyStockTransferRequest
import com.basil.grocyscanner.data.remote.GrocyUrlValidator
import com.basil.grocyscanner.data.remote.MealPlanMapper
import com.basil.grocyscanner.domain.model.Leftovers
import com.basil.grocyscanner.domain.model.LeftoverOutcome
import com.basil.grocyscanner.domain.model.MealPlanWeek
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
import com.basil.grocyscanner.domain.model.MealPlanIdeaOutcome
import com.basil.grocyscanner.domain.model.StockAuditOutcome
import com.basil.grocyscanner.domain.model.UNGROUPED_CATEGORY_ID
import com.basil.grocyscanner.notifications.LowStockNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

class GrocyInventoryDataSource(
    private val lookupRepository: BarcodeLookupRepository,
    private val settingsStore: SettingsDataStore,
    private val lowStockNotifier: LowStockNotifier,
    // The last Grocy replies on disk, shown at once next time Basil opens
    private val cache: GrocyCache = GrocyCache(null),
) {
    private val syncMutex = Mutex()
    // Writes the disk cache without holding up the screens
    private val cacheScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val itemsFlow = MutableStateFlow<List<InventoryItem>>(emptyList())
    private val locationsFlow = MutableStateFlow<List<InventoryLocationOption>>(emptyList())
    private val categoriesFlow = MutableStateFlow<List<InventoryCategoryOption>>(emptyList())
    private val shoppingListFlow = MutableStateFlow<List<ShoppingListItem>>(emptyList())
    private val shoppingNotesFlow = MutableStateFlow<List<ShoppingListNote>>(emptyList())
    private val scanEventsFlow = MutableStateFlow<List<ScanEvent>>(emptyList())

    @Volatile
    private var lastSnapshot: GrocySnapshot? = null

    /**
     * Stock's items: what Basil had last (in memory, or on disk from the last time it
     * ran) straight away, then fresh from Grocy. If Grocy can't be reached the last
     * items stay on screen; with none to show, the error goes to the screen instead.
     */
    fun observeItems(): Flow<List<InventoryItem>> = flow {
        if (itemsFlow.value.isEmpty()) publishCachedSnapshot()
        val cached = itemsFlow.value
        if (cached.isNotEmpty()) emit(cached)
        try {
            val snapshot = syncMutex.withLock {
                fetchAndStoreSnapshotLocked()
            }
            emit(snapshot.items)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            if (cached.isEmpty()) throw e
            Log.w(TAG, "Grocy unreachable, showing the last stock: ${e.message}")
        }
        emitAll(itemsFlow)
    }

    /** Puts the snapshot from the disk cache on the screens, if there is one for this server. */
    private suspend fun publishCachedSnapshot() {
        val settings = settingsStore.getCurrentSettings()
        val snapshot = withContext(Dispatchers.IO) {
            cache.readInventory(settings.grocyServerUrl)?.let { raw ->
                runCatching { buildSnapshot(raw, settings) }
                    .onFailure { Log.w(TAG, "Cached stock unusable: ${it.message}") }
                    .getOrNull()
            }
        } ?: return
        syncMutex.withLock {
            // A fetch that finished first has newer data
            if (lastSnapshot == null) publish(snapshot)
        }
    }

    fun observeLocations(): Flow<List<InventoryLocationOption>> = locationsFlow.asStateFlow()

    fun observeCategories(): Flow<List<InventoryCategoryOption>> = categoriesFlow.asStateFlow()

    fun observeShoppingList(): Flow<List<ShoppingListItem>> = shoppingListFlow.asStateFlow()

    fun observeShoppingListNotes(): Flow<List<ShoppingListNote>> = shoppingNotesFlow.asStateFlow()

    fun observeRecentScanEvents(): Flow<List<ScanEvent>> = scanEventsFlow.asStateFlow()

    suspend fun refresh(): Result<Unit> {
        return try {
            syncMutex.withLock {
                fetchAndStoreSnapshotLocked()
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Grocy refresh failed: ${e.message}")
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun testConnection(rawUrl: String, rawApiKey: String): Result<GrocyConnectionTestResult> {
        return withContext(Dispatchers.IO) {
            try {
                val validated = GrocyUrlValidator.validateAndNormalize(rawUrl)
                val valid = when (validated) {
                    is GrocyUrlValidator.ValidationResult.Valid -> validated
                    is GrocyUrlValidator.ValidationResult.Invalid -> {
                        return@withContext Result.failure(IllegalArgumentException(validated.reason))
                    }
                }
                val cleanKey = rawApiKey.trim()
                if (cleanKey.isEmpty()) {
                    return@withContext Result.failure(IllegalArgumentException("Enter your Grocy API key."))
                }

                val api = GrocyClientFactory.create(valid.normalizedBaseUrl, cleanKey)
                coroutineScope {
                    val infoDeferred = async { api.getSystemInfo() }
                    val productsDeferred = async { api.getProducts() }
                    val locationsDeferred = async { api.getLocations() }

                    val info = infoDeferred.await()
                    val products = productsDeferred.await()
                    val locations = locationsDeferred.await()

                    Result.success(
                        GrocyConnectionTestResult(
                            normalizedUrl = valid.normalizedBaseUrl,
                            grocyVersion = info.grocyVersion?.version?.takeIf { it.isNotBlank() } ?: "Connected",
                            productCount = products.size,
                            locations = locations,
                            isCleartextHttp = valid.isCleartextHttp,
                        ),
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Result.failure(IllegalStateException(formatErrorMessage(e), e))
            }
        }
    }

    suspend fun handleBarcodeScanned(
        barcode: String,
        mode: ScanMode,
    ): Result<ScanOutcome> {
        val cleanCode = barcode.trim().take(64)
        return try {
            val settings = settingsStore.getCurrentSettings()
            val (api, snapshot) = syncMutex.withLock {
                val client = createConfiguredClient(settings)
                val current = lastSnapshot ?: fetchAndStoreSnapshotLocked(client, settings)
                client to current
            }

            val byBarcodeResp = withContext(Dispatchers.IO) {
                runCatching { api.getProductByBarcode(cleanCode) }.getOrNull()
            }
            val matchedProductId: Int? = if (byBarcodeResp != null && byBarcodeResp.isSuccessful) {
                byBarcodeResp.body()?.product?.id
            } else {
                snapshot.barcodesByProductId.entries.firstOrNull { (_, list) ->
                    list.any { it.barcode.equals(cleanCode, ignoreCase = true) }
                }?.key
            }

            if (matchedProductId != null && matchedProductId > 0) {
                val productDefaultLocId = snapshot.productsById[matchedProductId]?.locationId?.toString()
                val existingItem = snapshot.items.firstOrNull {
                    grocyProductIdFromItemId(it.id) == matchedProductId && it.locationId == productDefaultLocId
                } ?: snapshot.items.firstOrNull { grocyProductIdFromItemId(it.id) == matchedProductId }
                    ?: syncMutex.withLock { fetchAndStoreSnapshotLocked(api, settings) }.items.firstOrNull {
                        grocyProductIdFromItemId(it.id) == matchedProductId
                    }

                if (existingItem != null) {
                    if (mode == ScanMode.ADD && existingItem.doNotBuy) {
                        return Result.success(ScanOutcome.DoNotBuyWarning(existingItem))
                    }
                    val delta = if (mode == ScanMode.ADD) 1 else -1
                    val targetLocId = existingItem.locationId?.toIntOrNull()?.takeIf { it > 0 }
                    val existingProduct = snapshot.productsById[matchedProductId]
                    if (mode == ScanMode.ADD) {
                        val outcome = withContext(Dispatchers.IO) {
                            addStockWithFallback(
                                api = api,
                                productId = matchedProductId,
                                amount = 1.0,
                                locationId = targetLocId,
                                product = existingProduct,
                            )
                        }
                        ensureWriteSuccess(outcome, "Failed to purchase stock in Grocy")
                    } else if (existingItem.quantity > 0) {
                        val outcome = withContext(Dispatchers.IO) {
                            consumeStockWithLocationFallback(
                                api = api,
                                productId = matchedProductId,
                                amount = 1.0,
                                locationId = targetLocId,
                            )
                        }
                        ensureWriteSuccess(outcome, "Failed to consume stock in Grocy")
                    }

                    val refreshed = syncMutex.withLock {
                        fetchAndStoreSnapshotLocked(api, settings)
                    }
                    val updatedItem = refreshed.items.firstOrNull { it.id == existingItem.id }
                        ?: refreshed.items.firstOrNull { grocyProductIdFromItemId(it.id) == matchedProductId }
                        ?: existingItem.copy(
                        quantity = (existingItem.quantity + delta).coerceAtLeast(0),
                        productQuantity = existingItem.productQuantity.takeIf { it >= 0 }?.let { (it + delta).coerceAtLeast(0) } ?: -1,
                    )

                    recordLocalScanEvent(
                        itemId = updatedItem.id,
                        itemName = updatedItem.name,
                        barcode = updatedItem.barcode ?: cleanCode,
                        delta = if (mode == ScanMode.REMOVE && existingItem.quantity == 0) 0 else delta,
                        resultingQuantity = updatedItem.quantity,
                        locationName = updatedItem.effectiveLocationName,
                    )

                    val outcome = if (mode == ScanMode.ADD) {
                        ScanOutcome.Incremented(updatedItem)
                    } else {
                        val triggeredLow = updatedItem.isLowStock && settings.notificationsEnabled
                        if (triggeredLow) {
                            lowStockNotifier.notifyItemLowStock(updatedItem)
                        }
                        ScanOutcome.Decremented(updatedItem, triggeredLow)
                    }
                    return Result.success(outcome)
                }
            }

            if (mode == ScanMode.REMOVE) {
                return Result.success(ScanOutcome.UnknownForRemove(cleanCode))
            }

            val draft = when (settings.unknownBarcodeLookup) {
                UnknownBarcodeLookup.BASIL -> lookupRepository.lookupBarcode(barcode = cleanCode)
                UnknownBarcodeLookup.GROCY -> grocyLookupDraft(api, cleanCode) ?: manualDraft(
                    cleanCode,
                    warning = "Grocy's barcode lookup didn't know it. Enter the details once and Basil will remember it.",
                )
                UnknownBarcodeLookup.OFF -> manualDraft(cleanCode)
            }

            val suggestedLoc = snapshot.locationOptions.firstOrNull()
            val suggestedGroup = GrocyMapper.suggestProductGroup(
                groups = snapshot.productGroups,
                category = draft.category,
                itemName = draft.name,
            )
            Result.success(
                ScanOutcome.NewItemDraftReady(
                    draft.copy(
                        locationId = suggestedLoc?.id,
                        locationName = suggestedLoc?.name,
                        productGroupId = suggestedGroup?.id?.toString(),
                        productGroupName = suggestedGroup?.name,
                    ),
                ),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Grocy scan error: ${e.message}")
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /** A blank new product for [barcode], for the user to fill in. */
    private fun manualDraft(barcode: String, warning: String? = null): NewItemDraft {
        val cat = ItemCategorizer.categorize(name = "")
        return NewItemDraft(
            barcode = barcode,
            name = "",
            category = cat.category,
            quantity = 1,
            unit = cat.suggestedUnit,
            lowStockThreshold = cat.suggestedThreshold,
            imageUrl = null,
            notes = "",
            categorizationReason = cat.reason,
            source = LookupSource.ManualEntry,
            lookupWarning = warning,
        )
    }

    /**
     * Asks Grocy's barcode lookup plugin about [barcode] without adding anything: the
     * name and picture fill the new product sheet. Null when it found nothing.
     */
    private suspend fun grocyLookupDraft(api: GrocyApi, barcode: String): NewItemDraft? {
        val json = withContext(Dispatchers.IO) {
            runCatching {
                val resp = api.externalBarcodeLookup(barcode, add = false)
                if (resp.isSuccessful) resp.body()?.string() else null
            }.getOrNull()
        } ?: return null
        val found = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val name = found.optString("name").trim().takeIf { it.isNotEmpty() && it != "null" } ?: return null
        val imageUrl = found.optString("__image_url").trim().takeIf { it.startsWith("http") }
        val cat = ItemCategorizer.categorize(name = name)
        return NewItemDraft(
            barcode = barcode,
            name = name,
            category = cat.category,
            quantity = 1,
            unit = cat.suggestedUnit,
            lowStockThreshold = cat.suggestedThreshold,
            imageUrl = imageUrl,
            notes = "",
            categorizationReason = cat.reason,
            source = LookupSource.Grocy,
        )
    }

    /**
     * The Scan screen's "Basil" lookup: Basil's own sources name [barcode], then the
     * product goes in Grocy with that barcode and no stock, for the scan to buy. Null
     * when no source knew it. The source's picture comes back for the caller to queue:
     * downloading it here would keep the scan waiting.
     */
    suspend fun createProductFromBasilLookup(barcode: String): BasilLookupProduct? {
        val cleanCode = barcode.trim().take(64)
        val draft = lookupRepository.lookupBarcode(barcode = cleanCode)
        if (draft.source == LookupSource.ManualEntry || draft.name.isBlank()) return null
        val saved = saveItem(
            barcode = cleanCode,
            name = draft.name,
            category = draft.category,
            quantity = 0,
            unit = draft.unit,
            // No minimum: a scanned product only warns about low stock once someone sets one
            lowStockThreshold = 0,
            notes = draft.notes,
        )
        return if (saved.isSuccess) BasilLookupProduct(imageUrl = draft.imageUrl) else null
    }

    suspend fun saveItem(
        id: String = "",
        barcode: String?,
        name: String,
        category: ItemCategory,
        quantity: Int,
        unit: String,
        lowStockThreshold: Int,
        notes: String,
        locationId: String? = null,
        productGroupId: String? = null,
    ): Result<InventoryItem> {
        return try {
            val cleanName = name.trim().take(120)
            require(cleanName.isNotEmpty()) { "Item name cannot be blank" }
            val cleanUnit = unit.trim().ifBlank { category.defaultUnit }.take(30)
            val cleanNotes = notes.trim().take(300)
            val cleanBarcode = barcode?.trim()?.takeIf { it.isNotBlank() }?.take(64)
            val clampedQty = quantity.coerceIn(0, 100000)
            val clampedThreshold = lowStockThreshold.coerceIn(0, 10000)

            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)

            val savedItem = syncMutex.withLock {
                val snapshot = lastSnapshot ?: fetchAndStoreSnapshotLocked(api, settings)

                val existingByBarcodeId = if (id.isBlank() && cleanBarcode != null) {
                    snapshot.barcodesByProductId.entries.firstOrNull { (_, list) ->
                        list.any { it.barcode.equals(cleanBarcode, ignoreCase = true) }
                    }?.key
                } else {
                    null
                }

                val targetProductId = existingByBarcodeId ?: grocyProductIdFromItemId(id)
                val isNewProduct = targetProductId == null || targetProductId <= 0

                val existingProduct = targetProductId?.let { snapshot.productsById[it] }
                val resolvedLocationId = resolveGrocyLocationId(
                    snapshot = snapshot,
                    requestedLocationId = locationId?.toIntOrNull(),
                    fallbackLocationId = existingProduct?.locationId,
                )
                val resolvedProductGroupId = resolveGrocyProductGroupId(
                    snapshot = snapshot,
                    requestedProductGroupId = productGroupId,
                    existingProductGroupId = existingProduct?.productGroupId,
                    isNewProduct = isNewProduct,
                    category = category,
                    itemName = cleanName,
                )
                val quantityUnitId = resolveQuantityUnitId(
                    unitLabel = cleanUnit,
                    existingUnitId = existingProduct?.quIdStock,
                    quantityUnits = snapshot.quantityUnits,
                )

                val encodedDescription = GrocyMapper.descriptionFromNotes(cleanNotes)
                val supportsGrocy4QuantityUnits = snapshot.productsById.values.any {
                    it.quIdConsume != null || it.quIdPrice != null
                }

                val productId: Int
                val eventDelta: Int

                if (isNewProduct) {
                    productId = withContext(Dispatchers.IO) {
                        createProductWithFallback(
                            api = api,
                            name = cleanName,
                            description = encodedDescription,
                            locationId = resolvedLocationId,
                            productGroupId = resolvedProductGroupId,
                            quantityUnitId = quantityUnitId,
                            minStockAmount = clampedThreshold,
                            preferGrocy4Units = supportsGrocy4QuantityUnits || snapshot.productsById.isEmpty(),
                        )
                    }

                    if (cleanBarcode != null) {
                        withContext(Dispatchers.IO) {
                            api.createProductBarcode(
                                GrocyCreateBarcodeRequest(
                                    productId = productId,
                                    barcode = cleanBarcode,
                                    amount = 1.0,
                                ),
                            )
                        }
                    }

                    if (clampedQty > 0) {
                        val addOutcome = withContext(Dispatchers.IO) {
                            addStockWithFallback(
                                api = api,
                                productId = productId,
                                amount = clampedQty.toDouble(),
                                locationId = resolvedLocationId,
                                product = null,
                            )
                        }
                        ensureWriteSuccess(addOutcome, "Failed to set initial stock in Grocy")
                    }
                    eventDelta = clampedQty
                } else if (existingByBarcodeId != null) {
                    productId = existingByBarcodeId
                    if (clampedQty > 0) {
                        val addOutcome = withContext(Dispatchers.IO) {
                            addStockWithFallback(
                                api = api,
                                productId = productId,
                                amount = clampedQty.toDouble(),
                                locationId = resolvedLocationId,
                                product = existingProduct,
                            )
                        }
                        ensureWriteSuccess(addOutcome, "Failed to purchase stock in Grocy")
                    }
                    eventDelta = clampedQty
                } else {
                    productId = targetProductId
                    val existingItem = snapshot.items.firstOrNull { it.id == id }
                        ?: snapshot.items.firstOrNull { grocyProductIdFromItemId(it.id) == productId }
                    val currentQty = existingItem?.quantity ?: 0
                    // Editing a product sets its default location; stock stays where it is
                    val stockLocationId = existingItem?.locationId?.toIntOrNull()?.takeIf { it > 0 } ?: resolvedLocationId
                    val hasMultipleLocations = snapshot.items.count {
                        grocyProductIdFromItemId(it.id) == productId
                    } > 1
                    val productDefaultLocationId = resolvedLocationId

                    val explicitNewUnitId = findExplicitlyChangedUnitId(
                        unitLabel = cleanUnit,
                        existingProduct = existingProduct,
                        quantityUnits = snapshot.quantityUnits,
                    )
                    val updateOutcome = withContext(Dispatchers.IO) {
                        updateProductWithFallback(
                            api = api,
                            productId = productId,
                            name = cleanName,
                            description = encodedDescription,
                            locationId = productDefaultLocationId,
                            productGroupId = resolvedProductGroupId,
                            existingProductGroupId = existingProduct?.productGroupId,
                            minStockAmount = clampedThreshold,
                            changedUnitId = explicitNewUnitId,
                        )
                    }
                    ensureWriteSuccess(updateOutcome, "Failed to update product in Grocy")

                    if (clampedQty != currentQty) {
                        val qtyDelta = clampedQty - currentQty
                        val stockAdjustLocationId = stockLocationId
                        if (hasMultipleLocations) {
                            if (qtyDelta > 0) {
                                val addOutcome = withContext(Dispatchers.IO) {
                                    addStockWithFallback(
                                        api = api,
                                        productId = productId,
                                        amount = qtyDelta.toDouble(),
                                        locationId = stockAdjustLocationId,
                                        product = existingProduct,
                                    )
                                }
                                ensureWriteSuccess(addOutcome, "Failed to purchase stock in Grocy")
                            } else {
                                val consumeOutcome = withContext(Dispatchers.IO) {
                                    consumeStockWithLocationFallback(
                                        api = api,
                                        productId = productId,
                                        amount = (-qtyDelta).toDouble(),
                                        locationId = stockAdjustLocationId,
                                    )
                                }
                                ensureWriteSuccess(consumeOutcome, "Failed to consume stock in Grocy")
                            }
                        } else {
                            val invOutcome = withContext(Dispatchers.IO) {
                                setInventoryWithFallback(
                                    api = api,
                                    productId = productId,
                                    currentAmount = currentQty,
                                    newAmount = clampedQty,
                                    locationId = stockAdjustLocationId,
                                    product = existingProduct,
                                )
                            }
                            ensureWriteSuccess(invOutcome, "Failed to update stock count in Grocy")
                        }
                    }
                    eventDelta = clampedQty - currentQty
                }

                val refreshed = fetchAndStoreSnapshotLocked(api, settings)
                val resolvedGroupObj = resolvedProductGroupId?.let { gid ->
                    refreshed.productGroups.firstOrNull { it.id == gid }
                }
                val item = refreshed.items.firstOrNull {
                    grocyProductIdFromItemId(it.id) == productId &&
                        it.locationId == resolvedLocationId.toString()
                }
                    ?: refreshed.items.firstOrNull { it.id == id }
                    ?: refreshed.items.firstOrNull { grocyProductIdFromItemId(it.id) == productId }
                    ?: InventoryItem(
                        id = productId.toString(),
                        barcode = cleanBarcode,
                        name = cleanName,
                        category = category,
                        quantity = clampedQty,
                        unit = cleanUnit,
                        lowStockThreshold = clampedThreshold,
                        locationId = resolvedLocationId.toString(),
                        locationName = refreshed.locations.firstOrNull { it.id == resolvedLocationId }?.name,
                        productGroupId = resolvedGroupObj?.id?.toString(),
                        productGroupName = resolvedGroupObj?.name,
                        notes = cleanNotes,
                    )

                recordLocalScanEvent(
                    itemId = item.id,
                    itemName = item.name,
                    barcode = item.barcode,
                    delta = eventDelta,
                    resultingQuantity = item.quantity,
                    locationName = item.effectiveLocationName,
                )
                item
            }

            if (savedItem.isLowStock && settings.notificationsEnabled) {
                lowStockNotifier.notifyItemLowStock(savedItem)
            }
            Result.success(savedItem)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Grocy saveItem error: ${e.message}")
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun adjustQuantity(item: InventoryItem, delta: Int): Result<InventoryItem> {
        return try {
            val productId = grocyProductIdFromItemId(item.id)
                ?: throw IllegalArgumentException("Invalid Grocy product ID.")
            if (delta == 0 || (item.quantity == 0 && delta < 0)) {
                return Result.success(item)
            }

            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val targetLocationId = item.locationId?.toIntOrNull()?.takeIf { it > 0 }

            val updated = syncMutex.withLock {
                val product = lastSnapshot?.productsById?.get(productId)
                if (delta > 0) {
                    val outcome = withContext(Dispatchers.IO) {
                        addStockWithFallback(
                            api = api,
                            productId = productId,
                            amount = delta.toDouble(),
                            locationId = targetLocationId,
                            product = product,
                        )
                    }
                    ensureWriteSuccess(outcome, "Failed to purchase stock in Grocy")
                } else {
                    val amountToConsume = (-delta).coerceAtMost(item.quantity).coerceAtLeast(1)
                    val outcome = withContext(Dispatchers.IO) {
                        consumeStockWithLocationFallback(
                            api = api,
                            productId = productId,
                            amount = amountToConsume.toDouble(),
                            locationId = targetLocationId,
                        )
                    }
                    ensureWriteSuccess(outcome, "Failed to consume stock in Grocy")
                }

                val refreshed = fetchAndStoreSnapshotLocked(api, settings)
                refreshed.items.firstOrNull { it.id == item.id }
                    ?: refreshed.items.firstOrNull {
                        grocyProductIdFromItemId(it.id) == productId && it.locationId == item.locationId
                    }
                    ?: item.copy(
                        quantity = (item.quantity + delta).coerceAtLeast(0),
                        productQuantity = item.productQuantity.takeIf { it >= 0 }?.let { (it + delta).coerceAtLeast(0) } ?: -1,
                    )
            }

            recordLocalScanEvent(
                itemId = updated.id,
                itemName = updated.name,
                barcode = updated.barcode,
                delta = delta,
                resultingQuantity = updated.quantity,
                locationName = updated.effectiveLocationName,
            )

            if (delta < 0 && updated.isLowStock && settings.notificationsEnabled) {
                lowStockNotifier.notifyItemLowStock(updated)
            }
            Result.success(updated)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Grocy adjustQuantity error: ${e.message}")
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun deleteItem(itemId: String): Result<Unit> {
        return try {
            val productId = grocyProductIdFromItemId(itemId)
                ?: throw IllegalArgumentException("Invalid Grocy product ID.")
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)

            syncMutex.withLock {
                val resp = withContext(Dispatchers.IO) {
                    api.deleteProduct(productId)
                }
                ensureSuccess(resp, "Failed to delete product in Grocy")
                fetchAndStoreSnapshotLocked(api, settings)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Grocy deleteItem error: ${e.message}")
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun toggleShoppingListItemDone(item: ShoppingListItem): Result<Unit> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val nextDone = if (item.isDone) 0 else 1
            syncMutex.withLock {
                val resp = withContext(Dispatchers.IO) {
                    api.updateShoppingListItem(
                        item.id,
                        GrocyShoppingListUpdateRequest(done = nextDone),
                    )
                }
                ensureSuccess(resp, "Failed to update shopping list item in Grocy")
                fetchAndStoreSnapshotLocked(api, settings)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /** Replaces shopping list [listId]'s Notes in Grocy with [text]. */
    suspend fun updateShoppingListNotes(listId: Int, text: String): Result<Unit> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val html = ShoppingListNote.plainTextToHtml(text.take(5000))
            syncMutex.withLock {
                val resp = withContext(Dispatchers.IO) {
                    api.updateShoppingListNotes(listId, GrocyShoppingListNotesRequest(description = html))
                }
                ensureSuccess(resp, "Failed to save the shopping list notes in Grocy")
                fetchAndStoreSnapshotLocked(api, settings)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun updateShoppingListItem(
        item: ShoppingListItem,
        amount: Double,
        note: String,
    ): Result<Unit> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val cleanAmount = amount.coerceIn(0.1, 10000.0)
            val cleanNote = note.trim().take(200)
            syncMutex.withLock {
                val resp = withContext(Dispatchers.IO) {
                    api.updateShoppingListItem(
                        item.id,
                        GrocyShoppingListUpdateRequest(
                            amount = cleanAmount,
                            note = cleanNote,
                        ),
                    )
                }
                ensureSuccess(resp, "Failed to update shopping list item in Grocy")
                fetchAndStoreSnapshotLocked(api, settings)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun addProductToShoppingList(
        productId: Int,
        amount: Double = 1.0,
        note: String? = null,
        listId: Int = 1,
    ): Result<Unit> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            syncMutex.withLock {
                addProductToShoppingListLocked(api, productId, amount, note, listId)
                fetchAndStoreSnapshotLocked(api, settings)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /**
     * Puts each product on the shopping list with its amount, then reads Grocy once.
     * Returns how many were added; stops at the first one Grocy refuses.
     */
    suspend fun addProductsToShoppingList(products: List<Pair<Int, Double>>, listId: Int = 1): Result<Int> {
        if (products.isEmpty()) return Result.success(0)
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            syncMutex.withLock {
                try {
                    products.forEach { (productId, amount) ->
                        addProductToShoppingListLocked(api, productId, amount, note = null, listId = listId)
                    }
                } finally {
                    // Whatever made it onto the list shows up, even after a failure part way
                    fetchAndStoreSnapshotLocked(api, settings)
                }
            }
            Result.success(products.size)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    private suspend fun addProductToShoppingListLocked(
        api: GrocyApi,
        productId: Int,
        amount: Double,
        note: String?,
        listId: Int,
    ) {
        val cleanAmount = amount.coerceIn(0.1, 10000.0)
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
        val outcome = withContext(Dispatchers.IO) {
            readWriteOutcome(
                api.addProductToShoppingList(
                    GrocyShoppingListAddProductRequest(
                        productId = productId,
                        listId = listId,
                        productAmount = cleanAmount,
                        note = cleanNote,
                    ),
                ),
            )
        }
        if (!outcome.isSuccessful && outcome.code == 400) {
            withContext(Dispatchers.IO) {
                api.createShoppingListItem(
                    GrocyShoppingListCreateRequest(
                        productId = productId,
                        note = cleanNote,
                        amount = cleanAmount,
                        shoppingListId = listId,
                    ),
                )
            }
        } else {
            ensureWriteSuccess(outcome, "Failed to add item to Grocy shopping list")
        }
    }

    suspend fun addNoteToShoppingList(
        note: String,
        amount: Double = 1.0,
        listId: Int = 1,
    ): Result<Unit> {
        return try {
            val cleanNote = note.trim().take(200)
            require(cleanNote.isNotEmpty()) { "Enter an item name or note." }
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val cleanAmount = amount.coerceIn(0.1, 10000.0)
            syncMutex.withLock {
                withContext(Dispatchers.IO) {
                    api.createShoppingListItem(
                        GrocyShoppingListCreateRequest(
                            productId = null,
                            note = cleanNote,
                            amount = cleanAmount,
                            shoppingListId = listId,
                        ),
                    )
                }
                fetchAndStoreSnapshotLocked(api, settings)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun removeShoppingListItem(shoppingListItemId: Int): Result<Unit> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            syncMutex.withLock {
                val resp = withContext(Dispatchers.IO) {
                    api.deleteShoppingListItem(shoppingListItemId)
                }
                ensureSuccess(resp, "Failed to remove item from Grocy shopping list")
                fetchAndStoreSnapshotLocked(api, settings)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun clearDoneShoppingListItems(): Result<Unit> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            syncMutex.withLock {
                val snapshot = lastSnapshot ?: fetchAndStoreSnapshotLocked(api, settings)
                val doneItems = snapshot.shoppingListItems.filter { it.isDone }
                val listIds = doneItems.map { it.shoppingListId }.distinct().ifEmpty { listOf(1) }
                var usedFallbackDelete = false
                for (listId in listIds) {
                    val outcome = withContext(Dispatchers.IO) {
                        readWriteOutcome(
                            api.clearShoppingList(GrocyShoppingListClearRequest(listId = listId, doneOnly = true)),
                        )
                    }
                    if (!outcome.isSuccessful) {
                        usedFallbackDelete = true
                        break
                    }
                }
                if (usedFallbackDelete) {
                    withContext(Dispatchers.IO) {
                        doneItems.forEach { doneItem ->
                            val delResp = api.deleteShoppingListItem(doneItem.id)
                            ensureSuccess(delResp, "Failed to clear checked item in Grocy")
                        }
                    }
                }
                fetchAndStoreSnapshotLocked(api, settings)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /** The meal planner's week from [start]: recipes, products and notes, with recipe stock coverage. */
    /** [productId]'s due date rules as Basil last read them from Grocy; null if unknown. */
    /**
     * A leftover: a new product named [name], one of it in stock due in [days] days (its
     * stock entry noted "Leftover"), its label printed, and the Leftover flag set so it's
     * deleted once eaten. It goes in the fridge, if Grocy has a location by that name.
     */
    suspend fun createLeftover(name: String, days: Int): Result<LeftoverOutcome> {
        return try {
            val clean = name.trim().take(100)
            require(clean.isNotEmpty()) { "Give the leftover a name" }
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val outcome = syncMutex.withLock {
                val snapshot = lastSnapshot ?: fetchAndStoreSnapshotLocked(api, settings)
                val today = LocalDate.now()
                val due = today.plusDays(days.toLong())
                val productName = Leftovers.uniqueName(clean, snapshot.productsById.values.map { it.name }, today)
                val locationId = snapshot.locations.firstOrNull {
                    it.name.contains("fridge", ignoreCase = true) || it.name.contains("refrigerator", ignoreCase = true)
                }?.id ?: resolveGrocyLocationId(snapshot, null, null)
                val unitId = resolveQuantityUnitId("serving", null, snapshot.quantityUnits)
                val preferGrocy4 = snapshot.productsById.isEmpty() ||
                    snapshot.productsById.values.any { it.quIdConsume != null || it.quIdPrice != null }

                withContext(Dispatchers.IO) {
                    val productId = createProductWithFallback(
                        api = api,
                        name = productName,
                        description = null,
                        locationId = locationId,
                        productGroupId = null,
                        quantityUnitId = unitId,
                        minStockAmount = 0,
                        preferGrocy4Units = preferGrocy4,
                    )
                    // Leftovers expire rather than keep best before; an older Grocy may refuse, which is fine
                    runCatching {
                        api.updateProductRaw(
                            productId,
                            GrocyClientFactory.mapToJsonRequestBody(
                                mapOf("due_type" to ProductDueRules.DUE_TYPE_EXPIRES, "default_best_before_days" to days),
                                serializeNulls = false,
                            ),
                        ).discard()
                    }
                    suspend fun add(note: String?) =
                        readWriteOutcome(
                            api.addStock(
                                productId,
                                GrocyStockAddRequest(
                                    amount = 1.0,
                                    bestBeforeDate = due.toString(),
                                    transactionType = "purchase",
                                    locationId = locationId,
                                    note = note,
                                ),
                            ),
                        )
                    // The note lets a label say "Leftover"; a Grocy without notes takes it without
                    val added = add(Leftovers.STOCK_NOTE).takeIf { it.isSuccessful } ?: add(null)
                    if (!added.isSuccessful) {
                        // No leftover without its stock: take the empty product back out
                        runCatching { api.deleteProduct(productId).discard() }
                        ensureWriteSuccess(added, "Couldn't add the leftover to Grocy")
                    }
                    // The flag goes on last, so a product is never flagged before it has stock
                    ensureLeftoverField(api)
                    val flagged = readWriteOutcome(
                        api.setUserfields("products", productId, mapOf(GrocyMapper.USERFIELD_PRODUCT_LEFTOVER to "1")),
                    )
                    if (!flagged.isSuccessful) Log.w(TAG, "Leftover flag not saved on product $productId")
                    val entryId = runCatching { api.getProductStockEntries(productId).firstOrNull()?.id }.getOrNull()
                    val printed = entryId?.let { id ->
                        runCatching { readWriteOutcome(api.printStockEntryLabel(id)).isSuccessful }.getOrDefault(false)
                    } ?: false
                    LeftoverOutcome(name = productName, due = due, labelPrinted = printed)
                }.also { fetchAndStoreSnapshotLocked(api, settings) }
            }
            Result.success(outcome)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    // The products userfield that marks leftovers, made if this Grocy hasn't got it yet
    private suspend fun ensureLeftoverField(api: GrocyApi) {
        val has = runCatching {
            api.getUserfieldDefinitions(listOf("entity=products")).any { it.name == GrocyMapper.USERFIELD_PRODUCT_LEFTOVER }
        }.getOrDefault(true)
        if (!has) {
            runCatching {
                api.createUserfieldRaw(
                    GrocyClientFactory.mapToJsonRequestBody(
                        mapOf(
                            "name" to GrocyMapper.USERFIELD_PRODUCT_LEFTOVER,
                            "caption" to "Leftover",
                            "type" to "checkbox",
                            "entity" to "products",
                        ),
                        serializeNulls = false,
                    ),
                ).discard()
            }
        }
    }

    // Done with a reply whose body isn't wanted: frees its connection
    private fun Response<ResponseBody>.discard(): Boolean {
        body()?.close()
        errorBody()?.close()
        return isSuccessful
    }

    /**
     * Deletes, without a word, the leftovers that have all been eaten: products with the
     * Leftover flag and no stock. Returns the bundle without them.
     */
    private suspend fun withoutFinishedLeftovers(api: GrocyApi, raw: InventoryCacheBundle): InventoryCacheBundle {
        val inStock = raw.stock.filter { (it.amount ?: 0.0) > 0.0 }.map { it.productId }.toSet()
        val finished = raw.products.filter { product ->
            GrocyMapper.parseBooleanUserfield(product.userfields, GrocyMapper.USERFIELD_PRODUCT_LEFTOVER) &&
                product.id !in inStock
        }
        if (finished.isEmpty()) return raw
        val deleted = withContext(Dispatchers.IO) {
            finished.filter { product ->
                runCatching { api.deleteProduct(product.id).discard() }
                    .onFailure { Log.w(TAG, "Couldn't delete eaten leftover ${product.id}: ${it.message}") }
                    .getOrDefault(false)
            }.map { it.id }.toSet()
        }
        if (deleted.isEmpty()) return raw
        return raw.copy(
            products = raw.products.filter { it.id !in deleted },
            barcodes = raw.barcodes.filter { it.productId !in deleted },
        )
    }

    /** The product's own default location in Grocy, as [productId]'s product master has it. */
    fun productDefaultLocationId(productId: Int): Int? =
        lastSnapshot?.productsById?.get(productId)?.locationId?.takeIf { it > 0 }

    fun productDueRules(productId: Int): ProductDueRules? {
        val p = lastSnapshot?.productsById?.get(productId) ?: return null
        return ProductDueRules(
            days = p.defaultBestBeforeDays ?: 0,
            daysAfterOpen = p.defaultBestBeforeDaysAfterOpen ?: 0,
            daysAfterFreezing = p.defaultBestBeforeDaysAfterFreezing ?: 0,
            daysAfterThawing = p.defaultBestBeforeDaysAfterThawing ?: 0,
            expires = p.dueType == ProductDueRules.DUE_TYPE_EXPIRES,
            doNotFreeze = p.shouldNotBeFrozen == 1,
        )
    }

    /** Saves [rules] on [productId] in Grocy, then re-reads Grocy so Basil has them. */
    suspend fun saveProductDueRules(productId: Int, rules: ProductDueRules): Result<Unit> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val outcome = withContext(Dispatchers.IO) {
                readWriteOutcome(
                    api.updateProductRaw(
                        id = productId,
                        body = GrocyClientFactory.mapToJsonRequestBody(rules.toGrocyFields(), serializeNulls = true),
                    ),
                )
            }
            ensureWriteSuccess(outcome, "Couldn't save the due date rules")
            syncMutex.withLock { fetchAndStoreSnapshotLocked(api, settings) }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /** Writes some of a meal plan entry's fields, e.g. done, day or section_id. */
    suspend fun updateMealPlanEntry(entryId: Int, fields: Map<String, Any?>): Result<Unit> = mealPlanWrite("Couldn't update the meal") { api ->
        api.updateMealPlanEntry(entryId, GrocyClientFactory.mapToJsonRequestBody(fields, serializeNulls = true))
    }

    suspend fun deleteMealPlanEntry(entryId: Int): Result<Unit> = mealPlanWrite("Couldn't delete the meal") { api ->
        api.deleteMealPlanEntry(entryId)
    }

    private suspend fun mealPlanWrite(fallback: String, call: suspend (GrocyApi) -> Response<ResponseBody>): Result<Unit> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val outcome = withContext(Dispatchers.IO) { readWriteOutcome(call(api)) }
            ensureWriteSuccess(outcome, fallback)
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /** The week starting [start] as Basil last fetched it, from disk; null if it never did. */
    suspend fun cachedMealPlanWeek(start: LocalDate): MealPlanWeek? {
        val settings = settingsStore.getCurrentSettings()
        return withContext(Dispatchers.IO) {
            cache.readMealPlan(settings.grocyServerUrl, start.toString())
                ?.let { runCatching { toMealPlanWeek(it) }.getOrNull() }
        }
    }

    private fun toMealPlanWeek(raw: MealPlanCacheBundle): MealPlanWeek = MealPlanMapper.toWeek(
        start = LocalDate.parse(raw.start),
        entries = raw.entries,
        sections = raw.sections,
        recipes = raw.recipes,
        fulfillment = raw.fulfillment,
        products = raw.products,
        quantityUnits = raw.units,
        serverUrl = raw.serverUrl,
    )

    suspend fun fetchMealPlanWeek(start: LocalDate): Result<MealPlanWeek> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val week = withContext(Dispatchers.IO) {
                coroutineScope {
                    val entries = async { api.getMealPlan(MealPlanMapper.weekFilters(start)) }
                    val sections = async { api.getMealPlanSections() }
                    val recipes = async { api.getRecipes() }
                    // Coverage is a nicety: a Grocy that can't work it out still shows the plan
                    val fulfillment = async {
                        try {
                            api.getRecipesFulfillment()
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            Log.w(TAG, "Recipe fulfillment unavailable: ${e.message}")
                            emptyList()
                        }
                    }
                    val products = async { api.getProducts() }
                    val units = async { api.getQuantityUnits() }
                    MealPlanCacheBundle(
                        serverUrl = settings.grocyServerUrl,
                        start = start.toString(),
                        entries = entries.await(),
                        sections = sections.await(),
                        recipes = recipes.await(),
                        fulfillment = fulfillment.await(),
                        products = products.await(),
                        units = units.await(),
                    )
                }
            }
            cacheScope.launch { cache.writeMealPlan(week) }
            Result.success(toMealPlanWeek(week))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Meal plan fetch failed: ${e.message}")
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /** Adds [note] to the meal planner on [day]. */
    /**
     * Plans a meal idea on [day], in [sectionId] (null: no section), as a note titled
     * [title]. Its [instructions] and [picture] (a JPEG) go in the meal plan's Instructions
     * and Picture userfields, and [aiGenerated] ticks AI Generated, all of which Basil
     * creates when it connects. On a Grocy without
     * them the instructions go in the note instead and the picture is dropped.
     */
    suspend fun addMealPlanIdea(
        day: LocalDate,
        sectionId: Int?,
        title: String,
        instructions: String,
        picture: ByteArray?,
        aiGenerated: Boolean = false,
    ): Result<MealPlanIdeaOutcome> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val outcome = withContext(Dispatchers.IO) {
                val fields = runCatching {
                    api.getUserfieldDefinitions(listOf("entity=meal_plan")).map { it.name }.toSet()
                }.getOrElse { emptySet() }
                val hasInstructions = GrocyMapper.USERFIELD_MEAL_INSTRUCTIONS in fields
                val hasPicture = GrocyMapper.USERFIELD_MEAL_PICTURE in fields
                val hasAiFlag = GrocyMapper.USERFIELD_MEAL_AI_GENERATED in fields

                val note = if (hasInstructions || instructions.isBlank()) title else "$title\n\n$instructions"
                val created = readWriteOutcome(
                    api.createMealPlanEntry(GrocyMealPlanNoteRequest(day = day.toString(), note = note, sectionId = sectionId)),
                    captureBody = true,
                )
                ensureWriteSuccess(created, "Failed to add to the meal plan")
                val entryId = created.responseBodyText
                    ?.let { runCatching { org.json.JSONObject(it).optInt("created_object_id", 0) }.getOrNull() }
                    ?.takeIf { it > 0 }
                    ?: return@withContext MealPlanIdeaOutcome(instructionsSaved = !hasInstructions, pictureSaved = false)

                val values = mutableMapOf<String, Any?>()
                if (hasInstructions && instructions.isNotBlank()) {
                    values[GrocyMapper.USERFIELD_MEAL_INSTRUCTIONS] = instructions
                }
                if (hasAiFlag && aiGenerated) {
                    // Grocy's checkbox userfields hold "1" for ticked
                    values[GrocyMapper.USERFIELD_MEAL_AI_GENERATED] = "1"
                }
                if (hasPicture && picture != null) {
                    uploadUserfile(api, picture, "jpg", "$title.jpg")?.let { values[GrocyMapper.USERFIELD_MEAL_PICTURE] = it }
                }
                if (values.isNotEmpty()) {
                    val saved = readWriteOutcome(api.setUserfields("meal_plan", entryId, values))
                    if (!saved.isSuccessful) {
                        Log.w(TAG, "Meal plan userfields not saved: ${saved.errorMessage}")
                        return@withContext MealPlanIdeaOutcome(instructionsSaved = !hasInstructions, pictureSaved = false)
                    }
                }
                MealPlanIdeaOutcome(
                    instructionsSaved = true,
                    pictureSaved = GrocyMapper.USERFIELD_MEAL_PICTURE in values,
                )
            }
            Result.success(outcome)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /**
     * Puts [bytes] in Grocy's userfiles and returns the value an image or file userfield
     * holds for it: the base64 stored name, an underscore, the base64 original name, as
     * Grocy's own form saves it. The stored name is picked so its base64 has no "/" or
     * "+", which would break the file's URL. Null if the upload fails.
     */
    private suspend fun uploadUserfile(api: GrocyApi, bytes: ByteArray, extension: String, originalName: String): String? {
        val encoder = java.util.Base64.getEncoder()
        fun b64(text: String) = encoder.encodeToString(text.toByteArray(Charsets.UTF_8))
        var storedName: String
        do {
            storedName = "basil-" + java.util.UUID.randomUUID().toString().replace("-", "").take(12) + "." + extension
        } while (b64(storedName).any { it == '/' || it == '+' })
        val cleanOriginal = originalName.replace(Regex("[^A-Za-z0-9 ._-]"), "").trim().ifEmpty { storedName }
        val body = bytes.toRequestBody("application/octet-stream".toMediaType())
        val upload = readWriteOutcome(api.uploadFile("userfiles", b64(storedName), body))
        if (!upload.isSuccessful) {
            Log.w(TAG, "Picture upload failed: ${upload.errorMessage}")
            return null
        }
        return b64(storedName) + "_" + b64(cleanOriginal)
    }

    /**
     * The stock audit's removals: each row's stock at its location is consumed in Grocy,
     * the exact amount Grocy holds there rather than Basil's rounded count. A row with no
     * location, the product's only one, has the product's stock set to zero instead.
     * Carries on past a failure and reports which didn't go.
     */
    suspend fun removeStockForAudit(items: List<InventoryItem>): Result<StockAuditOutcome> {
        if (items.isEmpty()) return Result.success(StockAuditOutcome(removed = 0, failed = emptyList()))
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val outcome = syncMutex.withLock {
                val entriesByLocation = mutableMapOf<Int, List<GrocyLocationStockEntryDto>>()
                var removed = 0
                val failed = mutableListOf<String>()
                try {
                    for (item in items) {
                        val productId = grocyProductIdFromItemId(item.id)
                        if (productId == null) {
                            failed += item.name
                            continue
                        }
                        val locationId = item.locationId?.toIntOrNull()?.takeIf { it > 0 }
                        val ok = try {
                            withContext(Dispatchers.IO) {
                                val atLocation = locationId?.let { loc ->
                                    entriesByLocation.getOrPut(loc) { api.getLocationStockEntries(loc) }
                                        .filter { it.productId == productId }
                                        .sumOf { it.amount ?: 0.0 }
                                } ?: 0.0
                                when {
                                    atLocation > 0.0 -> readWriteOutcome(
                                        api.consumeStock(
                                            productId,
                                            GrocyStockConsumeRequest(amount = atLocation, locationId = locationId),
                                        ),
                                    ).isSuccessful
                                    // Grocy knows no stock by location for it: only safe when this row is all of it
                                    item.productQuantity < 0 || item.productQuantity == item.quantity -> readWriteOutcome(
                                        api.setInventory(productId, GrocyStockInventoryRequest(newAmount = 0.0)),
                                    ).isSuccessful
                                    else -> false
                                }
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            Log.w(TAG, "Audit removal failed for ${item.name}: ${e.message}")
                            false
                        }
                        if (ok) removed++ else failed += item.name
                    }
                } finally {
                    fetchAndStoreSnapshotLocked(api, settings)
                }
                StockAuditOutcome(removed = removed, failed = failed)
            }
            Result.success(outcome)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun sendLowStockDigestNow(): Result<Int> {
        return try {
            val snapshot = syncMutex.withLock {
                fetchAndStoreSnapshotLocked()
            }
            val lowItems = snapshot.items.filter { it.isLowStock }.distinctBy { it.productKey }
            if (lowItems.isNotEmpty()) {
                lowStockNotifier.notifyLowStockSummary(lowItems)
            }
            Result.success(lowItems.size)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun sendExpiringSoonDigestNow(): Result<Int> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val snapshot = syncMutex.withLock {
                fetchAndStoreSnapshotLocked(existingSettings = settings)
            }
            val expiring = snapshot.items.filter {
                com.basil.grocyscanner.domain.model.ExpirationHelper.isExpiringSoon(it, settings.expiringSoonDays)
            }
            if (expiring.isNotEmpty()) {
                lowStockNotifier.notifyExpiringSoonSummary(expiring, settings.expiringSoonDays)
            }
            Result.success(expiring.size)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    private suspend fun fetchAndStoreSnapshotLocked(
        existingClient: GrocyApi? = null,
        existingSettings: BasilSettings? = null,
    ): GrocySnapshot {
        val settings = existingSettings ?: settingsStore.getCurrentSettings()
        val api = existingClient ?: createConfiguredClient(settings)

        val raw = withContext(Dispatchers.IO) {
            coroutineScope {
                val stockDeferred = async { api.getCurrentStock() }
                val productsDeferred = async { api.getProducts() }
                val locationsDeferred = async { api.getLocations() }
                val groupsDeferred = async { api.getProductGroups() }
                val unitsDeferred = async { api.getQuantityUnits() }
                val barcodesDeferred = async { api.getProductBarcodes() }
                val shoppingListDeferred = async {
                    runCatching { api.getShoppingList() }.getOrElse { emptyList() }
                }
                val shoppingListsDeferred = async {
                    runCatching { api.getShoppingLists() }.getOrElse { emptyList() }
                }

                val stock = stockDeferred.await()
                val products = productsDeferred.await()
                val locations = locationsDeferred.await()
                val groups = groupsDeferred.await()
                val units = unitsDeferred.await()
                val barcodes = barcodesDeferred.await()
                val shoppingListEntries = shoppingListDeferred.await()
                val shoppingLists = shoppingListsDeferred.await()

                val locationStockEntries = locations
                    .filter { it.id > 0 }
                    .map { loc ->
                        async {
                            runCatching {
                                api.getLocationStockEntries(loc.id).map { entry ->
                                    if ((entry.locationId ?: 0) <= 0) {
                                        entry.copy(locationId = loc.id)
                                    } else {
                                        entry
                                    }
                                }
                            }.getOrElse { emptyList() }
                        }
                    }
                    .awaitAll()
                    .flatten()

                InventoryCacheBundle(
                    serverUrl = settings.grocyServerUrl,
                    stock = stock,
                    products = products,
                    locations = locations,
                    groups = groups,
                    units = units,
                    barcodes = barcodes,
                    shoppingListEntries = shoppingListEntries,
                    shoppingLists = shoppingLists,
                    locationStockEntries = locationStockEntries,
                )
            }
        }
            .let { withoutFinishedLeftovers(api, it) }
        cacheScope.launch { cache.writeInventory(raw) }
        val snapshot = withContext(Dispatchers.Default) { buildSnapshot(raw, settings) }
        publish(snapshot)
        return snapshot
    }

    /** Stock and Shop's view of Grocy's replies. */
    private fun buildSnapshot(raw: InventoryCacheBundle, settings: BasilSettings): GrocySnapshot {
        val items = GrocyMapper.toDomainItems(
            products = raw.products,
            stockEntries = raw.stock,
            locations = raw.locations,
            productGroups = raw.groups,
            quantityUnits = raw.units,
            productBarcodes = raw.barcodes,
            settings = settings,
            locationStockEntries = raw.locationStockEntries,
        )
        return GrocySnapshot(
            items = items,
            locations = raw.locations,
            locationOptions = GrocyMapper.toLocationOptions(raw.locations),
            categoryOptions = GrocyMapper.toCategoryOptions(raw.groups),
            shoppingListItems = GrocyMapper.toShoppingListItems(
                entries = raw.shoppingListEntries,
                shoppingLists = raw.shoppingLists,
                products = raw.products,
                stockEntries = raw.stock,
                locations = raw.locations,
                quantityUnits = raw.units,
                settings = settings,
                productGroups = raw.groups,
            ),
            productsById = raw.products.associateBy { it.id },
            barcodesByProductId = raw.barcodes.groupBy { it.productId },
            productGroups = raw.groups,
            quantityUnits = raw.units,
            shoppingListNotes = GrocyMapper.toShoppingListNotes(raw.shoppingLists),
        )
    }

    private fun publish(snapshot: GrocySnapshot) {
        lastSnapshot = snapshot
        locationsFlow.value = snapshot.locationOptions
        categoriesFlow.value = snapshot.categoryOptions
        shoppingListFlow.value = snapshot.shoppingListItems
        shoppingNotesFlow.value = snapshot.shoppingListNotes
        itemsFlow.value = snapshot.items
    }

    private fun grocyProductIdFromItemId(itemId: String): Int? =
        itemId.substringBefore('@').toIntOrNull()

    private fun currentIsoDate(offsetDays: Int = 0): String {
        val cal = Calendar.getInstance()
        if (offsetDays != 0) {
            cal.add(Calendar.DAY_OF_YEAR, offsetDays)
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    private fun computePreferredBestBeforeDate(product: GrocyProductDto?): String? {
        val days = product?.defaultBestBeforeDays ?: return null
        return when {
            days == -1 -> "2999-12-31"
            days > 0 -> currentIsoDate(offsetDays = days)
            else -> null
        }
    }

    private data class GrocyWriteOutcome(
        val isSuccessful: Boolean,
        val code: Int,
        val contentType: String?,
        val responseBodyText: String? = null,
        val errorMessage: String? = null,
    )

    private fun readWriteOutcome(
        response: Response<ResponseBody>,
        captureBody: Boolean = false,
    ): GrocyWriteOutcome {
        val contentType = response.headers()["Content-Type"]
        return if (response.isSuccessful) {
            val bodyText = runCatching {
                response.body()?.use { body ->
                    if (captureBody) body.string() else null
                }
            }.getOrNull()
            if (contentType?.contains("text/html", ignoreCase = true) == true) {
                GrocyWriteOutcome(
                    isSuccessful = false,
                    code = response.code(),
                    contentType = contentType,
                    errorMessage = "Server returned an HTML page instead of JSON. Check your Grocy URL or reverse proxy login.",
                )
            } else {
                GrocyWriteOutcome(
                    isSuccessful = true,
                    code = response.code(),
                    contentType = contentType,
                    responseBodyText = bodyText,
                )
            }
        } else {
            val rawErr = runCatching { response.errorBody()?.use { it.string() } }.getOrNull()
            GrocyWriteOutcome(
                isSuccessful = false,
                code = response.code(),
                contentType = contentType,
                errorMessage = GrocyClientFactory.extractErrorMessage(rawErr),
            )
        }
    }

    private fun mergeFallbackFailure(
        primary: GrocyWriteOutcome?,
        latest: GrocyWriteOutcome,
    ): GrocyWriteOutcome {
        if (primary == null) return latest
        return if (!primary.errorMessage.isNullOrBlank()) primary else latest
    }

    private suspend fun createProductWithFallback(
        api: GrocyApi,
        name: String,
        description: String?,
        locationId: Int,
        productGroupId: Int?,
        quantityUnitId: Int,
        minStockAmount: Int,
        preferGrocy4Units: Boolean,
    ): Int {
        fun buildFields(includeGrocy4Units: Boolean): Map<String, Any?> {
            val map = linkedMapOf<String, Any?>(
                "name" to name,
                "location_id" to locationId,
                "qu_id_purchase" to quantityUnitId,
                "qu_id_stock" to quantityUnitId,
                "min_stock_amount" to minStockAmount,
            )
            if (!description.isNullOrBlank()) {
                map["description"] = description
            }
            if (productGroupId != null && productGroupId > 0) {
                map["product_group_id"] = productGroupId
            }
            if (includeGrocy4Units) {
                map["qu_id_consume"] = quantityUnitId
                map["qu_id_price"] = quantityUnitId
            }
            return map
        }

        val candidates = if (preferGrocy4Units) {
            listOf(buildFields(includeGrocy4Units = true), buildFields(includeGrocy4Units = false))
        } else {
            listOf(buildFields(includeGrocy4Units = false), buildFields(includeGrocy4Units = true))
        }

        var primaryFailure: GrocyWriteOutcome? = null
        var lastOutcome: GrocyWriteOutcome? = null
        for (fields in candidates) {
            val outcome = readWriteOutcome(
                response = api.createProductRaw(
                    GrocyClientFactory.mapToJsonRequestBody(fields, serializeNulls = false),
                ),
                captureBody = true,
            )
            if (outcome.isSuccessful) {
                val parsed = outcome.responseBodyText?.let { raw ->
                    runCatching {
                        GrocyClientFactory.moshi.adapter(GrocyCreatedObjectResponse::class.java).fromJson(raw)
                    }.getOrNull()
                }
                return parsed?.createdObjectId
                    ?: throw IllegalStateException("Grocy did not return a product ID.")
            }
            if (primaryFailure == null) primaryFailure = outcome
            lastOutcome = outcome
            if (outcome.code != 400) break
        }
        ensureWriteSuccess(mergeFallbackFailure(primaryFailure, lastOutcome!!), "Failed to create product in Grocy")
        throw IllegalStateException("Failed to create product in Grocy.")
    }

    private suspend fun updateProductWithFallback(
        api: GrocyApi,
        productId: Int,
        name: String,
        description: String?,
        locationId: Int,
        productGroupId: Int?,
        existingProductGroupId: Int?,
        minStockAmount: Int,
        changedUnitId: Int?,
    ): GrocyWriteOutcome {
        fun buildPayload(
            includeGroup: Boolean,
            clearGroupAsEmptyString: Boolean,
            includeChangedUnit: Boolean,
        ): Map<String, Any?> {
            val fields = linkedMapOf<String, Any?>(
                "name" to name,
                "description" to (description ?: ""),
                "location_id" to locationId,
                "min_stock_amount" to minStockAmount,
            )
            if (includeGroup) {
                fields["product_group_id"] = when {
                    productGroupId != null && productGroupId > 0 -> productGroupId
                    clearGroupAsEmptyString -> ""
                    else -> null
                }
            }
            if (includeChangedUnit && changedUnitId != null && changedUnitId > 0) {
                fields["qu_id_stock"] = changedUnitId
                fields["qu_id_purchase"] = changedUnitId
            }
            return fields
        }

        val groupUnchangedAndNull = productGroupId == null && existingProductGroupId == null
        val candidates = buildList {
            // 1. Primary update (includes explicit null for clearing product_group_id, and changed unit if any)
            add(
                buildPayload(
                    includeGroup = !groupUnchangedAndNull,
                    clearGroupAsEmptyString = false,
                    includeChangedUnit = changedUnitId != null,
                ),
            )
            // 2. If clearing product_group_id with null fails with 400 on some Grocy versions, retry with ""
            if (productGroupId == null && existingProductGroupId != null) {
                add(
                    buildPayload(
                        includeGroup = true,
                        clearGroupAsEmptyString = true,
                        includeChangedUnit = changedUnitId != null,
                    ),
                )
            }
            // 3. If changing qu_id_stock was rejected (e.g., product already has stock entries), retry without QU change
            if (changedUnitId != null) {
                add(
                    buildPayload(
                        includeGroup = !groupUnchangedAndNull,
                        clearGroupAsEmptyString = false,
                        includeChangedUnit = false,
                    ),
                )
            }
        }

        var primaryFailure: GrocyWriteOutcome? = null
        var lastOutcome: GrocyWriteOutcome? = null
        for (fields in candidates) {
            val outcome = readWriteOutcome(
                api.updateProductRaw(
                    id = productId,
                    body = GrocyClientFactory.mapToJsonRequestBody(fields, serializeNulls = true),
                ),
            )
            if (outcome.isSuccessful || outcome.code != 400) {
                return outcome
            }
            if (primaryFailure == null) primaryFailure = outcome
            lastOutcome = outcome
        }
        return mergeFallbackFailure(primaryFailure, lastOutcome!!)
    }

    private suspend fun setInventoryWithFallback(
        api: GrocyApi,
        productId: Int,
        currentAmount: Int,
        newAmount: Int,
        locationId: Int?,
        product: GrocyProductDto?,
    ): GrocyWriteOutcome {
        val cleanLocId = locationId?.takeIf { it > 0 }
        val today = currentIsoDate(0)
        val primaryDate = computePreferredBestBeforeDate(product) ?: today

        val candidates = listOf(
            GrocyStockInventoryRequest(
                newAmount = newAmount.toDouble(),
                bestBeforeDate = primaryDate,
                locationId = cleanLocId,
            ),
            GrocyStockInventoryRequest(
                newAmount = newAmount.toDouble(),
                bestBeforeDate = "2999-12-31",
                locationId = cleanLocId,
            ),
            GrocyStockInventoryRequest(
                newAmount = newAmount.toDouble(),
                bestBeforeDate = primaryDate,
                locationId = null,
            ),
            GrocyStockInventoryRequest(
                newAmount = newAmount.toDouble(),
                bestBeforeDate = "2999-12-31",
                locationId = null,
            ),
        ).distinct()

        var primaryFailure: GrocyWriteOutcome? = null
        var lastOutcome: GrocyWriteOutcome? = null
        for (req in candidates) {
            val outcome = readWriteOutcome(api.setInventory(productId, req))
            if (outcome.isSuccessful || outcome.code != 400) {
                return outcome
            }
            if (primaryFailure == null) primaryFailure = outcome
            lastOutcome = outcome
        }

        // Fallback to delta add/consume if Grocy rejected /inventory with HTTP 400
        val delta = newAmount - currentAmount
        if (delta > 0) {
            val addOutcome = addStockWithFallback(
                api = api,
                productId = productId,
                amount = delta.toDouble(),
                locationId = cleanLocId,
                product = product,
            )
            if (addOutcome.isSuccessful) return addOutcome
        } else if (delta < 0) {
            val consumeOutcome = consumeStockWithLocationFallback(
                api = api,
                productId = productId,
                amount = (-delta).toDouble(),
                locationId = cleanLocId,
            )
            if (consumeOutcome.isSuccessful) return consumeOutcome
        }
        return mergeFallbackFailure(primaryFailure, lastOutcome!!)
    }

    private suspend fun transferStockWithFallback(
        api: GrocyApi,
        productId: Int,
        fromLocationId: Int,
        toLocationId: Int,
        fallbackAmount: Double,
    ): GrocyWriteOutcome {
        if (fromLocationId <= 0 || toLocationId <= 0 || fromLocationId == toLocationId) {
            return GrocyWriteOutcome(isSuccessful = true, code = 200, contentType = null)
        }

        val liveEntries = runCatching { api.getLocationStockEntries(fromLocationId) }
            .getOrNull()
            ?.filter { it.productId == productId && (it.amount ?: 0.0) > 0.0 }

        val amountToTransfer = when {
            liveEntries != null -> liveEntries.sumOf { it.amount ?: 0.0 }
            else -> fallbackAmount
        }
        if (amountToTransfer <= 0.0) {
            return GrocyWriteOutcome(isSuccessful = true, code = 200, contentType = null)
        }

        val aggregateOutcome = readWriteOutcome(
            api.transferStock(
                productId = productId,
                body = GrocyStockTransferRequest(
                    amount = amountToTransfer,
                    locationIdFrom = fromLocationId,
                    locationIdTo = toLocationId,
                ),
            ),
        )
        if (aggregateOutcome.isSuccessful || aggregateOutcome.code != 400) {
            return aggregateOutcome
        }

        val entriesWithStockId = liveEntries.orEmpty()
            .filter { !it.stockId.isNullOrBlank() && (it.amount ?: 0.0) > 0.0 }
        if (entriesWithStockId.isNotEmpty()) {
            var lastEntryOutcome: GrocyWriteOutcome? = null
            var allSucceeded = true
            for (entry in entriesWithStockId) {
                val entryOutcome = readWriteOutcome(
                    api.transferStock(
                        productId = productId,
                        body = GrocyStockTransferRequest(
                            amount = entry.amount ?: 0.0,
                            locationIdFrom = fromLocationId,
                            locationIdTo = toLocationId,
                            stockEntryId = entry.stockId,
                        ),
                    ),
                )
                lastEntryOutcome = entryOutcome
                if (!entryOutcome.isSuccessful) {
                    allSucceeded = false
                    break
                }
            }
            if (allSucceeded && lastEntryOutcome != null) {
                return lastEntryOutcome
            }
            if (lastEntryOutcome != null) {
                return mergeFallbackFailure(aggregateOutcome, lastEntryOutcome)
            }
        }

        return aggregateOutcome
    }

    private suspend fun addStockWithFallback(
        api: GrocyApi,
        productId: Int,
        amount: Double,
        locationId: Int?,
        product: GrocyProductDto?,
    ): GrocyWriteOutcome {
        val cleanLocId = locationId?.takeIf { it > 0 }
        val today = currentIsoDate(0)
        val preferredBestBefore = computePreferredBestBeforeDate(product)
        val primaryDate = preferredBestBefore ?: today

        val candidates = listOf(
            GrocyStockAddRequest(
                amount = amount,
                bestBeforeDate = primaryDate,
                transactionType = "purchase",
                locationId = cleanLocId,
            ),
            GrocyStockAddRequest(
                amount = amount,
                bestBeforeDate = "2999-12-31",
                transactionType = "purchase",
                locationId = cleanLocId,
            ),
            GrocyStockAddRequest(
                amount = amount,
                bestBeforeDate = primaryDate,
                transactionType = "purchase",
                locationId = null,
            ),
            GrocyStockAddRequest(
                amount = amount,
                bestBeforeDate = "2999-12-31",
                transactionType = "purchase",
                locationId = null,
            ),
            GrocyStockAddRequest(
                amount = amount,
                bestBeforeDate = primaryDate,
                transactionType = null,
                locationId = cleanLocId,
            ),
            GrocyStockAddRequest(
                amount = amount,
                bestBeforeDate = null,
                transactionType = null,
                locationId = cleanLocId,
            ),
            GrocyStockAddRequest(
                amount = amount,
                bestBeforeDate = null,
                transactionType = null,
                locationId = null,
            ),
        ).distinct()

        var primaryFailure: GrocyWriteOutcome? = null
        var lastOutcome: GrocyWriteOutcome? = null
        for (request in candidates) {
            val outcome = readWriteOutcome(api.addStock(productId, request))
            if (outcome.isSuccessful || outcome.code != 400) {
                return outcome
            }
            if (primaryFailure == null) primaryFailure = outcome
            lastOutcome = outcome
        }
        return mergeFallbackFailure(primaryFailure, lastOutcome!!)
    }

    private suspend fun consumeStockWithLocationFallback(
        api: GrocyApi,
        productId: Int,
        amount: Double,
        locationId: Int?,
    ): GrocyWriteOutcome {
        val cleanLocId = locationId?.takeIf { it > 0 }
        val candidates = listOf(
            GrocyStockConsumeRequest(
                amount = amount,
                transactionType = "consume",
                spoiled = false,
                locationId = cleanLocId,
            ),
            GrocyStockConsumeRequest(
                amount = amount,
                transactionType = "consume",
                spoiled = false,
                locationId = null,
            ),
            GrocyStockConsumeRequest(
                amount = amount,
                transactionType = "consume",
                spoiled = false,
                locationId = null,
                allowSubproductSubstitution = true,
            ),
            GrocyStockConsumeRequest(
                amount = amount,
                transactionType = null,
                spoiled = false,
                locationId = null,
            ),
        ).distinct()

        var primaryFailure: GrocyWriteOutcome? = null
        var lastOutcome: GrocyWriteOutcome? = null
        for (request in candidates) {
            val outcome = readWriteOutcome(api.consumeStock(productId, request))
            if (outcome.isSuccessful || outcome.code != 400) {
                return outcome
            }
            if (primaryFailure == null) primaryFailure = outcome
            lastOutcome = outcome
        }
        return mergeFallbackFailure(primaryFailure, lastOutcome!!)
    }

    private fun findExplicitlyChangedUnitId(
        unitLabel: String,
        existingProduct: GrocyProductDto?,
        quantityUnits: List<com.basil.grocyscanner.data.remote.GrocyQuantityUnitDto>,
    ): Int? {
        val clean = unitLabel.trim()
        if (clean.isEmpty()) return null
        val existingUnit = existingProduct?.quIdStock?.let { id ->
            quantityUnits.firstOrNull { it.id == id }
        }
        if (existingUnit != null &&
            (existingUnit.name.equals(clean, ignoreCase = true) ||
                existingUnit.namePlural?.equals(clean, ignoreCase = true) == true)
        ) {
            return null
        }
        val matched = quantityUnits.firstOrNull {
            it.name.equals(clean, ignoreCase = true) ||
                it.namePlural?.equals(clean, ignoreCase = true) == true
        }
        return matched?.id?.takeIf { it != existingProduct?.quIdStock }
    }

    private fun resolveGrocyLocationId(
        snapshot: GrocySnapshot,
        requestedLocationId: Int?,
        fallbackLocationId: Int?,
    ): Int {
        if (requestedLocationId != null && snapshot.locations.any { it.id == requestedLocationId }) {
            return requestedLocationId
        }
        if (fallbackLocationId != null && snapshot.locations.any { it.id == fallbackLocationId }) {
            return fallbackLocationId
        }
        return snapshot.locations.firstOrNull()?.id
            ?: throw IllegalStateException("Add a location in Grocy first, then try again.")
    }

    private fun resolveGrocyProductGroupId(
        snapshot: GrocySnapshot,
        requestedProductGroupId: String?,
        existingProductGroupId: Int?,
        isNewProduct: Boolean,
        category: ItemCategory,
        itemName: String,
    ): Int? {
        if (requestedProductGroupId == UNGROUPED_CATEGORY_ID) {
            return null
        }
        val parsedId = requestedProductGroupId?.toIntOrNull()?.takeIf { it > 0 }
        if (parsedId != null) {
            return parsedId
        }
        if (!isNewProduct && requestedProductGroupId == null) {
            return existingProductGroupId
        }
        return GrocyMapper.suggestProductGroup(
            groups = snapshot.productGroups,
            category = category,
            itemName = itemName,
        )?.id
    }

    private fun resolveQuantityUnitId(
        unitLabel: String,
        existingUnitId: Int?,
        quantityUnits: List<com.basil.grocyscanner.data.remote.GrocyQuantityUnitDto>,
    ): Int {
        val clean = unitLabel.trim().lowercase()
        val matched = if (clean.isNotEmpty()) {
            quantityUnits.firstOrNull {
                it.name.equals(clean, ignoreCase = true) ||
                    it.namePlural?.equals(clean, ignoreCase = true) == true
            }
        } else {
            null
        }
        return matched?.id
            ?: existingUnitId?.takeIf { id -> quantityUnits.any { it.id == id } }
            ?: quantityUnits.firstOrNull()?.id
            ?: 1
    }

    private fun createConfiguredClient(settings: BasilSettings): GrocyApi {
        if (!settings.isGrocyConfigured) {
            throw IllegalStateException("Grocy server URL and API key are not configured.")
        }
        return GrocyClientFactory.create(settings.grocyServerUrl, settings.grocyApiKey)
    }

    private fun recordLocalScanEvent(
        itemId: String,
        itemName: String,
        barcode: String?,
        delta: Int,
        resultingQuantity: Int,
        locationName: String,
    ) {
        val event = ScanEvent(
            id = UUID.randomUUID().toString(),
            itemId = itemId,
            itemName = itemName,
            barcode = barcode,
            delta = delta,
            resultingQuantity = resultingQuantity,
            timestamp = System.currentTimeMillis(),
            locationName = locationName,
        )
        scanEventsFlow.value = (listOf(event) + scanEventsFlow.value).take(40)
    }

    private fun ensureWriteSuccess(outcome: GrocyWriteOutcome, fallback: String) {
        if (!outcome.isSuccessful) {
            throw IllegalStateException(formatHttpCodeMessage(outcome.code, fallback, outcome.errorMessage))
        }
    }

    private fun ensureSuccess(response: Response<ResponseBody>, fallback: String) {
        ensureWriteSuccess(readWriteOutcome(response), fallback)
    }

    private fun formatErrorMessage(error: Throwable): String {
        return when (error) {
            is HttpException -> {
                val serverError = GrocyClientFactory.extractErrorMessage(
                    runCatching { error.response()?.errorBody()?.use { it.string() } }.getOrNull(),
                )
                formatHttpCodeMessage(error.code(), "Grocy request failed", serverError)
            }
            is IOException -> "Could not reach Grocy server (${error.localizedMessage ?: "network error"})."
            else -> error.localizedMessage ?: "Grocy sync failed."
        }
    }

    private fun formatHttpCodeMessage(code: Int, fallback: String, serverError: String? = null): String {
        return when (code) {
            401, 403 -> "Grocy rejected the API key (HTTP $code). Check your GROCY-API-KEY."
            404 -> "Grocy API endpoint not found (HTTP 404). Verify the server base URL."
            405 -> "Grocy rejected the HTTP method (HTTP 405). Check your server URL or reverse proxy redirect rules."
            else -> if (!serverError.isNullOrBlank()) {
                "$fallback (HTTP $code): $serverError"
            } else {
                "$fallback (HTTP $code)."
            }
        }
    }

    companion object {
        private const val TAG = "GrocyDataSource"
    }
}
