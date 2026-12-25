package id.dagara.app.data.repository.v1

import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.CashExpenseDto
import id.dagara.app.data.remote.v1.CashExpenseListItemDto
import id.dagara.app.data.remote.v1.CashSessionDto
import id.dagara.app.data.remote.v1.CashSessionSummaryDto
import id.dagara.app.data.remote.v1.CashSessionV1Api
import id.dagara.app.data.remote.v1.CloseCashSessionRequestDto
import id.dagara.app.data.remote.v1.CreateCashExpenseRequestDto
import id.dagara.app.data.remote.v1.ForceCloseCashSessionV1RequestDto
import id.dagara.app.data.remote.v1.OpenCashSessionRequestDto
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.remote.v1.CashierTransactionDto
import id.dagara.app.data.remote.v1.CreateBatchReceivablePaymentV1RequestDto
import id.dagara.app.data.remote.v1.CreateReceivablePaymentV1RequestDto
import id.dagara.app.data.remote.v1.CreateStandaloneReceivableV1RequestDto
import id.dagara.app.data.remote.v1.ReceivablePaymentV1Dto
import id.dagara.app.data.remote.v1.ReceivableV1Api
import id.dagara.app.data.remote.v1.ReceivableV1Dto
import id.dagara.app.data.remote.v1.ReverseReceivablePaymentV1RequestDto
import id.dagara.app.data.remote.v1.TransactionItemDto
import id.dagara.app.data.remote.v1.TransactionPaymentDto
import id.dagara.app.data.remote.v1.TransactionReceivableDto
import id.dagara.app.data.remote.v1.RefundTransactionV1RequestDto
import id.dagara.app.data.remote.v1.TransactionRefundV1Dto
import id.dagara.app.data.remote.v1.TransactionV1Api
import id.dagara.app.data.remote.v1.TransactionVoidV1Dto
import id.dagara.app.data.remote.v1.VoidTransactionV1RequestDto
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal
import java.net.SocketTimeoutException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class V1CashReconciliationRepositoryTest {

    private class MemoryStore : PendingSubmissionStore {
        val records = mutableMapOf<String, PendingSubmissionRecord>()
        override suspend fun load(scope: String) = records[scope]
        override suspend fun save(record: PendingSubmissionRecord): Boolean { records[record.scope] = record; return true }
        override suspend fun clear(scope: String) { records.remove(scope) }
        override suspend fun purgeExpired() = Unit
    }

    private fun session(
        id: String = "s-1",
        terminalCode: String = "01",
        cashier: String = "kasir-1",
        status: String = "OPEN",
    ) = CashSessionDto(
        id = id,
        sessionNumber = "SHF-09122026-01-001",
        terminalCode = terminalCode,
        cashierUserId = cashier,
        cashierName = "Kasir Satu",
        status = status,
        openedAt = "2026-12-09T01:00:00Z",
        openingCash = 200_000,
        expectedCash = 200_000,
    )

    private class FakeApi : CashSessionV1Api {
        var active: CashSessionDto? = null
        val openRequests = mutableListOf<OpenCashSessionRequestDto>()
        val closeRequests = mutableListOf<Pair<String, CloseCashSessionRequestDto>>()
        val forceCloseRequests = mutableListOf<Pair<String, ForceCloseCashSessionV1RequestDto>>()
        val expenseRequests = mutableListOf<Pair<String, CreateCashExpenseRequestDto>>()
        val listQueries = mutableListOf<Map<String, String?>>()
        val crossSessionExpenseQueries = mutableListOf<Map<String, String?>>()
        var listSessions: List<CashSessionDto> = emptyList()
        var listExpensesHandler: suspend (String) -> List<CashExpenseDto> = { emptyList() }
        var crossSessionExpenseResponse: Response<ApiEnvelope<List<CashExpenseListItemDto>>> =
            Response.success(ApiEnvelope(emptyList()))
        val openResponses = ArrayDeque<() -> Response<ApiEnvelope<CashSessionDto>>>()
        val closeResponses = ArrayDeque<() -> Response<ApiEnvelope<CashSessionDto>>>()
        var summaryExpected = 350_000L

        override suspend fun list(
            page: Int,
            limit: Int,
            status: String?,
            cashierId: String?,
            terminalId: String?,
            startDate: String?,
            endDate: String?,
            sessionNumber: String?,
            search: String?,
        ): Response<ApiEnvelope<List<CashSessionDto>>> {
            listQueries += mapOf(
                "status" to status,
                "cashierId" to cashierId,
                "terminalId" to terminalId,
                "startDate" to startDate,
                "endDate" to endDate,
            )
            return Response.success(ApiEnvelope(listSessions))
        }

        override suspend fun getActive(): Response<ApiEnvelope<CashSessionDto?>> = Response.success(ApiEnvelope(active))
        override suspend fun open(request: OpenCashSessionRequestDto, deviceId: String): Response<ApiEnvelope<CashSessionDto>> {
            openRequests += request
            return openResponses.removeFirst().invoke()
        }
        override suspend fun get(id: String) = Response.success(ApiEnvelope(active!!))
        override suspend fun summary(id: String) = Response.success(
            ApiEnvelope(CashSessionSummaryDto(sessionId = id, sessionNumber = "SHF-09122026-01-001", expectedCash = summaryExpected, totalExpenses = 25_000))
        )
        override suspend fun close(id: String, request: CloseCashSessionRequestDto, deviceId: String): Response<ApiEnvelope<CashSessionDto>> {
            closeRequests += id to request
            return closeResponses.removeFirst().invoke()
        }

        override suspend fun forceClose(id: String, request: ForceCloseCashSessionV1RequestDto): Response<ApiEnvelope<CashSessionDto>> {
            forceCloseRequests += id to request
            return Response.success(
                ApiEnvelope(
                    CashSessionDto(
                        id = id,
                        sessionNumber = "SHF-09122026-01-001",
                        status = "CLOSED",
                        closingCash = request.closingCash,
                        closeMode = "FORCED",
                        closedByName = "Owner Demo",
                    ),
                ),
            )
        }
        override suspend fun createExpense(id: String, request: CreateCashExpenseRequestDto, deviceId: String): Response<ApiEnvelope<CashExpenseDto>> {
            expenseRequests += id to request
            return Response.success(ApiEnvelope(CashExpenseDto(id = "e-1", cashSessionId = id, amount = request.amount, category = request.category, description = request.description)))
        }
        override suspend fun listExpenses(id: String): Response<ApiEnvelope<List<CashExpenseDto>>> =
            Response.success(ApiEnvelope(listExpensesHandler(id)))

        override suspend fun listCrossSessionExpenses(
            page: Int,
            limit: Int,
            startDate: String?,
            endDate: String?,
            cashierId: String?,
            terminalId: String?,
            sessionId: String?,
            category: String?,
            expenseNumber: String?,
            search: String?,
        ): Response<ApiEnvelope<List<CashExpenseListItemDto>>> {
            crossSessionExpenseQueries += mapOf(
                "page" to page.toString(),
                "limit" to limit.toString(),
                "startDate" to startDate,
                "endDate" to endDate,
                "sessionId" to sessionId,
            )
            return crossSessionExpenseResponse
        }
    }

    private fun repo(api: FakeApi, store: MemoryStore, localTerminal: String? = "01", keys: Iterator<String> = generateSequence(1) { it + 1 }.map { "key-$it" }.iterator()) =
        V1CashReconciliationRepository(
            apiProvider = { api },
            keyLedger = IdempotencyKeyLedger(store, newKey = { keys.next() }),
            deviceIdProvider = { "android-test" },
            currentUserIdProvider = { "kasir-1" },
            localTerminalCodeProvider = { localTerminal },
        )

    @Test
    fun openTimeout_retryReusesSameKey_successReleasesKey() = runBlocking {
        val api = FakeApi()
        val store = MemoryStore()
        val repository = repo(api, store)
        api.openResponses += { throw SocketTimeoutException("timeout") }
        api.openResponses += { Response.success(ApiEnvelope(session())) }
        api.openResponses += { Response.success(ApiEnvelope(session(id = "s-2"))) }

        val first = repository.openSession(BigDecimal("200000"))
        assertTrue(first is RepositoryResult.Error)
        val second = repository.openSession(BigDecimal("200000"))
        assertEquals("SHF-09122026-01-001", (second as RepositoryResult.Success).data.sessionNumber)
        assertEquals(api.openRequests[0].idempotencyKey, api.openRequests[1].idempotencyKey)
        assertTrue(store.records.isEmpty())

        repository.openSession(BigDecimal("200000"))
        assertNotEquals(api.openRequests[1].idempotencyKey, api.openRequests[2].idempotencyKey)
    }

    @Test
    fun openRejectedDefinitively_releasesKey() = runBlocking {
        val api = FakeApi()
        val store = MemoryStore()
        api.openResponses += { errorResponse(422, "VALIDATION_ERROR") }
        val result = repo(api, store).openSession(BigDecimal("1000"))
        assertEquals("VALIDATION_ERROR", (result as RepositoryResult.Error).code)
        assertTrue(store.records.isEmpty())
    }

    @Test
    fun activeSessionExists_sameTerminal_resumesSession() = runBlocking {
        val api = FakeApi()
        api.active = session()
        api.openResponses += { errorResponse(409, "ACTIVE_CASH_SESSION_EXISTS", """{"sessionId":"s-1"}""") }
        val result = repo(api, MemoryStore()).openSession(BigDecimal("50000"))
        val resumed = (result as RepositoryResult.Success<CashSession>).data
        assertEquals("s-1", resumed.id)
        assertEquals(BigDecimal.valueOf(350_000), resumed.systemCash)
    }

    @Test
    fun activeSessionExists_otherTerminal_returnsSpecificError() = runBlocking {
        val api = FakeApi()
        api.active = session(terminalCode = "02")
        api.openResponses += { errorResponse(409, "ACTIVE_CASH_SESSION_EXISTS") }
        val result = repo(api, MemoryStore(), localTerminal = "01").openSession(BigDecimal("50000"))
        val error = result as RepositoryResult.Error
        assertEquals("ACTIVE_CASH_SESSION_EXISTS", error.code)
        assertEquals(V1CashReconciliationRepository.sessionOnOtherTerminalMessage("SHF-09122026-01-001", "02"), error.message)
    }

    @Test
    fun close_usesActiveSession_andReusesKeyAfterGatewayError() = runBlocking {
        val api = FakeApi()
        api.active = session()
        api.closeResponses += { errorResponse(503, "SERVICE_UNAVAILABLE") }
        api.closeResponses += { Response.success(ApiEnvelope(session(status = "CLOSED"))) }
        val repository = repo(api, MemoryStore())
        repository.closeSession(BigDecimal("350000"), "  ")
        val closed = repository.closeSession(BigDecimal("350000"), null)
        assertEquals("CLOSED", (closed as RepositoryResult.Success).data.status)
        assertEquals(listOf("s-1", "s-1"), api.closeRequests.map { it.first })
        assertEquals(api.closeRequests[0].second.idempotencyKey, api.closeRequests[1].second.idempotencyKey)
        assertEquals(350_000L, api.closeRequests[1].second.closingCash)
        assertEquals(null, api.closeRequests[1].second.note)
    }

    @Test
    fun close_withoutActiveSession_isSessionNotOpen() = runBlocking {
        val result = repo(FakeApi(), MemoryStore()).closeSession(BigDecimal("1"), null)
        assertEquals("SESSION_NOT_OPEN", (result as RepositoryResult.Error).code)
    }

    @Test
    fun cashIn_isBlockedOnline_cashOutSendsCategory() = runBlocking {
        val api = FakeApi()
        api.active = session()
        val repository = repo(api, MemoryStore())
        val cashIn = CashMovementPolicy.submitOnline(repository, CashMovementType.CASH_IN, BigDecimal("10000"), "Modal", "tambah")
        assertEquals(CashMovementPolicy.CASH_IN_NOT_SUPPORTED, (cashIn as RepositoryResult.Error).code)
        assertTrue(api.expenseRequests.isEmpty())

        val cashOut = CashMovementPolicy.submitOnline(repository, CashMovementType.CASH_OUT, BigDecimal("25000"), "", "Bensin")
        assertTrue(cashOut is RepositoryResult.Success)
        val sent = api.expenseRequests.single()
        assertEquals("s-1", sent.first)
        assertEquals(CashMovementPolicy.DEFAULT_CATEGORY, sent.second.category)
        assertEquals("Bensin", sent.second.description)
        assertEquals(25_000L, sent.second.amount)
    }

    @Test
    fun fractionalRupiah_isRejectedLocally() = runBlocking {
        val result = repo(FakeApi(), MemoryStore()).openSession(BigDecimal("100.50"))
        assertEquals("VALIDATION_ERROR", (result as RepositoryResult.Error).code)
    }

    private class FakeTransactionApi : TransactionV1Api {
        val voidRequests = mutableListOf<Pair<String, VoidTransactionV1RequestDto>>()
        val refundRequests = mutableListOf<Pair<String, RefundTransactionV1RequestDto>>()
        var voidResponse: () -> Response<ApiEnvelope<TransactionVoidV1Dto>> = { error("unused") }
        var refundResponse: () -> Response<ApiEnvelope<TransactionRefundV1Dto>> = { error("unused") }
        override suspend fun list(
            page: Int,
            limit: Int,
            search: String?,
            status: String?,
            paymentMethod: String?,
            cashierId: String?,
            customerId: String?,
            sessionId: String?,
            startDate: String?,
            endDate: String?,
            includeItems: Boolean?,
            flags: List<String>?,
            sort: String?,
            includeSummary: Boolean?,
        ): Response<ApiEnvelope<List<CashierTransactionDto>>> {
            listSearches += search
            return listResponse()
        }
        val listSearches = mutableListOf<String?>()
        var listResponse: () -> Response<ApiEnvelope<List<CashierTransactionDto>>> = { Response.success(ApiEnvelope(emptyList())) }
        var details: ArrayDeque<CashierTransactionDto> = ArrayDeque()
        override suspend fun detail(id: String): Response<ApiEnvelope<CashierTransactionDto>> = Response.success(ApiEnvelope(details.removeFirst()))
        val receiptLookups = mutableListOf<String>()
        var byReceiptResponse: () -> Response<ApiEnvelope<CashierTransactionDto>> = { error("unused") }
        override suspend fun byReceipt(receiptNumber: String): Response<ApiEnvelope<CashierTransactionDto>> {
            receiptLookups += receiptNumber
            return byReceiptResponse()
        }
        override suspend fun void(id: String, request: VoidTransactionV1RequestDto): Response<ApiEnvelope<TransactionVoidV1Dto>> {
            voidRequests += id to request
            return voidResponse()
        }
        override suspend fun refund(id: String, request: RefundTransactionV1RequestDto): Response<ApiEnvelope<TransactionRefundV1Dto>> {
            refundRequests += id to request
            return refundResponse()
        }
    }

    private class FakeReceivableApi : ReceivableV1Api {
        val paymentRequests = mutableListOf<CreateReceivablePaymentV1RequestDto>()
        override suspend fun list(page: Int, limit: Int, customerId: String?, status: String?, dueFilter: String?, dueFrom: String?, dueTo: String?, search: String?) = error("unused")
        override suspend fun customerSummaries() = error("unused")
        override suspend fun detail(id: String) = error("unused")
        override suspend fun createOpeningBalance(request: CreateStandaloneReceivableV1RequestDto): Response<ApiEnvelope<ReceivableV1Dto>> = error("unused")
        override suspend fun createAdjustment(request: CreateStandaloneReceivableV1RequestDto): Response<ApiEnvelope<ReceivableV1Dto>> = error("unused")
        override suspend fun reversePayment(id: String, request: ReverseReceivablePaymentV1RequestDto): Response<ApiEnvelope<ReceivablePaymentV1Dto>> = error("unused")
        override suspend fun createPayment(request: CreateReceivablePaymentV1RequestDto): Response<ApiEnvelope<ReceivablePaymentV1Dto>> {
            paymentRequests += request
            return Response.success(ApiEnvelope(ReceivablePaymentV1Dto(id = "p-1", paymentNumber = "RCP-1")))
        }
        override suspend fun createBatchPayment(request: CreateBatchReceivablePaymentV1RequestDto): Response<ApiEnvelope<ReceivablePaymentV1Dto>> = error("unused")
        override suspend fun paymentDetail(id: String): Response<ApiEnvelope<ReceivablePaymentV1Dto>> = error("unused")
        override suspend fun listPayments(page: Int, limit: Int, dateFrom: String?, dateTo: String?, method: String?, receivedByUserId: String?, customerId: String?, receivableId: String?, entryType: String?, search: String?) = error("unused")
        override suspend fun paymentReceipt(id: String) = error("unused")
    }

    @Test
    fun payTransactionDebt_paysTransactionReceivableViaV1_andReturnsFreshDetail() = runBlocking {
        val txApi = FakeTransactionApi()
        val receivableApi = FakeReceivableApi()
        txApi.details += CashierTransactionDto(id = "tx-1", total = 300_000, paidAmount = 100_000, receivable = TransactionReceivableDto(id = "rcv-1", remainingAmount = 200_000))
        txApi.details += CashierTransactionDto(id = "tx-1", total = 300_000, paidAmount = 150_000, receivable = TransactionReceivableDto(id = "rcv-1", remainingAmount = 150_000))
        val repository = V1CashReconciliationRepository(
            apiProvider = { FakeApi() },
            keyLedger = IdempotencyKeyLedger(MemoryStore()),
            deviceIdProvider = { "android-test" },
            currentUserIdProvider = { "kasir-1" },
            localTerminalCodeProvider = { "01" },
            transactionApiProvider = { txApi },
            receivableApiProvider = { receivableApi },
        )
        val result = repository.payTransactionDebt("tx-1", BigDecimal("50000"), "TUNAI", "pay-key-1") as RepositoryResult.Success
        assertEquals(0, BigDecimal("150000").compareTo(result.data.paidAmount))
        assertEquals(CreateReceivablePaymentV1RequestDto("pay-key-1", "rcv-1", 50_000, "CASH"), receivableApi.paymentRequests.single())

        txApi.details += CashierTransactionDto(id = "tx-2", total = 10_000, paidAmount = 10_000)
        val noReceivable = repository.payTransactionDebt("tx-2", BigDecimal("1000"), "TUNAI", "pay-key-2") as RepositoryResult.Error
        assertEquals("RECEIVABLE_NOT_FOUND", noReceivable.code)
        assertEquals(1, receivableApi.paymentRequests.size)
    }

    private fun correctionRepo(txApi: FakeTransactionApi) = V1CashReconciliationRepository(
        apiProvider = { FakeApi() },
        keyLedger = IdempotencyKeyLedger(MemoryStore()),
        deviceIdProvider = { "android-test" },
        currentUserIdProvider = { "kasir-1" },
        localTerminalCodeProvider = { "01" },
        transactionApiProvider = { txApi },
    )

    @Test
    fun void_sendsCallerKeyAndApproval_andReadsIdempotentReplay() = runBlocking {
        val txApi = FakeTransactionApi()
        txApi.voidResponse = {
            Response.success(
                ApiEnvelope(
                    TransactionVoidV1Dto(voidId = "v-1", voidNumber = "VOD-1", transactionId = "tx-1", receiptNumber = "TRX-01-000001", reason = "Salah input", createdAt = "2026-12-10T01:00:00Z"),
                    meta = buildJsonObject { put("idempotentReplay", JsonPrimitive(true)) },
                )
            )
        }
        val result = correctionRepo(txApi).voidTransaction("tx-1", "  Salah input  ", "void-key-1", "appr-1")
        val data = (result as RepositoryResult.Success).data
        assertTrue(data.idempotentReplay)
        assertEquals("TRX-01-000001", data.receiptId)
        assertEquals("tx-1" to VoidTransactionV1RequestDto("void-key-1", "Salah input", "appr-1"), txApi.voidRequests.single())
    }

    @Test
    fun void_errorKeepsCodeAndDetailsForPolicy() = runBlocking {
        val txApi = FakeTransactionApi()
        txApi.voidResponse = {
            Response.error(409, """{"error":{"code":"TRANSACTION_ALREADY_FINAL","message":"x","details":{"status":"VOIDED"}}}""".toResponseBody("application/json".toMediaType()))
        }
        val error = correctionRepo(txApi).voidTransaction("tx-1", "Salah input", "void-key-1", null) as RepositoryResult.Error
        assertEquals("TRANSACTION_ALREADY_FINAL", error.code)
        assertEquals(JsonPrimitive("VOIDED"), error.details?.get("status"))
    }

    @Test
    fun refund_sendsDispositionAndMapsRfdNumber() = runBlocking {
        val txApi = FakeTransactionApi()
        txApi.refundResponse = {
            Response.success(
                ApiEnvelope(
                    TransactionRefundV1Dto(
                        refundId = "r-1", refundNumber = "RFD-10122026-01-001", transactionId = "tx-1",
                        transactionAmount = 150_000, refundedAmount = 150_000, returnDisposition = "RETURN_TO_STOCK",
                        reason = "Barang tidak cocok", createdAt = "2026-12-10T01:00:00Z",
                    )
                )
            )
        }
        val result = correctionRepo(txApi).refundTransaction("tx-1", "Barang tidak cocok", RefundDisposition.RETURN_TO_STOCK, "refund-key-1", "appr-2")
        val data = (result as RepositoryResult.Success).data
        assertEquals("RFD-10122026-01-001", data.refundNumber)
        assertEquals(0, BigDecimal("150000").compareTo(data.refundedAmount))
        assertEquals(RefundDisposition.RETURN_TO_STOCK, data.returnDisposition)
        assertEquals(false, data.idempotentReplay)
        val sent = txApi.refundRequests.single().second
        assertEquals("RETURN_TO_STOCK", sent.returnDisposition)
        assertEquals("refund-key-1", sent.idempotencyKey)
        assertEquals("appr-2", sent.managerApprovalId)
    }

    @Test
    fun fullReceiptNumberSearch_usesByReceipt_andNotFoundIsEmptyPage() = runBlocking {
        val txApi = FakeTransactionApi()
        txApi.byReceiptResponse = { Response.success(ApiEnvelope(CashierTransactionDto(id = "tx-old"))) }
        val repository = correctionRepo(txApi)
        val found = repository.getTransactions(page = 1, limit = 20, sessionId = null, search = " trx-01122026-01-007 ") as RepositoryResult.Success
        assertEquals(listOf("tx-old"), found.data.data.map { it.id })
        assertEquals(listOf("TRX-01122026-01-007"), txApi.receiptLookups)

        txApi.byReceiptResponse = {
            Response.error(404, """{"error":{"code":"TRANSACTION_NOT_FOUND","message":"x"}}""".toResponseBody("application/json".toMediaType()))
        }
        val missing = repository.getTransactions(page = 1, limit = 20, sessionId = null, search = "TRX-01122026-01-999") as RepositoryResult.Success
        assertTrue(missing.data.data.isEmpty())
    }

    @Test
    fun oldNumberOnBuyersReceipt_findsRenumberedSale_nextToTheSaleHoldingThatNumber() = runBlocking {
        val number = "TRX-01122026-01-007"
        val txApi = FakeTransactionApi()
        txApi.byReceiptResponse = { Response.success(ApiEnvelope(CashierTransactionDto(id = "tx-a", receiptNumber = number))) }
        txApi.listResponse = {
            Response.success(
                ApiEnvelope(
                    listOf(
                        CashierTransactionDto(id = "tx-b", receiptNumber = "$number-S1", originalReceiptNumber = number),
                        CashierTransactionDto(id = "tx-a", receiptNumber = number),
                        CashierTransactionDto(id = "tx-c", receiptNumber = "${number}1"),
                    )
                )
            )
        }
        val repository = correctionRepo(txApi)
        suspend fun search(text: String) = repository.getTransactions(page = 1, limit = 20, sessionId = null, search = text)

        val rows = (search(number) as RepositoryResult.Success).data.data
        assertEquals(listOf("tx-a", "tx-b"), rows.map { it.id })
        assertEquals(number, rows.last().originalReceiptId)

        // Nomor itu di outlet lain (403): nota sendiri yang nomornya diganti tetap ketemu.
        txApi.byReceiptResponse = {
            Response.error(403, """{"error":{"code":"FORBIDDEN","message":"x"}}""".toResponseBody("application/json".toMediaType()))
        }
        assertEquals("tx-b", (search(number) as RepositoryResult.Success).data.data.first().id)

        // Daftar gagal dan nomor persis tidak ada: belum pasti, bukan "tidak ada".
        txApi.byReceiptResponse = {
            Response.error(404, """{"error":{"code":"TRANSACTION_NOT_FOUND","message":"x"}}""".toResponseBody("application/json".toMediaType()))
        }
        txApi.listResponse = { Response.error(503, "{}".toResponseBody("application/json".toMediaType())) }
        assertTrue(search(number) is RepositoryResult.Error)

        // Nomor pengganti juga nomor lengkap.
        txApi.receiptLookups.clear()
        search("$number-s1")
        assertEquals(listOf("$number-S1"), txApi.receiptLookups)
    }

    @Test
    fun checkoutLookup_usesOnlyTheExactNumber() = runBlocking {
        val txApi = FakeTransactionApi()
        txApi.byReceiptResponse = { Response.success(ApiEnvelope(CashierTransactionDto(id = "tx-a"))) }
        correctionRepo(txApi).getTransactions(page = 1, limit = 1, sessionId = null, receiptNumber = "TRX-01122026-01-007")
        assertTrue(txApi.listSearches.isEmpty())
    }

    @Test
    fun getSessions_passesOwnerFilters_andForceCloseHitsV1Endpoint() = runBlocking {
        val api = FakeApi()
        api.listSessions = listOf(session(id = "s-9", status = "OPEN"))
        val repository = repo(api, MemoryStore())

        val sessions = repository.getSessions(
            page = 1,
            limit = 20,
            status = "open",
            cashierId = "u-1",
            terminalId = "term-1",
            startDate = "2026-12-01",
            endDate = "2026-12-13",
            sessionNumber = null,
            search = null,
        ) as RepositoryResult.Success
        assertEquals("OPEN", api.listQueries.single()["status"])
        assertEquals("u-1", api.listQueries.single()["cashierId"])
        assertEquals("term-1", api.listQueries.single()["terminalId"])
        assertEquals("SHF-09122026-01-001", sessions.data.data.single().sessionNumber)

        val forced = repository.forceCloseSession(
            sessionId = "s-9",
            endingCashPhysical = BigDecimal("250000"),
            notes = "Kasir lupa tutup shift",
        ) as RepositoryResult.Success
        assertEquals("CLOSED", forced.data.status)
        assertEquals("FORCED", forced.data.closeMode)
        assertEquals("Owner Demo", forced.data.closedByName)
        assertEquals("s-9" to ForceCloseCashSessionV1RequestDto(closingCash = 250_000L, note = "Kasir lupa tutup shift"), api.forceCloseRequests.single())
    }

    @Test
    fun getExpenseHistory_usesServerPaginationWithout31DayCap() = runBlocking {
        val api = FakeApi()
        api.crossSessionExpenseResponse = Response.success(
            ApiEnvelope(
                data = listOf(
                    CashExpenseListItemDto(
                        id = "exp-1",
                        expenseNumber = "EXP-13122026-001",
                        cashSessionId = "s-1",
                        amount = 15_000L,
                        category = "TRANSPORT",
                        description = "Bensin",
                        occurredAt = "2026-12-13T08:00:00Z",
                        createdBy = "u-1",
                        createdByName = "Kasir Satu",
                        createdAt = "2026-12-13T08:00:00Z",
                        sessionNumber = "SHF-13122026-01-001",
                        cashierUserId = "u-1",
                        cashierName = "Kasir Satu",
                    )
                ),
                meta = buildJsonObject {
                    put("page", 2)
                    put("limit", 10)
                    put("total", 25L)
                    put("totalPages", 3)
                },
            )
        )
        val repository = repo(api, MemoryStore())

        // Rentang > 31 hari diizinkan langsung lewat GET /api/v1/sales/cash-expenses
        val page = repository.getExpenseHistory(
            page = 2,
            limit = 10,
            sessionId = null,
            startDate = "2026-09-01",
            endDate = "2026-12-13",
        ) as RepositoryResult.Success

        assertTrue(api.listQueries.isEmpty())
        val sentQuery = api.crossSessionExpenseQueries.single()
        assertEquals("2", sentQuery["page"])
        assertEquals("10", sentQuery["limit"])
        assertEquals("2026-09-01", sentQuery["startDate"])
        assertEquals("2026-12-13", sentQuery["endDate"])
        assertEquals(null, sentQuery["sessionId"])
        assertEquals(2, page.data.page)
        assertEquals(10, page.data.limit)
        assertEquals(25L, page.data.total)
        assertEquals(3, page.data.totalPages)
        assertEquals("EXP-13122026-001", page.data.data.single().expenseNumber)
        assertEquals("SHF-13122026-01-001", page.data.data.single().sessionNumber)
        assertEquals("Kasir Satu", page.data.data.single().userName)

        // Preset "Semua" (startDate = null, endDate = null) dan filter sessionId
        repository.getExpenseHistory(page = 1, limit = 20, sessionId = "s-9", startDate = null, endDate = null)
        val allQuery = api.crossSessionExpenseQueries.last()
        assertEquals(null, allQuery["startDate"])
        assertEquals(null, allQuery["endDate"])
        assertEquals("s-9", allQuery["sessionId"])
    }

    @Test
    fun getTransactionById_mapsOwnerProfitReceivableVoidRefundAndOutsideDrawer() = runBlocking {
        val txApi = FakeTransactionApi()
        txApi.details += CashierTransactionDto(
            id = "tx-9",
            receiptNumber = "TRX-13122026-01-009",
            status = "VOIDED",
            total = 200_000L,
            paidAmount = 200_000L,
            totalCogs = 140_000L,
            grossProfit = 60_000L,
            items = listOf(
                TransactionItemDto(
                    productId = "p-1",
                    productName = "Semen",
                    unitId = "u-1",
                    unitSymbol = "zak",
                    quantity = BigDecimal("2"),
                    unitPrice = 100_000L,
                    subtotal = 200_000L,
                    unitCost = 70_000L,
                    cogsSubtotal = 140_000L,
                    grossProfit = 60_000L,
                ),
            ),
            payments = listOf(
                TransactionPaymentDto(
                    id = "pay-rev-1",
                    method = "CASH",
                    amount = -200_000L,
                    entryType = "VOID_REVERSAL",
                    cashLocation = "OUTSIDE_DRAWER",
                    createdAt = "2026-12-13T11:00:00Z",
                ),
            ),
            receivable = TransactionReceivableDto(
                id = "rcv-1",
                status = "CANCELLED",
                amount = 200_000L,
                paidAmount = 0L,
                remainingAmount = 0L,
                dueDate = "2026-12-30",
            ),
            void = TransactionVoidV1Dto(
                voidId = "v-9",
                voidNumber = "VOD-13122026-01-001",
                reason = "Void shift tutup",
                voidedByName = "Owner Demo",
                createdAt = "2026-12-13T11:00:00Z",
            ),
        )
        val detail = correctionRepo(txApi).getTransactionById("tx-9") as RepositoryResult.Success
        val tx = detail.data
        assertEquals(0, BigDecimal("140000").compareTo(tx.totalCogs!!))
        assertEquals(0, BigDecimal("60000").compareTo(tx.grossProfit!!))
        assertEquals(0, BigDecimal("70000").compareTo(tx.items.single().unitCost!!))
        assertEquals(0, BigDecimal("60000").compareTo(tx.items.single().grossProfit!!))
        assertEquals("OUTSIDE_DRAWER", tx.payments.single().cashLocation)
        assertEquals("VOD-13122026-01-001", tx.voidNumber)
        assertEquals("CANCELLED", tx.receivableStatus)
    }

    private fun <T> errorResponse(
        http: Int,
        code: String,
        detailsJson: String? = null,
    ): Response<ApiEnvelope<T>> {
        val detailsPart = detailsJson?.let { ""","details":$it""" } ?: ""
        val body = """{"error":{"code":"$code","message":"$code"$detailsPart}}"""
            .toResponseBody("application/json".toMediaType())
        return Response.error(http, body)
    }
}
