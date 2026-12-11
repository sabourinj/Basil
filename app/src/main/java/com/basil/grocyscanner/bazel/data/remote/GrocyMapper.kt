package com.basil.grocyscanner.bazel.data.remote

import com.basil.grocyscanner.bazel.data.local.BazelSettings
import com.basil.grocyscanner.bazel.domain.model.InventoryCategoryOption
import com.basil.grocyscanner.bazel.domain.model.InventoryItem
import com.basil.grocyscanner.bazel.domain.model.InventoryLocationOption
import com.basil.grocyscanner.bazel.domain.model.ItemCategorizer
import com.basil.grocyscanner.bazel.domain.model.ItemCategory
import com.basil.grocyscanner.bazel.domain.model.LocationZone
import com.basil.grocyscanner.bazel.domain.model.ShoppingListItem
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
    private val BRAND_LINE_REGEX = Regex("^Brand:\\s*(.+)$", RegexOption.IGNORE_CASE)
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

    fun buildProductPictureUrl(baseServerUrl: String, pictureFileName: String?): String? {
        val cleanFileName = pictureFileName?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val validated = GrocyUrlValidator.validateAndNormalize(baseServerUrl)
        val normalizedBase = (validated as? GrocyUrlValidator.ValidationResult.Valid)?.normalizedBaseUrl
            ?: return null
        val parsedBase = normalizedBase.toHttpUrlOrNull() ?: return null
        val encodedFileName = encodeBase64Utf8(cleanFileName)
        return parsedBase.newBuilder()
            .addPathSegments("api/files/productpictures")
            .addPathSegment(encodedFileName)
            .addQueryParameter("force_serve_as", "picture")
            .addQueryParameter("best_fit_width", "256")
            .build()
            .toString()
    }

    fun inferZoneFromLocationName(locationName: String?): LocationZone? {
        val lower = locationName?.lowercase()?.trim().orEmpty()
        if (lower.isBlank()) return null
        return when {
            listOf("workshop", "garage", "bench", "shed", "battery", "batteries", "tool")
                .any { lower.contains(it) } -> LocationZone.WORKSHOP_BATTERIES

            listOf("house", "home", "kitchen", "pantry", "fridge", "refrigerator", "freezer", "cupboard", "larder")
                .any { lower.contains(it) } -> LocationZone.HOUSE_GROCERIES

            else -> null
        }
    }

    fun toLocationOptions(locations: List<GrocyLocationDto>): List<InventoryLocationOption> {
        return locations
            .sortedBy { it.name.lowercase() }
            .map { loc ->
                InventoryLocationOption(
                    id = loc.id.toString(),
                    name = loc.name.ifBlank { "Location #${loc.id}" },
                    description = loc.description.orEmpty(),
                    zoneHint = inferZoneFromLocationName(loc.name) ?: LocationZone.HOUSE_GROCERIES,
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

        // 2. Match significant category keywords (e.g., "Dairy", "Frozen", "Snacks", "Beverages", "Batteries")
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

    fun encodeBrandAndNotes(brand: String, notes: String): String? {
        val cleanBrand = brand.trim()
        val cleanNotes = notes.trim()
        return when {
            cleanBrand.isNotBlank() && cleanNotes.isNotBlank() -> "Brand: $cleanBrand\n$cleanNotes"
            cleanBrand.isNotBlank() -> "Brand: $cleanBrand"
            cleanNotes.isNotBlank() -> cleanNotes
            else -> null
        }
    }

    fun decodeBrandAndNotes(rawDescription: String?): Pair<String, String> {
        if (rawDescription.isNullOrBlank()) return "" to ""
        val plain = rawDescription
            .replace("<br>", "\n", ignoreCase = true)
            .replace("<br/>", "\n", ignoreCase = true)
            .replace("<br />", "\n", ignoreCase = true)
            .replace("</p>", "\n", ignoreCase = true)
            .replace(HTML_TAG_REGEX, "")
            .trim()
        if (plain.isBlank()) return "" to ""

        val lines = plain.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val firstMatch = lines.firstOrNull()?.let { BRAND_LINE_REGEX.matchEntire(it) }
        return if (firstMatch != null) {
            val brand = firstMatch.groupValues[1].trim()
            val remainingNotes = lines.drop(1).joinToString("\n")
            brand to remainingNotes
        } else {
            "" to plain
        }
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
        settings: BazelSettings,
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

        val earliestExpiryByProductLocation: Map<Pair<Int, Int>, String> = locationStockEntries
            .filter { it.productId > 0 && (it.amount ?: 0.0) > 0.0 && (it.locationId ?: 0) > 0 }
            .groupBy { it.productId to it.locationId!! }
            .mapNotNull { (key, locEntries) ->
                val earliest = com.basil.grocyscanner.bazel.domain.model.ExpirationHelper.earliestValidDate(
                    locEntries.map { it.bestBeforeDate },
                )
                earliest?.let { key to it }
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
            val summaryBestBefore = com.basil.grocyscanner.bazel.domain.model.ExpirationHelper.normalizeIsoDate(
                stockEntry?.bestBeforeDate,
            )
            val isDoNotBuy = parseBooleanUserfield(product.userfields, USERFIELD_DO_NOT_BUY)
            val group = product.productGroupId?.let { groupsById[it] }
            val unitObj = product.quIdStock?.let { unitsById[it] }
            val barcodes = barcodesByProductId[product.id].orEmpty()
            val primaryBarcode = barcodes.firstOrNull()?.barcode?.takeIf { it.isNotBlank() }
            val (brand, notes) = decodeBrandAndNotes(product.description)

            val autoCat = ItemCategorizer.categorize(
                name = product.name,
                brand = brand,
                rawCategories = group?.name.orEmpty(),
                notes = notes,
                defaultGroceryThreshold = settings.defaultGroceryThreshold,
                defaultBatteryThreshold = settings.defaultBatteryThreshold,
            )

            val threshold = (product.minStockAmount ?: 0.0).roundToInt().coerceAtLeast(0)
            val pictureUrl = buildProductPictureUrl(settings.grocyServerUrl, product.pictureFileName)
            val perLocationStock = locationAmountsByProductId[product.id].orEmpty().filterValues { it > 0.0 }

            fun buildItem(
                itemId: String,
                locId: Int?,
                rawAmount: Double,
                bestBefore: String?,
            ): InventoryItem {
                val location = locId?.let { locationsById[it] }
                val resolvedZone = inferZoneFromLocationName(location?.name) ?: autoCat.zone
                val resolvedCategory = resolveCategory(
                    resolvedZone = resolvedZone,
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
                    brand = brand,
                    zone = resolvedZone,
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
                    bestBeforeDate = if (amount > 0) bestBefore else null,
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
                    val locExpiry = earliestExpiryByProductLocation[product.id to locId] ?: summaryBestBefore
                    buildItem(
                        itemId = itemId,
                        locId = locId,
                        rawAmount = locAmount,
                        bestBefore = locExpiry,
                    )
                }
            } else {
                listOf(
                    buildItem(
                        itemId = product.id.toString(),
                        locId = product.locationId,
                        rawAmount = summaryRawAmount,
                        bestBefore = summaryBestBefore,
                    ),
                )
            }
        }.sortedWith(compareByDescending<InventoryItem> { it.isLowStock }.thenBy { it.name.lowercase() })
    }

    private fun resolveCategory(
        resolvedZone: LocationZone,
        groupName: String?,
        autoCategory: ItemCategory,
    ): ItemCategory {
        val exactGroupMatch = groupName?.trim()?.takeIf { it.isNotBlank() }?.let { raw ->
            ItemCategory.entries.firstOrNull {
                it.zone == resolvedZone && it.displayName.equals(raw, ignoreCase = true)
            }
        }
        if (exactGroupMatch != null) return exactGroupMatch

        if (autoCategory.zone == resolvedZone) return autoCategory

        return if (resolvedZone == LocationZone.WORKSHOP_BATTERIES) {
            ItemCategory.OTHER_BATTERY
        } else {
            ItemCategory.OTHER_GROCERY
        }
    }

    fun toShoppingListItems(
        entries: List<GrocyShoppingListItemDto>,
        shoppingLists: List<GrocyShoppingListDto>,
        products: List<GrocyProductDto>,
        stockEntries: List<GrocyStockEntryDto>,
        locations: List<GrocyLocationDto>,
        quantityUnits: List<GrocyQuantityUnitDto>,
        settings: BazelSettings,
    ): List<ShoppingListItem> {
        val productsById = products.associateBy { it.id }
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
}
