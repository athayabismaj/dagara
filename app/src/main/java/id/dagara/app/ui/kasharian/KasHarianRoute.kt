package id.dagara.app.ui.kasharian

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.DagaraApplication
import id.dagara.app.data.printer.CashSessionSummaryFormatter
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.statussinkron.OnSyncSucceeded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun KasHarianRoute(
    cashReconciliationRepository: CashReconciliationRepository,
    userRepository: UserRepository?,
    initialTab: KasHarianTab?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val appContainer = (context.applicationContext as? DagaraApplication)?.appContainer
    val printerManager = appContainer?.thermalPrinterManager
    val storeName = LocalStoreIdentity.current.displayStoreName()
    val scope = rememberCoroutineScope()

    val viewModel: KasHarianViewModel = viewModel(
        key = "kas-harian",
        factory = KasHarianViewModel.factory(
            cashReconciliationRepository = cashReconciliationRepository,
            userRepository = userRepository,
            initialTab = initialTab,
        ),
    )
    val state by viewModel.uiState.collectAsState()

    // Bila dibuka lewat route dengan ?tab= eksplisit (mis. kartu Kas di laci -> Shift, redirect CashExpenses -> Pengeluaran)
    LaunchedEffect(initialTab) {
        if (initialTab != null) {
            viewModel.selectTab(initialTab)
        }
    }

    OnSyncSucceeded { viewModel.refresh() }

    KasHarianScreen(
        state = state,
        onBack = onBack,
        onSelectTab = viewModel::selectTab,
        onOpenSearch = viewModel::openSearch,
        onCloseSearch = viewModel::closeSearch,
        onQueryChange = viewModel::updateQuery,
        onApplyShiftFilter = viewModel::applyShiftFilter,
        onApplyExpenseFilter = viewModel::applyExpenseFilter,
        onRemoveShiftChip = viewModel::removeShiftFilterChip,
        onRemoveExpenseChip = viewModel::removeExpenseFilterChip,
        onResetActiveFilter = {
            if (state.activeTab == KasHarianTab.SHIFT) viewModel.resetShiftFilter()
            else viewModel.resetExpenseFilter()
        },
        onShowAllDates = viewModel::showAllDatesForActiveTab,
        onShiftClick = viewModel::openShiftDetail,
        onExpenseClick = viewModel::openExpenseDetail,
        onOpenShiftById = viewModel::openShiftDetailById,
        onOpenExpensesForShift = viewModel::openExpensesForShift,
        onCloseDetailSheets = viewModel::closeDetailSheets,
        onRequestForceClose = viewModel::openForceCloseDialog,
        onDismissForceClose = viewModel::dismissForceCloseDialog,
        onConfirmForceClose = viewModel::confirmForceClose,
        onPrintShiftReport = { session ->
            if (printerManager == null) {
                viewModel.showFeedback("Layanan printer belum siap.")
                return@KasHarianScreen
            }
            scope.launch {
                viewModel.setPrintingShift(true)
                val paperSize = withContext(Dispatchers.IO) { printerManager.getPaperSize() }
                val bytes = CashSessionSummaryFormatter.buildShiftSettlementBytes(
                    session = session,
                    storeName = storeName,
                    paperSize = paperSize,
                )
                val result = printerManager.printCustomBytes(context, bytes)
                viewModel.setPrintingShift(false)
                when (result) {
                    is PrinterResult.Success -> viewModel.showFeedback("Laporan shift dicetak.")
                    is PrinterResult.Error -> viewModel.showFeedback(result.message)
                }
            }
        },
        onDismissFeedback = viewModel::dismissFeedback,
        onRefresh = viewModel::refresh,
    )
}
