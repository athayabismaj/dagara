package id.dagara.app.ui.quotations

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.QuotationRepository
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.dashboard.owner.OwnerPenawaranRoute

/** Penawaran untuk pemilik. Kasir memakai `ui/kasir/penawaran`. */
@Composable
fun QuotationsScreen(
    quotationRepository: QuotationRepository,
    onBackClick: () -> Unit,
    storeName: String = LocalStoreIdentity.current.displayStoreName(),
    viewModel: QuotationsViewModel = viewModel(factory = QuotationsViewModel.factory(quotationRepository)),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var showFilterPopup by remember { mutableStateOf(false) }

    OwnerPenawaranRoute(
        uiState = uiState,
        storeName = storeName,
        canConvertToPos = false,
        showOwnerConversionHint = true,
        isSearchExpanded = isSearchExpanded,
        showFilterPopup = showFilterPopup,
        onOpenSearch = { isSearchExpanded = true },
        onCloseSearch = {
            isSearchExpanded = false
            if (uiState.searchQuery.isNotEmpty()) viewModel.onSearchChanged("")
        },
        onSearchChanged = viewModel::onSearchChanged,
        onOpenFilter = { showFilterPopup = true },
        onDismissFilter = { showFilterPopup = false },
        onApplyFilter = viewModel::applyFilters,
        onResetFilters = viewModel::resetFilters,
        onOpenDetail = viewModel::openDetail,
        onDismissDetail = viewModel::dismissDetail,
        onUpdateStatus = viewModel::updateStatus,
        onConvertToTransaction = {},
        onRefresh = viewModel::refresh,
        onLoadNextPage = viewModel::loadNextPage,
        onRetryLoadMore = viewModel::retryLoadMore,
        onBack = onBackClick,
        onDismissMessage = viewModel::clearActionMessage,
    )
}
