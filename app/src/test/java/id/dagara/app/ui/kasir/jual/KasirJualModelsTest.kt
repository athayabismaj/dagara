package id.dagara.app.ui.kasir.jual

import id.dagara.app.ui.barcode.RepeatedScanFilter
import id.dagara.app.ui.checkout.ActiveCashSessionUi
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CartProduct
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.PosCatalogUiState
import id.dagara.app.ui.checkout.Product
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KasirJualModelsTest {
    private val zone = ZoneId.of("Asia/Jakarta")
    private val now = Instant.parse("2026-12-25T03:30:00Z") // 10.30 WIB

    private fun line(qty: String, secondary: Boolean = false, id: String = "p1", factor: String = "40") = CartItem(
        productId = id,
        productName = "Semen",
        unitPrice = BigDecimal("64000"),
        quantity = BigDecimal(qty),
        unitName = if (secondary) "Palet" else "Sak",
        cartItemId = if (secondary) "${id}__sec" else id,
        secondaryUnitName = "Palet",
        secondaryUnitFactor = BigDecimal(factor),
        isSecondaryUnit = secondary,
    )

    private fun state(vararg items: CartItem, stock: String = "100", active: Boolean = true, offline: Boolean = false) = CheckoutUiState(
        cartItems = items.toList(),
        cartProducts = mapOf(
            "p1" to CartProduct(Product("p1", "Semen", BigDecimal("64000"), unitName = "Sak", stockQty = BigDecimal(stock)), active),
        ),
        hasActiveCashSession = true,
        isOfflineMode = offline,
        finalTotal = BigDecimal("181000"),
    )

    @Test
    fun `lingkaran jumlah menulis kedua baris tanpa menjumlahkannya`() {
        assertEquals("3", cartBadges(listOf(line("3"))).getValue("p1").circleText)
        assertEquals("2 palet", cartBadges(listOf(line("2", secondary = true))).getValue("p1").circleText)
        // Urutan baris di keranjang tidak mengubah tulisannya.
        val both = cartBadges(listOf(line("2", secondary = true), line("3"))).getValue("p1")
        assertEquals("3 + 2 palet", both.circleText)
        assertEquals("Di keranjang: 3 sak dan 2 palet", both.description)
        assertEquals("2,5", cartBadges(listOf(line("2.5"))).getValue("p1").circleText)
        assertTrue(cartBadges(emptyList()).isEmpty())
    }

    @Test
    fun `stok kurang menghitung semua baris produk dalam satuan dasar`() {
        // 2 palet = 80, ditambah 21 = 101 dari 100.
        val short = state(line("21"), line("2", secondary = true))
        assertEquals("Stok Semen tinggal 100 sak. Kurangi jumlahnya.", short.cartProblems().summary())
        assertTrue(state(line("20"), line("2", secondary = true)).cartProblems().isEmpty())
    }

    @Test
    fun `stok kurang dan produk nonaktif menghalangi, juga saat offline`() {
        assertEquals("Stok Semen habis. Hapus dari keranjang.", state(line("5"), stock = "0", offline = true).cartProblems().summary())
        assertEquals("Stok Semen tinggal 3 sak. Kurangi jumlahnya.", state(line("5"), stock = "3", offline = true).cartProblems().summary())
        assertEquals("Stok Semen habis. Hapus dari keranjang.", state(line("5"), stock = "0").cartProblems().summary())
        assertEquals(
            "Semen sudah tidak dijual. Hapus dari keranjang.",
            state(line("5"), active = false, offline = true).cartProblems().summary(),
        )
    }

    @Test
    fun `barang yang belum dikenal HP tidak dianggap bermasalah`() {
        assertTrue(state(line("5", id = "lain")).cartProblems().isEmpty())
    }

    @Test
    fun `bilah bayar memakai total akhir dan nonaktif bila ada masalah`() {
        val ready = state(line("2")).payBar() as KasirPayBar.Pay
        assertEquals(BigDecimal("181000"), ready.total)
        assertEquals(1, ready.kindCount)
        assertTrue(ready.isPayEnabled)

        val short = state(line("2"), stock = "1").payBar() as KasirPayBar.Pay
        assertFalse(short.isPayEnabled)
        assertFalse((state(line("2")).copy(isLoading = true).payBar() as KasirPayBar.Pay).isPayEnabled)
    }

    @Test
    fun `tanpa shift bilah meminta buka shift, dan selama diperiksa tidak bisa membayar`() {
        val closed = state(line("2")).copy(hasActiveCashSession = false)
        assertEquals(KasirPayBar.NeedShift(canOpen = true, hasCart = true), closed.payBar())
        assertEquals(KasirPayBar.NeedShift(canOpen = false, hasCart = true), closed.copy(canOpenCashSession = false).payBar())
        assertFalse((closed.copy(isCashSessionLoading = true).payBar() as KasirPayBar.Pay).isPayEnabled)
        assertEquals(KasirPayBar.Hidden, state().payBar())
    }

    @Test
    fun `pesanan yang belum pasti hanya bisa diperiksa lagi walau stoknya sudah berubah`() {
        val uncertain = state(line("2"), stock = "0").copy(activeOrderId = "o1", uncertainOrderIds = setOf("o1"))
        val bar = uncertain.payBar() as KasirPayBar.Pay
        assertTrue(bar.isUncertain && bar.isPayEnabled)
        assertNull(bar.problem)
        assertFalse((uncertain.copy(checkingOrderId = "o1").payBar() as KasirPayBar.Pay).isPayEnabled)
    }

    @Test
    fun `umur data tampil hanya saat offline atau sinkron gagal`() {
        val catalog = PosCatalogUiState(isLocal = true, syncedAt = Instant.parse("2026-12-25T02:32:00Z"))
        assertNull(catalog.freshnessText(isOffline = false, now, zone))
        assertEquals("Harga dan stok per 09.32", catalog.freshnessText(isOffline = true, now, zone))
        assertEquals("Harga dan stok per 09.32", catalog.copy(refreshFailed = true).freshnessText(isOffline = false, now, zone))
        assertEquals(
            "Harga dan stok per 18 Des, 17.05",
            catalog.copy(syncedAt = Instant.parse("2026-12-18T10:05:00Z")).freshnessText(isOffline = true, now, zone),
        )
        assertNull(catalog.copy(syncedAt = null).freshnessText(isOffline = true, now, zone))
    }

    @Test
    fun `pengingat shift hanya untuk shift dari hari sebelumnya`() {
        fun opened(at: String) = state().copy(
            activeCashSession = ActiveCashSessionUi(null, "s1", "u1", at, BigDecimal.ZERO, "OPEN"),
        )
        // 23.30 WIB tanggal 24.
        assertEquals("24 Des", opened("2026-12-24T16:30:00Z").unclosedShiftDate(now, zone))
        // 00.10 WIB tanggal 25 masih tanggal 24 menurut UTC.
        assertNull(opened("2026-12-24T17:10:00Z").unclosedShiftDate(now, zone))
        assertEquals("18 Des", opened("2026-12-18T08:00:00+07:00").unclosedShiftDate(now, zone))
        assertNull(opened("bukan tanggal").unclosedShiftDate(now, zone))
        assertNull(opened("2026-12-18T08:00:00+07:00").copy(hasActiveCashSession = false).unclosedShiftDate(now, zone))
    }

    @Test
    fun `stok menipis mengikuti stok minimum, habis juga saat offline`() {
        fun product(stock: String, min: String) = Product("p", "P", BigDecimal.TEN, stockQty = BigDecimal(stock), minStock = BigDecimal(min))
        assertEquals(StockLevel.LOW, product("9", "10").stockLevel())
        assertEquals(StockLevel.AVAILABLE, product("9", "0").stockLevel())
        assertEquals("Habis", product("0", "10").stockText(isOffline = false))
        assertEquals("Habis", product("0", "10").stockText(isOffline = true))
        // Belum pernah dicatat: tetap bisa dijual saat offline, dan angkanya tidak pernah tampil minus.
        val unrecorded = product("-3", "0").copy(isStockKnown = false)
        assertEquals("Stok 0", unrecorded.stockText(isOffline = true))
        assertEquals("Habis", unrecorded.stockText(isOffline = false))
    }

    @Test
    fun `barcode yang sama diterima lagi setelah tidak terlihat satu setengah detik`() {
        val filter = RepeatedScanFilter()
        assertTrue(filter.accept("A", 0))
        // Terus terlihat selama dua detik: tetap dihitung satu kali.
        listOf(500L, 1_000L, 1_500L, 2_000L).forEach { assertFalse(filter.accept("A", it)) }
        assertTrue(filter.accept("B", 2_100))
        assertTrue(filter.accept("A", 2_200))
        assertTrue(filter.accept("A", 3_700))
    }

    @Test
    fun `ketukan kedua yang menyusul cepat diabaikan`() {
        var time = 5_000L
        var count = 0
        val guard = TapGuard(now = { time })
        guard.run { count++ }
        time += 300
        guard.run { count++ }
        assertEquals(1, count)
        time += 800
        guard.run { count++ }
        assertEquals(2, count)
    }
}
