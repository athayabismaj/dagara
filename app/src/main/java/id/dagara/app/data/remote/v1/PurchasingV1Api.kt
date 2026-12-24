package id.dagara.app.data.remote.v1

import id.dagara.app.data.remote.ApiEnvelope
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface PurchasingV1Api {
    // Suppliers
    @GET("/api/v1/purchasing/suppliers")
    suspend fun listSuppliers(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("search") search: String? = null,
        @Query("code") code: String? = null,
        @Query("status") status: String? = null,
    ): Response<ApiEnvelope<List<SupplierV1Dto>>>

    @POST("/api/v1/purchasing/suppliers")
    suspend fun createSupplier(
        @Body request: SupplierV1Request,
    ): Response<ApiEnvelope<SupplierV1Dto>>

    @GET("/api/v1/purchasing/suppliers/{id}")
    suspend fun getSupplier(
        @Path("id") id: String,
    ): Response<ApiEnvelope<SupplierV1Dto>>

    @PUT("/api/v1/purchasing/suppliers/{id}")
    suspend fun updateSupplier(
        @Path("id") id: String,
        @Body request: SupplierV1Request,
    ): Response<ApiEnvelope<SupplierV1Dto>>

    @DELETE("/api/v1/purchasing/suppliers/{id}")
    suspend fun deleteSupplier(
        @Path("id") id: String,
    ): Response<ApiEnvelope<DeletedFlagDataDto>>

    @PATCH("/api/v1/purchasing/suppliers/{id}/activate")
    suspend fun activateSupplier(
        @Path("id") id: String,
    ): Response<ApiEnvelope<SupplierV1Dto>>

    // Purchases
    @GET("/api/v1/purchasing/purchases")
    suspend fun listPurchases(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("supplierId") supplierId: String? = null,
        @Query("outletId") outletId: String? = null,
        @Query("startDate") startDate: String? = null,
        @Query("endDate") endDate: String? = null,
        @Query("search") search: String? = null,
        @Query("status") status: String? = null,
        @Query("sort") sort: String? = null,
        @Query("includeSummary") includeSummary: Boolean? = null,
        @Query("includeVoided") includeVoided: Boolean? = null,
    ): Response<ApiEnvelope<List<PurchaseDataV1Dto>>>

    @POST("/api/v1/purchasing/purchases")
    suspend fun createPurchase(
        @Body request: CreatePurchaseV1Request,
    ): Response<ApiEnvelope<PurchaseDataV1Dto>>

    @GET("/api/v1/purchasing/purchases/{id}")
    suspend fun getPurchase(
        @Path("id") id: String,
    ): Response<ApiEnvelope<PurchaseDataV1Dto>>

    @POST("/api/v1/purchasing/purchases/{id}/void")
    suspend fun voidPurchase(
        @Path("id") id: String,
        @Body request: VoidPurchaseV1Request,
    ): Response<ApiEnvelope<PurchaseDataV1Dto>>

    // Payables
    @GET("/api/v1/purchasing/payables")
    suspend fun listPayables(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("supplierId") supplierId: String? = null,
        @Query("status") status: String? = null,
        @Query("dueFilter") dueFilter: String? = null,
        @Query("dueFrom") dueFrom: String? = null,
        @Query("dueTo") dueTo: String? = null,
        @Query("number") number: String? = null,
        @Query("search") search: String? = null,
    ): Response<ApiEnvelope<List<SupplierPayableV1Dto>>>

    @GET("/api/v1/purchasing/payables/summary/suppliers")
    suspend fun listPayableSupplierSummaries(): Response<ApiEnvelope<List<SupplierPayableSummaryV1Dto>>>

    @POST("/api/v1/purchasing/payables/opening-balance")
    suspend fun createOpeningBalance(
        @Body request: CreateStandalonePayableV1Request,
    ): Response<ApiEnvelope<SupplierPayableV1Dto>>

    @POST("/api/v1/purchasing/payables/adjustment")
    suspend fun createAdjustment(
        @Body request: CreateStandalonePayableV1Request,
    ): Response<ApiEnvelope<SupplierPayableV1Dto>>

    @GET("/api/v1/purchasing/payables/{id}")
    suspend fun getPayable(
        @Path("id") id: String,
    ): Response<ApiEnvelope<SupplierPayableV1Dto>>

    // Supplier Payments
    @POST("/api/v1/purchasing/supplier-payments")
    suspend fun createSupplierPayment(
        @Body request: CreateSupplierPaymentV1Request,
    ): Response<ApiEnvelope<SupplierPaymentV1Dto>>

    @POST("/api/v1/purchasing/supplier-payments/batch")
    suspend fun createBatchSupplierPayment(
        @Body request: CreateBatchSupplierPaymentV1Request,
    ): Response<ApiEnvelope<SupplierPaymentV1Dto>>

    @GET("/api/v1/purchasing/supplier-payments")
    suspend fun listSupplierPayments(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("supplierId") supplierId: String? = null,
        @Query("payableId") payableId: String? = null,
        @Query("method") method: String? = null,
        @Query("createdByUserId") createdByUserId: String? = null,
        @Query("entryType") entryType: String? = null,
        @Query("startDate") startDate: String? = null,
        @Query("endDate") endDate: String? = null,
        @Query("number") number: String? = null,
        @Query("search") search: String? = null,
    ): Response<ApiEnvelope<List<SupplierPaymentV1Dto>>>

    @GET("/api/v1/purchasing/supplier-payments/{id}")
    suspend fun getSupplierPayment(
        @Path("id") id: String,
    ): Response<ApiEnvelope<SupplierPaymentV1Dto>>

    @POST("/api/v1/purchasing/supplier-payments/{id}/reversal")
    suspend fun reverseSupplierPayment(
        @Path("id") id: String,
        @Body request: ReverseSupplierPaymentV1Request,
    ): Response<ApiEnvelope<SupplierPaymentV1Dto>>
}
