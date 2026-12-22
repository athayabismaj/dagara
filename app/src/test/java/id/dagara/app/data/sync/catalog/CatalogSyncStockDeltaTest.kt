package id.dagara.app.data.sync.catalog

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.SettingsDataDto
import id.dagara.app.data.remote.dto.SettingsOutletDto
import id.dagara.app.data.remote.dto.UpdateSettingsV1RequestDto
import id.dagara.app.data.remote.v1.CatalogV1Api
import id.dagara.app.data.remote.v1.CategoryDataDto
import id.dagara.app.data.remote.v1.CreateCustomerRequestDto
import id.dagara.app.data.remote.v1.CustomerDataDto
import id.dagara.app.data.remote.v1.ProductDataDto
import id.dagara.app.data.remote.v1.SettingsV1Api
import id.dagara.app.data.remote.v1.StockLevelCashierDto
import id.dagara.app.data.remote.v1.UnitDataDto
import id.dagara.app.data.remote.v1.UpdateCustomerV1RequestDto
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CatalogSyncStockDeltaTest {
    private lateinit var database: TbTerminalDatabase
    private lateinit var settings: LocalAppSettingsDataSource

    private class FakeCatalogApi : CatalogV1Api {
        val stockUpdatedSinceCalls = mutableListOf<String?>()
        var productsHandler: suspend (String?) -> ApiEnvelope<List<ProductDataDto>> = {
            ApiEnvelope(emptyList(), meta = pageMeta("2026-12-13T10:00:00Z"))
        }
        var stockHandler: suspend (String?) -> ApiEnvelope<List<StockLevelCashierDto>> = {
            ApiEnvelope(emptyList(), meta = pageMeta("2026-12-13T10:00:00Z"))
        }

        override suspend fun listProducts(page: Int, limit: Int, updatedSince: String?, isActive: Boolean?) =
            Response.success(productsHandler(updatedSince))

        override suspend fun listCategories(page: Int, limit: Int, updatedSince: String?, isActive: Boolean?) =
            Response.success(ApiEnvelope(emptyList<CategoryDataDto>(), meta = pageMeta("2026-12-13T10:00:00Z")))

        override suspend fun listUnits(page: Int, limit: Int, updatedSince: String?, isActive: Boolean?) =
            Response.success(ApiEnvelope(emptyList<UnitDataDto>(), meta = pageMeta("2026-12-13T10:00:00Z")))

        override suspend fun listCustomers(page: Int, limit: Int, updatedSince: String?, isActive: Boolean?, search: String?) =
            Response.success(ApiEnvelope(emptyList<CustomerDataDto>(), meta = pageMeta("2026-12-13T10:00:00Z")))

        override suspend fun getCustomer(id: String) = error("unused")
        override suspend fun createCustomer(request: CreateCustomerRequestDto, deviceId: String?) = error("unused")
        override suspend fun updateCustomer(id: String, request: UpdateCustomerV1RequestDto) = error("unused")
        override suspend fun deleteCustomer(id: String) = error("unused")
        override suspend fun activateCustomer(id: String) = error("unused")

        override suspend fun listStock(
            page: Int,
            limit: Int,
            search: String?,
            isActive: Boolean?,
            updatedSince: String?,
        ): Response<ApiEnvelope<List<StockLevelCashierDto>>> {
            stockUpdatedSinceCalls += updatedSince
            return Response.success(stockHandler(updatedSince))
        }
    }

    private class FakeSettingsApi : SettingsV1Api {
        override suspend fun getSettings(): Response<ApiEnvelope<SettingsDataDto>> = Response.success(
            ApiEnvelope(
                SettingsDataDto(
                    tenantId = "t-1",
                    outlet = SettingsOutletDto(id = "o-1", code = "OUT-1", name = "Toko Test"),
                )
            )
        )

        override suspend fun updateSettings(request: UpdateSettingsV1RequestDto): Response<ApiEnvelope<SettingsDataDto>> =
            error("unused")

        override suspend fun getDocumentSettings(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.DocumentSettingsResponseDto>> =
            Response.success(ApiEnvelope(id.dagara.app.data.remote.dto.DocumentSettingsResponseDto()))

        override suspend fun updateDocumentSettings(
            request: kotlinx.serialization.json.JsonObject,
        ): Response<ApiEnvelope<id.dagara.app.data.remote.dto.DocumentSettingsResponseDto>> = error("unused")

        override suspend fun updateTenantProfile(request: id.dagara.app.data.remote.v1.UpdateTenantProfileV1RequestDto) =
            error("unused")

        override suspend fun getMyTerminal(deviceId: String?) = error("unused")
    }

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settings = LocalAppSettingsDataSource(database.appSettingDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun syncAll_runsStockDeltaWithFiveMinuteOverlap_preservesZeroPriceBuy_andHandlesSoftDelete() = runBlocking {
        val api = FakeCatalogApi()
        api.productsHandler = {
            ApiEnvelope(
                data = listOf(
                    ProductDataDto(
                        id = "prod-1",
                        categoryId = "cat-1",
                        categoryName = "Semen",
                        baseUnitId = "unit-1",
                        baseUnitName = "Sak",
                        baseUnitSymbol = "zak",
                        sku = "PRD-00001",
                        name = "Semen Gresik 50kg",
                        priceRetail = 65_000L,
                        priceContractor = 62_000L,
                        minStock = BigDecimal("10.00"),
                        isActive = true,
                        updatedAt = "2026-12-13T09:50:00Z",
                    )
                ),
                meta = pageMeta("2026-12-13T10:00:00Z"),
            )
        }
        api.stockHandler = {
            ApiEnvelope(
                data = listOf(
                    StockLevelCashierDto(
                        outletId = "o-1",
                        productId = "prod-1",
                        sku = "PRD-00001",
                        productName = "Semen Gresik 50kg",
                        categoryId = "cat-1",
                        categoryName = "Semen",
                        baseUnitId = "unit-1",
                        baseUnitName = "Sak",
                        baseUnitSymbol = "zak",
                        minStock = BigDecimal("10.00"),
                        priceRetail = 65_000L,
                        priceContractor = 62_000L,
                        isActive = true,
                        quantity = BigDecimal("42.50"),
                        version = 3L,
                        updatedAt = "2026-12-13T09:55:00Z",
                    )
                ),
                meta = pageMeta("2026-12-13T10:00:00Z"),
            )
        }

        val repo = CatalogSyncRepository(
            database = database,
            catalogApiProvider = { api },
            settingsApiProvider = { FakeSettingsApi() },
            localAppSettingsDataSource = settings,
        )

        val firstReport = repo.syncAll()
        assertTrue(firstReport.isSuccess)
        assertNull(api.stockUpdatedSinceCalls.single())
        assertEquals("2026-12-13T10:00:00Z", settings.getDeltaCursor(CatalogSyncRepository.RESOURCE_STOCK))

        val initialProduct = database.productDao().getByServerId("prod-1")!!
        assertEquals(ScaledDecimal2.ofExact(BigDecimal("42.50")), initialProduct.stock)
        assertEquals(ScaledDecimal2.ZERO, initialProduct.priceBuy)
        assertEquals("2026-12-13T09:55:00Z", initialProduct.stockUpdatedAt)

        // Sinkron ke-2: wajib mengirim updatedSince = serverTime - 5 menit; replay overlap diabaikan, update baru diterapkan
        api.stockHandler = {
            ApiEnvelope(
                data = listOf(
                    StockLevelCashierDto(
                        outletId = "o-1",
                        productId = "prod-1",
                        quantity = BigDecimal("30.00"),
                        isActive = false,
                        updatedAt = "2026-12-13T10:02:00Z",
                    )
                ),
                meta = pageMeta("2026-12-13T10:05:00Z"),
            )
        }
        val deltaOutcome = repo.syncStockOnly() as DeltaSyncOutcome.Synced
        assertFalse(deltaOutcome.fullSync)
        assertEquals(1, deltaOutcome.applied)
        assertEquals("2026-12-13T09:55:00Z", api.stockUpdatedSinceCalls.last())
        assertEquals("2026-12-13T10:05:00Z", settings.getDeltaCursor(CatalogSyncRepository.RESOURCE_STOCK))

        val updatedProduct = database.productDao().getByServerId("prod-1")!!
        assertEquals(ScaledDecimal2.ofExact(BigDecimal("30.00")), updatedProduct.stock)
        assertFalse(updatedProduct.isActive)
        assertEquals("2026-12-13T10:02:00Z", updatedProduct.stockUpdatedAt)

        // Replay overlap lama (updatedAt lebih lama dari stockUpdatedAt) tidak menurunkan stok
        api.stockHandler = {
            ApiEnvelope(
                data = listOf(
                    StockLevelCashierDto(
                        outletId = "o-1",
                        productId = "prod-1",
                        quantity = BigDecimal("99.00"),
                        isActive = true,
                        updatedAt = "2026-12-13T09:55:00Z",
                    )
                ),
                meta = pageMeta("2026-12-13T10:06:00Z"),
            )
        }
        val staleOutcome = repo.syncStockOnly() as DeltaSyncOutcome.Synced
        assertEquals(0, staleOutcome.applied)
        val preserved = database.productDao().getByServerId("prod-1")!!
        assertEquals(ScaledDecimal2.ofExact(BigDecimal("30.00")), preserved.stock)
        assertFalse(preserved.isActive)
    }

    companion object {
        private fun pageMeta(serverTime: String): JsonObject = buildJsonObject {
            put("page", 1)
            put("limit", 100)
            put("total", 1L)
            put("totalPages", 1)
            put("serverTime", serverTime)
        }
    }
}
