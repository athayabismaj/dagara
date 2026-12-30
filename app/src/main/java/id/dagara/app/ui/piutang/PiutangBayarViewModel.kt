package id.dagara.app.ui.piutang

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.CreateBatchReceivablePaymentCommand
import id.dagara.app.data.model.ReceivablePaymentReceipt
import id.dagara.app.data.payments.DebtPayment
import id.dagara.app.data.payments.DebtPaymentResult
import id.dagara.app.data.payments.DebtPaymentSubmitter
import id.dagara.app.data.payments.DebtPaymentType
import id.dagara.app.data.payments.UncertainDebtPayment
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.getAllReceivables
import id.dagara.app.data.repository.loadFailureText
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.keuangan.shared.TagihanPaymentMethod
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel halaman Bayar piutang.
 *
 * - Memakai `POST /api/v1/receivable-payments/batch` (FIFO di server).
 * - Pratinjau alokasi di klien hanya untuk tampilan; hasil akhir dari respons server.
 * - Wajib online; bila offline tombol Simpan nonaktif dan pesan jelas tampil.
 * - Hasil yang belum pasti mengunci isian sampai "Periksa lagi" memastikannya, juga setelah aplikasi dibuka ulang
 *   ([DebtPaymentSubmitter]); guard `isSubmitting` mencegah request ganda saat tombol ditekan dua kali.
 * - Isian disimpan di [savedState], jadi bertahan saat offline, layar diputar, dan aplikasi dimatikan Android.
 */
class PiutangBayarViewModel(
    private val customerId: String,
    private val initialReceivableId: String? = null,
    private val receivableRepository: ReceivableRepository,
    private val customerRepository: CustomerRepository? = null,
    private val offlineStatusRepository: OfflineStatusRepository? = null,
    private val pendingSubmissionStore: PendingSubmissionStore? = null,
    private val todayProvider: () -> LocalDate,
    private val keyGenerator: () -> String = { UUID.randomUUID().toString() },
    /** Cicilan tunai sudah tersimpan. */
    private val onCashReceived: () -> Unit = {},
    private val savedState: SavedStateHandle = SavedStateHandle(),
    /** Shift kasir yang terbuka; `null` untuk pemilik. */
    private val readShift: (suspend () -> CashierShift)? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PiutangBayarUiState(
            customerId = customerId,
            isOnline = offlineStatusRepository?.isOnline() ?: true,
            today = todayProvider(),
            shift = if (readShift == null) ReceivingShift.NOT_USED else ReceivingShift.CHECKING,
        ).restored()
    )
    val uiState: StateFlow<PiutangBayarUiState> = _uiState.asStateFlow()

    private val submitter = DebtPaymentSubmitter(
        type = DebtPaymentType.RECEIVABLE,
        partyId = customerId,
        store = pendingSubmissionStore,
        newKey = keyGenerator,
        post = ::post,
    )
    private var uncertain: UncertainDebtPayment? = null
    private var shiftJob: Job? = null
    private var loadJob: Job? = null

    init {
        observeConnectivity()
        refreshShift()
        viewModelScope.launch {
            if (submitter.dropUnreadable()) {
                _uiState.update {
                    it.copy(historyNotice = "Isi pembayaran sebelumnya tidak terbaca. Lihat pembayarannya dulu sebelum mencatat lagi.")
                }
            }
            submitter.uncertain()?.let { lock(it, message = null) }
            loadInvoices()
        }
    }

    private fun observeConnectivity() {
        val repo = offlineStatusRepository ?: return
        viewModelScope.launch {
            repo.status.collect { status ->
                val isBack = status.isOnline && !_uiState.value.isOnline
                _uiState.update { it.copy(isOnline = status.isOnline) }
                if (isBack) {
                    refreshShift()
                    loadInvoices()
                }
            }
        }
    }

    /** Dibaca ulang setiap kembali ke halaman ini. Shift yang belum terkirim ikut dikirim. */
    fun refreshShift() {
        val read = readShift ?: return
        if (_uiState.value.isRecorded) return
        shiftJob?.cancel()
        shiftJob = viewModelScope.launch {
            _uiState.update { it.copy(isCheckingShift = true) }
            showShift(readSafely(read))
        }
    }

    private suspend fun readSafely(read: suspend () -> CashierShift): CashierShift = runSuspendCatching { read() }.getOrDefault(CashierShift.Unknown)

    private fun showShift(shift: CashierShift) = _uiState.update { it.copy(shift = shift.toReceivingShift(), isCheckingShift = false) }

    private fun PiutangBayarUiState.restored() = copy(
        selectedIds = savedState.get<ArrayList<String>>(SELECTED)?.toSet() ?: selectedIds,
        amountDigits = savedState[AMOUNT] ?: amountDigits,
        isFullAmountPinned = savedState[IS_PINNED] ?: isFullAmountPinned,
        method = PiutangPaymentMethod.entries.firstOrNull { it.name == savedState.get<String>(METHOD) } ?: method,
        reference = savedState[REFERENCE] ?: reference,
        notes = savedState[NOTES] ?: notes,
        recordedPaymentId = savedState[RECORDED],
    )

    /** Pilihan nota baru disimpan setelah notanya pernah termuat; sebelum itu belum ada yang bisa dipilih. */
    private fun remember(state: PiutangBayarUiState) {
        savedState[AMOUNT] = state.amountDigits
        savedState[IS_PINNED] = state.isFullAmountPinned
        savedState[METHOD] = state.method.name
        savedState[REFERENCE] = state.reference
        savedState[NOTES] = state.notes
        if (savedState.contains(KNOWN_REMAINING)) savedState[SELECTED] = ArrayList(state.selectedIds)
    }

    private fun forgetForm() = listOf(SELECTED, AMOUNT, IS_PINNED, METHOD, REFERENCE, NOTES, KNOWN_REMAINING).forEach { savedState.remove<Any>(it) }

    /** Menampilkan isi yang sudah dikirim, bukan yang terakhir diketik. */
    private fun lock(sent: UncertainDebtPayment, message: String?) {
        val payment = sent.payment
        uncertain = sent
        _uiState.update {
            it.copy(
                isUncertain = true,
                needsShiftChoice = false,
                isSubmitting = false,
                submitError = message,
                selectedIds = payment.noteIds.toSet(),
                amountDigits = payment.amount.toString(),
                isFullAmountPinned = false,
                method = TagihanPaymentMethod.entries.firstOrNull { method -> method.apiValue == payment.method } ?: it.method,
                reference = payment.reference,
                notes = payment.notes,
            )
        }
    }

    /** Isian yang sudah diketik tidak diganti; yang berubah hanya daftar notanya. */
    fun loadInvoices() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(loading = true, loadError = null, today = todayProvider()) }
            try {
                val result = receivableRepository.getAllReceivables(customerId)
                val collected = (result as? RepositoryResult.Success)?.data?.rows
                if (collected == null) {
                    _uiState.update { it.copy(loading = false, loadError = result.loadFailureText()) }
                    return@launch
                }
                val unpaid = sortReceivablesFifo(collected)
                var custName = unpaid.firstOrNull()?.customerName
                    ?: collected.firstOrNull()?.customerName.orEmpty()
                if (custName.isBlank()) {
                    customerRepository?.let { repo ->
                        when (val res = repo.getCustomerById(customerId)) {
                            is RepositoryResult.Success -> custName = res.data.name
                            else -> Unit
                        }
                    }
                }
                val initialSelected = when {
                    !initialReceivableId.isNullOrBlank() && unpaid.any { it.id == initialReceivableId } ->
                        setOf(initialReceivableId)
                    else -> unpaid.map { it.id }.toSet()
                }
                val totalCustomer = unpaid.sumOf { it.remainingAmount.toLong().coerceAtLeast(0L) }

                val known: Long? = savedState[KNOWN_REMAINING]
                val kept = savedState.get<ArrayList<String>>(SELECTED)?.toSet()?.intersect(unpaid.map { it.id }.toSet())
                val selected = kept ?: initialSelected
                val totalSelected = unpaid.filter { it.id in selected }.sumOf { it.remainingAmount.toLong().coerceAtLeast(0L) }
                savedState[KNOWN_REMAINING] = totalCustomer
                _uiState.update {
                    it.copy(
                        customerName = custName.ifBlank { "Pelanggan" },
                        totalCustomerRemaining = totalCustomer,
                        invoices = unpaid,
                        selectedIds = if (it.isUncertain) it.selectedIds else selected,
                        amountDigits = when {
                            it.isUncertain || !it.isFullAmountPinned -> it.amountDigits
                            totalSelected > 0L -> totalSelected.toString()
                            else -> ""
                        },
                        remainingChange = when {
                            it.isUncertain -> null
                            known != null && known != totalCustomer -> RemainingChange(it.remainingChange?.before ?: known, totalCustomer)
                            else -> it.remainingChange
                        },
                        loading = false,
                        loadError = null,
                    )
                }
                if (!_uiState.value.isUncertain) remember(_uiState.value)
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    /** Satu-satunya jalan mengubah isian, supaya kiriman yang belum pasti tidak bisa berubah. */
    private fun edit(change: (PiutangBayarUiState) -> PiutangBayarUiState) {
        _uiState.update { if (it.isLocked) it else change(it) }
        if (!_uiState.value.isLocked) remember(_uiState.value)
    }

    fun onAmountChanged(raw: String) {
        val digits = raw.filter { it.isDigit() }.trimStart('0')
        edit {
            it.copy(
                amountDigits = digits,
                isFullAmountPinned = false,
                remainingChange = null,
                submitError = null,
            )
        }
    }

    fun selectPresetFull() {
        val total = _uiState.value.preview.totalSelectedRemaining
        edit {
            it.copy(
                amountDigits = if (total > 0L) total.toString() else "",
                isFullAmountPinned = true,
                submitError = null,
            )
        }
    }

    fun selectPresetOverdue() {
        val overdue = _uiState.value.preview.overdueSelectedRemaining
        if (overdue <= 0L) return
        edit {
            it.copy(
                amountDigits = overdue.toString(),
                isFullAmountPinned = false,
                submitError = null,
            )
        }
    }

    fun onMethodChanged(method: PiutangPaymentMethod) {
        edit { it.copy(method = method, submitError = null) }
    }

    fun onReferenceChanged(reference: String) {
        edit { it.copy(reference = reference.take(80), submitError = null) }
    }

    fun onNotesChanged(notes: String) {
        edit { it.copy(notes = notes.take(80), submitError = null) }
    }

    fun toggleInvoice(receivableId: String) {
        edit { current ->
            val next = if (receivableId in current.selectedIds) {
                current.selectedIds - receivableId
            } else {
                current.selectedIds + receivableId
            }
            val nextTotal = current.invoices.filter { it.id in next }
                .sumOf { it.remainingAmount.toLong().coerceAtLeast(0L) }
            val nextDigits = if (current.isFullAmountPinned) {
                if (nextTotal > 0L) nextTotal.toString() else ""
            } else {
                current.amountDigits
            }
            current.copy(selectedIds = next, amountDigits = nextDigits, submitError = null)
        }
    }

    fun toggleSelectAll() {
        edit { current ->
            val allSelected = current.selectedIds.size == current.invoices.size && current.invoices.isNotEmpty()
            val next = if (allSelected) emptySet() else current.invoices.map { it.id }.toSet()
            val nextTotal = current.invoices.filter { it.id in next }
                .sumOf { it.remainingAmount.toLong().coerceAtLeast(0L) }
            val nextDigits = if (current.isFullAmountPinned) {
                if (nextTotal > 0L) nextTotal.toString() else ""
            } else {
                current.amountDigits
            }
            current.copy(selectedIds = next, amountDigits = nextDigits, submitError = null)
        }
    }

    fun submit(onSuccess: (ReceivablePaymentReceipt) -> Unit = {}) {
        val current = _uiState.value
        if (current.isSubmitting || current.isRecorded || current.needsShiftChoice) return
        if (!current.isOnline) {
            _uiState.update {
                it.copy(submitError = "Bayar piutang butuh internet. Sambungkan dulu, lalu coba lagi.")
            }
            return
        }
        val err = current.validationError
        if (err != null) {
            _uiState.update { it.copy(submitError = err) }
            return
        }
        // Sebabnya sudah tertulis di layar.
        if (current.isWaitingForShift) return

        val sent = uncertain.takeIf { current.isUncertain }
        _uiState.update { it.copy(isSubmitting = true, submitError = null, historyNotice = null) }
        viewModelScope.launch {
            val result = if (sent != null) {
                submitter.checkAgain(sent)
            } else {
                val payment = current.toPayment().withReceivingShift()
                // Sebabnya tertulis di kartu shift; tidak ada yang dikirim dan isian tetap ada.
                    ?: return@launch _uiState.update { it.copy(isSubmitting = false) }
                submitter.send(payment)
            }
            show(result, isRecheck = sent != null, onSuccess)
        }
    }

    private fun show(result: DebtPaymentResult<ReceivablePaymentReceipt>, isRecheck: Boolean, onSuccess: (ReceivablePaymentReceipt) -> Unit = {}) {
        when (result) {
            is DebtPaymentResult.Saved -> {
                if (result.payment.method == PiutangPaymentMethod.TUNAI.apiValue) onCashReceived()
                uncertain = null
                forgetForm()
                val recordedId = result.receipt.id.takeIf { readShift != null }
                savedState[RECORDED] = recordedId
                _uiState.update {
                    it.copy(
                        isSubmitting = false, isUncertain = false, needsShiftChoice = false, submitError = null,
                        lastReceipt = result.receipt, recordedPaymentId = recordedId,
                    )
                }
                onSuccess(result.receipt)
            }
            is DebtPaymentResult.Refused -> if (result.needsHistory) release(message = null, historyNotice = result.message) else release(result.message)
            is DebtPaymentResult.ShiftClosedTooLong -> {
                lock(result.sent, result.message)
                _uiState.update { it.copy(needsShiftChoice = true) }
                refreshShift()
            }
            is DebtPaymentResult.Uncertain -> lock(
                sent = result.sent,
                message = result.message ?: "Belum pasti tercatat. Periksa lagi sebentar lagi.".takeIf { isRecheck },
            )
        }
    }

    /** Kirimannya sudah selesai tanpa tersimpan: isinya tetap di layar dan bisa diubah lagi. */
    private fun release(message: String?, historyNotice: String? = null) {
        uncertain = null
        _uiState.update {
            it.copy(
                isSubmitting = false, isUncertain = false, needsShiftChoice = false, isConfirmingNotToRecord = false,
                submitError = message, historyNotice = historyNotice,
            )
        }
        remember(_uiState.value)
        savedState[SELECTED] = ArrayList(_uiState.value.selectedIds)
        // Sebabnya bisa sisa yang berubah atau shift yang sudah ditutup, jadi keduanya dibaca ulang.
        loadInvoices()
        refreshShift()
    }

    /** Pilihan kasir untuk kiriman yang shiftnya sudah lama ditutup. Ditahan bila belum ada shift terbuka yang dikenal server. */
    fun recordInOpenShift() {
        val sent = uncertain ?: return
        val read = readShift ?: return
        if (!_uiState.value.canRecordInOpenShift) return
        _uiState.update { it.copy(isSubmitting = true, isConfirmingNotToRecord = false, submitError = null) }
        viewModelScope.launch {
            if (openShiftId(read) == null) return@launch _uiState.update { it.copy(isSubmitting = false) }
            show(submitter.sendToOpenShift(sent), isRecheck = true)
        }
    }

    fun askNotToRecord() = _uiState.update { it.copy(isConfirmingNotToRecord = it.needsShiftChoice && !it.isSubmitting) }

    fun keepChoosing() = _uiState.update { it.copy(isConfirmingNotToRecord = false) }

    /** Tidak ada uang yang dicatat, jadi laci tidak dibuka. Isian tetap ada supaya bisa dicatat ulang. */
    fun doNotRecord() {
        val sent = uncertain ?: return
        if (!_uiState.value.isConfirmingNotToRecord || _uiState.value.isSubmitting) return
        _uiState.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            submitter.discard(sent)
            release(message = null)
        }
    }

    /**
     * Shift dibaca saat uangnya dicatat, bukan saat halaman dibuka; membacanya juga mengirim shift yang baru ada di HP. `null` bila
     * shiftnya tidak bisa dipastikan: tanpa ID itu, tunainya bisa tercatat di shift lain.
     */
    private suspend fun DebtPayment.withReceivingShift(): DebtPayment? {
        val read = readShift?.takeIf { method == PiutangPaymentMethod.TUNAI.apiValue } ?: return this
        return openShiftId(read)?.let { copy(cashSessionId = it) }
    }

    private suspend fun openShiftId(read: suspend () -> CashierShift): String? {
        shiftJob?.cancel()
        val shift = readSafely(read)
        showShift(shift)
        return (shift as? CashierShift.Open)?.serverId
    }

    private fun PiutangBayarUiState.toPayment() = DebtPayment(
        type = DebtPaymentType.RECEIVABLE,
        partyId = customerId,
        amount = enteredAmount,
        method = method.apiValue,
        reference = if (method == TagihanPaymentMethod.TUNAI) "" else reference.trim(),
        notes = notes.trim(),
        noteIds = invoices.filter { it.id in selectedIds }.map { it.id }.sorted(),
    )

    private suspend fun post(payment: DebtPayment, idempotencyKey: String): RepositoryResult<ReceivablePaymentReceipt> =
        receivableRepository.createBatchReceivablePayment(
            CreateBatchReceivablePaymentCommand(
                customerId = payment.partyId,
                amount = BigDecimal.valueOf(payment.amount),
                method = payment.method,
                reference = payment.reference.takeIf(String::isNotBlank),
                notes = payment.notes.takeIf(String::isNotBlank),
                receivableIds = payment.noteIds,
                idempotencyKey = idempotencyKey,
                // Server menolak shift dari pemilik sebelum mencari kuncinya, jadi nasib catatan kasir tidak akan terjawab.
                cashSessionId = payment.cashSessionId.takeIf { readShift != null },
            )
        )

    fun setOnlineForTesting(online: Boolean) {
        _uiState.update { it.copy(isOnline = online) }
    }

    companion object {
        private const val SELECTED = "nota"
        private const val AMOUNT = "jumlah"
        private const val IS_PINNED = "lunasi-semua"
        private const val METHOD = "metode"
        private const val REFERENCE = "referensi"
        private const val NOTES = "catatan"
        private const val RECORDED = "tersimpan"
        private const val KNOWN_REMAINING = "sisa"

        fun factory(
            customerId: String,
            initialReceivableId: String?,
            receivableRepository: ReceivableRepository,
            customerRepository: CustomerRepository?,
            offlineStatusRepository: OfflineStatusRepository?,
            pendingSubmissionStore: PendingSubmissionStore?,
            onCashReceived: () -> Unit,
            today: () -> LocalDate,
            readShift: (suspend () -> CashierShift)?,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                PiutangBayarViewModel(
                    customerId = customerId,
                    initialReceivableId = initialReceivableId,
                    receivableRepository = receivableRepository,
                    customerRepository = customerRepository,
                    offlineStatusRepository = offlineStatusRepository,
                    pendingSubmissionStore = pendingSubmissionStore,
                    onCashReceived = onCashReceived,
                    todayProvider = today,
                    savedState = createSavedStateHandle(),
                    readShift = readShift,
                )
            }
        }
    }
}
