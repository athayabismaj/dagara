package id.dagara.app.ui.kasir.riwayat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.di.businessToday
import id.dagara.app.data.di.cashierShiftReader
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.transactions.PhoneSalesReader
import id.dagara.app.data.transactions.uncertainReversals
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.checkout.components.LocalUncertainOrders
import id.dagara.app.ui.checkout.submit.CheckoutConnection
import id.dagara.app.ui.common.viewModelFactory
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.kasir.shell.KasirTujuan
import id.dagara.app.ui.kasir.shell.LocalKasirNavigator
import id.dagara.app.ui.produk.shared.OnScreenReturned
import id.dagara.app.ui.transaksi.riwayat.KasirRiwayatExtras
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanScreen

@Composable
internal fun KasirRiwayatRoute(
    user: SessionUser,
    container: AppContainer,
    startWithThisShift: Boolean,
    onBack: () -> Unit,
    onSaleClick: (String) -> Unit,
    onQuotationsClick: () -> Unit,
    onLogout: () -> Unit,
) {
    val vmKey = "kasir-riwayat-${user.tenantId.orEmpty()}-${user.userId.orEmpty()}-$startWithThisShift"
    val viewModel: KasirRiwayatViewModel = viewModel(
        key = vmKey,
        factory = viewModelFactory { KasirRiwayatViewModel(container.kasirRiwayatSources(user), startWithThisShift) },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navigator = LocalKasirNavigator.current
    val uncertainOrders = LocalUncertainOrders.current
    OnScreenReturned(key = vmKey, onReturned = viewModel::onResume)

    KasirShell(userName = user.name, role = user.role, activeMenu = KasirMenu.LAPORAN, onLogout = onLogout) {
        RiwayatPenjualanScreen(
            state = state.list,
            canViewReviewFlags = false,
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
            onQuotationsClick = onQuotationsClick.takeIf { AppAccessPolicy.can(user, AppCapability.QUOTATIONS) },
            kasir = KasirRiwayatExtras(
                phoneRows = state.phoneRows,
                periodLabel = "Dari semua tanggal".takeIf { state.isSearchingAllDates },
                emptySearchMessage = "Hanya transaksi yang kamu catat yang tampil di sini. Untuk transaksi kasir lain, minta pemilik membatalkan atau merefundnya.",
                notices = if (!state.hasNotices(uncertainOrders.count)) null else {
                    {
                        KasirRiwayatNotices(
                            state = state,
                            uncertainOrderCount = uncertainOrders.count,
                            onOpenSync = { navigator?.invoke(KasirTujuan.SINKRON) },
                            onCheckOrders = uncertainOrders.onCheck,
                            onOpenSale = onSaleClick,
                        )
                    }
                },
            ),
        )
    }
}

private fun AppContainer.kasirRiwayatSources(user: SessionUser) = KasirRiwayatSources(
    repository = cashReconciliationRepository,
    phone = PhoneSalesReader(localDatabase.transactionDao(), offlineTransactionHistoryLoader, cashierId = { user.userId }),
    readShift = cashierShiftReader(user)::read,
    isOffline = CheckoutConnection(offlineStatusRepository)::isOffline,
    uncertainReversals = pendingSubmissionStore::uncertainReversals,
    today = { businessToday() },
)
