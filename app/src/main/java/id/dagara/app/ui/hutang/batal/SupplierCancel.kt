package id.dagara.app.ui.hutang.batal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import id.dagara.app.data.model.BatchReversalBlockerItem
import id.dagara.app.data.model.PaymentPartOfBatchInfo
import id.dagara.app.data.model.SupplierPaymentEntry
import id.dagara.app.data.payments.CancelInstallmentResult
import id.dagara.app.data.payments.InstallmentCancelSubmitter
import id.dagara.app.data.payments.InstallmentCancellation
import id.dagara.app.data.payments.UncertainInstallmentCancellation
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.V1PurchasingRepository
import id.dagara.app.ui.keuangan.shared.ALREADY_CANCELLED
import id.dagara.app.ui.keuangan.shared.CancelledPayment
import id.dagara.app.ui.keuangan.shared.PembatalanBelumPasti
import id.dagara.app.ui.keuangan.shared.TagihanCancelPaymentDialog
import id.dagara.app.ui.keuangan.shared.cancelledPayment
import id.dagara.app.ui.keuangan.shared.formatBlockingItemsMessage
import id.dagara.app.ui.theme.DagaraColorTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Dialog "Batalkan pembayaran?" untuk satu pembayaran hutang supplier. */
@Immutable
data class SupplierCancelState(
    val target: SupplierPaymentEntry,
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val blockers: List<BatchReversalBlockerItem> = emptyList(),
    /** Terisi selama jawaban kiriman sebelumnya belum pasti. Isinya tidak bisa diubah. */
    val uncertain: UncertainInstallmentCancellation? = null,
)

/** Dipakai halaman Hutang supplier dan Detail hutang. */
internal class SupplierCancelController(
    private val scope: CoroutineScope,
    private val submitter: InstallmentCancelSubmitter<SupplierPaymentEntry>,
    private val onChange: (SupplierCancelState?) -> Unit,
    /** Pembayaran itu sudah batal; daftar perlu dimuat ulang. */
    private val onCancelled: (CancelledPayment) -> Unit,
    private val onOpenBatch: (PaymentPartOfBatchInfo) -> Unit,
) {
    private var state: SupplierCancelState? = null

    /** [payment] yang sudah batal hanya dibuka bila masih ada kiriman yang belum pasti untuknya. */
    fun open(payment: SupplierPaymentEntry) {
        if (!payment.isReversed) show(SupplierCancelState(payment))
        scope.launch {
            val uncertain = submitter.uncertain(payment.id)
            when {
                uncertain != null -> if (payment.isReversed || state?.target?.id == payment.id) show(SupplierCancelState(payment, uncertain = uncertain))
                payment.isReversed -> onCancelled(ALREADY_CANCELLED)
            }
        }
    }

    fun close() = show(null)

    fun confirm(reasonRaw: String) {
        val current = state?.takeIf { !it.isSubmitting && it.uncertain == null } ?: return
        val reason = reasonRaw.trim()
        if (reason.length < MIN_REASON) return update { it.copy(error = "Alasan pembatalan minimal $MIN_REASON karakter.", blockers = emptyList()) }
        val cancellation = InstallmentCancellation(current.target.id, current.target.supplierName, current.target.amount.toLong(), reason)
        submit(wasUncertain = false) { submitter.send(cancellation) }
    }

    fun checkAgain() {
        val sent = state?.takeIf { !it.isSubmitting }?.uncertain ?: return
        submit(wasUncertain = true) { submitter.checkAgain(sent) }
    }

    private fun submit(wasUncertain: Boolean, send: suspend () -> CancelInstallmentResult<SupplierPaymentEntry>) {
        update { it.copy(isSubmitting = true, error = null, blockers = emptyList()) }
        scope.launch {
            when (val result = send()) {
                is CancelInstallmentResult.Saved -> finish(cancelledPayment(result.cancellation.amount, result.cancellation.partyName))
                is CancelInstallmentResult.NotSent -> update { it.copy(isSubmitting = false, error = result.message) }
                is CancelInstallmentResult.Uncertain -> update { it.copy(isSubmitting = false, uncertain = result.sent) }
                is CancelInstallmentResult.Refused -> refuse(result.error, wasUncertain)
            }
        }
    }

    private fun refuse(error: RepositoryResult.Error, wasUncertain: Boolean) {
        val batch = V1PurchasingRepository.parsePaymentPartOfBatch(error.details)
        when (error.code.trim().uppercase()) {
            "SUPPLIER_PAYMENT_ALREADY_REVERSED" -> return finish(ALREADY_CANCELLED)
            "SUPPLIER_PAYMENT_PART_OF_BATCH" -> if (batch != null) {
                close()
                return onOpenBatch(batch)
            }
            "SUPPLIER_PAYMENT_NOT_LATEST" -> {
                val blockers = V1PurchasingRepository.parseBatchReversalBlockers(error.details)
                return update { it.copy(isSubmitting = false, uncertain = null, error = formatBlockingItemsMessage(blockers), blockers = blockers) }
            }
            else -> Unit
        }
        val prefix = if (wasUncertain) "Pembatalan sebelumnya tidak tersimpan. " else ""
        update { it.copy(isSubmitting = false, uncertain = null, error = prefix + error.message) }
    }

    private fun finish(outcome: CancelledPayment) {
        close()
        onCancelled(outcome)
    }

    private fun update(change: (SupplierCancelState) -> SupplierCancelState) {
        state?.let { show(change(it)) }
    }

    private fun show(next: SupplierCancelState?) {
        state = next
        onChange(next)
    }

    private companion object {
        const val MIN_REASON = 5
    }
}

@Composable
internal fun HutangCancelPaymentDialog(
    state: SupplierCancelState,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    onCheckAgain: () -> Unit,
) {
    val uncertain = state.uncertain
    TagihanCancelPaymentDialog(
        paymentKey = state.target.id,
        amount = state.target.amount.toLong(),
        partyName = state.target.supplierName,
        preposition = "ke",
        debtLabel = "hutang",
        restoredBalance = state.target.balanceBefore.toLong().coerceAtLeast(0L),
        isSubmitting = state.isSubmitting,
        errorMessage = state.error,
        blockingItems = state.blockers,
        colors = colors,
        testTagPrefix = "hutang",
        onDismiss = onDismiss,
        onConfirm = { reason -> if (uncertain != null) onCheckAgain() else onConfirm(reason) },
        extraContent = uncertain?.let { { PembatalanBelumPasti(colors, "hutang") } },
        lockedReason = uncertain?.cancellation?.reason,
    )
}
