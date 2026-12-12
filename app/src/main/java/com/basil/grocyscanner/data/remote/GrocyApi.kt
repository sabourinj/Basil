package com.basil.grocyscanner.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.lang.reflect.Type
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import okio.BufferedSink
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.TimeUnit

data class GrocySystemInfoDto(
    @Json(name = "grocy_version") val grocyVersion: GrocyVersionDto? = null,
)

data class GrocyVersionDto(
    @Json(name = "Version") val version: String? = null,
    @Json(name = "ReleaseDate") val releaseDate: String? = null,
)

data class GrocyLocationDto(
    val id: Int = 0,
    val name: String = "",
    val description: String? = null,
)

data class GrocyProductGroupDto(
    val id: Int = 0,
    val name: String = "",
    val description: String? = null,
)

data class GrocyQuantityUnitDto(
    val id: Int = 0,
    val name: String = "",
    @Json(name = "name_plural") val namePlural: String? = null,
)

data class GrocyProductDto(
    val id: Int = 0,
    val name: String = "",
    val description: String? = null,
    @Json(name = "location_id") val locationId: Int? = null,
    @Json(name = "product_group_id") val productGroupId: Int? = null,
    @Json(name = "qu_id_stock") val quIdStock: Int? = null,
    @Json(name = "qu_id_purchase") val quIdPurchase: Int? = null,
    @Json(name = "qu_id_consume") val quIdConsume: Int? = null,
    @Json(name = "qu_id_price") val quIdPrice: Int? = null,
    @Json(name = "min_stock_amount") val minStockAmount: Double? = null,
    @Json(name = "default_best_before_days") val defaultBestBeforeDays: Int? = null,
    @Json(name = "default_best_before_days_after_open") val defaultBestBeforeDaysAfterOpen: Int? = null,
    @Json(name = "default_best_before_days_after_freezing") val defaultBestBeforeDaysAfterFreezing: Int? = null,
    @Json(name = "default_best_before_days_after_thawing") val defaultBestBeforeDaysAfterThawing: Int? = null,
    @Json(name = "due_type") val dueType: Int? = null,
    @Json(name = "should_not_be_frozen") val shouldNotBeFrozen: Int? = null,
    @Json(name = "picture_file_name") val pictureFileName: String? = null,
    @Json(name = "row_created_timestamp") val rowCreatedTimestamp: String? = null,
    val userfields: Map<String, Any?>? = null,
)

data class GrocyProductBarcodeDto(
    val id: Int = 0,
    @Json(name = "product_id") val productId: Int = 0,
    val barcode: String = "",
    val amount: Double? = null,
    val note: String? = null,
)

data class GrocyStockEntryDto(
    @Json(name = "product_id") val productId: Int = 0,
    val amount: Double? = null,
    @Json(name = "amount_aggregated") val amountAggregated: Double? = null,
    @Json(name = "best_before_date") val bestBeforeDate: String? = null,
    val product: GrocyProductDto? = null,
)

// One stock entry of a product: its numeric id prints its label
data class GrocyProductStockEntryDto(
    val id: Int = 0,
    val amount: Double? = null,
    @Json(name = "best_before_date") val bestBeforeDate: String? = null,
)

data class GrocyLocationStockEntryDto(
    val id: Int = 0,
    @Json(name = "product_id") val productId: Int = 0,
    val amount: Double? = null,
    @Json(name = "location_id") val locationId: Int? = null,
    @Json(name = "stock_id") val stockId: String? = null,
    @Json(name = "best_before_date") val bestBeforeDate: String? = null,
    @Json(name = "purchased_date") val purchasedDate: String? = null,
    // 1 once opened in Grocy
    val open: Int? = null,
)

data class GrocyStockProductDetailsDto(
    val product: GrocyProductDto? = null,
    @Json(name = "stock_amount") val stockAmount: Double? = null,
    @Json(name = "quantity_unit_stock") val quantityUnitStock: GrocyQuantityUnitDto? = null,
    val location: GrocyLocationDto? = null,
    @Json(name = "product_barcodes") val productBarcodes: List<GrocyProductBarcodeDto>? = null,
)

data class GrocyStockAddRequest(
    val amount: Double,
    @Json(name = "best_before_date") val bestBeforeDate: String? = null,
    @Json(name = "transaction_type") val transactionType: String? = null,
    @Json(name = "location_id") val locationId: Int? = null,
    val note: String? = null,
)

data class GrocyStockConsumeRequest(
    val amount: Double,
    @Json(name = "transaction_type") val transactionType: String? = "consume",
    val spoiled: Boolean = false,
    @Json(name = "location_id") val locationId: Int? = null,
    @Json(name = "allow_subproduct_substitution") val allowSubproductSubstitution: Boolean? = null,
)

data class GrocyStockInventoryRequest(
    @Json(name = "new_amount") val newAmount: Double,
    @Json(name = "best_before_date") val bestBeforeDate: String? = null,
    @Json(name = "location_id") val locationId: Int? = null,
    val note: String? = null,
)

data class GrocyStockTransferRequest(
    val amount: Double,
    @Json(name = "location_id_from") val locationIdFrom: Int,
    @Json(name = "location_id_to") val locationIdTo: Int,
    @Json(name = "stock_entry_id") val stockEntryId: String? = null,
)

data class GrocyCreateLocationRequest(
    val name: String,
    val description: String? = null,
)

data class GrocyCreateProductGroupRequest(
    val name: String,
    val description: String? = null,
)

data class GrocyUpsertProductRequest(
    val name: String,
    val description: String? = null,
    @Json(name = "location_id") val locationId: Int,
    @Json(name = "product_group_id") val productGroupId: Int? = null,
    @Json(name = "qu_id_purchase") val quIdPurchase: Int,
    @Json(name = "qu_id_stock") val quIdStock: Int,
    @Json(name = "qu_id_consume") val quIdConsume: Int? = null,
    @Json(name = "qu_id_price") val quIdPrice: Int? = null,
    @Json(name = "min_stock_amount") val minStockAmount: Double = 0.0,
)

data class GrocyCreateBarcodeRequest(
    @Json(name = "product_id") val productId: Int,
    val barcode: String,
    val amount: Double = 1.0,
    val note: String? = null,
)

data class GrocyCreatedObjectResponse(
    @Json(name = "created_object_id") val createdObjectId: Int? = null,
)

// Meal planner: one entry is a recipe, a product or a note on a day
data class GrocyMealPlanEntryDto(
    val id: Int = 0,
    val day: String = "",
    val type: String? = null,
    @Json(name = "recipe_id") val recipeId: Int? = null,
    @Json(name = "recipe_servings") val recipeServings: Double? = null,
    val note: String? = null,
    @Json(name = "product_id") val productId: Int? = null,
    @Json(name = "product_amount") val productAmount: Double? = null,
    @Json(name = "product_qu_id") val productQuId: Int? = null,
    @Json(name = "section_id") val sectionId: Int? = null,
    val done: Int? = null,
    // Grocy adds the entry's userfields, e.g. Basil's instructions and picture
    val userfields: Map<String, Any?>? = null,
)

// A note on a day of the meal planner, in a section or none
data class GrocyMealPlanNoteRequest(
    val day: String,
    val note: String,
    val type: String = "note",
    @Json(name = "section_id") val sectionId: Int? = null,
)

// A userfield's definition: which entity it's on and its name there
data class GrocyUserfieldDto(
    val id: Int = 0,
    val name: String = "",
    val entity: String = "",
)

data class GrocyMealPlanSectionDto(
    val id: Int = 0,
    // Grocy leaves some blank, e.g. its built-in sections and meal plan helper recipes
    val name: String? = null,
    @Json(name = "sort_number") val sortNumber: Int? = null,
    @Json(name = "time_info") val timeInfo: String? = null,
)

data class GrocyRecipeDto(
    val id: Int = 0,
    // Grocy leaves some blank, e.g. its built-in sections and meal plan helper recipes
    val name: String? = null,
    @Json(name = "picture_file_name") val pictureFileName: String? = null,
    @Json(name = "base_servings") val baseServings: Double? = null,
    val type: String? = null,
)

data class GrocyRecipeFulfillmentDto(
    @Json(name = "recipe_id") val recipeId: Int = 0,
    @Json(name = "need_fulfilled") val needFulfilled: Int? = null,
    @Json(name = "missing_products_count") val missingProductsCount: Int? = null,
)

data class GrocyShoppingListDto(
    val id: Int = 0,
    val name: String = "",
    val description: String? = null,
)

data class GrocyShoppingListNotesRequest(
    val description: String,
)

data class GrocyShoppingListItemDto(
    val id: Int = 0,
    @Json(name = "product_id") val productId: Int? = null,
    val note: String? = null,
    val amount: Double? = null,
    @Json(name = "shopping_list_id") val shoppingListId: Int? = null,
    val done: Int? = null,
    @Json(name = "qu_id") val quId: Int? = null,
    @Json(name = "row_created_timestamp") val rowCreatedTimestamp: String? = null,
)

data class GrocyShoppingListCreateRequest(
    @Json(name = "product_id") val productId: Int? = null,
    val note: String? = null,
    val amount: Double = 1.0,
    @Json(name = "shopping_list_id") val shoppingListId: Int = 1,
    val done: Int = 0,
)

data class GrocyShoppingListUpdateRequest(
    val done: Int? = null,
    val amount: Double? = null,
    val note: String? = null,
)

data class GrocyShoppingListAddProductRequest(
    @Json(name = "product_id") val productId: Int,
    @Json(name = "list_id") val listId: Int = 1,
    @Json(name = "product_amount") val productAmount: Double? = null,
    val note: String? = null,
)

data class GrocyShoppingListClearRequest(
    @Json(name = "list_id") val listId: Int = 1,
    @Json(name = "done_only") val doneOnly: Boolean = true,
)

interface GrocyApi {
    @GET("api/system/info")
    suspend fun getSystemInfo(): GrocySystemInfoDto

    @GET("api/stock")
    suspend fun getCurrentStock(): List<GrocyStockEntryDto>

    @GET("api/stock/locations/{locationId}/entries")
    suspend fun getLocationStockEntries(@Path("locationId") locationId: Int): List<GrocyLocationStockEntryDto>

    @GET("api/objects/products")
    suspend fun getProducts(): List<GrocyProductDto>

    @GET("api/objects/locations")
    suspend fun getLocations(): List<GrocyLocationDto>

    @POST("api/objects/locations")
    suspend fun createLocation(@Body body: GrocyCreateLocationRequest): GrocyCreatedObjectResponse

    @GET("api/objects/product_groups")
    suspend fun getProductGroups(): List<GrocyProductGroupDto>

    @POST("api/objects/product_groups")
    suspend fun createProductGroup(@Body body: GrocyCreateProductGroupRequest): GrocyCreatedObjectResponse

    @GET("api/objects/quantity_units")
    suspend fun getQuantityUnits(): List<GrocyQuantityUnitDto>

    @GET("api/objects/product_barcodes")
    suspend fun getProductBarcodes(): List<GrocyProductBarcodeDto>

    @POST("api/objects/product_barcodes")
    suspend fun createProductBarcode(@Body body: GrocyCreateBarcodeRequest): GrocyCreatedObjectResponse

    @DELETE("api/objects/product_barcodes/{id}")
    suspend fun deleteProductBarcode(@Path("id") id: Int): Response<ResponseBody>

    @POST("api/objects/products")
    suspend fun createProductRaw(@Body body: RequestBody): Response<ResponseBody>

    @PUT("api/objects/products/{id}")
    suspend fun updateProductRaw(
        @Path("id") id: Int,
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @DELETE("api/objects/products/{id}")
    suspend fun deleteProduct(@Path("id") id: Int): Response<ResponseBody>

    // Grocy's barcode lookup plugin; with add=false it only says what it found (or null)
    @GET("api/stock/barcodes/external-lookup/{barcode}")
    suspend fun externalBarcodeLookup(
        @Path("barcode") barcode: String,
        @Query("add") add: Boolean = false,
    ): Response<ResponseBody>

    @GET("api/stock/products/by-barcode/{barcode}")
    suspend fun getProductByBarcode(@Path("barcode") barcode: String): Response<GrocyStockProductDetailsDto>

    @POST("api/stock/products/{productId}/add")
    suspend fun addStock(
        @Path("productId") productId: Int,
        @Body body: GrocyStockAddRequest,
    ): Response<ResponseBody>

    @POST("api/stock/products/{productId}/consume")
    suspend fun consumeStock(
        @Path("productId") productId: Int,
        @Body body: GrocyStockConsumeRequest,
    ): Response<ResponseBody>

    @POST("api/stock/products/{productId}/inventory")
    suspend fun setInventory(
        @Path("productId") productId: Int,
        @Body body: GrocyStockInventoryRequest,
    ): Response<ResponseBody>

    @POST("api/stock/products/{productId}/transfer")
    suspend fun transferStock(
        @Path("productId") productId: Int,
        @Body body: GrocyStockTransferRequest,
    ): Response<ResponseBody>

    // Grocy filters, e.g. "day>=2026-12-07"
    @GET("api/objects/meal_plan")
    suspend fun getMealPlan(@Query("query[]") filters: List<String>): List<GrocyMealPlanEntryDto>

    @GET("api/objects/meal_plan_sections")
    suspend fun getMealPlanSections(): List<GrocyMealPlanSectionDto>

    @POST("api/objects/meal_plan")
    suspend fun createMealPlanEntry(@Body body: GrocyMealPlanNoteRequest): Response<ResponseBody>

    // Some of an entry's fields: done, day, section_id
    @PUT("api/objects/meal_plan/{id}")
    suspend fun updateMealPlanEntry(
        @Path("id") id: Int,
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @DELETE("api/objects/meal_plan/{id}")
    suspend fun deleteMealPlanEntry(@Path("id") id: Int): Response<ResponseBody>

    // Userfield definitions, e.g. "entity=meal_plan"
    // A product's stock entries, each with its numeric id for printing its label
    @GET("api/stock/products/{productId}/entries")
    suspend fun getProductStockEntries(@Path("productId") productId: Int): List<GrocyProductStockEntryDto>

    // Grocy sends the stock entry's label to its label printer webhook
    @GET("api/stock/entry/{entryId}/printlabel")
    suspend fun printStockEntryLabel(@Path("entryId") entryId: Int): Response<ResponseBody>

    @POST("api/objects/userfields")
    suspend fun createUserfieldRaw(@Body body: RequestBody): Response<ResponseBody>

    @GET("api/objects/userfields")
    suspend fun getUserfieldDefinitions(@Query("query[]") filters: List<String>): List<GrocyUserfieldDto>

    @PUT("api/userfields/{entity}/{objectId}")
    suspend fun setUserfields(
        @Path("entity") entity: String,
        @Path("objectId") objectId: Int,
        @Body values: @JvmSuppressWildcards Map<String, Any?>,
    ): Response<ResponseBody>

    // A file in one of Grocy's file groups; the name is base64, as Grocy wants it
    @PUT("api/files/{group}/{fileNameBase64}")
    suspend fun uploadFile(
        @Path("group") group: String,
        @Path("fileNameBase64") fileNameBase64: String,
        @Body body: okhttp3.RequestBody,
    ): Response<ResponseBody>

    @GET("api/objects/recipes")
    suspend fun getRecipes(): List<GrocyRecipeDto>

    @GET("api/recipes/fulfillment")
    suspend fun getRecipesFulfillment(): List<GrocyRecipeFulfillmentDto>

    @GET("api/objects/shopping_list")
    suspend fun getShoppingList(): List<GrocyShoppingListItemDto>

    @GET("api/objects/shopping_lists")
    suspend fun getShoppingLists(): List<GrocyShoppingListDto>

    // A shopping list's own fields; Basil writes only its Notes (description)
    @PUT("api/objects/shopping_lists/{id}")
    suspend fun updateShoppingListNotes(
        @Path("id") id: Int,
        @Body body: GrocyShoppingListNotesRequest,
    ): Response<ResponseBody>

    @POST("api/objects/shopping_list")
    suspend fun createShoppingListItem(@Body body: GrocyShoppingListCreateRequest): GrocyCreatedObjectResponse

    @PUT("api/objects/shopping_list/{id}")
    suspend fun updateShoppingListItem(
        @Path("id") id: Int,
        @Body body: GrocyShoppingListUpdateRequest,
    ): Response<ResponseBody>

    @DELETE("api/objects/shopping_list/{id}")
    suspend fun deleteShoppingListItem(@Path("id") id: Int): Response<ResponseBody>

    @POST("api/stock/shoppinglist/add-product")
    suspend fun addProductToShoppingList(@Body body: GrocyShoppingListAddProductRequest): Response<ResponseBody>

    @POST("api/stock/shoppinglist/clear")
    suspend fun clearShoppingList(@Body body: GrocyShoppingListClearRequest): Response<ResponseBody>
}

/**
 * Handles SQLite/PHP versions of Grocy that occasionally serialize numeric fields as quoted strings.
 */
private class LenientIntAdapter : JsonAdapter<Int>() {
    override fun fromJson(reader: JsonReader): Int {
        return when (reader.peek()) {
            JsonReader.Token.NUMBER -> reader.nextDouble().toInt()
            JsonReader.Token.STRING -> reader.nextString().trim().toDoubleOrNull()?.toInt() ?: 0
            JsonReader.Token.BOOLEAN -> if (reader.nextBoolean()) 1 else 0
            JsonReader.Token.NULL -> {
                reader.nextNull<Unit>()
                0
            }
            else -> {
                reader.skipValue()
                0
            }
        }
    }

    override fun toJson(writer: JsonWriter, value: Int?) {
        if (value == null) writer.nullValue() else writer.value(value)
    }
}

private class LenientNullableIntAdapter : JsonAdapter<Int?>() {
    override fun fromJson(reader: JsonReader): Int? {
        return when (reader.peek()) {
            JsonReader.Token.NUMBER -> reader.nextDouble().toInt()
            JsonReader.Token.STRING -> reader.nextString().trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()?.toInt()
            JsonReader.Token.BOOLEAN -> if (reader.nextBoolean()) 1 else 0
            JsonReader.Token.NULL -> reader.nextNull<Unit>().let { null }
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    override fun toJson(writer: JsonWriter, value: Int?) {
        if (value == null) writer.nullValue() else writer.value(value)
    }
}

private class LenientNullableDoubleAdapter : JsonAdapter<Double?>() {
    override fun fromJson(reader: JsonReader): Double? {
        return when (reader.peek()) {
            JsonReader.Token.NUMBER -> reader.nextDouble()
            JsonReader.Token.STRING -> reader.nextString().trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
            JsonReader.Token.NULL -> reader.nextNull<Unit>().let { null }
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    override fun toJson(writer: JsonWriter, value: Double?) {
        if (value == null) writer.nullValue() else writer.value(value)
    }
}

private class LenientDoubleAdapter : JsonAdapter<Double>() {
    override fun fromJson(reader: JsonReader): Double {
        return when (reader.peek()) {
            JsonReader.Token.NUMBER -> reader.nextDouble()
            JsonReader.Token.STRING -> reader.nextString().trim().toDoubleOrNull() ?: 0.0
            JsonReader.Token.NULL -> {
                reader.nextNull<Unit>()
                0.0
            }
            else -> {
                reader.skipValue()
                0.0
            }
        }
    }

    override fun toJson(writer: JsonWriter, value: Double?) {
        if (value == null) writer.nullValue() else writer.value(value)
    }
}

private object LenientMapAdapterFactory : JsonAdapter.Factory {
    override fun create(
        type: Type,
        annotations: MutableSet<out Annotation>,
        moshi: Moshi,
    ): JsonAdapter<*>? {
        if (annotations.isNotEmpty()) return null
        if (Types.getRawType(type) != Map::class.java) return null
        val delegate = moshi.nextAdapter<Map<String, Any?>>(this, type, annotations)
        return object : JsonAdapter<Map<String, Any?>>() {
            override fun fromJson(reader: JsonReader): Map<String, Any?>? {
                return when (reader.peek()) {
                    JsonReader.Token.BEGIN_OBJECT -> delegate.fromJson(reader)
                    JsonReader.Token.NULL -> {
                        reader.nextNull<Unit>()
                        null
                    }
                    else -> {
                        // PHP/Grocy can serialize empty associative arrays as `[]`
                        reader.skipValue()
                        emptyMap()
                    }
                }
            }

            override fun toJson(writer: JsonWriter, value: Map<String, Any?>?) {
                delegate.toJson(writer, value)
            }
        }
    }
}

private class PlainJsonContentTypeBody(private val delegate: RequestBody) : RequestBody() {
    override fun contentType(): MediaType = JSON_MEDIA_TYPE
    override fun contentLength(): Long = delegate.contentLength()
    override fun isOneShot(): Boolean = delegate.isOneShot()
    override fun writeTo(sink: BufferedSink) = delegate.writeTo(sink)

    companion object {
        val JSON_MEDIA_TYPE: MediaType = "application/json".toMediaType()
    }
}

object GrocyClientFactory {

    private const val MAX_REDIRECTS = 3
    private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

    val moshi: Moshi by lazy {
        Moshi.Builder()
            .add(LenientMapAdapterFactory)
            .add(Int::class.javaPrimitiveType!!, LenientIntAdapter())
            .add(Int::class.javaObjectType, LenientNullableIntAdapter())
            .add(Double::class.javaPrimitiveType!!, LenientDoubleAdapter())
            .add(Double::class.javaObjectType, LenientNullableDoubleAdapter())
            .add(KotlinJsonAdapterFactory())
            .build()
    }

    private val mapAdapter: JsonAdapter<Map<String, Any?>> by lazy {
        val type = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        moshi.adapter(type)
    }

    fun serializeMapToJson(fields: Map<String, Any?>, serializeNulls: Boolean = true): String {
        val adapter = if (serializeNulls) mapAdapter.serializeNulls() else mapAdapter
        return adapter.toJson(fields)
    }

    fun mapToJsonRequestBody(fields: Map<String, Any?>, serializeNulls: Boolean = true): RequestBody {
        val json = serializeMapToJson(fields, serializeNulls)
        return json.toRequestBody(PlainJsonContentTypeBody.JSON_MEDIA_TYPE)
    }

    fun extractErrorMessage(rawBody: String?): String? {
        if (rawBody.isNullOrBlank()) return null
        val parsed = runCatching { mapAdapter.fromJson(rawBody) }.getOrNull()
        val fromJson = (parsed?.get("error_message") as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?: (parsed?.get("message") as? String)?.trim()?.takeIf { it.isNotEmpty() }
        if (fromJson != null) return fromJson
        val trimmed = rawBody.trim()
        return trimmed.take(180).takeIf { it.isNotEmpty() && !trimmed.startsWith("<") }
    }

    /**
     * Normalizes JSON request Content-Type to plain `application/json` (without `; charset=UTF-8`)
     * and preserves HTTP method + body across same-host 301/302/307/308 redirects (such as
     * `http://` -> `https://` upgrades behind reverse proxies), which OkHttp otherwise converts
     * from POST/PUT into body-less GET requests.
     */
    internal fun createGrocyInterceptor(apiKey: String): Interceptor = Interceptor { chain ->
        val initial = chain.request()
        val normalizedBody = initial.body?.let { body ->
            val type = body.contentType()
            if (type != null && type.type == "application" && type.subtype == "json") {
                PlainJsonContentTypeBody(body)
            } else {
                body
            }
        }
        var currentRequest = initial.newBuilder()
            .header("GROCY-API-KEY", apiKey)
            .header("Accept", "application/json")
            .method(initial.method, normalizedBody)
            .build()

        for (redirectAttempt in 0..MAX_REDIRECTS) {
            val response = chain.proceed(currentRequest)
            if (response.code !in REDIRECT_CODES) {
                return@Interceptor response
            }
            val locationHeader = response.header("Location")
                ?: return@Interceptor response
            val targetUrl = currentRequest.url.resolve(locationHeader)
                ?: return@Interceptor response

            response.close()

            if (currentRequest.url.isHttps && !targetUrl.isHttps) {
                throw IOException(
                    "Grocy server redirected from HTTPS to insecure HTTP (${targetUrl.host}). Update your Grocy URL.",
                )
            }
            if (!currentRequest.url.host.equals(targetUrl.host, ignoreCase = true)) {
                throw IOException(
                    "Grocy server redirected API request to ${targetUrl.host}. Check your server URL or proxy authentication.",
                )
            }
            if (redirectAttempt >= MAX_REDIRECTS) {
                throw IOException("Too many redirects from Grocy server. Check your server base URL.")
            }

            val nextMethod = if (response.code == 303 && currentRequest.method != "HEAD") {
                "GET"
            } else {
                currentRequest.method
            }
            val nextBody = if (nextMethod == "GET" || nextMethod == "HEAD") {
                null
            } else {
                currentRequest.body
            }
            currentRequest = currentRequest.newBuilder()
                .url(targetUrl)
                .method(nextMethod, nextBody)
                .build()
        }
        throw IOException("Too many redirects from Grocy server. Check your server base URL.")
    }

    fun create(serverUrl: String, apiKey: String): GrocyApi {
        val validated = GrocyUrlValidator.validateAndNormalize(serverUrl)
        val baseUrl = when (validated) {
            is GrocyUrlValidator.ValidationResult.Valid -> validated.normalizedBaseUrl
            is GrocyUrlValidator.ValidationResult.Invalid -> throw IllegalArgumentException(validated.reason)
        }
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotEmpty()) { "Grocy API key is required." }

        // Intentionally omit header/body HTTP logging so the Grocy API key is never written to logs.
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor(createGrocyInterceptor(cleanKey))
            .build()

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GrocyApi::class.java)
    }
}
