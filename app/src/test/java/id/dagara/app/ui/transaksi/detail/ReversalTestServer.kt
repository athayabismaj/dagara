package id.dagara.app.ui.transaksi.detail

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.CashExpensePage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.ManagerApprovalResourceType
import id.dagara.app.data.model.ManagerApprovalStatus
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.TransactionVoidResult
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import java.io.IOException
import java.math.BigDecimal
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Pembatalan dan refund seperti `dagara-be`: kunci dicari lebih dulu, lalu status nota, lalu persetujuan, semuanya dalam satu
 * transaksi database. Isi yang berbeda dengan kunci yang sama ditolak `IDEMPOTENCY_KEY_REUSED`.
 */
internal class ReversalTestServer(vararg notes: CashTransactionDetail) : CashReconciliationRepository {
    val notes = notes.associateBy { it.id }.toMutableMap()
    val expiredApprovals = mutableSetOf<String>()
    val calls = mutableListOf<Call>()
    var activeShift: CashSession? = null
    private val savedKeys = mutableMapOf<String, Pair<String, Boolean>>()

    /** Kiriman berikutnya sampai dan diproses, tetapi jawabannya hilang. */
    var loseNextAnswer = false

    /** Kiriman berikutnya hilang sebelum sampai ke server. */
    var dropNextRequest = false

    /** Jawaban untuk kiriman-kiriman berikutnya, tanpa memprosesnya. */
    val refusals = ArrayDeque<RepositoryResult.Error>()
    var detailAnswer: RepositoryResult<CashTransactionDetail>? = null

    data class Call(val transactionId: String, val key: String, val isVoid: Boolean, val reason: String, val approvalId: String?)

    override suspend fun getTransactionById(id: String): RepositoryResult<CashTransactionDetail> =
        detailAnswer ?: RepositoryResult.Success(notes.getValue(id))

    override suspend fun voidTransaction(id: String, reason: String, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionVoidResult> =
        process(Call(id, idempotencyKey, isVoid = true, reason, managerApprovalId), content = "$id|$reason|$managerApprovalId") { isReplay ->
            TransactionVoidResult("void-$id", id, notes.getValue(id).receiptId, reason, AT, isReplay)
        }

    override suspend fun refundTransaction(
        id: String, reason: String, disposition: RefundDisposition, idempotencyKey: String, managerApprovalId: String?,
    ): RepositoryResult<TransactionRefundResult> =
        process(Call(id, idempotencyKey, isVoid = false, reason, managerApprovalId), content = "$id|$reason|$disposition|$managerApprovalId") { isReplay ->
            val note = notes.getValue(id)
            TransactionRefundResult("refund-$id", "RFD-1", id, "REFUNDED", note.total, note.paidAmount, disposition, reason, AT, isReplay)
        }

    private fun <R> process(call: Call, content: String, answer: (isReplay: Boolean) -> R): RepositoryResult<R> {
        calls += call
        if (dropNextRequest) {
            dropNextRequest = false
            return RepositoryResult.Exception(IOException("unexpected end of stream"))
        }
        refusals.removeFirstOrNull()?.let { return it }
        val saved = savedKeys[call.key]
        val note = notes.getValue(call.transactionId)
        val result: RepositoryResult<R> = when {
            saved != null -> if (saved.first == content) RepositoryResult.Success(answer(true)) else refusal(409, "IDEMPOTENCY_KEY_REUSED")
            note.status in FINAL -> RepositoryResult.Error(
                "TRANSACTION_ALREADY_FINAL", "Transaksi sudah berstatus final", httpStatus = 409,
                details = buildJsonObject { put("status", note.status) },
            )
            call.approvalId in expiredApprovals -> refusal(409, "MANAGER_APPROVAL_EXPIRED")
            else -> {
                savedKeys[call.key] = content to call.isVoid
                notes[note.id] = note.copy(status = if (call.isVoid) "VOIDED" else "REFUNDED")
                RepositoryResult.Success(answer(false))
            }
        }
        if (!loseNextAnswer) return result
        loseNextAnswer = false
        return RepositoryResult.Exception(IOException("unexpected end of stream"))
    }

    override suspend fun getActiveSession(): RepositoryResult<CashSession?> = RepositoryResult.Success(activeShift)
    override suspend fun getTransactions(
        page: Int, limit: Int, sessionId: String?, search: String?, receiptNumber: String?, cashierId: String?, customerId: String?,
        paymentMethod: String?, status: String?, startDate: String?, endDate: String?,
    ): RepositoryResult<CashTransactionPage> = RepositoryResult.Success(CashTransactionPage(emptyList(), 0, page, limit, 1))
    override suspend fun getSessions(page: Int, limit: Int, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashSessionPage> = error("Tidak dipakai")
    override suspend fun getSessionById(id: String): RepositoryResult<CashSession> = error("Tidak dipakai")
    override suspend fun forceCloseSession(sessionId: String, endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = error("Tidak dipakai")
    override suspend fun getExpenseHistory(page: Int, limit: Int, sessionId: String?, startDate: String?, endDate: String?): RepositoryResult<CashExpensePage> = error("Tidak dipakai")
    override suspend fun payTransactionDebt(transactionId: String, amount: BigDecimal, method: String, idempotencyKey: String?): RepositoryResult<CashTransactionDetail> = error("Tidak dipakai")

    companion object {
        private const val AT = "2026-12-28T03:00:00Z"
        private val FINAL = setOf("VOIDED", "REFUNDED")

        fun refusal(httpStatus: Int, code: String, message: String = code): RepositoryResult.Error =
            RepositoryResult.Error(code, message, httpStatus = httpStatus)

        fun note(id: String, vararg payments: Pair<String, Long>) = CashTransactionDetail(
            id = id,
            receiptId = "TRX-$id",
            sessionId = "shift-1",
            customerId = null,
            customerName = null,
            type = "SALE",
            status = "PAID",
            total = payments.sumOf { it.second }.toBigDecimal(),
            paidAmount = payments.sumOf { it.second }.toBigDecimal(),
            amountTendered = payments.sumOf { it.second }.toBigDecimal(),
            changeAmount = BigDecimal.ZERO,
            createdAt = "2026-12-28T02:00:00Z",
            payments = payments.map { (method, amount) -> TransactionPaymentDetail("pay-$id-$method", method, amount.toBigDecimal(), paidAt = AT) },
            items = emptyList(),
        )

        fun approval(id: String, action: ManagerApprovalAction, transactionId: String) = ManagerApprovalGrant(
            approvalId = id,
            action = action,
            resourceType = ManagerApprovalResourceType.TRANSACTION,
            resourceId = transactionId,
            status = ManagerApprovalStatus.APPROVED,
            createdAt = AT,
            expiresAt = "2026-12-28T03:05:00Z",
        )
    }
}

/** Isi HP yang bertahan saat aplikasi ditutup. */
internal class PhoneStore : PendingSubmissionStore {
    val records = linkedMapOf<String, PendingSubmissionRecord>()
    override suspend fun load(scope: String) = records[scope]
    override suspend fun loadByScopePrefix(scopePrefix: String) = records.values.filter { it.scope.startsWith(scopePrefix) }
    override suspend fun save(record: PendingSubmissionRecord): Boolean {
        records[record.scope] = record
        return true
    }
    override suspend fun clear(scope: String) {
        records.remove(scope)
    }
    override suspend fun purgeExpired() = Unit
}
