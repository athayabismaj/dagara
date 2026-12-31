package id.dagara.app.data.remote.v1

import java.math.BigDecimal
import kotlinx.serialization.Serializable

/*
 * DTO `/api/v1` untuk alur kasir online (Fase 11b-1), mengikuti
 * dagara-be/docs/openapi/v1.yaml. Uang = rupiah bulat Long; qty/desimal = BigDecimal
 * (diterima sebagai string atau angka, lihat [FlexibleDecimalSerializer]).
 */

// region terminal

@Serializable
data class CreateTerminalRequestDto(
    val terminalCode: String,
    val deviceId: String,
    val label: String? = null,
    val outletId: String? = null,
)

@Serializable
data class UpdateTerminalV1RequestDto(
    val label: String? = null,
    val isActive: Boolean? = null,
)

@Serializable
data class ReassignTerminalV1Dto(
    val terminal: id.dagara.app.data.remote.dto.TerminalV1Dto,
    val previousDeviceId: String? = null,
    val warning: String = "",
)

@Serializable
data class TerminalDeviceHistoryV1Dto(
    val id: String,
    val terminalId: String,
    val terminalCode: String,
    val deviceId: String,
    val validFrom: String,
    val validTo: String? = null,
    val changedBy: String? = null,
    val changedByName: String? = null,
    val createdAt: String,
)

// endregion

// region catalog

@Serializable
data class ProductPriceTierDto(
    val id: String? = null,
    @Serializable(with = FlexibleDecimalSerializer::class) val minQty: BigDecimal,
    val unitPrice: Long,
)

@Serializable
data class ProductDataDto(
    val id: String,
    val categoryId: String = "",
    val categoryName: String = "",
    val baseUnitId: String = "",
    val baseUnitName: String = "",
    val baseUnitSymbol: String = "",
    val sku: String = "",
    val name: String,
    val priceRetail: Long = 0L,
    val priceContractor: Long = 0L,
    val catalogDiscountType: String? = null,
    val catalogDiscountValue: String? = null,
    @Serializable(with = FlexibleDecimalSerializer::class) val minStock: BigDecimal = BigDecimal.ZERO,
    val secondaryUnitId: String? = null,
    val secondaryUnitName: String? = null,
    val secondaryUnitSymbol: String? = null,
    val secondaryUnitFactor: String? = null,
    val photoUrl: String? = null,
    val isActive: Boolean = true,
    val priceTiers: List<ProductPriceTierDto> = emptyList(),
    val createdAt: String = "",
    val updatedAt: String = "",
)

@Serializable
data class CategoryDataDto(
    val id: String,
    val name: String,
    val isActive: Boolean = true,
    /** Jumlah produk (aktif + nonaktif) yang memakai kategori ini; `null` bila server lama belum mengirimnya. */
    val productCount: Long? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
)

@Serializable
data class UnitDataDto(
    val id: String,
    val name: String,
    val symbol: String = "",
    val isActive: Boolean = true,
    /** Jumlah produk yang memakai satuan ini (dasar atau kedua, tiap produk sekali); `null` bila server lama. */
    val productCount: Long? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
)

@Serializable
data class CustomerDataDto(
    val id: String,
    val code: String = "",
    val name: String,
    val phone: String? = null,
    val address: String? = null,
    val isContractor: Boolean = false,
    val creditLimit: Long = 0L,
    val paymentTermDays: Int = 0,
    val outstandingAmount: Long = 0L,
    val isActive: Boolean = true,
    val createdAt: String = "",
    val updatedAt: String = "",
)

@Serializable
data class CreateCustomerRequestDto(
    val name: String,
    val phone: String? = null,
    val address: String? = null,
    val isContractor: Boolean = false,
    val creditLimit: Long? = null,
    val paymentTermDays: Int? = null,
    val deviceId: String? = null,
    val clientGeneratedId: String? = null,
)

@Serializable
data class UpdateCustomerV1RequestDto(
    val name: String,
    val phone: String? = null,
    val address: String? = null,
    val isContractor: Boolean,
    val creditLimit: Long,
    val paymentTermDays: Int,
)

@Serializable
data class StockLevelCashierDto(
    val outletId: String = "",
    val productId: String,
    val sku: String = "",
    val productName: String = "",
    val categoryId: String = "",
    val categoryName: String = "",
    val baseUnitId: String = "",
    val baseUnitName: String = "",
    val baseUnitSymbol: String = "",
    @Serializable(with = FlexibleDecimalSerializer::class) val minStock: BigDecimal = BigDecimal.ZERO,
    val priceRetail: Long = 0L,
    val priceContractor: Long = 0L,
    val isActive: Boolean = true,
    @Serializable(with = FlexibleDecimalSerializer::class) val quantity: BigDecimal = BigDecimal.ZERO,
    val version: Long = 0L,
    val lowStock: Boolean = false,
    val updatedAt: String? = null,
    /** Hanya dikirim server kepada pemilik. */
    val avgCost: Long? = null,
)

// endregion

// region cash session

@Serializable
data class CashSessionDto(
    val id: String,
    val sessionNumber: String = "",
    val outletId: String = "",
    val outletName: String = "",
    val terminalId: String = "",
    val terminalCode: String = "",
    val cashierUserId: String = "",
    val cashierName: String = "",
    val status: String = "OPEN",
    val openedAt: String = "",
    val closedAt: String? = null,
    val openingCash: Long = 0L,
    val expectedCash: Long = 0L,
    val closingCash: Long? = null,
    val difference: Long? = null,
    val totalCashSales: Long = 0L,
    val totalExpenses: Long = 0L,
    /** Hanya cicilan piutang tunai; kas masuk yang dicatat kasir ada di [totalManualCashIn]. */
    val totalCashInReceivable: Long = 0L,
    val totalManualCashIn: Long = 0L,
    val totalCashOutReversal: Long = 0L,
    val transactionCount: Long? = null,
    val totalSales: Long? = null,
    val totalNonCashSales: Long? = null,
    val netCashSales: Long? = null,
    val voidedCount: Long? = null,
    val openingNote: String? = null,
    val closingNote: String? = null,
    val closedByUserId: String? = null,
    val closedByName: String? = null,
    val closeMode: String? = null,
    val deviceId: String? = null,
    val hasPendingReviews: Boolean = false,
    val recovered: Boolean = false,
    /** Kosong dari server lama: dianggap sudah dihitung. */
    val cashCounted: Boolean? = null,
    val openedOutsideHours: Boolean = false,
    val outsideHoursPermit: OutsideHoursPermitDto? = null,
    val outsideHoursTransactionCount: Long = 0L,
    val createdAt: String = "",
    val updatedAt: String = "",
)

/** [note] tidak dikirim aplikasi ini; isinya ikut menjadi sidik kiriman, jadi harus sama saat diulang. */
@Serializable
data class OpenCashSessionRequestDto(
    val idempotencyKey: String,
    val openingCash: Long,
    val note: String? = null,
    val managerApprovalId: String? = null,
)

@Serializable
data class OutsideHoursPermitDto(
    val id: String,
    val approvedByName: String = "",
)

/** Perubahan kas seharusnya setelah shift ditutup; [trigger] `checkout_sync`, `expense_sync`, `cash_in_sync`, atau `receivable_payment`. */
@Serializable
data class CashSessionAdjustmentDto(
    val changedAt: String = "",
    val actorName: String? = null,
    val trigger: String = "",
    val expectedCashBefore: Long = 0L,
    val expectedCashAfter: Long = 0L,
    val differenceBefore: Long = 0L,
    val differenceAfter: Long = 0L,
)

/** Kas keluar offline yang melebihi uang di laci saat kejadiannya; [shortfall] bagian yang tidak tertutup. */
@Serializable
data class OverdrawnExpenseDto(
    val expenseId: String,
    val expenseNumber: String = "",
    val amount: Long = 0L,
    val occurredAt: String = "",
    val shortfall: Long = 0L,
)

/** Catatan kas yang dibatalkan kasir; nominalnya tidak masuk total mana pun. */
@Serializable
data class CashEntryVoidDto(
    val reason: String = "",
    val voidedAt: String = "",
    val voidedByName: String = "",
)

@Serializable
data class CashSessionSummaryDto(
    val sessionId: String,
    val sessionNumber: String = "",
    val status: String = "OPEN",
    val outletId: String = "",
    val outletName: String = "",
    val terminalId: String = "",
    val terminalCode: String = "",
    val cashierUserId: String = "",
    val cashierName: String = "",
    val openedAt: String = "",
    val closedAt: String? = null,
    val openingCash: Long = 0L,
    val totalCashSales: Long = 0L,
    /** Hanya cicilan piutang tunai; kas masuk yang dicatat kasir ada di [totalManualCashIn]. */
    val totalCashInReceivable: Long = 0L,
    val totalManualCashIn: Long = 0L,
    val totalExpenses: Long = 0L,
    val totalCashOutReversal: Long = 0L,
    val transactionCount: Long? = null,
    val totalSales: Long? = null,
    val totalNonCashSales: Long? = null,
    val netCashSales: Long? = null,
    val voidedCount: Long? = null,
    val expectedCash: Long = 0L,
    val closingCash: Long? = null,
    val difference: Long? = null,
    val hasPendingReviews: Boolean = false,
    val recovered: Boolean = false,
    val cashCounted: Boolean? = null,
    val expenseCount: Long = 0L,
    val overdrawnExpenses: List<OverdrawnExpenseDto> = emptyList(),
    val adjustmentsAfterClose: List<CashSessionAdjustmentDto> = emptyList(),
)

@Serializable
data class ForceCloseCashSessionV1RequestDto(
    val closingCash: Long,
    val note: String? = null,
)

/** Kas keluar dan kas masuk memakai isi yang sama. */
@Serializable
data class CreateCashExpenseRequestDto(
    val idempotencyKey: String,
    val amount: Long,
    val category: String,
    val description: String,
)

@Serializable
data class CashExpenseDto(
    val id: String,
    val expenseNumber: String = "",
    val cashSessionId: String = "",
    val amount: Long = 0L,
    val category: String = "",
    val description: String = "",
    val occurredAt: String = "",
    val createdBy: String = "",
    val createdByName: String = "",
    val deviceId: String? = null,
    val createdAt: String = "",
    val void: CashEntryVoidDto? = null,
)

@Serializable
data class CashInDto(
    val id: String,
    val cashInNumber: String = "",
    val cashSessionId: String = "",
    val amount: Long = 0L,
    val category: String = "",
    val description: String = "",
    val occurredAt: String = "",
    val createdAt: String = "",
    val void: CashEntryVoidDto? = null,
)

@Serializable
data class VoidCashEntryRequestDto(val idempotencyKey: String, val reason: String)

@Serializable
data class CashExpenseListItemDto(
    val id: String,
    val expenseNumber: String = "",
    val cashSessionId: String = "",
    val amount: Long = 0L,
    val category: String = "",
    val description: String = "",
    val occurredAt: String = "",
    val createdBy: String = "",
    val createdByName: String = "",
    val deviceId: String? = null,
    val createdAt: String = "",
    val void: CashEntryVoidDto? = null,
    val sessionNumber: String = "",
    val outletId: String = "",
    val outletName: String = "",
    val terminalId: String = "",
    val terminalCode: String = "",
    val cashierUserId: String = "",
    val cashierName: String = "",
)

// endregion

// region checkout

@Serializable
data class CheckoutDiscountDto(
    val type: String,
    @Serializable(with = FlexibleDecimalSerializer::class) val value: BigDecimal,
)

@Serializable
data class CheckoutItemRequestDto(
    val productId: String,
    val unitId: String? = null,
    @Serializable(with = FlexibleDecimalSerializer::class) val qty: BigDecimal,
    val discount: CheckoutDiscountDto? = null,
    val note: String? = null,
)

@Serializable
data class CheckoutPaymentRequestDto(
    val method: String,
    val amount: Long,
    val reference: String? = null,
)

@Serializable
data class CheckoutPreviewRequestDto(
    val quotationId: String? = null,
    val customerId: String? = null,
    val items: List<CheckoutItemRequestDto>,
    val transactionDiscount: CheckoutDiscountDto? = null,
    val paymentType: String? = null,
    val hasCashPayment: Boolean = false,
)

@Serializable
data class CheckoutRequestDto(
    val idempotencyKey: String,
    val receiptNumber: String,
    val receiptIssuedAt: String,
    val quotationId: String? = null,
    val customerId: String? = null,
    val items: List<CheckoutItemRequestDto>,
    val transactionDiscount: CheckoutDiscountDto? = null,
    val paymentType: String,
    val payments: List<CheckoutPaymentRequestDto> = emptyList(),
    val dueDays: Int? = null,
    val notes: String? = null,
    val expectedTotal: Long? = null,
    val checkoutAttemptId: String? = null,
    val managerApprovalId: String? = null,
)

@Serializable
data class CheckoutPreviewItemDto(
    val productId: String = "",
    val productName: String = "",
    val unitId: String = "",
    val unitSymbol: String = "",
    @Serializable(with = FlexibleDecimalSerializer::class) val unitFactor: BigDecimal = BigDecimal.ONE,
    @Serializable(with = FlexibleDecimalSerializer::class) val quantity: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = FlexibleDecimalSerializer::class) val baseQuantity: BigDecimal = BigDecimal.ZERO,
    val baseUnitPrice: Long = 0L,
    val unitPrice: Long = 0L,
    val grossAmount: Long = 0L,
    val discountSource: String = "NONE",
    val discountType: String? = null,
    @Serializable(with = FlexibleDecimalSerializer::class) val discountValue: BigDecimal = BigDecimal.ZERO,
    val discountAmount: Long = 0L,
    val subtotal: Long = 0L,
    val note: String? = null,
    val unitCost: Long? = null,
    val cogsSubtotal: Long? = null,
    val grossProfit: Long? = null,
)

@Serializable
data class CheckoutPreviewDto(
    val checkoutAttemptId: String? = null,
    val discountFingerprint: String = "",
    val priceTierBasis: String = "RETAIL",
    val grossSubtotal: Long = 0L,
    val itemDiscountTotal: Long = 0L,
    val transactionDiscountType: String? = null,
    @Serializable(with = FlexibleDecimalSerializer::class) val transactionDiscountValue: BigDecimal = BigDecimal.ZERO,
    val transactionDiscountAmount: Long = 0L,
    val totalDiscount: Long = 0L,
    @Serializable(with = FlexibleDecimalSerializer::class) val effectiveDiscountPct: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = FlexibleDecimalSerializer::class) val cashierLimitPct: BigDecimal = BigDecimal.ZERO,
    val approvalRequired: Boolean = false,
    val taxEnabled: Boolean = false,
    val taxMode: String? = null,
    @Serializable(with = FlexibleDecimalSerializer::class) val taxRate: BigDecimal = BigDecimal.ZERO,
    val taxLabel: String? = null,
    val taxableBase: Long = 0L,
    val taxAmount: Long = 0L,
    val roundingAmount: Long = 0L,
    val totalBeforeRounding: Long = 0L,
    val total: Long = 0L,
    val expiresAt: String? = null,
    val items: List<CheckoutPreviewItemDto> = emptyList(),
)

@Serializable
data class ReceiptSequenceDto(
    val terminalCode: String = "",
    val date: String = "",
    val lastSequence: Long = 0L,
    val nextSequence: Long = 1L,
    val nextReceiptNumber: String = "",
    val serverTime: String? = null,
)

@Serializable
data class ApproverOptionDto(
    val membershipId: String,
    val name: String,
)

@Serializable
data class CreateManagerApprovalRequestDto(
    val action: String,
    val resourceType: String,
    val resourceId: String,
    val approverMembershipId: String,
    val approverPin: String,
) {
    /** PIN tidak boleh bocor ke log via toString(). */
    override fun toString(): String =
        "CreateManagerApprovalRequestDto(action=$action, resourceType=$resourceType, resourceId=$resourceId, approverMembershipId=$approverMembershipId, approverPin=***)"
}

@Serializable
data class ManagerApprovalDto(
    val approvalId: String,
    val action: String = "",
    val resourceType: String = "",
    val resourceId: String = "",
    val requestedByUserId: String = "",
    val approverUserId: String = "",
    val terminalId: String = "",
    val requestedDeviceId: String = "",
    val status: String = "APPROVED",
    val createdAt: String = "",
    val expiresAt: String = "",
    val usedAt: String? = null,
)

@Serializable
data class VoidTransactionV1RequestDto(
    val idempotencyKey: String,
    val reason: String,
    val managerApprovalId: String? = null,
)

@Serializable
data class RefundTransactionV1RequestDto(
    val idempotencyKey: String,
    val reason: String,
    val returnDisposition: String,
    val managerApprovalId: String? = null,
)

@Serializable
data class TransactionVoidV1Dto(
    val voidId: String = "",
    val voidNumber: String? = null,
    val transactionId: String = "",
    val receiptNumber: String? = null,
    val transactionStatus: String = "VOIDED",
    val reason: String = "",
    val voidedByName: String? = null,
    val managerApprovalId: String? = null,
    val createdAt: String = "",
)

@Serializable
data class TransactionRefundV1Dto(
    val refundId: String = "",
    val refundNumber: String = "",
    val transactionId: String = "",
    val receiptNumber: String? = null,
    val transactionStatus: String = "REFUNDED",
    val transactionAmount: Long = 0,
    val refundType: String = "FULL",
    val refundedAmount: Long = 0,
    val returnDisposition: String = "",
    val reason: String = "",
    val requestedByName: String? = null,
    val managerApprovalId: String? = null,
    val createdAt: String = "",
)

// endregion

// region transactions

@Serializable
data class TransactionItemDto(
    val id: String = "",
    val productId: String = "",
    val productName: String = "",
    val unitId: String = "",
    val unitSymbol: String = "",
    @Serializable(with = FlexibleDecimalSerializer::class) val unitFactor: BigDecimal = BigDecimal.ONE,
    @Serializable(with = FlexibleDecimalSerializer::class) val quantity: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = FlexibleDecimalSerializer::class) val baseQuantity: BigDecimal = BigDecimal.ZERO,
    val baseUnitPrice: Long = 0L,
    val unitPrice: Long = 0L,
    val grossAmount: Long = 0L,
    val discountSource: String = "NONE",
    val discountType: String? = null,
    @Serializable(with = FlexibleDecimalSerializer::class) val discountValue: BigDecimal = BigDecimal.ZERO,
    val discountAmount: Long = 0L,
    val subtotal: Long = 0L,
    val note: String? = null,
    val unitCost: Long? = null,
    val cogsSubtotal: Long? = null,
    val grossProfit: Long? = null,
)

@Serializable
data class TransactionPaymentDto(
    val id: String = "",
    val method: String = "",
    val amount: Long = 0L,
    val entryType: String = "SALE",
    val reference: String? = null,
    val cashLocation: String? = null,
    val cashSessionId: String? = null,
    val createdAt: String = "",
)

@Serializable
data class TransactionReceivableDto(
    val id: String = "",
    val status: String = "",
    val amount: Long = 0L,
    val paidAmount: Long = 0L,
    val remainingAmount: Long = 0L,
    val dueDate: String? = null,
    val isActive: Boolean = true,
)

/** `CashierTransactionSummaryData` + bidang detail (`CashierTransactionDetailData`). */
@Serializable
data class CashierTransactionDto(
    val id: String,
    val outletId: String = "",
    val outletName: String = "",
    val terminalId: String = "",
    val terminalCode: String = "",
    val cashSessionId: String = "",
    val receiptNumber: String = "",
    /** Nomor pada struk pembeli, hanya bila nota disimpan dengan nomor pengganti (`-S1`). */
    val originalReceiptNumber: String? = null,
    val cashierUserId: String = "",
    val cashierName: String = "",
    val customerId: String? = null,
    val customerName: String? = null,
    val status: String = "PAID",
    val paymentType: String = "PAID",
    val paymentMethods: List<String> = emptyList(),
    val priceTierBasis: String = "RETAIL",
    val grossSubtotal: Long = 0L,
    val totalDiscount: Long = 0L,
    val taxAmount: Long = 0L,
    val roundingAmount: Long = 0L,
    val total: Long = 0L,
    val paidAmount: Long = 0L,
    val remainingAmount: Long = 0L,
    val dueDate: String? = null,
    val occurredAt: String = "",
    val finalizedAt: String? = null,
    val receivableStatus: String? = null,
    val notes: String? = null,
    val createdAt: String = "",
    val items: List<TransactionItemDto> = emptyList(),
    // detail
    val itemDiscountTotal: Long = 0L,
    val transactionDiscountType: String? = null,
    @Serializable(with = FlexibleDecimalSerializer::class) val transactionDiscountValue: BigDecimal = BigDecimal.ZERO,
    val transactionDiscountAmount: Long = 0L,
    @Serializable(with = FlexibleDecimalSerializer::class) val effectiveDiscountPct: BigDecimal = BigDecimal.ZERO,
    val taxEnabled: Boolean = false,
    val taxMode: String? = null,
    @Serializable(with = FlexibleDecimalSerializer::class) val taxRate: BigDecimal = BigDecimal.ZERO,
    val taxLabel: String? = null,
    val taxableBase: Long = 0L,
    val amountTendered: Long = 0L,
    val changeAmount: Long = 0L,
    val source: String? = null,
    val totalCogs: Long? = null,
    val grossProfit: Long? = null,
    val payments: List<TransactionPaymentDto> = emptyList(),
    val receivable: TransactionReceivableDto? = null,
    val void: TransactionVoidV1Dto? = null,
    val refund: TransactionRefundV1Dto? = null,
    val flags: List<String> = emptyList(),
)

// endregion
