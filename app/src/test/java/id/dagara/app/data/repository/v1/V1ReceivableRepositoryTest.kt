package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.CreateBatchReceivablePaymentCommand
import id.dagara.app.data.model.CreateOpeningReceivableCommand
import id.dagara.app.data.model.CreateReceivableAdjustmentCommand
import id.dagara.app.data.model.CreateReceivablePaymentCommand
import id.dagara.app.data.model.ReverseReceivablePaymentCommand
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.CreateBatchReceivablePaymentV1RequestDto
import id.dagara.app.data.remote.v1.CreateReceivablePaymentV1RequestDto
import id.dagara.app.data.remote.v1.CreateStandaloneReceivableV1RequestDto
import id.dagara.app.data.remote.v1.CustomerReceivableSummaryV1Dto
import id.dagara.app.data.remote.v1.ReceivablePaymentAllocationV1Dto
import id.dagara.app.data.remote.v1.ReceivablePaymentReceiptV1Dto
import id.dagara.app.data.remote.v1.ReceivablePaymentV1Dto
import id.dagara.app.data.remote.v1.ReceivableV1Api
import id.dagara.app.data.remote.v1.ReceivableV1Dto
import id.dagara.app.data.remote.v1.ReverseReceivablePaymentV1RequestDto
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class V1ReceivableRepositoryTest {

    private class FakeApi : ReceivableV1Api {
        val paymentRequests = mutableListOf<CreateReceivablePaymentV1RequestDto>()
        val batchPaymentRequests = mutableListOf<CreateBatchReceivablePaymentV1RequestDto>()
        val openingRequests = mutableListOf<CreateStandaloneReceivableV1RequestDto>()
        val adjustmentRequests = mutableListOf<CreateStandaloneReceivableV1RequestDto>()
        val reverseRequests = mutableListOf<Pair<String, ReverseReceivablePaymentV1RequestDto>>()
        var paymentResponse: () -> Response<ApiEnvelope<ReceivablePaymentV1Dto>> = { error("unused") }
        var batchPaymentResponse: () -> Response<ApiEnvelope<ReceivablePaymentV1Dto>> = { error("unused") }
        var detailPaymentResponse: (String) -> Response<ApiEnvelope<ReceivablePaymentV1Dto>> = { error("unused") }
        var payments: List<ReceivablePaymentV1Dto> = emptyList()
        var summaries: List<CustomerReceivableSummaryV1Dto> = emptyList()
        var lastListMethod: String? = null
        var lastListEntryType: String? = null
        var lastListSearch: String? = null
        var lastDueFilter: String? = "unset"

        override suspend fun list(page: Int, limit: Int, customerId: String?, status: String?, dueFilter: String?, dueFrom: String?, dueTo: String?, search: String?): Response<ApiEnvelope<List<ReceivableV1Dto>>> {
            lastDueFilter = dueFilter
            return Response.success(ApiEnvelope(listOf(ReceivableV1Dto(id = "r-1", amount = 300_000, paidAmount = 100_000, remainingAmount = 200_000, status = "PARTIAL"))))
        }
        var lastSummaryQuery: Triple<Int, Int, String?>? = null
        var summaryMeta: JsonObject? = null
        override suspend fun customerSummaries(page: Int, limit: Int, dueFilter: String?): Response<ApiEnvelope<List<CustomerReceivableSummaryV1Dto>>> {
            lastSummaryQuery = Triple(page, limit, dueFilter)
            return Response.success(ApiEnvelope(summaries, meta = summaryMeta))
        }
        override suspend fun detail(id: String): Response<ApiEnvelope<ReceivableV1Dto>> = error("unused")
        override suspend fun createOpeningBalance(request: CreateStandaloneReceivableV1RequestDto): Response<ApiEnvelope<ReceivableV1Dto>> {
            openingRequests += request
            return Response.success(
                ApiEnvelope(
                    ReceivableV1Dto(
                        id = "r-open-1",
                        receivableNumber = "OBR-13122026-01-001",
                        customerId = request.customerId,
                        customerCode = "CUS-0001",
                        customerName = "Budi",
                        source = "OPENING_BALANCE",
                        amount = request.amount,
                        remainingAmount = request.amount,
                        status = "UNPAID",
                    ),
                ),
            )
        }
        override suspend fun createAdjustment(request: CreateStandaloneReceivableV1RequestDto): Response<ApiEnvelope<ReceivableV1Dto>> {
            adjustmentRequests += request
            return Response.success(
                ApiEnvelope(
                    ReceivableV1Dto(
                        id = "r-adj-1",
                        receivableNumber = "OBR-13122026-01-002",
                        customerId = request.customerId,
                        customerCode = "CUS-0001",
                        customerName = "Budi",
                        source = "ADJUSTMENT",
                        amount = request.amount,
                        remainingAmount = request.amount,
                        status = "UNPAID",
                    ),
                ),
            )
        }
        override suspend fun reversePayment(id: String, request: ReverseReceivablePaymentV1RequestDto): Response<ApiEnvelope<ReceivablePaymentV1Dto>> {
            reverseRequests += id to request
            return Response.success(
                ApiEnvelope(
                    payment("p-rev-1", "Budi", "Owner Demo", statusAfter = "UNPAID").copy(
                        entryType = "REVERSAL",
                        reversesPaymentId = id,
                        amount = -100_000L,
                        balanceAfter = 300_000L,
                    ),
                ),
            )
        }
        override suspend fun createPayment(request: CreateReceivablePaymentV1RequestDto): Response<ApiEnvelope<ReceivablePaymentV1Dto>> {
            paymentRequests += request
            return paymentResponse()
        }
        override suspend fun createBatchPayment(request: CreateBatchReceivablePaymentV1RequestDto): Response<ApiEnvelope<ReceivablePaymentV1Dto>> {
            batchPaymentRequests += request
            return batchPaymentResponse()
        }
        override suspend fun paymentDetail(id: String): Response<ApiEnvelope<ReceivablePaymentV1Dto>> {
            return detailPaymentResponse(id)
        }
        override suspend fun listPayments(page: Int, limit: Int, dateFrom: String?, dateTo: String?, method: String?, receivedByUserId: String?, customerId: String?, receivableId: String?, entryType: String?, search: String?): Response<ApiEnvelope<List<ReceivablePaymentV1Dto>>> {
            lastListMethod = method
            lastListEntryType = entryType
            lastListSearch = search
            return Response.success(ApiEnvelope(payments))
        }
        override suspend fun paymentReceipt(id: String) =
            Response.success(ApiEnvelope(ReceivablePaymentReceiptV1Dto(payment = payment(id, "Budi", "Kasir Satu"), receivableRemaining = 50_000)))
    }

    private fun repo(api: FakeApi) = V1ReceivableRepository(apiProvider = { api })

    @Test
    fun payment_mapsUiMethodToContract_andReturnsRcpReceipt() = runBlocking {
        val api = FakeApi()
        api.paymentResponse = {
            Response.success(ApiEnvelope(payment("p-1", "Budi", "Kasir Satu"), meta = buildJsonObject { put("idempotentReplay", JsonPrimitive(true)) }))
        }
        val result = repo(api).createReceivablePayment(
            CreateReceivablePaymentCommand("r-1", BigDecimal("100000"), "tunai", " ", null, "idem-1")
        )
        val receipt = (result as RepositoryResult.Success).data
        assertEquals("RCP-10122026-01-001", receipt.paymentNumber)
        assertEquals("tunai", receipt.method)
        assertEquals(0, BigDecimal("200000").compareTo(receipt.receivableRemainingAmount))
        assertTrue(receipt.idempotentReplay)
        assertEquals(CreateReceivablePaymentV1RequestDto("idem-1", "r-1", 100_000, "CASH"), api.paymentRequests.single())
        repo(api).createReceivablePayment(CreateReceivablePaymentCommand("r-1", BigDecimal("100000"), "tunai", null, null, "idem-1", cashSessionId = "s-1"))
        assertEquals("s-1", api.paymentRequests.last().cashSessionId)
    }

    @Test
    fun payment_errorMessageComesFromCode() = runBlocking {
        val api = FakeApi()
        api.paymentResponse = {
            Response.error(409, """{"error":{"code":"SESSION_NOT_OPEN","message":"server text"}}""".toResponseBody("application/json".toMediaType()))
        }
        val error = repo(api).createReceivablePayment(
            CreateReceivablePaymentCommand("r-1", BigDecimal("1000"), "tunai", null, null, "idem-2")
        ) as RepositoryResult.Error
        assertEquals("SESSION_NOT_OPEN", error.code)
        assertEquals("Buka shift dulu untuk menerima tunai.", error.message)
    }

    @Test
    fun fractionalPayment_isRejectedLocally() = runBlocking {
        val api = FakeApi()
        val error = repo(api).createReceivablePayment(
            CreateReceivablePaymentCommand("r-1", BigDecimal("1000.50"), "tunai", null, null, "idem-3")
        ) as RepositoryResult.Error
        assertEquals("VALIDATION_ERROR", error.code)
        assertTrue(api.paymentRequests.isEmpty())
    }

    @Test
    fun paymentHistory_appliesUnsupportedFiltersOnPage_andMethodToContract() = runBlocking {
        val api = FakeApi()
        api.payments = listOf(
            payment("p-1", "Budi Santoso", "Kasir Satu", statusAfter = "PAID"),
            payment("p-2", "Ani", "Kasir Dua", method = "QRIS"),
        )
        val page = repo(api).getReceivablePayments(method = "tunai", customerSearch = "budi", status = "PAID") as RepositoryResult.Success
        assertEquals("CASH", api.lastListMethod)
        assertEquals(listOf("p-1"), page.data.data.map { it.id })
        assertEquals("tunai", page.data.data.single().method)
        assertEquals("TRX-10122026-01-005", page.data.data.single().transactionId)
    }

    @Test
    fun customerSummaries_askServerForPageAndDueFilter_andKeepItsTotals() = runBlocking {
        val api = FakeApi()
        api.summaries = listOf(CustomerReceivableSummaryV1Dto(customerId = "c-9", outstandingAmount = 9_000L))
        api.summaryMeta = Json.parseToJsonElement("""{"page":3,"limit":100,"total":201,"totalPages":3}""").jsonObject
        val result = repo(api).getCustomerSummaries(page = 3, limit = 500, dueFilter = "overdue") as RepositoryResult.Success
        assertEquals(Triple(3, 100, "OVERDUE"), api.lastSummaryQuery)
        assertEquals(listOf("c-9"), result.data.data.map { it.customerId })
        assertEquals(201L, result.data.total)
        assertEquals(3, result.data.totalPages)
    }

    @Test
    fun receivables_dueFilterAllIsOmitted_andReceiptUsesServerRemaining() = runBlocking {
        val api = FakeApi()
        val repository = repo(api)
        val list = repository.getReceivables(dueFilter = "ALL") as RepositoryResult.Success
        assertEquals(null, api.lastDueFilter)
        assertEquals(0, BigDecimal("200000").compareTo(list.data.data.single().remainingAmount))
        val receipt = repository.getReceivablePaymentReceipt("p-9") as RepositoryResult.Success
        assertEquals(0, BigDecimal("50000").compareTo(receipt.data.payment.receivableRemainingAmount))
    }

    @Test
    fun openingBalanceAdjustmentAndReversal_mapObrAndCustomerCode() = runBlocking {
        val api = FakeApi()
        val repository = repo(api)

        val opening = repository.createOpeningBalance(
            CreateOpeningReceivableCommand(
                customerId = "c-1",
                amount = BigDecimal("500000"),
                debtDate = "2026-12-01",
                dueDate = "2026-12-31",
                legacyInvoiceNumber = "INV-OLD-01",
                notes = "Saldo awal migrasi",
            ),
        ) as RepositoryResult.Success
        assertEquals("OBR-13122026-01-001", opening.data.receivableNumber)
        assertEquals("CUS-0001", opening.data.customerCode)
        assertEquals(500_000L, api.openingRequests.single().amount)

        val adjusted = repository.createAdjustment(
            CreateReceivableAdjustmentCommand(
                customerId = "c-1",
                amount = BigDecimal("75000"),
                debtDate = "2026-12-13",
                dueDate = "2026-12-31",
                reference = "ADJ-001",
                reason = "Selisih nota manual",
            ),
        ) as RepositoryResult.Success
        assertEquals("OBR-13122026-01-002", adjusted.data.receivableNumber)
        assertEquals("ADJ-001", api.adjustmentRequests.single().reference)

        val invalidReverse = repository.reverseReceivablePayment(
            ReverseReceivablePaymentCommand(paymentId = "p-1", reason = "abc", idempotencyKey = "rev-k1"),
        ) as RepositoryResult.Error
        assertEquals("REVERSAL_REASON_TOO_SHORT", invalidReverse.code)

        val reversed = repository.reverseReceivablePayment(
            ReverseReceivablePaymentCommand(paymentId = "p-1", reason = "Salah nominal input", idempotencyKey = "rev-k2"),
        ) as RepositoryResult.Success
        assertEquals("REVERSAL", reversed.data.entryType)
        assertEquals("p-1", reversed.data.reversedPaymentId)
        assertEquals("p-1" to ReverseReceivablePaymentV1RequestDto("rev-k2", "Salah nominal input"), api.reverseRequests.single())

        repository.reverseReceivablePayment(ReverseReceivablePaymentCommand("p-1", "Salah nominal input", "rev-k3", cashSessionId = "s-2"))
        assertEquals("s-2", api.reverseRequests.last().second.cashSessionId)
    }

    @Test
    fun customerSummaries_mapsCusCodeContractorAndCreditLimit() = runBlocking {
        val api = FakeApi()
        api.summaries = listOf(
            CustomerReceivableSummaryV1Dto(
                customerId = "c-1",
                customerCode = "CUS-0042",
                customerName = "CV Maju",
                customerPhone = "08123",
                isContractor = true,
                creditLimit = 10_000_000L,
                outstandingAmount = 3_500_000L,
                overdueCount = 1L,
                earliestDueDate = "2026-12-20",
            ),
        )
        val summary = (repo(api).getCustomerSummaries() as RepositoryResult.Success).data.data.single()
        assertEquals("CUS-0042", summary.customerCode)
        assertEquals("08123", summary.customerPhone)
        assertTrue(summary.isContractor)
        assertEquals(0, BigDecimal("10000000").compareTo(summary.creditLimit))
    }

    @Test
    fun batchPayment_handlesNullableReceivableIdAndMapsAllocations() = runBlocking {
        val api = FakeApi()
        api.batchPaymentResponse = {
            Response.success(
                ApiEnvelope(
                    ReceivablePaymentV1Dto(
                        id = "batch-1",
                        paymentNumber = "RCP-21122026-010",
                        isBatch = true,
                        allocationCount = 2,
                        receivableId = null,
                        receivableSource = null,
                        customerId = "c-1",
                        customerName = "UD Sinar Abadi",
                        amount = 250_000L,
                        method = "TRANSFER",
                        balanceBefore = 500_000L,
                        balanceAfter = 250_000L,
                        statusAfter = "PARTIAL",
                        paidAt = "2026-12-21T03:00:00Z",
                        receivedByName = "Hendra",
                        allocations = listOf(
                            ReceivablePaymentAllocationV1Dto(
                                id = "al-1",
                                allocationOrder = 1,
                                receivableId = "r-1",
                                receivableNumber = "TRX-01",
                                amount = 150_000L,
                                balanceBefore = 150_000L,
                                balanceAfter = 0L,
                                statusAfter = "PAID",
                            ),
                            ReceivablePaymentAllocationV1Dto(
                                id = "al-2",
                                allocationOrder = 2,
                                receivableId = "r-2",
                                receivableNumber = "TRX-02",
                                amount = 100_000L,
                                balanceBefore = 350_000L,
                                balanceAfter = 250_000L,
                                statusAfter = "PARTIAL",
                            ),
                        ),
                    ),
                    meta = buildJsonObject { put("idempotentReplay", JsonPrimitive(true)) },
                ),
            )
        }
        val res = repo(api).createBatchReceivablePayment(
            CreateBatchReceivablePaymentCommand(
                customerId = "c-1",
                amount = BigDecimal("250000"),
                method = "transfer",
                reference = "TRF-123",
                notes = "Cicilan",
                receivableIds = listOf("r-1", "r-2"),
                idempotencyKey = "batch-idem-1",
            ),
        ) as RepositoryResult.Success
        assertTrue(res.data.isBatch)
        assertEquals(2, res.data.allocationCount)
        assertEquals(2, res.data.allocations.size)
        assertEquals("", res.data.receivableId)
        assertTrue(res.data.idempotentReplay)
        assertEquals("TRANSFER", api.batchPaymentRequests.single().method)
        assertEquals(listOf("r-1", "r-2"), api.batchPaymentRequests.single().receivableIds)
    }

    @Test
    fun paymentDetail_andErrorDetailParsers_workAsContracted() = runBlocking {
        val api = FakeApi()
        api.detailPaymentResponse = { id ->
            Response.success(
                ApiEnvelope(
                    payment(id, "UD Sinar Abadi", "Hendra", method = "QRIS", statusAfter = "PARTIAL").copy(
                        isBatch = true,
                        allocationCount = 3,
                        receivableId = null,
                        receivableSource = null,
                        allocations = listOf(
                            ReceivablePaymentAllocationV1Dto(id = "a1", receivableId = "r1", receivableNumber = "TRX-1", amount = 50_000L),
                        ),
                    ),
                ),
            )
        }
        val detail = (repo(api).getReceivablePaymentDetail("b-1") as RepositoryResult.Success).data
        assertTrue(detail.isBatch)
        assertEquals(3, detail.allocationCount)
        assertEquals("qris", detail.method)
        assertEquals("SALE", detail.source)
        assertEquals(1, detail.allocations.size)

        val blockerJson = Json.decodeFromString<JsonObject>(
            """{"blockingItems":[{"receivableId":"r-1","documentNumber":"TRX-01122026-01-001","latestPaymentId":"p-2","latestPaymentNumber":"RCP-21122026-006","latestBatchId":null}]}"""
        )
        val blockers = V1ReceivableRepository.parseBatchReversalBlockers(blockerJson)
        assertEquals(1, blockers.size)
        assertEquals("TRX-01122026-01-001", blockers.single().documentNumber)
        assertEquals("RCP-21122026-006", blockers.single().latestPaymentNumber)

        val partOfBatchJson = Json.decodeFromString<JsonObject>(
            """{"batchId":"batch-99","paymentNumber":"RCP-21122026-005"}"""
        )
        val partInfo = V1ReceivableRepository.parsePaymentPartOfBatch(partOfBatchJson)
        assertEquals("batch-99", partInfo?.batchId)
        assertEquals("RCP-21122026-005", partInfo?.paymentNumber)
    }
}

private fun payment(id: String, customer: String, receiver: String, method: String = "CASH", statusAfter: String = "PARTIAL") =
    ReceivablePaymentV1Dto(
        id = id, paymentNumber = "RCP-10122026-01-001", receivableId = "r-1", customerName = customer,
        amount = 100_000, method = method, balanceBefore = 300_000, balanceAfter = 200_000,
        statusAfter = statusAfter, paidAt = "2026-12-10T02:00:00Z", receivedByName = receiver,
        transactionId = "01a25f09-e6b8-73a1-950e-b28c27469048", transactionReceiptNumber = "TRX-10122026-01-005",
    )
