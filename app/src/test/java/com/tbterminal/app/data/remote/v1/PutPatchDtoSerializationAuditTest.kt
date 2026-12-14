package com.tbterminal.app.data.remote.v1

import com.tbterminal.app.data.model.ReassignTerminalRequestDto
import com.tbterminal.app.data.model.UpdateStoreSettingsCommand
import com.tbterminal.app.data.remote.NetworkModule
import com.tbterminal.app.data.remote.dto.ChangePasswordRequestDto
import com.tbterminal.app.data.remote.dto.ChangePinRequestDto
import com.tbterminal.app.data.remote.dto.UpdateSettingsV1RequestDto
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.v1.V1MemberRepository
import com.tbterminal.app.data.repository.v1.V1StoreSettingsRepository
import com.tbterminal.app.data.session.SessionManager
import com.tbterminal.app.data.session.SessionUser
import com.tbterminal.app.data.session.TokenStore
import com.tbterminal.app.ui.users.EditUserViewModel
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@OptIn(ExperimentalCoroutinesApi::class)
class PutPatchDtoSerializationAuditTest {
    private val dispatcher = StandardTestDispatcher()
    private val networkJson = NetworkModule.NETWORK_JSON

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun allPutAndPatchDtosOmitNullOptionalFieldsAndAvoidOverwritingDefaultsUnderEncodeDefaultsTrue() {
        // 1. UpdateTerminalV1RequestDto: label-only & isActive-only
        val labelOnlyJson = networkJson.parseToJsonElement(
            networkJson.encodeToString(UpdateTerminalV1RequestDto(label = "Kasir Depan", isActive = null))
        ).jsonObject
        assertEquals(setOf("label"), labelOnlyJson.keys)
        assertEquals("Kasir Depan", labelOnlyJson["label"]?.jsonPrimitive?.content)

        val statusOnlyJson = networkJson.parseToJsonElement(
            networkJson.encodeToString(UpdateTerminalV1RequestDto(label = null, isActive = false))
        ).jsonObject
        assertEquals(setOf("isActive"), statusOnlyJson.keys)

        // 2. ReassignTerminalRequestDto: omits label when null
        val reassignJson = networkJson.parseToJsonElement(
            networkJson.encodeToString(ReassignTerminalRequestDto(deviceId = "dev-9", label = null))
        ).jsonObject
        assertEquals(setOf("deviceId"), reassignJson.keys)

        // 3. SupplierV1Request: omits paymentTermDays / phone / address when null (no hardcoded 30 default)
        val supplierNameOnlyJson = networkJson.parseToJsonElement(
            networkJson.encodeToString(SupplierV1Request(name = "PT Semen Baru"))
        ).jsonObject
        assertEquals(setOf("name"), supplierNameOnlyJson.keys)

        // 4. UpdateOutletV1RequestDto: omits nullable fields when null (no showLogoOnReceipt/isActive default)
        val outletNameOnlyJson = networkJson.parseToJsonElement(
            networkJson.encodeToString(UpdateOutletV1RequestDto(name = "Cabang Timur"))
        ).jsonObject
        assertEquals(setOf("name"), outletNameOnlyJson.keys)

        // 5. UpdateCategoryV1Request & UpdateUnitV1Request: omit isActive when null
        val categoryJson = networkJson.parseToJsonElement(
            networkJson.encodeToString(UpdateCategoryV1Request(name = "Pipa PVC"))
        ).jsonObject
        assertEquals(setOf("name"), categoryJson.keys)

        val unitJson = networkJson.parseToJsonElement(
            networkJson.encodeToString(UpdateUnitV1Request(name = "Batang", symbol = "btg"))
        ).jsonObject
        assertEquals(setOf("name", "symbol"), unitJson.keys)

        // 6. UpdateMemberV1RequestDto: omits email/username/outletId when null, preserves required role/status
        val memberJson = networkJson.parseToJsonElement(
            networkJson.encodeToString(
                UpdateMemberV1RequestDto(
                    name = "Budi Baru",
                    role = "KASIR",
                    status = "ACTIVE",
                    username = null,
                    email = null,
                    outletId = null,
                )
            )
        ).jsonObject
        assertEquals(setOf("name", "role", "status"), memberJson.keys)

        // 7. UpdateCustomerV1RequestDto, ProductV1Request, ReplacePriceTiersV1Request,
        //    UpdateSettingsV1RequestDto, UpdateQuotationStatusV1RequestDto, ChangePasswordRequestDto, ChangePinRequestDto
        val customerJson = networkJson.parseToJsonElement(
            networkJson.encodeToString(
                UpdateCustomerV1RequestDto(
                    name = "Pak Hendra",
                    phone = null,
                    address = null,
                    isContractor = false,
                    creditLimit = 0L,
                    paymentTermDays = 0,
                )
            )
        ).jsonObject
        assertEquals(setOf("name", "isContractor", "creditLimit", "paymentTermDays"), customerJson.keys)

        val productJson = networkJson.parseToJsonElement(
            networkJson.encodeToString(
                ProductV1Request(
                    categoryId = "cat-1",
                    baseUnitId = "unit-1",
                    name = "Semen 50kg",
                    priceRetail = 65000L,
                )
            )
        ).jsonObject
        assertEquals(setOf("categoryId", "baseUnitId", "name", "priceRetail"), productJson.keys)

        val tiersJson = networkJson.parseToJsonElement(
            networkJson.encodeToString(
                ReplacePriceTiersV1Request(listOf(PriceTierInputItemDto(minQty = "10", unitPrice = 62000L)))
            )
        ).jsonObject
        assertEquals(setOf("tiers"), tiersJson.keys)

        val settingsJson = networkJson.parseToJsonElement(
            networkJson.encodeToString(
                UpdateSettingsV1RequestDto(
                    cashierDiscountLimitPct = 10.0,
                    taxEnabled = true,
                    taxRate = 11.0,
                    taxMode = "EXCLUDE",
                    taxLabel = "PPN",
                    npwp = null,
                    cashRoundingUnit = 100,
                    cashRoundingRule = "NEAREST",
                    offlinePinValidDays = 7,
                    managerApprovalTtlMinutes = null,
                )
            )
        ).jsonObject
        assertFalse(settingsJson.containsKey("npwp"))
        assertFalse(settingsJson.containsKey("managerApprovalTtlMinutes"))

        val quotationJson = networkJson.parseToJsonElement(
            networkJson.encodeToString(UpdateQuotationStatusV1RequestDto(status = "SENT"))
        ).jsonObject
        assertEquals(setOf("status"), quotationJson.keys)

        val pwJson = networkJson.parseToJsonElement(
            networkJson.encodeToString(ChangePasswordRequestDto(oldPassword = "Old#1", newPassword = "New#1"))
        ).jsonObject
        assertEquals(setOf("oldPassword", "newPassword"), pwJson.keys)

        val pinJson = networkJson.parseToJsonElement(
            networkJson.encodeToString(ChangePinRequestDto(oldPin = "123456", newPin = "654321"))
        ).jsonObject
        assertEquals(setOf("oldPin", "newPin"), pinJson.keys)

        val bankJson = networkJson.parseToJsonElement(
            networkJson.encodeToString(
                BankAccountUpsertV1RequestDto(
                    bankName = "BCA",
                    accountNumber = "1234567890",
                    accountHolder = "TB Maju",
                )
            )
        ).jsonObject
        assertEquals(setOf("bankName", "accountNumber", "accountHolder"), bankJson.keys)

        val tenantProfileJson = networkJson.parseToJsonElement(
            networkJson.encodeToString(UpdateTenantProfileV1RequestDto(name = "PT Dagara Baru"))
        ).jsonObject
        assertEquals(setOf("name"), tenantProfileJson.keys)
    }

    @Test
    fun editingOnlyMemberNameInEditUserViewModelPreservesRoleStatusUsernameAndOutletId() = runTest(dispatcher) {
        val server = MockWebServer()
        server.start()
        try {
            val retrofit = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(networkJson.asConverterFactory("application/json".toMediaType()))
                .build()
            val membersApi = retrofit.create(MembersV1Api::class.java)
            val outletApi = retrofit.create(OutletV1Api::class.java)
            val sessionManager = SessionManager(
                InMemoryAuditTokenStore(
                    SessionUser(
                        name = "Owner Demo",
                        role = "OWNER",
                        isActive = true,
                        userId = "owner-user-1",
                        membershipId = "owner-mem-1",
                    )
                )
            )
            val memberRepo = V1MemberRepository(
                membersApiProvider = { membersApi },
                outletApiProvider = { outletApi },
                sessionManager = sessionManager,
                ioDispatcher = dispatcher,
            )

            // 1. GET /api/v1/outlets
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "data": [
                        {"id": "out-1", "code": "01", "name": "Outlet Utama", "isActive": true},
                        {"id": "out-2", "code": "02", "name": "Outlet Cabang", "isActive": true}
                      ]
                    }
                    """.trimIndent()
                )
            )
            // 2. GET /api/v1/members?page=1&limit=100
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "data": [
                        {
                          "id": "mem-kasir-2",
                          "userId": "user-kasir-2",
                          "name": "Budi Lama",
                          "username": "kasir1",
                          "email": null,
                          "role": "KASIR",
                          "status": "ACTIVE",
                          "outlet": {"id": "out-2", "code": "02", "name": "Outlet Cabang"},
                          "userActive": true
                        }
                      ],
                      "meta": {"page": 1, "limit": 100, "total": 1, "totalPages": 1}
                    }
                    """.trimIndent()
                )
            )
            // 3. PUT /api/v1/members/mem-kasir-2
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "data": {
                        "id": "mem-kasir-2",
                        "userId": "user-kasir-2",
                        "name": "Budi Baru",
                        "username": "kasir1",
                        "email": null,
                        "role": "KASIR",
                        "status": "ACTIVE",
                        "outlet": {"id": "out-2", "code": "02", "name": "Outlet Cabang"},
                        "userActive": true
                      }
                    }
                    """.trimIndent()
                )
            )

            val viewModel = EditUserViewModel(userRepository = memberRepo)
            viewModel.load("mem-kasir-2")
            awaitCondition(testScheduler) {
                !viewModel.uiState.value.isLoadingUser &&
                    !viewModel.uiState.value.isLoadingRoles &&
                    !viewModel.uiState.value.isLoadingOutlets
            }

            // Edit hanya nama saja
            viewModel.updateFullName("Budi Baru")
            viewModel.submit()
            awaitCondition(testScheduler) { !viewModel.uiState.value.isSubmitting }

            val putReq = takeRequests(server).last { it.method == "PUT" }
            assertEquals("/api/v1/members/mem-kasir-2", putReq.path)
            val payload = networkJson.parseToJsonElement(putReq.body.readUtf8()).jsonObject
            assertEquals("Budi Baru", payload["name"]?.jsonPrimitive?.content)
            assertEquals("KASIR", payload["role"]?.jsonPrimitive?.content)
            assertEquals("ACTIVE", payload["status"]?.jsonPrimitive?.content)
            assertEquals("kasir1", payload["username"]?.jsonPrimitive?.content)
            assertEquals("out-2", payload["outletId"]?.jsonPrimitive?.content)
            assertFalse("email null tidak boleh ikut terkirim", payload.containsKey("email"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun partialStoreSettingsUpdatePreservesUnchangedFieldsFromServer() = runTest(dispatcher) {
        val server = MockWebServer()
        server.start()
        try {
            val retrofit = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(networkJson.asConverterFactory("application/json".toMediaType()))
                .build()
            val settingsApi = retrofit.create(SettingsV1Api::class.java)
            val outletApi = retrofit.create(OutletV1Api::class.java)
            val repo = V1StoreSettingsRepository({ settingsApi }, { outletApi })

            val baseSettingsBody = """
                {
                  "data": {
                    "tenantId": "ten-1",
                    "cashierDiscountLimitPct": 15.0,
                    "taxEnabled": true,
                    "taxRate": 11.0,
                    "taxMode": "INCLUDE",
                    "taxLabel": "PPN",
                    "npwp": "01.234.567.8-999.000",
                    "cashRoundingUnit": 100,
                    "cashRoundingRule": "NEAREST",
                    "offlinePinValidDays": 7,
                    "managerApprovalTtlMinutes": 20,
                    "outlet": {
                      "id": "out-1",
                      "code": "01",
                      "name": "Toko Lama",
                      "address": "Jl. Merdeka 1",
                      "phone": "021-555000",
                      "receiptHeader": "Header Lama",
                      "receiptFooter": "Footer Lama",
                      "showLogoOnReceipt": true,
                      "bankAccounts": []
                    }
                  }
                }
            """.trimIndent()
            // 1. GET /api/v1/settings inside updateStoreSettings
            server.enqueue(MockResponse().setResponseCode(200).setBody(baseSettingsBody))
            // 2. PUT /api/v1/settings
            server.enqueue(MockResponse().setResponseCode(200).setBody(baseSettingsBody))
            // 3. PUT /api/v1/outlets/out-1
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "data": {
                        "id": "out-1",
                        "code": "01",
                        "name": "Toko Nama Baru",
                        "address": "Jl. Merdeka 1",
                        "phone": "021-555000",
                        "receiptHeader": "Header Lama",
                        "receiptFooter": "Footer Lama",
                        "showLogoOnReceipt": true,
                        "isActive": true
                      }
                    }
                    """.trimIndent()
                )
            )

            // Edit hanya nama outlet; seluruh pengaturan pajak/pembulatan/diskon/PIN/logo dibiarkan null (tidak diubah)
            val result = repo.updateStoreSettings(
                UpdateStoreSettingsCommand(
                    storeName = "Toko Nama Baru",
                    address = "Jl. Merdeka 1",
                    phone = "021-555000",
                    receiptHeader = "Header Lama",
                    receiptFooter = "Footer Lama",
                    printerSize = "58mm",
                )
            )
            assertTrue(result is RepositoryResult.Success)

            val recorded = takeRequests(server)
            val putSettingsReq = recorded.first { it.method == "PUT" && it.path == "/api/v1/settings" }
            val settingsPayload = networkJson.parseToJsonElement(putSettingsReq.body.readUtf8()).jsonObject
            assertEquals("15.0", settingsPayload["cashierDiscountLimitPct"]?.jsonPrimitive?.content)
            assertEquals("true", settingsPayload["taxEnabled"]?.jsonPrimitive?.content)
            assertEquals("11.0", settingsPayload["taxRate"]?.jsonPrimitive?.content)
            assertEquals("INCLUDE", settingsPayload["taxMode"]?.jsonPrimitive?.content)
            assertEquals("PPN", settingsPayload["taxLabel"]?.jsonPrimitive?.content)
            assertEquals("01.234.567.8-999.000", settingsPayload["npwp"]?.jsonPrimitive?.content)
            assertEquals("100", settingsPayload["cashRoundingUnit"]?.jsonPrimitive?.content)
            assertEquals("NEAREST", settingsPayload["cashRoundingRule"]?.jsonPrimitive?.content)
            assertEquals("7", settingsPayload["offlinePinValidDays"]?.jsonPrimitive?.content)
            assertEquals("20", settingsPayload["managerApprovalTtlMinutes"]?.jsonPrimitive?.content)

            val putOutletReq = recorded.first { it.method == "PUT" && it.path == "/api/v1/outlets/out-1" }
            val outletPayload = networkJson.parseToJsonElement(putOutletReq.body.readUtf8()).jsonObject
            assertEquals("Toko Nama Baru", outletPayload["name"]?.jsonPrimitive?.content)
            assertEquals("true", outletPayload["showLogoOnReceipt"]?.jsonPrimitive?.content)
            assertNull(outletPayload["isActive"])
        } finally {
            server.shutdown()
        }
    }

    private fun awaitCondition(
        scheduler: TestCoroutineScheduler,
        predicate: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + 3_000L
        while (System.currentTimeMillis() < deadline) {
            scheduler.advanceUntilIdle()
            if (predicate()) return
            Thread.sleep(10L)
        }
        scheduler.advanceUntilIdle()
        assertTrue("Condition timed out", predicate())
    }

    private fun takeRequests(server: MockWebServer): List<RecordedRequest> {
        val out = mutableListOf<RecordedRequest>()
        repeat(server.requestCount) {
            out.add(server.takeRequest())
        }
        return out
    }

    private class InMemoryAuditTokenStore(
        private var sessionUser: SessionUser?,
    ) : TokenStore {
        override fun readAccessToken(): String? = "acc-token"
        override fun readRefreshToken(): String? = "ref-token"
        override fun saveAccessToken(token: String) = Unit
        override fun saveTokens(accessToken: String, refreshToken: String) = Unit
        override fun readSessionUser(): SessionUser? = sessionUser
        override fun saveSessionUser(user: SessionUser) { sessionUser = user }
        override fun clearAccessToken() { sessionUser = null }
    }
}
