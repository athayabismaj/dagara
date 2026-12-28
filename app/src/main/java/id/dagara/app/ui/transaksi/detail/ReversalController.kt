package id.dagara.app.ui.transaksi.detail

import androidx.compose.runtime.Immutable
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.hasCode
import id.dagara.app.data.transactions.ReturnedMoney
import id.dagara.app.data.transactions.ReversalResult
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.data.transactions.TransactionReversal
import id.dagara.app.data.transactions.TransactionReversalSubmitter
import id.dagara.app.data.transactions.UncertainReversal
import id.dagara.app.data.transactions.moneyToReturn
import id.dagara.app.ui.cashier.transactions.TransactionActionAccess
import id.dagara.app.ui.cashier.transactions.transactionActionAccess
import id.dagara.app.ui.cashier.transactions.validateActionApproval
import java.math.BigDecimal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
internal data class ReversalForm(
    val type: ReversalType,
    val reason: String = "",
    val disposition: RefundDisposition = RefundDisposition.RETURN_TO_STOCK,
    /** Kasir memastikan uangnya ada walau perkiraan isi laci kurang. */
    val isCashReady: Boolean = false,
) {
    val isFilled: Boolean get() = reason.trim().length >= MIN_REVERSAL_REASON
}

/** Tunai yang harus dikembalikan melebihi perkiraan isi laci. Hanya peringatan: server tidak menahannya. */
@Immutable
internal data class DrawerShortage(val inDrawer: BigDecimal, val missing: BigDecimal)

/** Hasil yang sudah pasti, untuk diberitahukan ke pengguna. */
@Immutable
internal data class ReversalDone(
    val type: ReversalType,
    val returned: List<ReturnedMoney>,
    val wasUncertain: Boolean = false,
    /** Sudah dibatalkan atau direfund lebih dulu, bukan oleh kiriman dari sini. */
    val isByOther: Boolean = false,
)

@Immutable
internal data class ReversalUiState(
    /** Lembar yang terbuka. Isinya terkunci selama [uncertain] terisi. */
    val form: ReversalForm? = null,
    /** Pembatalan atau refund nota ini yang jawabannya belum pasti. */
    val uncertain: UncertainReversal? = null,
    val isAwaitingApproval: Boolean = false,
    /** Persetujuan pemilik yang sudah didapat dan belum terpakai. */
    val approvalId: String? = null,
    val isSending: Boolean = false,
    val error: String? = null,
    /** Kunci kiriman terakhir sudah terpakai dan notanya belum berubah, jadi notanya harus dilihat sebelum mencoba lagi. */
    val needsNoteCheck: Boolean = false,
    val done: ReversalDone? = null,
    val refund: TransactionRefundResult? = null,
    /** Uang yang kembali ke pembeli bila nota ini dibatalkan atau direfund. */
    val returned: List<ReturnedMoney> = emptyList(),
    val shift: CashierShift = CashierShift.Unknown,
) {
    val drawerShortage: DrawerShortage?
        get() {
            val inDrawer = (shift as? CashierShift.Open)?.drawerCash ?: return null
            val missing = returned.filter { it.isCash }.sumOf { it.amount } - inDrawer
            return DrawerShortage(inDrawer, missing).takeIf { missing > BigDecimal.ZERO }
        }

    val isLocked: Boolean get() = isSending || isAwaitingApproval || uncertain != null

    val isApproved: Boolean get() = approvalId != null
}

internal interface ReversalActions {
    fun open(type: ReversalType)
    fun close()
    fun setReason(value: String)
    fun setDisposition(value: RefundDisposition)

    fun setCashReady(value: Boolean)

    /** Mengirim isian, atau memeriksa lagi kiriman yang belum pasti. */
    fun submit()
    fun onApprovalGranted(grant: ManagerApprovalGrant)
    fun cancelApproval()
    fun dismissDone()

    /** Menutup lembarnya dan memuat ulang notanya. */
    fun openNote()
}

/** Batalkan dan refund dari detail struk, untuk kasir dan pemilik. Aturan "belum pasti" ada di [TransactionReversalSubmitter]. */
internal class ReversalController(
    private val scope: CoroutineScope,
    private val submitter: TransactionReversalSubmitter,
    private val actorRole: String,
    /** Alasan aksi server tidak bisa dipakai sekarang, misalnya sedang offline. */
    private val blockedMessage: () -> String? = { null },
    /** Hanya dibaca untuk kasir; yang dilakukan pemilik terjadi di luar laci kasir. */
    private val readShift: suspend () -> CashierShift = { CashierShift.Unknown },
    /** Uang tunai dikembalikan ke pelanggan dari laci. */
    private val onCashReturned: () -> Unit = {},
    private val onFinal: suspend (transactionId: String, type: ReversalType) -> Unit = { _, _ -> },
    /** Penolakannya menunjukkan bahwa nota atau shift yang tampil sudah berubah di server. */
    private val onOutdated: () -> Unit = {},
) : ReversalActions {
    private val _state = MutableStateFlow(ReversalUiState())
    val state: StateFlow<ReversalUiState> = _state.asStateFlow()

    private var note: CashTransactionDetail? = null
    private val isCashier = actorRole.trim().equals(CASHIER_ROLE, ignoreCase = true)

    /** Dipanggil setiap kali detail nota dimuat. [isFromServer] `false`: salinan di HP, jadi belum ada yang bisa dipastikan. */
    suspend fun onNoteLoaded(loaded: CashTransactionDetail, isFromServer: Boolean = true) {
        if (note?.id != loaded.id) {
            _state.value = ReversalUiState()
        }
        note = loaded
        _state.update { it.copy(returned = loaded.moneyToReturn()) }
        refreshShift()
        if (_state.value.isSending) return
        val uncertain = submitter.uncertain(loaded.id)
        _state.update { it.copy(uncertain = uncertain) }
        val final = ReversalType.ofFinalStatus(loaded.status).takeIf { isFromServer } ?: return
        // Notanya sudah final, jadi kiriman ulang tidak mungkin mengubah apa pun dan pasti menjawab kiriman siapa yang berhasil.
        if (uncertain != null) return check(uncertain)
        // Ada yang mendahului selagi lembarnya terbuka.
        _state.update { if (it.form == null) it else it.copy(form = null, isAwaitingApproval = false, approvalId = null, error = null, done = ReversalDone(final, returned = emptyList(), isByOther = true)) }
    }

    override fun open(type: ReversalType) {
        val note = note ?: return
        // Lembar kasir tetap terbuka tanpa internet dan menahan kirimannya, supaya isiannya tidak hilang.
        if (!isCashier && blockedMessage() != null) return
        val uncertain = _state.value.uncertain
        if (uncertain == null && !access(note).canDo(type)) return
        _state.update { it.copy(form = uncertain?.reversal?.toForm() ?: ReversalForm(type), error = null, needsNoteCheck = false, done = null) }
        refreshShift()
    }

    private fun refreshShift() {
        if (isCashier) scope.launch { readShift().let { shift -> _state.update { it.copy(shift = shift) } } }
    }

    override fun close() {
        if (_state.value.isSending) return
        _state.update { it.copy(form = null, isAwaitingApproval = false, approvalId = null, error = null, needsNoteCheck = false) }
    }

    override fun openNote() {
        if (_state.value.isSending) return
        close()
        onOutdated()
    }

    override fun setReason(value: String) {
        if (value.length <= MAX_REASON) editForm { copy(reason = value) }
    }

    override fun setDisposition(value: RefundDisposition) = editForm { copy(disposition = value) }

    override fun setCashReady(value: Boolean) = editForm { copy(isCashReady = value) }

    private fun editForm(change: ReversalForm.() -> ReversalForm) = _state.update {
        if (it.isLocked) it else it.copy(form = it.form?.change(), error = null)
    }

    override fun submit() {
        val state = _state.value
        val note = note ?: return
        if (state.isSending) return
        blockedMessage()?.let { return fail(it) }
        state.uncertain?.let {
            _state.update { current -> current.copy(isSending = true, error = null) }
            scope.launch { check(it) }
            return
        }
        val form = state.form ?: return
        val access = access(note)
        if (!access.canDo(form.type)) return fail("Status transaksi ini tidak bisa diubah lagi.")
        if (!form.isFilled) return fail("Tulis alasannya, paling sedikit $MIN_REVERSAL_REASON huruf.")
        if (state.drawerShortage != null && !form.isCashReady) return fail("Pastikan uangnya ada, lalu centang \"$CASH_READY\".")
        if (access.requiresManagerApproval && !state.isApproved) return _state.update { it.copy(isAwaitingApproval = true, error = null) }
        val reversal = TransactionReversal(
            type = form.type,
            transactionId = note.id,
            reason = form.reason.trim(),
            disposition = form.disposition.takeIf { form.type == ReversalType.REFUND },
            managerApprovalId = state.approvalId,
            receiptNumber = note.receiptNumber(),
        )
        _state.update { it.copy(isSending = true, isAwaitingApproval = false, error = null, needsNoteCheck = false) }
        scope.launch { show(submitter.send(reversal), note) }
    }

    private suspend fun check(uncertain: UncertainReversal) {
        val note = note ?: return
        _state.update { it.copy(isSending = true, error = null) }
        show(submitter.checkAgain(uncertain), note)
    }

    private suspend fun show(result: ReversalResult, note: CashTransactionDetail) {
        when (result) {
            is ReversalResult.Saved -> {
                val done = ReversalDone(result.reversal.type, note.moneyToReturn(), result.wasUncertain)
                if (isCashier && done.returned.any { it.isCash }) onCashReturned()
                finish(note, done, result.refund)
            }
            is ReversalResult.AlreadyFinal -> finish(note, ReversalDone(result.type, returned = emptyList(), isByOther = true), refund = null)
            is ReversalResult.Refused -> if (result.error.hasCode(ApiErrorCodes.IDEMPOTENCY_KEY_REUSED)) {
                _state.update {
                    it.copy(isSending = false, uncertain = null, form = it.uncertain?.reversal?.toForm() ?: it.form, error = null, needsNoteCheck = true)
                }
            } else {
                val message = result.error.reversalMessage()
                _state.update { if (result.needsNewApproval) it.copy(approvalId = null) else it }
                _state.update {
                    val earlier = it.uncertain?.reversal ?: return@update it.copy(isSending = false, error = message)
                    it.copy(isSending = false, uncertain = null, form = earlier.toForm(), error = "Kiriman sebelumnya tidak tersimpan. $message")
                }
                if (result.error.code in OUTDATED_NOTE) onOutdated()
            }
            is ReversalResult.NotSent -> _state.update { it.copy(isSending = false, error = result.message) }
            is ReversalResult.Uncertain -> _state.update {
                it.copy(isSending = false, uncertain = result.sent, form = it.form?.let { result.sent.reversal.toForm() })
            }
        }
    }

    private suspend fun finish(note: CashTransactionDetail, done: ReversalDone, refund: TransactionRefundResult?) {
        _state.update { ReversalUiState(done = done, refund = refund, returned = it.returned, shift = it.shift) }
        onFinal(note.id, done.type)
    }

    override fun onApprovalGranted(grant: ManagerApprovalGrant) {
        val note = note ?: return
        val form = _state.value.form ?: return
        if (!_state.value.isAwaitingApproval) return
        validateActionApproval(form.type.approvalAction, note, grant)?.let { return fail(it) }
        _state.update { it.copy(isAwaitingApproval = false, approvalId = grant.approvalId) }
        submit()
    }

    override fun cancelApproval() = _state.update { it.copy(isAwaitingApproval = false) }

    override fun dismissDone() = _state.update { it.copy(done = null) }

    private fun fail(message: String) = _state.update { it.copy(isAwaitingApproval = false, error = message) }

    private fun access(note: CashTransactionDetail) = transactionActionAccess(actorRole, note.status, note.type)

    private fun TransactionActionAccess.canDo(type: ReversalType) = if (type == ReversalType.VOID) canVoid else canRefund

    private companion object {
        const val MAX_REASON = 1000
        const val CASHIER_ROLE = "KASIR"
        val OUTDATED_NOTE = setOf("TRANSACTION_HAS_RECEIVABLE_PAYMENTS", "VOID_REQUIRES_OWNER", "SESSION_NOT_OPEN")
    }
}

private const val MIN_REVERSAL_REASON = 5
internal const val CASH_READY = "Uangnya sudah ada"

private fun TransactionReversal.toForm() = ReversalForm(type, reason, disposition ?: RefundDisposition.RETURN_TO_STOCK)
