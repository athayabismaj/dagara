package com.tbterminal.app.data.remote.v1

import com.tbterminal.app.data.remote.ApiEnvelope
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Piutang `/api/v1/receivables` & `/api/v1/receivable-payments` (Fase 11b-2).
 * `POST /receivable-payments` menggantikan `/sales/transactions/{id}/pay`; tunai masuk laci
 * sesi kas OPEN milik penerima (`409 SESSION_NOT_OPEN` bila belum ada).
 */
interface ReceivableV1Api {
    @GET("/api/v1/receivables")
    suspend fun list(
        @Query("page") page: Int,
        @Query("limit") limit: Int,
        @Query("customerId") customerId: String? = null,
        @Query("status") status: String? = null,
        @Query("dueFilter") dueFilter: String? = null,
        @Query("dueFrom") dueFrom: String? = null,
        @Query("dueTo") dueTo: String? = null,
        @Query("search") search: String? = null,
    ): Response<ApiEnvelope<List<ReceivableV1Dto>>>

    @GET("/api/v1/receivables/summary/customers")
    suspend fun customerSummaries(): Response<ApiEnvelope<List<CustomerReceivableSummaryV1Dto>>>

    @GET("/api/v1/receivables/{id}")
    suspend fun detail(@Path("id") id: String): Response<ApiEnvelope<ReceivableV1Dto>>

    @POST("/api/v1/receivables/opening-balance")
    suspend fun createOpeningBalance(
        @Body request: CreateStandaloneReceivableV1RequestDto,
    ): Response<ApiEnvelope<ReceivableV1Dto>>

    @POST("/api/v1/receivables/adjustment")
    suspend fun createAdjustment(
        @Body request: CreateStandaloneReceivableV1RequestDto,
    ): Response<ApiEnvelope<ReceivableV1Dto>>

    @POST("/api/v1/receivable-payments")
    suspend fun createPayment(@Body request: CreateReceivablePaymentV1RequestDto): Response<ApiEnvelope<ReceivablePaymentV1Dto>>

    @POST("/api/v1/receivable-payments/{id}/reversal")
    suspend fun reversePayment(
        @Path("id") id: String,
        @Body request: ReverseReceivablePaymentV1RequestDto,
    ): Response<ApiEnvelope<ReceivablePaymentV1Dto>>

    @GET("/api/v1/receivable-payments")
    suspend fun listPayments(
        @Query("page") page: Int,
        @Query("limit") limit: Int,
        @Query("dateFrom") dateFrom: String? = null,
        @Query("dateTo") dateTo: String? = null,
        @Query("method") method: String? = null,
        @Query("receivedByUserId") receivedByUserId: String? = null,
        @Query("customerId") customerId: String? = null,
        @Query("receivableId") receivableId: String? = null,
    ): Response<ApiEnvelope<List<ReceivablePaymentV1Dto>>>

    @GET("/api/v1/receivable-payments/{id}/receipt")
    suspend fun paymentReceipt(@Path("id") id: String): Response<ApiEnvelope<ReceivablePaymentReceiptV1Dto>>
}

@Serializable
data class ReceivableV1Dto(
    val id: String,
    val receivableNumber: String? = null,
    val customerId: String = "",
    val customerCode: String = "",
    val customerName: String = "",
    val customerPhone: String? = null,
    val transactionId: String? = null,
    val receiptNumber: String? = null,
    val source: String = "SALE",
    val amount: Long = 0,
    val paidAmount: Long = 0,
    val remainingAmount: Long = 0,
    val status: String = "",
    val debtDate: String = "",
    val dueDate: String = "",
    val isOverdue: Boolean = false,
    val legacyInvoiceNumber: String? = null,
    val notes: String? = null,
    val isActive: Boolean = true,
    val createdAt: String = "",
    val payments: List<ReceivablePaymentV1Dto> = emptyList(),
)

@Serializable
data class CustomerReceivableSummaryV1Dto(
    val customerId: String,
    val customerCode: String = "",
    val customerName: String = "",
    val customerPhone: String? = null,
    val isContractor: Boolean = false,
    val creditLimit: Long = 0,
    val totalAmount: Long = 0,
    val totalPaid: Long = 0,
    val outstandingAmount: Long = 0,
    val overdueAmount: Long = 0,
    val unpaidCount: Long = 0,
    val overdueCount: Long = 0,
    val earliestDueDate: String? = null,
)

@Serializable
data class CreateStandaloneReceivableV1RequestDto(
    val customerId: String,
    val amount: Long,
    val debtDate: String,
    val dueDate: String,
    val legacyInvoiceNumber: String? = null,
    val reference: String? = null,
    val notes: String? = null,
)

@Serializable
data class ReverseReceivablePaymentV1RequestDto(
    val idempotencyKey: String,
    val reason: String,
)

@Serializable
data class CreateReceivablePaymentV1RequestDto(
    val idempotencyKey: String,
    val receivableId: String,
    val amount: Long,
    val method: String,
    val reference: String? = null,
    val notes: String? = null,
)

@Serializable
data class ReceivablePaymentV1Dto(
    val id: String,
    val paymentNumber: String = "",
    val receivableId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val receivableSource: String = "SALE",
    val transactionId: String? = null,
    val transactionReceiptNumber: String? = null,
    val entryType: String = "PAYMENT",
    val reversesPaymentId: String? = null,
    val isReversed: Boolean = false,
    val amount: Long = 0,
    val method: String = "",
    val cashLocation: String? = null,
    val cashSessionId: String? = null,
    val balanceBefore: Long = 0,
    val balanceAfter: Long = 0,
    val statusAfter: String = "",
    val paidAt: String = "",
    val receivedByUserId: String = "",
    val receivedByName: String = "",
    val reference: String? = null,
    val notes: String? = null,
    val createdAt: String = "",
)

@Serializable
data class ReceivablePaymentReceiptV1Dto(
    val payment: ReceivablePaymentV1Dto,
    val receivableRemaining: Long? = null,
)
