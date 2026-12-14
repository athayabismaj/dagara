package id.dagara.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import id.dagara.app.data.model.PurchaseSummary
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.purchasehistory.PurchaseError
import id.dagara.app.ui.purchasehistory.PurchaseHistoryUiState
import id.dagara.app.ui.purchasehistory.PurchaseSortOrder
import id.dagara.app.ui.purchasehistory.filterAndSortPurchases
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

private val PURCHASE_WIB_ZONE = ZoneId.of("Asia/Jakarta")

@Immutable
internal data class OwnerPurchaseSummaryUiState(
    val totalAmount: BigDecimal = BigDecimal.ZERO,
    val totalNotes: Long = 0L,
    val paidTotal: BigDecimal = BigDecimal.ZERO,
    val debtTotal: BigDecimal = BigDecimal.ZERO
)

/**
 * TODO: Ringkasan header ("Lunas" & "Hutang") saat ini memakai sisa hutang terbuka per `purchaseId`
 * dari `getPayables` karena `PurchaseSummary` belum memiliki field status/`paidAmount`/`remainingAmount`
 * dan `PurchaseSummaryPage` belum mengembalikan agregat lintas halaman. Konfirmasikan definisi untuk
 * nota yang dibayar sebagian (DP): apakah "Lunas" menghitung porsi terbayar agar Total pembelian =
 * Lunas + Hutang, atau hanya nota yang berstatus Lunas penuh.
 */
internal fun computeOwnerPurchaseSummary(
    displayedPurchases: List<PurchaseSummary>,
    totalLoadedSourceCount: Int,
    totalPurchasesFromServer: Long,
    unpaidPayableByPurchaseId: Map<String, BigDecimal>
): OwnerPurchaseSummaryUiState {
    var totalAmount = BigDecimal.ZERO
    var paidTotal = BigDecimal.ZERO
    var debtTotal = BigDecimal.ZERO

    displayedPurchases.forEach { purchase ->
        val txTotal = purchase.total.coerceAtLeast(BigDecimal.ZERO)
        val remaining = (unpaidPayableByPurchaseId[purchase.id] ?: BigDecimal.ZERO)
            .coerceIn(BigDecimal.ZERO, txTotal)
        val paidPart = txTotal.subtract(remaining).coerceAtLeast(BigDecimal.ZERO)

        totalAmount = totalAmount.add(txTotal)
        paidTotal = paidTotal.add(paidPart)
        debtTotal = debtTotal.add(remaining)
    }

    val totalNotes = when {
        displayedPurchases.isEmpty() -> 0L
        displayedPurchases.size < totalLoadedSourceCount -> displayedPurchases.size.toLong()
        else -> totalPurchasesFromServer.coerceAtLeast(displayedPurchases.size.toLong())
    }

    return OwnerPurchaseSummaryUiState(
        totalAmount = totalAmount,
        totalNotes = totalNotes,
        paidTotal = paidTotal,
        debtTotal = debtTotal
    )
}

internal fun PurchaseHistoryUiState.toOwnerPurchaseSummary(): OwnerPurchaseSummaryUiState =
    computeOwnerPurchaseSummary(
        displayedPurchases = visiblePurchases,
        totalLoadedSourceCount = purchases.size,
        totalPurchasesFromServer = totalPurchases,
        unpaidPayableByPurchaseId = unpaidPayableByPurchaseId
    )

internal fun purchaseSortOrderShortLabel(order: PurchaseSortOrder): String = when (order) {
    PurchaseSortOrder.NEWEST -> "Urut: Terbaru"
    PurchaseSortOrder.NAME_ASC -> "Urut: Nama (A–Z)"
    PurchaseSortOrder.HIGHEST_AMOUNT -> "Urut: Terbesar"
    PurchaseSortOrder.DUE_NEAREST -> "Urut: Tempo"
}

@Immutable
internal data class OwnerPurchaseEmptySpec(
    val title: String,
    val description: String?
)

internal fun ownerPurchaseEmptySpec(
    hasActiveFilterOrSearch: Boolean
): OwnerPurchaseEmptySpec = if (hasActiveFilterOrSearch) {
    OwnerPurchaseEmptySpec(
        title = "Pembelian tidak ditemukan",
        description = "Tidak ada pembelian yang cocok dengan filter atau kata kunci saat ini."
    )
} else {
    // TODO: Desain final keadaan belum ada transaksi pembelian sama sekali (tanpa filter) mengikuti halaman Riwayat Penjualan; tanpa tombol tambahan.
    OwnerPurchaseEmptySpec(
        title = "Belum ada transaksi pembelian",
        description = null
    )
}

internal fun hasActivePurchaseFilterOrSearch(
    state: PurchaseHistoryUiState,
    todayStr: String = LocalDate.now(PURCHASE_WIB_ZONE).toString()
): Boolean {
    val period = state.selectedPeriodType.trim()
    val isDefaultToday = period.equals("Hari Ini", ignoreCase = true) || period.equals("Hari", ignoreCase = true)
    val isAll = period.equals("Semua", ignoreCase = true)
    val startDay = state.startDate?.take(10)
    val endDay = state.endDate?.take(10)
    val isNonDefaultDate = (!isDefaultToday && !isAll) ||
        (!isAll && ((startDay != null && startDay != todayStr) || (endDay != null && endDay != todayStr)))

    return state.searchQuery.isNotBlank() ||
        state.selectedSupplierId != null ||
        isNonDefaultDate
}

@Composable
internal fun OwnerPurchaseSummaryHero(
    summary: OwnerPurchaseSummaryUiState,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    val countText = remember(summary.totalNotes) { formatHistoryCountLabel(summary.totalNotes, "nota") }
    val paidText = remember(summary.paidTotal) { formatSalesColumnCompactRupiah(summary.paidTotal) }
    val debtText = remember(summary.debtTotal) { formatSalesColumnCompactRupiah(summary.debtTotal) }

    OwnerHistoryHeroSummary(
        totalLabel = "Total pembelian",
        totalAmount = summary.totalAmount,
        totalTestTag = "purchase-summary-total-amount",
        metrics = listOf(
            OwnerHistoryHeroMetric("Total nota", countText, "purchase-summary-count"),
            OwnerHistoryHeroMetric("Lunas", paidText, "purchase-summary-paid"),
            OwnerHistoryHeroMetric("Hutang", debtText, "purchase-summary-debt")
        ),
        modifier = modifier,
        isTablet = isTablet
    )
}

@Composable
internal fun OwnerRiwayatPembelianRoute(
    uiState: PurchaseHistoryUiState,
    isSearchExpanded: Boolean,
    showFilterPopup: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onDismissFilter: () -> Unit,
    onApplyFilter: (String?, String?, String?, String, PurchaseSortOrder) -> Unit,
    onRefresh: () -> Unit,
    onShowDetail: (String) -> Unit,
    onDismissDetail: () -> Unit,
    onLoadNextPage: () -> Unit,
    onRetryLoadMore: (Int) -> Unit,
    onBack: (() -> Unit)?,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onDismissError: () -> Unit,
    onSupplierClick: ((String) -> Unit)? = null
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val navigateBack: () -> Unit = onBack ?: {
        destinationNavigator?.invoke(AdminDestination.TransactionsHub) ?: onDashboardClick()
    }

    BackHandler(enabled = isSearchExpanded) {
        onCloseSearch()
    }
    BackHandler(enabled = !isSearchExpanded) {
        navigateBack()
    }

    fun handleNavSelect(destination: DashboardNavDestination) {
        when (destination) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                navigateBack()
            DashboardNavDestination.KEUANGAN ->
                destinationNavigator?.invoke(AdminDestination.FinanceHub) ?: onReceivablesClick()
            DashboardNavDestination.STOK ->
                destinationNavigator?.invoke(AdminDestination.StockHub) ?: onProductsClick()
            DashboardNavDestination.MENU ->
                destinationNavigator?.invoke(AdminDestination.MoreHub) ?: onSettingsClick()
        }
    }

    // Akumulasi halaman dari PurchaseHistoryUiState agar mendukung infinite scroll seperti Pelanggan/Supplier
    val serverQueryKey = remember(
        uiState.selectedSupplierId,
        uiState.selectedPeriodType,
        uiState.startDate,
        uiState.endDate
    ) {
        listOf(uiState.selectedSupplierId, uiState.selectedPeriodType, uiState.startDate, uiState.endDate)
    }
    var accumulatedPurchases by remember { mutableStateOf<List<PurchaseSummary>>(emptyList()) }
    var lastLoadedPage by remember { mutableIntStateOf(0) }
    var lastQueryKey by remember { mutableStateOf(serverQueryKey) }

    LaunchedEffect(uiState.purchases, uiState.page, uiState.isLoading, uiState.errorMessage, serverQueryKey) {
        if (serverQueryKey != lastQueryKey) {
            accumulatedPurchases = emptyList()
            lastLoadedPage = 0
            lastQueryKey = serverQueryKey
        }
        if (!uiState.isLoading && uiState.errorMessage == null) {
            if (uiState.page <= 1) {
                accumulatedPurchases = uiState.purchases
                lastLoadedPage = 1
            } else if (uiState.page > lastLoadedPage) {
                accumulatedPurchases = (accumulatedPurchases + uiState.purchases).distinctBy { it.id }
                lastLoadedPage = uiState.page
            } else if (uiState.page == lastLoadedPage) {
                val updatedById = uiState.purchases.associateBy { it.id }
                accumulatedPurchases = accumulatedPurchases.map { existing ->
                    updatedById[existing.id] ?: existing
                }
            }
        }
    }

    val displayedPurchases = remember(
        accumulatedPurchases,
        uiState.searchQuery,
        uiState.selectedSupplierId,
        uiState.selectedPeriodType,
        uiState.startDate,
        uiState.endDate,
        uiState.sortOrder
    ) {
        filterAndSortPurchases(
            purchases = accumulatedPurchases,
            searchQuery = uiState.searchQuery,
            selectedSupplierId = uiState.selectedSupplierId,
            selectedPeriodType = uiState.selectedPeriodType,
            startDate = uiState.startDate,
            endDate = uiState.endDate,
            sortOrder = uiState.sortOrder
        )
    }

    val todayStr = remember { LocalDate.now(PURCHASE_WIB_ZONE).toString() }
    val hasActiveFilterOrSearch = remember(
        uiState.searchQuery,
        uiState.selectedSupplierId,
        uiState.selectedPeriodType,
        uiState.startDate,
        uiState.endDate,
        todayStr
    ) {
        hasActivePurchaseFilterOrSearch(uiState, todayStr)
    }

    val emptySpec = remember(hasActiveFilterOrSearch) {
        ownerPurchaseEmptySpec(hasActiveFilterOrSearch = hasActiveFilterOrSearch)
    }
    val summary = remember(
        displayedPurchases,
        accumulatedPurchases.size,
        uiState.totalPurchases,
        uiState.unpaidPayableByPurchaseId
    ) {
        computeOwnerPurchaseSummary(
            displayedPurchases = displayedPurchases,
            totalLoadedSourceCount = accumulatedPurchases.size,
            totalPurchasesFromServer = uiState.totalPurchases,
            unpaidPayableByPurchaseId = uiState.unpaidPayableByPurchaseId
        )
    }
    val sortLabel = remember(uiState.sortOrder) {
        purchaseSortOrderShortLabel(uiState.sortOrder)
    }

    val hasMorePages = uiState.page < uiState.totalPages
    val isLoadMoreError = uiState.errorMessage != null && accumulatedPurchases.isNotEmpty() && uiState.page > lastLoadedPage
    val footerStatus = when {
        accumulatedPurchases.isEmpty() -> PelangganFooterStatus.NONE
        uiState.isLoading -> PelangganFooterStatus.LOADING
        isLoadMoreError -> PelangganFooterStatus.ERROR
        !hasMorePages -> PelangganFooterStatus.END_OF_LIST
        else -> PelangganFooterStatus.NONE
    }

    val isInitialLoading = uiState.isLoading && accumulatedPurchases.isEmpty()
    val isInitialError = uiState.errorMessage != null && accumulatedPurchases.isEmpty() && !uiState.isLoading
    val showEmptyState = !isInitialLoading && !isInitialError && displayedPurchases.isEmpty()

    val showInlineDetail = uiState.isLoadingDetail || uiState.selectedPurchase != null
    if (showInlineDetail) {
        BackHandler {
            onDismissDetail()
        }
        val inlineDetailUiState = remember(uiState.selectedPurchase, uiState.isLoadingDetail, uiState.errorMessage) {
            val detail = uiState.selectedPurchase
            OwnerPurchaseDetailUiState(
                purchase = detail,
                matchingPayable = null,
                isLoading = uiState.isLoadingDetail,
                errorMessage = if (detail == null && !uiState.isLoadingDetail) uiState.errorMessage else null
            )
        }
        OwnerDetailNotaPembelianHost(
            uiState = inlineDetailUiState,
            onBack = onDismissDetail,
            onRetry = { uiState.selectedPurchase?.id?.let(onShowDetail) },
            onSupplierClick = onSupplierClick,
            onNavSelect = ::handleNavSelect
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        RefreshableContent(
            isRefreshing = uiState.isLoading && uiState.page <= 1 && accumulatedPurchases.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            if (isInitialLoading || isInitialError || showEmptyState) {
                OwnerRiwayatPembelianScreen(
                    summary = summary,
                    sortLabel = sortLabel,
                    isSearchExpanded = isSearchExpanded,
                    searchQuery = uiState.searchQuery,
                    isLoading = isInitialLoading,
                    errorMessage = if (isInitialError) uiState.errorMessage else null,
                    purchases = emptyList(),
                    emptyTitle = emptySpec.title,
                    emptyDescription = emptySpec.description,
                    onBack = navigateBack,
                    onOpenSearch = onOpenSearch,
                    onCloseSearch = onCloseSearch,
                    onSearchChanged = onSearchChanged,
                    onOpenFilter = onOpenFilter,
                    onNavSelect = ::handleNavSelect,
                    onRetry = onRefresh
                )
            } else {
                OwnerRiwayatPembelianDataScreen(
                    summary = summary,
                    purchases = displayedPurchases,
                    unpaidPayableByPurchaseId = uiState.unpaidPayableByPurchaseId,
                    sortLabel = sortLabel,
                    footerStatus = footerStatus,
                    hasMorePages = hasMorePages,
                    isSearchExpanded = isSearchExpanded,
                    searchQuery = uiState.searchQuery,
                    onBack = navigateBack,
                    onOpenSearch = onOpenSearch,
                    onCloseSearch = onCloseSearch,
                    onSearchChanged = onSearchChanged,
                    onOpenFilter = onOpenFilter,
                    onPurchaseClick = onShowDetail,
                    onLoadMore = onLoadNextPage,
                    onRetryLoadMore = { onRetryLoadMore((lastLoadedPage + 1).coerceAtLeast(1)) },
                    onNavSelect = ::handleNavSelect
                )
            }
        }

        if (displayedPurchases.isNotEmpty() && !isLoadMoreError) {
            TopFloatingCapsule(
                message = null,
                error = uiState.errorMessage,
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
        OwnerPurchaseFilterModal(
            state = uiState,
            onDismiss = onDismissFilter,
            onApplyFilter = onApplyFilter
        )
    }
}

@Composable
internal fun OwnerRiwayatPembelianScreen(
    summary: OwnerPurchaseSummaryUiState,
    sortLabel: String,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isLoading: Boolean,
    errorMessage: String?,
    purchases: List<PurchaseSummary>,
    emptyTitle: String,
    emptyDescription: String?,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true,
    onRetry: () -> Unit = {},
    dataContent: @Composable (isTablet: Boolean) -> Unit = {}
) {
    OwnerHistoryResponsiveLayout(
        title = "Riwayat Pembelian",
        panelTitle = "Daftar pembelian",
        sortLabel = sortLabel,
        sortLabelTestTag = "purchase-history-sort-label",
        searchPlaceholder = "Cari nota atau supplier...",
        backTestTag = "purchase-history-back-btn",
        searchTestTag = "purchase-history-toggle-search",
        filterTestTag = "purchase-history-open-filters",
        searchBackTestTag = "purchase-history-search-back",
        searchInputTestTag = "purchase-history-search",
        searchClearTestTag = "purchase-history-search-clear",
        searchContentDescription = "Cari pembelian",
        filterContentDescription = "Filter pembelian",
        isSearchExpanded = isSearchExpanded,
        searchQuery = searchQuery,
        isLoading = isLoading,
        errorMessage = errorMessage,
        isEmpty = purchases.isEmpty(),
        emptyTitle = emptyTitle,
        emptyDescription = emptyDescription,
        onBack = onBack,
        onOpenSearch = onOpenSearch,
        onCloseSearch = onCloseSearch,
        onSearchChanged = onSearchChanged,
        onOpenFilter = onOpenFilter,
        onNavSelect = onNavSelect,
        heroSummary = { isTablet -> OwnerPurchaseSummaryHero(summary = summary, isTablet = isTablet) },
        loadingContent = { isTablet -> OwnerHistoryLoadingSkeleton(compact = !isTablet) },
        errorContent = { message ->
            PurchaseError(message = message, onRefresh = onRetry)
        },
        dataContent = dataContent,
        modifier = modifier,
        autoFocusSearch = autoFocusSearch
    )
}

@Composable
internal fun OwnerRiwayatPembelianDataScreen(
    summary: OwnerPurchaseSummaryUiState,
    purchases: List<PurchaseSummary>,
    unpaidPayableByPurchaseId: Map<String, BigDecimal>,
    sortLabel: String,
    footerStatus: PelangganFooterStatus,
    hasMorePages: Boolean,
    isSearchExpanded: Boolean,
    searchQuery: String,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onPurchaseClick: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true,
    listState: LazyListState = rememberLazyListState()
) {
    OwnerHistoryDataLayout(
        items = purchases,
        itemKey = { it.id },
        title = "Riwayat Pembelian",
        panelTitle = "Daftar pembelian",
        sortLabel = sortLabel,
        sortLabelTestTag = "purchase-history-sort-label",
        searchPlaceholder = "Cari nota atau supplier...",
        backTestTag = "purchase-history-back-btn",
        searchTestTag = "purchase-history-toggle-search",
        filterTestTag = "purchase-history-open-filters",
        searchBackTestTag = "purchase-history-search-back",
        searchInputTestTag = "purchase-history-search",
        searchClearTestTag = "purchase-history-search-clear",
        searchContentDescription = "Cari pembelian",
        filterContentDescription = "Filter pembelian",
        listTestTag = "owner-purchase-lazy-list",
        headerCapKey = "purchase-header-cap",
        topControlsKey = "purchase-top-controls",
        footerKey = "purchase-footer",
        loadingText = "Memuat pembelian lainnya\u2026",
        endText = "Semua pembelian sudah ditampilkan",
        footerTestTag = "purchase-list-footer",
        retryTestTag = "purchase-footer-retry",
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
        heroSummary = { isTablet -> OwnerPurchaseSummaryHero(summary = summary, isTablet = isTablet) },
        itemContent = { purchase ->
            val remaining = (unpaidPayableByPurchaseId[purchase.id] ?: BigDecimal.ZERO)
                .coerceAtLeast(BigDecimal.ZERO)
            PurchaseRow(
                purchase = purchase,
                isUnpaid = remaining > BigDecimal.ZERO,
                onClick = { onPurchaseClick(purchase.id) }
            )
        },
        modifier = modifier,
        autoFocusSearch = autoFocusSearch,
        listState = listState
    )
}

@Composable
internal fun PurchaseRow(
    purchase: PurchaseSummary,
    isUnpaid: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val supplierTitle = purchase.supplierName.ifBlank { "Tanpa Supplier" }
    val invoiceLabel = purchase.invoiceNo?.trim()?.takeIf { it.isNotEmpty() } ?: "Tanpa no. nota"
    val statusLabel = if (isUnpaid) "Hutang" else "Lunas"
    val statusColor = if (isUnpaid) OwnerAmberInk else Brand
    val dotColor = if (isUnpaid) OwnerHistoryAmberDotColor else OwnerHistoryLunasDotColor
    val totalLabel = formatRupiahWhole(purchase.total)
    val dateLabel = formatPurchaseShortDateTime(purchase.receivedAt.ifBlank { purchase.createdAt })

    OwnerHistoryTransactionRow(
        title = supplierTitle,
        codeLabel = invoiceLabel,
        statusLabel = statusLabel,
        statusTextColor = statusColor,
        statusDotColor = dotColor,
        icon = OwnerIcons.Truck,
        iconTint = Brand,
        iconSize = 22.dp,
        totalLabel = totalLabel,
        dateLabel = dateLabel,
        rowTestTag = "purchase-row-${purchase.id}",
        onClick = onClick,
        modifier = modifier
    )
}

@Composable
internal fun PurchaseStatusDot(
    isUnpaid: Boolean,
    modifier: Modifier = Modifier
) {
    OwnerHistoryStatusDot(
        color = if (isUnpaid) OwnerHistoryAmberDotColor else OwnerHistoryLunasDotColor,
        modifier = modifier
    )
}

internal fun formatPurchaseShortDateTime(
    raw: String,
    currentYear: Int = LocalDate.now(PURCHASE_WIB_ZONE).year
): String = formatHistoryShortDateTime(raw = raw, currentYear = currentYear)

internal fun sampleReferencePurchases(): List<PurchaseSummary> = listOf(
    PurchaseSummary(
        id = "p1",
        supplierId = "s1",
        supplierName = "Supri",
        invoiceNo = "BM-20261123-001",
        total = BigDecimal("380000"),
        receivedAt = "2026-11-23T11:32:00Z",
        createdAt = "2026-11-23T11:32:00Z"
    ),
    PurchaseSummary(
        id = "p2",
        supplierId = "s2",
        supplierName = "CV Sinar Baja",
        invoiceNo = "BM-20261122-003",
        total = BigDecimal("2600000"),
        receivedAt = "2026-11-22T09:41:00Z",
        createdAt = "2026-11-22T09:41:00Z"
    ),
    PurchaseSummary(
        id = "p3",
        supplierId = "s3",
        supplierName = "Toko Bangunan Jaya",
        invoiceNo = "BM-20261122-002",
        total = BigDecimal("1250000"),
        receivedAt = "2026-11-22T07:05:00Z",
        createdAt = "2026-11-22T07:05:00Z"
    ),
    PurchaseSummary(
        id = "p4",
        supplierId = "s1",
        supplierName = "Supri",
        invoiceNo = "BM-20261121-001",
        total = BigDecimal("760000"),
        receivedAt = "2026-11-21T02:48:00Z",
        createdAt = "2026-11-21T02:48:00Z"
    ),
    PurchaseSummary(
        id = "p5",
        supplierId = "s4",
        supplierName = "PT Sumber Bangunan",
        invoiceNo = "BM-20261120-002",
        total = BigDecimal("7600000"),
        receivedAt = "2026-11-20T09:20:00Z",
        createdAt = "2026-11-20T09:20:00Z"
    ),
    PurchaseSummary(
        id = "p6",
        supplierId = "s5",
        supplierName = "UD Maju Jaya",
        invoiceNo = "BM-20261119-001",
        total = BigDecimal("540000"),
        receivedAt = "2026-11-19T03:12:00Z",
        createdAt = "2026-11-19T03:12:00Z"
    )
)

internal fun sampleReferencePurchasePayables(): Map<String, BigDecimal> = mapOf(
    "p2" to BigDecimal("2600000"),
    "p5" to BigDecimal("7600000")
)

@Preview(
    name = "Owner Riwayat Pembelian - Kosong Ponsel (390x844)",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerRiwayatPembelianEmptyPhonePreview() {
    TbterminalappTheme {
        val spec = ownerPurchaseEmptySpec(hasActiveFilterOrSearch = false)
        OwnerRiwayatPembelianScreen(
            summary = OwnerPurchaseSummaryUiState(),
            sortLabel = "Urut: Terbaru",
            isSearchExpanded = false,
            searchQuery = "",
            isLoading = false,
            errorMessage = null,
            purchases = emptyList(),
            emptyTitle = spec.title,
            emptyDescription = spec.description,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Owner Riwayat Pembelian - Tidak Ditemukan Ponsel (390x844)",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerRiwayatPembelianNotFoundPhonePreview() {
    TbterminalappTheme {
        val spec = ownerPurchaseEmptySpec(hasActiveFilterOrSearch = true)
        OwnerRiwayatPembelianScreen(
            summary = OwnerPurchaseSummaryUiState(),
            sortLabel = "Urut: Terbaru",
            isSearchExpanded = false,
            searchQuery = "",
            isLoading = false,
            errorMessage = null,
            purchases = emptyList(),
            emptyTitle = spec.title,
            emptyDescription = spec.description,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Owner Riwayat Pembelian - Kosong Tablet (1024x768)",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerRiwayatPembelianEmptyTabletPreview() {
    TbterminalappTheme {
        val spec = ownerPurchaseEmptySpec(hasActiveFilterOrSearch = false)
        OwnerRiwayatPembelianScreen(
            summary = OwnerPurchaseSummaryUiState(),
            sortLabel = "Urut: Terbaru",
            isSearchExpanded = false,
            searchQuery = "",
            isLoading = false,
            errorMessage = null,
            purchases = emptyList(),
            emptyTitle = spec.title,
            emptyDescription = spec.description,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Owner Riwayat Pembelian - Data Ponsel (390x880)",
    widthDp = 390,
    heightDp = 880,
    showBackground = true
)
@Composable
internal fun OwnerRiwayatPembelianDataPhonePreview() {
    TbterminalappTheme {
        val sample = sampleReferencePurchases()
        val payables = sampleReferencePurchasePayables()
        val summary = computeOwnerPurchaseSummary(
            displayedPurchases = sample,
            totalLoadedSourceCount = sample.size,
            totalPurchasesFromServer = sample.size.toLong(),
            unpaidPayableByPurchaseId = payables
        )
        OwnerRiwayatPembelianDataScreen(
            summary = summary,
            purchases = sample,
            unpaidPayableByPurchaseId = payables,
            sortLabel = "Urut: Terbaru",
            footerStatus = PelangganFooterStatus.END_OF_LIST,
            hasMorePages = false,
            isSearchExpanded = false,
            searchQuery = "",
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onPurchaseClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Owner Riwayat Pembelian - Data Tablet (1024x768)",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerRiwayatPembelianDataTabletPreview() {
    TbterminalappTheme {
        val sample = sampleReferencePurchases()
        val payables = sampleReferencePurchasePayables()
        val summary = computeOwnerPurchaseSummary(
            displayedPurchases = sample,
            totalLoadedSourceCount = sample.size,
            totalPurchasesFromServer = sample.size.toLong(),
            unpaidPayableByPurchaseId = payables
        )
        OwnerRiwayatPembelianDataScreen(
            summary = summary,
            purchases = sample,
            unpaidPayableByPurchaseId = payables,
            sortLabel = "Urut: Terbaru",
            footerStatus = PelangganFooterStatus.END_OF_LIST,
            hasMorePages = false,
            isSearchExpanded = false,
            searchQuery = "",
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onPurchaseClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}
