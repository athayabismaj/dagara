package id.dagara.app.ui.checkout

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.CheckoutSubmitCommand
import id.dagara.app.data.model.CheckoutSubmitItem
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** RAB → checkout (Fase 11b-2): quotationId ikut preview/checkout/retry, RAB wajib online. */
class QuotationCheckoutFlowTest {
    private fun semen(qty: Int) = CartItem(
        productId = "prod-semen",
        productName = "Semen",
        unitPrice = BigDecimal("60000"),
        quantity = qty,
        unitName = "sak",
        baseUnitId = "unit-sak",
        retailBaseUnitPrice = BigDecimal("60000"),
    )

    private fun palet(qty: Int) = semen(qty).copy(
        cartItemId = "prod-semen#palet",
        isSecondaryUnit = true,
        secondaryUnitId = "unit-palet",
        secondaryUnitName = "palet",
        secondaryUnitFactor = BigDecimal("40"),
        unitName = "palet",
    )

    private fun state(items: List<CartItem>, quotationId: String? = "q-1") =
        CheckoutUiState(activeQuotationId = quotationId).recalculateCheckoutState(items, null)

    @Test
    fun offlineCheckoutFromQuotation_isRejected() {
        val plan = OfflineCheckoutPayloadPlanner.plan(state(listOf(semen(1))), listOf("unit-sak"), null, null)
        assertEquals(OfflineCheckoutPayloadPlanner.QUOTATION_OFFLINE_MESSAGE, (plan as OfflineCheckoutPlan.Rejected).reason)
    }

    @Test
    fun previewCommand_carriesActiveQuotation() {
        val items = listOf(CheckoutSubmitItem(productId = "prod-semen", quantity = BigDecimal.ONE))
        assertEquals("q-1", state(listOf(semen(1))).buildPreviewCommand(items, PaymentMethod.TUNAI).quotationId)
        assertNull(state(listOf(semen(1)), quotationId = null).buildPreviewCommand(items, PaymentMethod.TUNAI).quotationId)
    }

    @Test
    fun createQuotationCommand_keepsSelectedUnitAndQty() {
        val command = state(listOf(palet(1), semen(3)), quotationId = null).buildCreateQuotationCommand(validDays = 14).getOrThrow()
        val paletLine = command.items.single { it.unitId == "unit-palet" }
        assertEquals(0, BigDecimal.ONE.compareTo(paletLine.qty))
        val sakLine = command.items.single { it.unitId == null }
        assertEquals(0, BigDecimal("3").compareTo(sakLine.qty))
    }

    @Test
    fun pendingCheckout_persistsQuotationIdForByteIdenticalRetry() = runBlocking {
        val store = object : PendingSubmissionStore {
            var record: PendingSubmissionRecord? = null
            override suspend fun load(scope: String) = record
            override suspend fun loadByScopePrefix(scopePrefix: String) = listOfNotNull(record)
            override suspend fun save(record: PendingSubmissionRecord): Boolean { this.record = record; return true }
            override suspend fun clear(scope: String) { record = null }
            override suspend fun purgeExpired() = Unit
        }
        val command = CheckoutSubmitCommand(
            idempotencyKey = "idem-q",
            items = listOf(CheckoutSubmitItem(productId = "prod-semen", quantity = BigDecimal.ONE)),
            paymentMethod = "tunai",
            amountPaid = "60000",
            quotationId = "q-1",
        )
        CheckoutUncertainOrders(store) { 1L }.begin("order-1", command, "fp", state(listOf(semen(1))))
        val restored = CheckoutUncertainOrders(store) { 2L }.load().single()
        assertEquals("order-1", restored.orderId)
        assertEquals(command, restored.command)
    }
}
