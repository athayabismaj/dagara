package id.dagara.app.ui.cashdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CashReconciliationDetailViewModel(
    private val sessionId: String,
    private val repository: CashReconciliationRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(CashReconciliationDetailUiState(sessionId = sessionId))
    val uiState: StateFlow<CashReconciliationDetailUiState> = _uiState.asStateFlow()

    init {
        if (sessionId.isNotBlank()) loadDetail()
    }

    fun loadDetail(page: Int = 1) {
        if (sessionId.isBlank()) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    isLoadingMore = false,
                    errorMessage = null,
                    loadMoreError = null
                )
            }
            val session = loadSession() ?: return@launch
            val expenses = loadExpenses() ?: return@launch
            loadTransactions(session, expenses, page, append = false)
        }
    }

    fun loadNextPage() {
        val state = _uiState.value
        val session = state.session ?: return
        if (sessionId.isBlank() || state.isLoading || state.isLoadingMore || state.page >= state.totalPages) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true, loadMoreError = null) }
            loadTransactions(session, state.expenses, page = state.page + 1, append = true)
        }
    }

    fun retryLoadMore(page: Int) {
        val state = _uiState.value
        val session = state.session ?: return
        if (sessionId.isBlank() || state.isLoading || state.isLoadingMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true, loadMoreError = null) }
            loadTransactions(session, state.expenses, page = page.coerceAtLeast(2), append = true)
        }
    }

    private suspend fun loadSession() = when (val result = repository.getSessionById(sessionId)) {
        is RepositoryResult.Success -> result.data
        is RepositoryResult.Error -> fail(result.message)
        is RepositoryResult.Exception -> fail("Koneksi ke server gagal.")
    }

    private suspend fun loadExpenses() = when (val result = repository.getExpenses(sessionId)) {
        is RepositoryResult.Success -> result.data
        is RepositoryResult.Error -> fail(result.message)
        is RepositoryResult.Exception -> fail("Koneksi ke server gagal.")
    }

    private suspend fun loadTransactions(
        session: id.dagara.app.data.model.CashSession,
        expenses: List<id.dagara.app.data.model.CashExpense>,
        page: Int,
        append: Boolean
    ) {
        when (val result = repository.getTransactions(page, 10, sessionId)) {
            is RepositoryResult.Success -> _uiState.update { current ->
                val mergedTransactions = if (append) {
                    (current.transactions + result.data.data).distinctBy { it.id }
                } else {
                    result.data.data
                }
                current.copy(
                    session = session,
                    expenses = expenses,
                    transactions = mergedTransactions,
                    page = result.data.page.coerceAtLeast(1),
                    totalPages = result.data.totalPages.coerceAtLeast(1),
                    totalTransactions = maxOf(result.data.total, mergedTransactions.size.toLong()),
                    isLoading = false,
                    isLoadingMore = false,
                    errorMessage = null,
                    loadMoreError = null
                )
            }
            is RepositoryResult.Error -> {
                if (append) {
                    _uiState.update { it.copy(isLoadingMore = false, loadMoreError = result.message) }
                } else {
                    fail(result.message)
                }
            }
            is RepositoryResult.Exception -> {
                val err = "Koneksi ke server gagal."
                if (append) {
                    _uiState.update { it.copy(isLoadingMore = false, loadMoreError = err) }
                } else {
                    fail(err)
                }
            }
        }
    }

    private fun fail(message: String): Nothing? {
        _uiState.update { it.copy(isLoading = false, errorMessage = message) }
        return null
    }

    fun previousPage() {
        if (_uiState.value.page > 1) loadDetail(_uiState.value.page - 1)
    }

    fun nextPage() {
        if (_uiState.value.page < _uiState.value.totalPages) loadDetail(_uiState.value.page + 1)
    }

    fun openCloseDialog() {
        _uiState.update { it.copy(showCloseDialog = true, closeErrorMessage = null) }
    }

    fun dismissCloseDialog() {
        _uiState.update { it.copy(showCloseDialog = false, closeErrorMessage = null) }
    }

    fun clearCloseMessage() {
        _uiState.update { it.copy(closeSuccessMessage = null, closeErrorMessage = null) }
    }

    fun forceCloseSession(endingCashPhysical: BigDecimal, notes: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isClosingSession = true, closeErrorMessage = null) }
            when (val result = repository.forceCloseSession(sessionId, endingCashPhysical, notes)) {
                is RepositoryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            session = result.data,
                            isClosingSession = false,
                            showCloseDialog = false,
                            closeSuccessMessage = "Sesi kasir berhasil ditutup oleh supervisor."
                        )
                    }
                    loadDetail(_uiState.value.page)
                }
                is RepositoryResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isClosingSession = false,
                            closeErrorMessage = result.message
                        )
                    }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isClosingSession = false,
                            closeErrorMessage = "Koneksi ke server gagal."
                        )
                    }
                }
            }
        }
    }

    companion object {
        fun factory(sessionId: String, repository: CashReconciliationRepository): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CashReconciliationDetailViewModel(sessionId, repository) as T
                }
            }
        }
    }
}
