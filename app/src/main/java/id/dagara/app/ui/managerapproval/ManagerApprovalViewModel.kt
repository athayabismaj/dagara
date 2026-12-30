package id.dagara.app.ui.managerapproval

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.CreateManagerApprovalCommand
import id.dagara.app.data.model.ManagerApprovalContext
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.ManagerApprovalStatus
import id.dagara.app.data.remote.ApiResponse
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.data.validation.CredentialValidator
import id.dagara.app.ui.common.viewModelFactory
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ManagerApprovalUiPhase {
    IDLE,
    SUBMITTING,
    SUCCESS,
    ERROR,
}

data class ManagerApprovalUiState(
    val approverUsername: String = "",
    val approverPin: String = "",
    val phase: ManagerApprovalUiPhase = ManagerApprovalUiPhase.IDLE,
    val errorMessage: String? = null,
    val grant: ManagerApprovalGrant? = null,
)

internal class ManagerApprovalSubmissionGuard {
    private val submitting = AtomicBoolean(false)

    fun tryStart(): Boolean = submitting.compareAndSet(false, true)
    fun finish() = submitting.set(false)
}

class ManagerApprovalViewModel internal constructor(
    private val context: ManagerApprovalContext,
    private val repository: ManagerApprovalRepository,
    private val submissionGuard: ManagerApprovalSubmissionGuard = ManagerApprovalSubmissionGuard(),
) : ViewModel() {
    private val _uiState = MutableStateFlow(ManagerApprovalUiState())
    val uiState: StateFlow<ManagerApprovalUiState> = _uiState.asStateFlow()

    fun onUsernameChanged(value: String) {
        if (_uiState.value.phase == ManagerApprovalUiPhase.SUBMITTING) return
        _uiState.update {
            it.copy(
                approverUsername = value.take(80),
                errorMessage = null,
                phase = ManagerApprovalUiPhase.IDLE,
            )
        }
    }

    fun onPinChanged(value: String) {
        if (_uiState.value.phase == ManagerApprovalUiPhase.SUBMITTING) return
        _uiState.update {
            it.copy(
                approverPin = value.filter(Char::isDigit).take(6),
                errorMessage = null,
                phase = ManagerApprovalUiPhase.IDLE,
            )
        }
    }

    fun submit(): Boolean {
        if (!submissionGuard.tryStart()) return false

        val current = _uiState.value
        val validationError = validateManagerApprovalInput(
            username = current.approverUsername,
            pin = current.approverPin,
        )
        if (validationError != null) {
            submissionGuard.finish()
            _uiState.update {
                it.copy(phase = ManagerApprovalUiPhase.ERROR, errorMessage = validationError)
            }
            return false
        }

        val command = CreateManagerApprovalCommand(
            action = context.action,
            resourceType = context.resourceType,
            resourceId = context.resourceId,
            approverUsername = current.approverUsername.trim(),
            approverPin = current.approverPin,
        )

        // Credential hanya hidup pada command request di memory dan langsung dihapus dari UI state.
        _uiState.update {
            it.copy(
                approverPin = "",
                phase = ManagerApprovalUiPhase.SUBMITTING,
                errorMessage = null,
                grant = null,
            )
        }

        viewModelScope.launch {
            try {
                when (val result = repository.createApproval(command)) {
                    is NetworkResult.Success -> handleSuccess(result.data)
                    is NetworkResult.Error -> setError(
                        managerApprovalErrorMessage(
                            code = result.code,
                            fallback = result.message,
                            retryAfterSeconds = result.retryAfterSeconds,
                        )
                    )
                    is NetworkResult.Exception -> setError("Persetujuan belum berhasil. Periksa internet, lalu coba lagi.")
                }
            } finally {
                submissionGuard.finish()
            }
        }
        return true
    }

    fun acknowledgeSuccess() {
        _uiState.update {
            it.copy(
                approverPin = "",
                phase = ManagerApprovalUiPhase.IDLE,
                errorMessage = null,
                grant = null,
            )
        }
    }

    fun clearSensitiveData() {
        _uiState.value = ManagerApprovalUiState()
    }

    private fun handleSuccess(response: ApiResponse<ManagerApprovalGrant>) {
        response.grantProblem(context)?.let { return setError(it) }
        _uiState.update {
            it.copy(
                approverPin = "",
                phase = ManagerApprovalUiPhase.SUCCESS,
                errorMessage = null,
                grant = response.data,
            )
        }
    }

    private fun setError(message: String) {
        _uiState.update {
            it.copy(
                approverPin = "",
                phase = ManagerApprovalUiPhase.ERROR,
                errorMessage = message,
                grant = null,
            )
        }
    }

    companion object {
        fun factory(
            context: ManagerApprovalContext,
            repository: ManagerApprovalRepository,
        ): ViewModelProvider.Factory = viewModelFactory {
            ManagerApprovalViewModel(context, repository)
        }
    }
}

/** Sebab jawaban server tidak bisa dipakai sebagai izin untuk [context]; `null` bila izinnya sah. */
internal fun ApiResponse<ManagerApprovalGrant>.grantProblem(context: ManagerApprovalContext): String? {
    val grant = data
    val isValid = success && grant != null &&
        grant.status == ManagerApprovalStatus.APPROVED &&
        grant.action == context.action &&
        grant.resourceType == context.resourceType &&
        grant.resourceId == context.resourceId
    if (!isValid) return message ?: error ?: "Persetujuan pemilik belum berhasil. Coba lagi."
    val role = grant?.approverRole?.trim()
    return "Persetujuan hanya dapat diberikan oleh akun pemilik.".takeIf { !role.isNullOrEmpty() && !role.equals("OWNER", ignoreCase = true) }
}

internal fun validateManagerApprovalInput(username: String, pin: String): String? = when {
    username.isBlank() -> "Akun pemilik wajib diisi."
    !CredentialValidator.isValidPin(pin) ->
        "PIN pemilik harus terdiri dari ${CredentialValidator.PIN_MIN_LENGTH} sampai ${CredentialValidator.PIN_MAX_LENGTH} digit angka."
    else -> null
}

internal fun isPinNotSetApprovalError(code: String, message: String): Boolean {
    val normalizedCode = code.trim().uppercase()
    val lower = message.lowercase()
    return normalizedCode in setOf("PIN_NOT_SET", "NO_PIN", "MANAGER_APPROVER_PIN_NOT_SET") ||
        lower.contains("belum memiliki pin") ||
        lower.contains("pin belum diatur") ||
        lower.contains("pin not set")
}

internal fun managerApprovalErrorMessage(
    code: String,
    fallback: String,
    retryAfterSeconds: Long? = null,
): String {
    val normalized = code.trim().uppercase()
    val waitDuration = retryAfterSeconds?.takeIf { it > 0L }?.let(UserFacingErrorMapper::formatRetryWaitDuration)
    return when {
        isPinNotSetApprovalError(normalized, fallback) ->
            "Akun pemilik belum memiliki PIN. Buat PIN terlebih dahulu sebelum menyetujui."
        normalized == "MANAGER_APPROVAL_INVALID" -> "PIN atau akun pemilik salah."
        normalized == "MANAGER_APPROVER_FORBIDDEN" -> "Akun tersebut tidak dapat memberikan persetujuan. Hanya pemilik yang diizinkan."
        normalized == "MANAGER_APPROVAL_SELF_APPROVAL_FORBIDDEN" -> "Kamu tidak dapat menyetujui permintaan sendiri."
        normalized == "MANAGER_APPROVAL_EXPIRED" -> "Persetujuan pemilik sudah kedaluwarsa. Silakan minta persetujuan baru."
        normalized == "MANAGER_APPROVAL_ALREADY_USED" -> "Persetujuan pemilik sudah pernah digunakan."
        normalized == "MANAGER_APPROVAL_SCOPE_MISMATCH" ||
            normalized == "MANAGER_APPROVAL_ACTION_MISMATCH" ||
            normalized == "MANAGER_APPROVAL_REQUESTER_MISMATCH" ->
            "Persetujuan tidak sesuai dengan tindakan yang diminta."
        normalized == "MANAGER_APPROVER_LOCKED" -> {
            if (waitDuration != null) {
                "Terlalu banyak PIN pemilik salah. Persetujuan akun ini dikunci sementara. Coba lagi dalam $waitDuration."
            } else {
                "Terlalu banyak PIN pemilik salah. Persetujuan akun ini dikunci sementara. Coba lagi nanti."
            }
        }
        normalized == "TOO_MANY_ATTEMPTS" ||
            normalized == "HTTP_429" ||
            "RATE_LIMIT" in normalized ||
            normalized == "TOO_MANY_REQUESTS" -> {
            if (waitDuration != null) {
                "Terlalu banyak percobaan. Coba lagi dalam $waitDuration."
            } else {
                "Terlalu banyak percobaan. Coba kembali beberapa saat lagi."
            }
        }
        normalized.startsWith("NETWORK_") || normalized.startsWith("CONNECTION_") ->
            "Persetujuan belum berhasil. Periksa internet, lalu coba lagi."
        else -> fallback.ifBlank { "Persetujuan pemilik gagal diproses." }
    }
}
