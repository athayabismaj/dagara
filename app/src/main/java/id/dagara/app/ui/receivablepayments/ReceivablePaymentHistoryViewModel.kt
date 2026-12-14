package id.dagara.app.ui.receivablepayments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.model.ReverseReceivablePaymentCommand
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.common.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

class ReceivablePaymentHistoryViewModel(
    private val receivableRepository: ReceivableRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(ReceivablePaymentHistoryUiState())
    val uiState: StateFlow<ReceivablePaymentHistoryUiState> = _uiState.asStateFlow()

    init {
        loadPayments()
    }

    fun loadPayments(page: Int = _uiState.value.page) {
        fetchPayments(page = page, append = false)
    }

    fun refresh() = fetchPayments(page = 1, append = false)

    fun loadNextPage() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || state.page >= state.totalPages) return
        fetchPayments(page = state.page + 1, append = true)
    }

    fun retryLoadMore(page: Int) {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore) return
        fetchPayments(page = page.coerceAtLeast(2), append = true)
    }

    private fun fetchPayments(page: Int, append: Boolean) {
        viewModelScope.launch {
            val safePage = page.coerceAtLeast(1)
            _uiState.update {
                if (append) {
                    it.copy(isLoadingMore = true, loadMoreError = null)
                } else {
                    it.copy(
                        page = safePage,
                        isLoading = true,
                        isLoadingMore = false,
                        errorMessage = null,
                        loadMoreError = null
                    )
                }
            }
            val current = _uiState.value
            when (
                val result = receivableRepository.getReceivablePayments(
                    page = safePage,
                    limit = current.pageSize,
                    receivableId = current.receivableIdFilter.trim().takeIf(String::isNotBlank),
                    method = current.methodFilter.apiValue(),
                    customerSearch = current.searchQuery.trim().takeIf(String::isNotBlank),
                    receiverSearch = current.receiverSearch.trim().takeIf(String::isNotBlank),
                    status = current.statusFilter.apiValue,
                    dateFrom = current.dateFrom.takeIf(String::isNotBlank),
                    dateTo = current.dateTo.takeIf(String::isNotBlank)
                )
            ) {
                is RepositoryResult.Success -> {
                    _uiState.update { state ->
                        val merged = if (append) {
                            (state.payments + result.data.data).distinctBy { it.id }
                        } else {
                            result.data.data
                        }
                        state.copy(
                            payments = merged,
                            page = result.data.page.coerceAtLeast(1),
                            totalPages = result.data.totalPages.coerceAtLeast(1),
                            totalPayments = maxOf(result.data.total, merged.size.toLong()),
                            isLoading = false,
                            isLoadingMore = false,
                            errorMessage = null,
                            loadMoreError = null
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    if (append) {
                        _uiState.update { it.copy(isLoadingMore = false, loadMoreError = result.message) }
                    } else {
                        setError(result.message)
                    }
                }
                is RepositoryResult.Exception -> {
                    val err = "Riwayat pembayaran gagal dimuat karena koneksi bermasalah."
                    if (append) {
                        _uiState.update { it.copy(isLoadingMore = false, loadMoreError = err) }
                    } else {
                        setError(err)
                    }
                }
            }
        }
    }

    fun showDetail(payment: ReceivablePaymentHistory) {
        viewModelScope.launch {
            when (val result = receivableRepository.getReceivablePaymentReceipt(payment.id)) {
                is RepositoryResult.Success -> _uiState.update { it.copy(selectedPayment = result.data, errorMessage = null) }
                else -> _uiState.update { it.copy(selectedPayment = payment) }
            }
        }
    }

    fun dismissDetail() {
        _uiState.update { it.copy(selectedPayment = null) }
    }

    fun onSearchChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun onMethodFilterChanged(filter: ReceivablePaymentMethodFilter) {
        _uiState.update { it.copy(methodFilter = filter) }
    }

    fun onReceiverSearchChanged(value: String) = _uiState.update { it.copy(receiverSearch = value.take(100)) }
    fun onReceivableIdChanged(value: String) = _uiState.update { it.copy(receivableIdFilter = value.take(36)) }
    fun onDateFromChanged(value: String) = _uiState.update { it.copy(dateFrom = value.take(10)) }
    fun onDateToChanged(value: String) = _uiState.update { it.copy(dateTo = value.take(10)) }
    fun onStatusFilterChanged(value: ReceivablePaymentStatusFilter) = _uiState.update { it.copy(statusFilter = value) }

    fun applyFilters() {
        val state = _uiState.value
        val from = state.dateFrom.takeIf(String::isNotBlank)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val to = state.dateTo.takeIf(String::isNotBlank)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (state.dateFrom.isNotBlank() && from == null || state.dateTo.isNotBlank() && to == null) {
            return setError("Format tanggal filter harus yyyy-MM-dd.")
        }
        if (from != null && to != null && from > to) return setError("Tanggal awal tidak boleh setelah tanggal akhir.")
        loadPayments(1)
    }

    fun applyOwnerFilter(
        methodFilter: ReceivablePaymentMethodFilter,
        statusFilter: ReceivablePaymentStatusFilter,
        selectedPreset: String?,
        dateFrom: String?,
        dateTo: String?
    ) {
        _uiState.update {
            it.copy(
                methodFilter = methodFilter,
                statusFilter = statusFilter,
                selectedPreset = selectedPreset,
                dateFrom = dateFrom.orEmpty(),
                dateTo = dateTo.orEmpty(),
                receiverSearch = "",
                receivableIdFilter = ""
            )
        }
        applyFilters()
    }

    fun openReversal(payment: ReceivablePaymentHistory) {
        _uiState.update {
            it.copy(
                paymentToReverse = payment,
                reversalReason = "",
                reversalIdempotencyKey = "receivable-reversal-${UUID.randomUUID()}",
                errorMessage = null
            )
        }
    }

    fun onReversalReasonChanged(value: String) = _uiState.update { it.copy(reversalReason = value.take(1000)) }

    fun dismissReversal() = _uiState.update { it.copy(paymentToReverse = null, isReversing = false) }

    fun dismissReversalReceipt() = _uiState.update { it.copy(lastReversalReceipt = null) }

    fun submitReversal() {
        val state = _uiState.value
        val payment = state.paymentToReverse ?: return
        val reason = state.reversalReason.trim()
        if (reason.length < 5) return setError("Alasan reversal minimal 5 karakter.")
        if (state.isReversing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isReversing = true, errorMessage = null) }
            when (val result = receivableRepository.reverseReceivablePayment(
                ReverseReceivablePaymentCommand(
                    paymentId = payment.id,
                    reason = reason,
                    idempotencyKey = state.reversalIdempotencyKey
                )
            )) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            paymentToReverse = null,
                            selectedPayment = null,
                            isReversing = false,
                            lastReversalReceipt = result.data,
                            message = "Reversal ${result.data.paymentNumber} berhasil dicatat."
                        )
                    }
                    loadPayments(1)
                }
                is RepositoryResult.Error -> _uiState.update { it.copy(isReversing = false, errorMessage = result.message) }
                is RepositoryResult.Exception -> _uiState.update { it.copy(isReversing = false, errorMessage = "Reversal gagal karena koneksi bermasalah.") }
            }
        }
    }

    fun previousPage() {
        val state = _uiState.value
        if (state.page > 1 && !state.isLoading) loadPayments(state.page - 1)
    }

    fun nextPage() {
        val state = _uiState.value
        if (state.page < state.totalPages && !state.isLoading) loadPayments(state.page + 1)
    }

    fun clearFeedback() {
        _uiState.update { it.copy(message = null, errorMessage = null) }
    }

    private fun setError(message: String) {
        _uiState.update { it.copy(isLoading = false, isLoadingMore = false, errorMessage = message) }
    }

    companion object {
        fun factory(receivableRepository: ReceivableRepository): ViewModelProvider.Factory {
            return viewModelFactory { ReceivablePaymentHistoryViewModel(receivableRepository) }
        }
    }
}
