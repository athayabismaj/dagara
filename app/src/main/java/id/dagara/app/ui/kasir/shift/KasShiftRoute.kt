package id.dagara.app.ui.kasir.shift

import id.dagara.app.ui.components.notifications.NotifOnce
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.cash.ShiftCloser
import id.dagara.app.data.cash.ShiftOpener
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.di.activeShiftFinder
import id.dagara.app.data.local.receipt.TerminalSyncResult
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.differenceText
import id.dagara.app.data.model.expectedCash
import id.dagara.app.data.printer.ShiftSlipFormatter
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.navigation.observeUncertainInstallmentCount
import id.dagara.app.navigation.observeUncertainOrderCount
import id.dagara.app.ui.checkout.components.LocalUncertainOrders
import id.dagara.app.ui.checkout.submit.CheckoutConnection
import id.dagara.app.ui.common.DocumentWhatsAppSheet
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.common.viewModelFactory
import id.dagara.app.ui.kasir.shared.isTabletWidth
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.kasir.shell.KasirTujuan
import id.dagara.app.ui.kasir.shell.LocalKasirNavigator
import id.dagara.app.ui.kasir.shift.components.PersetujuanBukaShiftDialog
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal fun KasShiftRoute(user: SessionUser, container: AppContainer, onBack: () -> Unit, onLogout: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val storeName = LocalStoreIdentity.current.displayStoreName()
    val viewModel: KasShiftViewModel = viewModel(
        factory = viewModelFactory {
            val printer = container.thermalPrinterManager
            KasShiftViewModel(
                sources = container.kasShiftSources(user),
                signals = container.kasShiftSignals(user),
                canOpenShift = user.role.equals("KASIR", ignoreCase = true),
                areAmountsHidden = container.areShiftAmountsHidden,
                zone = container::businessZone,
                clockMillis = System::currentTimeMillis,
                onCashMoved = container.cashDrawer::open,
                onQueued = {
                    runSuspendCatching {
                        container.offlineSyncScheduler.scheduleSyncNowIfConnected()
                        container.offlineSyncScheduler.scheduleIfEnabled()
                    }
                },
                printSlip = { session ->
                    val bytes = ShiftSlipFormatter.slipBytes(session, container.localAppSettingsDataSource.getCachedStoreConfig().displayStoreName(), printer.getPaperSize(), container.businessZone())
                    printer.printCustomBytes(context, bytes)
                },
            )
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    NotifOnce(state.notice, { viewModel.onAction(KasShiftAction.DismissNotice) }) { it }
    val isPastClosing = rememberPastClosing(container.shopHours, state.running?.session?.openedAt)
    val navigator = LocalKasirNavigator.current
    val uncertainOrders = LocalUncertainOrders.current
    var isWhatsAppOpen by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }

    fun checkFirst(item: UnfinishedItem?) {
        viewModel.onAction(KasShiftAction.DismissSheet)
        when (item?.kind) {
            // Kartu "belum pasti" ada di halaman ini.
            UnfinishedItem.Kind.CASH_ENTRY, null -> Unit
            UnfinishedItem.Kind.SALE -> uncertainOrders.onCheck()
            UnfinishedItem.Kind.INSTALLMENT -> navigator?.invoke(KasirTujuan.PIUTANG)
            UnfinishedItem.Kind.NOT_SENT, UnfinishedItem.Kind.IN_REVIEW -> navigator?.invoke(KasirTujuan.SINKRON)
        }
    }

    KasirShell(userName = user.name, role = user.role, activeMenu = KasirMenu.KAS_SHIFT, onLogout = onLogout, canLeave = { !state.isBusy }) {
        KasShiftScreen(
            state = state.copy(isPastClosing = isPastClosing),
            onAction = { action ->
                when (action) {
                    KasShiftAction.Back -> onBack()
                    KasShiftAction.ShowHistory -> navigator?.invoke(KasirTujuan.RIWAYAT_SHIFT)
                    KasShiftAction.CheckFirst -> checkFirst((state.sheet as? KasShiftSheet.Unfinished)?.items?.firstOrNull())
                    KasShiftAction.SendWhatsApp -> isWhatsAppOpen = true
                    KasShiftAction.SetUpPrinter -> {
                        viewModel.onAction(KasShiftAction.DismissQuestion)
                        navigator?.invoke(KasirTujuan.PRINTER)
                    }
                    else -> viewModel.onAction(action)
                }
            },
        )
    }
    (state.sheet as? KasShiftSheet.OwnerApproval)?.let { sheet ->
        PersetujuanBukaShiftDialog(
            outletId = sheet.outletId,
            shift = state,
            repository = container.managerApprovalRepository,
            onApproved = { viewModel.onAction(KasShiftAction.OwnerApproved(it)) },
            onDismiss = { viewModel.onAction(KasShiftAction.DismissSheet) },
        )
    }
    val result = (state.sheet as? KasShiftSheet.Result)?.session
    if (isWhatsAppOpen && result != null) {
        val text = remember(result, storeName, state.zone) { ShiftSlipFormatter.whatsAppText(result, storeName, state.zone) }
        DocumentWhatsAppSheet(
            title = "Kirim slip WhatsApp",
            documentNumber = result.sessionNumber?.takeIf(String::isNotBlank) ?: "Shift belum terkirim",
            documentSubtitle = result.differenceSubtitle(),
            headerIcon = KeuanganIcons.Receipt,
            messageText = text,
            initialPhone = null,
            sourceHelperText = "Isi nomor pemilik atau pilih dari kontak.",
            isTablet = isTabletWidth(),
            onDismiss = { isWhatsAppOpen = false },
        )
    }
}

private fun CashSession.differenceSubtitle(): String {
    val counted = closingCash
    val expected = expectedCash
    return if (counted == null || expected == null) ShiftSlipFormatter.MATCHING else differenceText(counted - expected)
}

private fun AppContainer.kasShiftSignals(user: SessionUser) = KasShiftSignals(
    offlineStatus = offlineStatusRepository.status,
    queuedCount = localDatabase.syncQueueDao().observePendingCount(),
    uncertainSaleCount = localDatabase.pendingSubmissionDao().observeUncertainOrderCount(user.userId),
    uncertainInstallmentCount = localDatabase.pendingSubmissionDao().observeUncertainInstallmentCount(user.userId),
)

private fun AppContainer.shiftHoursGate() = ShiftOpener.HoursGate(
    hours = shopHours,
    openings = onlineShiftOpenings,
    sendQueue = { withTimeoutOrNull(SEND_QUEUE_TIMEOUT) { syncManager.runOnce() } },
)

/** Kasir sedang menunggu shiftnya terbuka. */
private val SEND_QUEUE_TIMEOUT = 10.seconds

private fun AppContainer.kasShiftSources(user: SessionUser): KasShiftSources {
    val terminalCode: suspend () -> String? = { terminalReceiptSequenceManager.getCachedTerminalConfig()?.terminalCode }
    val finder = activeShiftFinder(user)
    return KasShiftSources(
        cashierId = user.userId ?: user.name,
        cashierName = user.name,
        finder = finder,
        opener = ShiftOpener(finder, localCashSessionService, shiftSender::sendOpening, terminalProblem = {
            when (val synced = runSuspendCatching { terminalReceiptSequenceManager.syncFromServer() }.getOrNull()) {
                is TerminalSyncResult.Unregistered -> synced.message
                is TerminalSyncResult.Inactive -> synced.message
                else -> null
            }
        }, hoursGate = shiftHoursGate(), shopZone = ::businessZone),
        closer = ShiftCloser(cashReconciliationRepository, cashSessionLocalDataSource, localCashSessionService, shiftSender::sendClosing, shiftMatcher),
        matcher = shiftMatcher,
        recorder = cashEntryRecorder,
        activities = shiftActivities,
        lastShift = lastShift,
        shifts = localCashSessionService,
        sessions = cashSessionLocalDataSource,
        connection = CheckoutConnection(offlineStatusRepository),
        terminalCode = terminalCode,
        hours = shopHours,
    )
}
