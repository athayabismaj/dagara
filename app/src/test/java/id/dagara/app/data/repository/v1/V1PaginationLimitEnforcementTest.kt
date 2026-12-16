package id.dagara.app.data.repository.v1

import id.dagara.app.data.local.dao.CustomerDao
import id.dagara.app.data.local.dao.ProductDao
import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashExpensePage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.CreateUserCommand
import id.dagara.app.data.model.ManagedUser
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.TransactionVoidResult
import id.dagara.app.data.model.UpdateUserCommand
import id.dagara.app.data.model.UserPage
import id.dagara.app.data.model.UserRole
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.AuthMembershipDto
import id.dagara.app.data.remote.dto.AuthTenantDto
import id.dagara.app.data.remote.dto.AuthUserDto
import id.dagara.app.data.remote.dto.ChangePasswordRequestDto
import id.dagara.app.data.remote.dto.ChangePinRequestDto
import id.dagara.app.data.remote.dto.DeviceSessionDto
import id.dagara.app.data.remote.dto.MeDataDto
import id.dagara.app.data.remote.v1.AuditV1Api
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.remote.v1.CashSessionV1Api
import id.dagara.app.data.remote.v1.CatalogV1Api
import id.dagara.app.data.remote.v1.ExportsV1Api
import id.dagara.app.data.remote.v1.ImportV1Api
import id.dagara.app.data.remote.v1.InventoryV1Api
import id.dagara.app.data.remote.v1.MembersV1Api
import id.dagara.app.data.remote.v1.OutletV1Api
import id.dagara.app.data.remote.v1.TerminalV1Api
import id.dagara.app.data.remote.v1.TransactionV1Api
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RemoteAuthRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import id.dagara.app.ui.audit.AdminOperationalAuditViewModel
import id.dagara.app.ui.dashboard.cashier.CashierDashboardViewModel
import id.dagara.app.ui.users.EditUserViewModel
import id.dagara.app.ui.users.UserDetailViewModel
import id.dagara.app.ui.users.UserManagementViewModel
import java.lang.reflect.Proxy
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@OptIn(ExperimentalCoroutinesApi::class)
class V1PaginationLimitEnforcementTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var server: MockWebServer
    private lateinit var retrofit: Retrofit

    private val unusedProductDao = Proxy.newProxyInstance(
        ProductDao::class.java.classLoader,
        arrayOf(ProductDao::class.java),
    ) { _, method, _ ->
        when (method.name) {
            "getByServerId" -> null
            "getCachedProducts" -> emptyList<Any>()
            "countCachedProducts" -> 0L
            else -> null
        }
    } as ProductDao

    private val unusedCustomerDao = Proxy.newProxyInstance(
        CustomerDao::class.java.classLoader,
        arrayOf(CustomerDao::class.java),
    ) { _, method, _ ->
        when (method.name) {
            "getByServerId" -> null
            else -> null
        }
    } as CustomerDao

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        server = MockWebServer()
        server.start()
        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
        retrofit = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    @After
    fun tearDown() {
        server.shutdown()
        Dispatchers.resetMain()
    }

    @Test
    fun memberTerminalAndAuditRequests_alwaysSendLimitAtMost100() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":[],"meta":{"page":1,"limit":100,"total":0,"totalPages":1}}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":[],"meta":{"page":1,"limit":100,"total":0,"totalPages":1}}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":[]}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":[],"meta":{"page":1,"limit":100,"total":0,"totalPages":1}}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":[],"meta":{"page":1,"limit":100,"total":0,"totalPages":1}}"""))

        val memberRepo = V1MemberRepository(
            membersApiProvider = { retrofit.create(MembersV1Api::class.java) },
            outletApiProvider = { retrofit.create(OutletV1Api::class.java) },
            sessionManager = SessionManager(InMemoryTokenStore()),
            ioDispatcher = testDispatcher,
        )
        val terminalRepo = V1TerminalRepository(
            terminalApiProvider = { retrofit.create(TerminalV1Api::class.java) },
            deviceIdProvider = { "android-dev-1" },
            ioDispatcher = testDispatcher,
        )
        val auditRepo = V1AuditLogRepository(
            auditApiProvider = { retrofit.create(AuditV1Api::class.java) },
            ioDispatcher = testDispatcher,
        )

        assertTrue(memberRepo.getUsers() is RepositoryResult.Success)
        assertTrue(memberRepo.getUsers(page = 1, limit = 250) is RepositoryResult.Success)
        assertTrue(terminalRepo.getTerminals() is RepositoryResult.Success)
        assertTrue(auditRepo.getAuditLogs(page = 1, limit = 250) is RepositoryResult.Success)
        assertTrue(auditRepo.getSecurityEvents(page = 1, limit = 250) is RepositoryResult.Success)

        val membersDefaultReq = server.takeRequest()
        assertEquals("/api/v1/members", membersDefaultReq.requestUrl?.encodedPath)
        assertEquals(100, membersDefaultReq.requestUrl?.queryParameter("limit")?.toInt())

        val membersClampedReq = server.takeRequest()
        assertEquals("/api/v1/members", membersClampedReq.requestUrl?.encodedPath)
        assertEquals(100, membersClampedReq.requestUrl?.queryParameter("limit")?.toInt())

        val terminalsReq = server.takeRequest()
        assertEquals("/api/v1/terminals", terminalsReq.requestUrl?.encodedPath)
        val terminalsLimit = terminalsReq.requestUrl?.queryParameter("limit")?.toIntOrNull()
        assertTrue(terminalsLimit == null || terminalsLimit <= 100)

        val auditReq = server.takeRequest()
        assertEquals("/api/v1/audit-logs", auditReq.requestUrl?.encodedPath)
        assertEquals(100, auditReq.requestUrl?.queryParameter("limit")?.toInt())

        val secReq = server.takeRequest()
        assertEquals("/api/v1/security-events", secReq.requestUrl?.encodedPath)
        assertEquals(100, secReq.requestUrl?.queryParameter("limit")?.toInt())
    }

    @Test
    fun transactionsInventoryCustomerAndExportsRepositories_clampLimitTo100() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":[],"meta":{"page":1,"limit":100,"total":0,"totalPages":1}}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":[],"meta":{"page":1,"limit":100,"total":0,"totalPages":1}}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":[],"meta":{"page":1,"limit":100,"total":0,"totalPages":1}}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":{"productId":"p-1","movements":[]},"meta":{"page":1,"limit":100,"total":0,"totalPages":1}}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":[],"meta":{"page":1,"limit":100,"total":0,"totalPages":1}}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":[],"meta":{"page":1,"limit":100,"total":0,"totalPages":1}}"""))

        val cashRepo = V1CashReconciliationRepository(
            apiProvider = { retrofit.create(CashSessionV1Api::class.java) },
            keyLedger = IdempotencyKeyLedger(null),
            deviceIdProvider = { "android-dev-1" },
            currentUserIdProvider = { "usr-1" },
            localTerminalCodeProvider = { "01" },
            transactionApiProvider = { retrofit.create(TransactionV1Api::class.java) },
        )
        val inventoryRepo = V1InventoryRepository(
            inventoryApiProvider = { retrofit.create(InventoryV1Api::class.java) },
            outletApiProvider = { retrofit.create(OutletV1Api::class.java) },
            importApiProvider = { retrofit.create(ImportV1Api::class.java) },
            productDao = unusedProductDao,
        )
        val customerRepo = V1CustomerRepository(
            catalogApiProvider = { retrofit.create(CatalogV1Api::class.java) },
            customerDao = unusedCustomerDao,
            deviceIdProvider = { "android-dev-1" },
        )
        val exportRepo = V1ExportRepository(
            exportsApiProvider = { retrofit.create(ExportsV1Api::class.java) },
        )

        assertTrue(cashRepo.getTransactions(page = 1, limit = 1000, sessionId = null) is RepositoryResult.Success)
        assertTrue(inventoryRepo.getProductStocks(page = 1, limit = 200) is RepositoryResult.Success)
        assertTrue(inventoryRepo.getProductsPage(page = 1, limit = 200) is RepositoryResult.Success)
        assertTrue(inventoryRepo.getStockCard(page = 1, limit = 200, productId = "p-1") is RepositoryResult.Success)
        assertTrue(customerRepo.getCustomers(page = 1, limit = 200) is RepositoryResult.Success)
        assertTrue(exportRepo.listDataExports(page = 1, limit = 200) is RepositoryResult.Success)

        listOf(
            "/api/v1/sales/transactions",
            "/api/v1/inventory/stock",
            "/api/v1/inventory/products",
            "/api/v1/inventory/stock/card",
            "/api/v1/customers",
            "/api/v1/data-exports",
        ).forEach { expectedPath ->
            val req = server.takeRequest()
            assertEquals(expectedPath, req.requestUrl?.encodedPath)
            assertEquals(100, req.requestUrl?.queryParameter("limit")?.toInt())
        }
    }

    @Test
    fun userManagementViewModel_paginatesSequentiallyWithLimit100AndMapsValidationErrorCleanly() = runTest {
        val repo = RecordingPagedUserRepository(
            pages = mapOf(
                1 to UserPage(
                    data = listOf(
                        sampleUser("mbr-owner", role = "OWNER", name = "Owner Toko"),
                        sampleUser("mbr-1", role = "KASIR", name = "Kasir Satu"),
                    ),
                    total = 3L,
                    page = 1,
                    limit = 100,
                    totalPages = 2,
                ),
                2 to UserPage(
                    data = listOf(
                        sampleUser("mbr-2", role = "KASIR", name = "Kasir Dua"),
                    ),
                    total = 3L,
                    page = 2,
                    limit = 100,
                    totalPages = 2,
                ),
            )
        )

        val vm = UserManagementViewModel(repo)
        advanceUntilIdle()

        assertEquals(listOf(1 to 100, 2 to 100), repo.requests)
        assertTrue(repo.requests.all { (_, limit) -> limit <= 100 })
        assertEquals(listOf("mbr-1", "mbr-2"), vm.uiState.value.staffMembers.map { it.id })
        assertEquals(2L, vm.uiState.value.totalStaff)
        assertNull(vm.uiState.value.errorMessage)

        repo.forcedError = RepositoryResult.Error(
            code = "VALIDATION_ERROR",
            message = "limit maksimal 100",
            httpStatus = 400,
        )
        vm.refresh()
        advanceUntilIdle()

        val errorMsg = vm.uiState.value.errorMessage
        assertNotNull(errorMsg)
        assertFalse(errorMsg!!.contains("limit maksimal 100", ignoreCase = true))
        assertTrue(errorMsg.contains("memuat daftar pengguna", ignoreCase = true))
    }

    @Test
    fun userDetailAndEditUserViewModels_fetchMemberDirectlyWithoutPageScan() = runTest {
        val repo = RecordingPagedUserRepository(
            pages = mapOf(
                1 to UserPage(
                    data = listOf(sampleUser("mbr-1", role = "KASIR", name = "Kasir Satu")),
                    total = 2L,
                    page = 1,
                    limit = 100,
                    totalPages = 2,
                ),
                2 to UserPage(
                    data = listOf(sampleUser("mbr-target", role = "KASIR", name = "Kasir Halaman Dua")),
                    total = 2L,
                    page = 2,
                    limit = 100,
                    totalPages = 2,
                ),
            )
        )

        val detailVm = UserDetailViewModel(repo, "mbr-target")
        advanceUntilIdle()
        assertEquals("Kasir Halaman Dua", detailVm.uiState.value.staff?.name)
        assertTrue(repo.requests.isEmpty())
        assertEquals(listOf("mbr-target"), repo.requestedIds)

        repo.requestedIds.clear()
        val editVm = EditUserViewModel(repo)
        editVm.load("mbr-target")
        advanceUntilIdle()
        assertEquals("Kasir Halaman Dua", editVm.uiState.value.fullName)
        assertTrue(repo.requests.isEmpty())
        assertEquals(listOf("mbr-target"), repo.requestedIds)
    }

    @Test
    fun authUpdateProfile_paginatesMembersWithLimit100() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": [
                    {"id":"mbr-1","userId":"usr-1","name":"Kasir 1","username":"kasir1","role":"KASIR","status":"ACTIVE","userActive":true}
                  ],
                  "meta": {"page":1,"limit":100,"total":2,"totalPages":2}
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": [
                    {"id":"mbr-owner-1","userId":"usr-owner-1","name":"Owner","username":"owner","email":"owner@toko.id","role":"OWNER","status":"ACTIVE","userActive":true}
                  ],
                  "meta": {"page":2,"limit":100,"total":2,"totalPages":2}
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {"id":"mbr-owner-1","userId":"usr-owner-1","name":"Owner Baru","username":"owner","email":"owner@toko.id","role":"OWNER","status":"ACTIVE","userActive":true}
                }
                """.trimIndent()
            )
        )

        val store = InMemoryTokenStore().apply {
            saveTokens("acc", "ref")
            saveSessionUser(
                SessionUser(
                    name = "Owner",
                    role = "OWNER",
                    isActive = true,
                    userId = "usr-owner-1",
                    membershipId = "mbr-owner-1",
                    username = "owner",
                    email = "owner@toko.id",
                )
            )
        }
        val membersApi = retrofit.create(MembersV1Api::class.java)
        val repo = RemoteAuthRepository(
            sessionManager = SessionManager(store),
            authApiProvider = { UnusedAuthApi() },
            ioDispatcher = testDispatcher,
            membersV1ApiProvider = { membersApi },
        )

        val res = repo.updateProfile("Owner Baru", "owner", "owner@toko.id")
        assertTrue(res is RepositoryResult.Success)

        val page1Req = server.takeRequest()
        assertEquals("/api/v1/members", page1Req.requestUrl?.encodedPath)
        assertEquals("1", page1Req.requestUrl?.queryParameter("page"))
        assertEquals(100, page1Req.requestUrl?.queryParameter("limit")?.toInt())

        val page2Req = server.takeRequest()
        assertEquals("/api/v1/members", page2Req.requestUrl?.encodedPath)
        assertEquals("2", page2Req.requestUrl?.queryParameter("page"))
        assertEquals(100, page2Req.requestUrl?.queryParameter("limit")?.toInt())
    }

    @Test
    fun auditAndCashierDashboardViewModels_useLimitAtMost100() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":[],"meta":{"page":1,"limit":20,"total":0,"totalPages":1}}"""))
        val userRepo = RecordingPagedUserRepository(
            pages = mapOf(1 to UserPage(emptyList(), 0L, 1, 100, 1))
        )
        val auditVm = AdminOperationalAuditViewModel(
            auditLogRepository = V1AuditLogRepository({ retrofit.create(AuditV1Api::class.java) }, testDispatcher),
            userRepository = userRepo,
        )
        advanceUntilIdle()

        assertTrue(userRepo.requests.all { (_, limit) -> limit <= 100 })
        val auditReq = server.takeRequest()
        assertTrue((auditReq.requestUrl?.queryParameter("limit")?.toInt() ?: 0) <= 100)
        assertNotNull(auditVm.uiState.value)

        val txRepo = RecordingCashierRepo()
        val dashVm = CashierDashboardViewModel(repository = txRepo)
        advanceUntilIdle()

        assertEquals(listOf(1 to 100, 2 to 100), txRepo.requests)
        assertEquals(2, dashVm.uiState.value.todayTransactionsCount)
        assertEquals(BigDecimal("30000"), dashVm.uiState.value.todaySalesRevenue)
    }

    private fun sampleUser(id: String, role: String, name: String) = ManagedUser(
        id = id,
        roleId = role,
        roleName = role,
        name = name,
        username = id,
        email = null,
        isActive = true,
        lastLogin = null,
        createdAt = "2026-12-01T00:00:00Z",
    )

    private class RecordingPagedUserRepository(
        private val pages: Map<Int, UserPage>,
    ) : UserRepository {
        val requests = mutableListOf<Pair<Int, Int>>()
        val requestedIds = mutableListOf<String>()
        var forcedError: RepositoryResult<UserPage>? = null

        override suspend fun getUsers(page: Int, limit: Int, search: String?): RepositoryResult<UserPage> {
            requests += page to limit
            forcedError?.let { return it }
            return RepositoryResult.Success(pages[page] ?: UserPage(emptyList(), 0L, page, limit, 1))
        }

        override suspend fun getUserById(userId: String): RepositoryResult<ManagedUser?> {
            requestedIds += userId
            return RepositoryResult.Success(
                pages.values.asSequence().flatMap { it.data.asSequence() }.firstOrNull { it.id == userId }
            )
        }

        override suspend fun getRoles(): RepositoryResult<List<UserRole>> =
            RepositoryResult.Success(listOf(UserRole("KASIR", "KASIR")))

        override suspend fun createUser(command: CreateUserCommand): RepositoryResult<ManagedUser> = error("unused")
        override suspend fun updateUser(userId: String, command: UpdateUserCommand): RepositoryResult<ManagedUser> = error("unused")
        override suspend fun deactivateUser(userId: String): RepositoryResult<Unit> = error("unused")
    }

    private class RecordingCashierRepo : CashReconciliationRepository {
        val requests = mutableListOf<Pair<Int, Int>>()

        override suspend fun getActiveSession(): RepositoryResult<CashSession?> =
            RepositoryResult.Success(
                CashSession(
                    id = "sess-1",
                    userId = "usr-1",
                    userName = "Kasir",
                    openedAt = "2026-12-13T08:00:00Z",
                    closedAt = null,
                    openingCash = BigDecimal("100000"),
                    closingCash = null,
                    systemCash = BigDecimal("130000"),
                    difference = null,
                    totalExpenses = BigDecimal.ZERO,
                    totalCashIn = BigDecimal.ZERO,
                    notes = null,
                    status = "OPEN",
                )
            )

        override suspend fun getTransactions(
            page: Int,
            limit: Int,
            sessionId: String?,
            search: String?,
            receiptNumber: String?,
            cashierId: String?,
            customerId: String?,
            paymentMethod: String?,
            status: String?,
            startDate: String?,
            endDate: String?,
        ): RepositoryResult<CashTransactionPage> {
            requests += page to limit
            val tx = CashTransaction(
                id = "tx-$page",
                receiptId = "TRX-13122026-01-00$page",
                sessionId = sessionId.orEmpty(),
                customerId = null,
                customerName = null,
                type = "SALE",
                status = "PAID",
                total = BigDecimal("15000"),
                paidAmount = BigDecimal("15000"),
                createdAt = "2026-12-13T09:00:00Z",
            )
            return RepositoryResult.Success(CashTransactionPage(listOf(tx), 2L, page, limit, 2))
        }

        override suspend fun getSessions(page: Int, limit: Int, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashSessionPage> = error("unused")
        override suspend fun getSessionById(id: String): RepositoryResult<CashSession> = error("unused")
        override suspend fun openSession(startingCash: BigDecimal): RepositoryResult<CashSession> = error("unused")
        override suspend fun closeSession(endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = error("unused")
        override suspend fun forceCloseSession(sessionId: String, endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = error("unused")
        override suspend fun getTransactionById(id: String): RepositoryResult<CashTransactionDetail> = error("unused")
        override suspend fun voidTransaction(id: String, reason: String, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionVoidResult> = error("unused")
        override suspend fun refundTransaction(id: String, reason: String, disposition: RefundDisposition, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionRefundResult> = error("unused")
        override suspend fun addExpense(amount: BigDecimal, description: String): RepositoryResult<CashExpense> = error("unused")
        override suspend fun getExpenses(sessionId: String): RepositoryResult<List<CashExpense>> = error("unused")
        override suspend fun getExpenseHistory(page: Int, limit: Int, sessionId: String?, startDate: String?, endDate: String?): RepositoryResult<CashExpensePage> = error("unused")
        override suspend fun payTransactionDebt(transactionId: String, amount: BigDecimal, method: String, idempotencyKey: String?): RepositoryResult<CashTransactionDetail> = error("unused")
    }

    private class UnusedAuthApi : AuthApi {
        override suspend fun ownerLogin(request: id.dagara.app.data.remote.dto.OwnerLoginRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
        override suspend fun cashierLogin(request: id.dagara.app.data.remote.dto.CashierLoginRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
        override suspend fun getOwnerTenants(): Response<ApiEnvelope<JsonElement>> = error("unused")
        override suspend fun switchTenant(request: id.dagara.app.data.remote.dto.SwitchTenantRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
        override suspend fun logout(request: id.dagara.app.data.remote.dto.LogoutRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
        override suspend fun logoutAll(): Response<ApiEnvelope<JsonObject>> = error("unused")
        override suspend fun getMe(): Response<ApiEnvelope<MeDataDto>> = error("unused")
        override suspend fun unlock(request: id.dagara.app.data.remote.dto.UnlockRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.UnlockDataDto>> = error("unused")
        override suspend fun changeMyPassword(request: ChangePasswordRequestDto): Response<ApiEnvelope<JsonElement>> = error("unused")
        override suspend fun changeMyPin(request: ChangePinRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
        override suspend fun resetOwnerPin(request: id.dagara.app.data.remote.dto.ResetOwnerPinRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
        override suspend fun forgotPin(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPinDataDto>> = error("unused")
        override suspend fun verifyPinResetCode(request: id.dagara.app.data.remote.dto.VerifyPinResetCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.VerifyPinResetCodeDataDto>> = error("unused")
        override suspend fun resetPinWithCode(request: id.dagara.app.data.remote.dto.ResetPinWithCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ResetPinWithCodeDataDto>> = error("unused")
        override suspend fun forgotPassword(request: id.dagara.app.data.remote.dto.ForgotPasswordRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPasswordDataDto>> = error("unused")
        override suspend fun resetPasswordWithOtp(request: id.dagara.app.data.remote.dto.ResetPasswordOtpRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
        override suspend fun getSessions(): Response<ApiEnvelope<List<DeviceSessionDto>>> = error("unused")
        override suspend fun revokeSession(familyId: String): Response<ApiEnvelope<JsonObject>> = error("unused")
    }

    private class InMemoryTokenStore : TokenStore {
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
