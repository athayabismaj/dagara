package id.dagara.app.data.remote.v1

import id.dagara.app.data.remote.ApiEnvelope
import java.math.BigDecimal
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Sinkronisasi offline `/api/v1/sync/…` (dagara-be docs/ARCHITECTURE.md §7).
 * Body dikirim apa adanya dari `sync_queue.payloadJson` (JSON yang dibekukan saat item dibuat)
 * sehingga payload & `clientGeneratedId` tidak pernah berubah antar-retry.
 */
interface SyncV1Api {
    @POST("/api/v1/sync/cash-sessions/open")
    suspend fun openCashSession(
        @Body body: RequestBody,
        @Header("X-Device-Id") deviceId: String,
    ): Response<ApiEnvelope<SyncResponseDataDto>>

    @POST("/api/v1/sync/cash-sessions/close")
    suspend fun closeCashSession(
        @Body body: RequestBody,
        @Header("X-Device-Id") deviceId: String,
    ): Response<ApiEnvelope<SyncResponseDataDto>>

    @POST("/api/v1/sync/cash-expenses")
    suspend fun cashExpense(
        @Body body: RequestBody,
        @Header("X-Device-Id") deviceId: String,
    ): Response<ApiEnvelope<SyncResponseDataDto>>

    @POST("/api/v1/sync/checkouts")
    suspend fun checkout(
        @Body body: RequestBody,
        @Header("X-Device-Id") deviceId: String,
    ): Response<ApiEnvelope<SyncResponseDataDto>>

    /** Pelanggan offline: `POST /customers` dengan `deviceId` + `clientGeneratedId` (200 = dedupe). */
    @POST("/api/v1/customers")
    suspend fun createCustomer(
        @Body body: RequestBody,
        @Header("X-Device-Id") deviceId: String,
    ): Response<ApiEnvelope<CustomerDataDto>>

    /** KASIR: hanya item perangkat & dirinya sendiri (tanpa payload mentah). */
    @GET("/api/v1/sync/reviews")
    suspend fun listReviews(
        @Header("X-Device-Id") deviceId: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 100,
        @Query("status") status: String? = null,
    ): Response<ApiEnvelope<List<CashierSyncReviewDto>>>

    /** OWNER: daftar antrean peninjauan sinkronisasi dengan payload & detail selisih. */
    @GET("/api/v1/sync/reviews")
    suspend fun listOwnerReviews(
        @Header("X-Device-Id") deviceId: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("status") status: String? = null,
        @Query("kind") kind: String? = null,
        @Query("cashierId") cashierId: String? = null,
        @Query("startDate") startDate: String? = null,
        @Query("endDate") endDate: String? = null,
    ): Response<ApiEnvelope<List<OwnerSyncReviewV1Dto>>>

    @GET("/api/v1/sync/reviews/{id}")
    suspend fun getOwnerReview(
        @Header("X-Device-Id") deviceId: String,
        @Path("id") id: String,
    ): Response<ApiEnvelope<OwnerSyncReviewV1Dto>>

    /** Mencatat kiriman apa adanya untuk semua jenis dan semua alasan; keputusan kedua dijawab 409. */
    @POST("/api/v1/sync/reviews/{id}/accept")
    suspend fun acceptReview(
        @Path("id") id: String,
        @Body request: AcceptSyncReviewV1Request,
    ): Response<ApiEnvelope<SyncReviewActionV1Dto>>

    @POST("/api/v1/sync/reviews/{id}/retry")
    suspend fun retryReview(
        @Path("id") id: String,
    ): Response<ApiEnvelope<SyncReviewActionV1Dto>>

    @POST("/api/v1/sync/reviews/{id}/accept-client-values")
    suspend fun acceptClientValues(
        @Path("id") id: String,
        @Body request: ResolveReviewNoteV1Request,
    ): Response<ApiEnvelope<SyncReviewActionV1Dto>>

    @POST("/api/v1/sync/reviews/{id}/accept-adjusted-time")
    suspend fun acceptAdjustedTime(
        @Path("id") id: String,
        @Body request: ResolveReviewNoteV1Request,
    ): Response<ApiEnvelope<SyncReviewActionV1Dto>>

    @POST("/api/v1/sync/reviews/{id}/dismiss")
    suspend fun dismissReview(
        @Path("id") id: String,
        @Body request: DismissSyncReviewV1Request,
    ): Response<ApiEnvelope<SyncReviewActionV1Dto>>
}

@Serializable
data class SyncEntityRefDto(
    val serverId: String? = null,
    val clientGeneratedId: String? = null,
)

@Serializable
data class SyncOpenCashSessionRequestDto(
    val clientGeneratedId: String,
    val openedAt: String,
    val openingCash: Long,
    val note: String? = null,
)

@Serializable
data class SyncCloseCashSessionRequestDto(
    val clientGeneratedId: String,
    val sessionRef: SyncEntityRefDto,
    val closedAt: String,
    val closingCash: Long,
    val clientExpectedCash: Long? = null,
    val note: String? = null,
)

@Serializable
data class SyncCashExpenseRequestDto(
    val clientGeneratedId: String,
    val sessionRef: SyncEntityRefDto,
    val occurredAt: String,
    val amount: Long,
    val category: String,
    val description: String,
)

@Serializable
data class SyncCheckoutItemRequestDto(
    val productId: String,
    /** Nama saat dijual, supaya pemilik mengenali barangnya di tinjauan walau produknya tidak ada di server. */
    val productName: String? = null,
    val unitId: String? = null,
    @Serializable(with = FlexibleDecimalSerializer::class) val qty: BigDecimal,
    val discountSource: String,
    val discount: CheckoutDiscountDto? = null,
    val grossAmount: Long,
    val discountAmount: Long,
    val subtotal: Long,
    val note: String? = null,
)

@Serializable
data class SyncCheckoutTotalsDto(
    val grossSubtotal: Long,
    val itemDiscountTotal: Long,
    val transactionDiscountAmount: Long = 0L,
    val taxableBase: Long,
    val taxAmount: Long,
    val roundingAmount: Long,
    val total: Long,
    val paidAmount: Long,
    val changeAmount: Long,
    val remainingAmount: Long,
)

@Serializable
data class SyncCheckoutRequestDto(
    val clientGeneratedId: String,
    val sessionRef: SyncEntityRefDto,
    val receiptNumber: String,
    val occurredAt: String,
    val customerRef: SyncEntityRefDto? = null,
    val items: List<SyncCheckoutItemRequestDto>,
    val transactionDiscount: CheckoutDiscountDto? = null,
    val paymentType: String,
    val payments: List<CheckoutPaymentRequestDto> = emptyList(),
    val totals: SyncCheckoutTotalsDto,
    val dueDays: Int? = null,
    val notes: String? = null,
)

@Serializable
data class SyncResponseDataDto(
    val syncStatus: String,
    val serverId: String? = null,
    val reviewId: String? = null,
    val sessionNumber: String? = null,
    val expenseNumber: String? = null,
    val receiptNumber: String? = null,
    val reasonCode: String? = null,
    val details: JsonObject? = null,
    val flags: List<String> = emptyList(),
    val serverExpectedCash: Long? = null,
    val clientExpectedCash: Long? = null,
    val difference: Long? = null,
    val serverTime: String? = null,
)

@Serializable
data class CashierSyncReviewDto(
    val id: String,
    val kind: String,
    val deviceId: String = "",
    val clientGeneratedId: String,
    val cashSessionId: String? = null,
    val reasonCode: String = "",
    val details: JsonObject? = null,
    val status: String,
    val resolutionNote: String? = null,
    val resolvedAt: String? = null,
    val resultingResourceId: String? = null,
    val createdAt: String = "",
)

@Serializable
data class OwnerSyncReviewV1Dto(
    val id: String,
    val kind: String,
    val deviceId: String = "",
    val clientGeneratedId: String = "",
    val cashierUserId: String = "",
    val cashierName: String = "",
    val cashSessionId: String? = null,
    val reasonCode: String = "",
    val details: JsonObject? = null,
    val payload: JsonObject? = null,
    val status: String = "PENDING",
    val resolutionNote: String? = null,
    val resolvedBy: String? = null,
    val resolvedByName: String? = null,
    val resolvedAt: String? = null,
    val resultingResourceId: String? = null,
    val createdAt: String = "",
    /** Hanya pada `CHECKOUT`. */
    val saleSummary: OfflineSaleSummaryV1Dto? = null,
)

/** Isi penjualan yang masih terbaca; nominal yang tidak terbaca bernilai 0. */
@Serializable
data class OfflineSaleSummaryV1Dto(
    val receiptNumber: String? = null,
    val occurredAt: String? = null,
    val paymentType: String? = null,
    val customerName: String? = null,
    val total: Long = 0L,
    val paidAmount: Long = 0L,
    val changeAmount: Long = 0L,
    val remainingAmount: Long = 0L,
    val notes: String? = null,
    val payments: List<OfflineSalePaymentV1Dto> = emptyList(),
    val items: List<OfflineSaleItemV1Dto> = emptyList(),
)

@Serializable
data class OfflineSalePaymentV1Dto(
    val method: String = "",
    val amount: Long = 0L,
    val reference: String? = null,
)

@Serializable
data class OfflineSaleItemV1Dto(
    val productId: String = "",
    val productName: String? = null,
    val productFound: Boolean = false,
    val unitSymbol: String? = null,
    val qty: String = "",
    val grossAmount: Long = 0L,
    val discountAmount: Long = 0L,
    val subtotal: Long = 0L,
    val note: String? = null,
)

/** [customerId] hanya dikirim setelah server memintanya; selain itu server menolaknya (400). */
@Serializable
data class AcceptSyncReviewV1Request(
    val note: String,
    val customerId: String? = null,
)

@Serializable
data class ResolveReviewNoteV1Request(
    val note: String,
)

@Serializable
data class DismissSyncReviewV1Request(
    val reason: String,
)

@Serializable
data class SyncReviewCashImpactV1Dto(
    val cashSalesImpact: Long = 0L,
    val cashExpenseImpact: Long = 0L,
    val netCashImpact: Long = 0L,
    val note: String = "",
)

@Serializable
data class SyncReviewActionV1Dto(
    val review: OwnerSyncReviewV1Dto,
    val resultingResourceId: String? = null,
    val flags: List<String> = emptyList(),
    val cashImpact: SyncReviewCashImpactV1Dto? = null,
    val receiptNumber: String? = null,
    val originalReceiptNumber: String? = null,
    val recoveredSessionNumber: String? = null,
)
