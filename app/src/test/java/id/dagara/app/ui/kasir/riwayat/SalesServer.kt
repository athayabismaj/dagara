package id.dagara.app.ui.kasir.riwayat

import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.HistoryDailyTotal
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import java.io.IOException
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId

/** Daftar nota kasir di server: memotong halaman dari daftar saat itu juga, seperti yang asli. */
internal class SalesServer(private val zone: ZoneId = ZoneId.of("Asia/Jakarta")) {
    data class Call(
        val page: Int, val limit: Int, val sessionId: String?, val search: String?, val status: String?, val paymentMethod: String?,
        val startDate: String?, val endDate: String?, val flags: List<String>?, val sort: String?, val includeSummary: Boolean,
    )

    val sales = mutableListOf<CashTransaction>()
    val calls = mutableListOf<Call>()
    var isDown = false

    /** Dijalankan sebelum jawaban dihitung, untuk mengubah daftarnya di tengah pemuatan. */
    var beforeAnswer: suspend (Call) -> Unit = {}

    fun sell(id: String, at: Instant, total: Long = 10_000, number: String = "TRX-$id", session: String = "s-1", status: String = "PAID") =
        sale(id, at, total, number, session, status).also(sales::add)

    private suspend fun answer(call: Call): RepositoryResult<CashTransactionPage> {
        calls += call
        beforeAnswer(call)
        if (isDown) return RepositoryResult.Exception(IOException("timeout"))
        val limit = call.limit.coerceIn(1, 100)
        val found = sales.filter { sale ->
            val day = OffsetDateTime.parse(sale.createdAt).atZoneSameInstant(zone).toLocalDate().toString()
            (call.sessionId == null || sale.sessionId == call.sessionId) &&
                (call.search == null || listOfNotNull(sale.receiptId, sale.originalReceiptId, sale.customerName).any { it.contains(call.search, ignoreCase = true) }) &&
                (call.status == null || sale.status == call.status) &&
                (call.startDate == null || day >= call.startDate) && (call.endDate == null || day <= call.endDate)
        }
        val sorted = when (call.sort) {
            "amount_desc" -> found.sortedWith(compareByDescending<CashTransaction> { it.total }.thenByDescending { it.id })
            "receipt_number" -> found.sortedBy { it.receiptId }
            else -> found.sortedWith(compareByDescending<CashTransaction> { Instant.parse(it.createdAt) }.thenByDescending { it.id })
        }
        val counted = found.filter { it.status != "VOIDED" }
        val rows = sorted.drop((call.page - 1) * limit).take(limit)
        return RepositoryResult.Success(
            CashTransactionPage(
                data = rows, total = found.size.toLong(), page = call.page, limit = limit, totalPages = (found.size + limit - 1) / limit,
                summary = if (!call.includeSummary) null else HistoryListSummary(counted.sumOf { it.total }.toLong(), counted.size.toLong(), found.size.toLong() - counted.size, 0, 0),
                dailyTotals = if (!call.includeSummary) null else rows.groupBy { it.createdAt.take(10) }.map { (day, ofDay) -> HistoryDailyTotal(day, ofDay.sumOf { it.total }.toLong(), ofDay.size.toLong(), 0) },
            ),
        )
    }

    suspend fun page(page: Int, limit: Int) = answer(Call(page, limit, null, null, null, null, null, null, null, "newest", includeSummary = true))

    val repository: CashReconciliationRepository = object : CashReconciliationRepository by unused() {
        override suspend fun getTransactions(
            page: Int, limit: Int, sessionId: String?, search: String?, receiptNumber: String?, cashierId: String?, customerId: String?,
            paymentMethod: String?, status: String?, startDate: String?, endDate: String?, flags: List<String>?, sort: String?, includeSummary: Boolean,
        ) = answer(Call(page, limit, sessionId, search, status, paymentMethod, startDate, endDate, flags, sort, includeSummary))
    }

    private fun unused() = Proxy.newProxyInstance(
        CashReconciliationRepository::class.java.classLoader, arrayOf(CashReconciliationRepository::class.java),
    ) { _, method, _ -> error("tidak dipakai: ${method.name}") } as CashReconciliationRepository
}

internal fun sale(id: String, at: Instant, total: Long = 10_000, number: String = "TRX-$id", session: String = "s-1", status: String = "PAID") = CashTransaction(
    id = id, receiptId = number, sessionId = session, customerId = null, customerName = null, cashierId = "kasir-1", paymentMethods = listOf("CASH"),
    type = "SALE", status = status, total = BigDecimal(total), paidAmount = BigDecimal(total), createdAt = at.toString(),
)
