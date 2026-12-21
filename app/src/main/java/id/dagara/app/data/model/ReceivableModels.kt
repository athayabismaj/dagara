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
    val idempotencyKey: String
)

data class CreateBatchReceivablePaymentCommand(
    val customerId: String,
    val amount: BigDecimal,
    val method: String,
    val reference: String?,
    val notes: String?,
    val receivableIds: List<String> = emptyList(),
    val idempotencyKey: String,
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
    val idempotencyKey: String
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
)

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
)

data class ReceivablePaymentHistoryPage(
    val data: List<ReceivablePaymentHistory>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int
)
