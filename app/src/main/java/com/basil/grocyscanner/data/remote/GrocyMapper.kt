package com.basil.grocyscanner.data.remote

import com.basil.grocyscanner.domain.model.ShoppingListNote
import com.basil.grocyscanner.data.local.BasilSettings
import com.basil.grocyscanner.domain.model.ExpirationHelper
import com.basil.grocyscanner.domain.model.InventoryCategoryOption
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.InventoryLocationOption
import com.basil.grocyscanner.domain.model.ItemCategorizer
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.ShoppingListItem
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlin.math.roundToInt

data class GrocySnapshot(
    val items: List<InventoryItem>,
    val locations: List<GrocyLocationDto>,
    val locationOptions: List<InventoryLocationOption>,
    val categoryOptions: List<InventoryCategoryOption>,
    val shoppingListItems: List<ShoppingListItem>,
    val productsById: Map<Int, GrocyProductDto>,
    val barcodesByProductId: Map<Int, List<GrocyProductBarcodeDto>>,
    val productGroups: List<GrocyProductGroupDto>,
    val quantityUnits: List<GrocyQuantityUnitDto>,
    val shoppingListNotes: List<ShoppingListNote> = emptyList(),
)

data class GrocyConnectionTestResult(
    val normalizedUrl: String,
    val grocyVersion: String,
    val productCount: Int,
    val locations: List<GrocyLocationDto>,
    val isCleartextHttp: Boolean,
)

object GrocyMapper {

    private val HTML_TAG_REGEX = Regex("<[^>]+>")
    private const val BASE64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    fun encodeBase64Utf8(value: String): String {
        val bytes = value.toByteArray(Charsets.UTF_8)
        if (bytes.isEmpty()) return ""
        val out = StringBuilder(((bytes.size + 2) / 3) * 4)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val hasB1 = i + 1 < bytes.size
            val hasB2 = i + 2 < bytes.size
            val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0

            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out.append(BASE64_ALPHABET[(triple ushr 18) and 0x3F])
            out.append(BASE64_ALPHABET[(triple ushr 12) and 0x3F])
            out.append(if (hasB1) BASE64_ALPHABET[(triple ushr 6) and 0x3F] else '=')
            out.append(if (hasB2) BASE64_ALPHABET[triple and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }

    fun buildProductPictureUrl(baseServerUrl: String, pictureFileName: String?): String? =
        buildPictureUrl(baseServerUrl, "productpictures", pictureFileName)

    fun buildRecipePictureUrl(baseServerUrl: String, pictureFileName: String?): String? =
        buildPictureUrl(baseServerUrl, "recipepictures", pictureFileName)

    /**
     * A picture in an image userfield. Grocy stores the value as the base64 file name, an
     * underscore and the base64 original name, and serves it by that whole value.
     */
    fun buildUserfilePictureUrl(baseServerUrl: String, userfieldValue: String?): String? {
        val value = userfieldValue?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val validated = GrocyUrlValidator.validateAndNormalize(baseServerUrl)
        val normalizedBase = (validated as? GrocyUrlValidator.ValidationResult.Valid)?.normalizedBaseUrl
            ?: return null
        val parsedBase = normalizedBase.toHttpUrlOrNull() ?: return null
        return parsedBase.newBuilder()
            .addPathSegments("api/files/userfiles")
            .addPathSegment(value)
            .addQueryParameter("force_serve_as", "picture")
            .addQueryParameter("best_fit_width", "256")
            .build()
            .toString()
    }

    private fun buildPictureUrl(baseServerUrl: String, group: String, pictureFileName: String?): String? {
        val cleanFileName = pictureFileName?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val validated = GrocyUrlValidator.validateAndNormalize(baseServerUrl)
        val normalizedBase = (validated as? GrocyUrlValidator.ValidationResult.Valid)?.normalizedBaseUrl
            ?: return null
        val parsedBase = normalizedBase.toHttpUrlOrNull() ?: return null
        val encodedFileName = encodeBase64Utf8(cleanFileName)
        return parsedBase.newBuilder()
            .addPathSegments("api/files/$group")
            .addPathSegment(encodedFileName)
            .addQueryParameter("force_serve_as", "picture")
            .addQueryParameter("best_fit_width", "256")
            .build()
            .toString()
    }

    fun toLocationOptions(locations: List<GrocyLocationDto>): List<InventoryLocationOption> {
        return locations
            .sortedBy { it.name.lowercase() }
            .map { loc ->
                InventoryLocationOption(
                    id = loc.id.toString(),
                    name = loc.name.ifBlank { "Location #${loc.id}" },
                    description = loc.description.orEmpty(),
                )
            }
    }

    fun toCategoryOptions(productGroups: List<GrocyProductGroupDto>): List<InventoryCategoryOption> {
        return productGroups
            .filter { it.id > 0 }
            .sortedBy { it.name.lowercase() }
            .map { group ->
                InventoryCategoryOption(
                    id = group.id.toString(),
                    name = group.name.ifBlank { "Group #${group.id}" },
                )
            }
    }

    fun suggestProductGroup(
        groups: List<GrocyProductGroupDto>,
        category: ItemCategory,
        itemName: String,
    ): GrocyProductGroupDto? {
        if (groups.isEmpty()) return null
        // 1. Exact case-insensitive match on category display name
        groups.firstOrNull { it.name.equals(category.displayName, ignoreCase = true) }?.let { return it }

        // 2. Match significant category keywords (e.g., "Dairy", "Frozen", "Snacks", "Beverages")
        val catTokens = category.displayName
            .lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in setOf("and", "other", "dry", "goods", "fresh") }

        for (token in catTokens) {
            val match = groups.firstOrNull { group ->
                group.name.lowercase().contains(token)
            }
            if (match != null) return match
        }

        // 3. Match product name tokens against existing Grocy group names
        val nameLower = itemName.lowercase()
        return groups.firstOrNull { group ->
            val groupName = group.name.trim().lowercase()
            groupName.length >= 3 && nameLower.contains(groupName)
        }
    }

    /** Notes as Grocy stores them: the product description, or nothing when blank. */
    fun descriptionFromNotes(notes: String): String? = notes.trim().ifBlank { null }

    /** The product description as plain text, for the Notes field. */
    fun notesFromDescription(rawDescription: String?): String {
        if (rawDescription.isNullOrBlank()) return ""
        return rawDescription
            .replace("<br>", "\n", ignoreCase = true)
            .replace("<br/>", "\n", ignoreCase = true)
            .replace("<br />", "\n", ignoreCase = true)
            .replace("</p>", "\n", ignoreCase = true)
            .replace(HTML_TAG_REGEX, "")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    private fun toStockQuantity(rawAmount: Double): Int {
        if (rawAmount <= 0.0) return 0
        return rawAmount.roundToInt().coerceAtLeast(1)
    }

    fun parseBooleanUserfield(userfields: Map<String, Any?>?, fieldName: String): Boolean {
        if (userfields.isNullOrEmpty()) return false
        val value = userfields.entries
            .firstOrNull { it.key.equals(fieldName, ignoreCase = true) }
            ?.value
            ?: return false
        return when (value) {
            is Boolean -> value
            is Number -> value.toDouble() != 0.0
            is String -> value.trim().lowercase() in setOf("1", "true", "yes", "on")
            else -> false
        }
    }

    fun toDomainItems(
        products: List<GrocyProductDto>,
        stockEntries: List<GrocyStockEntryDto>,
        locations: List<GrocyLocationDto>,
        productGroups: List<GrocyProductGroupDto>,
        quantityUnits: List<GrocyQuantityUnitDto>,
        productBarcodes: List<GrocyProductBarcodeDto>,
        settings: BasilSettings,
        locationStockEntries: List<GrocyLocationStockEntryDto> = emptyList(),
    ): List<InventoryItem> {
        val stockByProductId = stockEntries.associateBy { it.productId }
        val locationsById = locations.associateBy { it.id }
        val groupsById = productGroups.associateBy { it.id }
        val unitsById = quantityUnits.associateBy { it.id }
        val barcodesByProductId = productBarcodes.groupBy { it.productId }

        val locationAmountsByProductId: Map<Int, Map<Int, Double>> = locationStockEntries
            .filter { it.productId > 0 && (it.amount ?: 0.0) > 0.0 && (it.locationId ?: 0) > 0 }
            .groupBy { it.productId }
            .mapValues { (_, entries) ->
                entries.groupBy { it.locationId!! }
                    .mapValues { (_, locEntries) -> locEntries.sumOf { it.amount ?: 0.0 } }
            }

        // Opened stock per product and location
        val openedByProductLocation: Map<Pair<Int, Int>, Double> = locationStockEntries
            .filter { it.productId > 0 && (it.amount ?: 0.0) > 0.0 && (it.locationId ?: 0) > 0 && it.open == 1 }
            .groupBy { it.productId to it.locationId!! }
            .mapValues { (_, entries) -> entries.sumOf { it.amount ?: 0.0 } }

        // The stock entry due soonest per product and location; its purchase date goes with it
        val soonestDueEntryByProductLocation: Map<Pair<Int, Int>, Pair<String, GrocyLocationStockEntryDto>> =
            locationStockEntries
                .filter { it.productId > 0 && (it.amount ?: 0.0) > 0.0 && (it.locationId ?: 0) > 0 }
                .groupBy { it.productId to it.locationId!! }
                .mapNotNull { (key, locEntries) ->
                    locEntries
                        .mapNotNull { entry -> ExpirationHelper.normalizeIsoDate(entry.bestBeforeDate)?.let { it to entry } }
                        .minByOrNull { it.first }
                        ?.let { key to it }
                }
                .toMap()

        return products
            .filterNot { product -> parseBooleanUserfield(product.userfields, USERFIELD_PARENT_PRODUCT) }
            .flatMap { product ->
            val stockEntry = stockByProductId[product.id]
            val summaryRawAmount = when {
                (stockEntry?.amount ?: 0.0) > 0.0 -> stockEntry?.amount ?: 0.0
                (stockEntry?.amountAggregated ?: 0.0) > 0.0 -> stockEntry?.amountAggregated ?: 0.0
                else -> 0.0
            }
            val summaryBestBefore = ExpirationHelper.normalizeIsoDate(
                stockEntry?.bestBeforeDate,
            )
            val isDoNotBuy = parseBooleanUserfield(product.userfields, USERFIELD_DO_NOT_BUY)
            val group = product.productGroupId?.let { groupsById[it] }
            val unitObj = product.quIdStock?.let { unitsById[it] }
            val barcodes = barcodesByProductId[product.id].orEmpty()
            val primaryBarcode = barcodes.firstOrNull()?.barcode?.takeIf { it.isNotBlank() }
            val notes = notesFromDescription(product.description)

            val autoCat = ItemCategorizer.categorize(
                name = product.name,
                rawCategories = group?.name.orEmpty(),
                notes = notes,
            )

            val threshold = (product.minStockAmount ?: 0.0).roundToInt().coerceAtLeast(0)
            val pictureUrl = buildProductPictureUrl(settings.grocyServerUrl, product.pictureFileName)
            val perLocationStock = locationAmountsByProductId[product.id].orEmpty().filterValues { it > 0.0 }
            val productTotal = toStockQuantity(
                if (perLocationStock.isNotEmpty()) perLocationStock.values.sum() else summaryRawAmount,
            )

            fun buildItem(
                itemId: String,
                locId: Int?,
                rawAmount: Double,
                bestBefore: String?,
                purchased: String?,
                openedAmount: Double = 0.0,
            ): InventoryItem {
                val location = locId?.let { locationsById[it] }
                val resolvedCategory = resolveCategory(
                    groupName = group?.name,
                    autoCategory = autoCat.category,
                )
                val amount = toStockQuantity(rawAmount)
                val unitName = when {
                    amount == 1 && !unitObj?.name.isNullOrBlank() -> unitObj.name
                    !unitObj?.namePlural.isNullOrBlank() -> unitObj.namePlural
                    !unitObj?.name.isNullOrBlank() -> unitObj.name
                    else -> resolvedCategory.defaultUnit
                }
                val reason = when {
                    group != null && group.name.isNotBlank() -> "Grocy group: ${group.name}"
                    location != null && location.name.isNotBlank() -> "Grocy location: ${location.name}"
                    else -> autoCat.reason
                }
                return InventoryItem(
                    id = itemId,
                    barcode = primaryBarcode,
                    name = product.name.ifBlank { "Grocy Item #${product.id}" },
                    category = resolvedCategory,
                    quantity = amount,
                    unit = unitName,
                    lowStockThreshold = threshold,
                    locationId = locId?.toString(),
                    locationName = location?.name?.takeIf { it.isNotBlank() },
                    productGroupId = group?.id?.takeIf { it > 0 }?.toString(),
                    productGroupName = group?.name?.takeIf { it.isNotBlank() },
                    imageUrl = pictureUrl,
                    notes = notes,
                    autoCategorizedReason = reason,
                    doNotBuy = isDoNotBuy,
                    leftover = parseBooleanUserfield(product.userfields, USERFIELD_PRODUCT_LEFTOVER),
                    bestBeforeDate = if (amount > 0) bestBefore else null,
                    purchasedDate = if (amount > 0) ExpirationHelper.normalizeIsoDate(purchased) else null,
                    openedQuantity = toStockQuantity(openedAmount).coerceAtMost(amount),
                    productQuantity = productTotal,
                    unitSingular = unitObj?.name?.takeIf { it.isNotBlank() } ?: resolvedCategory.defaultUnit,
                    unitPlural = unitObj?.namePlural?.takeIf { it.isNotBlank() }
                        ?: unitObj?.name?.takeIf { it.isNotBlank() }
                        ?: resolvedCategory.defaultUnit,
                )
            }

            if (perLocationStock.isNotEmpty()) {
                val primaryLocId = product.locationId?.takeIf { perLocationStock.containsKey(it) }
                    ?: perLocationStock.keys.first()
                perLocationStock.entries.map { (locId, locAmount) ->
                    val itemId = if (perLocationStock.size == 1 || locId == primaryLocId) {
                        product.id.toString()
                    } else {
                        "${product.id}@$locId"
                    }
                    val soonest = soonestDueEntryByProductLocation[product.id to locId]
                    buildItem(
                        itemId = itemId,
                        locId = locId,
                        rawAmount = locAmount,
                        bestBefore = soonest?.first ?: summaryBestBefore,
                        // /api/stock has no purchase date, so only a per-location entry supplies one
                        purchased = soonest?.second?.purchasedDate,
                        openedAmount = openedByProductLocation[product.id to locId] ?: 0.0,
                    )
                }
            } else {
                listOf(
                    buildItem(
                        itemId = product.id.toString(),
                        locId = product.locationId,
                        rawAmount = summaryRawAmount,
                        bestBefore = summaryBestBefore,
                        purchased = null,
                    ),
                )
            }
        }.sortedWith(compareByDescending<InventoryItem> { it.isLowStock }.thenBy { it.name.lowercase() })
    }

    private fun resolveCategory(
        groupName: String?,
        autoCategory: ItemCategory,
    ): ItemCategory {
        val raw = groupName?.trim()?.takeIf { it.isNotBlank() } ?: return autoCategory
        return ItemCategory.entries.firstOrNull { it.displayName.equals(raw, ignoreCase = true) }
            ?: autoCategory
    }

    /** Every shopping list's Notes, empty ones too (so they can be written), by list id. */
    fun toShoppingListNotes(lists: List<GrocyShoppingListDto>): List<ShoppingListNote> =
        lists.sortedBy { it.id }.map { list ->
            ShoppingListNote(list.id, list.name, list.description?.trim().orEmpty())
        }

    fun toShoppingListItems(
        entries: List<GrocyShoppingListItemDto>,
        shoppingLists: List<GrocyShoppingListDto>,
        products: List<GrocyProductDto>,
        stockEntries: List<GrocyStockEntryDto>,
        locations: List<GrocyLocationDto>,
        quantityUnits: List<GrocyQuantityUnitDto>,
        settings: BasilSettings,
        productGroups: List<GrocyProductGroupDto> = emptyList(),
    ): List<ShoppingListItem> {
        val productsById = products.associateBy { it.id }
        val groupsById = productGroups.associateBy { it.id }
        val stockByProductId = stockEntries.associateBy { it.productId }
        val locationsById = locations.associateBy { it.id }
        val unitsById = quantityUnits.associateBy { it.id }
        val listsById = shoppingLists.associateBy { it.id }
        val showListName = shoppingLists.size > 1

        return entries
            .filter { it.id > 0 }
            .map { entry ->
                val product = entry.productId?.takeIf { it > 0 }?.let { productsById[it] }
                val amount = (entry.amount ?: 1.0).coerceAtLeast(0.0)
                val unitId = entry.quId?.takeIf { it > 0 }
                    ?: product?.quIdPurchase?.takeIf { it > 0 }
                    ?: product?.quIdStock?.takeIf { it > 0 }
                val unitObj = unitId?.let { unitsById[it] }
                val unitLabel = when {
                    unitObj == null -> ""
                    kotlin.math.abs(amount - 1.0) < 0.001 && unitObj.name.isNotBlank() -> unitObj.name
                    !unitObj.namePlural.isNullOrBlank() -> unitObj.namePlural
                    unitObj.name.isNotBlank() -> unitObj.name
                    else -> ""
                }
                val listId = entry.shoppingListId?.takeIf { it > 0 } ?: 1
                val listName = if (showListName) {
                    listsById[listId]?.name?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
                val stockEntry = product?.let { stockByProductId[it.id] }
                val rawStock = when {
                    (stockEntry?.amount ?: 0.0) > 0.0 -> stockEntry?.amount ?: 0.0
                    (stockEntry?.amountAggregated ?: 0.0) > 0.0 -> stockEntry?.amountAggregated ?: 0.0
                    else -> 0.0
                }
                val currentStock = if (product != null) {
                    if (rawStock > 0.0) toStockQuantity(rawStock) else 0
                } else {
                    null
                }
                val locationName = product?.locationId?.let { locationsById[it]?.name }?.takeIf { it.isNotBlank() }
                val pictureUrl = product?.let {
                    buildProductPictureUrl(settings.grocyServerUrl, it.pictureFileName)
                }

                ShoppingListItem(
                    id = entry.id,
                    productId = product?.id ?: entry.productId?.takeIf { it > 0 },
                    productName = product?.name?.takeIf { it.isNotBlank() },
                    note = entry.note?.trim().orEmpty(),
                    amount = amount,
                    unit = unitLabel,
                    shoppingListId = listId,
                    shoppingListName = listName,
                    isDone = (entry.done ?: 0) != 0,
                    imageUrl = pictureUrl,
                    currentStock = currentStock,
                    locationName = locationName,
                    doNotBuy = parseBooleanUserfield(product?.userfields, USERFIELD_DO_NOT_BUY),
                    productGroupName = product?.productGroupId?.let { groupsById[it]?.name }?.takeIf { it.isNotBlank() },
                )
            }
            .sortedWith(
                compareBy<ShoppingListItem> { it.isDone }
                    .thenBy { it.shoppingListId }
                    .thenBy { it.displayTitle.lowercase() },
            )
    }

    const val USERFIELD_DO_NOT_BUY = "do_not_buy"
    const val USERFIELD_PARENT_PRODUCT = "parent_product"

    // On meal plan entries: a meal idea's instructions, and the picture Gemini drew of it
    // A product made for leftovers: deleted once it's all eaten
    const val USERFIELD_PRODUCT_LEFTOVER = "leftover"
    const val USERFIELD_MEAL_INSTRUCTIONS = "instructions"
    const val USERFIELD_MEAL_PICTURE = "picture"
    const val USERFIELD_MEAL_AI_GENERATED = "ai_generated"
}
