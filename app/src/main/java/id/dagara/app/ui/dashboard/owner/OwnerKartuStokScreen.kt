package id.dagara.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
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
import id.dagara.app.data.model.ProductStock
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.stockreport.StockMovementPeriod
import id.dagara.app.ui.stockreport.StockReportUiState
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerQuickActionSurface
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal

internal val StockCardWarningHeroText = Color(0xFFF7D78A)
internal val StockCardOutOfStockDotColor = Color(0xFFE11D48)

@Immutable
internal data class OwnerStockCardSummaryUiState(
    val totalProducts: Long = 0L,
    val totalStockValue: BigDecimal = BigDecimal.ZERO,
    val lowStockCount: Int = 0,
    val outOfStockCount: Int = 0
)

@Immutable
internal data class OwnerStockCardEmptySpec(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val showResetFilterAction: Boolean
)

internal fun computeOwnerStockCardSummary(
    displayedStocks: List<ProductStock>,
    totalLoadedSourceCount: Int,
    totalProductsFromServer: Long
): OwnerStockCardSummaryUiState {
    val totalCount = when {
        displayedStocks.isEmpty() -> 0L
        displayedStocks.size < totalLoadedSourceCount -> displayedStocks.size.toLong()
        else -> totalProductsFromServer.coerceAtLeast(displayedStocks.size.toLong())
    }
    var stockValue = BigDecimal.ZERO
    var lowCount = 0
    var outCount = 0

    displayedStocks.forEach { stock ->
        val positiveQty = stock.quantity.coerceAtLeast(BigDecimal.ZERO)
        stockValue = stockValue.add(positiveQty.multiply(stock.priceBuy))
        if (stock.isActive) {
            if (stock.quantity.compareTo(BigDecimal.ZERO) <= 0) {
                outCount++
            } else if (stock.quantity <= stock.minStock) {
                lowCount++
            }
        }
    }

    return OwnerStockCardSummaryUiState(
        totalProducts = totalCount,
        totalStockValue = stockValue,
        lowStockCount = lowCount,
        outOfStockCount = outCount
    )
}

internal fun ownerStockCardPanelTitle(
    category: String,
    conditionFilter: StockCardConditionFilter
): String = when {
    category != ALL_STOCK_CARD_CATEGORIES -> category
    conditionFilter == StockCardConditionFilter.LOW_STOCK -> "Stok menipis"
    conditionFilter == StockCardConditionFilter.OUT_OF_STOCK -> "Stok habis"
    conditionFilter == StockCardConditionFilter.SAFE -> "Stok aman"
    else -> "Semua stok"
}

internal fun ownerStockCardEmptySpecFor(
    searchQuery: String,
    isFiltered: Boolean
): OwnerStockCardEmptySpec {
    val trimmed = searchQuery.trim()
    return when {
        trimmed.isNotEmpty() -> OwnerStockCardEmptySpec(
            title = "\"$trimmed\" tidak ditemukan",
            description = "Periksa ejaan nama atau SKU, lalu coba kata kunci lain.",
            icon = OwnerIcons.SearchNotFound,
            showResetFilterAction = false
        )
        isFiltered -> OwnerStockCardEmptySpec(
            title = "Produk tidak ditemukan",
            description = "Tidak ada produk yang cocok dengan filter kondisi stok atau kategori saat ini.",
            icon = OwnerIcons.Search,
            showResetFilterAction = true
        )
        else -> OwnerStockCardEmptySpec(
            title = "Belum ada data stok",
            description = "Tambahkan produk terlebih dahulu agar riwayat keluar masuk dan saldo stok tercatat.",
            icon = OwnerIcons.StockCard,
            showResetFilterAction = false
        )
    }
}

@Stable
internal class OwnerKartuStokSessionState(
    initialStocks: List<ProductStock>,
    initialLastLoadedPage: Int,
    initialSearchQuery: String,
    val listState: LazyListState,
    conditionFilterState: MutableState<String>,
    sortOrderState: MutableState<String>
) {
    var conditionFilterName by conditionFilterState
    var sortOrderName by sortOrderState
    var accumulatedStocks by mutableStateOf(initialStocks)
    var lastLoadedPage by mutableIntStateOf(initialLastLoadedPage)
    var lastSearchQuery by mutableStateOf(initialSearchQuery)
    var pendingLoadMorePage by mutableIntStateOf(0)
}

@Composable
internal fun rememberOwnerKartuStokSessionState(
    uiState: StockReportUiState = StockReportUiState()
): OwnerKartuStokSessionState {
    val listState = rememberLazyListState()
    val conditionFilterState = rememberSaveable { mutableStateOf(StockCardConditionFilter.ALL.name) }
    val sortOrderState = rememberSaveable { mutableStateOf(StockCardSortOrder.NAME_ASC.name) }
    return remember(listState, conditionFilterState, sortOrderState) {
        val initialReady = !uiState.isLoading && uiState.errorMessage == null && uiState.page <= 1
        OwnerKartuStokSessionState(
            initialStocks = if (initialReady) uiState.stocks else emptyList(),
            initialLastLoadedPage = if (initialReady) 1 else 0,
            initialSearchQuery = uiState.searchQuery,
            listState = listState,
            conditionFilterState = conditionFilterState,
            sortOrderState = sortOrderState
        )
    }
}

/**
 * Route Owner untuk halaman Kartu Stok dengan tata letak dan tipografi seragam dengan
 * halaman Daftar Produk dan Harga Produk: ringkasan aset & kondisi stok di header hijau,
 * daftar stok berpaginasi infinite scroll, filter modal, dan detail riwayat mutasi per produk.
 */
@Composable
internal fun OwnerKartuStokRoute(
    uiState: StockReportUiState,
    isSearchExpanded: Boolean,
    showFilterPopup: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onDismissFilter: () -> Unit,
    onCategoryChanged: (String?) -> Unit,
    onProductSelected: (String) -> Unit,
    onClearSelectedProduct: () -> Unit,
    onMovementPeriodSelected: (StockMovementPeriod) -> Unit,
    onMovementDateSelected: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadNextPage: () -> Unit,
    onRetryLoadMore: (Int) -> Unit,
    onBack: (() -> Unit)?,
    onStockClick: () -> Unit,
    onDashboardClick: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
    sessionState: OwnerKartuStokSessionState = rememberOwnerKartuStokSessionState(uiState),
    autoFocusSearch: Boolean = true,
    onOutletSelected: ((String) -> Unit)? = null,
    onLowStockToggle: ((Boolean) -> Unit)? = null,
) {
    val (navigateBack, handleNavSelect) = rememberCatalogBackHandler(
        onBack = onBack,
        onStockClick = onStockClick,
        onDashboardClick = onDashboardClick,
        activeNavDestination = DashboardNavDestination.STOK
    )

    val conditionFilter = remember(sessionState.conditionFilterName) {
        runCatching { StockCardConditionFilter.valueOf(sessionState.conditionFilterName) }
            .getOrDefault(StockCardConditionFilter.ALL)
    }
    val sortOrder = remember(sessionState.sortOrderName) {
        runCatching { StockCardSortOrder.valueOf(sessionState.sortOrderName) }
            .getOrDefault(StockCardSortOrder.NAME_ASC)
    }

    LaunchedEffect(
        uiState.stocks,
        uiState.page,
        uiState.isLoading,
        uiState.errorMessage,
        uiState.searchQuery
    ) {
        if (uiState.searchQuery != sessionState.lastSearchQuery && uiState.isLoading) {
            sessionState.accumulatedStocks = emptyList()
            sessionState.lastLoadedPage = 0
            sessionState.pendingLoadMorePage = 0
            sessionState.lastSearchQuery = uiState.searchQuery
        }
        if (!uiState.isLoading && uiState.errorMessage == null) {
            sessionState.lastSearchQuery = uiState.searchQuery
            sessionState.pendingLoadMorePage = 0
            if (uiState.page <= 1) {
                sessionState.accumulatedStocks = uiState.stocks
                sessionState.lastLoadedPage = 1
            } else if (uiState.page > sessionState.lastLoadedPage) {
                val existingIds = sessionState.accumulatedStocks.mapTo(HashSet()) { it.productId }
                val appended = uiState.stocks.filter { it.productId !in existingIds }
                sessionState.accumulatedStocks = sessionState.accumulatedStocks + appended
                sessionState.lastLoadedPage = uiState.page
            } else if (uiState.page == sessionState.lastLoadedPage) {
                val updatedById = uiState.stocks.associateBy { it.productId }
                sessionState.accumulatedStocks = sessionState.accumulatedStocks.map { existing ->
                    updatedById[existing.productId] ?: existing
                }
            }
        }
    }

    val selectedProduct = remember(
        uiState.selectedProductId,
        sessionState.accumulatedStocks,
        uiState.stocks
    ) {
        val targetId = uiState.selectedProductId ?: return@remember null
        sessionState.accumulatedStocks.firstOrNull { it.productId == targetId }
            ?: uiState.stocks.firstOrNull { it.productId == targetId }
    }

    if (selectedProduct != null) {
        BackHandler { onClearSelectedProduct() }
        OwnerKartuStokDetailScreen(
            stock = selectedProduct,
            movementPeriod = uiState.movementPeriod,
            customMovementDate = uiState.customMovementDate,
            movements = uiState.stockMovements,
            isLoading = uiState.isCardLoading,
            errorMessage = uiState.cardErrorMessage,
            reconciled = uiState.cardReconciled,
            onBack = onClearSelectedProduct,
            onRetry = { onProductSelected(selectedProduct.productId) },
            onMovementPeriodSelected = onMovementPeriodSelected,
            onMovementDateSelected = onMovementDateSelected,
            onNavSelect = handleNavSelect,
            modifier = modifier,
            cardCurrentStock = uiState.cardCurrentStock,
            cardLedgerBalance = uiState.cardLedgerBalance,
            cardAvgCost = uiState.cardAvgCost,
        )
        return
    }

    BackHandler(enabled = isSearchExpanded) { onCloseSearch() }
    BackHandler(enabled = !isSearchExpanded) { navigateBack() }

    val selectedCategory = uiState.categoryFilter?.takeIf { it.isNotBlank() } ?: ALL_STOCK_CARD_CATEGORIES
    val availableCategories = remember(uiState.categoryOptions, sessionState.accumulatedStocks) {
        val merged = (uiState.categoryOptions + sessionState.accumulatedStocks.map(ProductStock::categoryName))
            .map(String::trim)
            .filter(String::isNotBlank)
            .distinct()
            .sorted()
        listOf(ALL_STOCK_CARD_CATEGORIES) + merged
    }

    val isFiltered = selectedCategory != ALL_STOCK_CARD_CATEGORIES ||
        conditionFilter != StockCardConditionFilter.ALL ||
        sortOrder != StockCardSortOrder.NAME_ASC ||
        (uiState.movementPeriod != StockMovementPeriod.DAY &&
            uiState.movementPeriod != StockMovementPeriod.ALL)

    val displayedStocks = remember(
        sessionState.accumulatedStocks,
        uiState.searchQuery,
        selectedCategory,
        conditionFilter,
        sortOrder
    ) {
        filterAndSortOwnerStockCards(
            stocks = sessionState.accumulatedStocks,
            searchQuery = uiState.searchQuery,
            category = selectedCategory,
            conditionFilter = conditionFilter,
            sortOrder = sortOrder
        )
    }

    val hasMorePages = uiState.page < uiState.totalPages

    LaunchedEffect(
        displayedStocks.size,
        sessionState.accumulatedStocks.size,
        hasMorePages,
        uiState.isLoading,
        uiState.errorMessage
    ) {
        if (sessionState.accumulatedStocks.isNotEmpty() &&
            displayedStocks.isEmpty() &&
            hasMorePages &&
            !uiState.isLoading &&
            uiState.errorMessage == null
        ) {
            sessionState.pendingLoadMorePage = (sessionState.lastLoadedPage + 1).coerceAtLeast(2)
            onLoadNextPage()
        }
    }

    val isLoadingNextPage = uiState.isLoading &&
        (sessionState.pendingLoadMorePage > sessionState.lastLoadedPage ||
            uiState.page > sessionState.lastLoadedPage)
    val isLoadMoreError = uiState.errorMessage != null &&
        sessionState.accumulatedStocks.isNotEmpty() &&
        !uiState.isLoading &&
        (sessionState.pendingLoadMorePage > sessionState.lastLoadedPage ||
            uiState.page > sessionState.lastLoadedPage)
    val footerStatus = when {
        sessionState.accumulatedStocks.isEmpty() -> PelangganFooterStatus.NONE
        isLoadingNextPage -> PelangganFooterStatus.LOADING
        isLoadMoreError -> PelangganFooterStatus.ERROR
        !hasMorePages -> PelangganFooterStatus.END_OF_LIST
        else -> PelangganFooterStatus.NONE
    }

    val summary = remember(displayedStocks, sessionState.accumulatedStocks.size, uiState.totalProducts) {
        computeOwnerStockCardSummary(
            displayedStocks = displayedStocks,
            totalLoadedSourceCount = sessionState.accumulatedStocks.size,
            totalProductsFromServer = uiState.totalProducts
        )
    }

    val panelTitle = remember(selectedCategory, conditionFilter) {
        ownerStockCardPanelTitle(
            category = selectedCategory,
            conditionFilter = conditionFilter
        )
    }
    val emptySpec = remember(uiState.searchQuery, isFiltered) {
        ownerStockCardEmptySpecFor(searchQuery = uiState.searchQuery, isFiltered = isFiltered)
    }

    val isInitialLoading = uiState.isLoading && sessionState.accumulatedStocks.isEmpty()
    val isWaitingAutoFilterPage = sessionState.accumulatedStocks.isNotEmpty() &&
        displayedStocks.isEmpty() &&
        hasMorePages &&
        uiState.errorMessage == null
    val isInitialError = uiState.errorMessage != null &&
        sessionState.accumulatedStocks.isEmpty() &&
        !uiState.isLoading
    val showEmptyState = !isInitialLoading && !isWaitingAutoFilterPage && !isInitialError && displayedStocks.isEmpty()

    val transientError = if (sessionState.accumulatedStocks.isNotEmpty() && !isLoadMoreError) {
        uiState.errorMessage
    } else {
        null
    }

    Box(modifier = modifier.fillMaxSize()) {
        RefreshableContent(
            isRefreshing = uiState.isLoading && !isLoadingNextPage && sessionState.accumulatedStocks.isNotEmpty(),
            onRefresh = {
                sessionState.pendingLoadMorePage = 0
                onRefresh()
            },
            modifier = Modifier.fillMaxSize()
        ) {
            if (isInitialLoading || isWaitingAutoFilterPage || isInitialError || showEmptyState) {
                OwnerKartuStokEmptyScreen(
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
                                    modifier = Modifier.testTag("stock-card-skeleton")
                                )
                            isInitialError -> CatalogErrorPanel(
                                message = uiState.errorMessage ?: "Kartu stok gagal dimuat.",
                                retryTestTag = "stock-card-error-retry",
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
                                    onCategoryChanged(null)
                                    sessionState.conditionFilterName = StockCardConditionFilter.ALL.name
                                    sessionState.sortOrderName = StockCardSortOrder.NAME_ASC.name
                                    onMovementPeriodSelected(StockMovementPeriod.ALL)
                                },
                                buttonTestTag = "stock-card-empty-reset-filter",
                                buttonLabel = "Reset filter",
                                modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                            )
                        }
                    }
                )
            } else {
                OwnerKartuStokDataScreen(
                    summary = summary,
                    stocks = displayedStocks,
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
                    onProductClick = onProductSelected,
                    onLoadMore = {
                        sessionState.pendingLoadMorePage = (sessionState.lastLoadedPage + 1).coerceAtLeast(2)
                        onLoadNextPage()
                    },
                    onRetryLoadMore = {
                        val retryPage = maxOf(
                            sessionState.pendingLoadMorePage,
                            uiState.page,
                            sessionState.lastLoadedPage + 1
                        ).coerceAtLeast(2)
                        sessionState.pendingLoadMorePage = retryPage
                        onRetryLoadMore(retryPage)
                    },
                    onNavSelect = handleNavSelect,
                    autoFocusSearch = autoFocusSearch,
                    listState = sessionState.listState,
                    outlets = uiState.outlets,
                    selectedOutletId = uiState.selectedOutletId,
                    lowStockOnly = uiState.lowStockOnly,
                    onOutletSelected = onOutletSelected,
                    onLowStockToggle = onLowStockToggle,
                )
            }
        }

        if (transientError != null) {
            TopFloatingCapsule(
                message = null,
                error = transientError,
                onDismiss = onDismissError,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
                    .zIndex(99f)
            )
        }
    }

    if (showFilterPopup) {
        OwnerKartuStokFilterModal(
            availableCategories = availableCategories,
            selectedCategory = selectedCategory,
            selectedCondition = conditionFilter,
            selectedPeriod = uiState.movementPeriod,
            customMovementDate = uiState.customMovementDate,
            selectedSort = sortOrder,
            onDismiss = onDismissFilter,
            onApplyFilter = { category, condition, period, customDate, sort ->
                onCategoryChanged(category.takeUnless { it == ALL_STOCK_CARD_CATEGORIES })
                sessionState.conditionFilterName = condition.name
                sessionState.sortOrderName = sort.name
                if (period == StockMovementPeriod.DATE && customDate != null) {
                    onMovementDateSelected(customDate)
                } else {
                    onMovementPeriodSelected(period)
                }
                onDismissFilter()
            }
        )
    }
}

@Composable
internal fun OwnerKartuStokEmptyScreen(
    summary: OwnerStockCardSummaryUiState,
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
    autoFocusSearch: Boolean = true
) {
    OwnerCatalogEmptyScreen(
        headerBar = {
            if (isSearchExpanded) {
                SearchTopBar(
                    query = searchQuery,
                    onQueryChanged = onSearchChanged,
                    onCloseSearch = onCloseSearch,
                    autoFocus = autoFocusSearch,
                    placeholder = "Cari nama atau SKU...",
                    backTestTag = "stock-card-search-back",
                    inputTestTag = "stock-card-search-input",
                    clearTestTag = "stock-card-search-clear"
                )
            } else {
                SecondaryHeader(
                    title = "Kartu stok",
                    onBack = onBack,
                    onSearchClick = onOpenSearch,
                    onFilterClick = onOpenFilter,
                    isFiltered = isFiltered,
                    backTestTag = "stock-card-back-btn",
                    searchTestTag = "stock-card-toggle-search",
                    filterTestTag = "stock-card-open-filters",
                    searchContentDescription = "Cari produk di kartu stok",
                    filterContentDescription = "Filter kartu stok",
                    showFilterAction = true
                )
            }
        },
        summaryStats = { isTablet -> StockCardSummaryHero(summary = summary, isTablet = isTablet) },
        onNavSelect = onNavSelect,
        centerPanelContent = centerPanelContent,
        panelContent = panelContent,
        modifier = modifier.testTag("owner-stock-card-screen"),
        activeNavDestination = DashboardNavDestination.STOK
    )
}

@Composable
internal fun OwnerKartuStokDataScreen(
    summary: OwnerStockCardSummaryUiState,
    stocks: List<ProductStock>,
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
    onProductClick: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true,
    listState: LazyListState = rememberLazyListState(),
    outlets: List<id.dagara.app.data.model.OutletSummary> = emptyList(),
    selectedOutletId: String? = null,
    lowStockOnly: Boolean = false,
    onOutletSelected: ((String) -> Unit)? = null,
    onLowStockToggle: ((Boolean) -> Unit)? = null,
) {
    OwnerHistoryDataLayout(
        items = stocks,
        itemKey = { it.productId },
        title = "Kartu stok",
        panelTitle = panelTitle,
        sortLabel = sortLabel,
        sortLabelTestTag = "stock-card-sort-label",
        searchPlaceholder = "Cari nama atau SKU...",
        backTestTag = "stock-card-back-btn",
        searchTestTag = "stock-card-toggle-search",
        filterTestTag = "stock-card-open-filters",
        searchBackTestTag = "stock-card-search-back",
        searchInputTestTag = "stock-card-search-input",
        searchClearTestTag = "stock-card-search-clear",
        searchContentDescription = "Cari produk di kartu stok",
        filterContentDescription = "Filter kartu stok",
        listTestTag = "owner-stock-card-lazy-list",
        headerCapKey = "stock-card-header-cap",
        topControlsKey = "stock-card-top-controls",
        footerKey = "stock-card-footer",
        loadingText = "Memuat data stok lainnya\u2026",
        endText = "Semua produk sudah ditampilkan",
        footerTestTag = "stock-card-list-footer",
        retryTestTag = "stock-card-footer-retry",
        footerStatus = footerStatus,
        hasMorePages = hasMorePages,
        isSearchExpanded = isSearchExpanded,
        searchQuery = searchQuery,
        onBack = onBack,
        onOpenSearch = onOpenSearch,
        onCloseSearch = onCloseSearch,
        onSearchChanged = onSearchChanged,
        onOpenFilter = onOpenFilter,
        onLoadMore = onLoadMore,
        onRetryLoadMore = onRetryLoadMore,
        onNavSelect = onNavSelect,
        heroSummary = { isTablet -> StockCardSummaryHero(summary = summary, isTablet = isTablet) },
        topActionContent = if (outlets.size > 1 || onLowStockToggle != null) {
            {
                StockCardFilterControlsStrip(outlets = outlets, selectedOutletId = selectedOutletId, lowStockOnly = lowStockOnly, onOutletSelected = onOutletSelected, onLowStockToggle = onLowStockToggle)
                Spacer(modifier = Modifier.height(12.dp))
            }
        } else null,
        itemContent = { stock ->
            StockCardProductRow(
                stock = stock,
                onClick = { onProductClick(stock.productId) }
            )
        },
        modifier = modifier.testTag("owner-stock-card-screen"),
        autoFocusSearch = autoFocusSearch,
        listState = listState,
        activeNavDestination = DashboardNavDestination.STOK,
        isFiltered = isFiltered
    )
}

@Composable
internal fun StockCardSummaryHero(
    summary: OwnerStockCardSummaryUiState,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    val hasLowStock = summary.lowStockCount > 0
    val hasOutOfStock = summary.outOfStockCount > 0
    val stockValueLabel = remember(summary.totalStockValue) {
        formatRupiahCompact(summary.totalStockValue.toDouble())
    }

    Column(modifier = modifier.fillMaxWidth()) {
        OwnerSecondaryHeroSummary(
            label = "Total produk",
            totalCount = summary.totalProducts.toLong(),
            unitLabel = "produk",
            totalCountTestTag = "stock-card-total-count",
            isTablet = isTablet
        )

        Spacer(modifier = Modifier.height(20.dp))

        GreenHeaderStatsCard(
            items = listOf(
                GreenHeaderStatSpec(
                    label = "Nilai stok",
                    value = stockValueLabel,
                    valueTestTag = "stock-card-summary-value"
                ),
                GreenHeaderStatSpec(
                    label = "Menipis",
                    value = "${summary.lowStockCount} item",
                    valueColor = if (hasLowStock) StockCardWarningHeroText else OnBrand,
                    valueTestTag = "stock-card-summary-low"
                ),
                GreenHeaderStatSpec(
                    label = "Stok habis",
                    value = "${summary.outOfStockCount} item",
                    valueColor = if (hasOutOfStock) StockCardWarningHeroText else OnBrand,
                    valueTestTag = "stock-card-summary-out"
                )
            ),
            verticalPadding = if (isTablet) 14.dp else 16.dp,
            columnHorizontalPadding = 12.dp
        )
    }
}

@Composable
internal fun StockCardProductRow(
    stock: ProductStock,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOutOfStock = stock.isActive && stock.quantity.compareTo(BigDecimal.ZERO) <= 0
    val isLowStock = stock.isActive && !isOutOfStock && stock.quantity <= stock.minStock
    val dotColor = when {
        !stock.isActive -> OwnerHistoryVoidedDotColor
        isOutOfStock -> StockCardOutOfStockDotColor
        isLowStock -> OwnerHistoryAmberDotColor
        else -> OwnerHistoryLunasDotColor
    }
    val statusLabel = when {
        !stock.isActive -> "Nonaktif"
        isOutOfStock -> "Stok habis"
        isLowStock -> "Menipis"
        else -> "Stok aman"
    }
    val statusColor = when {
        !stock.isActive -> Muted
        isOutOfStock -> FieldErrorColor
        isLowStock -> OwnerAmberInk
        else -> Brand
    }

    val skuLabel = stock.sku.trim().ifEmpty { "Tanpa SKU" }
    val categoryLabel = stock.categoryName.trim().ifEmpty { "Tanpa kategori" }
    val unitLabel = stock.unitName.trim()
    val qtyLabel = remember(stock.quantity, unitLabel) {
        val qty = formatProductQtyDisplay(stock.quantity)
        if (unitLabel.isEmpty()) qty else "$qty $unitLabel"
    }
    val minStockLabel = remember(stock.minStock, unitLabel) {
        val minQty = formatProductQtyDisplay(stock.minStock)
        if (unitLabel.isEmpty()) minQty else "$minQty $unitLabel"
    }
    val hppLabel = remember(stock.avgCost, stock.priceBuy) {
        stock.effectiveAvgCost?.let(::formatRupiahWhole) ?: "\u2014"
    }
    val stockValueLabel = remember(stock.quantity, stock.avgCost, stock.priceBuy) {
        val positiveQty = stock.quantity.coerceAtLeast(BigDecimal.ZERO)
        formatRupiahWhole(positiveQty.multiply(stock.effectiveAvgCost ?: BigDecimal.ZERO))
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
                contentDescription = "${stock.productName}, $skuLabel, $categoryLabel, stok $qtyLabel, $statusLabel, minimum $minStockLabel, nilai stok $stockValueLabel"
            }
            .testTag("stock-card-row-${stock.productId}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OwnerProductThumbnail(
                productId = stock.productId,
                photoUrl = stock.photoUrl,
                productName = stock.productName,
                isActive = stock.isActive,
                iconTint = when {
                    !stock.isActive -> Muted
                    isOutOfStock -> FieldErrorColor
                    isLowStock -> OwnerAmberInk
                    else -> Brand
                },
                dotColor = dotColor,
                statusDescription = statusLabel,
                size = 48.dp,
                cornerRadius = 12.dp,
                iconSize = 22.dp,
                showStatusDot = true,
                modifier = Modifier.testTag("stock-card-thumbnail-${stock.productId}")
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = stock.productName,
                        style = ownerTextStyle(
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (stock.isActive) Ink else Muted
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Text(
                        text = qtyLabel,
                        style = ownerTextStyle(
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                !stock.isActive -> Muted
                                isOutOfStock -> FieldErrorColor
                                isLowStock -> OwnerAmberInk
                                else -> Ink
                            },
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
                        text = statusLabel,
                        style = ownerTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor
                        ),
                        maxLines = 1,
                        modifier = Modifier
                            .cssLineBoxHeight(18.dp)
                            .testTag("stock-card-status-${stock.productId}")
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

        StockCardProductRowSpecs(stock = stock, minStockLabel = minStockLabel, hppLabel = hppLabel, stockValueLabel = stockValueLabel)
    }
}

internal fun sampleReferenceOwnerStockCardProducts(): List<ProductStock> =
    sampleReferenceOwnerProducts().mapIndexed { index, stock ->
        when (index) {
            5 -> stock.copy(isActive = true, quantity = BigDecimal.ZERO)
            else -> stock
        }
    }

@Preview(
    name = "Owner Kartu Stok - Ponsel (390x844)",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerKartuStokPhonePreview() {
    DagaraTheme {
        val sample = sampleReferenceOwnerStockCardProducts()
        val summary = computeOwnerStockCardSummary(
            displayedStocks = sample,
            totalLoadedSourceCount = sample.size,
            totalProductsFromServer = 128L
        )
        OwnerKartuStokDataScreen(
            summary = summary,
            stocks = sample,
            panelTitle = "Semua stok",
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
    name = "Owner Kartu Stok - Tablet (1024x768)",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerKartuStokTabletPreview() {
    DagaraTheme {
        val sample = sampleReferenceOwnerStockCardProducts()
        val summary = computeOwnerStockCardSummary(
            displayedStocks = sample,
            totalLoadedSourceCount = sample.size,
            totalProductsFromServer = 128L
        )
        OwnerKartuStokDataScreen(
            summary = summary,
            stocks = sample,
            panelTitle = "Semua stok",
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
