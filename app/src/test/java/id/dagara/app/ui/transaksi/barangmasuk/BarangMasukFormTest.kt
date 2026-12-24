package id.dagara.app.ui.transaksi.barangmasuk

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BarangMasukFormTest {
    private fun check(form: BarangMasukForm, needsOutlet: Boolean = false) = checkBarangMasuk(form, TODAY, needsOutlet)

    private fun warningsOf(form: BarangMasukForm, vararg history: Int) =
        form.warnings(mapOf("p-1" to history.map { BigDecimal(it) }))[1].orEmpty()

    // ---------- satuan kedua dan perkiraan ----------

    @Test fun `satuan kedua dihitung per satuan yang dipilih`() {
        val item = filledForm("10", "50000", formProduct(factor = "40", cost = 1_200), BuyUnit.SECOND).items.single()
        assertEquals(ItemAmounts(500_000, BigDecimal("400.00"), 1_250), item.amounts())
        assertEquals("dus", item.product.unitName(item.unit))
    }

    @Test fun `perkiraan stok dan HPP mengikuti aturan server`() {
        val normal = filledForm().estimates().getValue(1)
        assertEquals(0, normal.stockAfter.compareTo(BigDecimal(19)))
        assertEquals(46_263L, normal.costAfter)

        // HPP 0 berarti belum diisi: 20 tanpa HPP + 100 @56.000 = 56.000.
        val noCost = filledForm("100", "56000", formProduct(stock = "20", cost = null)).estimates().getValue(1)
        assertNull(noCost.costBefore)
        assertEquals(56_000L, noCost.costAfter)

        val emptyStock = filledForm("8", "1500", formProduct(stock = "0", cost = 1_100)).estimates().getValue(1)
        assertEquals(1_500L, emptyStock.costAfter)
    }

    @Test fun `produk sama dengan dua satuan dihitung berurutan`() {
        val product = formProduct(stock = "0", cost = null, factor = "40")
        val form = filledForm("1", "40000", product, BuyUnit.SECOND).let {
            it.copy(items = it.items + ItemInput(2, product, BuyUnit.BASE, "40", "2000"))
        }
        val second = form.estimates().getValue(2)
        assertEquals(0, second.stockBefore.compareTo(BigDecimal(40)))
        assertEquals(0, second.stockAfter.compareTo(BigDecimal(80)))
        assertEquals(1_500L, second.costAfter)
    }

    @Test fun `tanpa perkiraan bila stoknya milik outlet lain atau tidak diketahui`() {
        assertTrue(filledForm().copy(outletId = "outlet-2").estimates().isEmpty())
        assertTrue(filledForm(product = formProduct(stock = null)).estimates().isEmpty())
    }

    // ---------- peringatan ----------

    @Test fun `harga beda lebih dari 30 persen diperingatkan, tepat 30 persen tidak`() {
        val product = formProduct(cost = 10_000, selling = 0)
        assertTrue(warningsOf(filledForm("1", "13000", product)).isEmpty())
        assertTrue(warningsOf(filledForm("1", "7000", product)).isEmpty())
        assertTrue(warningsOf(filledForm("1", "13100", product)).single().contains("Lebih mahal 31%"))
        assertTrue(warningsOf(filledForm("1", "6900", product)).single().contains("Lebih murah 31%"))
    }

    @Test fun `lima kali lipat atau seperlima disangka salah satuan`() {
        val product = formProduct(cost = 10_000, selling = 0)
        listOf("50000", "2000").forEach {
            assertTrue(it, warningsOf(filledForm("1", it, product)).single().contains("salah satuan atau kelebihan nol"))
        }
        // Harga per dus dimasukkan sebagai harga per pcs.
        val byBox = formProduct(cost = 1_250, selling = 0, factor = "40")
        assertTrue(warningsOf(filledForm("10", "50000", byBox, BuyUnit.SECOND)).isEmpty())
        assertTrue(warningsOf(filledForm("10", "50000", byBox)).single().contains("salah satuan"))
    }

    @Test fun `harga beli sama atau di atas harga jual selalu diperingatkan walau HPP kosong`() {
        val product = formProduct(cost = null, selling = 50_000)
        assertTrue(warningsOf(filledForm("1", "49999", product)).isEmpty())
        assertTrue(warningsOf(filledForm("1", "50000", product)).single().contains("sama dengan harga jual"))
        assertTrue(warningsOf(filledForm("1", "50001", product)).single().contains("di atas harga jual"))
    }

    @Test fun `jumlah dibandingkan dalam satuan dasar dan butuh minimal tiga pembelian`() {
        val product = formProduct(cost = null, selling = 0, factor = "40")
        val tenBoxes = filledForm("10", "50000", product, BuyUnit.SECOND)
        assertTrue(warningsOf(tenBoxes, 40, 40).isEmpty())
        assertTrue(warningsOf(tenBoxes, 40, 40, 80).single().contains("400 pcs, biasanya sekitar 40 pcs"))
        assertTrue("Tepat tiga kali tidak diperingatkan", warningsOf(filledForm("3", "50000", product, BuyUnit.SECOND), 40, 40, 40).isEmpty())
        assertTrue("Riwayat gagal dimuat", tenBoxes.warnings(emptyMap()).isEmpty())
    }

    @Test fun `median memakai nilai tengah`() {
        assertEquals(0, median(listOf(10, 1000, 12).map { BigDecimal(it) }).compareTo(BigDecimal(12)))
        assertEquals(0, median(listOf(10, 1000, 12, 14).map { BigDecimal(it) }).compareTo(BigDecimal(13)))
    }

    // ---------- pemeriksaan ----------

    @Test fun `harga nol ditolak dengan petunjuk membagi total`() {
        val issue = check(filledForm(price = "0")).items.getValue(1).price!!
        assertTrue(issue.message.contains("bagi total nota ke semua barang"))
        assertFalse(issue.isMissing)
    }

    @Test fun `harga per satuan dasar di bawah satu rupiah ditolak seperti server`() {
        val issue = check(filledForm("1", "10", formProduct(factor = "40"), BuyUnit.SECOND)).items.getValue(1).price
        assertTrue(issue!!.message.contains("kurang dari Rp 1"))
    }

    @Test fun `barang dan satuan yang sama tidak boleh dua kali`() {
        val form = filledForm()
        assertNull("Produk tanpa satuan kedua hanya sekali", form.withProduct(formProduct()))
        val withSecond = filledForm(product = formProduct(factor = "40")).withProduct(formProduct(factor = "40"))!!
        assertEquals(BuyUnit.SECOND, withSecond.items.last().unit)
        val clash = withSecond.copy(items = withSecond.items.map { it.copy(unit = BuyUnit.BASE, quantity = "1", price = "1000") })
        assertNull(check(clash).items.getValue(1).product)
        assertTrue(check(clash).items.getValue(2).product!!.message.contains("sudah ada di nota"))
    }

    @Test fun `tunai bawaan penuh dan sisa menjadi hutang`() {
        val form = filledForm()
        assertEquals(PaymentSummary(465_000, 465_000, 0), form.payment())
        assertNull(form.toContent("x").dueDays)
        val partly = form.copy(paid = "400000")
        assertEquals(65_000L, partly.payment().remaining)
        assertEquals(14, partly.toContent("x").dueDays)
        assertTrue(check(form.copy(paid = "465001")).paid!!.message.contains("melebihi total"))
        assertTrue(check(form.copy(paid = "0")).paid!!.message.contains("pilih Tempo"))
    }

    @Test fun `tempo dengan DP wajib memilih cara bayarnya`() {
        val form = filledForm().copy(method = PayMethod.TEMPO)
        assertTrue(check(form).isValid)
        assertEquals(465_000L, form.payment().remaining)
        val withDownPayment = form.copy(downPayment = "100000")
        assertEquals("Pilih DP dibayar lewat apa.", check(withDownPayment).firstBlocker)
        val ready = withDownPayment.copy(downPaymentMethod = PayMethod.TRANSFER)
        assertTrue(check(ready).isValid)
        ready.toContent("x").let {
            assertEquals("TRANSFER", it.paymentMethod)
            assertEquals(100_000L, it.amountPaid)
        }
        assertTrue(check(ready.copy(downPayment = "465000")).paid!!.message.contains("di bawah total"))
    }

    // ---------- tanggal ----------

    @Test fun `tanggal masa depan ditolak dan jatuh tempo mengikuti tanggal diterima`() {
        val form = filledForm().copy(method = PayMethod.TEMPO)
        assertTrue(check(form.copy(date = "2026-12-25")).date!!.message.contains("masa depan"))
        assertEquals("2027-01-07", form.dueOn.toString())
        val old = form.copy(date = "2026-12-01")
        assertEquals("2026-12-15", old.dueOn.toString())
        assertTrue("Sudah lewat tetapi tetap boleh disimpan", old.isDuePassed(TODAY) && check(old).isValid)
        assertFalse(form.isDuePassed(TODAY))
    }

    @Test fun `jatuh tempo hari yang sama terkirim nol dan sebelum tanggal ditolak`() {
        val form = filledForm().copy(method = PayMethod.TEMPO, dueDate = TODAY.toString())
        assertTrue(check(form).isValid)
        assertEquals(0, form.toContent("x").dueDays)
        assertTrue(check(form.copy(dueDate = "2026-12-23")).due!!.message.contains("sebelum tanggal diterima"))
    }

    @Test fun `tanggal pilihan sendiri tidak ikut berubah saat supplier diganti`() {
        val form = filledForm().copy(method = PayMethod.TEMPO, dueDate = "2026-12-30")
        assertEquals("2026-12-30", form.copy(supplier = SUPPLIER.copy(termDays = 60)).dueOn.toString())
    }

    // ---------- isi yang sama ----------

    @Test fun `nota yang belum diubah dikenali walau urutan dan catatan berbeda`() {
        val second = ItemInput(2, formProduct("p-2"), BuyUnit.BASE, "5", "1000")
        val original = filledForm("10").let { it.copy(items = it.items + second) }
        val same = original.copy(items = original.items.reversed().map { it.copy(quantity = it.quantity + ",0") }, notes = "Ganti nota")
        assertTrue(same.isSameAs(original))
        assertFalse(original.copy(items = original.items.map { it.copy(price = "46501") }).isSameAs(original))
        assertFalse(original.copy(date = "2026-12-20").isSameAs(original))
        assertFalse(original.copy(supplier = SUPPLIER.copy(id = "lain")).isSameAs(original))
        assertFalse(original.copy(method = PayMethod.TRANSFER).isSameAs(original))
    }

    @Test fun `jam kirim tidak dihitung sebagai isi baru`() {
        val content = filledForm().toContent("2026-12-24T03:00:00Z")
        assertTrue(content.hasSameContent(content.copy(occurredAt = "2026-12-24T03:05:00Z")))
        assertFalse(content.hasSameContent(filledForm("11").toContent("2026-12-24T03:00:00Z")))
        assertEquals("10", content.items.single().quantity)
    }

    @Test fun `satuan kedua yang hilang mengosongkan jumlah dan harga`() {
        val form = filledForm("10", "50000", formProduct(factor = "40"), BuyUnit.SECOND).withFreshProduct(formProduct())
        assertEquals(BuyUnit.BASE, form.items.single().unit)
        assertEquals("", form.items.single().quantity)
    }
}
