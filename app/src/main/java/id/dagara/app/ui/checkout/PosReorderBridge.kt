package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.QuotationDetail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class PosReorderBridge {
    private val _pendingReorder = MutableStateFlow<CashTransactionDetail?>(null)
    val pendingReorder: StateFlow<CashTransactionDetail?> = _pendingReorder.asStateFlow()

    private val _pendingQuotation = MutableStateFlow<QuotationDetail?>(null)
    val pendingQuotation: StateFlow<QuotationDetail?> = _pendingQuotation.asStateFlow()

    private val _uncertainOrdersRequested = MutableStateFlow(false)
    val uncertainOrdersRequested: StateFlow<Boolean> = _uncertainOrdersRequested.asStateFlow()

    /** Kasir memilih "Periksa dulu" dari keluar akun atau tutup shift. */
    fun requestUncertainOrders() {
        _uncertainOrdersRequested.value = true
    }

    fun consumeUncertainOrdersRequest(): Boolean = _uncertainOrdersRequested.compareAndSet(expect = true, update = false)

    private val _requestedSearch = MutableStateFlow<String?>(null)

    /** Kata cari yang diminta Notifikasi atau Kalkulator; keranjang tidak ikut berubah. */
    val requestedSearch: StateFlow<String?> = _requestedSearch.asStateFlow()

    fun requestSearch(query: String) {
        _requestedSearch.value = query
    }

    fun consumeSearch() {
        _requestedSearch.value = null
    }

    fun enqueue(transaction: CashTransactionDetail) {
        _pendingReorder.value = transaction
    }

    fun consume(): CashTransactionDetail? {
        var captured: CashTransactionDetail? = null
        _pendingReorder.update { current ->
            captured = current
            null
        }
        return captured
    }

    fun enqueueQuotation(quotation: QuotationDetail) {
        _pendingQuotation.value = quotation
    }

    fun consumeQuotation(): QuotationDetail? {
        var captured: QuotationDetail? = null
        _pendingQuotation.update { current ->
            captured = current
            null
        }
        return captured
    }

    private val _pendingCustomer = MutableStateFlow<Customer?>(null)

    /** "Pakai di keranjang" dari halaman Pelanggan. */
    val pendingCustomer: StateFlow<Customer?> = _pendingCustomer.asStateFlow()

    fun enqueueCustomer(customer: Customer) {
        _pendingCustomer.value = customer
    }

    fun consumeCustomer() {
        _pendingCustomer.value = null
    }

    fun clear() {
        _pendingCustomer.value = null
        _pendingReorder.value = null
        _pendingQuotation.value = null
        _uncertainOrdersRequested.value = false
        _requestedSearch.value = null
    }
}
