package id.dagara.app.ui.produk.form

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
}
