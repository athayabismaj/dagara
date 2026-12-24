package id.dagara.app.ui.produk.shared

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import id.dagara.app.data.repository.RepositoryResult

/** Halaman-halaman berurutan dari server. [requestedRows] = jumlah baris yang sudah diminta. */
internal data class PagedWindow<P>(val pages: List<P>, val requestedRows: Int)

private const val MAX_WINDOW_ATTEMPTS = 3

/**
 * Baris 1..[rows] dalam sesedikit mungkin permintaan. Bila total berubah di tengah, diulang supaya
 * halaman-halamannya berasal dari keadaan yang sama.
 */
internal suspend fun <P> fetchPagedWindow(
    rows: Int,
    maxPageSize: Int,
    totalOf: (P) -> Long,
    load: suspend (page: Int, limit: Int) -> RepositoryResult<P>,
): RepositoryResult<PagedWindow<P>> {
    val limit = rows.coerceAtMost(maxPageSize)
    val pages = (rows + limit - 1) / limit
    var latest: PagedWindow<P>? = null
    repeat(MAX_WINDOW_ATTEMPTS) {
        val collected = mutableListOf<P>()
        for (page in 1..pages) {
            val data = when (val result = load(page, limit)) {
                is RepositoryResult.Success -> result.data
                is RepositoryResult.Error -> return result
                is RepositoryResult.Exception -> return result
            }
            collected += data
            if (page.toLong() * limit >= totalOf(data)) break
        }
        val window = PagedWindow(collected, requestedRows = collected.size * limit)
        if (collected.map(totalOf).distinct().size == 1) return RepositoryResult.Success(window)
        latest = window
    }
    return RepositoryResult.Success(requireNotNull(latest))
}

/**
 * Perilaku daftar bertahap: kembali ke atas saat isinya diganti ([contentToken] naik karena filter atau
 * pencarian), dan meminta halaman berikutnya menjelang ujung daftar. Kembali dari layar lain tidak
 * mengubah posisi gulir.
 */
@Composable
internal fun PagedListEffects(
    listState: LazyListState,
    contentToken: Int,
    loadedCount: Int,
    canLoadMore: Boolean,
    isBusy: Boolean,
    onLoadNextPage: () -> Unit,
) {
    var shownToken by rememberSaveable { mutableIntStateOf(contentToken) }
    LaunchedEffect(contentToken) {
        if (shownToken != contentToken) {
            shownToken = contentToken
            listState.scrollToItem(0)
        }
    }
    val nearEnd by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            last >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearEnd, loadedCount, canLoadMore, isBusy) {
        if (nearEnd && canLoadMore && !isBusy) onLoadNextPage()
    }
}
