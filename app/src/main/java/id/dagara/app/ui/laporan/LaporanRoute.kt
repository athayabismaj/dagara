package id.dagara.app.ui.laporan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability

@Composable
fun LaporanRoute(
    sessionUser: SessionUser,
    reportsRepository: ReportsRepository,
    onBack: () -> Unit,
    onOpenKasHarian: () -> Unit,
    onOpenCustomerDetail: (String) -> Unit,
    onOpenSupplierDetail: (String) -> Unit,
) {
    val capabilities = remember(sessionUser.userId, sessionUser.role, sessionUser.capabilities) {
        LaporanCapabilities(
            canOpenKasHarian = AppAccessPolicy.can(sessionUser, AppCapability.CASH_SESSIONS),
            canOpenReceivableDetail = AppAccessPolicy.can(sessionUser, AppCapability.RECEIVABLES),
            canOpenPayableDetail = AppAccessPolicy.can(sessionUser, AppCapability.PAYABLES),
        )
    }
    val viewModel: LaporanViewModel = viewModel(
        factory = LaporanViewModel.factory(
            reportsRepository = reportsRepository,
            capabilities = capabilities,
        )
    )
    val uiState = viewModel.uiState.collectAsStateWithLifecycle().value

    LaporanScreen(
        uiState = uiState,
        onBack = onBack,
        onSelectTab = viewModel::selectTab,
        onApplyPeriod = viewModel::applyPeriod,
        onRetryActiveTab = viewModel::refreshActiveTab,
        onToggleExpandDaily = viewModel::toggleExpandDaily,
        onToggleExpandProducts = viewModel::toggleExpandProducts,
        onStockQueryChange = viewModel::setStockQuery,
        onToggleShowZeroStock = viewModel::toggleShowZeroStock,
        onToggleExpandStock = viewModel::toggleExpandStock,
        onSelectTagihanKind = viewModel::setTagihanKind,
        onOpenKasHarian = onOpenKasHarian,
        onOpenCustomerDetail = onOpenCustomerDetail,
        onOpenSupplierDetail = onOpenSupplierDetail,
    )
}
