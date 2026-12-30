package id.dagara.app.data.repository

import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.isolation.TenantIsolationResult
import id.dagara.app.data.local.isolation.TenantLocalIsolationManager
import id.dagara.app.data.model.AuthenticatedSession
import id.dagara.app.data.model.AuthenticatedUser
import id.dagara.app.data.model.UserProfile
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.remote.TenantOption
import id.dagara.app.data.remote.v1.MembersV1Api
import id.dagara.app.data.remote.v1.UpdateMemberV1RequestDto
import id.dagara.app.data.remote.dto.AuthDataDto
import id.dagara.app.data.remote.dto.AuthDtoMapper
import id.dagara.app.data.remote.dto.CashierLoginRequestDto
import id.dagara.app.data.remote.dto.ChangePasswordRequestDto
import id.dagara.app.data.remote.dto.ChangePinRequestDto
import id.dagara.app.data.remote.dto.DeviceSessionDto
import id.dagara.app.data.remote.dto.ForgotPasswordRequestDto
import id.dagara.app.data.remote.dto.LogoutRequestDto
import id.dagara.app.data.remote.dto.OwnerLoginRequestDto
import id.dagara.app.data.remote.dto.ResetOwnerPinRequestDto
import id.dagara.app.data.remote.dto.ResetPasswordOtpRequestDto
import id.dagara.app.data.remote.dto.ResetPinWithCodeRequestDto
import id.dagara.app.data.remote.dto.SwitchTenantRequestDto
import id.dagara.app.data.remote.dto.VerifyPinResetCodeRequestDto
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.SettingsV1Api
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.data.validation.CredentialValidator
import id.dagara.app.navigation.AppAccessPolicy
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface PinUnlockResult {
    data object Unlocked : PinUnlockResult
    data class Failed(
        val message: String,
        val attemptsLeft: Int,
        val lockedUntilEpochMillis: Long? = null,
        val isLocked: Boolean = false,
        val remainingLockMillis: Long? = null,
        val totalLockMillis: Long? = null,
    ) : PinUnlockResult
    data class ForceLogout(val message: String) : PinUnlockResult
}

data class ForgotPinChallenge(
    val maskedEmail: String,
    val recipient: String,
    val expiresAt: String? = null,
    val resendAfterSeconds: Int = 59,
)

data class PinResetVerification(
    val resetToken: String,
    val expiresAt: String? = null,
)

sealed interface AuthLoginOutcome {
    data class Success(
        val session: AuthenticatedSession,
        val mustChangePassword: Boolean = false,
    ) : AuthLoginOutcome

    data class TenantSelectionRequired(
        val tenants: List<TenantOption>,
        val message: String,
    ) : AuthLoginOutcome

    data class IsolationBlocked(
        val blocked: TenantIsolationResult.Blocked,
    ) : AuthLoginOutcome

    data class Failure(
        val code: String,
        val message: String,
        val retryAfterSeconds: Long? = null,
    ) : AuthLoginOutcome
}

interface AuthRepository {
    suspend fun login(username: String, password: String): RepositoryResult<AuthenticatedSession>

    suspend fun loginOwner(
        email: String,
        password: String,
        tenantCode: String? = null,
    ): AuthLoginOutcome = login(email, password).toLoginOutcome()

    suspend fun loginCashier(
        tenantCode: String,
        username: String,
        password: String,
    ): AuthLoginOutcome = login(username, password).toLoginOutcome()

    suspend fun readLastCashierTenantCode(): String? = null

    suspend fun readLastLoginMode(): String? = null

    suspend fun saveLastLoginMode(mode: String) {}

    suspend fun refreshMe(): RepositoryResult<SessionUser> =
        RepositoryResult.Error("UNSUPPORTED", "Pembaruan profil sesi tidak tersedia")

    suspend fun getOwnerTenants(): RepositoryResult<List<TenantOption>> =
        RepositoryResult.Success(emptyList())

    suspend fun switchTenant(tenantCode: String): AuthLoginOutcome =
        AuthLoginOutcome.Failure("UNSUPPORTED", "Pindah usaha tidak tersedia")

    suspend fun forgotPassword(email: String): RepositoryResult<String> =
        RepositoryResult.Error("UNSUPPORTED", "Lupa kata sandi tidak tersedia")

    suspend fun resetPasswordWithOtp(
        email: String,
        code: String,
        newPassword: String,
    ): RepositoryResult<Unit> =
        RepositoryResult.Error("UNSUPPORTED", "Reset kata sandi tidak tersedia")

    suspend fun logoutCurrentDevice() {}

    suspend fun logoutAllDevices(): RepositoryResult<Unit> = RepositoryResult.Success(Unit)

    suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult>

    suspend fun verifyCurrentPinLocally(pin: String): RepositoryResult<PinUnlockResult> = unlock(pin)

    suspend fun readActiveLockout(): PinUnlockResult.Failed? = null

    suspend fun unlockWithOwnerBiometric(): RepositoryResult<PinUnlockResult> =
        RepositoryResult.Error("UNSUPPORTED", "Buka kunci biometrik tidak tersedia.")

    suspend fun resetPinWithPassword(currentPassword: String, newPin: String): RepositoryResult<Unit>

    suspend fun requestForgotPinCode(): RepositoryResult<ForgotPinChallenge> =
        RepositoryResult.Error("UNSUPPORTED", "Lupa PIN tidak tersedia")

    suspend fun verifyPinResetCode(code: String): RepositoryResult<PinResetVerification> =
        RepositoryResult.Error("UNSUPPORTED", "Verifikasi kode PIN tidak tersedia")

    suspend fun resetPinWithCode(resetToken: String, newPin: String): RepositoryResult<Unit> =
        RepositoryResult.Error("UNSUPPORTED", "Reset PIN tidak tersedia")

    suspend fun getProfile(): RepositoryResult<UserProfile>

    suspend fun updateProfile(
        name: String,
        username: String,
        email: String?,
    ): RepositoryResult<UserProfile> = getProfile()

    suspend fun changeMyPassword(oldPassword: String, newPassword: String): RepositoryResult<Unit>

    suspend fun changeMyPin(oldPin: String, newPin: String): RepositoryResult<Unit>

    suspend fun getActiveSessions(): RepositoryResult<List<DeviceSessionDto>> =
        RepositoryResult.Success(emptyList())

    suspend fun revokeSession(familyId: String): RepositoryResult<Unit> =
        RepositoryResult.Error("UNSUPPORTED", "Cabut sesi tidak didukung.")
}

private fun RepositoryResult<AuthenticatedSession>.toLoginOutcome(): AuthLoginOutcome = when (this) {
    is RepositoryResult.Success -> AuthLoginOutcome.Success(data, mustChangePassword = false)
    is RepositoryResult.Error -> AuthLoginOutcome.Failure(code, message, retryAfterSeconds)
    is RepositoryResult.Exception -> AuthLoginOutcome.Failure("EXCEPTION", throwable.message ?: "Terjadi kesalahan.")
}

class RemoteAuthRepository private constructor(
    authApiProvider: () -> AuthApi,
    private val sessionManager: SessionManager,
    private val deviceIdProvider: () -> String = { "android-unknown" },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val membersV1ApiProvider: (() -> MembersV1Api)? = null,
    private val settingsV1ApiProvider: (() -> SettingsV1Api)? = null,
    private val tenantLocalIsolationManager: TenantLocalIsolationManager? = null,
    private val localAppSettingsDataSource: LocalAppSettingsDataSource? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    pinUnlockService: PinUnlockService? = null,
    private val onLoginSuccess: (suspend () -> Unit)? = null,
    private val onBeforeSessionActivated: (suspend () -> Unit)? = null,
) : AuthRepository {
    constructor(
        authApi: AuthApi,
        sessionManager: SessionManager,
        membersV1ApiProvider: (() -> MembersV1Api)? = null,
    ) : this({ authApi }, sessionManager, membersV1ApiProvider = membersV1ApiProvider)

    constructor(
        sessionManager: SessionManager,
        authApiProvider: () -> AuthApi,
        deviceIdProvider: () -> String = { "android-unknown" },
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        membersV1ApiProvider: (() -> MembersV1Api)? = null,
        settingsV1ApiProvider: (() -> SettingsV1Api)? = null,
        tenantLocalIsolationManager: TenantLocalIsolationManager? = null,
        localAppSettingsDataSource: LocalAppSettingsDataSource? = null,
        clockMillis: () -> Long = { System.currentTimeMillis() },
        pinUnlockService: PinUnlockService? = null,
        onLoginSuccess: (suspend () -> Unit)? = null,
        onBeforeSessionActivated: (suspend () -> Unit)? = null,
    ) : this(
        authApiProvider,
        sessionManager,
        deviceIdProvider,
        ioDispatcher,
        membersV1ApiProvider,
        settingsV1ApiProvider,
        tenantLocalIsolationManager,
        localAppSettingsDataSource,
        clockMillis,
        pinUnlockService,
        onLoginSuccess,
        onBeforeSessionActivated,
    )

    private val authApi: AuthApi by lazy(authApiProvider)
    private val membersV1Api: MembersV1Api? by lazy { membersV1ApiProvider?.invoke() }
    private val settingsV1Api: SettingsV1Api? by lazy { settingsV1ApiProvider?.invoke() }
    private val resolvedPinUnlockService: PinUnlockService = pinUnlockService ?: DefaultPinUnlockService(
        authApiProvider = authApiProvider,
        sessionManager = sessionManager,
        deviceIdProvider = deviceIdProvider,
        verifierStore = InMemoryOfflinePinVerifierStore(),
        ioDispatcher = ioDispatcher,
        clockMillis = clockMillis,
    )

    override suspend fun login(
        username: String,
        password: String,
    ): RepositoryResult<AuthenticatedSession> {
        val trimmed = username.trim()
        val outcome = if (trimmed.contains('@')) {
            loginOwner(email = trimmed, password = password, tenantCode = null)
        } else {
            val savedTenant = readLastCashierTenantCode().orEmpty()
            if (savedTenant.isBlank()) {
                return RepositoryResult.Error("VALIDATION_ERROR", "Kode usaha dan username wajib diisi")
            }
            loginCashier(tenantCode = savedTenant, username = trimmed, password = password)
        }
        return when (outcome) {
            is AuthLoginOutcome.Success -> RepositoryResult.Success(outcome.session)
            is AuthLoginOutcome.TenantSelectionRequired -> RepositoryResult.Error(
                code = ApiErrorCodes.TENANT_SELECTION_REQUIRED,
                message = outcome.message,
            )
            is AuthLoginOutcome.IsolationBlocked -> RepositoryResult.Error(
                code = TENANT_ISOLATION_BLOCKED_CODE,
                message = outcome.blocked.toIndonesianMessage(),
            )
            is AuthLoginOutcome.Failure -> RepositoryResult.Error(outcome.code, outcome.message)
        }
    }

    override suspend fun loginOwner(
        email: String,
        password: String,
        tenantCode: String?,
    ): AuthLoginOutcome {
        val trimmedEmail = email.trim()
        if (trimmedEmail.isBlank() || password.isBlank()) {
            return AuthLoginOutcome.Failure("VALIDATION_ERROR", "Email dan kata sandi wajib diisi")
        }
        val normalizedTenant = tenantCode?.trim()?.takeIf(String::isNotBlank)
        val result = safeApiCall {
            authApi.ownerLogin(
                OwnerLoginRequestDto(
                    email = trimmedEmail,
                    password = password,
                    tenantCode = normalizedTenant,
                    deviceId = deviceIdProvider(),
                    clientType = DEFAULT_CLIENT_TYPE,
                )
            )
        }
        return when (result) {
            is NetworkResult.Success -> {
                val auth = result.data.data
                    ?: return AuthLoginOutcome.Failure("LOGIN_FAILED", "Respons login dari server tidak lengkap.")
                val outcome = applyAuthenticatedSession(auth)
                if (outcome is AuthLoginOutcome.Success) {
                    withContext(ioDispatcher) {
                        localAppSettingsDataSource?.setLastLoginMode(LOGIN_MODE_OWNER)
                    }
                    if (auth.tenant.code.isNotBlank()) {
                        upsertCachedOwnerTenant(
                            TenantOption(
                                id = auth.tenant.id,
                                code = auth.tenant.code,
                                name = auth.tenant.name,
                                status = auth.tenant.status,
                            )
                        )
                    }
                }
                outcome
            }
            is NetworkResult.Error -> {
                if (result.code == ApiErrorCodes.TENANT_SELECTION_REQUIRED) {
                    val tenants = result.parsedError?.tenants.orEmpty()
                    if (tenants.isNotEmpty()) {
                        withContext(ioDispatcher) {
                            sessionManager.saveCachedOwnerTenants(tenants)
                        }
                    }
                    AuthLoginOutcome.TenantSelectionRequired(
                        tenants = tenants,
                        message = result.message,
                    )
                } else {
                    AuthLoginOutcome.Failure(result.code, result.message, result.retryAfterSeconds)
                }
            }
            is NetworkResult.Exception -> AuthLoginOutcome.Failure(
                code = "EXCEPTION",
                message = result.e.message ?: "Terjadi kesalahan saat login.",
            )
        }
    }

    override suspend fun loginCashier(
        tenantCode: String,
        username: String,
        password: String,
    ): AuthLoginOutcome {
        val trimmedCode = tenantCode.trim()
        val trimmedUsername = username.trim()
        if (trimmedCode.isBlank()) {
            return AuthLoginOutcome.Failure("VALIDATION_ERROR", "Kode usaha wajib diisi")
        }
        if (trimmedUsername.isBlank() || password.isBlank()) {
            return AuthLoginOutcome.Failure("VALIDATION_ERROR", "Username dan kata sandi wajib diisi")
        }
        val result = safeApiCall {
            authApi.cashierLogin(
                CashierLoginRequestDto(
                    tenantCode = trimmedCode,
                    username = trimmedUsername,
                    password = password,
                    deviceId = deviceIdProvider(),
                    clientType = DEFAULT_CLIENT_TYPE,
                )
            )
        }
        return when (result) {
            is NetworkResult.Success -> {
                val auth = result.data.data
                    ?: return AuthLoginOutcome.Failure("LOGIN_FAILED", "Respons login dari server tidak lengkap.")
                val outcome = applyAuthenticatedSession(auth)
                if (outcome is AuthLoginOutcome.Success) {
                    val resolvedCode = auth.tenant.code.ifBlank { trimmedCode }
                    withContext(ioDispatcher) {
                        sessionManager.saveLastCashierTenantCode(resolvedCode)
                        localAppSettingsDataSource?.setLastCashierTenantCode(resolvedCode)
                        localAppSettingsDataSource?.setLastLoginMode(LOGIN_MODE_CASHIER)
                    }
                }
                outcome
            }
            is NetworkResult.Error -> AuthLoginOutcome.Failure(result.code, result.message, result.retryAfterSeconds)
            is NetworkResult.Exception -> AuthLoginOutcome.Failure(
                code = "EXCEPTION",
                message = result.e.message ?: "Terjadi kesalahan saat login.",
            )
        }
    }

    override suspend fun readLastCashierTenantCode(): String? {
        return withContext(ioDispatcher) {
            localAppSettingsDataSource?.getLastCashierTenantCode()
                ?: sessionManager.readLastCashierTenantCode()
        }
    }

    override suspend fun readLastLoginMode(): String? {
        return withContext(ioDispatcher) {
            localAppSettingsDataSource?.getLastLoginMode()
        }
    }

    override suspend fun saveLastLoginMode(mode: String) {
        withContext(ioDispatcher) {
            localAppSettingsDataSource?.setLastLoginMode(mode)
        }
    }

    override suspend fun refreshMe(): RepositoryResult<SessionUser> {
        if (!sessionManager.hasAccessToken()) {
            return RepositoryResult.Error("AUTH_REQUIRED", "Sesi login tidak tersedia")
        }
        return safeApiCall { authApi.getMe() }
            .toRepositoryResult { envelope ->
                val me = envelope.data
                if (me == null) {
                    RepositoryResult.Error("INVALID_PROFILE", "Profil sesi tidak valid")
                } else {
                    val existing = sessionManager.readSessionUser()
                    val sessionUser = me.toSessionUser(existing)
                    withContext(ioDispatcher) {
                        sessionManager.updateSessionUser(sessionUser)
                        syncTenantSettingsBestEffort(sessionUser.tenantId, sessionUser.tenantCode, sessionUser.tenantName)
                    }
                    RepositoryResult.Success(sessionUser)
                }
            }
    }

    override suspend fun getOwnerTenants(): RepositoryResult<List<TenantOption>> {
        if (!sessionManager.hasAccessToken()) {
            return RepositoryResult.Error("AUTH_REQUIRED", "Sesi login tidak tersedia")
        }
        val cached = withContext(ioDispatcher) { sessionManager.readCachedOwnerTenants() }
        val result = safeApiCall { authApi.getOwnerTenants() }
        return when (result) {
            is NetworkResult.Success -> {
                val parsed = AuthDtoMapper.extractOwnerTenants(result.data.data)
                if (parsed.isNotEmpty()) {
                    withContext(ioDispatcher) { sessionManager.saveCachedOwnerTenants(parsed) }
                    RepositoryResult.Success(parsed)
                } else if (cached.isNotEmpty()) {
                    RepositoryResult.Success(cached)
                } else {
                    RepositoryResult.Success(currentTenantAsOptionList())
                }
            }
            is NetworkResult.Error -> {
                if (cached.isNotEmpty()) {
                    RepositoryResult.Success(cached)
                } else {
                    val fallback = currentTenantAsOptionList()
                    if (fallback.isNotEmpty()) {
                        RepositoryResult.Success(fallback)
                    } else {
                        RepositoryResult.Error(result.code, result.message)
                    }
                }
            }
            is NetworkResult.Exception -> {
                if (cached.isNotEmpty()) {
                    RepositoryResult.Success(cached)
                } else {
                    val fallback = currentTenantAsOptionList()
                    if (fallback.isNotEmpty()) {
                        RepositoryResult.Success(fallback)
                    } else {
                        RepositoryResult.Exception(result.e)
                    }
                }
            }
        }
    }

    override suspend fun switchTenant(tenantCode: String): AuthLoginOutcome {
        val trimmedCode = tenantCode.trim()
        if (trimmedCode.isBlank()) {
            return AuthLoginOutcome.Failure("VALIDATION_ERROR", "Kode usaha tidak valid")
        }
        if (!sessionManager.hasAccessToken()) {
            return AuthLoginOutcome.Failure("AUTH_REQUIRED", "Sesi login tidak tersedia")
        }
        val result = safeApiCall {
            authApi.switchTenant(
                SwitchTenantRequestDto(
                    tenantCode = trimmedCode,
                    deviceId = deviceIdProvider(),
                    clientType = DEFAULT_CLIENT_TYPE,
                )
            )
        }
        return when (result) {
            is NetworkResult.Success -> {
                val auth = result.data.data
                    ?: return AuthLoginOutcome.Failure("SWITCH_TENANT_FAILED", "Respons pindah usaha tidak lengkap.")
                // Orangnya sama dan sudah memasukkan PIN; yang sempat terkunci selagi berpindah tetap terkunci.
                applyAuthenticatedSession(auth, requirePin = sessionManager.requiresPinUnlock())
            }
            is NetworkResult.Error -> AuthLoginOutcome.Failure(result.code, result.message, result.retryAfterSeconds)
            is NetworkResult.Exception -> AuthLoginOutcome.Failure(
                code = "EXCEPTION",
                message = result.e.message ?: "Gagal berpindah usaha.",
            )
        }
    }

    override suspend fun forgotPassword(email: String): RepositoryResult<String> {
        val trimmed = email.trim()
        if (trimmed.isBlank() || !EMAIL_PATTERN.matches(trimmed)) {
            return RepositoryResult.Error("VALIDATION_ERROR", "Masukkan alamat email yang valid.")
        }
        return safeApiCall { authApi.forgotPassword(ForgotPasswordRequestDto(email = trimmed)) }
            .toRepositoryResult { envelope ->
                val message = envelope.data?.message?.takeIf(String::isNotBlank)
                    ?: DEFAULT_FORGOT_PASSWORD_MESSAGE
                RepositoryResult.Success(message)
            }
    }

    override suspend fun resetPasswordWithOtp(
        email: String,
        code: String,
        newPassword: String,
    ): RepositoryResult<Unit> {
        val trimmedEmail = email.trim()
        val trimmedCode = code.trim()
        if (trimmedEmail.isBlank() || !EMAIL_PATTERN.matches(trimmedEmail)) {
            return RepositoryResult.Error("VALIDATION_ERROR", "Alamat email tidak valid.")
        }
        if (!OTP_CODE_PATTERN.matches(trimmedCode)) {
            return RepositoryResult.Error("VALIDATION_ERROR", "Kode OTP harus terdiri dari 6 digit angka.")
        }
        CredentialValidator.validatePassword(
            password = newPassword,
            requiredMessage = "Password baru wajib diisi",
            minMessage = "Password baru minimal ${CredentialValidator.PASSWORD_MIN_LENGTH} karakter",
            maxMessage = "Password baru maksimal ${CredentialValidator.PASSWORD_MAX_LENGTH} karakter",
        )?.let { msg ->
            return RepositoryResult.Error("VALIDATION_ERROR", msg)
        }
        return safeApiCall {
            authApi.resetPasswordWithOtp(
                ResetPasswordOtpRequestDto(
                    email = trimmedEmail,
                    code = trimmedCode,
                    newPassword = newPassword,
                )
            )
        }.toRepositoryResult { RepositoryResult.Success(Unit) }
    }

    override suspend fun logoutCurrentDevice() {
        withContext(ioDispatcher) {
            sessionManager.logout()
        }
    }

    override suspend fun logoutAllDevices(): RepositoryResult<Unit> {
        val result = safeApiCall { authApi.logoutAll() }
            .toRepositoryResult { RepositoryResult.Success(Unit) }
        if (result is RepositoryResult.Success) {
            withContext(ioDispatcher) {
                sessionManager.clearSession()
            }
        }
        return result
    }

    override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> =
        resolvedPinUnlockService.unlock(pin)

    override suspend fun verifyCurrentPinLocally(pin: String): RepositoryResult<PinUnlockResult> =
        resolvedPinUnlockService.verifyPinLocally(pin)

    override suspend fun readActiveLockout(): PinUnlockResult.Failed? =
        resolvedPinUnlockService.readActiveLockout()

    override suspend fun unlockWithOwnerBiometric(): RepositoryResult<PinUnlockResult> =
        withContext(ioDispatcher) {
            if (!sessionManager.hasAccessToken()) {
                return@withContext RepositoryResult.Error("AUTH_REQUIRED", "Sesi login tidak tersedia")
            }
            val sessionUser = sessionManager.readSessionUser()
            if (!sessionUser?.role?.trim().equals("OWNER", ignoreCase = true)) {
                return@withContext RepositoryResult.Error(
                    "FORBIDDEN",
                    "Buka kunci biometrik hanya tersedia untuk pemilik.",
                )
            }
            val activeLockout = resolvedPinUnlockService.readActiveLockout()
            if (activeLockout != null && activeLockout.isLocked) {
                return@withContext RepositoryResult.Success(activeLockout)
            }
            runSuspendCatching {
                onBeforeSessionActivated?.invoke()
            }
            sessionManager.markPinUnlocked()
            RepositoryResult.Success(PinUnlockResult.Unlocked)
        }

    /**
     * Owner PIN reset while keeping the session authenticated (`POST /api/v1/auth/me/pin/reset`).
     * Cashiers cannot self-reset PIN and must ask the store owner.
     */
    override suspend fun resetPinWithPassword(currentPassword: String, newPin: String): RepositoryResult<Unit> {
        val sessionUser = sessionManager.readSessionUser()
        if (sessionUser != null && !sessionUser.role.trim().equals("OWNER", ignoreCase = true)) {
            return RepositoryResult.Error("FORBIDDEN", "Minta pemilik toko untuk mereset PIN akun Anda.")
        }
        if (currentPassword.isBlank()) {
            return RepositoryResult.Error("VALIDATION_ERROR", "Kata sandi wajib diisi")
        }
        CredentialValidator.validateNewPin(
            pin = newPin,
            requiredMessage = "PIN baru wajib diisi.",
            formatMessage = "PIN baru harus terdiri dari ${CredentialValidator.PIN_EXACT_LENGTH} digit angka",
        )?.let { msg ->
            val errCode = if (msg == CredentialValidator.WEAK_PIN_MESSAGE) ApiErrorCodes.PIN_TOO_WEAK else "VALIDATION_ERROR"
            return RepositoryResult.Error(errCode, msg)
        }
        val result = safeApiCall {
            authApi.resetOwnerPin(
                ResetOwnerPinRequestDto(
                    password = currentPassword,
                    newPin = newPin,
                )
            )
        }.toRepositoryResult { RepositoryResult.Success(Unit) }
            .asWrongPassword("Kata sandi salah.")
        if (result is RepositoryResult.Success) {
            resolvedPinUnlockService.recordOnlineVerifiedPin(newPin)
            runSuspendCatching {
                onBeforeSessionActivated?.invoke()
            }
            sessionManager.markPinUnlocked()
        } else {
            handleCredentialMaxAttemptsIfNeeded(result)
        }
        return result
    }

    override suspend fun requestForgotPinCode(): RepositoryResult<ForgotPinChallenge> {
        if (!sessionManager.hasAccessToken()) {
            val message = "Sesi Anda telah habis. Silakan login kembali."
            withContext(ioDispatcher) { sessionManager.handleUnauthorized(message) }
            return RepositoryResult.Error(ApiErrorCodes.UNAUTHORIZED, message, httpStatus = 401)
        }
        val result = safeApiCall { authApi.forgotPin() }.toRepositoryResult { envelope ->
            val data = envelope.data
            if (data == null || data.maskedEmail.isBlank()) {
                RepositoryResult.Error(ApiErrorCodes.INVALID_RESPONSE, "Respons permintaan kode tidak lengkap.")
            } else {
                RepositoryResult.Success(
                    ForgotPinChallenge(
                        maskedEmail = data.maskedEmail.trim(),
                        recipient = data.recipient.trim().uppercase(Locale.ROOT).ifBlank { "SELF" },
                        expiresAt = data.expiresAt,
                        resendAfterSeconds = data.resendAfterSeconds.coerceAtLeast(0),
                    )
                )
            }
        }
        handleUnauthorizedIfNeeded(result)
        return result
    }

    override suspend fun verifyPinResetCode(code: String): RepositoryResult<PinResetVerification> {
        val trimmedCode = code.trim()
        if (!OTP_CODE_PATTERN.matches(trimmedCode)) {
            return RepositoryResult.Error(ApiErrorCodes.VALIDATION_ERROR, "Masukkan 6 angka.")
        }
        if (!sessionManager.hasAccessToken()) {
            val message = "Sesi Anda telah habis. Silakan login kembali."
            withContext(ioDispatcher) { sessionManager.handleUnauthorized(message) }
            return RepositoryResult.Error(ApiErrorCodes.UNAUTHORIZED, message, httpStatus = 401)
        }
        val result = safeApiCall {
            authApi.verifyPinResetCode(VerifyPinResetCodeRequestDto(code = trimmedCode))
        }.toRepositoryResult { envelope ->
            val data = envelope.data
            if (data == null || data.resetToken.isBlank()) {
                RepositoryResult.Error(ApiErrorCodes.INVALID_RESPONSE, "Respons verifikasi kode tidak lengkap.")
            } else {
                RepositoryResult.Success(
                    PinResetVerification(
                        resetToken = data.resetToken,
                        expiresAt = data.expiresAt,
                    )
                )
            }
        }
        handleUnauthorizedIfNeeded(result)
        return result
    }

    override suspend fun resetPinWithCode(resetToken: String, newPin: String): RepositoryResult<Unit> {
        val trimmedToken = resetToken.trim()
        if (trimmedToken.isEmpty()) {
            return RepositoryResult.Error(
                ApiErrorCodes.PIN_RESET_TOKEN_INVALID,
                "Sesi kode sudah kedaluwarsa. Minta kode baru.",
            )
        }
        CredentialValidator.validateNewPin(
            pin = newPin,
            requiredMessage = "Masukkan 6 angka.",
            formatMessage = "Masukkan 6 angka.",
        )?.let { msg ->
            val errCode = if (msg == CredentialValidator.WEAK_PIN_MESSAGE) {
                ApiErrorCodes.PIN_TOO_WEAK
            } else {
                ApiErrorCodes.VALIDATION_ERROR
            }
            return RepositoryResult.Error(errCode, msg)
        }
        if (!sessionManager.hasAccessToken()) {
            val message = "Sesi Anda telah habis. Silakan login kembali."
            withContext(ioDispatcher) { sessionManager.handleUnauthorized(message) }
            return RepositoryResult.Error(ApiErrorCodes.UNAUTHORIZED, message, httpStatus = 401)
        }
        val result = safeApiCall {
            authApi.resetPinWithCode(
                ResetPinWithCodeRequestDto(
                    resetToken = trimmedToken,
                    newPin = newPin,
                )
            )
        }.toRepositoryResult { envelope ->
            val updated = envelope.data?.updated ?: false
            if (updated) {
                RepositoryResult.Success(Unit)
            } else {
                RepositoryResult.Error(ApiErrorCodes.INVALID_RESPONSE, "PIN belum tersimpan. Coba lagi.")
            }
        }
        if (result is RepositoryResult.Success) {
            resolvedPinUnlockService.recordOnlineVerifiedPin(newPin)
        } else {
            handleUnauthorizedIfNeeded(result)
        }
        return result
    }

    override suspend fun getProfile(): RepositoryResult<UserProfile> {
        val existing = sessionManager.readSessionUser()
            ?: return RepositoryResult.Error("AUTH_REQUIRED", "Sesi login tidak tersedia")
        return safeApiCall { authApi.getMe() }
            .toRepositoryResult { envelope ->
                val me = envelope.data
                if (me == null) {
                    RepositoryResult.Error("INVALID_PROFILE", "Profil pengguna tidak valid")
                } else {
                    val updatedSession = me.toSessionUser(existing)
                    withContext(ioDispatcher) {
                        sessionManager.updateSessionUser(updatedSession)
                    }
                    RepositoryResult.Success(
                        UserProfile(
                            id = updatedSession.userId,
                            username = updatedSession.username ?: updatedSession.email ?: updatedSession.name,
                            name = updatedSession.name,
                            role = updatedSession.role,
                            email = updatedSession.email,
                            isActive = updatedSession.isActive,
                            joinedAt = updatedSession.joinedAt,
                            lastLoginAt = updatedSession.lastLoginAt,
                        )
                    )
                }
            }
    }

    override suspend fun updateProfile(
        name: String,
        username: String,
        email: String?,
    ): RepositoryResult<UserProfile> {
        val trimmedName = name.trim()
        val trimmedUsername = username.trim()
        val normalizedEmail = email?.trim()?.takeIf { it.isNotBlank() }

        val sessionUser = sessionManager.readSessionUser()
            ?: return RepositoryResult.Error("AUTH_REQUIRED", "Sesi login tidak tersedia")
        val isOwnerWithoutUsername = sessionUser.role.trim().equals("OWNER", ignoreCase = true) &&
            sessionUser.username.isNullOrBlank() &&
            (trimmedUsername.isEmpty() ||
                trimmedUsername.equals(sessionUser.email, ignoreCase = true) ||
                trimmedUsername.equals(sessionUser.name, ignoreCase = true))

        if (trimmedName.length !in 2..100) {
            return RepositoryResult.Error("VALIDATION_ERROR", "Nama harus terdiri dari 2 sampai 100 karakter.")
        }
        if (!isOwnerWithoutUsername && !trimmedUsername.matches(USERNAME_PATTERN)) {
            return RepositoryResult.Error(
                "VALIDATION_ERROR",
                "Username minimal 3 karakter (huruf, angka, titik, garis bawah, atau hubung).",
            )
        }
        if (normalizedEmail != null && (normalizedEmail.length > 150 || !normalizedEmail.matches(EMAIL_PATTERN))) {
            return RepositoryResult.Error("VALIDATION_ERROR", "Format email tidak valid.")
        }

        val api = membersV1Api
            ?: return saveProfileLocally(
                sessionUser = sessionUser,
                id = sessionUser.userId,
                name = trimmedName,
                username = if (isOwnerWithoutUsername) sessionUser.username else trimmedUsername,
                role = sessionUser.role,
                email = normalizedEmail,
                isActive = sessionUser.isActive,
                joinedAt = sessionUser.joinedAt,
                lastLoginAt = sessionUser.lastLoginAt,
            )

        if (!sessionUser.role.trim().equals("OWNER", ignoreCase = true)) {
            return RepositoryResult.Error(
                "FORBIDDEN",
                "Pengubahan profil hanya dapat dilakukan oleh pemilik.",
            )
        }

        val collectedMembers = mutableListOf<id.dagara.app.data.remote.v1.MemberV1Dto>()
        var currentPage = 1
        var totalPages = 1
        var matchedEarly: id.dagara.app.data.remote.v1.MemberV1Dto? = null
        while (currentPage <= totalPages && currentPage <= 50) {
            val pageRes = safeApiCall { api.listMembers(page = currentPage, limit = 100) }
                .toRepositoryResult { response ->
                    val list = response.data
                    if (list == null) {
                        RepositoryResult.Error(
                            "MEMBERS_FAILED",
                            "Profil pengguna gagal dimuat dari server.",
                        )
                    } else {
                        RepositoryResult.Success(list to (response.paginationMeta()?.totalPages?.coerceAtLeast(1) ?: 1))
                    }
                }
            when (pageRes) {
                is RepositoryResult.Error -> return pageRes
                is RepositoryResult.Exception -> return pageRes
                is RepositoryResult.Success -> {
                    val (list, pages) = pageRes.data
                    totalPages = pages
                    collectedMembers.addAll(list)
                    matchedEarly = list.firstOrNull { dto ->
                        (!sessionUser.membershipId.isNullOrBlank() && dto.id == sessionUser.membershipId) ||
                            (!sessionUser.userId.isNullOrBlank() && dto.userId == sessionUser.userId) ||
                            (!sessionUser.username.isNullOrBlank() &&
                                dto.username.equals(sessionUser.username, ignoreCase = true))
                    }
                    if (matchedEarly != null || list.isEmpty()) break
                    currentPage++
                }
            }
        }

        val targetMember = matchedEarly ?: collectedMembers.firstOrNull { dto ->
            dto.name.equals(sessionUser.name, ignoreCase = true) &&
                dto.role.equals(sessionUser.role, ignoreCase = true)
        } ?: return RepositoryResult.Error(
            "PROFILE_NOT_FOUND",
            "Akun pengguna tidak ditemukan di daftar anggota.",
        )

        val updateRes = safeApiCall {
            api.updateMember(
                id = targetMember.id,
                request = UpdateMemberV1RequestDto(
                    name = trimmedName,
                    role = id.dagara.app.data.repository.v1.V1MemberRepository.normalizeMemberRole(
                        targetMember.role.ifBlank { "OWNER" }
                    ),
                    status = id.dagara.app.data.repository.v1.V1MemberRepository.normalizeMemberStatus(
                        targetMember.status
                    ),
                    username = if (isOwnerWithoutUsername) {
                        targetMember.username?.trim()?.takeIf { it.isNotBlank() }
                    } else {
                        trimmedUsername.takeIf { it.isNotBlank() } ?: targetMember.username
                    },
                    email = normalizedEmail,
                    outletId = targetMember.outlet?.id ?: targetMember.outletId,
                ),
            )
        }.toRepositoryResult { response ->
            val updated = response.data
            if (updated == null) {
                RepositoryResult.Error(
                    "UPDATE_PROFILE_FAILED",
                    "Profil gagal diperbarui.",
                )
            } else {
                RepositoryResult.Success(updated)
            }
        }

        return when (updateRes) {
            is RepositoryResult.Success -> {
                val updated = updateRes.data
                val resolvedUserId = updated.userId.ifBlank { sessionUser.userId }
                val resolvedActive = updated.status.equals("ACTIVE", ignoreCase = true) && updated.userActive
                saveProfileLocally(
                    sessionUser = sessionUser.copy(membershipId = updated.id),
                    id = resolvedUserId,
                    name = updated.name,
                    username = updated.username?.trim()?.takeIf { it.isNotBlank() }
                        ?: if (isOwnerWithoutUsername) null else trimmedUsername,
                    role = updated.role.ifBlank { sessionUser.role },
                    email = updated.email,
                    isActive = resolvedActive,
                    joinedAt = updated.createdAt.ifBlank { sessionUser.joinedAt },
                    lastLoginAt = updated.lastLoginAt ?: sessionUser.lastLoginAt,
                )
            }
            is RepositoryResult.Error -> updateRes
            is RepositoryResult.Exception -> updateRes
        }
    }

    private suspend fun saveProfileLocally(
        sessionUser: SessionUser,
        id: String?,
        name: String,
        username: String?,
        role: String,
        email: String?,
        isActive: Boolean,
        joinedAt: String,
        lastLoginAt: String?,
    ): RepositoryResult<UserProfile> {
        val updatedSession = sessionUser.copy(
            userId = id ?: sessionUser.userId,
            name = name,
            username = username,
            role = role,
            email = email,
            isActive = isActive,
            joinedAt = joinedAt,
            lastLoginAt = lastLoginAt,
        )
        withContext(ioDispatcher) {
            sessionManager.updateSessionUser(updatedSession)
        }
        return RepositoryResult.Success(
            UserProfile(
                id = updatedSession.userId,
                username = username ?: email ?: name,
                name = name,
                role = role,
                email = email,
                isActive = isActive,
                joinedAt = joinedAt,
                lastLoginAt = lastLoginAt,
            )
        )
    }

    override suspend fun changeMyPassword(
        oldPassword: String,
        newPassword: String,
    ): RepositoryResult<Unit> {
        if (oldPassword.isBlank()) {
            return RepositoryResult.Error("VALIDATION_ERROR", "Password lama wajib diisi")
        }
        CredentialValidator.validatePassword(
            password = newPassword,
            requiredMessage = "Password baru wajib diisi",
            minMessage = "Password baru minimal ${CredentialValidator.PASSWORD_MIN_LENGTH} karakter",
            maxMessage = "Password baru maksimal ${CredentialValidator.PASSWORD_MAX_LENGTH} karakter",
        )?.let { message ->
            return RepositoryResult.Error("VALIDATION_ERROR", message)
        }
        if (oldPassword == newPassword) {
            return RepositoryResult.Error("VALIDATION_ERROR", "Password baru harus berbeda dari password lama")
        }
        val netResult = safeApiCall {
            authApi.changeMyPassword(ChangePasswordRequestDto(oldPassword, newPassword))
        }
        return when (netResult) {
            is NetworkResult.Success -> {
                val tokenPair = AuthDtoMapper.extractTokenPairOrNull(netResult.data.data)
                withContext(ioDispatcher) {
                    if (tokenPair != null) {
                        sessionManager.updateTokens(tokenPair.accessToken, tokenPair.refreshToken)
                        sessionManager.readSessionUser()?.let { current ->
                            sessionManager.updateSessionUser(current.copy(mustChangePassword = false))
                        }
                        runSuspendCatching { onLoginSuccess?.invoke() }
                    } else {
                        sessionManager.handlePasswordChanged()
                    }
                }
                RepositoryResult.Success(Unit)
            }
            is NetworkResult.Error -> {
                val err = RepositoryResult.Error(netResult.code, netResult.message, netResult.retryAfterSeconds)
                    .asWrongPassword("Kata sandi lama salah.")
                handleCredentialMaxAttemptsIfNeeded(err)
                err
            }
            is NetworkResult.Exception -> RepositoryResult.Exception(netResult.e)
        }
    }

    override suspend fun changeMyPin(oldPin: String, newPin: String): RepositoryResult<Unit> {
        if (!CredentialValidator.isValidPin(oldPin)) {
            return RepositoryResult.Error(
                "VALIDATION_ERROR",
                "PIN lama harus terdiri dari ${CredentialValidator.PIN_MIN_LENGTH} sampai ${CredentialValidator.PIN_MAX_LENGTH} digit angka",
            )
        }
        CredentialValidator.validateNewPin(
            pin = newPin,
            requiredMessage = "PIN baru wajib diisi.",
            formatMessage = "PIN baru harus terdiri dari ${CredentialValidator.PIN_EXACT_LENGTH} digit angka",
        )?.let { msg ->
            val errCode = if (msg == CredentialValidator.WEAK_PIN_MESSAGE) ApiErrorCodes.PIN_TOO_WEAK else "VALIDATION_ERROR"
            return RepositoryResult.Error(errCode, msg)
        }
        if (oldPin == newPin) {
            return RepositoryResult.Error("VALIDATION_ERROR", "PIN baru harus berbeda dari PIN lama")
        }
        val result = safeApiCall {
            authApi.changeMyPin(ChangePinRequestDto(oldPin, newPin))
        }.toRepositoryResult { RepositoryResult.Success(Unit) }
        if (result is RepositoryResult.Success) {
            resolvedPinUnlockService.recordOnlineVerifiedPin(newPin)
        } else {
            handleCredentialMaxAttemptsIfNeeded(result)
        }
        return result
    }

    override suspend fun getActiveSessions(): RepositoryResult<List<DeviceSessionDto>> =
        withContext(ioDispatcher) {
            safeApiCall { authApi.getSessions() }.toRepositoryResult { envelope ->
                RepositoryResult.Success(envelope.data.orEmpty())
            }
        }

    override suspend fun revokeSession(familyId: String): RepositoryResult<Unit> =
        withContext(ioDispatcher) {
            safeApiCall { authApi.revokeSession(familyId) }.toRepositoryResult {
                RepositoryResult.Success(Unit)
            }
        }

    private suspend fun applyAuthenticatedSession(auth: AuthDataDto, requirePin: Boolean = true): AuthLoginOutcome {
        if (!AppAccessPolicy.isSupportedRole(auth.membership.role)) {
            return AuthLoginOutcome.Failure(
                code = "UNSUPPORTED_ROLE",
                message = "Role akun tidak didukung. Hubungi pemilik usaha.",
            )
        }
        val isolationResult = tenantLocalIsolationManager?.prepareForTenant(
            targetTenantId = auth.tenant.id,
            targetTenantCode = auth.tenant.code,
            targetTenantName = auth.tenant.name,
        )
        if (isolationResult is TenantIsolationResult.Blocked) {
            return AuthLoginOutcome.IsolationBlocked(isolationResult)
        }

        val sessionUser = auth.toSessionUser()
        val authUser = AuthenticatedUser(
            name = sessionUser.name,
            role = sessionUser.role,
            userId = sessionUser.userId,
        )
        withContext(ioDispatcher) {
            runSuspendCatching { onBeforeSessionActivated?.invoke() }
            sessionManager.saveAuthenticatedSession(
                token = auth.accessToken,
                refreshToken = auth.refreshToken,
                user = sessionUser,
                requirePin = requirePin,
            )
            localAppSettingsDataSource?.setActiveTenant(
                tenantId = auth.tenant.id,
                tenantCode = auth.tenant.code,
                tenantName = auth.tenant.name,
            )
            // Hanya untuk menyebut nama di pemberitahuan, jadi tidak boleh menggagalkan masuk.
            runSuspendCatching { localAppSettingsDataSource?.userNames?.remember(sessionUser.userId.orEmpty(), sessionUser.name) }
            if (!sessionUser.mustChangePassword) {
                syncTenantSettingsBestEffort(auth.tenant.id, auth.tenant.code, auth.tenant.name)
                runSuspendCatching { onLoginSuccess?.invoke() }
            }
        }
        return AuthLoginOutcome.Success(
            session = AuthenticatedSession(
                token = auth.accessToken,
                user = authUser,
            ),
            mustChangePassword = sessionUser.mustChangePassword,
        )
    }

    private suspend fun syncTenantSettingsBestEffort(
        tenantId: String?,
        tenantCode: String?,
        tenantName: String?,
    ) {
        val settingsApi = settingsV1Api ?: return
        val localSettings = localAppSettingsDataSource ?: return
        runSuspendCatching {
            val response = settingsApi.getSettings()
            val dto = response.body()?.data
            if (response.isSuccessful && dto != null) {
                localSettings.setOfflinePinValidDays(dto.offlinePinValidDays)
                if (!tenantId.isNullOrBlank()) {
                    localSettings.setActiveTenant(
                        tenantId = tenantId,
                        tenantCode = tenantCode.orEmpty(),
                        tenantName = tenantName.orEmpty(),
                    )
                }
            }
        }
    }

    private suspend fun upsertCachedOwnerTenant(option: TenantOption) {
        withContext(ioDispatcher) {
            val existing = sessionManager.readCachedOwnerTenants()
            val merged = (listOf(option) + existing.filterNot {
                it.code.equals(option.code, ignoreCase = true)
            })
            sessionManager.saveCachedOwnerTenants(merged)
        }
    }

    private fun currentTenantAsOptionList(): List<TenantOption> {
        val user = sessionManager.readSessionUser() ?: return emptyList()
        val code = user.tenantCode?.takeIf(String::isNotBlank) ?: return emptyList()
        return listOf(
            TenantOption(
                id = user.tenantId,
                code = code,
                name = user.tenantName?.takeIf(String::isNotBlank) ?: code,
                status = user.tenantStatus,
            )
        )
    }

    /**
     * Server memakai `VALIDATION_ERROR` untuk kata sandi yang salah di sini, sementara panjang kata sandi dan PIN
     * sudah diperiksa sebelum dikirim. Tanpa diterjemahkan, pengguna hanya disuruh memeriksa isian.
     */
    private fun RepositoryResult<Unit>.asWrongPassword(message: String): RepositoryResult<Unit> =
        if (this is RepositoryResult.Error && code == ApiErrorCodes.VALIDATION_ERROR) {
            RepositoryResult.Error("INVALID_PASSWORD", message, httpStatus = httpStatus)
        } else {
            this
        }

    private suspend fun handleCredentialMaxAttemptsIfNeeded(result: RepositoryResult<Unit>) {
        if (result !is RepositoryResult.Error) return
        val normalizedCode = result.code.trim().uppercase(Locale.ROOT)
        if (normalizedCode == ApiErrorCodes.PIN_MAX_ATTEMPTS_EXCEEDED) {
            val reason = result.message.ifBlank {
                "Batas percobaan terlampaui. Silakan login kembali."
            }
            withContext(ioDispatcher) {
                resolvedPinUnlockService.clearOfflineState()
                sessionManager.handleUnauthorized(reason)
            }
        }
    }

    private suspend fun <T> handleUnauthorizedIfNeeded(result: RepositoryResult<T>) {
        if (result !is RepositoryResult.Error) return
        val normalizedCode = result.code.trim().uppercase(Locale.ROOT)
        if (result.httpStatus == 401 || normalizedCode == ApiErrorCodes.UNAUTHORIZED) {
            val reason = result.message.ifBlank {
                "Sesi Anda telah habis. Silakan login kembali."
            }
            withContext(ioDispatcher) {
                sessionManager.handleUnauthorized(reason)
            }
        }
    }

    private fun AuthDataDto.toSessionUser(): SessionUser {
        return SessionUser(
            name = user.name,
            role = membership.role.trim().uppercase(Locale.ROOT),
            isActive = user.isActive,
            lastLoginAt = user.lastLoginAt,
            userId = user.id.takeIf(String::isNotBlank),
            username = membership.username ?: user.email,
            email = user.email,
            mustChangePassword = user.mustChangePassword,
            membershipId = membership.id,
            membershipStatus = membership.status,
            outletId = membership.outlet?.id,
            outletCode = membership.outlet?.code,
            outletName = membership.outlet?.name,
            tenantId = tenant.id,
            tenantCode = tenant.code,
            tenantName = tenant.name,
            tenantTimezone = tenant.timezone,
            tenantStatus = tenant.status,
            capabilities = AppAccessPolicy.normalizeCapabilities(capabilities),
        )
    }

    private fun id.dagara.app.data.remote.dto.MeDataDto.toSessionUser(existing: SessionUser?): SessionUser {
        return SessionUser(
            name = user.name,
            role = membership.role.trim().uppercase(Locale.ROOT),
            isActive = user.isActive,
            joinedAt = existing?.joinedAt.orEmpty(),
            lastLoginAt = user.lastLoginAt ?: existing?.lastLoginAt,
            userId = user.id.takeIf(String::isNotBlank) ?: existing?.userId,
            username = membership.username ?: existing?.username ?: user.email,
            email = user.email ?: existing?.email,
            mustChangePassword = user.mustChangePassword,
            membershipId = membership.id,
            membershipStatus = membership.status,
            outletId = membership.outlet?.id,
            outletCode = membership.outlet?.code,
            outletName = membership.outlet?.name,
            tenantId = tenant.id,
            tenantCode = tenant.code,
            tenantName = tenant.name,
            tenantTimezone = tenant.timezone,
            tenantStatus = tenant.status,
            capabilities = AppAccessPolicy.normalizeCapabilities(capabilities),
        )
    }

    private companion object {
        const val DEFAULT_CLIENT_TYPE = "MOBILE"
        const val LOGIN_MODE_OWNER = "OWNER"
        const val LOGIN_MODE_CASHIER = "CASHIER"
        const val TENANT_ISOLATION_BLOCKED_CODE = "TENANT_ISOLATION_BLOCKED"
        const val DEFAULT_FORGOT_PASSWORD_MESSAGE =
            "Jika email terdaftar sebagai pemilik usaha, kode verifikasi 6 digit telah dikirim."
        val USERNAME_PATTERN = Regex("^[a-zA-Z0-9._-]{3,50}$")
        val EMAIL_PATTERN = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
        val OTP_CODE_PATTERN = Regex("^\\d{6}$")
    }
}
