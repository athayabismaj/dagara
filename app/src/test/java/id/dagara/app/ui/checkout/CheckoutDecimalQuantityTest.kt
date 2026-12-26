package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CashTransactionItem
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Jumlah berkoma dari nota atau penawaran tidak dibulatkan (T-9 di rencana kasir). */
class CheckoutDecimalQuantityTest {
    private fun line(qty: String, unitId: String = "u1") = CashTransactionItem(
        productId = "p1", productName = "Kabel", unitId = unitId, unitName = "meter", quantity = BigDecimal(qty),
        priceAtTransaction = BigDecimal("8000"), subtotal = BigDecimal("8000").multiply(BigDecimal(qty)), note = null,
    )

    private fun copied(qty: String, stock: String) = buildCheckoutReorderPlan(
        transactionItems = listOf(line(qty)),
        resolvedProducts = mapOf(
            "p1" to ReorderResolvedProduct(
                Product("p1", "Kabel", BigDecimal("8000"), sku = "KBL", unitName = "meter", stockQty = BigDecimal(stock))
            )
        ),
    )

    @Test fun `jumlah desimal disalin apa adanya`() {
        assertEquals("2.5", copied("2.50", stock = "100").items.single().quantity.toString())
        assertEquals("0.4", copied("0.4", stock = "100").items.single().quantity.toString())
        assertEquals("3", copied("3.00", stock = "100").items.single().quantity.toString())
    }

    @Test fun `jumlah desimal yang pas dengan stok tidak dikurangi`() {
        val plan = copied("2.5", stock = "2.5")
        assertEquals("2.5", plan.items.single().quantity.toString())
        assertTrue(plan.adjustedItems.isEmpty())
    }

    @Test fun `jumlah berkoma yang melebihi stok dikurangi dan diberitahukan`() {
        val plan = copied("7.5", stock = "4.25")
        assertEquals("4", plan.items.single().quantity.toString())
        assertEquals(listOf("Kabel (7,5 -> 4)"), plan.adjustedItems)
        assertEquals("0.25", copied("2.5", stock = "0.25").items.single().quantity.toString())
    }

    @Test fun `harga dan kiriman memakai jumlah berkoma yang sama`() {
        val item = copied("2.5", stock = "100").items.single()
        val priced = CheckoutUiState().recalculateCheckoutState(listOf(item), null)
        assertEquals(0, BigDecimal("20000").compareTo(priced.finalTotal))

        val sent = resolveOnlineCheckoutItems(priced.cartItems) as OnlineCheckoutItemsResult.Success
        assertEquals("2.5", sent.items.single().quantity.toPlainString())
    }

    @Test fun `lebih dari dua angka di belakang koma ditolak sebelum dikirim`() {
        val item = copied("2.5", stock = "100").items.single()
        assertTrue(resolveOnlineCheckoutItems(listOf(item.copy(quantity = BigDecimal("2.555")))) is OnlineCheckoutItemsResult.Error)
        val roll = item.copy(
            quantity = BigDecimal("0.33"), isSecondaryUnit = true, secondaryUnitId = "u2", secondaryUnitFactor = BigDecimal("2.5"),
        )
        assertTrue("0,33 x 2,5 = 0,825 satuan dasar", resolveOnlineCheckoutItems(listOf(roll)) is OnlineCheckoutItemsResult.Error)
    }

    /** Bila tulisannya berubah, pesanan belum pasti dari versi sebelumnya mendapat kunci baru dan bisa tersimpan dua kali. */
    @Test fun `sidik kiriman untuk jumlah bulat sama dengan versi aplikasi sebelumnya`() {
        fun fingerprint(quantity: BigDecimal) = buildOnlineCheckoutIdempotencyFingerprint(
            items = listOf(CartItem("p1", "Semen", BigDecimal("70000"), quantity, note = "antar")),
            paymentMethod = PaymentMethod.TUNAI, amountPaid = BigDecimal("700000"), paymentLines = null, isSplitDpMode = false,
            customerId = null, notes = null, transactionDiscount = null, checkoutAttemptId = null, managerApprovalId = null,
        )
        val written = "tunai|700000|false|||||||p1:10::false::antar;"
        assertEquals(written, fingerprint(BigDecimal("10")))
        assertEquals(written, fingerprint(BigDecimal("10.00")))
        assertEquals(written.replace(":10:", ":2.5:"), fingerprint(BigDecimal("2.50")))
    }

    @Test fun `draf versi sebelumnya terbaca dan jumlah berkoma tersimpan utuh`() {
        val state = CheckoutUiState().recalculateCheckoutState(
            listOf(copied("2.5", stock = "100").items.single(), CartItem("p2", "Semen", BigDecimal("70000"), 12)), null,
        )
        val json = CheckoutCartDraftCodec.encodeActiveCart(state)!!
        assertTrue("jumlah bulat ditulis seperti dulu", "\"quantity\":12" in json)
        assertEquals(state.cartItems.map { it.quantity }, CheckoutCartDraftCodec.decodeActiveCart(json)!!.items.map { it.quantity })
    }

    @Test fun `tulisan jumlah memakai koma`() {
        assertEquals("2,5", BigDecimal("2.50").toQuantityText())
        assertEquals("100", BigDecimal("1E+2").toQuantityText())
    }
}
