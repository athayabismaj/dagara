package id.dagara.app.ui.settings

import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.local.dao.AppSettingDao
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.entity.AppSettingEntity
import id.dagara.app.data.model.AuthenticatedSession
import id.dagara.app.data.model.StoreSettings
import id.dagara.app.data.model.UpdateStoreSettingsCommand
import id.dagara.app.data.model.UserProfile
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.remote.dto.AuthDataDto
import id.dagara.app.data.remote.dto.AuthMembershipDto
import id.dagara.app.data.remote.dto.AuthTenantDto
import id.dagara.app.data.remote.dto.AuthUserDto
import id.dagara.app.data.remote.dto.CashierLoginRequestDto
import id.dagara.app.data.remote.dto.ChangePasswordRequestDto
import id.dagara.app.data.remote.dto.ChangePinRequestDto
import id.dagara.app.data.remote.dto.MeDataDto
import id.dagara.app.data.remote.dto.OwnerLoginRequestDto
import id.dagara.app.data.remote.dto.ResetOwnerPinRequestDto
import id.dagara.app.data.remote.dto.UnlockDataDto
import id.dagara.app.data.remote.dto.UnlockRequestDto
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RemoteAuthRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.StoreSettingsRepository
import id.dagara.app.data.session.IdleLockTracker
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import id.dagara.app.navigation.AppRoute
import id.dagara.app.navigation.resolveStartDestination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class PinLockPolicySettingsAndOnDemandSetupTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun enablingScreenLockFromMatiPromptsPinSetupWhenUnconfirmed_andCancelRevertsToMati() = runTest(testDispatcher) {
        val dao = FakePolicySettingDao()
        val dataSource = LocalAppSettingsDataSource(dao)
        var pinConfirmed = false
        var markedConfirmed = false
        val fakeAuthRepo = FakeSettingsAuthRepository(
            resetPinResult = RepositoryResult.Success(Unit),
        )
        val idleLockTracker = IdleLockTracker(
            localAppSettingsDataSource = dataSource,
            elapsedRealtimeMillis = { 25_000L },
            bootCountProvider = { 1L },
            ioDispatcher = testDispatcher,
        )
        val viewModel = SettingsViewModel(
            storeSettingsRepository = FakePolicyStoreSettingsRepository(),
            localAppSettingsDataSource = dataSource,
            loadRemoteSettings = false,
            userRole = "OWNER",
            authRepository = fakeAuthRepo,
            idleLockTracker = idleLockTracker,
            isPinConfirmedProvider = { pinConfirmed },
            markPinConfirmedAction = {
                pinConfirmed = true
                markedConfirmed = true
            },
        )
        advanceUntilIdle()
        assertEquals("0", viewModel.uiState.value.autoLockMinutes)

        // Change Mati -> 5 menit and save -> must open PIN setup dialog
        viewModel.onAutoLockMinutesChanged("5")
        viewModel.saveLocalPreferences()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.showPinSetupDialog)
        assertEquals(0, dataSource.getEffectiveAutoLockMinutes("OWNER"))

        // Cancel reverts selection back to Mati ("0")
        viewModel.dismissPinSetupDialog()
        assertFalse(viewModel.uiState.value.showPinSetupDialog)
        assertEquals("0", viewModel.uiState.value.autoLockMinutes)

        // Re-try and create PIN -> confirms PIN and saves 5 minutes
        viewModel.onAutoLockMinutesChanged("5")
        viewModel.saveLocalPreferences()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.showPinSetupDialog)

        viewModel.submitCreatePinForScreenLock("password123", "246810", "246810")
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.showPinSetupDialog)
        assertTrue(markedConfirmed)
        assertEquals(5, dataSource.getEffectiveAutoLockMinutes("OWNER"))
        assertEquals(25_000L, dataSource.getIdleActivitySnapshot()?.elapsedMillis)
    }

    @Test
    fun verifyExistingPinConfirmsAndSaves_andAlreadyConfirmedSkipsPrompt() = runTest(testDispatcher) {
        val dao = FakePolicySettingDao()
        val dataSource = LocalAppSettingsDataSource(dao)
        var pinConfirmed = false
        val fakePinService = object : PinUnlockService {
            override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> =
                if (pin == "654321") RepositoryResult.Success(PinUnlockResult.Unlocked)
                else RepositoryResult.Success(PinUnlockResult.Failed("PIN salah", attemptsLeft = 4))
            override suspend fun recordOnlineVerifiedPin(pin: String) = Unit
            override suspend fun readActiveLockout(): PinUnlockResult.Failed? = null
            override fun clearOfflineState() = Unit
        }
        val viewModel = SettingsViewModel(
            storeSettingsRepository = FakePolicyStoreSettingsRepository(),
            localAppSettingsDataSource = dataSource,
            loadRemoteSettings = false,
            userRole = "OWNER",
            pinUnlockService = fakePinService,
            isPinConfirmedProvider = { pinConfirmed },
            markPinConfirmedAction = { pinConfirmed = true },
        )
        advanceUntilIdle()

        viewModel.onAutoLockMinutesChanged("15")
        viewModel.saveLocalPreferences()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.showPinSetupDialog)

        viewModel.submitVerifyExistingPinForScreenLock("654321")
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.showPinSetupDialog)
        assertTrue(pinConfirmed)
        assertEquals(15, dataSource.getEffectiveAutoLockMinutes("OWNER"))

        // Subsequent change from Mati after already confirmed saves directly without prompt
        viewModel.onAutoLockMinutesChanged("0")
        viewModel.saveLocalPreferences()
        advanceUntilIdle()
        viewModel.onAutoLockMinutesChanged("1")
        viewModel.saveLocalPreferences()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.showPinSetupDialog)
        assertEquals(1, dataSource.getEffectiveAutoLockMinutes("OWNER"))
    }

    @Test
    fun firstLoginDoesNotForcePinSetup_andLandsOnDashboard() = runTest(testDispatcher) {
        val tokenStore = FakePolicyTokenStore()
        val sessionManager = SessionManager(tokenStore)
        val repository = RemoteAuthRepository(
            sessionManager = sessionManager,
            authApiProvider = { FakeLoginAuthApi() },
            ioDispatcher = testDispatcher,
        )

        val loginResult = repository.login("owner01@demo.id", "secret123")
        assertTrue(loginResult is RepositoryResult.Success)
        assertFalse(sessionManager.requiresPinUnlock())
        assertEquals(AppRoute.Dashboard.route, sessionManager.resolveStartDestination())
    }
}

private class FakePolicySettingDao : AppSettingDao {
    private val values = linkedMapOf<String, AppSettingEntity>()
    private val flow = MutableStateFlow<List<AppSettingEntity>>(emptyList())

    override fun observeSettings(): Flow<List<AppSettingEntity>> = flow
    override suspend fun get(key: String): AppSettingEntity? = values[key]
    override suspend fun getValue(key: String): String? = values[key]?.value
    override suspend fun upsert(setting: AppSettingEntity) {
        values[setting.key] = setting
        flow.value = values.values.toList()
    }
    override suspend fun upsertAll(settings: List<AppSettingEntity>) {
        settings.forEach { values[it.key] = it }
        flow.value = values.values.toList()
    }
    override suspend fun deleteByKeys(keys: List<String>): Int {
        var removed = 0
        keys.forEach { if (values.remove(it) != null) removed += 1 }
        flow.value = values.values.toList()
        return removed
    }
    override suspend fun deleteByKeyPrefix(prefix: String): Int {
        val matching = values.keys.filter { it.startsWith(prefix) }
        matching.forEach { values.remove(it) }
        flow.value = values.values.toList()
        return matching.size
    }
}

private class FakeSettingsAuthRepository(
    private val resetPinResult: RepositoryResult<Unit>,
) : AuthRepository {
    override suspend fun login(username: String, password: String): RepositoryResult<AuthenticatedSession> =
        RepositoryResult.Error("UNUSED", "unused")
    override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> =
        RepositoryResult.Success(PinUnlockResult.Unlocked)
    override suspend fun resetPinWithPassword(currentPassword: String, newPin: String): RepositoryResult<Unit> =
        resetPinResult
    override suspend fun getProfile(): RepositoryResult<UserProfile> =
        RepositoryResult.Error("UNUSED", "unused")
    override suspend fun changeMyPassword(oldPassword: String, newPassword: String): RepositoryResult<Unit> =
        RepositoryResult.Success(Unit)
    override suspend fun changeMyPin(oldPin: String, newPin: String): RepositoryResult<Unit> =
        RepositoryResult.Success(Unit)
}

private class FakePolicyStoreSettingsRepository : StoreSettingsRepository {
    override suspend fun getStoreSettings(): RepositoryResult<StoreSettings> =
        RepositoryResult.Error("UNUSED", "unused")

    override suspend fun updateStoreSettings(command: UpdateStoreSettingsCommand): RepositoryResult<StoreSettings> =
        RepositoryResult.Error("UNUSED", "unused")
}

private class FakePolicyTokenStore : TokenStore {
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

private class FakeLoginAuthApi : AuthApi {
    private fun fakeAuth() = Response.success(
        ApiEnvelope(
            data = AuthDataDto(
                accessToken = "access-first-login",
                refreshToken = "refresh-first-login",
                user = AuthUserDto(id = "owner-1", email = "owner01@demo.local", name = "Pemilik Toko", isActive = true),
                membership = AuthMembershipDto(id = "m-1", role = "OWNER", username = "owner01"),
                tenant = AuthTenantDto(id = "t-1", code = "demo", name = "Demo Store"),
            )
        )
    )

    override suspend fun ownerLogin(request: OwnerLoginRequestDto): Response<ApiEnvelope<AuthDataDto>> = fakeAuth()
    override suspend fun cashierLogin(request: CashierLoginRequestDto): Response<ApiEnvelope<AuthDataDto>> = fakeAuth()
    override suspend fun getOwnerTenants(): Response<ApiEnvelope<JsonElement>> = error("unused")
    override suspend fun switchTenant(request: id.dagara.app.data.remote.dto.SwitchTenantRequestDto): Response<ApiEnvelope<AuthDataDto>> = error("unused")
    override suspend fun logout(request: id.dagara.app.data.remote.dto.LogoutRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun logoutAll(): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun unlock(request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>> =
        Response.success(ApiEnvelope(data = UnlockDataDto(valid = true, attemptsLeft = 5)))
    override suspend fun resetOwnerPin(request: ResetOwnerPinRequestDto): Response<ApiEnvelope<JsonObject>> =
        Response.success(ApiEnvelope(data = JsonObject(emptyMap())))
    override suspend fun forgotPassword(request: id.dagara.app.data.remote.dto.ForgotPasswordRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPasswordDataDto>> = error("unused")
    override suspend fun forgotPin(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPinDataDto>> = error("unused")
    override suspend fun verifyPinResetCode(request: id.dagara.app.data.remote.dto.VerifyPinResetCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.VerifyPinResetCodeDataDto>> = error("unused")
    override suspend fun resetPinWithCode(request: id.dagara.app.data.remote.dto.ResetPinWithCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ResetPinWithCodeDataDto>> = error("unused")
    override suspend fun resetPasswordWithOtp(request: id.dagara.app.data.remote.dto.ResetPasswordOtpRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun getSessions(): Response<ApiEnvelope<List<id.dagara.app.data.remote.dto.DeviceSessionDto>>> = error("unused")
    override suspend fun revokeSession(familyId: String): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun getMe(): Response<ApiEnvelope<MeDataDto>> =
        Response.success(
            ApiEnvelope(
                data = MeDataDto(
                    user = AuthUserDto(id = "owner-1", email = "owner01@demo.local", name = "Pemilik Toko"),
                    membership = AuthMembershipDto(id = "m-1", role = "OWNER", username = "owner01"),
                    tenant = AuthTenantDto(id = "t-1", code = "demo", name = "Demo Store"),
                )
            )
        )
    override suspend fun changeMyPassword(request: ChangePasswordRequestDto): Response<ApiEnvelope<JsonElement>> =
        Response.success(ApiEnvelope(data = JsonObject(emptyMap())))
    override suspend fun changeMyPin(request: ChangePinRequestDto): Response<ApiEnvelope<JsonObject>> =
        Response.success(ApiEnvelope(data = JsonObject(emptyMap())))
}
