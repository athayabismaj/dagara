package id.dagara.app.data.sync

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.RoomTransactionHistoryCacheStore
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashExpensePage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.CheckoutPreview
import id.dagara.app.data.model.CheckoutPreviewCommand
import id.dagara.app.data.model.CheckoutReceipt
import id.dagara.app.data.model.CheckoutSubmitCommand
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.TransactionVoidResult
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.ApproverOptionDto
import id.dagara.app.data.remote.v1.CashierTransactionDto
import id.dagara.app.data.remote.v1.CheckoutPreviewDto
import id.dagara.app.data.remote.v1.CheckoutPreviewRequestDto
import id.dagara.app.data.remote.v1.CheckoutRequestDto
import id.dagara.app.data.remote.v1.CheckoutV1Api
import id.dagara.app.data.remote.v1.CreateManagerApprovalRequestDto
import id.dagara.app.data.remote.v1.ManagerApprovalDto
import id.dagara.app.data.remote.v1.ReceiptSequenceDto
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.v1.V1CheckoutRepository
import id.dagara.app.data.repository.RepositoryResult
import java.io.IOException
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TransactionHistoryDetailPrefetcherTest {
    private lateinit var database: TbTerminalDatabase
    private lateinit var cacheStore: RoomTransactionHistoryCacheStore
    private var nowMillis = 1_795_920_000_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        cacheStore = RoomTransactionHistoryCacheStore(
            database = database,
            ownerUserIdProvider = { "kasir-1" },
            clockMillis = { nowMillis },
            ioDispatcher = Dispatchers.Unconfined,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun prefetchRecentMissingDetails_capsAt100_runsSequentially_andSkipsSameStatusCachedDetails() = runBlocking {
        // Seed 110 recent summaries for kasir-1:
        // - srv-cached-same hasDetail=true with LUNAS (must be skipped)
        // - srv-cached-changed hasDetail=true with detailStatus=LUNAS, server summary status=REFUNDED (must be re-fetched)
        // - 108 others without detail (total candidates needing detail = 109, capped at 100!)
        val recentIso = Instant.ofEpochMilli(nowMillis - 60_000L)
            .atZone(ZoneId.of("Asia/Jakarta"))
            .toOffsetDateTime()
            .toString()
        val newerChangedIso = Instant.ofEpochMilli(nowMillis - 30_000L)
            .atZone(ZoneId.of("Asia/Jakarta"))
            .toOffsetDateTime()
            .toString()

        cacheStore.upsertDetail(detailDto("srv-cached-same", "LUNAS", recentIso))
        cacheStore.upsertDetail(detailDto("srv-cached-changed", "LUNAS", newerChangedIso))

        val summaries = mutableListOf(
            summaryDto("srv-cached-same", "LUNAS", recentIso),
            summaryDto("srv-cached-changed", "REFUNDED", newerChangedIso),
        )
        for (i in 1..108) {
            val missIso = Instant.ofEpochMilli(nowMillis - 60_000L - (i * 1_000L))
                .atZone(ZoneId.of("Asia/Jakarta"))
                .toOffsetDateTime()
                .toString()
            summaries += summaryDto("srv-miss-$i", "LUNAS", missIso)
        }

        val repo = FakePrefetchRepo(
            cacheStore = cacheStore,
            activeSessionId = "sess-active",
            summaries = summaries,
            perDetailDelayMs = 2L,
        )

        val prefetcher = TransactionHistoryDetailPrefetcher(
            cashReconciliationRepository = repo,
            cacheStore = cacheStore,
            ownerUserIdProvider = { "kasir-1" },
            isConnectedProvider = { true },
            clockMillis = { nowMillis },
            maxItemsPerRun = 100,
            delayBetweenRequestsMillis = 1L,
            delayFn = { delay(it) },
            ioDispatcher = Dispatchers.Unconfined,
        )

        val result = prefetcher.prefetchRecentMissingDetails()
        assertFalse(result.stoppedOffline)
        assertFalse(result.skippedBecauseRunning)
        assertEquals(100, result.attempted)
        assertEquals(100, result.succeeded)
        assertEquals(1, repo.maxConcurrentDetails.get())
        assertFalse("srv-cached-same" in repo.requestedDetailIds)
        assertTrue("srv-cached-changed" in repo.requestedDetailIds)
    }

    @Test
    fun prefetchRecentMissingDetails_stopsImmediatelyWhenOfflineMidRun() = runBlocking {
        val recentIso = Instant.ofEpochMilli(nowMillis - 60_000L)
            .atZone(ZoneId.of("Asia/Jakarta"))
            .toOffsetDateTime()
            .toString()
        val summaries = (1..10).map { summaryDto("srv-off-$it", "LUNAS", recentIso) }
        var connected = true
        val repo = FakePrefetchRepo(
            cacheStore = cacheStore,
            activeSessionId = null,
            summaries = summaries,
        )
        repo.onDetailRequested = { count ->
            if (count >= 3) {
                connected = false
            }
        }

        val prefetcher = TransactionHistoryDetailPrefetcher(
            cashReconciliationRepository = repo,
            cacheStore = cacheStore,
            ownerUserIdProvider = { "kasir-1" },
            isConnectedProvider = { connected },
            clockMillis = { nowMillis },
            delayBetweenRequestsMillis = 0L,
            ioDispatcher = Dispatchers.Unconfined,
        )

        val result = prefetcher.prefetchRecentMissingDetails()
        assertTrue(result.stoppedOffline)
        assertEquals(3, result.attempted)
        assertEquals(3, result.succeeded)
    }

    @Test
    fun prefetchRecentMissingDetails_stopsOnServerUnavailableError() = runBlocking {
        val recentIso = Instant.ofEpochMilli(nowMillis - 60_000L)
            .atZone(ZoneId.of("Asia/Jakarta"))
            .toOffsetDateTime()
            .toString()
        val summaries = (1..5).map { summaryDto("srv-unavail-$it", "LUNAS", recentIso) }
        val repo = FakePrefetchRepo(
            cacheStore = cacheStore,
            activeSessionId = null,
            summaries = summaries,
        )
        repo.failAfterCount = 2

        val prefetcher = TransactionHistoryDetailPrefetcher(
            cashReconciliationRepository = repo,
            cacheStore = cacheStore,
            ownerUserIdProvider = { "kasir-1" },
            isConnectedProvider = { true },
            clockMillis = { nowMillis },
            delayBetweenRequestsMillis = 0L,
            ioDispatcher = Dispatchers.Unconfined,
        )

        val result = prefetcher.prefetchRecentMissingDetails()
        assertTrue(result.stoppedOffline)
        assertEquals(2, result.attempted)
        assertEquals(1, result.succeeded)
    }

    @Test
    fun remoteCheckoutRepository_onlineSuccess_triggersSingleDetailFetchIntoCache() = runBlocking {
        val recentIso = Instant.ofEpochMilli(nowMillis)
            .atZone(ZoneId.of("Asia/Jakarta"))
            .toOffsetDateTime()
            .toString()
        val salesRepo = FakePrefetchRepo(
            cacheStore = cacheStore,
            activeSessionId = "sess-1",
            summaries = listOf(summaryDto("tx-online-1", "LUNAS", recentIso)),
        )
        val prefetcher = TransactionHistoryDetailPrefetcher(
            cashReconciliationRepository = salesRepo,
            cacheStore = cacheStore,
            ownerUserIdProvider = { "kasir-1" },
            isConnectedProvider = { true },
            clockMillis = { nowMillis },
            ioDispatcher = Dispatchers.Unconfined,
        )
        val checkoutRepo = V1CheckoutRepository(
            apiProvider = {
                object : CheckoutV1Api {
                    override suspend fun preview(request: CheckoutPreviewRequestDto): Response<ApiEnvelope<CheckoutPreviewDto>> = error("unused")
                    override suspend fun checkout(request: CheckoutRequestDto, deviceId: String): Response<ApiEnvelope<CashierTransactionDto>> =
                        Response.success(ApiEnvelope(CashierTransactionDto(id = "tx-online-1", receiptNumber = "TRX-09122026-01-001")))
                    override suspend fun receiptSequenceNext(deviceId: String, date: String?): Response<ApiEnvelope<ReceiptSequenceDto>> = error("unused")
                    override suspend fun listApprovers(): Response<ApiEnvelope<List<ApproverOptionDto>>> = error("unused")
                    override suspend fun createManagerApproval(request: CreateManagerApprovalRequestDto, deviceId: String): Response<ApiEnvelope<ManagerApprovalDto>> = error("unused")
                }
            },
            deviceIdProvider = { "android-test" },
            onOnlineCheckoutSuccess = { txId ->
                runBlocking { prefetcher.prefetchSingle(txId) }
            },
        )

        val result = checkoutRepo.submitCheckout(
            CheckoutSubmitCommand(
                idempotencyKey = "idem-1",
                customerId = null,
                items = emptyList(),
                paymentMethod = "tunai",
                amountPaid = "100000",
                receiptNumber = "TRX-09122026-01-001",
                receiptIssuedAt = "2026-12-09T10:00:00+07:00",
            )
        )
        assertTrue(result is RepositoryResult.Success)
        assertEquals(listOf("tx-online-1"), salesRepo.requestedDetailIds)
        val cached = database.cachedServerTransactionDao().getByOwnerAndServerId("kasir-1", "tx-online-1")
        assertTrue(cached?.hasDetail == true)
    }

    private fun summaryDto(id: String, status: String, createdAt: String) = CashTransaction(
        id = id,
        receiptId = "TRX-$id",
        sessionId = "sess-active",
        customerId = null,
        customerName = "Umum",
        cashierId = "kasir-1",
        paymentMethods = listOf("tunai"),
        type = "PENJUALAN",
        status = status,
        total = BigDecimal("100000"),
        paidAmount = BigDecimal("100000"),
        remainingAmount = BigDecimal.ZERO,
        createdAt = createdAt,
    )

    private fun detailDto(id: String, status: String, createdAt: String) = CashTransactionDetail(
        id = id,
        receiptId = "TRX-$id",
        sessionId = "sess-active",
        customerId = null,
        customerName = "Umum",
        userId = "kasir-1",
        paymentMethods = listOf("tunai"),
        type = "PENJUALAN",
        status = status,
        total = BigDecimal("100000"),
        paidAmount = BigDecimal("100000"),
        amountTendered = BigDecimal("100000"),
        changeAmount = BigDecimal.ZERO,
        createdAt = createdAt,
        items = listOf(
            CashTransactionItem(
                productId = "p1",
                productName = "Cat Tembok",
                unitId = "u1",
                unitName = "Pail",
                quantity = BigDecimal.ONE,
                priceAtTransaction = BigDecimal("100000"),
                subtotal = BigDecimal("100000"),
            )
        ),
    )

    private inner class FakePrefetchRepo(
        private val cacheStore: RoomTransactionHistoryCacheStore,
        private val activeSessionId: String?,
        private val summaries: List<CashTransaction>,
        private val perDetailDelayMs: Long = 0L,
    ) : CashReconciliationRepository {
        val activeConcurrent = AtomicInteger(0)
        val maxConcurrentDetails = AtomicInteger(0)
        val requestedDetailIds = mutableListOf<String>()
        var onDetailRequested: ((Int) -> Unit)? = null
        var failAfterCount: Int? = null

        override suspend fun getActiveSession(): RepositoryResult<CashSession?> {
            val session = activeSessionId?.let {
                CashSession(
                    id = it,
                    userId = "kasir-1",
                    openedAt = "2026-11-29T08:00:00+07:00",
                    closedAt = null,
                    openingCash = BigDecimal("100000"),
                    closingCash = null,
                    systemCash = null,
                    difference = null,
                    totalExpenses = BigDecimal.ZERO,
                    notes = null,
                    status = "OPEN",
                )
            }
            return RepositoryResult.Success(session)
        }

        override suspend fun getTransactions(
            page: Int,
            limit: Int,
            sessionId: String?,
            search: String?,
            receiptNumber: String?,
            cashierId: String?,
            customerId: String?,
            paymentMethod: String?,
            status: String?,
            startDate: String?,
            endDate: String?,
        ): RepositoryResult<CashTransactionPage> {
            cacheStore.upsertSummaries(summaries)
            return RepositoryResult.Success(CashTransactionPage(summaries, summaries.size.toLong(), 1, limit, 1))
        }

        override suspend fun getTransactionById(id: String): RepositoryResult<CashTransactionDetail> {
            val current = activeConcurrent.incrementAndGet()
            maxConcurrentDetails.updateAndGet { prev -> maxOf(prev, current) }
            try {
                if (perDetailDelayMs > 0L) delay(perDetailDelayMs)
                requestedDetailIds += id
                onDetailRequested?.invoke(requestedDetailIds.size)
                val failLimit = failAfterCount
                if (failLimit != null && requestedDetailIds.size >= failLimit) {
                    return RepositoryResult.Exception(IOException("Connection lost"))
                }
                val matchingStatus = summaries.firstOrNull { it.id == id }?.status ?: "LUNAS"
                val detail = detailDto(id, matchingStatus, "2026-11-29T09:00:00+07:00")
                cacheStore.upsertDetail(detail)
                return RepositoryResult.Success(detail)
            } finally {
                activeConcurrent.decrementAndGet()
            }
        }

        override suspend fun getSessions(page: Int, limit: Int, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashSessionPage> = error("unused")
        override suspend fun getSessionById(id: String): RepositoryResult<CashSession> = error("unused")
        override suspend fun openSession(startingCash: BigDecimal): RepositoryResult<CashSession> = error("unused")
        override suspend fun closeSession(endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = error("unused")
        override suspend fun forceCloseSession(sessionId: String, endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = error("unused")
        override suspend fun voidTransaction(id: String, reason: String, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionVoidResult> = error("unused")
        override suspend fun refundTransaction(id: String, reason: String, disposition: RefundDisposition, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionRefundResult> = error("unused")
        override suspend fun addExpense(amount: BigDecimal, description: String): RepositoryResult<CashExpense> = error("unused")
        override suspend fun getExpenses(sessionId: String): RepositoryResult<List<CashExpense>> = error("unused")
        override suspend fun getExpenseHistory(page: Int, limit: Int, sessionId: String?, startDate: String?, endDate: String?): RepositoryResult<CashExpensePage> = error("unused")
        override suspend fun payTransactionDebt(transactionId: String, amount: BigDecimal, method: String, idempotencyKey: String?): RepositoryResult<CashTransactionDetail> = error("unused")
    }
}
