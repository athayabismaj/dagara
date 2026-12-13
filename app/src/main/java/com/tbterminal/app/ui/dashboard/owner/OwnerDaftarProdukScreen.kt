package com.tbterminal.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import com.tbterminal.app.data.media.ImageSize
import com.tbterminal.app.data.model.ProductCsvPreview
import com.tbterminal.app.data.model.ProductStock
import com.tbterminal.app.data.remote.UserFacingErrorMapper
import com.tbterminal.app.ui.components.RefreshableContent
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.dashboard.LocalBackofficePageNavigation
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.products.ALL_PRODUCT_CATEGORIES
import com.tbterminal.app.ui.products.ProductListUiState
import com.tbterminal.app.ui.products.components.ProductPhotoThumbnail
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.ChipBg
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerAmberInk
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerGreenInk
import com.tbterminal.app.ui.theme.OwnerQuickActionSurface
import com.tbterminal.app.ui.theme.OwnerTextMuted
import com.tbterminal.app.ui.theme.OwnerTextPrimary
import com.tbterminal.app.ui.theme.Placeholder
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.math.RoundingMode

private val ProductWarningHeroText = Color(0xFFF7D78A)
private val ProductOutOfStockDotColor = Color(0xFFE11D48)

@Immutable
internal data class OwnerProductSummaryUiState(
    val totalProducts: Long = 0L,
    val activeCount: Int = 0,
    val lowStockCount: Int = 0,
    val categoryCount: Int = 0
)

@Immutable
internal data class OwnerProductEmptySpec(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val isFilteredOrSearch: Boolean,
    val actionLabel: String?,
    val actionTestTag: String
)

internal fun computeOwnerProductSummary(
    displayedProducts: List<ProductStock>,
    totalLoadedSourceCount: Int,
    totalProductsFromServer: Long,
    categoryCount: Int
): OwnerProductSummaryUiState {
    val totalCount = when {
        displayedProducts.isEmpty() -> 0L
        displayedProducts.size < totalLoadedSourceCount -> displayedProducts.size.toLong()
        else -> totalProductsFromServer.coerceAtLeast(displayedProducts.size.toLong())
    }
    val activeCount = displayedProducts.count { it.isActive }
    val lowStockCount = displayedProducts.count { it.isActive && it.quantity <= it.minStock }
    return OwnerProductSummaryUiState(
        totalProducts = totalCount,
        activeCount = activeCount,
        lowStockCount = lowStockCount,
        categoryCount = categoryCount
    )
}

internal fun ownerProductEmptySpec(
    searchQuery: String,
    isFiltered: Boolean
): OwnerProductEmptySpec {
    val trimmed = searchQuery.trim()
    return when {
        trimmed.isNotEmpty() -> OwnerProductEmptySpec(
            title = "\"$trimmed\" tidak ditemukan",
            description = "Periksa ejaan nama atau SKU, lalu coba kata kunci lain.",
            icon = OwnerIcons.SearchNotFound,
            isFilteredOrSearch = true,
            actionLabel = null,
            actionTestTag = "product-add"
        )
        isFiltered -> OwnerProductEmptySpec(
            title = "Produk tidak ditemukan",
            description = "Tidak ada produk yang cocok dengan filter kategori, status, atau stok saat ini.",
            icon = OwnerIcons.Search,
            isFilteredOrSearch = true,
            actionLabel = "Reset filter",
            actionTestTag = "product-empty-reset-filter"
        )
        else -> OwnerProductEmptySpec(
            title = "Belum ada produk",
            description = "Tambahkan produk pertama agar katalog, harga jual, dan stok siap dikelola.",
            icon = OwnerIcons.Box,
            isFilteredOrSearch = false,
            actionLabel = "Tambah produk",
            actionTestTag = "product-add"
        )
    }
}

internal fun ownerProductPanelTitle(
    category: String,
    statusFilter: ProductStatusFilter,
    stockFilter: ProductStockFilter
): String = when {
    category != ALL_PRODUCT_CATEGORIES -> category
    stockFilter == ProductStockFilter.LOW_STOCK -> "Perlu restok"
    stockFilter == ProductStockFilter.SAFE -> "Stok aman"
    statusFilter == ProductStatusFilter.ACTIVE -> "Produk aktif"
    statusFilter == ProductStatusFilter.INACTIVE -> "Produk nonaktif"
    else -> "Semua produk"
}

internal fun formatProductQtyDisplay(quantity: BigDecimal): String =
    if (quantity.stripTrailingZeros().scale() <= 0) {
        quantity.setScale(0, RoundingMode.HALF_UP).toPlainString()
    } else {
        quantity.stripTrailingZeros().toPlainString()
    }

/**
 * Route Owner untuk halaman Daftar Produk dengan bahasa visual seragam dengan 5 halaman utama
 * Owner (Beranda, Transaksi, Keuangan, Stok, Menu) dan infinite scroll pagination seperti
 * Riwayat Penjualan / Riwayat Pembelian.
 */
@Composable
internal fun OwnerDaftarProdukRoute(
    uiState: ProductListUiState,
    isSearchExpanded: Boolean,
    showFilterPopup: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onDismissFilter: () -> Unit,
    onCategorySelected: (String) -> Unit,
    onStatusFilterChanged: ((Boolean?) -> Unit)? = null,
    onAddProductClick: () -> Unit,
    onImportProductClick: () -> Unit,
    onBatchPrintClick: () -> Unit,
    onProductDetailClick: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadNextPage: () -> Unit,
    onRetryLoadMore: (Int) -> Unit,
    onBack: (() -> Unit)?,
    onStockClick: () -> Unit,
    onDashboardClick: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageBack = LocalBackofficePageNavigation.current.onBack
    val navigateBack: () -> Unit = onBack ?: pageBack ?: {
        destinationNavigator?.invoke(AdminDestination.StockHub) ?: onStockClick()
    }

    BackHandler(enabled = isSearchExpanded) { onCloseSearch() }
    BackHandler(enabled = !isSearchExpanded) { navigateBack() }

    fun handleNavSelect(destination: DashboardNavDestination) {
        when (destination) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub)
            DashboardNavDestination.KEUANGAN ->
                destinationNavigator?.invoke(AdminDestination.FinanceHub)
            DashboardNavDestination.STOK -> navigateBack()
            DashboardNavDestination.MENU ->
                destinationNavigator?.invoke(AdminDestination.MoreHub)
        }
    }

    var statusFilterName by rememberSaveable { mutableStateOf(ProductStatusFilter.ALL.name) }
    var stockFilterName by rememberSaveable { mutableStateOf(ProductStockFilter.ALL.name) }
    var sortOrderName by rememberSaveable { mutableStateOf(ProductSortOrder.NAME_ASC.name) }
    val statusFilter = remember(statusFilterName) {
        runCatching { ProductStatusFilter.valueOf(statusFilterName) }.getOrDefault(ProductStatusFilter.ALL)
    }
    val stockFilter = remember(stockFilterName) {
        runCatching { ProductStockFilter.valueOf(stockFilterName) }.getOrDefault(ProductStockFilter.ALL)
    }
    val sortOrder = remember(sortOrderName) {
        runCatching { ProductSortOrder.valueOf(sortOrderName) }.getOrDefault(ProductSortOrder.NAME_ASC)
    }

    var accumulatedProducts by remember {
        mutableStateOf(
            if (!uiState.isLoading && uiState.errorMessage == null && uiState.page <= 1) {
                uiState.products
            } else {
                emptyList()
            }
        )
    }
    var lastLoadedPage by remember {
        mutableIntStateOf(
            if (!uiState.isLoading && uiState.errorMessage == null && uiState.page <= 1) 1 else 0
        )
    }
    var lastSearchQuery by remember { mutableStateOf(uiState.searchQuery) }
    var pendingLoadMorePage by remember { mutableIntStateOf(0) }

    LaunchedEffect(
        uiState.products,
        uiState.page,
        uiState.isLoading,
        uiState.errorMessage,
        uiState.searchQuery
    ) {
        if (uiState.searchQuery != lastSearchQuery && uiState.isLoading) {
            accumulatedProducts = emptyList()
            lastLoadedPage = 0
            pendingLoadMorePage = 0
            lastSearchQuery = uiState.searchQuery
        }
        if (!uiState.isLoading && uiState.errorMessage == null) {
            lastSearchQuery = uiState.searchQuery
            pendingLoadMorePage = 0
            if (uiState.page <= 1) {
                accumulatedProducts = uiState.products
                lastLoadedPage = 1
            } else if (uiState.page > lastLoadedPage) {
                accumulatedProducts = (accumulatedProducts + uiState.products).distinctBy { it.productId }
                lastLoadedPage = uiState.page
            } else if (uiState.page == lastLoadedPage) {
                val updatedById = uiState.products.associateBy { it.productId }
                accumulatedProducts = accumulatedProducts.map { existing ->
                    updatedById[existing.productId] ?: existing
                }
            }
        }
    }

    val isFiltered = uiState.selectedCategory != ALL_PRODUCT_CATEGORIES ||
        statusFilter != ProductStatusFilter.ALL ||
        stockFilter != ProductStockFilter.ALL ||
        sortOrder != ProductSortOrder.NAME_ASC

    val displayedProducts = remember(
        accumulatedProducts,
        uiState.searchQuery,
        uiState.selectedCategory,
        statusFilter,
        stockFilter,
        sortOrder
    ) {
        filterAndSortOwnerProducts(
            products = accumulatedProducts,
            searchQuery = uiState.searchQuery,
            category = uiState.selectedCategory,
            statusFilter = statusFilter,
            stockFilter = stockFilter,
            sortOrder = sortOrder
        )
    }

    val hasMorePages = uiState.page < uiState.totalPages

    LaunchedEffect(
        displayedProducts.size,
        accumulatedProducts.size,
        hasMorePages,
        uiState.isLoading,
        uiState.errorMessage
    ) {
        if (accumulatedProducts.isNotEmpty() &&
            displayedProducts.isEmpty() &&
            hasMorePages &&
            !uiState.isLoading &&
            uiState.errorMessage == null
        ) {
            pendingLoadMorePage = (lastLoadedPage + 1).coerceAtLeast(2)
            onLoadNextPage()
        }
    }

    val isLoadingNextPage = uiState.isLoading && (pendingLoadMorePage > lastLoadedPage || uiState.page > lastLoadedPage)
    val isLoadMoreError = uiState.errorMessage != null &&
        accumulatedProducts.isNotEmpty() &&
        !uiState.isLoading &&
        (pendingLoadMorePage > lastLoadedPage || uiState.page > lastLoadedPage)
    val footerStatus = when {
        accumulatedProducts.isEmpty() -> PelangganFooterStatus.NONE
        isLoadingNextPage -> PelangganFooterStatus.LOADING
        isLoadMoreError -> PelangganFooterStatus.ERROR
        !hasMorePages -> PelangganFooterStatus.END_OF_LIST
        else -> PelangganFooterStatus.NONE
    }

    val summary = remember(displayedProducts, accumulatedProducts.size, uiState.totalProducts, uiState.categories.size) {
        computeOwnerProductSummary(
            displayedProducts = displayedProducts,
            totalLoadedSourceCount = accumulatedProducts.size,
            totalProductsFromServer = uiState.totalProducts,
            categoryCount = uiState.categories.size
        )
    }

    val panelTitle = remember(uiState.selectedCategory, statusFilter, stockFilter) {
        ownerProductPanelTitle(
            category = uiState.selectedCategory,
            statusFilter = statusFilter,
            stockFilter = stockFilter
        )
    }
    val emptySpec = remember(uiState.searchQuery, isFiltered) {
        ownerProductEmptySpec(
            searchQuery = uiState.searchQuery,
            isFiltered = isFiltered
        )
    }

    val isInitialLoading = uiState.isLoading && accumulatedProducts.isEmpty()
    val isWaitingAutoFilterPage = accumulatedProducts.isNotEmpty() &&
        displayedProducts.isEmpty() &&
        hasMorePages &&
        uiState.errorMessage == null
    val isInitialError = uiState.errorMessage != null && accumulatedProducts.isEmpty() && !uiState.isLoading
    val showEmptyState = !isInitialLoading && !isWaitingAutoFilterPage && !isInitialError && displayedProducts.isEmpty()

    Box(modifier = modifier.fillMaxSize()) {
        RefreshableContent(
            isRefreshing = uiState.isLoading && !isLoadingNextPage && accumulatedProducts.isNotEmpty(),
            onRefresh = {
                pendingLoadMorePage = 0
                onRefresh()
            },
            modifier = Modifier.fillMaxSize()
        ) {
            if (isInitialLoading || isWaitingAutoFilterPage || isInitialError || showEmptyState) {
                OwnerDaftarProdukScreen(
                    summary = summary,
                    isSearchExpanded = isSearchExpanded,
                    searchQuery = uiState.searchQuery,
                    isFiltered = isFiltered,
                    onBack = navigateBack,
                    onOpenSearch = onOpenSearch,
                    onCloseSearch = onCloseSearch,
                    onSearchChanged = onSearchChanged,
                    onOpenFilter = onOpenFilter,
                    onNavSelect = ::handleNavSelect,
                    centerPanelContent = isInitialError || showEmptyState,
                    autoFocusSearch = autoFocusSearch,
                    panelContent = { isTablet ->
                        when {
                            isInitialLoading || isWaitingAutoFilterPage ->
                                OwnerHistoryLoadingSkeleton(
                                    compact = !isTablet,
                                    modifier = Modifier.testTag("product-skeleton")
                                )
                            isInitialError -> CatalogErrorPanel(
                                message = uiState.errorMessage ?: "Daftar produk gagal dimuat.",
                                retryTestTag = "product-error-retry",
                                onRetry = onRefresh
                            )
                            else -> EmptyState(
                                icon = emptySpec.icon,
                                iconContainerColor = if (emptySpec.isFilteredOrSearch) OwnerQuickActionSurface else SurfaceWhite,
                                iconTint = if (emptySpec.isFilteredOrSearch) OwnerTextMuted else OwnerGreenInk,
                                title = emptySpec.title,
                                description = emptySpec.description,
                                showAddButton = emptySpec.actionLabel != null,
                                onAddCustomerClick = {
                                    if (isFiltered && uiState.searchQuery.isBlank()) {
                                        onCategorySelected(ALL_PRODUCT_CATEGORIES)
                                        statusFilterName = ProductStatusFilter.ALL.name
                                        stockFilterName = ProductStockFilter.ALL.name
                                        sortOrderName = ProductSortOrder.NAME_ASC.name
                                    } else {
                                        onAddProductClick()
                                    }
                                },
                                buttonTestTag = emptySpec.actionTestTag,
                                buttonLabel = emptySpec.actionLabel ?: "Tambah produk",
                                modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                            )
                        }
                    }
                )
            } else {
                OwnerDaftarProdukDataScreen(
                    summary = summary,
                    products = displayedProducts,
                    panelTitle = panelTitle,
                    sortLabel = "Urut: ${sortOrder.label}",
                    footerStatus = footerStatus,
                    hasMorePages = hasMorePages,
                    isSearchExpanded = isSearchExpanded,
                    searchQuery = uiState.searchQuery,
                    isFiltered = isFiltered,
                    onBack = navigateBack,
                    onOpenSearch = onOpenSearch,
                    onCloseSearch = onCloseSearch,
                    onSearchChanged = onSearchChanged,
                    onOpenFilter = onOpenFilter,
                    onAddProductClick = onAddProductClick,
                    onImportProductClick = onImportProductClick,
                    onBatchPrintClick = onBatchPrintClick,
                    onProductClick = onProductDetailClick,
                    onLoadMore = {
                        pendingLoadMorePage = (lastLoadedPage + 1).coerceAtLeast(2)
                        onLoadNextPage()
                    },
                    onRetryLoadMore = {
                        val retryPage = maxOf(pendingLoadMorePage, uiState.page, lastLoadedPage + 1).coerceAtLeast(2)
                        pendingLoadMorePage = retryPage
                        onRetryLoadMore(retryPage)
                    },
                    onNavSelect = ::handleNavSelect,
                    autoFocusSearch = autoFocusSearch
                )
            }
        }

        if (uiState.actionMessage != null || (accumulatedProducts.isNotEmpty() && !isLoadMoreError && uiState.errorMessage != null)) {
            val transientProductError = if (accumulatedProducts.isNotEmpty() && !isLoadMoreError) uiState.errorMessage else null
            val isProductRetryable = UserFacingErrorMapper.isNetworkOrServerMessage(transientProductError)
            TopFloatingCapsule(
                message = uiState.actionMessage,
                error = transientProductError,
                actionLabel = if (isProductRetryable) "Coba lagi" else null,
                onAction = if (isProductRetryable) onRefresh else null,
                onDismiss = onDismissMessage,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
                    .zIndex(99f)
            )
        }
    }

    if (showFilterPopup) {
        OwnerDaftarProdukFilterModal(
            availableCategories = uiState.availableCategories,
            selectedCategory = uiState.selectedCategory,
            selectedStatus = statusFilter,
            selectedStock = stockFilter,
            selectedSort = sortOrder,
            onDismiss = onDismissFilter,
            onApplyFilter = { category, status, stock, sort ->
                onCategorySelected(category)
                statusFilterName = status.name
                onStatusFilterChanged?.invoke(
                    when (status) {
                        ProductStatusFilter.ALL -> null
                        ProductStatusFilter.ACTIVE -> true
                        ProductStatusFilter.INACTIVE -> false
                    }
                )
                stockFilterName = stock.name
                sortOrderName = sort.name
                onDismissFilter()
            }
        )
    }
}

@Composable
internal fun OwnerDaftarProdukScreen(
    summary: OwnerProductSummaryUiState,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    centerPanelContent: Boolean,
    panelContent: @Composable (isTablet: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true,
    initialPhoneHeaderCollapsed: Boolean = false
) {
    OwnerCatalogEmptyScreen(
        title = "Daftar produk",
        headerBar = {
            OwnerDaftarProdukTopBar(
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                showCollapsedAddCta = false,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                onOpenFilter = onOpenFilter,
                onAddProductClick = {},
                autoFocusSearch = autoFocusSearch
            )
        },
        summaryStats = { isTablet -> ProductHeroKpi(summary = summary, isTablet = isTablet) },
        statsContent = { isTablet -> ProductBreakdownCard(summary = summary, isTablet = isTablet) },
        onNavSelect = onNavSelect,
        centerPanelContent = centerPanelContent,
        panelContent = panelContent,
        modifier = modifier.testTag("owner-product-screen"),
        activeNavDestination = DashboardNavDestination.STOK,
        initialPhoneHeaderCollapsed = initialPhoneHeaderCollapsed
    )
}

@Composable
internal fun OwnerDaftarProdukDataScreen(
    summary: OwnerProductSummaryUiState,
    products: List<ProductStock>,
    panelTitle: String,
    sortLabel: String,
    footerStatus: PelangganFooterStatus,
    hasMorePages: Boolean,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onAddProductClick: () -> Unit,
    onImportProductClick: () -> Unit,
    onBatchPrintClick: () -> Unit,
    onProductClick: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true,
    listState: LazyListState = rememberLazyListState(),
    initialPhoneHeaderCollapsed: Boolean = false
) {
    OwnerSecondaryLazyListScaffold(
        title = "Daftar produk",
        items = products,
        itemKey = { it.productId },
        footerStatus = footerStatus,
        hasMorePages = hasMorePages,
        listTestTag = "owner-product-lazy-list",
        topBar = {
            OwnerDaftarProdukTopBar(
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                showCollapsedAddCta = false,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                onOpenFilter = onOpenFilter,
                onAddProductClick = onAddProductClick,
                autoFocusSearch = autoFocusSearch
            )
        },
        summaryContent = { isTablet -> ProductHeroKpi(summary = summary, isTablet = isTablet) },
        statsContent = { isTablet -> ProductBreakdownCard(summary = summary, isTablet = isTablet) },
        tabletTopSheetHeader = {
            ProductListTopActions(
                onAddProductClick = onAddProductClick,
                onBatchPrintClick = onBatchPrintClick,
                onImportProductClick = onImportProductClick
            )
            Spacer(modifier = Modifier.height(20.dp))
        },
        sectionHeaderContent = { isTablet ->
            OwnerSecondarySectionHeaderRow(
                sectionTitle = panelTitle,
                sortLabel = sortLabel,
                sortTestTag = "product-sort-label",
                isTablet = isTablet
            )
        },
        itemContent = { product, dotBorderColor ->
            ProductListRow(
                product = product,
                onClick = { onProductClick(product.productId) },
                dotBorderColor = dotBorderColor
            )
        },
        footerContent = {
            ListFooterState(
                status = footerStatus,
                onRetry = onRetryLoadMore,
                loadingText = "Memuat produk lainnya\u2026",
                endText = "Semua produk sudah ditampilkan",
                footerTestTag = "product-list-footer",
                retryTestTag = "product-footer-retry"
            )
        },
        onLoadMore = onLoadMore,
        onNavSelect = onNavSelect,
        activeNavDestination = DashboardNavDestination.STOK,
        listState = listState,
        initialPhoneHeaderCollapsed = initialPhoneHeaderCollapsed,
        dividerStartPadding = 60.dp,
        phoneFloatingActions = listOf(
            OwnerSpeedDialAction(
                label = "Impor CSV",
                icon = OwnerIcons.DocumentReport,
                onClick = onImportProductClick,
                testTag = "product-speed-dial-import"
            ),
            OwnerSpeedDialAction(
                label = "Label massal",
                icon = OwnerIcons.PriceTag,
                onClick = onBatchPrintClick,
                testTag = "product-speed-dial-batch-print"
            ),
            OwnerSpeedDialAction(
                label = "Tambah produk",
                icon = OwnerIcons.Plus,
                onClick = onAddProductClick,
                testTag = "product-speed-dial-add",
                isPrimary = true
            )
        ),
        showPhoneFloatingActions = !isSearchExpanded,
        phoneFloatingSpeedDialTestTag = "product-speed-dial-fab",
        phoneFloatingSpeedDialContentDescription = "Menu aksi produk",
        modifier = modifier.testTag("owner-product-screen")
    )
}

@Composable
private fun OwnerDaftarProdukTopBar(
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    showCollapsedAddCta: Boolean,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onAddProductClick: () -> Unit,
    autoFocusSearch: Boolean
) {
    OwnerSecondaryTopBar(
        title = "Daftar produk",
        isSearchExpanded = isSearchExpanded,
        searchQuery = searchQuery,
        isFiltered = isFiltered,
        showCollapsedAddCta = showCollapsedAddCta,
        onBack = onBack,
        onOpenSearch = onOpenSearch,
        onCloseSearch = onCloseSearch,
        onSearchChanged = onSearchChanged,
        autoFocusSearch = autoFocusSearch,
        backTestTag = "product-back-btn",
        searchTestTag = "product-toggle-search",
        filterTestTag = "product-open-filters",
        searchBackTestTag = "product-search-back",
        searchInputTestTag = "product-search-input",
        searchClearTestTag = "product-search-clear",
        searchPlaceholder = "Cari nama atau SKU...",
        searchContentDescription = "Cari produk",
        filterContentDescription = "Filter produk",
        onOpenFilter = onOpenFilter,
        collapsedAddTestTag = "product-collapsed-cta",
        collapsedAddContentDescription = "Tambah produk",
        onAddClick = onAddProductClick
    )
}

@Composable
private fun ProductHeroKpi(
    summary: OwnerProductSummaryUiState,
    isTablet: Boolean = false
) {
    OwnerSecondaryHeroSummary(
        label = "Total produk",
        totalCount = summary.totalProducts,
        unitLabel = "produk",
        totalCountTestTag = "product-total-count",
        isTablet = isTablet
    )
}

@Composable
private fun ProductBreakdownCard(
    summary: OwnerProductSummaryUiState,
    isTablet: Boolean = false
) {
    val hasLowStock = summary.lowStockCount > 0
    val statsItems = remember(
        summary.activeCount,
        summary.lowStockCount,
        summary.categoryCount,
        hasLowStock
    ) {
        listOf(
            GreenHeaderStatSpec(
                label = "Aktif",
                value = "${summary.activeCount} item",
                testTag = "product-summary-active"
            ),
            GreenHeaderStatSpec(
                label = "Perlu restok",
                value = "${summary.lowStockCount} item",
                valueColor = if (hasLowStock) ProductWarningHeroText else OnBrand,
                testTag = "product-summary-low-stock"
            ),
            GreenHeaderStatSpec(
                label = "Kategori",
                value = "${summary.categoryCount} jenis",
                testTag = "product-summary-categories"
            )
        )
    }

    GreenHeaderStatsCard(
        items = statsItems,
        verticalPadding = if (isTablet) 14.dp else 16.dp,
        columnHorizontalPadding = 12.dp
    )
}

@Composable
internal fun ProductSummaryHero(
    summary: OwnerProductSummaryUiState,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    Column(modifier = modifier.fillMaxWidth()) {
        ProductHeroKpi(summary = summary, isTablet = isTablet)
        Spacer(modifier = Modifier.height(20.dp))
        ProductBreakdownCard(summary = summary, isTablet = isTablet)
    }
}

@Composable
private fun ProductListTopActions(
    onAddProductClick: () -> Unit,
    onBatchPrintClick: () -> Unit,
    onImportProductClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        OwnerSecondaryPrimaryAddButton(
            onClick = onAddProductClick,
            testTag = "product-add",
            label = "Tambah produk"
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ProductSecondaryActionButton(
                label = "Label massal",
                icon = OwnerIcons.PriceTag,
                onClick = onBatchPrintClick,
                testTag = "product-batch-print",
                modifier = Modifier.weight(1f)
            )
            ProductSecondaryActionButton(
                label = "Impor CSV",
                icon = OwnerIcons.DocumentReport,
                onClick = onImportProductClick,
                testTag = "product-import",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ProductSecondaryActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceWhite)
            .border(1.dp, OwnerBorder, RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OwnerVectorIcon(
            imageVector = icon,
            tint = OwnerTextPrimary,
            size = 18.dp
        )
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerTextPrimary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.cssLineBoxHeight(20.dp)
        )
    }
}

@Immutable
private data class ProductRowStatusLabelSpec(
    val label: String,
    val color: Color,
    val showStockQuantity: Boolean
)

private fun resolveProductRowStatusLabel(
    isActive: Boolean,
    isOutOfStock: Boolean,
    isLowStock: Boolean,
    quantity: BigDecimal
): ProductRowStatusLabelSpec? = when {
    !isActive -> ProductRowStatusLabelSpec(
        label = "Nonaktif",
        color = Muted,
        showStockQuantity = quantity.compareTo(BigDecimal.ZERO) > 0
    )
    isOutOfStock -> ProductRowStatusLabelSpec(
        label = "Stok habis",
        color = FieldErrorColor,
        showStockQuantity = quantity.compareTo(BigDecimal.ZERO) < 0
    )
    isLowStock -> ProductRowStatusLabelSpec(
        label = "Restok",
        color = OwnerAmberInk,
        showStockQuantity = true
    )
    else -> null
}

@Composable
internal fun ProductListRow(
    product: ProductStock,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dotBorderColor: Color = SurfaceWhite
) {
    val isOutOfStock = product.isActive && product.quantity.compareTo(BigDecimal.ZERO) <= 0
    val isLowStock = product.isActive && !isOutOfStock && product.quantity <= product.minStock
    val dotColor = when {
        !product.isActive -> OwnerHistoryVoidedDotColor
        isOutOfStock -> ProductOutOfStockDotColor
        isLowStock -> OwnerHistoryAmberDotColor
        else -> OwnerHistoryLunasDotColor
    }
    val statusDescription = when {
        !product.isActive -> "Nonaktif"
        isOutOfStock -> "Stok habis"
        isLowStock -> "Perlu restok"
        else -> "Aktif"
    }
    val statusSpec = remember(product.isActive, isOutOfStock, isLowStock, product.quantity) {
        resolveProductRowStatusLabel(
            isActive = product.isActive,
            isOutOfStock = isOutOfStock,
            isLowStock = isLowStock,
            quantity = product.quantity
        )
    }
    val skuLabel = product.sku.trim().ifEmpty { "Tanpa SKU" }
    val categoryLabel = product.categoryName.trim().ifEmpty { "Tanpa kategori" }
    val subtitleText = "$skuLabel \u00B7 $categoryLabel"
    val priceLabel = remember(product.priceRetail) { formatRupiahWhole(product.priceRetail) }
    val stockLabel = remember(product.quantity, product.unitName) {
        val qtyText = formatProductQtyDisplay(product.quantity)
        val unitText = product.unitName.trim()
        if (unitText.isEmpty()) qtyText else "$qtyText $unitText"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 16.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "${product.productName}, $skuLabel, $categoryLabel, $statusDescription, $priceLabel, stok $stockLabel"
            }
            .testTag("product-row-${product.productId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OwnerProductThumbnail(
            productId = product.productId,
            photoUrl = product.photoUrl,
            productName = product.productName,
            isActive = product.isActive,
            iconTint = when {
                !product.isActive -> Muted
                isOutOfStock -> FieldErrorColor
                isLowStock -> OwnerAmberInk
                else -> Brand
            },
            dotColor = dotColor,
            statusDescription = statusDescription,
            dotBorderColor = dotBorderColor
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = product.productName,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (product.isActive) Ink else Muted
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Text(
                    text = priceLabel,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (product.isActive) Ink else Muted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    modifier = Modifier.cssLineBoxHeight(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = subtitleText,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .cssLineBoxHeight(18.dp)
                        .testTag("product-subtitle-${product.productId}")
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    if (statusSpec != null) {
                        Text(
                            text = statusSpec.label,
                            style = ownerTextStyle(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = statusSpec.color
                            ),
                            maxLines = 1,
                            modifier = Modifier
                                .cssLineBoxHeight(18.dp)
                                .testTag("product-status-label-${product.productId}")
                        )
                        if (statusSpec.showStockQuantity) {
                            Text(
                                text = " \u00B7 ",
                                style = ownerTextStyle(
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = Muted
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    if (statusSpec == null || statusSpec.showStockQuantity) {
                        Text(
                            text = stockLabel,
                            style = ownerTextStyle(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = if (isLowStock || isOutOfStock) FontWeight.SemiBold else FontWeight.Normal,
                                color = when {
                                    !product.isActive -> Muted
                                    isOutOfStock -> FieldErrorColor
                                    isLowStock -> OwnerAmberInk
                                    else -> Muted
                                },
                                tabularNumbers = true
                            ),
                            maxLines = 1,
                            modifier = Modifier
                                .cssLineBoxHeight(18.dp)
                                .testTag("product-stock-${product.productId}")
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Box(
            modifier = Modifier.size(20.dp),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.ChevronRight,
                tint = Muted,
                size = 20.dp
            )
        }
    }
}

@Composable
internal fun OwnerProductThumbnail(
    productId: String,
    photoUrl: String?,
    productName: String,
    isActive: Boolean,
    iconTint: Color,
    dotColor: Color,
    statusDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    cornerRadius: Dp = 12.dp,
    iconSize: Dp = 22.dp,
    showStatusDot: Boolean = true,
    dotBorderColor: Color = SurfaceWhite
) {
    // Standar katalog & POS memakai kotak bersudut tumpul (rounded square) agar kemasan produk
    // tidak terpotong seperti avatar lingkaran dan tetap sejajar saat memakai placeholder.
    val thumbShape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .testTag("product-thumbnail-$productId")
            .semantics { contentDescription = statusDescription }
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(thumbShape)
                .background(SurfaceWhite)
                .border(1.dp, OwnerBorder, thumbShape),
            contentAlignment = Alignment.Center
        ) {
            val fallbackIcon: @Composable () -> Unit = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ChipBg),
                    contentAlignment = Alignment.Center
                ) {
                    OwnerVectorIcon(
                        imageVector = OwnerIcons.Box,
                        tint = iconTint,
                        size = iconSize
                    )
                }
            }
            if (photoUrl.isNullOrBlank()) {
                fallbackIcon()
            } else {
                ProductPhotoThumbnail(
                    photoUrl = photoUrl,
                    imageSize = ImageSize.THUMB_SMALL,
                    contentDescription = productName,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(thumbShape)
                        .alpha(if (isActive) 1f else 0.55f),
                    fallback = fallbackIcon
                )
            }
        }

        if (showStatusDot) {
            OwnerHistoryStatusDot(
                color = dotColor,
                borderColor = dotBorderColor,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
            )
        }
    }
}

@Composable
internal fun OwnerCsvImportPreviewDialog(
    preview: ProductCsvPreview?,
    isImporting: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val confirmEnabled = !isImporting && preview != null && preview.invalidRows == 0 && preview.totalRows > 0

    com.tbterminal.app.ui.components.AppAlertDialog(
        title = "Preview Impor Produk",
        onDismiss = onDismiss,
        confirmText = if (isImporting) "Memproses..." else "Simpan atomik",
        onConfirm = onConfirm,
        dismissText = "Batal",
        confirmEnabled = confirmEnabled,
        isLoading = isImporting,
        dismissOnClickOutside = !isImporting,
        dialogTestTag = "owner-csv-import-dialog",
        dismissTestTag = "owner-csv-import-cancel",
        confirmTestTag = "owner-csv-import-confirm"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 260.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isImporting && preview == null) {
                Text(
                    text = "Memvalidasi CSV...",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted
                    )
                )
            } else if (preview != null) {
                Text(
                    text = "Total ${preview.totalRows} baris \u2022 ${preview.validRows} valid \u2022 ${preview.invalidRows} gagal",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    )
                )
                preview.rows.filter { !it.valid }.forEach { row ->
                    Text(
                        text = "Baris ${row.rowNumber} (${row.sku.ifBlank { "tanpa SKU" }}): ${row.errors.joinToString("; ")}",
                        style = ownerTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Normal,
                            color = FieldErrorColor
                        )
                    )
                }
            }
        }
    }
}

internal fun sampleReferenceOwnerProducts(): List<ProductStock> = listOf(
    ProductStock(
        productId = "p1",
        sku = "SMN-50",
        productName = "Semen Gresik 50kg",
        categoryName = "Semen & Perekat",
        unitName = "Zak",
        quantity = BigDecimal("48"),
        minStock = BigDecimal("10"),
        priceBuy = BigDecimal("54000"),
        priceRetail = BigDecimal("63000"),
        priceContractor = BigDecimal("60000"),
        discount = BigDecimal.ZERO,
        isActive = true
    ),
    ProductStock(
        productId = "p2",
        sku = "BSI-10",
        productName = "Besi Beton Ulir 10mm",
        categoryName = "Besi & Baja",
        unitName = "Btg",
        quantity = BigDecimal("4"),
        minStock = BigDecimal("15"),
        priceBuy = BigDecimal("72000"),
        priceRetail = BigDecimal("85000"),
        priceContractor = BigDecimal("81000"),
        discount = BigDecimal.ZERO,
        isActive = true
    ),
    ProductStock(
        productId = "p3",
        sku = "CAT-05",
        productName = "Cat Tembok Dulux 5kg",
        categoryName = "Cat & Pelapis",
        unitName = "Galon",
        quantity = BigDecimal("18"),
        minStock = BigDecimal("5"),
        priceBuy = BigDecimal("135000"),
        priceRetail = BigDecimal("160000"),
        priceContractor = BigDecimal("152000"),
        discount = BigDecimal.ZERO,
        isActive = true
    ),
    ProductStock(
        productId = "p4",
        sku = "PIP-03",
        productName = "Pipa PVC Wavin 3 Inch",
        categoryName = "Pipa & Sanitasi",
        unitName = "Btg",
        quantity = BigDecimal("2"),
        minStock = BigDecimal("12"),
        priceBuy = BigDecimal("68000"),
        priceRetail = BigDecimal("82000"),
        priceContractor = BigDecimal("78000"),
        discount = BigDecimal.ZERO,
        isActive = true
    ),
    ProductStock(
        productId = "p5",
        sku = "KRM-40",
        productName = "Keramik Lantai 40x40 Putih",
        categoryName = "Keramik & Granit",
        unitName = "Dus",
        quantity = BigDecimal("35"),
        minStock = BigDecimal("10"),
        priceBuy = BigDecimal("48000"),
        priceRetail = BigDecimal("58000"),
        priceContractor = BigDecimal("55000"),
        discount = BigDecimal.ZERO,
        isActive = true
    ),
    ProductStock(
        productId = "p6",
        sku = "TRP-09",
        productName = "Triplek Meranti 9mm",
        categoryName = "Kayu & Triplex",
        unitName = "Lbr",
        quantity = BigDecimal("0"),
        minStock = BigDecimal("5"),
        priceBuy = BigDecimal("92000"),
        priceRetail = BigDecimal("110000"),
        priceContractor = BigDecimal("105000"),
        discount = BigDecimal.ZERO,
        isActive = false
    )
)

@Preview(
    name = "Owner Daftar Produk - Ponsel (390x844)",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerDaftarProdukPhonePreview() {
    TbterminalappTheme {
        val sample = sampleReferenceOwnerProducts()
        val summary = computeOwnerProductSummary(
            displayedProducts = sample,
            totalLoadedSourceCount = sample.size,
            totalProductsFromServer = 128L,
            categoryCount = 12
        )
        OwnerDaftarProdukDataScreen(
            summary = summary,
            products = sample,
            panelTitle = "Semua produk",
            sortLabel = "Urut: Nama A\u2013Z",
            footerStatus = PelangganFooterStatus.END_OF_LIST,
            hasMorePages = false,
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onAddProductClick = {},
            onImportProductClick = {},
            onBatchPrintClick = {},
            onProductClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Owner Daftar Produk - Tablet (1024x768)",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerDaftarProdukTabletPreview() {
    TbterminalappTheme {
        val sample = sampleReferenceOwnerProducts()
        val summary = computeOwnerProductSummary(
            displayedProducts = sample,
            totalLoadedSourceCount = sample.size,
            totalProductsFromServer = 128L,
            categoryCount = 12
        )
        OwnerDaftarProdukDataScreen(
            summary = summary,
            products = sample,
            panelTitle = "Semua produk",
            sortLabel = "Urut: Nama A\u2013Z",
            footerStatus = PelangganFooterStatus.END_OF_LIST,
            hasMorePages = false,
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onAddProductClick = {},
            onImportProductClick = {},
            onBatchPrintClick = {},
            onProductClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}
