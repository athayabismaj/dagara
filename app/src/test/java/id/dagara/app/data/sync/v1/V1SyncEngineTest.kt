package id.dagara.app.data.sync.v1

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.cashexpense.LocalCashExpenseService
import id.dagara.app.data.local.cashsession.LocalCashSessionResult
import id.dagara.app.data.local.cashsession.LocalCashSessionService
import id.dagara.app.data.local.checkout.LocalCheckoutCommand
import id.dagara.app.data.local.checkout.LocalCheckoutItemCommand
import id.dagara.app.data.local.checkout.LocalCheckoutResult
import id.dagara.app.data.local.checkout.LocalCheckoutService
import id.dagara.app.data.local.customer.LocalCustomerService
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.remote.v1.SyncV1Api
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
import okhttp3.mockwebserver.SocketPolicy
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
    fun itemError_marksFailed_andIsNeverDeleted() = runBlocking {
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
        assertTrue(
            "kode masalah hanya ada di log",
            org.robolectric.shadows.ShadowLog.getLogsForTag(V1SyncEngine.LOG_TAG).any { "OFFLINE_STOCK_CONFLICT" in it.msg },
        )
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
        assertEquals(SyncStatus.DISMISSED, dismissed.status)
        assertEquals(SyncStatus.DISMISSED, database.transactionDao().getByLocalId(b.transactionLocalId)!!.syncStatus)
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

    // region kegagalan lama dikirim ulang otomatis satu kali

    private suspend fun failedByOldVersion(httpStatus: Int = 400, code: String = "VALIDATION_ERROR"): SyncQueueEntity {
        val sessionId = syncedShift()
        checkout(sessionId)
        val item = database.syncQueueDao().getByStatus(SyncStatus.PENDING, 10).single()
            .copy(status = SyncStatus.FAILED, httpStatus = httpStatus, lastErrorCode = code)
        database.syncQueueDao().update(item)
        requests.clear()
        requestBodies.clear()
        return item
    }

    @Test
    fun oldRejectedSale_isResentOnce_withTheSameContent_andReachesTheOwner() = runBlocking {
        val old = failedByOldVersion()
        respond("/api/v1/sync/checkouts", ok(202, """{"syncStatus":"IN_REVIEW","reviewId":"rev-1","reasonCode":"OFFLINE_CONTENT_REJECTED"}"""))

        assertEquals(1, engine.runOnce("kasir-1").inReview)

        assertEquals(listOf(old.payloadJson), requestBodies)
        assertEquals("OFFLINE_CONTENT_REJECTED", database.syncQueueDao().getById(old.id)!!.reviewReasonCode)
    }

    @Test
    fun oldRejectedSale_refusedAgain_isNotResentAutomatically_evenAfterRestart() = runBlocking {
        val old = failedByOldVersion(httpStatus = 422, code = "UNPROCESSABLE_ENTITY")
        respond("/api/v1/sync/checkouts", err(413, "PAYLOAD_TOO_LARGE"))
        engine.runOnce("kasir-1")

        val reopened = V1SyncEngine(database, { error("tidak boleh mengirim") }, deviceId = DEVICE, clockMillis = { now })
        assertEquals(0, reopened.runOnce("kasir-1").failed)
        assertEquals(1, requests.size)
        assertEquals(SyncStatus.FAILED, database.syncQueueDao().getById(old.id)!!.status)

        // Kasir tetap boleh mengirimnya sendiri.
        engine.runOnce("kasir-1", includeFailed = true)
        assertEquals(2, requests.size)
    }

    @Test
    fun lostConnection_doesNotUseUpTheAutomaticResend() = runBlocking {
        val old = failedByOldVersion()
        respond(
            "/api/v1/sync/checkouts",
            MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START),
            MockResponse().setResponseCode(503),
            serverError,
            saleOk,
        )
        repeat(3) {
            engine.runOnce("kasir-1")
            val waiting = database.syncQueueDao().getById(old.id)!!
            assertEquals(SyncStatus.PENDING, waiting.status)
            now = waiting.nextAttemptAt
        }

        assertEquals(1, engine.runOnce("kasir-1").synced)
        assertEquals(1, requestBodies.filter(String::isNotEmpty).toSet().size)
    }

    @Test
    fun otherOldFailures_areNotResentAutomatically() = runBlocking {
        failedByOldVersion(httpStatus = 403, code = "TERMINAL_NOT_REGISTERED")
        engine.runOnce("kasir-1")
        assertTrue(requests.isEmpty())
    }

    // endregion

    // region satu item bermasalah tidak menahan item lain

    private val openOk get() = ok(201, """{"syncStatus":"CREATED","serverId":"sess-srv","sessionNumber":"SHF-1"}""")
    private val saleOk get() = ok(201, """{"syncStatus":"CREATED","serverId":"tx-ok","receiptNumber":"TRX-OK"}""")
    private val serverError get() = err(500, "INTERNAL_ERROR")

    private suspend fun queueOf(type: SyncEntityType, entityLocalId: Long) =
        database.syncQueueDao().getLatestForEntity(entityLocalId, type)!!

    private suspend fun syncedShift(): Long {
        val sessionId = openSession()
        respond("/api/v1/sync/cash-sessions/open", openOk)
        assertEquals(1, engine.runOnce("kasir-1").synced)
        now += 1_000
        return sessionId
    }

    @Test
    fun saleThatKeepsFailing_doesNotStopOtherSales_andWaitsLongerEachTime() = runBlocking {
        val sessionId = syncedShift()
        val broken = checkout(sessionId)
        now += 1_000
        val healthy = checkout(sessionId)
        respond("/api/v1/sync/checkouts", serverError, saleOk)

        val run = engine.runOnce("kasir-1")

        assertNull(run.transient)
        assertEquals(1, run.synced)
        assertEquals(SyncStatus.SYNCED, queueOf(SyncEntityType.TRANSACTION, healthy.transactionLocalId).status)

        respond("/api/v1/sync/checkouts", serverError)
        val delays = mutableListOf(queueOf(SyncEntityType.TRANSACTION, broken.transactionLocalId).nextAttemptAt - now)
        repeat(12) {
            now = queueOf(SyncEntityType.TRANSACTION, broken.transactionLocalId).nextAttemptAt
            engine.runOnce("kasir-1")
            delays += queueOf(SyncEntityType.TRANSACTION, broken.transactionLocalId).nextAttemptAt - now
        }
        assertEquals(30_000L, delays.first())
        assertEquals(delays.sorted(), delays)
        assertEquals(6 * 60 * 60_000L, delays.last())
        assertEquals(SyncStatus.PENDING, queueOf(SyncEntityType.TRANSACTION, broken.transactionLocalId).status)
    }

    @Test
    fun threeHealthySalesFailingInARow_meansServerTrouble_andStopsTheRun() = runBlocking {
        val sessionId = syncedShift()
        repeat(5) { checkout(sessionId); now += 1_000 }
        respond("/api/v1/sync/checkouts", serverError)
        requests.clear()

        val run = engine.runOnce("kasir-1")

        assertEquals("INTERNAL_ERROR", run.transient?.code)
        assertEquals(3, requests.size)
    }

    @Test
    fun unreadableResponse_isAnItemProblem_notAConnectionProblem() = runBlocking {
        val sessionId = syncedShift()
        checkout(sessionId)
        now += 1_000
        checkout(sessionId)
        respond("/api/v1/sync/checkouts", MockResponse().setResponseCode(200).setBody("<html>"), saleOk)

        val run = engine.runOnce("kasir-1")

        assertNull(run.transient)
        assertEquals(1, run.synced)
        assertEquals(1, run.deferred)
    }

    @Test
    fun whileShiftOpeningWaits_itsSalesAndClosingAreNotSent() = runBlocking {
        val sessionId = openSession()
        now += 1_000
        checkout(sessionId)
        now += 1_000
        expenseService.addLocalExpense(sessionId, BigDecimal("5000"), "Bensin")
        now += 1_000
        sessionService.closeLocalSession(sessionId, BigDecimal("115000"))
        respond("/api/v1/sync/cash-sessions/open", serverError)

        engine.runOnce("kasir-1")
        // Jeda pembukaan belum habis: isi shift tetap menunggu, bukan mendahului.
        engine.runOnce("kasir-1")

        assertEquals(listOf("/api/v1/sync/cash-sessions/open"), pathsSent())
    }

    @Test
    fun saleOfNewCustomer_waitsForThatCustomer_whileOtherSalesContinue() = runBlocking {
        val customer = LocalCustomerService(database, DEVICE, clockMillis = { now })
            .createOffline(CustomerCommand("Pak Budi", null, null, false, BigDecimal.ZERO, 0), "kasir-1")
        val customerLocalId = database.customerDao().getByClientGeneratedId(customer.id)!!.localId
        respond("/api/v1/customers", serverError)
        val sessionId = syncedShift()
        val waiting = checkout(sessionId, customerLocalId, method = "hutang")
        now += 1_000
        val other = checkout(sessionId)
        respond("/api/v1/sync/checkouts", saleOk)

        engine.runOnce("kasir-1")

        assertEquals(SyncStatus.SYNCED, queueOf(SyncEntityType.TRANSACTION, other.transactionLocalId).status)
        val held = queueOf(SyncEntityType.TRANSACTION, waiting.transactionLocalId)
        assertEquals(SyncStatus.PENDING, held.status)
        assertEquals(0, held.retryCount)

        respond("/api/v1/customers", ok(201, """{"id":"cust-srv","code":"CUS-1","name":"Pak Budi"}"""))
        now = queueOf(SyncEntityType.CUSTOMER, customerLocalId).nextAttemptAt
        assertEquals(2, engine.runOnce("kasir-1").synced)
    }

    @Test
    fun closingShift_waitsForItsSales_butNotForever() = runBlocking {
        val sessionId = syncedShift()
        val broken = checkout(sessionId)
        now += 1_000
        sessionService.closeLocalSession(sessionId, BigDecimal("120000"))
        respond("/api/v1/sync/checkouts", serverError)
        respond("/api/v1/sync/cash-sessions/close", openOk)

        repeat(4) {
            engine.runOnce("kasir-1")
            assertFalse(pathsSent().contains("/api/v1/sync/cash-sessions/close"))
            now = queueOf(SyncEntityType.TRANSACTION, broken.transactionLocalId).nextAttemptAt
        }
        engine.runOnce("kasir-1")
        assertTrue(pathsSent().contains("/api/v1/sync/cash-sessions/close"))
        assertEquals(SyncStatus.PENDING, queueOf(SyncEntityType.TRANSACTION, broken.transactionLocalId).status)
    }

    @Test
    fun manualSync_skipsTheDelay_unlessServerAskedToWait() = runBlocking {
        openSession()
        respond("/api/v1/sync/cash-sessions/open", serverError)
        engine.runOnce("kasir-1")
        engine.runOnce("kasir-1", includeFailed = true)
        assertEquals(2, requests.size)

        respond("/api/v1/sync/cash-sessions/open", err(429, "RATE_LIMITED").setHeader("Retry-After", "120"))
        engine.runOnce("kasir-1", includeFailed = true)
        engine.runOnce("kasir-1", includeFailed = true)
        assertEquals(3, requests.size)
    }

    @Test
    fun closingOldShift_releasesTheNextOpening_withoutWaitingItsFullDelay() = runBlocking {
        val first = syncedShift()
        sessionService.closeLocalSession(first, BigDecimal("100000"))
        now += 1_000
        val second = openSession()
        respond("/api/v1/sync/cash-sessions/close", serverError)
        respond("/api/v1/sync/cash-sessions/open", err(409, "ACTIVE_CASH_SESSION_EXISTS"))
        engine.runOnce("kasir-1")
        val waiting = database.syncQueueDao().getLatestForEntityAndOperation(second, SyncEntityType.CASH_SESSION, SyncOperation.CREATE)!!
        database.syncQueueDao().update(waiting.copy(nextAttemptAt = now + 60 * 60_000L))

        respond("/api/v1/sync/cash-sessions/close", openOk)
        now += 30_000
        val run = engine.runOnce("kasir-1")

        assertEquals(1, run.synced)
        assertEquals(now + 1_000L, run.nextAttemptAtMillis)
    }

    @Test
    fun saleTheOwnerRefused_isNeverSentAgain_evenFromOlderAppVersion() = runBlocking {
        val sessionId = syncedShift()
        val refused = checkout(sessionId)
        val row = queueOf(SyncEntityType.TRANSACTION, refused.transactionLocalId)
        database.syncQueueDao().update(row.copy(status = SyncStatus.FAILED, lastErrorCode = V1SyncEngine.REVIEW_DISMISSED_CODE))
        requests.clear()

        engine.runOnce("kasir-1", includeFailed = true)

        assertEquals(0, requests.size)
        val settled = queueOf(SyncEntityType.TRANSACTION, refused.transactionLocalId)
        assertEquals(SyncStatus.DISMISSED, settled.status)
        assertFalse(settled.status.isUnsent)
        assertNotNull(database.transactionDao().getByLocalId(refused.transactionLocalId))
        assertEquals(0, database.transactionDao().countAllUnsyncedForUser("kasir-1"))
    }

    // endregion

    // region pelanggan kontraktor buatan kasir (server: 403 FORBIDDEN, sebelum apa pun disimpan)

    private suspend fun offlineContractor(creditLimit: BigDecimal = BigDecimal.ZERO) =
        LocalCustomerService(database, DEVICE, clockMillis = { now })
            .createOffline(CustomerCommand("Pak Mandor", "0812", "Jl. Proyek", true, creditLimit, 14), "kasir-1")

    private fun body(index: Int) = Json.parseToJsonElement(requestBodies[index]).jsonObject

    @Test
    fun contractorRefusedForCashier_isResentOnceAsGeneralCustomer_andItsSaleKeepsPaidPrices() = runBlocking {
        val customer = offlineContractor(creditLimit = BigDecimal("500000"))
        now += 1_000
        val sessionId = openSession()
        now += 1_000
        val localId = database.customerDao().getByClientGeneratedId(customer.id)!!.localId
        val sale = checkout(sessionId, localId)
        val before = database.syncQueueDao().getByStatus(SyncStatus.PENDING, 10)
        val frozenSale = before.single { it.entityType == SyncEntityType.TRANSACTION }.payloadJson
        val frozenCustomer = before.single { it.entityType == SyncEntityType.CUSTOMER }.payloadJson
        respond(
            "/api/v1/customers",
            err(403, "FORBIDDEN"),
            ok(201, """{"id":"cust-srv","code":"CUS-0010","name":"Pak Mandor"}"""),
        )
        respond("/api/v1/sync/cash-sessions/open", ok(201, """{"syncStatus":"CREATED","serverId":"sess-srv","sessionNumber":"SHF-1"}"""))
        respond("/api/v1/sync/checkouts", ok(202, """{"syncStatus":"IN_REVIEW","reviewId":"rev-1","reasonCode":"OFFLINE_PRICE_CONFLICT"}"""))

        val run = engine.runOnce("kasir-1")

        assertEquals(0, run.failed)
        assertEquals(2, run.synced)
        assertEquals(1, run.inReview)
        // Kiriman kedua: identitas sama (tanpa pelanggan ganda), hanya hak khusus yang dilepas.
        assertEquals("true", body(0)["isContractor"]!!.jsonPrimitive.content)
        assertEquals("false", body(1)["isContractor"]!!.jsonPrimitive.content)
        assertFalse(body(1).containsKey("creditLimit"))
        assertEquals(body(0) - "isContractor" - "creditLimit", body(1) - "isContractor" - "creditLimit")
        // Payload yang dibekukan tidak berubah, harga transaksi terkirim apa adanya.
        val queued = database.syncQueueDao().getLatestForEntity(localId, SyncEntityType.CUSTOMER)!!
        assertEquals(SyncStatus.SYNCED, queued.status)
        assertEquals(frozenCustomer, queued.payloadJson)
        assertEquals(frozenSale, requestBodies.last())
        assertEquals(SyncStatus.IN_REVIEW, database.transactionDao().getByLocalId(sale.transactionLocalId)!!.syncStatus)
        // HP ini mengikuti server supaya penjualan berikutnya tidak memakai harga kontraktor lagi.
        val saved = database.customerDao().getByLocalId(localId)!!
        assertEquals("cust-srv", saved.serverId)
        assertFalse(saved.isContractor)
        assertFalse(saved.creditAllowed)
        assertEquals(0, saved.creditLimit.toBigDecimal().signum())
        assertEquals(14, saved.paymentTermDays)
    }

    @Test
    fun contractorAlreadyStuckFromOlderVersion_isPickedUpAutomatically_withoutDuplicate() = runBlocking {
        val customer = offlineContractor()
        val localId = database.customerDao().getByClientGeneratedId(customer.id)!!.localId
        val stuck = database.syncQueueDao().getLatestForEntity(localId, SyncEntityType.CUSTOMER)!!
        database.syncQueueDao().update(stuck.copy(status = SyncStatus.FAILED, lastErrorCode = "FORBIDDEN", httpStatus = 403))
        // Server ternyata sudah punya pelanggan ini dari kiriman sebelumnya: 200 = data yang sama.
        respond("/api/v1/customers", err(403, "FORBIDDEN"), ok(200, """{"id":"cust-srv","code":"CUS-0010","name":"Pak Mandor"}"""))

        val run = engine.runOnce("kasir-1", includeFailed = false)

        assertEquals(1, run.synced)
        assertEquals(customer.id, body(1)["clientGeneratedId"]!!.jsonPrimitive.content)
        assertEquals("cust-srv", database.customerDao().getByLocalId(localId)!!.serverId)
        engine.runOnce("kasir-1")
        assertEquals(2, requests.size)
    }

    @Test
    fun contractorStillRefused_staysFailed_andIsNotRetriedForever() = runBlocking {
        offlineContractor()
        respond("/api/v1/customers", err(403, "FORBIDDEN"))

        assertEquals(1, engine.runOnce("kasir-1").failed)
        engine.runOnce("kasir-1")

        assertEquals(2, requests.size)
        val item = database.syncQueueDao().getByStatus(SyncStatus.FAILED, 10).single()
        assertEquals("FORBIDDEN", item.lastErrorCode)
        assertTrue(database.customerDao().getByLocalId(item.entityLocalId)!!.isContractor)
    }

    @Test
    fun contractorAcceptedByServer_orRefusedForAnotherReason_isNeverDowngraded() = runBlocking {
        offlineContractor()
        respond("/api/v1/customers", err(403, "TERMINAL_NOT_REGISTERED"))
        assertEquals(1, engine.runOnce("kasir-1").failed)
        assertEquals(1, requests.size)

        respond("/api/v1/customers", ok(201, """{"id":"cust-srv","code":"CUS-0010","name":"Pak Mandor"}"""))
        assertEquals(1, engine.runOnce("kasir-1", includeFailed = true).synced)
        assertEquals("true", body(1)["isContractor"]!!.jsonPrimitive.content)
        assertTrue(database.customerDao().getByClientGeneratedId(body(1)["clientGeneratedId"]!!.jsonPrimitive.content)!!.isContractor)
    }

    @Test
    fun generalCustomerRefused_isNotResent() = runBlocking {
        LocalCustomerService(database, DEVICE, clockMillis = { now })
            .createOffline(CustomerCommand("Bu Ani", null, null, false, BigDecimal.ZERO, 0), "kasir-1")
        respond("/api/v1/customers", err(403, "FORBIDDEN"))
        assertEquals(1, engine.runOnce("kasir-1").failed)
        engine.runOnce("kasir-1")
        assertEquals(1, requests.size)
    }

    // endregion

    private companion object {
        const val DEVICE = "android-test-device"
    }
}
