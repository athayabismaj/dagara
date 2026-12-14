package id.dagara.app.ui.cashier.session

import androidx.compose.runtime.Composable
import id.dagara.app.data.local.cashexpense.LocalCashExpenseService
import id.dagara.app.data.local.cashsession.LocalCashSessionService
import id.dagara.app.data.local.database.CashSessionLocalDataSource
import id.dagara.app.data.local.receipt.TerminalReceiptSequenceManager
import id.dagara.app.data.printer.ThermalPrinterManager
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.data.sync.OfflineSyncScheduler

@Composable
fun CashierCloseShiftScreen(
    name: String,
    role: String,
    cashReconciliationRepository: CashReconciliationRepository,
    cashSessionLocalDataSource: CashSessionLocalDataSource? = null,
    localCashSessionService: LocalCashSessionService? = null,
    localCashExpenseService: LocalCashExpenseService? = null,
    offlineStatusRepository: OfflineStatusRepository? = null,
    offlineSyncScheduler: OfflineSyncScheduler? = null,
    terminalReceiptSequenceManager: TerminalReceiptSequenceManager? = null,
    thermalPrinterManager: ThermalPrinterManager? = null,
    cashierUserId: String? = null,
    cashierNameFallback: String? = null,
    onDashboardClick: () -> Unit,
    onPosClick: () -> Unit,
    onTransactionHistoryClick: () -> Unit = {},
    onStockCheckClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onLogout: () -> Unit
) {
    CashierCashSessionRoute(
        name = name,
        role = role,
        cashReconciliationRepository = cashReconciliationRepository,
        cashSessionLocalDataSource = cashSessionLocalDataSource,
        localCashSessionService = localCashSessionService,
        localCashExpenseService = localCashExpenseService,
        offlineStatusRepository = offlineStatusRepository,
        offlineSyncScheduler = offlineSyncScheduler,
        terminalReceiptSequenceManager = terminalReceiptSequenceManager,
        thermalPrinterManager = thermalPrinterManager,
        cashierUserId = cashierUserId,
        cashierNameFallback = cashierNameFallback,
        onDashboardClick = onDashboardClick,
        onPosClick = onPosClick,
        onTransactionHistoryClick = onTransactionHistoryClick,
        onStockCheckClick = onStockCheckClick,
        onProfileClick = onProfileClick,
        onSettingsClick = onSettingsClick,
        onLogout = onLogout
    )
}
