package id.dagara.app.ui.settings

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.AuthTenantDto
import id.dagara.app.data.remote.dto.DocumentSettingsResponseDto
import id.dagara.app.data.remote.dto.SettingsDataDto
import id.dagara.app.data.remote.dto.SettingsOutletDto
import id.dagara.app.data.remote.dto.TerminalV1Dto
import id.dagara.app.data.remote.dto.UpdateSettingsV1RequestDto
import id.dagara.app.data.remote.v1.OutletV1Api
import id.dagara.app.data.remote.v1.OutletV1Dto
import id.dagara.app.data.remote.v1.SettingsV1Api
import id.dagara.app.data.remote.v1.UpdateOutletV1RequestDto
import id.dagara.app.data.remote.v1.UpdateTenantProfileV1RequestDto
import id.dagara.app.data.repository.v1.V1StoreSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

/** Tiap halaman hanya mengubah kolom miliknya, walau halaman lain disimpan dari data yang sudah lama dibuka. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class StoreSettingsPagesTest {
    private val dispatcher = StandardTestDispatcher()
    private val server = FakeSettingsServer()
    private lateinit var database: TbTerminalDatabase
    private lateinit var localSettings: LocalAppSettingsDataSource

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(Runnable::run)
            .setTransactionExecutor(Runnable::run)
            .build()
        localSettings = LocalAppSettingsDataSource(database.appSettingDao())
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun pagesOpenedTogetherAndSavedInTurn_doNotOverwriteEachOther() = runTest(dispatcher) {
        val identity = openPage(StoreSettingsPage.IDENTITY)
        val tax = openPage(StoreSettingsPage.TAX)
        val receipt = openPage(StoreSettingsPage.RECEIPT)
        val discount = openPage(StoreSettingsPage.DISCOUNT)
        val rounding = openPage(StoreSettingsPage.ROUNDING)

        identity.edit { copy(storeName = "TB Baru", address = "Jl. Baru 2") }
        saveAndExpectSuccess(identity)
        tax.edit { copy(taxRate = "12") }
        saveAndExpectSuccess(tax)
        receipt.edit { copy(receiptFooter = "Sampai jumpa") }
        saveAndExpectSuccess(receipt)
        discount.edit { copy(cashierDiscountLimit = "7,5") }
        saveAndExpectSuccess(discount)
        rounding.edit { copy(cashRoundingUnit = 500) }
        saveAndExpectSuccess(rounding)
        // Halaman pertama masih menyimpan nilai lama untuk kolom halaman lain.
        identity.edit { copy(phone = "0811") }
        saveAndExpectSuccess(identity)

        with(server.settings) {
            assertEquals("TB Baru", outlet.name)
            assertEquals("Jl. Baru 2", outlet.address)
            assertEquals("0811", outlet.phone)
            assertEquals("Cabang Utara", outlet.branchLabel)
            assertEquals("Header lama", outlet.receiptHeader)
            assertEquals("Sampai jumpa", outlet.receiptFooter)
            assertTrue(outlet.showLogoOnReceipt)
            assertEquals(12.0, taxRate, 0.0)
            assertEquals(500, cashRoundingUnit)
            assertEquals(7.5, cashierDiscountLimitPct, 0.0)
        }
    }

    /** Tidak bisa diubah dari aplikasi, tetapi nilai yang sudah ada di server tidak boleh ikut hilang. */
    @Test
    fun valuesNotShownInTheAppAreSentBackUnchanged() = runTest(dispatcher) {
        saveAndExpectSuccess(openPage(StoreSettingsPage.TAX).apply { edit { copy(taxEnabled = false) } })
        saveAndExpectSuccess(openPage(StoreSettingsPage.DISCOUNT).apply { edit { copy(cashierDiscountLimit = "5") } })
        saveAndExpectSuccess(openPage(StoreSettingsPage.ROUNDING).apply { edit { copy(cashRoundingUnit = 100) } })

        assertEquals(3, server.settingsPuts)
        assertEquals("01.234", server.settings.npwp)
        assertEquals(30, server.settings.offlinePinValidDays)
        assertEquals(12, server.settings.managerApprovalTtlMinutes)
    }

    @Test
    fun eachPageCallsOnlyTheEndpointItOwns() = runTest(dispatcher) {
        saveAndExpectSuccess(openPage(StoreSettingsPage.IDENTITY).apply { edit { copy(phone = "1") } })
        saveAndExpectSuccess(openPage(StoreSettingsPage.RECEIPT).apply { edit { copy(receiptHeader = "Halo") } })
        assertEquals(0, server.settingsPuts)
        assertEquals(2, server.outletPuts)

        saveAndExpectSuccess(openPage(StoreSettingsPage.TAX).apply { edit { copy(taxLabel = "Pajak") } })
        saveAndExpectSuccess(openPage(StoreSettingsPage.DISCOUNT).apply { edit { copy(cashierDiscountLimit = "7,5") } })
        assertEquals(2, server.settingsPuts)
        assertEquals(2, server.outletPuts)
        assertEquals(7.5, server.settings.cashierDiscountLimitPct, 0.0)
    }

    @Test
    fun blankOptionalFieldsAreCleared() = runTest(dispatcher) {
        saveAndExpectSuccess(openPage(StoreSettingsPage.IDENTITY).apply { edit { copy(address = " ", branchLabel = "") } })

        assertNull(server.settings.outlet.address)
        assertEquals("", server.settings.outlet.branchLabel)
        assertEquals("0812", server.settings.outlet.phone)
    }

    @Test
    fun valuesOutsideServerLimitsAreRejectedBeforeSending() = runTest(dispatcher) {
        val discount = openPage(StoreSettingsPage.DISCOUNT)
        discount.edit { copy(cashierDiscountLimit = "100.5") }
        discount.save()
        advanceUntilIdle()
        assertEquals(setOf(StoreSettingsField.CASHIER_DISCOUNT), discount.uiState.value.fieldErrors.keys)

        val tax = openPage(StoreSettingsPage.TAX)
        tax.edit { copy(taxLabel = "9".repeat(51)) }
        tax.save()
        advanceUntilIdle()
        assertEquals(setOf(StoreSettingsField.TAX_LABEL), tax.uiState.value.fieldErrors.keys)

        // Emoji dihitung satu huruf, sama seperti server.
        val identity = openPage(StoreSettingsPage.IDENTITY)
        identity.edit { copy(storeName = "🧱".repeat(150)) }
        saveAndExpectSuccess(identity)

        assertEquals(0, server.settingsPuts)
    }

    @Test
    fun failedLoadCannotBeSavedOverServerValues() = runTest(dispatcher) {
        server.isDown = true
        val identity = openPage(StoreSettingsPage.IDENTITY)
        assertFalse(identity.uiState.value.isLoaded)
        assertEquals("Internetnya putus. Periksa internet, lalu coba lagi.", identity.uiState.value.loadError)

        server.isDown = false
        identity.edit { copy(storeName = "Kosong") }
        identity.save()
        advanceUntilIdle()

        assertEquals(0, server.outletPuts)
        assertEquals("TB Lama", server.settings.outlet.name)
    }

    private fun TestScope.openPage(page: StoreSettingsPage): StoreSettingsViewModel {
        val repository = V1StoreSettingsRepository(
            settingsApiProvider = { server },
            outletApiProvider = { server.outlets },
            localAppSettingsDataSource = localSettings,
            ioDispatcher = dispatcher,
        )
        return StoreSettingsViewModel(page, repository, localSettings).also { advanceUntilIdle() }
    }

    private fun TestScope.saveAndExpectSuccess(viewModel: StoreSettingsViewModel) {
        viewModel.save()
        advanceUntilIdle()
        val state = viewModel.uiState.value
        assertTrue(state.isSaved)
        assertTrue(state.fieldErrors.isEmpty())
        assertFalse(state.hasChanges)
    }

    /** Meniru server: `PUT /outlets/{id}` mengosongkan alamat, telepon, dan teks struk yang tidak dikirim. */
    private class FakeSettingsServer : SettingsV1Api {
        var isDown = false
        var settingsPuts = 0
        var outletPuts = 0
        var settings = SettingsDataDto(
            tenantId = "ten-1",
            cashierDiscountLimitPct = 15.0,
            taxEnabled = true,
            taxRate = 11.0,
            npwp = "01.234",
            offlinePinValidDays = 30,
            managerApprovalTtlMinutes = 12,
            outlet = SettingsOutletDto(
                id = "out-1",
                code = "01",
                name = "TB Lama",
                address = "Jl. Lama 1",
                phone = "0812",
                branchLabel = "Cabang Utara",
                receiptHeader = "Header lama",
                receiptFooter = "Footer lama",
                showLogoOnReceipt = true,
            ),
        )

        override suspend fun getSettings(): Response<ApiEnvelope<SettingsDataDto>> {
            if (isDown) throw java.io.IOException("connect timed out")
            return Response.success(ApiEnvelope(data = settings))
        }

        override suspend fun updateSettings(request: UpdateSettingsV1RequestDto): Response<ApiEnvelope<SettingsDataDto>> {
            settingsPuts++
            settings = settings.copy(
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
            return Response.success(ApiEnvelope(data = settings))
        }

        override suspend fun getDocumentSettings(): Response<ApiEnvelope<DocumentSettingsResponseDto>> = error("unused")
        override suspend fun updateDocumentSettings(request: JsonObject): Response<ApiEnvelope<DocumentSettingsResponseDto>> =
            error("unused")
        override suspend fun updateTenantProfile(request: UpdateTenantProfileV1RequestDto): Response<ApiEnvelope<AuthTenantDto>> =
            error("unused")
        override suspend fun getMyTerminal(deviceId: String?): Response<ApiEnvelope<TerminalV1Dto?>> = error("unused")

        val outlets = object : OutletV1Api {
            override suspend fun updateOutlet(id: String, request: UpdateOutletV1RequestDto): Response<ApiEnvelope<OutletV1Dto>> {
                outletPuts++
                val outlet = settings.outlet.copy(
                    name = request.name,
                    address = request.address,
                    phone = request.phone,
                    receiptHeader = request.receiptHeader,
                    receiptFooter = request.receiptFooter,
                    showLogoOnReceipt = request.showLogoOnReceipt ?: settings.outlet.showLogoOnReceipt,
                    branchLabel = request.branchLabel ?: settings.outlet.branchLabel,
                )
                settings = settings.copy(outlet = outlet)
                return Response.success(
                    ApiEnvelope(
                        data = OutletV1Dto(
                            id = id,
                            code = outlet.code,
                            name = outlet.name,
                            address = outlet.address,
                            phone = outlet.phone,
                            branchLabel = outlet.branchLabel,
                            receiptHeader = outlet.receiptHeader,
                            receiptFooter = outlet.receiptFooter,
                            showLogoOnReceipt = outlet.showLogoOnReceipt,
                        ),
                    ),
                )
            }

            override suspend fun listOutlets(): Response<ApiEnvelope<List<OutletV1Dto>>> = error("unused")
            override suspend fun getOutlet(id: String): Response<ApiEnvelope<OutletV1Dto>> = error("unused")
            override suspend fun uploadReceiptLogo(id: String, file: MultipartBody.Part): Response<ApiEnvelope<OutletV1Dto>> =
                error("unused")
            override suspend fun downloadReceiptLogo(id: String, ifNoneMatch: String?): Response<ResponseBody> = notFound()
            override suspend fun deleteReceiptLogo(id: String): Response<Unit> = error("unused")
            override suspend fun uploadQris(id: String, file: MultipartBody.Part): Response<ApiEnvelope<OutletV1Dto>> =
                error("unused")
            override suspend fun downloadQris(id: String, ifNoneMatch: String?): Response<ResponseBody> = notFound()
            override suspend fun deleteQris(id: String): Response<Unit> = error("unused")

            private fun notFound(): Response<ResponseBody> =
                Response.error(404, "{}".toResponseBody("application/json".toMediaType()))
        }
    }
}
