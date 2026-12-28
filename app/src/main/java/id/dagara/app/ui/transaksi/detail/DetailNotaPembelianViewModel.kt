package id.dagara.app.ui.transaksi.detail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.common.viewModelFactory
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
internal data class DetailNotaPembelianUiState(
    val purchase: PurchaseDetail? = null,
    val payableId: String? = null,
    val status: String? = null,
    val remainingAmount: BigDecimal = BigDecimal.ZERO,
    val dueDate: String? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val today: LocalDate = LocalDate.now(ZoneId.of("Asia/Jakarta")),
) {
    val isVoided: Boolean get() = purchase?.isVoided == true

    /** Nota batal tidak punya hutang lagi, apa pun sisa yang masih tercatat di jawaban lama. */
    val isUnpaid: Boolean get() = !isVoided && remainingAmount > BigDecimal.ZERO
}

internal class DetailNotaPembelianViewModel(
    private val purchasingRepository: PurchasingRepository,
    private val purchaseId: String,
    private val todayProvider: () -> LocalDate = { LocalDate.now(ZoneId.of("Asia/Jakarta")) },
) : ViewModel() {

    private val _uiState = MutableStateFlow(DetailNotaPembelianUiState(today = todayProvider()))
    val uiState: StateFlow<DetailNotaPembelianUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var loadGeneration = 0L

    init {
        loadDetail()
    }

    /** Kembali dari layar lain (bayar hutang, catat ulang): isi nota ikut segar. */
    fun refreshOnResume() {
        loadDetail()
    }

    /** Jawaban pembatalan langsung ditampilkan tanpa menunggu muat ulang. */
    fun showVoided(voided: PurchaseDetail) {
        loadJob?.cancel()
        ++loadGeneration
        _uiState.update {
            it.copy(
                purchase = if (voided.items.isEmpty()) voided.copy(items = it.purchase?.items.orEmpty()) else voided,
                payableId = null,
                status = voided.status,
                remainingAmount = BigDecimal.ZERO,
                dueDate = null,
                isLoading = false,
                errorMessage = null,
            )
        }
    }

    fun loadDetail() {
        val today = todayProvider()
        loadJob?.cancel()
        val gen = ++loadGeneration
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, today = today) }
            val res = purchasingRepository.getPurchaseById(purchaseId)
            if (gen != loadGeneration) return@launch
            when (res) {
                is RepositoryResult.Success -> {
                    val detail = res.data
                    var payableId = detail.payableId
                    var status = detail.status ?: detail.payableStatus
                    var remaining = detail.remainingAmount ?: detail.payableRemaining
                    var dueDate = detail.dueDate

                    // Fallback aman bila server lama belum mengembalikan payable summary lengkap.
                    if (!detail.isVoided && payableId == null && remaining == null) {
                        val payablesRes = purchasingRepository.getPayables(
                            page = 1,
                            limit = 50,
                            supplierId = detail.supplierId,
                        )
                        if (gen != loadGeneration) return@launch
                        if (payablesRes is RepositoryResult.Success) {
                            val match = payablesRes.data.data.firstOrNull {
                                it.purchaseId == detail.id ||
                                    (detail.purchaseNumber.isNotBlank() && it.purchaseNumber == detail.purchaseNumber)
                            }
                            if (match != null) {
                                payableId = match.id
                                status = match.status
                                remaining = match.remainingAmount
                                dueDate = match.dueDate.takeIf(String::isNotBlank)
                            }
                        }
                    }

                    val safeTotal = detail.total.coerceAtLeast(BigDecimal.ZERO)
                    val resolvedRemaining = (remaining ?: BigDecimal.ZERO).coerceIn(BigDecimal.ZERO, safeTotal)
                    if (gen != loadGeneration) return@launch
                    _uiState.update {
                        it.copy(
                            purchase = detail,
                            payableId = payableId,
                            status = status,
                            remainingAmount = resolvedRemaining,
                            dueDate = dueDate,
                            isLoading = false,
                            errorMessage = null,
                        )
                    }
                }
                is RepositoryResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = res.message)
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = "Detail nota pembelian gagal dimuat.")
                }
            }
        }
    }

    companion object {
        fun factory(
            purchasingRepository: PurchasingRepository,
            purchaseId: String,
            todayProvider: () -> LocalDate = { LocalDate.now(ZoneId.of("Asia/Jakarta")) },
        ): ViewModelProvider.Factory = viewModelFactory {
            DetailNotaPembelianViewModel(
                purchasingRepository = purchasingRepository,
                purchaseId = purchaseId,
                todayProvider = todayProvider,
            )
        }
    }
}
