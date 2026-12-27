package id.dagara.app.ui.kasir.detail

import androidx.compose.runtime.Composable
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.transaksi.detail.DetailStrukRoute
import id.dagara.app.ui.transaksi.detail.detailStrukViewModel

@Composable
internal fun KasirDetailStrukRoute(
    user: SessionUser,
    container: AppContainer,
    transactionId: String,
    onBack: () -> Unit,
    onPayReceivable: (customerId: String, receivableId: String?) -> Unit,
    onReorder: (CashTransactionDetail) -> Unit,
    onLogout: () -> Unit,
) {
    val viewModel = detailStrukViewModel(container, user)
    KasirShell(userName = user.name, role = user.role, activeMenu = KasirMenu.LAPORAN, lockKey = "detail_struk", onLogout = onLogout) {
        DetailStrukRoute(
            sessionUser = user,
            transactionId = transactionId,
            viewModel = viewModel,
            managerApprovalRepository = container.managerApprovalRepository,
            customerRepository = container.customerRepository,
            onBack = onBack,
            onPayReceivableClick = onPayReceivable,
            onReorderClick = onReorder,
        )
    }
}
