package id.dagara.app.ui.syncreviews

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.OwnerSyncReviewItem
import id.dagara.app.data.repository.v1.OwnerSyncReviewRepository
import id.dagara.app.data.repository.v1.SyncReviewCashImpact
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OwnerSyncReviewCashierOption(
    val id: String,
    val name: String,
)

data class OwnerSyncReviewUiState(
    val reviews: List<OwnerSyncReviewItem> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val page: Int = 1,
    val totalPages: Int = 1,
    val total: Long = 0L,
    val selectedStatus: String = "PENDING",
    val selectedKind: String = "",
    val selectedCashierId: String = "",
    val availableCashiers: List<OwnerSyncReviewCashierOption> = emptyList(),
    val startDate: String = "",
    val endDate: String = "",
    val selectedReview: OwnerSyncReviewItem? = null,
    val isDetailLoading: Boolean = false,
    val isActionRunning: Boolean = false,
    val actionMessage: String? = null,
    val actionError: String? = null,
    val lastCashImpact: SyncReviewCashImpact? = null,
)

class OwnerSyncReviewViewModel(
    private val repository: OwnerSyncReviewRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OwnerSyncReviewUiState())
    val uiState: StateFlow<OwnerSyncReviewUiState> = _uiState.asStateFlow()

    init {
        loadReviews(page = 1)
    }

    fun refresh() = loadReviews(page = 1)

    fun loadReviews(page: Int = 1) {
        val current = _uiState.value
        val append = page > 1
        if (append && (current.isLoadingMore || page > current.totalPages)) return
        viewModelScope.launch {
            _uiState.update {
                if (append) {
                    it.copy(isLoadingMore = true, error = null)
                } else {
                    it.copy(isLoading = true, error = null)
                }
            }
            when (
                val res = repository.listReviews(
                    page = page,
                    limit = 20,
                    status = current.selectedStatus.takeIf(String::isNotBlank),
                    kind = current.selectedKind.takeIf(String::isNotBlank),
                    cashierId = current.selectedCashierId.takeIf(String::isNotBlank),
                    startDate = current.startDate.takeIf(String::isNotBlank),
                    endDate = current.endDate.takeIf(String::isNotBlank),
                )
            ) {
                is RepositoryResult.Success -> {
                    _uiState.update { state ->
                        val merged = if (append) {
                            (state.reviews + res.data.data).distinctBy { it.id }
                        } else {
                            res.data.data
                        }
                        val discoveredCashiers = (state.availableCashiers + merged.mapNotNull { item ->
                            val cid = item.cashierUserId.trim()
                            val cname = item.cashierName.trim()
                            if (cid.isNotEmpty() && cname.isNotEmpty()) {
                                OwnerSyncReviewCashierOption(id = cid, name = cname)
                            } else {
                                null
                            }
                        }).distinctBy { it.id }.sortedBy { it.name.lowercase() }
                        state.copy(
                            reviews = merged,
                            page = res.data.page,
                            totalPages = res.data.totalPages,
                            total = res.data.total,
                            availableCashiers = discoveredCashiers,
                            isLoading = false,
                            isLoadingMore = false,
                            error = null,
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            error = res.message,
                        )
                    }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            error = res.throwable.message ?: "Gagal memuat antrean tinjauan.",
                        )
                    }
                }
            }
        }
    }

    fun loadNextPage() {
        val current = _uiState.value
        if (!current.isLoading && !current.isLoadingMore && current.page < current.totalPages) {
            loadReviews(page = current.page + 1)
        }
    }

    fun selectStatus(status: String) {
        if (_uiState.value.selectedStatus == status) return
        _uiState.update { it.copy(selectedStatus = status) }
        loadReviews(page = 1)
    }

    fun selectKind(kind: String) {
        if (_uiState.value.selectedKind == kind) return
        _uiState.update { it.copy(selectedKind = kind) }
        loadReviews(page = 1)
    }

    fun selectCashier(cashierId: String) {
        if (_uiState.value.selectedCashierId == cashierId) return
        _uiState.update { it.copy(selectedCashierId = cashierId) }
        loadReviews(page = 1)
    }

    fun setDateRange(startDate: String, endDate: String) {
        _uiState.update { it.copy(startDate = startDate.trim(), endDate = endDate.trim()) }
        loadReviews(page = 1)
    }

    fun resetFilters() {
        _uiState.update {
            it.copy(
                selectedStatus = "PENDING",
                selectedKind = "",
                selectedCashierId = "",
                startDate = "",
                endDate = "",
            )
        }
        loadReviews(page = 1)
    }

    fun openReviewDetail(item: OwnerSyncReviewItem) {
        _uiState.update {
            it.copy(
                selectedReview = item,
                isDetailLoading = true,
                actionError = null,
                lastCashImpact = null,
            )
        }
        viewModelScope.launch {
            when (val res = repository.getReviewDetail(item.id)) {
                is RepositoryResult.Success -> {
                    _uiState.update { state ->
                        if (state.selectedReview?.id == item.id) {
                            state.copy(selectedReview = res.data, isDetailLoading = false)
                        } else {
                            state
                        }
                    }
                }
                else -> {
                    _uiState.update { state ->
                        if (state.selectedReview?.id == item.id) {
                            state.copy(isDetailLoading = false)
                        } else {
                            state
                        }
                    }
                }
            }
        }
    }

    fun closeDetail() {
        _uiState.update {
            it.copy(
                selectedReview = null,
                isDetailLoading = false,
                isActionRunning = false,
                actionError = null,
                lastCashImpact = null,
            )
        }
    }

    fun retrySelectedReview() {
        val review = _uiState.value.selectedReview ?: return
        executeReviewAction(
            successMessage = "Item tinjauan berhasil diproses ulang dan tersinkron.",
            block = { repository.retryReview(review.id) },
        )
    }

    fun acceptClientValues(note: String) {
        val review = _uiState.value.selectedReview ?: return
        val trimmed = note.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(actionError = "Catatan persetujuan wajib diisi.") }
            return
        }
        executeReviewAction(
            successMessage = "Nilai dari kasir diterima dan disinkronkan.",
            block = { repository.acceptClientValues(review.id, trimmed) },
        )
    }

    fun acceptAdjustedTime(note: String) {
        val review = _uiState.value.selectedReview ?: return
        val trimmed = note.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(actionError = "Catatan persetujuan wajib diisi.") }
            return
        }
        executeReviewAction(
            successMessage = "Waktu transaksi disesuaikan dan disinkronkan.",
            block = { repository.acceptAdjustedTime(review.id, trimmed) },
        )
    }

    fun dismissSelectedReview(reason: String) {
        val review = _uiState.value.selectedReview ?: return
        val trimmed = reason.trim()
        if (trimmed.length < 5) {
            _uiState.update {
                it.copy(actionError = "Alasan pengabaian minimal 5 karakter.")
            }
            return
        }
        executeReviewAction(
            successMessage = "Item tinjauan diabaikan.",
            block = { repository.dismissReview(review.id, trimmed) },
        )
    }

    fun clearMessages() {
        _uiState.update { it.copy(actionMessage = null, actionError = null, error = null) }
    }

    private fun executeReviewAction(
        successMessage: String,
        block: suspend () -> RepositoryResult<id.dagara.app.data.repository.v1.OwnerSyncReviewActionResult>,
    ) {
        if (_uiState.value.isActionRunning) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(isActionRunning = true, actionError = null, lastCashImpact = null)
            }
            when (val res = block()) {
                is RepositoryResult.Success -> {
                    val impact = res.data.cashImpact
                    val impactSummary = impact?.let { ci ->
                        if (ci.netCashImpact != 0L || ci.note.isNotBlank()) {
                            " ${ci.note.ifBlank { "Dampak kas bersih: Rp ${ci.netCashImpact}" }}"
                        } else {
                            ""
                        }
                    }.orEmpty()
                    _uiState.update { state ->
                        state.copy(
                            isActionRunning = false,
                            selectedReview = res.data.review.copy(
                                customerMadeAsContractor = res.data.review.status.equals("PENDING", ignoreCase = true) &&
                                    state.selectedReview?.customerMadeAsContractor == true,
                            ),
                            lastCashImpact = impact,
                            actionMessage = "$successMessage$impactSummary".trim(),
                        )
                    }
                    loadReviews(page = 1)
                }
                is RepositoryResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isActionRunning = false,
                            actionError = res.message,
                        )
                    }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(
                            isActionRunning = false,
                            actionError = res.throwable.message ?: "Gagal memproses aksi tinjauan.",
                        )
                    }
                }
            }
        }
    }

    companion object {
        fun factory(repository: OwnerSyncReviewRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return OwnerSyncReviewViewModel(repository) as T
                }
            }
    }
}
