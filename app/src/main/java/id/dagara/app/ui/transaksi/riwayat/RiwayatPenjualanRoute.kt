package id.dagara.app.ui.transaksi.riwayat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.local.dao.TransactionDao
import id.dagara.app.data.local.database.OfflineTransactionHistoryLoader
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.data.sync.v1.OfflineSyncActions
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.common.LocalBusinessZone
import id.dagara.app.ui.common.today

@Composable
internal fun RiwayatPenjualanRoute(
    sessionUser: SessionUser,
    repository: CashReconciliationRepository,
    transactionDao: TransactionDao? = null,
    offlineSyncActions: OfflineSyncActions? = null,
    offlineHistoryLoader: OfflineTransactionHistoryLoader? = null,
    offlineStatusRepository: OfflineStatusRepository? = null,
    ownerUserIdProvider: (() -> String?)? = null,
    onBack: () -> Unit,
    onSaleClick: (String) -> Unit,
) {
    val canViewReviewFlags = remember(sessionUser) {
        AppAccessPolicy.can(sessionUser, AppCapability.ALL_TRANSACTIONS)
    }
    val zone = LocalBusinessZone.current
    val viewModel: RiwayatPenjualanViewModel = viewModel(
        factory = RiwayatPenjualanViewModel.factory(
            repository = repository,
            transactionDao = transactionDao,
            offlineSyncActions = offlineSyncActions,
            offlineHistoryLoader = offlineHistoryLoader,
            offlineStatusRepository = offlineStatusRepository,
            ownerUserIdProvider = ownerUserIdProvider,
            todayProvider = zone::today,
        )
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    RiwayatPenjualanScreen(
        state = state,
        canViewReviewFlags = canViewReviewFlags,
        showBackButton = true,
        onBack = onBack,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onApplyPeriod = viewModel::applyPeriod,
        onSeeAllDates = viewModel::seeAllDates,
        onApplyFilter = viewModel::applyFilter,
        onRemoveFilterChip = viewModel::removeFilterChip,
        onResetFilters = viewModel::resetFilters,
        onFilterDraftChanged = viewModel::previewFilterCount,
        onFilterSheetDismissed = viewModel::cancelFilterPreview,
        onLoadNextPage = viewModel::loadNextPage,
        onRetryLoadMore = viewModel::loadNextPage,
        onRefresh = viewModel::refresh,
        onDismissError = viewModel::dismissError,
        onSaleClick = onSaleClick,
        onSyncLocalClick = viewModel::syncLocalTransaction,
        onSyncAllLocalClick = viewModel::syncAllLocalTransactions,
    )
}
