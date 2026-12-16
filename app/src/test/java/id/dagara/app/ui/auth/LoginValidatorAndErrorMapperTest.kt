package id.dagara.app.ui.auth

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.TenantOption
import id.dagara.app.data.remote.dto.AuthDataDto
import id.dagara.app.data.remote.dto.AuthMembershipDto
import id.dagara.app.data.remote.dto.AuthTenantDto
import id.dagara.app.data.remote.dto.AuthUserDto
import id.dagara.app.data.remote.dto.CashierLoginRequestDto
import id.dagara.app.data.remote.dto.ChangePasswordRequestDto
import id.dagara.app.data.remote.dto.ChangePinRequestDto
import id.dagara.app.data.remote.dto.DeviceSessionDto
import id.dagara.app.data.remote.dto.ForgotPasswordDataDto
import id.dagara.app.data.remote.dto.ForgotPasswordRequestDto
import id.dagara.app.data.remote.dto.LogoutRequestDto
import id.dagara.app.data.remote.dto.MeDataDto
import id.dagara.app.data.remote.dto.OwnerLoginRequestDto
import id.dagara.app.data.remote.dto.ResetOwnerPinRequestDto
import id.dagara.app.data.remote.dto.ResetPasswordOtpRequestDto
import id.dagara.app.data.remote.dto.SwitchTenantRequestDto
import id.dagara.app.data.remote.dto.UnlockDataDto
import id.dagara.app.data.remote.dto.UnlockRequestDto
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.repository.AuthLoginOutcome
import id.dagara.app.data.repository.RemoteAuthRepository
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import id.dagara.app.data.validation.CredentialValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LoginValidatorAndErrorMapperTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var database: TbTerminalDatabase

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(Runnable::run)
            .setTransactionExecutor(Runnable::run)
            .build()
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `owner validation checks required, email format, max password length, and first invalid field`() {
        val emptyBoth = LoginValidatorAndErrorMapper.validateOwnerInput("", "")
        assertFalse(emptyBoth.isValid)
        assertEquals(LoginValidatorAndErrorMapper.ERROR_REQUIRED, emptyBoth.usernameError)
        assertEquals(LoginValidatorAndErrorMapper.ERROR_REQUIRED, emptyBoth.passwordError)
        assertEquals(LoginFieldKey.USERNAME, emptyBoth.firstInvalidField)

        val badEmail = LoginValidatorAndErrorMapper.validateOwnerInput("bukan-email", "")
        assertFalse(badEmail.isValid)
        assertEquals(LoginValidatorAndErrorMapper.ERROR_INVALID_EMAIL, badEmail.usernameError)
        assertEquals(LoginValidatorAndErrorMapper.ERROR_REQUIRED, badEmail.passwordError)
        assertEquals(LoginFieldKey.USERNAME, badEmail.firstInvalidField)

        val onlyPassMissing = LoginValidatorAndErrorMapper.validateOwnerInput("owner@usaha.id", "   ")
        assertFalse(onlyPassMissing.isValid)
        assertNull(onlyPassMissing.usernameError)
        assertEquals(LoginValidatorAndErrorMapper.ERROR_REQUIRED, onlyPassMissing.passwordError)
        assertEquals(LoginFieldKey.PASSWORD, onlyPassMissing.firstInvalidField)

        val tooLongPass = LoginValidatorAndErrorMapper.validateOwnerInput(
            "owner@usaha.id",
            "a".repeat(CredentialValidator.PASSWORD_MAX_LENGTH + 1),
        )
        assertFalse(tooLongPass.isValid)
        assertEquals(LoginValidatorAndErrorMapper.ERROR_PASSWORD_MAX, tooLongPass.passwordError)

        val valid = LoginValidatorAndErrorMapper.validateOwnerInput("owner@usaha.id", "salah")
        assertTrue(valid.isValid)
        assertNull(valid.firstInvalidField)
    }

    @Test
    fun `cashier validation checks required fields in visual order`() {
        val allEmpty = LoginValidatorAndErrorMapper.validateCashierInput("", "", "")
        assertFalse(allEmpty.isValid)
        assertEquals(LoginValidatorAndErrorMapper.ERROR_REQUIRED, allEmpty.tenantCodeError)
        assertEquals(LoginValidatorAndErrorMapper.ERROR_REQUIRED, allEmpty.usernameError)
        assertEquals(LoginValidatorAndErrorMapper.ERROR_REQUIRED, allEmpty.passwordError)
        assertEquals(LoginFieldKey.TENANT_CODE, allEmpty.firstInvalidField)

        val missingUserAndPass = LoginValidatorAndErrorMapper.validateCashierInput("demo", "", "")
        assertNull(missingUserAndPass.tenantCodeError)
        assertEquals(LoginValidatorAndErrorMapper.ERROR_REQUIRED, missingUserAndPass.usernameError)
        assertEquals(LoginValidatorAndErrorMapper.ERROR_REQUIRED, missingUserAndPass.passwordError)
        assertEquals(LoginFieldKey.USERNAME, missingUserAndPass.firstInvalidField)

        val valid = LoginValidatorAndErrorMapper.validateCashierInput("demo", "kasir1", "rahasia123")
        assertTrue(valid.isValid)
    }

    @Test
    fun `error mapping uses OpenAPI error codes and formats rate limit retryAfterSeconds`() {
        assertEquals(
            LoginValidatorAndErrorMapper.FAILURE_OWNER_CREDENTIALS,
            LoginValidatorAndErrorMapper.mapFailure(LoginMode.OWNER, ApiErrorCodes.UNAUTHORIZED).message,
        )
        assertEquals(
            LoginValidatorAndErrorMapper.FAILURE_CASHIER_CREDENTIALS,
            LoginValidatorAndErrorMapper.mapFailure(LoginMode.CASHIER, ApiErrorCodes.UNAUTHORIZED).message,
        )

        val lockedWithSeconds = LoginValidatorAndErrorMapper.mapFailure(
            LoginMode.OWNER,
            ApiErrorCodes.RATE_LIMITED,
            retryAfterSeconds = 45L,
        )
        assertEquals("Terlalu banyak percobaan. Coba lagi dalam 45 detik.", lockedWithSeconds.message)

        val lockedWithMinutes = LoginValidatorAndErrorMapper.mapFailure(
            LoginMode.CASHIER,
            ApiErrorCodes.RATE_LIMITED,
            retryAfterSeconds = 125L,
        )
        assertEquals("Terlalu banyak percobaan. Coba lagi dalam 2 menit 5 detik.", lockedWithMinutes.message)

        val lockedNoDuration = LoginValidatorAndErrorMapper.mapFailure(
            LoginMode.OWNER,
            ApiErrorCodes.RATE_LIMITED,
            retryAfterSeconds = null,
        )
        assertEquals("Terlalu banyak percobaan. Tunggu sebentar lalu coba lagi.", lockedNoDuration.message)

        val offline = LoginValidatorAndErrorMapper.mapFailure(LoginMode.OWNER, ApiErrorCodes.NETWORK_UNAVAILABLE)
        assertTrue(offline.isNetworkError)
        assertEquals("Tidak ada koneksi internet. Periksa Wi-Fi atau data seluler.", offline.message)

        val suspended = LoginValidatorAndErrorMapper.mapFailure(LoginMode.OWNER, ApiErrorCodes.TENANT_SUSPENDED)
        assertEquals("Usaha sedang dinonaktifkan sementara. Hubungi administrator.", suspended.message)

        val membershipDisabled = LoginValidatorAndErrorMapper.mapFailure(LoginMode.CASHIER, ApiErrorCodes.MEMBERSHIP_DISABLED)
        assertEquals("Keanggotaan kamu pada usaha ini dinonaktifkan. Hubungi pemilik usaha.", membershipDisabled.message)

        val updateRequired = LoginValidatorAndErrorMapper.mapFailure(LoginMode.OWNER, ApiErrorCodes.APP_UPDATE_REQUIRED)
        assertEquals("Versi aplikasi sudah tidak didukung. Perbarui aplikasi untuk melanjutkan.", updateRequired.message)

        val unknown = LoginValidatorAndErrorMapper.mapFailure(LoginMode.OWNER, "UNKNOWN_FUTURE_CODE")
        assertEquals("Terjadi kesalahan pada server. Silakan coba lagi.", unknown.message)
    }

    @Test
    fun `logout preserves lastLoginMode and lastCashierTenantCode in non-secret local settings`() = runTest(testDispatcher) {
        val tokenStore = InMemorySessionOnlyTokenStore()
        val sessionManager = SessionManager(tokenStore)
        val settings = LocalAppSettingsDataSource(database.appSettingDao())
        val repo = RemoteAuthRepository(
            sessionManager = sessionManager,
            authApiProvider = { StubSuccessAuthApi() },
            deviceIdProvider = { "android-test-1" },
            ioDispatcher = testDispatcher,
            localAppSettingsDataSource = settings,
        )

        val outcome = repo.loginCashier("toko-maju", "kasir1", "Password#1")
        advanceUntilIdle()
        assertTrue(outcome is AuthLoginOutcome.Success)
        assertTrue(sessionManager.hasAccessToken())

        // Logout clears session tokens but MUST NOT wipe lastLoginMode or lastCashierTenantCode
        sessionManager.logout()
        assertFalse(sessionManager.hasAccessToken())
        assertNull(tokenStore.readSessionUser())

        val reopenedViewModel = AuthViewModel(repo)
        reopenedViewModel.loadRememberedLoginPreferences()
        advanceUntilIdle()

        assertEquals(LoginMode.CASHIER, reopenedViewModel.loginMode.value)
        assertEquals("toko-maju", reopenedViewModel.lastCashierTenantCode.value)

        // Switching to OWNER persists OWNER across logout too
        reopenedViewModel.setLoginMode(LoginMode.OWNER)
        advanceUntilIdle()
        val afterSwitchViewModel = AuthViewModel(repo)
        afterSwitchViewModel.loadRememberedLoginPreferences()
        advanceUntilIdle()
        assertEquals(LoginMode.OWNER, afterSwitchViewModel.loginMode.value)
        assertEquals("toko-maju", afterSwitchViewModel.lastCashierTenantCode.value)
    }
}

private class InMemorySessionOnlyTokenStore : TokenStore {
    private var access: String? = null
    private var refresh: String? = null
    private var user: SessionUser? = null

    override fun readAccessToken(): String? = access
    override fun readRefreshToken(): String? = refresh
    override fun saveAccessToken(token: String) { access = token }
    override fun saveTokens(accessToken: String, refreshToken: String) {
        access = accessToken
        refresh = refreshToken
    }
    override fun readSessionUser(): SessionUser? = user
    override fun saveSessionUser(user: SessionUser) { this.user = user }
    override fun clearAccessToken() {
        access = null
        refresh = null
        user = null
    }
}

private class StubSuccessAuthApi : AuthApi {
    override suspend fun ownerLogin(request: OwnerLoginRequestDto): Response<ApiEnvelope<AuthDataDto>> =
        Response.success(
            ApiEnvelope(
                data = AuthDataDto(
                    accessToken = "acc-owner",
                    refreshToken = "ref-owner",
                    user = AuthUserDto(id = "u1", email = request.email, name = "Pemilik"),
                    membership = AuthMembershipDto(id = "m1", role = "OWNER", username = "owner"),
                    tenant = AuthTenantDto(id = "t1", code = request.tenantCode ?: "demo", name = "Demo"),
                )
            )
        )

    override suspend fun cashierLogin(request: CashierLoginRequestDto): Response<ApiEnvelope<AuthDataDto>> =
        Response.success(
            ApiEnvelope(
                data = AuthDataDto(
                    accessToken = "acc-cashier",
                    refreshToken = "ref-cashier",
                    user = AuthUserDto(id = "u2", name = "Kasir"),
                    membership = AuthMembershipDto(id = "m2", role = "KASIR", username = request.username),
                    tenant = AuthTenantDto(id = "t1", code = request.tenantCode, name = "Toko Maju"),
                )
            )
        )

    override suspend fun getOwnerTenants(): Response<ApiEnvelope<JsonElement>> = error("unused")
    override suspend fun switchTenant(request: SwitchTenantRequestDto): Response<ApiEnvelope<AuthDataDto>> = error("unused")
    override suspend fun logout(request: LogoutRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun logoutAll(): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun getMe(): Response<ApiEnvelope<MeDataDto>> = error("unused")
    override suspend fun unlock(request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>> = error("unused")
    override suspend fun changeMyPassword(request: ChangePasswordRequestDto): Response<ApiEnvelope<JsonElement>> = error("unused")
    override suspend fun changeMyPin(request: ChangePinRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun resetOwnerPin(request: ResetOwnerPinRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun forgotPin(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPinDataDto>> = error("unused")
    override suspend fun verifyPinResetCode(request: id.dagara.app.data.remote.dto.VerifyPinResetCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.VerifyPinResetCodeDataDto>> = error("unused")
    override suspend fun resetPinWithCode(request: id.dagara.app.data.remote.dto.ResetPinWithCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ResetPinWithCodeDataDto>> = error("unused")
    override suspend fun forgotPassword(request: ForgotPasswordRequestDto): Response<ApiEnvelope<ForgotPasswordDataDto>> = error("unused")
    override suspend fun resetPasswordWithOtp(request: ResetPasswordOtpRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun getSessions(): Response<ApiEnvelope<List<DeviceSessionDto>>> = error("unused")
    override suspend fun revokeSession(familyId: String): Response<ApiEnvelope<JsonObject>> = error("unused")
}
