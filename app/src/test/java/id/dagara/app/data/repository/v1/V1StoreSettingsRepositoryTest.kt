package id.dagara.app.data.repository.v1

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.media.ReceiptMediaKind
import id.dagara.app.data.media.ReceiptMediaLocalCache
import id.dagara.app.data.model.UpdateStoreSettingsCommand
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.TenantOption
import id.dagara.app.data.remote.dto.AuthTenantDto
import id.dagara.app.data.remote.dto.ReceiptBankAccountDto
import id.dagara.app.data.remote.dto.SettingsDataDto
import id.dagara.app.data.remote.dto.SettingsOutletDto
import id.dagara.app.data.remote.dto.TerminalV1Dto
import id.dagara.app.data.remote.dto.UpdateSettingsV1RequestDto
import id.dagara.app.data.remote.v1.OutletV1Api
import id.dagara.app.data.remote.v1.OutletV1Dto
import id.dagara.app.data.remote.v1.SettingsV1Api
import id.dagara.app.data.remote.v1.UpdateOutletV1RequestDto
import id.dagara.app.data.remote.v1.UpdateTenantProfileV1RequestDto
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import java.math.BigDecimal
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
                tenantId = "ten-1",
                tenantCode = "DAGARA",
                tenantName = "PT Dagara Jaya",
                tenantTimezone = "Asia/Makassar",
            )
            private var tenants: List<TenantOption> = listOf(
                TenantOption(id = "ten-1", code = "DAGARA", name = "PT Dagara Jaya", status = "ACTIVE")
            )
            override fun readAccessToken(): String? = "acc"
            override fun readRefreshToken(): String? = "ref"
            override fun saveAccessToken(token: String) = Unit
            override fun saveTokens(accessToken: String, refreshToken: String) = Unit
            override fun readSessionUser(): SessionUser? = user
            override fun saveSessionUser(user: SessionUser) { this.user = user }
            override fun clearAccessToken() { user = null }
            override fun readCachedOwnerTenants(): List<TenantOption> = tenants
            override fun saveCachedOwnerTenants(tenants: List<TenantOption>) { this.tenants = tenants }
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

    @Test
    fun uploadLogoAndQris_cachesLocally_surfacesQrNotDetected_andDeleteClearsCache() = runTest {
        val tempDir = Files.createTempDirectory("repo-media-test").toFile()
        try {
            val cache = ReceiptMediaLocalCache(tempDir)
            val settingsApi = FakeSettingsV1Api()
            val outletApi = FakeOutletV1Api()
            val repo = V1StoreSettingsRepository({ settingsApi }, { outletApi }, localDataSource, sessionManager, cache)
            repo.getStoreSettings()

            val pngBytes = byteArrayOf(
                0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D,
            )
            val logoRes = repo.uploadReceiptLogo(pngBytes, "logo.png") as RepositoryResult.Success
            assertEquals("/api/v1/outlets/out-1/receipt-logo", logoRes.data.url)
            assertEquals("file", outletApi.lastLogoPart?.headers?.get("Content-Disposition")?.let {
                Regex("name=\"([^\"]+)\"").find(it)?.groupValues?.get(1)
            })
            assertArrayEquals(pngBytes, cache.getFile("ten-1", "out-1", ReceiptMediaKind.LOGO)?.readBytes())

            val qrisRes = repo.uploadQris(pngBytes, "qris.png") as RepositoryResult.Success
            assertEquals(listOf("QR_NOT_DETECTED"), qrisRes.data.warnings)
            assertEquals(false, qrisRes.data.qrDetected)
            assertArrayEquals(pngBytes, cache.getFile("ten-1", "out-1", ReceiptMediaKind.QRIS)?.readBytes())

            val toggleRes = repo.setShowLogoOnReceipt(false) as RepositoryResult.Success
            assertEquals(false, toggleRes.data.showLogoOnReceipt)
            assertEquals(false, localDataSource.getReceiptIdentityExtras().showLogoOnReceipt)

            assertTrue(repo.deleteReceiptLogo() is RepositoryResult.Success)
            assertNull(cache.getFile("ten-1", "out-1", ReceiptMediaKind.LOGO))
            assertNull(localDataSource.getReceiptIdentityExtras().receiptLogoUrl)

            assertTrue(repo.deleteQris() is RepositoryResult.Success)
            assertNull(cache.getFile("ten-1", "out-1", ReceiptMediaKind.QRIS))
            assertNull(localDataSource.getReceiptIdentityExtras().qrisUrl)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun uploadLogo_rejectsInvalidFormatBeforeCallingNetwork() = runTest {
        val settingsApi = FakeSettingsV1Api()
        val outletApi = FakeOutletV1Api()
        val repo = V1StoreSettingsRepository({ settingsApi }, { outletApi }, localDataSource, sessionManager)

        val invalidRes = repo.uploadReceiptLogo("RIFF0000WEBP".toByteArray(), "logo.webp")
        assertTrue(invalidRes is RepositoryResult.Error)
        assertNull(outletApi.lastLogoPart)
    }

    @Test
    fun updateTenantProfile_updatesSessionCachedTenantsAndLocalSettingsKeepingTimezoneReadOnly() = runTest {
        val settingsApi = FakeSettingsV1Api()
        val outletApi = FakeOutletV1Api()
        val repo = V1StoreSettingsRepository({ settingsApi }, { outletApi }, localDataSource, sessionManager)

        val updated = (repo.updateTenantProfile("  TB Dagara Mandiri  ") as RepositoryResult.Success).data
        assertEquals("TB Dagara Mandiri", updated.name)
        assertEquals("DAGARA", updated.code)
        assertEquals("Asia/Makassar", updated.timezone)
        assertEquals("TB Dagara Mandiri", settingsApi.lastTenantProfileRequest?.name)

        assertEquals("TB Dagara Mandiri", sessionManager.readSessionUser()?.tenantName)
        assertEquals("DAGARA", sessionManager.readSessionUser()?.tenantCode)
        assertEquals("Asia/Makassar", sessionManager.readSessionUser()?.tenantTimezone)
        assertEquals("TB Dagara Mandiri", sessionManager.readCachedOwnerTenants().first().name)
        assertEquals("TB Dagara Mandiri", localDataSource.getActiveTenantName())

        val blankErr = repo.updateTenantProfile("   ")
        assertTrue(blankErr is RepositoryResult.Error)
    }

    private class FakeSettingsV1Api : SettingsV1Api {
        var lastUpdateRequest: UpdateSettingsV1RequestDto? = null
        var lastTenantProfileRequest: UpdateTenantProfileV1RequestDto? = null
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

        override suspend fun updateTenantProfile(
            request: UpdateTenantProfileV1RequestDto,
        ): Response<ApiEnvelope<AuthTenantDto>> {
            lastTenantProfileRequest = request
            return Response.success(
                ApiEnvelope(
                    data = AuthTenantDto(
                        id = "ten-1",
                        code = "DAGARA",
                        name = request.name,
                        timezone = "Asia/Makassar",
                        status = "ACTIVE",
                    )
                )
            )
        }

        override suspend fun getMyTerminal(deviceId: String?): Response<ApiEnvelope<TerminalV1Dto?>> =
            Response.success(ApiEnvelope(data = null))

        override suspend fun getDocumentSettings(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.DocumentSettingsResponseDto>> =
            Response.success(ApiEnvelope(data = id.dagara.app.data.remote.dto.DocumentSettingsResponseDto()))

        override suspend fun updateDocumentSettings(
            request: kotlinx.serialization.json.JsonObject,
        ): Response<ApiEnvelope<id.dagara.app.data.remote.dto.DocumentSettingsResponseDto>> =
            Response.success(ApiEnvelope(data = id.dagara.app.data.remote.dto.DocumentSettingsResponseDto()))
    }

    private class FakeOutletV1Api : OutletV1Api {
        var lastUpdatedId: String? = null
        var lastUpdateRequest: UpdateOutletV1RequestDto? = null
        var lastLogoPart: MultipartBody.Part? = null
        var lastQrisPart: MultipartBody.Part? = null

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

        override suspend fun uploadReceiptLogo(
            id: String,
            file: MultipartBody.Part,
        ): Response<ApiEnvelope<OutletV1Dto>> {
            lastLogoPart = file
            return Response.success(
                ApiEnvelope(
                    data = OutletV1Dto(
                        id = id,
                        code = "PUSAT",
                        name = "TB Maju Pusat",
                        showLogoOnReceipt = true,
                        receiptLogoUrl = "/api/v1/outlets/$id/receipt-logo",
                    )
                )
            )
        }

        override suspend fun downloadReceiptLogo(id: String, ifNoneMatch: String?): Response<ResponseBody> =
            Response.success(byteArrayOf(1).toResponseBody("image/png".toMediaType()))

        override suspend fun deleteReceiptLogo(id: String): Response<Unit> = Response.success(Unit)

        override suspend fun uploadQris(
            id: String,
            file: MultipartBody.Part,
        ): Response<ApiEnvelope<OutletV1Dto>> {
            lastQrisPart = file
            return Response.success(
                ApiEnvelope(
                    data = OutletV1Dto(
                        id = id,
                        code = "PUSAT",
                        name = "TB Maju Pusat",
                        qrisUrl = "/api/v1/outlets/$id/qris",
                        qrDetected = false,
                        warnings = listOf("QR_NOT_DETECTED"),
                    )
                )
            )
        }

        override suspend fun downloadQris(id: String, ifNoneMatch: String?): Response<ResponseBody> =
            Response.success(byteArrayOf(1).toResponseBody("image/png".toMediaType()))

        override suspend fun deleteQris(id: String): Response<Unit> = Response.success(Unit)
    }
}
