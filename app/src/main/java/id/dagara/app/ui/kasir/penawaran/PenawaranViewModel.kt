package id.dagara.app.ui.kasir.penawaran

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.data.model.QuotationPage
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.data.model.QuotationSummary
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.QuotationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.kasir.shared.LoadedPage
import id.dagara.app.ui.kasir.shared.NO_CONNECTION_MESSAGE
import id.dagara.app.ui.kasir.shared.PagedLoader
import id.dagara.app.ui.kasir.shared.SEARCH_DELAY_MILLIS
import id.dagara.app.ui.keuangan.shared.parseLocalDateTime
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Penawaran milik kasir ini: mencari, menyaring, membaca rincian, menandai terkirim, dan membatalkan. */
internal class PenawaranViewModel(
    private val repository: QuotationRepository,
    private val today: () -> LocalDate,
) : ViewModel() {
    private val own = MutableStateFlow(PenawaranUiState())
    private val loader = PagedLoader(viewModelScope, QuotationSummary::id, "Penawaran gagal dimuat. Coba lagi.", ::loadPage)
    val state: StateFlow<PenawaranUiState> = combine(own, loader.state) { page, list -> page.copy(list = list) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, own.value)

    private var detailJob: Job? = null

    /** Penawaran bisa berubah di halaman lain, misalnya setelah dibayar. */
    fun onResume() = loader.refresh()

    fun onQueryChanged(query: String) {
        own.update { it.copy(query = query) }
        loader.restart(SEARCH_DELAY_MILLIS)
    }

    fun applyFilter(filter: PenawaranFilter) {
        own.update { it.copy(filter = filter) }
        loader.restart()
    }

    fun loadMore() = loader.loadMore()

    fun retry() = loader.retry()

    private suspend fun loadPage(page: Int): RepositoryResult<LoadedPage<QuotationSummary>> {
        val sort = own.value.filter.sort
        if (sort == PenawaranSort.NEWEST) {
            return when (val result = ask(page, PAGE_SIZE)) {
                is RepositoryResult.Success -> RepositoryResult.Success(LoadedPage(result.data.data, page < result.data.totalPages))
                is RepositoryResult.Error -> result
                is RepositoryResult.Exception -> result
            }
        }
        // Server hanya mengurutkan dari yang terbaru, jadi urutan lain baru benar setelah semuanya termuat.
        val all = mutableListOf<QuotationSummary>()
        var next = 1
        do {
            val loaded = when (val result = ask(next, FULL_PAGE_SIZE)) {
                is RepositoryResult.Success -> result.data
                is RepositoryResult.Error -> return result
                is RepositoryResult.Exception -> return result
            }
            all += loaded.data
        } while (next++ < loaded.totalPages)
        return RepositoryResult.Success(LoadedPage(all.distinctBy { it.id }.sortedWith(sort.comparator()), hasMore = false))
    }

    private suspend fun ask(page: Int, limit: Int): RepositoryResult<QuotationPage> {
        val (query, filter) = own.value
        val (start, end) = filter.range(today())
        return repository.getQuotations(
            page = page,
            limit = limit,
            status = filter.status?.name,
            search = query.trim().ifEmpty { null },
            startDate = start?.toString(),
            endDate = end?.toString(),
        )
    }

    fun openDetail(id: String) {
        own.update { it.copy(detail = PenawaranDetail(id)) }
        loadDetail(id)
    }

    fun retryDetail() {
        own.value.detail?.let { openDetail(it.id) }
    }

    fun closeDetail() {
        detailJob?.cancel()
        own.update { it.copy(detail = null) }
    }

    private fun loadDetail(id: String) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            when (val result = repository.getQuotationById(id)) {
                is RepositoryResult.Success -> show(result.data)
                else -> if (result.codeOrNull() == NOT_FOUND) {
                    onGone()
                } else {
                    changeDetail(id) { it.copy(isLoading = false, error = result.failureText()) }
                }
            }
        }
    }

    private fun show(quotation: QuotationDetail) {
        changeDetail(quotation.id) { it.copy(quotation = quotation, isLoading = false, error = null, isChanging = false) }
        loader.change { rows ->
            rows.map { if (it.id == quotation.id) it.copy(status = quotation.status, isExpired = quotation.isExpired) else it }
        }
    }

    private fun onGone() {
        own.update { it.copy(detail = null, message = PenawaranMessage("Penawaran ini sudah tidak ada.", isError = true)) }
        loader.refresh()
    }

    /** Dibagikan ke pelanggan: draf yang masih berlaku menjadi Terkirim. */
    fun onShared() {
        val quotation = own.value.detail?.quotation ?: return
        if (quotation.effectiveStatus == PenawaranStatus.DRAFT) changeStatus(quotation, QuotationStatus.SENT)
    }

    fun askCancel(isAsking: Boolean) = own.update { it.copy(detail = it.detail?.copy(isConfirmingCancel = isAsking)) }

    fun cancel() {
        val quotation = own.value.detail?.quotation ?: return
        askCancel(false)
        changeStatus(quotation, QuotationStatus.CANCELLED)
    }

    private fun changeStatus(quotation: QuotationDetail, target: QuotationStatus) {
        if (own.value.detail?.isChanging != false) return
        changeDetail(quotation.id) { it.copy(isChanging = true, error = null) }
        viewModelScope.launch {
            val result = repository.updateQuotationStatus(quotation.id, target)
            when {
                result is RepositoryResult.Success -> {
                    show(result.data)
                    if (target == QuotationStatus.CANCELLED) say("Penawaran ${quotation.quotationNumber} dibatalkan.")
                }
                result.codeOrNull() == NOT_FOUND -> onGone()
                else -> {
                    changeDetail(quotation.id) { it.copy(isChanging = false) }
                    val isOutdated = result.codeOrNull() in CHANGED_CODES
                    say(
                        when {
                            isOutdated -> "Penawaran ini sudah berubah. Yang terbaru sudah dimuat."
                            target == QuotationStatus.SENT -> "Tanda Terkirim belum tersimpan. ${result.failureText()}"
                            else -> result.failureText()
                        },
                        isError = true,
                    )
                    // Jawaban yang hilang bisa berarti sudah tersimpan; server yang tahu keadaannya.
                    if (own.value.detail?.id == quotation.id) loadDetail(quotation.id)
                }
            }
        }
    }

    fun say(text: String, isError: Boolean = false) = own.update { it.copy(message = PenawaranMessage(text, isError)) }

    fun clearMessage() = own.update { it.copy(message = null) }

    private fun changeDetail(id: String, change: (PenawaranDetail) -> PenawaranDetail) = own.update { state ->
        state.copy(detail = state.detail?.let { if (it.id == id) change(it) else it })
    }

    private fun RepositoryResult<*>.codeOrNull(): String? = (this as? RepositoryResult.Error)?.code

    private fun RepositoryResult<*>.failureText(): String = when {
        ServerUnavailabilityClassifier.isServerUnavailable(this) -> NO_CONNECTION_MESSAGE
        this is RepositoryResult.Error -> message
        else -> "Penawaran gagal diproses. Coba lagi."
    }

    companion object {
        private const val PAGE_SIZE = 50
        private const val FULL_PAGE_SIZE = 100
        private const val NOT_FOUND = "QUOTATION_NOT_FOUND"
        private val CHANGED_CODES = setOf("QUOTATION_INVALID_STATUS_TRANSITION", "QUOTATION_EXPIRED")

        fun factory(repository: QuotationRepository, today: () -> LocalDate): ViewModelProvider.Factory =
            viewModelFactory { initializer { PenawaranViewModel(repository, today) } }
    }
}

private fun PenawaranSort.comparator(): Comparator<QuotationSummary> {
    val newest = compareByDescending<QuotationSummary> { parseLocalDateTime(it.createdAt) ?: LocalDateTime.MIN }
    return when (this) {
        PenawaranSort.NEWEST -> newest
        PenawaranSort.OLDEST -> newest.reversed()
        PenawaranSort.HIGHEST -> compareByDescending<QuotationSummary> { it.total }.then(newest)
    }
}
