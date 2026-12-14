package id.dagara.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.model.ReceivablePaymentReceipt
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.dashboard.LocalBackofficePageNavigation
import id.dagara.app.ui.dashboard.cashier.LocalCashierScreenChrome
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.receivablepayments.ReceivablePaymentHistoryUiState
import id.dagara.app.ui.receivablepayments.ReceivablePaymentMethodFilter
import id.dagara.app.ui.receivablepayments.ReceivablePaymentStatusFilter
import id.dagara.app.ui.receivablepayments.printReceivablePaymentReceipt
import id.dagara.app.ui.receivablepayments.toReceivablePaymentReceipt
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
import id.dagara.app.ui.theme.OwnerQuickActionSurface
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private val PembayaranPiutangWibZone = ZoneId.of("Asia/Jakarta")
private val PEMBAYARAN_PIUTANG_SHEET_BREAKPOINT = 840.dp
private val PaymentDangerBorderColor = Color(0xFFF0B4C3)

@Immutable
internal data class OwnerPembayaranPiutangSummaryUiState(
    val totalAmount: BigDecimal = BigDecimal.ZERO,
    val totalTransactions: Long = 0L,
    val paidCount: Long = 0L,
    val nonCashTotal: BigDecimal = BigDecimal.ZERO
)

@Immutable
internal data class OwnerPembayaranPiutangEmptySpec(
    val title: String,
    val description: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val actionLabel: String
)

internal fun computeOwnerPembayaranPiutangSummary(
    displayedPayments: List<ReceivablePaymentHistory>,
    totalLoadedSourceCount: Int,
    totalPaymentsFromServer: Long
): OwnerPembayaranPiutangSummaryUiState {
    val totalAmount = displayedPayments.fold(BigDecimal.ZERO) { acc, payment ->
        if (payment.entryType.equals("REVERSAL", ignoreCase = true)) {
            acc.subtract(payment.amount)
        } else {
            acc.add(payment.amount)
        }
    }.coerceAtLeast(BigDecimal.ZERO)

    val paidCount = displayedPayments.count { payment ->
        !payment.entryType.equals("REVERSAL", ignoreCase = true) &&
            !payment.isReversed &&
            (payment.receivableStatus.equals("PAID", ignoreCase = true) ||
                payment.receivableStatus.equals("lunas", ignoreCase = true))
    }.toLong()

    val nonCashTotal = displayedPayments
        .asSequence()
        .filter { !it.entryType.equals("REVERSAL", ignoreCase = true) && !it.isReversed }
        .filter { !it.method.equals("tunai", ignoreCase = true) && !it.method.equals("cash", ignoreCase = true) }
        .fold(BigDecimal.ZERO) { acc, payment -> acc.add(payment.amount) }

    val totalTransactions = if (displayedPayments.size == totalLoadedSourceCount) {
        maxOf(totalPaymentsFromServer, displayedPayments.size.toLong())
    } else {
        displayedPayments.size.toLong()
    }

    return OwnerPembayaranPiutangSummaryUiState(
        totalAmount = totalAmount,
        totalTransactions = totalTransactions,
        paidCount = paidCount,
        nonCashTotal = nonCashTotal
    )
}

internal fun ownerPembayaranPiutangPanelTitle(
    selectedPreset: String?,
    dateFrom: String,
    dateTo: String,
    methodFilter: ReceivablePaymentMethodFilter,
    statusFilter: ReceivablePaymentStatusFilter,
    selectedReceiver: String
): String {
    val normalizedPreset = normalizePaymentPeriodPreset(selectedPreset, dateFrom, dateTo)
    val parts = buildList {
        when (normalizedPreset) {
            "Hari ini" -> add("Hari ini")
            "Minggu ini" -> add("Minggu ini")
            "Bulan ini" -> add("Bulan ini")
            "Kustom" -> {
                val startText = dateFrom.takeIf(String::isNotBlank)?.let(::formatPaymentFilterShortDate)
                val endText = dateTo.takeIf(String::isNotBlank)?.let(::formatPaymentFilterShortDate)
                when {
                    startText != null && endText != null && startText == endText -> add(startText)
                    startText != null && endText != null -> add("$startText \u2013 $endText")
                    else -> add("Kustom")
                }
            }
        }
        if (methodFilter != ReceivablePaymentMethodFilter.All) {
            add(methodFilter.label)
        }
        if (statusFilter != ReceivablePaymentStatusFilter.All) {
            add(statusFilter.label)
        }
        if (selectedReceiver != ALL_PAYMENT_RECEIVERS) {
            add(selectedReceiver)
        }
    }
    return if (parts.isEmpty()) "Semua pembayaran" else parts.joinToString(separator = " \u00B7 ")
}

private fun formatPaymentFilterShortDate(raw: String): String = runCatching {
    formatIndonesianDateShort(LocalDate.parse(raw.take(10)))
}.getOrDefault(raw)

internal fun ownerPembayaranPiutangEmptySpecFor(
    searchQuery: String,
    isFiltered: Boolean
): OwnerPembayaranPiutangEmptySpec {
    val trimmed = searchQuery.trim()
    return when {
        trimmed.isNotEmpty() -> OwnerPembayaranPiutangEmptySpec(
            title = "\"$trimmed\" tidak ditemukan",
            description = "Periksa ejaan nama pelanggan, nomor bukti, atau nama kasir, lalu coba lagi.",
            icon = OwnerIcons.SearchNotFound,
            actionLabel = ""
        )
        isFiltered -> OwnerPembayaranPiutangEmptySpec(
            title = "Pembayaran tidak ditemukan",
            description = "Tidak ada pembayaran piutang yang cocok dengan filter periode, metode, atau status saat ini.",
            icon = OwnerIcons.Search,
            actionLabel = "Reset filter"
        )
        else -> OwnerPembayaranPiutangEmptySpec(
            title = "Belum ada pembayaran piutang",
            description = "Pembayaran cicilan atau pelunasan piutang pelanggan akan tercatat di sini.",
            icon = OwnerIcons.CreditCard,
            actionLabel = ""
        )
    }
}

/**
 * Route Owner untuk halaman Pembayaran Piutang yang selaras dengan Kas Harian dan Piutang Pelanggan:
 * hero hijau total pembayaran masuk + 3 metrik, infinite scroll, modal filter periode/metode/status/urutan,
 * daftar 2 baris tanpa kartu, serta sheet detail & reversal bergaya Owner.
 */
@Composable
internal fun OwnerPembayaranPiutangRoute(
    uiState: ReceivablePaymentHistoryUiState,
    canReverse: Boolean,
    isSearchExpanded: Boolean,
    showFilterPopup: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onDismissFilter: () -> Unit,
    onApplyFilter: (
        methodFilter: ReceivablePaymentMethodFilter,
        statusFilter: ReceivablePaymentStatusFilter,
        preset: String,
        dateFrom: String?,
        dateTo: String?
    ) -> Unit,
    onRefresh: () -> Unit,
    onLoadNextPage: () -> Unit,
    onRetryLoadMore: (Int) -> Unit,
    onShowDetail: (ReceivablePaymentHistory) -> Unit,
    onDismissDetail: () -> Unit,
    onOpenReversal: (ReceivablePaymentHistory) -> Unit,
    onReversalReasonChanged: (String) -> Unit,
    onDismissReversal: () -> Unit,
    onSubmitReversal: () -> Unit,
    onDismissReversalReceipt: () -> Unit,
    onBack: (() -> Unit)?,
    onDashboardClick: () -> Unit,
    onFinanceClick: () -> Unit,
    onDismissFeedback: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    autoFocusSearch: Boolean = true,
    topContent: (@Composable () -> Unit)? = null,
    showBackButton: Boolean = true,
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageBack = LocalBackofficePageNavigation.current.onBack
    val cashierChrome = LocalCashierScreenChrome.current
    val navigateBack: () -> Unit = pageBack ?: cashierChrome?.onBack ?: onBack ?: {
        destinationNavigator?.invoke(AdminDestination.FinanceHub) ?: onFinanceClick()
    }
    val handleNavSelect: (DashboardNavDestination) -> Unit = { destination ->
        when (destination) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub)
            DashboardNavDestination.KEUANGAN ->
                navigateBack()
            DashboardNavDestination.STOK ->
                destinationNavigator?.invoke(AdminDestination.StockHub)
            DashboardNavDestination.MENU ->
                destinationNavigator?.invoke(AdminDestination.MoreHub)
        }
    }

    var selectedReceiver by rememberSaveable { mutableStateOf(ALL_PAYMENT_RECEIVERS) }
    var sortOrderName by rememberSaveable { mutableStateOf(PembayaranPiutangSortOrder.NEWEST.name) }
    val sortOrder = remember(sortOrderName) {
        runCatching { PembayaranPiutangSortOrder.valueOf(sortOrderName) }
            .getOrDefault(PembayaranPiutangSortOrder.NEWEST)
    }

    BackHandler(enabled = isSearchExpanded) { onCloseSearch() }
    BackHandler(enabled = !isSearchExpanded) { navigateBack() }

    val availableReceivers = remember(uiState.payments) {
        val names = uiState.payments
            .map(::resolvePaymentReceiverLabel)
            .distinct()
            .sorted()
        listOf(ALL_PAYMENT_RECEIVERS) + names
    }
    val effectiveReceiver = if (selectedReceiver in availableReceivers) selectedReceiver else ALL_PAYMENT_RECEIVERS

    val normalizedPreset = remember(uiState.selectedPreset, uiState.dateFrom, uiState.dateTo) {
        normalizePaymentPeriodPreset(uiState.selectedPreset, uiState.dateFrom, uiState.dateTo)
    }
    val isFiltered = normalizedPreset != "Semua" ||
        uiState.methodFilter != ReceivablePaymentMethodFilter.All ||
        uiState.statusFilter != ReceivablePaymentStatusFilter.All ||
        effectiveReceiver != ALL_PAYMENT_RECEIVERS ||
        sortOrder != PembayaranPiutangSortOrder.NEWEST

    val displayedPayments = remember(
        uiState.payments,
        uiState.searchQuery,
        uiState.methodFilter,
        uiState.statusFilter,
        effectiveReceiver,
        sortOrder
    ) {
        filterAndSortOwnerReceivablePayments(
            payments = uiState.payments,
            searchQuery = uiState.searchQuery,
            methodFilter = uiState.methodFilter,
            statusFilter = uiState.statusFilter,
            receiverFilter = effectiveReceiver,
            sortOrder = sortOrder
        )
    }

    val summary = remember(
        displayedPayments,
        uiState.payments.size,
        uiState.totalPayments
    ) {
        computeOwnerPembayaranPiutangSummary(
            displayedPayments = displayedPayments,
            totalLoadedSourceCount = uiState.payments.size,
            totalPaymentsFromServer = uiState.totalPayments
        )
    }

    val panelTitle = remember(
        uiState.selectedPreset,
        uiState.dateFrom,
        uiState.dateTo,
        uiState.methodFilter,
        uiState.statusFilter,
        effectiveReceiver
    ) {
        ownerPembayaranPiutangPanelTitle(
            selectedPreset = uiState.selectedPreset,
            dateFrom = uiState.dateFrom,
            dateTo = uiState.dateTo,
            methodFilter = uiState.methodFilter,
            statusFilter = uiState.statusFilter,
            selectedReceiver = effectiveReceiver
        )
    }

    val hasMorePages = uiState.page < uiState.totalPages
    val footerStatus = when {
        uiState.isLoadingMore -> PelangganFooterStatus.LOADING
        uiState.loadMoreError != null && displayedPayments.isNotEmpty() -> PelangganFooterStatus.ERROR
        !hasMorePages && displayedPayments.isNotEmpty() -> PelangganFooterStatus.END_OF_LIST
        else -> PelangganFooterStatus.NONE
    }

    val emptySpec = remember(uiState.searchQuery, isFiltered) {
        ownerPembayaranPiutangEmptySpecFor(
            searchQuery = uiState.searchQuery,
            isFiltered = isFiltered
        )
    }

    val isInitialLoading = uiState.isLoading && displayedPayments.isEmpty()
    val blockingError = if (!isInitialLoading && displayedPayments.isEmpty()) uiState.errorMessage else null
    val transientError = if (
        blockingError == null &&
        uiState.loadMoreError == null &&
        uiState.paymentToReverse == null
    ) {
        uiState.errorMessage
    } else {
        null
    }

    Box(modifier = modifier.fillMaxSize()) {
        RefreshableContent(
            isRefreshing = uiState.isLoading && displayedPayments.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                isInitialLoading -> {
                    OwnerPembayaranPiutangEmptyScreen(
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
                        topContent = topContent,
                        showBackButton = showBackButton,
                        panelContent = { isTablet ->
                            OwnerHistoryLoadingSkeleton(
                                compact = !isTablet,
                                modifier = Modifier.testTag("payment-history-skeleton")
                            )
                        }
                    )
                }

                blockingError != null -> {
                    OwnerPembayaranPiutangEmptyScreen(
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
                        topContent = topContent,
                        showBackButton = showBackButton,
                        panelContent = {
                            CatalogErrorPanel(
                                message = blockingError,
                                retryTestTag = "payment-history-error-retry",
                                onRetry = onRefresh
                            )
                        }
                    )
                }

                displayedPayments.isEmpty() -> {
                    OwnerPembayaranPiutangEmptyScreen(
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
                        topContent = topContent,
                        showBackButton = showBackButton,
                        panelContent = { isTablet ->
                            EmptyState(
                                icon = emptySpec.icon,
                                iconContainerColor = OwnerQuickActionSurface,
                                iconTint = OwnerTextMuted,
                                title = emptySpec.title,
                                description = emptySpec.description,
                                showAddButton = emptySpec.actionLabel.isNotEmpty(),
                                onAddCustomerClick = {
                                    selectedReceiver = ALL_PAYMENT_RECEIVERS
                                    sortOrderName = PembayaranPiutangSortOrder.NEWEST.name
                                    onApplyFilter(
                                        ReceivablePaymentMethodFilter.All,
                                        ReceivablePaymentStatusFilter.All,
                                        "Semua",
                                        null,
                                        null
                                    )
                                },
                                buttonTestTag = "payment-history-empty-action",
                                buttonLabel = emptySpec.actionLabel,
                                modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                            )
                        }
                    )
                }

                else -> {
                    OwnerPembayaranPiutangDataScreen(
                        summary = summary,
                        payments = displayedPayments,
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
                        onPaymentClick = onShowDetail,
                        onLoadMore = onLoadNextPage,
                        onRetryLoadMore = { onRetryLoadMore((uiState.page + 1).coerceAtLeast(2)) },
                        onNavSelect = handleNavSelect,
                        autoFocusSearch = autoFocusSearch,
                        listState = listState,
                        topNoticeContent = topContent,
                        showBackButton = showBackButton,
                    )
                }
            }
        }

        if (uiState.message != null || transientError != null) {
            TopFloatingCapsule(
                message = uiState.message,
                error = transientError,
                onDismiss = onDismissFeedback,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
                    .zIndex(99f)
                    .testTag("payment-history-toast")
            )
        }
    }

    if (showFilterPopup) {
        OwnerPembayaranPiutangFilterModal(
            state = uiState,
            availableReceivers = availableReceivers,
            selectedReceiver = effectiveReceiver,
            selectedSort = sortOrder,
            onDismiss = onDismissFilter,
            onApplyFilter = { method, status, preset, dateFrom, dateTo, receiver, sort ->
                selectedReceiver = receiver
                sortOrderName = sort.name
                onApplyFilter(method, status, preset, dateFrom, dateTo)
                onDismissFilter()
            }
        )
    }

    uiState.selectedPayment?.let { payment ->
        OwnerPaymentDetailDialog(
            payment = payment,
            canReverse = canReverse,
            onDismiss = onDismissDetail,
            onOpenReversal = {
                onDismissDetail()
                onOpenReversal(payment)
            }
        )
    }

    uiState.paymentToReverse?.let { payment ->
        OwnerPaymentReversalDialog(
            payment = payment,
            reason = uiState.reversalReason,
            isSubmitting = uiState.isReversing,
            errorMessage = uiState.errorMessage,
            onReasonChanged = onReversalReasonChanged,
            onDismiss = onDismissReversal,
            onSubmit = onSubmitReversal
        )
    }

    uiState.lastReversalReceipt?.let { receipt ->
        OwnerPaymentReceiptDialog(
            receipt = receipt,
            onDismiss = onDismissReversalReceipt
        )
    }
}

@Composable
internal fun OwnerPembayaranPiutangEmptyScreen(
    summary: OwnerPembayaranPiutangSummaryUiState,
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
    topContent: (@Composable () -> Unit)? = null,
    showBackButton: Boolean = true,
) {
    OwnerCatalogEmptyScreen(
        headerBar = {
            if (!showBackButton) {
                OwnerSecondaryTopBar(
                    title = "Pembayaran piutang",
                    isSearchExpanded = isSearchExpanded,
                    searchQuery = searchQuery,
                    isFiltered = isFiltered,
                    showCollapsedAddCta = false,
                    showBackButton = false,
                    onBack = onBack,
                    onOpenSearch = onOpenSearch,
                    onCloseSearch = onCloseSearch,
                    onSearchChanged = onSearchChanged,
                    autoFocusSearch = autoFocusSearch,
                    backTestTag = "payment-history-back-btn",
                    searchTestTag = "payment-history-toggle-search",
                    filterTestTag = "payment-history-open-filters",
                    searchBackTestTag = "payment-history-search-back",
                    searchInputTestTag = "payment-history-search-input",
                    searchClearTestTag = "payment-history-search-clear",
                    searchPlaceholder = "Cari pelanggan, no. bukti, atau kasir...",
                    searchContentDescription = "Cari pembayaran piutang",
                    filterContentDescription = "Filter pembayaran piutang",
                    onOpenFilter = onOpenFilter
                )
            } else if (isSearchExpanded) {
                SearchTopBar(
                    query = searchQuery,
                    onQueryChanged = onSearchChanged,
                    onCloseSearch = onCloseSearch,
                    autoFocus = autoFocusSearch,
                    placeholder = "Cari pelanggan, no. bukti, atau kasir...",
                    backTestTag = "payment-history-search-back",
                    inputTestTag = "payment-history-search-input",
                    clearTestTag = "payment-history-search-clear"
                )
            } else {
                SecondaryHeader(
                    title = "Pembayaran piutang",
                    onBack = onBack,
                    onSearchClick = onOpenSearch,
                    onFilterClick = onOpenFilter,
                    isFiltered = isFiltered,
                    backTestTag = "payment-history-back-btn",
                    searchTestTag = "payment-history-toggle-search",
                    filterTestTag = "payment-history-open-filters",
                    searchContentDescription = "Cari pembayaran piutang",
                    filterContentDescription = "Filter pembayaran piutang",
                    showFilterAction = true
                )
            }
        },
        summaryStats = { isTablet -> PembayaranPiutangSummaryHero(summary = summary, isTablet = isTablet) },
        onNavSelect = onNavSelect,
        centerPanelContent = if (topContent != null) false else centerPanelContent,
        panelContent = { isTablet ->
            if (topContent != null) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    topContent()
                    Spacer(modifier = Modifier.height(12.dp))
                    if (centerPanelContent) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            panelContent(isTablet)
                        }
                    } else {
                        panelContent(isTablet)
                    }
                }
            } else {
                panelContent(isTablet)
            }
        },
        modifier = modifier.testTag("owner-pembayaran-piutang-screen"),
        activeNavDestination = DashboardNavDestination.KEUANGAN
    )
}

@Composable
internal fun OwnerPembayaranPiutangDataScreen(
    summary: OwnerPembayaranPiutangSummaryUiState,
    payments: List<ReceivablePaymentHistory>,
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
    onPaymentClick: (ReceivablePaymentHistory) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true,
    listState: LazyListState = rememberLazyListState(),
    topNoticeContent: (@Composable () -> Unit)? = null,
    showBackButton: Boolean = true,
) {
    val currentYear = remember { LocalDate.now(PembayaranPiutangWibZone).year }

    OwnerHistoryDataLayout(
        items = payments,
        itemKey = { it.id },
        title = "Pembayaran piutang",
        panelTitle = panelTitle,
        sortLabel = sortLabel,
        sortLabelTestTag = "payment-history-sort-label",
        searchPlaceholder = "Cari pelanggan, no. bukti, atau kasir...",
        backTestTag = "payment-history-back-btn",
        searchTestTag = "payment-history-toggle-search",
        filterTestTag = "payment-history-open-filters",
        searchBackTestTag = "payment-history-search-back",
        searchInputTestTag = "payment-history-search-input",
        searchClearTestTag = "payment-history-search-clear",
        searchContentDescription = "Cari pembayaran piutang",
        filterContentDescription = "Filter pembayaran piutang",
        listTestTag = "owner-pembayaran-piutang-lazy-list",
        headerCapKey = "payment-history-header-cap",
        topControlsKey = "payment-history-top-controls",
        footerKey = "payment-history-footer",
        loadingText = "Memuat pembayaran lainnya\u2026",
        endText = "Semua pembayaran sudah ditampilkan",
        footerTestTag = "payment-history-list-footer",
        retryTestTag = "payment-history-footer-retry",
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
        heroSummary = { isTablet -> PembayaranPiutangSummaryHero(summary = summary, isTablet = isTablet) },
        itemContent = { payment ->
            OwnerPembayaranPiutangRow(
                payment = payment,
                currentYear = currentYear,
                onClick = { onPaymentClick(payment) }
            )
        },
        modifier = modifier.testTag("owner-pembayaran-piutang-screen"),
        autoFocusSearch = autoFocusSearch,
        listState = listState,
        activeNavDestination = DashboardNavDestination.KEUANGAN,
        isFiltered = isFiltered,
        topNoticeContent = topNoticeContent,
        showBackButton = showBackButton,
    )
}

@Composable
internal fun PembayaranPiutangSummaryHero(
    summary: OwnerPembayaranPiutangSummaryUiState,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    val transactionsText = remember(summary.totalTransactions) {
        formatHistoryCountLabel(summary.totalTransactions, "bukti")
    }
    val paidCountText = remember(summary.paidCount) {
        formatHistoryCountLabel(summary.paidCount, "nota")
    }
    val nonCashText = remember(summary.nonCashTotal) {
        formatSalesColumnCompactRupiah(summary.nonCashTotal)
    }

    OwnerHistoryHeroSummary(
        totalLabel = "Total pembayaran masuk",
        totalAmount = summary.totalAmount,
        totalTestTag = "payment-history-summary-total",
        metrics = listOf(
            OwnerHistoryHeroMetric("Transaksi", transactionsText, "payment-history-summary-count"),
            OwnerHistoryHeroMetric("Piutang lunas", paidCountText, "payment-history-summary-paid"),
            OwnerHistoryHeroMetric("Non-tunai", nonCashText, "payment-history-summary-noncash")
        ),
        modifier = modifier,
        isTablet = isTablet
    )
}

@Composable
internal fun OwnerPembayaranPiutangRow(
    payment: ReceivablePaymentHistory,
    currentYear: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusSpec = remember(payment.entryType, payment.isReversed, payment.receivableStatus) {
        resolvePaymentRowStatusSpec(payment)
    }
    val methodLabel = remember(payment.method) { formatPaymentMethodDisplay(payment.method) }
    val dateText = remember(payment.paidAt, payment.paymentDate, currentYear) {
        formatHistoryShortDateTime(payment.paidAt.ifBlank { payment.paymentDate }, currentYear)
    }
    val subtitleText = remember(dateText, methodLabel) {
        "$dateText \u00B7 $methodLabel"
    }
    val amountText = remember(payment.amount, statusSpec.isReversalEntry) {
        if (statusSpec.isReversalEntry) {
            "-${formatRupiahWhole(payment.amount)}"
        } else {
            formatRupiahWhole(payment.amount)
        }
    }
    val amountColor = when {
        statusSpec.isReversalEntry -> FieldErrorColor
        payment.isReversed -> Muted
        else -> Ink
    }
    val iconVector = if (payment.method.equals("tunai", ignoreCase = true) || payment.method.equals("cash", ignoreCase = true)) {
        OwnerIcons.Banknote
    } else {
        OwnerIcons.CreditCard
    }
    val iconTint = when {
        statusSpec.isReversalEntry -> FieldErrorColor
        payment.isReversed -> Muted
        statusSpec.textColor == OwnerAmberInk -> OwnerAmberInk
        else -> Brand
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = "Lihat detail pembayaran",
                onClick = onClick
            )
            .padding(vertical = 16.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "${payment.customerName}, $subtitleText, $amountText, ${statusSpec.label}"
            }
            .testTag("payment-history-row-${payment.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .testTag("payment-history-avatar-${payment.id}")
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceWhite)
                    .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = iconVector,
                    tint = iconTint,
                    size = 22.dp
                )
            }

            OwnerHistoryStatusDot(
                color = statusSpec.dotColor,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = payment.customerName,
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
                    text = amountText,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = amountColor,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    modifier = Modifier
                        .cssLineBoxHeight(20.dp)
                        .testTag("payment-history-amount-${payment.id}")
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
                    text = statusSpec.label,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = statusSpec.textColor
                    ),
                    maxLines = 1,
                    modifier = Modifier
                        .cssLineBoxHeight(18.dp)
                        .testTag("payment-history-status-${payment.id}")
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
}

@Composable
internal fun OwnerPaymentDetailDialog(
    payment: ReceivablePaymentHistory,
    canReverse: Boolean,
    onDismiss: () -> Unit,
    onOpenReversal: () -> Unit
) {
    val context = LocalContext.current
    val currentYear = remember { LocalDate.now(PembayaranPiutangWibZone).year }
    val statusSpec = remember(payment.entryType, payment.isReversed, payment.receivableStatus) {
        resolvePaymentRowStatusSpec(payment)
    }
    val dateText = remember(payment.paidAt, payment.paymentDate, currentYear) {
        formatHistoryShortDateTime(payment.paidAt.ifBlank { payment.paymentDate }, currentYear)
    }
    val methodLabel = remember(payment.method) { formatPaymentMethodDisplay(payment.method) }
    val receiverLabel = remember(payment.receivedByName, payment.receivedBy) {
        resolvePaymentReceiverLabel(payment)
    }
    val canTriggerReversal = canReverse &&
        payment.entryType.equals("PAYMENT", ignoreCase = true) &&
        !payment.isReversed

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= PEMBAYARAN_PIUTANG_SHEET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Detail pembayaran",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "payment-detail-dialog",
            closeTestTag = "payment-detail-close-btn",
            maxPhoneHeightFraction = 0.88f,
            footer = {
                OwnerPaymentSheetFooter(
                    isTablet = isTablet,
                    secondaryLabel = if (canTriggerReversal) "Reversal" else null,
                    secondaryColor = FieldErrorColor,
                    secondaryBorderColor = PaymentDangerBorderColor,
                    secondaryTestTag = "payment-detail-reversal-btn",
                    onSecondaryClick = onOpenReversal,
                    primaryLabel = "Cetak bukti",
                    primaryIcon = OwnerIcons.Printer,
                    primaryTestTag = "payment-detail-print-btn",
                    onPrimaryClick = {
                        printReceivablePaymentReceipt(context, payment.toReceivablePaymentReceipt())
                    }
                )
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceWhite)
                    .border(1.dp, OwnerBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = payment.paymentNumber,
                        style = ownerTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = Muted,
                            tabularNumbers = true
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusSpec.dotColor)
                        )
                        Text(
                            text = statusSpec.label,
                            style = ownerTextStyle(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = statusSpec.textColor
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = formatRupiahWhole(payment.amount),
                    style = ownerTextStyle(
                        fontSize = 24.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (statusSpec.isReversalEntry) FieldErrorColor else Brand,
                        tabularNumbers = true
                    )
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            OwnerPaymentDetailKeyValueRow("Pelanggan", payment.customerName, FontWeight.Medium)
            OwnerPaymentDetailDivider()
            OwnerPaymentDetailKeyValueRow(
                "No. nota / sumber",
                payment.transactionId?.takeIf(String::isNotBlank) ?: payment.source
            )
            OwnerPaymentDetailDivider()
            OwnerPaymentDetailKeyValueRow("Tanggal bayar", dateText)
            OwnerPaymentDetailDivider()
            OwnerPaymentDetailKeyValueRow("Metode", methodLabel)
            OwnerPaymentDetailDivider()
            OwnerPaymentDetailKeyValueRow("Diterima oleh", receiverLabel)
            OwnerPaymentDetailDivider()
            OwnerPaymentDetailKeyValueRow("Saldo sebelum", formatRupiahWhole(payment.balanceBefore))
            OwnerPaymentDetailDivider()
            OwnerPaymentDetailKeyValueRow("Saldo sesudah", formatRupiahWhole(payment.balanceAfter))
            if (!payment.reference.isNullOrBlank()) {
                OwnerPaymentDetailDivider()
                OwnerPaymentDetailKeyValueRow("Referensi", payment.reference)
            }
            if (!payment.notes.isNullOrBlank()) {
                OwnerPaymentDetailDivider()
                OwnerPaymentDetailKeyValueRow("Catatan", payment.notes)
            }
        }
    }
}

@Composable
private fun OwnerPaymentReversalDialog(
    payment: ReceivablePaymentHistory,
    reason: String,
    isSubmitting: Boolean,
    errorMessage: String?,
    onReasonChanged: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= PEMBAYARAN_PIUTANG_SHEET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Reversal ${payment.paymentNumber}",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = { if (!isSubmitting) onDismiss() },
            sheetTestTag = "payment-reversal-dialog",
            closeTestTag = "payment-reversal-close-btn",
            maxPhoneHeightFraction = 0.85f,
            footer = {
                OwnerPaymentSheetFooter(
                    isTablet = isTablet,
                    secondaryLabel = "Batal",
                    secondaryEnabled = !isSubmitting,
                    secondaryTestTag = "payment-reversal-cancel-btn",
                    onSecondaryClick = onDismiss,
                    primaryLabel = if (isSubmitting) "Memproses..." else "Catat reversal",
                    primaryContainerColor = FieldErrorColor,
                    primaryEnabled = !isSubmitting,
                    primaryTestTag = "payment-reversal-submit-btn",
                    onPrimaryClick = onSubmit
                )
            }
        ) {
            Text(
                text = "Reversal akan mengembalikan saldo piutang sebesar ${formatRupiahWhole(payment.amount)}.",
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted,
                    tabularNumbers = true
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            FormField(
                label = "Alasan koreksi",
                value = reason,
                onValueChange = onReasonChanged,
                placeholder = "Minimal 5 karakter alasan pembatalan...",
                singleLine = false,
                fieldHeight = 96.dp,
                multilineTopPadding = 14.dp,
                enabled = !isSubmitting,
                errorText = errorMessage,
                testTag = "payment-reversal-reason-input"
            )
        }
    }
}

@Composable
private fun OwnerPaymentReceiptDialog(
    receipt: ReceivablePaymentReceipt,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val currentYear = remember { LocalDate.now(PembayaranPiutangWibZone).year }
    val dateText = remember(receipt.paidAt, receipt.paymentDate, currentYear) {
        formatHistoryShortDateTime(receipt.paidAt.ifBlank { receipt.paymentDate }, currentYear)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= PEMBAYARAN_PIUTANG_SHEET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = if (receipt.entryType == "REVERSAL") "Bukti reversal" else "Bukti pembayaran",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "payment-receipt-dialog",
            closeTestTag = "payment-receipt-close-btn",
            maxPhoneHeightFraction = 0.85f,
            footer = {
                OwnerPaymentSheetFooter(
                    isTablet = isTablet,
                    secondaryLabel = "Tutup",
                    onSecondaryClick = onDismiss,
                    primaryLabel = "Cetak bukti",
                    primaryIcon = OwnerIcons.Printer,
                    onPrimaryClick = { printReceivablePaymentReceipt(context, receipt) }
                )
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(BrandTint)
                    .padding(16.dp)
            ) {
                Text(
                    text = receipt.paymentNumber,
                    style = ownerTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = Brand,
                        tabularNumbers = true
                    )
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formatRupiahWhole(receipt.amount),
                    style = ownerTextStyle(
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = Brand,
                        tabularNumbers = true
                    )
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            OwnerPaymentDetailKeyValueRow("Pelanggan", receipt.customerName, FontWeight.Medium)
            OwnerPaymentDetailDivider()
            OwnerPaymentDetailKeyValueRow("Tanggal", dateText)
            OwnerPaymentDetailDivider()
            OwnerPaymentDetailKeyValueRow("Petugas", receipt.receivedByName)
            OwnerPaymentDetailDivider()
            OwnerPaymentDetailKeyValueRow("Saldo sebelum", formatRupiahWhole(receipt.balanceBefore))
            OwnerPaymentDetailDivider()
            OwnerPaymentDetailKeyValueRow("Saldo sesudah", formatRupiahWhole(receipt.balanceAfter))
        }
    }
}

@Composable
private fun OwnerPaymentSheetFooter(
    isTablet: Boolean,
    secondaryLabel: String? = null,
    secondaryColor: Color = Ink,
    secondaryBorderColor: Color = OwnerBorder,
    secondaryEnabled: Boolean = true,
    secondaryTestTag: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    primaryLabel: String,
    primaryContainerColor: Color = Brand,
    primaryIcon: ImageVector? = null,
    primaryEnabled: Boolean = true,
    primaryTestTag: String? = null,
    onPrimaryClick: () -> Unit
) {
    val startEndPadding = if (isTablet) 24.dp else 20.dp
    val buttonShape = RoundedCornerShape(16.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceWhite)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(OwnerDivider)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isTablet) Modifier else Modifier.navigationBarsPadding())
                .padding(start = startEndPadding, top = 12.dp, end = startEndPadding, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (secondaryLabel != null && onSecondaryClick != null) {
                OutlinedButton(
                    onClick = onSecondaryClick,
                    enabled = secondaryEnabled,
                    shape = buttonShape,
                    border = BorderStroke(1.dp, secondaryBorderColor),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = SurfaceWhite,
                        contentColor = secondaryColor
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .let { if (secondaryTestTag != null) it.testTag(secondaryTestTag) else it }
                ) {
                    Text(
                        text = secondaryLabel,
                        style = ownerTextStyle(
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = secondaryColor
                        ),
                        maxLines = 1
                    )
                }
            }

            Button(
                onClick = onPrimaryClick,
                enabled = primaryEnabled,
                shape = buttonShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = primaryContainerColor,
                    contentColor = OnBrand
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .let { if (primaryTestTag != null) it.testTag(primaryTestTag) else it }
            ) {
                if (primaryIcon != null) {
                    OwnerVectorIcon(
                        imageVector = primaryIcon,
                        tint = OnBrand,
                        size = 18.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = primaryLabel,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OnBrand
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun OwnerPaymentDetailDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(OwnerDivider)
    )
}

@Composable
private fun OwnerPaymentDetailKeyValueRow(
    label: String,
    value: String,
    valueWeight: FontWeight = FontWeight.Medium
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            ),
            modifier = Modifier.widthIn(min = 106.dp)
        )
        Text(
            text = value,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = valueWeight,
                color = Ink,
                tabularNumbers = true
            ),
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

internal fun sampleReferenceOwnerPembayaranPiutangState(
    today: LocalDate = LocalDate.of(2026, 12, 2)
): ReceivablePaymentHistoryUiState {
    val samples = listOf(
        ReceivablePaymentHistory(
            id = "pay-101",
            paymentNumber = "PAY-20261202-001",
            receivableId = "rcv-1",
            customerId = "cust-1",
            customerName = "TB Sumber Rejeki",
            transactionId = "TRX-20261120-001",
            source = "SALE",
            amount = BigDecimal("1250000"),
            method = "transfer",
            reference = "TRF-20261202-99",
            notes = "Pelunasan sebagian tagihan semen",
            paidAt = "${today}T14:15:00+07:00",
            paymentDate = today.toString(),
            entryType = "PAYMENT",
            reversedPaymentId = null,
            receivedBy = "u-1",
            receivedByName = "Petugas Kasir",
            balanceBefore = BigDecimal("2500000"),
            balanceAfter = BigDecimal("1250000"),
            isReversed = false,
            receivableStatus = "PARTIAL",
            receivableRemainingAmount = BigDecimal("1250000")
        ),
        ReceivablePaymentHistory(
            id = "pay-102",
            paymentNumber = "PAY-20261202-002",
            receivableId = "rcv-2",
            customerId = "cust-2",
            customerName = "CV Karya Mandiri",
            transactionId = "TRX-20261125-004",
            source = "SALE",
            amount = BigDecimal("850000"),
            method = "tunai",
            reference = null,
            notes = null,
            paidAt = "${today}T11:30:00+07:00",
            paymentDate = today.toString(),
            entryType = "PAYMENT",
            reversedPaymentId = null,
            receivedBy = "u-2",
            receivedByName = "Siti Aminah",
            balanceBefore = BigDecimal("850000"),
            balanceAfter = BigDecimal.ZERO,
            isReversed = false,
            receivableStatus = "PAID",
            receivableRemainingAmount = BigDecimal.ZERO
        ),
        ReceivablePaymentHistory(
            id = "pay-103",
            paymentNumber = "PAY-20261201-009",
            receivableId = "rcv-3",
            customerId = "cust-3",
            customerName = "Pak Hendra",
            transactionId = "TRX-20261118-012",
            source = "SALE",
            amount = BigDecimal("550000"),
            method = "qris",
            reference = "QRIS-88201",
            notes = "QRIS kasir depan",
            paidAt = "${today.minusDays(1)}T16:45:00+07:00",
            paymentDate = today.minusDays(1).toString(),
            entryType = "PAYMENT",
            reversedPaymentId = null,
            receivedBy = "u-1",
            receivedByName = "Petugas Kasir",
            balanceBefore = BigDecimal("550000"),
            balanceAfter = BigDecimal.ZERO,
            isReversed = false,
            receivableStatus = "PAID",
            receivableRemainingAmount = BigDecimal.ZERO
        )
    )
    return ReceivablePaymentHistoryUiState(
        payments = samples,
        page = 1,
        totalPages = 1,
        totalPayments = samples.size.toLong(),
        isLoading = false
    )
}

@Preview(
    name = "Owner Pembayaran Piutang - Ponsel",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerPembayaranPiutangPhonePreview() {
    TbterminalappTheme {
        OwnerPembayaranPiutangRoute(
            uiState = sampleReferenceOwnerPembayaranPiutangState(),
            canReverse = true,
            isSearchExpanded = false,
            showFilterPopup = false,
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onDismissFilter = {},
            onApplyFilter = { _, _, _, _, _ -> },
            onRefresh = {},
            onLoadNextPage = {},
            onRetryLoadMore = {},
            onShowDetail = {},
            onDismissDetail = {},
            onOpenReversal = {},
            onReversalReasonChanged = {},
            onDismissReversal = {},
            onSubmitReversal = {},
            onDismissReversalReceipt = {},
            onBack = {},
            onDashboardClick = {},
            onFinanceClick = {},
            onDismissFeedback = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Owner Pembayaran Piutang - Tablet",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerPembayaranPiutangTabletPreview() {
    TbterminalappTheme {
        OwnerPembayaranPiutangRoute(
            uiState = sampleReferenceOwnerPembayaranPiutangState(),
            canReverse = true,
            isSearchExpanded = false,
            showFilterPopup = false,
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onDismissFilter = {},
            onApplyFilter = { _, _, _, _, _ -> },
            onRefresh = {},
            onLoadNextPage = {},
            onRetryLoadMore = {},
            onShowDetail = {},
            onDismissDetail = {},
            onOpenReversal = {},
            onReversalReasonChanged = {},
            onDismissReversal = {},
            onSubmitReversal = {},
            onDismissReversalReceipt = {},
            onBack = {},
            onDashboardClick = {},
            onFinanceClick = {},
            onDismissFeedback = {},
            autoFocusSearch = false
        )
    }
}
