package id.dagara.app.ui.hutang

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.BatchSupplierPaymentReceipt
import id.dagara.app.data.model.CreateBatchSupplierPaymentCommand
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.data.payments.DebtPayment
import id.dagara.app.data.payments.DebtPaymentResult
import id.dagara.app.data.payments.DebtPaymentSubmitter
import id.dagara.app.data.payments.DebtPaymentType
import id.dagara.app.data.payments.UncertainDebtPayment
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.getAllPayables
import id.dagara.app.data.repository.loadFailureText
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.FifoAllocationPreview
import id.dagara.app.ui.keuangan.shared.computeFifoAllocationPreview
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
data class HutangBayarUiState(
    val supplierId: String = "",
    val supplierName: String = "",
    val totalSupplierRemaining: Long = 0L,
    val invoices: List<SupplierPayable> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val amountDigits: String = "",
    val isFullAmountPinned: Boolean = true,
    val method: HutangPaymentMethod = HutangPaymentMethod.TUNAI,
    val reference: String = "",
    val notes: String = "",
    val isOnline: Boolean = true,
    val loading: Boolean = true,
    val loadError: String? = null,
    val isSubmitting: Boolean = false,
    /** Pembayaran yang tampil sudah dikirim dan hasilnya belum pasti, jadi isinya terkunci. */
    val isUncertain: Boolean = false,
    val submitError: String? = null,
    /** Pembayaran sebelumnya tidak bisa dipastikan dari sini, jadi riwayatnya harus dilihat sebelum mencatat lagi. */
    val historyNotice: String? = null,
    val lastReceipt: BatchSupplierPaymentReceipt? = null,
    val today: LocalDate = LocalDate.now(),
) {
    val enteredAmount: Long
        get() = amountDigits.toLongOrNull() ?: 0L

    val preview: FifoAllocationPreview
        get() = computeFifoAllocationPreview(
            unpaidSorted = invoices.map { it.toFifoNoteInput() },
            selectedIds = selectedIds,
            enteredAmount = enteredAmount,
            today = today,
        )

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
 * ViewModel halaman Bayar hutang.
 *
 * - Memakai `POST /api/v1/purchasing/supplier-payments/batch` (FIFO di server).
 * - Pratinjau alokasi di klien hanya untuk tampilan; hasil akhir dari respons server.
 * - Wajib online; bila offline tombol Simpan nonaktif dan pesan jelas tampil.
 * - Hasil yang belum pasti mengunci isian sampai "Periksa lagi" memastikannya, juga setelah aplikasi dibuka ulang
 *   ([DebtPaymentSubmitter]); guard `isSubmitting` mencegah request ganda saat tombol ditekan dua kali.
 */
class HutangBayarViewModel(
    private val supplierId: String,
    private val initialPayableId: String? = null,
    private val purchasingRepository: PurchasingRepository,
    private val offlineStatusRepository: OfflineStatusRepository? = null,
    private val pendingSubmissionStore: PendingSubmissionStore? = null,
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val keyGenerator: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HutangBayarUiState(
            supplierId = supplierId,
            isOnline = offlineStatusRepository?.isOnline() ?: true,
            today = todayProvider(),
        )
    )
    val uiState: StateFlow<HutangBayarUiState> = _uiState.asStateFlow()

    private val submitter = DebtPaymentSubmitter(
        type = DebtPaymentType.SUPPLIER,
        partyId = supplierId,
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
            _uiState.update { it.copy(loading = true, loadError = null) }
            try {
                val result = purchasingRepository.getAllPayables(supplierId)
                val collected = (result as? RepositoryResult.Success)?.data?.rows
                if (collected == null) {
                    _uiState.update { it.copy(loading = false, loadError = result.loadFailureText()) }
                    return@launch
                }
                val unpaid = sortPayablesFifo(collected)
                var supName = unpaid.firstOrNull()?.supplierName
                    ?: collected.firstOrNull()?.supplierName.orEmpty()
                if (supName.isBlank()) {
                    when (val res = purchasingRepository.getSupplierById(supplierId)) {
                        is RepositoryResult.Success -> supName = res.data.name
                        else -> Unit
                    }
                }
                val initialSelected = when {
                    !initialPayableId.isNullOrBlank() && unpaid.any { it.id == initialPayableId } ->
                        setOf(initialPayableId)
                    else -> unpaid.map { it.id }.toSet()
                }
                val totalSelected = unpaid.filter { it.id in initialSelected }
                    .sumOf { it.remainingAmount.toLong().coerceAtLeast(0L) }
                val totalSupplier = unpaid.sumOf { it.remainingAmount.toLong().coerceAtLeast(0L) }

                _uiState.update {
                    it.copy(
                        supplierName = supName.ifBlank { "Supplier" },
                        totalSupplierRemaining = totalSupplier,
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
    private fun edit(change: (HutangBayarUiState) -> HutangBayarUiState) {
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

    fun onMethodChanged(method: HutangPaymentMethod) {
        edit { it.copy(method = method, submitError = null) }
    }

    fun onReferenceChanged(reference: String) {
        edit { it.copy(reference = reference.take(80), submitError = null) }
    }

    fun onNotesChanged(notes: String) {
        edit { it.copy(notes = notes.take(80), submitError = null) }
    }

    fun toggleInvoice(payableId: String) {
        edit { current ->
            val next = if (payableId in current.selectedIds) {
                current.selectedIds - payableId
            } else {
                current.selectedIds + payableId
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

    fun submit(onSuccess: (BatchSupplierPaymentReceipt) -> Unit = {}) {
        val current = _uiState.value
        if (current.isSubmitting) return
        if (!current.isOnline) {
            _uiState.update {
                it.copy(submitError = "Bayar hutang butuh internet. Sambungkan dulu, lalu coba lagi.")
            }
            return
        }
        val err = current.validationError
        if (err != null) {
            _uiState.update { it.copy(submitError = err) }
            return
        }

        val sent = uncertain.takeIf { current.isUncertain }
        _uiState.update { it.copy(isSubmitting = true, submitError = null, historyNotice = null) }
        viewModelScope.launch {
            when (val result = if (sent != null) submitter.checkAgain(sent) else submitter.send(current.toPayment())) {
                is DebtPaymentResult.Saved -> {
                    _uiState.update {
                        it.copy(isSubmitting = false, isUncertain = false, submitError = null, lastReceipt = result.receipt)
                    }
                    onSuccess(result.receipt)
                }
                is DebtPaymentResult.Refused -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            isUncertain = false,
                            submitError = result.message.takeUnless { result.needsHistory },
                            historyNotice = result.message.takeIf { result.needsHistory },
                        )
                    }
                    // Sisa tagihan bisa sudah berubah sejak kiriman yang lama.
                    if (sent != null || result.needsHistory) loadInvoices(keepForm = true)
                }
                // Hanya untuk cicilan pelanggan; bayar hutang tidak membawa shift.
                is DebtPaymentResult.ShiftClosedTooLong -> lock(result.sent, result.message)
                is DebtPaymentResult.Uncertain -> lock(
                    sent = result.sent,
                    message = result.message ?: "Belum pasti tercatat. Periksa lagi sebentar lagi.".takeIf { sent != null },
                )
            }
        }
    }

    private fun HutangBayarUiState.toPayment() = DebtPayment(
        type = DebtPaymentType.SUPPLIER,
        partyId = supplierId,
        amount = enteredAmount,
        method = method.apiValue,
        reference = if (method == TagihanPaymentMethod.TUNAI) "" else reference.trim(),
        notes = notes.trim(),
        noteIds = invoices.filter { it.id in selectedIds }.map { it.id }.sorted(),
    )

    private suspend fun post(payment: DebtPayment, idempotencyKey: String): RepositoryResult<BatchSupplierPaymentReceipt> =
        purchasingRepository.createBatchSupplierPayment(
            CreateBatchSupplierPaymentCommand(
                supplierId = payment.partyId,
                amount = BigDecimal.valueOf(payment.amount),
                method = payment.method,
                reference = payment.reference.takeIf(String::isNotBlank),
                notes = payment.notes.takeIf(String::isNotBlank),
                payableIds = payment.noteIds,
                idempotencyKey = idempotencyKey,
            )
        )

    fun setOnlineForTesting(online: Boolean) {
        _uiState.update { it.copy(isOnline = online) }
    }

    companion object {
        fun factory(
            supplierId: String,
            initialPayableId: String?,
            purchasingRepository: PurchasingRepository,
            offlineStatusRepository: OfflineStatusRepository?,
            pendingSubmissionStore: PendingSubmissionStore?,
            today: () -> LocalDate,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HutangBayarViewModel(
                    supplierId = supplierId,
                    initialPayableId = initialPayableId,
                    purchasingRepository = purchasingRepository,
                    offlineStatusRepository = offlineStatusRepository,
                    pendingSubmissionStore = pendingSubmissionStore,
                    todayProvider = today,
                ) as T
        }
    }
}
