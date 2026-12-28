package id.dagara.app.ui.kasir.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.ManagerApprovalContext
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.kasir.keranjang.PersetujuanPemilikViewModel
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.kasir.shell.KasirTujuan
import id.dagara.app.ui.kasir.shell.LocalKasirNavigator
import id.dagara.app.ui.transaksi.detail.DetailStrukRoute
import id.dagara.app.ui.transaksi.detail.DetailStrukViewModel
import id.dagara.app.ui.transaksi.detail.KasirDetailExtras
import id.dagara.app.ui.transaksi.detail.ReversalForm
import id.dagara.app.ui.transaksi.detail.detailStrukViewModel
import id.dagara.app.ui.transaksi.isWalkInCustomer

@Composable
internal fun KasirDetailStrukRoute(
    user: SessionUser,
    container: AppContainer,
    transactionId: String,
    onBack: () -> Unit,
    onPayReceivable: (customerId: String, receivableId: String?) -> Unit,
    /** `null`: tidak punya izin membuka piutang. */
    onOpenReceivable: ((customerId: String) -> Unit)?,
    onReorder: (CashTransactionDetail) -> Unit,
    onLogout: () -> Unit,
) {
    val viewModel = detailStrukViewModel(container, user)
    KasirShell(userName = user.name, role = user.role, activeMenu = KasirMenu.LAPORAN, onLogout = onLogout) {
        DetailStrukRoute(
            sessionUser = user,
            transactionId = transactionId,
            viewModel = viewModel,
            managerApprovalRepository = container.managerApprovalRepository,
            customerRepository = container.customerRepository,
            onBack = onBack,
            onPayReceivableClick = onPayReceivable,
            onReorderClick = onReorder,
            kasir = kasirDetailExtras(user, viewModel, container.managerApprovalRepository, onOpenReceivable),
        )
    }
}

internal fun kasirDetailExtras(
    user: SessionUser,
    viewModel: DetailStrukViewModel,
    approvals: ManagerApprovalRepository,
    onOpenReceivable: ((customerId: String) -> Unit)?,
) = KasirDetailExtras(
    correction = { KasirKoreksi(user.userId.orEmpty(), viewModel, onOpenReceivable) },
    sheets = { KasirKoreksiSheets(viewModel, approvals) },
)

@Composable
private fun KasirKoreksi(cashierId: String, viewModel: DetailStrukViewModel, onOpenReceivable: ((customerId: String) -> Unit)?) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reversal by viewModel.reversal.collectAsStateWithLifecycle()
    val navigator = LocalKasirNavigator.current
    val koreksi = koreksiOf(state, reversal, cashierId)
    val customerId = state.transaction?.customerId?.takeIf(String::isNotBlank)
    KoreksiSection(
        koreksi = koreksi,
        isBusy = state.isSyncing || reversal.isSending,
        actions = KoreksiActions(
            onOpen = { type ->
                viewModel.reversalActions.open(type)
                // Akibatnya dihitung dari nota yang terbaru.
                viewModel.reload()
            },
            onCheckAgain = {
                (koreksi as? Koreksi.Uncertain)?.let { viewModel.reversalActions.open(it.type) }
                viewModel.reversalActions.submit()
            },
            onSendNow = viewModel::sendNow,
            onOpenShift = { navigator?.invoke(KasirTujuan.KAS_SHIFT) },
            onOpenSync = { navigator?.invoke(KasirTujuan.SINKRON) },
            onOpenReceivable = if (onOpenReceivable == null || customerId == null) null else ({ onOpenReceivable(customerId) }),
            onReload = viewModel::reload,
        ),
    )
}

@Composable
private fun KasirKoreksiSheets(viewModel: DetailStrukViewModel, approvals: ManagerApprovalRepository) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reversal by viewModel.reversal.collectAsStateWithLifecycle()
    reversal.done?.let { done ->
        HasilKoreksiSheet(done, onDismiss = viewModel.reversalActions::dismissDone)
        return
    }
    val note = state.transaction ?: return
    val form = reversal.form ?: return
    KoreksiForm(note, form, viewModel, approvals)
}

@Composable
private fun KoreksiForm(note: CashTransactionDetail, form: ReversalForm, viewModel: DetailStrukViewModel, approvals: ManagerApprovalRepository) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reversal by viewModel.reversal.collectAsStateWithLifecycle()
    val owners: PersetujuanPemilikViewModel = viewModel(
        key = "koreksi-${form.type}-${note.id}",
        factory = PersetujuanPemilikViewModel.factory(ManagerApprovalContext(form.type.approvalAction, note.id), approvals),
    )
    val owner by owners.uiState.collectAsStateWithLifecycle()
    val isOffline = state.isServerActionsDisabled
    DisposableEffect(owners) { onDispose(owners::reset) }
    LaunchedEffect(isOffline) {
        if (isOffline) owners.clearPin() else if (owner.isUnreachable) owners.loadOwners()
    }
    val actions = viewModel.reversalActions
    KoreksiSheet(
        note = KoreksiNote(
            title = if (isWalkInCustomer(note.customerName)) "Pelanggan umum" else note.customerName.orEmpty().trim(),
            subtitle = "${note.receiptNumber()} · ${note.items.size} barang",
            total = note.total,
            effect = note.akibatOf(form.type, form.disposition),
        ),
        form = form,
        reversal = reversal,
        owner = owner,
        isOffline = isOffline,
        actions = KoreksiSheetActions(
            onReasonChanged = actions::setReason,
            onDispositionChanged = actions::setDisposition,
            onCashReady = actions::setCashReady,
            onSelectOwner = owners::selectOwner,
            onPinChanged = owners::onPinChanged,
            onRetryOwners = owners::loadOwners,
            onSubmit = { submitWithOwnerPin(viewModel, owners) },
            onDismiss = actions::close,
            onOpenNote = actions::openNote,
        ),
    )
}

/** Isian diperiksa dulu, lalu PIN, lalu dikirim. PIN yang salah mengembalikan isian apa adanya. */
internal fun submitWithOwnerPin(detail: DetailStrukViewModel, owners: PersetujuanPemilikViewModel) {
    val actions = detail.reversalActions
    actions.submit()
    if (!detail.reversal.value.isAwaitingApproval) return
    owners.submit { grant -> if (grant == null) actions.cancelApproval() else actions.onApprovalGranted(grant) }
}
