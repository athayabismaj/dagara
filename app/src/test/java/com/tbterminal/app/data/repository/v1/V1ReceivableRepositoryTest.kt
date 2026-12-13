package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.model.CreateOpeningReceivableCommand
import com.tbterminal.app.data.model.CreateReceivableAdjustmentCommand
import com.tbterminal.app.data.model.CreateReceivablePaymentCommand
import com.tbterminal.app.data.model.ReverseReceivablePaymentCommand
import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.v1.CreateReceivablePaymentV1RequestDto
import com.tbterminal.app.data.remote.v1.CreateStandaloneReceivableV1RequestDto
import com.tbterminal.app.data.remote.v1.CustomerReceivableSummaryV1Dto
import com.tbterminal.app.data.remote.v1.ReceivablePaymentReceiptV1Dto
import com.tbterminal.app.data.remote.v1.ReceivablePaymentV1Dto
import com.tbterminal.app.data.remote.v1.ReceivableV1Api
import com.tbterminal.app.data.remote.v1.ReceivableV1Dto
import com.tbterminal.app.data.remote.v1.ReverseReceivablePaymentV1RequestDto
import com.tbterminal.app.data.repository.ReceivableRepository
import com.tbterminal.app.data.repository.RepositoryResult
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class V1ReceivableRepositoryTest {

    private class FakeApi : ReceivableV1Api {
        val paymentRequests = mutableListOf<CreateReceivablePaymentV1RequestDto>()
        val openingRequests = mutableListOf<CreateStandaloneReceivableV1RequestDto>()
        val adjustmentRequests = mutableListOf<CreateStandaloneReceivableV1RequestDto>()
        val reverseRequests = mutableListOf<Pair<String, ReverseReceivablePaymentV1RequestDto>>()
        var paymentResponse: () -> Response<ApiEnvelope<ReceivablePaymentV1Dto>> = { error("unused") }
        var payments: List<ReceivablePaymentV1Dto> = emptyList()
        var summaries: List<CustomerReceivableSummaryV1Dto> = emptyList()
        var lastListMethod: String? = null
        var lastDueFilter: String? = "unset"

        override suspend fun list(page: Int, limit: Int, customerId: String?, status: String?, dueFilter: String?, dueFrom: String?, dueTo: String?, search: String?): Response<ApiEnvelope<List<ReceivableV1Dto>>> {
            lastDueFilter = dueFilter
            return Response.success(ApiEnvelope(listOf(ReceivableV1Dto(id = "r-1", amount = 300_000, paidAmount = 100_000, remainingAmount = 200_000, status = "PARTIAL"))))
        }
        override suspend fun customerSummaries() = Response.success(ApiEnvelope(summaries))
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
        override suspend fun listPayments(page: Int, limit: Int, dateFrom: String?, dateTo: String?, method: String?, receivedByUserId: String?, customerId: String?, receivableId: String?): Response<ApiEnvelope<List<ReceivablePaymentV1Dto>>> {
            lastListMethod = method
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
        assertEquals("Buka sesi kas terlebih dahulu untuk menerima pembayaran tunai.", error.message)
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
    fun customerSummaries_arePagedAndDueFilteredOnClient() = runBlocking {
        val api = FakeApi()
        api.summaries = (1..5).map { CustomerReceivableSummaryV1Dto(customerId = "c-$it", outstandingAmount = 1000L * it, overdueCount = if (it % 2 == 0) 1 else 0) }
        val overdue = repo(api).getCustomerSummaries(page = 1, limit = 1, dueFilter = "OVERDUE") as RepositoryResult.Success
        assertEquals(listOf("c-2"), overdue.data.data.map { it.customerId })
        assertEquals(2L, overdue.data.total)
        assertEquals(2, overdue.data.totalPages)
    }

    @Test
    fun receivables_dueFilterAllIsOmitted_andReceiptUsesServerRemaining() = runBlocking {
        val api = FakeApi()
        val repository = repo(api)
        val list = repository.getReceivables(dueFilter = "ALL") as RepositoryResult.Success
        assertEquals(null, api.lastDueFilter)
        assertEquals(0, BigDecimal("200000").compareTo(list.data.data.single().remainingAmount))
        val receipt = repository.getReceivablePaymentReceipt("p-9") as RepositoryResult.Success
        assertEquals(0, BigDecimal("50000").compareTo(receipt.data.receivableRemainingAmount))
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
}

private fun payment(id: String, customer: String, receiver: String, method: String = "CASH", statusAfter: String = "PARTIAL") =
    ReceivablePaymentV1Dto(
        id = id, paymentNumber = "RCP-10122026-01-001", receivableId = "r-1", customerName = customer,
        amount = 100_000, method = method, balanceBefore = 300_000, balanceAfter = 200_000,
        statusAfter = statusAfter, paidAt = "2026-12-10T02:00:00Z", receivedByName = receiver,
        transactionId = "01a25f09-e6b8-73a1-950e-b28c27469048", transactionReceiptNumber = "TRX-10122026-01-005",
    )
