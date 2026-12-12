package com.basil.grocyscanner.data

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface GrocyApi {
    // The user the API key belongs to: Grocy's per-user settings (new-product presets) are
    // theirs. Grocy answers with a one-user list, though its docs describe an object.
    @GET("user")
    suspend fun getCurrentUser(): com.google.gson.JsonElement

    @GET("stock/products/by-barcode/{barcode}")
    suspend fun getProductByBarcode(@Path("barcode") barcode: String): ProductResponse

    @GET("stock/products/{productId}")
    suspend fun getProductById(@Path("productId") productId: Int): ProductResponse

    @GET("stock/products/{productId}/entries")
    suspend fun getStockEntries(@Path("productId") productId: Int): List<StockEntry>

    @POST("stock/products/{productId}/add")
    suspend fun addStock(@Path("productId") productId: Int, @Body request: AddStockRequest): List<StockLogEntry>

    @POST("stock/products/{productId}/consume")
    suspend fun consumeStock(@Path("productId") productId: Int, @Body request: ConsumeStockRequest): List<StockLogEntry>

    // Reverts every booking in the transaction. Grocy answers 204 with no body.
    @POST("stock/transactions/{transactionId}/undo")
    suspend fun undoTransaction(@Path("transactionId") transactionId: String)

    @POST("stock/products/{productId}/transfer")
    suspend fun transferStock(@Path("productId") productId: Int, @Body request: TransferStockRequest)

    @POST("stock/products/{productId}/open")
    suspend fun openStock(@Path("productId") productId: Int, @Body request: OpenStockRequest)

    @POST("stock/shoppinglist/add-product")
    suspend fun addToShoppingList(@Body request: AddToShoppingListRequest)

    @GET("objects/products")
    suspend fun getProducts(): List<ProductDetails>

    @POST("objects/products")
    suspend fun createProduct(@Body productData: @JvmSuppressWildcards Map<String, Any>): CreatedObjectResponse

    // Grocy replaces the whole entry, so send every field, not just the changed ones
    @PUT("stock/entry/{entryId}")
    suspend fun updateStockEntry(@Path("entryId") entryId: Int, @Body data: @JvmSuppressWildcards Map<String, Any>)

    @GET("objects/shopping_locations")
    suspend fun getShoppingLocations(): List<ShoppingLocation>

    @GET("stock/products/{productId}/printlabel")
    suspend fun printLabel(@Path("productId") productId: Int)

    // entryId is the stock row's numeric id, not its stock_id UUID
    @GET("stock/entry/{entryId}/printlabel")
    suspend fun printStockLabel(@Path("entryId") entryId: Int)

    @GET("stock/barcodes/external-lookup/{barcode}")
    suspend fun externalBarcodeLookup(@Path("barcode") barcode: String, @Query("add") add: Boolean = true): Any

    @GET("objects/locations")
    suspend fun getLocations(): List<GrocyLocation>

    @GET("objects/product_groups")
    suspend fun getProductGroups(): List<GrocyProductGroup>

    @PUT("objects/products/{productId}")
    suspend fun updateProduct(@Path("productId") productId: Int, @Body productData: @JvmSuppressWildcards Map<String, Any>)

    @GET("objects/userfields")
    suspend fun getUserfields(): List<UserfieldDefinition>

    @POST("objects/userfields")
    suspend fun createUserfield(@Body request: UserfieldCreateRequest)

    @GET("objects/product_barcodes")
    suspend fun getBarcodeDetails(@Query("query[]") query: String): List<BarcodeDetails>

    @POST("objects/product_barcodes")
    suspend fun addBarcode(@Body barcodeDetails: BarcodeDetails)

    @PUT("objects/product_barcodes/{id}")
    suspend fun updateBarcode(@Path("id") id: Int, @Body productData: @JvmSuppressWildcards Map<String, Any>)

    @GET("userfields/product_barcodes/{barcodeId}")
    suspend fun getBarcodeUserfields(@Path("barcodeId") barcodeId: Int): Map<String, Any>

    @GET("userfields/products/{productId}")
    suspend fun getProductUserfields(@Path("productId") productId: Int): Map<String, Any>

    // Only for leftovers, once they're eaten
    @retrofit2.http.DELETE("objects/products/{productId}")
    suspend fun deleteProduct(@Path("productId") productId: Int): retrofit2.Response<Unit>

    @PUT("userfields/products/{productId}")
    suspend fun updateProductUserfields(@Path("productId") productId: Int, @Body userfields: @JvmSuppressWildcards Map<String, Any>)
}
