package id.dagara.app.data.repository

import id.dagara.app.data.model.CashLocation
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CustomerReceivableSummary
import id.dagara.app.data.model.ManagedUser
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.model.Supplier
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.data.model.SupplierPaymentEntry

/** Satu halaman jawaban server beserta jumlah seluruh barisnya. */
data class PageRows<T>(val rows: List<T>, val total: Long, val totalPages: Int)

/** Daftar yang sudah lengkap. [total] adalah jumlah menurut server. */
data class AllRows<T>(val rows: List<T>, val total: Long)

/** Batas `limit` di server; nilai di atasnya ditolak. */
const val SERVER_PAGE_LIMIT = 100

private const val MAX_ATTEMPTS = 3

/**
 * Memuat semua halaman sebuah daftar dalam urutan server, tanpa baris ganda atau terlewat.
 *
 * Server memakai nomor halaman, jadi baris bergeser bila data berubah di tengah pemuatan. Jumlah yang sama belum tentu berarti
 * lengkap: satu baris bisa hilang dan satu baris lain masuk. Karena itu halaman-halaman sebelum yang terakhir dibaca ulang, dan
 * pemuatan diulang dari awal bila isinya bergeser. Daftar satu halaman tidak perlu dibaca ulang.
 *
 * Hasilnya selalu lengkap atau gagal: daftar yang terpotong tidak pernah dikembalikan sebagai berhasil.
 */
suspend fun <T> loadAllPages(
    idOf: (T) -> Any,
    fetchPage: suspend (page: Int, limit: Int) -> RepositoryResult<PageRows<T>>,
): RepositoryResult<AllRows<T>> {
    repeat(MAX_ATTEMPTS) {
        val pages = mutableListOf<PageRows<T>>()
        do {
            pages += when (val result = fetchPage(pages.size + 1, SERVER_PAGE_LIMIT)) {
                is RepositoryResult.Success -> result.data
                is RepositoryResult.Error -> return result
                is RepositoryResult.Exception -> return result
            }
        } while (pages.last().total == pages.first().total && pages.size < pages.last().totalPages)

        val rows = pages.flatMap { it.rows }.distinctBy(idOf)
        var isComplete = pages.all { it.total == pages.first().total } && rows.size >= pages.first().total
        for (index in 0 until pages.lastIndex) {
            if (!isComplete) break
            isComplete = when (val result = fetchPage(index + 1, SERVER_PAGE_LIMIT)) {
                is RepositoryResult.Success -> result.data.rows.map(idOf) == pages[index].rows.map(idOf)
                is RepositoryResult.Error -> return result
                is RepositoryResult.Exception -> return result
            }
        }
        if (isComplete) return RepositoryResult.Success(AllRows(rows, maxOf(pages.first().total, rows.size.toLong())))
    }
    return RepositoryResult.Error("LIST_CHANGED", "Daftar sedang berubah. Coba muat ulang.")
}

/** Semua pelanggan yang punya piutang, urut dari server. */
suspend fun ReceivableRepository.getAllCustomerSummaries(
    dueFilter: String? = null,
): RepositoryResult<AllRows<CustomerReceivableSummary>> =
    loadAllPages(CustomerReceivableSummary::customerId) { page, limit ->
        getCustomerSummaries(page = page, limit = limit, dueFilter = dueFilter).toPageRows { PageRows(it.data, it.total, it.totalPages) }
    }

/** Semua nota piutang seorang pelanggan. */
suspend fun ReceivableRepository.getAllReceivables(customerId: String): RepositoryResult<AllRows<Receivable>> =
    loadAllPages(Receivable::id) { page, limit ->
        getReceivables(page = page, limit = limit, customerId = customerId)
            .toPageRows { PageRows(it.data, it.total, it.totalPages) }
    }

/** Semua pembayaran piutang seorang pelanggan, tanpa catatan pembatalannya. */
suspend fun ReceivableRepository.getAllPaymentsOf(customerId: String): RepositoryResult<AllRows<ReceivablePaymentHistory>> =
    loadAllPages(ReceivablePaymentHistory::id) { page, limit ->
        getReceivablePaymentsFiltered(page = page, limit = limit, customerId = customerId, entryType = "PAYMENT")
            .toPageRows { PageRows(it.data, it.total, it.totalPages) }
    }

/**
 * Id pembayaran tunai yang uangnya dikembalikan bukan dari laci. Tempat uang kembali hanya tertulis di entri pembatalannya, yang tidak
 * pernah lebih tua dari pembayarannya.
 */
suspend fun ReceivableRepository.getIdsReturnedOutsideDrawer(customerId: String?, dateFrom: String?): RepositoryResult<Set<String>> {
    val result = loadAllPages(ReceivablePaymentHistory::id) { page, limit ->
        getReceivablePaymentsFiltered(page = page, limit = limit, customerId = customerId, method = "CASH", entryType = "REVERSAL", dateFrom = dateFrom)
            .toPageRows { PageRows(it.data, it.total, it.totalPages) }
    }
    return when (result) {
        is RepositoryResult.Success -> RepositoryResult.Success(
            result.data.rows.filter { it.cashLocation == CashLocation.OUTSIDE_DRAWER }.mapNotNullTo(mutableSetOf()) { it.reversedPaymentId }
        )
        is RepositoryResult.Error -> result
        is RepositoryResult.Exception -> result
    }
}

/** Pelanggan yang nota belum lunasnya cocok dengan [query] menurut pencarian server (nomor nota, struk, atau nota lama). */
suspend fun ReceivableRepository.findCustomersWithUnpaidNote(query: String): RepositoryResult<Set<String>> {
    val customerIds = mutableSetOf<String>()
    for (status in listOf("UNPAID", "PARTIAL")) {
        val result = loadAllPages(Receivable::id) { page, limit ->
            searchReceivables(query, status, page, limit).toPageRows { PageRows(it.data, it.total, it.totalPages) }
        }
        when (result) {
            is RepositoryResult.Success -> result.data.rows.mapTo(customerIds) { it.customerId }
            is RepositoryResult.Error -> return result
            is RepositoryResult.Exception -> return result
        }
    }
    return RepositoryResult.Success(customerIds)
}

/** Semua supplier, termasuk yang tidak aktif. */
suspend fun PurchasingRepository.getAllSuppliers(): RepositoryResult<AllRows<Supplier>> =
    loadAllPages(Supplier::id) { page, limit ->
        getSuppliers(page = page, limit = limit).toPageRows { PageRows(it.data, it.total, it.totalPages) }
    }

/** Semua nota hutang ke seorang supplier. */
suspend fun PurchasingRepository.getAllPayables(supplierId: String): RepositoryResult<AllRows<SupplierPayable>> =
    loadAllPages(SupplierPayable::id) { page, limit ->
        getPayables(page = page, limit = limit, supplierId = supplierId)
            .toPageRows { PageRows(it.data, it.total, it.totalPages) }
    }

/** Semua pembayaran hutang ke seorang supplier, tanpa catatan pembatalannya. */
suspend fun PurchasingRepository.getAllPaymentsTo(supplierId: String): RepositoryResult<AllRows<SupplierPaymentEntry>> =
    loadAllPages(SupplierPaymentEntry::id) { page, limit ->
        getSupplierPaymentsFiltered(page = page, limit = limit, supplierId = supplierId, entryType = "PAYMENT")
            .toPageRows { PageRows(it.data, it.total, it.totalPages) }
    }

suspend fun UserRepository.getAllUsers(): RepositoryResult<AllRows<ManagedUser>> =
    loadAllPages(ManagedUser::id) { page, limit ->
        getUsers(page = page, limit = limit).toPageRows { PageRows(it.data, it.total, it.totalPages) }
    }

/** Semua shift berstatus [status]. */
suspend fun CashReconciliationRepository.getAllSessions(status: String): RepositoryResult<AllRows<CashSession>> =
    loadAllPages(CashSession::id) { page, limit ->
        getSessions(page = page, limit = limit, status = status).toPageRows { PageRows(it.data, it.total, it.totalPages) }
    }

/** Kalimat untuk pemuatan yang gagal; null bila berhasil. */
internal fun RepositoryResult<*>.loadFailureText(): String? = when (this) {
    is RepositoryResult.Success -> null
    is RepositoryResult.Error -> message
    is RepositoryResult.Exception -> "Belum berhasil dimuat. Coba lagi."
}

internal inline fun <P, T> RepositoryResult<P>.toPageRows(rowsOf: (P) -> PageRows<T>): RepositoryResult<PageRows<T>> =
    when (this) {
        is RepositoryResult.Success -> RepositoryResult.Success(rowsOf(data))
        is RepositoryResult.Error -> this
        is RepositoryResult.Exception -> this
    }
