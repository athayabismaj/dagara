package id.dagara.app.ui.piutang.components

import androidx.compose.runtime.Composable
import id.dagara.app.data.model.BatchReversalBlockerItem
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.ui.keuangan.shared.TagihanCancelPaymentDialog
import id.dagara.app.ui.keuangan.shared.TagihanPaymentDetailSheet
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
    cancelNote: String? = null,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onRequestCancel: (ReceivablePaymentHistory) -> Unit,
    onPrintReceipt: (ReceivablePaymentHistory) -> Unit,
) {
    TagihanPaymentDetailSheet(
        model = payment.toPaymentDetailModel(),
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
    payment: ReceivablePaymentHistory,
    isSubmitting: Boolean,
    errorMessage: String?,
    blockingItems: List<BatchReversalBlockerItem>,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    TagihanCancelPaymentDialog(
        paymentKey = payment.id,
        amount = payment.amount.toLong(),
        partyName = payment.customerName,
        preposition = "dari",
        debtLabel = "piutang",
        restoredBalance = payment.balanceBefore.toLong().coerceAtLeast(0L),
        isSubmitting = isSubmitting,
        errorMessage = errorMessage,
        blockingItems = blockingItems,
        colors = colors,
        testTagPrefix = "piutang",
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}
