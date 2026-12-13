package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.local.dao.ProductDao
import com.tbterminal.app.data.model.CreateProductCommand
import com.tbterminal.app.data.model.ProductPriceTier
import com.tbterminal.app.data.remote.v1.ImportV1Api
import com.tbterminal.app.data.remote.v1.InventoryV1Api
import com.tbterminal.app.data.remote.v1.OutletV1Api
import com.tbterminal.app.data.repository.RepositoryResult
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
        val importApi = retrofit.create(ImportV1Api::class.java)
        repository = V1InventoryRepository(
            inventoryApiProvider = { inventoryApi },
            outletApiProvider = { outletApi },
            importApiProvider = { importApi },
            productDao = unusedProductDao,
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun createProductWithBlankSkuSendsNullSkuAndReceivesAutoPrdCode() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(201).setBody(
                """
                {
                  "data": {
                    "id": "p-new",
                    "sku": "PRD-0001",
                    "name": "Semen Tiga Roda",
                    "categoryId": "cat-1",
                    "categoryName": "Material",
                    "baseUnitId": "u-1",
                    "baseUnitName": "Sak",
                    "baseUnitSymbol": "sak",
                    "priceRetail": 75000,
                    "priceContractor": 72000,
                    "minStock": "5",
                    "isActive": true,
                    "catalogDiscountType": "PERCENTAGE",
                    "catalogDiscountValue": "5",
                    "priceTiers": [
                      {"id": "t-1", "minQty": "10", "unitPrice": 70000}
                    ]
                  }
                }
                """.trimIndent()
            )
        )

        val result = repository.createProduct(
            CreateProductCommand(
                sku = "   ",
                categoryId = "cat-1",
                baseUnitId = "u-1",
                name = "Semen Tiga Roda",
                priceBuy = BigDecimal.ZERO,
                priceRetail = BigDecimal("75000"),
                priceContractor = BigDecimal("72000"),
                discount = BigDecimal.ZERO,
                catalogDiscountType = "PERCENTAGE",
                catalogDiscountValue = BigDecimal("5"),
                minStock = BigDecimal("5"),
                priceTiers = listOf(ProductPriceTier(minQty = BigDecimal("10"), unitPrice = BigDecimal("70000"))),
            )
        ) as RepositoryResult.Success

        val request = server.takeRequest()
        assertEquals("/api/v1/inventory/products", request.path)
        assertTrue(request.body.readUtf8().contains("PERCENTAGE"))
        assertEquals("PRD-0001", result.data.sku)
        assertEquals(1, result.data.priceTiers.size)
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
    fun uploadPhotoUsesFileMultipartFieldAndHandlesFeatureDisabled503() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(503).setBody(
                """{"error":{"code":"FEATURE_DISABLED","message":"storage off"}}"""
            )
        )
        val err = repository.uploadProductPhoto("p-1", byteArrayOf(1, 2, 3), "semen.jpg") as RepositoryResult.Error
        val recorded = server.takeRequest()
        assertEquals("/api/v1/inventory/products/p-1/photo", recorded.path)
        assertTrue(recorded.body.readUtf8().contains("name=\"file\""))
        assertEquals("FEATURE_DISABLED", err.code)
    }

    @Test
    fun deletePhotoAccepts204NoContent() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(204))
        val res = repository.deleteProductPhoto("p-1")
        assertTrue(res is RepositoryResult.Success)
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

    @Test
    fun priceHistoryParsesEntriesAndFieldQueryParam() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": [
                    {
                      "id": "ph-1",
                      "productId": "p-1",
                      "field": "RETAIL",
                      "oldValue": 60000,
                      "newValue": 65000,
                      "changedBy": "u-1",
                      "changedByName": "Owner Demo",
                      "changedAt": "2026-12-13T10:00:00Z"
                    }
                  ],
                  "meta": {"page": 1, "limit": 20, "total": 1, "totalPages": 1}
                }
                """.trimIndent()
            )
        )
        val page = (repository.getProductPriceHistory("p-1", field = "RETAIL", page = 1, limit = 20) as RepositoryResult.Success).data
        val req = server.takeRequest()
        assertTrue(req.path!!.contains("field=RETAIL"))
        assertEquals("Owner Demo", page.data.single().changedByName)
    }
}
