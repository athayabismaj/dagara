package id.dagara.app.data.remote.v1

import id.dagara.app.data.remote.ApiEnvelope
import kotlinx.serialization.json.JsonObject
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface InventoryV1Api {
    // Categories
    @GET("/api/v1/inventory/categories")
    suspend fun listCategories(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("search") search: String? = null,
        @Query("isActive") isActive: Boolean? = null,
        @Query("updatedSince") updatedSince: String? = null,
    ): Response<ApiEnvelope<List<CategoryDataDto>>>

    @POST("/api/v1/inventory/categories")
    suspend fun createCategory(
        @Body request: CategoryV1Request,
    ): Response<ApiEnvelope<CategoryDataDto>>

    @GET("/api/v1/inventory/categories/{id}")
    suspend fun getCategory(@Path("id") id: String): Response<ApiEnvelope<CategoryDataDto>>

    @PUT("/api/v1/inventory/categories/{id}")
    suspend fun updateCategory(
        @Path("id") id: String,
        @Body request: UpdateCategoryV1Request,
    ): Response<ApiEnvelope<CategoryDataDto>>

    @DELETE("/api/v1/inventory/categories/{id}")
    suspend fun deleteCategory(@Path("id") id: String): Response<ApiEnvelope<DeletedFlagDataDto>>

    // Units
    @GET("/api/v1/inventory/units")
    suspend fun listUnits(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("search") search: String? = null,
        @Query("isActive") isActive: Boolean? = null,
        @Query("updatedSince") updatedSince: String? = null,
    ): Response<ApiEnvelope<List<UnitDataDto>>>

    @POST("/api/v1/inventory/units")
    suspend fun createUnit(
        @Body request: UnitV1Request,
    ): Response<ApiEnvelope<UnitDataDto>>

    @GET("/api/v1/inventory/units/{id}")
    suspend fun getUnit(@Path("id") id: String): Response<ApiEnvelope<UnitDataDto>>

    @PUT("/api/v1/inventory/units/{id}")
    suspend fun updateUnit(
        @Path("id") id: String,
        @Body request: UpdateUnitV1Request,
    ): Response<ApiEnvelope<UnitDataDto>>

    @DELETE("/api/v1/inventory/units/{id}")
    suspend fun deleteUnit(@Path("id") id: String): Response<ApiEnvelope<DeletedFlagDataDto>>

    // Products
    @GET("/api/v1/inventory/products")
    suspend fun listProducts(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("search") search: String? = null,
        @Query("categoryId") categoryId: String? = null,
        @Query("isActive") isActive: Boolean? = null,
        @Query("updatedSince") updatedSince: String? = null,
    ): Response<ApiEnvelope<List<ProductDataDto>>>

    /** Daftar katalog dengan filter, ringkasan, dan facet. Tidak boleh digabung dengan `updatedSince`/`isActive`. */
    @GET("/api/v1/inventory/products")
    suspend fun listCatalogProducts(
        @Query("page") page: Int,
        @Query("limit") limit: Int,
        @Query("search") search: String?,
        @Query("categoryId") categoryId: String?,
        @Query("status") status: String,
        @Query("stockStatus") stockStatus: String?,
        @Query("sort") sort: String,
        @Query("includeStock") includeStock: Boolean,
        @Query("includeSummary") includeSummary: Boolean,
        @Query("includeFacets") includeFacets: Boolean,
        @Query("priceCondition") priceCondition: String?,
        @Query("promo") promo: String?,
    ): Response<ApiEnvelope<List<ProductCatalogItemDto>>>

    @GET("/api/v1/inventory/products/{id}")
    suspend fun getCatalogProduct(
        @Path("id") id: String,
        @Query("includeStock") includeStock: Boolean = true,
        @Query("outletId") outletId: String? = null,
    ): Response<ApiEnvelope<ProductCatalogDetailDto>>

    /** Semua bidang harga sekaligus. Isi disusun [ProductPricingBody] supaya `null` ikut terkirim. */
    @PUT("/api/v1/inventory/products/{id}/pricing")
    suspend fun updateProductPricing(
        @Path("id") id: String,
        @Body request: JsonObject,
    ): Response<ApiEnvelope<ProductCatalogDetailDto>>

    /** Isi disusun [ProductWriteBody] supaya `null` ikut terkirim. */
    @POST("/api/v1/inventory/products")
    suspend fun createProduct(@Body request: JsonObject): Response<ApiEnvelope<ProductDataDto>>

    @PUT("/api/v1/inventory/products/{id}")
    suspend fun updateProduct(
        @Path("id") id: String,
        @Body request: JsonObject,
    ): Response<ApiEnvelope<ProductDataDto>>

    @GET("/api/v1/inventory/products/{id}")
    suspend fun getProduct(@Path("id") id: String): Response<ApiEnvelope<ProductDataDto>>

    @DELETE("/api/v1/inventory/products/{id}")
    suspend fun deleteProduct(@Path("id") id: String): Response<ApiEnvelope<DeletedFlagDataDto>>

    @PATCH("/api/v1/inventory/products/{id}/activate")
    suspend fun activateProduct(@Path("id") id: String): Response<ApiEnvelope<ProductDataDto>>

    // Price history
    /** Riwayat dengan DISCOUNT dan COST; `fields` dipisah koma dan tidak boleh digabung dengan `field`. */
    @GET("/api/v1/inventory/products/{id}/price-history")
    suspend fun getCatalogPriceHistory(
        @Path("id") id: String,
        @Query("fields") fields: String,
        @Query("page") page: Int,
        @Query("limit") limit: Int,
    ): Response<ApiEnvelope<List<CatalogPriceHistoryDto>>>

    // Product photos (multipart field name = "file", DELETE returns 204)
    @Multipart
    @POST("/api/v1/inventory/products/{id}/photo")
    suspend fun uploadProductPhoto(
        @Path("id") id: String,
        @Part file: MultipartBody.Part,
    ): Response<ApiEnvelope<ProductDataDto>>

    @DELETE("/api/v1/inventory/products/{id}/photo")
    suspend fun deleteProductPhoto(@Path("id") id: String): Response<Unit>

    // Stock
    @GET("/api/v1/inventory/stock")
    suspend fun listStock(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("outletId") outletId: String? = null,
        @Query("search") search: String? = null,
        @Query("categoryId") categoryId: String? = null,
        @Query("lowStock") lowStock: Boolean? = null,
        @Query("isActive") isActive: Boolean? = null,
        @Query("updatedSince") updatedSince: String? = null,
    ): Response<ApiEnvelope<List<StockLevelV1Dto>>>

    /** Daftar stok dengan filter, ringkasan, dan facet. Tidak boleh digabung dengan `updatedSince`/`isActive`. */
    @GET("/api/v1/inventory/stock")
    suspend fun listStockItems(
        @Query("page") page: Int,
        @Query("limit") limit: Int,
        @Query("outletId") outletId: String?,
        @Query("search") search: String?,
        @Query("categoryId") categoryId: String?,
        @Query("status") status: String,
        @Query("stockStatus") stockStatus: String?,
        @Query("opnameStatus") opnameStatus: String?,
        @Query("sort") sort: String,
        @Query("includeSummary") includeSummary: Boolean,
        @Query("includeFacets") includeFacets: Boolean,
    ): Response<ApiEnvelope<List<StockListItemDto>>>

    @GET("/api/v1/inventory/stock/card")
    suspend fun getStockCard(
        @Query("productId") productId: String,
        @Query("outletId") outletId: String? = null,
        @Query("type") type: String? = null,
        @Query("startDate") startDate: String? = null,
        @Query("endDate") endDate: String? = null,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("includeSummary") includeSummary: Boolean? = null,
    ): Response<ApiEnvelope<StockCardV1Dto>>

    @GET("/api/v1/inventory/stock/adjustments")
    suspend fun listStockAdjustments(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("outletId") outletId: String? = null,
        @Query("productId") productId: String? = null,
        @Query("type") type: String? = null,
        @Query("number") number: String? = null,
        @Query("search") search: String? = null,
        @Query("startDate") startDate: String? = null,
        @Query("endDate") endDate: String? = null,
    ): Response<ApiEnvelope<List<StockAdjustmentV1Dto>>>

    @POST("/api/v1/inventory/stock/opname")
    suspend fun executeStockOpname(
        @Body request: StockOpnameV1Request,
    ): Response<ApiEnvelope<StockAdjustmentV1Dto>>

    @POST("/api/v1/inventory/stock/opening-balance")
    suspend fun createOpeningBalance(
        @Body request: OpeningBalanceV1Request,
    ): Response<ApiEnvelope<StockAdjustmentV1Dto>>
}
