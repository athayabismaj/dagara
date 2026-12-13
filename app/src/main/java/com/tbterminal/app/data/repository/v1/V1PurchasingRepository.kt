package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.model.CreateOpeningPayableCommand
import com.tbterminal.app.data.model.CreatePayableAdjustmentCommand
import com.tbterminal.app.data.model.CreatePurchaseCommand
import com.tbterminal.app.data.model.CreateSupplierPaymentCommand
import com.tbterminal.app.data.model.PurchaseDetail
import com.tbterminal.app.data.model.PurchaseItemDetail
import com.tbterminal.app.data.model.PurchaseReceipt
import com.tbterminal.app.data.model.PurchaseSummary
import com.tbterminal.app.data.model.PurchaseSummaryPage
import com.tbterminal.app.data.model.Supplier
import com.tbterminal.app.data.model.SupplierPage
import com.tbterminal.app.data.model.SupplierPayable
import com.tbterminal.app.data.model.SupplierPayablePage
import com.tbterminal.app.data.model.SupplierPayableSummary
import com.tbterminal.app.data.model.SupplierPaymentEntry
import com.tbterminal.app.data.model.SupplierPaymentPage
import com.tbterminal.app.data.model.SupplierPaymentReceipt
import com.tbterminal.app.data.remote.safeApiCall
import com.tbterminal.app.data.remote.v1.CreatePurchaseItemV1Request
import com.tbterminal.app.data.remote.v1.CreatePurchaseV1Request
import com.tbterminal.app.data.remote.v1.CreateStandalonePayableV1Request
import com.tbterminal.app.data.remote.v1.CreateSupplierPaymentV1Request
import com.tbterminal.app.data.remote.v1.PurchaseDataV1Dto
import com.tbterminal.app.data.remote.v1.PurchasingV1Api
import com.tbterminal.app.data.remote.v1.ReverseSupplierPaymentV1Request
import com.tbterminal.app.data.remote.v1.SupplierPayableSummaryV1Dto
import com.tbterminal.app.data.remote.v1.SupplierPayableV1Dto
import com.tbterminal.app.data.remote.v1.SupplierPaymentV1Dto
import com.tbterminal.app.data.remote.v1.SupplierV1Dto
import com.tbterminal.app.data.remote.v1.SupplierV1Request
import com.tbterminal.app.data.repository.PurchasingRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.toRepositoryResult
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

class V1PurchasingRepository(
    private val purchasingApiProvider: () -> PurchasingV1Api,
    private val idempotencyKeyGenerator: () -> String = { UUID.randomUUID().toString() },
) : PurchasingRepository {

    override suspend fun getSuppliers(
        page: Int,
        limit: Int,
        search: String?,
        status: String?,
    ): RepositoryResult<SupplierPage> {
        val safeLimit = limit.coerceIn(1, 100)
        val v1Status = mapSupplierStatusQuery(status)
        return safeApiCall {
            purchasingApiProvider().listSuppliers(
                page = page,
                limit = safeLimit,
                search = search?.trim()?.takeIf(String::isNotBlank),
                status = v1Status,
            )
        }.toRepositoryResult { envelope ->
            val meta = envelope.paginationMeta()
            val items = envelope.data.orEmpty().map { it.toDomain() }
            RepositoryResult.Success(
                SupplierPage(
                    data = items,
                    total = meta?.total ?: items.size.toLong(),
                    page = meta?.page ?: page,
                    limit = meta?.limit ?: safeLimit,
                    totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
                )
            )
        }
    }

    override suspend fun getSupplierById(
        id: String,
        includeInactive: Boolean,
    ): RepositoryResult<Supplier> {
        return safeApiCall { purchasingApiProvider().getSupplier(id) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("SUPPLIER_NOT_FOUND", "Supplier tidak ditemukan.")
            if (!includeInactive && !dto.isActive) {
                return@toRepositoryResult RepositoryResult.Error("SUPPLIER_INACTIVE", "Supplier sedang nonaktif.")
            }
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun activateSupplier(id: String): RepositoryResult<Supplier> {
        return safeApiCall { purchasingApiProvider().activateSupplier(id) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons aktivasi supplier kosong.")
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun createSupplier(
        name: String,
        phone: String?,
        address: String?,
        paymentTermDays: Int,
    ): RepositoryResult<Supplier> {
        val request = SupplierV1Request(
            name = name.trim(),
            phone = phone?.trim()?.takeIf(String::isNotBlank),
            address = address?.trim()?.takeIf(String::isNotBlank),
            paymentTermDays = paymentTermDays.coerceIn(0, 3650),
        )
        return safeApiCall { purchasingApiProvider().createSupplier(request) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons pembuatan supplier kosong.")
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun updateSupplier(
        id: String,
        name: String,
        phone: String?,
        address: String?,
        paymentTermDays: Int,
    ): RepositoryResult<Supplier> {
        val request = SupplierV1Request(
            name = name.trim(),
            phone = phone?.trim()?.takeIf(String::isNotBlank),
            address = address?.trim()?.takeIf(String::isNotBlank),
            paymentTermDays = paymentTermDays.coerceIn(0, 3650),
        )
        return safeApiCall { purchasingApiProvider().updateSupplier(id, request) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons pembaruan supplier kosong.")
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun deleteSupplier(id: String): RepositoryResult<Unit> {
        return safeApiCall { purchasingApiProvider().deleteSupplier(id) }.toRepositoryResult {
            RepositoryResult.Success(Unit)
        }
    }

    override suspend fun createPurchase(command: CreatePurchaseCommand): RepositoryResult<PurchaseReceipt> {
        val paidLong = command.amountPaid.setScale(0, RoundingMode.HALF_UP).toLong().coerceAtLeast(0L)
        val v1PaymentMethod = if (paidLong > 0L) mapPaymentMethodToV1(command.paymentMethod) else null
        val request = CreatePurchaseV1Request(
            idempotencyKey = command.idempotencyKey?.takeIf(String::isNotBlank)
                ?: "purchase-${idempotencyKeyGenerator()}",
            supplierId = command.supplierId,
            outletId = command.outletId?.takeIf(String::isNotBlank),
            invoiceNo = command.invoiceNo?.trim()?.takeIf(String::isNotBlank),
            occurredAt = command.occurredAt?.takeIf(String::isNotBlank),
            items = command.items.map { item ->
                CreatePurchaseItemV1Request(
                    productId = item.productId,
                    unitId = item.unitId?.takeIf(String::isNotBlank),
                    qty = item.qty.stripTrailingZeros().toPlainString(),
                    unitCost = item.price.setScale(0, RoundingMode.HALF_UP).toLong().coerceAtLeast(0L),
                )
            },
            amountPaid = paidLong,
            paymentMethod = v1PaymentMethod,
            dueDays = command.dueDays.takeIf { it > 0 },
            notes = command.notes?.trim()?.takeIf(String::isNotBlank),
        )
        return safeApiCall { purchasingApiProvider().createPurchase(request) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons nota pembelian kosong.")
            RepositoryResult.Success(
                PurchaseReceipt(
                    id = dto.id,
                    supplierId = dto.supplierId,
                    supplierName = dto.supplierName,
                    invoiceNo = dto.invoiceNo,
                    total = BigDecimal.valueOf(dto.total),
                    receivedAt = dto.occurredAt.ifBlank { dto.createdAt },
                    idempotentReplay = envelope.isIdempotentReplay(),
                    purchaseNumber = dto.purchaseNumber,
                    outletId = dto.outletId,
                    outletName = dto.outletName,
                )
            )
        }
    }

    override suspend fun getPurchases(
        page: Int,
        limit: Int,
        supplierId: String?,
        startDate: String?,
        endDate: String?,
    ): RepositoryResult<PurchaseSummaryPage> {
        val safeLimit = limit.coerceIn(1, 100)
        return safeApiCall {
            purchasingApiProvider().listPurchases(
                page = page,
                limit = safeLimit,
                supplierId = supplierId?.takeIf(String::isNotBlank),
                startDate = startDate?.takeIf(String::isNotBlank),
                endDate = endDate?.takeIf(String::isNotBlank),
            )
        }.toRepositoryResult { envelope ->
            val meta = envelope.paginationMeta()
            val items = envelope.data.orEmpty().map { it.toSummaryDomain() }
            RepositoryResult.Success(
                PurchaseSummaryPage(
                    data = items,
                    total = meta?.total ?: items.size.toLong(),
                    page = meta?.page ?: page,
                    limit = meta?.limit ?: safeLimit,
                    totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
                )
            )
        }
    }

    override suspend fun getPurchaseById(id: String): RepositoryResult<PurchaseDetail> {
        return safeApiCall { purchasingApiProvider().getPurchase(id) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("PURCHASE_NOT_FOUND", "Detail pembelian tidak ditemukan.")
            RepositoryResult.Success(dto.toDetailDomain())
        }
    }

    override suspend fun getPayables(
        page: Int,
        limit: Int,
        supplierId: String?,
        status: String?,
    ): RepositoryResult<SupplierPayablePage> = getPayables(
        page = page,
        limit = limit,
        supplierId = supplierId,
        status = status,
        dueFilter = null,
        number = null,
        search = null,
    )

    override suspend fun getPayables(
        page: Int,
        limit: Int,
        supplierId: String?,
        status: String?,
        dueFilter: String?,
        number: String?,
        search: String?,
    ): RepositoryResult<SupplierPayablePage> {
        val safeLimit = limit.coerceIn(1, 100)
        return safeApiCall {
            purchasingApiProvider().listPayables(
                page = page,
                limit = safeLimit,
                supplierId = supplierId?.takeIf(String::isNotBlank),
                status = mapPayableStatusToV1(status),
                dueFilter = dueFilter?.takeIf(String::isNotBlank),
                number = number?.takeIf(String::isNotBlank),
                search = search?.trim()?.takeIf(String::isNotBlank),
            )
        }.toRepositoryResult { envelope ->
            val meta = envelope.paginationMeta()
            val items = envelope.data.orEmpty().map { it.toDomain() }
            RepositoryResult.Success(
                SupplierPayablePage(
                    data = items,
                    total = meta?.total ?: items.size.toLong(),
                    page = meta?.page ?: page,
                    limit = meta?.limit ?: safeLimit,
                    totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
                )
            )
        }
    }

    override suspend fun getPayableSupplierSummaries(): RepositoryResult<List<SupplierPayableSummary>> {
        return safeApiCall { purchasingApiProvider().listPayableSupplierSummaries() }.toRepositoryResult { envelope ->
            RepositoryResult.Success(envelope.data.orEmpty().map { it.toDomain() })
        }
    }

    override suspend fun getPayableById(id: String): RepositoryResult<SupplierPayable> {
        return safeApiCall { purchasingApiProvider().getPayable(id) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("PAYABLE_NOT_FOUND", "Hutang supplier tidak ditemukan.")
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun createSupplierPayment(
        command: CreateSupplierPaymentCommand,
    ): RepositoryResult<SupplierPaymentReceipt> {
        val request = CreateSupplierPaymentV1Request(
            idempotencyKey = command.idempotencyKey?.takeIf(String::isNotBlank)
                ?: "suppay-${idempotencyKeyGenerator()}",
            payableId = command.payableId,
            amount = command.amount.setScale(0, RoundingMode.HALF_UP).toLong().coerceAtLeast(0L),
            method = mapPaymentMethodToV1(command.method),
            reference = command.reference?.trim()?.takeIf(String::isNotBlank),
            notes = command.notes?.trim()?.takeIf(String::isNotBlank),
        )
        return safeApiCall { purchasingApiProvider().createSupplierPayment(request) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons pembayaran supplier kosong.")
            RepositoryResult.Success(
                SupplierPaymentReceipt(
                    id = dto.id,
                    payableId = dto.payableId,
                    amount = BigDecimal.valueOf(dto.amount),
                    method = mapPaymentMethodFromV1(dto.method),
                    reference = dto.reference,
                    notes = dto.notes,
                    paidAt = dto.paidAt,
                    payableStatus = mapPayableStatusFromV1(dto.statusAfter),
                    payableRemainingAmount = BigDecimal.valueOf(dto.balanceAfter),
                    idempotentReplay = envelope.isIdempotentReplay(),
                    paymentNumber = dto.paymentNumber,
                )
            )
        }
    }

    override suspend fun createOpeningBalance(
        command: CreateOpeningPayableCommand,
    ): RepositoryResult<SupplierPayable> {
        val request = CreateStandalonePayableV1Request(
            supplierId = command.supplierId,
            amount = command.amount.setScale(0, RoundingMode.HALF_UP).toLong().coerceAtLeast(0L),
            debtDate = command.debtDate.trim(),
            dueDate = command.dueDate.trim(),
            reference = command.legacyInvoiceNumber?.trim()?.takeIf(String::isNotBlank),
            notes = command.notes?.trim()?.takeIf(String::isNotBlank),
        )
        return safeApiCall { purchasingApiProvider().createOpeningBalance(request) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons saldo awal hutang kosong.")
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun createAdjustment(
        command: CreatePayableAdjustmentCommand,
    ): RepositoryResult<SupplierPayable> {
        val request = CreateStandalonePayableV1Request(
            supplierId = command.supplierId,
            amount = command.amount.setScale(0, RoundingMode.HALF_UP).toLong().coerceAtLeast(0L),
            debtDate = command.debtDate.trim(),
            dueDate = command.dueDate.trim(),
            reference = command.reference.trim(),
            notes = command.reason.trim(),
        )
        return safeApiCall { purchasingApiProvider().createAdjustment(request) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons penyesuaian hutang kosong.")
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun getSupplierPayments(
        page: Int,
        limit: Int,
        supplierId: String?,
        payableId: String?,
        startDate: String?,
        endDate: String?,
    ): RepositoryResult<SupplierPaymentPage> {
        val safeLimit = limit.coerceIn(1, 100)
        return safeApiCall {
            purchasingApiProvider().listSupplierPayments(
                page = page,
                limit = safeLimit,
                supplierId = supplierId?.takeIf(String::isNotBlank),
                payableId = payableId?.takeIf(String::isNotBlank),
                startDate = startDate?.takeIf(String::isNotBlank),
                endDate = endDate?.takeIf(String::isNotBlank),
            )
        }.toRepositoryResult { envelope ->
            val meta = envelope.paginationMeta()
            val items = envelope.data.orEmpty().map { it.toDomain() }
            RepositoryResult.Success(
                SupplierPaymentPage(
                    data = items,
                    total = meta?.total ?: items.size.toLong(),
                    page = meta?.page ?: page,
                    limit = meta?.limit ?: safeLimit,
                    totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
                )
            )
        }
    }

    override suspend fun reverseSupplierPayment(
        paymentId: String,
        reason: String,
        idempotencyKey: String,
    ): RepositoryResult<SupplierPaymentEntry> {
        val request = ReverseSupplierPaymentV1Request(
            idempotencyKey = idempotencyKey,
            reason = reason.trim(),
        )
        return safeApiCall { purchasingApiProvider().reverseSupplierPayment(paymentId, request) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons pembatalan pembayaran kosong.")
            RepositoryResult.Success(dto.toDomain())
        }
    }
}

private fun SupplierV1Dto.toDomain() = Supplier(
    id = id,
    name = name,
    phone = phone,
    address = address,
    paymentTermDays = paymentTermDays,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    code = code,
    outstandingAmount = BigDecimal.valueOf(outstandingAmount),
)

private fun PurchaseDataV1Dto.toSummaryDomain() = PurchaseSummary(
    id = id,
    supplierId = supplierId,
    supplierName = supplierName,
    invoiceNo = invoiceNo ?: purchaseNumber.takeIf(String::isNotBlank),
    total = BigDecimal.valueOf(total),
    receivedAt = occurredAt.ifBlank { createdAt },
    createdAt = createdAt,
    purchaseNumber = purchaseNumber,
    outletName = outletName,
    paymentMethod = paymentMethod?.let(::mapPaymentMethodFromV1),
    amountPaid = BigDecimal.valueOf(amountPaid),
    payableStatus = payable?.status?.let(::mapPayableStatusFromV1),
)

private fun PurchaseDataV1Dto.toDetailDomain() = PurchaseDetail(
    id = id,
    supplierId = supplierId,
    supplierName = supplierName,
    invoiceNo = invoiceNo ?: purchaseNumber.takeIf(String::isNotBlank),
    total = BigDecimal.valueOf(total),
    notes = notes,
    receivedAt = occurredAt.ifBlank { createdAt },
    createdAt = createdAt,
    items = items.map { item ->
        PurchaseItemDetail(
            productId = item.productId,
            productName = item.productNameSnapshot,
            quantity = item.qty,
            priceAtTransaction = BigDecimal.valueOf(item.unitCost),
            subtotal = BigDecimal.valueOf(item.subtotal),
            unitSymbol = item.unitSymbolSnapshot,
            baseQty = item.baseQty,
            avgCostBefore = item.avgCostBefore?.let(BigDecimal::valueOf),
            avgCostAfter = item.avgCostAfter?.let(BigDecimal::valueOf),
        )
    },
    purchaseNumber = purchaseNumber,
    outletName = outletName,
    paymentMethod = paymentMethod?.let(::mapPaymentMethodFromV1),
    amountPaid = BigDecimal.valueOf(amountPaid),
    payableStatus = payable?.status?.let(::mapPayableStatusFromV1),
    payableRemaining = payable?.remainingAmount?.let(BigDecimal::valueOf),
)

private fun SupplierPayableV1Dto.toDomain() = SupplierPayable(
    id = id,
    supplierId = supplierId,
    supplierName = supplierName,
    purchaseId = purchaseId ?: payableNumber ?: id,
    amount = BigDecimal.valueOf(amount),
    paidAmount = BigDecimal.valueOf(paidAmount),
    remainingAmount = BigDecimal.valueOf(remainingAmount),
    dueDate = dueDate,
    status = mapPayableStatusFromV1(status),
    createdAt = createdAt,
    payableNumber = payableNumber,
    supplierCode = supplierCode,
    purchaseNumber = purchaseNumber,
    source = source,
    debtDate = debtDate,
    isOverdue = isOverdue,
    reference = reference,
    notes = notes,
    payments = payments.map { it.toDomain() },
)

private fun SupplierPaymentV1Dto.toDomain() = SupplierPaymentEntry(
    id = id,
    paymentNumber = paymentNumber,
    payableId = payableId,
    supplierId = supplierId,
    supplierName = supplierName,
    entryType = entryType,
    reversesPaymentId = reversesPaymentId,
    isReversed = isReversed,
    amount = BigDecimal.valueOf(amount),
    method = mapPaymentMethodFromV1(method),
    balanceBefore = BigDecimal.valueOf(balanceBefore),
    balanceAfter = BigDecimal.valueOf(balanceAfter),
    statusAfter = mapPayableStatusFromV1(statusAfter),
    paidAt = paidAt,
    createdByName = createdByName,
    reference = reference,
    notes = notes,
)

private fun SupplierPayableSummaryV1Dto.toDomain() = SupplierPayableSummary(
    supplierId = supplierId,
    supplierName = supplierName,
    supplierPhone = supplierPhone,
    totalAmount = BigDecimal.valueOf(totalAmount),
    totalPaid = BigDecimal.valueOf(totalPaid),
    outstandingAmount = BigDecimal.valueOf(outstandingAmount),
    overdueAmount = BigDecimal.valueOf(overdueAmount),
    unpaidCount = unpaidCount,
    overdueCount = overdueCount,
    earliestDueDate = earliestDueDate,
)

private fun mapSupplierStatusQuery(raw: String?): String? {
    return when (raw?.trim()?.lowercase()) {
        null, "" -> null
        "all", "semua" -> "all"
        "active", "aktif", "true" -> "active"
        "inactive", "nonaktif", "false" -> "inactive"
        else -> raw
    }
}

private fun mapPayableStatusToV1(raw: String?): String? {
    return when (raw?.trim()?.lowercase()) {
        null, "" -> null
        "belum_lunas", "unpaid" -> "UNPAID"
        "sebagian", "partial" -> "PARTIAL"
        "lunas", "paid" -> "PAID"
        else -> raw.uppercase()
    }
}

private fun mapPayableStatusFromV1(raw: String): String {
    return when (raw.trim().uppercase()) {
        "PAID" -> "lunas"
        "PARTIAL" -> "sebagian"
        "UNPAID" -> "belum_lunas"
        else -> raw
    }
}

private fun mapPaymentMethodToV1(raw: String): String {
    return when (raw.trim().lowercase()) {
        "transfer" -> "TRANSFER"
        "qris" -> "QRIS"
        else -> "CASH"
    }
}

private fun mapPaymentMethodFromV1(raw: String): String {
    return when (raw.trim().uppercase()) {
        "TRANSFER" -> "transfer"
        "QRIS" -> "qris"
        else -> "tunai"
    }
}
