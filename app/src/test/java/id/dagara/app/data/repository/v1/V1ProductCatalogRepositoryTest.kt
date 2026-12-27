package id.dagara.app.data.repository.v1

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.model.CatalogPriceCondition
import id.dagara.app.data.model.CatalogPriceField
import id.dagara.app.data.model.CatalogPromoFilter
import id.dagara.app.data.model.CatalogSort
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.CatalogStockFilter
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.ProductCatalogQuery
import id.dagara.app.data.remote.v1.InventoryV1Api
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V1ProductCatalogRepositoryTest {
    private val server = MockWebServer()
    private lateinit var db: TbTerminalDatabase
    private lateinit var repository: V1ProductCatalogRepository
    private var lastSync: String? = "2026-12-22T03:32:00Z"

    @Before
    fun setUp() {
        server.start()
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            TbTerminalDatabase::class.java,
        ).allowMainThreadQueries().build()
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(InventoryV1Api::class.java)
        repository = V1ProductCatalogRepository({ api }, db.productDao(), { lastSync }, { 1_000L })
    }

    @After
    fun tearDown() {
        db.close()
        server.shutdown()
    }

    private fun enqueue(body: String, code: Int = 200) {
        server.enqueue(MockResponse().setResponseCode(code).setBody(body))
    }

    private fun product(extra: String = "") = """
        {"id":"p-1","categoryId":"c-1","categoryName":"Semen","baseUnitId":"u-1","baseUnitName":"sak",
         "baseUnitSymbol":"sak","sku":"SMN-1","name":"Semen Gresik","priceRetail":63000,"priceContractor":0,
         "catalogDiscountType":"PERCENTAGE","catalogDiscountValue":"5.00","minStock":"20.00","isActive":true,
         "priceTiers":[{"id":"t","minQty":"20.00","unitPrice":59000}],"createdAt":"","updatedAt":""$extra}
    """.trimIndent()

    private val ownerExtras = """,
        "stock":{"outletId":"o-1","quantity":"9.00","version":7,"stockStatus":"low","lastCountedAt":null,
                 "avgCost":54000,"stockValue":486000},
        "effective":{"retail":{"price":59850,"netPrice":59850,"marginPct":"9.77","lowMargin":true},
                     "contractor":null,
                     "tiers":[{"minQty":"20.00","price":56050,"netPrice":56050,"marginPct":"3.66","lowMargin":true}]}
    """.trimIndent()

    @Test
    fun `query sends server filters and parses summary and facets`() = runBlocking {
        enqueue(
            """{"data":[${product(ownerExtras)}],"meta":{"page":2,"limit":20,"total":41,"totalPages":3,
              "serverTime":"2026-12-23T03:00:00Z",
              "summary":{"totalCount":41,"activeCount":40,"inactiveCount":1,"categoryCount":6,"restockCount":8,
                         "lowCount":5,"outCount":3,"stockValue":1,"avgMarginPct":null},
              "facets":{"status":{"all":41,"active":40,"inactive":1},
                        "stockStatus":{"all":90,"restock":41,"low":30,"out":11,"safe":49},
                        "promo":{"all":41,"discount":1,"tier":2},
                        "categories":[{"id":"c-1","name":"Semen","count":4},{"id":"c-2","name":"Cat","count":6}]}}}"""
        )
        val result = repository.getPage(
            ProductCatalogQuery(
                search = "  semen ",
                categoryId = "c-1",
                status = CatalogStatusFilter.ACTIVE,
                stock = CatalogStockFilter.RESTOCK,
                sort = CatalogSort.STOCK_RATIO_ASC,
            ),
            page = 2, limit = 20, includeSummary = true, includeFacets = true,
        ) as RepositoryResult.Success

        val url = server.takeRequest().requestUrl!!
        assertEquals("semen", url.queryParameter("search"))
        assertEquals("c-1", url.queryParameter("categoryId"))
        assertEquals("active", url.queryParameter("status"))
        assertEquals("restock", url.queryParameter("stockStatus"))
        assertEquals("stock_ratio_asc", url.queryParameter("sort"))
        assertEquals("true", url.queryParameter("includeStock"))
        assertNull(url.queryParameter("isActive"))
        assertNull(url.queryParameter("priceCondition"))
        assertNull(url.queryParameter("updatedSince"))

        val page = result.data
        assertEquals(41L, page.total)
        assertEquals(3, page.totalPages)
        assertEquals(8L, page.summary!!.restockCount)
        assertEquals(10L, page.facets!!.categoryAll)
        val item = page.items.single()
        assertEquals(CatalogStockStatus.LOW, item.stock!!.status)
        assertEquals(0, BigDecimal("9").compareTo(item.stock!!.quantity))
        assertEquals(BigDecimal("9.77"), item.effectiveRetail!!.marginPct)
        assertEquals(7L, item.product.version)
    }

    @Test
    fun `all statuses are requested explicitly because server defaults to active`() = runBlocking {
        enqueue("""{"data":[],"meta":{"page":1,"limit":20,"total":0,"totalPages":0}}""")
        repository.getPage(ProductCatalogQuery(), page = 1, limit = 20)
        val url = server.takeRequest().requestUrl!!
        assertEquals("all", url.queryParameter("status"))
        assertNull(url.queryParameter("stockStatus"))
        assertNull(url.queryParameter("search"))
    }

    @Test
    fun `price tab sends its own filters and reads margin summary and facets`() = runBlocking {
        enqueue(
            """{"data":[${product(ownerExtras)}],"meta":{"page":1,"limit":20,"total":1,"totalPages":1,
              "summary":{"totalCount":60,"activeCount":57,"inactiveCount":3,"categoryCount":6,"restockCount":8,
                         "avgMarginPct":"18.40","costedCount":55,"noCostCount":5,"lowMarginCount":4},
              "facets":{"status":{"all":60,"active":57,"inactive":3},
                        "stockStatus":{"all":60,"restock":8,"low":5,"out":3,"safe":52},
                        "priceCondition":{"all":60,"no_cost":5,"low_margin":4},
                        "promo":{"all":60,"discount":7,"tier":9},"categories":[]}}}"""
        )
        val page = (
            repository.getPage(
                ProductCatalogQuery(
                    sort = CatalogSort.MARGIN_ASC,
                    priceCondition = CatalogPriceCondition.LOW_MARGIN,
                    promo = CatalogPromoFilter.TIER,
                ),
                page = 1, limit = 20, includeSummary = true, includeFacets = true,
            ) as RepositoryResult.Success
            ).data
        val url = server.takeRequest().requestUrl!!
        assertEquals("low_margin", url.queryParameter("priceCondition"))
        assertEquals("tier", url.queryParameter("promo"))
        assertEquals("margin_asc", url.queryParameter("sort"))

        val pricing = page.summary!!.pricing!!
        assertEquals(BigDecimal("18.40"), pricing.avgMarginPct)
        assertEquals(listOf(55L, 5L, 4L), listOf(pricing.costedCount, pricing.noCostCount, pricing.lowMarginCount))
        assertEquals(5L, page.facets!!.priceConditions[CatalogPriceCondition.NO_COST])
        assertEquals(9L, page.facets!!.promos[CatalogPromoFilter.TIER])
    }

    @Test
    fun `response without meta is an error instead of a truncated list`() = runBlocking {
        enqueue("""{"data":[${product()}]}""")
        val result = repository.getPage(ProductCatalogQuery(), page = 1, limit = 20)
        assertEquals(V1ProductCatalogRepository.INVALID_RESPONSE, (result as RepositoryResult.Error).code)
    }

    @Test
    fun `detail maps tiers and keeps cashier response free of cost`() = runBlocking {
        enqueue("""{"data":${product(ownerExtras)}}""")
        val owner = (repository.getDetail("p-1") as RepositoryResult.Success).data
        assertEquals("true", server.takeRequest().requestUrl!!.queryParameter("includeStock"))
        assertNull(owner.contractor)
        assertEquals(BigDecimal("3.66"), owner.tiers.single().effective.marginPct)
        assertEquals(54000L, owner.stock!!.avgCost)
        assertEquals("Semen Gresik", db.productDao().getByServerId("p-1")!!.name)

        enqueue(
            """{"data":${product(""","stock":{"outletId":"o-1","quantity":"0.00","version":1,"stockStatus":"out",
               "lastCountedAt":"2026-12-01"},"effective":{"retail":{"price":59850,"netPrice":59850},
               "contractor":null,"tiers":[]}""")}}"""
        )
        val cashier = (repository.getDetail("p-1") as RepositoryResult.Success).data
        assertNull(cashier.stock!!.avgCost)
        assertNull(cashier.stock!!.stockValue)
        assertNull(cashier.product.avgCost)
        assertNull(cashier.retail!!.marginPct)
        assertNull(cashier.retail!!.lowMargin)
    }

    @Test
    fun `price history requests all fields and accepts system entries`() = runBlocking {
        enqueue(
            """{"data":[
              {"id":"h1","productId":"p-1","field":"COST","oldValue":null,"newValue":54000,"source":"PURCHASE",
               "documentNumber":"PB-1","changedBy":null,"changedByName":"","changedAt":"2026-12-12T03:20:00Z"},
              {"id":"h2","productId":"p-1","field":"DISCOUNT","oldDiscount":null,
               "newDiscount":{"type":"PERCENTAGE","value":"5.00"},"changedBy":"u","changedByName":"Budi","changedAt":""},
              {"id":"h3","productId":"p-1","field":"MASA_DEPAN","changedBy":null,"changedByName":"","changedAt":""}],
              "meta":{"page":1,"limit":20,"total":3,"totalPages":1}}"""
        )
        val page = (repository.getPriceHistory("p-1", emptySet(), 1, 20) as RepositoryResult.Success).data
        val url = server.takeRequest().requestUrl!!
        assertEquals("RETAIL,CONTRACTOR,TIER,DISCOUNT,COST", url.queryParameter("fields"))
        assertNull(url.queryParameter("field"))
        assertEquals("PURCHASE", page.items[0].source)
        assertEquals("PB-1", page.items[0].documentNumber)
        assertEquals(BigDecimal("5.00"), page.items[1].newDiscount!!.value)
        assertEquals(CatalogPriceField.UNKNOWN, page.items[2].field)
    }

    @Test
    fun `cache is null until the catalog was loaded once`() = runBlocking {
        assertNull(repository.cachedPage("", 1, 20))
        assertNull(repository.cachedCounts())
        assertNull(repository.cachedDetail("p-1"))
    }

    @Test
    fun `cached counts use own minimum stock and unknown stock stays unknown`() = runBlocking {
        db.productDao().upsertProducts(
            listOf(
                local("a", stock = 5, minimum = 5),
                local("b", stock = 100, minimum = 0),
                local("c", stock = 0, minimum = 0),
                local("d", stock = 0, minimum = 10, active = false),
                local("e", stock = 0, minimum = 0, stockUpdatedAt = null, active = false),
            )
        )
        val counts = repository.cachedCounts()!!
        assertEquals(3L, counts.data.activeCount)
        assertEquals(2L, counts.data.restockCount)
        assertEquals(lastSync, counts.savedAt)

        val page = repository.cachedPage("", 1, 20)!!.data
        assertEquals(CatalogStockStatus.LOW, page.items.first { it.id == "a" }.stock!!.status)
        assertEquals(CatalogStockStatus.OUT, page.items.first { it.id == "c" }.stock!!.status)
        assertNull(page.items.first { it.id == "e" }.stock)
        assertTrue(page.items.all { it.product.avgCost == null && it.product.priceBuy.signum() == 0 })
        assertEquals(1L, repository.cachedPage("SKU-b", 1, 20)!!.data.total)

        lastSync = null
        assertNull(repository.cachedCounts()!!.data.restockCount)
        assertNotNull(repository.cachedDetail("a"))
    }

    @Test
    fun `cached restock lists the same products as the count, most critical first`() = runBlocking {
        db.productDao().upsertProducts(
            listOf(
                local("menipis", stock = 9, minimum = 10),
                local("kritis", stock = 10, minimum = 100),
                local("aman", stock = 21, minimum = 20),
                local("habis", stock = 0, minimum = 5),
                local("nonaktif", stock = 0, minimum = 5, active = false),
                local("belum-diketahui", stock = 0, minimum = 5, stockUpdatedAt = null),
            )
        )
        val cached = repository.cachedRestock()!!
        assertEquals(listOf("habis", "kritis", "menipis"), cached.data.map { it.id })
        assertEquals(lastSync, cached.savedAt)
        assertEquals(cached.data.size, db.productDao().observeRestockCount().first())

        lastSync = null
        assertNull(repository.cachedRestock())
    }

    private fun local(
        id: String,
        stock: Long,
        minimum: Long,
        active: Boolean = true,
        stockUpdatedAt: String? = "2026-12-22T00:00:00Z",
    ) = LocalProductEntity(
        serverId = id,
        clientGeneratedId = id,
        name = "Produk $id",
        sku = "SKU-$id",
        priceBuy = ScaledDecimal2.ofWhole(1000),
        stock = ScaledDecimal2.ofWhole(stock),
        minimumStock = ScaledDecimal2.ofWhole(minimum),
        isActive = active,
        stockUpdatedAt = stockUpdatedAt,
    )
}
