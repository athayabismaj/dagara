package id.dagara.app.ui.kasir.keranjang

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.CreateManagerApprovalCommand
import id.dagara.app.data.model.ManagerApprovalContext
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.repository.ApproverOption
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.data.validation.CredentialValidator
import id.dagara.app.ui.common.viewModelFactory
import id.dagara.app.ui.managerapproval.grantProblem
import id.dagara.app.ui.managerapproval.managerApprovalErrorMessage
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class PersetujuanPemilikUiState(
    /** `null` selama daftarnya dimuat. */
    val owners: List<ApproverOption>? = null,
    /** Daftar pemilik gagal dimuat karena internet atau server. */
    val isUnreachable: Boolean = false,
    val ownerId: String? = null,
    val pin: String = "",
    val isSubmitting: Boolean = false,
    val error: String? = null,
    /** Sisa detik sebelum pemilik ini bisa mencoba PIN lagi, menurut server. */
    val lockedSeconds: Long = 0,
    val grant: ManagerApprovalGrant? = null,
) {
    val canSubmit: Boolean
        get() = ownerId != null && !isSubmitting && lockedSeconds == 0L && CredentialValidator.isValidPin(pin)
}

/** PIN pemilik untuk satu tindakan kasir: diskon di atas batas, pembatalan, atau refund. PIN hanya di memori dan dikosongkan setelah kirim, gagal, atau batal. */
internal class PersetujuanPemilikViewModel(
    private val context: ManagerApprovalContext,
    private val repository: ManagerApprovalRepository,
    private val elapsedMillis: () -> Long = SystemClock::elapsedRealtime,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PersetujuanPemilikUiState())
    val uiState: StateFlow<PersetujuanPemilikUiState> = _uiState.asStateFlow()

    /** Kunci dari server berlaku per pemilik, jadi pemilik lain tetap bisa dipilih. */
    private val lockedUntil = mutableMapOf<String, Long>()
    private var countdown: Job? = null

    init {
        loadOwners()
    }

    fun loadOwners() {
        _uiState.update { it.copy(owners = null, isUnreachable = false, error = null) }
        viewModelScope.launch {
            when (val result = repository.approvers()) {
                is NetworkResult.Success ->
                    _uiState.update { it.copy(owners = result.data, ownerId = result.data.singleOrNull()?.membershipId) }
                is NetworkResult.Error -> _uiState.update { it.copy(isUnreachable = true) }
                is NetworkResult.Exception -> _uiState.update { it.copy(isUnreachable = true) }
            }
        }
    }

    fun selectOwner(membershipId: String) {
        if (_uiState.value.isSubmitting) return
        _uiState.update { it.copy(ownerId = membershipId, pin = "", error = null) }
        showLock()
    }

    fun onPinChanged(value: String) {
        if (_uiState.value.isSubmitting) return
        _uiState.update { it.copy(pin = value.filter(Char::isDigit).take(CredentialValidator.PIN_MAX_LENGTH), error = null) }
    }

    /** [onAnswer] menerima persetujuannya, atau `null` bila ditolak atau tidak jadi dikirim. */
    fun submit(onAnswer: (ManagerApprovalGrant?) -> Unit = {}) {
        val state = _uiState.value
        val owner = state.owners?.firstOrNull { it.membershipId == state.ownerId }
        if (owner == null || !state.canSubmit) return onAnswer(null)
        val command = CreateManagerApprovalCommand(
            action = context.action,
            resourceType = context.resourceType,
            resourceId = context.resourceId,
            approverUsername = owner.name,
            approverPin = state.pin,
            approverMembershipId = owner.membershipId,
        )
        _uiState.update { it.copy(pin = "", isSubmitting = true, error = null, grant = null) }
        viewModelScope.launch {
            when (val result = repository.createApproval(command)) {
                is NetworkResult.Success -> {
                    val problem = result.data.grantProblem(context)
                    _uiState.update { it.copy(isSubmitting = false, error = problem, grant = result.data.data.takeIf { problem == null }) }
                }
                is NetworkResult.Error -> showRefusal(owner.membershipId, result)
                is NetworkResult.Exception -> fail("Butuh internet untuk memeriksa PIN pemilik.")
            }
            onAnswer(_uiState.value.grant)
        }
    }

    fun clearPin() = _uiState.update { it.copy(pin = "") }

    /** Lembarnya ditutup: yang tersisa hanya daftar pemilik dan hitung mundur kuncinya. */
    fun reset() = _uiState.update { it.copy(pin = "", error = null, grant = null) }

    private fun showRefusal(membershipId: String, refusal: NetworkResult.Error) {
        val seconds = refusal.retryAfterSeconds?.takeIf { it > 0 }
        if (seconds != null) {
            lockedUntil[membershipId] = elapsedMillis() + seconds * MILLIS
            fail(null)
            return showLock()
        }
        fail(if (refusal.code == "MANAGER_APPROVAL_INVALID") "PIN salah. Coba lagi." else managerApprovalErrorMessage(refusal.code, refusal.message))
    }

    private fun fail(message: String?) = _uiState.update { it.copy(isSubmitting = false, pin = "", error = message) }

    private fun showLock() {
        countdown?.cancel()
        countdown = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            do {
                val left = lockedUntil[_uiState.value.ownerId]?.minus(elapsedMillis())?.coerceAtLeast(0) ?: 0
                _uiState.update { it.copy(lockedSeconds = (left + MILLIS - 1) / MILLIS) }
                if (left > 0) delay(MILLIS)
            } while (left > 0)
        }
    }

    companion object {
        private const val MILLIS = 1_000L

        fun factory(context: ManagerApprovalContext, repository: ManagerApprovalRepository) =
            viewModelFactory { PersetujuanPemilikViewModel(context, repository) }
    }
}
