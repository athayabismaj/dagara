package id.dagara.app.data.repository.v1

import id.dagara.app.data.remote.v1.SyncV1Api
import id.dagara.app.data.repository.RepositoryResult
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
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
                        "diffs": [
                          { "productId": "p-1", "clientSubtotal": 62000, "serverSubtotal": 65000 }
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
        assertEquals("Harga berbeda dengan harga toko", item.summary.reason.label)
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
    fun dismissSendsReasonAndReturnsCashImpact() = runBlocking {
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

        val dismissRes = repository.dismissReview("rev-9", "Duplikat input manual") as RepositoryResult.Success
        val reqDismiss = server.takeRequest()
        assertEquals("/api/v1/sync/reviews/rev-9/dismiss", reqDismiss.path)
        assertTrue(reqDismiss.body.readUtf8().contains("Duplikat input manual"))
        assertEquals(-50000L, dismissRes.data.cashImpact?.netCashImpact)
    }

    @Test
    fun acceptSendsNoteAndOnlySendsCustomerWhenChosen() = runBlocking {
        val body = """
            {"data":{"review":{"id":"rev-9","kind":"CHECKOUT","status":"ACCEPTED","reasonCode":"RECEIPT_NUMBER_CONFLICT"},
            "resultingResourceId":"trx-9","flags":[],"receiptNumber":"TRX-24122026-01-004-S1",
            "originalReceiptNumber":"TRX-24122026-01-004","recoveredSessionNumber":"SFT-24122026-01-002-S1"},"meta":null}
        """.trimIndent()
        repeat(2) { server.enqueue(MockResponse().setResponseCode(200).setBody(body)) }

        val saved = (repository.acceptReview("rev-9", "  Sudah dicek  ") as RepositoryResult.Success).data
        val first = server.takeRequest()
        assertEquals("/api/v1/sync/reviews/rev-9/accept", first.path)
        assertEquals("""{"note":"Sudah dicek"}""", first.body.readUtf8())
        assertEquals("TRX-24122026-01-004-S1", saved.receiptNumber)
        assertEquals("TRX-24122026-01-004", saved.originalReceiptNumber)
        assertEquals("SFT-24122026-01-002-S1", saved.recoveredSessionNumber)

        repository.acceptReview("rev-9", "Sudah dicek", customerId = "cus-1")
        assertEquals("""{"note":"Sudah dicek","customerId":"cus-1"}""", server.takeRequest().body.readUtf8())
    }

    @Test
    fun acceptFailureKeepsServerCodeAndDetails() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(422).setBody(
                """{"error":{"code":"SYNC_REVIEW_NOT_ACCEPTABLE","message":"x","details":{"problems":["Isi tidak terbaca"]}},"requestId":"r"}""",
            ),
        )

        val error = repository.acceptReview("rev-1", "Oke") as RepositoryResult.Error

        assertEquals("SYNC_REVIEW_NOT_ACCEPTABLE", error.code)
        assertTrue(error.details.toString().contains("Isi tidak terbaca"))
    }
}
