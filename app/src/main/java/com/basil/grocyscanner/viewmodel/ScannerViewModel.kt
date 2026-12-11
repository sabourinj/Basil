package com.basil.grocyscanner.viewmodel

import com.basil.grocyscanner.data.repository.UnknownProductLookup
import com.basil.grocyscanner.data.local.UnknownBarcodeLookup
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.basil.grocyscanner.data.*
import com.basil.grocyscanner.work.EnrichmentRequest
import com.basil.grocyscanner.work.EnrichmentScheduler
import com.basil.grocyscanner.work.EnrichmentWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class AppMode { PURCHASE, CONSUME, INVENTORY, BATCH_MOVE }

// Audible outcomes. Plain success is deliberately absent: the screen and the
// haptic already confirm it, and an extra chirp on every good scan trains you
// to tune the sounds out (the same call basil-capture makes).
enum class ScanSound { ERROR, SERVER_ERROR, PRINTED, UNDONE }

// What a shopping-mode purchase did to the shopping list
enum class ListStatus { CHECKED_OFF, REDUCED, NOT_ON_LIST }

/** A product a scan just created with no picture from its source: Basil offers to take one. */
data class PhotoPrompt(val productId: Int, val productName: String)

data class PurchaseSheet(
    // Distinguishes one purchase's sheet from the next, even for the same product
    val id: Long,
    val product: ProductDetails,
    val amount: Double,
    val newStock: Double,
    val listStatus: ListStatus,
    val remainingOnList: Double = 0.0,
    val isDoNotBuy: Boolean = false,
    val isNewProduct: Boolean = false,
    val parentName: String? = null,
    val siblings: List<SiblingStock> = emptyList(),
    // The background job is still working out the parent
    val siblingsPending: Boolean = false,
    val canUndo: Boolean = false,
    val isUndoing: Boolean = false,
    val isUndone: Boolean = false
)

class ScannerViewModel(
    private val api: GrocyApi,
    private val geminiApiKey: String?,
    private val enrichment: EnrichmentScheduler? = null,
    private val geminiModelName: String = GeminiConfig.DEFAULT_MODEL,
    // Settings' "Look up unknown barcodes"; without it, Grocy's lookup as before
    private val unknownProducts: UnknownProductLookup? = null,
) : ViewModel() {
    private val categoriesRequiringDate = listOf(3, 5, 8)

    private val _photoPrompt = MutableStateFlow<PhotoPrompt?>(null)
    val photoPrompt: StateFlow<PhotoPrompt?> = _photoPrompt.asStateFlow()

    // The picture Basil's lookup found for the product it just created, until it's queued
    private var lookupImageUrl: String? = null
    private var cachedGroups = listOf<GrocyProductGroup>()
    private var isProcessingAction = false

    private var batchMoveLocationId: Int? = null
    private var batchMoveLocationName: String? = null

    private val _locations = MutableStateFlow<List<GrocyLocation>>(emptyList())
    val locations: StateFlow<List<GrocyLocation>> = _locations

    sealed class AppState {
        object Idle : AppState()
        data class Loading(
            val message: String = "Communicating with Grocy...",
            val showGemini: Boolean = false,
            val showOff: Boolean = false,
            val showGrocy: Boolean = false
        ) : AppState()
        data class ShoppingList(
            val items: List<ShoppingListItem>,
            val scanErrorTrigger: Long = 0L,
            // List row to scroll to and pulse (the one a scan just checked off)
            val newlyAddedProductId: Int? = null,
            val scanError: String? = null,
            // A scan is being purchased (or added, per processingLabel)
            val isProcessing: Boolean = false,
            val processingLabel: String? = null,
            // Pop-up confirming the last purchase, shown over the list
            val sheet: PurchaseSheet? = null,
            // The "+" is armed: the next scan goes on the list instead of being bought
            val addNextScan: Boolean = false,
            // Brief confirmation for the status bar, e.g. "Added to list: Ketchup"
            val notice: String? = null
        ) : AppState()
        data class NeedsDate(
            val product: ProductDetails,
            val estimatedPrice: Double? = null,
            val amount: Double = 1.0,
            val autoPrint: Boolean = false,
            val scanErrorTrigger: Long = 0L,
            // Days the prompt starts from: the freezer's shelf life when going into one
            val shelfLifeDays: Int = product.default_best_before_days
        ) : AppState()
        data class Success(
            val message: String,
            val stockMessage: String = "",
            val product: ProductDetails? = null,
            val currentStock: Double = 0.0,
            val stockId: String? = null,
            val addedAmount: Double = 1.0,
            val isPrinting: Boolean = false,
            val isOpened: Boolean = false,
            val isAddingToList: Boolean = false,
            val isDoNotBuySet: Boolean = false,
            val lastScannedBarcode: String? = null,
            val lastPrice: Double? = null,
            val lastExpireDate: String? = null,
            val parentStock: ParentStock? = null,
            // Grocy transaction of a consume, offered for Undo while this screen is up.
            val transactionId: String? = null,
            val isUndone: Boolean = false,
            // With a Device location set: where the stock went, or came from
            // ("Added to Garage Freezer", "From Kitchen Pantry")
            val locationNote: String? = null,
            // Went into a freezer though the product is marked "should not be frozen"
            val freezeWarning: Boolean = false
        ) : AppState()
        data class Error(val error: String) : AppState()
        data class InventoryResult(
            val product: ProductDetails,
            val entries: List<StockEntry>,
            val isOpened: Boolean = false,
            val isPrinting: Boolean = false,
            val isAddingToList: Boolean = false,
            val canOpen: Boolean = false,
            val canPrint: Boolean = false,
            val parentStock: ParentStock? = null,
            // The ungrouped stock rows, for choosing which one to print a label for
            val labelEntries: List<StockEntry> = emptyList()
        ) : AppState()
        data class LinkingChild(val product: ProductDetails, val parentBarcode: String) : AppState()
        data class ChildQuantityPrompt(val product: ProductDetails, val parentBarcode: String, val childBarcode: String) : AppState()
        data class BatchMoveActive(val locationName: String) : AppState()
        data class DoNotBuyWarning(
            val product: ProductDetails,
            val estimatedPrice: Double?,
            val amount: Double,
            val autoPrint: Boolean,
            val scannedBarcode: String?
        ) : AppState()
    }

    private val _state = MutableStateFlow<AppState>(AppState.Idle)
    val state: StateFlow<AppState> = _state

    // One-shot sound cues for the screen to play. Events, not state: a sound
    // must play once per occurrence and never replay on recomposition.
    private val _sounds = MutableSharedFlow<ScanSound>(extraBufferCapacity = 4)
    val sounds: SharedFlow<ScanSound> = _sounds

    private fun playSound(sound: ScanSound) {
        _sounds.tryEmit(sound)
    }

    // Same split as basil-capture's GrocyError.server_side: "Grocy is
    // unreachable" (network failure, 5xx) is not the item's fault, so it gets
    // its own sound, distinct from "Grocy refused this item".
    private fun errorSoundFor(cause: Throwable?): ScanSound = when {
        cause is IOException -> ScanSound.SERVER_ERROR
        cause is HttpException && cause.code() >= 500 -> ScanSound.SERVER_ERROR
        else -> ScanSound.ERROR
    }

    private fun showError(message: String, cause: Throwable? = null) {
        _state.value = AppState.Error(message)
        playSound(errorSoundFor(cause))
    }

    private val _currentMode = MutableStateFlow(AppMode.PURCHASE)
    val currentMode: StateFlow<AppMode> = _currentMode

    private var lastScanTime = 0L
    private var lastScannedBarcode = ""

    companion object {
        const val INVALID_SCAN_MESSAGE = "Not a product code"

        // Scans matching any of these are rejected rather than sent to Grocy.
        // Catches URL QR codes, e.g. the "SmartLabel" codes next to UPCs.
        // Kept in step with basil-capture's DEFAULT_REJECT_PATTERNS.
        private val REJECT_PATTERNS = listOf(
            Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE),
            Regex("^www\\.", RegexOption.IGNORE_CASE)
        )

        fun isRejectedScan(barcode: String) = REJECT_PATTERNS.any { it.containsMatchIn(barcode) }
    }


    init {
        viewModelScope.launch {
            try {
                _locations.value = api.getLocations()
                cachedGroups = api.getProductGroups()
            } catch (e: Exception) {
                Log.e("BasilDebug", "Failed to cache locations/groups: ${e.message}")
            }
        }
    }

    fun getCachedLocations() = _locations.value

    // Device location setting: purchases from this device go there, and consumes come
    // from there when it has enough; null is "Item defaults" (Grocy decides, as before).
    private val _deviceLocationId = MutableStateFlow<Int?>(null)
    val deviceLocationId: StateFlow<Int?> = _deviceLocationId

    fun setDeviceLocationId(id: Int?) {
        _deviceLocationId.value = id
    }

    /**
     * The purchase location, if set and still in Grocy. Fetches the locations if they
     * aren't loaded yet, so the first scan after launch doesn't miss it. A location
     * deleted from Grocy means item defaults.
     */
    private suspend fun deviceLocationName(id: Int): String? {
        if (_locations.value.isEmpty()) runCatching { _locations.value = api.getLocations() }
        return _locations.value.find { it.id == id }?.name
    }

    private suspend fun deviceLocation(): GrocyLocation? {
        val id = _deviceLocationId.value ?: return null
        if (_locations.value.isEmpty()) {
            try {
                _locations.value = api.getLocations()
            } catch (e: Exception) {
                Log.e("BasilDebug", "Couldn't load locations for the purchase location: ${e.message}")
            }
        }
        return _locations.value.find { it.id == id }
    }

    fun setMode(mode: AppMode) {
        _currentMode.value = mode
        if (mode != AppMode.BATCH_MOVE) {
            batchMoveLocationId = null
            batchMoveLocationName = null
            resetState()
        }
    }

    fun startBatchMove(locationId: Int, locationName: String) {
        batchMoveLocationId = locationId
        batchMoveLocationName = locationName
        _currentMode.value = AppMode.BATCH_MOVE
        _state.value = AppState.BatchMoveActive(locationName)
    }

    fun showShoppingList() {
        viewModelScope.launch {
            _state.value = AppState.Loading("Fetching shopping list...", showGrocy = true)
            fetchShoppingList()
        }
    }

    // Names, pictures and categories for the list rows, sorted for display
    private fun enrichListItems(items: List<ShoppingListItem>, allProducts: List<ProductDetails>): List<ShoppingListItem> {
        val productsById = allProducts.associateBy { it.id }
        return items.map { item ->
            val product = productsById[item.product_id]
            val group = cachedGroups.find { it.id == product?.product_group_id }

            item.copy(
                product_name = product?.name ?: item.product_name,
                product_picture_file_name = product?.picture_file_name ?: item.product_picture_file_name,
                category_name = group?.name ?: "Uncategorized"
            )
        }.sortedWith(compareBy({ it.category_name }, { if (isItemDone(it)) 1 else 0 }, { it.product_name ?: it.note }))
    }

    private fun isItemDone(item: ShoppingListItem): Boolean {
        val d = item.done
        return if (d is Boolean) d
        else if (d is String) d == "1"
        else (d as? Number)?.toInt() == 1
    }

    private suspend fun fetchShoppingList() {
        try {
            val items = enrichListItems(api.getShoppingList(), api.getProducts())
            // Keep an open purchase sheet across a refresh (e.g. a row tapped meanwhile)
            val sheet = (_state.value as? AppState.ShoppingList)?.sheet
            _state.value = AppState.ShoppingList(items, sheet = sheet, addNextScan = armedForAdd())
        } catch (e: Exception) {
            Log.e("BasilDebug", "Failed to fetch shopping list", e)
            showError("Failed to fetch shopping list", e)
        }
    }

    fun markItemAsDone(item: ShoppingListItem) {
        viewModelScope.launch {
            try {
                val newDone = if (isItemDone(item)) 0 else 1
                api.updateShoppingListItem(item.id, mapOf("done" to newDone))
                fetchShoppingList() // Refresh
            } catch (e: Exception) {
                Log.e("BasilDebug", "Failed to update item", e)
            }
        }
    }

    // ---- Shopping mode: a scan on the list purchases the item ----

    // What Undo needs to put back for the purchase the open sheet shows
    private data class ShoppingPurchase(
        val sheetId: Long,
        val transactionId: String,
        val stockId: String?,
        // The list row as it was before the scan changed it
        val listItemBefore: ShoppingListItem?
    )

    private var lastShoppingPurchase: ShoppingPurchase? = null
    private val shoppingMutex = Mutex()

    // Looks a shopping scan up in Grocy. A barcode Grocy doesn't know is created
    // from OpenFoodFacts right here; Gemini fills in the rest later. Returns
    // null (after flagging the error) when nobody recognizes it.
    private suspend fun identifyShoppingScan(barcode: String, rearmAddOnFail: Boolean): Pair<ProductResponse, Boolean>? {
        return try {
            api.getProductByBarcode(barcode) to false
        } catch (e: HttpException) {
            if (e.code() != 400) throw e
            if (lookUpUnknownBarcode(barcode) == UnknownBarcodeLookup.OFF) {
                flagShoppingScanError("Barcode not in Grocy", null, rearmAddOnFail)
                return null
            }
            try {
                api.getProductByBarcode(barcode) to true
            } catch (e2: HttpException) {
                if (e2.code() == 400) {
                    flagShoppingScanError("Barcode not recognized", null, rearmAddOnFail)
                    return null
                }
                throw e2
            }
        }
    }

    // The "+" in the toolbar: the next scan goes on the list instead of being bought
    fun toggleAddNextScanToList() {
        val state = _state.value as? AppState.ShoppingList ?: return
        _state.value = state.copy(addNextScan = !state.addNextScan)
    }

    private suspend fun addScanToShoppingList(barcode: String) {
        (_state.value as? AppState.ShoppingList)?.let { _state.value = it.copy(isProcessing = true, processingLabel = "Adding to list…") }
        try {
            val (response, _) = identifyShoppingScan(barcode, rearmAddOnFail = true) ?: return
            val product = response.product
            api.addToShoppingList(AddToShoppingListRequest(product_id = product.id, amount = 1))
            // Grocy adds to an existing row for the product. If that row was
            // already checked off, it's needed again, so un-gray it.
            api.getShoppingList()
                .filter { it.product_id == product.id && isItemDone(it) }
                .forEach { api.updateShoppingListItem(it.id, mapOf("done" to 0)) }

            val items = enrichListItems(api.getShoppingList(), api.getProducts())
            val current = _state.value as? AppState.ShoppingList
            _state.value = AppState.ShoppingList(
                items = items,
                newlyAddedProductId = product.id,
                sheet = current?.sheet,
                notice = "Added to list: ${product.name}",
                addNextScan = armedForAdd()
            )
        } catch (e: HttpException) {
            flagShoppingScanError("HTTP ${e.code()}: Couldn't add to list", e, rearmAdd = true)
        } catch (e: Exception) {
            Log.e("BasilDebug", "Add to shopping list failed", e)
            flagShoppingScanError("Connection Error: Couldn't add to list", e, rearmAdd = true)
        }
    }

    // Removes every checked-off row from the shopping list (after the user confirms)
    fun clearCompletedShoppingItems() {
        val state = _state.value as? AppState.ShoppingList ?: return
        if (state.items.none { isItemDone(it) }) return
        viewModelScope.launch {
            shoppingMutex.withLock {
                (_state.value as? AppState.ShoppingList)?.let {
                    _state.value = it.copy(isProcessing = true, processingLabel = "Clearing completed items…")
                }
                try {
                    // Fresh from Grocy, in case the list changed since it was drawn
                    val done = api.getShoppingList().filter { isItemDone(it) }
                    done.forEach { api.deleteShoppingListItem(it.id) }

                    val items = enrichListItems(api.getShoppingList(), api.getProducts())
                    val current = _state.value as? AppState.ShoppingList
                    _state.value = AppState.ShoppingList(
                        items = items,
                        sheet = current?.sheet,
                        addNextScan = armedForAdd(),
                        notice = if (done.size == 1) "Cleared 1 completed item" else "Cleared ${done.size} completed items"
                    )
                } catch (e: HttpException) {
                    // Some rows may be gone already: redraw, then show the error.
                    fetchShoppingList()
                    flagShoppingScanError("HTTP ${e.code()}: Couldn't clear completed items", e)
                } catch (e: Exception) {
                    Log.e("BasilDebug", "Clear completed failed", e)
                    flagShoppingScanError("Connection Error: Couldn't clear completed items", e)
                }
            }
        }
    }

    fun clearShoppingNotice(notice: String) {
        val state = _state.value as? AppState.ShoppingList ?: return
        if (state.notice == notice) _state.value = state.copy(notice = null)
    }

    private suspend fun purchaseFromShoppingList(barcode: String) {
        (_state.value as? AppState.ShoppingList)?.let { _state.value = it.copy(isProcessing = true, processingLabel = null) }
        try {
            // 1. Identify
            val (response, isNew) = identifyShoppingScan(barcode, rearmAddOnFail = false) ?: return
            val product = response.product
            val amount = response.barcode?.amount ?: fetchBarcodeDetails(barcode)?.amount ?: 1.0
            val doNotBuy = isDoNotBuy(product.id)

            // 2. Purchase with what's known now. No waiting on Gemini for a
            // price, and no date prompt: the background job fills both in.
            val knownPrice = (response.last_price ?: product.default_price)?.takeIf { it > 0.0 }
            val strategy = cachedGroups.find { it.id == product.product_group_id }?.userfields?.expiration_strategy ?: "ai_estimate"
            val tracksExpiry = strategy.isNotEmpty() && strategy != "not_required"
            // The device's purchase location, if set; a freezer brings its own shelf life
            val target = DeviceLocation.forPurchase(product, deviceLocation())
            val shelfLife = target.shelfLifeDays
            val bestBefore = if (tracksExpiry && !isNew && shelfLife > 0) {
                LocalDate.now().plusDays(shelfLife.toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE)
            } else null
            val needsBestBefore = tracksExpiry && bestBefore == null

            val log = api.addStock(product.id, AddStockRequest(amount, knownPrice, bestBefore, target.locationId))
            val stockId = log.firstOrNull()?.stock_id
            val transactionId = log.firstNotNullOfOrNull { it.transaction_id }

            // 3. Check it off the list: the product's own row, else its parent's
            // (a list entry for "Ketchup" is covered by any ketchup).
            val listBefore = api.getShoppingList()
            val match = listBefore.firstOrNull { it.product_id == product.id && !isItemDone(it) }
                ?: product.parent_product_id?.let { parentId ->
                    listBefore.firstOrNull { it.product_id == parentId && !isItemDone(it) }
                }
            var listStatus = ListStatus.NOT_ON_LIST
            var remaining = 0.0
            if (match != null) {
                val left = match.amount - amount
                if (left > 0.0001) {
                    api.updateShoppingListItem(match.id, mapOf("amount" to left))
                    listStatus = ListStatus.REDUCED
                    remaining = left
                } else {
                    api.updateShoppingListItem(match.id, mapOf("done" to 1))
                    listStatus = ListStatus.CHECKED_OFF
                }
            }

            // 4. Hand the rest to the background job
            val needsPrice = knownPrice == null
            val needsParent = product.parent_product_id == null && (product.no_own_stock ?: 0) == 0
            var workId: UUID? = null
            if (enrichment != null && geminiApiKey != null && (isNew || needsPrice || needsBestBefore || needsParent)) {
                workId = enrichment.enqueue(EnrichmentRequest(product.id, isNew, needsPrice, needsBestBefore, stockId, target.inFreezer))
            }

            // 5. Show it
            val allProducts = api.getProducts()
            val items = enrichListItems(api.getShoppingList(), allProducts)
            val newStock = api.getProductById(product.id).stock_amount ?: 0.0
            val (parentName, siblings) = loadSiblings(product, allProducts)

            val sheetId = System.nanoTime()
            lastShoppingPurchase = transactionId?.let { ShoppingPurchase(sheetId, it, stockId, match) }
            val sheet = PurchaseSheet(
                id = sheetId,
                product = product,
                amount = amount,
                newStock = newStock,
                listStatus = listStatus,
                remainingOnList = remaining,
                isDoNotBuy = doNotBuy,
                isNewProduct = isNew,
                parentName = parentName,
                siblings = siblings,
                siblingsPending = workId != null && needsParent,
                canUndo = transactionId != null
            )
            _state.value = AppState.ShoppingList(items = items, newlyAddedProductId = match?.product_id, sheet = sheet, addNextScan = armedForAdd())
            if (doNotBuy) playSound(ScanSound.ERROR)
            if (isNew) pictureForNewProduct(product)

            if (workId != null && needsParent) watchEnrichment(workId, sheetId, product.id)
        } catch (e: HttpException) {
            flagShoppingScanError("HTTP ${e.code()}: Purchase failed", e)
        } catch (e: Exception) {
            Log.e("BasilDebug", "Shopping purchase failed", e)
            flagShoppingScanError("Connection Error: Purchase failed", e)
        }
    }

    // Whether the "+" is armed right now (it can be tapped while a scan is processing)
    private fun armedForAdd(): Boolean = (_state.value as? AppState.ShoppingList)?.addNextScan ?: false

    // rearmAdd: a failed add-to-list scan leaves the "+" armed, so a retry
    // scan still goes on the list rather than being bought.
    private fun flagShoppingScanError(message: String, cause: Throwable?, rearmAdd: Boolean = false) {
        val current = _state.value as? AppState.ShoppingList ?: return
        _state.value = current.copy(
            scanErrorTrigger = System.currentTimeMillis(),
            scanError = message,
            isProcessing = false,
            processingLabel = null,
            sheet = null,
            notice = null,
            addNextScan = current.addNextScan || rearmAdd
        )
        playSound(errorSoundFor(cause))
    }

    private suspend fun isDoNotBuy(productId: Int): Boolean = try {
        api.getProductUserfields(productId)["do_not_buy"]?.let {
            it == true || it == 1 || it == "1" || it.toString().lowercase() == "true"
        } ?: false
    } catch (e: Exception) {
        Log.e("BasilDebug", "Failed to check do_not_buy userfield: ${e.message}")
        false
    }

    // The scanned product's parent and every other product under it that's in
    // stock (the parent too, if it holds stock of its own).
    private suspend fun loadSiblings(product: ProductDetails, allProducts: List<ProductDetails>): Pair<String?, List<SiblingStock>> {
        val parentId = product.parent_product_id ?: return null to emptyList()
        val parent = allProducts.find { it.id == parentId }
        val stock = try {
            api.getCurrentStock().associate { it.product_id to it.amount }
        } catch (e: Exception) {
            Log.e("BasilDebug", "Failed to fetch current stock: ${e.message}")
            return parent?.name to emptyList()
        }
        val siblings = allProducts
            .filter { it.id != product.id && (it.parent_product_id == parentId || it.id == parentId) }
            .mapNotNull { p -> stock[p.id]?.takeIf { it > 0.0 }?.let { SiblingStock(p.name, it) } }
            .sortedByDescending { it.amount }
        return parent?.name to siblings
    }

    // Once the background job has found the parent, fill in the open sheet's siblings
    private fun watchEnrichment(workId: UUID, sheetId: Long, productId: Int) {
        val scheduler = enrichment ?: return
        viewModelScope.launch {
            try {
                scheduler.observe(workId).first { it == null || it.state.isFinished }
                if ((_state.value as? AppState.ShoppingList)?.sheet?.id != sheetId) return@launch
                val (product, allProducts) = coroutineScope {
                    val product = async { api.getProductById(productId).product }
                    val all = async { api.getProducts() }
                    product.await() to all.await()
                }
                val (parentName, siblings) = loadSiblings(product, allProducts)
                val current = _state.value as? AppState.ShoppingList ?: return@launch
                val sheet = current.sheet?.takeIf { it.id == sheetId } ?: return@launch
                _state.value = current.copy(sheet = sheet.copy(parentName = parentName, siblings = siblings, siblingsPending = false))
            } catch (e: Exception) {
                Log.w("BasilDebug", "Couldn't refresh siblings: ${e.message}")
                val current = _state.value as? AppState.ShoppingList ?: return@launch
                val sheet = current.sheet?.takeIf { it.id == sheetId } ?: return@launch
                _state.value = current.copy(sheet = sheet.copy(siblingsPending = false))
            }
        }
    }

    fun undoShoppingPurchase() {
        val state = _state.value as? AppState.ShoppingList ?: return
        val sheet = state.sheet ?: return
        val purchase = lastShoppingPurchase?.takeIf { it.sheetId == sheet.id } ?: return
        if (sheet.isUndoing || sheet.isUndone) return
        _state.value = state.copy(sheet = sheet.copy(isUndoing = true))

        viewModelScope.launch {
            shoppingMutex.withLock {
                try {
                    api.undoTransaction(purchase.transactionId)
                    purchase.stockId?.let { enrichment?.cancelStockEntryFix(it) }
                    purchase.listItemBefore?.let { before ->
                        try {
                            api.updateShoppingListItem(before.id, mapOf("amount" to before.amount, "done" to 0))
                        } catch (e: HttpException) {
                            // The row is gone (e.g. "Clear completed" removed it): put it back.
                            Log.w("BasilDebug", "List row ${before.id} missing on undo: HTTP ${e.code()}")
                            before.product_id?.let { productId ->
                                api.addToShoppingList(AddToShoppingListRequest(product_id = productId, amount = before.amount.toInt().coerceAtLeast(1)))
                            }
                        }
                    }
                    lastShoppingPurchase = null

                    val items = enrichListItems(api.getShoppingList(), api.getProducts())
                    val newStock = api.getProductById(sheet.product.id).stock_amount ?: 0.0
                    val current = _state.value as? AppState.ShoppingList
                    val currentSheet = current?.sheet?.takeIf { it.id == sheet.id } ?: sheet
                    _state.value = AppState.ShoppingList(
                        items = items,
                        sheet = currentSheet.copy(isUndoing = false, isUndone = true, newStock = newStock),
                        addNextScan = armedForAdd()
                    )
                    playSound(ScanSound.UNDONE)
                } catch (e: Exception) {
                    val message = if (e is HttpException) {
                        val body = e.response()?.errorBody()?.string().orEmpty()
                        if (e.code() == 400 && body.contains("undone", ignoreCase = true)) "Already undone" else "HTTP ${e.code()}: Undo failed"
                    } else "Connection Error: Undo failed"
                    val current = _state.value as? AppState.ShoppingList
                    if (current != null) {
                        _state.value = current.copy(
                            scanError = message,
                            scanErrorTrigger = System.currentTimeMillis(),
                            sheet = current.sheet?.takeIf { it.id == sheet.id }?.copy(isUndoing = false)
                        )
                    }
                    playSound(errorSoundFor(e))
                }
            }
        }
    }

    // Clears a shopping error once its timer runs out, unless a newer error replaced it
    fun clearShoppingScanError(trigger: Long) {
        val state = _state.value as? AppState.ShoppingList ?: return
        if (state.scanErrorTrigger == trigger && state.scanError != null) {
            _state.value = state.copy(scanError = null)
        }
    }

    fun dismissPurchaseSheet(sheetId: Long) {
        val state = _state.value as? AppState.ShoppingList ?: return
        if (state.sheet?.id == sheetId && state.sheet.isUndoing.not()) {
            _state.value = state.copy(sheet = null)
        }
    }

    fun onBarcodeScanned(barcode: String) {
        if (_state.value is AppState.Loading) {
            Log.d("BasilDebug", "Scan ignored: App is busy.")
            return
        }

        val currentState = _state.value
        if (currentState is AppState.NeedsDate) {
            _state.value = currentState.copy(scanErrorTrigger = System.currentTimeMillis())
            playSound(ScanSound.ERROR)
            return
        }
        if (currentState is AppState.ShoppingList) {
            if (isRejectedScan(barcode)) {
                // e.g. a URL QR code. Never sent to Grocy; flagged in the list instead.
                Log.d("BasilDebug", "Scan rejected: $barcode")
                _state.value = currentState.copy(scanErrorTrigger = System.currentTimeMillis(), scanError = INVALID_SCAN_MESSAGE)
                playSound(ScanSound.ERROR)
                return
            }
            val now = System.currentTimeMillis()
            if (barcode == lastScannedBarcode && (now - lastScanTime) < 1500) {
                Log.d("BasilDebug", "Scan ignored: Duplicate debounced.")
                return
            }
            lastScannedBarcode = barcode
            lastScanTime = now
            // "Add next scan" applies to this one scan only; the one after
            // goes back to purchasing.
            val addToList = currentState.addNextScan
            if (addToList) _state.value = currentState.copy(addNextScan = false)
            // Scans queue up rather than overlap: each one changes Grocy.
            viewModelScope.launch {
                shoppingMutex.withLock {
                    if (addToList) addScanToShoppingList(barcode) else purchaseFromShoppingList(barcode)
                }
            }
            return
        }
        if (currentState is AppState.LinkingChild) {
            if (isRejectedScan(barcode)) {
                Log.d("BasilDebug", "Scan rejected: $barcode")
                showError(INVALID_SCAN_MESSAGE)
                return
            }
            _state.value = AppState.ChildQuantityPrompt(currentState.product, currentState.parentBarcode, barcode)
            return
        }

        val currentTime = System.currentTimeMillis()
        if (barcode == lastScannedBarcode && (currentTime - lastScanTime) < 1500) {
            Log.d("BasilDebug", "Scan ignored: Duplicate debounced.")
            return
        }

        lastScannedBarcode = barcode
        lastScanTime = currentTime

        if (isRejectedScan(barcode)) {
            // e.g. a URL QR code. Never sent to Grocy, but still shown as an
            // error so the scan doesn't look like it went unnoticed.
            Log.d("BasilDebug", "Scan rejected: $barcode")
            showError(INVALID_SCAN_MESSAGE)
            return
        }

        viewModelScope.launch {
            if (_currentMode.value == AppMode.BATCH_MOVE) {
                processBatchMove(barcode)
            } else {
                identifyAndProcessBarcode(barcode)
            }
        }
    }

    private suspend fun processBatchMove(barcode: String) {
        val locationId = batchMoveLocationId ?: return
        val locationName = batchMoveLocationName ?: ""
        var currentProduct: ProductDetails? = null
        
        _state.value = AppState.Loading("Transferring to $locationName...", showGrocy = true)
        try {
            val response = api.getProductByBarcode(barcode)
            val product = response.product
            currentProduct = product

            // Determine how much the barcode is "worth" (e.g. 12 for a multipack)
            val bDetails = fetchBarcodeDetails(barcode)
            val barcodeQuantity = response.barcode?.amount ?: bDetails?.amount ?: 1.0

            // Find the actual current location of the stock that ISN'T the destination
            val stockEntries = api.getStockEntries(product.id)
            
            // Calculate total available to move (anything NOT at the destination)
            val availableOutsideDestination = stockEntries.filter { it.location_id != locationId }
            val totalAvailableToMove = availableOutsideDestination.sumOf { it.amount }

            if (totalAvailableToMove <= 0) {
                showError("No stock found outside of $locationName.")
                return
            }

            // Determine how much to move: the barcode amount, or whatever we have available
            val moveAmount = minOf(barcodeQuantity, totalAvailableToMove)

            // Pick the first source location that has stock
            val sourceEntry = availableOutsideDestination.firstOrNull { it.amount > 0 }
            val sourceLocationId = sourceEntry?.location_id ?: product.location_id

            if (sourceLocationId == null) {
                showError("Unable to determine source location.")
                return
            }

            // Relocate the stock
            api.transferStock(
                product.id,
                TransferStockRequest(
                    amount = moveAmount,
                    location_id_to = locationId,
                    location_id_from = sourceLocationId
                )
            )

            val sourceLocName = _locations.value.find { it.id == sourceLocationId }?.name ?: "Unknown"
            val amountStr = if (moveAmount % 1.0 == 0.0) moveAmount.toInt().toString() else moveAmount.toString()

            _state.value = AppState.Success(
                message = "Transferred!",
                stockMessage = "$amountStr units of ${product.name} transferred from $sourceLocName to $locationName",
                product = product,
                lastScannedBarcode = barcode,
                addedAmount = moveAmount
            )
        } catch (e: HttpException) {
            val errorBody = e.response()?.errorBody()?.string() ?: ""
            Log.e("BasilDebug", "Transfer HTTP Error ${e.code()}: $errorBody")

            if (e.code() == 400) {
                showError("Product not found in Grocy.")
            } else if (e.code() == 405) {
                val detail = if (currentProduct?.is_parent == 1) " (Parent Product)" else ""
                showError("Transfer not allowed$detail. Check settings.")
            } else {
                showError("Transfer failed: HTTP ${e.code()}", e)
            }
        } catch (e: Exception) {
            Log.e("BasilDebug", "Transfer failed", e)
            showError("Connection Error: Check your network.", e)
        }
    }

    private suspend fun identifyAndProcessBarcode(barcode: String, isRetry: Boolean = false) {
        _state.value = AppState.Loading("Identifying product...", showGrocy = true)
        if (!isRetry) delay(150)

        var isNewlyAdded = false
        var currentProduct: ProductDetails? = null
        var knownPrice: Double? = null
        var scanAmount = 1.0
        var barcodeId: Int? = null

        try {
            val response = api.getProductByBarcode(barcode)
            currentProduct = response.product
            knownPrice = response.last_price ?: response.product.default_price

            // Grocy usually includes the barcode row; only look it up separately if not
            val bDetails = if (response.barcode?.id == null || response.barcode.amount == null) fetchBarcodeDetails(barcode) else null
            scanAmount = response.barcode?.amount ?: bDetails?.amount ?: 1.0
            barcodeId = response.barcode?.id ?: bDetails?.id
        } catch (e: HttpException) {
            if (_currentMode.value == AppMode.INVENTORY || _currentMode.value == AppMode.CONSUME) {
                showError("Product not found in Grocy.")
                return
            }

            val lookup = unknownProducts?.unknownBarcodeLookup() ?: UnknownBarcodeLookup.GROCY
            if (lookup == UnknownBarcodeLookup.OFF) {
                showError("Barcode not in Grocy.\n(Looking up unknown barcodes is off in Settings.)")
                return
            }
            _state.value = AppState.Loading("Looking up externally...", showOff = true)
            var externalLookupError: String? = null
            try {
                lookUpUnknownBarcode(barcode, lookup)
            } catch (ex: Exception) {
                Log.w("BasilDebug", "External lookup failed: ${ex.message}")
                if (ex is java.io.IOException) {
                    externalLookupError = "Network error during external lookup."
                } else if (ex is HttpException) {
                    externalLookupError = "Barcode lookup failed (HTTP ${ex.code()})."
                }
            }

            try {
                val newResponse = api.getProductByBarcode(barcode)
                currentProduct = newResponse.product
                knownPrice = newResponse.last_price ?: newResponse.product.default_price
                val bDetails = fetchBarcodeDetails(barcode)
                scanAmount = newResponse.barcode?.amount ?: bDetails?.amount ?: 1.0
                barcodeId = newResponse.barcode?.id ?: bDetails?.id
                isNewlyAdded = true
            } catch (e: HttpException) {
                if (e.code() == 400) {
                    val detail = if (externalLookupError != null) "\n($externalLookupError)" else ""
                    showError("Barcode not recognized.$detail")
                } else {
                    showError("HTTP ${e.code()}: Unable to identify product.", e)
                }
                return
            } catch (e: Exception) {
                showError("Connection error: ${e.message}", e)
                return
            }
        } catch (e: Exception) {
            showError("Connection Error: Check your network.", e)
            return
        }

        currentProduct?.let { product ->
            if (isNewlyAdded) pictureForNewProduct(product)
            if (isNewlyAdded && geminiApiKey != null) {
                _state.value = AppState.Loading("Analyzing product...", showGemini = true)
                estimateNewProductDetails(product)

                // Re-read it so the group (and so the date rule) and shelf life apply
                val updated = try {
                    api.getProductById(product.id).product
                } catch (e: Exception) {
                    product
                }
                processFoundProduct(updated, knownPrice, scanAmount, barcodeId, barcode)
            } else {
                processFoundProduct(product, knownPrice, scanAmount, barcodeId, barcode)
            }
        }
    }

    /**
     * Has whoever Settings picked look up [barcode], which Grocy doesn't know: Grocy's
     * barcode lookup plugin or Basil's own sources, either of which creates the product
     * in Grocy when it finds it. Returns the lookup used; OFF does nothing.
     */
    private suspend fun lookUpUnknownBarcode(
        barcode: String,
        lookup: UnknownBarcodeLookup? = null,
    ): UnknownBarcodeLookup {
        val which = lookup ?: unknownProducts?.unknownBarcodeLookup() ?: UnknownBarcodeLookup.GROCY
        lookupImageUrl = null
        when (which) {
            UnknownBarcodeLookup.OFF -> Unit
            UnknownBarcodeLookup.GROCY -> try {
                api.externalBarcodeLookup(barcode, true)
            } catch (ex: Exception) {
                // Only the purchase scan reports why; it passes the lookup in and catches
                if (lookup != null) throw ex
                Log.w("BasilDebug", "External lookup failed: ${ex.message}")
            }
            UnknownBarcodeLookup.BASIL -> {
                val created = unknownProducts?.createProductFromBasilLookup(barcode)
                lookupImageUrl = created?.imageUrl
                Log.d("BasilDebug", "Basil lookup for $barcode created a product: ${created != null}")
            }
        }
        return which
    }

    /**
     * A scan just created [product]. Grocy's own lookup already stored any picture its
     * source had; Basil's lookup hands back a link, which the background queue fetches.
     * With no picture from anywhere, the Scan screen offers to take one.
     */
    private fun pictureForNewProduct(product: ProductDetails) {
        val sourcePicture = lookupImageUrl.also { lookupImageUrl = null }
        if (!product.picture_file_name.isNullOrBlank()) return
        if (sourcePicture != null && enrichment != null) {
            enrichment.enqueueProductPicture(product.id, imageUrl = sourcePicture)
            return
        }
        if (enrichment != null) _photoPrompt.value = PhotoPrompt(product.id, product.name)
    }

    /** The photo for [prompt] is saved at [photoPath]: the background queue sends it to Grocy. */
    fun onProductPhotoTaken(prompt: PhotoPrompt, photoPath: String) {
        _photoPrompt.value = null
        enrichment?.enqueueProductPicture(prompt.productId, photoPath = photoPath)
    }

    fun dismissPhotoPrompt() {
        _photoPrompt.value = null
    }

    private suspend fun fetchBarcodeDetails(barcode: String): BarcodeDetails? {
        return try {
            val details = api.getBarcodeDetails("barcode=$barcode")
            details.firstOrNull()
        } catch (e: Exception) {
            Log.e("BasilDebug", "Failed to fetch barcode details: ${e.message}")
            null
        }
    }

    // Returns null when the product has no parent or its siblings have no stock
    private suspend fun fetchParentStock(product: ProductDetails?, ownAmount: Double): ParentStock? {
        val parentId = product?.parent_product_id ?: return null
        return try {
            val parent = api.getProductById(parentId)
            val familyTotal = parent.stock_amount_aggregated ?: parent.stock_amount ?: 0.0
            val others = familyTotal - ownAmount
            if (others > 0.0) ParentStock(parent.product.name, others) else null
        } catch (e: Exception) {
            Log.e("BasilDebug", "Failed to fetch parent stock: ${e.message}")
            null
        }
    }

    // A product just created from this scan has no group yet, and the group
    // decides whether the user must enter a date. So its group, location and
    // shelf life are worked out now, while the user waits. Price and parent
    // still go to the background job.
    private suspend fun estimateNewProductDetails(product: ProductDetails) {
        val key = geminiApiKey ?: return
        try {
            val locations = _locations.value.ifEmpty { api.getLocations() }
            val groups = cachedGroups.ifEmpty { api.getProductGroups().also { cachedGroups = it } }
            val prompt = EnrichmentWorker.buildPrompt(
                productName = product.name,
                parent = false,
                placement = true,
                shelfLife = true,
                price = false,
                locationNames = locations.map { it.name },
                groupNames = groups.map { it.name },
                existingParents = emptyList()
            )
            val json = EnrichmentWorker.askGemini(key, geminiModelName, prompt)
            val locationId = locations.find { it.name.equals(json.optString("location"), ignoreCase = true) }?.id
            val groupId = groups.find { it.name.equals(json.optString("group"), ignoreCase = true) }?.id
            api.updateProduct(product.id, EnrichmentWorker.productDetailsUpdate(json, locationId, groupId))
        } catch (e: Exception) {
            Log.e("BasilDebug", "AI Enrichment Failed: ${e.message}")
        }
    }

    // Shelf life only, for an auto-printed label that needs a date right now
    private suspend fun estimateShelfLifeDays(product: ProductDetails): Int? {
        val key = geminiApiKey ?: return null
        return try {
            val prompt = EnrichmentWorker.buildPrompt(
                productName = product.name, parent = false, placement = false, shelfLife = true, price = false,
                locationNames = emptyList(), groupNames = emptyList(), existingParents = emptyList()
            )
            EnrichmentWorker.askGemini(key, geminiModelName, prompt).optInt("default_best_before_days", 0).takeIf { it > 0 }
        } catch (e: Exception) {
            Log.e("BasilDebug", "Shelf life estimate failed: ${e.message}")
            null
        }
    }

    private suspend fun isAutoPrint(barcodeId: Int?): Boolean {
        if (barcodeId == null) return false
        return try {
            (api.getBarcodeUserfields(barcodeId)["auto_print_label"]?.toString() ?: "0") == "1"
        } catch (_: Exception) {
            false
        }
    }

    // Hands what a Purchase-mode scan skipped to the same background job
    // shopping mode uses: the price, a date the purchase was booked without,
    // and the parent product.
    private fun queuePurchaseEnrichment(product: ProductDetails, price: Double?, expireDate: String?, stockId: String?, inFreezer: Boolean = false) {
        val scheduler = enrichment ?: return
        if (geminiApiKey == null) return
        val strategy = expirationStrategy(product)
        val needsPrice = price == null || price <= 0.0
        val needsBestBefore = expireDate == null && strategy.isNotEmpty() && strategy != "not_required"
        val needsParent = product.parent_product_id == null && (product.no_own_stock ?: 0) == 0
        if (needsPrice || needsBestBefore || needsParent) {
            scheduler.enqueue(EnrichmentRequest(product.id, isNewProduct = false, needsPrice, needsBestBefore, stockId, inFreezer))
        }
    }

    private fun expirationStrategy(product: ProductDetails): String =
        cachedGroups.find { it.id == product.product_group_id }?.userfields?.expiration_strategy ?: "ai_estimate"

    /**
     * A product's stock, batch by batch, with its label and open actions: what an
     * Inventory scan shows, and the Inventory tab's product sheet.
     */
    private suspend fun loadInventoryResult(product: ProductDetails, quiet: Boolean = false) {
        try {
            if (!quiet) _state.value = AppState.Loading("Checking inventory...", showGrocy = true)
            val rawEntries = api.getStockEntries(product.id)
            val canOpen = rawEntries.any { it.open == 0 }
            val canPrint = rawEntries.isNotEmpty()
            val groupedEntries = rawEntries
                .groupBy { if (it.best_before_date.isNullOrBlank()) "2999-12-31" else it.best_before_date }
                .map { mapEntry ->
                    StockEntry(
                        id = mapEntry.value.first().id,
                        amount = mapEntry.value.sumOf { it.amount },
                        best_before_date = mapEntry.key,
                        open = if (mapEntry.value.all { it.open == 1 }) 1 else 0,
                        location_id = mapEntry.value.first().location_id
                    )
                }
                .sortedBy { it.best_before_date }
            val parentStock = fetchParentStock(product, rawEntries.sumOf { it.amount })
            _state.value = AppState.InventoryResult(
                product, groupedEntries, canOpen = canOpen, canPrint = canPrint, parentStock = parentStock,
                labelEntries = rawEntries.sortedWith(labelEntryOrder)
            )
        } catch (e: Exception) {
            showError("Failed to fetch stock entries.", e)
        }
    }

    /** Reloads the open product sheet's batches in place, after its stock changed. */
    fun refreshProductStock(productId: Int) {
        val shown = _state.value as? AppState.InventoryResult ?: return
        if (shown.product.id != productId) return
        viewModelScope.launch {
            try {
                loadInventoryResult(api.getProductById(productId).product, quiet = true)
            } catch (e: Exception) {
                Log.w("ScannerViewModel", "Couldn't refresh product $productId", e)
            }
        }
    }

    /** The Inventory tab's product sheet, for a product picked from the list. */
    fun showProductStock(productId: Int) {
        viewModelScope.launch {
            _state.value = AppState.Loading("Checking inventory...", showGrocy = true)
            try {
                loadInventoryResult(api.getProductById(productId).product)
            } catch (e: Exception) {
                showError("Couldn't load this product from Grocy.", e)
            }
        }
    }

    /** The Inventory tab's scan-to-search: the product with this barcode, any of its barcodes. */
    fun showProductStockByBarcode(barcode: String) {
        viewModelScope.launch {
            _state.value = AppState.Loading("Looking up $barcode...", showGrocy = true)
            try {
                loadInventoryResult(api.getProductByBarcode(barcode).product)
            } catch (e: Exception) {
                val notFound = (e as? retrofit2.HttpException)?.code() in listOf(400, 404)
                showError(if (notFound) "Nothing in Grocy has barcode $barcode." else "Couldn't look up $barcode in Grocy.", e)
            }
        }
    }

    private suspend fun processFoundProduct(product: ProductDetails, knownPrice: Double? = null, amount: Double = 1.0, barcodeId: Int? = null, scannedBarcode: String? = null) {
        when (_currentMode.value) {
            AppMode.INVENTORY -> loadInventoryResult(product)
            AppMode.CONSUME -> confirmAction(product.id, amount, null, null)
            AppMode.PURCHASE -> {
                // Both lookups at once rather than one after the other
                val (doNotBuy, autoPrint) = coroutineScope {
                    val dnb = async { isDoNotBuy(product.id) }
                    val ap = async { isAutoPrint(barcodeId) }
                    dnb.await() to ap.await()
                }
                if (doNotBuy) {
                    _state.value = AppState.DoNotBuyWarning(
                        product = product,
                        estimatedPrice = knownPrice,
                        amount = amount,
                        autoPrint = autoPrint,
                        scannedBarcode = scannedBarcode
                    )
                    return
                }
                continuePurchaseProcessing(product, knownPrice, amount, autoPrint, scannedBarcode)
            }
            AppMode.BATCH_MOVE -> {
                // Handled directly in onBarcodeScanned/processBatchMove
            }
        }
    }

    fun proceedAfterDoNotBuyWarning(product: ProductDetails, estimatedPrice: Double?, amount: Double, autoPrint: Boolean, scannedBarcode: String?) {
        viewModelScope.launch {
            continuePurchaseProcessing(product, estimatedPrice, amount, autoPrint, scannedBarcode)
        }
    }

    // Only what has to be settled at scan time happens here: whether the user
    // must enter a date, and the date a label printed right now needs. The
    // price is never waited on; the background job fills it in afterwards.
    private suspend fun continuePurchaseProcessing(product: ProductDetails, knownPrice: Double? = null, amount: Double = 1.0, autoPrint: Boolean = false, scannedBarcode: String? = null) {
        val price = knownPrice?.takeIf { it > 0.0 }
        // Going into a freezer (Device location setting) uses the frozen shelf life
        val shelfLife = DeviceLocation.forPurchase(product, deviceLocation()).shelfLifeDays

        when (expirationStrategy(product)) {
            "user_entry" -> {
                _state.value = AppState.NeedsDate(product, price, amount, autoPrint, shelfLifeDays = shelfLife)
            }
            "ai_estimate" -> {
                var days: Int? = shelfLife.takeIf { it > 0 }
                if (days == null && autoPrint && geminiApiKey != null) {
                    // The label goes out now, so its date can't wait for the background job.
                    _state.value = AppState.Loading("Estimating shelf life...", showGemini = true)
                    days = estimateShelfLifeDays(product)
                }
                // No shelf life yet: book without a date and let the background job set it
                val date = days?.let { LocalDate.now().plusDays(it.toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE) }
                confirmAction(product.id, amount, date, price, autoPrint, scannedBarcode)
            }
            "not_required", "" -> {
                confirmAction(product.id, amount, null, price, autoPrint, scannedBarcode)
            }
        }
    }

    fun confirmAction(productId: Int, amount: Double, expireDate: String?, price: Double?, autoPrint: Boolean = false, scannedBarcode: String? = null) {
        if (isProcessingAction) return
        isProcessingAction = true

        viewModelScope.launch {
            _state.value = AppState.Loading(if (_currentMode.value == AppMode.PURCHASE) "Adding stock..." else "Consuming stock...", showGrocy = true)
            var lastStockUuid: String? = null
            var consumeTransactionId: String? = null
            var consumedFrom: String? = null
            // Purchases go to the device's purchase location when one is set
            val target = if (_currentMode.value == AppMode.PURCHASE) deviceLocation() else null

            try {
                if (_currentMode.value == AppMode.PURCHASE) {
                    val result = api.addStock(productId, AddStockRequest(amount, price, expireDate, target?.id))
                    lastStockUuid = result.firstOrNull()?.stock_id
                } else {
                    // Device location set: take it from there when there's enough there,
                    // otherwise let Grocy choose as usual (for the whole amount)
                    val deviceId = _deviceLocationId.value
                    val fromId = deviceId?.let { id ->
                        try {
                            DeviceLocation.forConsume(api.getStockEntries(productId), id, amount)
                        } catch (e: Exception) {
                            Log.e("BasilDebug", "Couldn't check stock at the device location: ${e.message}")
                            null
                        }
                    }
                    val result = api.consumeStock(productId, ConsumeStockRequest(amount, fromId))
                    // No id means no Undo button, rather than a button that can't work.
                    consumeTransactionId = result.firstNotNullOfOrNull { it.transaction_id }
                    if (deviceId != null) {
                        // Say where it actually came from, especially when it wasn't here
                        val usedId = fromId ?: result.firstNotNullOfOrNull { it.location_id }
                        consumedFrom = usedId?.let { id -> deviceLocationName(id) }
                    }
                }

                val updatedData = api.getProductById(productId)
                val remaining = updatedData.stock_amount ?: 0.0
                val stockStr = if (remaining % 1.0 == 0.0) remaining.toInt().toString() else remaining.toString()
                val parentStock = fetchParentStock(updatedData.product, remaining)

                val placement = DeviceLocation.forPurchase(updatedData.product, target)
                if (_currentMode.value == AppMode.PURCHASE) {
                    queuePurchaseEnrichment(updatedData.product, price, expireDate, lastStockUuid, placement.inFreezer)
                }

                _state.value = AppState.Success(
                    message = "Success!",
                    stockMessage = "${if (_currentMode.value == AppMode.PURCHASE) "New stock level" else "Remaining stock"}: $stockStr",
                    product = updatedData.product,
                    currentStock = remaining,
                    stockId = lastStockUuid,
                    addedAmount = if (_currentMode.value == AppMode.PURCHASE) amount else 1.0,
                    lastScannedBarcode = scannedBarcode,
                    lastPrice = price,
                    lastExpireDate = expireDate,
                    parentStock = parentStock,
                    transactionId = consumeTransactionId,
                    locationNote = target?.let { "Added to ${it.name}" } ?: consumedFrom?.let { "From $it" },
                    freezeWarning = placement.freezeWarning
                )

                if (autoPrint && _currentMode.value == AppMode.PURCHASE) {
                    performQuickAction(productId, "print", lastStockUuid, amount, announce = true)
                }

            } catch (e: HttpException) {
                if (_currentMode.value == AppMode.CONSUME && e.code() == 400) {
                    showError("No stock found to consume!")
                } else {
                    showError("HTTP ${e.code()}: Action failed", e)
                }
            } catch (e: Exception) {
                showError("Connection Error: Action failed", e)
            } finally {
                isProcessingAction = false
            }

        }
    }

    /**
     * Purchase mode: after scanning one, set how many identical items were
     * bought. Changes the amount on the stock entry just added rather than
     * adding entries, so the background price/date fix and label printing
     * still find a single entry.
     */
    fun setPurchaseQuantity(stockId: String, total: Double) {
        val success = _state.value as? AppState.Success ?: return
        // A scan since the prompt opened moved on to something else
        if (success.stockId != stockId || total <= 0.0 || total == success.addedAmount) return
        val product = success.product ?: return
        if (isProcessingAction) return
        isProcessingAction = true

        viewModelScope.launch {
            _state.value = AppState.Loading("Updating quantity...", showGrocy = true)
            try {
                val entry = api.getStockEntries(product.id).find { it.stock_id == stockId }
                if (entry == null) {
                    // Consumed or undone elsewhere in the meantime
                    showError("That stock entry is gone, so its quantity can't change.")
                    return@launch
                }
                val newAmount = entry.amount + (total - success.addedAmount)
                if (newAmount <= 0.0) {
                    showError("Some of this purchase is already used, so it can't go that low.")
                    return@launch
                }
                // Grocy's entry edit wants the entry's other fields restated, as StockEntryFixWorker does
                val update = mutableMapOf<String, Any>(
                    "amount" to newAmount,
                    "open" to (entry.open == 1)
                )
                entry.purchased_date?.let { update["purchased_date"] = it.take(10) }
                entry.best_before_date?.let { update["best_before_date"] = it }
                entry.price?.let { update["price"] = it }
                entry.location_id?.let { update["location_id"] = it }
                entry.shopping_location_id?.let { update["shopping_location_id"] = it }
                entry.note?.let { update["note"] = it }
                api.updateStockEntry(entry.id, update)

                val updatedData = api.getProductById(product.id)
                val remaining = updatedData.stock_amount ?: 0.0
                val stockStr = if (remaining % 1.0 == 0.0) remaining.toInt().toString() else remaining.toString()
                _state.value = success.copy(
                    stockMessage = "New stock level: $stockStr",
                    product = updatedData.product,
                    currentStock = remaining,
                    addedAmount = total,
                    parentStock = fetchParentStock(updatedData.product, remaining),
                    isPrinting = false
                )
            } catch (e: HttpException) {
                showError("HTTP ${e.code()}: Quantity change failed", e)
            } catch (e: Exception) {
                showError("Connection Error: Quantity change failed", e)
            } finally {
                isProcessingAction = false
            }
        }
    }

    fun undoConsume() {
        val success = _state.value as? AppState.Success ?: return
        val transactionId = success.transactionId ?: return
        val product = success.product ?: return
        if (isProcessingAction) return
        isProcessingAction = true

        viewModelScope.launch {
            _state.value = AppState.Loading("Undoing...", showGrocy = true)
            try {
                api.undoTransaction(transactionId)

                val updatedData = api.getProductById(product.id)
                val remaining = updatedData.stock_amount ?: 0.0
                val stockStr = if (remaining % 1.0 == 0.0) remaining.toInt().toString() else remaining.toString()

                _state.value = AppState.Success(
                    message = "Undone",
                    stockMessage = "Remaining stock: $stockStr",
                    product = updatedData.product,
                    currentStock = remaining,
                    parentStock = fetchParentStock(updatedData.product, remaining),
                    isUndone = true
                )
                playSound(ScanSound.UNDONE)
            } catch (e: HttpException) {
                val body = e.response()?.errorBody()?.string().orEmpty()
                showError(
                    if (e.code() == 400 && body.contains("undone", ignoreCase = true)) "Already undone"
                    else "HTTP ${e.code()}: Undo failed",
                    e
                )
            } catch (e: Exception) {
                showError("Connection Error: Undo failed", e)
            } finally {
                isProcessingAction = false
            }
        }
    }

    // Grocy prints a stock entry label by the row's numeric id, but a booking
    // only hands back the entry's stock_id UUID, so look the row up. Grocy
    // sends the row with the label, which is where the purchased and opened
    // dates come from.
    //
    // Opened entries come first: once something's opened, the label worth
    // printing is the one with its opened and discard dates. Opening part of
    // an entry splits it into rows sharing one stock_id, so that applies
    // there too. With no stock_id, it's the opened entry, else the sealed one
    // that goes off soonest.
    private suspend fun resolveLabelEntry(productId: Int, stockId: String?): StockEntry? {
        val entries = api.getStockEntries(productId).sortedWith(labelEntryOrder)
        if (stockId != null) {
            entries.firstOrNull { it.stock_id == stockId }?.let { return it }
        }
        return entries.firstOrNull()
    }

    // Opened first, then by due date
    private val labelEntryOrder = compareBy<StockEntry>(
        { if (it.open == 1) 0 else 1 },
        { it.best_before_date?.takeIf { d -> d.isNotBlank() } ?: "2999-12-31" }
    )

    // Inventory mode's print: one label for the stock entry the user picked,
    // or the product label (no dates) when entryId is null.
    fun printInventoryLabel(productId: Int, entryId: Int?) {
        viewModelScope.launch {
            (_state.value as? AppState.InventoryResult)?.let { _state.value = it.copy(isPrinting = true) }
            try {
                if (entryId != null) api.printStockLabel(entryId) else api.printLabel(productId)
            } catch (e: Exception) {
                showError("Connection Error: Print failed", e)
            }
        }
    }

    // Inventory mode's open: one of the stock entry the user picked (by its
    // stock_id), or whichever Grocy picks when stockId is null.
    fun openInventoryEntry(productId: Int, stockId: String?) {
        viewModelScope.launch {
            try {
                api.openStock(productId, OpenStockRequest(1, stock_entry_id = stockId))
                (_state.value as? AppState.InventoryResult)?.let { refreshInventoryAfterOpen(it, productId) }
            } catch (e: Exception) {
                showError("Connection Error: Open failed", e)
            }
        }
    }

    private suspend fun refreshInventoryAfterOpen(currentState: AppState.InventoryResult, productId: Int) {
        val rawEntries = api.getStockEntries(productId)
        val canOpen = rawEntries.any { it.open == 0 }
        val groupedEntries = rawEntries
            .groupBy { if (it.best_before_date.isNullOrBlank()) "2999-12-31" else it.best_before_date }
            .map { mapEntry ->
                StockEntry(
                    id = mapEntry.value.first().id,
                    amount = mapEntry.value.sumOf { it.amount },
                    best_before_date = mapEntry.key,
                    open = if (mapEntry.value.all { it.open == 1 }) 1 else 0,
                    location_id = mapEntry.value.first().location_id
                )
            }
            .sortedBy { it.best_before_date }
        _state.value = currentState.copy(
            entries = groupedEntries, isOpened = true, canOpen = canOpen,
            labelEntries = rawEntries.sortedWith(labelEntryOrder)
        )
    }

    // announce: play the "printed" sound as printing starts. Used for the
    // purchase auto-print, which happens without the user tapping anything.
    fun performQuickAction(productId: Int, action: String, stockId: String? = null, amount: Double = 1.0, announce: Boolean = false) {
        viewModelScope.launch {
            try {
                when(action) {
                    "shopping_list" -> {
                        val currentState = _state.value
                        if (currentState is AppState.Success) {
                            _state.value = currentState.copy(isAddingToList = true)
                        } else if (currentState is AppState.InventoryResult) {
                            _state.value = currentState.copy(isAddingToList = true)
                        }
                        api.addToShoppingList(AddToShoppingListRequest(product_id = productId, amount = 1))
                    }
                    "open" -> {
                        api.openStock(productId, OpenStockRequest(1))
                        val currentState = _state.value
                        if (currentState is AppState.Success) {
                            _state.value = currentState.copy(isOpened = true)
                        } else if (currentState is AppState.InventoryResult) {
                            refreshInventoryAfterOpen(currentState, productId)
                        }
                    }
                    "print" -> {
                        val successState = _state.value as? AppState.Success
                        if (successState != null) {
                            _state.value = successState.copy(isPrinting = true)
                        } else {
                            val inventoryState = _state.value as? AppState.InventoryResult
                            if (inventoryState != null) {
                                _state.value = inventoryState.copy(isPrinting = true)
                            }
                        }
                        // With the pulsing print button, not after the label
                        // requests return. A failed print still follows with
                        // the error sound.
                        if (announce) playSound(ScanSound.PRINTED)

                        // A stock entry label carries the dates; a product label doesn't.
                        val entry = try {
                            resolveLabelEntry(productId, stockId)
                        } catch (e: Exception) {
                            Log.w("BasilDebug", "Couldn't look up the stock entry to print: ${e.message}")
                            null
                        }
                        val entryId = entry?.id
                        // One per unit bought, but an opened item gets just its own label
                        val printCount = when {
                            entry?.open == 1 -> 1
                            amount > 0 -> Math.ceil(amount).toInt()
                            else -> 1
                        }

                        repeat(printCount) {
                            try {
                                if (entryId != null) {
                                    api.printStockLabel(entryId)
                                } else {
                                    api.printLabel(productId)
                                }
                            } catch (e: Exception) {
                                Log.w("BasilDebug", "Specific label print failed, falling back to product label: ${e.message}")
                                api.printLabel(productId)
                            }
                            delay(100) // Small delay between repeat prints
                        }
                    }
                    "do_not_buy" -> {
                        // do_not_buy is a checkbox userfield (created in MainActivity), not a product column
                        api.updateProductUserfields(productId, mapOf("do_not_buy" to "1"))
                        val successState = _state.value as? AppState.Success
                        if (successState != null) {
                            _state.value = successState.copy(isDoNotBuySet = true)
                        }
                    }
                }
            } catch (e: Exception) {
                showError("Connection Error: Quick action failed", e)
            }
        }
    }

    fun startLinkingChild(product: ProductDetails, parentBarcode: String) {
        _state.value = AppState.LinkingChild(product, parentBarcode)
    }

    fun confirmChildLink(productId: Int, parentBarcode: String, childBarcode: String, quantity: Double) {
        val currentSuccess = _state.value as? AppState.Success
        val previousAddedAmount = currentSuccess?.addedAmount ?: 1.0
        val previousPrice = currentSuccess?.lastPrice
        val previousExpire = currentSuccess?.lastExpireDate

        viewModelScope.launch {
            _state.value = AppState.Loading("Linking barcodes...")
            try {
                // 1. Link child barcode
                val childDetails = fetchBarcodeDetails(childBarcode)
                if (childDetails == null) {
                    api.addBarcode(BarcodeDetails(barcode = childBarcode, product_id = productId, amount = 1.0))
                } else if (childDetails.product_id != productId) {
                    api.updateBarcode(childDetails.id!!, mapOf("product_id" to productId, "amount" to 1.0, "barcode" to childBarcode))
                }
                
                // 2. Update parent barcode
                val parentDetails = fetchBarcodeDetails(parentBarcode)
                if (parentDetails != null && parentDetails.id != null) {
                    api.updateBarcode(parentDetails.id, mapOf("amount" to quantity, "barcode" to parentBarcode, "product_id" to productId))
                }

                // 3. Stock Correction: Add the remaining items (Total - What we already added)
                val extraToAdd = quantity - previousAddedAmount
                if (extraToAdd > 0) {
                    api.addStock(productId, AddStockRequest(extraToAdd, previousPrice, previousExpire, deviceLocation()?.id))
                }

                // 4. Final Success State
                val updatedData = api.getProductById(productId)
                val remaining = updatedData.stock_amount ?: 0.0
                val stockStr = if (remaining % 1.0 == 0.0) remaining.toInt().toString() else remaining.toString()

                _state.value = AppState.Success(
                    message = "Linking Successful!",
                    stockMessage = "Updated stock: $stockStr",
                    product = updatedData.product,
                    currentStock = remaining,
                    addedAmount = quantity,
                    lastScannedBarcode = parentBarcode
                )

            } catch (e: Exception) {
                Log.e("BasilDebug", "Linking failed", e)
                showError("Connection Error: Linking failed", e)
            }
        }
    }

    fun resetState() {
        val currentLocName = batchMoveLocationName
        if (_currentMode.value == AppMode.BATCH_MOVE && currentLocName != null) {
            _state.value = AppState.BatchMoveActive(currentLocName)
        } else {
            _state.value = AppState.Idle
        }
    }
}
