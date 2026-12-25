package id.dagara.app.ui.syncreviews

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.OwnerSyncReviewActionResult
import id.dagara.app.data.repository.v1.OwnerSyncReviewItem
import id.dagara.app.data.repository.v1.OwnerSyncReviewRepository
import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.limitChars
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val PAGE_SIZE = 20
private const val LIST_FAILED = "Data yang perlu ditinjau belum bisa dimuat. Periksa internet, lalu coba lagi."
private const val DETAIL_FAILED = "Isi terbaru belum bisa dimuat. Periksa internet, lalu coba lagi."

class OwnerSyncReviewViewModel(
    private val repository: OwnerSyncReviewRepository,
    private val stockChecker: SyncReviewStockChecker? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OwnerSyncReviewUiState())
    val uiState: StateFlow<OwnerSyncReviewUiState> = _uiState.asStateFlow()

    private var listJob: Job? = null
    private var detailJob: Job? = null
    private var stockJob: Job? = null
    private var productBeingAdjusted: String? = null

    init {
        loadReviews(page = 1)
    }

    fun refresh() = loadReviews(page = 1)

    fun loadNextPage() {
        val current = _uiState.value
        if (!current.isLoading && !current.isLoadingMore && current.page < current.totalPages) loadReviews(current.page + 1)
    }

    fun selectStatus(status: String) {
        if (_uiState.value.selectedStatus == status) return
        _uiState.update { it.copy(selectedStatus = status, reviews = emptyList()) }
        loadReviews(page = 1)
    }

    fun applyFilter(filter: OwnerSyncReviewFilter) {
        if (_uiState.value.filter == filter) return
        _uiState.update { it.copy(filter = filter, reviews = emptyList()) }
        loadReviews(page = 1)
    }

    fun clearMessage() = _uiState.update { it.copy(message = null) }

    private fun loadReviews(page: Int) {
        val append = page > 1
        val current = _uiState.value
        listJob?.cancel()
        _uiState.update { it.copy(isLoading = !append, isLoadingMore = append, error = null) }
        listJob = viewModelScope.launch {
            val result = repository.listReviews(
                page = page,
                limit = PAGE_SIZE,
                status = current.selectedStatus.takeIf(String::isNotBlank),
                kind = current.filter.kind.takeIf(String::isNotBlank),
                cashierId = current.filter.cashierId.takeIf(String::isNotBlank),
                startDate = current.filter.startDate.takeIf(String::isNotBlank),
                endDate = current.filter.endDate.takeIf(String::isNotBlank),
            )
            _uiState.update { state ->
                val done = state.copy(isLoading = false, isLoadingMore = false)
                when (result) {
                    is RepositoryResult.Success -> {
                        val merged = if (append) (state.reviews + result.data.data).distinctBy { it.id } else result.data.data
                        done.copy(
                            reviews = merged,
                            page = result.data.page,
                            totalPages = result.data.totalPages,
                            total = result.data.total,
                            availableCashiers = state.availableCashiers.withCashiersOf(merged),
                        )
                    }
                    is RepositoryResult.Error -> done.copy(error = if (result.httpStatus == null) LIST_FAILED else result.message)
                    is RepositoryResult.Exception -> done.copy(error = LIST_FAILED)
                }
            }
        }
    }

    // region satu tinjauan

    fun openReview(review: OwnerSyncReviewItem) {
        _uiState.update { it.copy(detail = SyncReviewDetailState(review)) }
        reloadDetail()
    }

    /** Selama jawaban ditunggu, lembar tidak bisa ditutup supaya hasilnya tidak hilang tanpa diketahui pemilik. */
    fun closeReview() {
        val detail = _uiState.value.detail ?: return
        if (detail.isSending) return
        detailJob?.cancel()
        stockJob?.cancel()
        _uiState.update { it.copy(detail = null) }
        if (detail.isUncertain || detail.issue?.kind == SyncReviewIssueKind.ALREADY_DECIDED) refresh()
    }

    fun reloadDetail() {
        val detail = _uiState.value.detail ?: return
        if (detail.isBusy) return
        val id = detail.review.id
        updateDetail(id) { it.copy(isLoading = true, loadError = null) }
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            when (val result = repository.getReviewDetail(id)) {
                is RepositoryResult.Success -> showLatest(result.data)
                is RepositoryResult.Error -> updateDetail(id) {
                    it.copy(isLoading = false, loadError = if (result.httpStatus == null) DETAIL_FAILED else result.message)
                }
                is RepositoryResult.Exception -> updateDetail(id) { it.copy(isLoading = false, loadError = DETAIL_FAILED) }
            }
        }
    }

    fun goToStep(step: SyncReviewStep) {
        val detail = _uiState.value.detail ?: return
        if (!detail.canEdit || (step == SyncReviewStep.ACCEPT && !detail.canAccept)) return
        updateDetail(detail.review.id) { it.copy(step = step) }
    }

    fun changeNote(note: String) = editDetail { it.copy(note = note.limitChars(ServerTextLimit.REVIEW_NOTE)) }

    fun changeReason(reason: String) = editDetail { it.copy(reason = reason.limitChars(ServerTextLimit.REVIEW_NOTE)) }

    fun chooseCustomer(customer: SyncReviewCustomerChoice) = editDetail { it.copy(customer = customer, issue = null) }

    fun startStockAdjustment(productId: String) {
        productBeingAdjusted = productId
    }

    /** Dipanggil setelah Sesuaikan stok benar-benar tersimpan, bukan saat hanya dibuka. */
    fun onStockAdjusted() {
        val id = _uiState.value.detail?.review?.id ?: return
        val product = productBeingAdjusted ?: return
        productBeingAdjusted = null
        updateDetail(id) {
            it.copy(
                adjustedProductIds = it.adjustedProductIds + product,
                issue = it.issue?.takeUnless { issue -> issue.kind == SyncReviewIssueKind.STOCK_SHORT },
            )
        }
        reloadDetail()
    }

    fun recheckStock() {
        _uiState.value.detail?.let { checkStock(it.review) }
    }

    fun accept() = decide(SyncReviewDetailState::canConfirmAccept) { detail ->
        repository.acceptReview(
            id = detail.review.id,
            note = detail.note.trim(),
            customerId = detail.customer?.id?.takeIf { detail.needsCustomer },
        )
    }

    fun dismiss() = decide(SyncReviewDetailState::canConfirmDismiss) { detail ->
        repository.dismissReview(detail.review.id, detail.reason.trim())
    }

    /** Penanda kirim dipasang sebelum coroutine berjalan, jadi ketukan kedua di frame yang sama pun ditolak. */
    private fun decide(
        isReady: (SyncReviewDetailState) -> Boolean,
        send: suspend (SyncReviewDetailState) -> RepositoryResult<OwnerSyncReviewActionResult>,
    ) {
        val detail = _uiState.value.detail ?: return
        if (!isReady(detail)) return
        val id = detail.review.id
        updateDetail(id) { it.copy(isSending = true, issue = null) }
        viewModelScope.launch {
            when (val result = send(detail)) {
                is RepositoryResult.Success -> {
                    updateDetail(id) {
                        it.copy(review = result.data.review, isSending = false, step = SyncReviewStep.DETAIL, result = result.data)
                    }
                    refresh()
                }
                is RepositoryResult.Error -> showIssue(id, syncReviewIssue(result, detail.review))
                is RepositoryResult.Exception -> showIssue(id, uncertainIssue)
            }
        }
    }

    private suspend fun showIssue(id: String, issue: SyncReviewIssue) {
        updateDetail(id) { detail ->
            val staysOnForm = issue.kind == SyncReviewIssueKind.UNCERTAIN || issue.kind == SyncReviewIssueKind.NEEDS_CUSTOMER ||
                issue.kind == SyncReviewIssueKind.INVALID_NOTE
            val needsCustomer = issue.kind == SyncReviewIssueKind.NEEDS_CUSTOMER
            detail.copy(
                isSending = false,
                issue = issue,
                step = if (staysOnForm) detail.step else SyncReviewStep.DETAIL,
                needsCustomer = detail.needsCustomer || needsCustomer,
                customer = detail.customer.takeUnless { needsCustomer },
                canAccept = detail.canAccept && issue.kind != SyncReviewIssueKind.NOT_ACCEPTABLE,
            )
        }
        when (issue.kind) {
            SyncReviewIssueKind.ALREADY_DECIDED -> {
                (repository.getReviewDetail(id) as? RepositoryResult.Success)?.let { showLatest(it.data) }
                refresh()
            }
            SyncReviewIssueKind.NOT_FOUND -> {
                _uiState.update { state ->
                    if (state.detail?.review?.id == id) state.copy(detail = null, message = issue.message) else state
                }
                refresh()
            }
            else -> Unit
        }
    }

    /**
     * Mencari tahu nasib keputusan yang jawabannya hilang. Yang masih menunggu boleh dikirim lagi: server mengunci tiap
     * tinjauan, jadi keputusan kedua ditolak dan data tidak tercatat dua kali.
     */
    fun checkDecision() {
        val detail = _uiState.value.detail ?: return
        if (!detail.isUncertain || detail.isBusy) return
        val id = detail.review.id
        updateDetail(id) { it.copy(isChecking = true) }
        viewModelScope.launch {
            val result = repository.getReviewDetail(id)
            updateDetail(id) { it.copy(isChecking = false) }
            when (result) {
                is RepositoryResult.Success -> {
                    updateDetail(id) {
                        val stillWaiting = result.data.isPending
                        it.copy(
                            issue = if (stillWaiting) SyncReviewIssue(SyncReviewIssueKind.TRY_AGAIN, NOT_RECORDED) else null,
                            step = if (stillWaiting) it.step else SyncReviewStep.DETAIL,
                        )
                    }
                    showLatest(result.data)
                    if (!result.data.isPending) refresh()
                }
                is RepositoryResult.Error -> if (result.httpStatus == 404) {
                    showIssue(id, syncReviewIssue(result, detail.review))
                } else {
                    updateDetail(id) { it.copy(issue = stillUncertainIssue(result.message.takeIf { result.httpStatus != null })) }
                }
                is RepositoryResult.Exception -> updateDetail(id) { it.copy(issue = stillUncertainIssue(null)) }
            }
        }
    }

    // endregion

    private fun showLatest(review: OwnerSyncReviewItem) {
        updateDetail(review.id) {
            it.copy(
                review = review,
                isLoading = false,
                loadError = null,
                step = if (review.isPending) it.step else SyncReviewStep.DETAIL,
            )
        }
        checkStock(review)
    }

    private fun checkStock(review: OwnerSyncReviewItem) {
        stockJob?.cancel()
        val checker = stockChecker
        if (checker == null || !review.isPending || review.summary.sale == null) {
            updateDetail(review.id) { it.copy(stockCheck = SyncReviewStockCheck.NotNeeded) }
            return
        }
        updateDetail(review.id) { it.copy(stockCheck = SyncReviewStockCheck.Loading) }
        stockJob = viewModelScope.launch {
            val check = checker.check(review)
            updateDetail(review.id) { it.copy(stockCheck = check) }
        }
    }

    private fun editDetail(change: (SyncReviewDetailState) -> SyncReviewDetailState) {
        val detail = _uiState.value.detail ?: return
        if (detail.canEdit) updateDetail(detail.review.id, change)
    }

    private fun updateDetail(id: String, change: (SyncReviewDetailState) -> SyncReviewDetailState) {
        _uiState.update { state ->
            val detail = state.detail?.takeIf { it.review.id == id } ?: return@update state
            state.copy(detail = change(detail))
        }
    }

    companion object {
        internal const val NOT_RECORDED = "Keputusanmu belum tercatat. Kamu bisa mengirimnya lagi."

        fun factory(
            repository: OwnerSyncReviewRepository,
            stockChecker: SyncReviewStockChecker? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                OwnerSyncReviewViewModel(repository, stockChecker) as T
        }
    }
}

private fun List<OwnerSyncReviewCashierOption>.withCashiersOf(reviews: List<OwnerSyncReviewItem>): List<OwnerSyncReviewCashierOption> =
    (this + reviews.map { OwnerSyncReviewCashierOption(it.cashierUserId.trim(), it.cashierName.trim()) })
        .filter { it.id.isNotEmpty() && it.name.isNotEmpty() }
        .distinctBy { it.id }
        .sortedBy { it.name.lowercase() }
