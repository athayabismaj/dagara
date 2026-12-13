package com.tbterminal.app.data.repository

import com.tbterminal.app.data.model.CashSession
import com.tbterminal.app.data.model.CashSessionPage
import com.tbterminal.app.data.model.CashExpense
import com.tbterminal.app.data.model.CashExpensePage
import com.tbterminal.app.data.model.CashTransactionDetail
import com.tbterminal.app.data.model.CashTransactionPage
import com.tbterminal.app.data.model.TransactionVoidResult
import com.tbterminal.app.data.model.TransactionRefundResult
import com.tbterminal.app.data.model.RefundDisposition
import com.tbterminal.app.data.remote.CashSessionResponseDto
import com.tbterminal.app.data.remote.CloseSessionRequestDto
import com.tbterminal.app.data.remote.PaginatedResponse
import com.tbterminal.app.data.remote.SalesApi
import com.tbterminal.app.data.remote.ServerUnavailabilityClassifier
import com.tbterminal.app.data.remote.safeApiCall
import com.tbterminal.app.data.sync.BackendHealthMonitor
import java.math.BigDecimal

interface CashReconciliationRepository {
    suspend fun getSessions(
        page: Int,
        limit: Int,
        status: String? = null,
        startDate: String? = null,
        endDate: String? = null
    ): RepositoryResult<CashSessionPage>

    suspend fun getSessions(
        page: Int,
        limit: Int,
        status: String? = null,
        cashierId: String? = null,
        terminalId: String? = null,
        startDate: String? = null,
        endDate: String? = null,
        sessionNumber: String? = null,
        search: String? = null,
    ): RepositoryResult<CashSessionPage> = getSessions(
        page = page,
        limit = limit,
        status = status,
        startDate = startDate,
        endDate = endDate,
    )
    suspend fun getActiveSession(): RepositoryResult<CashSession?>
    suspend fun getSessionById(id: String): RepositoryResult<CashSession>
    suspend fun openSession(startingCash: BigDecimal): RepositoryResult<CashSession>
    suspend fun closeSession(endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession>
    suspend fun forceCloseSession(sessionId: String, endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession>
    suspend fun getTransactions(
        page: Int,
        limit: Int,
        sessionId: String?,
        search: String? = null,
        receiptNumber: String? = null,
        cashierId: String? = null,
        customerId: String? = null,
        paymentMethod: String? = null,
        status: String? = null,
        startDate: String? = null,
        endDate: String? = null
    ): RepositoryResult<CashTransactionPage>

    suspend fun getTransactions(
        page: Int,
        limit: Int,
        sessionId: String?,
        search: String? = null,
        receiptNumber: String? = null,
        cashierId: String? = null,
        customerId: String? = null,
        paymentMethod: String? = null,
        status: String? = null,
        startDate: String? = null,
        endDate: String? = null,
        flags: List<String>? = null,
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
    )
    suspend fun getTransactionById(id: String): RepositoryResult<CashTransactionDetail>
    suspend fun voidTransaction(
        id: String,
        reason: String,
        idempotencyKey: String,
        managerApprovalId: String? = null,
    ): RepositoryResult<TransactionVoidResult>
    suspend fun refundTransaction(
        id: String,
        reason: String,
        disposition: RefundDisposition,
        idempotencyKey: String,
        managerApprovalId: String? = null,
    ): RepositoryResult<TransactionRefundResult>
    suspend fun addExpense(amount: BigDecimal, description: String): RepositoryResult<CashExpense>

    /** Pengeluaran berkategori (v1 memisahkan `category` dan `description`). */
    suspend fun addCategorizedExpense(
        amount: BigDecimal,
        category: String,
        description: String,
    ): RepositoryResult<CashExpense> = addExpense(amount, "$description ($category)")
    suspend fun getExpenses(sessionId: String): RepositoryResult<List<CashExpense>>
    suspend fun getExpenseHistory(
        page: Int,
        limit: Int,
        sessionId: String? = null,
        startDate: String? = null,
        endDate: String? = null
    ): RepositoryResult<CashExpensePage>
    suspend fun payTransactionDebt(
        transactionId: String,
        amount: BigDecimal,
        method: String,
        idempotencyKey: String? = null
    ): RepositoryResult<CashTransactionDetail>
}

/**
 * Sisa endpoint Ktor khusus OWNER (riwayat sesi, tutup paksa, riwayat pengeluaran). Semua alur kasir
 * (sesi aktif, buka/tutup, pengeluaran, transaksi, void/refund, pelunasan) sudah lewat `/api/v1`
 * di `V1CashReconciliationRepository`; pemanggilan ke sini berarti wiring v1 hilang.
 */
class RemoteCashReconciliationRepository(
    private val salesApi: SalesApi,
    private val backendHealthMonitor: BackendHealthMonitor? = null,
) : CashReconciliationRepository {
    override suspend fun getSessions(
        page: Int,
        limit: Int,
        status: String?,
        startDate: String?,
        endDate: String?
    ): RepositoryResult<CashSessionPage> {
        return safeApiCall { salesApi.getSessions(page, limit, status, startDate, endDate) }
            .toRepositoryResult { response ->
                val sessionPage = response.data
                if (!response.success || sessionPage == null) {
                    RepositoryResult.Error(
                        code = response.code ?: "CASH_SESSIONS_FAILED",
                        message = response.message ?: response.error ?: "Riwayat sesi kas gagal dimuat."
                    )
                } else {
                    RepositoryResult.Success(sessionPage.toCashSessionPage())
                }
            }
    }

    override suspend fun getSessionById(id: String): RepositoryResult<CashSession> {
        return safeApiCall { salesApi.getSessionById(id) }
            .toRepositoryResult { response ->
                val session = response.data
                if (!response.success || session == null) {
                    RepositoryResult.Error(
                        code = response.code ?: "CASH_SESSION_DETAIL_FAILED",
                        message = response.message ?: response.error ?: "Detail sesi kas gagal dimuat."
                    )
                } else {
                    RepositoryResult.Success(session.toCashSession())
                }
            }
    }

    override suspend fun forceCloseSession(
        sessionId: String,
        endingCashPhysical: BigDecimal,
        notes: String?
    ): RepositoryResult<CashSession> {
        val request = CloseSessionRequestDto(
            endingCashPhysical = endingCashPhysical,
            notes = notes
        )
        return safeApiCall { salesApi.forceCloseSession(sessionId, request) }
            .toRepositoryResult { response ->
                val session = response.data
                if (!response.success || session == null) {
                    RepositoryResult.Error(
                        code = response.code ?: "FORCE_CLOSE_CASH_SESSION_FAILED",
                        message = response.message ?: response.error ?: "Sesi kas gagal ditutup oleh supervisor."
                    )
                } else {
                    RepositoryResult.Success(session.toCashSession())
                }
            }.updateBackendHealth()
    }

    override suspend fun getActiveSession(): RepositoryResult<CashSession?> = migrated()
    override suspend fun openSession(startingCash: BigDecimal): RepositoryResult<CashSession> = migrated()
    override suspend fun closeSession(endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = migrated()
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
    ): RepositoryResult<CashTransactionPage> = migrated()
    override suspend fun getTransactionById(id: String): RepositoryResult<CashTransactionDetail> = migrated()
    override suspend fun voidTransaction(id: String, reason: String, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionVoidResult> = migrated()
    override suspend fun refundTransaction(
        id: String,
        reason: String,
        disposition: RefundDisposition,
        idempotencyKey: String,
        managerApprovalId: String?,
    ): RepositoryResult<TransactionRefundResult> = migrated()
    override suspend fun addExpense(amount: BigDecimal, description: String): RepositoryResult<CashExpense> = migrated()
    override suspend fun getExpenses(sessionId: String): RepositoryResult<List<CashExpense>> = migrated()
    override suspend fun payTransactionDebt(
        transactionId: String,
        amount: BigDecimal,
        method: String,
        idempotencyKey: String?,
    ): RepositoryResult<CashTransactionDetail> = migrated()

    private fun migrated(): RepositoryResult.Error =
        RepositoryResult.Error("ENDPOINT_MIGRATED", "Fitur ini memakai API v1. Muat ulang aplikasi.")

    private fun <T> RepositoryResult<T>.updateBackendHealth(): RepositoryResult<T> {
        when {
            this is RepositoryResult.Success -> backendHealthMonitor?.markConnected()
            ServerUnavailabilityClassifier.isServerUnavailable(this) -> backendHealthMonitor?.markUnreachable()
        }
        return this
    }

    override suspend fun getExpenseHistory(
        page: Int,
        limit: Int,
        sessionId: String?,
        startDate: String?,
        endDate: String?
    ): RepositoryResult<CashExpensePage> {
        return safeApiCall { salesApi.getExpenseHistory(page, limit, sessionId, startDate, endDate) }
            .toRepositoryResult { response ->
                val expenses = response.data
                if (!response.success || expenses == null) {
                    RepositoryResult.Error(
                        code = response.code ?: "GET_EXPENSE_HISTORY_FAILED",
                        message = response.message ?: response.error ?: "Gagal memuat riwayat pengeluaran."
                    )
                } else {
                    RepositoryResult.Success(expenses.toCashExpensePage())
                }
            }
    }

}

private fun com.tbterminal.app.data.remote.CashExpenseResponseDto.toCashExpense(): CashExpense {
    return CashExpense(
        id = id,
        sessionId = sessionId,
        userId = userId,
        userName = userName,
        amount = amount,
        description = description,
        createdAt = createdAt
    )
}

private fun PaginatedResponse<com.tbterminal.app.data.remote.CashExpenseResponseDto>.toCashExpensePage(): CashExpensePage {
    return CashExpensePage(
        data = data.map { it.toCashExpense() },
        total = total,
        page = page,
        limit = limit,
        totalPages = totalPages
    )
}

private fun CashSessionResponseDto.toCashSession(): CashSession {
    return CashSession(
        id = id,
        userId = userId,
        userName = userName,
        openedAt = openedAt,
        closedAt = closedAt,
        openingCash = openingCash,
        closingCash = closingCash,
        systemCash = systemCash,
        difference = difference,
        totalExpenses = totalExpenses,
        notes = notes,
        status = status
    )
}

private fun PaginatedResponse<CashSessionResponseDto>.toCashSessionPage(): CashSessionPage {
    return CashSessionPage(
        data = data.map { it.toCashSession() },
        total = total,
        page = page,
        limit = limit,
        totalPages = totalPages
    )
}
