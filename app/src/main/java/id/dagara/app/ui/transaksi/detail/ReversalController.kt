package id.dagara.app.ui.transaksi.detail

import androidx.compose.runtime.Immutable
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.transactions.ReturnedMoney
import id.dagara.app.data.transactions.ReversalResult
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.data.transactions.TransactionReversal
import id.dagara.app.data.transactions.TransactionReversalSubmitter
import id.dagara.app.data.transactions.UncertainReversal
import id.dagara.app.data.transactions.moneyToReturn
import id.dagara.app.ui.cashier.transactions.TransactionActionAccess
import id.dagara.app.ui.cashier.transactions.transactionActionAccess
import id.dagara.app.ui.cashier.transactions.transactionActionErrorMessage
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
)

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
    val isSending: Boolean = false,
    val error: String? = null,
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

    val isLocked: Boolean get() = isSending || uncertain != null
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
) : ReversalActions {
    private val _state = MutableStateFlow(ReversalUiState())
    val state: StateFlow<ReversalUiState> = _state.asStateFlow()

    private var note: CashTransactionDetail? = null
    private var approvalId: String? = null
    private val isCashier = actorRole.trim().equals(CASHIER_ROLE, ignoreCase = true)

    /** Dipanggil setiap kali detail nota dimuat. [isFromServer] `false`: salinan di HP, jadi belum ada yang bisa dipastikan. */
    suspend fun onNoteLoaded(loaded: CashTransactionDetail, isFromServer: Boolean = true) {
        if (note?.id != loaded.id) {
            _state.value = ReversalUiState()
            approvalId = null
        }
        note = loaded
        _state.update { it.copy(returned = loaded.moneyToReturn()) }
        refreshShift()
        if (_state.value.isSending) return
        val uncertain = submitter.uncertain(loaded.id)
        _state.update { it.copy(uncertain = uncertain) }
        // Notanya sudah final, jadi kiriman ulang tidak mungkin mengubah apa pun dan pasti menjawab kiriman siapa yang berhasil.
        if (isFromServer && uncertain != null && ReversalType.ofFinalStatus(loaded.status) != null) check(uncertain)
    }

    override fun open(type: ReversalType) {
        val note = note ?: return
        // Lembar kasir tetap terbuka tanpa internet dan menahan kirimannya, supaya isiannya tidak hilang.
        if (!isCashier && blockedMessage() != null) return
        val uncertain = _state.value.uncertain
        if (uncertain == null && !access(note).canDo(type)) return
        _state.update { it.copy(form = uncertain?.reversal?.toForm() ?: ReversalForm(type), error = null, done = null) }
        refreshShift()
    }

    private fun refreshShift() {
        if (isCashier) scope.launch { readShift().let { shift -> _state.update { it.copy(shift = shift) } } }
    }

    override fun close() {
        if (_state.value.isSending) return
        approvalId = null
        _state.update { it.copy(form = null, isAwaitingApproval = false, error = null) }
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
        val reason = form.reason.trim()
        if (reason.length < MIN_REASON) return fail("Tulis alasannya, paling sedikit $MIN_REASON huruf.")
        if (state.drawerShortage != null && !form.isCashReady) return fail("Pastikan uangnya ada, lalu centang \"$CASH_READY\".")
        if (access.requiresManagerApproval && approvalId == null) return _state.update { it.copy(isAwaitingApproval = true, error = null) }
        val reversal = TransactionReversal(
            type = form.type,
            transactionId = note.id,
            reason = reason,
            disposition = form.disposition.takeIf { form.type == ReversalType.REFUND },
            managerApprovalId = approvalId,
            receiptNumber = note.receiptNumber(),
        )
        _state.update { it.copy(isSending = true, isAwaitingApproval = false, error = null) }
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
            is ReversalResult.Refused -> {
                if (result.needsNewApproval) approvalId = null
                val message = transactionActionErrorMessage(result.error.code, result.error.message)
                _state.update {
                    val earlier = it.uncertain?.reversal ?: return@update it.copy(isSending = false, error = message)
                    it.copy(isSending = false, uncertain = null, form = earlier.toForm(), error = "Kiriman sebelumnya tidak tersimpan. $message")
                }
            }
            is ReversalResult.NotSent -> _state.update { it.copy(isSending = false, error = result.message) }
            is ReversalResult.Uncertain -> _state.update {
                it.copy(isSending = false, uncertain = result.sent, form = it.form?.let { result.sent.reversal.toForm() })
            }
        }
    }

    private suspend fun finish(note: CashTransactionDetail, done: ReversalDone, refund: TransactionRefundResult?) {
        approvalId = null
        _state.update { ReversalUiState(done = done, refund = refund, returned = it.returned, shift = it.shift) }
        onFinal(note.id, done.type)
    }

    override fun onApprovalGranted(grant: ManagerApprovalGrant) {
        val note = note ?: return
        val form = _state.value.form ?: return
        if (!_state.value.isAwaitingApproval) return
        validateActionApproval(form.type.approvalAction, note, grant)?.let { return fail(it) }
        approvalId = grant.approvalId
        _state.update { it.copy(isAwaitingApproval = false) }
        submit()
    }

    override fun cancelApproval() = _state.update { it.copy(isAwaitingApproval = false) }

    override fun dismissDone() = _state.update { it.copy(done = null) }

    private fun fail(message: String) = _state.update { it.copy(isAwaitingApproval = false, error = message) }

    private fun access(note: CashTransactionDetail) = transactionActionAccess(actorRole, note.status, note.type)

    private fun TransactionActionAccess.canDo(type: ReversalType) = if (type == ReversalType.VOID) canVoid else canRefund

    private companion object {
        const val MIN_REASON = 5
        const val MAX_REASON = 1000
        const val CASHIER_ROLE = "KASIR"
    }
}

internal const val CASH_READY = "Uangnya sudah ada"

private fun TransactionReversal.toForm() = ReversalForm(type, reason, disposition ?: RefundDisposition.RETURN_TO_STOCK)
