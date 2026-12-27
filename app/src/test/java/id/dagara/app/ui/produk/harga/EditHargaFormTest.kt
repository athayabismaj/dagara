package id.dagara.app.ui.produk.harga

import id.dagara.app.domain.pricing.PricingSettings
import id.dagara.app.ui.common.UNREADABLE_NUMBER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditHargaFormTest {
    private val base = sampleEditHargaState().base!!
    private val form = base.form

    private fun check(form: PriceForm) = checkPriceForm(form, base)
    private fun tiers(vararg rows: Pair<String, String>) =
        form.copy(tiers = rows.mapIndexed { index, (qty, price) -> TierInput(index + 1, qty, price) })

    @Test
    fun `server data without edits is valid and counts no change`() {
        assertTrue(check(form).isValid)
        assertEquals(0, countChanges(form, base))
        assertFalse(hasUnsavedInput(form, base))
    }

    @Test
    fun `angka yang belum terbaca menahan simpan, bukan dianggap kosong`() {
        val tier = check(tiers("1.50.0" to "9000"))
        assertEquals(UNREADABLE_NUMBER, tier.tiers.single().minQty!!.message)
        assertTrue(tier.hasErrors)
        val discount = check(form.copy(discountKind = DiscountKind.PERCENT, discountValue = "1.50.0"))
        assertEquals(UNREADABLE_NUMBER, discount.discount!!.message)
        assertFalse(discount.discount!!.isMissing)
    }

    @Test
    fun `angka bertitik tersimpan seperti artinya`() {
        val update = buildPricingUpdate(tiers("1.500" to "9000", "12.500" to "8600"), base)
        assertEquals(listOf("1500", "12500"), update.pricing.tiers.map { it.minQty.toPlainString() })
    }

    @Test
    fun `wrong tier is reported on its own row and column`() {
        val bad = check(tiers("1" to "9000", "100" to "9000", "50" to "9600"))
        assertEquals("Harus lebih dari 1 pcs.", bad.tiers[0].minQty!!.message)
        assertEquals("Harus lebih murah dari Tingkat 1 (Rp 9.000).", bad.tiers[1].price!!.message)
        assertEquals("Harus lebih dari Tingkat 2 (100 pcs).", bad.tiers[2].minQty!!.message)
        assertEquals("Harus di bawah harga retail Rp 9.500.", bad.tiers[2].price!!.message)
        assertEquals("Betulkan Tingkat 1.", bad.firstBlocker)
        assertNull(check(tiers("100" to "9000", "500" to "8600")).firstBlocker)
    }

    @Test
    fun `new tier doubles the last quantity and is only missing, not wrong`() {
        val added = form.withNewTier()
        assertEquals("1000", added.tiers.last().minQty)
        val check = check(added)
        assertFalse(check.hasErrors)
        assertEquals("Lengkapi Tingkat 3 atau hapus.", check.firstBlocker)
        assertEquals("10", form.copy(tiers = emptyList()).withNewTier().tiers.single().minQty)
        var full = form
        repeat(20) { full = full.withNewTier() }
        assertEquals(MAX_TIERS, full.tiers.size)
    }

    @Test
    fun `discount limits follow the lowest price`() {
        fun discount(kind: DiscountKind, value: String) = check(form.copy(discountKind = kind, discountValue = value)).discount
        assertNull(discount(DiscountKind.PERCENT, "99"))
        assertEquals("Diskon harus 1% sampai 99%.", discount(DiscountKind.PERCENT, "0,5")!!.message)
        assertEquals("Diskon harus 1% sampai 99%.", discount(DiscountKind.PERCENT, "100")!!.message)
        assertNull(discount(DiscountKind.NOMINAL, "8599"))
        assertEquals(
            "Diskon harus di bawah harga terendah, Rp 8.600 (Tingkat 2).",
            discount(DiscountKind.NOMINAL, "8600")!!.message,
        )
        assertTrue(discount(DiscountKind.PERCENT, "")!!.isMissing)
    }

    @Test
    fun `changing cost needs a reason and clearing it means not filled`() {
        val changed = form.copy(cost = "7600")
        assertEquals("Tulis alasan mengubah harga beli.", check(changed).firstBlocker)
        val ready = changed.copy(costReason = " Nota salah ")
        assertTrue(check(ready).isValid)
        assertEquals("Nota salah", buildPricingUpdate(ready, base).cost!!.reason)
        assertEquals(0L, buildPricingUpdate(ready.copy(cost = ""), base).cost!!.newUnitCost)
        assertNull(buildPricingUpdate(form.copy(retail = "9800"), base).cost)
    }

    @Test
    fun `each changed price is counted once`() {
        assertEquals(1, countChanges(form.copy(retail = "9800"), base))
        assertEquals(1, countChanges(form.copy(contractor = ""), base))
        assertEquals(1, countChanges(form.copy(discountKind = DiscountKind.PERCENT, discountValue = "5"), base))
        assertEquals(1, countChanges(form.copy(tiers = form.tiers.dropLast(1)), base))
        assertEquals(1, countChanges(tiers("100" to "8900", "500" to "8600"), base))
        assertEquals(2, countChanges(form.copy(tiers = emptyList()), base))
    }

    @Test
    fun `preview includes discount and warns about loss without blocking`() {
        val typed = form.copy(discountKind = DiscountKind.PERCENT, discountValue = "5", tiers = tiers("100" to "7000").tiers)
        val check = check(typed)
        val preview = previewPrices(typed, check, PricingSettings())
        assertEquals(9_025L, preview.retail.effectivePrice)
        assertEquals(18, preview.retail.roundedPercent)
        assertEquals(9_025L - 6_650L, preview.savingOf(preview.tiers.single()!!))
        assertTrue(preview.hasLoss)
        assertTrue(check.isValid)
    }

    @Test
    fun `rebase keeps edited fields and follows the server elsewhere`() {
        val edited = form.copy(retail = "9800")
        val latest = base.copy(
            updatedAt = "baru",
            cost = 7_500,
            form = form.copy(cost = "7500", retail = "9700", contractor = "9100", tiers = emptyList()),
        )
        val merged = rebaseForm(edited, base, latest)
        assertEquals("9800", merged.retail)
        assertEquals("9100", merged.contractor)
        assertEquals("7500", merged.cost)
        assertTrue(merged.tiers.isEmpty())
        assertEquals(
            listOf("harga beli jadi Rp 7.500", "harga retail jadi Rp 9.700", "harga kontraktor jadi Rp 9.100", "harga grosir berubah"),
            describeServerChanges(base, latest),
        )
        assertTrue(base.copy(updatedAt = "baru", photoUrl = "x").hasSamePrices(base))
        assertFalse(latest.hasSamePrices(base))
    }
}
