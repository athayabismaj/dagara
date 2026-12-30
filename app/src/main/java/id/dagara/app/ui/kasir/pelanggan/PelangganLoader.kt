package id.dagara.app.ui.kasir.pelanggan

import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.checkout.isCustomerLookupAccessDenied
import id.dagara.app.ui.kasir.shared.LoadedPage
import id.dagara.app.ui.kasir.shared.PagedLoader
import id.dagara.app.ui.kasir.shared.PagedState
import id.dagara.app.ui.produk.shared.formatDataAsOf
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Pelanggan aktif, dipakai pemilih di Kasir dan halaman Pelanggan: yang belum terkirim di atas, lalu semua dari server. */
internal class PelangganLoader(
    scope: CoroutineScope,
    private val repository: CustomerRepository,
    private val query: () -> String,
    private val today: () -> LocalDate = LocalDate::now,
) {
    private val pages = PagedLoader(scope, Customer::id, "Pelanggan gagal dimuat. Coba lagi.", ::loadPage)
    val state: Flow<PagedState<Customer>> = pages.state.map { it.copy(items = it.items.withoutSentTwins()) }

    fun restart(delayMillis: Long = 0) = pages.restart(delayMillis)

    fun refresh() = pages.refresh()

    fun loadMore() = pages.loadMore()

    fun retry() = pages.retry()

    /** Pelanggan yang baru dibuat langsung terlihat, sebelum daftarnya dimuat ulang. */
    fun add(customer: Customer) = pages.change { rows -> listOf(customer) + rows.filter { it.id != customer.id } }

    private suspend fun loadPage(page: Int): RepositoryResult<LoadedPage<Customer>> {
        val search = query().trim().ifEmpty { null }
        return when (val result = repository.getCustomers(page = page, limit = PAGE_SIZE, search = search, status = ACTIVE)) {
            is RepositoryResult.Success -> {
                val saved = result.data.data.filter(Customer::isActive)
                val unsent = if (page == 1) repository.getUnsentCustomers(search) else emptyList()
                RepositoryResult.Success(LoadedPage(unsent + saved, page < result.data.totalPages, result.data.savedAtMillis?.let(::savedAtText)))
            }
            is RepositoryResult.Error ->
                if (result.isCustomerLookupAccessDenied()) RepositoryResult.Success(LoadedPage(emptyList(), hasMore = false)) else result
            is RepositoryResult.Exception -> result
        }
    }

    private fun savedAtText(savedAtMillis: Long): String {
        val savedAt = savedAtMillis.takeIf { it > 0 }?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDateTime().toString() }
        return "Tidak tersambung. ${formatDataAsOf(savedAt, today())}."
    }

    private companion object {
        const val PAGE_SIZE = 50
        const val ACTIVE = "ACTIVE"
    }
}

/**
 * Yang belum terkirim disembunyikan bila server sudah punya orang yang sama: jawabannya hilang, tetapi sudah tersimpan. Nama saja
 * belum cukup untuk menyamakan orang.
 */
internal fun List<Customer>.withoutSentTwins(): List<Customer> {
    val onServer = filterNot(Customer::isUnsent).mapNotNullTo(mutableSetOf(), Customer::person)
    return filterNot { it.isUnsent && it.person() in onServer }
}

private fun Customer.person(): Pair<String, String>? {
    val digits = phone.orEmpty().filter(Char::isDigit).ifEmpty { return null }
    return name.trim().lowercase() to digits
}

/** Kasir hanya boleh menambah pelanggan biasa; kontraktor dan batas kredit milik pemilik. */
internal fun newCustomerCommand(name: String, phone: String, address: String) = CustomerCommand(
    name = name.trim(),
    phone = phone.trim().ifEmpty { null },
    address = address.trim().ifEmpty { null },
    isContractor = false,
    creditLimit = BigDecimal.ZERO,
    paymentTermDays = 0,
)

/** Sebab pelanggan baru belum tersimpan, atau `null` bila sudah. */
internal fun RepositoryResult<Customer>.newCustomerFailure(): String? = when (this) {
    is RepositoryResult.Success -> null
    is RepositoryResult.Error -> if (httpStatus == 403) "Akun ini tidak punya izin menambah pelanggan." else message
    is RepositoryResult.Exception -> "Pelanggan belum tersimpan. Periksa internet, lalu coba lagi."
}
