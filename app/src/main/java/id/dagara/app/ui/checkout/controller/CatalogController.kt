package id.dagara.app.ui.checkout.controller

import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.toCheckoutProduct
import id.dagara.app.ui.common.UiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Daftar produk di layar Kasir: pencarian, halaman, dan penyegaran. */
internal class CatalogController(
    private val uiState: MutableStateFlow<CheckoutUiState>,
    private val scope: CoroutineScope,
    private val inventoryRepository: InventoryRepository,
    private val catalogRefresher: (suspend () -> Unit)?,
) {
    private var searchJob: Job? = null

    fun refreshProducts() {
        uiState.update { it.copy(productPage = 1) }
        val refresher = catalogRefresher ?: return loadProducts()
        scope.launch {
            uiState.update { it.copy(isProductLoading = true) }
            runSuspendCatching { refresher() }
            loadProducts()
        }
    }

    fun loadMoreProducts() {
        val state = uiState.value
        if (state.isProductLoading || state.isLoadingMoreProducts) return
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
            if (!isCurrentSearch(search)) return@launch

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
            delay(300)
            loadProducts()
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
    }
}
