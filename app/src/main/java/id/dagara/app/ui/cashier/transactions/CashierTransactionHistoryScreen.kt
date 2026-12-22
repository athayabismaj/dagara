package id.dagara.app.ui.cashier.transactions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.local.dao.TransactionDao
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.sync.v1.OfflineSyncActions
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.dashboard.cashier.CashierDestination
import id.dagara.app.ui.dashboard.cashier.CashierExpandedBreakpoint
import id.dagara.app.ui.dashboard.cashier.CashierOwnerScreenHost
import id.dagara.app.ui.dashboard.cashier.LocalCashierScreenChrome
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.parseLocalDate
import id.dagara.app.ui.salestransactions.SalesSortOrder
import id.dagara.app.ui.transaksi.SalesHistoryFilterDraft
import id.dagara.app.ui.transaksi.SalesHistorySort
import id.dagara.app.ui.transaksi.SalesPaymentMethodFilter
import id.dagara.app.ui.transaksi.SalesStatusFilter
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanScreen
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanUiState
import java.time.LocalDate
import java.time.ZoneId

@Suppress("UNUSED_PARAMETER")
@Composable
fun CashierTransactionHistoryScreen(
    name: String,
    role: String,
    cashReconciliationRepository: CashReconciliationRepository,
    transactionDao: TransactionDao? = null,
    offlineSyncActions: OfflineSyncActions? = null,
    onDashboardClick: () -> Unit,
    onPosClick: () -> Unit,
    onCashSessionClick: () -> Unit = {},
    onTransactionHistoryClick: () -> Unit = {},
    onStockCheckClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onReceiptClick: (String) -> Unit,
    onQuotationsClick: () -> Unit = {},
    onLogout: () -> Unit,
    businessZone: ZoneId = DEFAULT_BUSINESS_ZONE,
    viewModel: CashierTransactionHistoryViewModel = viewModel(
        factory = CashierTransactionHistoryViewModel.factory(
            repository = cashReconciliationRepository,
            transactionDao = transactionDao,
            offlineSyncActions = offlineSyncActions,
            businessZoneProvider = { businessZone },
        )
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val today = remember(businessZone) { LocalDate.now(businessZone) }

    val mappedState = remember(uiState, today) {
        val period = mapPresetToKeuanganPeriod(uiState.selectedPreset)
        val customStart = parseLocalDate(uiState.startDate) ?: today.withDayOfMonth(1)
        val customEnd = parseLocalDate(uiState.endDate) ?: today
        val status = when (uiState.statusFilter.trim().lowercase()) {
            "lunas", "paid" -> SalesStatusFilter.LUNAS
            "dp", "partial" -> SalesStatusFilter.DP
            "belum lunas", "hutang", "unpaid", "credit" -> SalesStatusFilter.BELUM_LUNAS
            "dibatalkan", "void", "voided" -> SalesStatusFilter.DIBATALKAN
            "direfund", "dikembalikan", "refund", "refunded" -> SalesStatusFilter.DIREFUND
            else -> SalesStatusFilter.SEMUA
        }
        val method = when (uiState.paymentMethodFilter.trim().lowercase()) {
            "tunai", "cash" -> SalesPaymentMethodFilter.TUNAI
            "transfer" -> SalesPaymentMethodFilter.TRANSFER
            "qris" -> SalesPaymentMethodFilter.QRIS
            "tempo", "credit", "kredit" -> SalesPaymentMethodFilter.TEMPO
            else -> SalesPaymentMethodFilter.SEMUA
        }
        val sort = when (uiState.sortOrder) {
            SalesSortOrder.Newest -> SalesHistorySort.TERBARU
            SalesSortOrder.HighestAmount -> SalesHistorySort.NOMINAL_TERBESAR
            SalesSortOrder.ReceiptAsc -> SalesHistorySort.NO_STRUK
        }
        RiwayatPenjualanUiState(
            items = uiState.transactions,
            localPendingTransactions = uiState.localPendingTransactions,
            // Saat online memakai meta.summary/dailyTotals dari server; saat offline disembunyikan.
            summary = if (uiState.isOfflineData) null else uiState.serverSummary,
            dailyTotals = if (uiState.isOfflineData) emptyMap() else uiState.serverDailyTotals,
            totalCount = uiState.total,
            page = uiState.page,
            totalPages = uiState.totalPages,
            hasMore = uiState.page < uiState.totalPages,
            isLoading = uiState.isLoading,
            isLoadingMore = false,
            isRefreshing = false,
            error = uiState.errorMessage,
            loadMoreError = null,
            isOfflineData = uiState.isOfflineData,
            offlineDataLabel = uiState.offlineDataLabel,
            query = uiState.query,
            period = period,
            customStart = customStart,
            customEnd = customEnd,
            today = today,
            filter = SalesHistoryFilterDraft(
                status = status,
                paymentMethod = method,
                sort = sort,
            ),
            localSyncMessage = uiState.localSyncMessage,
            isBulkSyncing = uiState.isBulkSyncing,
            bulkSyncProgressMessage = uiState.bulkSyncProgressMessage,
        )
    }

    fun applyFilterDraft(draft: SalesHistoryFilterDraft, periodPreset: String?, start: String?, end: String?) {
        val sortOrder = when (draft.sort) {
            SalesHistorySort.TERBARU -> SalesSortOrder.Newest
            SalesHistorySort.NOMINAL_TERBESAR -> SalesSortOrder.HighestAmount
            SalesHistorySort.NO_STRUK -> SalesSortOrder.ReceiptAsc
        }
        viewModel.applyFilters(
            status = draft.status.apiValue ?: "Semua",
            paymentMethod = draft.paymentMethod.label,
            startDateStr = start,
            endDateStr = end,
            preset = periodPreset,
            sortOrder = sortOrder,
        )
    }

    CashierOwnerScreenHost(
        userName = name,
        role = role,
        activeDestination = CashierDestination.TransactionHistory,
        showPhoneBottomBar = true,
        onBack = onPosClick,
        onLogout = onLogout,
        onDashboardClick = onDashboardClick,
        onPosClick = onPosClick,
        onCashSessionClick = onCashSessionClick,
        onTransactionHistoryClick = onTransactionHistoryClick,
        onStockCheckClick = onStockCheckClick,
        onProfileClick = onProfileClick,
        onSettingsClick = onSettingsClick,
    ) {
        val cashierChrome = LocalCashierScreenChrome.current
        val screenBody: @Composable () -> Unit = {
            Box(modifier = Modifier.fillMaxSize()) {
                RiwayatPenjualanScreen(
                    state = mappedState,
                    canViewReviewFlags = false,
                    showBackButton = false,
                    onBack = onPosClick,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onApplyPeriod = { preset, start, end ->
                        val presetLabel = if (preset == KeuanganPeriodPreset.SEMUA) "Semua" else preset.label
                        applyFilterDraft(
                            draft = mappedState.filter,
                            periodPreset = presetLabel,
                            start = if (preset == KeuanganPeriodPreset.PILIH_TANGGAL) start.toString() else null,
                            end = if (preset == KeuanganPeriodPreset.PILIH_TANGGAL) end.toString() else null,
                        )
                    },
                    onSeeAllDates = {
                        applyFilterDraft(
                            draft = mappedState.filter,
                            periodPreset = "Semua",
                            start = null,
                            end = null,
                        )
                    },
                    onApplyFilter = { draft ->
                        val presetLabel = if (mappedState.period == KeuanganPeriodPreset.SEMUA) "Semua" else mappedState.period.label
                        applyFilterDraft(
                            draft = draft,
                            periodPreset = presetLabel,
                            start = uiState.startDate,
                            end = uiState.endDate,
                        )
                    },
                    onRemoveFilterChip = { key ->
                        val next = mappedState.filter.removeChip(key)
                        val presetLabel = if (mappedState.period == KeuanganPeriodPreset.SEMUA) "Semua" else mappedState.period.label
                        applyFilterDraft(
                            draft = next,
                            periodPreset = presetLabel,
                            start = uiState.startDate,
                            end = uiState.endDate,
                        )
                    },
                    onResetFilters = {
                        viewModel.updateSearchQuery("")
                        viewModel.resetFilters()
                    },
                    onFilterDraftChanged = {},
                    onLoadNextPage = viewModel::nextPage,
                    onRetryLoadMore = { viewModel.loadTransactions(uiState.page) },
                    onRefresh = viewModel::refresh,
                    onDismissError = viewModel::clearFeedback,
                    onSaleClick = onReceiptClick,
                    onSyncLocalClick = viewModel::syncLocalTransaction,
                    onSyncAllLocalClick = viewModel::syncAllLocalTransactions,
                    onQuotationsClick = onQuotationsClick,
                    autoFocusSearch = false,
                )

                if (!uiState.receiptMessage.isNullOrBlank()) {
                    TopFloatingCapsule(
                        message = uiState.receiptMessage,
                        error = null,
                        onDismiss = viewModel::clearFeedback,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 20.dp)
                            .zIndex(99f),
                    )
                }
            }
        }
        if (cashierChrome != null) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val showSidebar = maxWidth >= CashierExpandedBreakpoint
                if (showSidebar) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        cashierChrome.tabletSidebar()
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { screenBody() }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) { screenBody() }
                        if (cashierChrome.showPhoneBottomBar) {
                            cashierChrome.phoneBottomBar()
                        }
                    }
                }
            }
        } else {
            screenBody()
        }
    }
}

private fun mapPresetToKeuanganPeriod(raw: String?): KeuanganPeriodPreset = when (raw?.trim()?.lowercase()) {
    "hari ini" -> KeuanganPeriodPreset.HARI_INI
    "minggu ini", "7 hari terakhir" -> KeuanganPeriodPreset.MINGGU_INI
    "bulan ini" -> KeuanganPeriodPreset.BULAN_INI
    "semua", "semua tanggal" -> KeuanganPeriodPreset.SEMUA
    "pilih tanggal", "kustom", "custom" -> KeuanganPeriodPreset.PILIH_TANGGAL
    else -> KeuanganPeriodPreset.HARI_INI
}
