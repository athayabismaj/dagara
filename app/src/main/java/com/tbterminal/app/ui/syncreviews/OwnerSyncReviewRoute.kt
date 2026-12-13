package com.tbterminal.app.ui.syncreviews

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbterminal.app.data.repository.v1.OwnerSyncReviewRepository
import com.tbterminal.app.ui.dashboard.owner.DashboardNavDestination
import com.tbterminal.app.ui.dashboard.owner.OwnerSyncReviewScreen

@Composable
fun OwnerSyncReviewRoute(
    ownerSyncReviewRepository: OwnerSyncReviewRepository,
    onBack: () -> Unit,
    onDashboardClick: () -> Unit,
    onTransactionsClick: () -> Unit,
    onFinanceClick: () -> Unit,
    onStockClick: () -> Unit,
    viewModel: OwnerSyncReviewViewModel = viewModel(
        factory = OwnerSyncReviewViewModel.factory(ownerSyncReviewRepository),
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    OwnerSyncReviewScreen(
        uiState = uiState,
        onSelectStatus = viewModel::selectStatus,
        onSelectKind = viewModel::selectKind,
        onSelectCashier = viewModel::selectCashier,
        onDateRangeSelected = viewModel::setDateRange,
        onResetFilters = viewModel::resetFilters,
        onRefresh = viewModel::refresh,
        onLoadNextPage = viewModel::loadNextPage,
        onOpenReview = viewModel::openReviewDetail,
        onCloseDetail = viewModel::closeDetail,
        onRetryReview = viewModel::retrySelectedReview,
        onAcceptClientValues = viewModel::acceptClientValues,
        onAcceptAdjustedTime = viewModel::acceptAdjustedTime,
        onDismissReview = viewModel::dismissSelectedReview,
        onClearMessages = viewModel::clearMessages,
        onBack = onBack,
        onNavSelect = { dest ->
            when (dest) {
                DashboardNavDestination.BERANDA -> onDashboardClick()
                DashboardNavDestination.TRANSAKSI -> onTransactionsClick()
                DashboardNavDestination.KEUANGAN -> onFinanceClick()
                DashboardNavDestination.STOK -> onStockClick()
                DashboardNavDestination.MENU -> onBack()
            }
        },
    )
}
