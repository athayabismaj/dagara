package id.dagara.app.ui.kasir.keranjang

import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.DiscountType
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CartItemNotice
import id.dagara.app.ui.checkout.CartProduct
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.DiscountApproval
import id.dagara.app.ui.checkout.DiscountTarget
import id.dagara.app.ui.checkout.HeldCart
import id.dagara.app.ui.checkout.PosCatalogUiState
import id.dagara.app.ui.checkout.Product
import id.dagara.app.ui.checkout.discountFingerprint
import id.dagara.app.ui.checkout.recalculateCheckoutState
import id.dagara.app.ui.kasir.jual.KasirPayBar
import id.dagara.app.ui.kasir.jual.payBar
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tulisan di Keranjang: satuan, harga, sisa stok, diskon, dan rincian. */
class KeranjangModelsTest {
    private val now = Instant.parse("2026-12-26T03:30:00Z").toEpochMilli()
    private val zone = ZoneId.of("Asia/Jakarta")

    private fun sak(quantity: String = "2") =
        CartItem("semen", "Semen", BigDecimal("64000"), BigDecimal(quantity), unitName = "Sak", secondaryUnitName = "Palet", secondaryUnitFactor = BigDecimal("40"))

    private fun palet(quantity: String = "2") = sak(quantity).copy(
        cartItemId = "semen__sec", unitName = "Palet", isSecondaryUnit = true, unitPrice = BigDecimal("2560000"), baseUnitPrice = BigDecimal("64000"), baseUnitName = "Sak",
    )

    private fun cart(vararg items: CartItem, stock: String? = null, discount: CheckoutDiscount? = null, limit: String = "5") = CheckoutUiState(
        hasActiveCashSession = true,
        cashierDiscountLimitPct = BigDecimal(limit),
        catalog = PosCatalogUiState(isLocal = true, syncedAt = Instant.parse("2026-12-26T02:32:00Z")),
        cartProducts = stock?.let { mapOf("semen" to CartProduct(Product("semen", "Semen", BigDecimal("64000"), stockQty = BigDecimal(it)), true)) }.orEmpty(),
    ).recalculateCheckoutState(items.toList(), discount)

    private fun CheckoutUiState.rows() = keranjangRows(now, zone)
    private fun CheckoutUiState.alerts() = rows().map { row -> row.alerts.map { it.text to it.isBlocking } }
    private fun percent(value: String) = CheckoutDiscount(DiscountType.PERCENTAGE, BigDecimal(value))

    @Test fun `barang bersatuan kedua menulis isinya dalam satuan dasar`() {
        val row = cart(palet("2.5")).rows().single()
        assertEquals("2,5 palet = 100 sak", row.conversion)
        assertEquals("Sak" to "Palet", row.units)
        assertEquals("Rp 2.560.000 / palet", row.price)
        assertEquals("2,5 palet × Rp 2.560.000", row.amount)
        assertEquals("Rp 6.400.000", row.total)
        assertNull(cart(sak()).rows().single().conversion)
    }

    @Test fun `dua palet sama dengan 80 sak, kurang di stok 79 dan cukup di 80`() {
        assertEquals(listOf(listOf("Stok kurang, tinggal 1 palet (79 sak)" to true)), cart(palet(), stock = "79").alerts())
        assertEquals(listOf(emptyList<Any>()), cart(palet(), stock = "80").alerts())
        assertEquals("Stok 1 barang kurang", (cart(palet(), stock = "79").payBar() as KasirPayBar.Pay).problemLabel)
        assertTrue((cart(palet(), stock = "80").payBar() as KasirPayBar.Pay).isPayEnabled)
    }

    @Test fun `sak dan palet dari barang yang sama dihitung bersama`() {
        val both = cart(sak("1"), palet("2"), stock = "80")
        assertEquals(listOf("Stok kurang, tinggal 80 sak" to true), both.alerts()[0])
        assertEquals(listOf("Stok kurang, tinggal 2 palet" to true), both.alerts()[1])
    }

    @Test fun `offline stok lama hanya peringatan dan menyebut jamnya`() {
        val offline = cart(sak("5"), stock = "3").copy(isOfflineMode = true)
        assertEquals(listOf(listOf("Stok per 09.32 tinggal 3 sak" to false)), offline.alerts())
        assertTrue((offline.payBar() as KasirPayBar.Pay).isPayEnabled)
    }

    @Test fun `harga dan jumlah yang berubah menyebut yang lama dan yang baru`() {
        val changed = sak("7").copy(notice = CartItemNotice(BigDecimal("60000"), BigDecimal("10"), BigDecimal("7")))
        assertEquals(
            listOf(listOf("Harga berubah, dari Rp 60.000 jadi Rp 64.000" to false, "Jumlah 10 jadi 7, stok tinggal 7 sak" to false)),
            cart(changed).alerts(),
        )
    }

    @Test fun `transaksi diparkir menandai paling banyak dua barang dan menyebut sisanya`() {
        val items = (1..4).map { sak().copy(cartItemId = "$it", productName = "Barang $it", notice = CartItemNotice(previousUnitPrice = BigDecimal("60000"))) }
        val held = HeldCart(note = "Budi", items = items, subtotal = BigDecimal.ONE, finalTotal = BigDecimal.ONE)
        assertEquals(
            listOf("Barang 1: harga berubah, dari Rp 60.000 jadi Rp 64.000", "Barang 2: harga berubah, dari Rp 60.000 jadi Rp 64.000", "Harga 2 barang lain juga berubah"),
            held.priceAlerts().map { it.text },
        )
        assertTrue(held.copy(items = listOf(sak())).priceAlerts().isEmpty())
    }

    @Test fun `diskon di atas batas menyebut statusnya sampai disetujui`() {
        val over = cart(sak().copy(discountRequest = percent("15"), hasManualDiscountOverride = true))
        assertEquals("Diskon 15% · −Rp 19.200 · perlu persetujuan pemilik", over.rows().single().discount!!.text)
        val approved = over.copy(discountApproval = DiscountApproval("a", "i", over.discountFingerprint!!, now + 1))
        assertEquals("Diskon 15% · −Rp 19.200 · disetujui pemilik", approved.rows().single().discount!!.text)
        assertFalse(approved.rows().single().discount!!.needsApproval)
        assertTrue(approved.copy(discountApproval = approved.discountApproval!!.copy(expiresAtMillis = now)).rows().single().discount!!.needsApproval)
    }

    @Test fun `rincian menulis diskon nota dan pesanan belum pasti tidak diberi tanda`() {
        val nota = cart(sak(), discount = percent("2,5".replace(',', '.')))
        assertEquals("2,5% · −Rp 3.200", nota.rincianRows(now).first { it.kind == RincianKind.NOTA_DISCOUNT }.value)
        assertNull(cart(sak()).rincianRows(now).first { it.kind == RincianKind.NOTA_DISCOUNT }.value)
        val uncertain = cart(sak("5"), stock = "1").copy(activeOrderId = "o1", uncertainOrderIds = setOf("o1"))
        assertTrue(uncertain.rows().single().alerts.isEmpty())
        assertFalse(uncertain.isCartEditable)
    }

    @Test fun `isian diskon membaca persen berkoma dan rupiah bulat`() {
        fun percentOf(text: String) = text.fold(DiskonInput()) { input, char -> input.typed(input.text + char) }.toDiscount()?.value?.toPlainString()
        fun rupiahOf(text: String) = text.fold(DiskonInput(isPercent = false)) { input, char -> input.typed(input.text + char) }
        assertEquals("2.5", percentOf("2,5"))
        assertEquals("2.5", percentOf("2.5"))
        assertEquals("15", percentOf("15"))
        assertNull(percentOf("0"))
        assertNull(percentOf(""))
        assertEquals("15000", rupiahOf("15.000").toDiscount()!!.value.toPlainString())
        assertEquals(DiscountType.FIXED_AMOUNT, rupiahOf("15000").toDiscount()!!.type)
        assertTrue(rupiahOf("1500,50").hasRupiahComma)
    }

    @Test fun `pratinjau diskon menolak yang terlalu besar dan yang berkoma`() {
        val state = cart(sak())
        val target = DiscountTarget.Item("semen")
        fun preview(input: DiskonInput) = state.previewDiscount(target, input, now)
        assertEquals("Rupiah ditulis tanpa koma", preview(DiskonInput(false, "1500,5")).problem)
        assertEquals("Diskon terlalu besar", preview(DiskonInput(false, "128001")).problem)
        assertEquals("Diskon terlalu besar", preview(DiskonInput(true, "101")).problem)
        preview(DiskonInput(true, "5")).let {
            assertEquals("Rp 128.000", it.base)
            assertEquals("Rp 121.600", it.result)
            assertFalse(it.needsApproval)
            assertTrue(it.limit, it.limit.endsWith("Sisa diskon tanpa persetujuan: Rp 6.400."))
        }
        assertTrue(preview(DiskonInput(true, "5,01")).needsApproval)
        assertEquals("Setiap diskon perlu disetujui pemilik.", cart(sak(), limit = "0").previewDiscount(target, DiskonInput(), now).limit)
    }
}
