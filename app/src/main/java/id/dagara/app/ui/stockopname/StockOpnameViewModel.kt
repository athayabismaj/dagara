package id.dagara.app.ui.stockopname

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.ProductCatalogRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.common.sanitizeWholeRupiahInput
import id.dagara.app.ui.common.viewModelFactory
import java.math.BigDecimal
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Form Sesuaikan stok. Produk hanya terpilih bila diminta [initialProductId] atau dipilih pengguna; tidak pernah
 * jatuh ke produk pertama. [loadProduct] mengambil satu produk beserta stok dan versinya di outlet tertentu.
 */
class StockOpnameViewModel(
    private val inventoryRepository: InventoryRepository,
    private val initialProductId: String? = null,
    initialOutletId: String? = null,
    private val loadProduct: suspend (productId: String, outletId: String?) -> RepositoryResult<ProductStock>? = { _, _ -> null },
    private val onStockChanged: () -> Unit = {},
) : ViewModel() {
    private val _uiState = MutableStateFlow(StockOpnameUiState(isLoading = true, selectedOutletId = initialOutletId))
    val uiState: StateFlow<StockOpnameUiState> = _uiState.asStateFlow()
    private var searchJob: Job? = null
    private var loadJob: Job? = null
    private var allProductsJob: Job? = null

    init {
        loadOutlets()
        loadCategories()
        loadProducts()
        initialProductId?.let { loadInitialProduct(it, initialOutletId) }
    }

    /** [outletId] hanya yang diminta halaman asal; tanpa itu server yang menentukan, bukan daftar yang kebetulan lebih dulu tiba. */
    private fun loadInitialProduct(productId: String, outletId: String?) {
        viewModelScope.launch {
            when (val result = loadProduct(productId, outletId)) {
                is RepositoryResult.Success -> _uiState.update { state ->
                    // Pengguna sudah memilih produk lain selagi menunggu.
                    if (state.selectedProduct != null) return@update state.withFresh(result.data)
                    state.copy(selectedProduct = result.data, selectedOutletId = state.selectedOutletId ?: result.data.outletId)
                }
                is RepositoryResult.Error -> initialProductFailed(result.message)
                is RepositoryResult.Exception ->
                    initialProductFailed("Produk gagal dimuat karena koneksi bermasalah. Buka lagi halaman ini atau pilih produknya.")
                null -> Unit
            }
        }
    }

    private fun initialProductFailed(message: String) {
        if (_uiState.value.selectedProduct == null) setActionError(message)
    }

    /** Stok dan versi terbaru produk terpilih; produknya bisa tidak ada di halaman daftar yang dimuat. */
    private fun refreshSelectedProduct() {
        val selected = _uiState.value.selectedProduct ?: return
        viewModelScope.launch {
            val result = loadProduct(selected.productId, selected.outletId ?: _uiState.value.selectedOutletId)
            if (result is RepositoryResult.Success) _uiState.update { it.withFresh(result.data) }
        }
    }

    /** Jawaban yang lebih lama dari yang sudah tampil diabaikan. */
    private fun StockOpnameUiState.withFresh(product: ProductStock): StockOpnameUiState {
        val current = selectedProduct ?: return this
        val isSame = current.productId == product.productId && (current.outletId ?: product.outletId) == product.outletId
        return if (isSame && product.version >= current.version) copy(selectedProduct = product) else this
    }

    private fun loadOutlets() {
        viewModelScope.launch {
            val result = runCatching { inventoryRepository.getOutlets() }.getOrNull()
            if (result is RepositoryResult.Success) {
                val active = result.data.filter { it.isActive }.ifEmpty { result.data }
                _uiState.update { state ->
                    // Tanpa pilihan, outletnya mengikuti jawaban stok server, bukan outlet pertama di daftar.
                    state.copy(outlets = active)
                }
            }
        }
    }

    private fun loadCategories() {
        viewModelScope.launch {
            val result = runCatching { inventoryRepository.getCategories() }.getOrNull()
            if (result is RepositoryResult.Success) {
                _uiState.update { it.copy(categories = result.data) }
            }
        }
    }

    fun loadProducts() {
        loadStocksPage(page = 1, append = false, silent = false)
    }

    fun refreshSilently() {
        loadStocksPage(page = 1, append = false, silent = true)
    }

    fun loadNextServerPage() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || state.page >= state.totalPages) return
        loadStocksPage(page = state.page + 1, append = true, silent = false)
    }

    /** Pemilih produk mencari di daftar yang sudah dimuat, jadi semua halaman harus terambil. */
    fun loadAllProducts() {
        if (allProductsJob?.isActive == true) return
        allProductsJob = viewModelScope.launch {
            loadJob?.join()
            while (_uiState.value.page < _uiState.value.totalPages) {
                val before = _uiState.value.page
                loadNextServerPage()
                loadJob?.join()
                if (_uiState.value.page <= before) break
            }
        }
    }

    fun retryLoadMore(page: Int) {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore) return
        val targetPage = page.coerceAtLeast(2)
        loadStocksPage(page = targetPage, append = true, silent = false)
    }

    private fun loadStocksPage(page: Int, append: Boolean, silent: Boolean) {
        loadJob = viewModelScope.launch {
            val query = _uiState.value.searchQuery.trim().takeIf(String::isNotBlank)
            val safePage = page.coerceAtLeast(1)
            _uiState.update { state ->
                when {
                    append -> state.copy(isLoadingMore = true, loadMoreError = null)
                    silent -> state.copy(errorMessage = null, loadMoreError = null)
                    else -> state.copy(
                        isLoading = true,
                        isLoadingMore = false,
                        loadMoreError = null,
                        errorMessage = null,
                        page = safePage
                    )
                }
            }

            when (
                val result = inventoryRepository.getProductStocks(
                    page = safePage,
                    limit = STOCK_OPNAME_PAGE_SIZE,
                    search = query,
                    outletId = _uiState.value.selectedOutletId,
                )
            ) {
                is RepositoryResult.Success -> {
                    val stockPage = result.data
                    applyProducts(
                        products = stockPage.data.filter(ProductStock::isActive),
                        page = stockPage.page.coerceAtLeast(1),
                        totalPages = stockPage.totalPages.coerceAtLeast(1),
                        totalProducts = stockPage.total.coerceAtLeast(0L),
                        append = append
                    )
                }
                is RepositoryResult.Error -> {
                    if (append) {
                        _uiState.update { it.copy(isLoadingMore = false, loadMoreError = result.message) }
                    } else {
                        setLoadError(result.message)
                    }
                }
                is RepositoryResult.Exception -> {
                    val errMsg = "Koneksi ke server bermasalah. Data stok gagal dimuat."
                    if (append) {
                        _uiState.update { it.copy(isLoadingMore = false, loadMoreError = errMsg) }
                    } else {
                        setLoadError(errMsg)
                    }
                }
            }
        }
    }

    fun onSearchChanged(query: String) {
        _uiState.update { state ->
            state.copy(
                searchQuery = query,
                currentPage = 1,
                page = 1,
                loadMoreError = null
            )
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(350)
            loadProducts()
        }
    }

    fun onCategoryFilterChanged(categoryName: String?) {
        _uiState.update { state -> state.copy(categoryFilter = categoryName, currentPage = 1) }
    }

    fun onOutletSelected(outletId: String) {
        if (_uiState.value.selectedOutletId == outletId) return
        _uiState.update { state ->
            state.copy(
                selectedOutletId = outletId,
                currentPage = 1,
                page = 1,
                versionConflictMessage = null,
            )
        }
        loadProducts()
    }

    fun nextPage() {
        _uiState.update { state ->
            state.copy(currentPage = (state.tablePage + 1).coerceAtMost(state.totalTablePages))
        }
    }

    fun previousPage() {
        _uiState.update { state ->
            state.copy(currentPage = (state.tablePage - 1).coerceAtLeast(1))
        }
    }

    fun selectProduct(product: ProductStock) {
        _uiState.update { state ->
            state.copy(
                selectedProduct = product,
                actualQtyInput = "",
                unitCostInput = "",
                notesInput = "",
                versionConflictMessage = null,
                errorMessage = null,
                message = null
            )
        }
    }

    fun onActualQtyChanged(value: String) {
        _uiState.update { state -> state.copy(actualQtyInput = value.quantityInput(), versionConflictMessage = null) }
    }

    fun onUnitCostChanged(value: String) {
        _uiState.update { state -> state.copy(unitCostInput = sanitizeWholeRupiahInput(value)) }
    }

    fun onNotesChanged(value: String) {
        _uiState.update { state -> state.copy(notesInput = value) }
    }

    fun onOpeningDateChanged(value: String) {
        _uiState.update { state -> state.copy(openingDateInput = value.take(10)) }
    }

    fun onAdjustmentTypeChanged(type: StockAdjustmentType) {
        _uiState.update { state -> state.copy(adjustmentType = type) }
    }

    fun submitOpname() {
        val state = _uiState.value
        val product = state.selectedProduct ?: return setActionError("Pilih produk terlebih dahulu.")
        val actualQty = state.actualQty ?: return setActionError("Stok fisik wajib diisi dengan angka valid.")
        if (actualQty < BigDecimal.ZERO) return setActionError("Stok fisik tidak boleh negatif.")
        if (actualQty.scale() > 2) return setActionError("Jumlah stok maksimal 2 angka desimal.")
        if (state.adjustmentType == StockAdjustmentType.OPENING_BALANCE) {
            if (product.quantity.compareTo(BigDecimal.ZERO) != 0) return setActionError("Saldo awal hanya dapat dicatat saat stok masih nol.")
            if (actualQty <= BigDecimal.ZERO) return setActionError("Saldo awal harus lebih dari nol.")
            if (parseWholeRupiahInput(state.unitCostInput) == null) {
                return setActionError("HPP per unit wajib diisi dengan angka valid untuk saldo awal.")
            }
            if (runCatching { java.time.LocalDate.parse(state.openingDateInput) }.getOrNull() == null) {
                return setActionError("Tanggal saldo awal wajib berformat YYYY-MM-DD.")
            }
            if (state.notesInput.isBlank()) return setActionError("Catatan saldo awal wajib diisi.")
        } else if (state.allowsOptionalUnitCost && state.unitCostInput.isNotBlank() &&
            parseWholeRupiahInput(state.unitCostInput) == null
        ) {
            return setActionError("HPP per unit harus berupa angka rupiah valid.")
        }
        if (state.isSubmitting) return

        // Outlet dan versi harus berasal dari jawaban server yang sama.
        val outletId = product.outletId ?: state.selectedOutletId
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, message = null, errorMessage = null, versionConflictMessage = null) }
            val result = if (state.adjustmentType == StockAdjustmentType.OPENING_BALANCE) {
                val openingUnitCost = parseWholeRupiahInput(state.unitCostInput)!!.toLong()
                inventoryRepository.createOpeningStockV1(
                    productId = product.productId,
                    date = state.openingDateInput,
                    quantity = actualQty,
                    unitCost = openingUnitCost,
                    note = state.notesInput,
                    outletId = outletId,
                )
            } else {
                val optionalUnitCost = if (state.allowsOptionalUnitCost && state.unitCostInput.isNotBlank()) {
                    parseWholeRupiahInput(state.unitCostInput)?.toLong()
                } else {
                    null
                }
                inventoryRepository.executeStockOpnameV1(
                    productId = product.productId,
                    adjustmentType = state.adjustmentType.apiValue,
                    actualQty = actualQty,
                    expectedVersion = product.version,
                    outletId = outletId,
                    unitCost = optionalUnitCost,
                    notes = state.notesInput,
                )
            }

            when (result) {
                is RepositoryResult.Success -> {
                    val adjNumber = result.data.adjustmentNumber?.takeIf(String::isNotBlank)
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            actualQtyInput = "",
                            unitCostInput = "",
                            notesInput = "",
                            versionConflictMessage = null,
                            message = buildString {
                                if (state.adjustmentType == StockAdjustmentType.OPENING_BALANCE) {
                                    append("Saldo awal ${product.productName} berhasil dicatat")
                                } else {
                                    append("Stok ${product.productName} berhasil disesuaikan")
                                }
                                if (adjNumber != null) append(" ($adjNumber)")
                                append(".")
                            }
                        )
                    }
                    onStockChanged()
                    refreshSelectedProduct()
                    loadProducts()
                }
                is RepositoryResult.Error -> {
                    if (result.code == ApiErrorCodes.STOCK_VERSION_CONFLICT) {
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                versionConflictMessage = result.message,
                                errorMessage = result.message,
                            )
                        }
                        refreshSelectedProduct()
                        loadProducts()
                    } else {
                        setActionError(result.message)
                    }
                }
                is RepositoryResult.Exception -> setActionError("Stok opname gagal disimpan karena koneksi bermasalah.")
            }
        }
    }

    fun clearMessage() {
        _uiState.update { state -> state.copy(message = null, errorMessage = null, versionConflictMessage = null) }
    }

    private fun applyProducts(
        products: List<ProductStock>,
        page: Int,
        totalPages: Int,
        totalProducts: Long,
        append: Boolean
    ) {
        _uiState.update { state ->
            val combinedProducts = if (append) {
                (state.products + products).distinctBy { it.productId }
            } else {
                products
            }
            val selected = resolveSelectedProduct(state, combinedProducts)
            val categoryFilter = state.categoryFilter
                ?.takeIf { filter ->
                    combinedProducts.any { it.categoryName == filter } ||
                        state.categories.any { it.name.equals(filter, ignoreCase = true) }
                }

            state.copy(
                products = combinedProducts,
                selectedProduct = selected,
                selectedOutletId = state.selectedOutletId ?: combinedProducts.firstNotNullOfOrNull(ProductStock::outletId),
                categoryFilter = categoryFilter,
                page = page,
                totalPages = totalPages,
                totalProducts = maxOf(totalProducts, combinedProducts.size.toLong()),
                isLoading = false,
                isLoadingMore = false,
                loadMoreError = null,
            )
        }
    }

    /** Pilihan pengguna tidak pernah berpindah hanya karena produknya tidak ada di halaman ini. */
    private fun resolveSelectedProduct(state: StockOpnameUiState, products: List<ProductStock>): ProductStock? {
        val wantedId = state.selectedProduct?.productId ?: initialProductId ?: return null
        val listed = products.firstOrNull { it.productId == wantedId } ?: return state.selectedProduct
        return if (state.selectedProduct == null) listed else state.withFresh(listed).selectedProduct
    }

    private fun setLoadError(message: String) {
        _uiState.update { state -> state.copy(isLoading = false, errorMessage = message) }
    }

    private fun setActionError(message: String) {
        _uiState.update { state -> state.copy(isSubmitting = false, errorMessage = message) }
    }

    companion object {
        fun factory(
            inventoryRepository: InventoryRepository,
            catalogRepository: ProductCatalogRepository,
            initialProductId: String?,
            initialOutletId: String?,
            onStockChanged: () -> Unit,
        ): ViewModelProvider.Factory = viewModelFactory {
            StockOpnameViewModel(
                inventoryRepository = inventoryRepository,
                initialProductId = initialProductId,
                initialOutletId = initialOutletId,
                loadProduct = { productId, outletId ->
                    when (val result = catalogRepository.getDetail(productId, outletId)) {
                        is RepositoryResult.Success -> RepositoryResult.Success(result.data.product)
                        is RepositoryResult.Error -> result
                        is RepositoryResult.Exception -> result
                    }
                },
                onStockChanged = onStockChanged,
            )
        }
    }
}
