package id.dagara.app.ui.kasir.shared

import id.dagara.app.data.remote.UserFacingErrorMapper
import androidx.compose.runtime.Immutable
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.RepositoryResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class PagedState<T>(
    val items: List<T> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    /** Sebab gagal; [items] yang sudah termuat tetap ada. */
    val error: String? = null,
    /** Data di HP dipakai karena tidak tersambung; kapan data itu disimpan. */
    val note: String? = null,
)

internal class LoadedPage<T>(val items: List<T>, val hasMore: Boolean, val note: String? = null)

/** Daftar dari server yang disambung per halaman. Hanya permintaan terakhir yang boleh mengisi daftar. */
internal class PagedLoader<T>(
    private val scope: CoroutineScope,
    private val keyOf: (T) -> Any,
    private val failedMessage: String,
    private val loadPage: suspend (page: Int) -> RepositoryResult<LoadedPage<T>>,
) {
    private val _state = MutableStateFlow(PagedState<T>())
    val state: StateFlow<PagedState<T>> = _state.asStateFlow()

    private var page = 0
    private var job: Job? = null

    /** Kata cari atau filter berubah: mulai dari halaman pertama. [delayMillis] menunggu ketikan selesai. */
    fun restart(delayMillis: Long = 0) {
        job?.cancel()
        _state.update { it.copy(isLoading = true, isLoadingMore = false, error = null) }
        job = scope.launch {
            delay(delayMillis)
            _state.value = PagedState()
            load(upTo = 1)
        }
    }

    /** Memuat ulang semua halaman yang sudah tampil, supaya posisi gulirnya tidak hilang. */
    fun refresh() {
        job?.cancel()
        _state.update { it.copy(isLoading = true, isLoadingMore = false, error = null) }
        job = scope.launch { load(upTo = page.coerceAtLeast(1)) }
    }

    fun loadMore() {
        val current = _state.value
        if (!current.hasMore || current.error != null || job?.isActive == true) return
        append()
    }

    /** Tombol "Coba lagi": halaman berikutnya bila yang gagal halaman berikutnya, selain itu dari awal. */
    fun retry() = if (page > 0 && _state.value.hasMore) append() else refresh()

    fun change(transform: (List<T>) -> List<T>) = _state.update { it.copy(items = transform(it.items)) }

    private fun append() {
        job?.cancel()
        _state.update { it.copy(isLoadingMore = true, error = null) }
        job = scope.launch {
            val next = page + 1
            when (val result = ask(next)) {
                is RepositoryResult.Success -> {
                    page = next
                    _state.update {
                        it.copy(
                            items = (it.items + result.data.items).distinctBy(keyOf),
                            isLoadingMore = false,
                            hasMore = result.data.hasMore,
                            note = result.data.note ?: it.note,
                        )
                    }
                }
                else -> _state.update { it.copy(isLoadingMore = false, error = result.failureText()) }
            }
        }
    }

    private suspend fun load(upTo: Int) {
        val loaded = mutableListOf<T>()
        var last: LoadedPage<T>
        var next = 1
        do {
            when (val result = ask(next)) {
                is RepositoryResult.Success -> last = result.data
                else -> {
                    _state.update { it.copy(isLoading = false, error = result.failureText()) }
                    return
                }
            }
            loaded += last.items
        } while (last.hasMore && next++ < upTo)
        page = next.coerceAtMost(upTo)
        _state.value = PagedState(loaded.distinctBy(keyOf), isLoading = false, hasMore = last.hasMore, note = last.note)
    }

    /** Repository bisa menelan pembatalan; jawaban untuk permintaan yang sudah diganti dibuang di sini. */
    private suspend fun ask(page: Int): RepositoryResult<LoadedPage<T>> = loadPage(page).also { currentCoroutineContext().ensureActive() }

    private fun RepositoryResult<*>.failureText(): String = when {
        ServerUnavailabilityClassifier.isServerUnavailable(this) -> NO_CONNECTION_MESSAGE
        this is RepositoryResult.Error -> message.ifBlank { failedMessage }
        else -> failedMessage
    }
}

internal val NO_CONNECTION_MESSAGE: String get() = UserFacingErrorMapper.unreachableMessage()
internal const val SEARCH_DELAY_MILLIS = 350L
