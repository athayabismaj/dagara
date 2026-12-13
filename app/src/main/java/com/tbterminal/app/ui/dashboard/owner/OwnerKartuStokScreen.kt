package com.tbterminal.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tbterminal.app.data.media.ImageSize
import com.tbterminal.app.data.model.ProductStock
import com.tbterminal.app.data.model.StockMovement
import com.tbterminal.app.ui.components.HistoryDatePickerDialog
import com.tbterminal.app.ui.components.RefreshableContent
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.products.components.ProductPhotoThumbnail
import com.tbterminal.app.ui.stockreport.StockMovementPeriod
import com.tbterminal.app.ui.stockreport.StockReportUiState
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.ChipBg
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerAmberBg
import com.tbterminal.app.ui.theme.OwnerAmberInk
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerDivider
import com.tbterminal.app.ui.theme.OwnerHeroGreen
import com.tbterminal.app.ui.theme.OwnerOnGreenMuted
import com.tbterminal.app.ui.theme.OwnerQuickActionSurface
import com.tbterminal.app.ui.theme.OwnerTextMuted
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private val StockCardWarningHeroText = Color(0xFFF7D78A)
private val StockCardOutOfStockDotColor = Color(0xFFE11D48)
private val StockCardMovementOutTintBg = Color(0xFFFDE8EC)
private val StockCardDetailWibZone = ZoneId.of("Asia/Jakarta")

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
    outlets: List<com.tbterminal.app.data.model.OutletSummary> = emptyList(),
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

@Composable
internal fun OwnerKartuStokDetailScreen(
    stock: ProductStock,
    movementPeriod: StockMovementPeriod,
    customMovementDate: String?,
    movements: List<StockMovement>,
    isLoading: Boolean,
    errorMessage: String?,
    reconciled: Boolean?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onMovementPeriodSelected: (StockMovementPeriod) -> Unit,
    onMovementDateSelected: (String) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    cardCurrentStock: BigDecimal? = null,
    cardLedgerBalance: BigDecimal? = null,
    cardAvgCost: BigDecimal? = null,
) {
    var showDatePicker by remember { mutableStateOf(false) }
    val today = remember { LocalDate.now(StockCardDetailWibZone).toString() }

    OwnerSecondaryLazyDetailScaffold(
        title = "Mutasi stok",
        listTestTag = "owner-stock-card-detail-list",
        topBar = {
            OwnerSecondaryBackTopBar(
                title = "Mutasi stok",
                onBack = onBack,
                backTestTag = "stock-card-detail-back-btn"
            )
        },
        summaryContent = { isTablet ->
            StockCardDetailHeroSummary(stock = stock, isTablet = isTablet)
        },
        onNavSelect = onNavSelect,
        activeNavDestination = DashboardNavDestination.STOK,
        modifier = modifier.testTag("owner-stock-card-detail-screen")
    ) { isTablet ->
        val sidePad = if (isTablet) 0.dp else 21.dp
        item(key = "detail-controls") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = sidePad),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StockCardDetailControls(
                    movementPeriod = movementPeriod,
                    customMovementDate = customMovementDate,
                    reconciled = reconciled,
                    onMovementPeriodSelected = onMovementPeriodSelected,
                    onOpenDatePicker = { showDatePicker = true }
                )
                StockCardReconciliationSummaryBanner(reconciled = reconciled, currentStock = cardCurrentStock, ledgerBalance = cardLedgerBalance, avgCost = cardAvgCost, unitLabel = stock.unitName.trim())
            }
        }
        stockCardDetailBodyItems(
            stock = stock,
            movements = movements,
            movementPeriod = movementPeriod,
            customMovementDate = customMovementDate,
            isLoading = isLoading,
            errorMessage = errorMessage,
            isTablet = isTablet,
            onRetry = onRetry
        )
    }

    if (showDatePicker) {
        HistoryDatePickerDialog(
            currentDate = customMovementDate ?: today,
            initialMode = "Hari",
            onDismiss = { showDatePicker = false },
            onConfirm = { dateStr ->
                onMovementDateSelected(dateStr)
                showDatePicker = false
            }
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.stockCardDetailBodyItems(
    stock: ProductStock,
    movements: List<StockMovement>,
    movementPeriod: StockMovementPeriod,
    customMovementDate: String?,
    isLoading: Boolean,
    errorMessage: String?,
    isTablet: Boolean,
    onRetry: () -> Unit
) {
    val sidePad = if (isTablet) 0.dp else 21.dp
    when {
        isLoading -> {
            item(key = "detail-loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = sidePad, vertical = 12.dp)
                ) {
                    OwnerHistoryLoadingSkeleton(
                        compact = !isTablet,
                        modifier = Modifier.testTag("stock-card-detail-skeleton")
                    )
                }
            }
        }
        errorMessage != null -> {
            item(key = "detail-error") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = sidePad, vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CatalogErrorPanel(
                        message = errorMessage,
                        retryTestTag = "stock-card-detail-retry",
                        onRetry = onRetry
                    )
                }
            }
        }
        movements.isEmpty() -> {
            item(key = "detail-empty") {
                val periodLabel = formatStockCardMovementPeriodLabel(movementPeriod, customMovementDate)
                val emptyDesc = if (movementPeriod == StockMovementPeriod.ALL) {
                    "Belum ada catatan keluar masuk barang untuk produk ini."
                } else {
                    "Belum ada catatan mutasi barang pada periode $periodLabel."
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = sidePad, vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = OwnerIcons.StockCard,
                        iconContainerColor = OwnerQuickActionSurface,
                        iconTint = OwnerTextMuted,
                        title = "Belum ada mutasi stok",
                        description = emptyDesc,
                        showAddButton = false,
                        onAddCustomerClick = {},
                        modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                    )
                }
            }
        }
        else -> {
            itemsIndexed(
                items = movements,
                key = { index, item -> item.id.ifBlank { "${item.occurredAt}-$index" } }
            ) { index, movement ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = sidePad)
                ) {
                    StockMovementLedgerRow(
                        movement = movement,
                        fallbackUnit = stock.unitName
                    )
                    if (index < movements.lastIndex) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 52.dp)
                                .height(1.dp)
                                .background(OwnerDivider)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StockCardDetailHeroSummary(
    stock: ProductStock,
    isTablet: Boolean,
    modifier: Modifier = Modifier
) {
    val isOutOfStock = stock.isActive && stock.quantity.compareTo(BigDecimal.ZERO) <= 0
    val isLowStock = stock.isActive && !isOutOfStock && stock.quantity <= stock.minStock
    val dotColor = when {
        !stock.isActive -> Color(0xFF94A3B8)
        isOutOfStock -> StockCardOutOfStockDotColor
        isLowStock -> Color(0xFFF2C14E)
        else -> Color(0xFF5FD3A1)
    }
    val statusText = when {
        !stock.isActive -> "Nonaktif"
        isOutOfStock -> "Stok habis"
        isLowStock -> "Menipis"
        else -> "Stok aman"
    }
    val skuLabel = stock.sku.trim().ifEmpty { "Tanpa SKU" }
    val categoryLabel = stock.categoryName.trim().ifEmpty { "Tanpa kategori" }
    val unitLabel = stock.unitName.trim()
    val qtyText = remember(stock.quantity, unitLabel) {
        val qty = formatProductQtyDisplay(stock.quantity)
        if (unitLabel.isEmpty()) qty else "$qty $unitLabel"
    }
    val minText = remember(stock.minStock, unitLabel) {
        val min = formatProductQtyDisplay(stock.minStock)
        if (unitLabel.isEmpty()) min else "$min $unitLabel"
    }
    val valueText = remember(stock.quantity, stock.avgCost, stock.priceBuy) {
        val positiveQty = stock.quantity.coerceAtLeast(BigDecimal.ZERO)
        formatRupiahCompact(positiveQty.multiply(stock.effectiveAvgCost ?: BigDecimal.ZERO).toDouble())
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(56.dp)) {
                val thumbShape = RoundedCornerShape(14.dp)
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(thumbShape)
                        .background(Color.White.copy(alpha = 0.18f))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), thumbShape),
                    contentAlignment = Alignment.Center
                ) {
                    val fallbackIcon: @Composable () -> Unit = {
                        OwnerVectorIcon(
                            imageVector = OwnerIcons.Box,
                            tint = OnBrand,
                            size = 24.dp
                        )
                    }
                    if (stock.photoUrl.isNullOrBlank()) {
                        fallbackIcon()
                    } else {
                        ProductPhotoThumbnail(
                            photoUrl = stock.photoUrl,
                            imageSize = ImageSize.THUMB_SMALL,
                            contentDescription = stock.productName,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(thumbShape)
                                .alpha(if (stock.isActive) 1f else 0.6f),
                            fallback = fallbackIcon
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 2.dp, y = 2.dp)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                        .border(width = 2.dp, color = OwnerHeroGreen, shape = CircleShape)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stock.productName,
                    style = ownerTextStyle(
                        fontSize = if (isTablet) 22.sp else 20.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = OnBrand,
                        letterSpacing = (-0.01).em
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("stock-card-detail-name")
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$skuLabel \u00B7 $categoryLabel",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = OwnerOnGreenMuted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("stock-card-detail-subtitle")
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = statusText,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isOutOfStock || isLowStock) StockCardWarningHeroText else OwnerOnGreenMuted
                    ),
                    maxLines = 1,
                    modifier = Modifier.testTag("stock-card-detail-status-pill")
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        GreenHeaderStatsCard(
            items = buildList {
                add(
                    GreenHeaderStatSpec(
                        label = "Stok saat ini",
                        value = qtyText,
                        valueColor = if (isOutOfStock || isLowStock) StockCardWarningHeroText else OnBrand
                    )
                )
                add(GreenHeaderStatSpec(label = "Stok min.", value = minText))
                if (stock.effectiveAvgCost != null) {
                    add(GreenHeaderStatSpec(label = "Nilai stok", value = valueText))
                }
            },
            verticalPadding = if (isTablet) 14.dp else 16.dp,
            columnHorizontalPadding = 12.dp
        )
    }
}

@Composable
private fun StockCardDetailControls(
    movementPeriod: StockMovementPeriod,
    customMovementDate: String?,
    reconciled: Boolean?,
    onMovementPeriodSelected: (StockMovementPeriod) -> Unit,
    onOpenDatePicker: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Riwayat mutasi",
                style = ownerTextStyle(
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                modifier = Modifier
                    .cssLineBoxHeight(24.dp)
                    .semantics { heading() }
            )

            if (reconciled != null) {
                Text(
                    text = if (reconciled) "Rekonsiliasi sesuai" else "Selisih saldo",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (reconciled) Brand else FieldErrorColor
                    ),
                    maxLines = 1,
                    modifier = Modifier.testTag("stock-card-detail-reconciled-pill")
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val dateLabel = if (movementPeriod == StockMovementPeriod.DATE && customMovementDate != null) {
                formatStockCardMovementPeriodLabel(StockMovementPeriod.DATE, customMovementDate)
            } else {
                "Tanggal"
            }
            StockCardDetailPeriodChip(
                label = "Semua",
                selected = movementPeriod == StockMovementPeriod.ALL,
                testTag = "stock-card-detail-period-all",
                onClick = { onMovementPeriodSelected(StockMovementPeriod.ALL) }
            )
            StockCardDetailPeriodChip(
                label = "Hari ini",
                selected = movementPeriod == StockMovementPeriod.DAY,
                testTag = "stock-card-detail-period-day",
                onClick = { onMovementPeriodSelected(StockMovementPeriod.DAY) }
            )
            StockCardDetailPeriodChip(
                label = "Minggu ini",
                selected = movementPeriod == StockMovementPeriod.WEEK,
                testTag = "stock-card-detail-period-week",
                onClick = { onMovementPeriodSelected(StockMovementPeriod.WEEK) }
            )
            StockCardDetailPeriodChip(
                label = "Bulan ini",
                selected = movementPeriod == StockMovementPeriod.MONTH,
                testTag = "stock-card-detail-period-month",
                onClick = { onMovementPeriodSelected(StockMovementPeriod.MONTH) }
            )
            StockCardDetailPeriodChip(
                label = dateLabel,
                selected = movementPeriod == StockMovementPeriod.DATE,
                testTag = "stock-card-detail-period-date",
                onClick = onOpenDatePicker
            )
        }
    }
}

@Composable
private fun StockCardDetailPeriodChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val bgColor = if (selected) BrandTint else SurfaceWhite
    val borderColor = if (selected) Brand else OwnerBorder
    val textColor = if (selected) Brand else Ink
    Box(
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(999.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = textColor
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun StockMovementLedgerRow(
    movement: StockMovement,
    fallbackUnit: String,
    modifier: Modifier = Modifier
) {
    val isIn = movement.qtyIn.compareTo(BigDecimal.ZERO) > 0
    val isOut = movement.qtyOut.compareTo(BigDecimal.ZERO) > 0
    val unitLabel = movement.unitName.trim().ifEmpty { fallbackUnit.trim() }
    val deltaText = when {
        isIn -> "+${formatProductQtyDisplay(movement.qtyIn)}" + if (unitLabel.isEmpty()) "" else " $unitLabel"
        isOut -> "-${formatProductQtyDisplay(movement.qtyOut)}" + if (unitLabel.isEmpty()) "" else " $unitLabel"
        else -> "0" + if (unitLabel.isEmpty()) "" else " $unitLabel"
    }
    val deltaColor = when {
        isIn -> Brand
        isOut -> FieldErrorColor
        else -> Muted
    }
    val icon = when {
        isIn -> OwnerIcons.TrendUp
        isOut -> OwnerIcons.TrendDown
        else -> OwnerIcons.SlidersAdjust
    }
    val iconBg = when {
        isIn -> BrandTint
        isOut -> StockCardMovementOutTintBg
        else -> OwnerAmberBg
    }
    val iconTint = when {
        isIn -> Brand
        isOut -> FieldErrorColor
        else -> OwnerAmberInk
    }
    val titleText = stockMovementTypeLabel(movement.type)
    val refText = movement.referenceNumber?.takeIf { it.isNotBlank() }
        ?: stockMovementReferenceLabel(movement.referenceType)
    val timeText = formatHistoryShortDateTime(movement.occurredAt)
    val subtitleText = if (timeText.isNotBlank()) "$refText \u00B7 $timeText" else refText
    val balanceBeforeText = formatProductQtyDisplay(movement.balanceBefore)
    val balanceAfterText = formatProductQtyDisplay(movement.balanceAfter)
    val balanceTransition = "$balanceBeforeText \u2192 $balanceAfterText" +
        if (unitLabel.isEmpty()) "" else " $unitLabel"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .padding(vertical = 16.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "$titleText, $subtitleText, $deltaText, saldo $balanceTransition"
            }
            .testTag("stock-card-movement-row-${movement.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = icon,
                tint = iconTint,
                size = 18.dp
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = titleText,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = Ink
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Text(
                    text = deltaText,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = deltaColor,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    modifier = Modifier.cssLineBoxHeight(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                )

                Text(
                    text = balanceTransition,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    modifier = Modifier.cssLineBoxHeight(18.dp)
                )
            }
        }
    }
}

private fun stockMovementTypeLabel(type: String): String = when (type.uppercase(Locale.ROOT)) {
    "OPENING_BALANCE" -> "Saldo awal"
    "PURCHASE", "INCOMING_GOODS" -> "Barang masuk"
    "SALE" -> "Penjualan"
    "VOID", "SALE_VOID" -> "Pembatalan penjualan"
    "STOCK_OPNAME" -> "Stok opname"
    "CORRECTION", "ADJUSTMENT" -> "Koreksi stok"
    "DAMAGED", "DAMAGE" -> "Barang rusak"
    "RETURN", "SALES_RETURN" -> "Retur"
    else -> type.replace('_', ' ').lowercase(Locale.ROOT).replaceFirstChar(Char::titlecase)
}

private fun stockMovementReferenceLabel(referenceType: String): String =
    referenceType.replace('_', ' ').lowercase(Locale.ROOT).replaceFirstChar(Char::titlecase)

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
    TbterminalappTheme {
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
    TbterminalappTheme {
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
