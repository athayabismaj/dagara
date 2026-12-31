package id.dagara.app.data.remote.v1

import id.dagara.app.data.model.ReassignTerminalRequestDto
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.TerminalV1Dto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit `/api/v1` untuk alur kasir online (Fase 11b-1).
 * `X-Device-Id` juga dipasang global oleh `AuthInterceptor`; endpoint yang mewajibkannya
 * tetap mengirim header eksplisit agar kontraknya terlihat.
 */
interface TerminalV1Api {
    @GET("/api/v1/terminals/me")
    suspend fun getMyTerminal(
        @Header("X-Device-Id") deviceId: String,
        @Query("deviceId") deviceIdQuery: String? = null,
    ): Response<ApiEnvelope<TerminalV1Dto?>>

    @POST("/api/v1/terminals")
    suspend fun registerTerminal(@Body request: CreateTerminalRequestDto): Response<ApiEnvelope<TerminalV1Dto>>

    @GET("/api/v1/terminals")
    suspend fun listTerminals(): Response<ApiEnvelope<List<TerminalV1Dto>>>

    @PUT("/api/v1/terminals/{code}")
    suspend fun updateTerminal(
        @Path("code") code: String,
        @Body request: UpdateTerminalV1RequestDto,
    ): Response<ApiEnvelope<TerminalV1Dto>>

    @PUT("/api/v1/terminals/{code}/reassign")
    suspend fun reassignTerminal(
        @Path("code") code: String,
        @Body request: ReassignTerminalRequestDto,
    ): Response<ApiEnvelope<ReassignTerminalV1Dto>>

    @GET("/api/v1/terminals/{code}/device-history")
    suspend fun getTerminalDeviceHistory(
        @Path("code") code: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
    ): Response<ApiEnvelope<List<TerminalDeviceHistoryV1Dto>>>
}

interface CatalogV1Api {
    @GET("/api/v1/inventory/products")
    suspend fun listProducts(
        @Query("page") page: Int,
        @Query("limit") limit: Int,
        @Query("updatedSince") updatedSince: String? = null,
        @Query("isActive") isActive: Boolean? = null,
    ): Response<ApiEnvelope<List<ProductDataDto>>>

    @GET("/api/v1/inventory/categories")
    suspend fun listCategories(
        @Query("page") page: Int,
        @Query("limit") limit: Int,
        @Query("updatedSince") updatedSince: String? = null,
        @Query("isActive") isActive: Boolean? = null,
    ): Response<ApiEnvelope<List<CategoryDataDto>>>

    @GET("/api/v1/inventory/units")
    suspend fun listUnits(
        @Query("page") page: Int,
        @Query("limit") limit: Int,
        @Query("updatedSince") updatedSince: String? = null,
        @Query("isActive") isActive: Boolean? = null,
    ): Response<ApiEnvelope<List<UnitDataDto>>>

    @GET("/api/v1/customers")
    suspend fun listCustomers(
        @Query("page") page: Int,
        @Query("limit") limit: Int,
        @Query("updatedSince") updatedSince: String? = null,
        @Query("isActive") isActive: Boolean? = null,
        @Query("search") search: String? = null,
    ): Response<ApiEnvelope<List<CustomerDataDto>>>

    /** KASIR & OWNER. */
    @GET("/api/v1/customers/{id}")
    suspend fun getCustomer(@Path("id") id: String): Response<ApiEnvelope<CustomerDataDto>>

    @POST("/api/v1/customers")
    suspend fun createCustomer(
        @Body request: CreateCustomerRequestDto,
        @Header("X-Device-Id") deviceId: String? = null,
    ): Response<ApiEnvelope<CustomerDataDto>>

    @PUT("/api/v1/customers/{id}")
    suspend fun updateCustomer(
        @Path("id") id: String,
        @Body request: UpdateCustomerV1RequestDto,
    ): Response<ApiEnvelope<CustomerDataDto>>

    @DELETE("/api/v1/customers/{id}")
    suspend fun deleteCustomer(@Path("id") id: String): Response<Unit>

    @PATCH("/api/v1/customers/{id}/activate")
    suspend fun activateCustomer(@Path("id") id: String): Response<ApiEnvelope<CustomerDataDto>>

    @GET("/api/v1/inventory/stock")
    suspend fun listStock(
        @Query("page") page: Int,
        @Query("limit") limit: Int,
        @Query("search") search: String? = null,
        @Query("isActive") isActive: Boolean? = null,
        @Query("updatedSince") updatedSince: String? = null,
    ): Response<ApiEnvelope<List<StockLevelCashierDto>>>
}

interface CashSessionV1Api {
    @GET("/api/v1/sales/cash-sessions")
    suspend fun list(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("status") status: String? = null,
        @Query("cashierId") cashierId: String? = null,
        @Query("terminalId") terminalId: String? = null,
        @Query("startDate") startDate: String? = null,
        @Query("endDate") endDate: String? = null,
        @Query("sessionNumber") sessionNumber: String? = null,
        @Query("search") search: String? = null,
    ): Response<ApiEnvelope<List<CashSessionDto>>>

    @GET("/api/v1/sales/cash-sessions/active")
    suspend fun getActive(): Response<ApiEnvelope<CashSessionDto?>>

    /** Satu-satunya jalur yang memeriksa jam buka toko. */
    @POST("/api/v1/sales/cash-sessions/open")
    suspend fun open(
        @Body request: OpenCashSessionRequestDto,
        @Header("X-Device-Id") deviceId: String,
    ): Response<ApiEnvelope<CashSessionDto>>

    @GET("/api/v1/sales/cash-sessions/{id}")
    suspend fun get(@Path("id") id: String): Response<ApiEnvelope<CashSessionDto>>

    @GET("/api/v1/sales/cash-sessions/{id}/summary")
    suspend fun summary(@Path("id") id: String): Response<ApiEnvelope<CashSessionSummaryDto>>

    @POST("/api/v1/sales/cash-sessions/{id}/force-close")
    suspend fun forceClose(
        @Path("id") id: String,
        @Body request: id.dagara.app.data.remote.v1.ForceCloseCashSessionV1RequestDto,
    ): Response<ApiEnvelope<CashSessionDto>>

    @POST("/api/v1/sales/cash-sessions/{id}/expenses")
    suspend fun createExpense(
        @Path("id") id: String,
        @Body request: CreateCashExpenseRequestDto,
        @Header("X-Device-Id") deviceId: String,
    ): Response<ApiEnvelope<CashExpenseDto>>

    @GET("/api/v1/sales/cash-sessions/{id}/expenses")
    suspend fun listExpenses(
        @Path("id") id: String,
        @Query("includeVoided") includeVoided: Boolean? = null,
    ): Response<ApiEnvelope<List<CashExpenseDto>>>

    @POST("/api/v1/sales/cash-sessions/{id}/expenses/{entryId}/void")
    suspend fun voidExpense(
        @Path("id") id: String,
        @Path("entryId") entryId: String,
        @Body request: VoidCashEntryRequestDto,
    ): Response<ApiEnvelope<CashExpenseDto>>

    @POST("/api/v1/sales/cash-sessions/{id}/cash-ins")
    suspend fun createCashIn(
        @Path("id") id: String,
        @Body request: CreateCashExpenseRequestDto,
        @Header("X-Device-Id") deviceId: String,
    ): Response<ApiEnvelope<CashInDto>>

    @GET("/api/v1/sales/cash-sessions/{id}/cash-ins")
    suspend fun listCashIns(
        @Path("id") id: String,
        @Query("includeVoided") includeVoided: Boolean? = null,
    ): Response<ApiEnvelope<List<CashInDto>>>

    @POST("/api/v1/sales/cash-sessions/{id}/cash-ins/{entryId}/void")
    suspend fun voidCashIn(
        @Path("id") id: String,
        @Path("entryId") entryId: String,
        @Body request: VoidCashEntryRequestDto,
    ): Response<ApiEnvelope<CashInDto>>

    @GET("/api/v1/sales/cash-expenses")
    suspend fun listCrossSessionExpenses(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("startDate") startDate: String? = null,
        @Query("endDate") endDate: String? = null,
        @Query("cashierId") cashierId: String? = null,
        @Query("terminalId") terminalId: String? = null,
        @Query("sessionId") sessionId: String? = null,
        @Query("category") category: String? = null,
        @Query("expenseNumber") expenseNumber: String? = null,
        @Query("search") search: String? = null,
        @Query("includeVoided") includeVoided: Boolean? = null,
    ): Response<ApiEnvelope<List<CashExpenseListItemDto>>>
}

interface CheckoutV1Api {
    @POST("/api/v1/sales/checkout/preview")
    suspend fun preview(@Body request: CheckoutPreviewRequestDto): Response<ApiEnvelope<CheckoutPreviewDto>>

    @POST("/api/v1/sales/checkout")
    suspend fun checkout(
        @Body request: CheckoutRequestDto,
        @Header("X-Device-Id") deviceId: String,
    ): Response<ApiEnvelope<CashierTransactionDto>>

    @GET("/api/v1/sales/receipt-sequence/next")
    suspend fun receiptSequenceNext(
        @Header("X-Device-Id") deviceId: String,
        @Query("date") date: String? = null,
    ): Response<ApiEnvelope<ReceiptSequenceDto>>

    @GET("/api/v1/sales/approvers")
    suspend fun listApprovers(): Response<ApiEnvelope<List<ApproverOptionDto>>>

    @POST("/api/v1/sales/manager-approvals")
    suspend fun createManagerApproval(
        @Body request: CreateManagerApprovalRequestDto,
        @Header("X-Device-Id") deviceId: String,
    ): Response<ApiEnvelope<ManagerApprovalDto>>
}

interface TransactionV1Api {
    @GET("/api/v1/sales/transactions")
    suspend fun list(
        @Query("page") page: Int,
        @Query("limit") limit: Int,
        @Query("search") search: String? = null,
        @Query("status") status: String? = null,
        @Query("paymentMethod") paymentMethod: String? = null,
        @Query("cashierId") cashierId: String? = null,
        @Query("customerId") customerId: String? = null,
        @Query("sessionId") sessionId: String? = null,
        @Query("startDate") startDate: String? = null,
        @Query("endDate") endDate: String? = null,
        @Query("includeItems") includeItems: Boolean? = null,
        @Query("flags") flags: List<String>? = null,
        @Query("sort") sort: String? = null,
        @Query("includeSummary") includeSummary: Boolean? = null,
    ): Response<ApiEnvelope<List<CashierTransactionDto>>>

    @GET("/api/v1/sales/transactions/{id}")
    suspend fun detail(@Path("id") id: String): Response<ApiEnvelope<CashierTransactionDto>>

    @GET("/api/v1/sales/transactions/by-receipt/{receiptNumber}")
    suspend fun byReceipt(@Path("receiptNumber") receiptNumber: String): Response<ApiEnvelope<CashierTransactionDto>>

    /** OWNER langsung; KASIR hanya transaksi miliknya di sesi OPEN + approval VOID_TRANSACTION. */
    @POST("/api/v1/sales/transactions/{id}/void")
    suspend fun void(
        @Path("id") id: String,
        @Body request: VoidTransactionV1RequestDto,
    ): Response<ApiEnvelope<TransactionVoidV1Dto>>

    /** Refund penuh; KASIR wajib sesi OPEN + approval REFUND_TRANSACTION. */
    @POST("/api/v1/sales/transactions/{id}/refund")
    suspend fun refund(
        @Path("id") id: String,
        @Body request: RefundTransactionV1RequestDto,
    ): Response<ApiEnvelope<TransactionRefundV1Dto>>
}
