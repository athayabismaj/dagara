package id.dagara.app.data.remote.v1

import id.dagara.app.data.remote.BigDecimalStringSerializer
import java.math.BigDecimal
import kotlinx.serialization.Serializable

@Serializable
data class SupplierV1Dto(
    val id: String,
    val code: String = "",
    val name: String,
    val phone: String? = null,
    val address: String? = null,
    val paymentTermDays: Int = 30,
    val outstandingAmount: Long = 0L,
    val isActive: Boolean = true,
    val createdAt: String = "",
    val updatedAt: String = "",
)

@Serializable
data class SupplierV1Request(
    val name: String,
    val phone: String? = null,
    val address: String? = null,
    val paymentTermDays: Int? = null,
)

@Serializable
data class CreatePurchaseItemV1Request(
    val productId: String,
    val unitId: String? = null,
    val qty: String,
    val unitCost: Long,
)

@Serializable
data class CreatePurchaseV1Request(
    val idempotencyKey: String,
    val supplierId: String,
    val outletId: String? = null,
    val invoiceNo: String? = null,
    val occurredAt: String? = null,
    val items: List<CreatePurchaseItemV1Request>,
    val amountPaid: Long = 0L,
    val paymentMethod: String? = null,
    val dueDays: Int? = null,
    val notes: String? = null,
)

@Serializable
data class PurchasePayableSummaryV1Dto(
    val id: String,
    val amount: Long = 0L,
    val paidAmount: Long = 0L,
    val remainingAmount: Long = 0L,
    val status: String = "UNPAID",
    val debtDate: String = "",
    val dueDate: String = "",
    val isActive: Boolean = true,
)

@Serializable
data class PurchaseItemV1Dto(
    val id: String = "",
    val productId: String,
    val productNameSnapshot: String = "",
    val unitId: String = "",
    val unitSymbolSnapshot: String = "",
    val unitFactor: String = "1",
    @Serializable(with = BigDecimalStringSerializer::class) val qty: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalStringSerializer::class) val baseQty: BigDecimal? = null,
    val unitCost: Long = 0L,
    val baseUnitCost: Long = 0L,
    val subtotal: Long = 0L,
    val avgCostBefore: Long? = null,
    val avgCostAfter: Long? = null,
)

@Serializable
data class PurchaseDataV1Dto(
    val id: String,
    val purchaseNumber: String = "",
    val outletId: String = "",
    val outletName: String = "",
    val supplierId: String,
    val supplierName: String = "",
    val invoiceNo: String? = null,
    val paymentMethod: String? = null,
    val subtotal: Long = 0L,
    val total: Long = 0L,
    val amountPaid: Long = 0L,
    val notes: String? = null,
    val occurredAt: String = "",
    val createdBy: String = "",
    val createdByName: String = "",
    val createdAt: String = "",
    val status: String? = null,
    val remainingAmount: Long? = null,
    val dueDate: String? = null,
    val payable: PurchasePayableSummaryV1Dto? = null,
    /** Hanya ada bila `status` = `VOIDED`. */
    val void: PurchaseVoidV1Dto? = null,
    val items: List<PurchaseItemV1Dto>? = null,
)

@Serializable
data class PurchaseVoidV1Dto(
    val voidNumber: String = "",
    val reason: String = "",
    val voidedAt: String = "",
    val voidedByName: String = "",
    /** Hanya pada detail dan respons pembatalan. */
    val recountedProducts: List<PurchaseVoidProductV1Dto>? = null,
)

@Serializable
data class PurchaseVoidProductV1Dto(
    val productId: String,
    val productName: String = "",
)

@Serializable
data class VoidPurchaseV1Request(
    val idempotencyKey: String,
    val reason: String,
)

@Serializable
data class SupplierPaymentAllocationV1Dto(
    val id: String = "",
    val allocationOrder: Int = 0,
    val payableId: String = "",
    val payableNumber: String? = null,
    val payableSource: String = "PURCHASE",
    val purchaseId: String? = null,
    val purchaseNumber: String? = null,
    val debtDate: String = "",
    val dueDate: String = "",
    val amount: Long = 0L,
    val balanceBefore: Long = 0L,
    val balanceAfter: Long = 0L,
    val statusAfter: String = "",
    val reversesPaymentId: String? = null,
)

@Serializable
data class SupplierPaymentV1Dto(
    val id: String,
    val paymentNumber: String = "",
    val batchId: String? = null,
    val isBatch: Boolean = false,
    val allocationCount: Int = 1,
    val payableId: String? = null,
    val payableNumber: String? = null,
    val supplierId: String = "",
    val supplierName: String = "",
    val payableSource: String? = "PURCHASE",
    val purchaseId: String? = null,
    val purchaseNumber: String? = null,
    val entryType: String = "PAYMENT",
    val reversesPaymentId: String? = null,
    val isReversed: Boolean = false,
    val reversedAt: String? = null,
    val reversedByName: String? = null,
    val reversalReason: String? = null,
    val amount: Long = 0L,
    val method: String = "CASH",
    val balanceBefore: Long = 0L,
    val balanceAfter: Long = 0L,
    val statusAfter: String = "UNPAID",
    val paidAt: String = "",
    val createdBy: String = "",
    val createdByName: String = "",
    val reference: String? = null,
    val notes: String? = null,
    val createdAt: String = "",
    val allocations: List<SupplierPaymentAllocationV1Dto> = emptyList(),
)

@Serializable
data class SupplierPayableV1Dto(
    val id: String,
    val payableNumber: String? = null,
    val supplierId: String,
    val supplierCode: String = "",
    val supplierName: String = "",
    val supplierPhone: String? = null,
    val purchaseId: String? = null,
    val purchaseNumber: String? = null,
    val source: String = "PURCHASE",
    val amount: Long = 0L,
    val paidAmount: Long = 0L,
    val remainingAmount: Long = 0L,
    val status: String = "UNPAID",
    val debtDate: String = "",
    val dueDate: String = "",
    val isOverdue: Boolean = false,
    val reference: String? = null,
    val notes: String? = null,
    val isActive: Boolean = true,
    val createdAt: String = "",
    val updatedAt: String = "",
    val payments: List<SupplierPaymentV1Dto> = emptyList(),
)

@Serializable
data class SupplierPayableSummaryV1Dto(
    val supplierId: String,
    val supplierCode: String = "",
    val supplierName: String,
    val supplierPhone: String? = null,
    val totalAmount: Long = 0L,
    val totalPaid: Long = 0L,
    val outstandingAmount: Long = 0L,
    val overdueAmount: Long = 0L,
    val unpaidCount: Int = 0,
    val overdueCount: Int = 0,
    val earliestDueDate: String? = null,
)

@Serializable
data class CreateStandalonePayableV1Request(
    val supplierId: String,
    val amount: Long,
    val debtDate: String,
    val dueDate: String,
    val reference: String? = null,
    val notes: String? = null,
)

@Serializable
data class CreateSupplierPaymentV1Request(
    val idempotencyKey: String,
    val payableId: String,
    val amount: Long,
    val method: String,
    val reference: String? = null,
    val notes: String? = null,
    val paidAt: String? = null,
)

@Serializable
data class CreateBatchSupplierPaymentV1Request(
    val idempotencyKey: String,
    val supplierId: String,
    val amount: Long,
    val method: String,
    val reference: String? = null,
    val notes: String? = null,
    val paidAt: String? = null,
    val payableIds: List<String>? = null,
)

@Serializable
data class ReverseSupplierPaymentV1Request(
    val idempotencyKey: String,
    val reason: String,
)
