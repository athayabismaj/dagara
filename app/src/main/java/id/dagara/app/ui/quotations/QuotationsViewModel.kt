package id.dagara.app.ui.quotations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.data.model.QuotationSummary
import id.dagara.app.data.repository.QuotationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.common.viewModelFactory
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val QuotationWibZone = ZoneId.of("Asia/Jakarta")

data class QuotationsUiState(
    val quotations: List<QuotationSummary> = emptyList(),
    val selectedStatus: String = ALL_QUOTATION_STATUSES,
    val selectedPeriodPreset: String = "Semua",
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val searchQuery: String = "",
    val page: Int = 1,
    val totalPages: Int = 1,
    val total: Long = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isDetailLoading: Boolean = false,
    val isMutating: Boolean = false,
    val selectedDetail: QuotationDetail? = null,
    val errorMessage: String? = null,
    val loadMoreError: String? = null,
    val actionMessage: String? = null,
)

const val ALL_QUOTATION_STATUSES = "SEMUA"

class QuotationsViewModel(
    private val quotationRepository: QuotationRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(QuotationsUiState(isLoading = true))
    val uiState: StateFlow<QuotationsUiState> = _uiState.asStateFlow()
    private var searchJob: Job? = null

    init {
        loadQuotations(page = 1)
    }

    fun loadQuotations(page: Int = _uiState.value.page) {
        fetchQuotations(page = page.coerceAtLeast(1), append = false)
    }

    fun refresh() {
        fetchQuotations(page = 1, append = false)
    }

    fun loadNextPage() {
        val s = _uiState.value
        if (s.isLoading || s.isLoadingMore || s.page >= s.totalPages) return
        fetchQuotations(page = s.page + 1, append = true)
    }

    fun retryLoadMore(page: Int) {
        val s = _uiState.value
        if (s.isLoading || s.isLoadingMore) return
        fetchQuotations(page = page.coerceAtLeast(2), append = true)
    }

    private fun fetchQuotations(page: Int, append: Boolean) {
        viewModelScope.launch {
            val state = _uiState.value
            val statusParam = state.selectedStatus
                .takeIf { it != ALL_QUOTATION_STATUSES }
            val searchParam = state.searchQuery.trim().takeIf { it.isNotBlank() }
            val startParam = state.startDate?.toString()
            val endParam = state.endDate?.toString()
            _uiState.update {
                if (append) {
                    it.copy(isLoadingMore = true, loadMoreError = null)
                } else {
                    it.copy(
                        isLoading = true,
                        isLoadingMore = false,
                        errorMessage = null,
                        loadMoreError = null,
                        page = page
                    )
                }
            }

            when (
                val result = quotationRepository.getQuotations(
                    page = page,
                    limit = 20,
                    status = statusParam,
                    search = searchParam,
                    startDate = startParam,
                    endDate = endParam,
                )
            ) {
                is RepositoryResult.Success -> {
                    val rawData = result.data.data
                    val filteredData = if (state.startDate != null || state.endDate != null) {
                        rawData.filter { q ->
                            val date = parseQuotationLocalDate(q.createdAt)
                            if (date == null) true
                            else {
                                val afterStart = state.startDate == null || !date.isBefore(state.startDate)
                                val beforeEnd = state.endDate == null || !date.isAfter(state.endDate)
                                afterStart && beforeEnd
                            }
                        }
                    } else {
                        rawData
                    }
                    val isClientFiltered = (state.startDate != null || state.endDate != null) && filteredData.size < rawData.size

                    _uiState.update { current ->
                        val merged = if (append) {
                            (current.quotations + filteredData).distinctBy { it.id }
                        } else {
                            filteredData
                        }
                        val finalTotal = if (isClientFiltered && !append) {
                            merged.size.toLong()
                        } else {
                            maxOf(result.data.total, merged.size.toLong())
                        }
                        current.copy(
                            quotations = merged,
                            page = result.data.page.coerceAtLeast(1),
                            totalPages = result.data.totalPages.coerceAtLeast(1),
                            total = if (merged.isEmpty()) 0L else finalTotal,
                            isLoading = false,
                            isLoadingMore = false,
                            errorMessage = null,
                            loadMoreError = null,
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update {
                        if (append) {
                            it.copy(isLoadingMore = false, loadMoreError = result.message)
                        } else {
                            it.copy(isLoading = false, isLoadingMore = false, errorMessage = result.message)
                        }
                    }
                }
                is RepositoryResult.Exception -> {
                    val message = "Koneksi bermasalah. Penawaran gagal dimuat."
                    _uiState.update {
                        if (append) {
                            it.copy(isLoadingMore = false, loadMoreError = message)
                        } else {
                            it.copy(isLoading = false, isLoadingMore = false, errorMessage = message)
                        }
                    }
                }
            }
        }
    }

    fun applyFilters(
        status: String,
        preset: String,
        start: LocalDate?,
        end: LocalDate?,
    ) {
        _uiState.update {
            it.copy(
                selectedStatus = status,
                selectedPeriodPreset = preset,
                startDate = start,
                endDate = end,
            )
        }
        loadQuotations(page = 1)
    }

    fun onStatusSelected(status: String) {
        _uiState.update { it.copy(selectedStatus = status) }
        loadQuotations(page = 1)
    }

    fun clearStatusFilter() {
        _uiState.update { it.copy(selectedStatus = ALL_QUOTATION_STATUSES) }
        loadQuotations(page = 1)
    }

    fun clearDateFilter() {
        _uiState.update {
            it.copy(
                selectedPeriodPreset = "Semua",
                startDate = null,
                endDate = null,
            )
        }
        loadQuotations(page = 1)
    }

    fun resetFilters() {
        _uiState.update {
            it.copy(
                selectedStatus = ALL_QUOTATION_STATUSES,
                selectedPeriodPreset = "Semua",
                startDate = null,
                endDate = null,
            )
        }
        loadQuotations(page = 1)
    }

    fun onSearchChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(350)
            loadQuotations(page = 1)
        }
    }

    fun openDetail(id: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isDetailLoading = true) }
            when (val result = quotationRepository.getQuotationById(id)) {
                is RepositoryResult.Success -> {
                    _uiState.update { it.copy(isDetailLoading = false, selectedDetail = result.data) }
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isDetailLoading = false, actionMessage = result.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update { it.copy(isDetailLoading = false, actionMessage = "Gagal memuat detail penawaran.") }
                }
            }
        }
    }

    fun dismissDetail() {
        _uiState.update { it.copy(selectedDetail = null) }
    }

    fun updateStatus(id: String, status: QuotationStatus) {
        if (_uiState.value.isMutating) return
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true) }
            when (val result = quotationRepository.updateQuotationStatus(id, status)) {
                is RepositoryResult.Success -> {
                    val updated = result.data
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            selectedDetail = if (it.selectedDetail?.id == id) updated else it.selectedDetail,
                            actionMessage = "Penawaran ${updated.quotationNumber} ditandai ${updated.status.displayLabel}.",
                        )
                    }
                    loadQuotations(_uiState.value.page)
                }
                is RepositoryResult.Error -> {
                    _uiState.update { it.copy(isMutating = false, actionMessage = result.message) }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update { it.copy(isMutating = false, actionMessage = "Gagal memperbarui status penawaran.") }
                }
            }
        }
    }

    fun nextPage() {
        val s = _uiState.value
        if (s.page < s.totalPages) loadQuotations(s.page + 1)
    }

    fun previousPage() {
        val s = _uiState.value
        if (s.page > 1) loadQuotations(s.page - 1)
    }

    fun clearActionMessage() {
        _uiState.update { it.copy(actionMessage = null, errorMessage = null, loadMoreError = null) }
    }

    private fun parseQuotationLocalDate(raw: String): LocalDate? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return runCatching { OffsetDateTime.parse(trimmed).atZoneSameInstant(QuotationWibZone).toLocalDate() }.getOrNull()
            ?: runCatching { Instant.parse(trimmed).atZone(QuotationWibZone).toLocalDate() }.getOrNull()
            ?: runCatching { LocalDate.parse(trimmed.take(10)) }.getOrNull()
    }

    companion object {
        fun factory(quotationRepository: QuotationRepository): ViewModelProvider.Factory = viewModelFactory {
            QuotationsViewModel(quotationRepository = quotationRepository)
        }
    }
}
