package id.dagara.app.ui.hutang

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.common.LocalBusinessZone
import id.dagara.app.ui.common.today
import id.dagara.app.ui.keuangan.shared.printTagihanPaymentReceipt
import id.dagara.app.ui.produk.shared.OnScreenReturned
import id.dagara.app.ui.statussinkron.OnSyncSucceeded

@Composable
internal fun HutangRoute(
    sessionUser: SessionUser,
    purchasingRepository: PurchasingRepository,
    reportsRepository: ReportsRepository?,
    userRepository: UserRepository?,
    initialTab: HutangTab?,
    pendingSubmissionStore: PendingSubmissionStore? = null,
    pendingFeedback: String? = null,
    onConsumeFeedback: () -> Unit = {},
    onOpenPayment: (String) -> Unit = {},
    onBack: () -> Unit,
    onSupplierDetailClick: (String) -> Unit,
    onRecordBillClick: () -> Unit,
    onAdjustmentClick: () -> Unit,
) {
    val context = LocalContext.current
    val zone = LocalBusinessZone.current
    val capabilities = HutangCapabilities.fromUser(sessionUser)

    val vmKey = "hutang-${sessionUser.tenantId.orEmpty()}-${sessionUser.userId.orEmpty()}"
    val viewModel: HutangViewModel = viewModel(
        key = vmKey,
        factory = HutangViewModel.factory(
            purchasingRepository = purchasingRepository,
            reportsRepository = reportsRepository,
            userRepository = if (capabilities.canLoadMembers) userRepository else null,
            capabilities = capabilities,
            initialTab = initialTab,
            pendingSubmissionStore = pendingSubmissionStore,
            today = zone::today,
        ),
    )
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(initialTab) {
        if (initialTab != null && initialTab != state.activeTab) {
            viewModel.selectTab(initialTab)
        }
    }

    LaunchedEffect(pendingFeedback) {
        if (!pendingFeedback.isNullOrBlank()) {
            viewModel.showFeedback(pendingFeedback)
            onConsumeFeedback()
        }
    }

    OnSyncSucceeded { viewModel.refresh() }
    OnScreenReturned(key = vmKey, onReturned = viewModel::refreshOnResume)

    HutangScreen(
        state = state,
        onBack = onBack,
        onSelectTab = viewModel::selectTab,
        onOpenSearch = viewModel::openSearch,
        onCloseSearch = viewModel::closeSearch,
        onQueryChange = viewModel::updateQuery,
        onApplyTagihanFilter = viewModel::applyTagihanFilter,
        onRemoveTagihanChip = viewModel::removeTagihanChip,
        onResetTagihanFilter = viewModel::resetTagihanFilter,
        onApplyPaymentFilter = viewModel::applyPaymentFilter,
        onRemovePaymentChip = viewModel::removePaymentChip,
        onResetPaymentFilter = viewModel::resetPaymentFilter,
        onShowAllPaymentDates = viewModel::showAllPaymentDates,
        onRetryAging = viewModel::retryAging,
        onRetryTagihan = viewModel::retryTagihan,
        onSupplierClick = { summary -> onSupplierDetailClick(summary.supplierId) },
        onPaymentClick = viewModel::openPaymentDetail,
        onClosePaymentDetail = viewModel::closePaymentDetail,
        onRequestCancelPayment = viewModel::openCancelDialog,
        onDismissCancelDialog = viewModel::dismissCancelDialog,
        onConfirmCancelPayment = viewModel::confirmCancelPayment,
        onPrintPaymentReceipt = { payment ->
            printTagihanPaymentReceipt(context, payment.toPrintableReceipt(zone))
            viewModel.showFeedback("Mencetak bukti ${payment.paymentNumber}.")
        },
        onRecordBillClick = onRecordBillClick,
        onAdjustmentClick = onAdjustmentClick,
        onDismissFeedback = viewModel::dismissFeedback,
        onRefresh = viewModel::refresh,
        onOpenPayment = onOpenPayment,
        onOpenUncertainCancellation = viewModel::openUncertainCancellation,
        onCheckCancelAgain = viewModel::checkCancelAgain,
    )
}
