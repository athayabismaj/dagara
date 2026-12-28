package id.dagara.app.data.model

import java.math.BigDecimal

data class Receivable(
    val id: String,
    val customerId: String,
    val customerName: String,
    val transactionId: String?,
    val source: String,
    val amount: BigDecimal,
    val paidAmount: BigDecimal,
    val remainingAmount: BigDecimal,
    val debtDate: String,
    val dueDate: String,
    val status: String,
    val legacyInvoiceNumber: String?,
    val notes: String?,
    val createdBy: String,
    val isActive: Boolean,
    val createdAt: String,
    val receivableNumber: String? = null,
    val customerCode: String? = null,
    val customerPhone: String? = null,
)

data class CreateOpeningReceivableCommand(
    val customerId: String,
    val amount: BigDecimal,
    val debtDate: String,
    val dueDate: String,
    val legacyInvoiceNumber: String?,
    val notes: String?
)

data class CreateReceivableAdjustmentCommand(
    val customerId: String,
    val amount: BigDecimal,
    val debtDate: String,
    val dueDate: String,
    val reference: String,
    val reason: String
)

data class CustomerReceivableSummary(
    val customerId: String,
    val customerName: String,
    val totalAmount: BigDecimal,
    val totalPaid: BigDecimal,
    val totalRemaining: BigDecimal,
    val unpaidCount: Long,
    val overdueCount: Long,
    val nearestDueDate: String?,
    val customerCode: String? = null,
    val customerPhone: String? = null,
    val isContractor: Boolean = false,
    val creditLimit: BigDecimal = BigDecimal.ZERO,
)

data class CustomerReceivableSummaryPage(
    val data: List<CustomerReceivableSummary>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int
)

data class ReceivablePage(
    val data: List<Receivable>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int
)

data class CreateReceivablePaymentCommand(
    val receivableId: String,
    val amount: BigDecimal,
    val method: String,
    val reference: String?,
    val notes: String?,
    val idempotencyKey: String,
    /** Shift kasir yang menerima uangnya; hanya untuk tunai. */
    val cashSessionId: String? = null,
)

data class CreateBatchReceivablePaymentCommand(
    val customerId: String,
    val amount: BigDecimal,
    val method: String,
    val reference: String?,
    val notes: String?,
    val receivableIds: List<String> = emptyList(),
    val idempotencyKey: String,
    /** Shift kasir yang menerima uangnya; hanya untuk tunai. */
    val cashSessionId: String? = null,
)

data class ReceivablePaymentAllocation(
    val id: String,
    val allocationOrder: Int,
    val receivableId: String,
    val receivableNumber: String?,
    val receivableSource: String,
    val transactionId: String?,
    val transactionReceiptNumber: String?,
    val debtDate: String,
    val dueDate: String,
    val amount: BigDecimal,
    val balanceBefore: BigDecimal,
    val balanceAfter: BigDecimal,
    val statusAfter: String,
)

data class BatchReversalBlockerItem(
    val receivableId: String? = null,
    val payableId: String? = null,
    val documentNumber: String = "",
    val latestPaymentId: String? = null,
    val latestPaymentNumber: String = "",
    val latestBatchId: String? = null,
)

data class PaymentPartOfBatchInfo(
    val batchId: String,
    val paymentNumber: String,
)

data class ReverseReceivablePaymentCommand(
    val paymentId: String,
    val reason: String,
    val idempotencyKey: String,
    /** Shift terbuka yang uangnya berkurang; hanya untuk tunai. */
    val cashSessionId: String? = null,
)

data class ReceivablePaymentReceipt(
    val id: String,
    val paymentNumber: String,
    val receivableId: String,
    val customerId: String,
    val customerName: String,
    val amount: BigDecimal,
    val method: String,
    val reference: String?,
    val notes: String?,
    val paidAt: String,
    val paymentDate: String,
    val entryType: String,
    val reversedPaymentId: String?,
    val receivedBy: String,
    val receivedByName: String,
    val balanceBefore: BigDecimal,
    val balanceAfter: BigDecimal,
    val receivableStatus: String,
    val receivableRemainingAmount: BigDecimal,
    val idempotentReplay: Boolean,
    val isBatch: Boolean = false,
    val allocationCount: Int = 1,
    val allocations: List<ReceivablePaymentAllocation> = emptyList(),
    val cashLocation: CashLocation = CashLocation.NONE,
)

/** Tempat uang tunai sebuah pembayaran menurut server. */
enum class CashLocation {
    DRAWER,
    OUTSIDE_DRAWER,
    NONE,
    ;

    companion object {
        fun fromRaw(raw: String?): CashLocation = entries.firstOrNull { it.name == raw?.trim()?.uppercase() } ?: NONE
    }
}

data class ReceivablePaymentHistory(
    val id: String,
    val paymentNumber: String,
    val receivableId: String,
    val customerId: String,
    val customerName: String,
    val transactionId: String?,
    val source: String,
    val amount: BigDecimal,
    val method: String,
    val reference: String?,
    val notes: String?,
    val paidAt: String,
    val paymentDate: String,
    val entryType: String,
    val reversedPaymentId: String?,
    val receivedBy: String,
    val receivedByName: String,
    val balanceBefore: BigDecimal,
    val balanceAfter: BigDecimal,
    val isReversed: Boolean,
    val receivableStatus: String,
    val receivableRemainingAmount: BigDecimal,
    val batchId: String? = null,
    val isBatch: Boolean = false,
    val allocationCount: Int = 1,
    val receivableNumber: String? = null,
    val reversedAt: String? = null,
    val reversedByName: String? = null,
    val reversalReason: String? = null,
    val allocations: List<ReceivablePaymentAllocation> = emptyList(),
    val cashLocation: CashLocation = CashLocation.NONE,
    /** Shift yang menerima uangnya. */
    val cashSessionId: String? = null,
)

/** Isi bukti bayar menurut server. Identitas toko mengikuti outlet tempat uangnya diterima. */
data class ReceivablePaymentProof(
    val payment: ReceivablePaymentHistory,
    val storeName: String,
    val outletName: String,
    val address: String?,
    val phone: String?,
    val header: String?,
    val footer: String?,
    val customerPhone: String?,
)

/** Seluruh piutang seorang pelanggan yang belum dibayar. */
data class CustomerDebt(val remaining: BigDecimal, val nearestDueDate: String?)

/** Satu nota yang ikut terbayar, dengan sisanya tepat setelah pembayaran itu. */
data class PaidNote(val number: String, val paid: BigDecimal, val remaining: BigDecimal)

fun ReceivablePaymentHistory.paidNotes(): List<PaidNote> =
    allocations.toPaidNotes().ifEmpty { listOf(PaidNote(receivableNumber ?: transactionId ?: "Nota", amount, balanceAfter)) }

fun List<ReceivablePaymentAllocation>.toPaidNotes(): List<PaidNote> =
    sortedBy { it.allocationOrder }.map { PaidNote(it.receivableNumber ?: it.transactionReceiptNumber ?: "Nota ${it.allocationOrder}", it.amount, it.balanceAfter) }

data class ReceivablePaymentHistoryPage(
    val data: List<ReceivablePaymentHistory>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int
)
