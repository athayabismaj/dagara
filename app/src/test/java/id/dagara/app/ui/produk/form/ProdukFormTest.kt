package id.dagara.app.ui.produk.form

import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.ProductPriceTier
import id.dagara.app.ui.common.numberMeaning
import id.dagara.app.ui.produk.harga.buildPricingUpdate
import id.dagara.app.ui.produk.harga.decimal
import id.dagara.app.ui.produk.shared.testProduct
import id.dagara.app.ui.produk.shared.testStock
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProdukFormTest {
    @Test
    fun `empty form names what is missing in screen order`() {
        val check = checkProdukForm(ProdukForm(), null)
        assertEquals("Belum diisi: nama, kategori, satuan, harga retail", check.firstBlocker)
        assertFalse(check.isValid)
        assertTrue(checkProdukForm(sampleNewProdukForm(), null).isValid)
    }

    @Test
    fun `scanned code is cleaned the way the server stores it`() {
        assertEquals("ABC-123", cleanSku(" abc-123\r\n"))
        assertEquals("SKU hanya boleh huruf, angka, titik, garis bawah, dan tanda hubung.", skuError("A/B"))
        assertNull(skuError("8991234567890"))
    }

    private fun skuError(sku: String) =
        checkProdukForm(sampleNewProdukForm().copy(sku = sku), null).errors[FormField.SKU]

    @Test
    fun `second unit must differ and hold more than one`() {
        val form = sampleNewProdukForm().copy(hasSecondUnit = true, secondFactor = "1")
        val same = checkProdukForm(form.copy(secondUnit = form.unit), null).errors
        assertEquals("Harus berbeda dari satuan dasar.", same[FormField.SECOND_UNIT])
        assertEquals("Isinya harus lebih dari 1.", same[FormField.SECOND_FACTOR])
        val other = form.copy(secondUnit = FormOption("u2", "palet"), secondFactor = "1,5")
        assertTrue(checkProdukForm(other, null).isValid)
        assertTrue(checkProdukForm(other.copy(secondFactor = "5,85"), null).isValid)
        assertEquals(
            "Paling banyak 2 angka di belakang koma.",
            checkProdukForm(other.copy(secondFactor = "5,855"), null).errors[FormField.SECOND_FACTOR],
        )
        assertTrue("dimatikan = tidak diperiksa", checkProdukForm(form.copy(hasSecondUnit = false), null).isValid)
    }

    @Test
    fun `untouched edit has no changes and rebase keeps typed values`() {
        val base = sampleProdukBase()
        assertTrue(changedParts(base.form, base).isEmpty())
        assertTrue(changedParts(base.form.copy(minStock = "20,00"), base).isEmpty())
        val typed = base.form.copy(name = "Baru")
        val latest = base.copy(form = base.form.copy(name = "Lain", minStock = "30"))
        val merged = rebaseProdukForm(typed, base, latest)
        assertEquals("Baru", merged.name)
        assertEquals("30", merged.minStock)
        assertEquals(listOf("nama jadi Lain", "stok minimum jadi 30"), describeProdukChanges(base, latest))
    }

    private fun oldProduct(quantity: String, discount: String) = ProductCatalogDetail(
        product = testProduct("p-1", "Kabel", priceRetail = "1500", priceContractor = "1400").copy(
            baseUnitId = "meter",
            secondaryUnitId = "rol",
            secondaryUnitName = "rol",
            secondaryUnitFactor = BigDecimal(quantity),
            minStock = BigDecimal(quantity),
            catalogDiscountType = "PERCENTAGE",
            catalogDiscountValue = BigDecimal(discount),
            priceTiers = listOf(ProductPriceTier(minQty = BigDecimal(quantity), unitPrice = BigDecimal("1300"))),
        ),
        stock = testStock("10", CatalogStockStatus.SAFE).copy(avgCost = 1_000),
        retail = null,
        updatedAt = "v1",
        categoryId = "cat-1",
    )

    @Test
    fun `membuka lalu menyimpan nilai lama tanpa mengubah apa pun tidak mengubah angkanya`() {
        listOf("1500", "1500.00", "12500", "1.50", "2.5", "1.333", "1234.56", "1500000").forEach { quantity ->
            listOf("1.5", "12.50", "10").forEach { discount ->
                val base = oldProduct(quantity, discount).toProdukBase()
                assertTrue(changedParts(base.form, base).isEmpty())
                val price = buildPricingUpdate(base.form.price, base.price).pricing
                assertEquals(quantity, 0, BigDecimal(quantity).compareTo(price.tiers.single().minQty))
                assertEquals(discount, 0, BigDecimal(discount).compareTo(price.discount!!.value))
                assertEquals(1500L to 1400L, price.retail to price.contractor)
                val body = base.form.toRequest(base).toString()
                assertEquals(quantity, 0, BigDecimal(quantity).compareTo(base.form.minStock.decimal()))
                assertTrue(body, body.contains(BigDecimal(quantity).stripTrailingZeros().toPlainString()))
                assertNull("tidak ada arti lain", numberMeaning(base.form.minStock))
            }
        }
    }

    @Test
    fun `isi satuan kedua lama yang terlalu rinci dijelaskan tanpa menahan perubahan lain`() {
        val base = oldProduct("5.8555", "10").toProdukBase()
        val renamed = base.form.copy(name = "Kabel NYM")
        assertTrue(checkProdukForm(renamed, base).isValid)
        assertEquals(
            "Kasir belum bisa menjual per rol, hanya per meter. Ganti isinya menjadi paling banyak 2 angka di belakang koma, misalnya 5,86.",
            storedSecondUnitProblem(renamed.copy(unit = FormOption("meter", "meter")), base),
        )
        // Dikurangi satu angka masih terlalu rinci dan sekarang menahan simpan; dibetulkan menjadi 5,86 diterima.
        val shorter = base.form.copy(secondFactor = "5,855")
        assertNull(storedSecondUnitProblem(shorter, base))
        assertEquals("Paling banyak 2 angka di belakang koma.", checkProdukForm(shorter, base).errors[FormField.SECOND_FACTOR])
        val fixed = base.form.copy(secondFactor = "5,86")
        assertTrue(checkProdukForm(fixed, base).isValid)
        assertNull(storedSecondUnitProblem(fixed, base))
        assertNull(storedSecondUnitProblem(base.form.copy(hasSecondUnit = false), base))
    }

    @Test
    fun `isi satuan kedua lama yang tidak lebih dari satu juga dijelaskan`() {
        val base = oldProduct("1", "10").toProdukBase()
        assertTrue(storedSecondUnitProblem(base.form, base)!!.endsWith("Ganti isinya menjadi lebih dari 1, atau matikan satuan kedua."))
        // 1,001 dibulatkan menjadi 1, jadi tidak ada contoh yang disarankan.
        val tiny = oldProduct("1.001", "10").toProdukBase()
        assertTrue(storedSecondUnitProblem(tiny.form, tiny)!!.endsWith("paling banyak 2 angka di belakang koma."))
        assertNull(oldProduct("5.85", "10").toProdukBase().let { storedSecondUnitProblem(it.form, it) })
    }

    @Test
    fun `stok awal dan minimum yang belum terbaca menahan simpan`() {
        val check = checkProdukForm(sampleNewProdukForm().copy(openingStock = "1.500.0", minStock = "1.50.0"), null)
        assertEquals(setOf(FormField.OPENING_STOCK, FormField.MIN_STOCK), check.errors.keys)
        assertFalse(check.isValid)
        assertEquals("1500", sampleNewProdukForm().copy(openingStock = "1.500").openingQuantity!!.toPlainString())
    }
}
