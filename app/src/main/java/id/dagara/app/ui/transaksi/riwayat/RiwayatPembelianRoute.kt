package id.dagara.app.ui.transaksi.riwayat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.ui.produk.shared.OnScreenReturned

@Composable
internal fun RiwayatPembelianRoute(
    purchasingRepository: PurchasingRepository,
    offlineStatusRepository: OfflineStatusRepository? = null,
    sessionKey: String = "",
    onBack: () -> Unit,
    onPurchaseClick: (String) -> Unit,
) {
    val vmKey = "riwayat-pembelian-$sessionKey"
    val viewModel: RiwayatPembelianViewModel = viewModel(
        key = vmKey,
        factory = RiwayatPembelianViewModel.factory(
            purchasingRepository = purchasingRepository,
            offlineStatusRepository = offlineStatusRepository,
        )
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    OnScreenReturned(key = vmKey, onReturned = viewModel::refreshOnResume)

    RiwayatPembelianScreen(
        state = state,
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
        onPurchaseClick = onPurchaseClick,
    )
}
