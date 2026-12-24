package id.dagara.app.ui.produk.label

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.printer.label.LabelQueueItem
import id.dagara.app.ui.common.viewModelFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class LabelStep { CHOOSE, ARRANGE }

internal data class LabelMassalState(
    val step: LabelStep = LabelStep.CHOOSE,
    val isLoading: Boolean = true,
    /** Kemajuan memuat; [total] kosong sebelum halaman pertama datang. */
    val loaded: Int = 0,
    val total: Long? = null,
    val error: String? = null,
    val products: List<LabelProduct> = emptyList(),
    val store: LabelStore? = null,
    val loadedAtMillis: Long = 0,
    val query: String = "",
    val selectedIds: Set<String> = emptySet(),
    val withPrice: Boolean = true,
    val copies: Int = 1,
    /** Jumlah khusus per produk; produk lain memakai [copies]. */
    val specialCopies: Map<String, Int> = emptyMap(),
    val previewId: String? = null,
) {
    val isSearching: Boolean get() = query.isNotBlank()
    val found: List<LabelProduct> = products.matching(query)
    val selected: List<LabelProduct> = products.filter { it.id in selectedIds }
    val isAllFoundSelected: Boolean get() = found.isNotEmpty() && found.all { it.id in selectedIds }
    val previewProduct: LabelProduct? get() = selected.find { it.id == previewId } ?: selected.firstOrNull()
    val totalLabels: Int get() = selected.sumOf { copiesOf(it.id) }
    val canPrint: Boolean get() = store != null && selected.isNotEmpty() && selected.all { copiesOf(it.id) in 1..MAX_COPIES }

    fun copiesOf(productId: String): Int = specialCopies[productId] ?: copies

    fun previewItem(): LabelQueueItem? = store?.let { store -> previewProduct?.toQueueItem(store, withPrice, copiesOf(previewProduct!!.id)) }

    companion object {
        const val MAX_COPIES = 99
    }
}

/** Semua kata harus ada di nama, SKU, atau kategori. */
private fun List<LabelProduct>.matching(query: String): List<LabelProduct> {
    val words = query.trim().split(Regex("\\s+")).filter(String::isNotEmpty)
    if (words.isEmpty()) return this
    return filter { product ->
        words.all { word -> listOf(product.name, product.sku, product.categoryName).any { it.contains(word, ignoreCase = true) } }
    }
}

/** Label massal: memilih produk, lalu mengatur label. Pilihan tetap ada saat mencari atau kembali ke langkah 1. */
internal class LabelMassalViewModel(
    private val source: LabelProductSource,
    createFlow: (CoroutineScope) -> LabelPrintFlow,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    val printing: LabelPrintFlow = createFlow(viewModelScope)
    private val _state = MutableStateFlow(LabelMassalState())
    val state: StateFlow<LabelMassalState> = _state.asStateFlow()
    private var loadJob: Job? = null

    init {
        load()
    }

    fun load() {
        loadJob?.cancel()
        _state.update { it.copy(isLoading = true, loaded = 0, total = null, error = null) }
        loadJob = viewModelScope.launch {
            val store = when (val result = source.store()) {
                is LabelLoad.Success -> result.data
                is LabelLoad.Failure -> return@launch fail(result)
            }
            when (val result = source.all { loaded, total -> _state.update { it.copy(loaded = loaded, total = total) } }) {
                is LabelLoad.Success -> _state.update {
                    it.copy(isLoading = false, products = result.data, store = store, loadedAtMillis = nowMillis())
                }
                is LabelLoad.Failure -> fail(result)
            }
        }
    }

    private fun fail(failure: LabelLoad.Failure) = _state.update { it.copy(isLoading = false, error = failure.message) }

    fun search(query: String) = _state.update { it.copy(query = query.take(MAX_QUERY_LENGTH)) }

    fun toggle(productId: String) = _state.update {
        if (productId in it.selectedIds) it.without(setOf(productId)) else it.copy(selectedIds = it.selectedIds + productId)
    }

    /** Saat mencari, hanya hasil pencarian yang dipilih; pilihan sebelumnya tetap. */
    fun selectAllFound() = _state.update { it.copy(selectedIds = it.selectedIds + it.found.map(LabelProduct::id)) }

    /** Saat mencari, hanya hasil pencarian yang dilepas. */
    fun clearFound() = _state.update { it.without(it.found.mapTo(mutableSetOf(), LabelProduct::id)) }

    fun arrange() = _state.update { if (it.selected.isEmpty()) it else it.copy(step = LabelStep.ARRANGE) }

    fun backToChoose() {
        printing.consumeMessage()
        _state.update { it.copy(step = LabelStep.CHOOSE) }
    }

    fun setWithPrice(withPrice: Boolean) = _state.update { it.copy(withPrice = withPrice) }

    fun setCopies(copies: Int) = _state.update { it.copy(copies = copies.coerceIn(0, LabelMassalState.MAX_COPIES)) }

    fun preview(productId: String) = _state.update { it.copy(previewId = productId) }

    /** Jumlah yang sama dengan jumlah umum dianggap bukan jumlah khusus. */
    fun setSpecialCopies(productId: String, copies: Int) = _state.update {
        val limited = copies.coerceIn(0, LabelMassalState.MAX_COPIES)
        it.copy(specialCopies = if (limited == it.copies) it.specialCopies - productId else it.specialCopies + (productId to limited))
    }

    fun clearSpecialCopies(productId: String) = _state.update { it.copy(specialCopies = it.specialCopies - productId) }

    fun print(target: LabelTarget) {
        val current = _state.value
        val store = current.store ?: return
        if (!current.canPrint) return
        printing.print(
            target = target,
            request = LabelRequest(
                orders = current.selected.map { it to current.copiesOf(it.id) },
                store = store,
                loadedAtMillis = current.loadedAtMillis,
                withPrice = current.withPrice,
            ),
            onFresh = ::showFresh,
        )
    }

    /** Daftar di layar memakai harga yang sama dengan label yang baru dimuat ulang. */
    private fun showFresh(fresh: LabelFresh) = _state.update { current ->
        val gone = current.selectedIds - fresh.products.keys
        val updated = current.products.mapNotNull { if (it.id in gone) null else fresh.products[it.id] ?: it }
        current.without(gone).copy(
            products = updated,
            store = fresh.store,
            // Produk yang tidak dipilih belum tentu ikut dimuat ulang.
            loadedAtMillis = if (current.products.all { it.id in fresh.products || it.id in gone }) nowMillis() else current.loadedAtMillis,
        )
    }

    private fun LabelMassalState.without(ids: Set<String>): LabelMassalState {
        val rest = selectedIds - ids
        return copy(
            selectedIds = rest,
            specialCopies = specialCopies - ids,
            step = if (rest.isEmpty()) LabelStep.CHOOSE else step,
        )
    }

    companion object {
        private const val MAX_QUERY_LENGTH = 100

        fun factory(source: LabelProductSource, createFlow: (CoroutineScope) -> LabelPrintFlow): ViewModelProvider.Factory =
            viewModelFactory { LabelMassalViewModel(source, createFlow) }
    }
}
