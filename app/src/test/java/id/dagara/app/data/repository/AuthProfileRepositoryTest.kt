package id.dagara.app.data.repository

import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.remote.dto.DeviceSessionDto
import id.dagara.app.data.remote.v1.CreateMemberV1RequestDto
import id.dagara.app.data.remote.v1.MemberResetResultV1Dto
import id.dagara.app.data.remote.v1.MemberRevokeSessionResultV1Dto
import id.dagara.app.data.remote.v1.MemberV1Dto
import id.dagara.app.data.remote.v1.MembersV1Api
import id.dagara.app.data.remote.v1.ResetMemberPasswordV1RequestDto
import id.dagara.app.data.remote.v1.ResetMemberPinV1RequestDto
import id.dagara.app.data.remote.v1.UpdateMemberV1RequestDto
import id.dagara.app.data.remote.dto.AuthMembershipDto
import id.dagara.app.data.remote.dto.AuthTenantDto
import id.dagara.app.data.remote.dto.AuthUserDto
import id.dagara.app.data.remote.dto.ChangePasswordRequestDto
import id.dagara.app.data.remote.dto.ChangePinRequestDto
import id.dagara.app.data.remote.dto.MeDataDto
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import id.dagara.app.data.session.SessionEvent
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class AuthProfileRepositoryTest {
    @Test
    fun profileUsesAuthoritativeServerDataAndRefreshesSession() = runBlocking {
        val api = FakeProfileAuthApi()
        val store = ProfileTokenStore().apply {
            saveTokens("access", "refresh")
            saveSessionUser(
                SessionUser(
                    name = "Siti Aminah",
                    role = "kasir",
                    isActive = true,
                    joinedAt = "2026-01-02T10:00:00+07:00",
                    lastLoginAt = null,
                    userId = "user-1"
                )
            )
        }
        val repository = RemoteAuthRepository(api, SessionManager(store))

        val result = repository.getProfile() as RepositoryResult.Success

        assertEquals("siti", result.data.username)
        assertEquals("KASIR", result.data.role)
        assertEquals("Siti Aminah", result.data.name)
        assertEquals("Siti Aminah", store.readSessionUser()?.name)
    }

    @Test
    fun selfCredentialChangesUseDedicatedEndpoints() = runBlocking {
        val api = FakeProfileAuthApi()
        val repository = RemoteAuthRepository(api, SessionManager(ProfileTokenStore()))

        assertTrue(repository.changeMyPassword("old-pass", "new-pass") is RepositoryResult.Success)
        assertEquals(ChangePasswordRequestDto("old-pass", "new-pass"), api.passwordRequest)
        assertTrue(repository.changeMyPin("1234", "567890") is RepositoryResult.Success)
        assertEquals(ChangePinRequestDto("1234", "567890"), api.pinRequest)
    }

    @Test
    fun changeMyPasswordSuccessClearsSessionAndEmitsPasswordChangedWhileFailureKeepsSession() = runTest {
        val store = ProfileTokenStore().apply {
            saveTokens("access-1", "refresh-1")
            saveSessionUser(SessionUser("Siti", "KASIR", true, "2026-01-02", null, "usr-1"))
        }
        val sessionManager = SessionManager(store)
        val failingApi = FakeProfileAuthApi(
            passwordResponse = Response.error(
                400,
                """{"success":false,"code":"INVALID_PASSWORD","message":"Kata sandi saat ini salah"}"""
                    .toResponseBody("application/json".toMediaType())
            )
        )
        val failingRepo = RemoteAuthRepository(failingApi, sessionManager)

        assertTrue(failingRepo.changeMyPassword("wrong-pass", "new-pass-8") is RepositoryResult.Error)
        assertTrue(sessionManager.hasAccessToken())
        assertEquals("access-1", store.readAccessToken())

        val events = mutableListOf<SessionEvent>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            events.add(sessionManager.events.first())
        }
        val successRepo = RemoteAuthRepository(FakeProfileAuthApi(), sessionManager)
        assertTrue(successRepo.changeMyPassword("old-pass", "new-pass-8") is RepositoryResult.Success)
        job.join()

        assertFalse(sessionManager.hasAccessToken())
        assertNull(store.readAccessToken())
        assertNull(store.readRefreshToken())
        assertNull(store.readSessionUser())
        assertEquals(listOf(SessionEvent.PasswordChanged), events)
    }

    @Test
    fun updateProfilePersistsNameUsernameEmailToServerAndSession() = runBlocking {
        val authApi = FakeProfileAuthApi()
        val membersApi = FakeProfileMembersV1Api()
        val store = ProfileTokenStore().apply {
            saveTokens("access", "refresh")
            saveSessionUser(
                SessionUser(
                    name = "Pemilik Toko",
                    role = "OWNER",
                    isActive = true,
                    joinedAt = "2026-01-02T10:00:00+07:00",
                    lastLoginAt = null,
                    userId = "usr-owner-1",
                    membershipId = "mbr-owner-1",
                    username = "owner",
                    email = "owner@gmail.com"
                )
            )
        }
        val repository = RemoteAuthRepository(authApi, SessionManager(store), membersV1ApiProvider = { membersApi })

        val res = repository.updateProfile(
            name = "Haji Ahmad",
            username = "ahmad.owner",
            email = "ahmad@barokah.id"
        ) as RepositoryResult.Success

        assertEquals("mbr-owner-1", membersApi.updatedMemberId)
        assertEquals("Haji Ahmad", membersApi.lastUpdateRequest?.name)
        assertEquals("ahmad.owner", membersApi.lastUpdateRequest?.username)
        assertEquals("ahmad@barokah.id", membersApi.lastUpdateRequest?.email)
        assertEquals("OWNER", membersApi.lastUpdateRequest?.role)

        assertEquals("Haji Ahmad", res.data.name)
        assertEquals("ahmad.owner", res.data.username)
        assertEquals("ahmad@barokah.id", res.data.email)
        assertEquals("Haji Ahmad", store.readSessionUser()?.name)
        assertEquals("ahmad.owner", store.readSessionUser()?.username)
        assertEquals("ahmad@barokah.id", store.readSessionUser()?.email)
    }
}

private class FakeProfileMembersV1Api : MembersV1Api {
    var updatedMemberId: String? = null
    var lastUpdateRequest: UpdateMemberV1RequestDto? = null

    override suspend fun listMembers(
        page: Int,
        limit: Int,
        search: String?,
        role: String?,
        status: String?,
    ): Response<ApiEnvelope<List<MemberV1Dto>>> =
        Response.success(
            ApiEnvelope(
                data = listOf(
                    MemberV1Dto(
                        id = "mbr-owner-1",
                        userId = "usr-owner-1",
                        name = "Pemilik Toko",
                        email = "owner@gmail.com",
                        username = "owner",
                        role = "OWNER",
                        status = "ACTIVE",
                        userActive = true,
                        createdAt = "2026-01-02T10:00:00+07:00",
                    )
                )
            )
        )

    override suspend fun listMembersTyped(page: Int, limit: Int): Response<ApiEnvelope<List<MemberV1Dto>>> =
        listMembers(page = page, limit = limit)

    override suspend fun getMember(id: String): Response<ApiEnvelope<MemberV1Dto>> =
        error("not used")

    override suspend fun createMember(request: CreateMemberV1RequestDto): Response<ApiEnvelope<MemberV1Dto>> =
        error("not used")

    override suspend fun updateMember(
        id: String,
        request: UpdateMemberV1RequestDto,
    ): Response<ApiEnvelope<MemberV1Dto>> {
        updatedMemberId = id
        lastUpdateRequest = request
        return Response.success(
            ApiEnvelope(
                data = MemberV1Dto(
                    id = id,
                    userId = "usr-owner-1",
                    name = request.name,
                    email = request.email,
                    username = request.username,
                    role = request.role,
                    status = request.status,
                    userActive = true,
                    createdAt = "2026-01-02T10:00:00+07:00",
                )
            )
        )
    }

    override suspend fun resetMemberPassword(
        id: String,
        request: ResetMemberPasswordV1RequestDto,
    ): Response<ApiEnvelope<MemberResetResultV1Dto>> = error("not used")

    override suspend fun resetMemberPin(
        id: String,
        request: ResetMemberPinV1RequestDto,
    ): Response<ApiEnvelope<MemberResetResultV1Dto>> = error("not used")

    override suspend fun listMemberSessions(id: String): Response<ApiEnvelope<List<DeviceSessionDto>>> =
        error("not used")

    override suspend fun revokeMemberSession(
        id: String,
        familyId: String,
    ): Response<ApiEnvelope<MemberRevokeSessionResultV1Dto>> = error("not used")
}

private class FakeProfileAuthApi(
    private val passwordResponse: Response<ApiEnvelope<JsonElement>> = Response.success(ApiEnvelope(data = JsonObject(emptyMap())))
) : AuthApi {
    var passwordRequest: ChangePasswordRequestDto? = null
    var pinRequest: ChangePinRequestDto? = null

    override suspend fun ownerLogin(request: id.dagara.app.data.remote.dto.OwnerLoginRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("not used")
    override suspend fun cashierLogin(request: id.dagara.app.data.remote.dto.CashierLoginRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("not used")
    override suspend fun getOwnerTenants(): Response<ApiEnvelope<JsonElement>> = error("not used")
    override suspend fun switchTenant(request: id.dagara.app.data.remote.dto.SwitchTenantRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("not used")
    override suspend fun logout(request: id.dagara.app.data.remote.dto.LogoutRequestDto): Response<ApiEnvelope<JsonObject>> = error("not used")
    override suspend fun logoutAll(): Response<ApiEnvelope<JsonObject>> = error("not used")
    override suspend fun unlock(request: id.dagara.app.data.remote.dto.UnlockRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.UnlockDataDto>> = error("not used")
    override suspend fun resetOwnerPin(request: id.dagara.app.data.remote.dto.ResetOwnerPinRequestDto): Response<ApiEnvelope<JsonObject>> = error("not used")
    override suspend fun forgotPin(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPinDataDto>> = error("not used")
    override suspend fun verifyPinResetCode(request: id.dagara.app.data.remote.dto.VerifyPinResetCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.VerifyPinResetCodeDataDto>> = error("not used")
    override suspend fun resetPinWithCode(request: id.dagara.app.data.remote.dto.ResetPinWithCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ResetPinWithCodeDataDto>> = error("not used")
    override suspend fun forgotPassword(request: id.dagara.app.data.remote.dto.ForgotPasswordRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPasswordDataDto>> = error("not used")
    override suspend fun resetPasswordWithOtp(request: id.dagara.app.data.remote.dto.ResetPasswordOtpRequestDto): Response<ApiEnvelope<JsonObject>> = error("not used")
    override suspend fun getSessions(): Response<ApiEnvelope<List<id.dagara.app.data.remote.dto.DeviceSessionDto>>> = error("not used")
    override suspend fun revokeSession(familyId: String): Response<ApiEnvelope<JsonObject>> = error("not used")

    override suspend fun getMe(): Response<ApiEnvelope<MeDataDto>> = Response.success(
        ApiEnvelope(data = profileResponse())
    )
    override suspend fun changeMyPassword(request: ChangePasswordRequestDto): Response<ApiEnvelope<JsonElement>> {
        passwordRequest = request
        return passwordResponse
    }
    override suspend fun changeMyPin(request: ChangePinRequestDto): Response<ApiEnvelope<JsonObject>> {
        pinRequest = request
        return Response.success(ApiEnvelope(data = JsonObject(emptyMap())))
    }

    private fun profileResponse() = MeDataDto(
        user = AuthUserDto(id = "user-1", name = "Siti Aminah", isActive = true),
        membership = AuthMembershipDto(id = "m-1", role = "KASIR", username = "siti"),
        tenant = AuthTenantDto(id = "t-1", code = "demo", name = "Demo Store"),
    )
}

private class ProfileTokenStore : TokenStore {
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
