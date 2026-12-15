package id.dagara.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.isolation.TenantIsolationResult
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.TenantOption
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.repository.AuthLoginOutcome
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.defaultElapsedRealtimeMillis
import id.dagara.app.data.validation.CredentialValidator
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.ui.common.viewModelFactory
import java.util.Locale
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class LoginMode {
    OWNER,
    CASHIER,
}

data class TenantSelectionState(
    val email: String,
    val password: String,
    val tenants: List<TenantOption>,
    val message: String,
)

sealed class AuthState {
    object Idle : AuthState()
    object Loading : AuthState()
    data class Success(
        val token: String,
        val role: String,
        val name: String,
        val mustChangePassword: Boolean = false,
    ) : AuthState()
    data class TenantSelectionRequired(val selection: TenantSelectionState) : AuthState()
    data class IsolationBlocked(val blocked: TenantIsolationResult.Blocked) : AuthState()
    data class Error(
        val message: String,
        val usernameError: String? = null,
        val passwordError: String? = null,
        val tenantCodeError: String? = null,
        val isUsernameHighlighted: Boolean = false,
        val isPasswordHighlighted: Boolean = false,
        val isTenantCodeHighlighted: Boolean = false,
        val isNetworkError: Boolean = false,
        val errorCode: String? = null,
        val retryAfterSeconds: Long? = null,
        val isFailureBanner: Boolean = false,
    ) : AuthState()
}

sealed interface ForcePasswordState {
    data object Idle : ForcePasswordState
    data object Loading : ForcePasswordState
    data object Success : ForcePasswordState
    data class Error(val message: String) : ForcePasswordState
}

sealed interface ForgotPasswordState {
    data object EnterEmail : ForgotPasswordState
    data object Loading : ForgotPasswordState
    data class OtpStep(
        val email: String,
        val notice: String,
        val error: String? = null,
    ) : ForgotPasswordState
    data class ResetSuccess(val message: String) : ForgotPasswordState
    data class Error(val email: String, val message: String) : ForgotPasswordState
}

sealed interface SwitchTenantState {
    data object Idle : SwitchTenantState
    data class LoadingList(val tenants: List<TenantOption> = emptyList()) : SwitchTenantState
    data class Ready(val tenants: List<TenantOption>) : SwitchTenantState
    data class Switching(val tenants: List<TenantOption>) : SwitchTenantState
    data class Switched(val tenantName: String) : SwitchTenantState
    data class Blocked(val blocked: TenantIsolationResult.Blocked, val tenants: List<TenantOption>) : SwitchTenantState
    data class Error(val message: String, val tenants: List<TenantOption> = emptyList()) : SwitchTenantState
}

sealed interface UnlockState {
    data object Idle : UnlockState
    data object Loading : UnlockState
    data object Success : UnlockState
    data class WrongPin(val message: String, val attemptsLeft: Int) : UnlockState
    data class LockedOut(
        val message: String,
        val lockedUntilEpochMillis: Long,
        val remainingSeconds: Long
    ) : UnlockState
    data class ForceLogout(val message: String) : UnlockState
    data class Error(
        val message: String,
        val isNetworkError: Boolean = false,
        val isOfflineVerifierRequired: Boolean = false,
        val isInvalidPinError: Boolean = false,
    ) : UnlockState
}

sealed interface ResetPinState {
    data object Idle : ResetPinState
    data object Loading : ResetPinState
    data object Success : ResetPinState
    data class Error(val message: String) : ResetPinState
}

class AuthViewModel(
    private val authRepository: AuthRepository,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val tickIntervalMillis: Long = 1_000L,
    private val elapsedRealtimeMillis: () -> Long = { defaultElapsedRealtimeMillis() },
) : ViewModel() {

    private val _authState = MutableStateFlow<AuthState>(AuthState.Idle)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _loginMode = MutableStateFlow(LoginMode.OWNER)
    val loginMode: StateFlow<LoginMode> = _loginMode.asStateFlow()

    private val _lastCashierTenantCode = MutableStateFlow("")
    val lastCashierTenantCode: StateFlow<String> = _lastCashierTenantCode.asStateFlow()

    private val _pendingTenantSelection = MutableStateFlow<TenantSelectionState?>(null)
    val pendingTenantSelection: StateFlow<TenantSelectionState?> = _pendingTenantSelection.asStateFlow()

    private val _forcePasswordState = MutableStateFlow<ForcePasswordState>(ForcePasswordState.Idle)
    val forcePasswordState: StateFlow<ForcePasswordState> = _forcePasswordState.asStateFlow()

    private val _forgotPasswordState = MutableStateFlow<ForgotPasswordState>(ForgotPasswordState.EnterEmail)
    val forgotPasswordState: StateFlow<ForgotPasswordState> = _forgotPasswordState.asStateFlow()

    private val _switchTenantState = MutableStateFlow<SwitchTenantState>(SwitchTenantState.Idle)
    val switchTenantState: StateFlow<SwitchTenantState> = _switchTenantState.asStateFlow()

    private val _unlockState = MutableStateFlow<UnlockState>(UnlockState.Idle)
    val unlockState: StateFlow<UnlockState> = _unlockState.asStateFlow()

    private val _resetPinState = MutableStateFlow<ResetPinState>(ResetPinState.Idle)
    val resetPinState: StateFlow<ResetPinState> = _resetPinState.asStateFlow()

    private val _pendingForgotPinReset = MutableStateFlow(false)
    val pendingForgotPinReset: StateFlow<Boolean> = _pendingForgotPinReset.asStateFlow()

    private val _loginNotice = MutableStateFlow<String?>(null)
    val loginNotice: StateFlow<String?> = _loginNotice.asStateFlow()

    private val _pinInput = MutableStateFlow("")
    val pinInput: StateFlow<String> = _pinInput.asStateFlow()

    private val pinInputLock = Any()
    private var lastSubmittedPin: String = ""
    private var verifiedPasswordForPinReset: String? = null
    private var lockoutCountdownJob: Job? = null
    private var unlockJob: Job? = null
    private var restoreLockoutJob: Job? = null
    private var lockoutDeadlineElapsedMillis: Long = 0L
    private var lockoutMessage: String = ""
    private var lockoutDisplayUntilEpochMillis: Long = 0L

    val hasVerifiedPasswordForPinReset: Boolean
        get() = !verifiedPasswordForPinReset.isNullOrBlank()

    fun login(username: String, password: String) {
        _loginNotice.value = null
        val normalizedUsername = username.trim()
        val isUsernameBlank = normalizedUsername.isBlank()
        val isPasswordBlank = password.isBlank()
        if (isUsernameBlank || isPasswordBlank) {
            val usernameMsg = if (isUsernameBlank) "Nama pengguna wajib diisi" else null
            val passwordMsg = if (isPasswordBlank) "Kata sandi wajib diisi" else null
            val summary = when {
                isUsernameBlank && isPasswordBlank -> "Nama pengguna dan kata sandi wajib diisi"
                isUsernameBlank -> "Nama pengguna wajib diisi"
                else -> "Kata sandi wajib diisi"
            }
            _authState.value = AuthState.Error(
                message = summary,
                usernameError = usernameMsg,
                passwordError = passwordMsg,
                isUsernameHighlighted = isUsernameBlank,
                isPasswordHighlighted = isPasswordBlank
            )
            return
        }
        if (normalizedUsername.length > 50) {
            _authState.value = AuthState.Error(
                message = "Nama pengguna maksimal 50 karakter",
                usernameError = "Nama pengguna maksimal 50 karakter",
                isUsernameHighlighted = true
            )
            return
        }
        if (password.length < 6) {
            _authState.value = AuthState.Error(
                message = "Kata sandi minimal 6 karakter",
                passwordError = "Kata sandi minimal 6 karakter",
                isPasswordHighlighted = true
            )
            return
        }
        if (password.length > CredentialValidator.PASSWORD_MAX_LENGTH) {
            val maxMsg = "Kata sandi maksimal ${CredentialValidator.PASSWORD_MAX_LENGTH} karakter"
            _authState.value = AuthState.Error(
                message = maxMsg,
                passwordError = maxMsg,
                isPasswordHighlighted = true
            )
            return
        }

        _authState.value = AuthState.Loading
        viewModelScope.launch {
            when (val result = authRepository.login(normalizedUsername, password)) {
                is RepositoryResult.Success -> {
                    val session = result.data
                    if (!AppAccessPolicy.isSupportedRole(session.user.role)) {
                        verifiedPasswordForPinReset = null
                        _authState.value = AuthState.Error(
                            message = "Role akun tidak didukung. Hubungi owner toko.",
                            isUsernameHighlighted = true,
                            isPasswordHighlighted = true
                        )
                    } else {
                        if (_pendingForgotPinReset.value) {
                            verifiedPasswordForPinReset = password
                        }
                        _authState.value = AuthState.Success(
                            token = session.token,
                            role = session.user.role,
                            name = session.user.name
                        )
                    }
                }

                is RepositoryResult.Error -> {
                    _authState.value = mapLegacyLoginError(result.code, result.message)
                }

                is RepositoryResult.Exception -> {
                    _authState.value = AuthState.Error("Terjadi kesalahan tak terduga. Silakan coba lagi.")
                }
            }
        }
    }

    private fun mapLegacyLoginError(code: String, rawMessage: String): AuthState {
        val normalized = code.trim().uppercase(Locale.ROOT)
        return when {
            normalized == "UNSUPPORTED_ROLE" -> AuthState.Error(
                message = rawMessage,
                isUsernameHighlighted = true,
                isPasswordHighlighted = true,
            )
            normalized == ApiErrorCodes.MEMBERSHIP_DISABLED || normalized == ApiErrorCodes.TENANT_SUSPENDED -> AuthState.Error(
                message = rawMessage,
                isUsernameHighlighted = true,
                isPasswordHighlighted = true,
                passwordError = rawMessage,
            )
            normalized == ApiErrorCodes.DEFAULT_CREDENTIAL_FORBIDDEN -> AuthState.Error(
                message = rawMessage,
                isUsernameHighlighted = true,
                isPasswordHighlighted = true,
                passwordError = rawMessage,
            )
            UserFacingErrorMapper.isNetworkErrorCode(normalized) -> AuthState.Error(
                message = rawMessage,
                isNetworkError = true,
            )
            normalized == ApiErrorCodes.UNAUTHORIZED ||
                normalized == "HTTP_401" ||
                normalized == "LOGIN_FAILED" ||
                normalized == "INVALID_CREDENTIALS" -> AuthState.Error(
                message = "Nama pengguna atau kata sandi salah",
                usernameError = null,
                passwordError = "Nama pengguna atau kata sandi salah",
                isUsernameHighlighted = true,
                isPasswordHighlighted = true,
            )
            else -> AuthState.Error(
                message = rawMessage,
                isUsernameHighlighted = true,
                isPasswordHighlighted = true,
                passwordError = rawMessage,
            )
        }
    }

    private fun mapApiLoginError(
        mode: LoginMode,
        code: String,
        retryAfterSeconds: Long?,
    ): AuthState.Error {
        val mapped = LoginValidatorAndErrorMapper.mapFailure(
            mode = mode,
            code = code,
            retryAfterSeconds = retryAfterSeconds,
        )
        return AuthState.Error(
            message = mapped.message,
            isNetworkError = mapped.isNetworkError,
            errorCode = code,
            retryAfterSeconds = retryAfterSeconds,
            isFailureBanner = true,
        )
    }

    fun setLoginMode(mode: LoginMode) {
        _loginMode.value = mode
        _authState.value = AuthState.Idle
        viewModelScope.launch {
            runCatching { authRepository.saveLastLoginMode(mode.name) }
        }
        if (mode == LoginMode.CASHIER && _lastCashierTenantCode.value.isBlank()) {
            loadRememberedCashierTenantCode()
        }
    }

    fun loadRememberedLoginPreferences() {
        viewModelScope.launch {
            val savedMode = runCatching { authRepository.readLastLoginMode() }.getOrNull()
                ?.trim()
                ?.uppercase(Locale.ROOT)
            val resolvedMode = when (savedMode) {
                LoginMode.CASHIER.name -> LoginMode.CASHIER
                LoginMode.OWNER.name -> LoginMode.OWNER
                else -> null
            }
            if (resolvedMode != null) {
                _loginMode.value = resolvedMode
            }
            val savedCode = runCatching { authRepository.readLastCashierTenantCode() }.getOrNull().orEmpty()
            if (savedCode.isNotBlank()) {
                _lastCashierTenantCode.value = savedCode
            }
        }
    }

    fun loadRememberedCashierTenantCode() {
        viewModelScope.launch {
            val saved = runCatching { authRepository.readLastCashierTenantCode() }.getOrNull().orEmpty()
            if (saved.isNotBlank()) {
                _lastCashierTenantCode.value = saved
            }
        }
    }

    fun loginOwner(
        email: String,
        password: String,
        tenantCode: String? = null,
    ) {
        _loginNotice.value = null
        val normalizedEmail = email.trim()
        val validation = LoginValidatorAndErrorMapper.validateOwnerInput(normalizedEmail, password)
        if (!validation.isValid) {
            val summary = listOfNotNull(validation.usernameError, validation.passwordError).firstOrNull().orEmpty()
            _authState.value = AuthState.Error(
                message = summary,
                usernameError = validation.usernameError,
                passwordError = validation.passwordError,
                isUsernameHighlighted = validation.usernameError != null,
                isPasswordHighlighted = validation.passwordError != null,
                isFailureBanner = false,
            )
            return
        }
        _authState.value = AuthState.Loading
        viewModelScope.launch {
            handleAuthLoginOutcome(
                mode = LoginMode.OWNER,
                outcome = authRepository.loginOwner(normalizedEmail, password, tenantCode),
                pendingEmail = normalizedEmail,
                pendingPassword = password,
            )
        }
    }

    fun loginCashier(
        tenantCode: String,
        username: String,
        password: String,
    ) {
        _loginNotice.value = null
        val normalizedCode = tenantCode.trim()
        val normalizedUsername = username.trim()
        val validation = LoginValidatorAndErrorMapper.validateCashierInput(
            tenantCode = normalizedCode,
            username = normalizedUsername,
            password = password,
        )
        if (!validation.isValid) {
            val summary = listOfNotNull(
                validation.tenantCodeError,
                validation.usernameError,
                validation.passwordError,
            ).firstOrNull().orEmpty()
            _authState.value = AuthState.Error(
                message = summary,
                usernameError = validation.usernameError,
                passwordError = validation.passwordError,
                tenantCodeError = validation.tenantCodeError,
                isUsernameHighlighted = validation.usernameError != null,
                isPasswordHighlighted = validation.passwordError != null,
                isTenantCodeHighlighted = validation.tenantCodeError != null,
                isFailureBanner = false,
            )
            return
        }
        _authState.value = AuthState.Loading
        viewModelScope.launch {
            val outcome = authRepository.loginCashier(normalizedCode, normalizedUsername, password)
            if (outcome is AuthLoginOutcome.Success) {
                _lastCashierTenantCode.value = normalizedCode
            }
            handleAuthLoginOutcome(
                mode = LoginMode.CASHIER,
                outcome = outcome,
                pendingEmail = null,
                pendingPassword = password,
            )
        }
    }

    fun selectTenantAndLogin(tenantCode: String) {
        val pending = _pendingTenantSelection.value ?: return
        loginOwner(
            email = pending.email,
            password = pending.password,
            tenantCode = tenantCode,
        )
    }

    fun cancelTenantSelection() {
        _pendingTenantSelection.value = null
        if (_authState.value is AuthState.TenantSelectionRequired) {
            _authState.value = AuthState.Idle
        }
    }

    private fun handleAuthLoginOutcome(
        mode: LoginMode,
        outcome: AuthLoginOutcome,
        pendingEmail: String?,
        pendingPassword: String,
    ) {
        when (outcome) {
            is AuthLoginOutcome.Success -> {
                _pendingTenantSelection.value = null
                if (!AppAccessPolicy.isSupportedRole(outcome.session.user.role)) {
                    verifiedPasswordForPinReset = null
                    _authState.value = mapApiLoginError(mode, "UNSUPPORTED_ROLE", null)
                } else {
                    if (_pendingForgotPinReset.value) {
                        verifiedPasswordForPinReset = pendingPassword
                    }
                    _authState.value = AuthState.Success(
                        token = outcome.session.token,
                        role = outcome.session.user.role,
                        name = outcome.session.user.name,
                        mustChangePassword = outcome.mustChangePassword,
                    )
                }
            }
            is AuthLoginOutcome.TenantSelectionRequired -> {
                val selection = TenantSelectionState(
                    email = pendingEmail.orEmpty(),
                    password = pendingPassword,
                    tenants = outcome.tenants,
                    message = outcome.message,
                )
                _pendingTenantSelection.value = selection
                _authState.value = AuthState.TenantSelectionRequired(selection)
            }
            is AuthLoginOutcome.IsolationBlocked -> {
                _authState.value = AuthState.IsolationBlocked(outcome.blocked)
            }
            is AuthLoginOutcome.Failure -> {
                _authState.value = mapApiLoginError(mode, outcome.code, outcome.retryAfterSeconds)
            }
        }
    }

    fun submitForceChangePassword(
        oldPassword: String,
        newPassword: String,
        confirmPassword: String,
    ) {
        if (oldPassword.isBlank()) {
            _forcePasswordState.value = ForcePasswordState.Error("Kata sandi lama wajib diisi")
            return
        }
        CredentialValidator.validatePassword(
            password = newPassword,
            requiredMessage = "Kata sandi baru wajib diisi",
            minMessage = "Kata sandi baru minimal ${CredentialValidator.PASSWORD_MIN_LENGTH} karakter",
            maxMessage = "Kata sandi baru maksimal ${CredentialValidator.PASSWORD_MAX_LENGTH} karakter",
        )?.let { msg ->
            _forcePasswordState.value = ForcePasswordState.Error(msg)
            return
        }
        if (newPassword == oldPassword) {
            _forcePasswordState.value = ForcePasswordState.Error("Kata sandi baru harus berbeda dari kata sandi lama")
            return
        }
        if (newPassword != confirmPassword) {
            _forcePasswordState.value = ForcePasswordState.Error("Konfirmasi kata sandi baru tidak cocok")
            return
        }

        _forcePasswordState.value = ForcePasswordState.Loading
        viewModelScope.launch {
            when (val result = authRepository.changeMyPassword(oldPassword, newPassword)) {
                is RepositoryResult.Success -> _forcePasswordState.value = ForcePasswordState.Success
                is RepositoryResult.Error -> _forcePasswordState.value = ForcePasswordState.Error(result.message)
                is RepositoryResult.Exception -> _forcePasswordState.value =
                    ForcePasswordState.Error("Terjadi kesalahan tak terduga. Silakan coba lagi.")
            }
        }
    }

    fun resetForcePasswordState() {
        _forcePasswordState.value = ForcePasswordState.Idle
    }

    fun requestForgotPasswordOtp(email: String) {
        val trimmed = email.trim()
        if (trimmed.isBlank()) {
            _forgotPasswordState.value = ForgotPasswordState.Error(trimmed, "Email pemilik wajib diisi.")
            return
        }
        _forgotPasswordState.value = ForgotPasswordState.Loading
        viewModelScope.launch {
            when (val result = authRepository.forgotPassword(trimmed)) {
                is RepositoryResult.Success -> {
                    _forgotPasswordState.value = ForgotPasswordState.OtpStep(
                        email = trimmed,
                        notice = result.data,
                    )
                }
                is RepositoryResult.Error -> {
                    _forgotPasswordState.value = ForgotPasswordState.Error(trimmed, result.message)
                }
                is RepositoryResult.Exception -> {
                    _forgotPasswordState.value = ForgotPasswordState.Error(
                        trimmed,
                        "Gagal mengirim permintaan reset kata sandi. Periksa koneksi Anda.",
                    )
                }
            }
        }
    }

    fun submitResetPasswordOtp(
        email: String,
        code: String,
        newPassword: String,
        confirmPassword: String,
    ) {
        val currentNotice = (_forgotPasswordState.value as? ForgotPasswordState.OtpStep)?.notice
            ?: "Masukkan kode OTP 6 digit dari email Anda."
        val trimmedCode = code.trim()
        if (trimmedCode.length != 6 || trimmedCode.any { !it.isDigit() }) {
            _forgotPasswordState.value = ForgotPasswordState.OtpStep(
                email = email,
                notice = currentNotice,
                error = "Kode OTP harus 6 digit angka.",
            )
            return
        }
        if (newPassword != confirmPassword) {
            _forgotPasswordState.value = ForgotPasswordState.OtpStep(
                email = email,
                notice = currentNotice,
                error = "Konfirmasi kata sandi tidak cocok.",
            )
            return
        }
        _forgotPasswordState.value = ForgotPasswordState.Loading
        viewModelScope.launch {
            when (val result = authRepository.resetPasswordWithOtp(email, trimmedCode, newPassword)) {
                is RepositoryResult.Success -> {
                    _forgotPasswordState.value = ForgotPasswordState.ResetSuccess(
                        "Kata sandi berhasil diperbarui. Silakan masuk dengan kata sandi baru."
                    )
                }
                is RepositoryResult.Error -> {
                    _forgotPasswordState.value = ForgotPasswordState.OtpStep(
                        email = email,
                        notice = currentNotice,
                        error = result.message,
                    )
                }
                is RepositoryResult.Exception -> {
                    _forgotPasswordState.value = ForgotPasswordState.OtpStep(
                        email = email,
                        notice = currentNotice,
                        error = "Terjadi kesalahan jaringan saat mereset kata sandi.",
                    )
                }
            }
        }
    }

    fun resetForgotPasswordState() {
        _forgotPasswordState.value = ForgotPasswordState.EnterEmail
    }

    fun loadOwnerTenantsForSwitch() {
        _switchTenantState.value = SwitchTenantState.LoadingList()
        viewModelScope.launch {
            when (val result = authRepository.getOwnerTenants()) {
                is RepositoryResult.Success -> {
                    _switchTenantState.value = SwitchTenantState.Ready(result.data)
                }
                is RepositoryResult.Error -> {
                    _switchTenantState.value = SwitchTenantState.Error(result.message)
                }
                is RepositoryResult.Exception -> {
                    _switchTenantState.value = SwitchTenantState.Error("Gagal memuat daftar usaha.")
                }
            }
        }
    }

    fun switchToTenant(tenantCode: String) {
        val currentList = when (val st = _switchTenantState.value) {
            is SwitchTenantState.Ready -> st.tenants
            is SwitchTenantState.Blocked -> st.tenants
            is SwitchTenantState.Error -> st.tenants
            is SwitchTenantState.LoadingList -> st.tenants
            is SwitchTenantState.Switching -> st.tenants
            else -> emptyList()
        }
        _switchTenantState.value = SwitchTenantState.Switching(currentList)
        viewModelScope.launch {
            when (val outcome = authRepository.switchTenant(tenantCode)) {
                is AuthLoginOutcome.Success -> {
                    _switchTenantState.value = SwitchTenantState.Switched(
                        outcome.session.user.name
                    )
                }
                is AuthLoginOutcome.IsolationBlocked -> {
                    _switchTenantState.value = SwitchTenantState.Blocked(outcome.blocked, currentList)
                }
                is AuthLoginOutcome.TenantSelectionRequired -> {
                    _switchTenantState.value = SwitchTenantState.Ready(outcome.tenants)
                }
                is AuthLoginOutcome.Failure -> {
                    _switchTenantState.value = SwitchTenantState.Error(outcome.message, currentList)
                }
            }
        }
    }

    fun dismissSwitchTenantState() {
        _switchTenantState.value = SwitchTenantState.Idle
    }

    fun logoutAllDevices(
        onDone: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        viewModelScope.launch {
            when (val result = authRepository.logoutAllDevices()) {
                is RepositoryResult.Success -> {
                    forceClearUnlockState()
                    _authState.value = AuthState.Idle
                    onDone()
                }
                is RepositoryResult.Error -> onError(result.message)
                is RepositoryResult.Exception -> onError("Gagal keluar dari semua perangkat. Periksa koneksi Anda.")
            }
        }
    }

    fun onTenantCodeChanged() {
        val current = _authState.value as? AuthState.Error ?: return
        if (current.isFailureBanner) {
            _authState.value = AuthState.Idle
            return
        }
        val next = current.copy(tenantCodeError = null, isTenantCodeHighlighted = false)
        if (next.usernameError == null && next.passwordError == null && next.tenantCodeError == null &&
            !next.isUsernameHighlighted && !next.isPasswordHighlighted && !next.isTenantCodeHighlighted
        ) {
            _authState.value = AuthState.Idle
        } else {
            _authState.value = next
        }
    }

    fun onLoginInputChanged(isUsername: Boolean) {
        val current = _authState.value as? AuthState.Error ?: return
        if (current.isFailureBanner) {
            _authState.value = AuthState.Idle
            return
        }
        if (current.isUsernameHighlighted && current.isPasswordHighlighted && current.usernameError == null) {
            // Credential error: clear both highlights cleanly once user edits either input
            _authState.value = AuthState.Idle
            return
        }
        val nextUsernameError = if (isUsername) null else current.usernameError
        val nextPasswordError = if (!isUsername) null else current.passwordError
        val nextUsernameHighlight = if (isUsername) false else current.isUsernameHighlighted
        val nextPasswordHighlight = if (!isUsername) false else current.isPasswordHighlighted
        if (nextUsernameError == null && nextPasswordError == null && !nextUsernameHighlight && !nextPasswordHighlight &&
            current.tenantCodeError == null && !current.isTenantCodeHighlighted
        ) {
            _authState.value = AuthState.Idle
        } else {
            _authState.value = current.copy(
                usernameError = nextUsernameError,
                passwordError = nextPasswordError,
                isUsernameHighlighted = nextUsernameHighlight,
                isPasswordHighlighted = nextPasswordHighlight
            )
        }
    }

    fun onDigit(digit: String) {
        if (digit.length != 1 || !digit[0].isDigit()) return
        var shouldRefreshLockout = false
        val jobToStart: Job? = synchronized(pinInputLock) {
            val currentUnlock = _unlockState.value
            if (currentUnlock is UnlockState.Loading || unlockJob?.isActive == true) {
                return@synchronized null
            }
            if ((currentUnlock is UnlockState.LockedOut && currentUnlock.remainingSeconds > 0L) ||
                lockoutDeadlineElapsedMillis > elapsedRealtimeMillis()
            ) {
                shouldRefreshLockout = true
                return@synchronized null
            }
            if (currentUnlock is UnlockState.WrongPin || currentUnlock is UnlockState.Error) {
                _unlockState.value = UnlockState.Idle
                _pinInput.value = ""
            }
            val currentPin = _pinInput.value
            if (currentPin.length >= CredentialValidator.PIN_MAX_LENGTH) {
                return@synchronized null
            }
            val nextPin = currentPin + digit
            _pinInput.value = nextPin
            if (nextPin.length == CredentialValidator.PIN_MAX_LENGTH) {
                lastSubmittedPin = nextPin
                lockoutCountdownJob?.cancel()
                _unlockState.value = UnlockState.Loading
                createUnlockJobLocked(nextPin)
            } else {
                null
            }
        }
        if (shouldRefreshLockout) {
            refreshPersistedLockout()
            return
        }
        jobToStart?.start()
    }

    fun onBackspace() {
        synchronized(pinInputLock) {
            val currentUnlock = _unlockState.value
            if (currentUnlock is UnlockState.Loading || unlockJob?.isActive == true) {
                return
            }
            if ((currentUnlock is UnlockState.LockedOut && currentUnlock.remainingSeconds > 0L) ||
                lockoutDeadlineElapsedMillis > elapsedRealtimeMillis()
            ) {
                return
            }
            if (currentUnlock is UnlockState.WrongPin || currentUnlock is UnlockState.Error) {
                _unlockState.value = UnlockState.Idle
                _pinInput.value = ""
                return
            }
            val currentPin = _pinInput.value
            if (currentPin.isNotEmpty()) {
                _pinInput.value = currentPin.dropLast(1)
            }
        }
    }

    fun retryLastPin() {
        val candidate = synchronized(pinInputLock) { lastSubmittedPin }
        if (CredentialValidator.isValidPin(candidate)) {
            unlock(candidate)
        } else {
            resetUnlockState()
        }
    }

    fun unlock(pin: String) {
        var shouldRefreshLockout = false
        val jobToStart: Job? = synchronized(pinInputLock) {
            val currentUnlock = _unlockState.value
            if (currentUnlock is UnlockState.Loading || unlockJob?.isActive == true) {
                return@synchronized null
            }
            if ((currentUnlock is UnlockState.LockedOut && currentUnlock.remainingSeconds > 0L) ||
                lockoutDeadlineElapsedMillis > elapsedRealtimeMillis()
            ) {
                shouldRefreshLockout = true
                return@synchronized null
            }
            if (!CredentialValidator.isValidPin(pin)) {
                _pinInput.value = ""
                _unlockState.value = UnlockState.Error(
                    "PIN harus terdiri dari ${CredentialValidator.PIN_MIN_LENGTH} sampai ${CredentialValidator.PIN_MAX_LENGTH} digit angka"
                )
                return@synchronized null
            }
            lastSubmittedPin = pin
            lockoutCountdownJob?.cancel()
            _unlockState.value = UnlockState.Loading
            createUnlockJobLocked(pin)
        }
        if (shouldRefreshLockout) {
            refreshPersistedLockout()
            return
        }
        jobToStart?.start()
    }

    fun unlockWithOwnerBiometric(
        isOwnerRole: Boolean,
        isBiometricEnabled: Boolean,
    ) {
        if (!isOwnerRole || !isBiometricEnabled) {
            return
        }
        var shouldRefreshLockout = false
        val jobToStart: Job? = synchronized(pinInputLock) {
            val currentUnlock = _unlockState.value
            if (currentUnlock is UnlockState.Loading || unlockJob?.isActive == true) {
                return@synchronized null
            }
            if ((currentUnlock is UnlockState.LockedOut && currentUnlock.remainingSeconds > 0L) ||
                lockoutDeadlineElapsedMillis > elapsedRealtimeMillis()
            ) {
                shouldRefreshLockout = true
                return@synchronized null
            }
            _pinInput.value = ""
            lastSubmittedPin = ""
            lockoutCountdownJob?.cancel()
            _unlockState.value = UnlockState.Loading
            val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
                val currentJob = kotlin.coroutines.coroutineContext[Job]
                try {
                    when (val result = authRepository.unlockWithOwnerBiometric()) {
                        is RepositoryResult.Success -> handleUnlockResult(result.data)
                        is RepositoryResult.Error -> {
                            _pinInput.value = ""
                            _unlockState.value = UnlockState.Error(result.message)
                        }
                        is RepositoryResult.Exception -> {
                            _pinInput.value = ""
                            _unlockState.value = UnlockState.Error("Terjadi kesalahan tak terduga. Silakan coba lagi.")
                        }
                    }
                } finally {
                    synchronized(pinInputLock) {
                        if (unlockJob === currentJob) {
                            unlockJob = null
                        }
                        if (_unlockState.value is UnlockState.Loading) {
                            _pinInput.value = ""
                            _unlockState.value = UnlockState.Idle
                        }
                    }
                }
            }
            unlockJob = job
            job
        }
        if (shouldRefreshLockout) {
            refreshPersistedLockout()
            return
        }
        jobToStart?.start()
    }

    fun reportBiometricError(message: String) {
        synchronized(pinInputLock) {
            val current = _unlockState.value
            if (current is UnlockState.Loading ||
                current is UnlockState.LockedOut ||
                unlockJob?.isActive == true ||
                lockoutDeadlineElapsedMillis > elapsedRealtimeMillis()
            ) {
                return
            }
            _pinInput.value = ""
            _unlockState.value = UnlockState.Error(message)
        }
    }

    private fun createUnlockJobLocked(pin: String): Job {
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val currentJob = kotlin.coroutines.coroutineContext[Job]
            try {
                when (val result = authRepository.unlock(pin)) {
                    is RepositoryResult.Success -> handleUnlockResult(result.data)

                    is RepositoryResult.Error -> {
                        _pinInput.value = ""
                        _unlockState.value = UnlockState.Error(
                            message = result.message,
                            isNetworkError = UserFacingErrorMapper.isNetworkErrorCode(result.code),
                            isOfflineVerifierRequired = result.code == "OFFLINE_VERIFIER_UNAVAILABLE" ||
                                result.code == "OFFLINE_VERIFIER_EXPIRED",
                            isInvalidPinError = result.code == ApiErrorCodes.INVALID_PIN ||
                                result.code == ApiErrorCodes.VALIDATION_ERROR,
                        )
                    }

                    is RepositoryResult.Exception -> {
                        _pinInput.value = ""
                        _unlockState.value = UnlockState.Error("Terjadi kesalahan tak terduga. Silakan coba lagi.")
                    }
                }
            } finally {
                synchronized(pinInputLock) {
                    if (unlockJob === currentJob) {
                        unlockJob = null
                    }
                    if (_unlockState.value is UnlockState.Loading) {
                        _pinInput.value = ""
                        _unlockState.value = UnlockState.Idle
                    }
                }
            }
        }
        unlockJob = job
        return job
    }

    private fun handleUnlockResult(result: PinUnlockResult) {
        when (result) {
            PinUnlockResult.Unlocked -> {
                lockoutDeadlineElapsedMillis = 0L
                restoreLockoutJob?.cancel()
                lockoutCountdownJob?.cancel()
                _pinInput.value = ""
                _unlockState.value = UnlockState.Success
            }

            is PinUnlockResult.ForceLogout -> {
                lockoutDeadlineElapsedMillis = 0L
                restoreLockoutJob?.cancel()
                lockoutCountdownJob?.cancel()
                verifiedPasswordForPinReset = null
                _pendingForgotPinReset.value = false
                _pinInput.value = ""
                _authState.value = AuthState.Error(result.message)
                _unlockState.value = UnlockState.ForceLogout(result.message)
            }

            is PinUnlockResult.Failed -> {
                _pinInput.value = ""
                if (result.isLocked) {
                    val nowWall = clockMillis()
                    val initialRemainingMillis = result.remainingLockMillis?.takeIf { it > 0L }
                        ?: result.lockedUntilEpochMillis?.let { (it - nowWall).takeIf { diff -> diff > 0L } }
                        ?: DEFAULT_LOCKOUT_FALLBACK_MILLIS
                    val deadlineElapsedMillis = elapsedRealtimeMillis() + initialRemainingMillis
                    val initialRemainingSeconds = remainingSecondsFromMillis(initialRemainingMillis)
                    val displayLockedUntil = result.lockedUntilEpochMillis?.takeIf { it > nowWall } ?: 0L
                    startLockoutCountdown(
                        message = result.message,
                        displayLockedUntilEpochMillis = displayLockedUntil,
                        deadlineElapsedMillis = deadlineElapsedMillis,
                        initialRemainingSeconds = initialRemainingSeconds,
                    )
                    return
                }
                _unlockState.value = UnlockState.WrongPin(
                    message = result.message,
                    attemptsLeft = result.attemptsLeft
                )
            }
        }
    }

    fun refreshPersistedLockout() {
        val nowElapsed = elapsedRealtimeMillis()
        if (lockoutDeadlineElapsedMillis > nowElapsed) {
            val remaining = remainingSecondsUntilElapsed(lockoutDeadlineElapsedMillis)
            if (remaining > 0L) {
                if (_unlockState.value !is UnlockState.LockedOut) {
                    startLockoutCountdown(
                        message = lockoutMessage,
                        displayLockedUntilEpochMillis = lockoutDisplayUntilEpochMillis,
                        deadlineElapsedMillis = lockoutDeadlineElapsedMillis,
                        initialRemainingSeconds = remaining,
                    )
                }
                return
            }
        }

        restoreLockoutJob?.cancel()
        restoreLockoutJob = viewModelScope.launch {
            val persisted = runCatching { authRepository.readActiveLockout() }.getOrNull() ?: return@launch
            if (!persisted.isLocked) return@launch
            val current = _unlockState.value
            if (current is UnlockState.Success || current is UnlockState.ForceLogout || current is UnlockState.Loading) {
                return@launch
            }
            val nowWall = clockMillis()
            val remainingMillis = persisted.remainingLockMillis?.takeIf { it > 0L }
                ?: DEFAULT_LOCKOUT_FALLBACK_MILLIS
            val candidateDeadline = elapsedRealtimeMillis() + remainingMillis
            if (current !is UnlockState.LockedOut || candidateDeadline > lockoutDeadlineElapsedMillis + 1_000L) {
                startLockoutCountdown(
                    message = persisted.message,
                    displayLockedUntilEpochMillis = persisted.lockedUntilEpochMillis?.takeIf { it > nowWall } ?: 0L,
                    deadlineElapsedMillis = candidateDeadline,
                    initialRemainingSeconds = remainingSecondsFromMillis(remainingMillis),
                )
            }
        }
    }

    private fun startLockoutCountdown(
        message: String,
        displayLockedUntilEpochMillis: Long,
        deadlineElapsedMillis: Long,
        initialRemainingSeconds: Long
    ) {
        lockoutCountdownJob?.cancel()
        lockoutDeadlineElapsedMillis = deadlineElapsedMillis
        lockoutMessage = message
        lockoutDisplayUntilEpochMillis = displayLockedUntilEpochMillis
        _pinInput.value = ""
        _unlockState.value = UnlockState.LockedOut(
            message = message,
            lockedUntilEpochMillis = displayLockedUntilEpochMillis,
            remainingSeconds = initialRemainingSeconds
        )
        lockoutCountdownJob = viewModelScope.launch {
            var remaining = initialRemainingSeconds
            while (remaining > 0L) {
                delay(tickIntervalMillis)
                remaining = remainingSecondsUntilElapsed(deadlineElapsedMillis)
                if (remaining > 0L) {
                    _unlockState.value = UnlockState.LockedOut(
                        message = message,
                        lockedUntilEpochMillis = displayLockedUntilEpochMillis,
                        remainingSeconds = remaining
                    )
                }
            }
            lockoutDeadlineElapsedMillis = 0L
            _unlockState.value = UnlockState.Idle
        }
    }

    private fun remainingSecondsUntilElapsed(deadlineElapsedMillis: Long): Long {
        return remainingSecondsFromMillis(deadlineElapsedMillis - elapsedRealtimeMillis())
    }

    private fun remainingSecondsFromMillis(diffMillis: Long): Long {
        if (diffMillis <= 0L) return 0L
        return (diffMillis + 999L) / 1000L
    }

    fun startForgotPinFlow() {
        synchronized(pinInputLock) {
            unlockJob?.cancel()
            unlockJob = null
            lastSubmittedPin = ""
            _pinInput.value = ""
        }
        restoreLockoutJob?.cancel()
        lockoutDeadlineElapsedMillis = 0L
        lockoutCountdownJob?.cancel()
        _unlockState.value = UnlockState.Idle
        _resetPinState.value = ResetPinState.Idle
        _authState.value = AuthState.Idle
        verifiedPasswordForPinReset = null
        _pendingForgotPinReset.value = true
    }

    fun cancelForgotPinFlow() {
        verifiedPasswordForPinReset = null
        _pendingForgotPinReset.value = false
        _resetPinState.value = ResetPinState.Idle
    }

    fun resetPinAfterLogin(
        newPin: String,
        confirmPin: String,
        currentPasswordInput: String? = null
    ) {
        val resolvedPassword = currentPasswordInput?.takeIf(String::isNotBlank)
            ?: verifiedPasswordForPinReset
        if (resolvedPassword.isNullOrBlank()) {
            _resetPinState.value = ResetPinState.Error("Kata sandi saat ini wajib diisi")
            return
        }
        if (!CredentialValidator.isValidPin(newPin)) {
            _resetPinState.value = ResetPinState.Error(
                "PIN baru harus terdiri dari ${CredentialValidator.PIN_MIN_LENGTH} sampai ${CredentialValidator.PIN_MAX_LENGTH} digit angka"
            )
            return
        }
        if (newPin != confirmPin) {
            _resetPinState.value = ResetPinState.Error("Konfirmasi PIN tidak cocok")
            return
        }

        _resetPinState.value = ResetPinState.Loading
        viewModelScope.launch {
            when (val result = authRepository.resetPinWithPassword(resolvedPassword, newPin)) {
                is RepositoryResult.Success -> {
                    verifiedPasswordForPinReset = null
                    _pendingForgotPinReset.value = false
                    _resetPinState.value = ResetPinState.Success
                }
                is RepositoryResult.Error -> {
                    _resetPinState.value = ResetPinState.Error(result.message)
                }
                is RepositoryResult.Exception -> {
                    _resetPinState.value = ResetPinState.Error("Terjadi kesalahan tak terduga. Silakan coba lagi.")
                }
            }
        }
    }

    fun resetResetPinState() {
        _resetPinState.value = ResetPinState.Idle
    }

    fun resetState() {
        _authState.value = AuthState.Idle
    }

    fun resetUnlockState() {
        if (_unlockState.value is UnlockState.LockedOut) return
        _unlockState.value = UnlockState.Idle
    }

    fun forceClearUnlockState() {
        synchronized(pinInputLock) {
            unlockJob?.cancel()
            unlockJob = null
            lastSubmittedPin = ""
            _pinInput.value = ""
        }
        restoreLockoutJob?.cancel()
        lockoutDeadlineElapsedMillis = 0L
        lockoutCountdownJob?.cancel()
        _unlockState.value = UnlockState.Idle
    }

    fun clearLoginNotice() {
        _loginNotice.value = null
    }

    fun notifyPasswordChanged() {
        synchronized(pinInputLock) {
            unlockJob?.cancel()
            unlockJob = null
            lastSubmittedPin = ""
            _pinInput.value = ""
        }
        restoreLockoutJob?.cancel()
        lockoutDeadlineElapsedMillis = 0L
        lockoutCountdownJob?.cancel()
        verifiedPasswordForPinReset = null
        _pendingForgotPinReset.value = false
        _unlockState.value = UnlockState.Idle
        _authState.value = AuthState.Idle
        _loginNotice.value = PASSWORD_CHANGED_LOGIN_MESSAGE
    }

    fun notifySessionExpired(reason: String? = null) {
        synchronized(pinInputLock) {
            unlockJob?.cancel()
            unlockJob = null
            lastSubmittedPin = ""
            _pinInput.value = ""
        }
        restoreLockoutJob?.cancel()
        lockoutDeadlineElapsedMillis = 0L
        lockoutCountdownJob?.cancel()
        verifiedPasswordForPinReset = null
        _pendingForgotPinReset.value = false
        _loginNotice.value = null
        _unlockState.value = UnlockState.Idle
        _authState.value = AuthState.Error(
            message = reason?.takeIf(String::isNotBlank) ?: "Sesi telah berakhir. Silakan login kembali.",
            isFailureBanner = true,
        )
    }

    override fun onCleared() {
        synchronized(pinInputLock) {
            unlockJob?.cancel()
            unlockJob = null
            _pinInput.value = ""
        }
        restoreLockoutJob?.cancel()
        lockoutDeadlineElapsedMillis = 0L
        lockoutCountdownJob?.cancel()
        verifiedPasswordForPinReset = null
        super.onCleared()
    }

    companion object {
        const val PASSWORD_CHANGED_LOGIN_MESSAGE = "Password diubah, silakan login kembali"
        private const val DEFAULT_LOCKOUT_FALLBACK_MILLIS = 30_000L

        fun factory(authRepository: AuthRepository): ViewModelProvider.Factory {
            return viewModelFactory {
                AuthViewModel(
                    authRepository = authRepository,
                    elapsedRealtimeMillis = { defaultElapsedRealtimeMillis() },
                )
            }
        }
    }
}
