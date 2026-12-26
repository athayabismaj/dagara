package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.CheckoutPreviewCommand
import id.dagara.app.data.model.CheckoutSubmitCommand
import id.dagara.app.data.model.CheckoutSubmitItem
import id.dagara.app.data.model.CreateManagerApprovalCommand
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.ManagerApprovalResourceType
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.remote.v1.ApproverOptionDto
import id.dagara.app.data.remote.v1.CashierTransactionDto
import id.dagara.app.data.remote.v1.CheckoutPreviewDto
import id.dagara.app.data.remote.v1.CheckoutPreviewRequestDto
import id.dagara.app.data.remote.v1.CheckoutRequestDto
import id.dagara.app.data.remote.v1.CheckoutV1Api
import id.dagara.app.data.remote.v1.CreateManagerApprovalRequestDto
import id.dagara.app.data.remote.v1.ManagerApprovalDto
import id.dagara.app.data.remote.v1.ReceiptSequenceDto
import id.dagara.app.data.repository.RepositoryResult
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

class V1CheckoutRepositoryTest {

    private class FakeApi : CheckoutV1Api {
        val previewRequests = mutableListOf<CheckoutPreviewRequestDto>()
        val checkoutRequests = mutableListOf<CheckoutRequestDto>()
        val approvalRequests = mutableListOf<CreateManagerApprovalRequestDto>()
        var checkoutResponse: () -> Response<ApiEnvelope<CashierTransactionDto>> = {
            Response.success(ApiEnvelope(CashierTransactionDto(id = "tx-1", receiptNumber = "TRX-09122026-01-007", amountTendered = 200_000, changeAmount = 12_500)))
        }
        var approvers = listOf(ApproverOptionDto("m-owner", "Owner Demo"))
        var approvalResponse: () -> Response<ApiEnvelope<ManagerApprovalDto>> = {
            val r = approvalRequests.last()
            Response.success(ApiEnvelope(ManagerApprovalDto(approvalId = "ap-1", action = r.action, resourceType = r.resourceType, resourceId = r.resourceId)))
        }

        override suspend fun preview(request: CheckoutPreviewRequestDto): Response<ApiEnvelope<CheckoutPreviewDto>> {
            previewRequests += request
            return Response.success(ApiEnvelope(CheckoutPreviewDto(checkoutAttemptId = "att-1", grossSubtotal = 187_500, total = 187_500)))
        }
        override suspend fun checkout(request: CheckoutRequestDto, deviceId: String): Response<ApiEnvelope<CashierTransactionDto>> {
            checkoutRequests += request
            return checkoutResponse()
        }
        override suspend fun receiptSequenceNext(deviceId: String, date: String?): Response<ApiEnvelope<ReceiptSequenceDto>> = error("unused")
        override suspend fun listApprovers() = Response.success(ApiEnvelope(approvers))
        override suspend fun createManagerApproval(request: CreateManagerApprovalRequestDto, deviceId: String): Response<ApiEnvelope<ManagerApprovalDto>> {
            approvalRequests += request
            return approvalResponse()
        }
    }

    private fun error(status: Int, code: String, details: String = "{}") = Response.error<ApiEnvelope<CashierTransactionDto>>(
        status,
        """{"error":{"code":"$code","message":"pesan server","details":$details}}""".toResponseBody("application/json".toMediaType()),
    )

    private val item = CheckoutSubmitItem(
        productId = "p-1",
        quantity = BigDecimal("2.50"),
        discountRequest = CheckoutDiscount(DiscountType.PERCENTAGE, BigDecimal("15.00")),
    )

    private fun command(key: String = "idem-1") = CheckoutSubmitCommand(
        idempotencyKey = key,
        items = listOf(item),
        paymentMethod = "tunai",
        amountPaid = "200000",
        receiptNumber = "TRX-09122026-01-007",
        receiptIssuedAt = "2026-12-09T10:00:00+07:00",
        deviceId = "android-abc",
        expectedTotal = 187_500,
        checkoutAttemptId = "att-1",
        managerApprovalId = "ap-1",
    )

    @Test
    fun preview_sendsPaymentTypeAndCashFlag() = runBlocking {
        val api = FakeApi()
        val result = V1CheckoutRepository({ api }, { "android-abc" }).previewCheckout(
            CheckoutPreviewCommand(items = listOf(item), paymentType = "DOWN_PAYMENT", hasCashPayment = true, customerId = "c-1"),
        )
        assertEquals(187_500L, (result as RepositoryResult.Success).data.serverTotal)
        val sent = api.previewRequests.single()
        assertEquals("DOWN_PAYMENT", sent.paymentType)
        assertTrue(sent.hasCashPayment)
        assertEquals(BigDecimal("2.5"), sent.items.single().qty)
        assertEquals("PERCENTAGE", sent.items.single().discount?.type)
    }

    @Test
    fun checkout_sendsExpectedTotalKeyReceiptAndApproval() = runBlocking {
        val api = FakeApi()
        val result = V1CheckoutRepository({ api }, { "unused" }).submitCheckout(command())
        val receipt = (result as RepositoryResult.Success).data
        assertEquals("TRX-09122026-01-007", receipt.receiptNumber)
        assertEquals("12500", receipt.changeAmount)
        val sent = api.checkoutRequests.single()
        assertEquals("idem-1", sent.idempotencyKey)
        assertEquals(187_500L, sent.expectedTotal)
        assertEquals("att-1", sent.checkoutAttemptId)
        assertEquals("ap-1", sent.managerApprovalId)
        assertEquals("PAID", sent.paymentType)
        assertEquals(null, sent.dueDays)
    }

    @Test
    fun quotationId_isSentInPreviewAndCheckout_andQuotationErrorsHaveMessages() = runBlocking {
        val api = FakeApi()
        val repository = V1CheckoutRepository({ api }, { "android-abc" })
        repository.previewCheckout(CheckoutPreviewCommand(items = listOf(item), quotationId = "q-1"))
        repository.submitCheckout(command().copy(quotationId = "q-1"))
        assertEquals("q-1", api.previewRequests.single().quotationId)
        assertEquals("q-1", api.checkoutRequests.single().quotationId)

        api.checkoutResponse = { error(409, "QUOTATION_NOT_CONVERTIBLE") }
        val rejected = repository.submitCheckout(command("idem-2").copy(quotationId = "q-1")) as RepositoryResult.Error
        assertEquals("QUOTATION_NOT_CONVERTIBLE", rejected.code)
        assertEquals("Penawaran ini sudah tidak bisa dijual.", rejected.message)
    }

    @Test
    fun idempotentReplay_isSuccess() = runBlocking {
        val api = FakeApi()
        api.checkoutResponse = {
            Response.success(
                ApiEnvelope(
                    CashierTransactionDto(id = "tx-1", receiptNumber = "TRX-09122026-01-007"),
                    meta = buildJsonObject { put("idempotentReplay", JsonPrimitive(true)) },
                )
            )
        }
        val result = V1CheckoutRepository({ api }, { "x" }).submitCheckout(command())
        assertTrue((result as RepositoryResult.Success).data.idempotentReplay)
    }

    @Test
    fun priceChanged_keepsCodeAndDetails_withSpecificMessage() = runBlocking {
        val api = FakeApi()
        api.checkoutResponse = { error(409, "PRICE_CHANGED", """{"expectedTotal":187500,"actualTotal":195000}""") }
        val result = V1CheckoutRepository({ api }, { "x" }).submitCheckout(command()) as RepositoryResult.Error
        assertEquals("PRICE_CHANGED", result.code)
        assertEquals(PriceChangeNotice(187_500, 195_000), CheckoutV1Errors.priceChange(result.code, result.details))
        assertEquals("Harga berubah di server. Total baru Rp 195.000 (sebelumnya Rp 187.500).", result.message)
    }

    @Test
    fun stockInsufficient_usesLocalProductNames() = runBlocking {
        val api = FakeApi()
        api.checkoutResponse = { error(409, "STOCK_INSUFFICIENT", """{"items":[{"productId":"p-1","available":"1","requested":"2.5"}]}""") }
        val repo = V1CheckoutRepository({ api }, { "x" }, productNameLookup = { if (it == "p-1") "Semen 50kg" else null })
        val result = repo.submitCheckout(command()) as RepositoryResult.Error
        assertEquals("Stok kurang: Semen 50kg (sisa 1, diminta 2,5).", result.message)
    }

    @Test
    fun missingReceiptNumber_isRejectedBeforeNetwork() = runBlocking {
        val api = FakeApi()
        val result = V1CheckoutRepository({ api }, { "x" }).submitCheckout(command().copy(receiptNumber = null))
        assertEquals("RECEIPT_NUMBER_REQUIRED", (result as RepositoryResult.Error).code)
        assertTrue(api.checkoutRequests.isEmpty())
    }

    @Test
    fun approval_picksOwnerAndSendsDiscountOverrideForAttempt() = runBlocking {
        val api = FakeApi()
        val repo = V1ManagerApprovalRepository({ api }, { "android-abc" })
        val result = repo.createApproval(
            CreateManagerApprovalCommand(
                action = ManagerApprovalAction.DISCOUNT_OVERRIDE,
                resourceType = ManagerApprovalResourceType.TRANSACTION,
                resourceId = "att-1",
                approverUsername = "owner demo",
                approverPin = "123456",
            )
        )
        val grant = (result as NetworkResult.Success).data.data!!
        assertEquals("ap-1", grant.approvalId)
        assertEquals("att-1", grant.resourceId)
        val sent = api.approvalRequests.single()
        assertEquals("DISCOUNT_OVERRIDE", sent.action)
        assertEquals("TRANSACTION", sent.resourceType)
        assertEquals("m-owner", sent.approverMembershipId)
        assertTrue(!sent.toString().contains("123456"))
    }

    @Test
    fun approval_lockedOwner_propagatesCodeAndRetryAfter() = runBlocking {
        val api = FakeApi()
        api.approvalResponse = {
            Response.error(
                """{"error":{"code":"MANAGER_APPROVER_LOCKED","message":"x"}}""".toResponseBody("application/json".toMediaType()),
                okhttp3.Response.Builder()
                    .code(429).message("x").protocol(okhttp3.Protocol.HTTP_1_1)
                    .header("Retry-After", "120")
                    .request(okhttp3.Request.Builder().url("http://localhost/").build())
                    .build(),
            )
        }
        val result = V1ManagerApprovalRepository({ api }, { "d" }).createApproval(
            CreateManagerApprovalCommand(ManagerApprovalAction.DISCOUNT_OVERRIDE, ManagerApprovalResourceType.TRANSACTION, "att-1", "Owner Demo", "000000")
        ) as NetworkResult.Error
        assertEquals("MANAGER_APPROVER_LOCKED", result.code)
        assertEquals(120L, result.retryAfterSeconds)
    }

    @Test
    fun approval_multipleOwners_requiresMatchingName() = runBlocking {
        val api = FakeApi()
        api.approvers = listOf(ApproverOptionDto("m-1", "Budi"), ApproverOptionDto("m-2", "Sari"))
        val result = V1ManagerApprovalRepository({ api }, { "d" }).createApproval(
            CreateManagerApprovalCommand(ManagerApprovalAction.DISCOUNT_OVERRIDE, ManagerApprovalResourceType.TRANSACTION, "att-1", "Andi", "123456")
        ) as NetworkResult.Error
        assertEquals(V1ManagerApprovalRepository.APPROVER_NOT_FOUND, result.code)
        assertTrue(api.approvalRequests.isEmpty())
    }
}
