package id.dagara.app.ui.cashier.transactions

import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashExpensePage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.TransactionVoidResult
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.NetworkModule
import id.dagara.app.data.remote.v1.CashSessionDto
import id.dagara.app.data.remote.v1.CashSessionV1Api
import id.dagara.app.data.remote.v1.TransactionV1Api
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.IdempotencyKeyLedger
import id.dagara.app.data.repository.v1.V1CashReconciliationRepository
import id.dagara.app.ui.salestransactions.SalesSortOrder
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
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
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@OptIn(ExperimentalCoroutinesApi::class)
class CashierTransactionHistoryFilterAndPaginationTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun allPresetsAndCustomRangesSendExactHttpQueryParamsInBusinessTimezone() = runTest(dispatcher) {
        val server = MockWebServer()
        server.start()
        try {
            val repository = createMockWebServerRepository(server)
            // 2026-12-13T16:30:00Z == 2026-12-13 23:30 WIB, tetapi sudah 2026-12-14 00:30 WITA (Asia/Makassar).
            val witaZone = ZoneId.of("Asia/Makassar")
            val clockInstant = Instant.parse("2026-12-13T16:30:00Z").toEpochMilli()

            // Initial load ("Hari ini") + 5 preset/filter reloads, masing-masing 1 request getTransactions (activeSession 404 -> no extra call).
            repeat(8) {
                server.enqueue(emptySuccessPageResponse(page = 1, limit = 50, total = 0, totalPages = 0))
            }

            val viewModel = CashierTransactionHistoryViewModel(
                repository = repository,
                clockMillis = { clockInstant },
                businessZoneProvider = { witaZone },
            )
            awaitLoaded(viewModel, testScheduler)

            val todayReq = takeNextTransactionListRequest(server)
            assertEquals("1", todayReq.requestUrl?.queryParameter("page"))
            assertEquals("50", todayReq.requestUrl?.queryParameter("limit"))
            assertEquals("2026-12-14", todayReq.requestUrl?.queryParameter("startDate"))
            assertEquals("2026-12-14", todayReq.requestUrl?.queryParameter("endDate"))
            assertNull(todayReq.requestUrl?.queryParameter("cashierId"))

            // Preset 7 hari
            viewModel.setDatePreset("7 hari")
            awaitLoaded(viewModel, testScheduler)
            val sevenDaysReq = takeNextTransactionListRequest(server)
            assertEquals("1", sevenDaysReq.requestUrl?.queryParameter("page"))
            assertEquals("50", sevenDaysReq.requestUrl?.queryParameter("limit"))
            assertEquals("2026-12-08", sevenDaysReq.requestUrl?.queryParameter("startDate"))
            assertEquals("2026-12-14", sevenDaysReq.requestUrl?.queryParameter("endDate"))

            // Preset 30 hari
            viewModel.setDatePreset("30 hari")
            awaitLoaded(viewModel, testScheduler)
            val thirtyDaysReq = takeNextTransactionListRequest(server)
            assertEquals("1", thirtyDaysReq.requestUrl?.queryParameter("page"))
            assertEquals("50", thirtyDaysReq.requestUrl?.queryParameter("limit"))
            assertEquals("2026-11-15", thirtyDaysReq.requestUrl?.queryParameter("startDate"))
            assertEquals("2026-12-14", thirtyDaysReq.requestUrl?.queryParameter("endDate"))

            // Preset Semua: wajib tanpa startDate / endDate
            viewModel.setDatePreset("Semua")
            awaitLoaded(viewModel, testScheduler)
            val allReq = takeNextTransactionListRequest(server)
            assertEquals("1", allReq.requestUrl?.queryParameter("page"))
            assertEquals("50", allReq.requestUrl?.queryParameter("limit"))
            assertNull(allReq.requestUrl?.queryParameter("startDate"))
            assertNull(allReq.requestUrl?.queryParameter("endDate"))

            // Rentang kustom terbalik -> dinormalisasi startDate <= endDate, dan Hutang memetakan paymentMethod=TEMPO tanpa status=UNPAID.
            viewModel.applyFilters(
                status = "Semua",
                paymentMethod = "hutang",
                startDateStr = "2026-12-05",
                endDateStr = "2026-11-20",
                preset = "Kustom",
            )
            awaitLoaded(viewModel, testScheduler)
            val customDebtReq = takeNextTransactionListRequest(server)
            assertEquals("1", customDebtReq.requestUrl?.queryParameter("page"))
            assertEquals("2026-11-20", customDebtReq.requestUrl?.queryParameter("startDate"))
            assertEquals("2026-12-05", customDebtReq.requestUrl?.queryParameter("endDate"))
            assertNull(customDebtReq.requestUrl?.queryParameter("status"))
            assertEquals("TEMPO", customDebtReq.requestUrl?.queryParameter("paymentMethod"))
            assertEquals("true", customDebtReq.requestUrl?.queryParameter("includeSummary"))
            assertEquals("newest", customDebtReq.requestUrl?.queryParameter("sort"))

            // Payment method QRIS, TRANSFER, CASH
            viewModel.updatePaymentMethodFilter("qris")
            awaitLoaded(viewModel, testScheduler)
            val qrisReq = takeNextTransactionListRequest(server)
            assertEquals("QRIS", qrisReq.requestUrl?.queryParameter("paymentMethod"))

            viewModel.updatePaymentMethodFilter("transfer")
            awaitLoaded(viewModel, testScheduler)
            val transferReq = takeNextTransactionListRequest(server)
            assertEquals("TRANSFER", transferReq.requestUrl?.queryParameter("paymentMethod"))

            viewModel.updatePaymentMethodFilter("cash")
            awaitLoaded(viewModel, testScheduler)
            val cashReq = takeNextTransactionListRequest(server)
            assertEquals("CASH", cashReq.requestUrl?.queryParameter("paymentMethod"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun paginationFetchesNextPageWithinLimitAndPreservesStateOnPageTwoFailure() = runTest(dispatcher) {
        val server = MockWebServer()
        server.start()
        try {
            val repository = createMockWebServerRepository(server)

            // Initial "Hari ini" -> empty, lalu pindah ke "Semua" page 1 (50 items of 75, totalPages=2)
            server.enqueue(emptySuccessPageResponse(page = 1, limit = 50, total = 0, totalPages = 0))
            server.enqueue(successPageResponse(page = 1, limit = 50, total = 75, totalPages = 2, count = 50, idPrefix = "p1-"))
            // Page 2 gagal HTTP 500 terlebih dahulu
            server.enqueue(
                MockResponse()
                    .setResponseCode(500)
                    .setBody("""{"error":{"code":"INTERNAL_ERROR","message":"Database sementara sibuk"}}""")
            )
            // Retry page 2 berhasil (25 items)
            server.enqueue(successPageResponse(page = 2, limit = 50, total = 75, totalPages = 2, count = 25, idPrefix = "p2-"))

            val viewModel = CashierTransactionHistoryViewModel(repository = repository)
            awaitLoaded(viewModel, testScheduler)

            viewModel.setDatePreset("Semua")
            awaitLoaded(viewModel, testScheduler)

            assertEquals(1, viewModel.uiState.value.page)
            assertEquals(2, viewModel.uiState.value.totalPages)
            assertEquals(50, viewModel.uiState.value.transactions.size)
            assertEquals(75L, viewModel.uiState.value.total)

            // Gagal di page 2: page tetap 1, data page 1 tetap aman, errorMessage tampil
            viewModel.nextPage()
            awaitLoaded(viewModel, testScheduler)

            assertEquals(1, viewModel.uiState.value.page)
            assertEquals(50, viewModel.uiState.value.transactions.size)
            assertEquals(
                "Server sedang mengalami gangguan. Silakan coba beberapa saat lagi.",
                viewModel.uiState.value.errorMessage,
            )

            // Retry nextPage() sukses ke page 2
            viewModel.nextPage()
            awaitLoaded(viewModel, testScheduler)

            assertEquals(2, viewModel.uiState.value.page)
            assertEquals(2, viewModel.uiState.value.totalPages)
            assertEquals(25, viewModel.uiState.value.transactions.size)
            assertNull(viewModel.uiState.value.errorMessage)

            val allRequests = takeAllRequests(server)
            val listRequests = allRequests.filter { it.requestUrl?.encodedPath == "/api/v1/sales/transactions" }
            assertEquals(4, listRequests.size)
            val page2Url = listRequests[3].requestUrl!!
            assertEquals("2", page2Url.queryParameter("page"))
            assertTrue((page2Url.queryParameter("limit")?.toIntOrNull() ?: 999) <= 100)
            assertNull(page2Url.queryParameter("startDate"))
            assertNull(page2Url.queryParameter("endDate"))

            // Di page terakhir, nextPage() tidak mengirim request tambahan
            val countBeforeEndNoOp = server.requestCount
            viewModel.nextPage()
            advanceUntilIdle()
            assertEquals(countBeforeEndNoOp, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun filterChangeCancelsStaleRequestResetsToPageOneAndSurfacesServerErrors() = runTest(dispatcher) {
        val pageOneDeferred = CompletableDeferred<RepositoryResult<CashTransactionPage>>()
        val allPresetDeferred = CompletableDeferred<RepositoryResult<CashTransactionPage>>()
        val calls = mutableListOf<String>()
        var failNextWithError: RepositoryResult.Error? = null

        val repo = Proxy.newProxyInstance(
            CashReconciliationRepository::class.java.classLoader,
            arrayOf(CashReconciliationRepository::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getActiveSession" -> RepositoryResult.Success<CashSession?>(null)
                "getTransactions" -> {
                    val page = args?.get(0) as Int
                    val startDate = args?.get(9) as String?
                    val endDate = args?.get(10) as String?
                    val sig = "p=$page,start=$startDate,end=$endDate"
                    calls.add(sig)
                    val customErr = failNextWithError
                    if (customErr != null) {
                        failNextWithError = null
                        customErr
                    } else if (startDate == null && endDate == null) {
                        allPresetDeferred
                    } else {
                        pageOneDeferred
                    }
                }
                else -> throw AssertionError("Unexpected method ${method.name}")
            }
        }

        // Gunakan suspend wrapper agar CompletableDeferred bisa ditunggu tanpa mengubah interface repo
        val suspendingRepo = object : CashReconciliationRepository by (repo as CashReconciliationRepository) {
            override suspend fun getActiveSession(): RepositoryResult<CashSession?> =
                RepositoryResult.Success(null)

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
                flags: List<String>?,
                sort: String?,
                includeSummary: Boolean,
            ): RepositoryResult<CashTransactionPage> = getTransactions(
                page = page,
                limit = limit,
                sessionId = sessionId,
                search = search,
                receiptNumber = receiptNumber,
                cashierId = cashierId,
                customerId = customerId,
                paymentMethod = paymentMethod,
                status = status,
                startDate = startDate,
                endDate = endDate,
            )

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
                calls.add("p=$page,start=$startDate,end=$endDate")
                failNextWithError?.let { err ->
                    failNextWithError = null
                    return err
                }
                return if (startDate == null && endDate == null) {
                    allPresetDeferred.await()
                } else {
                    pageOneDeferred.await()
                }
            }
        }

        val viewModel = CashierTransactionHistoryViewModel(repository = suspendingRepo)
        runCurrent()

        // Saat initial "Hari ini" masih menggantung, user langsung ganti ke "Semua"
        viewModel.setDatePreset("Semua")
        runCurrent()

        // Preset "Semua" selesai duluan dengan 2 transaksi
        allPresetDeferred.complete(
            RepositoryResult.Success(
                CashTransactionPage(
                    data = listOf(sampleCashTx("tx-all-1"), sampleCashTx("tx-all-2")),
                    total = 2,
                    page = 1,
                    limit = 50,
                    totalPages = 1,
                )
            )
        )
        runCurrent()

        // Request lama ("Hari ini") baru selesai belakangan dengan 0 data -> tidak boleh menimpa "Semua"
        pageOneDeferred.complete(
            RepositoryResult.Success(
                CashTransactionPage(data = emptyList(), total = 0, page = 1, limit = 50, totalPages = 1)
            )
        )
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.transactions.size)
        assertEquals(listOf("tx-all-1", "tx-all-2"), viewModel.uiState.value.transactions.map { it.id })
        assertNull(viewModel.uiState.value.errorMessage)

        // Perubahan filter yang ditolak server harus reset ke page 1, membersihkan daftar lama, dan tampilkan error server
        failNextWithError = RepositoryResult.Error(
            code = "VALIDATION_ERROR",
            message = "paymentMethod harus CASH, TRANSFER, atau QRIS",
        )
        viewModel.updateStatusFilter("PAID")
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.page)
        assertTrue(viewModel.uiState.value.transactions.isEmpty())
        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals("paymentMethod harus CASH, TRANSFER, atau QRIS", viewModel.uiState.value.errorMessage)
        assertTrue(calls.last().startsWith("p=1,"))
    }

    @Test
    fun liveBackendJsonShapeDeserializesCleanlyAndOwnerCashierParityHolds() = runTest(dispatcher) {
        val server = MockWebServer()
        server.start()
        try {
            val kasirUserId = "01a26eb6-0f00-7750-89ad-4ef71f26b404"
            val liveEnvelopeBody = """
                {
                  "data": [
                    {
                      "id": "01a26eb6-308a-7229-ae03-070dc039a424",
                      "outletId": "01a26eb6-0c0b-7dfb-9238-b09bcba4ce12",
                      "outletName": "Terminal Barokah Jaya",
                      "terminalId": "01a26eb6-0f0c-7db6-ad0f-5962cc03da3e",
                      "terminalCode": "01",
                      "cashSessionId": "01a26eb6-305c-7f65-8f5f-dab492d5e57b",
                      "receiptNumber": "TRX-13122026-01-002",
                      "cashierUserId": "$kasirUserId",
                      "cashierName": "Budi Santoso",
                      "customerId": null,
                      "customerName": null,
                      "status": "PAID",
                      "paymentType": "PAID",
                      "paymentMethods": ["QRIS"],
                      "priceTierBasis": "RETAIL",
                      "grossSubtotal": 5616000,
                      "totalDiscount": 0,
                      "taxAmount": 617760,
                      "roundingAmount": 0,
                      "total": 6233760,
                      "paidAmount": 6233760,
                      "remainingAmount": 0,
                      "dueDate": null,
                      "occurredAt": "2026-12-13T03:20:00Z",
                      "finalizedAt": null,
                      "quotationId": null,
                      "pricingSource": "CATALOG",
                      "notes": "Penjualan harian demo",
                      "createdAt": "2026-12-13T09:22:43Z"
                    }
                  ],
                  "meta": { "page": 1, "limit": 50, "total": 1, "totalPages": 1 }
                }
            """.trimIndent()

            // Response untuk kasir + response untuk owner
            server.enqueue(MockResponse().setResponseCode(200).setBody(liveEnvelopeBody))
            server.enqueue(MockResponse().setResponseCode(200).setBody(liveEnvelopeBody))

            val repository = createMockWebServerRepository(server)
            val cashierVm = CashierTransactionHistoryViewModel(repository = repository)
            awaitLoaded(cashierVm, testScheduler)
            val cashierReq = takeNextTransactionListRequest(server)

            assertNull(cashierReq.requestUrl?.queryParameter("cashierId"))
            assertEquals(1, cashierVm.uiState.value.transactions.size)
            val cashierTx = cashierVm.uiState.value.transactions.single()
            assertEquals(kasirUserId, cashierTx.cashierId)
            assertEquals("TRX-13122026-01-002", cashierTx.receiptId)
            assertEquals(BigDecimal.valueOf(6233760), cashierTx.total)

            // Owner memfilter kasir yang sama -> query mengirim cashierId=<kasirUserId>, hasil identik
            val ownerFilteredResult = repository.getTransactions(
                page = 1,
                limit = 50,
                sessionId = null,
                cashierId = kasirUserId,
            ) as RepositoryResult.Success

            val ownerReq = takeAllRequests(server).last { it.requestUrl?.encodedPath == "/api/v1/sales/transactions" }
            assertEquals(kasirUserId, ownerReq.requestUrl?.queryParameter("cashierId"))
            assertEquals(1, ownerFilteredResult.data.data.size)
            assertEquals(cashierTx.id, ownerFilteredResult.data.data.single().id)
            assertEquals(cashierTx.cashierId, ownerFilteredResult.data.data.single().cashierId)
        } finally {
            server.shutdown()
        }
    }

    private fun awaitLoaded(
        viewModel: CashierTransactionHistoryViewModel,
        scheduler: TestCoroutineScheduler,
    ) {
        val deadline = System.currentTimeMillis() + 3_000L
        while (System.currentTimeMillis() < deadline) {
            scheduler.advanceUntilIdle()
            if (!viewModel.uiState.value.isLoading) return
            Thread.sleep(10L)
        }
        scheduler.advanceUntilIdle()
    }

    private fun createMockWebServerRepository(server: MockWebServer): V1CashReconciliationRepository {
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(NetworkModule.NETWORK_JSON.asConverterFactory("application/json".toMediaType()))
            .build()
        val txApi = retrofit.create(TransactionV1Api::class.java)
        val cashSessionApi = Proxy.newProxyInstance(
            CashSessionV1Api::class.java.classLoader,
            arrayOf(CashSessionV1Api::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "getActive" -> retrofit2.Response.success(ApiEnvelope<CashSessionDto?>(data = null))
                else -> throw AssertionError("Unexpected CashSessionV1Api call: ${method.name}")
            }
        } as CashSessionV1Api
        return V1CashReconciliationRepository(
            apiProvider = { cashSessionApi },
            keyLedger = IdempotencyKeyLedger(null),
            deviceIdProvider = { "dev-test-1" },
            currentUserIdProvider = { "01a26eb6-0f00-7750-89ad-4ef71f26b404" },
            localTerminalCodeProvider = { "01" },
            transactionApiProvider = { txApi },
        )
    }

    private fun takeNextTransactionListRequest(server: MockWebServer): RecordedRequest {
        repeat(server.requestCount + 1) {
            val req = server.takeRequest()
            if (req.requestUrl?.encodedPath == "/api/v1/sales/transactions") {
                return req
            }
        }
        throw AssertionError("Tidak ada request GET /api/v1/sales/transactions")
    }

    private fun takeNextTransactionListRequestOrNull(server: MockWebServer): RecordedRequest? {
        return runCatching { server.takeRequest(50, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrNull()
    }

    private fun takeAllRequests(server: MockWebServer): List<RecordedRequest> {
        val out = mutableListOf<RecordedRequest>()
        while (true) {
            val req = runCatching { server.takeRequest(50, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrNull() ?: break
            out.add(req)
        }
        return out
    }

    private fun emptySuccessPageResponse(
        page: Int,
        limit: Int,
        total: Long,
        totalPages: Int,
    ): MockResponse = MockResponse()
        .setResponseCode(200)
        .setBody("""{"data":[],"meta":{"page":$page,"limit":$limit,"total":$total,"totalPages":$totalPages}}""")

    private fun successPageResponse(
        page: Int,
        limit: Int,
        total: Long,
        totalPages: Int,
        count: Int,
        idPrefix: String,
    ): MockResponse {
        val items = (1..count).joinToString(",") { idx ->
            """
            {
              "id": "$idPrefix$idx",
              "receiptNumber": "TRX-13122026-01-${idx.toString().padStart(3, '0')}",
              "cashSessionId": "sess-1",
              "cashierUserId": "01a26eb6-0f00-7750-89ad-4ef71f26b404",
              "cashierName": "Budi Santoso",
              "customerId": null,
              "customerName": null,
              "status": "PAID",
              "paymentType": "PAID",
              "paymentMethods": ["CASH"],
              "total": 100000,
              "paidAmount": 100000,
              "remainingAmount": 0,
              "occurredAt": "2026-12-13T10:00:00Z",
              "createdAt": "2026-12-13T10:00:00Z"
            }
            """.trimIndent()
        }
        return MockResponse()
            .setResponseCode(200)
            .setBody("""{"data":[$items],"meta":{"page":$page,"limit":$limit,"total":$total,"totalPages":$totalPages}}""")
    }

    @Test
    fun onlineRequestsSendSortIncludeSummaryTempoAndPreserveServerReceiptOrderAndSummary() = runTest(dispatcher) {
        val server = MockWebServer()
        server.start()
        try {
            val repository = createMockWebServerRepository(server)
            val responseJson = """
                {
                  "data": [
                    {
                      "id": "tx-1",
                      "receiptNumber": "STR-22122026-001",
                      "cashSessionId": "sess-1",
                      "cashierUserId": "u-kasir",
                      "cashierName": "Rina",
                      "status": "PAID",
                      "paymentType": "PAID",
                      "paymentMethods": ["CASH"],
                      "total": 100000,
                      "paidAmount": 100000,
                      "remainingAmount": 0,
                      "occurredAt": "2026-12-22T10:00:00Z",
                      "createdAt": "2026-12-22T10:00:00Z"
                    },
                    {
                      "id": "tx-2",
                      "receiptNumber": "STR-22122026-002",
                      "cashSessionId": "sess-1",
                      "cashierUserId": "u-kasir",
                      "cashierName": "Rina",
                      "status": "VOIDED",
                      "paymentType": "PAID",
                      "paymentMethods": ["QRIS"],
                      "total": 50000,
                      "paidAmount": 50000,
                      "remainingAmount": 0,
                      "occurredAt": "2026-12-22T09:00:00Z",
                      "createdAt": "2026-12-22T09:00:00Z"
                    },
                    {
                      "id": "tx-3",
                      "receiptNumber": "STR-01122026-001",
                      "cashSessionId": "sess-0",
                      "cashierUserId": "u-kasir",
                      "cashierName": "Rina",
                      "status": "UNPAID",
                      "paymentType": "TEMPO",
                      "paymentMethods": ["TEMPO"],
                      "total": 200000,
                      "paidAmount": 0,
                      "remainingAmount": 200000,
                      "occurredAt": "2026-12-01T08:00:00Z",
                      "createdAt": "2026-12-01T08:00:00Z"
                    }
                  ],
                  "meta": {
                    "page": 1,
                    "limit": 50,
                    "total": 3,
                    "totalPages": 1,
                    "summary": {
                      "totalAmount": 300000,
                      "transactionCount": 2,
                      "voidedCount": 1,
                      "unpaidAmount": 200000,
                      "unpaidCount": 1
                    },
                    "dailyTotals": [
                      {"date": "2026-12-22", "totalAmount": 100000, "transactionCount": 1, "voidedCount": 1},
                      {"date": "2026-12-01", "totalAmount": 200000, "transactionCount": 1, "voidedCount": 0}
                    ]
                  }
                }
            """.trimIndent()
            repeat(3) {
                server.enqueue(MockResponse().setResponseCode(200).setBody(responseJson))
            }

            val vm = CashierTransactionHistoryViewModel(repository = repository)
            awaitLoaded(vm, testScheduler)
            val initReq = takeNextTransactionListRequest(server)
            assertEquals("true", initReq.requestUrl?.queryParameter("includeSummary"))
            assertEquals("newest", initReq.requestUrl?.queryParameter("sort"))

            // Ubah urutan saat online -> harus memicu request server dengan sort=receipt_number
            vm.updateSortOrder(SalesSortOrder.ReceiptAsc)
            awaitLoaded(vm, testScheduler)
            val sortReq = takeNextTransactionListRequest(server)
            assertEquals("receipt_number", sortReq.requestUrl?.queryParameter("sort"))
            assertEquals("true", sortReq.requestUrl?.queryParameter("includeSummary"))
            // Urutan lintas hari dari server tidak diacak ulang secara leksikal di klien
            assertEquals(
                listOf("STR-22122026-001", "STR-22122026-002", "STR-01122026-001"),
                vm.uiState.value.transactions.map { it.receiptId },
            )
            // Summary & dailyTotals dari server terpetakan
            assertEquals(300_000L, vm.uiState.value.serverSummary?.totalAmount)
            assertEquals(2L, vm.uiState.value.serverSummary?.transactionCount)
            assertEquals(1L, vm.uiState.value.serverSummary?.voidedCount)
            assertEquals(100_000L, vm.uiState.value.serverDailyTotals["2026-12-22"]?.totalAmount)

            // Filter Tempo + Direfund dikirim apa adanya ke server
            vm.applyFilters(
                status = "Direfund",
                paymentMethod = "Tempo",
                startDateStr = null,
                endDateStr = null,
                preset = "Semua",
                sortOrder = SalesSortOrder.HighestAmount,
            )
            awaitLoaded(vm, testScheduler)
            val filterReq = takeNextTransactionListRequest(server)
            assertEquals("REFUNDED", filterReq.requestUrl?.queryParameter("status"))
            assertEquals("TEMPO", filterReq.requestUrl?.queryParameter("paymentMethod"))
            assertEquals("amount_desc", filterReq.requestUrl?.queryParameter("sort"))
            assertEquals("true", filterReq.requestUrl?.queryParameter("includeSummary"))
        } finally {
            server.shutdown()
        }
    }

    private fun sampleCashTx(id: String) = CashTransaction(
        id = id,
        receiptId = "TRX-$id",
        sessionId = "sess-1",
        customerId = null,
        customerName = "Pelanggan Demo",
        cashierId = "01a26eb6-0f00-7750-89ad-4ef71f26b404",
        cashierName = "Budi Santoso",
        paymentMethods = listOf("cash"),
        type = "SALE",
        status = "PAID",
        total = BigDecimal("150000"),
        paidAmount = BigDecimal("150000"),
        remainingAmount = BigDecimal.ZERO,
        createdAt = "2026-12-13T10:00:00Z",
    )
}
