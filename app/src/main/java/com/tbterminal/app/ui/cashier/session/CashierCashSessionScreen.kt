package com.tbterminal.app.ui.cashier.session

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.tbterminal.app.data.remote.UserFacingErrorMapper
import com.tbterminal.app.ui.cash.CashMovementItem
import com.tbterminal.app.ui.cash.CashReconciliationUiState
import com.tbterminal.app.ui.cash.parseCashMovementDisplay
import com.tbterminal.app.ui.cashier.session.components.CashierBukaShiftView
import com.tbterminal.app.ui.cashier.session.components.KasHeroHeader
import com.tbterminal.app.ui.cashier.session.components.KasShiftActionPanel
import com.tbterminal.app.ui.cashier.session.components.KasShiftBreakdownCard
import com.tbterminal.app.ui.cashier.session.components.ShiftCashMovementsSection
import com.tbterminal.app.ui.cashier.session.components.ShiftClosureBottomSheetModal
import com.tbterminal.app.ui.cashier.session.components.ShiftPaymentBreakdownBottomSheet
import com.tbterminal.app.ui.cashier.session.components.ShiftTransactionHistoryLinkCard
import com.tbterminal.app.ui.checkout.components.PosMetrics
import com.tbterminal.app.ui.checkout.components.PosTypography
import com.tbterminal.app.ui.common.LocalStoreIdentity
import com.tbterminal.app.ui.common.LocalTerminalIdentity
import com.tbterminal.app.ui.common.displayStoreName
import com.tbterminal.app.ui.common.displayTerminalLabel
import com.tbterminal.app.ui.components.OfflineSessionAgeBanner
import com.tbterminal.app.ui.components.SkeletonList
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.dashboard.owner.OwnerLightStatusBarIcons
import com.tbterminal.app.ui.theme.OwnerCardBorder
import com.tbterminal.app.ui.theme.OwnerHeroGreen
import com.tbterminal.app.ui.theme.OwnerPageBg
import com.tbterminal.app.ui.theme.OwnerTabletLine
import com.tbterminal.app.ui.theme.OwnerTextMuted
import com.tbterminal.app.ui.theme.OwnerTextPrimary
import com.tbterminal.app.ui.theme.SurfaceWhite

/**
 * Halaman Kas & Shift kasir berstandar SaaS modern yang adaptif untuk ponsel dan tablet.
 */
@Composable
fun CashierCashSessionScreen(
    modifier: Modifier = Modifier,
    cashierName: String = "Kasir",
    uiState: CashReconciliationUiState,
    onOpeningCashChanged: (String) -> Unit,
    onOpenSession: () -> Unit,
    onClosingCashChanged: (String) -> Unit,
    onClosingNotesChanged: (String) -> Unit,
    onCloseSession: () -> Unit,
    onShowExpenseDialog: () -> Unit,
    onTransactionHistoryClick: () -> Unit,
    onClearMessage: () -> Unit = {},
    onPrintShiftSummary: () -> Unit = {},
    onRetry: (() -> Unit)? = null,
    extraMessage: String? = null,
    extraIsError: Boolean = false,
    onDismissExtraMessage: () -> Unit = {},
) {
    val isClosingError = uiState.hasActiveSession && !uiState.isExpenseDialogOpen && uiState.errorMessage != null
    val closingErrorText = if (isClosingError) uiState.errorMessage else null

    var isPrivacyHidden by rememberSaveable { mutableStateOf(false) }
    var showCloseShiftModal by rememberSaveable { mutableStateOf(false) }
    var showPaymentBreakdownSheet by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(uiState.hasActiveSession, uiState.closeSessionSuccessEventId) {
        if (!uiState.hasActiveSession || uiState.closeSessionSuccessEventId > 0L) {
            showCloseShiftModal = false
            showPaymentBreakdownSheet = false
        }
    }

    val salesTransactions = remember(uiState.transactions) {
        uiState.transactions.filterNot {
            it.type.equals("EXPENSE", ignoreCase = true) || it.type.equals("CASH_IN", ignoreCase = true)
        }
    }
    val cashMovements = remember(uiState.cashMovements, uiState.transactions) {
        if (uiState.cashMovements.isNotEmpty()) {
            uiState.cashMovements
        } else {
            uiState.transactions
                .filter {
                    it.type.equals("EXPENSE", ignoreCase = true) || it.type.equals("CASH_IN", ignoreCase = true)
                }
                .map { tx ->
                    val parsed = parseCashMovementDisplay(
                        rawDescription = tx.receiptId,
                        rawCategory = if (tx.type.equals("CASH_IN", ignoreCase = true)) "CASH_IN" else null,
                    )
                    CashMovementItem(
                        id = tx.id,
                        title = parsed.title,
                        categoryLabel = parsed.categoryLabel,
                        isCashIn = parsed.isCashIn,
                        amount = tx.total,
                        createdAt = tx.createdAt,
                    )
                }
        }
    }
    val omzet = remember(salesTransactions, uiState.cashSales) {
        if (salesTransactions.isNotEmpty()) {
            salesTransactions.sumOf { it.total }
        } else {
            uiState.cashSales
        }
    }
    val totalTransactions = remember(uiState.total, uiState.transactions, salesTransactions) {
        if (uiState.total > 0 && uiState.transactions.size == salesTransactions.size) {
            uiState.total
        } else {
            salesTransactions.size.toLong()
        }
    }
    val expectedCash = uiState.systemCash
    val displayCashierName = remember(cashierName) {
        cashierName.trim().ifBlank { "Kasir" }
    }

    OwnerLightStatusBarIcons()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(OwnerHeroGreen)
    ) {
        val isTablet = maxWidth >= 768.dp
        val isInitialLoading = uiState.isLoading && !uiState.isSubmitting

        Column(modifier = Modifier.fillMaxSize()) {
            KasHeroHeader(
                hasActiveSession = uiState.hasActiveSession,
                openedAt = uiState.activeSession?.openedAt,
                isOfflineLocal = uiState.isUsingLocalActiveSession,
                sessionNumber = uiState.activeSession?.sessionNumber,
                omzet = omzet,
                transactionCount = totalTransactions,
                expectedCash = expectedCash,
                isPrivacyHidden = isPrivacyHidden,
                onTogglePrivacy = { isPrivacyHidden = !isPrivacyHidden },
                showDetailAction = !isTablet,
                onClickDetail = { showPaymentBreakdownSheet = true },
                isTablet = isTablet,
                isLoading = isInitialLoading,
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(
                        topStart = PosMetrics.SheetRadius,
                        topEnd = if (isTablet) 0.dp else PosMetrics.SheetRadius
                    ),
                    color = OwnerPageBg,
                    shadowElevation = 0.dp,
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (isInitialLoading) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            SkeletonList(
                                modifier = Modifier
                                    .widthIn(max = 600.dp)
                                    .fillMaxWidth()
                                    .height(260.dp),
                                itemCount = 3
                            )
                        }
                    } else if (!uiState.hasActiveSession) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp)
                                .padding(bottom = 24.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 520.dp)
                                    .fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                uiState.offlineSessionAgeAlert?.let { alert ->
                                    OfflineSessionAgeBanner(
                                        alert = alert,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                if (uiState.canOpenCashSession) {
                                    val storeName = LocalStoreIdentity.current.displayStoreName()
                                    val terminalName = LocalTerminalIdentity.current.displayTerminalLabel(storeName)
                                    CashierBukaShiftView(
                                        cashierName = displayCashierName,
                                        terminalName = terminalName,
                                        openingCashInput = uiState.openingCashInput,
                                        onOpeningCashChanged = onOpeningCashChanged,
                                        onOpenSession = onOpenSession,
                                        isSubmitting = uiState.isSubmitting,
                                        errorMessage = uiState.errorMessage,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(PosMetrics.CardRadius),
                                        color = SurfaceWhite,
                                        border = BorderStroke(1.dp, OwnerCardBorder),
                                        shadowElevation = 0.dp
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(24.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "Belum ada sesi kas aktif",
                                                style = PosTypography.section(OwnerTextPrimary)
                                            )
                                            Text(
                                                text = "Hanya kasir yang dapat membuka sesi kas.",
                                                style = PosTypography.supporting(OwnerTextMuted)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (isTablet) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                uiState.offlineSessionAgeAlert?.let { alert ->
                                    OfflineSessionAgeBanner(
                                        alert = alert,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                KasShiftActionPanel(
                                    onKasMasukKeluarClick = onShowExpenseDialog,
                                    onPrintShiftSlipClick = onPrintShiftSummary,
                                    onTutupShiftClick = { showCloseShiftModal = true }
                                )

                                KasShiftBreakdownCard(uiState = uiState)
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(1.dp)
                                    .background(OwnerTabletLine)
                            )

                            Column(
                                modifier = Modifier
                                    .weight(1.05f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ShiftCashMovementsSection(
                                    movements = cashMovements,
                                    initialVisibleCount = 8,
                                )
                                ShiftTransactionHistoryLinkCard(
                                    transactionCount = totalTransactions,
                                    onClick = onTransactionHistoryClick,
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp)
                                .padding(bottom = 24.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 600.dp)
                                    .fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                uiState.offlineSessionAgeAlert?.let { alert ->
                                    OfflineSessionAgeBanner(
                                        alert = alert,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                KasShiftActionPanel(
                                    onKasMasukKeluarClick = onShowExpenseDialog,
                                    onPrintShiftSlipClick = onPrintShiftSummary,
                                    onTutupShiftClick = { showCloseShiftModal = true }
                                )

                                ShiftCashMovementsSection(
                                    movements = cashMovements,
                                    initialVisibleCount = 5,
                                )
                                ShiftTransactionHistoryLinkCard(
                                    transactionCount = totalTransactions,
                                    onClick = onTransactionHistoryClick,
                                )
                            }
                        }
                    }
                }
            }
        }

        val activeFeedbackError = extraMessage?.takeIf { extraIsError } ?: uiState.errorMessage
        val activeFeedbackSuccess = extraMessage?.takeIf { !extraIsError } ?: uiState.message
        val isRetryableCashError = activeFeedbackError != null &&
            UserFacingErrorMapper.isNetworkOrServerMessage(activeFeedbackError) &&
            onRetry != null
        TopFloatingCapsule(
            message = activeFeedbackSuccess,
            error = activeFeedbackError,
            actionLabel = if (isRetryableCashError) "Coba lagi" else null,
            onAction = if (isRetryableCashError) onRetry else null,
            onDismiss = {
                onClearMessage()
                onDismissExtraMessage()
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .zIndex(99f)
        )

        if (showPaymentBreakdownSheet && uiState.hasActiveSession) {
            ShiftPaymentBreakdownBottomSheet(
                uiState = uiState,
                onDismiss = { showPaymentBreakdownSheet = false }
            )
        }

        if (showCloseShiftModal && uiState.hasActiveSession) {
            ShiftClosureBottomSheetModal(
                onDismiss = { showCloseShiftModal = false },
                uiState = uiState,
                cashAmount = uiState.closingCashInput,
                notes = uiState.closingNotesInput,
                onCashChange = onClosingCashChanged,
                onNotesChange = onClosingNotesChanged,
                onSubmit = onCloseSession,
                isSubmitting = uiState.isSubmitting,
                isError = isClosingError,
                supportingText = closingErrorText
            )
        }
    }
}
