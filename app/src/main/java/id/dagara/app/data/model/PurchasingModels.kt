package id.dagara.app.data.model

import java.math.BigDecimal

data class Supplier(
    val id: String,
    val name: String,
    val phone: String?,
    val address: String?,
    val paymentTermDays: Int,
    val isActive: Boolean,
    val createdAt: String,
    val updatedAt: String,
    val code: String = "",
    val outstandingAmount: BigDecimal = BigDecimal.ZERO,
)

data class SupplierPage(
    val data: List<Supplier>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int
)

data class PurchaseItemCommand(
    val productId: String,
    val qty: BigDecimal,
    val price: BigDecimal,
    val unitId: String? = null,
)

data class CreatePurchaseCommand(
    val supplierId: String,
    val invoiceNo: String?,
    val paymentMethod: String,
    val amountPaid: BigDecimal,
    val notes: String?,
    /** Hari dari tanggal pembelian ke jatuh tempo; `null` = termin supplier, hanya bila tidak ada sisa hutang. */
    val dueDays: Int?,
    val items: List<PurchaseItemCommand>,
    val idempotencyKey: String? = null,
    val outletId: String? = null,
    val occurredAt: String? = null,
)

data class PurchaseReceipt(
    val id: String,
    val supplierId: String,
    val supplierName: String,
    val invoiceNo: String?,
    val total: BigDecimal,
    val receivedAt: String,
    val idempotentReplay: Boolean = false,
    val purchaseNumber: String = "",
    val outletId: String? = null,
    val outletName: String? = null,
)

data class PurchaseSummary(
    val id: String,
    val supplierId: String,
    val supplierName: String,
    val invoiceNo: String?,
    val total: BigDecimal,
    val receivedAt: String,
    val createdAt: String,
    val purchaseNumber: String = "",
    val outletName: String? = null,
    val paymentMethod: String? = null,
    val amountPaid: BigDecimal = BigDecimal.ZERO,
    val payableStatus: String? = null,
    val payableId: String? = null,
    val status: String? = null,
    val remainingAmount: BigDecimal? = null,
    val dueDate: String? = null,
) {
    val isVoided: Boolean get() = isVoidedPurchase(status)
}

/** Pembatalan satu nota pembelian; selalu seluruh nota. */
data class PurchaseVoid(
    val voidNumber: String,
    val reason: String,
    val voidedAt: String,
    val voidedByName: String,
    /** Barang yang sudah diopname setelah pembelian: stoknya tidak ditarik, jadi perlu diperiksa lagi. */
    val recountedProducts: List<RecountedProduct> = emptyList(),
)

data class RecountedProduct(val productId: String, val productName: String)

internal fun isVoidedPurchase(status: String?): Boolean = status?.trim().equals("VOIDED", ignoreCase = true)

data class PurchaseSummaryPage(
    val data: List<PurchaseSummary>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int,
    val summary: HistoryListSummary? = null,
    val dailyTotals: List<HistoryDailyTotal>? = null,
)

data class PurchaseDetail(
    val id: String,
    val supplierId: String,
    val supplierName: String,
    val invoiceNo: String?,
    val total: BigDecimal,
    val notes: String?,
    val receivedAt: String,
    val createdAt: String,
    val items: List<PurchaseItemDetail>,
    val purchaseNumber: String = "",
    val outletName: String? = null,
    val paymentMethod: String? = null,
    val amountPaid: BigDecimal = BigDecimal.ZERO,
    val payableStatus: String? = null,
    val payableRemaining: BigDecimal? = null,
    val payableId: String? = null,
    val status: String? = null,
    val remainingAmount: BigDecimal? = null,
    val dueDate: String? = null,
    /** Nomor dari kertas supplier; [invoiceNo] bisa berisi nomor pembelian sebagai gantinya. */
    val supplierInvoiceNo: String? = null,
    val outletId: String? = null,
    val void: PurchaseVoid? = null,
    /** Tanggal hutang dan jatuh temponya; tetap ada setelah nota dibatalkan. */
    val debtDate: String? = null,
    val debtDueDate: String? = null,
) {
    val isVoided: Boolean get() = void != null || isVoidedPurchase(status)
}

data class PurchaseItemDetail(
    val productId: String,
    val productName: String,
    val quantity: BigDecimal,
    val priceAtTransaction: BigDecimal,
    val subtotal: BigDecimal,
    val unitSymbol: String = "",
    val baseQty: BigDecimal? = null,
    val avgCostBefore: BigDecimal? = null,
    val avgCostAfter: BigDecimal? = null,
    val unitId: String? = null,
    val unitFactor: BigDecimal = BigDecimal.ONE,
)

data class SupplierPaymentAllocation(
    val id: String = "",
    val allocationOrder: Int = 0,
    val payableId: String = "",
    val payableNumber: String? = null,
    val payableSource: String = "PURCHASE",
    val purchaseId: String? = null,
    val purchaseNumber: String? = null,
    val debtDate: String = "",
    val dueDate: String = "",
    val amount: BigDecimal = BigDecimal.ZERO,
    val balanceBefore: BigDecimal = BigDecimal.ZERO,
    val balanceAfter: BigDecimal = BigDecimal.ZERO,
    val statusAfter: String = "",
    val reversesPaymentId: String? = null,
)

data class SupplierPaymentEntry(
    val id: String,
    val paymentNumber: String,
    val payableId: String,
    val supplierId: String,
    val supplierName: String,
    val entryType: String,
    val reversesPaymentId: String? = null,
    val isReversed: Boolean = false,
    val amount: BigDecimal,
    val method: String,
    val balanceBefore: BigDecimal,
    val balanceAfter: BigDecimal,
    val statusAfter: String,
    val paidAt: String,
    val createdByName: String = "",
    val reference: String? = null,
    val notes: String? = null,
    val createdBy: String = "",
    val batchId: String? = null,
    val isBatch: Boolean = false,
    val allocationCount: Int = 1,
    val payableNumber: String? = null,
    val purchaseNumber: String? = null,
    val payableSource: String? = null,
    val reversedAt: String? = null,
    val reversedByName: String? = null,
    val reversalReason: String? = null,
    val allocations: List<SupplierPaymentAllocation> = emptyList(),
)

data class SupplierPaymentPage(
    val data: List<SupplierPaymentEntry>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int,
)

data class SupplierPayableSummary(
    val supplierId: String,
    val supplierName: String,
    val supplierPhone: String?,
    val totalAmount: BigDecimal,
    val totalPaid: BigDecimal,
    val outstandingAmount: BigDecimal,
    val overdueAmount: BigDecimal,
    val unpaidCount: Int,
    val overdueCount: Int,
    val earliestDueDate: String?,
    val supplierCode: String = "",
)

data class SupplierPayable(
    val id: String,
    val supplierId: String,
    val supplierName: String,
    val purchaseId: String,
    val amount: BigDecimal,
    val paidAmount: BigDecimal,
    val remainingAmount: BigDecimal,
    val dueDate: String,
    val status: String,
    val createdAt: String,
    val payableNumber: String? = null,
    val supplierCode: String = "",
    val purchaseNumber: String? = null,
    val source: String = "PURCHASE",
    val debtDate: String = "",
    val isOverdue: Boolean = false,
    val reference: String? = null,
    val notes: String? = null,
    val payments: List<SupplierPaymentEntry> = emptyList(),
)

data class SupplierPayablePage(
    val data: List<SupplierPayable>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int
)

data class CreateSupplierPaymentCommand(
    val payableId: String,
    val amount: BigDecimal,
    val method: String,
    val reference: String?,
    val notes: String?,
    val idempotencyKey: String? = null
)

data class CreateOpeningPayableCommand(
    val supplierId: String,
    val amount: BigDecimal,
    val debtDate: String,
    val dueDate: String,
    val legacyInvoiceNumber: String?,
    val notes: String?
)

data class CreatePayableAdjustmentCommand(
    val supplierId: String,
    val amount: BigDecimal,
    val debtDate: String,
    val dueDate: String,
    val reference: String,
    val reason: String
)

data class CreateBatchSupplierPaymentCommand(
    val supplierId: String,
    val amount: BigDecimal,
    val method: String,
    val reference: String? = null,
    val notes: String? = null,
    val payableIds: List<String> = emptyList(),
    val idempotencyKey: String? = null,
    val paidAt: String? = null,
)

data class BatchSupplierPaymentReceipt(
    val id: String,
    val paymentNumber: String = "",
    val supplierId: String = "",
    val supplierName: String = "",
    val amount: BigDecimal = BigDecimal.ZERO,
    val method: String = "",
    val reference: String? = null,
    val notes: String? = null,
    val paidAt: String = "",
    val balanceBefore: BigDecimal = BigDecimal.ZERO,
    val balanceAfter: BigDecimal = BigDecimal.ZERO,
    val statusAfter: String = "",
    val isBatch: Boolean = true,
    val allocationCount: Int = 1,
    val allocations: List<SupplierPaymentAllocation> = emptyList(),
    val idempotentReplay: Boolean = false,
)

data class SupplierPaymentReceipt(
    val id: String,
    val payableId: String,
    val amount: BigDecimal,
    val method: String,
    val reference: String?,
    val notes: String?,
    val paidAt: String,
    val payableStatus: String,
    val payableRemainingAmount: BigDecimal,
    val idempotentReplay: Boolean = false,
    val paymentNumber: String = "",
)
