package id.dagara.app.ui.produk.detail

import id.dagara.app.data.model.CatalogEffectivePrice
import id.dagara.app.data.model.CatalogEffectiveTier
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.ProductPriceTier
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailProdukModelsTest {
    private val sample: ProductCatalogDetail = requireNotNull(sampleDetailProdukState().detail)

    private fun rows(detail: ProductCatalogDetail, cost: CostDisplay = CostDisplay.SHOWN) =
        (detailPriceRows(detail, cost) + detailStockRows(detail, cost, isFromCache = false)).associateBy { it.label }

    @Test
    fun `margins come from the server and are rounded for display`() {
        assertEquals("Margin 21%", detailHero(sample, CostDisplay.SHOWN).priceNote)
        assertEquals("margin 21%", rows(sample)["Harga retail"]?.margin)
        assertEquals("margin 16%", rows(sample)["Harga kontraktor"]?.margin)
        assertEquals("Rp 414.000", rows(sample)["Nilai stok"]?.value)
    }

    @Test
    fun `discounted product shows the net price, the struck retail price, and what the discount covers`() {
        val product = sample.product.copy(
            priceRetail = BigDecimal("112000"),
            discount = BigDecimal("5600"),
            catalogDiscountType = "PERCENTAGE",
            catalogDiscountValue = BigDecimal("5.00"),
            priceTiers = listOf(ProductPriceTier(minQty = BigDecimal("10.000"), unitPrice = BigDecimal("110000"))),
        )
        val detail = sample.copy(
            product = product,
            retail = CatalogEffectivePrice(106_400, 106_400, BigDecimal("13.53"), false),
            tiers = listOf(
                CatalogEffectiveTier(BigDecimal("10"), CatalogEffectivePrice(104_500, 104_500, BigDecimal("11.96"), false)),
            ),
        )
        val hero = detailHero(detail, CostDisplay.SHOWN)
        assertEquals("Rp 106.400", hero.price)
        assertEquals("Margin 14% · setelah diskon", hero.priceNote)
        val rows = rows(detail)
        assertEquals("Rp 112.000", rows["Harga retail"]?.struckValue)
        assertEquals("diskon 5%", rows["Harga retail"]?.value)
        assertEquals("margin 12%", rows["Grosir mulai 10 lembar"]?.margin)
        assertEquals(
            listOf(
                "Diskon juga berlaku untuk harga kontraktor dan grosir.",
                "Pelanggan kontraktor memakai harga kontraktor, bukan harga grosir.",
            ),
            detailPriceNotes(product),
        )
        assertTrue(detailPriceNotes(sample.product).isEmpty())
    }

    @Test
    fun `missing cost is explained instead of shown as zero`() {
        val detail = sample.copy(
            stock = sample.stock?.copy(avgCost = 0, stockValue = 0),
            retail = CatalogEffectivePrice(58_000, 58_000),
            contractor = CatalogEffectivePrice(55_000, 55_000),
        )
        val hero = detailHero(detail, CostDisplay.SHOWN)
        assertEquals("Tanpa HPP", hero.priceNote)
        assertEquals(DetailTone.WARNING, hero.priceNoteTone)
        assertEquals("Belum diisi", rows(detail)["Harga beli (HPP)"]?.value)
        assertEquals("Butuh harga beli", rows(detail)["Nilai stok"]?.value)
        assertNull(rows(detail)["Harga retail"]?.margin)
    }

    @Test
    fun `selling below cost is marked as a loss`() {
        val loss = detailHero(sample.copy(retail = CatalogEffectivePrice(58_000, 58_000, BigDecimal("-3.45"), true)), CostDisplay.SHOWN)
        assertEquals("Rugi 3%", loss.priceNote)
        assertEquals(DetailTone.DANGER, loss.priceNoteTone)
        val free = detailHero(sample.copy(retail = CatalogEffectivePrice(0, 0, null, true)), CostDisplay.SHOWN)
        assertEquals("Rugi", free.priceNote)
    }

    @Test
    fun `users without cost access see no cost, margin, or stock value`() {
        val rows = rows(sample, CostDisplay.HIDDEN)
        assertFalse("Harga beli (HPP)" in rows)
        assertFalse("Nilai stok" in rows)
        assertTrue(rows.values.all { it.margin == null })
        assertNull(detailHero(sample, CostDisplay.HIDDEN).priceNote)
    }

    @Test
    fun `offline copy says the cost needs internet and omits what is not stored`() {
        val offline = sample.copy(stock = null, retail = null, contractor = null)
        val rows = (detailPriceRows(offline, CostDisplay.UNAVAILABLE) +
            detailStockRows(offline, CostDisplay.UNAVAILABLE, isFromCache = true)).associateBy { it.label }
        assertEquals("Butuh internet", rows["Harga beli (HPP)"]?.value)
        assertEquals("Butuh internet", rows["Nilai stok"]?.value)
        assertFalse("Terakhir dihitung" in rows)
        val hero = detailHero(offline, CostDisplay.UNAVAILABLE)
        assertEquals("—", hero.quantity)
        assertEquals("Belum diketahui", hero.stockNote)
    }

    @Test
    fun `optional rows follow the product`() {
        val product = sample.product.copy(
            priceContractor = BigDecimal.ZERO,
            secondaryUnitName = "dus",
            secondaryUnitFactor = BigDecimal("12.000"),
        )
        val rows = rows(sample.copy(product = product, stock = sample.stock?.copy(lastCountedAt = "2026-12-12T05:00:00Z")))
        assertEquals("Ikut harga retail", rows["Harga kontraktor"]?.value)
        assertEquals("1 dus = 12 lembar", rows["Satuan kedua"]?.value)
        val tooPrecise = sample.copy(product = product.copy(secondaryUnitFactor = BigDecimal("5.8555")))
        assertEquals("1 dus = 5,8555 lembar (belum bisa dijual, betulkan di Edit produk)", rows(tooPrecise)["Satuan kedua"]?.value)
        assertEquals("12 Des 2026", rows["Terakhir dihitung"]?.value)
        assertEquals("Belum pernah", rows(sample)["Terakhir dihitung"]?.value)
    }
}
