package id.dagara.app.ui.kasir.shift

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import id.dagara.app.data.cash.LastShift
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.ShiftEstimate
import id.dagara.app.ui.kasir.jual.KasirPayBar
import id.dagara.app.ui.kasir.jual.KasirShiftNeeded
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.LocalDagaraColors
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class KasShiftScreenTest {
    @get:Rule val rule = createComposeRule()

    private val actions = mutableListOf<KasShiftAction>()

    private fun show(state: KasShiftUiState) = rule.setContent { DagaraTheme { KasShiftScreen(state, onAction = { actions += it }) } }
    private fun tag(name: String): SemanticsNodeInteraction = rule.onNodeWithTag(name)

    /** Semua tulisan di layar, termasuk isian. */
    private fun texts(): List<String> = rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().flatMap { root ->
        generateSequence(listOf(root)) { level -> level.flatMap { it.children }.takeIf { it.isNotEmpty() } }.flatten().flatMap { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + listOfNotNull(node.config.getOrNull(SemanticsProperties.EditableText)?.text)
        }
    }

    @Test fun `shift berjalan menampilkan kas, omzet, dan catatan dengan tandanya`() {
        show(sampleRunning)
        listOf("Rp 1.506.000", "Omzet Rp 4.557.700 · 3 transaksi", "SHF-19122026-04-01 · Mulai 07.30", "+Rp 100.000", "−Rp 22.000").forEach { rule.onNodeWithText(it).assertExists(it) }
        tag("kas-shift-tutup").assertIsEnabled().performClick()
        assertEquals(listOf<KasShiftAction>(KasShiftAction.CloseShift), actions)
    }

    @Test fun `tombol cukup besar untuk disentuh`() {
        show(sampleRunning)
        listOf("kas-shift-mata", "kas-shift-rincian", "kas-shift-catat", "kas-shift-cetak", "kas-shift-riwayat", "kas-shift-tutup").forEach { tag(it).assertHeightIsAtLeast(48.dp) }
    }

    @Test fun `ikon mata menutup semua nominal di halaman`() = assertNoAmounts(sampleOffline.copy(uncertain = sampleUncertain.uncertain))
    @Test fun `ikon mata menutup semua nominal di Rincian`() = assertNoAmounts(sampleRunning.copy(sheet = KasShiftSheet.Details))
    @Test fun `ikon mata menutup nominal di detail catatan`() = assertNoAmounts(sampleRunning.copy(sheet = KasShiftSheet.Activity("out")))
    @Test fun `ikon mata menutup nominal saat membatalkan catatan`() = assertNoAmounts(sampleRunning.copy(sheet = KasShiftSheet.CancelActivity("out")))
    @Test fun `ikon mata menutup nominal di daftar belum beres`() =
        assertNoAmounts(sampleUncertain.copy(areAmountsHidden = true).let { it.copy(sheet = KasShiftSheet.Unfinished(it.unfinishedItems())) })
    @Test fun `ikon mata menutup hasil shift terakhir`() = assertNoAmounts(sampleClosed)

    @Test fun `batas laci tidak membocorkan nominal saat ikon mata tertutup`() {
        show(sampleRunning.copy(areAmountsHidden = true, sheet = KasShiftSheet.Entry(EntryForm(amount = "2000000"))))
        tag("kas-catat-simpan").assertIsNotEnabled()
        rule.onNodeWithText("Melebihi kas di laci").assertExists()
        assertFalse(texts().any { "1.506.000" in it })
    }

    private fun assertNoAmounts(state: KasShiftUiState) {
        show(state.copy(areAmountsHidden = true))
        val leaks = texts().filter { Regex("""Rp\s?\d""").containsMatchIn(it) }
        assertTrue("$leaks", leaks.isEmpty())
    }

    @Test fun `selama mencocokkan tidak ada angka kas, dan bisa dicoba lagi`() {
        show(sampleMatching)
        tag("kas-shift-angka").assertTextContains("Sedang mencocokkan")
        assertFalse(texts().any { "1.506.000" in it })
        tag("kas-shift-mencocokkan-action").performClick()
        assertEquals(listOf<KasShiftAction>(KasShiftAction.Reload), actions)
    }

    @Test fun `perkiraan menyebut yang belum masuk dan jam angka server`() {
        show(sampleOffline)
        rule.onNodeWithText("Perkiraan kas").assertIsDisplayed()
        rule.onNodeWithText("Hanya dihitung dari data di HP ini").assertIsDisplayed()
        rule.onNodeWithText("Penjualan online setelah 19 Des 09.21 belum termasuk. Belum masuk server: 2 penjualan dan 1 kas keluar.").assertIsDisplayed()
    }

    @Test fun `belum tahu keadaannya, tidak ada tombol buka maupun tutup`() {
        show(KasShiftUiState(page = KasShiftPage.Failed("Periksa internet, lalu coba lagi.")))
        tag("kas-shift-buka").assertDoesNotExist()
        tag("kas-shift-tutup").assertDoesNotExist()
        rule.onNodeWithText("Coba lagi").performClick()
        assertEquals(listOf<KasShiftAction>(KasShiftAction.Reload), actions)
    }

    @Test fun `memuat tidak menawarkan buka shift`() {
        show(KasShiftUiState())
        tag("kas-shift-memuat").assertIsDisplayed()
        tag("kas-shift-buka").assertDoesNotExist()
    }

    @Test fun `buka shift menunggu uang awal, dan 0 yang diketik diterima`() {
        show(sampleClosed)
        tag("kas-shift-buka").assertIsNotEnabled()
        rule.onNodeWithText("Kurang Rp 6.000").assertIsDisplayed()
        rule.onNodeWithText("Ditutup kemarin, 21.11").assertExists()
        tag("kas-shift-uang-awal-cepat-1").performClick()
        assertEquals(listOf<KasShiftAction>(KasShiftAction.OpeningCash("200000")), actions)
    }

    @Test fun `uang awal 0 menyalakan tombol`() {
        show(sampleClosed.copy(openingCash = "0"))
        tag("kas-shift-buka").assertIsEnabled()
    }

    @Test fun `bukan kasir tidak melihat tombol buka shift`() {
        show(sampleClosed.copy(canOpenShift = false))
        tag("kas-shift-buka").assertDoesNotExist()
        rule.onNodeWithText("Hanya kasir yang bisa membuka shift.").assertIsDisplayed()
    }

    @Test fun `ditutup pemilik menyebut siapa dan kapan`() {
        show(sampleClosed.copy(page = KasShiftPage.Closed(LastShift(1, null, null, sampleClosedByOther))))
        rule.onNodeWithText("Ditutup Pak Hadi hari ini, 09.16. Uang di laci belum dihitung. Buka shift baru untuk berjualan lagi.").assertIsDisplayed()
        rule.onNodeWithText("Belum dihitung").assertExists()
    }

    @Test fun `lembar ditutup orang lain menyebut keranjang tidak hilang`() {
        show(sampleClosed.copy(sheet = KasShiftSheet.ClosedByOther(sampleClosedByOther)))
        rule.onNodeWithText("keranjang tidak hilang", substring = true).assertExists()
        tag("kas-ditutup-orang-lain-buka").performClick()
        assertEquals(listOf<KasShiftAction>(KasShiftAction.DismissSheet), actions)
    }

    @Test fun `belum beres menawarkan periksa dulu dan tetap tutup`() {
        show(sampleUncertain.copy(sheet = KasShiftSheet.Unfinished(sampleUncertain.unfinishedItems())))
        rule.onNodeWithText("1 penjualan belum pasti").assertExists()
        tag("kas-belum-beres-periksa").performClick()
        tag("kas-belum-beres-tutup").performClick()
        assertEquals(listOf(KasShiftAction.CheckFirst, KasShiftAction.CloseAnyway), actions)
    }

    private fun showClosing(form: CloseForm, state: KasShiftUiState = sampleRunning) = show(state.copy(sheet = KasShiftSheet.Close(form)))

    @Test fun `kas dihitung kosong tidak menulis selisih dan tombolnya mati`() {
        showClosing(CloseForm())
        rule.onNodeWithTag("kas-tutup-petunjuk", useUnmergedTree = true).assertExists()
        tag("kas-tutup-selisih").assertDoesNotExist()
        tag("kas-tutup-simpan").assertIsNotEnabled()
        listOf("+Rp 1.028.000", "Kas seharusnya").forEach { rule.onNodeWithText(it).assertExists(it) }
        tag("kas-tutup-samakan").performClick()
        assertEquals(listOf<KasShiftAction>(KasShiftAction.EditClose(CloseForm("1506000"))), actions)
    }

    @Test fun `kas kurang meminta penyebab`() {
        showClosing(CloseForm("400000"))
        rule.onNodeWithText("Kurang Rp 1.106.000").assertExists()
        rule.onNodeWithText("Penyebab selisih, wajib diisi").assertExists()
        tag("kas-tutup-simpan").assertIsNotEnabled()
    }

    @Test fun `kas cocok bisa langsung ditutup`() {
        showClosing(CloseForm("1506000"))
        rule.onNodeWithText("Kas cocok").assertExists()
        tag("kas-tutup-simpan").assertIsEnabled()
    }

    @Test fun `tutup shift selama mencocokkan tidak menebak selisih`() {
        showClosing(CloseForm("1500000"), sampleMatching)
        tag("kas-tutup-samakan").assertDoesNotExist()
        tag("kas-tutup-simpan").assertIsEnabled()
        assertFalse(texts().any { "Kurang" in it || "Lebih" in it || "1.506.000" in it })
    }

    @Test fun `selama menyimpan isian terkunci`() {
        show(sampleRunning.copy(isBusy = true, sheet = KasShiftSheet.Close(CloseForm("1506000"))))
        tag("kas-tutup-simpan").assertIsNotEnabled()
        tag("kas-tutup-dihitung").assertIsNotEnabled()
        rule.onNodeWithText("Menutup…").assertExists()
    }

    @Test fun `hasil tutup shift bisa dicetak dan dikirim`() {
        show(sampleClosed.copy(sheet = KasShiftSheet.Result(1, sampleResult)))
        listOf("Kas seharusnya" to "Rp 1.506.000", "Kas dihitung" to "Rp 1.500.000", "Ditutup" to "Hari ini, 09.40", "Selisih" to "Kurang Rp 6.000").forEach { (label, value) ->
            rule.onNode(hasText(label) and hasText(value)).assertExists("$label $value")
        }
        listOf("kas-hasil-cetak", "kas-hasil-whatsapp", "kas-hasil-selesai").forEach { tag(it).performClick() }
        assertEquals(listOf(KasShiftAction.PrintSlip, KasShiftAction.SendWhatsApp, KasShiftAction.DismissSheet), actions)
    }

    @Test fun `rincian menulis setiap bagian, cara bayar, dan uang dikembalikan bila ada`() {
        val session = sampleSession.copy(totalCashOutReversal = 50_000.toBigDecimal(), systemCash = 1_456_000.toBigDecimal(), netCashSales = 878_000.toBigDecimal())
        show(sampleRunning.edit { copy(session = session) }.copy(sheet = KasShiftSheet.Details))
        listOf("Uang dikembalikan" to "−Rp 50.000", "Penjualan tunai" to "+Rp 928.000", "QRIS dan transfer" to "Rp 2.260.600", "Belum dibayar" to "Rp 1.419.100").forEach { (label, amount) ->
            rule.onNode(hasText(label) and hasText(amount)).performScrollTo().assertIsDisplayed()
        }
    }

    @Test fun `rincian yang belum lengkap tidak menulis 0`() {
        val unknown: CashSession = sampleSession.copy(systemCash = 1_880_000.toBigDecimal(), estimate = ShiftEstimate(1L))
        show(sampleRunning.edit { copy(session = unknown) }.copy(sheet = KasShiftSheet.Details))
        rule.onNodeWithTag("kas-rincian-belum-lengkap", useUnmergedTree = true).assertExists()
        rule.onNode(hasText("Kas keluar") and hasText("Rp 0")).assertDoesNotExist()
    }

    @Test fun `catatan yang belum terkirim dijelaskan kapan bisa dibatalkan`() {
        show(sampleOffline.copy(sheet = KasShiftSheet.Activity("new")))
        tag("kas-catatan-batalkan").assertIsNotEnabled()
        rule.onNodeWithText("Bisa dibatalkan setelah terkirim.").assertExists()
    }

    @Test fun `alasan membatalkan wajib`() {
        show(sampleRunning.copy(sheet = KasShiftSheet.CancelActivity("out", " abc ")))
        tag("kas-batalkan-simpan").assertIsNotEnabled()
    }

    @Test fun `alasan yang cukup menyalakan tombol`() {
        show(sampleRunning.copy(sheet = KasShiftSheet.CancelActivity("out", "Salah jumlah")))
        tag("kas-batalkan-simpan").assertIsEnabled().performClick()
        assertEquals(listOf<KasShiftAction>(KasShiftAction.CancelActivity), actions)
    }

    @Test fun `kasir tidak melihat laba atau harga beli`() {
        show(sampleOffline.copy(sheet = KasShiftSheet.Details))
        assertFalse(texts().any { "laba" in it.lowercase() || "harga beli" in it.lowercase() || "modal" in it.lowercase() })
    }

    @Test fun `kas keluar melebihi laci tetap menulis isi laci saat ini`() {
        show(sampleRunning.copy(sheet = KasShiftSheet.Entry(EntryForm(amount = "2000000"))))
        rule.onNode(hasText("Kas di laci") and hasText("Saat ini") and hasText("Rp 1.506.000")).assertExists()
        rule.onNodeWithText("Kas di laci hanya Rp 1.506.000").assertExists()
        assertFalse(texts().any { it == "Rp 0" })
    }

    @Test @Config(fontScale = 1.5f) fun `huruf besar tidak memotong angka kas`() = assertAmountNotCut()
    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi") fun `tablet tegak tidak memotong angka kas`() = assertAmountNotCut()
    @Test @Config(qualifiers = "w320dp-h640dp-mdpi", fontScale = 1.5f) fun `HP kecil dengan huruf besar tidak memotong angka kas`() = assertAmountNotCut()

    private fun assertAmountNotCut() {
        show(sampleRunning.edit { copy(session = session.copy(systemCash = 123_456_789.toBigDecimal())) })
        val layouts = mutableListOf<TextLayoutResult>()
        tag("kas-shift-angka").assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertEquals("Rp 123.456.789", layout.layoutInput.text.text)
        repeat(layout.lineCount) { line ->
            assertFalse("terpotong", layout.isLineEllipsized(line))
            assertTrue("keluar dari kotaknya", layout.getLineRight(line) <= layout.size.width + 1f)
        }
        tag("kas-shift-catat").assertExists()
    }

    @Test fun `Kasir menyebut penutup shift, keranjang tidak hilang, dan jalan membuka shift baru`() {
        var opened = 0
        val closed = KasirPayBar.NeedShift(canOpen = true, closedText = sampleClosedByOther.closedText(shiftNow, ZoneId.of("Asia/Jakarta")), hasCart = true)
        rule.setContent { DagaraTheme { KasirShiftNeeded(closed, { opened++ }, LocalDagaraColors.current) } }
        rule.onNodeWithText("Shift sudah ditutup").assertIsDisplayed()
        rule.onNodeWithText("Ditutup Pak Hadi hari ini, 09.16. Keranjang tidak hilang.").assertIsDisplayed()
        tag("kasir-open-shift").performClick()
        assertEquals(1, opened)
    }
}
