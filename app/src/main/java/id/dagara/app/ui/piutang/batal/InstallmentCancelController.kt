package id.dagara.app.ui.piutang.batal

import id.dagara.app.data.model.CashLocation
import id.dagara.app.data.model.PaymentPartOfBatchInfo
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.data.model.ReceivablePaymentReceipt
import id.dagara.app.data.payments.CancelInstallmentResult
import id.dagara.app.data.payments.InstallmentCancelSubmitter
import id.dagara.app.data.payments.InstallmentCancellation
import id.dagara.app.data.payments.UncertainInstallmentCancellation
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.getAllSessions
import id.dagara.app.data.repository.v1.V1ReceivableRepository
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.ALREADY_CANCELLED
import id.dagara.app.ui.keuangan.shared.CancelledPayment
import id.dagara.app.ui.keuangan.shared.cancelledPayment
import id.dagara.app.ui.piutang.formatBlockingItemsMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** Pemilik membatalkan pembayaran piutang. Dipakai halaman Piutang pelanggan dan Detail piutang. */
internal class InstallmentCancelController(
    private val scope: CoroutineScope,
    private val submitter: InstallmentCancelSubmitter<ReceivablePaymentReceipt>,
    private val shifts: CashReconciliationRepository?,
    private val onChange: (InstallmentCancelState?) -> Unit,
    /** Pembayaran itu sudah batal; daftar perlu dimuat ulang. */
    private val onCancelled: (CancelledPayment) -> Unit,
    private val onOpenBatch: (PaymentPartOfBatchInfo) -> Unit,
) {
    private var state: InstallmentCancelState? = null
    private var shiftsJob: Job? = null

    /** [payment] yang sudah batal hanya dibuka bila masih ada kiriman yang belum pasti untuknya. */
    fun open(payment: ReceivablePaymentHistory) {
        val cash = CashSourceState(payment.amount.toLong(), payment.cashSessionId, payment.cashLocation == CashLocation.OUTSIDE_DRAWER).takeIf { payment.isCash }
        if (!payment.isReversed) show(InstallmentCancelState(payment, cash))
        scope.launch {
            val uncertain = submitter.uncertain(payment.id)
            when {
                uncertain != null -> if (payment.isReversed || state?.target?.id == payment.id) show(InstallmentCancelState(payment, cash, uncertain = uncertain))
                payment.isReversed -> onCancelled(ALREADY_CANCELLED)
                cash != null -> loadShifts(useDefault = true)
            }
        }
    }

    fun close() {
        shiftsJob?.cancel()
        show(null)
    }

    fun reloadShifts() = loadShifts(useDefault = true)

    fun choose(source: CashSource) = update {
        val cash = it.cash?.takeIf { cash -> cash.canSelect(source) } ?: return@update it
        if (it.isSubmitting || it.uncertain != null) it else it.copy(cash = cash.copy(selected = source), error = null, blockers = emptyList())
    }

    fun confirm(reasonRaw: String) {
        val current = state?.takeIf { !it.isSubmitting && it.uncertain == null } ?: return
        val reason = reasonRaw.trim()
        if (reason.length < MIN_REASON) return update { it.copy(error = "Alasan pembatalan minimal $MIN_REASON karakter.", blockers = emptyList()) }
        if (!current.isReady) return update { it.copy(error = "Pilih dulu uangnya diambil dari mana.", blockers = emptyList()) }
        val drawer = current.cash?.selectedDrawer
        submit {
            submitter.send(
                InstallmentCancellation(
                    paymentId = current.target.id,
                    partyName = current.target.customerName,
                    amount = current.target.amount.toLong(),
                    reason = reason,
                    cashSessionId = drawer?.sessionId,
                    cashierName = drawer?.cashierName,
                    isCash = current.cash != null,
                )
            )
        }
    }

    fun checkAgain() {
        val sent = state?.takeIf { !it.isSubmitting }?.uncertain ?: return
        submit { submitter.checkAgain(sent) }
    }

    private fun submit(send: suspend () -> CancelInstallmentResult<ReceivablePaymentReceipt>) {
        val wasUncertain = state?.uncertain != null
        update { it.copy(isSubmitting = true, error = null, blockers = emptyList()) }
        scope.launch {
            when (val result = send()) {
                is CancelInstallmentResult.Saved -> {
                    close()
                    onCancelled(result.cancellation.outcome(result.receipt))
                }
                is CancelInstallmentResult.NotSent -> update { it.copy(isSubmitting = false, error = result.message) }
                is CancelInstallmentResult.Uncertain -> update { it.copy(isSubmitting = false, uncertain = result.sent) }
                is CancelInstallmentResult.Refused -> refuse(result.error, wasUncertain)
            }
        }
    }

    private fun refuse(error: RepositoryResult.Error, wasUncertain: Boolean) {
        val batch = V1ReceivableRepository.parsePaymentPartOfBatch(error.details)
        when (error.code.trim().uppercase()) {
            "RECEIVABLE_PAYMENT_ALREADY_REVERSED" -> {
                close()
                return onCancelled(ALREADY_CANCELLED)
            }
            "RECEIVABLE_PAYMENT_PART_OF_BATCH" -> if (batch != null) {
                close()
                return onOpenBatch(batch)
            }
            "RECEIVABLE_PAYMENT_NOT_LATEST", "PAYMENT_NOT_LATEST" -> {
                val blockers = V1ReceivableRepository.parseBatchReversalBlockers(error.details)
                update { it.copy(isSubmitting = false, uncertain = null, error = formatBlockingItemsMessage(blockers), blockers = blockers) }
                if (wasUncertain) loadShifts(useDefault = true)
                return
            }
            else -> Unit
        }
        val prefix = if (wasUncertain) "Pembatalan sebelumnya tidak tersimpan. " else ""
        update { it.copy(isSubmitting = false, uncertain = null, error = prefix + error.cancelText()) }
        // Yang dipilih sudah tidak berlaku, jadi pemilik memilih lagi dari isi laci yang baru.
        if (error.isAboutDrawer) loadShifts(useDefault = false) else if (wasUncertain) loadShifts(useDefault = true)
    }

    private fun loadShifts(useDefault: Boolean) {
        val cash = state?.cash ?: return
        shiftsJob?.cancel()
        update { it.copy(cash = cash.copy(isLoading = true, loadError = null, drawers = emptyList(), selected = null)) }
        shiftsJob = scope.launch {
            val result = shifts?.getAllSessions("OPEN")
            val loaded = when (result) {
                is RepositoryResult.Success -> {
                    val drawers = result.data.rows.map { it.toOpenDrawer() }.sortedByDescending { it.sessionId == cash.receivedInSessionId }
                    cash.copy(isLoading = false, loadError = null, drawers = drawers, selected = null).let { if (useDefault) it.withDefault() else it }
                }
                else -> cash.copy(isLoading = false, loadError = "Daftar shift belum bisa dimuat. Butuh internet.", drawers = emptyList(), selected = null)
            }
            update { it.copy(cash = loaded) }
        }
    }

    private fun update(change: (InstallmentCancelState) -> InstallmentCancelState) {
        state?.let { show(change(it)) }
    }

    private fun show(next: InstallmentCancelState?) {
        state = next
        onChange(next)
    }

    private companion object {
        const val MIN_REASON = 5
    }
}

/** Terisi bila pembatalan ini masih harus dipastikan; dipakai lembar dan pemberitahuan di daftar. */
internal val UncertainInstallmentCancellation.sourceText: String?
    get() = when {
        !cancellation.isCash -> null
        cancellation.cashSessionId == null -> OUTSIDE_DRAWER_LABEL
        else -> "Laci ${cancellation.cashierName ?: "kasir"}"
    }

internal const val OUTSIDE_DRAWER_LABEL = "Bukan dari laci"

internal val ReceivablePaymentHistory.isCash: Boolean
    get() = V1ReceivableRepository.toApiPaymentMethod(method) == "CASH"

/** Akibat pada kas dibaca dari jawaban server, bukan dari pilihan pemilik. */
private fun InstallmentCancellation.outcome(receipt: ReceivablePaymentReceipt): CancelledPayment = cancelledPayment(
    amount = amount,
    partyName = partyName,
    cashNote = when {
        !isCash -> null
        receipt.cashLocation == CashLocation.OUTSIDE_DRAWER -> "Uangnya bukan dari laci, jadi kas shift tidak berkurang."
        receipt.cashLocation == CashLocation.DRAWER && cashierName != null ->
            "Kas shift $cashierName berkurang ${formatRupiahFull(amount)}."
        else -> null
    },
)

private val RepositoryResult.Error.isAboutDrawer: Boolean
    get() = code.trim().uppercase() in setOf("SESSION_NOT_OPEN", "CASH_SESSION_NOT_FOUND", "CASH_DRAWER_INSUFFICIENT")

private fun RepositoryResult.Error.cancelText(): String = when (code.trim().uppercase()) {
    "SESSION_NOT_OPEN", "CASH_SESSION_NOT_FOUND" -> "Shift itu baru saja ditutup. Pilih lagi uangnya diambil dari mana."
    "CASH_DRAWER_INSUFFICIENT" -> {
        val name = (details?.get("cashierName") as? JsonPrimitive)?.contentOrNull ?: "kasir"
        val available = (details?.get("expectedCash") as? JsonPrimitive)?.longOrNull
        val has = available?.let { "sekarang ${formatRupiahFull(it)}, tidak cukup" } ?: "tidak cukup"
        "Uang di laci $name $has. Pilih yang lain."
    }
    else -> message
}
