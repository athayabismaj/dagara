package id.dagara.app.ui.piutang

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.CreateBatchReceivablePaymentCommand
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.ReceivablePaymentReceipt
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.ui.common.SubmissionIdempotencyTracker
import id.dagara.app.ui.keuangan.formatRupiahFull
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
internal data class PiutangBatchPaymentIntent(
    val customerId: String,
    val amount: Long,
    val method: String,
    val reference: String,
    val notes: String,
    val receivableIds: List<String>,
)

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
            selectedIds.isEmpty() -> "Pilih minimal satu nota."
            enteredAmount <= 0L -> "Isi jumlah yang dibayar."
            enteredAmount > preview.totalSelectedRemaining ->
                "Jumlah lebih besar dari total nota terpilih, ${formatRupiahFull(preview.totalSelectedRemaining)}."
            else -> null
        }

    val canSubmit: Boolean
        get() = !loading && !isSubmitting && isOnline && validationError == null
}

/**
 * ViewModel halaman Bayar piutang.
 *
 * - Memakai `POST /api/v1/receivable-payments/batch` (FIFO di server).
 * - Pratinjau alokasi di klien hanya untuk tampilan; hasil akhir dari respons server.
 * - Wajib online; bila offline tombol Simpan nonaktif dan pesan jelas tampil.
 * - Idempotensi memakai `SubmissionIdempotencyTracker` + `PendingSubmissionStore`; guard `isSubmitting`
 *   mencegah request ganda saat tombol ditekan dua kali.
 */
class PiutangBayarViewModel(
    private val customerId: String,
    private val initialReceivableId: String? = null,
    private val receivableRepository: ReceivableRepository,
    private val customerRepository: CustomerRepository? = null,
    private val offlineStatusRepository: OfflineStatusRepository? = null,
    private val pendingSubmissionStore: PendingSubmissionStore? = null,
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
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

    private val idempotencyTracker = SubmissionIdempotencyTracker(
        prefix = "rcv-batch",
        keyGenerator = keyGenerator,
        store = pendingSubmissionStore,
        scope = "${PendingSubmissionScopes.receivablePayment(customerId)}:batch",
        intentSerializer = PiutangBatchPaymentIntent.serializer(),
    )

    init {
        observeConnectivity()
        viewModelScope.launch {
            idempotencyTracker.restore()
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

    fun loadInvoices() {
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, loadError = null) }
            try {
                val collected = mutableListOf<Receivable>()
                var page = 1
                var totalPages = 1
                var err: String? = null
                while (page <= totalPages && page <= MAX_AUTO_PAGES) {
                    when (
                        val result = receivableRepository.getReceivables(
                            page = page,
                            limit = PAGE_LIMIT,
                            customerId = customerId,
                        )
                    ) {
                        is RepositoryResult.Success -> {
                            collected.addAll(result.data.data)
                            totalPages = result.data.totalPages.coerceAtLeast(1)
                            if (result.data.data.isEmpty()) break
                            page++
                        }
                        is RepositoryResult.Error -> {
                            err = result.message
                            break
                        }
                        is RepositoryResult.Exception -> {
                            err = "Koneksi ke server gagal."
                            break
                        }
                    }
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
                        selectedIds = initialSelected,
                        amountDigits = if (totalSelected > 0L) totalSelected.toString() else "",
                        isFullAmountPinned = true,
                        loading = false,
                        loadError = if (unpaid.isEmpty()) err else null,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    fun onAmountChanged(raw: String) {
        val digits = raw.filter { it.isDigit() }.trimStart('0')
        _uiState.update {
            it.copy(
                amountDigits = digits,
                isFullAmountPinned = false,
                submitError = null,
            )
        }
    }

    fun selectPresetFull() {
        val current = _uiState.value
        val total = current.preview.totalSelectedRemaining
        _uiState.update {
            it.copy(
                amountDigits = if (total > 0L) total.toString() else "",
                isFullAmountPinned = true,
                submitError = null,
            )
        }
    }

    fun selectPresetOverdue() {
        val current = _uiState.value
        val overdue = current.preview.overdueSelectedRemaining
        if (overdue <= 0L) return
        _uiState.update {
            it.copy(
                amountDigits = overdue.toString(),
                isFullAmountPinned = false,
                submitError = null,
            )
        }
    }

    fun onMethodChanged(method: PiutangPaymentMethod) {
        _uiState.update { it.copy(method = method, submitError = null) }
    }

    fun onReferenceChanged(reference: String) {
        _uiState.update { it.copy(reference = reference.take(80), submitError = null) }
    }

    fun onNotesChanged(notes: String) {
        _uiState.update { it.copy(notes = notes.take(80), submitError = null) }
    }

    fun toggleInvoice(receivableId: String) {
        _uiState.update { current ->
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
        _uiState.update { current ->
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

        val amount = current.enteredAmount
        val methodApi = current.method.apiValue
        val cleanRef = if (current.method == PiutangPaymentMethod.TUNAI) "" else current.reference.trim()
        val cleanNotes = current.notes.trim()
        val sortedIds = current.invoices.filter { it.id in current.selectedIds }.map { it.id }.sorted()

        val intent = PiutangBatchPaymentIntent(
            customerId = customerId,
            amount = amount,
            method = methodApi,
            reference = cleanRef,
            notes = cleanNotes,
            receivableIds = sortedIds,
        )

        _uiState.update { it.copy(isSubmitting = true, submitError = null) }
        viewModelScope.launch {
            try {
                val idempotencyKey = idempotencyTracker.resolveKeyForSubmission(intent)
                if (idempotencyKey == null) {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            submitError = "Gagal menyiapkan permintaan pembayaran. Coba lagi.",
                        )
                    }
                    return@launch
                }
                val result = receivableRepository.createBatchReceivablePayment(
                    CreateBatchReceivablePaymentCommand(
                        customerId = customerId,
                        amount = BigDecimal.valueOf(amount),
                        method = methodApi,
                        reference = cleanRef.takeIf(String::isNotBlank),
                        notes = cleanNotes.takeIf(String::isNotBlank),
                        receivableIds = sortedIds,
                        idempotencyKey = idempotencyKey,
                    )
                )
                when (result) {
                    is RepositoryResult.Success -> {
                        idempotencyTracker.onSuccessAndPersist()
                        if (methodApi == PiutangPaymentMethod.TUNAI.apiValue) onCashReceived()
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                submitError = null,
                                lastReceipt = result.data,
                            )
                        }
                        onSuccess(result.data)
                    }
                    is RepositoryResult.Error -> {
                        idempotencyTracker.onErrorAndPersist(result.code, result.message)
                        _uiState.update {
                            it.copy(isSubmitting = false, submitError = result.message)
                        }
                    }
                    is RepositoryResult.Exception -> {
                        idempotencyTracker.onExceptionAndPersist()
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                submitError = "Koneksi ke server gagal. Periksa jaringan lalu coba lagi.",
                            )
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
        }
    }

    fun setOnlineForTesting(online: Boolean) {
        _uiState.update { it.copy(isOnline = online) }
    }

    companion object {
        private const val PAGE_LIMIT = 100
        private const val MAX_AUTO_PAGES = 10

        fun factory(
            customerId: String,
            initialReceivableId: String?,
            receivableRepository: ReceivableRepository,
            customerRepository: CustomerRepository?,
            offlineStatusRepository: OfflineStatusRepository?,
            pendingSubmissionStore: PendingSubmissionStore?,
            onCashReceived: () -> Unit,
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
                ) as T
        }
    }
}
