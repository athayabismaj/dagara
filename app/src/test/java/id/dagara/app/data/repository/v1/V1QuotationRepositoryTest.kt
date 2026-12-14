package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.CreateQuotationCommand
import id.dagara.app.data.model.CreateQuotationItemCommand
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.CreateQuotationV1RequestDto
import id.dagara.app.data.remote.v1.QuotationItemV1Dto
import id.dagara.app.data.remote.v1.QuotationV1Api
import id.dagara.app.data.remote.v1.QuotationV1Dto
import id.dagara.app.data.remote.v1.UpdateQuotationStatusV1RequestDto
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class V1QuotationRepositoryTest {

    private class FakeApi : QuotationV1Api {
        val created = mutableListOf<CreateQuotationV1RequestDto>()
        val statusUpdates = mutableListOf<Pair<String, String>>()
        var detail = QuotationV1Dto(id = "q-1")
        override suspend fun list(page: Int, limit: Int, status: String?, startDate: String?, endDate: String?, search: String?) =
            Response.success(ApiEnvelope(listOf(QuotationV1Dto(id = "q-1", quotationNumber = "RAB-10122026-001", status = "EXPIRED", storedStatus = "SENT", total = 500_000))))
        override suspend fun create(request: CreateQuotationV1RequestDto): Response<ApiEnvelope<QuotationV1Dto>> {
            created += request
            return Response.success(ApiEnvelope(detail))
        }
        override suspend fun detail(id: String) = Response.success(ApiEnvelope(detail))
        override suspend fun updateStatus(id: String, request: UpdateQuotationStatusV1RequestDto): Response<ApiEnvelope<QuotationV1Dto>> {
            statusUpdates += id to request.status
            return Response.success(ApiEnvelope(detail.copy(status = request.status)))
        }
    }

    @Test
    fun create_sendsUnitIdQtyInSelectedUnitAndManualDiscount() = runBlocking {
        val api = FakeApi()
        V1QuotationRepository { api }.createQuotation(
            CreateQuotationCommand(
                items = listOf(
                    CreateQuotationItemCommand("p-semen", BigDecimal("1.00"), unitId = "u-palet"),
                    CreateQuotationItemCommand("p-semen", BigDecimal("3"), discountRequest = CheckoutDiscount(DiscountType.FIXED_AMOUNT, BigDecimal("500"))),
                ),
                customerName = "  Pak Budi ",
                validDays = 400,
            )
        )
        val sent = api.created.single()
        assertEquals("u-palet", sent.items[0].unitId)
        assertEquals(BigDecimal("1"), sent.items[0].qty)
        assertNull(sent.items[1].unitId)
        assertEquals("FIXED_AMOUNT", sent.items[1].discount?.type)
        assertEquals("Pak Budi", sent.customerName)
        assertEquals(365, sent.validDays)
    }

    @Test
    fun expiredListRow_showsStoredStatus_soUiMarksExpiryFromValidUntil() = runBlocking {
        val page = V1QuotationRepository { FakeApi() }.getQuotations() as RepositoryResult.Success
        val row = page.data.data.single()
        assertEquals(QuotationStatus.SENT, row.status)
        assertEquals(0, BigDecimal("500000").compareTo(row.total))
    }

    @Test
    fun convertedIsNeverSentByClient_onlySentOrCancelled() = runBlocking {
        val api = FakeApi()
        val repository = V1QuotationRepository { api }
        val converted = repository.updateQuotationStatus("q-1", QuotationStatus.CONVERTED, "tx-1") as RepositoryResult.Error
        assertEquals("QUOTATION_INVALID_STATUS_TRANSITION", converted.code)
        assertTrue(api.statusUpdates.isEmpty())
        repository.updateQuotationStatus("q-1", QuotationStatus.SENT)
        assertEquals(listOf("q-1" to "SENT"), api.statusUpdates)
    }

    @Test
    fun detail_keepsOnlyManualItemDiscountForCart() = runBlocking {
        val api = FakeApi()
        api.detail = QuotationV1Dto(
            id = "q-1",
            items = listOf(
                QuotationItemV1Dto(productId = "p-1", unitId = "u-1", unitSymbol = "sak", quantity = BigDecimal("2"), unitPrice = 60_000, discountSource = "CATALOG", discountType = "PERCENTAGE", discountValue = BigDecimal("5"), discountAmount = 6_000, subtotal = 114_000),
                QuotationItemV1Dto(productId = "p-2", quantity = BigDecimal("1"), unitPrice = 10_000, discountSource = "MANUAL", discountType = "FIXED_AMOUNT", discountValue = BigDecimal("1000"), discountAmount = 1_000, subtotal = 9_000),
            ),
        )
        val detail = (V1QuotationRepository { api }.getQuotationById("q-1") as RepositoryResult.Success).data
        assertNull(detail.items[0].discountType)
        assertEquals("sak", detail.items[0].unitName)
        assertEquals(DiscountType.FIXED_AMOUNT, detail.items[1].discountType)
    }
}
