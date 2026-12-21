package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.BatchReversalBlockerItem
import id.dagara.app.data.model.CreateBatchReceivablePaymentCommand
import id.dagara.app.data.model.CreateOpeningReceivableCommand
import id.dagara.app.data.model.CreateReceivableAdjustmentCommand
import id.dagara.app.data.model.CreateReceivablePaymentCommand
import id.dagara.app.data.model.CustomerReceivableSummary
import id.dagara.app.data.model.CustomerReceivableSummaryPage
import id.dagara.app.data.model.PaymentPartOfBatchInfo
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.ReceivablePage
import id.dagara.app.data.model.ReceivablePaymentAllocation
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.model.ReceivablePaymentHistoryPage
import id.dagara.app.data.model.ReceivablePaymentReceipt
import id.dagara.app.data.model.ReverseReceivablePaymentCommand
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.CreateBatchReceivablePaymentV1RequestDto
import id.dagara.app.data.remote.v1.CreateReceivablePaymentV1RequestDto
import id.dagara.app.data.remote.v1.CreateStandaloneReceivableV1RequestDto
import id.dagara.app.data.remote.v1.CustomerReceivableSummaryV1Dto
import id.dagara.app.data.remote.v1.ReceivablePaymentAllocationV1Dto
import id.dagara.app.data.remote.v1.ReceivablePaymentV1Dto
import id.dagara.app.data.remote.v1.ReceivableV1Api
import id.dagara.app.data.remote.v1.ReceivableV1Dto
import id.dagara.app.data.remote.v1.ReverseReceivablePaymentV1RequestDto
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.toRepositoryResult
import java.math.BigDecimal
import java.util.Locale
import kotlin.math.ceil
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Piutang kasir & owner lewat `/api/v1` (Fase 11b-2 & 11c-2).
 */
class V1ReceivableRepository(
    private val apiProvider: () -> ReceivableV1Api,
) : ReceivableRepository {

    private val api: ReceivableV1Api get() = apiProvider()

    override suspend fun getReceivables(
        page: Int,
        limit: Int,
        customerId: String?,
        status: String?,
        dueFilter: String?,
        dueFrom: String?,
        dueTo: String?,
    ): RepositoryResult<ReceivablePage> = safeApiCall {
        api.list(
            page = page,
            limit = limit.coerceIn(1, MAX_LIMIT),
            customerId = customerId.blankToNull(),
            status = status.blankToNull()?.uppercase(Locale.ROOT),
            dueFilter = dueFilter.blankToNull()?.uppercase(Locale.ROOT)?.takeUnless { it == "ALL" },
            dueFrom = dueFrom.blankToNull(),
            dueTo = dueTo.blankToNull(),
        )
    }.toRepositoryResult { envelope ->
        val meta = envelope.paginationMeta()
        val rows = envelope.data.orEmpty().map { it.toReceivable() }
        RepositoryResult.Success(
            ReceivablePage(
                data = rows,
                total = meta?.total ?: rows.size.toLong(),
                page = meta?.page ?: page,
                limit = meta?.limit ?: limit,
                totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
            )
        )
    }

    override suspend fun getCustomerSummaries(page: Int, limit: Int, dueFilter: String?): RepositoryResult<CustomerReceivableSummaryPage> =
        safeApiCall { api.customerSummaries() }.toRepositoryResult { envelope ->
            val filtered = envelope.data.orEmpty().filter { it.matchesDueFilter(dueFilter) }
            val safeLimit = limit.coerceAtLeast(1)
            val safePage = page.coerceAtLeast(1)
            RepositoryResult.Success(
                CustomerReceivableSummaryPage(
                    data = filtered.drop((safePage - 1) * safeLimit).take(safeLimit).map { it.toSummary() },
                    total = filtered.size.toLong(),
                    page = safePage,
                    limit = safeLimit,
                    totalPages = ceil(filtered.size / safeLimit.toDouble()).toInt().coerceAtLeast(1),
                )
            )
        }

    override suspend fun getReceivableById(id: String): RepositoryResult<Receivable> =
        safeApiCall { api.detail(id) }.toRepositoryResult { envelope ->
            envelope.data?.let { RepositoryResult.Success(it.toReceivable()) }
                ?: RepositoryResult.Error("RECEIVABLE_NOT_FOUND", "Piutang tidak ditemukan.")
        }

    override suspend fun createOpeningBalance(
        command: CreateOpeningReceivableCommand,
    ): RepositoryResult<Receivable> {
        val amount = command.amount.toWholeRupiahOrNull()?.takeIf { it > 0 }
            ?: return RepositoryResult.Error("VALIDATION_ERROR", "Nominal saldo awal piutang harus rupiah bulat lebih dari 0.")
        val request = CreateStandaloneReceivableV1RequestDto(
            customerId = command.customerId.trim(),
            amount = amount,
            debtDate = command.debtDate.trim(),
            dueDate = command.dueDate.trim(),
            legacyInvoiceNumber = command.legacyInvoiceNumber.blankToNull(),
            notes = command.notes.blankToNull(),
        )
        return safeApiCall { api.createOpeningBalance(request) }.toRepositoryResult { envelope ->
            envelope.data?.let { RepositoryResult.Success(it.toReceivable()) }
                ?: RepositoryResult.Error("CREATE_OPENING_RECEIVABLE_FAILED", "Saldo awal piutang gagal dicatat.")
        }
    }

    override suspend fun createAdjustment(
        command: CreateReceivableAdjustmentCommand,
    ): RepositoryResult<Receivable> {
        val amount = command.amount.toWholeRupiahOrNull()?.takeIf { it > 0 }
            ?: return RepositoryResult.Error("VALIDATION_ERROR", "Nominal penyesuaian piutang harus rupiah bulat lebih dari 0.")
        val request = CreateStandaloneReceivableV1RequestDto(
            customerId = command.customerId.trim(),
            amount = amount,
            debtDate = command.debtDate.trim(),
            dueDate = command.dueDate.trim(),
            reference = command.reference.blankToNull(),
            notes = command.reason.trim(),
        )
        return safeApiCall { api.createAdjustment(request) }.toRepositoryResult { envelope ->
            envelope.data?.let { RepositoryResult.Success(it.toReceivable()) }
                ?: RepositoryResult.Error("CREATE_RECEIVABLE_ADJUSTMENT_FAILED", "Penyesuaian piutang gagal dicatat.")
        }
    }

    override suspend fun reverseReceivablePayment(
        command: ReverseReceivablePaymentCommand,
    ): RepositoryResult<ReceivablePaymentReceipt> {
        val reason = command.reason.trim()
        if (reason.length < 5) {
            return RepositoryResult.Error("REVERSAL_REASON_TOO_SHORT", "Alasan reversal pembayaran minimal 5 karakter.")
        }
        val request = ReverseReceivablePaymentV1RequestDto(
            idempotencyKey = command.idempotencyKey,
            reason = reason,
        )
        return safeApiCall { api.reversePayment(command.paymentId, request) }.toRepositoryResult { envelope ->
            val payment = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                "PAYMENT_REVERSAL_FAILED",
                "Reversal pembayaran piutang gagal dicatat.",
            )
            RepositoryResult.Success(payment.toReceipt(replay = envelope.isIdempotentReplay()))
        }.withReceivablePaymentMessage()
    }

    override suspend fun createReceivablePayment(command: CreateReceivablePaymentCommand): RepositoryResult<ReceivablePaymentReceipt> {
        val amount = command.amount.toWholeRupiahOrNull()?.takeIf { it > 0 }
            ?: return RepositoryResult.Error("VALIDATION_ERROR", "Nominal pembayaran harus rupiah bulat lebih dari 0.")
        val request = CreateReceivablePaymentV1RequestDto(
            idempotencyKey = command.idempotencyKey,
            receivableId = command.receivableId,
            amount = amount,
            method = toApiPaymentMethod(command.method),
            reference = command.reference.blankToNull(),
            notes = command.notes.blankToNull(),
        )
        return safeApiCall { api.createPayment(request) }.toRepositoryResult { envelope ->
            val payment = envelope.data ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons server kosong.")
            RepositoryResult.Success(payment.toReceipt(replay = envelope.isIdempotentReplay()))
        }.withReceivablePaymentMessage()
    }

    override suspend fun createBatchReceivablePayment(
        command: CreateBatchReceivablePaymentCommand,
    ): RepositoryResult<ReceivablePaymentReceipt> {
        val amount = command.amount.toWholeRupiahOrNull()?.takeIf { it > 0 }
            ?: return RepositoryResult.Error("VALIDATION_ERROR", "Nominal pembayaran harus rupiah bulat lebih dari 0.")
        val request = CreateBatchReceivablePaymentV1RequestDto(
            idempotencyKey = command.idempotencyKey,
            customerId = command.customerId.trim(),
            amount = amount,
            method = toApiPaymentMethod(command.method),
            reference = command.reference.blankToNull(),
            notes = command.notes.blankToNull(),
            receivableIds = command.receivableIds.map(String::trim).filter(String::isNotEmpty).takeIf { it.isNotEmpty() },
        )
        return safeApiCall { api.createBatchPayment(request) }.toRepositoryResult { envelope ->
            val payment = envelope.data ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons server kosong.")
            RepositoryResult.Success(payment.toReceipt(replay = envelope.isIdempotentReplay()))
        }.withReceivablePaymentMessage()
    }

    override suspend fun getReceivablePaymentDetail(paymentId: String): RepositoryResult<ReceivablePaymentHistory> =
        safeApiCall { api.paymentDetail(paymentId) }.toRepositoryResult { envelope ->
            val payment = envelope.data ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons server kosong.")
            RepositoryResult.Success(payment.toHistory())
        }.withReceivablePaymentMessage()

    override suspend fun getReceivablePaymentsFiltered(
        page: Int,
        limit: Int,
        receivableId: String?,
        customerId: String?,
        method: String?,
        userId: String?,
        entryType: String?,
        search: String?,
        dateFrom: String?,
        dateTo: String?,
    ): RepositoryResult<ReceivablePaymentHistoryPage> = safeApiCall {
        api.listPayments(
            page = page,
            limit = limit.coerceIn(1, MAX_LIMIT),
            dateFrom = dateFrom.blankToNull(),
            dateTo = dateTo.blankToNull(),
            method = method.blankToNull()?.let(::toApiPaymentMethod),
            receivedByUserId = userId.blankToNull(),
            customerId = customerId.blankToNull(),
            receivableId = receivableId.blankToNull(),
            entryType = entryType.blankToNull()?.uppercase(Locale.ROOT),
            search = search.blankToNull(),
        )
    }.toRepositoryResult { envelope ->
        val meta = envelope.paginationMeta()
        val rows = envelope.data.orEmpty().map { it.toHistory() }
        RepositoryResult.Success(
            ReceivablePaymentHistoryPage(
                data = rows,
                total = meta?.total ?: rows.size.toLong(),
                page = meta?.page ?: page,
                limit = meta?.limit ?: limit,
                totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
            )
        )
    }

    override suspend fun getReceivablePayments(
        page: Int,
        limit: Int,
        receivableId: String?,
        customerId: String?,
        method: String?,
        userId: String?,
        customerSearch: String?,
        receiverSearch: String?,
        status: String?,
        dateFrom: String?,
        dateTo: String?,
    ): RepositoryResult<ReceivablePaymentHistoryPage> = safeApiCall {
        api.listPayments(
            page = page,
            limit = limit.coerceIn(1, MAX_LIMIT),
            dateFrom = dateFrom.blankToNull(),
            dateTo = dateTo.blankToNull(),
            method = method.blankToNull()?.let(::toApiPaymentMethod),
            receivedByUserId = userId.blankToNull(),
            customerId = customerId.blankToNull(),
            receivableId = receivableId.blankToNull(),
        )
    }.toRepositoryResult { envelope ->
        val meta = envelope.paginationMeta()
        val rows = envelope.data.orEmpty()
            .filter { it.customerName.containsIgnoreCase(customerSearch) }
            .filter { it.receivedByName.containsIgnoreCase(receiverSearch) }
            .filter { status.blankToNull() == null || it.statusAfter.equals(status, ignoreCase = true) }
            .map { it.toHistory() }
        RepositoryResult.Success(
            ReceivablePaymentHistoryPage(
                data = rows,
                total = meta?.total ?: rows.size.toLong(),
                page = meta?.page ?: page,
                limit = meta?.limit ?: limit,
                totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
            )
        )
    }

    /** Kuitansi `RCP-…`: data struk pembayaran piutang dari server. */
    override suspend fun getReceivablePaymentReceipt(paymentId: String): RepositoryResult<ReceivablePaymentHistory> =
        safeApiCall { api.paymentReceipt(paymentId) }.toRepositoryResult { envelope ->
            val receipt = envelope.data ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons server kosong.")
            val history = receipt.payment.toHistory()
            RepositoryResult.Success(
                receipt.receivableRemaining?.let { history.copy(receivableRemainingAmount = BigDecimal.valueOf(it)) } ?: history
            )
        }

    companion object {
        private const val MAX_LIMIT = 100

        /** UI memakai `tunai`/`transfer`/`qris`; kontrak v1 `CASH`/`TRANSFER`/`QRIS`. */
        fun toApiPaymentMethod(raw: String): String = when (raw.trim().lowercase(Locale.ROOT)) {
            "tunai", "cash" -> "CASH"
            "transfer" -> "TRANSFER"
            "qris" -> "QRIS"
            else -> raw.trim().uppercase(Locale.ROOT)
        }

        fun toUiPaymentMethod(raw: String): String = when (raw.trim().uppercase(Locale.ROOT)) {
            "CASH" -> "tunai"
            "TRANSFER" -> "transfer"
            "QRIS" -> "qris"
            else -> raw.trim().lowercase(Locale.ROOT)
        }

        /** Pesan per `error.code` pembayaran piutang (bukan dari teks server). */
        fun receivablePaymentMessage(code: String, fallback: String): String = when (code) {
            "SESSION_NOT_OPEN" -> "Buka sesi kas terlebih dahulu untuk menerima pembayaran tunai."
            "RECEIVABLE_PAYMENT_EXCEEDS_BALANCE" -> "Nominal pembayaran melebihi sisa piutang."
            "RECEIVABLE_ALREADY_PAID" -> "Piutang ini sudah lunas."
            "RECEIVABLE_NO_UNPAID" -> "Tidak ada nota piutang yang belum lunas."
            "RECEIVABLE_CUSTOMER_MISMATCH" -> "Nota yang dipilih tidak sesuai dengan pelanggan ini."
            "RECEIVABLE_INACTIVE" -> "Piutang ini sudah tidak aktif."
            "RECEIVABLE_NOT_FOUND" -> "Piutang tidak ditemukan."
            "RECEIVABLE_PAYMENT_NOT_FOUND" -> "Pembayaran piutang tidak ditemukan."
            "RECEIVABLE_PAYMENT_ALREADY_REVERSED" -> "Pembayaran piutang ini sudah pernah dibatalkan."
            "RECEIVABLE_PAYMENT_NOT_REVERSIBLE" -> "Pembayaran ini tidak bisa dibatalkan."
            "RECEIVABLE_PAYMENT_PART_OF_BATCH" -> "Pembayaran ini bagian dari pembayaran gabungan. Batalkan lewat pembayaran induknya."
            "PAYMENT_NOT_LATEST", "RECEIVABLE_PAYMENT_NOT_LATEST" -> "Hanya pembayaran terakhir pada piutang yang dapat dibatalkan."
            "REVERSAL_REASON_TOO_SHORT" -> "Alasan pembatalan minimal 5 karakter."
            "TRANSACTION_ALREADY_FINAL" -> "Transaksi asal sudah dibatalkan/direfund."
            "IDEMPOTENCY_KEY_REUSED" -> "Permintaan pembayaran berbeda dengan sebelumnya. Muat ulang lalu coba lagi."
            else -> fallback
        }

        /** Parser `details.blockingItems` untuk error `RECEIVABLE_PAYMENT_NOT_LATEST`. */
        fun parseBatchReversalBlockers(details: JsonObject?): List<BatchReversalBlockerItem> {
            val array = details?.get("blockingItems") as? JsonArray ?: return emptyList()
            return array.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                BatchReversalBlockerItem(
                    receivableId = obj["receivableId"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank),
                    payableId = obj["payableId"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank),
                    documentNumber = obj["documentNumber"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    latestPaymentId = obj["latestPaymentId"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank),
                    latestPaymentNumber = obj["latestPaymentNumber"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    latestBatchId = obj["latestBatchId"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank),
                )
            }
        }

        /** Parser `details.batchId` & `details.paymentNumber` untuk error `RECEIVABLE_PAYMENT_PART_OF_BATCH`. */
        fun parsePaymentPartOfBatch(details: JsonObject?): PaymentPartOfBatchInfo? {
            val batchId = details?.get("batchId")?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)
                ?: return null
            val paymentNumber = details["paymentNumber"]?.jsonPrimitive?.contentOrNull.orEmpty()
            return PaymentPartOfBatchInfo(batchId = batchId, paymentNumber = paymentNumber)
        }
    }
}

internal fun <T> RepositoryResult<T>.withReceivablePaymentMessage(): RepositoryResult<T> =
    if (this is RepositoryResult.Error) copy(message = V1ReceivableRepository.receivablePaymentMessage(code, message)) else this

private fun String?.blankToNull(): String? = this?.trim()?.takeIf(String::isNotEmpty)

private fun String.containsIgnoreCase(query: String?): Boolean {
    val q = query.blankToNull() ?: return true
    return contains(q, ignoreCase = true)
}

private fun CustomerReceivableSummaryV1Dto.matchesDueFilter(filter: String?): Boolean =
    when (filter.blankToNull()?.uppercase(Locale.ROOT)) {
        null, "ALL" -> true
        "OVERDUE" -> overdueCount > 0
        else -> outstandingAmount > 0
    }

private fun Long.rp(): BigDecimal = BigDecimal.valueOf(this)

internal fun ReceivableV1Dto.toReceivable() = Receivable(
    id = id,
    customerId = customerId,
    customerName = customerName,
    transactionId = transactionId,
    source = source,
    amount = amount.rp(),
    paidAmount = paidAmount.rp(),
    remainingAmount = remainingAmount.rp(),
    debtDate = debtDate,
    dueDate = dueDate,
    status = status,
    legacyInvoiceNumber = legacyInvoiceNumber ?: receivableNumber ?: receiptNumber,
    notes = notes,
    createdBy = "",
    isActive = isActive,
    createdAt = createdAt,
    receivableNumber = receivableNumber?.takeIf(String::isNotBlank),
    customerCode = customerCode.takeIf(String::isNotBlank),
    customerPhone = customerPhone?.takeIf(String::isNotBlank),
)

private fun CustomerReceivableSummaryV1Dto.toSummary() = CustomerReceivableSummary(
    customerId = customerId,
    customerName = customerName,
    totalAmount = totalAmount.rp(),
    totalPaid = totalPaid.rp(),
    totalRemaining = outstandingAmount.rp(),
    unpaidCount = unpaidCount,
    overdueCount = overdueCount,
    nearestDueDate = earliestDueDate,
    customerCode = customerCode.takeIf(String::isNotBlank),
    customerPhone = customerPhone?.takeIf(String::isNotBlank),
    isContractor = isContractor,
    creditLimit = creditLimit.rp(),
)

private fun ReceivablePaymentAllocationV1Dto.toAllocation() = ReceivablePaymentAllocation(
    id = id,
    allocationOrder = allocationOrder,
    receivableId = receivableId,
    receivableNumber = receivableNumber?.takeIf(String::isNotBlank),
    receivableSource = receivableSource,
    transactionId = transactionId?.takeIf(String::isNotBlank),
    transactionReceiptNumber = transactionReceiptNumber?.takeIf(String::isNotBlank),
    debtDate = debtDate,
    dueDate = dueDate,
    amount = amount.rp(),
    balanceBefore = balanceBefore.rp(),
    balanceAfter = balanceAfter.rp(),
    statusAfter = statusAfter,
)

internal fun ReceivablePaymentV1Dto.toReceipt(replay: Boolean) = ReceivablePaymentReceipt(
    id = id,
    paymentNumber = paymentNumber,
    receivableId = receivableId.orEmpty(),
    customerId = customerId,
    customerName = customerName,
    amount = amount.rp(),
    method = V1ReceivableRepository.toUiPaymentMethod(method),
    reference = reference,
    notes = notes,
    paidAt = paidAt,
    paymentDate = paidAt.take(10),
    entryType = entryType,
    reversedPaymentId = reversesPaymentId,
    receivedBy = receivedByUserId,
    receivedByName = receivedByName,
    balanceBefore = balanceBefore.rp(),
    balanceAfter = balanceAfter.rp(),
    receivableStatus = statusAfter,
    receivableRemainingAmount = balanceAfter.rp(),
    idempotentReplay = replay,
    isBatch = isBatch,
    allocationCount = allocationCount.coerceAtLeast(1),
    allocations = allocations.map { it.toAllocation() },
)

internal fun ReceivablePaymentV1Dto.toHistory() = ReceivablePaymentHistory(
    id = id,
    paymentNumber = paymentNumber,
    receivableId = receivableId.orEmpty(),
    customerId = customerId,
    customerName = customerName,
    // Field ini hanya ditampilkan ("No. nota / sumber") & dicari di riwayat: pakai nomor struk,
    // bukan UUID internal (OpenAPI: id tidak untuk ditampilkan).
    transactionId = transactionReceiptNumber?.takeIf(String::isNotBlank)
        ?: receivableNumber?.takeIf(String::isNotBlank)
        ?: transactionId,
    source = receivableSource ?: "SALE",
    amount = amount.rp(),
    method = V1ReceivableRepository.toUiPaymentMethod(method),
    reference = reference,
    notes = notes,
    paidAt = paidAt,
    paymentDate = paidAt.take(10),
    entryType = entryType,
    reversedPaymentId = reversesPaymentId,
    receivedBy = receivedByUserId,
    receivedByName = receivedByName,
    balanceBefore = balanceBefore.rp(),
    balanceAfter = balanceAfter.rp(),
    isReversed = isReversed,
    receivableStatus = statusAfter,
    receivableRemainingAmount = balanceAfter.rp(),
    batchId = batchId?.takeIf(String::isNotBlank),
    isBatch = isBatch,
    allocationCount = allocationCount.coerceAtLeast(1),
    receivableNumber = receivableNumber?.takeIf(String::isNotBlank),
    reversedAt = reversedAt?.takeIf(String::isNotBlank),
    reversedByName = reversedByName?.takeIf(String::isNotBlank),
    reversalReason = reversalReason?.takeIf(String::isNotBlank),
    allocations = allocations.map { it.toAllocation() },
)
