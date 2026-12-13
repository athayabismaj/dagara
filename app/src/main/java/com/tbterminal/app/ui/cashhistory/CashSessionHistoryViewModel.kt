package com.tbterminal.app.ui.cashhistory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.repository.RepositoryResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class CashSessionHistoryViewModel(
    private val repository: CashReconciliationRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(CashSessionHistoryUiState())
    val uiState: StateFlow<CashSessionHistoryUiState> = _uiState.asStateFlow()

    init {
        loadSessions()
    }

    fun loadSessions(page: Int = 1) {
        fetchSessions(page = page, append = false)
    }

    fun refresh() = fetchSessions(page = 1, append = false)

    fun loadNextPage() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || state.page >= state.totalPages) return
        fetchSessions(page = state.page + 1, append = true)
    }

    fun retryLoadMore(page: Int) {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore) return
        fetchSessions(page = page.coerceAtLeast(2), append = true)
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null, loadMoreError = null) }
    }

    private fun fetchSessions(page: Int, append: Boolean) {
        viewModelScope.launch {
            val safePage = page.coerceAtLeast(1)
            _uiState.update {
                if (append) {
                    it.copy(isLoadingMore = true, loadMoreError = null)
                } else {
                    it.copy(
                        isLoading = true,
                        isLoadingMore = false,
                        errorMessage = null,
                        loadMoreError = null,
                        page = safePage
                    )
                }
            }
            val state = _uiState.value
            val status = state.statusFilter.takeUnless { it == "Semua" }
            val startDate = state.startDate ?: state.selectedDate
            val endDate = state.endDate ?: state.selectedDate
            val query = state.searchQuery.trim().takeIf(String::isNotEmpty)
            when (
                val result = repository.getSessions(
                    page = safePage,
                    limit = state.pageSize,
                    status = status,
                    cashierId = state.cashierIdFilter,
                    terminalId = state.terminalIdFilter,
                    startDate = startDate,
                    endDate = endDate,
                    search = query,
                )
            ) {
                is RepositoryResult.Success -> _uiState.update { current ->
                    val mergedSessions = if (append) {
                        (current.sessions + result.data.data).distinctBy { it.id }
                    } else {
                        result.data.data
                    }
                    current.copy(
                        sessions = mergedSessions,
                        page = result.data.page.coerceAtLeast(1),
                        totalPages = result.data.totalPages.coerceAtLeast(1),
                        totalSessions = maxOf(result.data.total, mergedSessions.size.toLong()),
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = null,
                        loadMoreError = null
                    )
                }
                is RepositoryResult.Error -> _uiState.update {
                    if (append) {
                        it.copy(isLoadingMore = false, loadMoreError = result.message)
                    } else {
                        it.copy(isLoading = false, isLoadingMore = false, errorMessage = result.message)
                    }
                }
                is RepositoryResult.Exception -> _uiState.update {
                    val err = "Koneksi ke server gagal."
                    if (append) {
                        it.copy(isLoadingMore = false, loadMoreError = err)
                    } else {
                        it.copy(isLoading = false, isLoadingMore = false, errorMessage = err)
                    }
                }
            }
        }
    }

    fun setStatusFilter(status: String) {
        _uiState.update { it.copy(statusFilter = status, page = 1) }
        loadSessions()
    }

    fun setOwnerFilters(cashierId: String?, terminalId: String?) {
        _uiState.update {
            it.copy(
                cashierIdFilter = cashierId?.takeIf(String::isNotBlank),
                terminalIdFilter = terminalId?.takeIf(String::isNotBlank),
                page = 1,
            )
        }
        loadSessions()
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setDate(date: String?) {
        val resolvedDate = date ?: LocalDate.now().toString()
        _uiState.update {
            it.copy(
                selectedDate = resolvedDate,
                startDate = resolvedDate,
                endDate = resolvedDate,
                selectedPreset = if (date == null) "Hari ini" else null,
                page = 1
            )
        }
        loadSessions()
    }

    fun setDatePreset(preset: String) {
        val today = LocalDate.now()
        val startDate = when (preset) {
            "Minggu ini", "7 hari" -> today.with(DayOfWeek.MONDAY)
            "Bulan ini", "30 hari" -> today.withDayOfMonth(1)
            else -> today
        }
        val selectedPreset = when (preset) {
            "7 hari" -> "Minggu ini"
            "30 hari" -> "Bulan ini"
            else -> preset
        }
        setDateRange(startDate, today, selectedPreset)
    }

    fun previousDate() {
        val state = _uiState.value
        val (startDate, endDate) = currentDateRange()

        when (state.selectedPreset) {
            "Minggu ini", "7 hari" -> {
                val previousStart = startDate.minusWeeks(1).with(DayOfWeek.MONDAY)
                setDateRange(previousStart, previousStart.plusDays(6), "Minggu ini")
            }
            "Bulan ini", "30 hari" -> {
                val previousStart = startDate.minusMonths(1).withDayOfMonth(1)
                setDateRange(previousStart, previousStart.endOfMonth(), "Bulan ini")
            }
            else -> shiftRange(daysDirection = -1)
        }
    }

    fun nextDate() {
        val state = _uiState.value
        val (startDate, endDate) = currentDateRange()
        val today = LocalDate.now()
        if (endDate >= today) return

        when (state.selectedPreset) {
            "Minggu ini", "7 hari" -> {
                val nextStart = startDate.plusWeeks(1).with(DayOfWeek.MONDAY)
                if (nextStart > today) return
                setDateRange(nextStart, minOf(nextStart.plusDays(6), today), "Minggu ini")
            }
            "Bulan ini", "30 hari" -> {
                val nextStart = startDate.plusMonths(1).withDayOfMonth(1)
                if (nextStart > today) return
                setDateRange(nextStart, minOf(nextStart.endOfMonth(), today), "Bulan ini")
            }
            else -> shiftRange(daysDirection = 1)
        }
    }

    fun previousPage() {
        if (_uiState.value.page > 1) loadSessions(_uiState.value.page - 1)
    }

    fun nextPage() {
        if (_uiState.value.page < _uiState.value.totalPages) loadSessions(_uiState.value.page + 1)
    }

    fun setDateRange(startDate: LocalDate, endDate: LocalDate, preset: String?) {
        _uiState.update {
            it.copy(
                selectedDate = endDate.toString(),
                startDate = startDate.toString(),
                endDate = endDate.toString(),
                selectedPreset = preset,
                page = 1
            )
        }
        loadSessions()
    }

    fun setDateRange(startDateStr: String, endDateStr: String, preset: String?) {
        val start = runCatching { LocalDate.parse(startDateStr) }.getOrDefault(LocalDate.now())
        val end = runCatching { LocalDate.parse(endDateStr) }.getOrDefault(LocalDate.now())
        setDateRange(start, end, preset)
    }

    fun applyFilter(status: String, startDateStr: String?, endDateStr: String?, preset: String?) {
        val start = startDateStr?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val end = endDateStr?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val resolvedPreset = if (status == "Semua" && preset == "Semua") "Semua" else preset
        _uiState.update {
            it.copy(
                statusFilter = status,
                selectedDate = end?.toString() ?: it.selectedDate,
                startDate = start?.toString(),
                endDate = end?.toString(),
                selectedPreset = resolvedPreset,
                page = 1
            )
        }
        loadSessions()
    }

    fun resetAllFilters() {
        val today = LocalDate.now()
        _uiState.update {
            it.copy(
                statusFilter = "Semua",
                selectedDate = today.toString(),
                startDate = today.toString(),
                endDate = today.toString(),
                selectedPreset = "Hari ini",
                searchQuery = "",
                page = 1
            )
        }
        loadSessions()
    }

    private fun currentDateRange(): Pair<LocalDate, LocalDate> {
        val state = _uiState.value
        val endDate = (state.endDate ?: state.selectedDate)?.let(LocalDate::parse) ?: LocalDate.now()
        val startDate = (state.startDate ?: state.selectedDate)?.let(LocalDate::parse) ?: endDate
        return startDate to endDate
    }

    private fun shiftRange(daysDirection: Int) {
        val (startDate, endDate) = currentDateRange()
        val today = LocalDate.now()
        val rangeLength = ChronoUnit.DAYS.between(startDate, endDate).coerceAtLeast(0) + 1
        val shiftedStart = startDate.plusDays(rangeLength * daysDirection)
        val shiftedEnd = endDate.plusDays(rangeLength * daysDirection)
        if (daysDirection > 0 && shiftedEnd > today) {
            setDateRange(today.minusDays(rangeLength - 1), today, null)
        } else {
            setDateRange(shiftedStart, shiftedEnd, null)
        }
    }

    private fun LocalDate.endOfMonth(): LocalDate = withDayOfMonth(lengthOfMonth())

    companion object {
        fun factory(repository: CashReconciliationRepository): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CashSessionHistoryViewModel(repository) as T
                }
            }
        }
    }
}
