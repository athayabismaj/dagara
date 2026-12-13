package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.model.CashExpense
import com.tbterminal.app.data.model.CashSession
import com.tbterminal.app.data.model.CashTransactionDetail
import com.tbterminal.app.data.model.CashTransactionPage
import com.tbterminal.app.data.model.RefundDisposition
import com.tbterminal.app.data.model.TransactionRefundResult
import com.tbterminal.app.data.model.TransactionVoidResult
import com.tbterminal.app.data.local.database.TransactionHistoryCacheStore
import com.tbterminal.app.data.remote.v1.RefundTransactionV1RequestDto
import com.tbterminal.app.data.remote.v1.TransactionRefundV1Dto
import com.tbterminal.app.data.remote.v1.TransactionVoidV1Dto
import com.tbterminal.app.data.remote.v1.VoidTransactionV1RequestDto
import com.tbterminal.app.data.remote.v1.CreateReceivablePaymentV1RequestDto
import com.tbterminal.app.data.remote.v1.ReceivableV1Api
import com.tbterminal.app.data.remote.v1.TransactionV1Api
import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.ServerUnavailabilityClassifier
import com.tbterminal.app.data.remote.safeApiCall
import com.tbterminal.app.data.remote.v1.CashExpenseDto
import com.tbterminal.app.data.remote.v1.CashSessionDto
import com.tbterminal.app.data.remote.v1.CashSessionSummaryDto
import com.tbterminal.app.data.remote.v1.CashSessionV1Api
import com.tbterminal.app.data.remote.v1.CloseCashSessionRequestDto
import com.tbterminal.app.data.remote.v1.CreateCashExpenseRequestDto
import com.tbterminal.app.data.remote.v1.OpenCashSessionRequestDto
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.toRepositoryResult
import com.tbterminal.app.data.sync.BackendHealthMonitor
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Sesi kas kasir online lewat `/api/v1/sales/cash-sessions/…` (Fase 11b-1).
 * Metode yang belum dimigrasi (riwayat sesi owner, tutup paksa) didelegasikan
 * ke [legacy] sampai fasenya.
 *
 * - open: idempotencyKey dibuat sekali per niat (modal awal) dan dipakai ulang saat retry.
 *   `409 ACTIVE_CASH_SESSION_EXISTS` (constraint satu sesi OPEN per kasir) → lanjutkan sesi aktif
 *   milik kasir ini bila terminalnya sama; bila beda terminal, tolak dengan pesan spesifik
 *   (checkout mensyaratkan sesi di terminal yang sama).
 * - close/expense: idempotencyKey per sesi, dipakai ulang sampai hasil definitif.
 */
class V1CashReconciliationRepository(
    private val apiProvider: () -> CashSessionV1Api,
    private val legacy: CashReconciliationRepository,
    private val keyLedger: IdempotencyKeyLedger,
    private val deviceIdProvider: () -> String,
    private val currentUserIdProvider: () -> String?,
    private val localTerminalCodeProvider: suspend () -> String?,
    private val backendHealthMonitor: BackendHealthMonitor? = null,
    private val transactionApiProvider: (() -> TransactionV1Api)? = null,
    private val transactionHistoryCacheStore: TransactionHistoryCacheStore? = null,
    private val receivableApiProvider: (() -> ReceivableV1Api)? = null,
) : CashReconciliationRepository by legacy {

    private val api: CashSessionV1Api get() = apiProvider()

    override suspend fun getActiveSession(): RepositoryResult<CashSession?> {
        val active = fetchActive().updateBackendHealth()
        if (active !is RepositoryResult.Success) return active
        val session = active.data ?: return active
        return RepositoryResult.Success(withSummaryBestEffort(session))
    }

    override suspend fun getSessionById(id: String): RepositoryResult<CashSession> {
        val result = safeApiCall { api.get(id) }.toRepositoryResult { envelope ->
            envelope.data?.let { RepositoryResult.Success(it.toCashSession()) } ?: emptyBody("CASH_SESSION_DETAIL_FAILED")
        }
        if (result !is RepositoryResult.Success) return result
        return RepositoryResult.Success(withSummaryBestEffort(result.data))
    }

    override suspend fun openSession(startingCash: BigDecimal): RepositoryResult<CashSession> {
        val openingCash = startingCash.toWholeRupiahOrNull()
            ?: return validationError("Modal awal harus rupiah bulat dan tidak negatif.")
        val scope = "$SCOPE_OPEN${currentUserIdProvider().orEmpty()}"
        val key = keyLedger.keyFor(scope, "openingCash=$openingCash")
        val result = safeApiCall {
            api.open(OpenCashSessionRequestDto(idempotencyKey = key, openingCash = openingCash), deviceIdProvider())
        }.toRepositoryResult { envelope -> envelope.sessionOrEmpty("OPEN_CASH_SESSION_FAILED") }
            .updateBackendHealth()
        keyLedger.settle(scope, result)
        if (result is RepositoryResult.Error && result.code == ACTIVE_CASH_SESSION_EXISTS) {
            return resumeExistingSession(result)
        }
        return result
    }

    override suspend fun closeSession(endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> {
        val closingCash = endingCashPhysical.toWholeRupiahOrNull()
            ?: return validationError("Kas fisik harus rupiah bulat dan tidak negatif.")
        val active = fetchActive()
        if (active !is RepositoryResult.Success) return active.castError()
        val session = active.data ?: return RepositoryResult.Error(
            SESSION_NOT_OPEN,
            "Tidak ada sesi kas terbuka untuk ditutup.",
        )
        val note = notes?.trim()?.takeIf(String::isNotEmpty)
        val scope = "$SCOPE_CLOSE${session.id}"
        val key = keyLedger.keyFor(scope, "closingCash=$closingCash|note=${note.orEmpty()}")
        val result = safeApiCall {
            api.close(session.id, CloseCashSessionRequestDto(key, closingCash, note), deviceIdProvider())
        }.toRepositoryResult { envelope -> envelope.sessionOrEmpty("CLOSE_CASH_SESSION_FAILED") }
            .updateBackendHealth()
        keyLedger.settle(scope, result)
        return result
    }

    override suspend fun addExpense(amount: BigDecimal, description: String): RepositoryResult<CashExpense> =
        addCategorizedExpense(amount, CashMovementPolicy.DEFAULT_CATEGORY, description)

    override suspend fun addCategorizedExpense(
        amount: BigDecimal,
        category: String,
        description: String,
    ): RepositoryResult<CashExpense> {
        val wholeAmount = amount.toWholeRupiahOrNull()?.takeIf { it > 0 }
            ?: return validationError("Nominal pengeluaran harus rupiah bulat lebih dari nol.")
        val active = fetchActive()
        if (active !is RepositoryResult.Success) return active.castError()
        val session = active.data ?: return RepositoryResult.Error(SESSION_NOT_OPEN, "Buka sesi kas terlebih dahulu.")
        val scope = "$SCOPE_EXPENSE${session.id}"
        val key = keyLedger.keyFor(scope, "amount=$wholeAmount|category=$category|description=$description")
        val result = safeApiCall {
            api.createExpense(
                session.id,
                CreateCashExpenseRequestDto(key, wholeAmount, category, description),
                deviceIdProvider(),
            )
        }.toRepositoryResult { envelope ->
            envelope.data?.let { RepositoryResult.Success(it.toCashExpense()) } ?: emptyBody("ADD_EXPENSE_FAILED")
        }.updateBackendHealth()
        keyLedger.settle(scope, result)
        return result
    }

    override suspend fun getTransactions(
        page: Int,
        limit: Int,
        sessionId: String?,
        search: String?,
        receiptNumber: String?,
        cashierId: String?,
        customerId: String?,
        paymentMethod: String?,
        status: String?,
        startDate: String?,
        endDate: String?,
    ): RepositoryResult<CashTransactionPage> = getTransactions(
        page = page,
        limit = limit,
        sessionId = sessionId,
        search = search,
        receiptNumber = receiptNumber,
        cashierId = cashierId,
        customerId = customerId,
        paymentMethod = paymentMethod,
        status = status,
        startDate = startDate,
        endDate = endDate,
        flags = null,
    )

    override suspend fun getTransactions(
        page: Int,
        limit: Int,
        sessionId: String?,
        search: String?,
        receiptNumber: String?,
        cashierId: String?,
        customerId: String?,
        paymentMethod: String?,
        status: String?,
        startDate: String?,
        endDate: String?,
        flags: List<String>?,
    ): RepositoryResult<CashTransactionPage> {
        val api = transactionApiProvider?.invoke()
            ?: return legacy.getTransactions(page, limit, sessionId, search, receiptNumber, cashierId, customerId, paymentMethod, status, startDate, endDate, flags)
        val serverSessionId = sessionId?.trim()?.takeUnless { it.isEmpty() || it.startsWith("LOCAL-", ignoreCase = true) }
        val query = (receiptNumber ?: search)?.trim()?.takeIf(String::isNotEmpty)
        val selectedFlags = flags?.mapNotNull { it.trim().takeIf(String::isNotEmpty) }?.takeIf { it.isNotEmpty() }
        // Nomor nota lengkap: cari lewat by-receipt (lintas tanggal, satu outlet) agar nota lama bisa direfund.
        if (page == 1 && query != null && FULL_RECEIPT_NUMBER.matches(query) && selectedFlags == null) {
            return findByReceipt(api, query.uppercase(), limit)
        }
        return safeApiCall {
            api.list(
                page = page,
                limit = limit,
                search = query,
                status = status,
                sessionId = serverSessionId,
                startDate = startDate,
                endDate = endDate,
                flags = selectedFlags,
            )
        }.toRepositoryResult { envelope ->
            val meta = envelope.paginationMeta()
            val rows = envelope.data.orEmpty().map { it.toCashTransaction() }
            RepositoryResult.Success(
                CashTransactionPage(
                    data = rows,
                    total = meta?.total ?: rows.size.toLong(),
                    page = meta?.page ?: page,
                    limit = meta?.limit ?: limit,
                    totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
                )
            )
        }.updateBackendHealth()
    }

    private suspend fun findByReceipt(api: TransactionV1Api, receiptNumber: String, limit: Int): RepositoryResult<CashTransactionPage> {
        val result = safeApiCall { api.byReceipt(receiptNumber) }.toRepositoryResult { envelope ->
            val rows = listOfNotNull(envelope.data?.toCashTransaction())
            RepositoryResult.Success(CashTransactionPage(data = rows, total = rows.size.toLong(), page = 1, limit = limit, totalPages = 1))
        }.updateBackendHealth()
        val notFound = result is RepositoryResult.Error && result.code in setOf("TRANSACTION_NOT_FOUND", "NOT_FOUND")
        return if (notFound) {
            RepositoryResult.Success(CashTransactionPage(data = emptyList(), total = 0, page = 1, limit = limit, totalPages = 1))
        } else {
            result
        }
    }

    override suspend fun getTransactionById(id: String): RepositoryResult<CashTransactionDetail> {
        val api = transactionApiProvider?.invoke() ?: return legacy.getTransactionById(id)
        return safeApiCall { api.detail(id) }.toRepositoryResult { envelope ->
            envelope.data?.let { RepositoryResult.Success(it.toCashTransactionDetail()) } ?: emptyBody("TRANSACTION_DETAIL_FAILED")
        }.updateBackendHealth()
    }

    /** `POST /sales/transactions/{id}/void`: idempotencyKey dari pemanggil, dipakai ulang saat retry. */
    override suspend fun voidTransaction(
        id: String,
        reason: String,
        idempotencyKey: String,
        managerApprovalId: String?,
    ): RepositoryResult<TransactionVoidResult> {
        val api = transactionApiProvider?.invoke() ?: return legacy.voidTransaction(id, reason, idempotencyKey, managerApprovalId)
        val request = VoidTransactionV1RequestDto(idempotencyKey, reason.trim(), managerApprovalId)
        return safeApiCall { api.void(id, request) }.toRepositoryResult { envelope ->
            val data = envelope.data ?: return@toRepositoryResult emptyBody("VOID_TRANSACTION_FAILED")
            val result = data.toVoidResult(fallbackTransactionId = id, replay = envelope.isIdempotentReplay())
            transactionHistoryCacheStore?.markVoided(
                serverId = id,
                voidedAt = result.voidedAt,
                voidReason = result.reason,
                voidedByName = result.voidedByName,
            )
            RepositoryResult.Success(result)
        }.updateBackendHealth()
    }

    /** `POST /sales/transactions/{id}/refund`: refund penuh (Fase 11b-2), disposisi wajib. */
    override suspend fun refundTransaction(
        id: String,
        reason: String,
        disposition: RefundDisposition,
        idempotencyKey: String,
        managerApprovalId: String?,
    ): RepositoryResult<TransactionRefundResult> {
        val api = transactionApiProvider?.invoke()
            ?: return legacy.refundTransaction(id, reason, disposition, idempotencyKey, managerApprovalId)
        val request = RefundTransactionV1RequestDto(idempotencyKey, reason.trim(), disposition.apiValue, managerApprovalId)
        return safeApiCall { api.refund(id, request) }.toRepositoryResult { envelope ->
            val data = envelope.data ?: return@toRepositoryResult emptyBody("REFUND_TRANSACTION_FAILED")
            val result = data.toRefundResult(fallbackTransactionId = id, requested = disposition, replay = envelope.isIdempotentReplay())
            transactionHistoryCacheStore?.markRefunded(serverId = id, refundResult = result)
            RepositoryResult.Success(result)
        }.updateBackendHealth()
    }

    /**
     * Pelunasan dari detail transaksi: `receivable.id` transaksi → `POST /receivable-payments`
     * (pengganti `/sales/transactions/{id}/pay`), lalu detail transaksi terbaru dimuat ulang.
     */
    override suspend fun payTransactionDebt(
        transactionId: String,
        amount: BigDecimal,
        method: String,
        idempotencyKey: String?,
    ): RepositoryResult<CashTransactionDetail> {
        val txApi = transactionApiProvider?.invoke()
        val receivableApi = receivableApiProvider?.invoke()
        if (txApi == null || receivableApi == null) return legacy.payTransactionDebt(transactionId, amount, method, idempotencyKey)
        val wholeAmount = amount.toWholeRupiahOrNull()?.takeIf { it > 0 }
            ?: return validationError("Nominal pembayaran harus rupiah bulat lebih dari 0.")
        val detail = safeApiCall { txApi.detail(transactionId) }.toRepositoryResult { envelope ->
            envelope.data?.let { RepositoryResult.Success(it) } ?: emptyBody("TRANSACTION_DETAIL_FAILED")
        }
        val transaction = (detail as? RepositoryResult.Success)?.data ?: return detail.castError()
        val receivable = transaction.receivable?.takeIf { it.id.isNotBlank() && it.isActive }
            ?: return RepositoryResult.Error("RECEIVABLE_NOT_FOUND", "Transaksi ini tidak memiliki piutang aktif.")
        val request = CreateReceivablePaymentV1RequestDto(
            idempotencyKey = idempotencyKey?.takeIf(String::isNotBlank) ?: java.util.UUID.randomUUID().toString(),
            receivableId = receivable.id,
            amount = wholeAmount,
            method = V1ReceivableRepository.toApiPaymentMethod(method),
        )
        val paid = safeApiCall { receivableApi.createPayment(request) }.toRepositoryResult { envelope ->
            envelope.data?.let { RepositoryResult.Success(it) } ?: emptyBody("RECEIVABLE_PAYMENT_FAILED")
        }.withReceivablePaymentMessage().updateBackendHealth()
        if (paid !is RepositoryResult.Success) return paid.castError()
        return when (val refreshed = getTransactionById(transactionId)) {
            is RepositoryResult.Success -> refreshed
            // Pembayaran sudah tercatat; detail lama + nominal baru lebih baik daripada error.
            else -> RepositoryResult.Success(
                transaction.toCashTransactionDetail().let { it.copy(paidAmount = it.paidAmount + BigDecimal.valueOf(wholeAmount)) }
            )
        }
    }

    override suspend fun getExpenses(sessionId: String): RepositoryResult<List<CashExpense>> =
        safeApiCall { api.listExpenses(sessionId) }.toRepositoryResult { envelope ->
            RepositoryResult.Success(envelope.data.orEmpty().map { it.toCashExpense() })
        }

    private suspend fun fetchActive(): RepositoryResult<CashSession?> =
        safeApiCall { api.getActive() }.toRepositoryResult { envelope ->
            RepositoryResult.Success(envelope.data?.toCashSession())
        }

    private suspend fun withSummaryBestEffort(session: CashSession): CashSession {
        val summary = safeApiCall { api.summary(session.id) }
        return if (summary is com.tbterminal.app.data.remote.NetworkResult.Success) {
            summary.data.data?.let { session.mergeSummary(it) } ?: session
        } else {
            session
        }
    }

    private suspend fun resumeExistingSession(conflict: RepositoryResult.Error): RepositoryResult<CashSession> {
        val active = fetchActive()
        val session = (active as? RepositoryResult.Success)?.data ?: return conflict
        val ownerId = currentUserIdProvider()
        if (!ownerId.isNullOrBlank() && !session.userId.equals(ownerId, ignoreCase = true)) return conflict
        val localTerminal = localTerminalCodeProvider()?.trim()
        val sessionTerminal = session.terminalCode?.trim()
        if (!localTerminal.isNullOrEmpty() && !sessionTerminal.isNullOrEmpty() && localTerminal != sessionTerminal) {
            return conflict.copy(message = sessionOnOtherTerminalMessage(session.sessionNumber, sessionTerminal))
        }
        return RepositoryResult.Success(withSummaryBestEffort(session))
    }

    private fun <T> RepositoryResult<T>.updateBackendHealth(): RepositoryResult<T> {
        when {
            this is RepositoryResult.Success -> backendHealthMonitor?.markConnected()
            ServerUnavailabilityClassifier.isServerUnavailable(this) -> backendHealthMonitor?.markUnreachable()
        }
        return this
    }

    companion object {
        const val ACTIVE_CASH_SESSION_EXISTS = "ACTIVE_CASH_SESSION_EXISTS"
        const val SESSION_NOT_OPEN = "SESSION_NOT_OPEN"
        const val SCOPE_OPEN = "v1-cash-open:"
        const val SCOPE_CLOSE = "v1-cash-close:"
        const val SCOPE_EXPENSE = "v1-cash-expense:"

        /** `TRX-DDMMYYYY-TT-NNN` (dagara-be ARCHITECTURE.md, penomoran dokumen). */
        val FULL_RECEIPT_NUMBER = Regex("^TRX-\\d{8}-[A-Za-z0-9]{1,10}-\\d{3,}$", RegexOption.IGNORE_CASE)

        fun sessionOnOtherTerminalMessage(sessionNumber: String?, terminalCode: String): String {
            val label = sessionNumber?.takeIf(String::isNotBlank) ?: "Sesi kas Anda"
            return "$label masih terbuka di terminal $terminalCode. Tutup sesi itu di terminal $terminalCode terlebih dahulu."
        }
    }
}

private fun ApiEnvelope<CashSessionDto>.sessionOrEmpty(code: String): RepositoryResult<CashSession> =
    data?.let { RepositoryResult.Success(it.toCashSession()) } ?: emptyBody(code)

private fun emptyBody(code: String): RepositoryResult.Error =
    RepositoryResult.Error(code, "Respons server kosong.")

private fun validationError(message: String): RepositoryResult.Error =
    RepositoryResult.Error("VALIDATION_ERROR", message)

@Suppress("UNCHECKED_CAST")
private fun <T> RepositoryResult<*>.castError(): RepositoryResult<T> = when (this) {
    is RepositoryResult.Success -> error("castError dipanggil pada Success")
    is RepositoryResult.Error -> this
    is RepositoryResult.Exception -> this
}

internal fun TransactionVoidV1Dto.toVoidResult(fallbackTransactionId: String, replay: Boolean) = TransactionVoidResult(
    voidId = voidId,
    transactionId = transactionId.ifBlank { fallbackTransactionId },
    receiptId = receiptNumber.orEmpty(),
    reason = reason,
    voidedAt = createdAt,
    idempotentReplay = replay,
    voidedByName = voidedByName,
)

internal fun TransactionRefundV1Dto.toRefundResult(
    fallbackTransactionId: String,
    requested: RefundDisposition,
    replay: Boolean,
) = TransactionRefundResult(
    refundId = refundId,
    refundNumber = refundNumber,
    transactionId = transactionId.ifBlank { fallbackTransactionId },
    status = transactionStatus,
    transactionAmount = BigDecimal.valueOf(transactionAmount),
    refundedAmount = BigDecimal.valueOf(refundedAmount),
    returnDisposition = RefundDisposition.entries.firstOrNull { it.apiValue.equals(returnDisposition, ignoreCase = true) } ?: requested,
    reason = reason,
    createdAt = createdAt,
    idempotentReplay = replay,
)

internal fun BigDecimal.toWholeRupiahOrNull(): Long? {
    if (signum() < 0) return null
    return runCatching { setScale(0, RoundingMode.UNNECESSARY).longValueExact() }.getOrNull()
}

internal fun CashSessionDto.toCashSession(): CashSession = CashSession(
    id = id,
    userId = cashierUserId,
    userName = cashierName.takeIf(String::isNotBlank),
    openedAt = openedAt.toDeviceOffsetIso(),
    closedAt = closedAt?.toDeviceOffsetIso(),
    openingCash = BigDecimal.valueOf(openingCash),
    closingCash = closingCash?.let(BigDecimal::valueOf),
    systemCash = BigDecimal.valueOf(expectedCash),
    difference = difference?.let(BigDecimal::valueOf),
    totalExpenses = BigDecimal.valueOf(totalExpenses),
    totalCashIn = BigDecimal.ZERO,
    notes = closingNote ?: openingNote,
    status = status,
    sessionNumber = sessionNumber.takeIf(String::isNotBlank),
    terminalCode = terminalCode.takeIf(String::isNotBlank),
)

internal fun CashSession.mergeSummary(summary: CashSessionSummaryDto): CashSession = copy(
    status = summary.status.ifBlank { status },
    systemCash = BigDecimal.valueOf(summary.expectedCash),
    totalExpenses = BigDecimal.valueOf(summary.totalExpenses),
    closingCash = summary.closingCash?.let(BigDecimal::valueOf) ?: closingCash,
    difference = summary.difference?.let(BigDecimal::valueOf) ?: difference,
    sessionNumber = summary.sessionNumber.takeIf(String::isNotBlank) ?: sessionNumber,
    terminalCode = summary.terminalCode.takeIf(String::isNotBlank) ?: terminalCode,
)

internal fun CashExpenseDto.toCashExpense(): CashExpense = CashExpense(
    id = id,
    sessionId = cashSessionId,
    userId = createdBy,
    userName = createdByName.takeIf(String::isNotBlank),
    amount = BigDecimal.valueOf(amount),
    description = description.ifBlank { category },
    createdAt = occurredAt.ifBlank { createdAt }.toDeviceOffsetIso(),
)
