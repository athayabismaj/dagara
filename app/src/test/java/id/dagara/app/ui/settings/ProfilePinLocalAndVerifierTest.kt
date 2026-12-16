package id.dagara.app.ui.settings

import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.OfflinePinLockoutRecord
import id.dagara.app.data.auth.OfflinePinVerifierRecord
import id.dagara.app.data.auth.OfflinePinVerifierStore
import id.dagara.app.data.local.isolation.TenantRecoveryPinResult
import id.dagara.app.data.local.isolation.TenantRecoveryPinVerifier
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.AuthDataDto
import id.dagara.app.data.remote.dto.CashierLoginRequestDto
import id.dagara.app.data.remote.dto.ChangePasswordRequestDto
import id.dagara.app.data.remote.dto.ChangePinRequestDto
import id.dagara.app.data.remote.dto.DeviceSessionDto
import id.dagara.app.data.remote.dto.ForgotPasswordDataDto
import id.dagara.app.data.remote.dto.ForgotPasswordRequestDto
import id.dagara.app.data.remote.dto.ForgotPinDataDto
import id.dagara.app.data.remote.dto.LogoutRequestDto
import id.dagara.app.data.remote.dto.MeDataDto
import id.dagara.app.data.remote.dto.OwnerLoginRequestDto
import id.dagara.app.data.remote.dto.ResetOwnerPinRequestDto
import id.dagara.app.data.remote.dto.ResetPasswordOtpRequestDto
import id.dagara.app.data.remote.dto.ResetPinWithCodeDataDto
import id.dagara.app.data.remote.dto.ResetPinWithCodeRequestDto
import id.dagara.app.data.remote.dto.SwitchTenantRequestDto
import id.dagara.app.data.remote.dto.UnlockDataDto
import id.dagara.app.data.remote.dto.UnlockRequestDto
import id.dagara.app.data.remote.dto.VerifyPinResetCodeDataDto
import id.dagara.app.data.remote.dto.VerifyPinResetCodeRequestDto
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.remote.v1.CreateMemberV1RequestDto
import id.dagara.app.data.remote.v1.MemberOutletV1Dto
import id.dagara.app.data.remote.v1.MemberV1Dto
import id.dagara.app.data.remote.v1.MembersV1Api
import id.dagara.app.data.remote.v1.ResetMemberPasswordV1RequestDto
import id.dagara.app.data.remote.v1.ResetMemberPinV1RequestDto
import id.dagara.app.data.remote.v1.UpdateMemberV1RequestDto
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RemoteAuthRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import java.security.MessageDigest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class ProfilePinLocalAndVerifierTest {
    private val dispatcher = StandardTestDispatcher()

    @Test
    fun verifyCurrentPinLocallyEnforcesRoleLockoutWithoutCallingUnlockEndpoint() = runTest(dispatcher) {
        var unlockApiCalls = 0
        val nowWall = 1_700_000_000_000L
        val nowElapsed = 500_000L

        val ownerTokenStore = InMemoryProfileTokenStore().apply {
            saveTokens("acc-1", "ref-1")
            saveSessionUser(
                SessionUser(
                    userId = "usr-owner-1",
                    name = "Hendra Wijaya",
                    role = "OWNER",
                    email = "hendra@usaha.id",
                    tenantId = "ten-1",
                    isActive = true,
                )
            )
        }
        val ownerSession = SessionManager(ownerTokenStore)
        val ownerVerifierStore = TestInMemoryVerifierStore()
        val api = ProgrammableProfileAuthApi(
            onUnlock = {
                unlockApiCalls++
                Response.success(ApiEnvelope(data = UnlockDataDto(valid = true, attemptsLeft = 3)))
            }
        )
        val ownerPinService = DefaultPinUnlockService(
            authApiProvider = { api },
            sessionManager = ownerSession,
            verifierStore = ownerVerifierStore,
            ioDispatcher = dispatcher,
            elapsedRealtimeMillis = { nowElapsed },
            bootCountProvider = { 1L },
            clockMillis = { nowWall },
        )
        val ownerRepo = RemoteAuthRepository(
            sessionManager = ownerSession,
            authApiProvider = { api },
            ioDispatcher = dispatcher,
            pinUnlockService = ownerPinService,
            clockMillis = { nowWall },
        )

        ownerPinService.recordOnlineVerifiedPin("135790")

        // Benar -> sukses lokal tanpa menyentuh /auth/unlock
        val ok = ownerRepo.verifyCurrentPinLocally("135790") as RepositoryResult.Success
        assertEquals(PinUnlockResult.Unlocked, ok.data)
        assertEquals(0, unlockApiCalls)

        // Kebijakan pemilik: terkunci pada percobaan salah ke-3
        val fail1 = (ownerRepo.verifyCurrentPinLocally("999999") as RepositoryResult.Success).data as PinUnlockResult.Failed
        assertFalse(fail1.isLocked)
        assertEquals(2, fail1.attemptsLeft)

        val fail2 = (ownerRepo.verifyCurrentPinLocally("999999") as RepositoryResult.Success).data as PinUnlockResult.Failed
        assertFalse(fail2.isLocked)
        assertEquals(1, fail2.attemptsLeft)

        val fail3 = (ownerRepo.verifyCurrentPinLocally("999999") as RepositoryResult.Success).data as PinUnlockResult.Failed
        assertTrue(fail3.isLocked)
        assertEquals(0, fail3.attemptsLeft)
        assertEquals(0, unlockApiCalls)
    }

    @Test
    fun changeMyPinUpdatesPrimaryAndRecoveryOfflineVerifiersAndClearsLockout() = runTest(dispatcher) {
        val nowWall = 1_700_000_000_000L
        val nowElapsed = 500_000L
        val tokenStore = InMemoryProfileTokenStore().apply {
            saveTokens("acc-1", "ref-1")
            saveSessionUser(
                SessionUser(
                    userId = "usr-kasir-1",
                    name = "Sari Lestari",
                    username = "sari",
                    role = "KASIR",
                    tenantId = "ten-1",
                    isActive = true,
                )
            )
        }
        val sessionManager = SessionManager(tokenStore)
        val verifierStore = TestInMemoryVerifierStore()
        var changePinRequests = 0
        val api = ProgrammableProfileAuthApi(
            onChangePin = { req ->
                changePinRequests++
                assertEquals("135790", req.oldPin)
                assertEquals("246810", req.newPin)
                Response.success(ApiEnvelope(data = JsonObject(emptyMap())))
            }
        )
        val pinService = DefaultPinUnlockService(
            authApiProvider = { api },
            sessionManager = sessionManager,
            verifierStore = verifierStore,
            ioDispatcher = dispatcher,
            elapsedRealtimeMillis = { nowElapsed },
            bootCountProvider = { 1L },
            clockMillis = { nowWall },
        )
        val repo = RemoteAuthRepository(
            sessionManager = sessionManager,
            authApiProvider = { api },
            ioDispatcher = dispatcher,
            pinUnlockService = pinService,
            clockMillis = { nowWall },
        )
        val recoveryVerifier = TenantRecoveryPinVerifier(
            verifierStore = verifierStore,
            ioDispatcher = dispatcher,
            cryptoDispatcher = dispatcher,
            clockMillis = { nowWall },
            elapsedRealtimeMillis = { nowElapsed },
            bootCountProvider = { 1L },
        )

        pinService.recordOnlineVerifiedPin("135790")
        // Simulasikan ada 1 percobaan gagal sebelumnya
        pinService.verifyPinLocally("999999")
        assertEquals(1, verifierStore.readLockout("ten-1:usr-kasir-1")?.failedAttempts)

        val changeResult = repo.changeMyPin("135790", "246810")
        assertTrue(changeResult is RepositoryResult.Success)
        assertEquals(1, changePinRequests)
        assertNull(verifierStore.readLockout("ten-1:usr-kasir-1"))

        // Verifier utama menolak PIN lama dan menerima PIN baru
        val oldLocal = (repo.verifyCurrentPinLocally("135790") as RepositoryResult.Success).data
        assertTrue(oldLocal is PinUnlockResult.Failed)
        verifierStore.clearLockout("ten-1:usr-kasir-1")
        val newLocal = (repo.verifyCurrentPinLocally("246810") as RepositoryResult.Success).data
        assertEquals(PinUnlockResult.Unlocked, newLocal)

        // Verifier pemulihan menolak PIN lama dan menerima PIN baru
        assertTrue(recoveryVerifier.verifyPin("ten-1", "135790") is TenantRecoveryPinResult.InvalidPin)
        assertTrue(recoveryVerifier.verifyPin("ten-1", "246810") is TenantRecoveryPinResult.Verified)
    }

    @Test
    fun updateProfileOwnerWithoutUsernameUpdatesMemberAndReactiveSessionName() = runTest(dispatcher) {
        val tokenStore = InMemoryProfileTokenStore().apply {
            saveTokens("acc-1", "ref-1")
            saveSessionUser(
                SessionUser(
                    userId = "usr-owner-1",
                    membershipId = "mbr-owner-1",
                    name = "Hendra Wijaya",
                    username = null,
                    email = "hendra@usaha.id",
                    role = "OWNER",
                    tenantId = "ten-1",
                    isActive = true,
                )
            )
        }
        val sessionManager = SessionManager(tokenStore)
        var capturedUpdate: UpdateMemberV1RequestDto? = null
        val membersApi = object : MembersV1Api {
            override suspend fun listMembers(
                page: Int,
                limit: Int,
                search: String?,
                role: String?,
                status: String?,
            ): Response<ApiEnvelope<List<MemberV1Dto>>> = Response.success(
                ApiEnvelope(
                    data = listOf(
                        MemberV1Dto(
                            id = "mbr-owner-1",
                            userId = "usr-owner-1",
                            name = "Hendra Wijaya",
                            email = "hendra@usaha.id",
                            username = null,
                            role = "OWNER",
                            status = "ACTIVE",
                            userActive = true,
                            outlet = MemberOutletV1Dto(id = "out-1", code = "MAIN", name = "Toko Utama"),
                        )
                    )
                )
            )

            override suspend fun listMembersTyped(
                page: Int,
                limit: Int,
            ): Response<ApiEnvelope<List<MemberV1Dto>>> = listMembers(page = page, limit = limit)

            override suspend fun getMember(id: String): Response<ApiEnvelope<MemberV1Dto>> = error("unused")
            override suspend fun createMember(request: CreateMemberV1RequestDto): Response<ApiEnvelope<MemberV1Dto>> = error("unused")
            override suspend fun updateMember(
                id: String,
                request: UpdateMemberV1RequestDto,
            ): Response<ApiEnvelope<MemberV1Dto>> {
                capturedUpdate = request
                return Response.success(
                    ApiEnvelope(
                        data = MemberV1Dto(
                            id = id,
                            userId = "usr-owner-1",
                            name = request.name,
                            email = "hendra@usaha.id",
                            username = request.username,
                            role = request.role,
                            status = request.status,
                            userActive = true,
                        )
                    )
                )
            }
            override suspend fun resetMemberPassword(id: String, request: ResetMemberPasswordV1RequestDto) = error("unused")
            override suspend fun resetMemberPin(id: String, request: ResetMemberPinV1RequestDto) = error("unused")
            override suspend fun listMemberSessions(id: String) = error("unused")
            override suspend fun revokeMemberSession(id: String, familyId: String) = error("unused")
        }

        val repo = RemoteAuthRepository(
            sessionManager = sessionManager,
            authApiProvider = { ProgrammableProfileAuthApi() },
            ioDispatcher = dispatcher,
            membersV1ApiProvider = { membersApi },
        )

        val result = repo.updateProfile(
            name = "Hendra Baru",
            username = "hendra@usaha.id",
            email = "hendra@usaha.id",
        )
        assertTrue(result is RepositoryResult.Success)
        assertEquals("Hendra Baru", (result as RepositoryResult.Success).data.name)
        assertEquals("Hendra Baru", capturedUpdate?.name)
        assertNull(capturedUpdate?.username)
        assertEquals("Hendra Baru", sessionManager.activeSessionFlow.value?.name)
        assertNull(sessionManager.activeSessionFlow.value?.username)
    }
}

private class InMemoryProfileTokenStore : TokenStore {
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

private class TestInMemoryVerifierStore : OfflinePinVerifierStore {
    private val verifiers = mutableMapOf<String, OfflinePinVerifierRecord>()
    private val lockouts = mutableMapOf<String, OfflinePinLockoutRecord>()
    private val recoveryVerifiers = mutableMapOf<String, MutableList<OfflinePinVerifierRecord>>()
    private val recoveryLockouts = mutableMapOf<String, OfflinePinLockoutRecord>()

    override fun deriveVerifierRecord(
        userId: String,
        pin: String,
        verifiedAtMillis: Long,
        verifiedAtElapsedMillis: Long?,
        verifiedAtBootCount: Long?,
    ): OfflinePinVerifierRecord = OfflinePinVerifierRecord(
        userId = userId,
        saltBase64 = "salt",
        hashBase64 = sha256(pin),
        iterations = 1,
        lastOnlineVerifiedAtMillis = verifiedAtMillis,
        verifiedAtElapsedMillis = verifiedAtElapsedMillis,
        verifiedAtBootCount = verifiedAtBootCount,
        highWaterWallClockMillis = verifiedAtMillis,
        highWaterElapsedMillis = verifiedAtElapsedMillis,
        highWaterBootCount = verifiedAtBootCount,
    )

    override fun saveVerifier(
        userId: String,
        pin: String,
        verifiedAtMillis: Long,
        verifiedAtElapsedMillis: Long?,
        verifiedAtBootCount: Long?,
    ) {
        verifiers[userId] = deriveVerifierRecord(userId, pin, verifiedAtMillis, verifiedAtElapsedMillis, verifiedAtBootCount)
    }

    override fun updateVerifierRecord(record: OfflinePinVerifierRecord) {
        verifiers[record.userId] = record
    }

    override fun readVerifier(userId: String): OfflinePinVerifierRecord? = verifiers[userId]

    override fun verifyPin(record: OfflinePinVerifierRecord, pin: String): Boolean =
        record.hashBase64 == sha256(pin)

    override fun readLockout(userId: String): OfflinePinLockoutRecord? = lockouts[userId]

    override fun saveLockout(record: OfflinePinLockoutRecord) {
        lockouts[record.userId] = record
    }

    override fun clearLockout(userId: String) {
        lockouts.remove(userId)
    }

    override fun clearAll() {
        verifiers.clear()
        lockouts.clear()
    }

    override fun saveTenantRecoveryVerifier(record: OfflinePinVerifierRecord) {
        val tenantId = record.tenantId ?: return
        val list = recoveryVerifiers.getOrPut(tenantId) { mutableListOf() }
        list.removeAll { it.userId == record.userId }
        list += record
    }

    override fun readTenantRecoveryVerifiers(tenantId: String): List<OfflinePinVerifierRecord> =
        recoveryVerifiers[tenantId].orEmpty()

    override fun readRecoveryLockout(key: String): OfflinePinLockoutRecord? = recoveryLockouts[key]
    override fun saveRecoveryLockout(record: OfflinePinLockoutRecord) {
        recoveryLockouts[record.userId] = record
    }
    override fun clearRecoveryLockout(key: String) {
        recoveryLockouts.remove(key)
    }

    private fun sha256(pin: String): String =
        MessageDigest.getInstance("SHA-256").digest(pin.toByteArray()).joinToString("") { "%02x".format(it) }
}

private class ProgrammableProfileAuthApi(
    private val onUnlock: suspend (UnlockRequestDto) -> Response<ApiEnvelope<UnlockDataDto>> = {
        Response.success(ApiEnvelope(data = UnlockDataDto(valid = true, attemptsLeft = 5)))
    },
    private val onChangePin: suspend (ChangePinRequestDto) -> Response<ApiEnvelope<JsonObject>> = {
        Response.success(ApiEnvelope(data = JsonObject(emptyMap())))
    },
) : AuthApi {
    override suspend fun ownerLogin(request: OwnerLoginRequestDto): Response<ApiEnvelope<AuthDataDto>> = error("unused")
    override suspend fun cashierLogin(request: CashierLoginRequestDto): Response<ApiEnvelope<AuthDataDto>> = error("unused")
    override suspend fun getOwnerTenants(): Response<ApiEnvelope<JsonElement>> = error("unused")
    override suspend fun switchTenant(request: SwitchTenantRequestDto): Response<ApiEnvelope<AuthDataDto>> = error("unused")
    override suspend fun logout(request: LogoutRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun logoutAll(): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun getMe(): Response<ApiEnvelope<MeDataDto>> = error("unused")
    override suspend fun unlock(request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>> = onUnlock(request)
    override suspend fun changeMyPassword(request: ChangePasswordRequestDto): Response<ApiEnvelope<JsonElement>> = error("unused")
    override suspend fun changeMyPin(request: ChangePinRequestDto): Response<ApiEnvelope<JsonObject>> = onChangePin(request)
    override suspend fun resetOwnerPin(request: ResetOwnerPinRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun forgotPin(): Response<ApiEnvelope<ForgotPinDataDto>> = error("unused")
    override suspend fun verifyPinResetCode(request: VerifyPinResetCodeRequestDto): Response<ApiEnvelope<VerifyPinResetCodeDataDto>> = error("unused")
    override suspend fun resetPinWithCode(request: ResetPinWithCodeRequestDto): Response<ApiEnvelope<ResetPinWithCodeDataDto>> = error("unused")
    override suspend fun forgotPassword(request: ForgotPasswordRequestDto): Response<ApiEnvelope<ForgotPasswordDataDto>> = error("unused")
    override suspend fun resetPasswordWithOtp(request: ResetPasswordOtpRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
    override suspend fun getSessions(): Response<ApiEnvelope<List<DeviceSessionDto>>> = error("unused")
    override suspend fun revokeSession(familyId: String): Response<ApiEnvelope<JsonObject>> = error("unused")
}
