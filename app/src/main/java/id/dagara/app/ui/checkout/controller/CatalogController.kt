package id.dagara.app.ui.checkout.controller

import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.PosCatalogQuery
import id.dagara.app.data.repository.PosCatalogRepository
import id.dagara.app.data.repository.PosCatalogSort
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.PosCatalogUiState
import id.dagara.app.ui.checkout.PosCategory
import id.dagara.app.ui.checkout.toCheckoutProduct
import id.dagara.app.ui.common.UiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Daftar produk di layar Kasir: pencarian, saringan, halaman, dan penyegaran.
 *
 * Sumbernya data di HP. Selama salinannya belum lengkap (pemakaian pertama), daftar diambil langsung dari server dan
 * saringannya disembunyikan, karena hasil dari sebagian data menyesatkan.
 */
internal class CatalogController(
    private val uiState: MutableStateFlow<CheckoutUiState>,
    private val scope: CoroutineScope,
    private val inventoryRepository: InventoryRepository,
    private val posCatalog: PosCatalogRepository?,
    private val elapsedRealtimeMillis: () -> Long,
    /** Penyegaran selesai; `false` bila server tidak terjangkau dan data di HP masih yang lama. */
    private val onRefreshed: suspend (isSynced: Boolean) -> Unit = {},
) {
    private var searchJob: Job? = null
    private var refreshJob: Job? = null
    private var refreshAgain = false
    private var lastRefreshStartedAt: Long? = null
    private val localLimit = MutableStateFlow(LOCAL_PAGE_SIZE)
    private val isLocal: Boolean get() = uiState.value.catalog.isLocal

    fun open() {
        val source = posCatalog ?: return loadProducts()
        scope.launch {
            source.status.collect { status ->
                updateCatalog { it.copy(isLocal = status.isReady, syncedAt = status.syncedAt) }
            }
        }
        scope.launch {
            source.categories.collect { rows ->
                val categories = rows.map { PosCategory(it.id, it.name) }
                // Kategori terpilih yang sudah tidak punya produk aktif akan menyisakan daftar kosong tanpa sebab.
                updateCatalog { state ->
                    state.copy(categories = categories, categoryId = state.categoryId?.takeIf { id -> categories.any { it.id == id } })
                }
            }
        }
        observeLocalProducts(source)
        observeLocalCounts(source)
        scope.launch {
            if (!source.status.first().isReady) loadProducts()
        }
        refreshProducts()
    }

    /** Ikut [uiState], jadi kata cari yang dikosongkan setelah transaksi selesai langsung berlaku. */
    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    private fun observeLocalProducts(source: PosCatalogRepository) {
        var shownSearch = ""
        scope.launch {
            uiState.map { it.localQueryOrNull() }.distinctUntilChanged()
                .debounce { query -> if (query == null || query.search.isEmpty() || query.search == shownSearch) 0L else LOCAL_SEARCH_DELAY_MILLIS }
                .flatMapLatest { query ->
                    if (query == null) return@flatMapLatest emptyFlow()
                    shownSearch = query.search
                    localLimit.value = LOCAL_PAGE_SIZE
                    localLimit.flatMapLatest { limit -> source.observe(query, limit) }
                }
                .collect { page ->
                    val products = page.products.map { it.toCheckoutProduct() }
                    uiState.update {
                        it.copy(
                            products = products,
                            isProductLoading = false,
                            isLoadingMoreProducts = false,
                            productError = null,
                            catalog = it.catalog.copy(hasMore = page.hasMore),
                        )
                    }
                }
        }
    }

    /** Jumlah untuk lembar filter; tidak bergantung pada saringan stok dan urutan. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeLocalCounts(source: PosCatalogRepository) {
        scope.launch {
            uiState.map { state -> state.localQueryOrNull()?.let { it.search to it.categoryId } }.distinctUntilChanged()
                .flatMapLatest { query ->
                    if (query == null) emptyFlow() else source.observeCount(search = query.first, categoryId = query.second)
                }
                .collect { count -> updateCatalog { it.copy(matchCount = count.total, inStockCount = count.inStock) } }
        }
    }

    /** Kata cari mencari di semua kategori; kategori yang dipilih berlaku lagi setelah kata carinya dihapus. */
    private fun CheckoutUiState.localQueryOrNull(): PosCatalogQuery? {
        if (!catalog.isLocal) return null
        val search = searchQuery.trim()
        return PosCatalogQuery(search, catalog.categoryId.takeIf { search.isEmpty() }, catalog.onlyInStock, catalog.sort)
    }

    /** Kasir kembali ke layar ini atau baru tersambung lagi; tidak lebih sering dari [REFRESH_INTERVAL_MILLIS] kecuali yang terakhir gagal. */
    fun refreshIfDue() {
        val last = lastRefreshStartedAt
        val isDue = last == null || uiState.value.catalog.refreshFailed || elapsedRealtimeMillis() - last >= REFRESH_INTERVAL_MILLIS
        if (posCatalog != null && isDue) refreshProducts()
    }

    fun selectCategory(categoryId: String?) = updateCatalog { it.copy(categoryId = categoryId) }

    fun setFilter(onlyInStock: Boolean, sort: PosCatalogSort) = updateCatalog { it.copy(onlyInStock = onlyInStock, sort = sort) }

    private fun updateCatalog(change: (PosCatalogUiState) -> PosCatalogUiState) =
        uiState.update { it.copy(catalog = change(it.catalog)) }

    fun refreshProducts() {
        uiState.update { it.copy(productPage = 1) }
        val source = posCatalog ?: return loadProducts()
        if (refreshJob?.isActive == true) {
            // Stok yang sudah terlanjur diambil bisa lebih lama daripada penjualan yang baru tersimpan.
            refreshAgain = true
            return
        }
        lastRefreshStartedAt = elapsedRealtimeMillis()
        refreshJob = scope.launch {
            updateCatalog { it.copy(isRefreshing = true) }
            var isSynced: Boolean
            do {
                refreshAgain = false
                isSynced = runSuspendCatching { source.refresh() }.getOrDefault(false)
            } while (refreshAgain && isSynced)
            updateCatalog { it.copy(isRefreshing = false, refreshFailed = !isSynced) }
            onRefreshed(isSynced)
            if (!source.status.first().isReady) loadProducts()
        }
    }

    fun loadMoreProducts() {
        val state = uiState.value
        if (state.isProductLoading || state.isLoadingMoreProducts) return
        if (isLocal) {
            if (!state.catalog.hasMore) return
            uiState.update { it.copy(isLoadingMoreProducts = true) }
            localLimit.value += LOCAL_PAGE_SIZE
            return
        }
        if (state.productPage >= state.productTotalPages) return

        scope.launch {
            val nextPage = state.productPage + 1
            val search = state.searchQuery.trim().takeIf(String::isNotBlank)
            uiState.update { it.copy(isLoadingMoreProducts = true) }

            when (
                val result = inventoryRepository.getProductStocks(
                    page = nextPage,
                    limit = PRODUCT_PAGE_LIMIT,
                    search = search
                )
            ) {
                is RepositoryResult.Success -> {
                    val productPage = result.data
                    val newItems = productPage.data
                        .filter { it.isActive }
                        .map { it.toCheckoutProduct() }
                    if (!isCurrentSearch(search)) {
                        uiState.update { it.copy(isLoadingMoreProducts = false) }
                        return@launch
                    }
                    uiState.update { current ->
                        val existingIds = current.products.map { it.productId }.toSet()
                        val combined = current.products + newItems.filter { it.productId !in existingIds }
                        current.copy(
                            products = combined,
                            productPage = productPage.page.coerceAtLeast(1),
                            productLimit = productPage.limit,
                            productTotal = productPage.total,
                            productTotalPages = productPage.totalPages.coerceAtLeast(1),
                            isLoadingMoreProducts = false
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    uiState.update { it.copy(isLoadingMoreProducts = false) }
                }
                is RepositoryResult.Exception -> {
                    uiState.update { it.copy(isLoadingMoreProducts = false) }
                }
            }
        }
    }

    fun loadProducts() {
        scope.launch {
            val page = uiState.value.productPage.coerceAtLeast(1)
            val search = uiState.value.searchQuery.trim().takeIf(String::isNotBlank)
            uiState.update { state ->
                state.copy(isProductLoading = true, productError = null)
            }

            val result = inventoryRepository.getProductStocks(
                page = page,
                limit = PRODUCT_PAGE_LIMIT,
                search = search
            )
            // Jawaban untuk pencarian yang sudah diganti; pemuatan untuk pencarian terbaru menyusul.
            if (!isCurrentSearch(search) || isLocal) return@launch

            when (result) {
                is RepositoryResult.Success -> {
                    val productPage = result.data
                    uiState.update { state ->
                        state.copy(
                            products = productPage.data
                                .filter { product -> product.isActive }
                                .map { it.toCheckoutProduct() },
                            productPage = productPage.page.coerceAtLeast(1),
                            productLimit = productPage.limit,
                            productTotal = productPage.total,
                            productTotalPages = productPage.totalPages.coerceAtLeast(1),
                            isProductLoading = false,
                            productError = null
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    uiState.update { state ->
                        state.copy(
                            isProductLoading = false,
                            productError = UiText.DynamicString(result.message)
                        )
                    }
                }
                is RepositoryResult.Exception -> {
                    uiState.update { state ->
                        state.copy(
                            isProductLoading = false,
                            productError = UiText.DynamicString("Koneksi bermasalah. Produk gagal dimuat.")
                        )
                    }
                }
            }
        }
    }

    private fun isCurrentSearch(search: String?): Boolean =
        search == uiState.value.searchQuery.trim().takeIf(String::isNotBlank)

    fun onSearchChanged(query: String) {
        uiState.update { state ->
            state.copy(
                searchQuery = query,
                productPage = 1
            )
        }
        searchJob?.cancel()
        searchJob = scope.launch {
            delay(SERVER_SEARCH_DELAY_MILLIS)
            if (!isLocal) loadProducts()
        }
    }

    fun onProductPageChanged(page: Int) {
        val totalPages = uiState.value.productTotalPages.coerceAtLeast(1)
        val targetPage = page.coerceIn(1, totalPages)
        if (targetPage == uiState.value.productPage || uiState.value.isProductLoading) {
            return
        }

        uiState.update { state ->
            state.copy(productPage = targetPage)
        }
        loadProducts()
    }

    private companion object {
        const val PRODUCT_PAGE_LIMIT = 24
        const val LOCAL_PAGE_SIZE = 60
        const val LOCAL_SEARCH_DELAY_MILLIS = 150L
        const val SERVER_SEARCH_DELAY_MILLIS = 300L
        const val REFRESH_INTERVAL_MILLIS = 5 * 60_000L
    }
}
