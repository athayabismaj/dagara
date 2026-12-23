package id.dagara.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import id.dagara.app.data.model.Product
import id.dagara.app.data.model.ProductPriceTier
import id.dagara.app.data.costing.ProductMargin
import id.dagara.app.data.model.ProductStock
import id.dagara.app.domain.pricing.PricingSettings
import id.dagara.app.ui.common.LocalProductTaxSettings
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.pricemanagement.ALL_PRICE_CATEGORIES
import id.dagara.app.ui.pricemanagement.PriceManagementUiState
import id.dagara.app.ui.pricemanagement.formatSignedMarginPercent
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerQuickActionSurface
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal
import java.math.RoundingMode

private val PriceWarningHeroText = Color(0xFFF7D78A)
private val PriceNegativeDotColor = Color(0xFFE11D48)

@Immutable
internal data class OwnerPriceSummaryUiState(
    val totalProducts: Long = 0L,
    val withHppCount: Int = 0,
    val withoutHppCount: Int = 0,
    val averageMarginPercent: Int? = null
)

@Immutable
internal data class OwnerPriceEmptySpec(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val showResetFilterAction: Boolean
)

internal fun computeOwnerPriceSummary(
    displayedProducts: List<ProductStock>,
    totalLoadedSourceCount: Int,
    totalProductsFromServer: Long,
    tax: PricingSettings = PricingSettings(),
): OwnerPriceSummaryUiState {
    val totalCount = when {
        displayedProducts.isEmpty() -> 0L
        displayedProducts.size < totalLoadedSourceCount -> displayedProducts.size.toLong()
        else -> totalProductsFromServer.coerceAtLeast(displayedProducts.size.toLong())
    }
    var withHpp = 0
    var withoutHpp = 0
    val margins = mutableListOf<BigDecimal>()

    displayedProducts.forEach { product ->
        if (product.priceBuy.compareTo(BigDecimal.ZERO) > 0) {
            withHpp++
            ProductMargin.ofRetail(product, tax).percent?.let(margins::add)
        } else {
            withoutHpp++
        }
    }

    val averageMargin = margins.takeIf { it.isNotEmpty() }
        ?.reduce(BigDecimal::add)
        ?.divide(BigDecimal(margins.size), 0, RoundingMode.HALF_UP)
        ?.toInt()

    return OwnerPriceSummaryUiState(
        totalProducts = totalCount,
        withHppCount = withHpp,
        withoutHppCount = withoutHpp,
        averageMarginPercent = averageMargin
    )
}

internal fun ownerPricePanelTitle(
    category: String,
    conditionFilter: PriceConditionFilter,
    promoFilter: PricePromoFilter
): String = when {
    category != ALL_PRICE_CATEGORIES -> category
    conditionFilter == PriceConditionFilter.NO_HPP -> "Tanpa HPP"
    conditionFilter == PriceConditionFilter.LOW_MARGIN -> "Margin < 10%"
    promoFilter == PricePromoFilter.HAS_DISCOUNT -> "Produk diskon"
    promoFilter == PricePromoFilter.HAS_TIERS -> "Harga grosir"
    else -> "Daftar harga"
}

internal fun ownerPriceEmptySpecFor(
    searchQuery: String,
    isFiltered: Boolean
): OwnerPriceEmptySpec {
    val trimmed = searchQuery.trim()
    return when {
        trimmed.isNotEmpty() -> OwnerPriceEmptySpec(
            title = "\"$trimmed\" tidak ditemukan",
            description = "Periksa ejaan nama atau SKU, lalu coba kata kunci lain.",
            icon = OwnerIcons.SearchNotFound,
            showResetFilterAction = false
        )
        isFiltered -> OwnerPriceEmptySpec(
            title = "Harga produk tidak ditemukan",
            description = "Tidak ada produk yang cocok dengan filter harga atau kategori saat ini.",
            icon = OwnerIcons.Search,
            showResetFilterAction = true
        )
        else -> OwnerPriceEmptySpec(
            title = "Belum ada produk",
            description = "Tambahkan produk terlebih dahulu agar harga jual, HPP, dan margin dapat diatur.",
            icon = OwnerIcons.PriceTag,
            showResetFilterAction = false
        )
    }
}

private fun ProductStock.withUpdatedPrices(updated: Product): ProductStock =
    if (productId == updated.id) {
        copy(
            priceBuy = updated.priceBuy,
            priceRetail = updated.priceRetail,
            priceContractor = updated.priceContractor,
            discount = updated.discount,
            priceTiers = updated.priceTiers
        )
    } else {
        this
    }

@Stable
internal class OwnerHargaProdukSessionState(
    initialProducts: List<ProductStock>,
    initialLastLoadedPage: Int,
    initialSearchQuery: String,
    val listState: LazyListState,
    conditionFilterState: MutableState<String>,
    promoFilterState: MutableState<String>,
    sortOrderState: MutableState<String>
) {
    var conditionFilterName by conditionFilterState
    var promoFilterName by promoFilterState
    var sortOrderName by sortOrderState
    var accumulatedProducts by mutableStateOf(initialProducts)
    var lastLoadedPage by mutableIntStateOf(initialLastLoadedPage)
    var lastSearchQuery by mutableStateOf(initialSearchQuery)
    var pendingLoadMorePage by mutableIntStateOf(0)
    var patchedById by mutableStateOf<Map<String, Product>>(emptyMap())
}

@Composable
internal fun rememberOwnerHargaProdukSessionState(
    uiState: PriceManagementUiState = PriceManagementUiState()
): OwnerHargaProdukSessionState {
    val listState = rememberLazyListState()
    val conditionFilterState = rememberSaveable { mutableStateOf(PriceConditionFilter.ALL.name) }
    val promoFilterState = rememberSaveable { mutableStateOf(PricePromoFilter.ALL.name) }
    val sortOrderState = rememberSaveable { mutableStateOf(PriceSortOrder.NAME_ASC.name) }
    return remember(listState, conditionFilterState, promoFilterState, sortOrderState) {
        val initialReady = !uiState.isLoading && uiState.error == null && uiState.currentPage <= 1
        OwnerHargaProdukSessionState(
            initialProducts = if (initialReady) uiState.products else emptyList(),
            initialLastLoadedPage = if (initialReady) 1 else 0,
            initialSearchQuery = uiState.searchQuery,
            listState = listState,
            conditionFilterState = conditionFilterState,
            promoFilterState = promoFilterState,
            sortOrderState = sortOrderState
        )
    }
}

/**
 * Route Owner untuk halaman Harga Produk dengan desain terpadu seperti 5 halaman utama Owner
 * & Daftar Produk: hero ringkasan margin/HPP, daftar terstruktur dengan infinite scroll,
 * pop-up filter harga, dan navigasi ke halaman terpisah Edit Harga.
 */
@Composable
internal fun OwnerHargaProdukRoute(
    uiState: PriceManagementUiState,
    isSearchExpanded: Boolean,
    showFilterPopup: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onDismissFilter: () -> Unit,
    onCategorySelected: (String) -> Unit,
    onProductClick: (ProductStock) -> Unit,
    onRefresh: () -> Unit,
    onLoadNextPage: () -> Unit,
    onRetryLoadMore: (Int) -> Unit,
    onBack: (() -> Unit)?,
    onStockClick: () -> Unit,
    onDashboardClick: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier,
    sessionState: OwnerHargaProdukSessionState = rememberOwnerHargaProdukSessionState(uiState),
    autoFocusSearch: Boolean = true
) {
    val (navigateBack, handleNavSelect) = rememberCatalogBackHandler(
        onBack = onBack,
        onStockClick = onStockClick,
        onDashboardClick = onDashboardClick,
        activeNavDestination = DashboardNavDestination.STOK
    )

    BackHandler(enabled = isSearchExpanded) { onCloseSearch() }
    BackHandler(enabled = !isSearchExpanded) { navigateBack() }

    val conditionFilter = remember(sessionState.conditionFilterName) {
        runCatching { PriceConditionFilter.valueOf(sessionState.conditionFilterName) }
            .getOrDefault(PriceConditionFilter.ALL)
    }
    val promoFilter = remember(sessionState.promoFilterName) {
        runCatching { PricePromoFilter.valueOf(sessionState.promoFilterName) }
            .getOrDefault(PricePromoFilter.ALL)
    }
    val sortOrder = remember(sessionState.sortOrderName) {
        runCatching { PriceSortOrder.valueOf(sessionState.sortOrderName) }
            .getOrDefault(PriceSortOrder.NAME_ASC)
    }

    LaunchedEffect(uiState.lastUpdatedProduct) {
        val updated = uiState.lastUpdatedProduct ?: return@LaunchedEffect
        sessionState.patchedById = sessionState.patchedById + (updated.id to updated)
        sessionState.accumulatedProducts = sessionState.accumulatedProducts.map { it.withUpdatedPrices(updated) }
    }

    LaunchedEffect(
        uiState.products,
        uiState.currentPage,
        uiState.isLoading,
        uiState.error,
        uiState.searchQuery
    ) {
        if (uiState.searchQuery != sessionState.lastSearchQuery && uiState.isLoading) {
            sessionState.accumulatedProducts = emptyList()
            sessionState.lastLoadedPage = 0
            sessionState.pendingLoadMorePage = 0
            sessionState.lastSearchQuery = uiState.searchQuery
        }
        val dialogClosedError = uiState.selectedProductStock == null && uiState.error != null
        if (!uiState.isLoading && !dialogClosedError) {
            sessionState.lastSearchQuery = uiState.searchQuery
            sessionState.pendingLoadMorePage = 0
            if (uiState.currentPage <= 1) {
                val refreshedIds = uiState.products.mapTo(HashSet()) { it.productId }
                sessionState.patchedById = sessionState.patchedById.filterKeys { it !in refreshedIds }
                sessionState.accumulatedProducts = uiState.products.map { item ->
                    sessionState.patchedById[item.productId]?.let { item.withUpdatedPrices(it) } ?: item
                }
                sessionState.lastLoadedPage = 1
            } else if (uiState.currentPage > sessionState.lastLoadedPage) {
                val existingIds = sessionState.accumulatedProducts.mapTo(HashSet()) { it.productId }
                val mergedNew = uiState.products
                    .filter { it.productId !in existingIds }
                    .map { item -> sessionState.patchedById[item.productId]?.let { item.withUpdatedPrices(it) } ?: item }
                sessionState.accumulatedProducts = sessionState.accumulatedProducts + mergedNew
                sessionState.lastLoadedPage = uiState.currentPage
            } else if (uiState.currentPage == sessionState.lastLoadedPage) {
                val updatedById = uiState.products.associateBy { it.productId }
                sessionState.accumulatedProducts = sessionState.accumulatedProducts.map { existing ->
                    val fresh = updatedById[existing.productId] ?: existing
                    sessionState.patchedById[fresh.productId]?.let { fresh.withUpdatedPrices(it) } ?: fresh
                }
            }
        }
    }

    val isFiltered = uiState.selectedCategory != ALL_PRICE_CATEGORIES ||
        conditionFilter != PriceConditionFilter.ALL ||
        promoFilter != PricePromoFilter.ALL ||
        sortOrder != PriceSortOrder.NAME_ASC

    val taxSettings = LocalProductTaxSettings.current
    val displayedProducts = remember(
        sessionState.accumulatedProducts,
        uiState.searchQuery,
        uiState.selectedCategory,
        conditionFilter,
        promoFilter,
        sortOrder,
        taxSettings
    ) {
        filterAndSortOwnerPriceProducts(
            products = sessionState.accumulatedProducts,
            searchQuery = uiState.searchQuery,
            category = uiState.selectedCategory,
            conditionFilter = conditionFilter,
            promoFilter = promoFilter,
            sortOrder = sortOrder,
            tax = taxSettings
        )
    }

    val hasMorePages = uiState.currentPage < uiState.totalPages

    LaunchedEffect(
        displayedProducts.size,
        sessionState.accumulatedProducts.size,
        hasMorePages,
        uiState.isLoading,
        uiState.error
    ) {
        if (sessionState.accumulatedProducts.isNotEmpty() &&
            displayedProducts.isEmpty() &&
            hasMorePages &&
            !uiState.isLoading &&
            uiState.error == null
        ) {
            sessionState.pendingLoadMorePage = (sessionState.lastLoadedPage + 1).coerceAtLeast(2)
            onLoadNextPage()
        }
    }

    val isLoadingNextPage = uiState.isLoading &&
        (sessionState.pendingLoadMorePage > sessionState.lastLoadedPage ||
            uiState.currentPage > sessionState.lastLoadedPage)
    val isLoadMoreError = uiState.error != null &&
        uiState.selectedProductStock == null &&
        sessionState.accumulatedProducts.isNotEmpty() &&
        !uiState.isLoading &&
        (sessionState.pendingLoadMorePage > sessionState.lastLoadedPage ||
            uiState.currentPage > sessionState.lastLoadedPage)
    val footerStatus = when {
        sessionState.accumulatedProducts.isEmpty() -> PelangganFooterStatus.NONE
        isLoadingNextPage -> PelangganFooterStatus.LOADING
        isLoadMoreError -> PelangganFooterStatus.ERROR
        !hasMorePages -> PelangganFooterStatus.END_OF_LIST
        else -> PelangganFooterStatus.NONE
    }

    val summary = remember(displayedProducts, sessionState.accumulatedProducts.size, uiState.totalProducts, taxSettings) {
        computeOwnerPriceSummary(
            displayedProducts = displayedProducts,
            totalLoadedSourceCount = sessionState.accumulatedProducts.size,
            totalProductsFromServer = uiState.totalProducts,
            tax = taxSettings
        )
    }

    val panelTitle = remember(uiState.selectedCategory, conditionFilter, promoFilter) {
        ownerPricePanelTitle(
            category = uiState.selectedCategory,
            conditionFilter = conditionFilter,
            promoFilter = promoFilter
        )
    }
    val emptySpec = remember(uiState.searchQuery, isFiltered) {
        ownerPriceEmptySpecFor(searchQuery = uiState.searchQuery, isFiltered = isFiltered)
    }

    val isInitialLoading = uiState.isLoading && sessionState.accumulatedProducts.isEmpty()
    val isWaitingAutoFilterPage = sessionState.accumulatedProducts.isNotEmpty() &&
        displayedProducts.isEmpty() &&
        hasMorePages &&
        uiState.error == null
    val isInitialError = uiState.error != null &&
        uiState.selectedProductStock == null &&
        sessionState.accumulatedProducts.isEmpty() &&
        !uiState.isLoading
    val showEmptyState = !isInitialLoading && !isWaitingAutoFilterPage && !isInitialError && displayedProducts.isEmpty()

    val transientError = if (uiState.selectedProductStock == null &&
        sessionState.accumulatedProducts.isNotEmpty() &&
        !isLoadMoreError
    ) {
        uiState.error
    } else {
        null
    }

    Box(modifier = modifier.fillMaxSize()) {
        RefreshableContent(
            isRefreshing = uiState.isLoading && !isLoadingNextPage && sessionState.accumulatedProducts.isNotEmpty(),
            onRefresh = {
                sessionState.pendingLoadMorePage = 0
                sessionState.patchedById = emptyMap()
                onRefresh()
            },
            modifier = Modifier.fillMaxSize()
        ) {
            if (isInitialLoading || isWaitingAutoFilterPage || isInitialError || showEmptyState) {
                OwnerHargaProdukEmptyScreen(
                    summary = summary,
                    isSearchExpanded = isSearchExpanded,
                    searchQuery = uiState.searchQuery,
                    isFiltered = isFiltered,
                    onBack = navigateBack,
                    onOpenSearch = onOpenSearch,
                    onCloseSearch = onCloseSearch,
                    onSearchChanged = onSearchChanged,
                    onOpenFilter = onOpenFilter,
                    onNavSelect = handleNavSelect,
                    centerPanelContent = isInitialError || showEmptyState,
                    autoFocusSearch = autoFocusSearch,
                    panelContent = { isTablet ->
                        when {
                            isInitialLoading || isWaitingAutoFilterPage ->
                                OwnerHistoryLoadingSkeleton(
                                    compact = !isTablet,
                                    modifier = Modifier.testTag("price-skeleton")
                                )
                            isInitialError -> CatalogErrorPanel(
                                message = uiState.error ?: "Daftar harga gagal dimuat.",
                                retryTestTag = "price-error-retry",
                                onRetry = onRefresh
                            )
                            else -> EmptyState(
                                icon = emptySpec.icon,
                                iconContainerColor = OwnerQuickActionSurface,
                                iconTint = OwnerTextMuted,
                                title = emptySpec.title,
                                description = emptySpec.description,
                                showAddButton = emptySpec.showResetFilterAction,
                                onAddCustomerClick = {
                                    onCategorySelected(ALL_PRICE_CATEGORIES)
                                    sessionState.conditionFilterName = PriceConditionFilter.ALL.name
                                    sessionState.promoFilterName = PricePromoFilter.ALL.name
                                    sessionState.sortOrderName = PriceSortOrder.NAME_ASC.name
                                },
                                buttonTestTag = "price-empty-reset-filter",
                                buttonLabel = "Reset filter",
                                modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                            )
                        }
                    }
                )
            } else {
                OwnerHargaProdukDataScreen(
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
                    onProductClick = onProductClick,
                    onLoadMore = {
                        sessionState.pendingLoadMorePage = (sessionState.lastLoadedPage + 1).coerceAtLeast(2)
                        onLoadNextPage()
                    },
                    onRetryLoadMore = {
                        val retryPage = maxOf(
                            sessionState.pendingLoadMorePage,
                            uiState.currentPage,
                            sessionState.lastLoadedPage + 1
                        ).coerceAtLeast(2)
                        sessionState.pendingLoadMorePage = retryPage
                        onRetryLoadMore(retryPage)
                    },
                    onNavSelect = handleNavSelect,
                    autoFocusSearch = autoFocusSearch,
                    listState = sessionState.listState
                )
            }
        }

        if (uiState.actionMessage != null || transientError != null) {
            TopFloatingCapsule(
                message = uiState.actionMessage,
                error = transientError,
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
        OwnerHargaProdukFilterModal(
            availableCategories = uiState.availableCategories,
            selectedCategory = uiState.selectedCategory,
            selectedCondition = conditionFilter,
            selectedPromo = promoFilter,
            selectedSort = sortOrder,
            onDismiss = onDismissFilter,
            onApplyFilter = { category, condition, promo, sort ->
                onCategorySelected(category)
                sessionState.conditionFilterName = condition.name
                sessionState.promoFilterName = promo.name
                sessionState.sortOrderName = sort.name
                onDismissFilter()
            }
        )
    }
}

@Composable
internal fun OwnerHargaProdukEmptyScreen(
    summary: OwnerPriceSummaryUiState,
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
        title = "Harga produk",
        headerBar = {
            OwnerHargaProdukTopBar(
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                onOpenFilter = onOpenFilter,
                autoFocusSearch = autoFocusSearch
            )
        },
        summaryStats = { isTablet -> PriceHeroKpi(summary = summary, isTablet = isTablet) },
        statsContent = { isTablet -> PriceBreakdownCard(summary = summary, isTablet = isTablet) },
        onNavSelect = onNavSelect,
        centerPanelContent = centerPanelContent,
        panelContent = panelContent,
        modifier = modifier.testTag("owner-price-screen"),
        activeNavDestination = DashboardNavDestination.STOK,
        initialPhoneHeaderCollapsed = initialPhoneHeaderCollapsed
    )
}

@Composable
internal fun OwnerHargaProdukDataScreen(
    summary: OwnerPriceSummaryUiState,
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
    onProductClick: (ProductStock) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true,
    listState: LazyListState = rememberLazyListState(),
    initialPhoneHeaderCollapsed: Boolean = false
) {
    OwnerSecondaryLazyListScaffold(
        title = "Harga produk",
        items = products,
        itemKey = { it.productId },
        footerStatus = footerStatus,
        hasMorePages = hasMorePages,
        listTestTag = "owner-price-lazy-list",
        topBar = { _ ->
            OwnerHargaProdukTopBar(
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                onOpenFilter = onOpenFilter,
                autoFocusSearch = autoFocusSearch
            )
        },
        summaryContent = { isTablet -> PriceHeroKpi(summary = summary, isTablet = isTablet) },
        statsContent = { isTablet -> PriceBreakdownCard(summary = summary, isTablet = isTablet) },
        sectionHeaderContent = { isTablet ->
            OwnerSecondarySectionHeaderRow(
                sectionTitle = panelTitle,
                sortLabel = sortLabel,
                sortTestTag = "price-sort-label",
                isTablet = isTablet
            )
        },
        itemContent = { product, dotBorderColor ->
            OwnerHargaProdukRow(
                product = product,
                onClick = { onProductClick(product) },
                dotBorderColor = dotBorderColor
            )
        },
        footerContent = {
            ListFooterState(
                status = footerStatus,
                onRetry = onRetryLoadMore,
                loadingText = "Memuat daftar harga lainnya\u2026",
                endText = "Semua harga produk sudah ditampilkan",
                footerTestTag = "price-list-footer",
                retryTestTag = "price-footer-retry"
            )
        },
        onLoadMore = onLoadMore,
        onNavSelect = onNavSelect,
        activeNavDestination = DashboardNavDestination.STOK,
        listState = listState,
        initialPhoneHeaderCollapsed = initialPhoneHeaderCollapsed,
        dividerStartPadding = 60.dp,
        modifier = modifier.testTag("owner-price-screen")
    )
}

@Composable
private fun OwnerHargaProdukTopBar(
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    autoFocusSearch: Boolean
) {
    OwnerSecondaryTopBar(
        title = "Harga produk",
        isSearchExpanded = isSearchExpanded,
        searchQuery = searchQuery,
        isFiltered = isFiltered,
        showCollapsedAddCta = false,
        onBack = onBack,
        onOpenSearch = onOpenSearch,
        onCloseSearch = onCloseSearch,
        onSearchChanged = onSearchChanged,
        autoFocusSearch = autoFocusSearch,
        backTestTag = "price-back-btn",
        searchTestTag = "price-toggle-search",
        filterTestTag = "price-open-filters",
        searchBackTestTag = "price-search-back",
        searchInputTestTag = "price-product-search",
        searchClearTestTag = "price-search-clear",
        searchPlaceholder = "Cari nama atau SKU...",
        searchContentDescription = "Cari produk",
        filterContentDescription = "Filter harga",
        onOpenFilter = onOpenFilter
    )
}

@Composable
private fun PriceHeroKpi(
    summary: OwnerPriceSummaryUiState,
    isTablet: Boolean = false
) {
    OwnerSecondaryHeroSummary(
        label = "Total produk",
        totalCount = summary.totalProducts,
        unitLabel = "produk",
        totalCountTestTag = "price-total-count",
        isTablet = isTablet
    )
}

@Composable
private fun PriceBreakdownCard(
    summary: OwnerPriceSummaryUiState,
    isTablet: Boolean = false
) {
    val hasWithoutHpp = summary.withoutHppCount > 0
    val avgMarginText = summary.averageMarginPercent?.let(::formatSignedMarginPercent) ?: "\u2014"
    val avgColor = when {
        summary.averageMarginPercent == null -> OnBrand
        summary.averageMarginPercent <= 0 -> PriceWarningHeroText
        else -> OnBrand
    }

    val statsItems = remember(
        summary.withHppCount,
        summary.withoutHppCount,
        hasWithoutHpp,
        avgMarginText,
        avgColor
    ) {
        listOf(
            GreenHeaderStatSpec(
                label = "HPP terisi",
                value = "${summary.withHppCount} item",
                testTag = "price-summary-with-hpp"
            ),
            GreenHeaderStatSpec(
                label = "Tanpa HPP",
                value = "${summary.withoutHppCount} item",
                valueColor = if (hasWithoutHpp) PriceWarningHeroText else OnBrand,
                testTag = "price-summary-without-hpp"
            ),
            GreenHeaderStatSpec(
                label = "Margin rata\u00B2",
                value = avgMarginText,
                valueColor = avgColor,
                testTag = "price-summary-avg-margin"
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
internal fun PriceSummaryHero(
    summary: OwnerPriceSummaryUiState,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    Column(modifier = modifier.fillMaxWidth()) {
        PriceHeroKpi(summary = summary, isTablet = isTablet)
        Spacer(modifier = Modifier.height(20.dp))
        PriceBreakdownCard(summary = summary, isTablet = isTablet)
    }
}

@Composable
internal fun OwnerHargaProdukRow(
    product: ProductStock,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dotBorderColor: Color = SurfaceWhite
) {
    val margin = ProductMargin.ofRetail(product, LocalProductTaxSettings.current)
    val marginPct = margin.roundedPercent
    val hasHpp = margin.hasCost
    val isNegativeMargin = margin.isLoss
    val isThinMargin = margin.isLow

    val dotColor = when {
        !product.isActive -> OwnerHistoryVoidedDotColor
        isNegativeMargin -> PriceNegativeDotColor
        !hasHpp || isThinMargin -> OwnerHistoryAmberDotColor
        else -> OwnerHistoryLunasDotColor
    }
    val statusDescription = when {
        !product.isActive -> "Nonaktif"
        isNegativeMargin -> "Margin negatif"
        !hasHpp -> "Tanpa HPP"
        isThinMargin -> "Margin tipis"
        else -> "Margin sehat"
    }

    val skuLabel = product.sku.trim().ifEmpty { "Tanpa SKU" }
    val categoryLabel = product.categoryName.trim().ifEmpty { "Tanpa kategori" }
    val retailPriceLabel = remember(product.priceRetail) { formatRupiahWhole(product.priceRetail) }
    val buyPriceLabel = remember(product.priceBuy) {
        if (product.priceBuy.compareTo(BigDecimal.ZERO) > 0) {
            formatRupiahWhole(product.priceBuy)
        } else {
            "Belum diisi"
        }
    }
    val contractorPriceLabel = remember(product.priceContractor) {
        if (product.priceContractor.compareTo(BigDecimal.ZERO) > 0) {
            formatRupiahWhole(product.priceContractor)
        } else {
            "\u2014"
        }
    }

    val promoLabel: String
    val promoValue: String
    val promoColor: Color
    val hasDiscount = product.discount.compareTo(BigDecimal.ZERO) > 0
    val hasTiers = product.priceTiers.isNotEmpty()
    when {
        hasTiers && hasDiscount -> {
            promoLabel = "Grosir & diskon"
            promoValue = "${product.priceTiers.size}t \u00B7 -${formatRupiahWhole(product.discount)}"
            promoColor = Brand
        }
        hasTiers -> {
            promoLabel = "Harga grosir"
            promoValue = "${product.priceTiers.size} tingkat"
            promoColor = Brand
        }
        hasDiscount -> {
            promoLabel = "Diskon"
            promoValue = "-${formatRupiahWhole(product.discount)}"
            promoColor = FieldErrorColor
        }
        else -> {
            promoLabel = "Diskon"
            promoValue = "\u2014"
            promoColor = Muted
        }
    }

    val marginLabel = when {
        marginPct == null -> "Margin \u2014"
        else -> "Margin ${formatSignedMarginPercent(marginPct)}"
    }
    val marginColor = when {
        !hasHpp -> Muted
        isNegativeMargin -> FieldErrorColor
        isThinMargin -> OwnerAmberInk
        else -> Brand
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 16.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "${product.productName}, $skuLabel, $categoryLabel, $retailPriceLabel, $marginLabel, beli $buyPriceLabel, kontraktor $contractorPriceLabel"
            }
            .testTag("price-product-card-${product.productId}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OwnerProductThumbnail(
                productId = product.productId,
                photoUrl = product.photoUrl,
                productName = product.productName,
                isActive = product.isActive,
                iconTint = if (product.isActive) Brand else Muted,
                dotColor = dotColor,
                statusDescription = statusDescription,
                size = 48.dp,
                cornerRadius = 12.dp,
                iconSize = 22.dp,
                showStatusDot = true,
                dotBorderColor = dotBorderColor
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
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
                        text = retailPriceLabel,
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
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$skuLabel \u00B7 $categoryLabel",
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
                    )

                    Text(
                        text = marginLabel,
                        style = ownerTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = if (hasHpp) FontWeight.SemiBold else FontWeight.Normal,
                            color = marginColor,
                            tabularNumbers = true
                        ),
                        maxLines = 1,
                        modifier = Modifier.cssLineBoxHeight(18.dp)
                    )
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 60.dp, end = 28.dp)
                .testTag("price-product-specs-${product.productId}")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                PriceSpecColumn(
                    label = "Harga beli",
                    value = buyPriceLabel,
                    valueColor = if (hasHpp) Ink else OwnerAmberInk,
                    valueWeight = if (hasHpp) FontWeight.Medium else FontWeight.SemiBold,
                    alignment = Alignment.Start,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("price-spec-buy-${product.productId}")
                )
                PriceSpecColumn(
                    label = "Kontraktor",
                    value = contractorPriceLabel,
                    valueColor = if (product.priceContractor.compareTo(BigDecimal.ZERO) > 0) Ink else Muted,
                    valueWeight = FontWeight.Medium,
                    alignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("price-spec-contractor-${product.productId}")
                )
                PriceSpecColumn(
                    label = promoLabel,
                    value = promoValue,
                    valueColor = promoColor,
                    valueWeight = if (hasTiers || hasDiscount) FontWeight.SemiBold else FontWeight.Normal,
                    alignment = Alignment.End,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("price-spec-promo-${product.productId}")
                )
            }
        }
    }
}

@Composable
private fun PriceSpecColumn(
    label: String,
    value: String,
    valueColor: Color,
    valueWeight: FontWeight,
    modifier: Modifier = Modifier,
    alignment: Alignment.Horizontal = Alignment.Start
) {
    Column(
        modifier = modifier,
        horizontalAlignment = alignment
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.cssLineBoxHeight(16.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = valueWeight,
                color = valueColor,
                tabularNumbers = true
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.cssLineBoxHeight(18.dp)
        )
    }
}

internal fun sampleReferenceOwnerPriceProducts(): List<ProductStock> =
    sampleReferenceOwnerProducts().mapIndexed { index, stock ->
        when (index) {
            0 -> stock.copy(
                priceTiers = listOf(
                    ProductPriceTier(minQty = BigDecimal("20"), unitPrice = BigDecimal("59000")),
                    ProductPriceTier(minQty = BigDecimal("50"), unitPrice = BigDecimal("57000"))
                )
            )
            2 -> stock.copy(discount = BigDecimal("5000"))
            4 -> stock.copy(priceBuy = BigDecimal.ZERO)
            else -> stock
        }
    }

@Preview(
    name = "Owner Harga Produk - Ponsel (390x844)",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerHargaProdukPhonePreview() {
    DagaraTheme {
        val sample = sampleReferenceOwnerPriceProducts()
        val summary = computeOwnerPriceSummary(
            displayedProducts = sample,
            totalLoadedSourceCount = sample.size,
            totalProductsFromServer = 128L
        )
        OwnerHargaProdukDataScreen(
            summary = summary,
            products = sample,
            panelTitle = "Daftar harga",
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
            onProductClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Owner Harga Produk - Tablet (1024x768)",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerHargaProdukTabletPreview() {
    DagaraTheme {
        val sample = sampleReferenceOwnerPriceProducts()
        val summary = computeOwnerPriceSummary(
            displayedProducts = sample,
            totalLoadedSourceCount = sample.size,
            totalProductsFromServer = 128L
        )
        OwnerHargaProdukDataScreen(
            summary = summary,
            products = sample,
            panelTitle = "Daftar harga",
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
            onProductClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}
