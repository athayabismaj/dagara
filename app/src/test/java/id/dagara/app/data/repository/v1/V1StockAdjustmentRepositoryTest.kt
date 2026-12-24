package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.StockAdjustmentCommand
import id.dagara.app.data.remote.v1.InventoryV1Api
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class V1StockAdjustmentRepositoryTest {
    private val server = MockWebServer()
    private lateinit var repository: V1StockAdjustmentRepository

    @Before
    fun setUp() {
        server.start()
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(InventoryV1Api::class.java)
        repository = V1StockAdjustmentRepository { api }
    }

    @After
    fun tearDown() = server.shutdown()

    private fun enqueue(body: String, code: Int = 200) = server.enqueue(MockResponse().setResponseCode(code).setBody(body))

    private val row = """{"id":"x-1","adjustmentNumber":"ADJ-24122026-001","outletId":"o-1","productId":"p-1",
        "adjustmentType":"DAMAGE","qtyBefore":"20.00","qtyAfter":"18.00","qtyDifference":"-2.00","expectedVersion":7,
        "occurredOn":"2026-12-24","createdBy":"user-1","createdAt":"2026-12-24T03:00:00Z"}"""

    private val command = StockAdjustmentCommand(
        productId = "p-1", outletId = "o-1", type = "DAMAGE", quantity = BigDecimal("18.00"), expectedVersion = 7,
        unitCost = null, notes = "Pecah", date = null,
    )

    @Test
    fun `opname sends the final stock with the version that was seen`() = runBlocking {
        enqueue("""{"data":$row}""", 201)
        val result = repository.submit(command) as RepositoryResult.Success
        val request = server.takeRequest()
        val body = Json.parseToJsonElement(request.body.readUtf8()) as JsonObject
        assertTrue(request.path!!.endsWith("inventory/stock/opname"))
        assertEquals("18", body.getValue("actualQty").jsonPrimitive.content)
        assertEquals("7", body.getValue("expectedVersion").jsonPrimitive.content)
        assertEquals("DAMAGE", body.getValue("adjustmentType").jsonPrimitive.content)
        assertFalse("unitCost" in body)
        assertEquals("ADJ-24122026-001", result.data.number)
        assertEquals(7L, result.data.expectedVersion)
    }

    @Test
    fun `opening balance has its own endpoint and no version`() = runBlocking {
        enqueue("""{"data":${row.replace("\"DAMAGE\"", "\"OPENING_BALANCE\"").replace("\"expectedVersion\":7,", "")}}""", 201)
        val opening = command.copy(
            type = StockAdjustmentCommand.OPENING_BALANCE, expectedVersion = null, unitCost = 5_000, notes = "Stok awal",
            date = LocalDate.of(2026, 12, 24),
        )
        val result = repository.submit(opening) as RepositoryResult.Success
        val request = server.takeRequest()
        val body = Json.parseToJsonElement(request.body.readUtf8()) as JsonObject
        assertTrue(request.path!!.endsWith("opening-balance"))
        assertEquals("2026-12-24", body.getValue("date").jsonPrimitive.content)
        assertEquals("5000", body.getValue("unitCost").jsonPrimitive.content)
        assertNull(result.data.expectedVersion)
    }

    @Test
    fun `position keeps version and mutation order`() = runBlocking {
        enqueue(
            """{"data":{"productId":"p-1","sku":"ATP-005","productName":"Asbes","categoryName":"Atap","baseUnitName":"lembar",
            "baseUnitSymbol":"lbr","outletId":"o-1","currentStock":"9.50","version":7,"avgCost":46000,"ledgerBalance":"9.50",
            "reconciled":true,"movements":[{"id":"m7","seq":7,"movementType":"SALE","qtyChange":"-2.00","qtyAfter":"9.50",
            "occurredAt":"2026-12-24T03:41:00Z"}]},"meta":{"page":1,"limit":50,"total":7,"totalPages":1}}""",
        )
        val position = (repository.getPosition("p-1", null) as RepositoryResult.Success).data
        assertEquals(7L, position.version)
        assertEquals("o-1", position.outletId)
        assertEquals(7L, position.mutations.single().seq)
        assertEquals(7L, position.mutationCount)
        assertNull(server.takeRequest().requestUrl!!.queryParameter("outletId"))
    }

    @Test
    fun `incomplete position is never turned into zero stock`() = runBlocking {
        enqueue("""{"meta":{"page":1,"limit":50,"total":7,"totalPages":1}}""")
        assertTrue(repository.getPosition("p-1", "o-1") !is RepositoryResult.Success)
    }

    @Test
    fun `history is asked per product and outlet`() = runBlocking {
        enqueue("""{"data":[$row],"meta":{"page":1,"limit":100,"total":101,"totalPages":2}}""")
        val page = (repository.getAdjustments("p-1", "o-1", 1) as RepositoryResult.Success).data
        val url = server.takeRequest().requestUrl!!
        assertEquals("p-1" to "o-1", url.queryParameter("productId") to url.queryParameter("outletId"))
        assertTrue(page.hasMore)
        assertEquals(LocalDate.of(2026, 12, 24), page.records.single().occurredOn)
    }

    @Test
    fun `conflict keeps the server code`() = runBlocking {
        enqueue("""{"error":{"code":"STOCK_VERSION_CONFLICT","message":"x","details":{"currentVersion":8}}}""", 409)
        val error = repository.submit(command) as RepositoryResult.Error
        assertEquals("STOCK_VERSION_CONFLICT" to 409, error.code to error.httpStatus)
    }
}
