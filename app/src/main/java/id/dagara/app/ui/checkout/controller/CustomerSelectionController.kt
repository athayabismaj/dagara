package id.dagara.app.ui.checkout.controller

import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.limitChars
import id.dagara.app.ui.checkout.CartItemNotice
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.isCustomerLookupAccessDenied
import id.dagara.app.ui.checkout.recalculateCheckoutState
import id.dagara.app.ui.common.UiText
import java.math.BigDecimal
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    private val setError: (UiText) -> Unit,
) {
    private var customerSearchJob: Job? = null
    private var createAttempt: CreateAttempt? = null

    fun loadCustomers() {
        scope.launch {
            val query = uiState.value.customerPickerQuery
            val search = query.trim().takeIf(String::isNotBlank)
            uiState.update { state ->
                state.copy(isCustomerLoading = true, customerError = null)
            }

            val result = customerRepository.getCustomers(page = 1, limit = CUSTOMER_PAGE_LIMIT, search = search)
            // Jawaban untuk kata cari yang sudah diganti; pemuatan untuk kata cari terbaru menyusul.
            if (uiState.value.customerPickerQuery != query) return@launch
            when (result) {
                is RepositoryResult.Success -> {
                    val saved = result.data.data.filter(Customer::isActive)
                    val unsent = customerRepository.getUnsentCustomers(search)
                        .filter { new -> saved.none { it.id == new.id || (it.name.equals(new.name, true) && it.phone == new.phone) } }
                    uiState.update { state ->
                        state.copy(
                            customers = unsent + saved,
                            isCustomerLoading = false,
                            customerError = null
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    uiState.update { state ->
                        if (result.isCustomerLookupAccessDenied()) {
                            state.copy(
                                customers = emptyList(),
                                isCustomerLoading = false,
                                customerError = null
                            )
                        } else {
                            state.copy(
                                isCustomerLoading = false,
                                customerError = UiText.DynamicString(result.message)
                            )
                        }
                    }
                }
                is RepositoryResult.Exception -> {
                    uiState.update { state ->
                        state.copy(
                            isCustomerLoading = false,
                            customerError = UiText.DynamicString("Koneksi bermasalah. Pelanggan gagal dimuat.")
                        )
                    }
                }
            }
        }
    }

    fun openCustomerPicker() {
        if (!allowChange()) return
        uiState.update { it.copy(isCustomerPickerOpen = true, customerPickerQuery = "", customerError = null) }
        loadCustomers()
    }

    fun dismissCustomerPicker() = uiState.update { it.copy(isCustomerPickerOpen = false) }

    fun onCustomerSearchChanged(query: String) {
        uiState.update { it.copy(customerPickerQuery = query.limitChars(ServerTextLimit.CUSTOMER_NAME), customerError = null) }
        customerSearchJob?.cancel()
        customerSearchJob = scope.launch {
            delay(300)
            loadCustomers()
        }
    }

    fun selectCustomer(customer: Customer) {
        if (!allowChange()) return
        uiState.update { it.withCustomer(customer) }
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
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            uiState.update { it.copy(customerError = UiText.DynamicString("Nama pelanggan wajib diisi.")) }
            return
        }
        val cleanPhone = phone.trim().takeIf(String::isNotBlank)
        // Percobaan ulang untuk orang yang sama memakai kunci yang sama; server mengembalikan data yang sudah ada.
        val attempt = createAttempt?.takeIf { it.name == cleanName && it.phone == cleanPhone }
            ?: CreateAttempt(cleanName, cleanPhone, UUID.randomUUID().toString()).also { createAttempt = it }

        uiState.update { it.copy(isQuickCustomerSubmitting = true, customerError = null) }
        scope.launch {
            val command = CustomerCommand(
                name = cleanName,
                phone = cleanPhone,
                address = address.trim().takeIf(String::isNotBlank),
                isContractor = false,
                creditLimit = BigDecimal.ZERO,
                paymentTermDays = 0,
                clientGeneratedId = attempt.clientGeneratedId,
            )

            when (val result = customerRepository.createCustomer(command)) {
                is RepositoryResult.Success -> {
                    createAttempt = null
                    val created = result.data
                    uiState.update { state ->
                        state.copy(
                            customers = listOf(created) + state.customers.filter { it.id != created.id },
                            isQuickAddCustomerOpen = false,
                            isQuickCustomerSubmitting = false,
                            quickFeedbackMessage = "Pelanggan \"${created.name}\" disimpan dan dipilih.",
                        ).withCustomer(created)
                    }
                }
                is RepositoryResult.Error -> {
                    uiState.update {
                        it.copy(
                            isQuickCustomerSubmitting = false,
                            customerError = UiText.DynamicString(result.message)
                        )
                    }
                }
                is RepositoryResult.Exception -> {
                    uiState.update {
                        it.copy(
                            isQuickCustomerSubmitting = false,
                            customerError = UiText.DynamicString("Pelanggan belum tersimpan. Periksa koneksi, lalu coba lagi.")
                        )
                    }
                }
            }
        }
    }

    private companion object {
        const val CUSTOMER_PAGE_LIMIT = 50
    }
}

/** Data yang diisi kasir untuk satu pelanggan baru, beserta kunci pembuatannya. */
private data class CreateAttempt(val name: String, val phone: String?, val clientGeneratedId: String)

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
