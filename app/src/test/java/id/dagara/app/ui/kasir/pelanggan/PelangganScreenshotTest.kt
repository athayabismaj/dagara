package id.dagara.app.ui.kasir.pelanggan

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.dagara.app.data.model.Customer
import id.dagara.app.ui.kasir.pengaturan.potretKasir
import id.dagara.app.ui.kasir.pengaturan.ukuranKasir
import id.dagara.app.ui.kasir.shared.PagedState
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
class PelangganScreenshotTest(private val ukuran: String, private val layar: String, private val gelap: Boolean) {
    @get:Rule
    val rule = createComposeRule()

    private val baris = listOf(
        customerRow("1", "Dewi Lestari", "0822-1111-2222").copy(isUnsent = true, outstandingAmount = null),
        customerRow("2", "CV Karya Bangunan Sejahtera Abadi Nusantara Cabang Bekasi Timur", "0812-5505-1005", "148500000", isContractor = true),
        customerRow("3", "Pak Budi", "0813-2222-3333", "450000"),
        customerRow("4", "Bu Ratna"),
    )

    private fun daftar(nama: String, state: PelangganUiState, sebelum: () -> Unit = {}, onOpen: (Customer) -> Unit = {}) =
        rule.potretKasir("pelanggan_$nama", ukuran, layar, gelap, sebelumPotret = { sebelum() }) { colors ->
            PelangganScreen(state, {}, {}, {}, onOpen, {}, {}, colors)
        }

    @Test
    fun daftar() {
        val dibuka = mutableListOf<String>()
        daftar("daftar", PelangganUiState(list = PagedState(baris, isLoading = false)), {
            rule.onNodeWithTag("pelanggan-1").assertTextContains("Belum terkirim", substring = true)
            rule.onNodeWithText("Rp 0").assertDoesNotExist()
            rule.onNodeWithTag("pelanggan-3").performClick()
        }) { dibuka += it.id }
        assertEquals(listOf("3"), dibuka)
    }

    @Test
    fun kosong() = daftar("kosong", PelangganUiState(list = PagedState(isLoading = false)))

    @Test
    fun offline() = daftar("offline", PelangganUiState(list = PagedState(baris, isLoading = false, note = "Tidak tersambung. Data per 10.32.")))

    private fun detail(nama: String, detail: PelangganDetail, actions: PelangganDetailActions = PelangganDetailActions(), sebelum: () -> Unit = {}) =
        rule.potretKasir("pelanggan_$nama", ukuran, layar, gelap, sebelumPotret = { sebelum() }) { colors ->
            PelangganDetailSheet(detail, LocalDate.of(2026, 12, 27), actions, colors)
        }

    private fun dalam(tag: String, teks: String) =
        rule.onNode(hasText(teks, substring = true) and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true)

    @Test
    fun detail() {
        val dibuka = mutableListOf<String>()
        val belanja = listOf(
            saleRow("a", "INV-04-20261226-0012"), saleRow("b", "INV-04-20261220-0003", "PARTIAL", "2750000"), saleRow("c", "INV-04-20261201-0001", "VOID"),
        )
        detail(
            "detail", PelangganDetail(baris[2], BelanjaTerakhir.Loaded(belanja)),
            PelangganDetailActions(onOpenReceivable = { dibuka += "piutang ${it.id}" }, onOpenSale = { dibuka += "nota ${it.id}" }),
        ) {
            dalam("pelanggan-piutang", "450.000").performScrollTo().assertIsDisplayed()
            dalam("pelanggan-alamat", "Belum diisi").assertIsDisplayed()
            rule.onNodeWithTag("pelanggan-piutang", useUnmergedTree = true).performClick()
            rule.onNodeWithTag("pelanggan-belanja-a", useUnmergedTree = true).performScrollTo().performClick()
            // Angka dari satu kasir tidak boleh terbaca sebagai seluruh belanja pelanggan.
            rule.onNode(hasText("Total belanja", substring = true), useUnmergedTree = true).assertDoesNotExist()
            rule.onNode(hasText("Belanja terakhir lewat kamu"), useUnmergedTree = true).assertExists()
        }
        assertEquals(listOf("piutang 3", "nota a"), dibuka)
    }

    @Test
    fun belumTerkirim() = detail("belum_terkirim", PelangganDetail(baris[0], BelanjaTerakhir.NotSentYet)) {
        dalam("pelanggan-piutang", "Belum diketahui").assertExists()
    }

    @Test
    fun belanjaGagal() = detail(
        "belanja_gagal", PelangganDetail(baris[3], BelanjaTerakhir.Failed("Butuh internet untuk melihat belanja terakhir.")),
    ) { dalam("pelanggan-piutang", "Tidak ada").assertExists() }

    @Test
    fun daftarHurufBesar() = rule.potretKasir("pelanggan_daftar_huruf200", ukuran, layar, gelap, skalaHuruf = 2f) { colors ->
        PelangganScreen(PelangganUiState(list = PagedState(baris, isLoading = false)), {}, {}, {}, {}, {}, {}, colors)
    }

    @Test
    fun detailHurufBesar() = rule.potretKasir(
        "pelanggan_detail_huruf200", ukuran, layar, gelap, skalaHuruf = 2f,
        sebelumPotret = {
            onNodeWithTag("pelanggan-pakai", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithTag("pelanggan-belanja-a", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        },
    ) { colors ->
        val detail = PelangganDetail(baris[1], BelanjaTerakhir.Loaded(listOf(saleRow("a", "INV-04-20261226-0012", total = "148500000"))))
        PelangganDetailSheet(detail, LocalDate.of(2026, 12, 27), PelangganDetailActions(onOpenReceivable = {}), colors)
    }

    @Test
    fun tambah() = rule.potretKasir("pelanggan_tambah", ukuran, layar, gelap) { colors ->
        TambahPelangganSheet("0812", isSaving = false, error = "Akun ini tidak punya izin menambah pelanggan.", { _, _, _ -> }, {}, "Simpan", colors)
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} gelap={2}")
        fun ukuran() = ukuranKasir
    }
}
