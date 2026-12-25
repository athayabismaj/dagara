package id.dagara.app.ui.produk.sesuaikan

import id.dagara.app.data.model.StockPosition
import id.dagara.app.data.repository.UnsentSales
import id.dagara.app.data.validation.limitChars
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SesuaikanStokFormTest {
    private val today = LocalDate.of(2026, 12, 24)
    private val stock = sampleSesuaikanStock.copy(quantity = "20", version = 5)

    private fun form(type: AdjustType, quantity: String, notes: String = "Alasan", cost: String = "", second: Boolean = false) =
        AdjustForm(type = type, quantity = quantity, notes = notes, unitCost = cost, inSecondUnit = second, date = "2026-12-24")

    private fun assertQuantity(expected: String, actual: BigDecimal?) =
        assertEquals("$expected != $actual", 0, BigDecimal(expected).compareTo(actual))

    private fun content(form: AdjustForm, basis: StockBasis = stock) = form.toContent(basis)

    // ---------- yang dikirim ----------

    @Test fun `rusak mengirim sisa stok, bukan jumlah rusaknya`() {
        assertEquals("18", content(form(AdjustType.DAMAGE, "2")).quantity)
        // Contoh di teks bantuan: stok 20, masuk 10, pecah 2, sisa 28. Pembelian dibatalkan menarik 10, menjadi 18.
        val damaged = form(AdjustType.DAMAGE, "2").result(stock.copy(quantity = "30"))!!
        assertQuantity("28", damaged.after)
        assertQuantity("18", damaged.after - BigDecimal.TEN)
        assertTrue(typeConsequence(AdjustType.DAMAGE)!!.contains("stok 20, barang masuk 10, pecah 2, sisa 28"))
        assertTrue(typeConsequence(AdjustType.DAMAGE)!!.contains("hutang ke supplier tidak ikut berkurang"))
    }

    @Test fun `opname dan koreksi mengirim angka yang diisi`() {
        assertEquals("17" to 5L, content(form(AdjustType.OPNAME, "17")).let { it.quantity to it.expectedVersion })
        assertEquals("0", content(form(AdjustType.CORRECTION, "0")).quantity)
        assertEquals("2.5", content(form(AdjustType.OPNAME, "2,50")).quantity)
        assertEquals("100", content(form(AdjustType.OPNAME, "100")).quantity)
    }

    @Test fun `satuan kedua dikirim dalam satuan dasar`() {
        val box = stock.copy(secondUnit = "dus", secondFactor = "12")
        assertEquals("30", content(form(AdjustType.OPNAME, "2,5", second = true), box).quantity)
        assertEquals("8", content(form(AdjustType.DAMAGE, "1", second = true), box).quantity)
        // Produk tanpa satuan kedua mengabaikan pilihannya.
        assertEquals("2", content(form(AdjustType.OPNAME, "2", second = true)).quantity)
    }

    @Test fun `harga beli hanya dikirim bila stok bertambah`() {
        assertNull(content(form(AdjustType.OPNAME, "17", cost = "50000")).unitCost)
        assertNull(content(form(AdjustType.DAMAGE, "2", cost = "50000")).unitCost)
        assertEquals(50_000L, content(form(AdjustType.OPNAME, "25", cost = "50000")).unitCost)
        assertNull("Kosong berarti harga beli sekarang", content(form(AdjustType.OPNAME, "25")).unitCost)
    }

    // ---------- hasil ----------

    @Test fun `selisih, nilai, dan harga beli rata-rata baru`() {
        val less = form(AdjustType.OPNAME, "18").result(stock)!!
        assertQuantity("-2", less.difference)
        assertEquals(-92_000L, less.value)
        assertNull(less.costAfter)

        val more = form(AdjustType.OPNAME, "30", cost = "49000").result(stock)!!
        assertEquals(490_000L, more.value)
        assertEquals(47_000L, more.costAfter)
        assertEquals(46_000L, form(AdjustType.OPNAME, "30").result(stock)!!.costAfter)
        assertNull(form(AdjustType.OPNAME, "30").result(stock.copy(avgCost = 0))!!.value)
    }

    // ---------- pemeriksaan ----------

    private fun check(form: AdjustForm, basis: StockBasis = stock) = checkAdjustment(form, basis, today)

    @Test fun `koreksi dan rusak wajib beralasan, opname tidak`() {
        assertTrue(check(form(AdjustType.OPNAME, "17", notes = "")).isValid)
        listOf(AdjustType.CORRECTION, AdjustType.DAMAGE).forEach { type ->
            assertFalse(check(form(type, "2", notes = " ab ")).isValid)
            assertTrue(check(form(type, "2", notes = "abc")).isValid)
        }
    }

    @Test fun `rusak harus lebih dari nol dan tidak melebihi stok`() {
        assertFalse(check(form(AdjustType.DAMAGE, "0")).isValid)
        assertFalse(check(form(AdjustType.DAMAGE, "20,01")).isValid)
        assertTrue(check(form(AdjustType.DAMAGE, "20")).isValid)
    }

    @Test fun `saldo awal hanya untuk barang tanpa mutasi dan wajib berharga beli`() {
        val new = stock.copy(quantity = "0", hasHistory = false, avgCost = null)
        assertFalse(check(form(AdjustType.OPENING, "5", cost = "1000")).isValid)
        assertTrue(check(form(AdjustType.OPENING, "5", cost = "1000"), new).isValid)
        assertFalse(check(form(AdjustType.OPENING, "5"), new).isValid)
        assertFalse(check(form(AdjustType.OPENING, "0", cost = "1000"), new).isValid)
        assertFalse(check(form(AdjustType.OPENING, "5", cost = "1000").copy(date = "2026-12-25"), new).isValid)
    }

    @Test fun `catatan dibatasi per karakter tanpa membelah emoji`() {
        assertEquals("a".repeat(500), "a".repeat(600).limitChars(MAX_NOTES_LENGTH))
        val emoji = "🧱".repeat(600).limitChars(MAX_NOTES_LENGTH)
        assertEquals(500, emoji.codePointCount(0, emoji.length))
    }

    // ---------- peringatan ----------

    private fun warning(form: AdjustForm, basis: StockBasis = stock) = adjustmentWarning(form, basis)

    @Test fun `peringatan salah satuan di batas 5 kali dan seperlima`() {
        assertEquals(AdjustWarning.WRONG_UNIT, warning(form(AdjustType.OPNAME, "100")))
        assertEquals(AdjustWarning.WRONG_UNIT, warning(form(AdjustType.OPNAME, "4")))
        assertEquals(AdjustWarning.LARGE_DIFFERENCE, warning(form(AdjustType.OPNAME, "99")))
        assertEquals(AdjustWarning.LARGE_DIFFERENCE, warning(form(AdjustType.OPNAME, "4,01")))
        assertEquals("Hasil 0 berarti habis", AdjustWarning.LARGE_DIFFERENCE, warning(form(AdjustType.OPNAME, "0")))
    }

    @Test fun `peringatan selisih besar perlu lebih dari 30 persen dan minimal 5`() {
        val cheap = stock.copy(avgCost = 100)
        assertNull(warning(form(AdjustType.OPNAME, "14"), cheap))
        assertEquals(AdjustWarning.LARGE_DIFFERENCE, warning(form(AdjustType.OPNAME, "13,99"), cheap))
        assertNull(warning(form(AdjustType.OPNAME, "4"), cheap.copy(quantity = "8")))
        assertNull(warning(form(AdjustType.OPNAME, "50"), cheap.copy(quantity = "0")))
    }

    @Test fun `peringatan nilai dan rusak lebih dari separuh`() {
        val pricey = stock.copy(avgCost = 200_000)
        assertEquals(AdjustWarning.LARGE_VALUE, warning(form(AdjustType.OPNAME, "15"), pricey))
        assertNull(warning(form(AdjustType.OPNAME, "15,01"), pricey))
        val cheap = stock.copy(avgCost = 100)
        assertNull(warning(form(AdjustType.DAMAGE, "10"), cheap))
        assertEquals(AdjustWarning.MOSTLY_DAMAGED, warning(form(AdjustType.DAMAGE, "10,01"), cheap))
        assertEquals("Rusak bukan salah satuan", AdjustWarning.MOSTLY_DAMAGED, warning(form(AdjustType.DAMAGE, "18"), cheap))
    }

    // ---------- teks ----------

    @Test fun `akibat menyimpan sebelum sinkron memakai angka barang ini`() {
        val basis = stock.copy(quantity = "9")
        val sales = UnsentSales(saleCount = 1, quantity = BigDecimal(2))
        val text = unsentConsequence(basis, form(AdjustType.OPNAME, "7").result(basis)!!, sales)
        assertTrue(text, text.startsWith("Stok sistem 9, terjual offline 2, kamu hitung 7. Setelah penjualan itu terkirim, stok menjadi 5 lembar"))
        assertTrue(unsentConsequence(basis, form(AdjustType.OPNAME, "1").result(basis)!!, sales).contains("stoknya kurang 1 lembar"))
    }

    @Test fun `stok kembali ke angka semula tetap disebut berubah`() {
        val position = StockPosition("p-1", "outlet-1", "", "", "", "lembar", BigDecimal(20), 7, 0, emptyList(), 0)
        val change = stockChange(stock, position, ZoneId.of("Asia/Jakarta"), today)
        assertEquals("Stok tetap 20 lembar, tetapi ada mutasi baru", change.headline)
        assertEquals(2, change.hiddenCount)
    }

    // ---------- pemindai ----------

    @Test fun `pemindai dibedakan dari ketikan tangan`() {
        val before = form(AdjustType.OPNAME, "17")
        fun type(text: String, gap: Long, enterGap: Long = gap): FieldScan? {
            val detector = FieldScanDetector()
            var at = 1_000L
            text.forEachIndexed { index, char ->
                detector.onCharacter(char.code, at, if (index == 0) before else before.copy(quantity = "berubah"))
                at += gap
            }
            return detector.onEnter(at - gap + enterGap)
        }
        assertEquals(FieldScan("ATP-005", before), type("ATP-005", gap = 8))
        assertEquals(FieldScan("ATP-005", before), type("ATP-005", gap = 8, enterGap = 90))
        assertNull(type("120", gap = 140))
        assertNull(type("12", gap = 8))
    }

    @Test fun `huruf tangan sebelum pindaian tidak ikut ke kode`() {
        val detector = FieldScanDetector()
        detector.onCharacter('9'.code, 0, form(AdjustType.OPNAME, ""))
        val typed = form(AdjustType.OPNAME, "9")
        "SKU1".forEachIndexed { index, char -> detector.onCharacter(char.code, 900L + index * 5, typed) }
        assertEquals(FieldScan("SKU1", typed), detector.onEnter(920))
    }
}
