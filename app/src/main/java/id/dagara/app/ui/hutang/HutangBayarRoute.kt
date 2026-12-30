package id.dagara.app.ui.hutang

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.ui.common.LocalBusinessZone
import id.dagara.app.ui.common.today
import id.dagara.app.ui.keuangan.shared.paymentDetailLine

@Composable
internal fun HutangBayarRoute(
    supplierId: String,
    initialPayableId: String?,
    purchasingRepository: PurchasingRepository,
    offlineStatusRepository: OfflineStatusRepository?,
    pendingSubmissionStore: PendingSubmissionStore?,
    onBack: () -> Unit,
    onPaymentSuccess: (String) -> Unit,
    /** Riwayat pembayaran ke supplier ini. */
    onOpenHistory: () -> Unit,
) {
    val zone = LocalBusinessZone.current
    val viewModel: HutangBayarViewModel = viewModel(
        key = "hutang-bayar-$supplierId-${initialPayableId.orEmpty()}",
        factory = HutangBayarViewModel.factory(
            supplierId = supplierId,
            initialPayableId = initialPayableId,
            purchasingRepository = purchasingRepository,
            offlineStatusRepository = offlineStatusRepository,
            pendingSubmissionStore = pendingSubmissionStore,
            today = zone::today,
        ),
    )
    val state by viewModel.uiState.collectAsState()

    HutangBayarScreen(
        state = state,
        onBack = onBack,
        onAmountChanged = viewModel::onAmountChanged,
        onSelectPresetOverdue = viewModel::selectPresetOverdue,
        onSelectPresetFull = viewModel::selectPresetFull,
        onMethodChanged = viewModel::onMethodChanged,
        onReferenceChanged = viewModel::onReferenceChanged,
        onNotesChanged = viewModel::onNotesChanged,
        onToggleInvoice = viewModel::toggleInvoice,
        onToggleSelectAll = viewModel::toggleSelectAll,
        onSubmit = {
            viewModel.submit { receipt ->
                onPaymentSuccess(paymentDetailLine(receipt.amount.toLong(), receipt.supplierName))
            }
        },
        onRetryLoad = viewModel::loadInvoices,
        onOpenHistory = onOpenHistory,
    )
}
