package com.basil.grocyscanner.bazel.data.remote

import com.squareup.moshi.Json
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

data class OpenFactsResponseDto(
    val status: Int? = null,
    val product: OpenFactsProductDto? = null,
)

data class OpenFactsProductDto(
    @Json(name = "product_name") val productName: String? = null,
    @Json(name = "product_name_en") val productNameEn: String? = null,
    @Json(name = "generic_name") val genericName: String? = null,
    val brands: String? = null,
    val categories: String? = null,
    val quantity: String? = null,
    @Json(name = "image_front_small_url") val imageFrontSmallUrl: String? = null,
    @Json(name = "image_url") val imageUrl: String? = null,
)

interface OpenFactsApi {
    @GET("api/v2/product/{barcode}.json")
    suspend fun getProduct(
        @Path("barcode") barcode: String,
        @Query("fields") fields: String = "product_name,product_name_en,generic_name,brands,categories,quantity,image_front_small_url,image_url",
    ): OpenFactsResponseDto
}

data class UpcItemDbResponseDto(
    val code: String? = null,
    val total: Int? = null,
    val items: List<UpcItemDto>? = null,
)

data class UpcItemDto(
    val title: String? = null,
    val brand: String? = null,
    val category: String? = null,
    val description: String? = null,
    val size: String? = null,
    val images: List<String>? = null,
)

interface UpcItemDbApi {
    @GET("prod/trial/lookup")
    suspend fun lookupUpc(
        @Query("upc") upc: String,
    ): UpcItemDbResponseDto
}
