package id.dagara.app.ui.checkout.controller

import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.limitChars
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.isCustomerLookupAccessDenied
import id.dagara.app.ui.checkout.recalculateCheckoutState
import id.dagara.app.ui.common.UiText
import java.math.BigDecimal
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

    fun loadCustomers() {
        scope.launch {
            val search = uiState.value.customerSearchQuery.trim().takeIf(String::isNotBlank)
            uiState.update { state ->
                state.copy(isCustomerLoading = true, customerError = null)
            }

            when (
                val result = customerRepository.getCustomers(
                    page = 1,
                    limit = CUSTOMER_PAGE_LIMIT,
                    search = search
                )
            ) {
                is RepositoryResult.Success -> {
                    uiState.update { state ->
                        state.copy(
                            customers = result.data.data.filter(Customer::isActive),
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

    fun onCustomerSearchChanged(query: String) {
        if (!allowChange()) return
        uiState.update { state ->
            state.copy(
                customerSearchQuery = query.limitChars(ServerTextLimit.CUSTOMER_NAME),
                selectedCustomer = null,
                customerError = null
            )
        }
        customerSearchJob?.cancel()
        customerSearchJob = scope.launch {
            delay(300)
            loadCustomers()
        }
    }

    fun selectCustomer(customer: Customer) {
        if (!allowChange()) return
        uiState.update { state ->
            val updatedRecipientPhone = customer.phone?.takeIf { it.isNotBlank() } ?: state.deliveryRecipientPhone
            val updatedAddress = if (state.deliveryAddress.isBlank() && !customer.address.isNullOrBlank()) {
                customer.address
            } else {
                state.deliveryAddress
            }
            state.copy(
                selectedCustomer = customer,
                customerSearchQuery = customer.name,
                customerError = null,
                deliveryRecipientPhone = updatedRecipientPhone,
                deliveryAddress = updatedAddress
            ).recalculateCheckoutState(state.cartItems, state.transactionDiscount)
        }
    }

    fun clearSelectedCustomer() {
        if (!allowChange()) return
        uiState.update { state ->
            state.copy(
                selectedCustomer = null,
                customerSearchQuery = ""
            ).recalculateCheckoutState(state.cartItems, state.transactionDiscount)
        }
        loadCustomers()
    }

    fun useQuickCustomerName() {
        if (!allowChange()) return
        val name = uiState.value.customerSearchQuery.trim()
        if (name.isBlank()) {
            setError(UiText.DynamicString("Nama pelanggan belum diisi."))
            return
        }

        uiState.update { state ->
            state.copy(
                customerSearchQuery = name,
                selectedCustomer = null,
                customerError = null
            )
        }
    }

    fun openQuickAddCustomer() {
        if (!allowChange()) return
        uiState.update { it.copy(isQuickAddCustomerOpen = true) }
    }

    fun dismissQuickAddCustomer() {
        uiState.update { it.copy(isQuickAddCustomerOpen = false, isQuickCustomerSubmitting = false) }
    }

    fun quickCreateCustomer(
        name: String,
        phone: String,
        address: String
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            uiState.update { it.copy(customerError = UiText.DynamicString("Nama pelanggan wajib diisi.")) }
            return
        }

        scope.launch {
            uiState.update { it.copy(isQuickCustomerSubmitting = true) }
            val command = CustomerCommand(
                name = cleanName,
                phone = phone.trim().takeIf(String::isNotBlank),
                address = address.trim().takeIf(String::isNotBlank),
                isContractor = false,
                creditLimit = BigDecimal.ZERO,
                paymentTermDays = 0
            )

            when (val result = customerRepository.createCustomer(command)) {
                is RepositoryResult.Success -> {
                    val created = result.data
                    val updatedCustomers = listOf(created) + uiState.value.customers.filter { it.id != created.id }
                    uiState.update {
                        val updatedRecipientPhone = created.phone?.takeIf { p -> p.isNotBlank() } ?: it.deliveryRecipientPhone
                        val updatedAddress = if (it.deliveryAddress.isBlank() && !created.address.isNullOrBlank()) {
                            created.address
                        } else {
                            it.deliveryAddress
                        }
                        it.copy(
                            customers = updatedCustomers,
                            selectedCustomer = created,
                            customerSearchQuery = created.name,
                            isQuickAddCustomerOpen = false,
                            isQuickCustomerSubmitting = false,
                            customerError = null,
                            deliveryRecipientPhone = updatedRecipientPhone,
                            deliveryAddress = updatedAddress,
                            quickFeedbackMessage = "Pelanggan \"${created.name}\" berhasil didaftarkan!"
                        ).recalculateCheckoutState(it.cartItems, it.transactionDiscount)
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
                            customerError = UiText.DynamicString(result.throwable.message ?: "Gagal mendaftarkan pelanggan.")
                        )
                    }
                }
            }
        }
    }

    private companion object {
        const val CUSTOMER_PAGE_LIMIT = 12
    }
}
