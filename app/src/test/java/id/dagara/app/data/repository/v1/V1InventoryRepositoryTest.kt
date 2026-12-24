package id.dagara.app.data.repository.v1

import id.dagara.app.data.local.dao.ProductDao
import id.dagara.app.data.remote.v1.InventoryV1Api
import id.dagara.app.data.remote.v1.OutletV1Api
import id.dagara.app.data.repository.RepositoryResult
import java.lang.reflect.Proxy
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class V1InventoryRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repository: V1InventoryRepository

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

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        val inventoryApi = retrofit.create(InventoryV1Api::class.java)
        val outletApi = retrofit.create(OutletV1Api::class.java)
        repository = V1InventoryRepository(
            inventoryApiProvider = { inventoryApi },
            outletApiProvider = { outletApi },
            productDao = unusedProductDao,
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun deleteCategoryReturnsResourceInUseErrorCodeAndMessage() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(409).setBody(
                """{"error":{"code":"RESOURCE_IN_USE","message":"in use"}}"""
            )
        )
        val err = repository.deleteCategory("cat-1") as RepositoryResult.Error
        assertEquals("RESOURCE_IN_USE", err.code)
        assertTrue(err.message.isNotBlank())
    }

    @Test
    fun purchaseMovementsCarryThePurchaseNumberInBaseUnits() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":{"productId":"p-1","movements":[{"id":"m-1","movementType":"PURCHASE","qtyChange":"400",
                    "documentNumber":"PO-1","occurredAt":"2026-12-01T05:00:00Z"}]}}""",
            ),
        )
        val rows = (repository.getPurchaseMovements("p-1", 20) as RepositoryResult.Success).data
        val path = server.takeRequest().path!!
        assertTrue(path.contains("type=PURCHASE") && path.contains("includeSummary=true") && path.contains("limit=20"))
        assertEquals("PO-1", rows.single().referenceNumber)
        assertEquals(0, BigDecimal(400).compareTo(rows.single().qtyIn))
    }

    @Test
    fun stockListParsesOwnerAvgCostAndCashierNullAvgCost() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": [
                    {
                      "productId": "p-owner",
                      "sku": "PRD-1",
                      "productName": "Besi",
                      "categoryName": "Besi",
                      "baseUnitId": "u-1",
                      "baseUnitName": "Batang",
                      "baseUnitSymbol": "btg",
                      "priceRetail": 90000,
                      "priceContractor": 88000,
                      "avgCost": 80000,
                      "quantity": "15",
                      "minStock": "5",
                      "isActive": true,
                      "outletId": "out-1",
                      "version": 4,
                      "lowStock": false
                    },
                    {
                      "productId": "p-kasir",
                      "sku": "PRD-2",
                      "productName": "Cat",
                      "categoryName": "Cat",
                      "baseUnitId": "u-2",
                      "baseUnitName": "Kaleng",
                      "baseUnitSymbol": "klg",
                      "priceRetail": 55000,
                      "priceContractor": 52000,
                      "quantity": "3",
                      "minStock": "5",
                      "isActive": true,
                      "outletId": "out-1",
                      "version": 2,
                      "lowStock": true
                    }
                  ],
                  "meta": {"page": 1, "limit": 20, "total": 2, "totalPages": 1}
                }
                """.trimIndent()
            )
        )

        val page = (repository.getProductStocks(page = 1, limit = 20) as RepositoryResult.Success).data
        assertEquals(0, BigDecimal("80000").compareTo(page.data[0].avgCost))
        assertEquals(0, BigDecimal("80000").compareTo(page.data[0].effectiveAvgCost))
        assertNull(page.data[1].avgCost)
        assertNull(page.data[1].effectiveAvgCost)
        assertTrue(page.data[1].lowStock)
    }
}
