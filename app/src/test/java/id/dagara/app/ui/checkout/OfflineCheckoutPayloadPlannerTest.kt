package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.remote.v1.SyncEntityRefDto
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineCheckoutPayloadPlannerTest {
    private fun semen(qty: Int) = CartItem(
        productId = "prod-semen",
        productName = "Semen",
        unitPrice = BigDecimal("60000"),
        quantity = qty,
        unitName = "sak",
        baseUnitId = "unit-sak",
        retailBaseUnitPrice = BigDecimal("60000"),
    )

    private val budi = Customer(
        id = "cgid-budi", name = "Budi", phone = null, address = null, isContractor = false,
        creditLimit = BigDecimal.ZERO, paymentTermDays = 0, isActive = true, createdAt = "", updatedAt = "",
    )

    private fun state(
        items: List<CartItem>,
        method: PaymentMethod = PaymentMethod.TUNAI,
        customer: Customer? = null,
    ) = CheckoutUiState(
        selectedPaymentMethod = method, selectedCustomer = customer, businessToday = LocalDate.of(2027, 1, 1),
    ).recalculateCheckoutState(items, null)

    private fun ready(plan: OfflineCheckoutPlan) = plan as OfflineCheckoutPlan.Ready

    @Test
    fun cashSale_sendsTenderedCash_andSettlesChangeLikeServer() {
        val s = state(listOf(semen(3))).copy(amountPaidInput = "200000")
        val data = ready(OfflineCheckoutPayloadPlanner.plan(s, listOf("unit-sak"), null, notes = null)).data
        assertEquals("PAID", data.paymentType)
        assertEquals(listOf("CASH" to 200_000L), data.payments.map { it.method to it.amount })
        assertEquals(180_000L, data.totals.total)
        assertEquals(180_000L, data.totals.paidAmount)
        assertEquals(20_000L, data.totals.changeAmount)
        val item = data.items.single()
        assertEquals("NONE", item.discountSource)
        assertEquals("unit-sak", item.unitId)
        assertEquals(180_000L, item.grossAmount)
        assertNull(data.dueDate)
    }

    @Test
    fun itemNote_isSentOffline() {
        val items = listOf(semen(1).copy(note = " potong 3 meter "), semen(1).copy(productId = "p-2", cartItemId = "p-2", note = " "))
        val data = ready(OfflineCheckoutPayloadPlanner.plan(state(items).copy(amountPaidInput = "120000"), listOf("unit-sak", "unit-sak"), null, null)).data
        assertEquals(listOf("potong 3 meter", null), data.items.map { it.note })
    }

    @Test
    fun catalogDiscount_isSentAsCatalogSourceWithoutDiscountRequest() {
        val item = semen(3).copy(catalogDiscountType = "PERCENTAGE", catalogDiscountValue = BigDecimal("2.5"))
        val data = ready(OfflineCheckoutPayloadPlanner.plan(state(listOf(item)), listOf("unit-sak"), null, null)).data
        val line = data.items.single()
        assertEquals("CATALOG", line.discountSource)
        assertNull(line.discount)
        assertEquals(4_500L, line.discountAmount)
        assertEquals(175_500L, data.totals.total)
    }

    @Test
    fun manualDiscount_isRejectedOffline() {
        val item = semen(1).copy(
            discountRequest = CheckoutDiscount(DiscountType.FIXED_AMOUNT, BigDecimal("1000")),
            hasManualDiscountOverride = true,
        )
        val plan = OfflineCheckoutPayloadPlanner.plan(state(listOf(item)), listOf("unit-sak"), null, null)
        assertEquals(OfflineCheckoutPayloadPlanner.MANUAL_DISCOUNT_OFFLINE_MESSAGE, (plan as OfflineCheckoutPlan.Rejected).reason)

        val txDiscount = state(listOf(semen(1))).copy(transactionDiscount = CheckoutDiscount(DiscountType.PERCENTAGE, BigDecimal("5")))
        assertTrue(OfflineCheckoutPayloadPlanner.plan(txDiscount, listOf("unit-sak"), null, null) is OfflineCheckoutPlan.Rejected)
    }

    @Test
    fun credit_hasNoPayments_fullRemaining_andCustomerRef() {
        val ref = SyncEntityRefDto(clientGeneratedId = "cgid-budi")
        val s = state(listOf(semen(2)), PaymentMethod.HUTANG, budi)
        val data = ready(OfflineCheckoutPayloadPlanner.plan(s, listOf("unit-sak"), ref, notes = "Pelanggan: Budi")).data
        assertEquals("CREDIT", data.paymentType)
        assertTrue(data.payments.isEmpty())
        assertEquals(0L, data.totals.paidAmount)
        assertEquals(120_000L, data.totals.remainingAmount)
        assertEquals(ref, data.customerRef)
        assertEquals(LocalDate.of(2027, 1, 15), data.dueDate)
        assertEquals("Pelanggan: Budi", data.notes)
    }

    @Test
    fun downPayment_sendsCashDeposit() {
        val s = state(listOf(semen(2)), PaymentMethod.DP, budi.copy(paymentTermDays = 7)).copy(amountPaidInput = "50000")
        val data = ready(OfflineCheckoutPayloadPlanner.plan(s, listOf("unit-sak"), null, null)).data
        assertEquals("DOWN_PAYMENT", data.paymentType)
        assertEquals(listOf("CASH" to 50_000L), data.payments.map { it.method to it.amount })
        assertEquals(70_000L, data.totals.remainingAmount)
        assertEquals(LocalDate.of(2027, 1, 8), data.dueDate)
    }

    @Test
    fun everyItemCarriesItsNameAtSale_shortenedToTheServerLimit() {
        val long = semen(1).copy(productId = "prod-besi", productName = "  " + "Besi ".repeat(40))
        val data = ready(OfflineCheckoutPayloadPlanner.plan(state(listOf(semen(1), long)), listOf("unit-sak", "unit-sak"), null, null)).data
        assertEquals("Semen", data.items[0].productName)
        assertEquals("Besi ".repeat(30), data.items[1].productName)
    }
}
