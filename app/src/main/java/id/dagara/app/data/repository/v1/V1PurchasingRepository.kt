package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.BatchReversalBlockerItem
import id.dagara.app.data.model.BatchSupplierPaymentReceipt
import id.dagara.app.data.model.CreateBatchSupplierPaymentCommand
import id.dagara.app.data.model.CreateOpeningPayableCommand
import id.dagara.app.data.model.CreatePayableAdjustmentCommand
import id.dagara.app.data.model.CreatePurchaseCommand
import id.dagara.app.data.model.CreateSupplierPaymentCommand
import id.dagara.app.data.model.PaymentPartOfBatchInfo
import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.data.model.PurchaseItemDetail
import id.dagara.app.data.model.PurchaseReceipt
import id.dagara.app.data.model.PurchaseSummary
import id.dagara.app.data.model.PurchaseSummaryPage
import id.dagara.app.data.model.PurchaseVoid
import id.dagara.app.data.model.RecountedProduct
import id.dagara.app.data.model.Supplier
import id.dagara.app.data.model.SupplierPage
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.data.model.SupplierPayablePage
import id.dagara.app.data.model.SupplierPayableSummary
import id.dagara.app.data.model.SupplierPaymentAllocation
import id.dagara.app.data.model.SupplierPaymentEntry
import id.dagara.app.data.model.SupplierPaymentPage
import id.dagara.app.data.model.SupplierPaymentReceipt
import id.dagara.app.data.remote.DailyTotalMetaDto
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.CreateBatchSupplierPaymentV1Request
import id.dagara.app.data.remote.v1.CreatePurchaseItemV1Request
import id.dagara.app.data.remote.v1.CreatePurchaseV1Request
import id.dagara.app.data.remote.v1.CreateStandalonePayableV1Request
import id.dagara.app.data.remote.v1.CreateSupplierPaymentV1Request
import id.dagara.app.data.remote.v1.PurchaseDataV1Dto
import id.dagara.app.data.remote.v1.PurchaseVoidV1Dto
import id.dagara.app.data.remote.v1.VoidPurchaseV1Request
import id.dagara.app.data.remote.v1.PurchasingV1Api
import id.dagara.app.data.remote.v1.ReverseSupplierPaymentV1Request
import id.dagara.app.data.remote.v1.SupplierPayableSummaryV1Dto
import id.dagara.app.data.remote.v1.SupplierPayableV1Dto
import id.dagara.app.data.remote.v1.SupplierPaymentAllocationV1Dto
import id.dagara.app.data.remote.v1.SupplierPaymentV1Dto
import id.dagara.app.data.remote.v1.SupplierV1Dto
import id.dagara.app.data.remote.v1.SupplierV1Request
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.toRepositoryResult
import id.dagara.app.data.validation.wholeRupiahOrNull
import java.math.BigDecimal
import java.util.UUID
import kotlinx.serialization.json.JsonObject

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
        val paidLong = command.amountPaid.wholeRupiahOrNull()?.takeIf { it >= 0 } ?: return invalidAmount("Jumlah dibayar")
        val unitCosts = command.items.map { item ->
            item.price.wholeRupiahOrNull()?.takeIf { it >= 0 } ?: return invalidAmount("Harga beli")
        }
        val v1PaymentMethod = if (paidLong > 0L) mapPaymentMethodToV1(command.paymentMethod) else null
        val request = CreatePurchaseV1Request(
            idempotencyKey = command.idempotencyKey?.takeIf(String::isNotBlank)
                ?: "purchase-${idempotencyKeyGenerator()}",
            supplierId = command.supplierId,
            outletId = command.outletId?.takeIf(String::isNotBlank),
            invoiceNo = command.invoiceNo?.trim()?.takeIf(String::isNotBlank),
            occurredAt = command.occurredAt?.takeIf(String::isNotBlank),
            items = command.items.mapIndexed { index, item ->
                CreatePurchaseItemV1Request(
                    productId = item.productId,
                    unitId = item.unitId?.takeIf(String::isNotBlank),
                    qty = item.qty.stripTrailingZeros().toPlainString(),
                    unitCost = unitCosts[index],
                )
            },
            amountPaid = paidLong,
            paymentMethod = v1PaymentMethod,
            dueDays = command.dueDays,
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
    ): RepositoryResult<PurchaseSummaryPage> = getPurchases(
        page = page,
        limit = limit,
        supplierId = supplierId,
        startDate = startDate,
        endDate = endDate,
        search = null,
        status = null,
        sort = null,
        includeSummary = false,
        includeVoided = false,
    )

    override suspend fun getPurchases(
        page: Int,
        limit: Int,
        supplierId: String?,
        startDate: String?,
        endDate: String?,
        search: String?,
        status: String?,
        sort: String?,
        includeSummary: Boolean,
        includeVoided: Boolean,
    ): RepositoryResult<PurchaseSummaryPage> {
        val safeLimit = limit.coerceIn(1, 100)
        return safeApiCall {
            purchasingApiProvider().listPurchases(
                page = page,
                limit = safeLimit,
                supplierId = supplierId?.takeIf(String::isNotBlank),
                startDate = startDate?.takeIf(String::isNotBlank),
                endDate = endDate?.takeIf(String::isNotBlank),
                search = search?.trim()?.takeIf(String::isNotBlank),
                status = status?.trim()?.takeIf(String::isNotBlank),
                sort = sort?.trim()?.takeIf(String::isNotBlank),
                includeSummary = if (includeSummary) true else null,
                includeVoided = if (includeVoided) true else null,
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
                    summary = meta?.summary?.toDomain(),
                    dailyTotals = meta?.dailyTotals?.map(DailyTotalMetaDto::toDomain),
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

    override suspend fun voidPurchase(
        purchaseId: String,
        reason: String,
        idempotencyKey: String,
    ): RepositoryResult<PurchaseDetail> {
        val request = VoidPurchaseV1Request(idempotencyKey = idempotencyKey, reason = reason.trim())
        return safeApiCall { purchasingApiProvider().voidPurchase(purchaseId, request) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons pembatalan pembelian kosong.")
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
        val amount = command.amount.positiveRupiahOrNull() ?: return invalidPositiveAmount("Nominal pembayaran")
        val request = CreateSupplierPaymentV1Request(
            idempotencyKey = command.idempotencyKey?.takeIf(String::isNotBlank)
                ?: "suppay-${idempotencyKeyGenerator()}",
            payableId = command.payableId,
            amount = amount,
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
                    payableId = dto.payableId.orEmpty(),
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
        }.withSupplierPaymentMessage()
    }

    override suspend fun createBatchSupplierPayment(
        command: CreateBatchSupplierPaymentCommand,
    ): RepositoryResult<BatchSupplierPaymentReceipt> {
        val amountLong = command.amount.positiveRupiahOrNull() ?: return invalidPositiveAmount("Nominal pembayaran")
        val request = CreateBatchSupplierPaymentV1Request(
            idempotencyKey = command.idempotencyKey?.takeIf(String::isNotBlank)
                ?: "suppay-batch-${idempotencyKeyGenerator()}",
            supplierId = command.supplierId.trim(),
            amount = amountLong,
            method = mapPaymentMethodToV1(command.method),
            reference = command.reference?.trim()?.takeIf(String::isNotBlank),
            notes = command.notes?.trim()?.takeIf(String::isNotBlank),
            paidAt = command.paidAt?.trim()?.takeIf(String::isNotBlank),
            payableIds = command.payableIds.map(String::trim).filter(String::isNotEmpty).takeIf { it.isNotEmpty() },
        )
        return safeApiCall { purchasingApiProvider().createBatchSupplierPayment(request) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons pembayaran gabungan supplier kosong.")
            RepositoryResult.Success(
                BatchSupplierPaymentReceipt(
                    id = dto.id,
                    paymentNumber = dto.paymentNumber,
                    supplierId = dto.supplierId,
                    supplierName = dto.supplierName,
                    amount = BigDecimal.valueOf(dto.amount),
                    method = mapPaymentMethodFromV1(dto.method),
                    reference = dto.reference,
                    notes = dto.notes,
                    paidAt = dto.paidAt,
                    balanceBefore = BigDecimal.valueOf(dto.balanceBefore),
                    balanceAfter = BigDecimal.valueOf(dto.balanceAfter),
                    statusAfter = mapPayableStatusFromV1(dto.statusAfter),
                    isBatch = dto.isBatch,
                    allocationCount = dto.allocationCount.coerceAtLeast(1),
                    allocations = dto.allocations.map { it.toDomain() },
                    idempotentReplay = envelope.isIdempotentReplay(),
                )
            )
        }.withSupplierPaymentMessage()
    }

    override suspend fun createOpeningBalance(
        command: CreateOpeningPayableCommand,
    ): RepositoryResult<SupplierPayable> {
        val amount = command.amount.positiveRupiahOrNull() ?: return invalidPositiveAmount("Nominal saldo awal hutang")
        val request = CreateStandalonePayableV1Request(
            supplierId = command.supplierId,
            amount = amount,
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
        val amount = command.amount.positiveRupiahOrNull() ?: return invalidPositiveAmount("Nominal penyesuaian hutang")
        val request = CreateStandalonePayableV1Request(
            supplierId = command.supplierId,
            amount = amount,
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
    ): RepositoryResult<SupplierPaymentPage> = getSupplierPaymentsFiltered(
        page = page,
        limit = limit,
        supplierId = supplierId,
        payableId = payableId,
        startDate = startDate,
        endDate = endDate,
    )

    override suspend fun getSupplierPaymentsFiltered(
        page: Int,
        limit: Int,
        supplierId: String?,
        payableId: String?,
        method: String?,
        createdByUserId: String?,
        entryType: String?,
        search: String?,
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
                method = method?.trim()?.takeIf(String::isNotBlank)?.let(::mapPaymentMethodToV1),
                createdByUserId = createdByUserId?.trim()?.takeIf(String::isNotBlank),
                entryType = entryType?.trim()?.takeIf(String::isNotBlank)?.uppercase(),
                startDate = startDate?.takeIf(String::isNotBlank),
                endDate = endDate?.takeIf(String::isNotBlank),
                search = search?.trim()?.takeIf(String::isNotBlank),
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

    override suspend fun getSupplierPaymentDetail(
        paymentId: String,
    ): RepositoryResult<SupplierPaymentEntry> {
        return safeApiCall { purchasingApiProvider().getSupplierPayment(paymentId) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("SUPPLIER_PAYMENT_NOT_FOUND", "Pembayaran supplier tidak ditemukan.")
            RepositoryResult.Success(dto.toDomain())
        }.withSupplierPaymentMessage()
    }

    override suspend fun reverseSupplierPayment(
        paymentId: String,
        reason: String,
        idempotencyKey: String,
    ): RepositoryResult<SupplierPaymentEntry> {
        val trimmedReason = reason.trim()
        if (trimmedReason.length < 5) {
            return RepositoryResult.Error("REVERSAL_REASON_TOO_SHORT", "Alasan pembatalan minimal 5 karakter.")
        }
        val request = ReverseSupplierPaymentV1Request(
            idempotencyKey = idempotencyKey,
            reason = trimmedReason,
        )
        return safeApiCall { purchasingApiProvider().reverseSupplierPayment(paymentId, request) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons pembatalan pembayaran kosong.")
            RepositoryResult.Success(dto.toDomain())
        }.withSupplierPaymentMessage()
    }

    companion object {
        /** Pesan per `error.code` pembayaran hutang supplier (bukan dari teks server). */
        fun supplierPaymentMessage(code: String, fallback: String): String = when (code) {
            "SUPPLIER_PAYMENT_EXCEEDS_BALANCE" -> "Nominal pembayaran melebihi sisa hutang supplier."
            "PAYABLE_ALREADY_PAID" -> "Hutang ini sudah lunas."
            "PAYABLE_NO_UNPAID" -> "Tidak ada nota hutang yang belum lunas."
            "PAYABLE_SUPPLIER_MISMATCH" -> "Nota yang dipilih tidak sesuai dengan supplier ini."
            "PAYABLE_INACTIVE" -> "Hutang ini sudah tidak aktif."
            "PAYABLE_NOT_FOUND" -> "Hutang supplier tidak ditemukan."
            "SUPPLIER_NOT_FOUND" -> "Supplier tidak ditemukan."
            "SUPPLIER_PAYMENT_NOT_FOUND" -> "Pembayaran supplier tidak ditemukan."
            "SUPPLIER_PAYMENT_ALREADY_REVERSED" -> "Pembayaran hutang ini sudah pernah dibatalkan."
            "SUPPLIER_PAYMENT_NOT_REVERSIBLE" -> "Pembayaran ini tidak bisa dibatalkan."
            "SUPPLIER_PAYMENT_PART_OF_BATCH" -> "Pembayaran ini bagian dari pembayaran gabungan. Batalkan lewat pembayaran induknya."
            "SUPPLIER_PAYMENT_NOT_LATEST" -> "Hanya pembayaran terakhir pada hutang yang dapat dibatalkan."
            "REVERSAL_REASON_TOO_SHORT" -> "Alasan pembatalan minimal 5 karakter."
            "IDEMPOTENCY_KEY_REUSED" -> "Permintaan pembayaran berbeda dengan sebelumnya. Muat ulang lalu coba lagi."
            else -> fallback
        }

        fun parseBatchReversalBlockers(details: JsonObject?): List<BatchReversalBlockerItem> =
            PaymentErrorDetailsParser.parseBatchReversalBlockers(details)

        fun parsePaymentPartOfBatch(details: JsonObject?): PaymentPartOfBatchInfo? =
            PaymentErrorDetailsParser.parsePaymentPartOfBatch(details)
    }
}

internal fun <T> RepositoryResult<T>.withSupplierPaymentMessage(): RepositoryResult<T> =
    if (this is RepositoryResult.Error) copy(message = V1PurchasingRepository.supplierPaymentMessage(code, message)) else this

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
    payableStatus = status?.takeIf(String::isNotBlank)?.let(::mapPayableStatusFromV1)
        ?: payable?.status?.takeIf(String::isNotBlank)?.let(::mapPayableStatusFromV1),
    payableId = payable?.id,
    status = status?.takeIf(String::isNotBlank)?.let(::mapPayableStatusFromV1)
        ?: payable?.status?.takeIf(String::isNotBlank)?.let(::mapPayableStatusFromV1),
    remainingAmount = remainingAmount?.let(BigDecimal::valueOf) ?: payable?.remainingAmount?.let(BigDecimal::valueOf),
    dueDate = dueDate?.takeIf(String::isNotBlank) ?: payable?.dueDate?.takeIf(String::isNotBlank),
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
    items = items.orEmpty().map { item ->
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
            unitId = item.unitId.takeIf(String::isNotBlank),
            unitFactor = item.unitFactor.toBigDecimalOrNull()?.takeIf { it.signum() > 0 } ?: BigDecimal.ONE,
        )
    },
    purchaseNumber = purchaseNumber,
    outletName = outletName,
    paymentMethod = paymentMethod?.let(::mapPaymentMethodFromV1),
    amountPaid = BigDecimal.valueOf(amountPaid),
    payableStatus = status?.takeIf(String::isNotBlank)?.let(::mapPayableStatusFromV1)
        ?: payable?.status?.takeIf(String::isNotBlank)?.let(::mapPayableStatusFromV1),
    payableRemaining = remainingAmount?.let(BigDecimal::valueOf) ?: payable?.remainingAmount?.let(BigDecimal::valueOf),
    payableId = payable?.id,
    status = status?.takeIf(String::isNotBlank)?.let(::mapPayableStatusFromV1)
        ?: payable?.status?.takeIf(String::isNotBlank)?.let(::mapPayableStatusFromV1),
    remainingAmount = remainingAmount?.let(BigDecimal::valueOf) ?: payable?.remainingAmount?.let(BigDecimal::valueOf),
    dueDate = dueDate?.takeIf(String::isNotBlank) ?: payable?.dueDate?.takeIf(String::isNotBlank),
    supplierInvoiceNo = invoiceNo?.trim()?.takeIf(String::isNotBlank),
    outletId = outletId.takeIf(String::isNotBlank),
    void = void?.toDomain(),
    debtDate = payable?.debtDate?.takeIf(String::isNotBlank),
    debtDueDate = payable?.dueDate?.takeIf(String::isNotBlank),
)

private fun PurchaseVoidV1Dto.toDomain() = PurchaseVoid(
    voidNumber = voidNumber,
    reason = reason,
    voidedAt = voidedAt,
    voidedByName = voidedByName,
    recountedProducts = recountedProducts.orEmpty().map { RecountedProduct(it.productId, it.productName) },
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

private fun SupplierPaymentAllocationV1Dto.toDomain() = SupplierPaymentAllocation(
    id = id,
    allocationOrder = allocationOrder,
    payableId = payableId,
    payableNumber = payableNumber?.takeIf(String::isNotBlank),
    payableSource = payableSource,
    purchaseId = purchaseId?.takeIf(String::isNotBlank),
    purchaseNumber = purchaseNumber?.takeIf(String::isNotBlank),
    debtDate = debtDate,
    dueDate = dueDate,
    amount = BigDecimal.valueOf(amount),
    balanceBefore = BigDecimal.valueOf(balanceBefore),
    balanceAfter = BigDecimal.valueOf(balanceAfter),
    statusAfter = mapPayableStatusFromV1(statusAfter),
    reversesPaymentId = reversesPaymentId?.takeIf(String::isNotBlank),
)

private fun SupplierPaymentV1Dto.toDomain() = SupplierPaymentEntry(
    id = id,
    paymentNumber = paymentNumber,
    payableId = payableId.orEmpty(),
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
    createdBy = createdBy,
    batchId = batchId?.takeIf(String::isNotBlank),
    isBatch = isBatch,
    allocationCount = allocationCount.coerceAtLeast(1),
    payableNumber = payableNumber?.takeIf(String::isNotBlank),
    purchaseNumber = purchaseNumber?.takeIf(String::isNotBlank),
    payableSource = payableSource?.takeIf(String::isNotBlank),
    reversedAt = reversedAt?.takeIf(String::isNotBlank),
    reversedByName = reversedByName?.takeIf(String::isNotBlank),
    reversalReason = reversalReason?.takeIf(String::isNotBlank),
    allocations = allocations.map { it.toDomain() },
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
    supplierCode = supplierCode,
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

private fun BigDecimal.positiveRupiahOrNull(): Long? = wholeRupiahOrNull()?.takeIf { it > 0 }

private fun invalidAmount(label: String) = RepositoryResult.Error("VALIDATION_ERROR", "$label harus rupiah bulat nol atau lebih.")

private fun invalidPositiveAmount(label: String) = RepositoryResult.Error("VALIDATION_ERROR", "$label harus rupiah bulat lebih dari 0.")
