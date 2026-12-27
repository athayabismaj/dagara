package id.dagara.app.data.transactions

import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.HistoryDailyTotal
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.data.repository.RepositoryResult

/** Bagian depan daftar penjualan server yang sudah termuat, tanpa ganda dan tanpa yang terlewat. */
data class ServerSales(
    val sales: List<CashTransaction>,
    val total: Long,
    val summary: HistoryListSummary?,
    val dailyTotals: Map<String, HistoryDailyTotal>,
) {
    val hasMore: Boolean get() = sales.size < total
}

sealed interface ServerSalesResult {
    data class Loaded(val sales: ServerSales) : ServerSalesResult
    data class Failed(val failure: RepositoryResult<*>) : ServerSalesResult

    /** Daftarnya terus berubah selama dimuat, jadi belum tentu lengkap. */
    data object KeepsChanging : ServerSalesResult
}

/**
 * Memuat daftar server halaman demi halaman untuk satu saringan. Server memotong daftar menurut urutan, jadi nota yang masuk atau
 * keluar di tengah jalan menggeser halaman berikutnya. Pergeseran itu dikenali dari jumlah, ringkasan, atau nota yang muncul dua
 * kali; bagian depannya lalu dimuat ulang sampai semua halamannya berasal dari daftar yang sama.
 */
class ServerSalesPager(private val fetch: suspend (page: Int, limit: Int) -> RepositoryResult<CashTransactionPage>) {
    private var loaded: ServerSales? = null

    suspend fun first(): ServerSalesResult = load(PAGE_SIZE)

    /** Memuat ulang sebanyak yang sudah tampil. */
    suspend fun refresh(): ServerSalesResult = load(loaded?.sales?.size ?: PAGE_SIZE)

    suspend fun next(): ServerSalesResult {
        val before = loaded ?: return first()
        if (!before.hasMore) return ServerSalesResult.Loaded(before)
        if (before.sales.size % PAGE_SIZE != 0) return load(before.sales.size + PAGE_SIZE)
        val page = when (val answer = fetch(before.sales.size / PAGE_SIZE + 1, PAGE_SIZE)) {
            is RepositoryResult.Success -> answer.data
            else -> return ServerSalesResult.Failed(answer)
        }
        return joined(before, page)?.let(::keep) ?: load(before.sales.size + PAGE_SIZE)
    }

    private suspend fun load(count: Int): ServerSalesResult {
        val limit = if (count <= PAGE_SIZE) PAGE_SIZE else MAX_LIMIT
        repeat(ATTEMPTS) {
            var sales: ServerSales? = null
            var page = 1
            while (true) {
                val answer = when (val answer = fetch(page, limit)) {
                    is RepositoryResult.Success -> answer.data
                    else -> return ServerSalesResult.Failed(answer)
                }
                sales = (if (page == 1) answer.toServerSales() else joined(checkNotNull(sales), answer)) ?: break
                if (!sales.hasMore || sales.sales.size >= count) return keep(sales)
                page++
            }
        }
        return ServerSalesResult.KeepsChanging
    }

    private fun keep(sales: ServerSales): ServerSalesResult {
        loaded = sales
        return ServerSalesResult.Loaded(sales)
    }

    /** `null` bila halaman ini berasal dari daftar yang sudah berubah. */
    private fun joined(before: ServerSales, page: CashTransactionPage): ServerSales? {
        val ids = before.sales.mapTo(HashSet()) { it.id }
        val isSameList = page.total == before.total && page.summary == before.summary && page.data.isNotEmpty() && page.data.none { it.id in ids }
        if (!isSameList) return null
        return before.copy(sales = before.sales + page.data, dailyTotals = before.dailyTotals + page.dailyTotals.byDate())
    }

    private fun CashTransactionPage.toServerSales(): ServerSales? {
        val rows = data.distinctBy { it.id }
        // Halaman kosong sementara servernya menghitung ada isinya: daftarnya sedang berubah.
        return ServerSales(rows, total, summary, dailyTotals.byDate()).takeUnless { rows.isEmpty() && total > 0 }
    }

    private fun List<HistoryDailyTotal>?.byDate() = orEmpty().associateBy { it.date }

    companion object {
        const val PAGE_SIZE = 50
        private const val MAX_LIMIT = 100
        private const val ATTEMPTS = 3
    }
}
