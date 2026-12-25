package id.dagara.app.data.repository.v1

import id.dagara.app.data.remote.v1.OwnerSyncReviewV1Dto
import id.dagara.app.data.remote.v1.SyncV1Api
import id.dagara.app.data.repository.RepositoryResult
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class OwnerSyncReviewRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repository: V1OwnerSyncReviewRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(SyncV1Api::class.java)
        repository = V1OwnerSyncReviewRepository(
            syncApiProvider = { api },
            deviceIdProvider = { "device-owner-01" },
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun listReviewsForwardsFiltersAndDeviceHeader() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": [
                    {
                      "id": "rev-1",
                      "kind": "CHECKOUT",
                      "deviceId": "dev-1",
                      "clientGeneratedId": "cg-1",
                      "cashierUserId": "u-1",
                      "cashierName": "Budi Kasir",
                      "reasonCode": "OFFLINE_PRICE_CONFLICT",
                      "status": "PENDING",
                      "createdAt": "2026-12-13T10:00:00Z",
                      "details": {
                        "priceDiffs": [
                          { "productName": "Semen 50kg", "clientUnitPrice": 62000, "serverUnitPrice": 65000 }
                        ]
                      }
                    }
                  ],
                  "meta": { "page": 1, "limit": 20, "total": 3, "totalPages": 1 }
                }
                """.trimIndent(),
            ),
        )

        val res = repository.listReviews(
            page = 1,
            limit = 20,
            status = "PENDING",
            kind = "CHECKOUT",
            cashierId = "u-1",
            startDate = "2026-12-01",
            endDate = "2026-12-13",
        ) as RepositoryResult.Success

        val req = server.takeRequest()
        assertEquals("GET", req.method)
        assertEquals("device-owner-01", req.getHeader("X-Device-Id"))
        assertTrue(req.path!!.startsWith("/api/v1/sync/reviews?"))
        assertTrue(req.path!!.contains("status=PENDING"))
        assertTrue(req.path!!.contains("kind=CHECKOUT"))
        assertTrue(req.path!!.contains("cashierId=u-1"))
        assertTrue(req.path!!.contains("startDate=2026-12-01"))
        assertTrue(req.path!!.contains("endDate=2026-12-13"))

        assertEquals(3L, res.data.total)
        val item = res.data.data.single()
        assertEquals("Budi Kasir", item.cashierName)
        assertEquals(1, item.summary.priceDiffs.size)
        assertTrue(item.summary.canAcceptClientValues)
        assertFalse(item.summary.canAcceptAdjustedTime)
    }

    @Test
    fun getPendingCountQueriesPendingStatusWithLimitOne() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{ "data": [], "meta": { "page": 1, "limit": 1, "total": 4, "totalPages": 4 } }""",
            ),
        )

        val count = (repository.getPendingCount() as RepositoryResult.Success).data
        val req = server.takeRequest()
        assertEquals(4, count)
        assertTrue(req.path!!.contains("limit=1"))
        assertTrue(req.path!!.contains("status=PENDING"))
    }

    @Test
    fun reviewActionsHitRetryAcceptClientAcceptTimeAndDismiss() = runBlocking {
        val actionJson = """
            {
              "data": {
                "review": {
                  "id": "rev-9",
                  "kind": "CHECKOUT",
                  "cashierUserId": "u-2",
                  "cashierName": "Siti",
                  "reasonCode": "OFFLINE_TIME_IN_FUTURE",
                  "status": "ACCEPTED",
                  "createdAt": "2026-12-13T09:00:00Z"
                },
                "resultingResourceId": "trx-99",
                "flags": ["OCCURRED_AT_ADJUSTED_BY_OWNER"],
                "cashImpact": {
                  "cashSalesImpact": -50000,
                  "cashExpenseImpact": 0,
                  "netCashImpact": -50000,
                  "note": "Shift tutup: penjualan tunai offline tidak masuk kas."
                }
              },
              "meta": null
            }
        """.trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(actionJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody(actionJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody(actionJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody(actionJson))

        repository.retryReview("rev-9") as RepositoryResult.Success
        val reqRetry = server.takeRequest()
        assertEquals("POST", reqRetry.method)
        assertEquals("/api/v1/sync/reviews/rev-9/retry", reqRetry.path)

        repository.acceptClientValues("rev-9", "Harga lama disetujui owner") as RepositoryResult.Success
        val reqClient = server.takeRequest()
        assertEquals("/api/v1/sync/reviews/rev-9/accept-client-values", reqClient.path)
        assertTrue(reqClient.body.readUtf8().contains("Harga lama disetujui owner"))

        repository.acceptAdjustedTime("rev-9", "Sesuai jam shift") as RepositoryResult.Success
        val reqTime = server.takeRequest()
        assertEquals("/api/v1/sync/reviews/rev-9/accept-adjusted-time", reqTime.path)
        assertTrue(reqTime.body.readUtf8().contains("Sesuai jam shift"))

        val dismissRes = repository.dismissReview("rev-9", "Duplikat input manual") as RepositoryResult.Success
        val reqDismiss = server.takeRequest()
        assertEquals("/api/v1/sync/reviews/rev-9/dismiss", reqDismiss.path)
        assertTrue(reqDismiss.body.readUtf8().contains("Duplikat input manual"))
        assertEquals(-50000L, dismissRes.data.cashImpact?.netCashImpact)
    }

    @Test
    fun syncReviewDetailsParserHandlesOpenApiConflictCodes() {
        val stockConflict = SyncReviewDetailsParser.parse(
            OwnerSyncReviewV1Dto(
                id = "r1",
                kind = "CHECKOUT",
                reasonCode = "OFFLINE_STOCK_INSUFFICIENT",
                status = "PENDING",
                details = buildJsonObject {
                    put("serverTime", "2026-12-13T05:30:00Z")
                },
            ),
        )
        assertFalse(stockConflict.canAcceptClientValues)
        assertFalse(stockConflict.canAcceptAdjustedTime)
        assertTrue(stockConflict.reasonLabel.contains("Stok"))

        val timeConflict = SyncReviewDetailsParser.parse(
            OwnerSyncReviewV1Dto(
                id = "r2",
                kind = "CHECKOUT",
                reasonCode = "OFFLINE_AFTER_SESSION_CLOSED",
                status = "PENDING",
            ),
        )
        assertFalse(timeConflict.canAcceptClientValues)
        assertTrue(timeConflict.canAcceptAdjustedTime)

        val unitPriceConflict = SyncReviewDetailsParser.parse(
            OwnerSyncReviewV1Dto(
                id = "r3",
                kind = "CHECKOUT",
                reasonCode = "OFFLINE_UNIT_CONFLICT",
                status = "PENDING",
                details = buildJsonObject {
                    put(
                        "conflicts",
                        buildJsonArray {
                            add(
                                buildJsonObject {
                                    put("productName", "Cat 5kg")
                                    put("clientGrossAmount", 110000L)
                                    put("serverGrossAmount", 125000L)
                                },
                            )
                        },
                    )
                },
            ),
        )
        assertTrue(unitPriceConflict.canAcceptClientValues)
        assertEquals(1, unitPriceConflict.priceDiffs.size)
        assertEquals("Cat 5kg", unitPriceConflict.priceDiffs.single().label)

        val inactiveSummary = SyncReviewDetailsParser.parse(
            OwnerSyncReviewV1Dto(
                id = "r4",
                kind = "CHECKOUT",
                reasonCode = "TERMINAL_INACTIVE",
                status = "PENDING",
                details = buildJsonObject {
                    put("deactivatedAt", "2026-12-13T10:30:00Z")
                },
            ),
            zoneId = java.time.ZoneId.of("Asia/Makassar"),
        )
        assertEquals("Terminal dinonaktifkan", inactiveSummary.reasonLabel)
        assertFalse(inactiveSummary.canAcceptClientValues)
        assertFalse(inactiveSummary.canAcceptAdjustedTime)
        val tsLine = inactiveSummary.payloadSummary.firstOrNull { it.label == "Waktu dinonaktifkan" }
        assertTrue("Expected formatted WIB/WITA timestamp, got ${inactiveSummary.payloadSummary}", tsLine != null && tsLine.value.contains("18:30"))
    }

    @Test
    fun retryReview_when409TerminalInactive_returnsActivateFirstMessage() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(409).setBody(
                """{"error":{"code":"TERMINAL_INACTIVE","message":"terminal inactive"},"requestId":"req-t1"}""",
            ),
        )

        val res = repository.retryReview("rev-inactive") as RepositoryResult.Error

        assertEquals("TERMINAL_INACTIVE", res.code)
        assertEquals(
            "Aktifkan perangkat kasirnya dulu di Perangkat kasir, lalu proses lagi",
            res.message,
        )
    }
}
