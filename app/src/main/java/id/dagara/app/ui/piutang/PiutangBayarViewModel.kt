package id.dagara.app.ui.piutang

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.CreateBatchReceivablePaymentCommand
import id.dagara.app.data.model.Receivable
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
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.TagihanPaymentMethod
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class PiutangBayarUiState(
    val customerId: String = "",
    val customerName: String = "",
    val totalCustomerRemaining: Long = 0L,
    val invoices: List<Receivable> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val amountDigits: String = "",
    val isFullAmountPinned: Boolean = true,
    val method: PiutangPaymentMethod = PiutangPaymentMethod.TUNAI,
    val reference: String = "",
    val notes: String = "",
    val isOnline: Boolean = true,
    val loading: Boolean = true,
    val loadError: String? = null,
    val isSubmitting: Boolean = false,
    /** Pembayaran yang tampil sudah dikirim dan hasilnya belum pasti, jadi isinya terkunci. */
    val isUncertain: Boolean = false,
    val submitError: String? = null,
    val lastReceipt: ReceivablePaymentReceipt? = null,
    val today: LocalDate = LocalDate.now(),
) {
    val enteredAmount: Long
        get() = amountDigits.toLongOrNull() ?: 0L

    val preview: FifoAllocationPreview
        get() = computeFifoAllocationPreview(invoices, selectedIds, enteredAmount, today)

    val validationError: String?
        get() = when {
            isUncertain -> null
            selectedIds.isEmpty() -> "Pilih minimal satu nota."
            enteredAmount <= 0L -> "Isi jumlah yang dibayar."
            enteredAmount > preview.totalSelectedRemaining ->
                "Jumlah lebih besar dari total nota terpilih, ${formatRupiahFull(preview.totalSelectedRemaining)}."
            else -> null
        }

    val canSubmit: Boolean
        get() = !isSubmitting && isOnline && (isUncertain || (!loading && validationError == null))

    internal val isLocked: Boolean
        get() = isUncertain || isSubmitting
}

/**
 * ViewModel halaman Bayar piutang.
 *
 * - Memakai `POST /api/v1/receivable-payments/batch` (FIFO di server).
 * - Pratinjau alokasi di klien hanya untuk tampilan; hasil akhir dari respons server.
 * - Wajib online; bila offline tombol Simpan nonaktif dan pesan jelas tampil.
 * - Hasil yang belum pasti mengunci isian sampai "Periksa lagi" memastikannya, juga setelah aplikasi dibuka ulang
 *   ([DebtPaymentSubmitter]); guard `isSubmitting` mencegah request ganda saat tombol ditekan dua kali.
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
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PiutangBayarUiState(
            customerId = customerId,
            isOnline = offlineStatusRepository?.isOnline() ?: true,
            today = todayProvider(),
        )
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

    init {
        observeConnectivity()
        viewModelScope.launch {
            if (submitter.dropUnreadable()) {
                _uiState.update {
                    it.copy(submitError = "Isi pembayaran sebelumnya tidak terbaca. Lihat tab Pembayaran dulu sebelum mencatat lagi.")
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
                _uiState.update { it.copy(isOnline = status.isOnline) }
            }
        }
    }

    /** Menampilkan isi yang sudah dikirim, bukan yang terakhir diketik. */
    private fun lock(sent: UncertainDebtPayment, message: String?) {
        val payment = sent.payment
        uncertain = sent
        _uiState.update {
            it.copy(
                isUncertain = true,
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

    fun loadInvoices() = loadInvoices(keepForm = false)

    private fun loadInvoices(keepForm: Boolean) {
        viewModelScope.launch {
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
                val totalSelected = unpaid.filter { it.id in initialSelected }
                    .sumOf { it.remainingAmount.toLong().coerceAtLeast(0L) }
                val totalCustomer = unpaid.sumOf { it.remainingAmount.toLong().coerceAtLeast(0L) }

                _uiState.update {
                    it.copy(
                        customerName = custName.ifBlank { "Pelanggan" },
                        totalCustomerRemaining = totalCustomer,
                        invoices = unpaid,
                        selectedIds = when {
                            it.isUncertain -> it.selectedIds
                            keepForm -> it.selectedIds.intersect(unpaid.map { note -> note.id }.toSet())
                            else -> initialSelected
                        },
                        amountDigits = when {
                            it.isUncertain || keepForm -> it.amountDigits
                            totalSelected > 0L -> totalSelected.toString()
                            else -> ""
                        },
                        isFullAmountPinned = !it.isUncertain && !keepForm,
                        loading = false,
                        loadError = null,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    /** Satu-satunya jalan mengubah isian, supaya kiriman yang belum pasti tidak bisa berubah. */
    private fun edit(change: (PiutangBayarUiState) -> PiutangBayarUiState) {
        _uiState.update { if (it.isLocked) it else change(it) }
    }

    fun onAmountChanged(raw: String) {
        val digits = raw.filter { it.isDigit() }.trimStart('0')
        edit {
            it.copy(
                amountDigits = digits,
                isFullAmountPinned = false,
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
        if (current.isSubmitting) return
        if (!current.isOnline) {
            _uiState.update {
                it.copy(submitError = "Pembayaran piutang memerlukan koneksi internet.")
            }
            return
        }
        val err = current.validationError
        if (err != null) {
            _uiState.update { it.copy(submitError = err) }
            return
        }

        val sent = uncertain.takeIf { current.isUncertain }
        _uiState.update { it.copy(isSubmitting = true, submitError = null) }
        viewModelScope.launch {
            when (val result = if (sent != null) submitter.checkAgain(sent) else submitter.send(current.toPayment())) {
                is DebtPaymentResult.Saved -> {
                    if (result.payment.method == PiutangPaymentMethod.TUNAI.apiValue) onCashReceived()
                    _uiState.update {
                        it.copy(isSubmitting = false, isUncertain = false, submitError = null, lastReceipt = result.receipt)
                    }
                    onSuccess(result.receipt)
                }
                is DebtPaymentResult.Refused -> {
                    _uiState.update { it.copy(isSubmitting = false, isUncertain = false, submitError = result.message) }
                    // Sisa tagihan bisa sudah berubah sejak kiriman yang lama.
                    if (sent != null) loadInvoices(keepForm = true)
                }
                is DebtPaymentResult.Uncertain -> lock(
                    sent = result.sent,
                    message = result.message ?: "Server belum memberi jawaban pasti. Coba lagi sebentar lagi.".takeIf { sent != null },
                )
            }
        }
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
            )
        )

    fun setOnlineForTesting(online: Boolean) {
        _uiState.update { it.copy(isOnline = online) }
    }

    companion object {
        fun factory(
            customerId: String,
            initialReceivableId: String?,
            receivableRepository: ReceivableRepository,
            customerRepository: CustomerRepository?,
            offlineStatusRepository: OfflineStatusRepository?,
            pendingSubmissionStore: PendingSubmissionStore?,
            onCashReceived: () -> Unit,
            today: () -> LocalDate,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                PiutangBayarViewModel(
                    customerId = customerId,
                    initialReceivableId = initialReceivableId,
                    receivableRepository = receivableRepository,
                    customerRepository = customerRepository,
                    offlineStatusRepository = offlineStatusRepository,
                    pendingSubmissionStore = pendingSubmissionStore,
                    onCashReceived = onCashReceived,
                    todayProvider = today,
                ) as T
        }
    }
}
