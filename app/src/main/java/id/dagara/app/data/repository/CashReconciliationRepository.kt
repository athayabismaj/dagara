package id.dagara.app.data.repository

import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashExpensePage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.TransactionVoidResult
import java.math.BigDecimal

interface CashReconciliationRepository {
    suspend fun getSessions(
        page: Int,
        limit: Int,
        status: String? = null,
        startDate: String? = null,
        endDate: String? = null,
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
        endDate: String? = null,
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
        sort: String? = null,
        includeSummary: Boolean = false,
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
        endDate: String? = null,
    ): RepositoryResult<CashExpensePage>

    suspend fun getExpenseHistory(
        page: Int,
        limit: Int,
        sessionId: String? = null,
        startDate: String? = null,
        endDate: String? = null,
        cashierId: String? = null,
        category: String? = null,
        search: String? = null,
    ): RepositoryResult<CashExpensePage> = getExpenseHistory(
        page = page,
        limit = limit,
        sessionId = sessionId,
        startDate = startDate,
        endDate = endDate,
    )

    suspend fun payTransactionDebt(
        transactionId: String,
        amount: BigDecimal,
        method: String,
        idempotencyKey: String? = null,
    ): RepositoryResult<CashTransactionDetail>
}
