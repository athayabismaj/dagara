package com.tbterminal.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tbterminal.app.data.model.QuotationDetail
import com.tbterminal.app.data.model.QuotationItemDetail
import com.tbterminal.app.data.model.QuotationStatus
import com.tbterminal.app.data.model.QuotationSummary
import com.tbterminal.app.ui.components.RefreshableContent
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.dashboard.LocalBackofficePageNavigation
import com.tbterminal.app.ui.dashboard.cashier.LocalCashierScreenChrome
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.quotations.ALL_QUOTATION_STATUSES
import com.tbterminal.app.ui.quotations.QuotationsUiState
import com.tbterminal.app.ui.quotations.formatQuotationDate
import com.tbterminal.app.ui.quotations.printQuotationPdf
import com.tbterminal.app.ui.quotations.shareQuotationText
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerDivider
import com.tbterminal.app.ui.theme.OwnerQuickActionSurface
import com.tbterminal.app.ui.theme.OwnerTextMuted
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.LocalDate

private val QUOTATION_DETAIL_SHEET_BREAKPOINT = 840.dp
private val QuotationCancelledBg = Color(0xFFFDF0F3)
private val QuotationCancelledBorder = Color(0xFFF5C6D3)

@Composable
internal fun OwnerPenawaranRoute(
    uiState: QuotationsUiState,
    storeName: String,
    canConvertToPos: Boolean,
    isSearchExpanded: Boolean,
    showFilterPopup: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onDismissFilter: () -> Unit,
    onApplyFilter: (status: String, preset: String, start: LocalDate?, end: LocalDate?) -> Unit,
    onResetFilters: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onDismissDetail: () -> Unit,
    onUpdateStatus: (String, QuotationStatus) -> Unit,
    onConvertToTransaction: (QuotationDetail) -> Unit,
    onRefresh: () -> Unit,
    onLoadNextPage: () -> Unit,
    onRetryLoadMore: (Int) -> Unit,
    onBack: (() -> Unit)?,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    autoFocusSearch: Boolean = true,
    showOwnerConversionHint: Boolean = false,
) {
    val context = LocalContext.current
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageBack = LocalBackofficePageNavigation.current.onBack
    val cashierChrome = LocalCashierScreenChrome.current
    val navigateBack: () -> Unit = pageBack ?: cashierChrome?.onBack ?: onBack ?: {
        destinationNavigator?.invoke(AdminDestination.MoreHub) ?: Unit
    }

    val handleNavSelect: (DashboardNavDestination) -> Unit = { destination ->
        when (destination) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard)
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub)
            DashboardNavDestination.KEUANGAN ->
                destinationNavigator?.invoke(AdminDestination.FinanceHub)
            DashboardNavDestination.STOK ->
                destinationNavigator?.invoke(AdminDestination.StockHub)
            DashboardNavDestination.MENU -> navigateBack()
        }
    }

    var sortOrderName by rememberSaveable { mutableStateOf(QuotationSortOrder.NEWEST.name) }
    val sortOrder = remember(sortOrderName) {
        runCatching { QuotationSortOrder.valueOf(sortOrderName) }.getOrDefault(QuotationSortOrder.NEWEST)
    }

    BackHandler(enabled = uiState.selectedDetail != null) {
        onDismissDetail()
    }
    BackHandler(enabled = uiState.selectedDetail == null && isSearchExpanded) {
        onCloseSearch()
    }
    BackHandler(enabled = uiState.selectedDetail == null && !isSearchExpanded) {
        navigateBack()
    }

    val isDateFiltered = !uiState.selectedPeriodPreset.equals("Semua", ignoreCase = true) ||
        uiState.startDate != null ||
        uiState.endDate != null
    val isStatusFiltered = uiState.selectedStatus != ALL_QUOTATION_STATUSES
    val isFiltered = isDateFiltered || isStatusFiltered || sortOrder != QuotationSortOrder.NEWEST

    val displayedQuotations = remember(uiState.quotations, sortOrder) {
        sortQuotations(uiState.quotations, sortOrder)
    }
    val summary = remember(displayedQuotations, uiState.total) {
        computeOwnerQuotationSummary(
            displayedQuotations = displayedQuotations,
            totalFromServer = uiState.total
        )
    }
    val periodPillLabel = remember(uiState.selectedPeriodPreset, uiState.startDate, uiState.endDate) {
        ownerQuotationPeriodPillLabel(uiState.selectedPeriodPreset, uiState.startDate, uiState.endDate)
    }
    val panelTitle = remember(
        uiState.selectedPeriodPreset,
        uiState.startDate,
        uiState.endDate,
        uiState.selectedStatus
    ) {
        ownerQuotationPanelTitle(
            preset = uiState.selectedPeriodPreset,
            startDate = uiState.startDate,
            endDate = uiState.endDate,
            statusFilter = uiState.selectedStatus
        )
    }

    val hasMorePages = uiState.page < uiState.totalPages
    val footerStatus = when {
        displayedQuotations.isEmpty() -> PelangganFooterStatus.NONE
        uiState.isLoadingMore -> PelangganFooterStatus.LOADING
        uiState.loadMoreError != null -> PelangganFooterStatus.ERROR
        !hasMorePages -> PelangganFooterStatus.END_OF_LIST
        else -> PelangganFooterStatus.NONE
    }

    val transientError = uiState.errorMessage?.takeIf { uiState.quotations.isNotEmpty() }

    Box(modifier = modifier.fillMaxSize()) {
        RefreshableContent(
            isRefreshing = uiState.isLoading && uiState.quotations.isNotEmpty(),
            onRefresh = onRefresh
        ) {
            OwnerPenawaranScreen(
                summary = summary,
                periodPillLabel = periodPillLabel,
                quotations = displayedQuotations,
                panelTitle = panelTitle,
                sortLabel = "Urut: ${sortOrder.label}",
                footerStatus = footerStatus,
                hasMorePages = hasMorePages,
                isLoading = uiState.isLoading && uiState.quotations.isEmpty(),
                errorMessage = uiState.errorMessage?.takeIf { uiState.quotations.isEmpty() },
                isSearchExpanded = isSearchExpanded,
                searchQuery = uiState.searchQuery,
                isFiltered = isFiltered,
                onBack = navigateBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                onOpenFilter = onOpenFilter,
                onResetFilters = {
                    sortOrderName = QuotationSortOrder.NEWEST.name
                    onResetFilters()
                },
                onRetry = onRefresh,
                onQuotationClick = { onOpenDetail(it.id) },
                onLoadMore = onLoadNextPage,
                onRetryLoadMore = { onRetryLoadMore(uiState.page + 1) },
                onNavSelect = handleNavSelect,
                listState = listState,
                autoFocusSearch = autoFocusSearch
            )
        }

        if (uiState.isDetailLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FilterModalScrimColor)
                    .zIndex(98f),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceWhite)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        color = Brand,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Memuat rincian penawaran...",
                        style = ownerTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                            color = Ink
                        )
                    )
                }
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
        OwnerPenawaranFilterModal(
            state = uiState,
            selectedSort = sortOrder,
            onDismiss = onDismissFilter,
            onApplyFilter = { status, preset, start, end, sort ->
                sortOrderName = sort.name
                onApplyFilter(status, preset, start, end)
                onDismissFilter()
            }
        )
    }

    uiState.selectedDetail?.let { detail ->
        OwnerPenawaranDetailModal(
            detail = detail,
            storeName = storeName,
            canConvertToPos = canConvertToPos,
            showOwnerConversionHint = showOwnerConversionHint,
            isMutating = uiState.isMutating,
            onDismiss = onDismissDetail,
            onPrintPdf = { printQuotationPdf(context, detail, storeName) },
            onShareText = {
                shareQuotationText(context, detail, storeName)
                if (detail.status == QuotationStatus.DRAFT) {
                    onUpdateStatus(detail.id, QuotationStatus.SENT)
                }
            },
            onCancel = { onUpdateStatus(detail.id, QuotationStatus.CANCELLED) },
            onConvertToTransaction = {
                onDismissDetail()
                onConvertToTransaction(detail)
            }
        )
    }
}

@Composable
internal fun OwnerPenawaranScreen(
    summary: OwnerQuotationSummaryUiState,
    periodPillLabel: String,
    quotations: List<QuotationSummary>,
    panelTitle: String,
    sortLabel: String,
    footerStatus: PelangganFooterStatus,
    hasMorePages: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onResetFilters: () -> Unit,
    onRetry: () -> Unit,
    onQuotationClick: (QuotationSummary) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    autoFocusSearch: Boolean = true,
    initialPhoneHeaderCollapsed: Boolean = false
) {
    val isInitialError = errorMessage != null && quotations.isEmpty() && !isLoading
    val isEmptyState = !isLoading && !isInitialError && quotations.isEmpty()

    if (isLoading || isInitialError || isEmptyState) {
        val emptySpec = remember(searchQuery, isFiltered) {
            ownerQuotationEmptySpecFor(
                searchQuery = searchQuery,
                isFiltered = isFiltered
            )
        }

        OwnerSecondaryEmptyScaffold(
            title = "Penawaran (RAB)",
            topBar = {
                OwnerSecondaryTopBar(
                    title = "Penawaran (RAB)",
                    isSearchExpanded = isSearchExpanded,
                    searchQuery = searchQuery,
                    isFiltered = isFiltered,
                    showCollapsedAddCta = false,
                    onBack = onBack,
                    onOpenSearch = onOpenSearch,
                    onCloseSearch = onCloseSearch,
                    onSearchChanged = onSearchChanged,
                    autoFocusSearch = autoFocusSearch,
                    backTestTag = "quotations-back-btn",
                    searchTestTag = "quotations-toggle-search",
                    filterTestTag = "quotations-open-filters",
                    searchBackTestTag = "quotations-search-back",
                    searchInputTestTag = "quotations-search-field",
                    searchClearTestTag = "quotations-search-clear",
                    searchPlaceholder = "Cari nomor RAB atau pelanggan...",
                    searchContentDescription = "Cari penawaran",
                    filterContentDescription = "Filter penawaran",
                    onOpenFilter = onOpenFilter
                )
            },
            summaryContent = { isTablet ->
                OwnerPenawaranAmountSummary(summary = summary, periodPillLabel = periodPillLabel, isTablet = isTablet)
            },
            statsContent = { isTablet ->
                OwnerPenawaranStatsCard(summary = summary, isTablet = isTablet)
            },
            onNavSelect = onNavSelect,
            centerPanelContent = !isLoading,
            activeNavDestination = DashboardNavDestination.MENU,
            initialPhoneHeaderCollapsed = initialPhoneHeaderCollapsed,
            modifier = modifier.testTag("owner-quotations-screen"),
            panelContent = { isTablet ->
                when {
                    isLoading -> {
                        OwnerHistoryLoadingSkeleton(
                            compact = !isTablet,
                            modifier = Modifier.testTag("quotations-loading-skeleton")
                        )
                    }
                    isInitialError -> {
                        CatalogErrorPanel(
                            message = errorMessage.orEmpty(),
                            retryTestTag = "quotations-retry-btn",
                            onRetry = onRetry
                        )
                    }
                    else -> {
                        QuotationEmptyPanel(
                            spec = emptySpec,
                            onResetClick = onResetFilters,
                            modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
                        )
                    }
                }
            }
        )
    } else {
        OwnerHistoryDataLayout(
            items = quotations,
            itemKey = { it.id },
            title = "Penawaran (RAB)",
            panelTitle = panelTitle,
            sortLabel = sortLabel,
            sortLabelTestTag = "quotations-sort-label",
            searchPlaceholder = "Cari nomor RAB atau pelanggan...",
            backTestTag = "quotations-back-btn",
            searchTestTag = "quotations-toggle-search",
            filterTestTag = "quotations-open-filters",
            searchBackTestTag = "quotations-search-back",
            searchInputTestTag = "quotations-search-field",
            searchClearTestTag = "quotations-search-clear",
            searchContentDescription = "Cari penawaran",
            filterContentDescription = "Filter penawaran",
            listTestTag = "owner-quotations-lazy-list",
            headerCapKey = "quotations-header-cap",
            topControlsKey = "quotations-top-controls",
            footerKey = "quotations-footer",
            loadingText = "Memuat penawaran lainnya\u2026",
            endText = "Semua penawaran sudah ditampilkan",
            footerTestTag = "quotations-list-footer",
            retryTestTag = "quotations-footer-retry",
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
            heroSummary = { isTablet ->
                OwnerPenawaranAmountSummary(summary = summary, periodPillLabel = periodPillLabel, isTablet = isTablet)
            },
            statsContent = { isTablet ->
                OwnerPenawaranStatsCard(summary = summary, isTablet = isTablet)
            },
            itemContent = { quotation ->
                OwnerPenawaranRow(
                    summary = quotation,
                    onClick = { onQuotationClick(quotation) }
                )
            },
            modifier = modifier.testTag("owner-quotations-screen"),
            autoFocusSearch = autoFocusSearch,
            listState = listState,
            activeNavDestination = DashboardNavDestination.MENU,
            isFiltered = isFiltered,
            initialPhoneHeaderCollapsed = initialPhoneHeaderCollapsed
        )
    }
}

@Composable
internal fun OwnerPenawaranAmountSummary(
    summary: OwnerQuotationSummaryUiState,
    periodPillLabel: String,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    OwnerSecondaryAmountHeroSummary(
        label = "Total penawaran",
        amount = summary.totalAmount,
        amountTestTag = "quotations-summary-total",
        activePillLabel = periodPillLabel,
        activePillTestTag = "quotations-period-pill",
        isTablet = isTablet,
        modifier = modifier
    )
}

@Composable
internal fun OwnerPenawaranStatsCard(
    summary: OwnerQuotationSummaryUiState,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    val totalDocsText = remember(summary.totalDocuments) {
        formatHistoryCountLabel(summary.totalDocuments, "dok")
    }
    val statsItems = remember(totalDocsText, summary.activeCount, summary.convertedCount) {
        listOf(
            GreenHeaderStatSpec(
                label = "Total RAB",
                value = totalDocsText,
                testTag = "quotations-stat-total"
            ),
            GreenHeaderStatSpec(
                label = "Aktif",
                value = summary.activeCount.toString(),
                testTag = "quotations-stat-active"
            ),
            GreenHeaderStatSpec(
                label = "Konversi",
                value = summary.convertedCount.toString(),
                testTag = "quotations-stat-converted"
            )
        )
    }

    GreenHeaderStatsCard(
        items = statsItems,
        modifier = modifier,
        verticalPadding = if (isTablet) 14.dp else 16.dp,
        columnHorizontalPadding = 12.dp
    )
}

@Composable
internal fun OwnerPenawaranRow(
    summary: QuotationSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val customerTitle = remember(summary.customerName) {
        summary.customerName?.trim()?.takeIf { it.isNotEmpty() } ?: "Pelanggan Umum"
    }
    val rowStyle = remember(summary.status, summary.validUntil) {
        resolveOwnerQuotationRowStyle(summary.status, summary.validUntil)
    }
    val totalLabel = remember(summary.total) { formatRupiahWhole(summary.total) }
    val dateLabel = remember(summary.createdAt) { formatHistoryShortDateTime(summary.createdAt) }
    val subtitleAnnotated = remember(summary.quotationNumber, rowStyle.statusLabel, rowStyle.textColor) {
        buildAnnotatedString {
            append(summary.quotationNumber)
            append(" \u00B7 ")
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = rowStyle.textColor)) {
                append(rowStyle.statusLabel)
            }
        }
    }

    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var leftColWidthPx by remember { mutableIntStateOf(0) }
    val subtitleSize = remember(subtitleAnnotated, leftColWidthPx, density.fontScale) {
        if (leftColWidthPx <= 0) {
            13.sp
        } else {
            pickFittingSingleLineFontSize(
                candidatesSp = listOf(13f, 12f, 11f, 10f, 9.5f),
                maxWidthPx = leftColWidthPx
            ) { candidate ->
                textMeasurer.measure(
                    text = subtitleAnnotated,
                    style = ownerTextStyle(
                        fontSize = candidate,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    softWrap = false
                ).size.width
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 16.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "$customerTitle, ${summary.quotationNumber}, ${rowStyle.statusLabel}, $totalLabel, $dateLabel"
            }
            .testTag("quotation-card-${summary.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OwnerHistoryStatusAvatar(
            icon = OwnerIcons.DocumentReport,
            iconTint = rowStyle.iconTint,
            iconSize = 20.dp,
            dotColor = rowStyle.dotColor,
            statusDescription = rowStyle.statusLabel
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .onSizeChanged { leftColWidthPx = it.width }
        ) {
            Text(
                text = customerTitle,
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Medium,
                    color = Ink
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitleAnnotated,
                style = ownerTextStyle(
                    fontSize = subtitleSize,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted,
                    tabularNumbers = true
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = totalLabel,
                style = ownerTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (summary.status == QuotationStatus.CANCELLED) Muted else Ink,
                    tabularNumbers = true
                ),
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = dateLabel,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted,
                    tabularNumbers = true
                ),
                maxLines = 1
            )
        }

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
internal fun OwnerPenawaranDetailModal(
    detail: QuotationDetail,
    storeName: String,
    canConvertToPos: Boolean,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onPrintPdf: () -> Unit,
    onShareText: () -> Unit,
    onCancel: () -> Unit,
    onConvertToTransaction: () -> Unit,
    showOwnerConversionHint: Boolean = false,
) {
    val isEditable = detail.status == QuotationStatus.DRAFT || detail.status == QuotationStatus.SENT
    val isCancelled = detail.status == QuotationStatus.CANCELLED
    val rowStyle = remember(detail.status, detail.validUntil) {
        resolveOwnerQuotationRowStyle(detail.status, detail.validUntil)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= QUOTATION_DETAIL_SHEET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Detail penawaran",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "quotation-detail-sheet",
            closeTestTag = "quotation-detail-close",
            maxPhoneHeightFraction = 0.90f,
            footer = {
                OwnerPenawaranDetailFooter(
                    isTablet = isTablet,
                    isEditable = isEditable,
                    canConvertToPos = canConvertToPos,
                    showOwnerConversionHint = showOwnerConversionHint,
                    isMutating = isMutating,
                    onShareText = onShareText,
                    onPrintPdf = onPrintPdf,
                    onCancel = onCancel,
                    onConvertToTransaction = onConvertToTransaction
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
                        text = detail.quotationNumber,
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
                                .background(rowStyle.dotColor)
                        )
                        Text(
                            text = rowStyle.statusLabel,
                            style = ownerTextStyle(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = rowStyle.textColor
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Estimasi total",
                    style = ownerTextStyle(
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted
                    )
                )

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = formatRupiahWhole(detail.total),
                    style = ownerTextStyle(
                        fontSize = 24.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isCancelled) Muted else Brand,
                        tabularNumbers = true
                    )
                )
            }

            if (isCancelled) {
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(QuotationCancelledBg)
                        .border(1.dp, QuotationCancelledBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Dokumen RAB ini sudah dibatalkan.",
                        style = ownerTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = FieldErrorColor
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (storeName.isNotBlank()) {
                QuotationDetailKeyValueRow("Toko", storeName.trim(), FontWeight.Medium)
                QuotationDetailDivider()
            }
            QuotationDetailKeyValueRow(
                "Pelanggan",
                detail.customerName?.takeIf { it.isNotBlank() } ?: "Pelanggan Umum",
                FontWeight.Medium
            )
            QuotationDetailDivider()
            QuotationDetailKeyValueRow("Dibuat oleh", detail.cashierName?.takeIf { it.isNotBlank() } ?: "-")
            OwnerPenawaranV1ConvertedReceiptRow(detail)
            QuotationDetailDivider()
            QuotationDetailKeyValueRow("Tanggal dibuat", formatQuotationDate(detail.createdAt))
            QuotationDetailDivider()
            QuotationDetailKeyValueRow(
                label = "Berlaku s/d",
                value = formatQuotationDate(detail.validUntil),
                valueColor = if (rowStyle.isOverdue) FieldErrorColor else Ink
            )
            detail.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                QuotationDetailDivider()
                QuotationDetailKeyValueRow("Catatan", notes)
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "Daftar barang (${detail.items.size})",
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                modifier = Modifier.semantics { heading() }
            )

            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SurfaceWhite)
                    .border(1.dp, OwnerBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp)
            ) {
                detail.items.forEachIndexed { index, item ->
                    if (index > 0) {
                        QuotationDetailDivider()
                    }
                    QuotationDetailItemRow(item = item)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            QuotationDetailKeyValueRow("Subtotal", formatRupiahWhole(detail.grossSubtotal))
            if (detail.totalDiscountAmount > BigDecimal.ZERO) {
                QuotationDetailDivider()
                QuotationDetailKeyValueRow(
                    label = "Total diskon",
                    value = "-${formatRupiahWhole(detail.totalDiscountAmount)}",
                    valueColor = Brand,
                    valueFontWeight = FontWeight.SemiBold
                )
            }
            if (detail.taxEnabled && detail.taxAmount > BigDecimal.ZERO) {
                val taxTitle = "${detail.taxLabel ?: "PPN"} ${detail.taxRate.stripTrailingZeros().toPlainString()}%"
                QuotationDetailDivider()
                QuotationDetailKeyValueRow(taxTitle, formatRupiahWhole(detail.taxAmount))
            }
            QuotationDetailDivider()
            QuotationDetailKeyValueRow(
                label = "Estimasi total",
                value = formatRupiahWhole(detail.total),
                valueColor = if (isCancelled) Muted else Brand,
                valueFontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun QuotationDetailItemRow(item: QuotationItemDetail) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = item.productName,
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium,
                    color = Ink
                )
            )
            val qtyStr = item.quantity.stripTrailingZeros().toPlainString()
            val unitStr = item.unitName?.takeIf { it.isNotBlank() } ?: "pcs"
            Text(
                text = "$qtyStr $unitStr \u00D7 ${formatRupiahWhole(item.unitPrice)}",
                style = ownerTextStyle(
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted,
                    tabularNumbers = true
                )
            )
            if (item.discountAmount > BigDecimal.ZERO) {
                Text(
                    text = "Diskon: -${formatRupiahWhole(item.discountAmount)}",
                    style = ownerTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = Brand,
                        tabularNumbers = true
                    )
                )
            }
            item.note?.takeIf { it.isNotBlank() }?.let { note ->
                Text(
                    text = "Catatan: $note",
                    style = ownerTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted
                    )
                )
            }
        }
        Text(
            text = formatRupiahWhole(item.subtotal),
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                tabularNumbers = true
            )
        )
    }
}

@Composable
private fun QuotationDetailKeyValueRow(
    label: String,
    value: String,
    valueFontWeight: FontWeight = FontWeight.Normal,
    valueColor: Color = Ink
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            ),
            modifier = Modifier.padding(end = 16.dp)
        )
        Text(
            text = value,
            style = ownerTextStyle(
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                fontWeight = valueFontWeight,
                color = valueColor,
                tabularNumbers = true
            ),
            textAlign = TextAlign.End,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuotationDetailDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(OwnerDivider)
    )
}

@Composable
private fun OwnerPenawaranDetailFooter(
    isTablet: Boolean,
    isEditable: Boolean,
    canConvertToPos: Boolean,
    showOwnerConversionHint: Boolean,
    isMutating: Boolean,
    onShareText: () -> Unit,
    onPrintPdf: () -> Unit,
    onCancel: () -> Unit,
    onConvertToTransaction: () -> Unit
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isTablet) Modifier else Modifier.navigationBarsPadding())
                .padding(start = startEndPadding, top = 12.dp, end = startEndPadding, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OwnerPenawaranV1DetailActionOrHint(
                canConvertToPos = canConvertToPos,
                showOwnerConversionHint = showOwnerConversionHint,
                isEditable = isEditable,
                isMutating = isMutating,
                onConvertToTransaction = onConvertToTransaction,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(buttonShape)
                        .background(SurfaceWhite)
                        .border(width = 1.dp, color = OwnerBorder, shape = buttonShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = onShareText
                        )
                        .testTag("quotation-detail-share"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "WhatsApp",
                        style = ownerTextStyle(
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink
                        ),
                        maxLines = 1
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(buttonShape)
                        .background(Brand)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = onPrintPdf
                        )
                        .testTag("quotation-detail-print"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OwnerVectorIcon(
                        imageVector = OwnerIcons.Printer,
                        tint = OnBrand,
                        size = 18.dp
                    )
                    Text(
                        text = "Cetak PDF",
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

            if (isEditable) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            enabled = !isMutating,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = onCancel
                        )
                        .testTag("quotation-detail-cancel"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Batalkan penawaran RAB",
                        style = ownerTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = FieldErrorColor
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun QuotationEmptyPanel(
    spec: OwnerQuotationEmptySpec,
    onResetClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(OwnerQuickActionSurface),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = spec.icon,
                tint = OwnerTextMuted,
                size = 36.dp
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = spec.title,
            style = ownerTextStyle(
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = spec.description,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            ),
            textAlign = TextAlign.Center
        )

        if (spec.actionLabel.isNotEmpty()) {
            Spacer(modifier = Modifier.height(24.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brand)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onResetClick
                    )
                    .testTag("quotations-empty-reset"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = spec.actionLabel,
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

internal fun sampleReferenceQuotations(): List<QuotationSummary> = listOf(
    QuotationSummary(
        id = "q-1",
        quotationNumber = "RAB-20261204-001",
        userId = "u-1",
        cashierName = "Dian",
        customerId = "c-1",
        customerName = "CV Karya Bangunan",
        status = QuotationStatus.SENT,
        validUntil = "2026-12-18T10:00:00+07:00",
        total = BigDecimal("14850000"),
        itemCount = 6,
        notes = "Pengiriman tahap 1 ke lokasi proyek",
        createdAt = "2026-12-04T09:20:00+07:00"
    ),
    QuotationSummary(
        id = "q-2",
        quotationNumber = "RAB-20261203-004",
        userId = "u-1",
        cashierName = "Rina",
        customerId = "c-2",
        customerName = "Pak Hendra",
        status = QuotationStatus.DRAFT,
        validUntil = "2026-12-17T15:00:00+07:00",
        total = BigDecimal("3420000"),
        itemCount = 3,
        createdAt = "2026-12-03T14:15:00+07:00"
    ),
    QuotationSummary(
        id = "q-3",
        quotationNumber = "RAB-20261202-002",
        userId = "u-1",
        cashierName = "Dian",
        customerId = "c-3",
        customerName = "Toko Maju Jaya",
        status = QuotationStatus.CONVERTED,
        validUntil = "2026-12-16T09:00:00+07:00",
        total = BigDecimal("8750000"),
        itemCount = 5,
        convertedTransactionId = "trx-99",
        createdAt = "2026-12-02T11:05:00+07:00"
    ),
    QuotationSummary(
        id = "q-4",
        quotationNumber = "RAB-20261129-001",
        userId = "u-2",
        cashierName = "Rina",
        customerId = null,
        customerName = null,
        status = QuotationStatus.CANCELLED,
        validUntil = "2026-12-13T10:00:00+07:00",
        total = BigDecimal("1950000"),
        itemCount = 2,
        createdAt = "2026-11-29T16:40:00+07:00"
    )
)

internal fun sampleReferenceQuotationDetail(): QuotationDetail = QuotationDetail(
    id = "q-1",
    quotationNumber = "RAB-20261204-001",
    userId = "u-1",
    cashierName = "Dian",
    customerId = "c-1",
    customerName = "CV Karya Bangunan",
    status = QuotationStatus.SENT,
    validUntil = "2026-12-18T10:00:00+07:00",
    notes = "Pengiriman tahap 1 ke lokasi proyek",
    grossSubtotal = BigDecimal("14000000"),
    itemDiscountTotal = BigDecimal("500000"),
    transactionDiscountAmount = BigDecimal.ZERO,
    totalDiscountAmount = BigDecimal("500000"),
    taxEnabled = true,
    taxMode = "EXCLUDE",
    taxRate = BigDecimal("11"),
    taxLabel = "PPN",
    taxableBase = BigDecimal("13500000"),
    taxAmount = BigDecimal("1485000"),
    total = BigDecimal("14985000"),
    createdAt = "2026-12-04T09:20:00+07:00",
    updatedAt = "2026-12-04T09:20:00+07:00",
    items = listOf(
        QuotationItemDetail(
            id = "qi-1",
            productId = "p-1",
            productName = "Besi Beton Polos 10mm",
            unitId = "u-btg",
            unitName = "btg",
            quantity = BigDecimal("80"),
            unitPrice = BigDecimal("100000"),
            discountAmount = BigDecimal("500000"),
            subtotal = BigDecimal("7500000"),
            note = "Ikat per 20 batang"
        ),
        QuotationItemDetail(
            id = "qi-2",
            productId = "p-2",
            productName = "Semen Tiga Roda 50kg",
            unitId = "u-sak",
            unitName = "sak",
            quantity = BigDecimal("100"),
            unitPrice = BigDecimal("60000"),
            discountAmount = BigDecimal.ZERO,
            subtotal = BigDecimal("6000000")
        )
    )
)

@Preview(
    name = "Owner Penawaran RAB - Data Ponsel (390x844)",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerPenawaranDataPhonePreview() {
    val sample = sampleReferenceQuotations()
    val summary = computeOwnerQuotationSummary(sample, sample.size.toLong())
    TbterminalappTheme {
        OwnerPenawaranScreen(
            summary = summary,
            periodPillLabel = "Semua periode",
            quotations = sample,
            panelTitle = "Semua periode",
            sortLabel = "Urut: Terbaru",
            footerStatus = PelangganFooterStatus.END_OF_LIST,
            hasMorePages = false,
            isLoading = false,
            errorMessage = null,
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onResetFilters = {},
            onRetry = {},
            onQuotationClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Owner Penawaran RAB - Data Tablet (1024x768)",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerPenawaranDataTabletPreview() {
    val sample = sampleReferenceQuotations()
    val summary = computeOwnerQuotationSummary(sample, sample.size.toLong())
    TbterminalappTheme {
        OwnerPenawaranScreen(
            summary = summary,
            periodPillLabel = "Semua periode",
            quotations = sample,
            panelTitle = "Semua periode",
            sortLabel = "Urut: Terbaru",
            footerStatus = PelangganFooterStatus.END_OF_LIST,
            hasMorePages = false,
            isLoading = false,
            errorMessage = null,
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onResetFilters = {},
            onRetry = {},
            onQuotationClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Owner Penawaran RAB - Kosong Ponsel (390x844)",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerPenawaranEmptyPhonePreview() {
    TbterminalappTheme {
        OwnerPenawaranScreen(
            summary = OwnerQuotationSummaryUiState(),
            periodPillLabel = "Semua periode",
            quotations = emptyList(),
            panelTitle = "Semua periode",
            sortLabel = "Urut: Terbaru",
            footerStatus = PelangganFooterStatus.NONE,
            hasMorePages = false,
            isLoading = false,
            errorMessage = null,
            isSearchExpanded = false,
            searchQuery = "",
            isFiltered = false,
            onBack = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchChanged = {},
            onOpenFilter = {},
            onResetFilters = {},
            onRetry = {},
            onQuotationClick = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onNavSelect = {},
            autoFocusSearch = false
        )
    }
}

@Preview(
    name = "Detail Penawaran RAB - Ponsel (390x844)",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerPenawaranDetailPhonePreview() {
    TbterminalappTheme {
        OwnerPenawaranDetailModal(
            detail = sampleReferenceQuotationDetail(),
            storeName = "TB Maju Jaya",
            canConvertToPos = false,
            isMutating = false,
            onDismiss = {},
            onPrintPdf = {},
            onShareText = {},
            onCancel = {},
            onConvertToTransaction = {}
        )
    }
}
