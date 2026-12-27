package id.dagara.app.ui.piutang.batal

import id.dagara.app.data.model.CashLocation
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.model.ReceivablePaymentHistoryPage
import id.dagara.app.data.model.ReceivablePaymentReceipt
import id.dagara.app.data.model.ReverseReceivablePaymentCommand
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.piutang.ReceivableTestServer
import id.dagara.app.ui.piutang.samplePiutangPayments
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.net.SocketTimeoutException
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Aturan `POST /receivable-payments/{id}/reversal` di dagara-be: kunci dulu, lalu shift, lalu status, lalu isi laci. */
internal class CancelTestServer(vararg payments: ReceivablePaymentHistory) {
    class Drawer(val cashier: String, var expected: Long, var isOpen: Boolean = true)

    val drawers = linkedMapOf("s-sari" to Drawer("Sari", 300_000), "s-andi" to Drawer("Andi", 50_000))
    val payments = payments.associateBy { it.id }.toMutableMap()
    val sent = mutableListOf<ReverseReceivablePaymentCommand>()
    private val saved = mutableMapOf<String, Pair<ReverseReceivablePaymentCommand, ReceivablePaymentReceipt>>()
    private val reversals = mutableListOf<ReceivablePaymentHistory>()

    /** Jawaban berikutnya hilang di jalan; [Boolean] berarti server sempat menyimpannya. */
    var loseNextAnswer: Boolean? = null
    var failShifts = false
    val savedCount get() = saved.size

    val receivables: ReceivableRepository = object : ReceivableRepository by ReceivableTestServer(1).repository {
        override suspend fun getReceivablePaymentDetail(paymentId: String) = RepositoryResult.Success(this@CancelTestServer.payments.getValue(paymentId))
        override suspend fun getReceivablePaymentsFiltered(
            page: Int, limit: Int, receivableId: String?, customerId: String?, method: String?, userId: String?, entryType: String?, search: String?,
            dateFrom: String?, dateTo: String?,
        ): RepositoryResult<ReceivablePaymentHistoryPage> {
            val rows = if (entryType == "REVERSAL") reversals.toList() else this@CancelTestServer.payments.values.toList()
            return RepositoryResult.Success(ReceivablePaymentHistoryPage(rows, rows.size.toLong(), page, limit, 1))
        }
        override suspend fun reverseReceivablePayment(command: ReverseReceivablePaymentCommand): RepositoryResult<ReceivablePaymentReceipt> {
            sent += command
            val lost = loseNextAnswer.also { loseNextAnswer = null }
            val answer = if (lost == false) null else reverse(command)
            return if (lost != null) RepositoryResult.Exception(SocketTimeoutException("timeout")) else answer!!
        }
    }

    val shifts: CashReconciliationRepository = Proxy.newProxyInstance(
        CashReconciliationRepository::class.java.classLoader, arrayOf(CashReconciliationRepository::class.java),
    ) { _, method, args ->
        if (method.name != "getSessions") error("Tidak ditiru: ${method.name}")
        check("OPEN" in args.orEmpty()) { "Hanya shift terbuka yang boleh ditawarkan" }
        val rows = drawers.filterValues { it.isOpen }.map { (id, drawer) -> session(id, drawer) }
        if (failShifts) RepositoryResult.Exception(java.io.IOException("putus")) else RepositoryResult.Success(CashSessionPage(rows, rows.size.toLong(), 1, 100, 1))
    } as CashReconciliationRepository

    private fun reverse(command: ReverseReceivablePaymentCommand): RepositoryResult<ReceivablePaymentReceipt> {
        saved[command.idempotencyKey]?.let { (first, receipt) ->
            return if (first == command) RepositoryResult.Success(receipt.copy(idempotentReplay = true)) else refuse(409, "IDEMPOTENCY_KEY_REUSED")
        }
        val payment = payments.getValue(command.paymentId)
        payment.batchId?.let { return refuse(409, "RECEIVABLE_PAYMENT_PART_OF_BATCH", "batchId" to it, "paymentNumber" to "RCP-GAB") }
        val isCash = payment.method == "tunai"
        if (command.cashSessionId != null && !isCash) return refuse(400, "VALIDATION_ERROR")
        val chosen = command.cashSessionId?.let { drawers.getValue(it) }
        if (chosen?.isOpen == false) return refuse(409, "SESSION_NOT_OPEN")
        if (payment.isReversed) return refuse(409, "RECEIVABLE_PAYMENT_ALREADY_REVERSED")
        val drawer = chosen ?: drawers[payment.cashSessionId]?.takeIf { isCash && it.isOpen }
        val amount = payment.amount.toLong()
        if (drawer != null && drawer.expected < amount) {
            return refuse(422, "CASH_DRAWER_INSUFFICIENT", "cashierName" to drawer.cashier, "expectedCash" to drawer.expected)
        }
        drawer?.let { it.expected -= amount }
        val location = if (!isCash) CashLocation.NONE else if (drawer != null) CashLocation.DRAWER else CashLocation.OUTSIDE_DRAWER
        payments[payment.id] = payment.copy(isReversed = true, reversalReason = command.reason)
        reversals += payment.copy(id = "batal-${payment.id}", entryType = "REVERSAL", reversedPaymentId = payment.id, cashLocation = location)
        val receipt = with(payment) {
            ReceivablePaymentReceipt(
                id = "batal-$id", paymentNumber = "RCP-B", receivableId = receivableId, customerId = customerId, customerName = customerName, amount = amount.toBigDecimal(),
                method = method, reference = null, notes = null, paidAt = paidAt, paymentDate = paymentDate, entryType = "REVERSAL", reversedPaymentId = id,
                receivedBy = "u1", receivedByName = "Hendra", balanceBefore = balanceAfter, balanceAfter = balanceBefore, receivableStatus = "UNPAID",
                receivableRemainingAmount = balanceBefore, idempotentReplay = false, cashLocation = location,
            )
        }
        saved[command.idempotencyKey] = command to receipt
        return RepositoryResult.Success(receipt)
    }

    private fun refuse(status: Int, code: String, vararg details: Pair<String, Any>) = RepositoryResult.Error(
        code = code, message = "ditolak", httpStatus = status,
        details = buildJsonObject { details.forEach { (key, value) -> if (value is Long) put(key, value) else put(key, value.toString()) } },
    )

    private fun session(id: String, drawer: Drawer) = CashSession(
        id = id, userId = "u-$id", userName = drawer.cashier, openedAt = "2026-12-27T01:00:00Z", closedAt = null, openingCash = BigDecimal.ZERO, closingCash = null,
        systemCash = drawer.expected.toBigDecimal(), difference = null, totalExpenses = BigDecimal.ZERO, notes = null, status = "OPEN",
        terminalCode = if (id == "s-sari") "KSR-01" else "KSR-02", outletName = "Toko Pusat",
    )

    companion object {
        /** Cicilan tunai Rp 200.000 dari Pak Budi yang diterima di [shift]. */
        fun cashPayment(shift: String?, id: String = "p-1", batch: Boolean = false) = samplePiutangPayments()[1].copy(
            id = id, customerName = "Pak Budi", amount = BigDecimal(200_000), balanceBefore = BigDecimal(500_000), balanceAfter = BigDecimal(300_000),
            cashLocation = CashLocation.DRAWER, cashSessionId = shift, isBatch = batch, allocationCount = if (batch) 2 else 1,
        )
    }
}
