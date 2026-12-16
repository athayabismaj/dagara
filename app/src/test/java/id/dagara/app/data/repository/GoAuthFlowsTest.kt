package id.dagara.app.data.repository

import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.AuthApi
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
import id.dagara.app.data.session.SessionEvent
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import java.net.ConnectException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class GoAuthFlowsTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun ownerLoginHandles409TenantSelectionRequiredAndRetriesWithTenantCode() = runTest(dispatcher) {
        val tokenStore = MemoryAuthTokenStore()
        val sessionManager = SessionManager(tokenStore)
        val api = ProgrammableAuthApi()
        val repo = RemoteAuthRepository(sessionManager, { api }, { "dev-1" }, dispatcher)

        val step1 = repo.loginOwner("owner@demo.local", "Password#1")
        assertTrue(step1 is AuthLoginOutcome.TenantSelectionRequired)
        val tenants = (step1 as AuthLoginOutcome.TenantSelectionRequired).tenants
        assertEquals(listOf("toko-a", "toko-b"), tenants.map { it.code })

        val step2 = repo.loginOwner("owner@demo.local", "Password#1", tenantCode = "toko-b")
        advanceUntilIdle()
        assertTrue(step2 is AuthLoginOutcome.Success)
        assertTrue((step2 as AuthLoginOutcome.Success).mustChangePassword)
        assertEquals("toko-b", tokenStore.readSessionUser()?.tenantCode)
        assertEquals("Password#1", api.lastOwnerLogin?.password)
        assertEquals("toko-b", api.lastOwnerLogin?.tenantCode)
    }

    @Test
    fun cashierLoginRemembersLastTenantCode() = runTest(dispatcher) {
        val tokenStore = MemoryAuthTokenStore()
        val sessionManager = SessionManager(tokenStore)
        val repo = RemoteAuthRepository(sessionManager, { ProgrammableAuthApi() }, { "demo-android-pos-01" }, dispatcher)

        val res = repo.loginCashier("demo", "kasir1", "KasirDemo#1")
        assertTrue(res is AuthLoginOutcome.Success)
        assertEquals("demo", repo.readLastCashierTenantCode())
        assertEquals("KASIR", tokenStore.readSessionUser()?.role)
        assertTrue("POS" in tokenStore.readSessionUser()?.capabilities.orEmpty())
    }

    @Test
    fun changeMyPasswordAdoptsNewTokenPairWhenPresentAndFallsBackToLogoutWhenAbsent() = runTest(dispatcher) {
        val tokenStore = MemoryAuthTokenStore().apply {
            saveTokens("old-access", "old-refresh")
            saveSessionUser(SessionUser("Pemilik", "OWNER", true, userId = "u1", mustChangePassword = true))
        }
        val sessionManager = SessionManager(tokenStore)
        val api = ProgrammableAuthApi()
        val repo = RemoteAuthRepository(sessionManager, { api }, { "dev-1" }, dispatcher)

        // 1. Backend returns new token pair -> session stays active, mustChangePassword cleared
        val okRes = repo.changeMyPassword("OldPass#1", "NewPass#123")
        assertTrue(okRes is RepositoryResult.Success)
        assertEquals("rotated-access", tokenStore.readAccessToken())
        assertEquals("rotated-refresh", tokenStore.readRefreshToken())
        assertFalse(tokenStore.readSessionUser()!!.mustChangePassword)
        assertTrue(sessionManager.hasAccessToken())

        // 2. Backend omits token pair -> fallback clears session & emits PasswordChanged
        api.returnTokensOnPasswordChange = false
        val evDeferred = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(5_000L) { sessionManager.events.first() }
        }
        val fallbackRes = repo.changeMyPassword("NewPass#123", "AnotherPass#1")
        assertTrue(fallbackRes is RepositoryResult.Success)
        assertEquals(SessionEvent.PasswordChanged, evDeferred.await())
        assertFalse(sessionManager.hasAccessToken())
    }

    @Test
    fun forgotPasswordOtpAndOwnerTenantsSwitchAndLogoutAllWorkCleanly() = runTest(dispatcher) {
        val tokenStore = MemoryAuthTokenStore().apply {
            saveTokens("acc-1", "ref-1")
            saveSessionUser(SessionUser("Owner", "OWNER", true, userId = "o1", tenantId = "t1", tenantCode = "toko-a", tenantName = "Toko A"))
            saveCachedOwnerTenants(listOf(TenantOption("t1", "toko-a", "Toko A")))
        }
        val sessionManager = SessionManager(tokenStore)
        val api = ProgrammableAuthApi()
        val repo = RemoteAuthRepository(sessionManager, { api }, { "dev-1" }, dispatcher)

        val forgotRes = repo.forgotPassword("owner@demo.local") as RepositoryResult.Success
        assertTrue(forgotRes.data.isNotBlank())

        val otpRes = repo.resetPasswordWithOtp("owner@demo.local", "123456", "BrandNew#123")
        assertTrue(otpRes is RepositoryResult.Success)
        assertEquals("123456", api.lastOtpReset?.code)

        // GET /auth/tenants returns server list; if error, falls back to cache
        val tenantsRes = repo.getOwnerTenants() as RepositoryResult.Success
        assertEquals(2, tenantsRes.data.size)

        api.failGetTenants = true
        val cachedFallback = repo.getOwnerTenants() as RepositoryResult.Success
        assertEquals(2, cachedFallback.data.size) // updated cache saved from previous call

        val switchRes = repo.switchTenant("toko-b")
        assertTrue(switchRes is AuthLoginOutcome.Success)
        assertEquals("toko-b", tokenStore.readSessionUser()?.tenantCode)

        val logoutAllRes = repo.logoutAllDevices()
        assertTrue(logoutAllRes is RepositoryResult.Success)
        assertFalse(sessionManager.hasAccessToken())
    }

    @Test
    fun ownerResetPinWorksWhileCashierSelfResetRejected_andDynamicOfflineTtlApplied() = runTest(dispatcher) {
        val store = MemoryAuthTokenStore().apply {
            saveTokens("acc-k", "ref-k")
            saveSessionUser(SessionUser("Kasir", "KASIR", true, userId = "k1", tenantId = "t1"))
        }
        val sessionManager = SessionManager(store)
        val api = ProgrammableAuthApi()
        val repo = RemoteAuthRepository(sessionManager, { api }, { "dev-1" }, dispatcher)

        // Cashier cannot self-reset PIN
        val cashierReset = repo.resetPinWithPassword("KasirPass#1", "258014")
        assertTrue(cashierReset is RepositoryResult.Error)
        assertNull(api.lastResetOwnerPin)

        // Owner resets PIN cleanly without logout
        store.saveSessionUser(SessionUser("Owner", "OWNER", true, userId = "o1", tenantId = "t1"))
        val ownerReset = repo.resetPinWithPassword("OwnerPass#1", "258014")
        assertTrue(ownerReset is RepositoryResult.Success)
        assertEquals("258014", api.lastResetOwnerPin?.newPin)
        assertTrue(sessionManager.hasAccessToken())

        // Dynamic offline PIN TTL (e.g. 2 days from settings -> expires after 2 days + 1ms)
        var wallMillis = 1_800_000_000_000L
        val verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 100)
        val ttlService = DefaultPinUnlockService(
            authApiProvider = { api },
            sessionManager = sessionManager,
            deviceIdProvider = { "dev-1" },
            verifierStore = verifierStore,
            ioDispatcher = dispatcher,
            elapsedRealtimeMillis = { wallMillis },
            bootCountProvider = { 1L },
            offlinePinValidDaysProvider = { 2 },
            clockMillis = { wallMillis },
        )
        assertEquals(RepositoryResult.Success(PinUnlockResult.Unlocked), ttlService.unlock("258014"))
        sessionManager.lockForResume()
        api.throwOfflineOnUnlock = true
        wallMillis += 2L * 24L * 60L * 60L * 1000L
        assertEquals(RepositoryResult.Success(PinUnlockResult.Unlocked), ttlService.unlock("258014"))

        sessionManager.lockForResume()
        wallMillis += 1L
        assertTrue(ttlService.unlock("258014") is RepositoryResult.Error)
    }

    @Test
    fun activeSessionsUsesDirectArrayEnvelopeAndRevokesSession() = runTest {
        val store = MemoryAuthTokenStore().apply {
            saveTokens("acc-1", "ref-1")
            saveSessionUser(SessionUser("Owner", "OWNER", true, userId = "o1", tenantId = "t1"))
        }
        val api = ProgrammableAuthApi()
        val repo = RemoteAuthRepository(SessionManager(store), { api }, { "dev-1" }, dispatcher)

        val sessions = (repo.getActiveSessions() as RepositoryResult.Success).data
        assertEquals(2, sessions.size)
        assertTrue(sessions.first().current)
        assertEquals("fam-2", sessions[1].familyId)

        val revoke = repo.revokeSession("fam-2")
        assertTrue(revoke is RepositoryResult.Success)
        assertEquals("fam-2", api.lastRevokedFamilyId)
    }
}

private class ProgrammableAuthApi : AuthApi {
    var lastOwnerLogin: OwnerLoginRequestDto? = null
    var lastOtpReset: ResetPasswordOtpRequestDto? = null
    var lastResetOwnerPin: ResetOwnerPinRequestDto? = null
    var lastRevokedFamilyId: String? = null
    var returnTokensOnPasswordChange: Boolean = true
    var failGetTenants: Boolean = false
    var throwOfflineOnUnlock: Boolean = false

    override suspend fun ownerLogin(request: OwnerLoginRequestDto): Response<ApiEnvelope<AuthDataDto>> {
        lastOwnerLogin = request
        if (request.tenantCode.isNullOrBlank()) {
            return Response.error(
                409,
                """
                {
                  "error": {
                    "code": "TENANT_SELECTION_REQUIRED",
                    "message": "Pilih usaha",
                    "details": {
                      "tenants": [
                        {"id": "t1", "code": "toko-a", "name": "Toko A", "status": "ACTIVE"},
                        {"id": "t2", "code": "toko-b", "name": "Toko B", "status": "ACTIVE"}
                      ]
                    }
                  }
                }
                """.trimIndent().toResponseBody("application/json".toMediaType())
            )
        }
        return Response.success(
            ApiEnvelope(
                data = AuthDataDto(
                    accessToken = "owner-acc-${request.tenantCode}",
                    refreshToken = "owner-ref-${request.tenantCode}",
                    user = AuthUserDto(id = "u-owner", email = request.email, name = "Pemilik", mustChangePassword = true),
                    membership = AuthMembershipDto(id = "m-owner", role = "OWNER", username = "owner"),
                    tenant = AuthTenantDto(id = "t-${request.tenantCode}", code = request.tenantCode!!, name = "Usaha ${request.tenantCode}"),
                    capabilities = listOf("ANALYTICS_VIEW", "STORE_SETTINGS_MANAGE"),
                )
            )
        )
    }

    override suspend fun cashierLogin(request: CashierLoginRequestDto): Response<ApiEnvelope<AuthDataDto>> {
        return Response.success(
            ApiEnvelope(
                data = AuthDataDto(
                    accessToken = "cashier-acc",
                    refreshToken = "cashier-ref",
                    user = AuthUserDto(id = "u-kasir", name = "Kasir Satu"),
                    membership = AuthMembershipDto(id = "m-kasir", role = "KASIR", username = request.username),
                    tenant = AuthTenantDto(id = "t-demo", code = request.tenantCode, name = "Demo"),
                    capabilities = listOf("POS", "CASH_SESSION", "STOCK_VIEW"),
                )
            )
        )
    }

    override suspend fun getOwnerTenants(): Response<ApiEnvelope<JsonElement>> {
        if (failGetTenants) {
            return Response.error(503, """{"error":{"code":"SERVICE_UNAVAILABLE","message":"down"}}""".toResponseBody("application/json".toMediaType()))
        }
        val items = buildJsonArray {
            add(buildJsonObject {
                put("id", JsonPrimitive("t1"))
                put("code", JsonPrimitive("toko-a"))
                put("name", JsonPrimitive("Toko A"))
            })
            add(buildJsonObject {
                put("id", JsonPrimitive("t2"))
                put("code", JsonPrimitive("toko-b"))
                put("name", JsonPrimitive("Toko B"))
            })
        }
        return Response.success(ApiEnvelope(data = buildJsonObject { put("items", items) }))
    }

    override suspend fun switchTenant(request: SwitchTenantRequestDto): Response<ApiEnvelope<AuthDataDto>> {
        return Response.success(
            ApiEnvelope(
                data = AuthDataDto(
                    accessToken = "sw-acc",
                    refreshToken = "sw-ref",
                    user = AuthUserDto(id = "u-owner", email = "owner@demo.local", name = "Pemilik"),
                    membership = AuthMembershipDto(id = "m-2", role = "OWNER"),
                    tenant = AuthTenantDto(id = "t2", code = request.tenantCode, name = "Toko B"),
                    capabilities = listOf("ANALYTICS_VIEW", "STORE_SETTINGS_MANAGE"),
                )
            )
        )
    }

    override suspend fun logout(request: LogoutRequestDto): Response<ApiEnvelope<JsonObject>> =
        Response.success(ApiEnvelope(data = JsonObject(emptyMap())))

    override suspend fun logoutAll(): Response<ApiEnvelope<JsonObject>> =
        Response.success(ApiEnvelope(data = JsonObject(emptyMap())))

    override suspend fun getMe(): Response<ApiEnvelope<MeDataDto>> =
        Response.success(
            ApiEnvelope(
                data = MeDataDto(
                    user = AuthUserDto(id = "u-owner", name = "Pemilik"),
                    membership = AuthMembershipDto(id = "m1", role = "OWNER"),
                    tenant = AuthTenantDto(id = "t1", code = "toko-a", name = "Toko A"),
                )
            )
        )

    override suspend fun unlock(request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>> {
        if (throwOfflineOnUnlock) throw ConnectException("offline")
        return Response.success(ApiEnvelope(data = UnlockDataDto(valid = true, attemptsLeft = 5)))
    }

    override suspend fun changeMyPassword(request: ChangePasswordRequestDto): Response<ApiEnvelope<JsonElement>> {
        val payload = if (returnTokensOnPasswordChange) {
            buildJsonObject {
                put("accessToken", JsonPrimitive("rotated-access"))
                put("refreshToken", JsonPrimitive("rotated-refresh"))
            }
        } else {
            JsonObject(emptyMap())
        }
        return Response.success(ApiEnvelope(data = payload))
    }

    override suspend fun changeMyPin(request: ChangePinRequestDto): Response<ApiEnvelope<JsonObject>> =
        Response.success(ApiEnvelope(data = JsonObject(emptyMap())))

    override suspend fun resetOwnerPin(request: ResetOwnerPinRequestDto): Response<ApiEnvelope<JsonObject>> {
        lastResetOwnerPin = request
        return Response.success(ApiEnvelope(data = JsonObject(emptyMap())))
    }

    override suspend fun forgotPassword(request: ForgotPasswordRequestDto): Response<ApiEnvelope<ForgotPasswordDataDto>> =
        Response.success(
            ApiEnvelope(data = ForgotPasswordDataDto(message = "Jika email terdaftar, kode OTP 6 digit telah dikirim."))
        )

    override suspend fun resetPasswordWithOtp(request: ResetPasswordOtpRequestDto): Response<ApiEnvelope<JsonObject>> {
        lastOtpReset = request
        return Response.success(ApiEnvelope(data = JsonObject(emptyMap())))
    }

    override suspend fun forgotPin(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPinDataDto>> = error("unused")

    override suspend fun verifyPinResetCode(request: id.dagara.app.data.remote.dto.VerifyPinResetCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.VerifyPinResetCodeDataDto>> = error("unused")

    override suspend fun resetPinWithCode(request: id.dagara.app.data.remote.dto.ResetPinWithCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ResetPinWithCodeDataDto>> = error("unused")

    override suspend fun getSessions(): Response<ApiEnvelope<List<DeviceSessionDto>>> =
        Response.success(
            ApiEnvelope(
                data = listOf(
                    DeviceSessionDto(
                        familyId = "fam-1",
                        deviceId = "dev-1",
                        clientType = "android",
                        createdAt = "2026-12-10T00:00:00Z",
                        lastUsedAt = "2026-12-13T00:00:00Z",
                        expiresAt = "2026-12-20T00:00:00Z",
                        current = true,
                    ),
                    DeviceSessionDto(
                        familyId = "fam-2",
                        deviceId = "dev-2",
                        clientType = "android",
                        createdAt = "2026-12-11T00:00:00Z",
                        lastUsedAt = "2026-12-12T00:00:00Z",
                        expiresAt = "2026-12-21T00:00:00Z",
                        current = false,
                    ),
                )
            )
        )

    override suspend fun revokeSession(familyId: String): Response<ApiEnvelope<JsonObject>> {
        lastRevokedFamilyId = familyId
        return Response.success(ApiEnvelope(data = JsonObject(emptyMap())))
    }
}

private class MemoryAuthTokenStore : TokenStore {
    private var access: String? = null
    private var refresh: String? = null
    private var user: SessionUser? = null
    private var lastCashierCode: String? = null
    private var cachedTenants: List<TenantOption> = emptyList()

    override fun readAccessToken(): String? = access
    override fun hasStoredAccessToken(): Boolean = !access.isNullOrBlank()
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
    override fun readLastCashierTenantCode(): String? = lastCashierCode
    override fun saveLastCashierTenantCode(tenantCode: String) { lastCashierCode = tenantCode }
    override fun readCachedOwnerTenants(): List<TenantOption> = cachedTenants
    override fun saveCachedOwnerTenants(tenants: List<TenantOption>) { cachedTenants = tenants }
}
