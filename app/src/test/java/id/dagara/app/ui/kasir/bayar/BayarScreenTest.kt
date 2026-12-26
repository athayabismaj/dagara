package id.dagara.app.ui.kasir.bayar

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import id.dagara.app.data.repository.v1.PriceChangeNotice
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.StoreQrisStatus
import id.dagara.app.ui.checkout.withTransferReference
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class BayarScreenTest {
    @get:Rule val rule = createComposeRule()

    private var state by mutableStateOf(samplePayment())
    private val done = mutableListOf<String>()

    private val actions = BayarActions(
        onToKasir = { done += "kasir" },
        onSelectMethod = { done += "metode ${it.name}" },
        onAmountChanged = { done += "jumlah $it" },
        onExactCash = { done += "uang pas" },
        onPickCustomer = { done += "pelanggan" },
        onDueDateChosen = { done += "tempo $it" },
        onDpMethodChosen = { done += "dp lewat ${it.name}" },
        onAccountChosen = { done += "rekening $it" },
        onMixedMethodChosen = { done += "campur ${it.name}" },
        onFillMixedRest = { done += "isi sisanya" },
        onDownloadQris = { done += "unduh" },
        delivery = PengirimanActions(onToggle = { done += "kirim $it" }, onFleetChosen = { done += "armada $it" }),
        onPay = { done += "bayar" },
        onHold = { done += "tahan" },
        onRecheck = { done += "periksa" },
        onOpenShift = { done += "shift" },
    )

    private fun show(shown: CheckoutUiState = state, qris: Bitmap? = null) {
        state = shown
        rule.setContent {
            DagaraTheme { BayarScreen(state, actions, "Toko Maju", sampleFleet, qris, now = sampleNow, zone = sampleZone) }
        }
    }

    private fun change(shown: CheckoutUiState) {
        state = shown
        rule.waitForIdle()
    }

    private fun tag(name: String) = rule.onNodeWithTag(name)
    private fun tap(name: String) = tag(name).performScrollTo().performClick()
    private fun textOf(name: String) = rule.onNodeWithTag(name, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString(" ") { it.text }.plain()
    private fun text(name: String, expected: String) = textOf(name).let { assertTrue("$name: $it", expected in it) }

    /** "Rp" dan angkanya disambung spasi tak terputus di layar. */
    private fun String.plain() = replace('\u00A0', ' ')

    /** Keterangan dan jumlah di bilah bawah, atau sebab tombolnya mati. */
    private fun bar(label: String, amount: String?, button: String = "Selesaikan pembayaran") {
        text("bayar-bilah-keterangan", label)
        if (amount != null) text("bayar-bilah-jumlah", amount)
        tag("bayar-selesaikan").assertTextContains(button).run { if (amount == null) assertIsNotEnabled() else assertIsEnabled() }
    }

    @Test fun `keenam cara bayar tampil dan bisa dipilih`() {
        show()
        listOf("Tunai", "Transfer", "QRIS", "Tempo", "DP", "Bayar campur").zip(PaymentMethod.entries).forEach { (label, method) ->
            tag("bayar-metode-${method.name.lowercase()}").assertTextContains(label).assertHeightIsAtLeast(48.dp)
            tap("bayar-metode-${method.name.lowercase()}")
        }
        tag("bayar-metode-tunai").assertIsSelected()
        assertEquals(PaymentMethod.entries.map { "metode ${it.name}" }, done)
    }

    @Test fun `bilah bawah menjelaskan setiap cara bayar`() {
        show()
        bar("Kembalian", "Rp 0")
        change(samplePayment(PaymentMethod.TRANSFER))
        bar("Total transfer", "Rp 1.369.074")
        change(samplePayment(PaymentMethod.QRIS))
        bar("Harus dibayar", "Rp 1.369.074", "Uang sudah masuk")
        change(samplePayment(PaymentMethod.HUTANG))
        bar("Dicatat sebagai piutang", "Rp 1.369.074")
        change(samplePayment(PaymentMethod.DP).copy(amountPaidInput = "369074"))
        bar("Sisa jadi piutang", "Rp 1.000.000")
        change(sampleMixed())
        bar("Kembalian", "Rp 30.900")
        change(sampleMixed(PaymentMethod.QRIS))
        bar("Kembalian", "Rp 30.900", "Uang sudah masuk")
        tag("bayar-selesaikan").performClick()
        assertEquals(listOf("bayar"), done.takeLast(1))
    }

    @Test fun `uang kurang menutup tombol, dan uang pas satu ketukan`() {
        show(samplePayment().copy(isExactCash = false, amountPaidInput = "1000000"))
        bar("Uang kurang Rp 369.100", null)
        tap("bayar-uang-pas")
        tap("bayar-nominal-0")
        assertEquals("uang pas", done[0])
        assertEquals(true, done[1].removePrefix("jumlah ").toLong() > 1_369_100)
    }

    @Test fun `kolom uang diterima kosong saat disentuh supaya jumlah baru langsung diketik`() {
        show()
        tag("bayar-uang-diterima").performScrollTo().performClick()
        tag("bayar-uang-diterima").performTextInput("1400000")
        assertEquals(listOf("jumlah 1400000"), done)
    }

    @Test fun `transfer menampilkan rekening toko dan memberi tahu bila referensinya terpotong`() {
        show(samplePayment(PaymentMethod.TRANSFER))
        rule.onNodeWithText("a.n. PT Dagara Bangunan").performScrollTo().assertIsDisplayed()
        tag("bayar-rekening-0").assertIsSelected()
        tap("bayar-rekening-1")
        assertEquals(listOf("rekening mandiri"), done)
        rule.onAllNodesWithTag("bayar-referensi-terpotong").assertCountEquals(0)
        change(state.withTransferReference("1".repeat(200)))
        tag("bayar-referensi-terpotong").performScrollTo().assertIsDisplayed()
    }

    @Test fun `gambar QRIS bisa diperbesar dan dikonfirmasi dari sana`() {
        show(samplePayment(PaymentMethod.QRIS), sampleQris())
        text("bayar-qris-jumlah", "1.369.074")
        tap("bayar-qris-perbesar")
        rule.onNodeWithTag("qris-toko-gambar", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Toko Maju").assertIsDisplayed()
        tag("qris-toko-masuk").performClick()
        assertEquals(listOf("bayar"), done)
        rule.onAllNodesWithTag("qris-toko").assertCountEquals(0)
    }

    @Test fun `bayar campur dengan QRIS juga menampilkan gambarnya, sebesar bagian QRIS`() {
        show(sampleMixed(PaymentMethod.QRIS), sampleQris())
        text("bayar-qris-jumlah", "900.000")
        tag("bayar-qris-perbesar").performScrollTo().assertIsEnabled()
        tap("bayar-campur-isi-sisa")
        tap("bayar-campur-lewat-0")
        assertEquals(listOf("isi sisanya", "campur TRANSFER"), done)
    }

    @Test fun `QRIS yang belum terunduh menutup tombol dan mencoba mengunduh`() {
        show(samplePayment(PaymentMethod.QRIS).copy(storeQris = StoreQrisStatus.NOT_DOWNLOADED))
        bar("Gambar QRIS belum terunduh", null, "Uang sudah masuk")
        tap("bayar-qris-unduh")
        assertEquals(listOf("unduh", "unduh"), done)
    }

    @Test fun `QRIS yang belum diunggah pemilik tidak bisa dipilih`() {
        show(samplePayment().copy(storeQris = StoreQrisStatus.NOT_UPLOADED))
        tag("bayar-metode-qris").assertIsNotEnabled()
        tag("bayar-qris-belum-diunggah").performScrollTo().assertIsDisplayed()
        change(sampleMixed().copy(storeQris = StoreQrisStatus.NOT_UPLOADED))
        rule.onAllNodesWithTag("bayar-campur-lewat-1").assertCountEquals(0)
    }

    @Test fun `tempo menunjukkan tanggal yang tersimpan dan bisa diubah`() {
        show(samplePayment(PaymentMethod.HUTANG))
        rule.onNodeWithText("9 Januari 2027").performScrollTo().assertIsDisplayed()
        tap("bayar-tempo-30")
        assertEquals(listOf("tempo ${LocalDate.of(2027, 1, 25)}"), done)
        tap("bayar-jatuh-tempo")
        rule.onNodeWithText("Pilih").performClick()
        assertEquals("tempo 2027-01-09", done.last())
    }

    @Test fun `tempo tanpa pelanggan menyebut apa yang kurang`() {
        show(samplePayment(PaymentMethod.HUTANG).copy(selectedCustomer = null))
        bar("Pilih pelanggan dulu", null)
        tap("bayar-pelanggan")
        assertEquals(listOf("pelanggan"), done)
    }

    @Test fun `batas kredit menulis waktu datanya dan penjualan yang belum terkirim`() {
        show(samplePayment(PaymentMethod.HUTANG).withCredit("5000000", "1000000", unsent = "500000"))
        tag("bayar-batas-kredit").performScrollTo()
        rule.onNodeWithText("Rp 3.500.000").assertIsDisplayed()
        text("bayar-batas-kredit-waktu", "ditambah Rp 500.000 yang belum terkirim dari HP ini")
        rule.onAllNodesWithTag("bayar-batas-kredit-sebab").assertCountEquals(0)

        change(samplePayment(PaymentMethod.HUTANG).withCredit("5000000", "4500000"))
        bar("Melewati sisa batas kredit", null)
        text("bayar-batas-kredit-sebab", "Terima DP atau pilih metode lain.")

        change(state.copy(isOfflineMode = true))
        bar("Dicatat sebagai piutang", "Rp 1.369.074")
        text("bayar-batas-kredit-sebab", "Pemilik akan meninjaunya setelah terkirim.")
    }

    @Test fun `DP menawarkan persen dan cara menerimanya`() {
        show(samplePayment(PaymentMethod.DP))
        bar("Isi jumlah DP", null)
        tap("bayar-dp-50")
        tap("bayar-dp-lewat-1")
        assertEquals(true, done[0].startsWith("jumlah 68"))
        assertEquals("dp lewat TRANSFER", done[1])
        rule.onAllNodesWithTag("bayar-rekening-0").assertCountEquals(0)
        change(state.copy(dpMethod = PaymentMethod.TRANSFER))
        tag("bayar-rekening-0").performScrollTo().assertIsDisplayed()
    }

    @Test fun `ongkos kirim tertulis di luar total dan totalnya tetap`() {
        show(samplePayment().withDelivery())
        text("bayar-total", "1.369.100")
        rule.onNodeWithText("Ongkos kirim (di luar total)").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Rp 75.000").assertIsDisplayed()
        tap("bayar-armada-1")
        tap("bayar-kirim")
        assertEquals(listOf("armada Truk engkel", "kirim false"), done)
        change(state.copy(deliveryAddress = " "))
        bar("Isi alamat kirim", null)
    }

    @Test fun `selama menyimpan semua isian terkunci`() {
        show(samplePayment().withDelivery().copy(isLoading = true))
        tag("bayar-selesaikan").assertTextContains("Menyimpan…").assertIsNotEnabled()
        listOf("bayar-metode-transfer", "bayar-uang-diterima", "bayar-uang-pas", "bayar-kirim", "bayar-kirim-alamat").forEach { tag(it).assertIsNotEnabled() }
    }

    @Test fun `yang belum pasti hanya bisa diperiksa atau ditahan`() {
        show(samplePayment().copy(uncertainOrderIds = setOf("o")))
        tag("bayar-belum-pasti").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithTag("bayar-selesaikan").assertCountEquals(0)
        tag("bayar-periksa-lagi").performClick()
        tag("bayar-tahan").performClick()
        assertEquals(listOf("periksa", "tahan"), done)
        tag("bayar-metode-qris").assertIsNotEnabled()
    }

    @Test fun `shift yang sudah ditutup menawarkan buka shift`() {
        show(samplePayment().copy(hasActiveCashSession = false))
        rule.onNodeWithText("Buka shift").performClick()
        assertEquals(listOf("shift"), done)
    }

    @Test fun `total yang berubah menyebut angka lama dan baru`() {
        show(samplePayment().copy(priceChangeNotice = PriceChangeNotice(1_300_000, 1_369_100)))
        tag("bayar-total-berubah").performScrollTo().assertIsDisplayed()
        val shown = tag("bayar-total-berubah").fetchSemanticsNode().config[SemanticsProperties.Text].joinToString(" ") { it.text }.plain()
        assertTrue(shown, "Dari Rp 1.300.000 jadi Rp 1.369.100" in shown)
    }

    @Test fun `keranjang kosong kembali ke Kasir`() {
        show(CheckoutUiState(hasActiveCashSession = true))
        tag("bayar-ke-kasir").performClick()
        assertEquals(listOf("kasir"), done)
    }

    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun `tablet menampilkan keranjang di samping dengan satu tombol selesai`() {
        show(samplePayment(PaymentMethod.HUTANG).withCredit("5000000", "0"))
        rule.onAllNodesWithTag("bayar-selesaikan").assertCountEquals(1)
        rule.onNodeWithText("Baja Ringan Kanal C75 0.75mm 6m").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w320dp-h640dp-mdpi", fontScale = 1.3f)
    fun `HP kecil dengan huruf besar tetap menampilkan tombol dan jumlahnya`() {
        show(samplePayment(PaymentMethod.HUTANG))
        tag("bayar-selesaikan").assertIsDisplayed()
        rule.onNodeWithTag("bayar-bilah-jumlah", useUnmergedTree = true).assertIsDisplayed()
        tag("bayar-metode-campur").performScrollTo().assertIsDisplayed()
    }
}
