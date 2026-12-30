package id.dagara.app.ui.kasir.pelanggan

import id.dagara.app.ui.components.notifications.NotifKind
import id.dagara.app.ui.components.notifications.Notif
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.Customer
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.kasir.shared.PagedState
import id.dagara.app.ui.kasir.shared.SEARCH_DELAY_MILLIS
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
internal data class PelangganUiState(
    val query: String = "",
    val list: PagedState<Customer> = PagedState(),
    val detail: PelangganDetail? = null,
    val isAdding: Boolean = false,
    val isSaving: Boolean = false,
    val saveError: String? = null,
    /** Pop up notif yang belum dikirim ke layar. */
    val notice: Notif? = null,
)

@Immutable
internal data class PelangganDetail(val customer: Customer, val sales: BelanjaTerakhir)

/** Hanya penjualan lewat kasir ini: server tidak memberi kasir penjualan orang lain, jadi tidak ada totalnya. */
@Immutable
internal sealed interface BelanjaTerakhir {
    data object Loading : BelanjaTerakhir
    data class Loaded(val sales: List<CashTransaction>) : BelanjaTerakhir
    data class Failed(val message: String) : BelanjaTerakhir

    /** Server belum mengenal pelanggan ini. */
    data object NotSentYet : BelanjaTerakhir
}

/** Pelanggan untuk kasir: mencari, melihat, dan menambah. Mengubah dan menonaktifkan hanya untuk pemilik. */
internal class PelangganViewModel(
    private val customers: CustomerRepository,
    private val sales: CashReconciliationRepository,
    today: () -> LocalDate,
    private val saved: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val own = MutableStateFlow(PelangganUiState(query = saved[QUERY] ?: "", isAdding = saved[ADDING] ?: false))
    private val loader = PelangganLoader(viewModelScope, customers, query = { own.value.query }, today = today)
    val state: StateFlow<PelangganUiState> = combine(own, loader.state) { page, list -> page.copy(list = list) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, own.value)

    private var salesJob: Job? = null

    /** Piutangnya bisa berubah di halaman lain, misalnya setelah dibayar. */
    fun onResume() = loader.refresh()

    fun onQueryChanged(query: String) {
        saved[QUERY] = query
        own.update { it.copy(query = query) }
        loader.restart(SEARCH_DELAY_MILLIS)
    }

    fun loadMore() = loader.loadMore()

    fun retry() = loader.retry()

    fun openDetail(customer: Customer) {
        own.update { it.copy(detail = PelangganDetail(customer, BelanjaTerakhir.Loading)) }
        loadSales()
    }

    fun closeDetail() {
        salesJob?.cancel()
        own.update { it.copy(detail = null) }
    }

    fun loadSales() {
        val customer = own.value.detail?.customer ?: return
        salesJob?.cancel()
        if (customer.isUnsent) {
            showSales(customer, BelanjaTerakhir.NotSentYet)
            return
        }
        showSales(customer, BelanjaTerakhir.Loading)
        salesJob = viewModelScope.launch {
            val result = sales.getTransactions(page = 1, limit = SALES_SHOWN, sessionId = null, customerId = customer.id)
            showSales(
                customer,
                when {
                    result is RepositoryResult.Success -> BelanjaTerakhir.Loaded(result.data.data.take(SALES_SHOWN))
                    ServerUnavailabilityClassifier.isServerUnavailable(result) -> BelanjaTerakhir.Failed("Butuh internet untuk melihat belanja terakhir.")
                    else -> BelanjaTerakhir.Failed("Belanja terakhir gagal dimuat.")
                },
            )
        }
    }

    private fun showSales(customer: Customer, sales: BelanjaTerakhir) = own.update { state ->
        if (state.detail?.customer?.id == customer.id) state.copy(detail = state.detail.copy(sales = sales)) else state
    }

    fun openForm() = setAdding(true)

    fun closeForm() {
        if (!own.value.isSaving) setAdding(false)
    }

    private fun setAdding(isAdding: Boolean) {
        saved[ADDING] = isAdding
        own.update { it.copy(isAdding = isAdding, saveError = null) }
    }

    fun save(name: String, phone: String, address: String) {
        if (own.value.isSaving) return
        val command = newCustomerCommand(name, phone, address)
        if (command.name.isEmpty()) return own.update { it.copy(saveError = "Nama pelanggan wajib diisi.") }
        own.update { it.copy(isSaving = true, saveError = null) }
        viewModelScope.launch {
            val result = customers.createCustomer(command)
            own.update { it.copy(isSaving = false, saveError = result.newCustomerFailure()) }
            if (result is RepositoryResult.Success) {
                setAdding(false)
                loader.add(result.data)
                // Baris barunya sudah terlihat; yang perlu dikabarkan hanya bahwa belum terkirim.
                if (result.data.isUnsent) {
                    val notice = Notif(NotifKind.INFO, "Pelanggan disimpan di HP", "Dikirim saat ada internet")
                    own.update { it.copy(notice = notice) }
                }
            }
        }
    }

    fun clearNotice() = own.update { it.copy(notice = null) }

    companion object {
        private const val SALES_SHOWN = 3
        private const val QUERY = "query"
        private const val ADDING = "adding"

        fun factory(customers: CustomerRepository, sales: CashReconciliationRepository, today: () -> LocalDate): ViewModelProvider.Factory =
            viewModelFactory { initializer { PelangganViewModel(customers, sales, today, createSavedStateHandle()) } }
    }
}
