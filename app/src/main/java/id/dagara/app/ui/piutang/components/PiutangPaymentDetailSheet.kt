package id.dagara.app.ui.piutang.components

import androidx.compose.runtime.Composable
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.ui.keuangan.shared.TagihanCancelPaymentDialog
import id.dagara.app.ui.keuangan.shared.TagihanPaymentDetailSheet
import id.dagara.app.ui.piutang.batal.CashSource
import id.dagara.app.ui.piutang.batal.InstallmentCancelState
import id.dagara.app.ui.piutang.batal.OUTSIDE_DRAWER_LABEL
import id.dagara.app.ui.keuangan.shared.PembatalanBelumPasti
import id.dagara.app.ui.piutang.batal.sourceText
import id.dagara.app.ui.piutang.batal.UangDiambilDariSection
import id.dagara.app.ui.piutang.paymentIsPaidFull
import id.dagara.app.ui.piutang.toPaymentDetailModel
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.LocalDate

@Composable
internal fun PiutangPaymentDetailSheet(
    payment: ReceivablePaymentHistory,
    today: LocalDate,
    isTablet: Boolean,
    canCancel: Boolean,
    isReturnedOutsideDrawer: Boolean = false,
    cancelNote: String? = null,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onRequestCancel: (ReceivablePaymentHistory) -> Unit,
    onPrintReceipt: (ReceivablePaymentHistory) -> Unit,
) {
    TagihanPaymentDetailSheet(
        model = payment.toPaymentDetailModel().copy(returnedFrom = OUTSIDE_DRAWER_LABEL.takeIf { isReturnedOutsideDrawer }),
        isPaidFull = paymentIsPaidFull(payment),
        today = today,
        isTablet = isTablet,
        canCancel = canCancel,
        cancelNote = cancelNote,
        colors = colors,
        testTagPrefix = "piutang",
        onDismiss = onDismiss,
        onRequestCancel = { onRequestCancel(payment) },
        onPrintReceipt = { onPrintReceipt(payment) },
    )
}

@Composable
internal fun PiutangCancelPaymentDialog(
    state: InstallmentCancelState,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    onChooseSource: (CashSource) -> Unit,
    onReloadSources: () -> Unit,
    onCheckAgain: () -> Unit,
) {
    val payment = state.target
    val uncertain = state.uncertain
    TagihanCancelPaymentDialog(
        paymentKey = payment.id,
        amount = payment.amount.toLong(),
        partyName = payment.customerName,
        preposition = "dari",
        debtLabel = "piutang",
        restoredBalance = payment.balanceBefore.toLong().coerceAtLeast(0L),
        isSubmitting = state.isSubmitting,
        errorMessage = state.error,
        blockingItems = state.blockers,
        colors = colors,
        testTagPrefix = "piutang",
        onDismiss = onDismiss,
        onConfirm = { reason -> if (uncertain != null) onCheckAgain() else onConfirm(reason) },
        isReady = state.isReady,
        extraContent = when {
            uncertain != null -> ({ PembatalanBelumPasti(colors, "piutang", uncertain.sourceText) })
            state.cash != null -> ({ UangDiambilDariSection(state.cash, !state.isSubmitting, colors, onChooseSource, onReloadSources) })
            else -> null
        },
        lockedReason = uncertain?.cancellation?.reason,
    )
}
