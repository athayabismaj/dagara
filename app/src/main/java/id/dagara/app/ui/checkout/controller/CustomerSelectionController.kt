package id.dagara.app.ui.checkout.controller

import id.dagara.app.data.model.Customer
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.limitChars
import id.dagara.app.ui.checkout.CartItemNotice
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.recalculateCheckoutState
import id.dagara.app.ui.common.UiText
import id.dagara.app.ui.kasir.pelanggan.PelangganLoader
import id.dagara.app.ui.kasir.pelanggan.newCustomerCommand
import id.dagara.app.ui.kasir.pelanggan.newCustomerFailure
import id.dagara.app.ui.kasir.shared.SEARCH_DELAY_MILLIS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Mencari, memilih, dan menambah pelanggan untuk pesanan di keranjang. */
internal class CustomerSelectionController(
    private val uiState: MutableStateFlow<CheckoutUiState>,
    private val scope: CoroutineScope,
    private val customerRepository: CustomerRepository,
    /** `false` bila pesanan di keranjang terkunci; alasannya sudah ditampilkan. */
    private val allowChange: () -> Boolean,
    private val awaitRestored: suspend () -> Unit,
) {
    private val list = PelangganLoader(scope, customerRepository, query = { uiState.value.customerPickerQuery })

    init {
        scope.launch { list.state.collect { loaded -> uiState.update { it.copy(customerList = loaded) } } }
    }

    fun loadCustomers() = list.refresh()

    fun loadMoreCustomers() = list.loadMore()

    fun retryCustomers() = list.retry()

    fun openCustomerPicker() {
        if (!allowChange()) return
        val wasSearching = uiState.value.customerPickerQuery.isNotBlank()
        uiState.update { it.copy(isCustomerPickerOpen = true, customerPickerQuery = "", customerError = null) }
        if (wasSearching) list.restart() else list.refresh()
    }

    fun dismissCustomerPicker() = uiState.update { it.copy(isCustomerPickerOpen = false) }

    fun onCustomerSearchChanged(query: String) {
        uiState.update { it.copy(customerPickerQuery = query.limitChars(ServerTextLimit.CUSTOMER_NAME), customerError = null) }
        list.restart(SEARCH_DELAY_MILLIS)
    }

    fun selectCustomer(customer: Customer) {
        if (!allowChange()) return
        uiState.update { it.withCustomer(customer) }
    }

    /** Dari halaman Pelanggan. Menunggu keranjang dipulihkan, supaya pilihannya tidak tertimpa. */
    fun useCustomer(customer: Customer) {
        scope.launch {
            awaitRestored()
            if (!allowChange()) return@launch
            uiState.update { it.withCustomer(customer).copy(quickFeedbackMessage = "Pelanggan \"${customer.name}\" dipakai di keranjang.") }
        }
    }

    /** Kembali ke Pelanggan umum: harga retail, tanpa data pelanggan. */
    fun clearSelectedCustomer() {
        if (!allowChange()) return
        uiState.update { state ->
            state.copy(selectedCustomer = null, chosenDueDate = null, customerSearchQuery = "", isCustomerPickerOpen = false).withCustomerPrices()
        }
    }

    fun openQuickAddCustomer() {
        if (!allowChange()) return
        uiState.update { it.copy(isCustomerPickerOpen = false, isQuickAddCustomerOpen = true, customerError = null) }
    }

    fun dismissQuickAddCustomer() {
        uiState.update { it.copy(isQuickAddCustomerOpen = false, isQuickCustomerSubmitting = false, customerError = null) }
    }

    fun quickCreateCustomer(name: String, phone: String, address: String) {
        if (uiState.value.isQuickCustomerSubmitting || !allowChange()) return
        val command = newCustomerCommand(name, phone, address)
        if (command.name.isEmpty()) {
            uiState.update { it.copy(customerError = UiText.DynamicString("Nama pelanggan wajib diisi.")) }
            return
        }
        uiState.update { it.copy(isQuickCustomerSubmitting = true, customerError = null) }
        scope.launch {
            val result = customerRepository.createCustomer(command)
            if (result is RepositoryResult.Success) {
                val created = result.data
                list.add(created)
                uiState.update { state ->
                    state.copy(
                        isQuickAddCustomerOpen = false,
                        isQuickCustomerSubmitting = false,
                        quickFeedbackMessage = "Pelanggan \"${created.name}\" disimpan dan dipilih.",
                    ).withCustomer(created)
                }
            } else {
                uiState.update {
                    it.copy(isQuickCustomerSubmitting = false, customerError = result.newCustomerFailure()?.let(UiText::DynamicString))
                }
            }
        }
    }
}

private fun CheckoutUiState.withCustomer(customer: Customer): CheckoutUiState = copy(
    selectedCustomer = customer,
    // Termin milik pelanggan sebelumnya tidak berlaku untuk yang ini.
    chosenDueDate = chosenDueDate.takeIf { selectedCustomer?.id == customer.id },
    customerSearchQuery = customer.name,
    isCustomerPickerOpen = false,
    customerError = null,
    deliveryRecipientPhone = customer.phone?.takeIf { it.isNotBlank() } ?: deliveryRecipientPhone,
    deliveryAddress = deliveryAddress.ifBlank { customer.address.orEmpty() },
).withCustomerPrices()

/** Harga berganti karena pelanggannya berganti, bukan karena toko mengubahnya, jadi tanda harga lama tidak berlaku lagi. */
private fun CheckoutUiState.withCustomerPrices(): CheckoutUiState = recalculateCheckoutState(
    items = cartItems.map { it.copy(notice = it.notice?.copy(previousUnitPrice = null)?.takeIf { left -> left != CartItemNotice() }) },
    discount = transactionDiscount,
)
