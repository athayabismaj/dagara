package id.dagara.app.ui.settings

import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.local.dao.AppSettingDao
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.entity.AppSettingEntity
import id.dagara.app.data.model.AuthenticatedSession
import id.dagara.app.data.model.UserProfile
import id.dagara.app.data.printer.ThermalPrinterManager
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        val viewModel = ScreenLockViewModel(
            localSettings = dataSource,
            userRole = "OWNER",
            pinLock = SettingsPinLockDeps(
                authRepository = fakeAuthRepo,
                idleLockTracker = idleLockTracker,
                isPinConfirmedProvider = { pinConfirmed },
                markPinConfirmedAction = {
                    pinConfirmed = true
                    markedConfirmed = true
                },
            ),
        )
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.form.autoLockMinutes)

        // Mati -> 5 menit harus memastikan PIN dulu
        viewModel.edit { copy(autoLockMinutes = 5) }
        viewModel.save()
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.pinSetup)
        assertEquals(0, dataSource.getEffectiveAutoLockMinutes("OWNER"))

        // Batal mengembalikan pilihan ke Mati
        viewModel.cancelPinSetup()
        assertNull(viewModel.uiState.value.pinSetup)
        assertEquals(0, viewModel.uiState.value.form.autoLockMinutes)

        // PIN dibuat -> pilihan tersimpan
        viewModel.edit { copy(autoLockMinutes = 5) }
        viewModel.save()
        advanceUntilIdle()
        viewModel.createPin("password123", "246810", "246810")
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.pinSetup)
        assertTrue(markedConfirmed)
        assertEquals(5, dataSource.getEffectiveAutoLockMinutes("OWNER"))
        assertEquals(25_000L, dataSource.getIdleActivitySnapshot()?.elapsedMillis)
    }

    /** HP dipakai bergantian: kasir mengatur printer, kunci dan sidik jari pemilik tidak boleh ikut berubah. */
    @Test
    fun savingThePrinterLeavesTheLockAlone() = runTest(testDispatcher) {
        val dataSource = LocalAppSettingsDataSource(FakePolicySettingDao())
        val viewModel = DeviceSettingsViewModel(dataSource, ThermalPrinterManager(dataSource))
        advanceUntilIdle()

        viewModel.edit { copy(paperSize = "80mm", scannerSound = false) }
        viewModel.save()
        advanceUntilIdle()
        assertEquals("80mm", dataSource.getDevicePreferences().paperSize)
        assertFalse(dataSource.getDevicePreferences().scannerSoundFeedback)
        assertFalse("Cetak otomatis tidak menyala tanpa dipilih", dataSource.getDevicePreferences().autoPrintReceipt)
        assertEquals("Nilai bawaan pemilik tetap Mati", 0, dataSource.getEffectiveAutoLockMinutes("OWNER"))
        assertEquals("Nilai bawaan kasir tetap 5 menit", 5, dataSource.getEffectiveAutoLockMinutes("KASIR"))

        dataSource.setScreenLock(autoLockMinutes = 15, ownerBiometricUnlock = true)
        viewModel.edit { copy(autoPrintReceipt = true) }
        viewModel.save()
        advanceUntilIdle()
        assertTrue(dataSource.getDevicePreferences().autoPrintReceipt)
        assertEquals(15, dataSource.getEffectiveAutoLockMinutes("KASIR"))
        assertTrue(dataSource.getOwnerBiometricUnlock())
        assertFalse(viewModel.uiState.value.hasChanges)
    }

    @Test
    fun savingTheLockLeavesThePrinterAloneAndCashierCannotTouchTheOwnersFingerprint() = runTest(testDispatcher) {
        val dataSource = LocalAppSettingsDataSource(FakePolicySettingDao())
        val printer = DevicePreferences(
            paperSize = "80mm", printerBluetoothAddress = "00:11", printerBluetoothName = "Epson", scannerSoundFeedback = false,
        )
        dataSource.setPrinterPreferences(printer)
        dataSource.setScreenLock(autoLockMinutes = 5, ownerBiometricUnlock = true)
        val viewModel = ScreenLockViewModel(dataSource, "KASIR", SettingsPinLockDeps())
        advanceUntilIdle()
        assertFalse("Sidik jari tidak tampil untuk kasir", viewModel.uiState.value.form.ownerBiometricUnlock)

        viewModel.edit { copy(autoLockMinutes = 1) }
        viewModel.save()
        advanceUntilIdle()

        assertEquals(printer.copy(autoLockMinutes = 1, ownerBiometricUnlock = true), dataSource.getDevicePreferences())
        assertFalse(viewModel.uiState.value.hasChanges)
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
        val viewModel = ScreenLockViewModel(
            localSettings = dataSource,
            userRole = "OWNER",
            pinLock = SettingsPinLockDeps(
                pinUnlockService = fakePinService,
                isPinConfirmedProvider = { pinConfirmed },
                markPinConfirmedAction = { pinConfirmed = true },
            ),
        )
        advanceUntilIdle()

        viewModel.edit { copy(autoLockMinutes = 15) }
        viewModel.save()
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.pinSetup)

        viewModel.verifyExistingPin("111111")
        advanceUntilIdle()
        assertEquals("PIN salah", viewModel.uiState.value.pinSetup?.error)
        assertEquals(0, dataSource.getEffectiveAutoLockMinutes("OWNER"))

        viewModel.verifyExistingPin("654321")
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.pinSetup)
        assertTrue(pinConfirmed)
        assertEquals(15, dataSource.getEffectiveAutoLockMinutes("OWNER"))

        // PIN sudah dipastikan: perubahan berikutnya tersimpan tanpa bertanya lagi
        viewModel.edit { copy(autoLockMinutes = 0) }
        viewModel.save()
        advanceUntilIdle()
        viewModel.edit { copy(autoLockMinutes = 1) }
        viewModel.save()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.pinSetup)
        assertEquals(1, dataSource.getEffectiveAutoLockMinutes("OWNER"))
    }

    @Test
    fun firstLoginAsksForPin_thenLandsOnDashboard() = runTest(testDispatcher) {
        val tokenStore = FakePolicyTokenStore()
        val sessionManager = SessionManager(tokenStore)
        val repository = RemoteAuthRepository(
            sessionManager = sessionManager,
            authApiProvider = { FakeLoginAuthApi() },
            ioDispatcher = testDispatcher,
        )

        val loginResult = repository.login("owner01@demo.id", "secret123")
        assertTrue(loginResult is RepositoryResult.Success)
        assertTrue(sessionManager.requiresPinUnlock())
        assertEquals(AppRoute.Pin.route, sessionManager.resolveStartDestination())

        sessionManager.markPinUnlocked()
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
