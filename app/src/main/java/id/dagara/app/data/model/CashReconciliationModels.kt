package id.dagara.app.data.model

import java.math.BigDecimal

data class CashSession(
    val id: String,
    val userId: String,
    val userName: String? = null,
    val openedAt: String,
    val closedAt: String?,
    val openingCash: BigDecimal,
    val closingCash: BigDecimal?,
    val systemCash: BigDecimal?,
    val difference: BigDecimal?,
    val totalExpenses: BigDecimal,
    /** Cicilan piutang yang dibayar tunai pada shift ini. Bukan kas masuk. */
    val totalReceivableCash: BigDecimal = BigDecimal.ZERO,
    /** Kas masuk yang dicatat kasir. Bukan omzet dan bukan cicilan. */
    val totalManualCashIn: BigDecimal = BigDecimal.ZERO,
    val notes: String?,
    val status: String,
    /** Nomor sesi server Go (`SHF-…`); null untuk sesi legacy/lokal. */
    val sessionNumber: String? = null,
    val terminalCode: String? = null,
    val outletId: String? = null,
    val outletName: String? = null,
    val totalCashSales: BigDecimal = BigDecimal.ZERO,
    val totalCashOutReversal: BigDecimal = BigDecimal.ZERO,
    val transactionCount: Long? = null,
    val totalSales: BigDecimal? = null,
    val totalNonCashSales: BigDecimal? = null,
    val netCashSales: BigDecimal? = null,
    val voidedCount: Long? = null,
    val closedByUserId: String? = null,
    val closedByName: String? = null,
    val closeMode: String? = null,
    val hasPendingReviews: Boolean = false,
    /** Terisi bila angkanya dihitung di HP; selisihnya belum pasti. */
    val estimate: ShiftEstimate? = null,
    /** Shift susulan yang dibuat server saat pemilik menerima data dari shift yang tidak ada di server. */
    val isRecovered: Boolean = false,
    /** `false`: uangnya belum dihitung dan [closingCash] hanya mengikuti kas seharusnya. Lihat [isCashUncounted]. */
    val isCashCounted: Boolean = true,
    /** Perubahan kas seharusnya setelah ditutup, terbaru dulu; `null` bila belum dimuat. */
    val adjustmentsAfterClose: List<CashSessionAdjustment>? = null,
    /** Kas keluar offline yang melebihi uang di laci saat itu. */
    val overdrawnExpenses: List<OverdrawnExpense> = emptyList(),
    val openedOutsideHours: Boolean = false,
    /** Izin pemilik yang dipakai saat dibuka di luar jam buka toko. */
    val outsideHoursPermit: OutsideHoursPermit? = null,
    /** Nota yang dibuat di luar jam buka, termasuk yang kemudian dibatalkan. */
    val outsideHoursTransactionCount: Long = 0L,
)

data class OutsideHoursPermit(val id: String, val approvedByName: String)

data class OverdrawnExpense(val expenseNumber: String, val amount: BigDecimal, val shortfall: BigDecimal)

data class CashSessionAdjustment(
    val changedAt: String,
    val actorName: String?,
    val trigger: String,
    val expectedCashBefore: BigDecimal,
    val expectedCashAfter: BigDecimal,
    val differenceBefore: BigDecimal,
    val differenceAfter: BigDecimal,
)

val CashSession.isEstimate: Boolean get() = estimate != null

/** Data shift dari server dengan angka dari [ShiftCashReader][id.dagara.app.data.cash.ShiftCashReader]. */
fun CashSession.withFiguresOf(other: CashSession): CashSession = copy(
    systemCash = other.systemCash,
    totalExpenses = other.totalExpenses,
    totalReceivableCash = other.totalReceivableCash,
    totalManualCashIn = other.totalManualCashIn,
    totalCashSales = other.totalCashSales,
    totalCashOutReversal = other.totalCashOutReversal,
    transactionCount = other.transactionCount,
    totalSales = other.totalSales,
    netCashSales = other.netCashSales,
    totalNonCashSales = other.totalNonCashSales,
    estimate = other.estimate,
)

/** Shift sudah tutup tetapi uangnya belum dihitung: selisih 0 di sini bukan berarti kas cocok. */
val CashSession.isCashUncounted: Boolean
    get() = !isCashCounted && !status.equals("OPEN", ignoreCase = true)

data class CashSessionPage(
    val data: List<CashSession>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int
)

data class CashExpense(
    val id: String,
    val sessionId: String,
    val userId: String,
    val userName: String? = null,
    val amount: BigDecimal,
    val description: String,
    val createdAt: String,
    val expenseNumber: String? = null,
    val category: String? = null,
    val sessionNumber: String? = null,
    /** Terisi bila dibatalkan: tetap ditampilkan, tetapi jangan ikut dijumlah. */
    val cancellation: CashEntryCancellation? = null,
)

data class CashEntryCancellation(val reason: String, val cancelledAt: String, val cancelledBy: String?)

/** Jumlah catatan yang masih berlaku, sama dengan total dari server. */
fun List<CashExpense>.validTotal(): BigDecimal = filter { it.cancellation == null }.sumOf { it.amount }

data class CashExpensePage(
    val data: List<CashExpense>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int
)

data class CashTransaction(
    val id: String,
    val receiptId: String,
    val sessionId: String,
    val customerId: String?,
    val customerName: String?,
    val cashierId: String = "",
    val cashierName: String? = null,
    val paymentMethods: List<String> = emptyList(),
    val type: String,
    val status: String,
    val total: BigDecimal,
    val paidAmount: BigDecimal,
    val remainingAmount: BigDecimal? = null,
    val createdAt: String,
    val voidedAt: String? = null,
    val voidReason: String? = null,
    val flags: List<String> = emptyList(),
    /** Nomor pada struk pembeli bila nota disimpan dengan nomor pengganti (`-S1`). */
    val originalReceiptId: String? = null,
)

data class TransactionPaymentDetail(
    val id: String,
    val method: String,
    val amount: BigDecimal,
    val reference: String? = null,
    val paymentSource: String = "CHECKOUT",
    val paidAt: String,
    val entryType: String = "SALE",
    val cashLocation: String = "NONE",
    val cashSessionId: String? = null,
)

data class HistoryListSummary(
    val totalAmount: Long,
    val transactionCount: Long,
    val voidedCount: Long,
    val unpaidAmount: Long,
    val unpaidCount: Long,
)

data class HistoryDailyTotal(
    val date: String,
    val totalAmount: Long,
    val transactionCount: Long,
    val voidedCount: Long,
)

data class CashTransactionDetail(
    val id: String,
    val receiptId: String,
    val sessionId: String,
    val customerId: String?,
    val customerName: String?,
    val userId: String = "",
    val cashierName: String? = null,
    val paymentMethods: List<String> = emptyList(),
    val payments: List<TransactionPaymentDetail> = emptyList(),
    val type: String,
    val status: String,
    val grossSubtotal: BigDecimal = BigDecimal.ZERO,
    val itemDiscountTotal: BigDecimal = BigDecimal.ZERO,
    val transactionDiscountAmount: BigDecimal = BigDecimal.ZERO,
    val totalDiscountAmount: BigDecimal = BigDecimal.ZERO,
    val taxEnabled: Boolean = false,
    val taxMode: String? = null,
    val taxRate: BigDecimal = BigDecimal.ZERO,
    val taxLabel: String? = null,
    val taxableBase: BigDecimal = BigDecimal.ZERO,
    val taxAmount: BigDecimal = BigDecimal.ZERO,
    val roundingAmount: BigDecimal = BigDecimal.ZERO,
    val total: BigDecimal,
    val paidAmount: BigDecimal,
    val amountTendered: BigDecimal,
    val changeAmount: BigDecimal,
    val createdAt: String,
    val voidedAt: String? = null,
    val voidedByName: String? = null,
    val voidReason: String? = null,
    val notes: String? = null,
    val items: List<CashTransactionItem>,
    val totalCogs: BigDecimal? = null,
    val grossProfit: BigDecimal? = null,
    val flags: List<String> = emptyList(),
    val receivableId: String? = null,
    val receivableStatus: String? = null,
    val receivableTotal: BigDecimal? = null,
    val receivablePaidAmount: BigDecimal? = null,
    val receivableRemainingAmount: BigDecimal? = null,
    val receivableDueDate: String? = null,
    val voidNumber: String? = null,
    val refundNumber: String? = null,
    val refundedAmount: BigDecimal? = null,
    val refundDisposition: String? = null,
    val refundReason: String? = null,
    val refundRequestedByName: String? = null,
    val refundedAt: String? = null,
    /** Nomor pada struk pembeli bila nota disimpan dengan nomor pengganti (`-S1`). */
    val originalReceiptId: String? = null,
)

fun CashTransactionDetail.remainingAmount(): BigDecimal =
    total.subtract(paidAmount).coerceAtLeast(BigDecimal.ZERO)

fun CashTransactionDetail.receiptNumber(): String =
    receiptId.ifBlank { id }

/** Nomor lama yang tertulis di struk pembeli; `null` bila nomornya tidak pernah diganti. */
fun CashTransactionDetail.oldReceiptNumber(): String? =
    originalReceiptId?.trim()?.takeIf { it.isNotEmpty() && !it.equals(receiptNumber(), ignoreCase = true) }

fun CashTransaction.matchesReceiptNumber(query: String): Boolean =
    receiptId.contains(query, ignoreCase = true) ||
        originalReceiptId?.contains(query, ignoreCase = true) == true ||
        id.contains(query, ignoreCase = true)

fun CashTransaction.remainingAmount(): BigDecimal =
    total.subtract(paidAmount).coerceAtLeast(BigDecimal.ZERO)

data class TransactionVoidResult(
    val voidId: String,
    val transactionId: String,
    val receiptId: String,
    val reason: String,
    val voidedAt: String,
    val idempotentReplay: Boolean,
    val voidedByName: String? = null,
)

enum class RefundDisposition(val apiValue: String, val displayName: String) {
    RETURN_TO_STOCK("RETURN_TO_STOCK", "Kembali ke stok"),
    NOT_RETURNED("NOT_RETURNED", "Barang tidak kembali"),
    DAMAGED("DAMAGED", "Barang rusak"),
}

data class TransactionRefundResult(
    val refundId: String,
    val refundNumber: String,
    val transactionId: String,
    val status: String,
    val transactionAmount: BigDecimal,
    val refundedAmount: BigDecimal,
    val returnDisposition: RefundDisposition,
    val reason: String,
    val createdAt: String,
    val idempotentReplay: Boolean,
)

data class CashTransactionItem(
    val productId: String,
    val productName: String,
    val unitId: String,
    val unitName: String? = null,
    val quantity: BigDecimal,
    val priceAtTransaction: BigDecimal,
    val subtotal: BigDecimal,
    /** Diskon baris ini yang tercatat; `null` pada nota lama yang tidak menyimpannya, dan jangan ditebak dari harga. */
    val discountAmount: BigDecimal? = null,
    val note: String? = null,
    val unitCost: BigDecimal? = null,
    val cogsSubtotal: BigDecimal? = null,
    val grossProfit: BigDecimal? = null,
    /** Jumlah dalam satuan dasar stok; `null` bila tidak diketahui. */
    val baseQuantity: BigDecimal? = null,
)

data class CashTransactionPage(
    val data: List<CashTransaction>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int,
    val summary: HistoryListSummary? = null,
    val dailyTotals: List<HistoryDailyTotal>? = null,
)
