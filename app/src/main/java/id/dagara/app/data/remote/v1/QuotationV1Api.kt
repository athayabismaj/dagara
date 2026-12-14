package id.dagara.app.data.remote.v1

import id.dagara.app.data.remote.ApiEnvelope
import java.math.BigDecimal
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Penawaran RAB `/api/v1/sales/quotations` (KASIR hanya melihat miliknya). Konversi ke transaksi
 * TIDAK lewat endpoint status: checkout membawa `quotationId` dan server menandai CONVERTED atomik.
 */
interface QuotationV1Api {
    @GET("/api/v1/sales/quotations")
    suspend fun list(
        @Query("page") page: Int,
        @Query("limit") limit: Int,
        @Query("status") status: String? = null,
        @Query("startDate") startDate: String? = null,
        @Query("endDate") endDate: String? = null,
        @Query("search") search: String? = null,
    ): Response<ApiEnvelope<List<QuotationV1Dto>>>

    @POST("/api/v1/sales/quotations")
    suspend fun create(@Body request: CreateQuotationV1RequestDto): Response<ApiEnvelope<QuotationV1Dto>>

    @GET("/api/v1/sales/quotations/{id}")
    suspend fun detail(@Path("id") id: String): Response<ApiEnvelope<QuotationV1Dto>>

    /** Hanya `SENT` atau `CANCELLED`. */
    @PATCH("/api/v1/sales/quotations/{id}/status")
    suspend fun updateStatus(
        @Path("id") id: String,
        @Body request: UpdateQuotationStatusV1RequestDto,
    ): Response<ApiEnvelope<QuotationV1Dto>>
}

@Serializable
data class CreateQuotationV1RequestDto(
    val customerId: String? = null,
    val customerName: String? = null,
    val items: List<CheckoutItemRequestDto>,
    val transactionDiscount: CheckoutDiscountDto? = null,
    val validDays: Int = 14,
    val notes: String? = null,
)

@Serializable
data class UpdateQuotationStatusV1RequestDto(val status: String)

/** `QuotationSummaryData` (list) / `QuotationDetailData` (detail, + item & pajak). */
@Serializable
data class QuotationV1Dto(
    val id: String,
    val quotationNumber: String = "",
    val createdBy: String = "",
    val createdByName: String? = null,
    val customerId: String? = null,
    val customerName: String? = null,
    val status: String = "",
    val storedStatus: String? = null,
    val validUntil: String? = null,
    val grossSubtotal: Long = 0,
    val totalDiscount: Long = 0,
    val taxAmount: Long = 0,
    val total: Long = 0,
    val convertedTransactionId: String? = null,
    val convertedReceiptNumber: String? = null,
    val convertedAt: String? = null,
    val notes: String? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
    val itemDiscountTotal: Long = 0,
    val transactionDiscountType: String? = null,
    @Serializable(with = FlexibleDecimalSerializer::class) val transactionDiscountValue: BigDecimal = BigDecimal.ZERO,
    val transactionDiscountAmount: Long = 0,
    val taxEnabled: Boolean = false,
    val taxMode: String? = null,
    @Serializable(with = FlexibleDecimalSerializer::class) val taxRate: BigDecimal = BigDecimal.ZERO,
    val taxLabel: String? = null,
    val taxableBase: Long = 0,
    val items: List<QuotationItemV1Dto> = emptyList(),
)

@Serializable
data class QuotationItemV1Dto(
    val id: String = "",
    val productId: String,
    val productName: String = "",
    val unitId: String = "",
    val unitSymbol: String = "",
    @Serializable(with = FlexibleDecimalSerializer::class) val quantity: BigDecimal = BigDecimal.ZERO,
    val unitPrice: Long = 0,
    val grossAmount: Long = 0,
    val discountSource: String = "NONE",
    val discountType: String? = null,
    @Serializable(with = FlexibleDecimalSerializer::class) val discountValue: BigDecimal = BigDecimal.ZERO,
    val discountAmount: Long = 0,
    val subtotal: Long = 0,
    val note: String? = null,
)
