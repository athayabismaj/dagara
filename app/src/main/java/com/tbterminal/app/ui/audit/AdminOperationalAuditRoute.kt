package com.tbterminal.app.ui.audit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tbterminal.app.ui.dashboard.owner.OwnerRiwayatAktivitasRoute

@Composable
fun AdminOperationalAuditRoute(
    name: String,
    role: String,
    onDashboardClick: () -> Unit,
    onProductsClick: () -> Unit,
    onAddProductClick: () -> Unit,
    onProductCategoriesClick: () -> Unit,
    onProductUnitsClick: () -> Unit,
    onCashReconciliationClick: () -> Unit,
    onSalesTransactionsClick: () -> Unit,
    onReportsClick: () -> Unit,
    onPriceManagementClick: () -> Unit,
    onStockOpnameClick: () -> Unit,
    onStockOpnameFormClick: () -> Unit,
    onIncomingGoodsClick: () -> Unit,
    onIncomingGoodsFormClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    onCustomersClick: () -> Unit,
    onOperationalAuditClick: () -> Unit,
    onUserManagementClick: () -> Unit,
    onSecurityLogClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onBackToPrevious: (() -> Unit)? = null,
    onLogout: () -> Unit,
    viewModel: AdminOperationalAuditViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var showFilterPopup by rememberSaveable { mutableStateOf(false) }
    var showSummaryPopup by rememberSaveable { mutableStateOf(false) }

    OwnerRiwayatAktivitasRoute(
        uiState = uiState,
        isSearchExpanded = isSearchExpanded,
        showFilterPopup = showFilterPopup,
        onOpenSearch = { isSearchExpanded = true },
        onCloseSearch = {
            isSearchExpanded = false
            if (uiState.searchQuery.isNotEmpty()) {
                viewModel.setSearchQuery("")
            }
        },
        onSearchChanged = viewModel::setSearchQuery,
        onOpenFilter = { showFilterPopup = true },
        onDismissFilter = { showFilterPopup = false },
        onApplyFilter = { action, startDate, endDate, preset ->
            viewModel.applyFilter(action, startDate, endDate, preset)
        },
        onApplyExtendedFilter = { action, entityType, userId, startDate, endDate, preset ->
            viewModel.applyFilter(action, entityType, userId, startDate, endDate, preset)
        },
        onRefresh = viewModel::refresh,
        onLoadNextPage = viewModel::loadNextPage,
        onRetryLoadMore = viewModel::retryLoadMore,
        onBack = onBackToPrevious,
        onDashboardClick = onDashboardClick,
        onSalesTransactionsClick = onSalesTransactionsClick,
        onFinanceClick = onReceivablesClick,
        onStockClick = onProductsClick,
        onDismissError = viewModel::clearError
    )
}
