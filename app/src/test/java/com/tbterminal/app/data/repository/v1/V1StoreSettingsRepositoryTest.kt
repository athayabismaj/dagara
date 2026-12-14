package com.tbterminal.app.data.repository.v1

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.tbterminal.app.data.local.database.LocalAppSettingsDataSource
import com.tbterminal.app.data.local.database.TbTerminalDatabase
import com.tbterminal.app.data.model.UpdateStoreSettingsCommand
import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.dto.ReceiptBankAccountDto
import com.tbterminal.app.data.remote.dto.SettingsDataDto
import com.tbterminal.app.data.remote.dto.SettingsOutletDto
import com.tbterminal.app.data.remote.dto.TerminalV1Dto
import com.tbterminal.app.data.remote.dto.UpdateSettingsV1RequestDto
import com.tbterminal.app.data.remote.v1.OutletV1Api
import com.tbterminal.app.data.remote.v1.OutletV1Dto
import com.tbterminal.app.data.remote.v1.SettingsV1Api
import com.tbterminal.app.data.remote.v1.UpdateOutletV1RequestDto
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.session.SessionManager
import com.tbterminal.app.data.session.SessionUser
import com.tbterminal.app.data.session.TokenStore
import java.math.BigDecimal
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class V1StoreSettingsRepositoryTest {

    private lateinit var database: TbTerminalDatabase
    private lateinit var localDataSource: LocalAppSettingsDataSource
    private lateinit var sessionManager: SessionManager

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            TbTerminalDatabase::class.java,
        ).allowMainThreadQueries().build()
        localDataSource = LocalAppSettingsDataSource(database.appSettingDao())
        val tokenStore = object : TokenStore {
            private var user: SessionUser? = SessionUser(
                name = "Owner",
                role = "OWNER",
                isActive = true,
                tenantName = "PT Dagara Jaya",
                tenantTimezone = "Asia/Makassar",
            )
            override fun readAccessToken(): String? = "acc"
            override fun readRefreshToken(): String? = "ref"
            override fun saveAccessToken(token: String) = Unit
            override fun saveTokens(accessToken: String, refreshToken: String) = Unit
            override fun readSessionUser(): SessionUser? = user
            override fun saveSessionUser(user: SessionUser) { this.user = user }
            override fun clearAccessToken() { user = null }
        }
        sessionManager = SessionManager(tokenStore)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun getStoreSettings_persistsCachedConfigReceiptExtrasAndPinValidity() = runTest {
        val settingsApi = FakeSettingsV1Api()
        val outletApi = FakeOutletV1Api()
        val repo = V1StoreSettingsRepository({ settingsApi }, { outletApi }, localDataSource, sessionManager)

        val settings = (repo.getStoreSettings() as RepositoryResult.Success).data

        assertEquals("TB Maju Pusat", settings.storeName)
        assertEquals("PT Dagara Jaya", settings.tenantName)
        assertEquals("Asia/Makassar", settings.timezone)
        assertTrue(settings.taxEnabled)
        assertEquals(BigDecimal("11.00"), settings.taxRate)
        assertEquals(BigDecimal("15.00"), settings.cashierDiscountLimitPercent)
        assertEquals(14, settings.offlinePinValidDays)
        assertEquals(20, settings.managerApprovalTtlMinutes)

        val cached = localDataSource.getCachedStoreConfig()
        assertEquals("TB Maju Pusat", cached.storeName)
        assertEquals(BigDecimal("11.00"), cached.taxRate)
        assertEquals(100, cached.cashRoundingUnit)
        assertEquals(14, localDataSource.getOfflinePinValidDays())
        val extras = localDataSource.getReceiptIdentityExtras()
        assertEquals("out-1", extras.outletId)
        assertEquals(BigDecimal("15.00"), extras.cashierDiscountLimitPct)
        assertTrue(extras.bankAccountsJson?.contains("BCA") == true)
    }

    @Test
    fun updateStoreSettings_updatesBothSettingsAndOutletAndRefreshesCache() = runTest {
        val settingsApi = FakeSettingsV1Api()
        val outletApi = FakeOutletV1Api()
        val repo = V1StoreSettingsRepository({ settingsApi }, { outletApi }, localDataSource, sessionManager)

        val updated = (repo.updateStoreSettings(
            UpdateStoreSettingsCommand(
                storeName = "TB Maju Baru",
                address = "Jl. Merdeka 10",
                phone = "08123456789",
                receiptHeader = "Selamat Datang",
                receiptFooter = "Terima Kasih",
                printerSize = "80mm",
                cashierDiscountLimitPercent = BigDecimal("5.00"),
                taxEnabled = false,
                taxRate = BigDecimal("0.00"),
                taxMode = "INCLUDE",
                taxLabel = "PPN",
                storeNpwp = "01.234",
                cashRoundingUnit = 500,
                cashRoundingRule = "DOWN",
                offlinePinValidDays = 10,
                managerApprovalTtlMinutes = 30,
            )
        ) as RepositoryResult.Success).data

        assertEquals(5.0, settingsApi.lastUpdateRequest?.cashierDiscountLimitPct ?: -1.0, 0.001)
        assertEquals(false, settingsApi.lastUpdateRequest?.taxEnabled)
        assertEquals(10, settingsApi.lastUpdateRequest?.offlinePinValidDays)
        assertEquals(30, settingsApi.lastUpdateRequest?.managerApprovalTtlMinutes)
        assertEquals("out-1", outletApi.lastUpdatedId)
        assertEquals("TB Maju Baru", outletApi.lastUpdateRequest?.name)

        assertEquals("TB Maju Baru", updated.storeName)
        assertEquals(500, localDataSource.getCachedStoreConfig().cashRoundingUnit)
        assertEquals(10, localDataSource.getOfflinePinValidDays())
    }

    private class FakeSettingsV1Api : SettingsV1Api {
        var lastUpdateRequest: UpdateSettingsV1RequestDto? = null
        private var current = SettingsDataDto(
            tenantId = "ten-1",
            cashierDiscountLimitPct = 15.0,
            taxEnabled = true,
            taxRate = 11.0,
            taxMode = "EXCLUDE",
            taxLabel = "PPN",
            npwp = "99.888",
            cashRoundingUnit = 100,
            cashRoundingRule = "NEAREST",
            offlinePinValidDays = 14,
            managerApprovalTtlMinutes = 20,
            outlet = SettingsOutletDto(
                id = "out-1",
                code = "PUSAT",
                name = "TB Maju Pusat",
                address = "Jl. Sudirman",
                phone = "021-555",
                receiptHeader = "Header Lama",
                receiptFooter = "Footer Lama",
                showLogoOnReceipt = true,
                bankAccounts = listOf(
                    ReceiptBankAccountDto("b1", "BCA", "123456", "PT Dagara", 0),
                ),
            ),
        )

        override suspend fun getSettings(): Response<ApiEnvelope<SettingsDataDto>> =
            Response.success(ApiEnvelope(data = current))

        override suspend fun updateSettings(request: UpdateSettingsV1RequestDto): Response<ApiEnvelope<SettingsDataDto>> {
            lastUpdateRequest = request
            current = current.copy(
                cashierDiscountLimitPct = request.cashierDiscountLimitPct,
                taxEnabled = request.taxEnabled,
                taxRate = request.taxRate,
                taxMode = request.taxMode,
                taxLabel = request.taxLabel,
                npwp = request.npwp,
                cashRoundingUnit = request.cashRoundingUnit,
                cashRoundingRule = request.cashRoundingRule,
                offlinePinValidDays = request.offlinePinValidDays,
                managerApprovalTtlMinutes = request.managerApprovalTtlMinutes,
            )
            return Response.success(ApiEnvelope(data = current))
        }

        override suspend fun getMyTerminal(deviceId: String?): Response<ApiEnvelope<TerminalV1Dto?>> =
            Response.success(ApiEnvelope(data = null))
    }

    private class FakeOutletV1Api : OutletV1Api {
        var lastUpdatedId: String? = null
        var lastUpdateRequest: UpdateOutletV1RequestDto? = null

        override suspend fun listOutlets(): Response<ApiEnvelope<List<OutletV1Dto>>> =
            Response.success(ApiEnvelope(data = listOf(OutletV1Dto(id = "out-1", code = "PUSAT", name = "TB Maju Pusat"))))

        override suspend fun getOutlet(id: String): Response<ApiEnvelope<OutletV1Dto>> =
            Response.success(ApiEnvelope(data = OutletV1Dto(id = id, code = "PUSAT", name = "TB Maju Pusat")))

        override suspend fun updateOutlet(
            id: String,
            request: UpdateOutletV1RequestDto,
        ): Response<ApiEnvelope<OutletV1Dto>> {
            lastUpdatedId = id
            lastUpdateRequest = request
            return Response.success(
                ApiEnvelope(
                    data = OutletV1Dto(
                        id = id,
                        code = "PUSAT",
                        name = request.name,
                        address = request.address,
                        phone = request.phone,
                        receiptHeader = request.receiptHeader,
                        receiptFooter = request.receiptFooter,
                        showLogoOnReceipt = request.showLogoOnReceipt ?: false,
                    )
                )
            )
        }
    }
}
