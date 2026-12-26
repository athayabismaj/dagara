package id.dagara.app.ui.checkout.controller

import id.dagara.app.data.local.customer.CustomerCredit
import id.dagara.app.data.local.customer.CustomerCreditReader
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.isOnCredit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Sisa batas kredit pelanggan yang membeli tempo atau DP. Yang tersimpan di HP tampil dulu, lalu diperbarui dari server. */
internal class CustomerCreditController(
    private val uiState: MutableStateFlow<CheckoutUiState>,
    private val scope: CoroutineScope,
    private val reader: CustomerCreditReader?,
    private val customerRepository: CustomerRepository,
) {
    private var loading: Job? = null

    fun start() {
        if (reader == null) return
        scope.launch {
            uiState.map { it.creditCustomerId() to it.isOfflineMode }.distinctUntilChanged().collect { refresh() }
        }
    }

    fun refresh() {
        val reader = reader ?: return
        loading?.cancel()
        val customerId = uiState.value.creditCustomerId()
        if (uiState.value.customerCredit?.customerId != customerId) uiState.update { it.copy(customerCredit = null) }
        if (customerId == null) return
        loading = scope.launch {
            val stored = runSuspendCatching { reader.read(customerId) }.getOrNull()
            show(customerId, stored)
            if (uiState.value.isOfflineMode) return@launch
            customerRepository.getCustomerById(customerId)
            // Repositorinya bisa menjawab dari HP saat server tidak terjangkau; hanya data yang benar-benar baru yang dianggap baru.
            val updated = runSuspendCatching { reader.read(customerId) }.getOrNull() ?: return@launch
            show(customerId, updated.copy(isFresh = stored == null || updated.dataAtMillis > stored.dataAtMillis))
        }
    }

    private fun show(customerId: String, credit: CustomerCredit?) =
        uiState.update { if (it.creditCustomerId() == customerId) it.copy(customerCredit = credit) else it }
}

private fun CheckoutUiState.creditCustomerId(): String? = selectedCustomer?.id?.takeIf { isOnCredit }
