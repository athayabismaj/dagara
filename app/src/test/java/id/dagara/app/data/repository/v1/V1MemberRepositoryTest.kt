package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.CreateUserCommand
import id.dagara.app.data.model.UpdateStoreSettingsCommand
import id.dagara.app.data.model.UpdateUserCommand
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.NetworkModule
import id.dagara.app.data.remote.dto.CashierLoginRequestDto
import id.dagara.app.data.remote.dto.DeviceSessionDto
import id.dagara.app.data.remote.dto.OwnerLoginRequestDto
import id.dagara.app.data.remote.dto.SwitchTenantRequestDto
import id.dagara.app.data.remote.v1.CreateMemberV1RequestDto
import id.dagara.app.data.remote.v1.MemberOutletV1Dto
import id.dagara.app.data.remote.v1.MemberResetResultV1Dto
import id.dagara.app.data.remote.v1.MemberRevokeSessionResultV1Dto
import id.dagara.app.data.remote.v1.MemberV1Dto
import id.dagara.app.data.remote.v1.MembersV1Api
import id.dagara.app.data.remote.v1.OutletV1Api
import id.dagara.app.data.remote.v1.OutletV1Dto
import id.dagara.app.data.remote.v1.ResetMemberPasswordV1RequestDto
import id.dagara.app.data.remote.v1.ResetMemberPinV1RequestDto
import id.dagara.app.data.remote.v1.SettingsV1Api
import id.dagara.app.data.remote.v1.UpdateMemberV1RequestDto
import id.dagara.app.data.remote.v1.UpdateOutletV1RequestDto
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import java.math.BigDecimal
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class V1MemberRepositoryTest {

    private fun ownerSessionManager(): SessionManager {
        val store = InMemoryMemberTokenStore().apply {
            saveTokens("acc", "ref")
            saveSessionUser(
                SessionUser(
                    name = "Owner Utama",
                    role = "OWNER",
                    isActive = true,
                    userId = "usr-owner-1",
                    membershipId = "mbr-owner-1",
                    username = "owner",
                )
            )
        }
        return SessionManager(store)
    }

    @Test
    fun getUsers_mapsPaginationAndFieldsFromV1Envelope() = runTest {
        val membersApi = FakeMembersV1Api()
        val repo = V1MemberRepository({ membersApi }, { FakeOutletV1Api() }, ownerSessionManager())

        val result = repo.getUsers(page = 2, limit = 25, search = "budi") as RepositoryResult.Success

        assertEquals(2, membersApi.lastListPage)
        assertEquals(25, membersApi.lastListLimit)
        assertEquals("budi", membersApi.lastListSearch)
        assertEquals(42L, result.data.total)
        assertEquals(2, result.data.totalPages)
        val kasir = result.data.data.first { it.id == "mbr-kasir-1" }
        assertEquals("out-1", kasir.outletId)
        assertEquals("Outlet Pusat", kasir.outletName)
        assertEquals("KASIR", kasir.roleName)
        assertTrue(kasir.isActive)
    }

    @Test
    fun getOutlets_returnsOnlyActiveOutlets() = runTest {
        val repo = V1MemberRepository({ FakeMembersV1Api() }, { FakeOutletV1Api() }, ownerSessionManager())

        val outlets = (repo.getOutlets() as RepositoryResult.Success).data

        assertEquals(1, outlets.size)
        assertEquals("out-1", outlets.single().id)
        assertEquals("Outlet Pusat", outlets.single().name)
    }

    @Test
    fun createAndUpdateMember_withOutletAndResets_hitsOfficialEndpoints() = runTest {
        val membersApi = FakeMembersV1Api()
        val repo = V1MemberRepository({ membersApi }, { FakeOutletV1Api() }, ownerSessionManager())

        val created = repo.createUser(
            CreateUserCommand(
                name = "Siti Kasir",
                username = "siti.kasir",
                password = "password123",
                pin = "246810",
                email = "siti@toko.id",
                roleId = "KASIR",
                outletId = "out-1",
            )
        ) as RepositoryResult.Success
        assertEquals("out-1", membersApi.lastCreateRequest?.outletId)
        assertEquals("KASIR", created.data.roleName)

        repo.updateUser(
            userId = "mbr-kasir-1",
            command = UpdateUserCommand(
                name = "Budi Updated",
                username = "budi.updated",
                isActive = true,
                roleId = "KASIR",
                email = "budi@toko.id",
                newPassword = "newpassword8",
                newPin = "135790",
                outletId = "out-1",
            )
        ) as RepositoryResult.Success

        assertEquals("mbr-kasir-1", membersApi.lastUpdatedId)
        assertEquals("ACTIVE", membersApi.lastUpdateRequest?.status)
        assertEquals("newpassword8", membersApi.lastResetPassword)
        assertEquals("135790", membersApi.lastResetPin)
    }

    @Test
    fun ownerSelfDeactivation_isBlockedLocallyWithoutCallingServer() = runTest {
        val membersApi = FakeMembersV1Api()
        val repo = V1MemberRepository({ membersApi }, { FakeOutletV1Api() }, ownerSessionManager())

        val deactivateRes = repo.deactivateUser("mbr-owner-1") as RepositoryResult.Error
        assertEquals("SELF_DEACTIVATE_FORBIDDEN", deactivateRes.code)
        assertEquals(0, membersApi.updateCallCount)

        val updateRes = repo.updateUser(
            userId = "mbr-owner-1",
            command = UpdateUserCommand(
                name = "Owner Utama",
                username = "owner",
                isActive = false,
                roleId = "OWNER",
                email = null,
            )
        ) as RepositoryResult.Error
        assertEquals("SELF_DEACTIVATE_FORBIDDEN", updateRes.code)
        assertEquals(0, membersApi.updateCallCount)
    }

    @Test
    fun deactivateCashier_callsPutWithDisabledStatus() = runTest {
        val membersApi = FakeMembersV1Api()
        val repo = V1MemberRepository({ membersApi }, { FakeOutletV1Api() }, ownerSessionManager())

        val res = repo.deactivateUser("mbr-kasir-1")
        assertTrue(res is RepositoryResult.Success)
        assertEquals(1, membersApi.getMemberCallCount)
        assertEquals(0, membersApi.listMembersCallCount)
        assertEquals("mbr-kasir-1", membersApi.lastUpdatedId)
        assertEquals("DISABLED", membersApi.lastUpdateRequest?.status)
    }

    @Test
    fun getUserById_fetchesMemberDirectlyWithoutListScan() = runTest {
        val membersApi = FakeMembersV1Api()
        val repo = V1MemberRepository({ membersApi }, { FakeOutletV1Api() }, ownerSessionManager())

        val res = repo.getUserById("mbr-kasir-1") as RepositoryResult.Success

        assertEquals(1, membersApi.getMemberCallCount)
        assertEquals(0, membersApi.listMembersCallCount)
        assertEquals("mbr-kasir-1", res.data?.id)
        assertEquals("Budi Kasir", res.data?.name)
    }

    @Test
    fun getUserById_whenMemberNotFound_returnsFriendlyNotFoundError() = runTest {
        val errBody = """
            {"error":{"code":"MEMBER_NOT_FOUND","message":"member not found"},"requestId":"req-404"}
        """.trimIndent().toResponseBody("application/json".toMediaType())
        val membersApi = FakeMembersV1Api(getMemberErrorResponse = Response.error(404, errBody))
        val repo = V1MemberRepository({ membersApi }, { FakeOutletV1Api() }, ownerSessionManager())

        val res = repo.getUserById("mbr-missing") as RepositoryResult.Error

        assertEquals("HTTP_404", res.code)
        assertEquals("Pengguna tidak ditemukan.", res.message)
    }

    @Test
    fun networkJson_serializesMemberRoleKasirOwnerAndAuthClientTypeMobile() {
        val createKasirJson = NetworkModule.NETWORK_JSON.encodeToString(
            CreateMemberV1RequestDto(
                name = "Siti Kasir",
                email = null,
                username = "siti.kasir",
                password = "password123",
                pin = "246810",
                role = "KASIR",
                outletId = "out-1",
            )
        )
        assertTrue(createKasirJson.contains("\"role\":\"KASIR\""))
        assertFalse(createKasirJson.contains("\"email\""))

        val createOwnerJson = NetworkModule.NETWORK_JSON.encodeToString(
            CreateMemberV1RequestDto(
                name = "Owner Baru",
                email = "owner2@toko.id",
                username = null,
                password = "password123",
                pin = "246810",
                role = "OWNER",
                outletId = null,
            )
        )
        assertTrue(createOwnerJson.contains("\"role\":\"OWNER\""))

        val ownerLoginJson = NetworkModule.NETWORK_JSON.encodeToString(
            OwnerLoginRequestDto(
                email = "owner@toko.id",
                password = "password123",
                deviceId = "android-1",
            )
        )
        val cashierLoginJson = NetworkModule.NETWORK_JSON.encodeToString(
            CashierLoginRequestDto(
                tenantCode = "demo",
                username = "kasir1",
                password = "password123",
                deviceId = "android-1",
            )
        )
        val switchJson = NetworkModule.NETWORK_JSON.encodeToString(
            SwitchTenantRequestDto(
                tenantCode = "demo",
                deviceId = "android-1",
            )
        )
        assertTrue(ownerLoginJson.contains("\"clientType\":\"MOBILE\""))
        assertFalse(ownerLoginJson.contains("\"tenantCode\""))
        assertTrue(cashierLoginJson.contains("\"clientType\":\"MOBILE\""))
        assertTrue(switchJson.contains("\"clientType\":\"MOBILE\""))
    }

    @Test
    fun retrofitWireSerialization_sendsExactOpenApiEnumsForMembersAndSettings() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val retrofit = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(NetworkModule.NETWORK_JSON.asConverterFactory("application/json".toMediaType()))
                .build()
            val membersApi = retrofit.create(MembersV1Api::class.java)
            val settingsApi = retrofit.create(SettingsV1Api::class.java)
            val outletApi = retrofit.create(OutletV1Api::class.java)

            val memberJson = """
                {"data":{"id":"mbr-kasir-1","userId":"usr-kasir-1","name":"Siti Kasir","username":"siti.kasir","role":"KASIR","status":"ACTIVE","userActive":true,"outlet":{"id":"out-1","code":"OUT-1","name":"Pusat"}}}
            """.trimIndent()
            server.enqueue(MockResponse().setResponseCode(201).setBody(memberJson))
            server.enqueue(MockResponse().setResponseCode(200).setBody(memberJson))
            server.enqueue(MockResponse().setResponseCode(200).setBody(memberJson))
            server.enqueue(MockResponse().setResponseCode(200).setBody(memberJson))

            val memberRepo = V1MemberRepository({ membersApi }, { outletApi }, ownerSessionManager())

            assertTrue(
                memberRepo.createUser(
                    CreateUserCommand(
                        name = "Siti Kasir",
                        username = "siti.kasir",
                        password = "password123",
                        pin = "246810",
                        email = null,
                        roleId = "CASHIER",
                        outletId = "out-1",
                    )
                ) is RepositoryResult.Success
            )
            assertTrue(
                memberRepo.updateUser(
                    userId = "mbr-kasir-1",
                    command = UpdateUserCommand(
                        name = "Siti Kasir",
                        username = "siti.kasir",
                        isActive = true,
                        roleId = "r-kasir",
                        email = null,
                        outletId = "out-1",
                    )
                ) is RepositoryResult.Success
            )
            assertTrue(memberRepo.deactivateUser("mbr-kasir-1") is RepositoryResult.Success)

            val createBody = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
            assertEquals("KASIR", createBody["role"]?.jsonPrimitive?.content)

            val activateBody = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
            assertEquals("KASIR", activateBody["role"]?.jsonPrimitive?.content)
            assertEquals("ACTIVE", activateBody["status"]?.jsonPrimitive?.content)

            val getReq = server.takeRequest() // GET /api/v1/members/{id} for deactivateUser lookup
            assertEquals("GET", getReq.method)
            assertEquals("/api/v1/members/mbr-kasir-1", getReq.path)
            val deactivateBody = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
            assertEquals("KASIR", deactivateBody["role"]?.jsonPrimitive?.content)
            assertEquals("DISABLED", deactivateBody["status"]?.jsonPrimitive?.content)

            val settingsJson = """
                {
                  "data": {
                    "tenantId": "ten-1",
                    "cashierDiscountLimitPct": 10.0,
                    "taxEnabled": true,
                    "taxRate": 11.0,
                    "taxMode": "EXCLUDE",
                    "taxLabel": "PPN",
                    "cashRoundingUnit": 500,
                    "cashRoundingRule": "NEAREST",
                    "offlinePinValidDays": 7,
                    "managerApprovalTtlMinutes": null,
                    "outlet": {"id": "out-1", "code": "OUT-1", "name": "Pusat"}
                  }
                }
            """.trimIndent()
            server.enqueue(MockResponse().setResponseCode(200).setBody(settingsJson))
            server.enqueue(MockResponse().setResponseCode(200).setBody(settingsJson))
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":{"id":"out-1","code":"OUT-1","name":"Pusat"}}"""))

            val settingsRepo = V1StoreSettingsRepository({ settingsApi }, { outletApi })
            assertTrue(
                settingsRepo.updateStoreSettings(
                    UpdateStoreSettingsCommand(
                        storeName = "Pusat",
                        address = null,
                        phone = null,
                        receiptHeader = null,
                        receiptFooter = null,
                        printerSize = "58mm",
                        taxEnabled = true,
                        taxRate = BigDecimal("11.00"),
                        taxMode = " include ",
                        taxLabel = " ",
                        cashRoundingUnit = 500,
                        cashRoundingRule = " down ",
                        offlinePinValidDays = 7,
                        managerApprovalTtlMinutes = null,
                    )
                ) is RepositoryResult.Success
            )

            server.takeRequest() // GET /api/v1/settings
            val settingsBody = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
            assertEquals("INCLUDE", settingsBody["taxMode"]?.jsonPrimitive?.content)
            assertEquals("DOWN", settingsBody["cashRoundingRule"]?.jsonPrimitive?.content)
            assertEquals("PPN", settingsBody["taxLabel"]?.jsonPrimitive?.content)
            assertEquals("5", settingsBody["managerApprovalTtlMinutes"]?.jsonPrimitive?.content)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun memberSessions_readsDirectArrayAndRevokesSession() = runTest {
        val raw = """
            {
              "data": [
                {
                  "familyId": "fam-1",
                  "deviceId": "dev-1",
                  "clientType": "android",
                  "terminalCode": "POS-01",
                  "terminalLabel": "Kasir Depan",
                  "createdAt": "2026-12-01T00:00:00Z",
                  "lastUsedAt": "2026-12-10T01:00:00Z",
                  "expiresAt": "2026-12-20T00:00:00Z",
                  "current": false
                }
              ]
            }
        """.trimIndent()
        val decoded = Json { ignoreUnknownKeys = true }.decodeFromString(
            ApiEnvelope.serializer(kotlinx.serialization.builtins.ListSerializer(DeviceSessionDto.serializer())),
            raw,
        )
        val membersApi = FakeMembersV1Api(sessions = decoded.data.orEmpty())
        val repo = V1MemberRepository({ membersApi }, { FakeOutletV1Api() }, ownerSessionManager())

        val sessions = (repo.getMemberSessions("mbr-kasir-1") as RepositoryResult.Success).data
        assertEquals(1, sessions.size)
        assertEquals("fam-1", sessions.single().familyId)
        assertFalse(sessions.single().current)

        val revoke = repo.revokeMemberSession("mbr-kasir-1", "fam-1")
        assertTrue(revoke is RepositoryResult.Success)
        assertEquals("fam-1", membersApi.lastRevokedFamilyId)
    }

    @Test
    fun mapsGoDomainErrorCodesToIndonesianMessages() = runTest {
        val errorBody = """
            {"error":{"code":"USERNAME_TAKEN","message":"username already exists"},"requestId":"req-1"}
        """.trimIndent().toResponseBody("application/json".toMediaType())
        val membersApi = FakeMembersV1Api(createErrorResponse = Response.error(409, errorBody))
        val repo = V1MemberRepository({ membersApi }, { FakeOutletV1Api() }, ownerSessionManager())

        val res = repo.createUser(
            CreateUserCommand(
                name = "Duplikat",
                username = "budi",
                password = "password123",
                pin = "2468",
                email = null,
                roleId = "KASIR",
            )
        ) as RepositoryResult.Error

        assertEquals("USERNAME_TAKEN", res.code)
        assertTrue(res.message.contains("Username", ignoreCase = true))
    }

    @Test
    fun mapsPinTooWeakErrorToExactUserMessageOnCreateAndResetPin() = runTest {
        val weakBody = """
            {"error":{"code":"PIN_TOO_WEAK","message":"weak pin"},"requestId":"req-2"}
        """.trimIndent().toResponseBody("application/json".toMediaType())
        val membersApi = FakeMembersV1Api(createErrorResponse = Response.error(400, weakBody))
        val repo = V1MemberRepository({ membersApi }, { FakeOutletV1Api() }, ownerSessionManager())

        val createRes = repo.createUser(
            CreateUserCommand(
                name = "Kasir Baru",
                username = "kasir2",
                password = "password123",
                pin = "246810",
                email = null,
                roleId = "KASIR",
            )
        ) as RepositoryResult.Error

        assertEquals("PIN_TOO_WEAK", createRes.code)
        assertEquals("PIN terlalu mudah ditebak. Pilih yang lain.", createRes.message)
    }

    private class FakeOutletV1Api : OutletV1Api {
        override suspend fun listOutlets(): Response<ApiEnvelope<List<OutletV1Dto>>> =
            Response.success(
                ApiEnvelope(
                    data = listOf(
                        OutletV1Dto(id = "out-1", code = "OUT-1", name = "Outlet Pusat", isActive = true),
                        OutletV1Dto(id = "out-2", code = "OUT-2", name = "Outlet Tutup", isActive = false),
                    )
                )
            )

        override suspend fun getOutlet(id: String): Response<ApiEnvelope<OutletV1Dto>> = error("unused")

        override suspend fun updateOutlet(
            id: String,
            request: UpdateOutletV1RequestDto,
        ): Response<ApiEnvelope<OutletV1Dto>> = error("unused")

        override suspend fun uploadReceiptLogo(id: String, file: okhttp3.MultipartBody.Part) = error("unused")
        override suspend fun downloadReceiptLogo(id: String, ifNoneMatch: String?) = error("unused")
        override suspend fun deleteReceiptLogo(id: String) = error("unused")
        override suspend fun uploadQris(id: String, file: okhttp3.MultipartBody.Part) = error("unused")
        override suspend fun downloadQris(id: String, ifNoneMatch: String?) = error("unused")
        override suspend fun deleteQris(id: String) = error("unused")
    }

    private class FakeMembersV1Api(
        private val sessions: List<DeviceSessionDto> = emptyList(),
        private val createErrorResponse: Response<ApiEnvelope<MemberV1Dto>>? = null,
        private val getMemberErrorResponse: Response<ApiEnvelope<MemberV1Dto>>? = null,
    ) : MembersV1Api {
        var lastListPage: Int? = null
        var lastListLimit: Int? = null
        var lastListSearch: String? = null
        var listMembersCallCount: Int = 0
        var getMemberCallCount: Int = 0
        var lastCreateRequest: CreateMemberV1RequestDto? = null
        var lastUpdatedId: String? = null
        var lastUpdateRequest: UpdateMemberV1RequestDto? = null
        var updateCallCount: Int = 0
        var lastResetPassword: String? = null
        var lastResetPin: String? = null
        var lastRevokedFamilyId: String? = null

        override suspend fun listMembers(
            page: Int,
            limit: Int,
            search: String?,
            role: String?,
            status: String?,
        ): Response<ApiEnvelope<List<MemberV1Dto>>> {
            listMembersCallCount++
            lastListPage = page
            lastListLimit = limit
            lastListSearch = search
            return Response.success(
                ApiEnvelope(
                    data = listOf(
                        MemberV1Dto(
                            id = "mbr-kasir-1",
                            userId = "usr-kasir-1",
                            name = "Budi Kasir",
                            email = "budi@toko.id",
                            username = "budi",
                            role = "KASIR",
                            status = "ACTIVE",
                            outlet = MemberOutletV1Dto(
                                id = "out-1",
                                code = "OUT-1",
                                name = "Outlet Pusat",
                            ),
                            userActive = true,
                        )
                    ),
                    meta = buildJsonObject {
                        put("page", page)
                        put("limit", limit)
                        put("total", 42L)
                        put("totalPages", 2)
                    },
                )
            )
        }

        override suspend fun listMembersTyped(page: Int, limit: Int): Response<ApiEnvelope<List<MemberV1Dto>>> =
            listMembers(page = page, limit = limit)

        override suspend fun getMember(id: String): Response<ApiEnvelope<MemberV1Dto>> {
            getMemberCallCount++
            getMemberErrorResponse?.let { return it }
            return Response.success(
                ApiEnvelope(
                    data = MemberV1Dto(
                        id = id,
                        userId = "usr-kasir-1",
                        name = "Budi Kasir",
                        email = "budi@toko.id",
                        username = "budi",
                        role = "KASIR",
                        status = "ACTIVE",
                        outlet = MemberOutletV1Dto(
                            id = "out-1",
                            code = "OUT-1",
                            name = "Outlet Pusat",
                        ),
                        userActive = true,
                    )
                )
            )
        }

        override suspend fun createMember(request: CreateMemberV1RequestDto): Response<ApiEnvelope<MemberV1Dto>> {
            lastCreateRequest = request
            createErrorResponse?.let { return it }
            return Response.success(
                ApiEnvelope(
                    data = MemberV1Dto(
                        id = "mbr-new",
                        userId = "usr-new",
                        name = request.name,
                        email = request.email,
                        username = request.username,
                        role = request.role,
                        status = "ACTIVE",
                        userActive = true,
                        outletId = request.outletId,
                    )
                )
            )
        }

        override suspend fun updateMember(
            id: String,
            request: UpdateMemberV1RequestDto,
        ): Response<ApiEnvelope<MemberV1Dto>> {
            updateCallCount++
            lastUpdatedId = id
            lastUpdateRequest = request
            return Response.success(
                ApiEnvelope(
                    data = MemberV1Dto(
                        id = id,
                        userId = "usr-kasir-1",
                        name = request.name,
                        email = request.email,
                        username = request.username,
                        role = request.role,
                        status = request.status,
                        userActive = request.status == "ACTIVE",
                        outletId = request.outletId,
                    )
                )
            )
        }

        override suspend fun resetMemberPassword(
            id: String,
            request: ResetMemberPasswordV1RequestDto,
        ): Response<ApiEnvelope<MemberResetResultV1Dto>> {
            lastResetPassword = request.newPassword
            return Response.success(ApiEnvelope(data = MemberResetResultV1Dto(reset = true)))
        }

        override suspend fun resetMemberPin(
            id: String,
            request: ResetMemberPinV1RequestDto,
        ): Response<ApiEnvelope<MemberResetResultV1Dto>> {
            lastResetPin = request.newPin
            return Response.success(ApiEnvelope(data = MemberResetResultV1Dto(reset = true)))
        }

        override suspend fun listMemberSessions(id: String): Response<ApiEnvelope<List<DeviceSessionDto>>> =
            Response.success(ApiEnvelope(data = sessions))

        override suspend fun revokeMemberSession(
            id: String,
            familyId: String,
        ): Response<ApiEnvelope<MemberRevokeSessionResultV1Dto>> {
            lastRevokedFamilyId = familyId
            return Response.success(ApiEnvelope(data = MemberRevokeSessionResultV1Dto(revoked = true)))
        }
    }

    private class InMemoryMemberTokenStore : TokenStore {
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
}
