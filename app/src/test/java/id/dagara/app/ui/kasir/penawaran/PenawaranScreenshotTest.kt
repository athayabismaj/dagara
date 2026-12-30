package id.dagara.app.ui.kasir.penawaran

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.ui.checkout.LoadedOrderNotice
import id.dagara.app.ui.kasir.keranjang.PenawaranDitolakSheet
import id.dagara.app.ui.kasir.keranjang.PesananDimuatSheet
import id.dagara.app.ui.kasir.pengaturan.potretKasir
import id.dagara.app.ui.kasir.pengaturan.ukuranKasir
import id.dagara.app.ui.kasir.shared.PagedState
import id.dagara.app.ui.quotations.item
import id.dagara.app.ui.quotations.quotationOf
import id.dagara.app.ui.quotations.toDocument
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class PenawaranScreenshotTest(private val ukuran: String, private val layar: String, private val gelap: Boolean) {
    @get:Rule
    val rule = createComposeRule()

    private val baris = listOf(
        quotationRow("1", "CV Karya Bangunan Sejahtera Abadi Nusantara Cabang Bekasi Timur", total = "148500000").copy(status = QuotationStatus.SENT),
        quotationRow("2", null, total = "250000"),
        quotationRow("3", "Bu Sari", total = "1275500", isExpired = true),
        quotationRow("4", "Pak Budi", total = "980000").copy(status = QuotationStatus.CONVERTED),
        quotationRow("5", "Pak Anton", total = "75000").copy(status = QuotationStatus.CANCELLED),
    )
    private val rincian = quotationOf(
        listOf(
            item(1, "Semen Gresik 40kg", "1", "palet", "2560000"),
            item(2, "Semen Gresik 40kg", "3", "sak", "64000"),
            item(3, "Kabel NYM 2x1,5 Eterna Putih untuk Instalasi Dalam Rumah", "2.5", "meter", "9500", discount = "750", note = "potong 50 cm"),
        ),
        transactionDiscount = "50000",
        taxMode = "INCLUDE",
    )

    private fun daftar(nama: String, state: PenawaranUiState, sebelum: () -> Unit = {}, onOpen: (String) -> Unit = {}) =
        rule.potretKasir("penawaran_$nama", ukuran, layar, gelap, sebelumPotret = { sebelum() }) { colors ->
            PenawaranScreen(state, {}, {}, {}, {}, onOpen, {}, {}, colors)
        }

    @Test
    fun daftar() {
        val dibuka = mutableListOf<String>()
        daftar("daftar", PenawaranUiState(list = PagedState(baris, isLoading = false)), { rule.onNodeWithTag("penawaran-3").performClick() }) { dibuka += it }
        assertEquals(listOf("3"), dibuka)
    }

    @Test
    fun kosong() = daftar("kosong", PenawaranUiState(list = PagedState(isLoading = false)))

    @Test
    fun memuat() = daftar("memuat", PenawaranUiState())

    @Test
    fun gagalLanjut() = daftar(
        "gagal", PenawaranUiState(list = PagedState(baris.take(2), isLoading = false, hasMore = true, error = "Tidak tersambung ke internet. Periksa internet, lalu coba lagi.")),
    )

    private fun detail(nama: String, quotation: QuotationDetail, sebelum: () -> Unit = {}) =
        rule.potretKasir("penawaran_$nama", ukuran, layar, gelap, sebelumPotret = { sebelum() }) { colors ->
            PenawaranDetailSheet(PenawaranDetail("q", quotation, isLoading = false), PenawaranDetailActions(), colors)
        }

    /** Layar memakai susunan yang sama dengan PDF dan WhatsApp; di sini dipastikan semuanya benar-benar tampil. */
    @Test
    fun detail() = detail("detail", rincian) {
        val document = rincian.toDocument("")
        document.lines.forEach { line ->
            rule.onNode(hasText("${line.quantity} × ${line.unitPrice}"), useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        }
        document.amounts.forEach { rule.onNode(hasText(it.label), useUnmergedTree = true).performScrollTo().assertIsDisplayed() }
        rule.onNodeWithTag("penawaran-total", useUnmergedTree = true).performScrollTo()
        rule.onNode(hasText(document.total), useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("penawaran-muat", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun kedaluwarsa() = detail("kedaluwarsa", rincian.copy(isExpired = true)) {
        rule.onNodeWithTag("penawaran-kedaluwarsa", useUnmergedTree = true).assertTextContains("Harga dan diskon mengikuti hari ini.", substring = true)
    }

    @Test
    fun terjual() = detail("terjual", rincian.copy(status = QuotationStatus.CONVERTED, convertedReceiptNumber = "INV-04-20261227-0012")) {
        rule.onNodeWithTag("penawaran-muat", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithTag("penawaran-terjual", useUnmergedTree = true).assertTextContains("INV-04-20261227-0012", substring = true)
    }

    @Test
    fun daftarHurufBesar() = rule.potretKasir("penawaran_daftar_huruf200", ukuran, layar, gelap, skalaHuruf = 2f) { colors ->
        PenawaranScreen(PenawaranUiState(list = PagedState(baris, isLoading = false)), {}, {}, {}, {}, {}, {}, {}, colors)
    }

    @Test
    fun detailHurufBesar() = rule.potretKasir(
        "penawaran_detail_huruf200", ukuran, layar, gelap, skalaHuruf = 2f,
        sebelumPotret = {
            onNodeWithTag("penawaran-muat", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithTag("penawaran-total", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        },
    ) { colors -> PenawaranDetailSheet(PenawaranDetail("q", rincian, isLoading = false), PenawaranDetailActions(), colors) }

    @Test
    fun filter() = rule.potretKasir("penawaran_filter", ukuran, layar, gelap) { colors ->
        PenawaranFilterSheet(PenawaranFilter(status = PenawaranStatus.EXPIRED), LocalDate.of(2026, 12, 27), {}, {}, colors)
    }

    @Test
    fun dimuat() = rule.potretKasir("penawaran_dimuat", ukuran, layar, gelap) { colors ->
        PesananDimuatSheet(
            LoadedOrderNotice(
                "Penawaran RAB-1 dimuat",
                listOf("Pipa PVC 3/4: nonaktif, tidak dimuat", "Kabel NYM: 7,5 → 4 meter (stok tidak cukup)"),
                note = "Masa berlakunya sudah habis. Harga dan diskon mengikuti hari ini.",
                parkedNote = "Pesanan Pak Budi",
            ),
            {}, {}, colors,
        )
    }

    @Test
    fun ditolak() = rule.potretKasir("penawaran_ditolak", ukuran, layar, gelap) { colors -> PenawaranDitolakSheet("RAB-1", {}, {}, {}, colors) }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} gelap={2}")
        fun ukuran() = ukuranKasir
    }
}
