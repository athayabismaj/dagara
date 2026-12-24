package id.dagara.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.model.StockAdjustment
import id.dagara.app.ui.components.AppDatePickerDialog
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.stockopname.StockAdjustmentType
import id.dagara.app.ui.stockopname.StockOpnameUiState
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerOnGreenMuted
import id.dagara.app.ui.theme.OwnerQuickActionSurface
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

private val OpnameWarningHeroText = Color(0xFFF7D78A)
private val OpnameShortageDotColor = Color(0xFFE11D48)
private val OpnameWibZone = ZoneId.of("Asia/Jakarta")

@Immutable
internal data class OwnerStockOpnameSummaryUiState(
    val totalProducts: Long = 0L,
    val uncountedCount: Int = 0,
    val matchedCount: Int = 0,
    val discrepancyCount: Int = 0
)

@Immutable
internal data class OwnerStockOpnameRowSpec(
    val systemQtyLabel: String,
    val physicalQtyLabel: String,
    val diffLabel: String,
    val diffColor: Color,
    val statusLabel: String,
    val statusColor: Color,
    val dotColor: Color,
    val reasonLabel: String
)

@Immutable
internal data class OwnerStockOpnameEmptySpec(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val showResetFilterAction: Boolean
)

internal fun computeOwnerStockOpnameSummary(
    displayedProducts: List<ProductStock>,
    totalLoadedSourceCount: Int,
    totalProductsFromServer: Long,
    latestAdjustmentsByProductId: Map<String, StockAdjustment>
): OwnerStockOpnameSummaryUiState {
    var uncounted = 0
    var matched = 0
    var discrepancy = 0
    displayedProducts.forEach { product ->
        val latest = latestAdjustmentsByProductId[product.productId]
        when {
            latest == null -> uncounted++
            latest.difference.compareTo(BigDecimal.ZERO) == 0 -> matched++
            else -> discrepancy++
        }
    }
    val totalCount = if (totalProductsFromServer > 0L) {
        totalProductsFromServer
    } else {
        totalLoadedSourceCount.toLong()
    }
    return OwnerStockOpnameSummaryUiState(
        totalProducts = totalCount,
        uncountedCount = uncounted,
        matchedCount = matched,
        discrepancyCount = discrepancy
    )
}

internal fun formatSignedOpnameDiff(
    diff: BigDecimal,
    unitName: String,
    zeroWithUnit: Boolean = false
): String {
    val cleanUnit = unitName.trim()
    val signCmp = diff.compareTo(BigDecimal.ZERO)
    if (signCmp == 0) {
        return if (zeroWithUnit && cleanUnit.isNotEmpty()) "0 $cleanUnit" else "0"
    }
    val sign = if (signCmp > 0) "+" else "-"
    val qty = formatProductQtyDisplay(diff.abs())
    return if (cleanUnit.isEmpty()) "$sign$qty" else "$sign$qty $cleanUnit"
}

internal fun resolveOwnerStockOpnameRowSpec(
    product: ProductStock,
    latestAdjustment: StockAdjustment?
): OwnerStockOpnameRowSpec {
    val unitLabel = product.unitName.trim()
    val systemQtyLabel = formatQtyWithUnit(product.quantity, unitLabel)

    if (latestAdjustment == null) {
        return OwnerStockOpnameRowSpec(
            systemQtyLabel = systemQtyLabel,
            physicalQtyLabel = "\u2014",
            diffLabel = "\u2014",
            diffColor = Muted,
            statusLabel = "Belum dihitung",
            statusColor = Muted,
            dotColor = OwnerHistoryVoidedDotColor,
            reasonLabel = "\u2014"
        )
    }

    val diff = latestAdjustment.difference
    val diffCmp = diff.compareTo(BigDecimal.ZERO)
    val physicalQtyLabel = formatQtyWithUnit(latestAdjustment.qtyAfter, unitLabel)
    val diffLabel = formatSignedOpnameDiff(diff, unitLabel)

    val statusLabel: String
    val statusColor: Color
    val dotColor: Color
    val diffColor: Color
    when {
        diffCmp == 0 -> {
            statusLabel = "Sesuai"
            statusColor = Brand
            dotColor = OwnerHistoryLunasDotColor
            diffColor = Brand
        }
        diffCmp > 0 -> {
            statusLabel = "Lebih"
            statusColor = OwnerAmberInk
            dotColor = OwnerHistoryAmberDotColor
            diffColor = OwnerAmberInk
        }
        else -> {
            statusLabel = "Kurang"
            statusColor = FieldErrorColor
            dotColor = OpnameShortageDotColor
            diffColor = FieldErrorColor
        }
    }

    val reasonLabel = resolveOpnameReasonWithAdj(latestAdjustment)

    return OwnerStockOpnameRowSpec(
        systemQtyLabel = systemQtyLabel,
        physicalQtyLabel = physicalQtyLabel,
        diffLabel = diffLabel,
        diffColor = diffColor,
        statusLabel = statusLabel,
        statusColor = statusColor,
        dotColor = dotColor,
        reasonLabel = reasonLabel
    )
}

private fun formatQtyWithUnit(quantity: BigDecimal, unitName: String): String {
    val qtyText = formatProductQtyDisplay(quantity)
    val unit = unitName.trim()
    return if (unit.isEmpty()) qtyText else "$qtyText $unit"
}

internal fun ownerStockOpnamePanelTitle(
    category: String,
    statusFilter: StockOpnameStatusFilter
): String = when {
    category != ALL_STOCK_OPNAME_CATEGORIES -> category
    statusFilter == StockOpnameStatusFilter.UNCOUNTED -> "Belum dihitung"
    statusFilter == StockOpnameStatusFilter.MATCHED -> "Stok sesuai"
    statusFilter == StockOpnameStatusFilter.DISCREPANCY -> "Ada selisih"
    else -> "Semua produk"
}

internal fun ownerStockOpnameEmptySpecFor(
    searchQuery: String,
    isFiltered: Boolean
): OwnerStockOpnameEmptySpec {
    val trimmed = searchQuery.trim()
    return when {
        trimmed.isNotEmpty() -> OwnerStockOpnameEmptySpec(
            title = "\"$trimmed\" tidak ditemukan",
            description = "Periksa ejaan nama atau SKU, lalu coba kata kunci lain.",
            icon = OwnerIcons.SearchNotFound,
            showResetFilterAction = false
        )
        isFiltered -> OwnerStockOpnameEmptySpec(
            title = "Produk tidak ditemukan",
            description = "Tidak ada produk yang cocok dengan filter status opname atau kategori saat ini.",
            icon = OwnerIcons.Search,
            showResetFilterAction = true
        )
        else -> OwnerStockOpnameEmptySpec(
            title = "Belum ada produk aktif",
            description = "Tambahkan produk aktif terlebih dahulu sebelum melakukan penyesuaian stok.",
            icon = OwnerIcons.Box,
            showResetFilterAction = false
        )
    }
}

/**
 * Route Owner untuk halaman daftar Sesuaikan Stok, seragam secara tata letak, tipografi,
 * header hijau + ringkasan metrik, modal filter, dan baris daftar tanpa kartu dengan
 * Daftar Produk, Harga Produk, dan Kartu Stok.
 */
@Composable
internal fun OwnerSesuaikanStokRoute(
    uiState: StockOpnameUiState,
    isSearchExpanded: Boolean,
    showFilterPopup: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onDismissFilter: () -> Unit,
    onCategoryFilterChanged: (String?) -> Unit,
    onOpenForm: () -> Unit,
    onSelectProduct: (ProductStock) -> Unit,
    onRefresh: () -> Unit,
    onLoadNextPage: () -> Unit,
    onRetryLoadMore: (Int) -> Unit,
    onBack: (() -> Unit)?,
    onStockClick: () -> Unit,
    onDashboardClick: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    autoFocusSearch: Boolean = true,
    onOutletSelected: ((String) -> Unit)? = null,
) {
    val (navigateBack, handleNavSelect) = rememberCatalogBackHandler(
        onBack = onBack,
        onStockClick = onStockClick,
        onDashboardClick = onDashboardClick,
        activeNavDestination = DashboardNavDestination.STOK
    )

    var statusFilterName by rememberSaveable { mutableStateOf(StockOpnameStatusFilter.ALL.name) }
    var sortOrderName by rememberSaveable { mutableStateOf(StockOpnameSortOrder.NAME_ASC.name) }
    val statusFilter = remember(statusFilterName) {
        runCatching { StockOpnameStatusFilter.valueOf(statusFilterName) }
            .getOrDefault(StockOpnameStatusFilter.ALL)
    }
    val sortOrder = remember(sortOrderName) {
        runCatching { StockOpnameSortOrder.valueOf(sortOrderName) }
            .getOrDefault(StockOpnameSortOrder.NAME_ASC)
    }

    BackHandler(enabled = isSearchExpanded) { onCloseSearch() }
    BackHandler(enabled = !isSearchExpanded) { navigateBack() }

    val selectedCategory = uiState.categoryFilter?.takeIf { it.isNotBlank() } ?: ALL_STOCK_OPNAME_CATEGORIES
    val availableCategories = remember(uiState.categoryOptions, uiState.products) {
        val merged = (uiState.categoryOptions + uiState.products.map(ProductStock::categoryName))
            .map(String::trim)
            .filter(String::isNotBlank)
            .distinct()
            .sorted()
        listOf(ALL_STOCK_OPNAME_CATEGORIES) + merged
    }

    val isFiltered = selectedCategory != ALL_STOCK_OPNAME_CATEGORIES ||
        statusFilter != StockOpnameStatusFilter.ALL ||
        sortOrder != StockOpnameSortOrder.NAME_ASC

    val displayedProducts = remember(
        uiState.products,
        uiState.latestAdjustmentsByProductId,
        uiState.searchQuery,
        selectedCategory,
        statusFilter,
        sortOrder
    ) {
        filterAndSortOwnerStockOpname(
            products = uiState.products,
            latestAdjustmentsByProductId = uiState.latestAdjustmentsByProductId,
            searchQuery = uiState.searchQuery,
            category = selectedCategory,
            statusFilter = statusFilter,
            sortOrder = sortOrder
        )
    }

    val totalCountForSummary = remember(
        uiState.totalProducts,
        uiState.products.size,
        displayedProducts.size,
        uiState.searchQuery,
        isFiltered
    ) {
        if (uiState.searchQuery.isBlank() && !isFiltered) {
            maxOf(uiState.totalProducts, uiState.products.size.toLong())
        } else {
            displayedProducts.size.toLong()
        }
    }

    val summary = remember(
        displayedProducts,
        uiState.products.size,
        totalCountForSummary,
        uiState.latestAdjustmentsByProductId
    ) {
        computeOwnerStockOpnameSummary(
            displayedProducts = displayedProducts,
            totalLoadedSourceCount = uiState.products.size,
            totalProductsFromServer = totalCountForSummary,
            latestAdjustmentsByProductId = uiState.latestAdjustmentsByProductId
        )
    }

    val panelTitle = remember(selectedCategory, statusFilter) {
        ownerStockOpnamePanelTitle(selectedCategory, statusFilter)
    }
    val hasMorePages = uiState.page < uiState.totalPages
    val footerStatus = when {
        uiState.isLoadingMore -> PelangganFooterStatus.LOADING
        uiState.loadMoreError != null && displayedProducts.isNotEmpty() -> PelangganFooterStatus.ERROR
        !hasMorePages && displayedProducts.isNotEmpty() -> PelangganFooterStatus.END_OF_LIST
        else -> PelangganFooterStatus.NONE
    }

    val emptySpec = remember(uiState.searchQuery, isFiltered) {
        ownerStockOpnameEmptySpecFor(uiState.searchQuery, isFiltered)
    }

    val isInitialLoading = uiState.isLoading && displayedProducts.isEmpty()
    val blockingError = if (!isInitialLoading && displayedProducts.isEmpty()) uiState.errorMessage else null
    val bannerMessage = uiState.message
    val bannerError = if (blockingError == null && uiState.loadMoreError == null) {
        uiState.errorMessage
    } else {
        null
    }

    Box(modifier = modifier.fillMaxSize()) {
        RefreshableContent(
            isRefreshing = uiState.isLoading && displayedProducts.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                isInitialLoading -> {
                    OwnerSesuaikanStokEmptyScreen(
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
                        centerPanelContent = false,
                        autoFocusSearch = autoFocusSearch,
                        panelContent = { isTablet ->
                            OwnerHistoryLoadingSkeleton(
                                compact = !isTablet,
                                modifier = Modifier.testTag("stock-adjustment-skeleton")
                            )
                        }
                    )
                }

                blockingError != null -> {
                    OwnerSesuaikanStokEmptyScreen(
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
                        centerPanelContent = true,
                        autoFocusSearch = autoFocusSearch,
                        panelContent = {
                            CatalogErrorPanel(
                                message = blockingError,
                                retryTestTag = "stock-adjustment-retry",
                                onRetry = onRefresh
                            )
                        }
                    )
                }

                displayedProducts.isEmpty() -> {
                    OwnerSesuaikanStokEmptyScreen(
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
                        centerPanelContent = true,
                        autoFocusSearch = autoFocusSearch,
                        panelContent = { isTablet ->
                            EmptyState(
                                icon = emptySpec.icon,
                                iconContainerColor = OwnerQuickActionSurface,
                                iconTint = OwnerTextMuted,
                                title = emptySpec.title,
                                description = emptySpec.description,
                                showAddButton = emptySpec.showResetFilterAction,
                                onAddCustomerClick = {
                                    onCategoryFilterChanged(null)
                                    statusFilterName = StockOpnameStatusFilter.ALL.name
                                    sortOrderName = StockOpnameSortOrder.NAME_ASC.name
                                },
                                buttonTestTag = "stock-adjustment-reset-filter",
                                buttonLabel = "Reset filter",
                                modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                            )
                        }
                    )
                }

                else -> {
                    OwnerSesuaikanStokDataScreen(
                        summary = summary,
                        products = displayedProducts,
                        latestAdjustmentsByProductId = uiState.latestAdjustmentsByProductId,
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
                        onOpenForm = onOpenForm,
                        onProductClick = onSelectProduct,
                        onLoadMore = onLoadNextPage,
                        onRetryLoadMore = { onRetryLoadMore((uiState.page + 1).coerceAtLeast(2)) },
                        onNavSelect = handleNavSelect,
                        listState = listState,
                        autoFocusSearch = autoFocusSearch,
                        outlets = uiState.outlets,
                        selectedOutletId = uiState.selectedOutletId,
                        onOutletSelected = onOutletSelected,
                    )
                }
            }
        }

        if (bannerMessage != null || bannerError != null) {
            TopFloatingCapsule(
                message = bannerMessage,
                error = bannerError,
                onDismiss = onDismissMessage,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 88.dp)
                    .zIndex(99f)
            )
        }
    }

    if (showFilterPopup) {
        OwnerSesuaikanStokFilterModal(
            availableCategories = availableCategories,
            selectedCategory = selectedCategory,
            selectedStatus = statusFilter,
            selectedSort = sortOrder,
            onDismiss = onDismissFilter,
            onApplyFilter = { category, status, sort ->
                onCategoryFilterChanged(category.takeUnless { it == ALL_STOCK_OPNAME_CATEGORIES })
                statusFilterName = status.name
                sortOrderName = sort.name
                onDismissFilter()
            }
        )
    }
}

@Composable
internal fun OwnerSesuaikanStokEmptyScreen(
    summary: OwnerStockOpnameSummaryUiState,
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
                    backTestTag = "stock-adjustment-search-back",
                    inputTestTag = "stock-adjustment-search-input",
                    clearTestTag = "stock-adjustment-search-clear"
                )
            } else {
                SecondaryHeader(
                    title = "Sesuaikan stok",
                    onBack = onBack,
                    onSearchClick = onOpenSearch,
                    onFilterClick = onOpenFilter,
                    isFiltered = isFiltered,
                    backTestTag = "stock-adjustment-back-btn",
                    searchTestTag = "stock-adjustment-toggle-search",
                    filterTestTag = "stock-adjustment-open-filters",
                    searchContentDescription = "Cari produk untuk sesuaikan stok",
                    filterContentDescription = "Filter sesuaikan stok",
                    showFilterAction = true
                )
            }
        },
        summaryStats = { isTablet -> SesuaikanStokSummaryHero(summary = summary, isTablet = isTablet) },
        onNavSelect = onNavSelect,
        centerPanelContent = centerPanelContent,
        panelContent = panelContent,
        modifier = modifier.testTag("owner-stock-adjustment-screen"),
        activeNavDestination = DashboardNavDestination.STOK
    )
}

@Composable
internal fun OwnerSesuaikanStokDataScreen(
    summary: OwnerStockOpnameSummaryUiState,
    products: List<ProductStock>,
    latestAdjustmentsByProductId: Map<String, StockAdjustment>,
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
    onOpenForm: () -> Unit,
    onProductClick: (ProductStock) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true,
    listState: LazyListState = rememberLazyListState(),
    outlets: List<id.dagara.app.data.model.OutletSummary> = emptyList(),
    selectedOutletId: String? = null,
    onOutletSelected: ((String) -> Unit)? = null,
) {
    OwnerHistoryDataLayout(
        items = products,
        itemKey = { it.productId },
        title = "Sesuaikan stok",
        panelTitle = panelTitle,
        sortLabel = sortLabel,
        sortLabelTestTag = "stock-adjustment-sort-label",
        searchPlaceholder = "Cari nama atau SKU...",
        backTestTag = "stock-adjustment-back-btn",
        searchTestTag = "stock-adjustment-toggle-search",
        filterTestTag = "stock-adjustment-open-filters",
        searchBackTestTag = "stock-adjustment-search-back",
        searchInputTestTag = "stock-adjustment-search-input",
        searchClearTestTag = "stock-adjustment-search-clear",
        searchContentDescription = "Cari produk untuk sesuaikan stok",
        filterContentDescription = "Filter sesuaikan stok",
        listTestTag = "owner-stock-adjustment-lazy-list",
        headerCapKey = "stock-adjustment-header-cap",
        topControlsKey = "stock-adjustment-top-controls",
        footerKey = "stock-adjustment-footer",
        loadingText = "Memuat produk lainnya\u2026",
        endText = "Semua produk sudah ditampilkan",
        footerTestTag = "stock-adjustment-list-footer",
        retryTestTag = "stock-adjustment-footer-retry",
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
        heroSummary = { isTablet -> SesuaikanStokSummaryHero(summary = summary, isTablet = isTablet) },
        topActionContent = {
            if (outlets.size > 1 && onOutletSelected != null) {
                OwnerStockOutletChipStrip(outlets = outlets, selectedOutletId = selectedOutletId, onSelectOutlet = onOutletSelected)
                Spacer(modifier = Modifier.height(12.dp))
            }
            OwnerSecondaryPrimaryAddButton(
                onClick = onOpenForm,
                testTag = "stock-adjustment-header-add",
                label = "Buat penyesuaian"
            )
            Spacer(modifier = Modifier.height(20.dp))
        },
        itemContent = { product ->
            OwnerSesuaikanStokProductRow(
                product = product,
                latestAdjustment = latestAdjustmentsByProductId[product.productId],
                onClick = { onProductClick(product) }
            )
        },
        modifier = modifier.testTag("owner-stock-adjustment-screen"),
        autoFocusSearch = autoFocusSearch,
        listState = listState,
        activeNavDestination = DashboardNavDestination.STOK,
        isFiltered = isFiltered,
        showCollapsedAddCta = false,
        collapsedAddTestTag = "stock-adjustment-collapsed-cta",
        collapsedAddContentDescription = "Buat penyesuaian",
        onAddClick = onOpenForm,
        phoneFloatingActions = listOf(
            OwnerSpeedDialAction(
                label = "Sesuaikan",
                icon = OwnerIcons.Plus,
                onClick = onOpenForm,
                testTag = "stock-adjustment-floating-cta",
                contentDescription = "Buat penyesuaian",
                isPrimary = true
            )
        )
    )
}

@Composable
internal fun SesuaikanStokSummaryHero(
    summary: OwnerStockOpnameSummaryUiState,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    val hasDiscrepancy = summary.discrepancyCount > 0

    Column(modifier = modifier.fillMaxWidth()) {
        OwnerSecondaryHeroSummary(
            label = "Produk aktif",
            totalCount = summary.totalProducts.toLong(),
            unitLabel = "produk",
            totalCountTestTag = "stock-adjustment-total-count",
            isTablet = isTablet
        )

        Spacer(modifier = Modifier.height(20.dp))

        GreenHeaderStatsCard(
            items = listOf(
                GreenHeaderStatSpec(
                    label = "Belum dihitung",
                    value = "${summary.uncountedCount} item",
                    valueTestTag = "stock-adjustment-summary-uncounted"
                ),
                GreenHeaderStatSpec(
                    label = "Sesuai",
                    value = "${summary.matchedCount} item",
                    valueColor = OnBrand,
                    valueTestTag = "stock-adjustment-summary-matched"
                ),
                GreenHeaderStatSpec(
                    label = "Selisih",
                    value = "${summary.discrepancyCount} item",
                    valueColor = if (hasDiscrepancy) OpnameWarningHeroText else OnBrand,
                    valueTestTag = "stock-adjustment-summary-discrepancy"
                )
            ),
            verticalPadding = if (isTablet) 14.dp else 16.dp,
            columnHorizontalPadding = 12.dp
        )
    }
}

@Composable
internal fun OwnerSesuaikanStokProductRow(
    product: ProductStock,
    latestAdjustment: StockAdjustment?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rowSpec = remember(product, latestAdjustment) {
        resolveOwnerStockOpnameRowSpec(product, latestAdjustment)
    }
    val skuLabel = product.sku.trim().ifEmpty { "Tanpa SKU" }
    val categoryLabel = product.categoryName.trim().ifEmpty { "Tanpa kategori" }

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
                contentDescription = "${product.productName}, $skuLabel, $categoryLabel, sistem ${rowSpec.systemQtyLabel}, ${rowSpec.statusLabel}, fisik ${rowSpec.physicalQtyLabel}, selisih ${rowSpec.diffLabel}"
            }
            .testTag("stock-adjustment-product-${product.productId}"),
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
                iconTint = when {
                    rowSpec.statusLabel == "Kurang" -> FieldErrorColor
                    rowSpec.statusLabel == "Lebih" -> OwnerAmberInk
                    rowSpec.statusLabel == "Sesuai" -> Brand
                    else -> Muted
                },
                dotColor = rowSpec.dotColor,
                statusDescription = rowSpec.statusLabel,
                size = 48.dp,
                cornerRadius = 12.dp,
                iconSize = 22.dp,
                showStatusDot = true,
                modifier = Modifier.testTag("stock-adjustment-thumbnail-${product.productId}")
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
                            color = Ink
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Text(
                        text = rowSpec.systemQtyLabel,
                        style = ownerTextStyle(
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink,
                            tabularNumbers = true
                        ),
                        maxLines = 1,
                        modifier = Modifier
                            .cssLineBoxHeight(20.dp)
                            .testTag("stock-adjustment-system-${product.productId}")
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
                        text = rowSpec.statusLabel,
                        style = ownerTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = if (latestAdjustment != null) FontWeight.SemiBold else FontWeight.Medium,
                            color = rowSpec.statusColor
                        ),
                        maxLines = 1,
                        modifier = Modifier
                            .cssLineBoxHeight(18.dp)
                            .testTag("stock-adjustment-status-${product.productId}")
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 60.dp, end = 28.dp)
                .testTag("stock-adjustment-specs-${product.productId}"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            OpnameSpecColumn(
                label = "Stok fisik",
                value = rowSpec.physicalQtyLabel,
                valueColor = if (latestAdjustment != null) Ink else Muted,
                valueWeight = FontWeight.Medium,
                alignment = Alignment.Start,
                modifier = Modifier
                    .weight(1f)
                    .testTag("stock-adjustment-physical-${product.productId}")
            )
            OpnameSpecColumn(
                label = "Selisih",
                value = rowSpec.diffLabel,
                valueColor = rowSpec.diffColor,
                valueWeight = FontWeight.SemiBold,
                alignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .testTag("stock-adjustment-diff-${product.productId}")
            )
            OpnameSpecColumn(
                label = "Keterangan",
                value = rowSpec.reasonLabel,
                valueColor = Muted,
                valueWeight = FontWeight.Normal,
                alignment = Alignment.End,
                modifier = Modifier
                    .weight(1f)
                    .testTag("stock-adjustment-reason-${product.productId}")
            )
        }
    }
}

@Composable
private fun OpnameSpecColumn(
    label: String,
    value: String,
    valueColor: Color,
    valueWeight: FontWeight,
    alignment: Alignment.Horizontal,
    modifier: Modifier = Modifier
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

/**
 * Route Owner untuk form Sesuaikan Stok (penyesuaian stok fisik / koreksi / rusak / saldo awal),
 * mengikuti struktur form Owner (Ponsel: header hijau melengkung + sheet putih + sticky footer;
 * Tablet >= 840dp: NavRail 88dp + panel hijau pratinjau 400dp + form putih bertumpuk 32dp).
 */
@Composable
internal fun OwnerSesuaikanStokFormRoute(
    uiState: StockOpnameUiState,
    onSelectProduct: (ProductStock) -> Unit,
    onActualQtyChanged: (String) -> Unit,
    onNotesChanged: (String) -> Unit,
    onOpeningDateChanged: (String) -> Unit,
    onAdjustmentTypeChanged: (StockAdjustmentType) -> Unit,
    onSubmit: () -> Unit,
    onDismissMessage: () -> Unit,
    onBack: () -> Unit,
    onStockClick: () -> Unit,
    onDashboardClick: () -> Unit,
    modifier: Modifier = Modifier,
    onUnitCostChanged: (String) -> Unit = {},
    onOpenProductPicker: () -> Unit = {},
) {
    val (navigateBack, handleNavSelect) = rememberCatalogBackHandler(
        onBack = onBack,
        onStockClick = onStockClick,
        onDashboardClick = onDashboardClick,
        activeNavDestination = DashboardNavDestination.STOK
    )

    var showProductPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    BackHandler(enabled = !showProductPicker && !showDatePicker) {
        navigateBack()
    }

    Box(modifier = modifier.fillMaxSize()) {
        OwnerSesuaikanStokFormScreen(
            uiState = uiState,
            onBack = navigateBack,
            onProductFieldClick = {
                onOpenProductPicker()
                showProductPicker = true
            },
            onAdjustmentTypeSelect = onAdjustmentTypeChanged,
            onActualQtyChange = onActualQtyChanged,
            onOpeningDateFieldClick = { showDatePicker = true },
            onNotesChange = onNotesChanged,
            onSubmit = onSubmit,
            onNavSelect = handleNavSelect,
            onUnitCostChange = onUnitCostChanged,
        )

        if (uiState.message != null || uiState.errorMessage != null) {
            TopFloatingCapsule(
                message = uiState.message,
                error = uiState.errorMessage,
                onDismiss = onDismissMessage,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 88.dp)
                    .zIndex(99f)
                    .testTag("stock-adjustment-form-toast")
            )
        }
    }

    if (showProductPicker) {
        ProductPickerModal(
            products = uiState.products,
            selectedProductId = uiState.selectedProduct?.productId,
            onSelect = { product ->
                onSelectProduct(product)
                showProductPicker = false
            },
            onDismiss = { showProductPicker = false }
        )
    }

    if (showDatePicker) {
        val todayIso = remember { LocalDate.now(OpnameWibZone).toString() }
        val initialIso = remember(uiState.openingDateInput) {
            runCatching { LocalDate.parse(uiState.openingDateInput) }
                .getOrNull()
                ?.toString()
                ?: todayIso
        }
        AppDatePickerDialog(
            initialDate = initialIso,
            title = "Tanggal saldo awal",
            subtitle = "Pilih tanggal berlakunya stok awal",
            initialMode = "Hari",
            onDismiss = { showDatePicker = false },
            onConfirm = { pickedIso ->
                onOpeningDateChanged(pickedIso)
                showDatePicker = false
            },
            onConfirmRange = { startIso, _, _ ->
                onOpeningDateChanged(startIso)
                showDatePicker = false
            }
        )
    }
}

@Composable
internal fun OwnerSesuaikanStokFormScreen(
    uiState: StockOpnameUiState,
    onBack: () -> Unit,
    onProductFieldClick: () -> Unit,
    onAdjustmentTypeSelect: (StockAdjustmentType) -> Unit,
    onActualQtyChange: (String) -> Unit,
    onOpeningDateFieldClick: () -> Unit,
    onNotesChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    onUnitCostChange: (String) -> Unit = {},
) {
    val selectedProduct = uiState.selectedProduct
    val unitLabel = selectedProduct?.unitName?.trim().orEmpty()
    val skuDisplay = selectedProduct?.sku?.trim()?.ifEmpty { "Tanpa SKU" } ?: "Belum dipilih"
    val categoryDisplay = selectedProduct?.categoryName?.trim()?.ifEmpty { "Tanpa kategori" } ?: "Produk aktif"
    val submitReady = selectedProduct != null && uiState.actualQty != null

    OwnerSecondaryFormScaffold(
        title = "Sesuaikan stok",
        modifier = modifier.testTag("owner-stock-adjustment-form-screen"),
        activeNavDestination = DashboardNavDestination.STOK,
        onNavSelect = onNavSelect,
        topBar = {
            OwnerSecondaryBackTopBar(
                title = "Sesuaikan stok",
                onBack = onBack,
                backTestTag = "stock-adjustment-form-back-btn"
            )
        },
        tabletHeroContent = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.Box,
                    tint = OnBrand,
                    size = 36.dp,
                    modifier = Modifier.offset(x = (-2).dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = selectedProduct?.productName ?: "Belum ada produk",
                    style = ownerTextStyle(
                        fontSize = 24.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = OnBrand,
                        letterSpacing = (-0.02).em
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(8.dp))

                val unitSuffix = if (unitLabel.isNotEmpty()) " \u00B7 $unitLabel" else ""
                Text(
                    text = "$skuDisplay \u00B7 $categoryDisplay$unitSuffix",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = OwnerOnGreenMuted
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(24.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.18f))
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Pratinjau penyesuaian",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = OwnerOnGreenMuted
                    ),
                    maxLines = 1,
                    modifier = Modifier.cssLineBoxHeight(18.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                val systemText = selectedProduct?.let { formatQtyWithUnit(it.quantity, unitLabel) } ?: "\u2014"
                val actualText = uiState.actualQty?.let { formatQtyWithUnit(it, unitLabel) } ?: "\u2014"
                val diffText = uiState.difference?.let {
                    formatSignedOpnameDiff(it, unitLabel, zeroWithUnit = true)
                } ?: "\u2014"
                val diffHeroColor = when {
                    uiState.difference == null -> OnBrand
                    uiState.difference!!.compareTo(BigDecimal.ZERO) == 0 -> OnBrand
                    else -> OpnameWarningHeroText
                }

                LabelValueRow(
                    label = "Stok sistem",
                    value = systemText,
                    labelColor = OwnerOnGreenMuted,
                    valueColor = OnBrand,
                    valueTestTag = "stock-adjustment-tablet-system"
                )
                Spacer(modifier = Modifier.height(8.dp))
                LabelValueRow(
                    label = "Stok fisik",
                    value = actualText,
                    labelColor = OwnerOnGreenMuted,
                    valueColor = OnBrand,
                    valueTestTag = "stock-adjustment-tablet-actual"
                )
                Spacer(modifier = Modifier.height(8.dp))
                LabelValueRow(
                    label = "Selisih",
                    value = diffText,
                    labelColor = OwnerOnGreenMuted,
                    valueColor = diffHeroColor,
                    valueTestTag = "stock-adjustment-tablet-diff"
                )
                Spacer(modifier = Modifier.height(8.dp))
                LabelValueRow(
                    label = "Jenis",
                    value = uiState.adjustmentType.label,
                    labelColor = OwnerOnGreenMuted,
                    valueColor = OnBrand
                )
            }
        },
        bottomBar = { isTablet ->
            StickyActionBar(
                enabled = submitReady,
                isSaving = uiState.isSubmitting,
                onSaveClick = onSubmit,
                buttonLabel = "Simpan penyesuaian",
                buttonTestTag = "stock-adjustment-submit",
                loadingTestTag = "stock-adjustment-submit-loading",
                modifier = if (isTablet) Modifier.padding(horizontal = 16.dp) else Modifier
            )
        }
    ) { isTablet ->
        OpnameFormFieldsContent(
            uiState = uiState,
            isTablet = isTablet,
            onProductFieldClick = onProductFieldClick,
            onAdjustmentTypeSelect = onAdjustmentTypeSelect,
            onActualQtyChange = onActualQtyChange,
            onOpeningDateFieldClick = onOpeningDateFieldClick,
            onNotesChange = onNotesChange,
            onUnitCostChange = onUnitCostChange,
        )
    }
}

@Composable
private fun OpnameFormFieldsContent(
    uiState: StockOpnameUiState,
    isTablet: Boolean,
    onProductFieldClick: () -> Unit,
    onAdjustmentTypeSelect: (StockAdjustmentType) -> Unit,
    onActualQtyChange: (String) -> Unit,
    onOpeningDateFieldClick: () -> Unit,
    onNotesChange: (String) -> Unit,
    onUnitCostChange: (String) -> Unit = {},
) {
    val product = uiState.selectedProduct
    val unitLabel = product?.unitName?.trim()?.ifEmpty { "pcs" } ?: "pcs"
    val isOpeningBalance = uiState.adjustmentType == StockAdjustmentType.OPENING_BALANCE

    val openingBalanceWarning = remember(product, isOpeningBalance) {
        if (isOpeningBalance && product != null && product.quantity.compareTo(BigDecimal.ZERO) != 0) {
            "Saldo awal hanya dapat dicatat saat stok sistem masih nol."
        } else {
            null
        }
    }

    val decimalError = remember(uiState.actualQty) {
        val qty = uiState.actualQty
        if (qty != null && qty.scale() > 2) "Jumlah stok maksimal 2 angka desimal." else null
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(text = "Produk")

        SelectField(
            label = "Pilih produk",
            value = product?.productName,
            placeholder = "Pilih produk",
            onClick = onProductFieldClick,
            testTag = "stock-adjustment-product-select"
        )

        if (product != null) {
            Spacer(modifier = Modifier.height(12.dp))
            OwnerOpnameProductMetaBlock(
                product = product,
                outletName = uiState.outletNameOf(product),
                difference = uiState.difference,
                showPhoneMetrics = !isTablet
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        SectionTitle(text = "Penyesuaian")

        Text(
            text = "Jenis penyesuaian",
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = Ink
            ),
            maxLines = 1,
            modifier = Modifier
                .padding(bottom = 8.dp)
                .cssLineBoxHeight(20.dp)
        )

        AdjustmentTypeSelectorGrid(
            selected = uiState.adjustmentType,
            onSelect = onAdjustmentTypeSelect
        )

        if (openingBalanceWarning != null) {
            Text(
                text = openingBalanceWarning,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = OwnerAmberInk
                ),
                modifier = Modifier
                    .padding(top = 8.dp)
                    .testTag("stock-adjustment-opening-warning")
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        FormField(
            label = "Stok fisik",
            value = uiState.actualQtyInput,
            onValueChange = onActualQtyChange,
            placeholder = "0",
            suffixText = unitLabel,
            errorText = decimalError,
            helperText = if (decimalError == null && uiState.difference != null && !isTablet) {
                val diffDisplay = formatSignedOpnameDiff(
                    uiState.difference!!,
                    unitLabel,
                    zeroWithUnit = true
                )
                "Selisih terhadap stok sistem: $diffDisplay"
            } else {
                null
            },
            helperTopPadding = 8.dp,
            tabularNumbers = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            testTag = "stock-adjustment-qty-input"
        )

        OwnerOpnameV1FormExtras(
            uiState = uiState,
            onUnitCostChange = onUnitCostChange,
            onOpeningDateFieldClick = onOpeningDateFieldClick,
        )

        Spacer(modifier = Modifier.height(20.dp))

        FormField(
            label = if (isOpeningBalance) "Catatan saldo awal" else "Alasan / catatan",
            optional = !isOpeningBalance,
            value = uiState.notesInput,
            onValueChange = onNotesChange,
            placeholder = "Contoh: stok fisik gudang belakang sudah dihitung ulang",
            singleLine = false,
            fieldHeight = 88.dp,
            multilineTopPadding = 16.dp,
            testTag = "stock-adjustment-notes-input"
        )
    }
}

@Composable
private fun OwnerOpnameProductMetaBlock(
    product: ProductStock,
    outletName: String?,
    difference: BigDecimal?,
    showPhoneMetrics: Boolean
) {
    val skuText = product.sku.trim().ifEmpty { "Tanpa SKU" }
    val categoryText = product.categoryName.trim().ifEmpty { "Tanpa kategori" }
    val unitLabel = product.unitName.trim()
    val systemQtyLabel = formatQtyWithUnit(product.quantity, unitLabel)
    val diffText = difference?.let { formatSignedOpnameDiff(it, unitLabel, zeroWithUnit = true) } ?: "\u2014"
    val diffColor = when {
        difference == null -> Muted
        difference.compareTo(BigDecimal.ZERO) == 0 -> Brand
        difference.signum() > 0 -> OwnerAmberInk
        else -> FieldErrorColor
    }
    val isAvailable = product.quantity.compareTo(BigDecimal.ZERO) > 0
    val dotColor = if (isAvailable) OwnerHistoryLunasDotColor else OwnerAmberInk
    val statusColor = if (isAvailable) Brand else OwnerAmberInk

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = listOfNotNull(outletName?.let { "Outlet $it" }, skuText, categoryText).joinToString(" \u00B7 "),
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

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = if (isAvailable) "Tersedia" else "Habis",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor
                    ),
                    maxLines = 1,
                    modifier = Modifier.cssLineBoxHeight(18.dp)
                )
            }
        }

        if (showPhoneMetrics) {
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Stok sistem",
                        style = ownerTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Normal,
                            color = Muted
                        ),
                        maxLines = 1,
                        modifier = Modifier.cssLineBoxHeight(16.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = systemQtyLabel,
                        style = ownerTextStyle(
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink,
                            tabularNumbers = true
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .cssLineBoxHeight(20.dp)
                            .testTag("stock-adjustment-system-stock")
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .drawBehind {
                            val strokePx = 1.dp.toPx()
                            drawLine(
                                color = OwnerBorder,
                                start = Offset(strokePx / 2f, 0f),
                                end = Offset(strokePx / 2f, size.height),
                                strokeWidth = strokePx
                            )
                        }
                        .padding(start = 16.dp)
                ) {
                    Text(
                        text = "Selisih",
                        style = ownerTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Normal,
                            color = Muted
                        ),
                        maxLines = 1,
                        modifier = Modifier.cssLineBoxHeight(16.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = diffText,
                        style = ownerTextStyle(
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = diffColor,
                            tabularNumbers = true
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .cssLineBoxHeight(20.dp)
                            .testTag("stock-adjustment-diff-preview")
                    )
                }
            }
        }
    }
}

@Composable
private fun AdjustmentTypeSelectorGrid(
    selected: StockAdjustmentType,
    onSelect: (StockAdjustmentType) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StockAdjustmentType.entries.chunked(2).forEach { rowTypes ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowTypes.forEach { type ->
                    AdjustmentTypeTile(
                        type = type,
                        selected = type == selected,
                        onClick = { onSelect(type) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                if (rowTypes.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AdjustmentTypeTile(
    type: StockAdjustmentType,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    val borderColor = if (selected) Brand else OwnerBorder
    val borderWidth = if (selected) 2.dp else 1.dp
    val backgroundColor = if (selected) BrandTint.copy(alpha = 0.28f) else SurfaceWhite

    Column(
        modifier = modifier
            .heightIn(min = 72.dp)
            .clip(shape)
            .background(backgroundColor)
            .border(borderWidth, borderColor, shape)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("stock-adjustment-type-${type.apiValue}"),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = type.label,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) Brand else Ink
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.cssLineBoxHeight(18.dp)
        )
        Text(
            text = type.description,
            style = ownerTextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

internal fun sampleReferenceOwnerStockOpnameProducts(): List<ProductStock> = listOf(
    ProductStock(
        productId = "p1",
        sku = "SMN-50K",
        productName = "Semen Tiga Roda 50 kg",
        categoryName = "Semen & Perekat",
        unitName = "sak",
        quantity = BigDecimal("40"),
        minStock = BigDecimal("20"),
        priceBuy = BigDecimal("54000"),
        priceRetail = BigDecimal("68000"),
        priceContractor = BigDecimal("63500"),
        discount = BigDecimal.ZERO,
        isActive = true
    ),
    ProductStock(
        productId = "p2",
        sku = "BES-10M",
        productName = "Besi Beton Polos 10 mm SNI",
        categoryName = "Besi & Baja",
        unitName = "batang",
        quantity = BigDecimal("18"),
        minStock = BigDecimal("15"),
        priceBuy = BigDecimal("64000"),
        priceRetail = BigDecimal("82000"),
        priceContractor = BigDecimal("77000"),
        discount = BigDecimal("2000"),
        isActive = true
    ),
    ProductStock(
        productId = "p3",
        sku = "CAT-005",
        productName = "Cat Tembok Dulux 5 kg Putih",
        categoryName = "Cat & Finishing",
        unitName = "pail",
        quantity = BigDecimal("12"),
        minStock = BigDecimal("6"),
        priceBuy = BigDecimal("162000"),
        priceRetail = BigDecimal("198000"),
        priceContractor = BigDecimal("185000"),
        discount = BigDecimal("5000"),
        isActive = true
    ),
    ProductStock(
        productId = "p4",
        sku = "PKU-007",
        productName = "Paku Kayu 7 cm",
        categoryName = "Besi & Baja",
        unitName = "kg",
        quantity = BigDecimal("9"),
        minStock = BigDecimal("10"),
        priceBuy = BigDecimal("18000"),
        priceRetail = BigDecimal("24000"),
        priceContractor = BigDecimal("22000"),
        discount = BigDecimal.ZERO,
        isActive = true
    )
)

internal fun sampleReferenceOwnerStockAdjustments(): Map<String, StockAdjustment> = mapOf(
    "p1" to StockAdjustment(
        id = "adj-1",
        productId = "p1",
        sku = "SMN-50K",
        productName = "Semen Tiga Roda 50 kg",
        categoryName = "Semen & Perekat",
        unitName = "sak",
        adjustmentType = "OPNAME",
        adjustmentTypeLabel = "Opname",
        qtyBefore = BigDecimal("40"),
        qtyAfter = BigDecimal("40"),
        difference = BigDecimal.ZERO,
        reason = "Hitung rutin gudang",
        userId = "u1",
        source = "MOBILE",
        occurredOn = "2026-12-01",
        createdAt = "2026-12-01T10:15:00Z"
    ),
    "p2" to StockAdjustment(
        id = "adj-2",
        productId = "p2",
        sku = "BES-10M",
        productName = "Besi Beton Polos 10 mm SNI",
        categoryName = "Besi & Baja",
        unitName = "batang",
        adjustmentType = "DAMAGE",
        adjustmentTypeLabel = "Rusak/Retur",
        qtyBefore = BigDecimal("20"),
        qtyAfter = BigDecimal("18"),
        difference = BigDecimal("-2"),
        reason = "Bengkok pengiriman",
        userId = "u1",
        source = "MOBILE",
        occurredOn = "2026-12-01",
        createdAt = "2026-12-01T14:20:00Z"
    ),
    "p3" to StockAdjustment(
        id = "adj-3",
        productId = "p3",
        sku = "CAT-005",
        productName = "Cat Tembok Dulux 5 kg Putih",
        categoryName = "Cat & Finishing",
        unitName = "pail",
        adjustmentType = "CORRECTION",
        adjustmentTypeLabel = "Koreksi",
        qtyBefore = BigDecimal("10"),
        qtyAfter = BigDecimal("12"),
        difference = BigDecimal("2"),
        reason = "Selisih rak Display",
        userId = "u1",
        source = "MOBILE",
        occurredOn = "2026-12-02",
        createdAt = "2026-12-02T08:40:00Z"
    )
)

@Preview(
    name = "Owner Sesuaikan Stok - Ponsel",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerSesuaikanStokPhonePreview() {
    DagaraTheme {
        val sample = sampleReferenceOwnerStockOpnameProducts()
        val adjustments = sampleReferenceOwnerStockAdjustments()
        val summary = computeOwnerStockOpnameSummary(
            displayedProducts = sample,
            totalLoadedSourceCount = sample.size,
            totalProductsFromServer = 128L,
            latestAdjustmentsByProductId = adjustments
        )
        OwnerSesuaikanStokDataScreen(
            summary = summary,
            products = sample,
            latestAdjustmentsByProductId = adjustments,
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
            onOpenForm = {},
            onProductClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {}
        )
    }
}

@Preview(
    name = "Owner Sesuaikan Stok - Form Ponsel",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerSesuaikanStokFormPhonePreview() {
    DagaraTheme {
        val sample = sampleReferenceOwnerStockOpnameProducts()
        OwnerSesuaikanStokFormScreen(
            uiState = StockOpnameUiState(
                products = sample,
                selectedProduct = sample.first(),
                actualQtyInput = "38",
                adjustmentType = StockAdjustmentType.OPNAME,
                notesInput = "Selisih 2 sak ditemukan pecah kemasan"
            ),
            onBack = {},
            onProductFieldClick = {},
            onAdjustmentTypeSelect = {},
            onActualQtyChange = {},
            onOpeningDateFieldClick = {},
            onNotesChange = {},
            onSubmit = {},
            onNavSelect = {}
        )
    }
}
