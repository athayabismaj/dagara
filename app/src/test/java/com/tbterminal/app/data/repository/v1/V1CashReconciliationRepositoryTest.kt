package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.local.cashexpense.CashMovementType
import com.tbterminal.app.data.local.database.PendingSubmissionRecord
import com.tbterminal.app.data.local.database.PendingSubmissionStore
import com.tbterminal.app.data.model.CashSession
import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.v1.CashExpenseDto
import com.tbterminal.app.data.remote.v1.CashSessionDto
import com.tbterminal.app.data.remote.v1.CashSessionSummaryDto
import com.tbterminal.app.data.remote.v1.CashSessionV1Api
import com.tbterminal.app.data.remote.v1.CloseCashSessionRequestDto
import com.tbterminal.app.data.remote.v1.CreateCashExpenseRequestDto
import com.tbterminal.app.data.remote.v1.ForceCloseCashSessionV1RequestDto
import com.tbterminal.app.data.remote.v1.OpenCashSessionRequestDto
import com.tbterminal.app.data.model.RefundDisposition
import com.tbterminal.app.data.remote.v1.CashierTransactionDto
import com.tbterminal.app.data.remote.v1.CreateReceivablePaymentV1RequestDto
import com.tbterminal.app.data.remote.v1.CreateStandaloneReceivableV1RequestDto
import com.tbterminal.app.data.remote.v1.ReceivablePaymentV1Dto
import com.tbterminal.app.data.remote.v1.ReceivableV1Api
import com.tbterminal.app.data.remote.v1.ReceivableV1Dto
import com.tbterminal.app.data.remote.v1.ReverseReceivablePaymentV1RequestDto
import com.tbterminal.app.data.remote.v1.TransactionReceivableDto
import com.tbterminal.app.data.remote.v1.RefundTransactionV1RequestDto
import com.tbterminal.app.data.remote.v1.TransactionRefundV1Dto
import com.tbterminal.app.data.remote.v1.TransactionV1Api
import com.tbterminal.app.data.remote.v1.TransactionVoidV1Dto
import com.tbterminal.app.data.remote.v1.VoidTransactionV1RequestDto
import com.tbterminal.app.data.repository.CashReconciliationRepository
import com.tbterminal.app.data.repository.RepositoryResult
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.net.SocketTimeoutException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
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
        val expenseRequests = mutableListOf<Pair<String, CreateCashExpenseRequestDto>>()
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
        ): Response<ApiEnvelope<List<CashSessionDto>>> = Response.success(ApiEnvelope(emptyList()))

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

        override suspend fun forceClose(id: String, request: ForceCloseCashSessionV1RequestDto): Response<ApiEnvelope<CashSessionDto>> =
            Response.success(ApiEnvelope(CashSessionDto(id = id, status = "CLOSED", closingCash = request.closingCash)))
        override suspend fun createExpense(id: String, request: CreateCashExpenseRequestDto, deviceId: String): Response<ApiEnvelope<CashExpenseDto>> {
            expenseRequests += id to request
            return Response.success(ApiEnvelope(CashExpenseDto(id = "e-1", cashSessionId = id, amount = request.amount, category = request.category, description = request.description)))
        }
        override suspend fun listExpenses(id: String) = Response.success(ApiEnvelope(emptyList<CashExpenseDto>()))
    }

    private val unusedLegacy = Proxy.newProxyInstance(
        CashReconciliationRepository::class.java.classLoader,
        arrayOf(CashReconciliationRepository::class.java),
    ) { _, method, _ -> error("legacy ${method.name} tidak boleh dipanggil") } as CashReconciliationRepository

    private fun errorResponse(status: Int, code: String, details: String = "{}"): Response<ApiEnvelope<CashSessionDto>> =
        Response.error(
            status,
            """{"error":{"code":"$code","message":"x","details":$details}}""".toResponseBody("application/json".toMediaType()),
        )

    private fun repo(api: FakeApi, store: MemoryStore, localTerminal: String? = "01", keys: Iterator<String> = generateSequence(1) { it + 1 }.map { "key-$it" }.iterator()) =
        V1CashReconciliationRepository(
            apiProvider = { api },
            legacy = unusedLegacy,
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
        ) = error("unused")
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
        override suspend fun listPayments(page: Int, limit: Int, dateFrom: String?, dateTo: String?, method: String?, receivedByUserId: String?, customerId: String?, receivableId: String?) = error("unused")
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
            legacy = unusedLegacy,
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
        legacy = unusedLegacy,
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
}
