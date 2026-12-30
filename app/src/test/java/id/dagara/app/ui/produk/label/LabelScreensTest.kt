package id.dagara.app.ui.produk.label

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.data.printer.label.LabelJobStatus
import id.dagara.app.ui.theme.LightDagaraColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp")
class LabelScreensTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val events = mutableListOf<String>()
    private var sheet by mutableStateOf(sampleCetakLabel())
    private var massal by mutableStateOf(sampleLabelMassal())
    private var printing by mutableStateOf(LabelPrintState())

    private val printActions = LabelPrintActions(
        onPrint = { events += "cetak:$it" },
        onStop = { events += "hentikan" },
        onResume = { events += "lanjut" },
        onRestart = { events += "ulangi" },
        onRestartAsText = { events += "ulangi-teks" },
        onMoveResumeFrom = { events += "dari:$it" },
        onClosePrint = { events += "tutup" },
        onAsImageChange = { events += "gambar:$it" },
        onAnswer = { events += "jawab:$it" },
        onOpenPrinterSettings = { events += "pengaturan" },
        onAllowBluetooth = { events += "izin" },
    )

    private fun showSheet() = composeRule.setContent {
        CetakLabelSheet(
            sheet,
            printing,
            CetakLabelActions(onWithPrice = { events += "harga:$it" }, onCopies = { events += "jumlah:$it" }, printing = printActions),
            isTablet = false,
            colors = LightDagaraColors,
        )
        printing.question?.let { LabelQuestionSheet(it, isTablet = false, LightDagaraColors, printActions.onAnswer) }
    }

    private fun showMassal() = composeRule.setContent {
        LabelMassalScreen(
            massal,
            printing,
            LabelMassalActions(
                onBack = { events += "keluar" },
                onBackToChoose = { events += "kembali" },
                onToggle = { events += "pilih:$it" },
                onSelectAllFound = { events += "semua" },
                onClearFound = { events += "kosongkan" },
                onArrange = { events += "atur" },
                onSearch = { events += "cari:$it" },
                onPreview = { events += "lihat:$it" },
                onSpecialCopies = { id, copies -> events += "khusus:$id:$copies" },
                printing = printActions,
            ),
            colors = LightDagaraColors,
        )
    }

    private fun tap(tag: String) = composeRule.onNodeWithTag(tag).performClick()

    @Test
    fun sheetPrintsTheChosenNumberInBothWays() {
        sheet = sheet.copy(copies = 12)
        showSheet()
        composeRule.onNodeWithText("Cetak thermal (12)").assertIsDisplayed()
        tap("label-thermal")
        tap("label-pdf")
        composeRule.onNodeWithTag("cetak-label-jumlah").performScrollTo().performTextReplacement("250")
        composeRule.onNodeWithTag("cetak-label-jumlah-tambah").performClick()
        composeRule.onNodeWithTag("label-isi-1").performScrollTo().performClick()
        assertEquals(listOf("cetak:THERMAL", "cetak:PDF", "jumlah:250", "jumlah:13", "harga:false"), events)
    }

    @Test
    fun offlineSheetExplainsWhyPricesAreMissing() {
        sheet = sheet.copy(isOffline = true, withPrice = false)
        showSheet()
        composeRule.onNodeWithTag("cetak-label-offline", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("label-isi-0").assertDoesNotExist()
        composeRule.onNodeWithTag("label-thermal").assertIsEnabled()
    }

    @Test
    fun buttonsAreLockedWhilePreparingOrWithoutANumber() {
        printing = printing.copy(isPreparing = true)
        showSheet()
        composeRule.onNodeWithTag("label-thermal").assertIsNotEnabled()
        composeRule.onNodeWithTag("label-pdf").assertIsNotEnabled()
        printing = LabelPrintState()
        sheet = sheet.copy(copies = 0)
        composeRule.onNodeWithTag("label-thermal").assertIsNotEnabled()
    }

    @Test
    fun runningPrintReplacesTheButtonsAndCanBeStopped() {
        printing = LabelPrintState(job = sampleLabelJob(sent = 6, status = LabelJobStatus.RUNNING))
        showSheet()
        composeRule.onNodeWithText("Mencetak 7 dari 15 label").assertIsDisplayed()
        composeRule.onNodeWithTag("label-thermal").assertDoesNotExist()
        tap("label-hentikan")
        printing = LabelPrintState(job = printing.job!!.copy(isStopping = true))
        composeRule.onNodeWithTag("label-hentikan").assertIsNotEnabled()
        assertEquals(listOf("hentikan"), events)
    }

    @Test
    fun stoppedPrintTellsHowFarItWentAndWhereItContinues() {
        val job = sampleLabelJob(sent = 7, error = PrinterErrorReason.WRITE_FAILED)
        massal = sampleLabelMassal(LabelStep.ARRANGE)
        printing = LabelPrintState(job = job, resumeFrom = 8)
        showMassal()
        composeRule.onNodeWithText("Terkirim 7 dari 15 label").assertIsDisplayed()
        composeRule.onNodeWithTag("label-terakhir").assertTextContains("Terakhir: Asbes Gelombang Kecil 180x105, label 2 dari 5.")
        composeRule.onNodeWithTag("label-lanjut-produk").assertTextContains("Asbes Gelombang Kecil 180x105, label 3 dari 5")
        composeRule.onNodeWithTag("label-lanjut-dari-kurang").performClick()
        listOf("label-lanjutkan", "label-ulangi", "label-tutup-cetakan", "label-cara-cetak").forEach {
            composeRule.onNodeWithTag(it).performScrollTo().performClick()
        }
        assertEquals(listOf("dari:7", "lanjut", "ulangi", "tutup", "gambar:false"), events)
    }

    @Test
    fun printerProblemOffersItsOwnSolution() {
        printing = LabelPrintState(job = sampleLabelJob(sent = 0, error = PrinterErrorReason.NOT_CONFIGURED))
        showSheet()
        composeRule.onNodeWithText("Label belum tercetak").assertIsDisplayed()
        composeRule.onNodeWithText("Buka Perangkat & printer").performClick()
        printing = LabelPrintState(job = sampleLabelJob(sent = 0, error = PrinterErrorReason.PERMISSION))
        composeRule.onNodeWithText("Izinkan Bluetooth").performClick()
        printing = LabelPrintState(job = sampleLabelJob(sent = 15, status = LabelJobStatus.FINISHED))
        composeRule.onNodeWithTag("label-ulangi-teks").performClick()
        tap("label-tutup-cetakan")
        assertEquals(listOf("pengaturan", "izin", "ulangi-teks", "tutup"), events)
    }

    @Test
    fun changedPricesNameTheProductsAlreadyPrinted() {
        val change = LabelChange(
            "p1", "Semen Tiga Roda 50kg", listOf("Harga: Rp 60.000 → Rp 62.000"), printedCopies = 3, unprintedCopies = 2, isPriceChanged = true,
        )
        printing = LabelPrintState(question = LabelQuestion.Changed(LabelChanges(products = listOf(change)), isResume = true, labels = 2))
        showSheet()
        composeRule.onNodeWithText("Semen Tiga Roda 50kg").assertIsDisplayed()
        composeRule.onNodeWithText("Harga: Rp 60.000 → Rp 62.000").assertIsDisplayed()
        composeRule.onNodeWithText("3 label sudah tercetak dengan harga lama.").assertIsDisplayed()
        tap("label-berubah-lanjut")
        tap("label-berubah-batal")
        assertEquals(listOf("jawab:CONFIRM", "jawab:CANCEL"), events)
    }

    @Test
    fun unreadableBarcodeOffersOnlyWhatIsPossible() {
        val issue = BarcodeIssue("p1", "Semen", "SKU-PANJANG-SEKALI", BarcodeProblem.TOO_LONG)
        printing = LabelPrintState(question = LabelQuestion.Barcode(listOf(issue), canSkip = true, offersPdf = true))
        showSheet()
        listOf("label-barcode-pdf", "label-barcode-lewati", "label-barcode-tanpa").forEach(::tap)
        assertEquals(listOf("jawab:PDF", "jawab:SKIP", "jawab:WITHOUT_BARCODE"), events)
        printing = LabelPrintState(question = LabelQuestion.Barcode(listOf(issue), canSkip = false, offersPdf = false))
        composeRule.onNodeWithTag("label-barcode-pdf").assertDoesNotExist()
        composeRule.onNodeWithTag("label-barcode-lewati").assertDoesNotExist()
    }

    @Test
    fun choosingProductsShowsTheNumberAndLocksTheNextStep() {
        showMassal()
        composeRule.onNodeWithTag("label-massal-jumlah").assertTextContains("3 dari 6 produk dipilih")
        composeRule.onNodeWithTag("label-massal-baris-p1").assertIsOn().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("label-massal-baris-p4").assertIsOff().performClick()
        composeRule.onNodeWithText("ATP-005 · Rp 57.942").assertIsDisplayed()
        tap("label-massal-kosongkan")
        composeRule.onNodeWithTag("label-massal-pilih-semua").assertDoesNotExist()
        composeRule.onNodeWithText("Lanjut dengan 3 produk").performClick()
        massal = massal.copy(selectedIds = emptySet())
        composeRule.onNodeWithText("Pilih produk dulu").assertIsDisplayed()
        composeRule.onNodeWithTag("label-massal-lanjut").assertIsNotEnabled()
        tap("label-massal-pilih-semua")
        assertEquals(listOf("pilih:p4", "kosongkan", "atur", "semua"), events)
    }

    @Test
    fun searchingLimitsSelectAllToTheResults() {
        massal = massal.copy(query = "batu", selectedIds = emptySet())
        showMassal()
        composeRule.onNodeWithText("Pilih semua hasil (1)").assertIsDisplayed()
        massal = massal.copy(query = "tidak ada")
        composeRule.onNodeWithText("Tidak ada produk yang cocok.").assertIsDisplayed()
    }

    @Test
    fun arrangingShowsTotalsAndSpecialNumbers() {
        massal = sampleLabelMassal(LabelStep.ARRANGE)
        showMassal()
        composeRule.onNodeWithTag("label-massal-total").assertTextContains("9 label")
        composeRule.onNodeWithTag("label-massal-khusus").assertDoesNotExist()
        composeRule.onNodeWithTag("label-massal-daftar").performScrollToNode(hasTestTag("label-massal-terpilih-p3"))
        tap("label-massal-terpilih-p3")
        massal = massal.copy(previewId = "p3")
        composeRule.onNodeWithTag("label-massal-daftar").performScrollToNode(hasTestTag("label-massal-khusus-tambah"))
        tap("label-massal-khusus-tambah")
        tap("label-massal-buang-p3")
        tap("label-thermal")
        assertEquals(listOf("lihat:p3", "khusus:p3:6", "pilih:p3", "cetak:THERMAL"), events)
    }

    @Test
    fun loadingAndFailureNeverShowHalfAList() {
        massal = LabelMassalState(loaded = 400, total = 612)
        showMassal()
        composeRule.onNodeWithText("Memuat 400 dari 612 produk").assertIsDisplayed()
        composeRule.onNodeWithTag("label-massal-lanjut").assertDoesNotExist()
        massal = LabelMassalState(isLoading = false, error = "Dagara belum bisa dihubungi. Periksa internet, lalu coba lagi.")
        composeRule.onNodeWithTag("label-massal-coba-lagi").assertIsDisplayed()
        massal = LabelMassalState(isLoading = false)
        composeRule.onNodeWithText("Belum ada produk aktif").assertIsDisplayed()
    }
}
