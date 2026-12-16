package id.dagara.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.UserProfile
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.validation.CredentialValidator
import id.dagara.app.ui.common.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val profile: UserProfile? = null,
    val error: String? = null,
    val isNetworkError: Boolean = false,
    val isCurrentPasswordError: Boolean = false,
    val pinRejectedAtStep1: Boolean = false,
    val pinLockedTriggered: Boolean = false,
    val forceLogoutTriggered: Boolean = false,
    val message: String? = null,
    val profileUpdated: Boolean = false,
    val passwordChanged: Boolean = false,
    val pinChanged: Boolean = false,
)

class ProfileViewModel(
    private val authRepository: AuthRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        loadProfile()
    }

    fun loadProfile() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, message = null) }
            when (val result = authRepository.getProfile()) {
                is RepositoryResult.Success -> _uiState.update {
                    it.copy(isLoading = false, profile = result.data)
                }
                is RepositoryResult.Error -> _uiState.update {
                    it.copy(isLoading = false, error = result.message)
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(isLoading = false, error = "Profil gagal dimuat karena koneksi bermasalah.")
                }
            }
        }
    }

    fun changePassword(oldPassword: String, newPassword: String, confirmation: String) {
        validatePasswordChange(oldPassword, newPassword, confirmation)?.let { validationError ->
            _uiState.update {
                it.copy(
                    error = validationError,
                    isNetworkError = false,
                    isCurrentPasswordError = false,
                    message = null,
                    passwordChanged = false,
                )
            }
            return
        }
        submitPasswordChange(oldPassword, newPassword)
    }

    fun changePasswordWithPolicy(oldPassword: String, newPassword: String, confirmation: String) {
        validateProfilePasswordChange(oldPassword, newPassword, confirmation)?.let { validationError ->
            _uiState.update {
                it.copy(
                    error = validationError,
                    isNetworkError = false,
                    isCurrentPasswordError = false,
                    message = null,
                    passwordChanged = false,
                )
            }
            return
        }
        submitPasswordChange(oldPassword, newPassword)
    }

    private fun submitPasswordChange(oldPassword: String, newPassword: String) {
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    error = null,
                    isNetworkError = false,
                    isCurrentPasswordError = false,
                    message = null,
                    passwordChanged = false,
                )
            }
            when (val result = authRepository.changeMyPassword(oldPassword, newPassword)) {
                is RepositoryResult.Success -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        message = "Kata sandi diganti.",
                        isNetworkError = false,
                        isCurrentPasswordError = false,
                        passwordChanged = true,
                    )
                }
                is RepositoryResult.Error -> {
                    val networkFail = isNetworkFailureCode(result.code)
                    val isWrongCurrent = !networkFail && isWrongCurrentPasswordError(result.code, result.message)
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            error = when {
                                networkFail -> "Tidak dapat terhubung"
                                isWrongCurrent -> "Kata sandi salah."
                                else -> mapPasswordChangeError(result.code, result.message, result.retryAfterSeconds)
                            },
                            isNetworkError = networkFail,
                            isCurrentPasswordError = isWrongCurrent,
                        )
                    }
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        error = "Tidak dapat terhubung",
                        isNetworkError = true,
                        isCurrentPasswordError = false,
                    )
                }
            }
        }
    }

    fun changePin(oldPin: String, newPin: String, confirmation: String) {
        validatePinChange(oldPin, newPin, confirmation)?.let { validationError ->
            _uiState.update {
                it.copy(
                    error = validationError,
                    isNetworkError = false,
                    pinRejectedAtStep1 = false,
                    pinLockedTriggered = false,
                    forceLogoutTriggered = false,
                    message = null,
                    pinChanged = false,
                )
            }
            return
        }
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    error = null,
                    isNetworkError = false,
                    pinRejectedAtStep1 = false,
                    pinLockedTriggered = false,
                    forceLogoutTriggered = false,
                    message = null,
                    pinChanged = false,
                )
            }
            when (val result = authRepository.changeMyPin(oldPin, newPin)) {
                is RepositoryResult.Success -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        message = "PIN baru tersimpan.",
                        isNetworkError = false,
                        pinChanged = true,
                    )
                }
                is RepositoryResult.Error -> {
                    val networkFail = isNetworkFailureCode(result.code)
                    val normalized = result.code.trim().uppercase()
                    val isWrongCurrentPin = !networkFail && normalized == ApiErrorCodes.INVALID_PIN
                    val isPinLocked = !networkFail && (normalized == ApiErrorCodes.PIN_LOCKED || normalized == "HTTP_423")
                    val isMaxAttempts = !networkFail && normalized == ApiErrorCodes.PIN_MAX_ATTEMPTS_EXCEEDED
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            error = when {
                                networkFail -> "Tidak dapat terhubung"
                                isWrongCurrentPin -> "PIN salah."
                                else -> mapPinError(result.code, result.message, result.retryAfterSeconds)
                            },
                            isNetworkError = networkFail,
                            pinRejectedAtStep1 = isWrongCurrentPin,
                            pinLockedTriggered = isPinLocked,
                            forceLogoutTriggered = isMaxAttempts,
                        )
                    }
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        error = "Tidak dapat terhubung",
                        isNetworkError = true,
                    )
                }
            }
        }
    }

    fun verifyCurrentPin(
        pin: String,
        onResult: (PinVerifyOutcome) -> Unit
    ) {
        CredentialValidator.validatePin(
            pin = pin,
            requiredMessage = "PIN saat ini wajib diisi.",
            nonDigitMessage = "PIN saat ini harus terdiri dari ${CredentialValidator.PIN_MIN_LENGTH} sampai ${CredentialValidator.PIN_MAX_LENGTH} digit angka.",
            lengthMessage = "PIN saat ini harus terdiri dari ${CredentialValidator.PIN_MIN_LENGTH} sampai ${CredentialValidator.PIN_MAX_LENGTH} digit angka."
        )?.let { pinError ->
            onResult(PinVerifyOutcome.Error(message = pinError, isNetworkError = false))
            return
        }
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    error = null,
                    isNetworkError = false,
                    pinRejectedAtStep1 = false,
                    pinLockedTriggered = false,
                    forceLogoutTriggered = false,
                    message = null,
                )
            }
            when (val res = authRepository.verifyCurrentPinLocally(pin)) {
                is RepositoryResult.Success -> {
                    _uiState.update { it.copy(isSaving = false) }
                    when (val unlock = res.data) {
                        PinUnlockResult.Unlocked -> onResult(PinVerifyOutcome.Verified)
                        is PinUnlockResult.Failed -> onResult(
                            PinVerifyOutcome.Rejected(
                                attemptsLeft = unlock.attemptsLeft,
                                isLocked = unlock.isLocked,
                                message = unlock.message
                            )
                        )
                        is PinUnlockResult.ForceLogout -> onResult(PinVerifyOutcome.ForceLogout(unlock.message))
                    }
                }
                is RepositoryResult.Error -> {
                    val normalized = res.code.trim().uppercase()
                    if (normalized == OFFLINE_VERIFIER_UNAVAILABLE_CODE || normalized == OFFLINE_VERIFIER_EXPIRED_CODE) {
                        val activeLockout = authRepository.readActiveLockout()
                        _uiState.update { it.copy(isSaving = false) }
                        if (activeLockout != null) {
                            onResult(
                                PinVerifyOutcome.Rejected(
                                    attemptsLeft = activeLockout.attemptsLeft,
                                    isLocked = activeLockout.isLocked,
                                    message = activeLockout.message,
                                )
                            )
                        } else {
                            // Belum ada verifier lokal (mis. baru login): lanjut ke langkah berikutnya dan verifikasi via PUT /auth/me/pin
                            onResult(PinVerifyOutcome.Verified)
                        }
                        return@launch
                    }
                    if (normalized == OFFLINE_MAX_ATTEMPTS_CODE) {
                        _uiState.update { it.copy(isSaving = false) }
                        onResult(PinVerifyOutcome.ForceLogout(res.message))
                        return@launch
                    }
                    val networkFail = isNetworkFailureCode(res.code)
                    _uiState.update { it.copy(isSaving = false) }
                    onResult(
                        PinVerifyOutcome.Error(
                            message = if (networkFail) {
                                "Tidak dapat terhubung"
                            } else {
                                mapPinError(res.code, res.message, res.retryAfterSeconds)
                            },
                            isNetworkError = networkFail
                        )
                    )
                }
                is RepositoryResult.Exception -> {
                    _uiState.update { it.copy(isSaving = false) }
                    onResult(PinVerifyOutcome.Error(message = "Tidak dapat terhubung", isNetworkError = true))
                }
            }
        }
    }

    fun resetPinWithPassword(
        currentPassword: String,
        newPin: String,
        confirmation: String,
        onSuccess: () -> Unit
    ) {
        if (currentPassword.isBlank()) {
            _uiState.update { it.copy(error = "Kata sandi saat ini wajib diisi", isNetworkError = false) }
            return
        }
        CredentialValidator.validateNewPin(
            pin = newPin,
            requiredMessage = "PIN baru harus ${CredentialValidator.PIN_EXACT_LENGTH} digit angka.",
            formatMessage = "PIN baru harus ${CredentialValidator.PIN_EXACT_LENGTH} digit angka.",
        )?.let { pinError ->
            _uiState.update { it.copy(error = pinError, isNetworkError = false) }
            return
        }
        if (newPin != confirmation) {
            _uiState.update { it.copy(error = "Konfirmasi PIN tidak sama.", isNetworkError = false) }
            return
        }
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null, isNetworkError = false, message = null) }
            when (val result = authRepository.resetPinWithPassword(currentPassword, newPin)) {
                is RepositoryResult.Success -> {
                    _uiState.update { it.copy(isSaving = false, message = "PIN diperbarui") }
                    onSuccess()
                }
                is RepositoryResult.Error -> {
                    val networkFail = isNetworkFailureCode(result.code)
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            error = if (networkFail) {
                                "Tidak dapat terhubung"
                            } else {
                                mapPasswordChangeError(result.code, result.message, result.retryAfterSeconds)
                            },
                            isNetworkError = networkFail
                        )
                    }
                }
                is RepositoryResult.Exception -> {
                    _uiState.update {
                        it.copy(isSaving = false, error = "Tidak dapat terhubung", isNetworkError = true)
                    }
                }
            }
        }
    }

    fun updateOwnerName(name: String) {
        val trimmedName = name.trim()
        val validationError = when {
            trimmedName.isBlank() -> "Wajib diisi."
            trimmedName.length !in 2..100 -> "Nama harus terdiri dari 2 sampai 100 karakter."
            else -> null
        }
        if (validationError != null) {
            _uiState.update { it.copy(error = validationError, isNetworkError = false, message = null) }
            return
        }
        if (_uiState.value.isSaving) return
        val currentProfile = _uiState.value.profile
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null, isNetworkError = false, message = null, profileUpdated = false) }
            when (
                val result = authRepository.updateProfile(
                    name = trimmedName,
                    username = currentProfile?.username.orEmpty(),
                    email = currentProfile?.email,
                )
            ) {
                is RepositoryResult.Success -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        profile = result.data,
                        message = "Profil tersimpan.",
                        profileUpdated = true,
                    )
                }
                is RepositoryResult.Error -> {
                    val networkFail = isNetworkFailureCode(result.code)
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            error = if (networkFail) "Profil belum tersimpan. Coba lagi." else result.message,
                            isNetworkError = networkFail,
                        )
                    }
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        error = "Profil belum tersimpan. Coba lagi.",
                        isNetworkError = true,
                    )
                }
            }
        }
    }

    fun updateProfile(name: String, username: String, email: String?) {
        validateProfileForm(name, username, email)?.let { validationError ->
            _uiState.update { it.copy(error = validationError, message = null) }
            return
        }
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null, message = null, profileUpdated = false) }
            when (
                val result = authRepository.updateProfile(
                    name = name.trim(),
                    username = username.trim(),
                    email = email?.trim()?.takeIf { it.isNotBlank() }
                )
            ) {
                is RepositoryResult.Success -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        profile = result.data,
                        message = "Profil berhasil diperbarui.",
                        profileUpdated = true
                    )
                }
                is RepositoryResult.Error -> _uiState.update {
                    it.copy(isSaving = false, error = result.message)
                }
                is RepositoryResult.Exception -> _uiState.update {
                    it.copy(isSaving = false, error = "Profil gagal diperbarui karena koneksi bermasalah.")
                }
            }
        }
    }

    fun consumeProfileUpdated() {
        _uiState.update { it.copy(profileUpdated = false) }
    }

    fun consumePasswordChanged() {
        _uiState.update { it.copy(passwordChanged = false) }
    }

    fun consumePinChanged() {
        _uiState.update { it.copy(pinChanged = false) }
    }

    fun consumePinSheetOutcomes() {
        _uiState.update {
            it.copy(
                pinRejectedAtStep1 = false,
                pinLockedTriggered = false,
                forceLogoutTriggered = false,
            )
        }
    }

    fun clearMessage() {
        _uiState.update {
            it.copy(
                error = null,
                isNetworkError = false,
                isCurrentPasswordError = false,
                pinRejectedAtStep1 = false,
                pinLockedTriggered = false,
                forceLogoutTriggered = false,
                message = null,
            )
        }
    }

    private fun isWrongCurrentPasswordError(code: String, message: String): Boolean {
        val normalized = code.trim().uppercase()
        val lower = message.lowercase()
        val isLockoutOrRateLimit = normalized in LOCKOUT_OR_RATE_LIMIT_CODES ||
            lower.contains("batas percobaan") ||
            lower.contains("terlalu banyak") ||
            lower.contains("terkunci") ||
            lower.contains("login kembali")
        if (isLockoutOrRateLimit) return false
        return normalized == "HTTP_401" ||
            normalized == "INVALID_CREDENTIALS" ||
            normalized == "INVALID_PASSWORD" ||
            normalized == "WRONG_PASSWORD" ||
            ((lower.contains("lama") || lower.contains("saat ini")) && lower.contains("salah")) ||
            lower.contains("incorrect") ||
            lower.contains("invalid current password")
    }

    private fun isNetworkFailureCode(code: String): Boolean = code in NETWORK_FAILURE_CODES

    private fun mapPinError(code: String, message: String, retryAfterSeconds: Long? = null): String {
        val normalized = code.trim().uppercase()
        val lower = message.lowercase()
        val isLockoutOrRateLimit = normalized in LOCKOUT_OR_RATE_LIMIT_CODES ||
            lower.contains("batas percobaan") ||
            lower.contains("terlalu banyak") ||
            lower.contains("terkunci") ||
            lower.contains("login kembali")
        if (isLockoutOrRateLimit) {
            return formatLockoutOrRateLimitMessage(normalized, message, retryAfterSeconds)
        }
        if (normalized == ApiErrorCodes.PIN_TOO_WEAK) {
            return UserFacingErrorMapper.message(code = ApiErrorCodes.PIN_TOO_WEAK)
        }
        return message
    }

    private fun mapPasswordChangeError(
        code: String,
        message: String,
        retryAfterSeconds: Long? = null
    ): String {
        val normalized = code.trim().uppercase()
        val lower = message.lowercase()
        val isLockoutOrRateLimit = normalized in LOCKOUT_OR_RATE_LIMIT_CODES ||
            lower.contains("batas percobaan") ||
            lower.contains("terlalu banyak") ||
            lower.contains("terkunci") ||
            lower.contains("login kembali")
        if (isLockoutOrRateLimit) {
            return formatLockoutOrRateLimitMessage(normalized, message, retryAfterSeconds)
        }
        if (normalized == ApiErrorCodes.PIN_TOO_WEAK) {
            return UserFacingErrorMapper.message(code = ApiErrorCodes.PIN_TOO_WEAK)
        }
        val isWrongCurrent = normalized == "HTTP_401" ||
            normalized == "INVALID_CREDENTIALS" ||
            normalized == "INVALID_PASSWORD" ||
            normalized == "WRONG_PASSWORD" ||
            ((lower.contains("lama") || lower.contains("saat ini")) && lower.contains("salah")) ||
            lower.contains("incorrect") ||
            lower.contains("invalid current password")
        return if (isWrongCurrent) "Kata sandi saat ini salah" else message
    }

    private fun formatLockoutOrRateLimitMessage(
        normalizedCode: String,
        message: String,
        retryAfterSeconds: Long?
    ): String {
        val hasWaitUnit = message.contains("detik", ignoreCase = true) ||
            message.contains("menit", ignoreCase = true)
        return if (message.isBlank() || (retryAfterSeconds != null && retryAfterSeconds > 0L && !hasWaitUnit)) {
            UserFacingErrorMapper.message(
                code = normalizedCode,
                backendMessage = message.takeIf(String::isNotBlank),
                retryAfterSeconds = retryAfterSeconds
            )
        } else {
            message
        }
    }

    companion object {
        private const val OFFLINE_VERIFIER_UNAVAILABLE_CODE = "OFFLINE_VERIFIER_UNAVAILABLE"
        private const val OFFLINE_VERIFIER_EXPIRED_CODE = "OFFLINE_VERIFIER_EXPIRED"
        private const val OFFLINE_MAX_ATTEMPTS_CODE = "OFFLINE_MAX_ATTEMPTS"
        private val LOCKOUT_OR_RATE_LIMIT_CODES = setOf(
            "TOO_MANY_ATTEMPTS",
            "RATE_LIMITED",
            "TOO_MANY_REQUESTS",
            "HTTP_429",
            "PIN_LOCKED",
            "HTTP_423",
            "PIN_MAX_ATTEMPTS_EXCEEDED"
        )
        private val NETWORK_FAILURE_CODES = setOf(
            "NETWORK_TIMEOUT",
            "NETWORK_UNAVAILABLE",
            "CONNECTION_FAILED",
            "CONNECTION_INTERRUPTED"
        )

        fun factory(authRepository: AuthRepository): ViewModelProvider.Factory = viewModelFactory {
            ProfileViewModel(authRepository)
        }
    }
}

sealed interface PinVerifyOutcome {
    data object Verified : PinVerifyOutcome
    data class Rejected(val attemptsLeft: Int, val isLocked: Boolean, val message: String) : PinVerifyOutcome
    data class ForceLogout(val message: String) : PinVerifyOutcome
    data class Error(val message: String, val isNetworkError: Boolean) : PinVerifyOutcome
}

internal fun hasPasswordLetterAndDigit(password: String): Boolean =
    password.any { it.isLetter() } && password.any { it.isDigit() }

internal fun validateProfilePasswordChange(
    oldPassword: String,
    newPassword: String,
    confirmation: String,
): String? = when {
    oldPassword.isBlank() -> "Wajib diisi."
    newPassword.length < CredentialValidator.PASSWORD_MIN_LENGTH ->
        "Minimal ${CredentialValidator.PASSWORD_MIN_LENGTH} karakter."
    newPassword.length > CredentialValidator.PASSWORD_MAX_LENGTH ->
        "Maksimal ${CredentialValidator.PASSWORD_MAX_LENGTH} karakter."
    !hasPasswordLetterAndDigit(newPassword) ->
        "Ada huruf dan angka."
    oldPassword == newPassword -> "Beda dari kata sandi saat ini."
    confirmation.isBlank() -> "Wajib diisi."
    newPassword != confirmation -> "Kata sandi tidak sama."
    else -> null
}

internal fun validatePasswordChange(
    oldPassword: String,
    newPassword: String,
    confirmation: String
): String? = when {
    oldPassword.isBlank() -> "Password lama wajib diisi."
    newPassword.length < CredentialValidator.PASSWORD_MIN_LENGTH ->
        "Password baru minimal ${CredentialValidator.PASSWORD_MIN_LENGTH} karakter."
    newPassword.length > CredentialValidator.PASSWORD_MAX_LENGTH ->
        "Password baru maksimal ${CredentialValidator.PASSWORD_MAX_LENGTH} karakter."
    oldPassword == newPassword -> "Password baru harus berbeda dari password lama."
    newPassword != confirmation -> "Konfirmasi password tidak sama."
    else -> null
}

internal fun validatePinChange(oldPin: String, newPin: String, confirmation: String): String? {
    val newPinError = CredentialValidator.validateNewPin(
        pin = newPin,
        requiredMessage = "PIN baru harus terdiri dari ${CredentialValidator.PIN_EXACT_LENGTH} digit angka.",
        formatMessage = "PIN baru harus terdiri dari ${CredentialValidator.PIN_EXACT_LENGTH} digit angka.",
    )
    return when {
        !CredentialValidator.isValidPin(oldPin) ->
            "PIN lama harus terdiri dari ${CredentialValidator.PIN_MIN_LENGTH} sampai ${CredentialValidator.PIN_MAX_LENGTH} digit angka."
        newPinError != null -> newPinError
        oldPin == newPin -> "PIN baru harus berbeda dari PIN lama."
        newPin != confirmation -> "Konfirmasi PIN tidak sama."
        else -> null
    }
}

internal fun validateProfileForm(name: String, email: String?): String? =
    validateProfileForm(name = name, username = "default_user", email = email)

internal fun validateProfileForm(
    name: String,
    username: String,
    email: String?
): String? = when {
    name.trim().length !in 2..100 -> "Nama harus terdiri dari 2 sampai 100 karakter."
    !username.trim().matches(Regex("^[a-zA-Z0-9._-]{3,50}$")) ->
        "Username minimal 3 karakter (huruf, angka, titik, garis bawah, atau hubung tanpa spasi)."
    email != null && email.trim().length > 150 -> "Email maksimal 150 karakter."
    email != null && email.isNotBlank() && !email.trim().matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) ->
        "Format email tidak valid."
    else -> null
}
