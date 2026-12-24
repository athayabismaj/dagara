package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.StockCondition
import id.dagara.app.data.model.StockListQuery
import id.dagara.app.data.model.StockMutationQuery
import id.dagara.app.data.model.StockOpnameFilter
import id.dagara.app.data.model.StockOpnameStatus
import id.dagara.app.data.model.StockSort
import id.dagara.app.data.remote.v1.InventoryV1Api
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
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

class V1StockCatalogRepositoryTest {
    private val server = MockWebServer()
    private lateinit var repository: V1StockCatalogRepository

    @Before
    fun setUp() {
        server.start()
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(InventoryV1Api::class.java)
        repository = V1StockCatalogRepository({ api })
    }

    @After
    fun tearDown() = server.shutdown()

    private fun enqueue(body: String, code: Int = 200) =
        server.enqueue(MockResponse().setResponseCode(code).setBody(body))

    private fun requestUrl(): HttpUrl = requireNotNull(server.takeRequest().requestUrl)

    private fun row(extra: String) = """
        {"outletId":"o-1","productId":"p-1","sku":"ATP-005","productName":"Asbes Gelombang","categoryId":"c-1",
         "categoryName":"Atap","baseUnitId":"u-1","baseUnitName":"lembar","baseUnitSymbol":"lbr","minStock":"20.00",
         "priceRetail":58000,"priceContractor":0,"isActive":true,"quantity":"9.50","version":7,"lowStock":true,
         "stockStatus":"low"$extra}
    """.trimIndent()

    @Test
    fun `every filter goes to the server and owner values come back`() = runBlocking {
        enqueue(
            """{"data":[${
                row(
                    ""","avgCost":46000,"stockValue":437000,"opname":{"status":"difference","lastCountedAt":"2026-12-12",
                    "countedQty":"7.00","difference":"-1.00","differenceValue":-46000,"adjustmentNumber":"ADJ-12122026-004"}""",
                )
            }],"meta":{"page":2,"limit":20,"total":41,"totalPages":3,
            "summary":{"totalCount":41,"stockValue":283100000,"restockCount":7,"lowCount":6,"outCount":1,
              "opname":{"month":"2026-12","countedCount":30,"uncountedCount":11,"matchedCount":9,"differenceCount":21,
                "shortageValue":1430000,"surplusValue":20000}},
            "facets":{"status":{"all":60,"active":57,"inactive":3},
              "stockStatus":{"all":57,"restock":7,"low":6,"out":1,"safe":50},
              "opnameStatus":{"all":57,"uncounted":12,"matched":24,"difference":21},
              "categories":[{"id":"c-1","name":"Atap","count":5}]}}}""",
        )
        val result = repository.getPage(
            query = StockListQuery(
                outletId = "o-1",
                search = " asbes ",
                categoryId = "c-1",
                status = CatalogStatusFilter.ALL,
                condition = StockCondition.LOW,
                opname = StockOpnameFilter.DIFFERENCE,
                sort = StockSort.COUNT_PRIORITY,
            ),
            page = 2,
            limit = 20,
            includeSummary = true,
            includeFacets = true,
        )

        val url = requestUrl()
        assertEquals("/api/v1/inventory/stock", url.encodedPath)
        mapOf(
            "outletId" to "o-1", "search" to "asbes", "categoryId" to "c-1", "status" to "all", "stockStatus" to "low",
            "opnameStatus" to "difference", "sort" to "count_priority", "page" to "2", "limit" to "20",
            "includeSummary" to "true", "includeFacets" to "true",
        ).forEach { (name, value) -> assertEquals(name, value, url.queryParameter(name)) }
        // Server menolak gabungan ini.
        assertNull(url.queryParameter("lowStock"))
        assertNull(url.queryParameter("isActive"))
        assertNull(url.queryParameter("updatedSince"))

        val page = (result as RepositoryResult.Success).data
        val item = page.items.single()
        assertEquals("lembar", item.unitName)
        assertEquals(BigDecimal("9.50"), item.quantity)
        assertEquals(CatalogStockStatus.LOW, item.status)
        assertEquals(437_000L, item.stockValue)
        assertEquals(StockOpnameStatus.DIFFERENCE, item.opname?.status)
        assertEquals(LocalDate.of(2026, 12, 12), item.opname?.lastCountedAt)
        assertEquals(BigDecimal("-1.00"), item.opname?.difference)
        assertEquals(41L, page.total)
        assertEquals(283_100_000L, page.summary?.stockValue)
        assertEquals(1_430_000L, page.summary?.opname?.shortageValue)
        assertEquals(12L, page.facets?.opname?.get(StockOpnameFilter.UNCOUNTED))
        assertEquals(50L, page.facets?.conditions?.get(StockCondition.SAFE))
    }

    @Test
    fun `cashier answer without cost fields stays unknown instead of zero`() = runBlocking {
        enqueue(
            """{"data":[${row(""","opname":{"status":"uncounted","lastCountedAt":null,"countedQty":null,"difference":null,"adjustmentNumber":null}""")}],
            "meta":{"page":1,"limit":20,"total":1,"totalPages":1,
            "summary":{"totalCount":1,"restockCount":1,"lowCount":1,"outCount":0,
              "opname":{"month":"2026-12","countedCount":0,"uncountedCount":1,"matchedCount":0,"differenceCount":0}}}}""",
        )
        val page = (repository.getPage(StockListQuery(), 1, 20, includeSummary = true) as RepositoryResult.Success).data
        assertNull(page.items.single().stockValue)
        assertNull(page.summary?.stockValue)
        assertNull(page.summary?.opname?.shortageValue)
        val url = requestUrl()
        assertEquals("active", url.queryParameter("status"))
        assertNull(url.queryParameter("stockStatus"))
        assertNull(url.queryParameter("opnameStatus"))
    }

    @Test
    fun `answer without total or with unreadable stock is an error, not a short list`() = runBlocking {
        enqueue("""{"data":[${row("")}],"meta":null}""")
        assertTrue(repository.getPage(StockListQuery(), 1, 20) is RepositoryResult.Error)
        enqueue("""{"data":[${row("").replace("\"9.50\"", "\"?\"")}],"meta":{"page":1,"limit":20,"total":1,"totalPages":1}}""")
        assertTrue(repository.getPage(StockListQuery(), 1, 20) is RepositoryResult.Error)
    }

    @Test
    fun `mutations ask for the summary and keep the server totals`() = runBlocking {
        enqueue(
            """{"data":{"outletId":"o-1","productId":"p-1","sku":"ATP-005","productName":"Asbes","baseUnitSymbol":"lbr",
              "currentStock":"9.00","ledgerBalance":"9.00","reconciled":true,"avgCost":46000,"version":131,
              "minStock":"20.00","categoryName":"Atap",
              "summary":{"inQty":"19.00","outQty":"48.00","netQty":"-29.00","movementCount":130},
              "movements":[{"id":"m-1","seq":131,"movementType":"SALE","qtyChange":"-6.00","qtyAfter":"9.00","unitCost":46000,
                "avgCostAfter":46000,"sourceType":"TRANSACTION","sourceId":"s","notes":"","occurredAt":"2026-12-19T10:02:00Z",
                "createdAt":"2026-12-19T10:02:00Z","createdBy":null,"createdByName":"Rina","documentNumber":"TRX-1"}]},
              "meta":{"page":1,"limit":50,"total":130,"totalPages":3}}""",
        )
        val query = StockMutationQuery("p-1", "o-1", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 24))
        val page = (repository.getMutations(query, 1, 50) as RepositoryResult.Success).data
        val url = requestUrl()
        assertEquals("/api/v1/inventory/stock/card", url.encodedPath)
        assertEquals("true", url.queryParameter("includeSummary"))
        assertEquals("o-1", url.queryParameter("outletId"))
        assertEquals("2026-12-01", url.queryParameter("startDate"))
        assertEquals("2026-12-24", url.queryParameter("endDate"))
        assertEquals(130L, page.total)
        assertEquals(BigDecimal("19.00"), page.summary?.inQty)
        assertEquals(BigDecimal("-29.00"), page.summary?.netQty)
        assertEquals("TRX-1", page.mutations.single().documentNumber)
        assertNull(page.mutations.single().notes)
        assertEquals("Atap", page.categoryName)
    }

    @Test
    fun `page size never exceeds what the server accepts`() = runBlocking {
        enqueue("""{"data":[],"meta":{"page":1,"limit":200,"total":0,"totalPages":1}}""")
        repository.getPage(StockListQuery(), 1, 1000)
        assertEquals("200", requestUrl().queryParameter("limit"))
        enqueue("""{"data":[],"meta":{"page":1,"limit":200,"total":0,"totalPages":1}}""")
        repository.getMutations(StockMutationQuery("p-1"), 1, 1000)
        assertEquals("200", requestUrl().queryParameter("limit"))
    }
}
