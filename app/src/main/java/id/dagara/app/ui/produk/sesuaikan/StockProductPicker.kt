package id.dagara.app.ui.produk.sesuaikan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.StockListItem
import id.dagara.app.data.model.StockListQuery
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.StockCatalogRepository
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukFieldStyle
import id.dagara.app.ui.produk.shared.ProdukFormField
import id.dagara.app.ui.produk.shared.formatProdukQtyUnit
import id.dagara.app.ui.settings.ProfileModalSheetOrDialog
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.barangmasuk.PickerRow
import id.dagara.app.ui.transaksi.barangmasuk.catchEnter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
internal data class StockPickerState(
    val isOpen: Boolean = false,
    val query: String = "",
    val items: List<StockListItem> = emptyList(),
    val total: Long = 0,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isFailed: Boolean = false,
    /** Kode hasil pindai yang tidak cocok persis dengan produk mana pun. */
    val unknownCode: String? = null,
)

/** Memilih produk aktif dengan stok outlet yang sedang dipakai; pencariannya dikerjakan server. */
internal class StockPickerViewModel(
    private val repository: StockCatalogRepository,
    private val onPicked: (StockListItem) -> Unit,
) : ViewModel() {

    private val _state = MutableStateFlow(StockPickerState())
    val state: StateFlow<StockPickerState> = _state.asStateFlow()
    private var job: Job? = null
    private var outletId: String? = null
    private var page = 1

    fun open(outletId: String?) {
        this.outletId = outletId
        _state.value = StockPickerState(isOpen = true)
        search()
    }

    fun close() {
        job?.cancel()
        _state.value = StockPickerState()
    }

    fun pick(item: StockListItem) {
        close()
        onPicked(item)
    }

    fun editQuery(text: String) {
        _state.update { it.copy(query = text.take(MAX_QUERY_LENGTH), unknownCode = null) }
        search(waitMillis = SEARCH_DELAY_MILLIS)
    }

    /** Enter dari papan ketik atau alat pemindai: kode yang sama persis langsung dipilih. */
    fun submit() {
        val code = _state.value.query.trim()
        search(code = code.takeIf(String::isNotEmpty))
    }

    fun retry() = search()

    fun loadMore() {
        val current = _state.value
        if (!current.hasMore || current.isLoading || current.isLoadingMore) return
        _state.update { it.copy(isLoadingMore = true, isFailed = false) }
        job = viewModelScope.launch { load(page + 1, code = null) }
    }

    private fun search(code: String? = null, waitMillis: Long = 0) {
        job?.cancel()
        _state.update { it.copy(isLoading = true, isLoadingMore = false, isFailed = false) }
        job = viewModelScope.launch {
            if (waitMillis > 0) delay(waitMillis)
            load(pageNumber = 1, code)
        }
    }

    private suspend fun load(pageNumber: Int, code: String?) {
        val query = StockListQuery(outletId = outletId, search = _state.value.query.trim())
        val result = repository.getPage(query, pageNumber, PAGE_SIZE)
        if (result !is RepositoryResult.Success) {
            _state.update { it.copy(isLoading = false, isLoadingMore = false, isFailed = true) }
            return
        }
        val found = result.data.items
        code?.let { found.singleOrNull { item -> item.sku.equals(it, ignoreCase = true) } }?.let { return pick(it) }
        page = pageNumber
        _state.update {
            it.copy(
                items = (if (pageNumber == 1) found else it.items + found).distinctBy(StockListItem::productId),
                total = result.data.total,
                hasMore = pageNumber * PAGE_SIZE < result.data.total,
                isLoading = false,
                isLoadingMore = false,
                unknownCode = code?.takeIf { found.isEmpty() },
            )
        }
    }

    private companion object {
        const val PAGE_SIZE = 50
        const val SEARCH_DELAY_MILLIS = 300L
        const val MAX_QUERY_LENGTH = 100
    }
}

internal data class StockPickerActions(
    val onOpen: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onQuery: (String) -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onPick: (StockListItem) -> Unit = {},
)

@Composable
internal fun StockPickerSheet(
    state: StockPickerState,
    selectedId: String?,
    actions: StockPickerActions,
    isTablet: Boolean,
    colors: DagaraColorTokens,
) = ProfileModalSheetOrDialog(
    isTablet = isTablet,
    dismissEnabled = true,
    colors = colors,
    onDismiss = actions.onClose,
    testTag = "sesuaikan-pilihan",
) {
    val searchFocus = remember { FocusRequester() }
    // Kolom cari langsung aktif supaya pindaian berikutnya masuk ke sini.
    LaunchedEffect(Unit) { runCatching { searchFocus.requestFocus() } }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Pilih produk",
            style = produkTextStyle(18.sp, 26.sp, FontWeight.Bold, colors.teks),
            modifier = Modifier.padding(bottom = 12.dp).semantics { heading() },
        )
        ProdukFormField(
            label = "Cari nama, SKU, atau pindai barcode",
            value = state.query,
            onValueChange = actions.onQuery,
            colors = colors,
            testTag = "sesuaikan-pilihan-cari",
            modifier = Modifier.padding(bottom = 8.dp),
            style = ProdukFieldStyle(placeholder = "Cari produk", keyboardType = KeyboardType.Text),
            inputModifier = Modifier.focusRequester(searchFocus).catchEnter(actions.onSubmit),
            onDone = actions.onSubmit,
        )
        PickerContent(state, selectedId, actions, colors)
    }
}

@Composable
private fun PickerContent(state: StockPickerState, selectedId: String?, actions: StockPickerActions, colors: DagaraColorTokens) {
    when {
        state.isLoading && state.items.isEmpty() -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) {
            CircularProgressIndicator(color = colors.teksKedua, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
        }
        state.isFailed && state.items.isEmpty() -> {
            PickerMessage("Daftar produk belum bisa dimuat. Periksa internet, lalu coba lagi.", colors)
            PrimarySheetButton("Coba lagi", enabled = true, colors, actions.onRetry, testTag = "sesuaikan-pilihan-coba-lagi")
        }
        state.items.isEmpty() -> PickerMessage(
            when {
                state.unknownCode != null -> "Kode ${state.unknownCode} tidak ditemukan di produk aktif. Cari namanya."
                state.query.isNotBlank() -> "Tidak ada produk yang cocok dengan \"${state.query.trim()}\"."
                else -> "Belum ada produk aktif."
            },
            colors,
        )
        else -> state.items.forEach { item ->
            PickerRow(
                title = item.name,
                note = listOf(item.sku, item.categoryName, "stok ${formatProdukQtyUnit(item.quantity, item.unitName)}")
                    .filter(String::isNotBlank).joinToString(" · "),
                trailing = "",
                isSelected = item.productId == selectedId,
                colors = colors,
                id = item.productId,
                tagPrefix = "sesuaikan-pilihan",
            ) { actions.onPick(item) }
        }
    }
    if (state.items.isEmpty()) return
    if (state.isFailed) PickerMessage("Lanjutannya gagal dimuat. Periksa internet, lalu coba lagi.", colors)
    if (state.hasMore) {
        TextButton(
            onClick = actions.onLoadMore,
            enabled = !state.isLoading && !state.isLoadingMore,
            modifier = Modifier.testTag("sesuaikan-pilihan-muat-lagi"),
        ) {
            Text(
                text = if (state.isLoadingMore) "Memuat…" else "Muat lagi (${state.items.size} dari ${state.total})",
                style = produkTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks),
            )
        }
    }
}

@Composable
private fun PickerMessage(text: String, colors: DagaraColorTokens) = Text(
    text = text,
    style = produkTextStyle(14.sp, 20.sp, color = colors.teksKedua),
    modifier = Modifier.padding(vertical = 12.dp).testTag("sesuaikan-pilihan-pesan"),
)
