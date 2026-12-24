package id.dagara.app.ui.transaksi.barangmasuk

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.ProductCatalogQuery
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class PurchasePicker { PRODUCT, SUPPLIER }

@Immutable
internal data class PurchasePickerState(
    val open: PurchasePicker? = null,
    val query: String = "",
    val products: List<FormProduct> = emptyList(),
    val suppliers: List<FormSupplier> = emptyList(),
    val total: Long = 0,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isFailed: Boolean = false,
    /** Kode hasil pindai yang tidak cocok persis dengan produk mana pun. */
    val unknownCode: String? = null,
    /** Produk yang kodenya dipindai; langsung masuk ke nota. */
    val scanned: FormProduct? = null,
) {
    val isEmpty: Boolean get() = if (open == PurchasePicker.SUPPLIER) suppliers.isEmpty() else products.isEmpty()
}

/** Pencarian produk dan supplier selalu ke server, jadi baris yang belum termuat pun bisa ditemukan. */
internal class PurchasePickerViewModel(
    private val catalogRepository: ProductCatalogRepository,
    private val purchasingRepository: PurchasingRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(PurchasePickerState())
    val state: StateFlow<PurchasePickerState> = _state.asStateFlow()
    private var searchJob: Job? = null
    private var page = 1

    fun open(kind: PurchasePicker) {
        _state.value = PurchasePickerState(open = kind)
        search(code = null)
    }

    fun close() {
        searchJob?.cancel()
        _state.value = PurchasePickerState()
    }

    fun editQuery(text: String) {
        if (_state.value.open == null) return
        _state.update { it.copy(query = text, unknownCode = null) }
        search(code = null, waitMillis = SEARCH_DELAY_MILLIS)
    }

    /** Enter dari papan ketik atau alat pemindai: kode yang sama persis langsung dipilih. */
    fun submit(text: String) {
        val code = text.trim()
        if (_state.value.open == null) _state.value = PurchasePickerState(open = PurchasePicker.PRODUCT)
        _state.update { it.copy(query = code, unknownCode = null) }
        search(code = code.takeIf { it.isNotEmpty() && _state.value.open == PurchasePicker.PRODUCT })
    }

    fun retry() = search(code = null)

    fun scannedAdded() = close()

    private fun search(code: String?, waitMillis: Long = 0) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, isLoadingMore = false, isFailed = false) }
            if (waitMillis > 0) delay(waitMillis)
            load(pageNumber = 1, code = code)
        }
    }

    fun loadMore() {
        val current = _state.value
        if (!current.hasMore || current.isLoading || current.isLoadingMore) return
        _state.update { it.copy(isLoadingMore = true) }
        searchJob = viewModelScope.launch { load(pageNumber = page + 1, code = null) }
    }

    private suspend fun load(pageNumber: Int, code: String?) {
        val current = _state.value
        val isFound = when (current.open) {
            PurchasePicker.PRODUCT -> loadProducts(current.query.trim(), pageNumber, code)
            PurchasePicker.SUPPLIER -> loadSuppliers(current.query.trim(), pageNumber)
            null -> return
        }
        if (isFound) page = pageNumber
        else _state.update { it.copy(isLoading = false, isLoadingMore = false, isFailed = true, hasMore = it.hasMore && pageNumber > 1) }
    }

    private suspend fun loadProducts(query: String, pageNumber: Int, code: String?): Boolean {
        val result = catalogRepository.getPage(
            ProductCatalogQuery(search = query, status = CatalogStatusFilter.ACTIVE),
            page = pageNumber,
            limit = PAGE_SIZE,
        )
        val data = (result as? RepositoryResult.Success)?.data ?: return false
        val products = data.items.map { it.toFormProduct() }
        val scanned = code?.let { products.singleOrNull { product -> product.sku.equals(it, ignoreCase = true) } }
        _state.update {
            it.copy(
                products = (if (pageNumber == 1) products else it.products + products).distinctBy(FormProduct::id),
                total = data.total,
                hasMore = data.page < data.totalPages,
                isLoading = false,
                isLoadingMore = false,
                scanned = scanned,
                unknownCode = code?.takeIf { scanned == null && products.isEmpty() },
            )
        }
        return true
    }

    private suspend fun loadSuppliers(query: String, pageNumber: Int): Boolean {
        val result = purchasingRepository.getSuppliers(pageNumber, PAGE_SIZE, query.ifEmpty { null }, "active")
        val data = (result as? RepositoryResult.Success)?.data ?: return false
        val suppliers = data.data.filter { it.isActive }.map { it.toFormSupplier() }
        _state.update {
            it.copy(
                suppliers = (if (pageNumber == 1) suppliers else it.suppliers + suppliers).distinctBy(FormSupplier::id),
                total = data.total,
                hasMore = data.page < data.totalPages,
                isLoading = false,
                isLoadingMore = false,
            )
        }
        return true
    }

    private companion object {
        const val PAGE_SIZE = 50
        const val SEARCH_DELAY_MILLIS = 300L
    }
}
