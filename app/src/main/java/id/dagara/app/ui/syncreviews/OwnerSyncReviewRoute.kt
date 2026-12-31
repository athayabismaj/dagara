package id.dagara.app.ui.syncreviews

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.v1.OwnerSyncReviewRepository
import id.dagara.app.ui.receivables.CustomerSelectionDialog
import id.dagara.app.ui.syncreviews.components.SyncReviewSheetActions

/** [stockAdjusted] benar sekali setelah Sesuaikan stok yang dibuka dari sini tersimpan. */
@Composable
fun OwnerSyncReviewRoute(
    repository: OwnerSyncReviewRepository,
    stockChecker: SyncReviewStockChecker,
    customerRepository: CustomerRepository,
    onBack: () -> Unit,
    onAdjustStock: (productId: String, outletId: String?) -> Unit,
    stockAdjusted: Boolean,
    onStockAdjustedHandled: () -> Unit,
    /** Tab yang dibuka lebih dulu; `null` = Menunggu. */
    requestedStatus: String? = null,
    viewModel: OwnerSyncReviewViewModel = viewModel(factory = OwnerSyncReviewViewModel.factory(repository, stockChecker)),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var pickingCustomer by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(requestedStatus) { requestedStatus?.let(viewModel::selectStatus) }

    LaunchedEffect(stockAdjusted) {
        if (stockAdjusted) {
            viewModel.onStockAdjusted()
            onStockAdjustedHandled()
        }
    }

    OwnerSyncReviewScreen(
        state = state,
        actions = SyncReviewListActions(
            onBack = onBack,
            onSelectStatus = viewModel::selectStatus,
            onApplyFilter = viewModel::applyFilter,
            onRefresh = viewModel::refresh,
            onLoadMore = viewModel::loadNextPage,
            onOpenReview = viewModel::openReview,
            onMessageShown = viewModel::clearMessage,
        ),
        sheetActions = SyncReviewSheetActions(
            onClose = viewModel::closeReview,
            onReload = viewModel::reloadDetail,
            onStep = viewModel::goToStep,
            onNoteChange = viewModel::changeNote,
            onReasonChange = viewModel::changeReason,
            onPickCustomer = { pickingCustomer = true },
            onAccept = viewModel::accept,
            onDismiss = viewModel::dismiss,
            onCheckDecision = viewModel::checkDecision,
            onRecheckStock = viewModel::recheckStock,
            onAdjustStock = { productId, outletId ->
                viewModel.startStockAdjustment(productId)
                onAdjustStock(productId, outletId)
            },
        ),
    )

    if (pickingCustomer && state.detail?.needsCustomer == true) {
        CustomerSelectionDialog(
            customerRepository = customerRepository,
            selectedCustomerId = state.detail?.customer?.id.orEmpty(),
            onCustomerSelected = { customer ->
                pickingCustomer = false
                viewModel.chooseCustomer(SyncReviewCustomerChoice(customer.id, customer.name))
            },
            onDismiss = { pickingCustomer = false },
        )
    }
}
