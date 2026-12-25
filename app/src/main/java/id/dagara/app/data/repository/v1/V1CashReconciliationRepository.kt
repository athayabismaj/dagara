package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashExpensePage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionAdjustment
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.HistoryDailyTotal
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.TransactionVoidResult
import id.dagara.app.data.local.database.TransactionHistoryCacheStore
import id.dagara.app.data.remote.v1.ForceCloseCashSessionV1RequestDto
import id.dagara.app.data.remote.v1.RefundTransactionV1RequestDto
import id.dagara.app.data.remote.v1.TransactionRefundV1Dto
import id.dagara.app.data.remote.v1.TransactionVoidV1Dto
import id.dagara.app.data.remote.v1.VoidTransactionV1RequestDto
import id.dagara.app.data.remote.v1.CreateReceivablePaymentV1RequestDto
import id.dagara.app.data.remote.v1.ReceivableV1Api
import id.dagara.app.data.remote.v1.TransactionV1Api
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.DailyTotalMetaDto
import id.dagara.app.data.remote.HistorySummaryMetaDto
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.CashExpenseDto
import id.dagara.app.data.remote.v1.CashExpenseListItemDto
import id.dagara.app.data.remote.v1.CashSessionDto
import id.dagara.app.data.remote.v1.CashSessionSummaryDto
import id.dagara.app.data.remote.v1.CashSessionV1Api
import id.dagara.app.data.remote.v1.CloseCashSessionRequestDto
import id.dagara.app.data.remote.v1.CreateCashExpenseRequestDto
import id.dagara.app.data.remote.v1.OpenCashSessionRequestDto
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.toRepositoryResult
import id.dagara.app.data.sync.BackendHealthMonitor
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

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
    private val keyLedger: IdempotencyKeyLedger,
    private val deviceIdProvider: () -> String,
    private val currentUserIdProvider: () -> String?,
    private val localTerminalCodeProvider: suspend () -> String?,
    private val backendHealthMonitor: BackendHealthMonitor? = null,
    private val transactionApiProvider: (() -> TransactionV1Api)? = null,
    private val transactionHistoryCacheStore: TransactionHistoryCacheStore? = null,
    private val receivableApiProvider: (() -> ReceivableV1Api)? = null,
) : CashReconciliationRepository {

    private val api: CashSessionV1Api get() = apiProvider()

    override suspend fun getSessions(
        page: Int,
        limit: Int,
        status: String?,
        startDate: String?,
        endDate: String?,
    ): RepositoryResult<CashSessionPage> = getSessions(
        page = page,
        limit = limit,
        status = status,
        cashierId = null,
        terminalId = null,
        startDate = startDate,
        endDate = endDate,
        sessionNumber = null,
        search = null,
    )

    override suspend fun getSessions(
        page: Int,
        limit: Int,
        status: String?,
        cashierId: String?,
        terminalId: String?,
        startDate: String?,
        endDate: String?,
        sessionNumber: String?,
        search: String?,
    ): RepositoryResult<CashSessionPage> {
        val mappedStatus = normalizeCashSessionStatusParam(status)
        return safeApiCall {
            api.list(
                page = page.coerceAtLeast(1),
                limit = limit.coerceIn(1, 100),
                status = mappedStatus,
                cashierId = cashierId?.trim()?.takeIf(String::isNotEmpty),
                terminalId = terminalId?.trim()?.takeIf(String::isNotEmpty),
                startDate = startDate?.trim()?.takeIf(String::isNotEmpty),
                endDate = endDate?.trim()?.takeIf(String::isNotEmpty),
                sessionNumber = sessionNumber?.trim()?.takeIf(String::isNotEmpty),
                search = search?.trim()?.takeIf(String::isNotEmpty),
            )
        }.toRepositoryResult { envelope ->
            val meta = envelope.paginationMeta()
            val rows = envelope.data.orEmpty().map { it.toCashSession() }
            RepositoryResult.Success(
                CashSessionPage(
                    data = rows,
                    total = meta?.total ?: rows.size.toLong(),
                    page = meta?.page ?: page.coerceAtLeast(1),
                    limit = meta?.limit ?: limit,
                    totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
                )
            )
        }.updateBackendHealth()
    }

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

    override suspend fun forceCloseSession(
        sessionId: String,
        endingCashPhysical: BigDecimal,
        notes: String?,
    ): RepositoryResult<CashSession> {
        val closingCash = endingCashPhysical.toWholeRupiahOrNull()
            ?: return validationError("Kas fisik harus rupiah bulat dan tidak negatif.")
        val note = notes?.trim()?.takeIf(String::isNotEmpty)
        return safeApiCall {
            api.forceClose(
                sessionId,
                ForceCloseCashSessionV1RequestDto(
                    closingCash = closingCash,
                    note = note,
                ),
            )
        }.toRepositoryResult { envelope -> envelope.sessionOrEmpty("FORCE_CLOSE_SESSION_FAILED") }
            .updateBackendHealth()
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
        flags = flags,
        sort = null,
        includeSummary = false,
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
        sort: String?,
        includeSummary: Boolean,
    ): RepositoryResult<CashTransactionPage> {
        val api = transactionApiProvider?.invoke()
            ?: return RepositoryResult.Error("CONFIG_ERROR", "Layanan transaksi v1 belum dikonfigurasi.")
        val serverSessionId = sessionId?.trim()?.takeUnless { it.isEmpty() || it.startsWith("LOCAL-", ignoreCase = true) }
        val query = (receiptNumber ?: search)?.trim()?.takeIf(String::isNotEmpty)
        val selectedFlags = flags?.mapNotNull { it.trim().takeIf(String::isNotEmpty) }?.takeIf { it.isNotEmpty() }
        val safePage = page.coerceAtLeast(1)
        val safeLimit = limit.coerceIn(1, 100)
        val normalizedStatus = normalizeTransactionStatusParam(status)
        val normalizedMethod = normalizePaymentMethodParam(paymentMethod)
        // Nomor nota lengkap: cari lewat by-receipt (lintas tanggal, satu outlet) agar nota lama bisa direfund.
        if (safePage == 1 && query != null && FULL_RECEIPT_NUMBER.matches(query) && selectedFlags == null && !includeSummary && normalizedStatus == null && normalizedMethod == null) {
            val number = query.uppercase()
            return if (receiptNumber != null) findByReceipt(api, number, safeLimit) else findByAnyReceiptNumber(api, number, safeLimit)
        }
        return safeApiCall {
            api.list(
                page = safePage,
                limit = safeLimit,
                search = query,
                status = normalizedStatus,
                paymentMethod = normalizedMethod,
                cashierId = cashierId?.trim()?.takeIf(String::isNotEmpty),
                customerId = customerId?.trim()?.takeIf(String::isNotEmpty),
                sessionId = serverSessionId,
                startDate = startDate,
                endDate = endDate,
                flags = selectedFlags,
                sort = sort?.trim()?.takeIf(String::isNotEmpty),
                includeSummary = if (includeSummary) true else null,
            )
        }.toRepositoryResult { envelope ->
            val meta = envelope.paginationMeta()
            val rows = envelope.data.orEmpty().map { it.toCashTransaction() }
            RepositoryResult.Success(
                CashTransactionPage(
                    data = rows,
                    total = meta?.total ?: rows.size.toLong(),
                    page = meta?.page ?: safePage,
                    limit = meta?.limit ?: safeLimit,
                    totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
                    summary = meta?.summary?.toDomain(),
                    dailyTotals = meta?.dailyTotals?.map(DailyTotalMetaDto::toDomain),
                )
            )
        }.updateBackendHealth()
    }

    /**
     * Nomor yang diketik bisa nomor lama di struk pembeli: `by-receipt` hanya mengenal nomor sekarang, daftar mengenal
     * keduanya. Nota yang nomornya persis tampil lebih dulu.
     */
    private suspend fun findByAnyReceiptNumber(api: TransactionV1Api, number: String, limit: Int): RepositoryResult<CashTransactionPage> = coroutineScope {
        val exactAsync = async { findByReceipt(api, number, limit) }
        val listed = safeApiCall { api.list(page = 1, limit = limit, search = number) }.toRepositoryResult { envelope ->
            RepositoryResult.Success(
                envelope.data.orEmpty().map { it.toCashTransaction() }.filter { row ->
                    row.receiptId.equals(number, ignoreCase = true) || row.originalReceiptId.equals(number, ignoreCase = true)
                }
            )
        }
        val exact = exactAsync.await()
        val exactRows = (exact as? RepositoryResult.Success)?.data?.data.orEmpty()
        val onlyExact = exactRows.isNotEmpty() || exact !is RepositoryResult.Success
        when (listed) {
            is RepositoryResult.Success -> {
                val rows = (exactRows + listed.data).distinctBy { it.id }
                if (rows.isEmpty() && exact !is RepositoryResult.Success) exact
                else RepositoryResult.Success(CashTransactionPage(data = rows, total = rows.size.toLong(), page = 1, limit = limit, totalPages = 1))
            }
            is RepositoryResult.Error -> if (onlyExact) exact else listed
            is RepositoryResult.Exception -> if (onlyExact) exact else listed
        }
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
        val api = transactionApiProvider?.invoke()
            ?: return RepositoryResult.Error("CONFIG_ERROR", "Layanan transaksi v1 belum dikonfigurasi.")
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
        val api = transactionApiProvider?.invoke()
            ?: return RepositoryResult.Error("CONFIG_ERROR", "Layanan transaksi v1 belum dikonfigurasi.")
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
            ?: return RepositoryResult.Error("CONFIG_ERROR", "Layanan transaksi v1 belum dikonfigurasi.")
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
        if (txApi == null || receivableApi == null) {
            return RepositoryResult.Error("CONFIG_ERROR", "Layanan pembayaran piutang v1 belum dikonfigurasi.")
        }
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
        }.updateBackendHealth()

    override suspend fun getExpenseHistory(
        page: Int,
        limit: Int,
        sessionId: String?,
        startDate: String?,
        endDate: String?,
    ): RepositoryResult<CashExpensePage> = getExpenseHistory(
        page = page,
        limit = limit,
        sessionId = sessionId,
        startDate = startDate,
        endDate = endDate,
        cashierId = null,
        category = null,
        search = null,
    )

    override suspend fun getExpenseHistory(
        page: Int,
        limit: Int,
        sessionId: String?,
        startDate: String?,
        endDate: String?,
        cashierId: String?,
        category: String?,
        search: String?,
    ): RepositoryResult<CashExpensePage> {
        val safePage = page.coerceAtLeast(1)
        val safeLimit = limit.coerceIn(1, 100)
        val normalizedSessionId = sessionId?.trim()?.takeIf(String::isNotEmpty)
        val normalizedStart = startDate?.trim()?.takeIf(String::isNotEmpty)?.take(10)
        val normalizedEnd = endDate?.trim()?.takeIf(String::isNotEmpty)?.take(10)
        val normalizedCashierId = cashierId?.trim()?.takeIf(String::isNotEmpty)
        val normalizedCategory = category?.trim()?.takeIf(String::isNotEmpty)
        val normalizedSearch = search?.trim()?.takeIf(String::isNotEmpty)
        return safeApiCall {
            api.listCrossSessionExpenses(
                page = safePage,
                limit = safeLimit,
                startDate = normalizedStart,
                endDate = normalizedEnd,
                cashierId = normalizedCashierId,
                sessionId = normalizedSessionId,
                category = normalizedCategory,
                search = normalizedSearch,
            )
        }.toRepositoryResult { envelope ->
            val meta = envelope.paginationMeta()
            val items = envelope.data.orEmpty().map { it.toCashExpense() }
            RepositoryResult.Success(
                CashExpensePage(
                    data = items,
                    total = meta?.total ?: items.size.toLong(),
                    page = (meta?.page ?: safePage).coerceAtLeast(1),
                    limit = (meta?.limit ?: safeLimit).coerceAtLeast(1),
                    totalPages = (meta?.totalPages ?: 1).coerceAtLeast(1),
                )
            )
        }.updateBackendHealth()
    }

    private suspend fun fetchActive(): RepositoryResult<CashSession?> =
        safeApiCall { api.getActive() }.toRepositoryResult { envelope ->
            RepositoryResult.Success(envelope.data?.toCashSession())
        }

    private suspend fun withSummaryBestEffort(session: CashSession): CashSession {
        val summary = safeApiCall { api.summary(session.id) }
        return if (summary is id.dagara.app.data.remote.NetworkResult.Success) {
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
        val FULL_RECEIPT_NUMBER = Regex("^TRX-\\d{8}-[A-Za-z0-9]{1,10}-\\d{3,}(-S\\d{1,3})?$", RegexOption.IGNORE_CASE)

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
    totalCashIn = BigDecimal.valueOf(totalCashInReceivable),
    notes = closingNote ?: openingNote,
    status = status,
    sessionNumber = sessionNumber.takeIf(String::isNotBlank),
    terminalCode = terminalCode.takeIf(String::isNotBlank),
    outletId = outletId.takeIf(String::isNotBlank),
    outletName = outletName.takeIf(String::isNotBlank),
    totalCashSales = BigDecimal.valueOf(totalCashSales),
    totalCashOutReversal = BigDecimal.valueOf(totalCashOutReversal),
    transactionCount = transactionCount,
    totalSales = totalSales?.let(BigDecimal::valueOf),
    totalNonCashSales = totalNonCashSales?.let(BigDecimal::valueOf),
    netCashSales = netCashSales?.let(BigDecimal::valueOf),
    voidedCount = voidedCount,
    closedByUserId = closedByUserId,
    closedByName = closedByName,
    closeMode = closeMode,
    hasPendingReviews = hasPendingReviews,
    isRecovered = recovered,
    isCashCounted = cashCounted ?: true,
)

internal fun CashSession.mergeSummary(summary: CashSessionSummaryDto): CashSession = copy(
    status = summary.status.ifBlank { status },
    systemCash = BigDecimal.valueOf(summary.expectedCash),
    totalExpenses = BigDecimal.valueOf(summary.totalExpenses),
    totalCashIn = BigDecimal.valueOf(summary.totalCashInReceivable),
    totalCashSales = BigDecimal.valueOf(summary.totalCashSales),
    totalCashOutReversal = BigDecimal.valueOf(summary.totalCashOutReversal),
    transactionCount = summary.transactionCount ?: transactionCount,
    totalSales = summary.totalSales?.let(BigDecimal::valueOf) ?: totalSales,
    totalNonCashSales = summary.totalNonCashSales?.let(BigDecimal::valueOf) ?: totalNonCashSales,
    netCashSales = summary.netCashSales?.let(BigDecimal::valueOf) ?: netCashSales,
    voidedCount = summary.voidedCount ?: voidedCount,
    closingCash = summary.closingCash?.let(BigDecimal::valueOf) ?: closingCash,
    difference = summary.difference?.let(BigDecimal::valueOf) ?: difference,
    sessionNumber = summary.sessionNumber.takeIf(String::isNotBlank) ?: sessionNumber,
    terminalCode = summary.terminalCode.takeIf(String::isNotBlank) ?: terminalCode,
    outletName = summary.outletName.takeIf(String::isNotBlank) ?: outletName,
    hasPendingReviews = summary.hasPendingReviews,
    isRecovered = summary.recovered,
    isCashCounted = summary.cashCounted ?: isCashCounted,
    adjustmentsAfterClose = summary.adjustmentsAfterClose.map {
        CashSessionAdjustment(
            changedAt = it.changedAt.toDeviceOffsetIso(),
            actorName = it.actorName?.takeIf(String::isNotBlank),
            trigger = it.trigger,
            expectedCashBefore = BigDecimal.valueOf(it.expectedCashBefore),
            expectedCashAfter = BigDecimal.valueOf(it.expectedCashAfter),
            differenceBefore = BigDecimal.valueOf(it.differenceBefore),
            differenceAfter = BigDecimal.valueOf(it.differenceAfter),
        )
    },
)

internal fun CashExpenseDto.toCashExpense(sessionNumber: String? = null): CashExpense = CashExpense(
    id = id,
    sessionId = cashSessionId,
    userId = createdBy,
    userName = createdByName.takeIf(String::isNotBlank),
    amount = BigDecimal.valueOf(amount),
    description = description.ifBlank { category },
    createdAt = occurredAt.ifBlank { createdAt }.toDeviceOffsetIso(),
    expenseNumber = expenseNumber.takeIf(String::isNotBlank),
    category = category.takeIf(String::isNotBlank),
    sessionNumber = sessionNumber?.takeIf(String::isNotBlank),
)

internal fun CashExpenseListItemDto.toCashExpense(): CashExpense = CashExpense(
    id = id,
    sessionId = cashSessionId,
    userId = cashierUserId.ifBlank { createdBy },
    userName = cashierName.ifBlank { createdByName }.takeIf(String::isNotBlank),
    amount = BigDecimal.valueOf(amount),
    description = description.ifBlank { category },
    createdAt = occurredAt.ifBlank { createdAt }.toDeviceOffsetIso(),
    expenseNumber = expenseNumber.takeIf(String::isNotBlank),
    category = category.takeIf(String::isNotBlank),
    sessionNumber = sessionNumber.takeIf(String::isNotBlank),
)

private fun normalizeCashSessionStatusParam(raw: String?): String? = when (raw?.trim()?.lowercase(Locale.ROOT)) {
    null, "", "semua", "all" -> null
    "open", "terbuka", "aktif", "active" -> "OPEN"
    "closed", "ditutup", "tutup", "selesai" -> "CLOSED"
    else -> raw.trim().uppercase(Locale.ROOT)
}

private fun normalizeTransactionStatusParam(raw: String?): String? = when (raw?.trim()?.lowercase(Locale.ROOT)) {
    null, "", "semua", "all" -> null
    "lunas", "paid" -> "PAID"
    "dp", "partial" -> "PARTIAL"
    "hutang", "unpaid", "belum lunas", "credit" -> "UNPAID"
    "dibatalkan", "void", "voided" -> "VOIDED"
    "direfund", "dikembalikan", "refund", "refunded" -> "REFUNDED"
    else -> raw.trim().uppercase(Locale.ROOT)
}

private fun normalizePaymentMethodParam(raw: String?): String? = when (raw?.trim()?.lowercase(Locale.ROOT)) {
    null, "", "semua", "all" -> null
    "tunai", "cash" -> "CASH"
    "transfer", "transfer bank", "bank_transfer" -> "TRANSFER"
    "qris", "qr" -> "QRIS"
    "tempo", "credit", "kredit" -> "TEMPO"
    else -> raw.trim().uppercase(Locale.ROOT)
}

internal fun HistorySummaryMetaDto.toDomain(): HistoryListSummary = HistoryListSummary(
    totalAmount = totalAmount,
    transactionCount = transactionCount,
    voidedCount = voidedCount,
    unpaidAmount = unpaidAmount,
    unpaidCount = unpaidCount,
)

internal fun DailyTotalMetaDto.toDomain(): HistoryDailyTotal = HistoryDailyTotal(
    date = date,
    totalAmount = totalAmount,
    transactionCount = transactionCount,
    voidedCount = voidedCount,
)
