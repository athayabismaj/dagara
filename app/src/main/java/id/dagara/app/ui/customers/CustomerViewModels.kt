package id.dagara.app.ui.customers

import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.charCount
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.common.toWholeRupiahInputText

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.common.viewModelFactory
import java.math.BigDecimal
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CustomerListViewModel(
    private val customerRepository: CustomerRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(CustomerListUiState())
    val uiState: StateFlow<CustomerListUiState> = _uiState.asStateFlow()
    private var searchJob: Job? = null
    private var loadJob: Job? = null

    init {
        loadCustomers()
    }

    fun loadCustomers(page: Int = _uiState.value.page) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val search = _uiState.value.searchQuery.trim().takeIf(String::isNotBlank)
            val status = _uiState.value.statusFilter.apiValue
            _uiState.update { it.copy(isLoading = true, errorMessage = null, page = page) }

            when (
                val result = customerRepository.getCustomers(
                    page = page,
                    limit = CUSTOMER_PAGE_SIZE,
                    search = search,
                    status = status
                )
            ) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            customers = result.data.data,
                            page = result.data.page,
                            totalPages = result.data.totalPages.coerceAtLeast(1),
                            totalCustomers = result.data.total,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
                is RepositoryResult.Error -> setLoadError(result.message)
                is RepositoryResult.Exception -> setLoadError("Koneksi bermasalah. Pelanggan gagal dimuat.")
            }
        }
    }

    fun refresh() = loadCustomers(page = 1)

    fun onSearchChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(350)
            loadCustomers(page = 1)
        }
    }

    fun onCategoryFilterChanged(filter: CustomerCategoryFilter) {
        _uiState.update { it.copy(categoryFilter = filter) }
    }

    fun onStatusFilterChanged(status: CustomerStatusFilter) {
        if (_uiState.value.statusFilter == status) return
        _uiState.update { it.copy(statusFilter = status) }
        loadCustomers(page = 1)
    }

    fun onFilterApplied(category: CustomerCategoryFilter, status: CustomerStatusFilter) {
        val statusChanged = _uiState.value.statusFilter != status
        _uiState.update { it.copy(categoryFilter = category, statusFilter = status) }
        if (statusChanged) {
            loadCustomers(page = 1)
        }
    }

    fun previousPage() {
        val previous = (_uiState.value.page - 1).coerceAtLeast(1)
        if (previous != _uiState.value.page) loadCustomers(previous)
    }

    fun nextPage() {
        val next = (_uiState.value.page + 1).coerceAtMost(_uiState.value.totalPages)
        if (next != _uiState.value.page) loadCustomers(next)
    }

    fun deactivate(customer: Customer) {
        if (_uiState.value.isMutating) return
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, message = null, errorMessage = null) }
            when (val result = customerRepository.deactivateCustomer(customer.id)) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            message = "Pelanggan ${customer.name} berhasil dinonaktifkan."
                        )
                    }
                    loadCustomers()
                }
                is RepositoryResult.Error -> setActionError(result.message)
                is RepositoryResult.Exception -> setActionError("Pelanggan gagal dinonaktifkan karena koneksi bermasalah.")
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null, errorMessage = null) }
    }

    private fun setLoadError(message: String) {
        _uiState.update { it.copy(isLoading = false, errorMessage = message) }
    }

    private fun setActionError(message: String) {
        _uiState.update { it.copy(isMutating = false, errorMessage = message) }
    }

    companion object {
        fun factory(customerRepository: CustomerRepository): ViewModelProvider.Factory {
            return viewModelFactory { CustomerListViewModel(customerRepository) }
        }
    }
}

class CustomerFormViewModel(
    private val customerRepository: CustomerRepository,
    private val customerId: String?
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        CustomerFormUiState(isEditMode = customerId != null, isLoading = customerId != null)
    )
    val uiState: StateFlow<CustomerFormUiState> = _uiState.asStateFlow()

    init {
        if (customerId != null) loadCustomer(customerId)
    }

    fun onInputChanged(input: CustomerFormInput) {
        _uiState.update { it.copy(input = input, fieldErrors = emptyMap(), errorMessage = null) }
    }

    fun save() {
        val state = _uiState.value
        val fieldErrors = validateCustomerForm(state.input)
        if (fieldErrors.isNotEmpty()) {
            _uiState.update { it.copy(fieldErrors = fieldErrors, errorMessage = null) }
            return
        }
        val command = state.input.toCommandOrError { message ->
            _uiState.update { it.copy(errorMessage = message) }
        } ?: return

        if (state.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = if (customerId == null) {
                customerRepository.createCustomer(command)
            } else {
                customerRepository.updateCustomer(customerId, command)
            }

            when (result) {
                is RepositoryResult.Success -> {
                    _uiState.update { it.copy(isSaving = false, isSaved = true) }
                }
                is RepositoryResult.Error -> setSaveError(result.message)
                is RepositoryResult.Exception -> setSaveError("Koneksi bermasalah. Pelanggan gagal disimpan.")
            }
        }
    }

    fun resetSavedState() {
        _uiState.update { it.copy(isSaved = false) }
    }

    private fun loadCustomer(id: String) {
        viewModelScope.launch {
            when (val result = customerRepository.getCustomerById(id)) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            input = result.data.toFormInput(),
                            isLoading = false,
                            fieldErrors = emptyMap(),
                            errorMessage = null
                        )
                    }
                }
                is RepositoryResult.Error -> setLoadError(result.message)
                is RepositoryResult.Exception -> setLoadError("Koneksi bermasalah. Detail pelanggan gagal dimuat.")
            }
        }
    }

    private fun setLoadError(message: String) {
        _uiState.update { it.copy(isLoading = false, errorMessage = message) }
    }

    private fun setSaveError(message: String) {
        _uiState.update { it.copy(isSaving = false, errorMessage = message) }
    }

    companion object {
        fun factory(
            customerRepository: CustomerRepository,
            customerId: String?
        ): ViewModelProvider.Factory {
            return viewModelFactory { CustomerFormViewModel(customerRepository, customerId) }
        }
    }
}

class CustomerDetailViewModel(
    private val customerRepository: CustomerRepository,
    private val customerId: String
) : ViewModel() {
    private val _uiState = MutableStateFlow(CustomerDetailUiState())
    val uiState: StateFlow<CustomerDetailUiState> = _uiState.asStateFlow()

    init {
        loadDetail()
    }

    fun loadDetail() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = customerRepository.getCustomerById(customerId)) {
                is RepositoryResult.Success -> {
                    _uiState.update { it.copy(customer = result.data, isLoading = false) }
                }
                is RepositoryResult.Error -> setLoadError(result.message)
                is RepositoryResult.Exception -> setLoadError("Koneksi bermasalah. Detail pelanggan gagal dimuat.")
            }
        }
    }

    fun deactivate() = performDeactivate(stayOnDetail = false)

    fun undoActivate() = performDeactivate(stayOnDetail = true)

    fun activate() {
        if (_uiState.value.isMutating) return
        _uiState.update {
            it.copy(
                isMutating = true,
                isReactivated = false,
                actionErrorMessage = null,
                isNotFoundError = false
            )
        }
        viewModelScope.launch {
            when (val result = customerRepository.activateCustomer(customerId)) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            customer = result.data,
                            isMutating = false,
                            isReactivated = true,
                            actionErrorMessage = null,
                            isNotFoundError = false
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            actionErrorMessage = result.message,
                            isNotFoundError = result.code == "HTTP_404"
                        )
                    }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            actionErrorMessage = "Pelanggan gagal diaktifkan karena koneksi bermasalah.",
                            isNotFoundError = false
                        )
                    }
                }
            }
        }
    }

    private fun performDeactivate(stayOnDetail: Boolean) {
        if (_uiState.value.isMutating) return
        _uiState.update {
            it.copy(
                isMutating = true,
                isReactivated = false,
                actionErrorMessage = null,
                isNotFoundError = false
            )
        }
        viewModelScope.launch {
            when (val result = customerRepository.deactivateCustomer(customerId)) {
                is RepositoryResult.Success -> {
                    _uiState.update { current ->
                        current.copy(
                            customer = current.customer?.copy(isActive = false),
                            isMutating = false,
                            isDeactivated = !stayOnDetail,
                            actionErrorMessage = null,
                            isNotFoundError = false
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            actionErrorMessage = result.message,
                            isNotFoundError = result.code == "HTTP_404"
                        )
                    }
                }
                is RepositoryResult.Exception -> {
                    val msg = if (stayOnDetail) {
                        "Pelanggan gagal dinonaktifkan kembali karena koneksi bermasalah."
                    } else {
                        "Pelanggan gagal dinonaktifkan karena koneksi bermasalah."
                    }
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            actionErrorMessage = msg,
                            isNotFoundError = false
                        )
                    }
                }
            }
        }
    }

    fun clearActionError() {
        _uiState.update { it.copy(actionErrorMessage = null, isNotFoundError = false) }
    }

    fun resetDeactivatedState() {
        _uiState.update { it.copy(isDeactivated = false) }
    }

    fun resetReactivatedState() {
        _uiState.update { it.copy(isReactivated = false) }
    }

    private fun setLoadError(message: String) {
        _uiState.update { it.copy(isLoading = false, errorMessage = message) }
    }

    companion object {
        fun factory(
            customerRepository: CustomerRepository,
            customerId: String
        ): ViewModelProvider.Factory {
            return viewModelFactory { CustomerDetailViewModel(customerRepository, customerId) }
        }
    }
}

private fun Customer.toFormInput(): CustomerFormInput {
    return CustomerFormInput(
        name = name,
        phone = phone.orEmpty(),
        address = address.orEmpty(),
        isContractor = isContractor,
        creditLimit = creditLimit.toWholeRupiahInputText(),
        paymentTermDays = paymentTermDays.toString()
    )
}

private fun CustomerFormInput.toCommandOrError(onError: (String) -> Unit): CustomerCommand? {
    val cleanName = name.trim()
    if (cleanName.isBlank()) {
        onError("Nama pelanggan wajib diisi.")
        return null
    }

    val limit = parseWholeRupiahInput(creditLimit)
    if (limit == null || limit < BigDecimal.ZERO) {
        onError("Limit kredit wajib berupa rupiah bulat nol atau lebih.")
        return null
    }

    val term = paymentTermDays.filter(Char::isDigit).toIntOrNull()
    if (term == null || term < 0) {
        onError("Termin bayar wajib berupa angka nol atau lebih.")
        return null
    }

    return CustomerCommand(
        name = cleanName,
        phone = phone.trim().takeIf(String::isNotBlank),
        address = address.trim().takeIf(String::isNotBlank),
        isContractor = isContractor,
        creditLimit = limit,
        paymentTermDays = term
    )
}

internal fun validateCustomerForm(input: CustomerFormInput): Map<String, String> = buildMap {
    val name = input.name.trim()
    when {
        name.isBlank() -> put(CUSTOMER_FIELD_NAME, "Nama pelanggan wajib diisi.")
        name.charCount() > ServerTextLimit.CUSTOMER_NAME -> put(CUSTOMER_FIELD_NAME, "Nama maksimal 120 karakter.")
    }

    val phone = input.phone.trim()
    when {
        phone.length > 24 -> put(CUSTOMER_FIELD_PHONE, "Nomor HP maksimal 24 karakter.")
        phone.isNotEmpty() && phone.any { !it.isDigit() && it !in setOf('+', '-', ' ', '(', ')') } ->
            put(CUSTOMER_FIELD_PHONE, "Nomor HP hanya boleh berisi angka dan tanda telepon.")
        phone.filter(Char::isDigit).let { it.isNotEmpty() && it.length < 8 } ->
            put(CUSTOMER_FIELD_PHONE, "Nomor HP minimal 8 digit.")
    }

    if (input.address.trim().charCount() > ServerTextLimit.CUSTOMER_ADDRESS) {
        put(CUSTOMER_FIELD_ADDRESS, "Alamat maksimal 500 karakter.")
    }

    val creditLimit = parseWholeRupiahInput(input.creditLimit)
    if (creditLimit == null || creditLimit < BigDecimal.ZERO) {
        put(CUSTOMER_FIELD_CREDIT_LIMIT, "Limit kredit wajib berupa rupiah bulat tanpa desimal.")
    }

    val paymentTerm = input.paymentTermDays.toIntOrNull()
    when {
        paymentTerm == null -> put(CUSTOMER_FIELD_PAYMENT_TERM, "Termin bayar wajib berupa angka.")
        paymentTerm !in 0..3650 -> put(CUSTOMER_FIELD_PAYMENT_TERM, "Termin bayar harus antara 0 dan 3650 hari.")
    }
}

internal const val CUSTOMER_FIELD_NAME = "name"
internal const val CUSTOMER_FIELD_PHONE = "phone"
internal const val CUSTOMER_FIELD_ADDRESS = "address"
internal const val CUSTOMER_FIELD_CREDIT_LIMIT = "creditLimit"
internal const val CUSTOMER_FIELD_PAYMENT_TERM = "paymentTermDays"


