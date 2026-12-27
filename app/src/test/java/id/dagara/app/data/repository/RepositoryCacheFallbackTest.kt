package id.dagara.app.data.repository

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.customer.LocalCustomerService
import id.dagara.app.data.local.database.CustomerLocalDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.CatalogV1Api
import id.dagara.app.data.remote.v1.CustomerDataDto
import id.dagara.app.data.remote.v1.InventoryV1Api
import id.dagara.app.data.remote.v1.StockLevelV1Dto
import id.dagara.app.data.repository.v1.OfflineCapableCustomerRepository
import id.dagara.app.data.repository.v1.V1CustomerRepository
import id.dagara.app.data.repository.v1.V1InventoryRepository
import java.io.IOException
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.net.ConnectException
import java.net.SocketTimeoutException
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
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
@Config(sdk = [34], application = Application::class)
class RepositoryCacheFallbackTest {
    private lateinit var database: TbTerminalDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun inventoryStocks_fallbackOnTransportAndGateway502_503_504_butNotOn500OrAuthErrors() = runBlocking {
        database.productDao().upsert(
            LocalProductEntity(
                serverId = "prod-1",
                clientGeneratedId = "PROD-1",
                name = "Semen Tiga Roda",
                sku = "SMN-01",
                unitServerId = "unit-1",
                unitName = "Sak",
                priceSell = ScaledDecimal2.ofExact(BigDecimal("70000")),
                priceBuy = ScaledDecimal2.ofExact(BigDecimal("60000")),
                priceRetail = ScaledDecimal2.ofExact(BigDecimal("70000")),
                priceContractor = ScaledDecimal2.ofExact(BigDecimal("68000")),
                stock = ScaledDecimal2.ofExact(BigDecimal("25")),
                minimumStock = ScaledDecimal2.ofExact(BigDecimal("5")),
                syncStatus = SyncStatus.SYNCED,
            )
        )
        var stockResponder: () -> Response<ApiEnvelope<List<StockLevelV1Dto>>> = {
            error("responder not set")
        }
        val api = Proxy.newProxyInstance(
            InventoryV1Api::class.java.classLoader,
            arrayOf(InventoryV1Api::class.java),
        ) { _, method, _ ->
            if (method.name == "listStock") {
                stockResponder()
            } else {
                throw UnsupportedOperationException("Unexpected call: ${method.name}")
            }
        } as InventoryV1Api

        val repository = V1InventoryRepository(
            inventoryApiProvider = { api },
            productDao = database.productDao(),
            categoryDao = database.categoryDao(),
            unitDao = database.unitDao(),
        )

        val transportErrors: List<() -> Response<ApiEnvelope<List<StockLevelV1Dto>>>> = listOf(
            { throw ConnectException("Connection refused") },
            { throw IOException("Stream reset") },
            { throw SocketTimeoutException("Read timed out") },
            { Response.error(502, """{"error":{"code":"BAD_GATEWAY","message":"bad gateway"}}""".toResponseBody("application/json".toMediaType())) },
            { Response.error(503, """{"error":{"code":"SERVICE_UNAVAILABLE","message":"service unavailable"}}""".toResponseBody("application/json".toMediaType())) },
            { Response.error(504, """{"error":{"code":"GATEWAY_TIMEOUT","message":"gateway timeout"}}""".toResponseBody("application/json".toMediaType())) },
        )
        transportErrors.forEach { responder ->
            stockResponder = responder
            val res = repository.getProductStocks(page = 1, limit = 20)
            assertTrue("Expected cache fallback Success", res is RepositoryResult.Success)
            val data = (res as RepositoryResult.Success).data
            assertEquals(1, data.data.size)
            assertEquals("prod-1", data.data.first().productId)
        }

        val nonFallbackHttp = listOf(500, 401, 403, 400)
        nonFallbackHttp.forEach { httpCode ->
            stockResponder = {
                Response.error(
                    httpCode,
                    """{"error":{"code":"HTTP_$httpCode","message":"server error $httpCode"}}""".toResponseBody("application/json".toMediaType()),
                )
            }
            val res = repository.getProductStocks(page = 1, limit = 20)
            assertTrue("Expected Error (no cache fallback) for HTTP $httpCode", res is RepositoryResult.Error)
        }
    }

    @Test
    fun stockOfARequestedOutletDoesNotReplaceTheStockUsedByTheCashier() = runBlocking {
        database.productDao().upsert(
            LocalProductEntity(
                serverId = "prod-1",
                clientGeneratedId = "PROD-1",
                name = "Semen Tiga Roda",
                sku = "SMN-01",
                unitServerId = "unit-1",
                unitName = "Sak",
                priceSell = ScaledDecimal2.ofExact(BigDecimal("70000")),
                priceBuy = ScaledDecimal2.ofExact(BigDecimal("60000")),
                priceRetail = ScaledDecimal2.ofExact(BigDecimal("70000")),
                priceContractor = ScaledDecimal2.ofExact(BigDecimal("68000")),
                stock = ScaledDecimal2.ofExact(BigDecimal("25")),
                minimumStock = ScaledDecimal2.ofExact(BigDecimal("5")),
                syncStatus = SyncStatus.SYNCED,
            ),
        )
        val api = Proxy.newProxyInstance(
            InventoryV1Api::class.java.classLoader,
            arrayOf(InventoryV1Api::class.java),
        ) { _, _, _ ->
            Response.success(ApiEnvelope(data = listOf(StockLevelV1Dto(outletId = "out-2", productId = "prod-1", quantity = BigDecimal("3")))))
        } as InventoryV1Api
        val repository = V1InventoryRepository(
            inventoryApiProvider = { api },
            productDao = database.productDao(),
            categoryDao = database.categoryDao(),
            unitDao = database.unitDao(),
        )

        val shown = repository.getProductStocks(page = 1, limit = 20, outletId = "out-2") as RepositoryResult.Success
        assertEquals(0, BigDecimal("3").compareTo(shown.data.data.single().quantity))
        val expected = ScaledDecimal2.ofExact(BigDecimal("25"))
        assertEquals(expected, database.productDao().getByServerId("prod-1")?.stock)
    }

    @Test
    fun customers_fallbackOnTransportAndGateway502_503_504_butNotOn500OrAuthErrors() = runBlocking {
        database.customerDao().upsert(
            LocalCustomerEntity(
                serverId = "cust-1",
                clientGeneratedId = "CUST-1",
                name = "Toko Bangunan Maju",
                phone = "08123456789",
                syncStatus = SyncStatus.SYNCED,
            )
        )
        val localSource = CustomerLocalDataSource(database.customerDao())
        var customerResponder: () -> Response<ApiEnvelope<List<CustomerDataDto>>> = {
            error("responder not set")
        }
        val catalogApi = Proxy.newProxyInstance(
            CatalogV1Api::class.java.classLoader,
            arrayOf(CatalogV1Api::class.java),
        ) { _, method, _ ->
            if (method.name == "listCustomers") {
                customerResponder()
            } else {
                throw UnsupportedOperationException("Unexpected call: ${method.name}")
            }
        } as CatalogV1Api
        val repository = OfflineCapableCustomerRepository(
            online = V1CustomerRepository(
                catalogApiProvider = { catalogApi },
                customerDao = database.customerDao(),
                deviceIdProvider = { "android-test" },
            ),
            localCustomerService = LocalCustomerService(database, deviceId = "android-test"),
            customerLocalDataSource = localSource,
            isOffline = { false },
            ownerUserIdProvider = { "owner-1" },
            newCustomerKeys = id.dagara.app.data.local.customer.NewCustomerKeys(id.dagara.app.data.local.database.InMemoryPendingSubmissionStore()),
        )

        val unavailableResponders: List<() -> Response<ApiEnvelope<List<CustomerDataDto>>>> = listOf(
            { throw ConnectException("Connection refused") },
            { throw IOException("Connection reset") },
            { Response.error(502, """{"error":{"code":"BAD_GATEWAY","message":"bad gateway"}}""".toResponseBody("application/json".toMediaType())) },
            { Response.error(503, """{"error":{"code":"SERVICE_UNAVAILABLE","message":"unavailable"}}""".toResponseBody("application/json".toMediaType())) },
            { Response.error(504, """{"error":{"code":"GATEWAY_TIMEOUT","message":"timeout"}}""".toResponseBody("application/json".toMediaType())) },
        )
        unavailableResponders.forEach { responder ->
            customerResponder = responder
            val res = repository.getCustomers(page = 1, limit = 10)
            assertTrue("Expected customer cache fallback Success", res is RepositoryResult.Success)
            val data = (res as RepositoryResult.Success).data
            assertEquals("cust-1", data.data.first().id)
        }

        val nonFallbackHttp = listOf(500, 401, 403)
        nonFallbackHttp.forEach { httpCode ->
            customerResponder = {
                Response.error(
                    httpCode,
                    """{"error":{"code":"HTTP_$httpCode","message":"err $httpCode"}}""".toResponseBody("application/json".toMediaType()),
                )
            }
            val res = repository.getCustomers(page = 1, limit = 10)
            assertTrue("Expected Error (no cache fallback) for HTTP $httpCode", res is RepositoryResult.Error)
        }
    }
}
