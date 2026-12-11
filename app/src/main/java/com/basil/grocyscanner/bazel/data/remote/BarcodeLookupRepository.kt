package com.basil.grocyscanner.bazel.data.remote

import com.basil.grocyscanner.bazel.domain.model.ItemCategorizer
import com.basil.grocyscanner.bazel.domain.model.LookupSource
import com.basil.grocyscanner.bazel.domain.model.NewItemDraft
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class BarcodeLookupRepository {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "BazelInventoryAndroid/1.0")
                .build()
            chain.proceed(request)
        }
        .build()

    private val openFoodFactsApi: OpenFactsApi = Retrofit.Builder()
        .baseUrl("https://world.openfoodfacts.org/")
        .client(httpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(OpenFactsApi::class.java)

    private val openProductsFactsApi: OpenFactsApi = Retrofit.Builder()
        .baseUrl("https://world.openproductsfacts.org/")
        .client(httpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(OpenFactsApi::class.java)

    private val upcItemDbApi: UpcItemDbApi = Retrofit.Builder()
        .baseUrl("https://api.upcitemdb.com/")
        .client(httpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(UpcItemDbApi::class.java)

    suspend fun lookupBarcode(
        barcode: String,
        defaultGroceryThreshold: Int,
        defaultBatteryThreshold: Int,
    ): NewItemDraft {
        val cleanCode = barcode.trim()
        var encounteredNetworkError = false

        // 1. Open Food Facts (groceries, pantry, beverages, snacks)
        try {
            val response = openFoodFactsApi.getProduct(cleanCode)
            val product = response.product
            val resolvedName = listOfNotNull(
                product?.productName?.takeIf { it.isNotBlank() },
                product?.productNameEn?.takeIf { it.isNotBlank() },
                product?.genericName?.takeIf { it.isNotBlank() },
            ).firstOrNull()

            if (response.status == 1 && resolvedName != null) {
                return buildDraft(
                    barcode = cleanCode,
                    name = resolvedName.trim(),
                    brand = product?.brands?.split(",")?.firstOrNull()?.trim().orEmpty(),
                    rawCategories = product?.categories.orEmpty(),
                    notes = product?.quantity?.let { "Package: $it" }.orEmpty(),
                    imageUrl = product?.imageFrontSmallUrl ?: product?.imageUrl,
                    source = LookupSource.OpenFoodFacts,
                    defaultGroceryThreshold = defaultGroceryThreshold,
                    defaultBatteryThreshold = defaultBatteryThreshold,
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            encounteredNetworkError = true
        }

        // 2. Open Products Facts (household & workshop goods)
        try {
            val response = openProductsFactsApi.getProduct(cleanCode)
            val product = response.product
            val resolvedName = listOfNotNull(
                product?.productName?.takeIf { it.isNotBlank() },
                product?.productNameEn?.takeIf { it.isNotBlank() },
                product?.genericName?.takeIf { it.isNotBlank() },
            ).firstOrNull()

            if (response.status == 1 && resolvedName != null) {
                return buildDraft(
                    barcode = cleanCode,
                    name = resolvedName.trim(),
                    brand = product?.brands?.split(",")?.firstOrNull()?.trim().orEmpty(),
                    rawCategories = product?.categories.orEmpty(),
                    notes = product?.quantity?.let { "Package: $it" }.orEmpty(),
                    imageUrl = product?.imageFrontSmallUrl ?: product?.imageUrl,
                    source = LookupSource.OpenProductsFacts,
                    defaultGroceryThreshold = defaultGroceryThreshold,
                    defaultBatteryThreshold = defaultBatteryThreshold,
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            encounteredNetworkError = true
        }

        // 3. UPCitemdb (general retail UPCs including batteries, tools, groceries)
        try {
            val response = upcItemDbApi.lookupUpc(cleanCode)
            val item = response.items?.firstOrNull()
            val title = item?.title?.takeIf { it.isNotBlank() }
            if (title != null) {
                return buildDraft(
                    barcode = cleanCode,
                    name = title.trim(),
                    brand = item.brand.orEmpty().trim(),
                    rawCategories = listOfNotNull(item.category, item.description).joinToString(" "),
                    notes = item.size?.takeIf { it.isNotBlank() }?.let { "Size: $it" }.orEmpty(),
                    imageUrl = item.images?.firstOrNull()?.takeIf { it.startsWith("http") },
                    source = LookupSource.UpcItemDb,
                    defaultGroceryThreshold = defaultGroceryThreshold,
                    defaultBatteryThreshold = defaultBatteryThreshold,
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            encounteredNetworkError = true
        }

        val fallbackCat = ItemCategorizer.categorize(
            name = "",
            defaultGroceryThreshold = defaultGroceryThreshold,
            defaultBatteryThreshold = defaultBatteryThreshold,
        )
        return NewItemDraft(
            barcode = cleanCode,
            name = "",
            brand = "",
            zone = fallbackCat.zone,
            category = fallbackCat.category,
            quantity = 1,
            unit = fallbackCat.suggestedUnit,
            lowStockThreshold = fallbackCat.suggestedThreshold,
            imageUrl = null,
            notes = "",
            categorizationReason = fallbackCat.reason,
            source = LookupSource.ManualEntry,
            lookupWarning = if (encounteredNetworkError) {
                "Catalog lookup unavailable offline — enter item name and Bazel will auto-categorize it."
            } else {
                "Barcode not found in public catalogs — enter details once and Bazel will remember it."
            },
        )
    }

    private fun buildDraft(
        barcode: String,
        name: String,
        brand: String,
        rawCategories: String,
        notes: String,
        imageUrl: String?,
        source: LookupSource,
        defaultGroceryThreshold: Int,
        defaultBatteryThreshold: Int,
    ): NewItemDraft {
        val catResult = ItemCategorizer.categorize(
            name = name,
            brand = brand,
            rawCategories = rawCategories,
            notes = notes,
            defaultGroceryThreshold = defaultGroceryThreshold,
            defaultBatteryThreshold = defaultBatteryThreshold,
        )
        val initialQuantity = extractPackCount(name, notes)
        return NewItemDraft(
            barcode = barcode,
            name = name,
            brand = brand,
            zone = catResult.zone,
            category = catResult.category,
            quantity = initialQuantity,
            unit = catResult.suggestedUnit,
            lowStockThreshold = catResult.suggestedThreshold,
            imageUrl = imageUrl,
            notes = notes,
            categorizationReason = catResult.reason,
            source = source,
        )
    }

    private fun extractPackCount(name: String, notes: String): Int {
        val text = "$name $notes".lowercase()
        val match = Regex("""\b(\d{1,2})\s*(?:pack|pk|count|ct|cells?|pcs)\b""").find(text)
        val parsed = match?.groupValues?.getOrNull(1)?.toIntOrNull()
        return if (parsed != null && parsed in 2..48) parsed else 1
    }
}
