package com.tbterminal.app.ui.cashier.session

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbterminal.app.data.local.cashexpense.LocalCashExpenseService
import com.tbterminal.app.data.local.cashsession.LocalCashSessionService
import com.tbterminal.app.data.local.database.CashSessionLocalDataSource
import com.tbterminal.app.data.local.receipt.TerminalReceiptSequenceManager
import com.tbterminal.app.data.printer.CashSessionSummaryFormatter
import com.tbterminal.app.data.printer.PrinterResult
import com.tbterminal.app.data.printer.ThermalPrinterManager
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.sync.OfflineStatusRepository
import com.tbterminal.app.data.sync.OfflineSyncScheduler
import com.tbterminal.app.ui.cash.CashReconciliationViewModel
import com.tbterminal.app.ui.cashier.session.components.SuccessModalOverlay
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.dashboard.cashier.CashierDashboardShell
import com.tbterminal.app.ui.dashboard.cashier.CashierDestination
import kotlinx.coroutines.launch

@Composable
fun CashierCashSessionRoute(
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
    onLogout: () -> Unit,
    viewModel: CashReconciliationViewModel = viewModel(
        factory = CashReconciliationViewModel.factory(
            repository = cashReconciliationRepository,
            cashSessionLocalDataSource = cashSessionLocalDataSource,
            localCashSessionService = localCashSessionService,
            localCashExpenseService = localCashExpenseService,
            offlineStatusRepository = offlineStatusRepository,
            cashierUserId = cashierUserId,
            cashierNameFallback = cashierNameFallback,
            actorRole = role,
            offlineSyncScheduler = offlineSyncScheduler,
            terminalReceiptSequenceManager = terminalReceiptSequenceManager,
        )
    )
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentRefreshOnResume by rememberUpdatedState(viewModel::refreshOnResume)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentRefreshOnResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var showSuccessModal by rememberSaveable { mutableStateOf(false) }
    var lastHandledCloseSuccessEventId by rememberSaveable { mutableLongStateOf(0L) }
    var isPrinting by remember { mutableStateOf(false) }
    var feedbackNotice by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    LaunchedEffect(uiState.hasActiveSession) {
        if (uiState.hasActiveSession) {
            showSuccessModal = false
        }
    }

    LaunchedEffect(uiState.closeSessionSuccessEventId) {
        val eventId = uiState.closeSessionSuccessEventId
        if (eventId > 0L && eventId != lastHandledCloseSuccessEventId) {
            lastHandledCloseSuccessEventId = eventId
            showSuccessModal = true
            viewModel.clearMessage()
        }
    }

    CashierDashboardShell(
        userName = name,
        role = role,
        activeDestination = CashierDestination.CashSession,
        onDashboardClick = onDashboardClick,
        onPosClick = onPosClick,
        onCashSessionClick = {},
        onTransactionHistoryClick = onTransactionHistoryClick,
        onStockCheckClick = onStockCheckClick,
        onProfileClick = onProfileClick,
        onSettingsClick = onSettingsClick,
        onLogout = onLogout,
        showHeader = false
    ) { contentModifier ->
        CashierCashSessionScreen(
            modifier = contentModifier,
            cashierName = name,
            uiState = uiState,
            onOpeningCashChanged = viewModel::onOpeningCashChanged,
            onOpenSession = viewModel::openSession,
            onClosingCashChanged = viewModel::onClosingCashChanged,
            onClosingNotesChanged = viewModel::onClosingNotesChanged,
            onCloseSession = viewModel::closeSession,
            onShowExpenseDialog = viewModel::showExpenseDialog,
            onTransactionHistoryClick = onTransactionHistoryClick,
            onClearMessage = viewModel::clearMessage,
            onRetry = viewModel::refresh,
            extraMessage = feedbackNotice?.first,
            extraIsError = feedbackNotice?.second == true,
            onDismissExtraMessage = { feedbackNotice = null },
            onPrintShiftSummary = {
                val targetSession = uiState.activeSession ?: uiState.lastClosedSession
                if (targetSession != null && thermalPrinterManager != null) {
                    scope.launch {
                        isPrinting = true
                        try {
                            val paperSize = thermalPrinterManager.getPaperSize()
                            val bytes = CashSessionSummaryFormatter.buildShiftSettlementBytes(
                                session = targetSession,
                                paperSize = paperSize
                            )
                            when (val result = thermalPrinterManager.printCustomBytes(context, bytes)) {
                                is PrinterResult.Success -> {
                                    feedbackNotice = "Slip rekap shift berhasil dicetak." to false
                                }
                                is PrinterResult.Error -> {
                                    feedbackNotice = "Gagal mencetak: ${result.message}" to true
                                }
                            }
                        } catch (e: Exception) {
                            feedbackNotice = "Gagal mencetak: ${e.message ?: "Kesalahan printer"}" to true
                        } finally {
                            isPrinting = false
                        }
                    }
                } else if (thermalPrinterManager == null) {
                    feedbackNotice = "Printer belum dikonfigurasi." to true
                } else {
                    feedbackNotice = "Tidak ada shift aktif untuk dicetak." to true
                }
            }
        )
    }

    if (showSuccessModal) {
        val targetSession = uiState.lastClosedSession ?: uiState.activeSession
        Box(modifier = Modifier.fillMaxSize()) {
            SuccessModalOverlay(
                session = targetSession,
                isPrinting = isPrinting,
                onDismiss = {
                    showSuccessModal = false
                },
                onPrint = {
                    if (targetSession != null && thermalPrinterManager != null) {
                        scope.launch {
                            isPrinting = true
                            try {
                                val paperSize = thermalPrinterManager.getPaperSize()
                                val bytes = CashSessionSummaryFormatter.buildShiftSettlementBytes(
                                    session = targetSession,
                                    paperSize = paperSize
                                )
                                when (val result = thermalPrinterManager.printCustomBytes(context, bytes)) {
                                    is PrinterResult.Success -> {
                                        feedbackNotice = "Slip rekap shift berhasil dicetak." to false
                                    }
                                    is PrinterResult.Error -> {
                                        feedbackNotice = "Gagal mencetak: ${result.message}" to true
                                    }
                                }
                            } catch (e: Exception) {
                                feedbackNotice = "Gagal mencetak: ${e.message ?: "Kesalahan printer"}" to true
                            } finally {
                                isPrinting = false
                            }
                        }
                    } else if (thermalPrinterManager == null) {
                        feedbackNotice = "Printer belum dikonfigurasi." to true
                    }
                },
                onShareWhatsApp = {
                    if (targetSession != null) {
                        val messageText = CashSessionSummaryFormatter.buildShiftSettlementWhatsAppText(targetSession)
                        val whatsappIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, messageText)
                            setPackage("com.whatsapp")
                        }
                        try {
                            context.startActivity(whatsappIntent)
                        } catch (_: Throwable) {
                            val chooser = Intent.createChooser(
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, messageText)
                                },
                                "Bagikan Slip Tutup Shift"
                            )
                            context.startActivity(chooser)
                        }
                    }
                }
            )

            TopFloatingCapsule(
                message = feedbackNotice?.takeIf { !it.second }?.first,
                error = feedbackNotice?.takeIf { it.second }?.first,
                onDismiss = { feedbackNotice = null },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .zIndex(99f),
            )
        }
    }

    if (uiState.isPettyCashDialogOpen || uiState.isExpenseDialogOpen) {
        com.tbterminal.app.ui.cash.components.PettyCashDialog(
            selectedType = uiState.pettyCashType,
            amountInput = uiState.pettyCashAmountInput.ifBlank { uiState.expenseAmountInput },
            categoryInput = uiState.pettyCashCategoryInput,
            descriptionInput = uiState.pettyCashDescriptionInput.ifBlank { uiState.expenseDescriptionInput },
            isSubmitting = uiState.isSubmitting,
            errorMessage = uiState.errorMessage,
            onTypeChanged = viewModel::onPettyCashTypeChanged,
            onAmountChanged = viewModel::onPettyCashAmountChanged,
            onCategoryChanged = viewModel::onPettyCashCategoryChanged,
            onDescriptionChanged = viewModel::onPettyCashDescriptionChanged,
            onDismiss = viewModel::hidePettyCashDialog,
            onConfirm = viewModel::addPettyCash
        )
    }
}
