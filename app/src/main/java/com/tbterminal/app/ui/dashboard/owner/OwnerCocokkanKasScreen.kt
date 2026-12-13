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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.tbterminal.app.data.model.CashExpense
import com.tbterminal.app.data.model.CashSession
import com.tbterminal.app.data.model.CashTransaction
import com.tbterminal.app.ui.auth.DotsPattern
import com.tbterminal.app.ui.auth.RingsPattern
import com.tbterminal.app.ui.cash.ShiftSettlementDialog
import com.tbterminal.app.ui.cashdetail.CashReconciliationDetailUiState
import com.tbterminal.app.ui.common.parseWholeRupiahInput
import com.tbterminal.app.ui.common.sanitizeWholeRupiahInput
import com.tbterminal.app.ui.components.AppSheetFooter
import com.tbterminal.app.ui.components.AppSheetModal
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.dashboard.LocalBackofficePageNavigation
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.ChipBg
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerAmberBg
import com.tbterminal.app.ui.theme.OwnerAmberInk
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerDivider
import com.tbterminal.app.ui.theme.OwnerOnGreenMuted
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

private val CocokkanKasWibZone = ZoneId.of("Asia/Jakarta")

internal fun formatShortSessionCode(sessionId: String): String {
    val clean = sessionId.trim().removePrefix("ses-")
    return clean.take(8).ifEmpty { "-" }
}

internal fun formatCashShiftWindow(
    openedAt: String,
    closedAt: String?,
    currentYear: Int = LocalDate.now(CocokkanKasWibZone).year
): String {
    val openText = formatHistoryShortDateTime(openedAt, currentYear)
    val closeText = closedAt?.let { raw ->
        val closedFull = formatHistoryShortDateTime(raw, currentYear)
        val openDay = openText.substringBeforeLast(",", "")
        val closeDay = closedFull.substringBeforeLast(",", "")
        if (openDay.isNotEmpty() && openDay == closeDay) {
            closedFull.substringAfterLast(",").trim()
        } else {
            closedFull
        }
    }
    return if (closeText != null) "$openText \u2013 $closeText" else "Mulai $openText"
}

internal fun formatSignedCashDifference(difference: BigDecimal, compact: Boolean = false): String {
    val cmp = difference.compareTo(BigDecimal.ZERO)
    if (cmp == 0) return "Rp 0"
    val absAmount = difference.abs()
    val formatted = if (compact) {
        formatSalesColumnCompactRupiah(absAmount)
    } else {
        formatRupiahWhole(absAmount)
    }
    val prefix = if (cmp > 0) "+" else "-"
    return "$prefix$formatted"
}

internal fun resolveCashSessionTransactionStatus(transaction: CashTransaction): Pair<String, Color> {
    val raw = transaction.status.trim().lowercase()
    return when {
        transaction.voidedAt != null || raw == "void" || raw == "voided" || raw == "dibatalkan" ->
            "Dibatalkan" to FieldErrorColor
        raw == "lunas" || raw == "paid" || raw == "completed" ->
            "Lunas" to Brand
        raw == "dp" || raw == "partial" ->
            "DP" to OwnerAmberInk
        raw == "hutang" || raw == "unpaid" || raw == "belum lunas" ->
            "Belum lunas" to OwnerAmberInk
        else -> (transaction.status.replace('_', ' ').ifBlank { "Selesai" }) to Muted
    }
}

/**
 * Route Owner untuk halaman Cocokkan Kas (detail rekonsiliasi sesi kasir) yang seragam dengan
 * Daftar Produk, Harga Produk, Kartu Stok, dan Detail Nota Pembelian.
 */
@Composable
internal fun OwnerCocokkanKasRoute(
    uiState: CashReconciliationDetailUiState,
    onOpenHistory: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: (Int) -> Unit,
    onOpenCloseDialog: () -> Unit,
    onDismissCloseDialog: () -> Unit,
    onConfirmForceClose: (BigDecimal, String?) -> Unit,
    onDismissMessage: () -> Unit,
    onBack: (() -> Unit)?,
    onDashboardClick: () -> Unit,
    onFinanceClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageBack = LocalBackofficePageNavigation.current.onBack
    val navigateBack: () -> Unit = pageBack ?: onBack ?: onOpenHistory
    val handleNavSelect: (DashboardNavDestination) -> Unit = { destination ->
        when (destination) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub)
            DashboardNavDestination.KEUANGAN ->
                destinationNavigator?.invoke(AdminDestination.FinanceHub) ?: onFinanceClick()
            DashboardNavDestination.STOK ->
                destinationNavigator?.invoke(AdminDestination.StockHub)
            DashboardNavDestination.MENU ->
                destinationNavigator?.invoke(AdminDestination.MoreHub)
        }
    }

    var showSettlementDialog by remember { mutableStateOf(false) }

    BackHandler { navigateBack() }

    Box(modifier = modifier.fillMaxSize()) {
        OwnerCocokkanKasScreen(
            uiState = uiState,
            onBack = navigateBack,
            onOpenHistory = onOpenHistory,
            onOpenSettlement = { showSettlementDialog = true },
            onOpenCloseDialog = onOpenCloseDialog,
            onRetry = onRetry,
            onLoadMore = onLoadMore,
            onRetryLoadMore = onRetryLoadMore,
            onNavSelect = handleNavSelect
        )

        if (uiState.closeSuccessMessage != null) {
            TopFloatingCapsule(
                message = uiState.closeSuccessMessage,
                error = null,
                onDismiss = onDismissMessage,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
                    .zIndex(99f)
                    .testTag("cash-detail-toast")
            )
        }
    }

    if (uiState.showCloseDialog && uiState.session != null) {
        OwnerForceCloseSessionModal(
            session = uiState.session,
            isClosing = uiState.isClosingSession,
            errorMessage = uiState.closeErrorMessage,
            onDismiss = onDismissCloseDialog,
            onConfirm = onConfirmForceClose
        )
    }

    if (showSettlementDialog && uiState.session != null) {
        ShiftSettlementDialog(
            session = uiState.session,
            onDismiss = { showSettlementDialog = false }
        )
    }
}

@Composable
internal fun OwnerCocokkanKasScreen(
    uiState: CashReconciliationDetailUiState,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettlement: () -> Unit,
    onOpenCloseDialog: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: (Int) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val currentYear = remember { LocalDate.now(CocokkanKasWibZone).year }
    val hasMorePages = uiState.session != null && uiState.page < uiState.totalPages
    val footerStatus = remember(
        uiState.session,
        uiState.transactions.isEmpty(),
        uiState.isLoadingMore,
        uiState.loadMoreError,
        hasMorePages
    ) {
        when {
            uiState.session == null || uiState.transactions.isEmpty() -> PelangganFooterStatus.NONE
            uiState.isLoadingMore -> PelangganFooterStatus.LOADING
            uiState.loadMoreError != null -> PelangganFooterStatus.ERROR
            !hasMorePages -> PelangganFooterStatus.END_OF_LIST
            else -> PelangganFooterStatus.NONE
        }
    }

    LaunchedEffect(listState, uiState.transactions.size, hasMorePages, footerStatus) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val totalItems = listState.layoutInfo.totalItemsCount
            lastVisible >= (totalItems - 3).coerceAtLeast(0) && totalItems > 1
        }.collect { nearBottom ->
            if (nearBottom && hasMorePages && footerStatus == PelangganFooterStatus.NONE) {
                onLoadMore()
            }
        }
    }

    val handleRetryLoadMore = { onRetryLoadMore(uiState.page + 1) }

    OwnerSecondaryLazyDetailScaffold(
        title = "Cocokkan kas",
        listTestTag = "cash-detail-lazy-list",
        topBar = {
            OwnerSecondaryBackTopBar(
                title = "Cocokkan kas",
                onBack = onBack,
                backTestTag = "cash-detail-back-btn"
            )
        },
        summaryContent = { isTablet ->
            CocokkanKasHeroSummary(
                session = uiState.session,
                isLoading = uiState.isLoading,
                isTablet = isTablet
            )
        },
        onNavSelect = onNavSelect,
        listState = listState,
        activeNavDestination = DashboardNavDestination.KEUANGAN,
        modifier = modifier.testTag("owner-cocokkan-kas-screen")
    ) { isTablet ->
        val horizontalPadding = if (isTablet) 0.dp else 21.dp
        if (uiState.session == null) {
            item(key = "cash-detail-unavailable") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPadding)
                ) {
                    CocokkanKasUnavailableState(
                        uiState = uiState,
                        isTablet = isTablet,
                        onOpenHistory = onOpenHistory,
                        onRetry = onRetry
                    )
                }
            }
        } else {
            item(key = "cash-detail-summary") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPadding)
                ) {
                    CocokkanKasSummarySection(
                        session = uiState.session,
                        currentYear = currentYear,
                        onOpenHistory = onOpenHistory,
                        onOpenSettlement = onOpenSettlement,
                        onOpenCloseDialog = onOpenCloseDialog
                    )
                }
            }

            cocokkanKasRecordsItems(
                uiState = uiState,
                footerStatus = footerStatus,
                currentYear = currentYear,
                horizontalPadding = horizontalPadding,
                onRetryLoadMore = handleRetryLoadMore
            )
        }
    }
}

@Composable
private fun CocokkanKasHeroSummary(
    session: CashSession?,
    isLoading: Boolean,
    isTablet: Boolean
) {
    if (session == null) {
        OwnerHistoryHeroSummary(
            totalLabel = if (isLoading) "Memuat data sesi..." else "Cocokkan kas",
            totalAmount = BigDecimal.ZERO,
            totalTestTag = "cash-detail-hero-amount",
            metrics = listOf(
                OwnerHistoryHeroMetric("Modal awal", "Rp 0", "cash-detail-hero-opening"),
                OwnerHistoryHeroMetric("Kas sistem", "Rp 0", "cash-detail-hero-system"),
                OwnerHistoryHeroMetric("Selisih", "\u2014", "cash-detail-hero-diff")
            ),
            isTablet = isTablet
        )
        return
    }

    val isOpen = session.status.equals("OPEN", ignoreCase = true)
    val hasDiff = session.difference != null && session.difference.compareTo(BigDecimal.ZERO) != 0
    val dotColor = if (isOpen || hasDiff) OwnerHistoryAmberDotColor else OwnerHistoryLunasDotColor
    val statusText = if (isOpen) "Sesi terbuka" else "Sesi selesai"
    val cashierName = session.userName?.trim()?.ifEmpty { "Kasir" } ?: "Kasir"
    val sessionCode = remember(session.id) { formatShortSessionCode(session.id) }
    val currentYear = remember { LocalDate.now(CocokkanKasWibZone).year }
    val shiftWindowText = remember(session.openedAt, session.closedAt, currentYear) {
        formatCashShiftWindow(session.openedAt, session.closedAt, currentYear)
    }

    val heroLabel = if (session.closingCash != null) "Kas fisik diterima" else "Kas sistem saat ini"
    val heroAmount = session.closingCash ?: (session.systemCash ?: session.openingCash)
    val openingCompact = remember(session.openingCash) { formatSalesColumnCompactRupiah(session.openingCash) }
    val systemAmount = session.systemCash ?: session.openingCash
    val systemCompact = remember(systemAmount) { formatSalesColumnCompactRupiah(systemAmount) }
    val diffCompact = remember(session.difference) {
        session.difference?.let { formatSignedCashDifference(it, compact = true) } ?: "Belum tutup"
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = cashierName,
                style = ownerTextStyle(
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .cssLineBoxHeight(22.dp)
                    .testTag("cash-detail-hero-cashier")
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
                    text = statusText,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OnBrand
                    ),
                    maxLines = 1,
                    modifier = Modifier
                        .cssLineBoxHeight(18.dp)
                        .testTag("cash-detail-hero-status")
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "No. sesi $sessionCode",
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = OwnerOnGreenMuted,
                    tabularNumbers = true
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .cssLineBoxHeight(18.dp)
                    .testTag("cash-detail-hero-session-id")
            )

            Text(
                text = shiftWindowText,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = OwnerOnGreenMuted,
                    tabularNumbers = true
                ),
                maxLines = 1,
                modifier = Modifier
                    .cssLineBoxHeight(18.dp)
                    .testTag("cash-detail-hero-shift-time")
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        OwnerHistoryHeroSummary(
            totalLabel = heroLabel,
            totalAmount = heroAmount,
            totalTestTag = "cash-detail-hero-amount",
            metrics = listOf(
                OwnerHistoryHeroMetric("Modal awal", openingCompact, "cash-detail-hero-opening"),
                OwnerHistoryHeroMetric("Kas sistem", systemCompact, "cash-detail-hero-system"),
                OwnerHistoryHeroMetric("Selisih", diffCompact, "cash-detail-hero-diff")
            ),
            isTablet = isTablet
        )
    }
}

@Composable
private fun CocokkanKasUnavailableState(
    uiState: CashReconciliationDetailUiState,
    isTablet: Boolean,
    onOpenHistory: () -> Unit,
    onRetry: () -> Unit
) {
    when {
        uiState.sessionId.isBlank() -> {
            EmptyState(
                icon = OwnerIcons.ClipboardCheck,
                iconContainerColor = ChipBg,
                iconTint = Muted,
                title = "Pilih sesi kas",
                description = "Pilih sesi kas dari halaman Kas harian atau Pengeluaran kas.",
                showAddButton = true,
                onAddCustomerClick = onOpenHistory,
                buttonTestTag = "cash-detail-open-history-empty",
                buttonLabel = "Buka riwayat kas",
                modifier = if (isTablet) Modifier.widthIn(max = 360.dp) else Modifier
            )
        }
        uiState.isLoading -> {
            DetailStrukSkeleton()
        }
        uiState.errorMessage != null -> {
            CatalogErrorPanel(
                message = uiState.errorMessage,
                retryTestTag = "cash-detail-retry",
                onRetry = onRetry
            )
        }
    }
}

@Composable
private fun CocokkanKasSummarySection(
    session: CashSession,
    currentYear: Int,
    onOpenHistory: () -> Unit,
    onOpenSettlement: () -> Unit,
    onOpenCloseDialog: () -> Unit
) {
    val isOpen = session.status.equals("OPEN", ignoreCase = true)
    val cashierName = session.userName?.trim()?.ifEmpty { "Kasir" } ?: "Kasir"
    val systemCash = session.systemCash ?: session.openingCash
    val diffText = remember(session.difference) {
        session.difference?.let { formatSignedCashDifference(it) } ?: "\u2014"
    }
    val diffColor = when {
        session.difference == null -> Muted
        session.difference.compareTo(BigDecimal.ZERO) == 0 -> Brand
        session.difference.signum() < 0 -> FieldErrorColor
        else -> OwnerAmberInk
    }
    val shiftLabel = remember(session.openedAt, session.closedAt, currentYear) {
        formatCashShiftWindow(session.openedAt, session.closedAt, currentYear)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (isOpen) {
            OpenSessionSupervisorBanner(
                cashierName = cashierName,
                onForceCloseClick = onOpenCloseDialog
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CocokkanKasActionChip(
                label = "Slip tutup shift",
                icon = OwnerIcons.Printer,
                onClick = onOpenSettlement,
                testTag = "cash-detail-settlement-btn",
                modifier = Modifier.weight(1f)
            )
            CocokkanKasActionChip(
                label = "Riwayat kas",
                icon = OwnerIcons.CalendarRange,
                onClick = onOpenHistory,
                testTag = "cash-detail-history-btn",
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DetailSectionHeading(title = "Ringkasan kas")
            Text(
                text = if (isOpen) "Shift aktif" else "Shift selesai",
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isOpen) OwnerAmberInk else Brand
                ),
                modifier = Modifier.cssLineBoxHeight(18.dp)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        CocokkanKasSummaryRow(
            label = "Waktu shift",
            value = shiftLabel,
            valueWeight = FontWeight.Normal,
            valueTestTag = "cash-detail-shift-window"
        )
        DetailRowDivider()
        CocokkanKasSummaryRow(
            label = "Modal awal",
            value = formatRupiahWhole(session.openingCash),
            valueTestTag = "cash-detail-opening-cash"
        )
        DetailRowDivider()
        CocokkanKasSummaryRow(
            label = "Kas sistem",
            value = formatRupiahWhole(systemCash),
            valueTestTag = "cash-detail-system-cash"
        )
        DetailRowDivider()
        CocokkanKasSummaryRow(
            label = "Pengeluaran kas",
            value = formatRupiahWhole(session.totalExpenses),
            valueTestTag = "cash-detail-total-expenses"
        )
        DetailRowDivider()
        CocokkanKasSummaryRow(
            label = "Kas fisik",
            value = session.closingCash?.let(::formatRupiahWhole) ?: "Belum dihitung",
            valueColor = if (session.closingCash == null) Muted else Ink,
            valueWeight = FontWeight.SemiBold,
            valueTestTag = "cash-detail-closing-cash"
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(OwnerBorder)
        )

        CocokkanKasSummaryRow(
            label = "Selisih",
            value = diffText,
            labelWeight = FontWeight.SemiBold,
            labelColor = Ink,
            valueColor = diffColor,
            valueWeight = FontWeight.Bold,
            valueSize = 16.sp,
            valueTestTag = "cash-detail-diff"
        )

        if (!session.notes.isNullOrBlank()) {
            DetailRowDivider()
            CocokkanKasSummaryRow(
                label = "Catatan",
                value = session.notes.trim(),
                valueColor = Muted,
                valueWeight = FontWeight.Normal,
                singleLineValue = false,
                valueTestTag = "cash-detail-notes"
            )
        }
        OwnerCocokkanKasV1SummaryRows(session = session)
    }
}

private fun LazyListScope.cocokkanKasRecordsItems(
    uiState: CashReconciliationDetailUiState,
    footerStatus: PelangganFooterStatus,
    currentYear: Int,
    horizontalPadding: Dp,
    onRetryLoadMore: () -> Unit
) {
    item(key = "cash-detail-expenses-header") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceWhite)
                .padding(horizontal = horizontalPadding)
        ) {
            Spacer(modifier = Modifier.height(28.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DetailSectionHeading(title = "Pengeluaran kas")
                Text(
                    text = "${uiState.expenses.size} catatan",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    modifier = Modifier
                        .cssLineBoxHeight(18.dp)
                        .testTag("cash-detail-expense-count")
                )
            }
            if (uiState.expenses.isEmpty()) {
                Text(
                    text = "Tidak ada pengeluaran pada sesi ini.",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted
                    ),
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            }
        }
    }

    if (uiState.expenses.isNotEmpty()) {
        itemsIndexed(
            items = uiState.expenses,
            key = { _, expense -> "expense-${expense.id}" }
        ) { index, expense ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceWhite)
                    .padding(horizontal = horizontalPadding)
            ) {
                CocokkanKasExpenseRow(
                    expense = expense,
                    currentYear = currentYear
                )
                if (index < uiState.expenses.lastIndex) {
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

    item(key = "cash-detail-transactions-header") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceWhite)
                .padding(horizontal = horizontalPadding)
        ) {
            Spacer(modifier = Modifier.height(32.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DetailSectionHeading(title = "Transaksi dalam sesi")
                Text(
                    text = "${uiState.totalTransactions} transaksi",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    modifier = Modifier
                        .cssLineBoxHeight(18.dp)
                        .testTag("cash-detail-transaction-count")
                )
            }
            if (uiState.transactions.isEmpty()) {
                Text(
                    text = "Belum ada transaksi pada sesi ini.",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted
                    ),
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            }
        }
    }

    if (uiState.transactions.isNotEmpty()) {
        itemsIndexed(
            items = uiState.transactions,
            key = { _, transaction -> "tx-${transaction.id}" }
        ) { index, transaction ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceWhite)
                    .padding(horizontal = horizontalPadding)
            ) {
                CocokkanKasTransactionRow(
                    transaction = transaction,
                    currentYear = currentYear
                )
                if (index < uiState.transactions.lastIndex) {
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

    if (footerStatus != PelangganFooterStatus.NONE) {
        item(key = "cash-detail-footer") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceWhite)
                    .padding(horizontal = horizontalPadding)
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                ListFooterState(
                    status = footerStatus,
                    onRetry = onRetryLoadMore,
                    loadingText = "Memuat transaksi lainnya\u2026",
                    endText = "Semua transaksi sudah ditampilkan",
                    footerTestTag = "cash-detail-footer",
                    retryTestTag = "cash-detail-footer-retry"
                )
            }
        }
    }
}

@Composable
private fun OpenSessionSupervisorBanner(
    cashierName: String,
    onForceCloseClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(OwnerAmberBg)
            .border(1.dp, OwnerAmberInk.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .padding(16.dp)
            .testTag("cash-detail-open-banner"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Sesi kasir masih terbuka",
            style = ownerTextStyle(
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerAmberInk
            ),
            modifier = Modifier.cssLineBoxHeight(20.dp)
        )
        Text(
            text = "Sesi ini belum ditutup oleh $cashierName. Owner dapat menutup sesi dan mencatat kas fisik secara manual.",
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = Ink
            )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(OwnerAmberInk)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onForceCloseClick
                )
                .testTag("cash-detail-force-close-btn"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Tutup sesi kasir",
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand
                )
            )
        }
    }
}

@Composable
private fun CocokkanKasActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceWhite)
            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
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
            tint = Ink,
            size = 18.dp
        )
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.cssLineBoxHeight(18.dp)
        )
    }
}

@Composable
private fun DetailSectionHeading(title: String) {
    Text(
        text = title,
        style = ownerTextStyle(
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = Ink
        ),
        modifier = Modifier
            .padding(bottom = 4.dp)
            .cssLineBoxHeight(20.dp)
            .semantics { heading() }
    )
}

@Composable
private fun DetailRowDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(OwnerDivider)
    )
}

@Composable
private fun CocokkanKasSummaryRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    labelWeight: FontWeight = FontWeight.Normal,
    labelColor: Color = Muted,
    valueColor: Color = Ink,
    valueWeight: FontWeight = FontWeight.Medium,
    valueSize: TextUnit = 15.sp,
    singleLineValue: Boolean = true,
    valueTestTag: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = if (singleLineValue) Alignment.CenterVertically else Alignment.Top
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = labelWeight,
                color = labelColor
            ),
            maxLines = 1,
            modifier = Modifier.cssLineBoxHeight(20.dp)
        )

        Text(
            text = value,
            style = ownerTextStyle(
                fontSize = valueSize,
                lineHeight = 20.sp,
                fontWeight = valueWeight,
                color = valueColor,
                tabularNumbers = true
            ),
            maxLines = if (singleLineValue) 1 else 4,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier
                .weight(1f)
                .let { if (valueTestTag != null) it.testTag(valueTestTag) else it }
        )
    }
}

@Composable
private fun CocokkanKasIconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceWhite)
            .border(1.dp, OwnerBorder, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        OwnerVectorIcon(
            imageVector = icon,
            tint = Brand,
            size = 20.dp
        )
    }
}

@Composable
private fun CocokkanKasExpenseRow(
    expense: CashExpense,
    currentYear: Int
) {
    val dateText = remember(expense.createdAt, currentYear) {
        formatHistoryShortDateTime(expense.createdAt, currentYear)
    }
    val amountText = remember(expense.amount) { formatRupiahWhole(expense.amount) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .padding(vertical = 14.dp)
            .testTag("cash-detail-expense-${expense.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CocokkanKasIconBadge(
            icon = OwnerIcons.Banknote,
            modifier = Modifier.testTag("cash-detail-expense-icon-${expense.id}")
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = expense.description.trim().ifEmpty { "Pengeluaran kas" },
                style = ownerTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = Ink
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = dateText,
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

        Text(
            text = amountText,
            style = ownerTextStyle(
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                tabularNumbers = true
            ),
            maxLines = 1,
            modifier = Modifier.cssLineBoxHeight(20.dp)
        )
    }
}

@Composable
private fun CocokkanKasTransactionRow(
    transaction: CashTransaction,
    currentYear: Int
) {
    val dateText = remember(transaction.createdAt, currentYear) {
        formatHistoryShortDateTime(transaction.createdAt, currentYear)
    }
    val customerLabel = transaction.customerName?.trim()?.ifEmpty { "Pelanggan umum" } ?: "Pelanggan umum"
    val amountText = remember(transaction.total) { formatRupiahWhole(transaction.total) }
    val (statusLabel, statusColor) = remember(transaction) {
        resolveCashSessionTransactionStatus(transaction)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .padding(vertical = 14.dp)
            .testTag("cash-detail-tx-${transaction.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CocokkanKasIconBadge(
            icon = OwnerIcons.Receipt,
            modifier = Modifier.testTag("cash-detail-tx-icon-${transaction.id}")
        )

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = transaction.receiptId.ifBlank { transaction.id },
                    style = ownerTextStyle(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = Ink,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .cssLineBoxHeight(20.dp)
                )

                Text(
                    text = amountText,
                    style = ownerTextStyle(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    modifier = Modifier.cssLineBoxHeight(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$customerLabel \u00B7 $dateText",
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
                    modifier = Modifier.cssLineBoxHeight(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun OwnerForceCloseSessionModal(
    session: CashSession,
    isClosing: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConfirm: (BigDecimal, String?) -> Unit
) {
    var cashInput by remember { mutableStateOf("") }
    var notesInput by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val cashierName = session.userName?.trim()?.ifEmpty { "Kasir" } ?: "Kasir"
    val systemCash = session.systemCash ?: session.openingCash
    val displayError = localError ?: errorMessage

    AppSheetModal(
        title = "Tutup sesi kasir",
        subtitle = "Menutup sesi shift $cashierName. Kas sistem tercatat ${formatRupiahWhole(systemCash)}.",
        onDismiss = { if (!isClosing) onDismiss() },
        dismissOnClickOutside = !isClosing,
        maxPhoneHeightFraction = 0.85f,
        sheetTestTag = "cash-detail-close-dialog",
        footer = { isTablet ->
            AppSheetFooter(
                isTablet = isTablet,
                primaryText = "Konfirmasi tutup",
                onPrimaryClick = {
                    val raw = cashInput.trim()
                    if (raw.isBlank()) {
                        localError = "Masukkan jumlah uang kas fisik."
                        return@AppSheetFooter
                    }
                    val amount = parseWholeRupiahInput(raw)
                    if (amount == null || amount < BigDecimal.ZERO) {
                        localError = "Nominal kas fisik tidak valid."
                        return@AppSheetFooter
                    }
                    onConfirm(amount, notesInput.trim().ifBlank { null })
                },
                secondaryText = "Batal",
                onSecondaryClick = onDismiss,
                primaryEnabled = !isClosing,
                secondaryEnabled = !isClosing,
                isLoading = isClosing,
                primaryContainerColor = OwnerAmberInk,
                secondaryWeight = 1f,
                primaryWeight = 1.4f,
                primaryTestTag = "cash-detail-close-confirm-btn"
            )
        }
    ) {
        FormField(
            label = "Jumlah kas fisik",
            value = cashInput,
            onValueChange = { raw ->
                cashInput = sanitizeWholeRupiahInput(raw)
                localError = null
            },
            placeholder = "0",
            prefixText = "Rp",
            tabularNumbers = true,
            enabled = !isClosing,
            visualTransformation = ThousandSeparatorVisualTransformation,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            errorText = displayError,
            testTag = "cash-detail-close-amount-input"
        )

        Spacer(modifier = Modifier.height(16.dp))

        FormField(
            label = "Catatan penutupan",
            optional = true,
            value = notesInput,
            onValueChange = { notesInput = it },
            placeholder = "Contoh: ditutup oleh owner karena shift selesai",
            singleLine = false,
            fieldHeight = 80.dp,
            multilineTopPadding = 14.dp,
            enabled = !isClosing,
            testTag = "cash-detail-close-notes-input"
        )
    }
}

internal fun sampleReferenceOwnerCocokkanKasState(): CashReconciliationDetailUiState {
    val session = CashSession(
        id = "ses-91a8b20c",
        userId = "u1",
        userName = "Kasir Shift Siang",
        openedAt = "2026-12-02T01:00:00Z",
        closedAt = "2026-12-02T09:15:00Z",
        openingCash = BigDecimal("500000"),
        closingCash = BigDecimal("3125000"),
        systemCash = BigDecimal("3150000"),
        difference = BigDecimal("-25000"),
        totalExpenses = BigDecimal("225000"),
        totalCashIn = BigDecimal("2875000"),
        notes = "Selisih uang receh kembalian shift siang",
        status = "CLOSED"
    )
    val expenses = listOf(
        CashExpense(
            id = "exp-1",
            sessionId = "ses-91a8b20c",
            userId = "u1",
            userName = "Kasir Shift Siang",
            amount = BigDecimal("180000"),
            description = "Beli solar truk pengantar pagi",
            createdAt = "2026-12-02T01:30:00Z"
        ),
        CashExpense(
            id = "exp-2",
            sessionId = "ses-91a8b20c",
            userId = "u1",
            userName = "Kasir Shift Siang",
            amount = BigDecimal("45000"),
            description = "Air mineral galon & kopi gudang",
            createdAt = "2026-12-02T03:15:00Z"
        )
    )
    val transactions = listOf(
        CashTransaction(
            id = "tx-1",
            receiptId = "TRX-20261202-001",
            sessionId = "ses-91a8b20c",
            customerId = "c1",
            customerName = "Pak Hendra",
            status = "LUNAS",
            type = "SALE",
            total = BigDecimal("1850000"),
            paidAmount = BigDecimal("1850000"),
            createdAt = "2026-12-02T02:10:00Z"
        ),
        CashTransaction(
            id = "tx-2",
            receiptId = "TRX-20261202-002",
            sessionId = "ses-91a8b20c",
            customerId = null,
            customerName = null,
            status = "LUNAS",
            type = "SALE",
            total = BigDecimal("1025000"),
            paidAmount = BigDecimal("1025000"),
            createdAt = "2026-12-02T04:45:00Z"
        )
    )
    return CashReconciliationDetailUiState(
        sessionId = session.id,
        session = session,
        expenses = expenses,
        transactions = transactions,
        page = 1,
        totalPages = 1,
        totalTransactions = 2L,
        isLoading = false
    )
}

@Preview(
    name = "Owner Cocokkan Kas - Ponsel",
    widthDp = 390,
    heightDp = 960,
    showBackground = true
)
@Composable
internal fun OwnerCocokkanKasPhonePreview() {
    TbterminalappTheme {
        OwnerCocokkanKasRoute(
            uiState = sampleReferenceOwnerCocokkanKasState(),
            onOpenHistory = {},
            onRetry = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onOpenCloseDialog = {},
            onDismissCloseDialog = {},
            onConfirmForceClose = { _, _ -> },
            onDismissMessage = {},
            onBack = {},
            onDashboardClick = {},
            onFinanceClick = {}
        )
    }
}

@Preview(
    name = "Owner Cocokkan Kas - Tablet",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerCocokkanKasTabletPreview() {
    TbterminalappTheme {
        OwnerCocokkanKasRoute(
            uiState = sampleReferenceOwnerCocokkanKasState(),
            onOpenHistory = {},
            onRetry = {},
            onLoadMore = {},
            onRetryLoadMore = {},
            onOpenCloseDialog = {},
            onDismissCloseDialog = {},
            onConfirmForceClose = { _, _ -> },
            onDismissMessage = {},
            onBack = {},
            onDashboardClick = {},
            onFinanceClick = {}
        )
    }
}
