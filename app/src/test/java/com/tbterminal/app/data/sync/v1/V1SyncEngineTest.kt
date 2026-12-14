package com.tbterminal.app.data.sync.v1

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.tbterminal.app.data.local.cashexpense.LocalCashExpenseService
import com.tbterminal.app.data.local.cashsession.LocalCashSessionResult
import com.tbterminal.app.data.local.cashsession.LocalCashSessionService
import com.tbterminal.app.data.local.checkout.LocalCheckoutCommand
import com.tbterminal.app.data.local.checkout.LocalCheckoutItemCommand
import com.tbterminal.app.data.local.checkout.LocalCheckoutResult
import com.tbterminal.app.data.local.checkout.LocalCheckoutService
import com.tbterminal.app.data.local.customer.LocalCustomerService
import com.tbterminal.app.data.local.database.TbTerminalDatabase
import com.tbterminal.app.data.local.model.SyncEntityType
import com.tbterminal.app.data.local.model.SyncStatus
import com.tbterminal.app.data.model.CustomerCommand
import com.tbterminal.app.data.remote.v1.SyncV1Api
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
@Config(sdk = [34], application = Application::class)
class V1SyncEngineTest {
    private lateinit var database: TbTerminalDatabase
    private lateinit var server: MockWebServer
    private lateinit var engine: V1SyncEngine
    private var now = 1_800_000_000_000L
    private val requests = mutableListOf<RecordedRequest>()
    private val requestBodies = mutableListOf<String>()

    /** path → antrean respons; respons terakhir dipakai ulang bila antrean habis. */
    private val responses = mutableMapOf<String, ArrayDeque<MockResponse>>()

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = request.body.readUtf8()
                synchronized(requests) {
                    requests += request
                    requestBodies += body
                }
                val path = request.path!!.substringBefore('?')
                val queue = responses[path] ?: return MockResponse().setResponseCode(404)
                return if (queue.size > 1) queue.removeFirst() else queue.first()
            }
        }
        server.start()
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(SyncV1Api::class.java)
        engine = V1SyncEngine(database, { api }, deviceId = DEVICE, clockMillis = { now })
    }

    @After
    fun tearDown() {
        server.shutdown()
        database.close()
    }

    private fun respond(path: String, vararg response: MockResponse) {
        responses[path] = ArrayDeque(response.toList())
    }

    private fun ok(status: Int, data: String) = MockResponse().setResponseCode(status)
        .setHeader("Content-Type", "application/json").setBody("""{"data":$data}""")

    private fun err(status: Int, code: String, retryable: Boolean? = null) = MockResponse().setResponseCode(status)
        .setHeader("Content-Type", "application/json")
        .setBody(
            """{"error":{"code":"$code","message":"x"${retryable?.let { ""","details":{"retryable":$it}""" } ?: ""}}}"""
        )

    private val sessionService get() = LocalCashSessionService(database, deviceId = DEVICE, clockMillis = { now })
    private val expenseService get() = LocalCashExpenseService(database, deviceId = DEVICE, clockMillis = { now })
    private val checkoutService get() = LocalCheckoutService(database, deviceId = DEVICE, clockMillis = { now })

    private suspend fun openSession(): Long =
        (sessionService.openLocalSession("kasir-1", BigDecimal("100000")) as LocalCashSessionResult.Success).session.localId

    private suspend fun checkout(sessionId: Long, customerLocalId: Long? = null, method: String = "tunai"): LocalCheckoutResult.Success {
        val credit = method == "hutang"
        return checkoutService.saveCheckout(
            LocalCheckoutCommand(
                cashierUserId = "kasir-1",
                cashSessionLocalId = sessionId,
                customerLocalId = customerLocalId,
                paymentMethod = method,
                subtotal = BigDecimal("20000"),
                total = BigDecimal("20000"),
                paidAmount = if (credit) BigDecimal.ZERO else BigDecimal("20000"),
                items = listOf(
                    LocalCheckoutItemCommand(
                        productServerId = "11111111-1111-1111-1111-111111111111",
                        productNameSnapshot = "Semen",
                        quantity = BigDecimal("2"),
                        priceAtTransaction = BigDecimal("10000"),
                        subtotal = BigDecimal("20000"),
                    )
                ),
            )
        ) as LocalCheckoutResult.Success
    }

    private fun pathsSent() = synchronized(requests) { requests.map { it.path!!.substringBefore('?') } }

    @Test
    fun fullOfflineDay_isSentInDependencyOrder_withFrozenPayloads_andMirrorsServerNumbers() = runBlocking {
        val customer = LocalCustomerService(database, DEVICE, clockMillis = { now })
            .createOffline(CustomerCommand("Pak Budi", null, null, false, BigDecimal.ZERO, 0), "kasir-1")
        now += 1_000
        val sessionId = openSession()
        now += 1_000
        val customerLocalId = database.customerDao().getByClientGeneratedId(customer.id)!!.localId
        val credit = checkout(sessionId, customerLocalId, method = "hutang")
        now += 1_000
        expenseService.addLocalExpense(sessionId, BigDecimal("5000"), "Bensin")
        now += 1_000
        val cash = checkout(sessionId)
        now += 1_000
        sessionService.closeLocalSession(sessionId, BigDecimal("115000"))

        respond("/api/v1/customers", ok(201, """{"id":"cust-srv","code":"CUS-0009","name":"Pak Budi"}"""))
        respond("/api/v1/sync/cash-sessions/open", ok(201, """{"syncStatus":"CREATED","serverId":"sess-srv","sessionNumber":"SHF-10122026-01-01"}"""))
        respond(
            "/api/v1/sync/checkouts",
            ok(201, """{"syncStatus":"CREATED","serverId":"tx-1","receiptNumber":"TRX-A"}"""),
            ok(201, """{"syncStatus":"CREATED","serverId":"tx-2","receiptNumber":"TRX-B"}"""),
        )
        respond("/api/v1/sync/cash-expenses", ok(201, """{"syncStatus":"CREATED","serverId":"exp-1","expenseNumber":"EXP-1"}"""))
        respond("/api/v1/sync/cash-sessions/close", ok(201, """{"syncStatus":"CREATED","serverId":"sess-srv","sessionNumber":"SHF-10122026-01-01"}"""))

        val queueBefore = database.syncQueueDao().getByStatus(SyncStatus.PENDING, 100).associate { it.id to it.payloadJson }
        val result = engine.runOnce("kasir-1")

        assertEquals(6, result.synced)
        assertEquals(
            listOf(
                "/api/v1/customers",
                "/api/v1/sync/cash-sessions/open",
                "/api/v1/sync/checkouts",
                "/api/v1/sync/cash-expenses",
                "/api/v1/sync/checkouts",
                "/api/v1/sync/cash-sessions/close",
            ),
            pathsSent(),
        )
        assertTrue(requests.all { it.getHeader("X-Device-Id") == DEVICE })
        // Body yang dikirim = payload yang dibekukan saat item dibuat.
        assertEquals(queueBefore.values.toSet(), requestBodies.toSet())

        val openBody = Json.parseToJsonElement(requestBodies[1]).jsonObject
        assertFalse("sessionNumber tidak boleh dikirim", openBody.containsKey("sessionNumber"))
        val creditBody = Json.parseToJsonElement(requestBodies[2]).jsonObject
        assertEquals(customer.id, creditBody["customerRef"]!!.jsonObject["clientGeneratedId"]!!.jsonPrimitive.content)
        assertEquals("CREDIT", creditBody["paymentType"]!!.jsonPrimitive.content)
        assertEquals(credit.transactionCode, creditBody["receiptNumber"]!!.jsonPrimitive.content)

        val session = database.cashSessionDao().getByLocalId(sessionId)!!
        assertEquals("sess-srv", session.serverId)
        assertEquals("SHF-10122026-01-01", session.sessionNumber)
        assertEquals(SyncStatus.SYNCED, session.syncStatus)
        assertEquals("CUS-0009", database.customerDao().getByLocalId(customerLocalId)!!.code)
        assertEquals("cust-srv", database.customerDao().getByLocalId(customerLocalId)!!.serverId)
        assertEquals("tx-2", database.transactionDao().getByLocalId(cash.transactionLocalId)!!.serverId)
        assertEquals(SyncStatus.SYNCED, database.transactionDao().getByLocalId(credit.transactionLocalId)!!.syncStatus)
    }

    @Test
    fun transientFailure_keepsItemPending_andRetrySendsByteIdenticalPayload() = runBlocking {
        val sessionId = openSession()
        respond(
            "/api/v1/sync/cash-sessions/open",
            MockResponse().setResponseCode(503),
            ok(201, """{"syncStatus":"CREATED","serverId":"sess-srv","sessionNumber":"SHF-1"}"""),
        )
        val first = engine.runOnce("kasir-1")
        assertNotNull(first.transient)
        val queued = database.syncQueueDao().getByStatus(SyncStatus.PENDING, 10).single()
        assertTrue(queued.nextAttemptAt > now)

        // Belum waktunya: tidak dikirim.
        engine.runOnce("kasir-1")
        assertEquals(1, requests.size)

        now = queued.nextAttemptAt
        val second = engine.runOnce("kasir-1")
        assertEquals(1, second.synced)
        assertEquals(2, requestBodies.size)
        assertEquals(requestBodies[0], requestBodies[1])
        assertEquals("SHF-1", database.cashSessionDao().getByLocalId(sessionId)!!.sessionNumber)
    }

    @Test
    fun globalSuspension_pausesWholeQueue_withoutTouchingItems() = runBlocking {
        val sessionId = openSession()
        now += 1_000
        checkout(sessionId)
        respond("/api/v1/sync/cash-sessions/open", err(403, "TENANT_SUSPENDED"))
        val before = database.syncQueueDao().getByStatus(SyncStatus.PENDING, 10)

        val result = engine.runOnce("kasir-1")

        assertEquals("TENANT_SUSPENDED", result.paused?.code)
        assertEquals(listOf("/api/v1/sync/cash-sessions/open"), pathsSent())
        assertEquals(before, database.syncQueueDao().getByStatus(SyncStatus.PENDING, 10))
    }

    @Test
    fun itemError_marksFailed_neverDeletesAutomatically_andDeleteNeedsExplicitAction() = runBlocking {
        openSession()
        respond("/api/v1/sync/cash-sessions/open", err(400, "VALIDATION_ERROR"))

        val result = engine.runOnce("kasir-1")
        assertEquals(1, result.failed)
        val failed = database.syncQueueDao().getByStatus(SyncStatus.FAILED, 10).single()
        assertEquals("VALIDATION_ERROR", failed.lastErrorCode)
        assertEquals(400, failed.httpStatus)

        // Putaran biasa tidak mengirim ulang item FAILED dan tidak menghapusnya.
        engine.runOnce("kasir-1")
        assertEquals(1, requests.size)
        assertNotNull(database.syncQueueDao().getById(failed.id))

        assertTrue(engine.deleteItem(failed.id))
        assertNull(database.syncQueueDao().getById(failed.id))
    }

    @Test
    fun dependencyMissing_defersItemWithBackoff() = runBlocking {
        openSession()
        respond("/api/v1/sync/cash-sessions/open", err(409, "ACTIVE_CASH_SESSION_EXISTS"))
        val result = engine.runOnce("kasir-1")
        assertEquals(1, result.deferred)
        val item = database.syncQueueDao().getByStatus(SyncStatus.PENDING, 10).single()
        assertEquals("ACTIVE_CASH_SESSION_EXISTS", item.lastErrorCode)
        assertEquals(now + 30_000L, item.nextAttemptAt)
        assertEquals(now + 30_000L, result.nextAttemptAtMillis)
    }

    @Test
    fun inReview_isKept_andReviewResolutionUpdatesQueue() = runBlocking {
        val sessionId = openSession()
        respond("/api/v1/sync/cash-sessions/open", ok(201, """{"syncStatus":"CREATED","serverId":"sess-srv","sessionNumber":"SHF-1"}"""))
        engine.runOnce("kasir-1")
        now += 1_000
        val a = checkout(sessionId)
        now += 1_000
        val b = checkout(sessionId)
        respond("/api/v1/sync/checkouts", ok(202, """{"syncStatus":"IN_REVIEW","reviewId":"rev-1","reasonCode":"OFFLINE_STOCK_CONFLICT"}"""))
        val run = engine.runOnce("kasir-1")
        assertEquals(2, run.inReview)
        val waiting = database.syncQueueDao().getByStatus(SyncStatus.IN_REVIEW, 10)
        assertEquals(2, waiting.size)

        val aCgid = database.transactionDao().getByLocalId(a.transactionLocalId)!!.clientGeneratedId
        val bCgid = database.transactionDao().getByLocalId(b.transactionLocalId)!!.clientGeneratedId
        respond(
            "/api/v1/sync/reviews",
            ok(
                200,
                """[{"id":"rev-a","kind":"CHECKOUT","clientGeneratedId":"$aCgid","status":"ACCEPTED","resultingResourceId":"tx-a"},
                   {"id":"rev-b","kind":"CHECKOUT","clientGeneratedId":"$bCgid","status":"DISMISSED","resolutionNote":"stok salah"}]"""
            ),
        )
        // reviewId lokal = rev-1 (sama untuk keduanya di respons palsu): cocokkan lewat clientGeneratedId.
        database.syncQueueDao().getByStatus(SyncStatus.IN_REVIEW, 10).forEach {
            database.syncQueueDao().update(it.copy(reviewId = null))
        }
        assertEquals(2, engine.refreshReviews("kasir-1").getOrThrow())

        assertEquals(SyncStatus.SYNCED, database.transactionDao().getByLocalId(a.transactionLocalId)!!.syncStatus)
        assertEquals("tx-a", database.transactionDao().getByLocalId(a.transactionLocalId)!!.serverId)
        val dismissed = database.syncQueueDao().getLatestForEntity(b.transactionLocalId, SyncEntityType.TRANSACTION)!!
        assertEquals(SyncStatus.FAILED, dismissed.status)
        assertEquals(V1SyncEngine.REVIEW_DISMISSED_CODE, dismissed.lastErrorCode)
    }

    @Test
    fun terminalInactive202InReview_staysInReviewWithoutDeletingOrFailing() = runBlocking {
        val sessionId = openSession()
        respond("/api/v1/sync/cash-sessions/open", ok(201, """{"syncStatus":"CREATED","serverId":"sess-srv","sessionNumber":"SHF-1"}"""))
        engine.runOnce("kasir-1")
        now += 1_000
        val tx = checkout(sessionId)
        respond(
            "/api/v1/sync/checkouts",
            ok(202, """{"syncStatus":"IN_REVIEW","reviewId":"rev-ti-1","reasonCode":"TERMINAL_INACTIVE"}"""),
        )

        val run = engine.runOnce("kasir-1")
        assertEquals(1, run.inReview)
        assertEquals(0, run.failed)

        val queueRow = database.syncQueueDao().getLatestForEntity(tx.transactionLocalId, SyncEntityType.TRANSACTION)!!
        assertEquals(SyncStatus.IN_REVIEW, queueRow.status)
        assertEquals("rev-ti-1", queueRow.reviewId)
        assertEquals("TERMINAL_INACTIVE", queueRow.reviewReasonCode)
    }

    @Test
    fun customerQueuedAfterCheckoutByWallClock_isStillSentFirst() = runBlocking {
        val sessionId = openSession()
        now += 1_000
        checkout(sessionId)
        now -= 60_000 // jam dinding pembuatan pelanggan lebih awal/lambat dari jam transaksi
        LocalCustomerService(database, DEVICE, clockMillis = { now + 120_000 })
            .createOffline(CustomerCommand("Bu Ani", null, null, false, BigDecimal.ZERO, 0), "kasir-1")
        val ordered = database.syncQueueDao().getByStatus(SyncStatus.PENDING, 10).sortedWith(V1SyncEngine.SEND_ORDER)
        assertEquals(SyncEntityType.CUSTOMER, ordered.first().entityType)
    }

    private companion object {
        const val DEVICE = "android-test-device"
    }
}
