package com.tbterminal.app.ui.cashier.transactions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import java.time.ZoneId
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbterminal.app.data.local.dao.TransactionDao
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.sync.v1.OfflineSyncActions
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.dashboard.cashier.CashierDestination
import com.tbterminal.app.ui.dashboard.cashier.CashierOwnerScreenHost
import com.tbterminal.app.ui.dashboard.owner.OwnerRiwayatPenjualanRoute
import com.tbterminal.app.ui.salestransactions.AdminTransactionHistoryUiState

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
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var showFilterPopup by remember { mutableStateOf(false) }

    val adminUiState = remember(uiState) {
        AdminTransactionHistoryUiState(
            transactions = uiState.transactions,
            localPendingTransactions = uiState.localPendingTransactions,
            isLoading = uiState.isLoading,
            error = uiState.errorMessage,
            query = uiState.query,
            statusFilter = uiState.statusFilter,
            paymentMethodFilter = uiState.paymentMethodFilter,
            sortOrder = uiState.sortOrder,
            selectedDate = uiState.selectedDate,
            startDate = uiState.startDate,
            endDate = uiState.endDate,
            selectedPreset = uiState.selectedPreset,
            currentStart = uiState.currentStart.toInt(),
            currentEnd = uiState.currentEnd.toInt(),
            total = uiState.total,
            page = uiState.page,
            totalPages = uiState.totalPages,
            hasMorePages = uiState.page < uiState.totalPages,
            localSyncMessage = uiState.localSyncMessage,
            isBulkSyncing = uiState.isBulkSyncing,
            bulkSyncProgressMessage = uiState.bulkSyncProgressMessage,
            isOfflineData = uiState.isOfflineData,
            offlineDataLabel = uiState.offlineDataLabel,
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
        Box(modifier = Modifier.fillMaxSize()) {
            OwnerRiwayatPenjualanRoute(
                uiState = adminUiState,
                isSearchExpanded = isSearchExpanded,
                showFilterPopup = showFilterPopup,
                onOpenSearch = { isSearchExpanded = true },
                onCloseSearch = {
                    isSearchExpanded = false
                    if (uiState.query.isNotEmpty()) {
                        viewModel.updateSearchQuery("")
                    }
                },
                onSearchChanged = viewModel::updateSearchQuery,
                onOpenFilter = { showFilterPopup = true },
                onDismissFilter = { showFilterPopup = false },
                onApplyFilter = viewModel::applyFilters,
                onResetAllFilters = {
                    viewModel.updateSearchQuery("")
                    viewModel.resetFilters()
                },
                onSyncClick = viewModel::syncLocalTransaction,
                onSyncAllClick = viewModel::syncAllLocalTransactions,
                onRefresh = viewModel::refresh,
                onLoadNextPage = viewModel::nextPage,
                onRetryLoadMore = { page -> viewModel.loadTransactions(page) },
                onReceiptClick = onReceiptClick,
                onBack = onPosClick,
                onDashboardClick = onDashboardClick,
                onProductsClick = onStockCheckClick,
                onReceivablesClick = {},
                onSettingsClick = onSettingsClick,
                onDismissError = viewModel::clearFeedback,
                autoFocusSearch = false,
                onQuotationsClick = onQuotationsClick,
                businessZone = businessZone,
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
                        .zIndex(99f)
                )
            }
        }
    }
}
