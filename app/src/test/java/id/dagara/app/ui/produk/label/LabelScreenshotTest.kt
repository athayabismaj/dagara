package id.dagara.app.ui.produk.label

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.data.printer.label.LabelJobStatus
import id.dagara.app.data.printer.label.LabelPaper
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Tangkapan layar Cetak label dan Label massal: `app/build/roborazzi/label_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class LabelScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun capture(name: String, fontScale: Float = 1f, isDialog: Boolean = false, content: @Composable () -> Unit) {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) { content() }
        }
        composeRule.waitForIdle()
        val file = File("build/roborazzi/label_$name.png").apply { parentFile?.mkdirs() }
        val root = if (isDialog) composeRule.onNode(isDialog()) else composeRule.onRoot()
        root.captureRoboImage(file = file, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    private fun sheet(
        name: String,
        colors: DagaraColorTokens,
        state: CetakLabelState = sampleCetakLabel(),
        printing: LabelPrintState = LabelPrintState(),
        isTablet: Boolean = false,
        fontScale: Float = 1f,
    ) {
        // Dialog memakai kepadatan jendelanya sendiri, jadi huruf besar diatur dari sistem.
        RuntimeEnvironment.setFontScale(fontScale)
        capture(name, isDialog = true) { CetakLabelSheet(state, printing, CetakLabelActions(), isTablet, colors) }
    }

    private fun massal(
        name: String,
        colors: DagaraColorTokens,
        state: LabelMassalState = sampleLabelMassal(),
        printing: LabelPrintState = LabelPrintState(),
        fontScale: Float = 1f,
    ) = capture(name, fontScale) {
        LabelMassalScreen(
            state,
            printing,
            LabelMassalActions(),
            sidebar = ProdukSidebarModel(userName = "Hendra Wijaya", role = "OWNER", storeName = "Toko Bangunan Dewi"),
            colors = colors,
        )
    }

    private val stopped = sampleLabelJob(sent = 7, error = PrinterErrorReason.WRITE_FAILED)
        .let { LabelPrintState(job = it, resumeFrom = 8) }
    private val arranging = sampleLabelMassal(LabelStep.ARRANGE)

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpCetak() = sheet("hp_cetak", LightDagaraColors)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hpCetakSkuGelap() = sheet("hp_cetak_sku_gelap", DarkDagaraColors, sampleCetakLabel().copy(withPrice = false, copies = 2))

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun hpCetakHurufBesar() = sheet("hp360_cetak_huruf_besar", LightDagaraColors, sampleCetakLabel().copy(copies = 120), fontScale = 1.3f)

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpCetakOffline() = sheet("hp_cetak_offline", LightDagaraColors, sampleCetakLabel().copy(withPrice = false, isOffline = true))

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpCetakBerjalan() = sheet(
        "hp_cetak_berjalan", LightDagaraColors, printing = LabelPrintState(job = sampleLabelJob(sent = 7, status = LabelJobStatus.RUNNING)),
    )

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun tabletCetak() = sheet("tablet_cetak", LightDagaraColors, isTablet = true, printing = LabelPrintState(paper = LabelPaper.THERMAL_80))

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpPilih() = massal("hp_pilih", LightDagaraColors)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hpPilihGelap() = massal("hp_pilih_gelap", DarkDagaraColors, sampleLabelMassal().copy(query = "bat", selectedIds = emptySet()))

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpAtur() = massal("hp_atur", LightDagaraColors, arranging)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hpAturGelap() = massal("hp_atur_gelap", DarkDagaraColors, arranging.copy(previewId = "p1", copies = 1))

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpTerputus() = massal("hp_terputus", LightDagaraColors, arranging, stopped)

    @Test @Config(qualifiers = "w360dp-h800dp-night-mdpi")
    fun hpTerputusHurufBesar() = massal("hp360_terputus_huruf_besar", DarkDagaraColors, arranging, stopped, fontScale = 1.3f)

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun tabletAtur() = massal("tablet_tegak_atur", LightDagaraColors, arranging)

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun tabletPilih() = massal("tablet_mendatar_pilih_gelap", DarkDagaraColors)

    private fun question(name: String, colors: DagaraColorTokens, question: LabelQuestion) =
        capture(name, isDialog = true) { LabelQuestionSheet(question, isTablet = false, colors) {} }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpBerubah() = question(
        "hp_berubah",
        LightDagaraColors,
        LabelQuestion.Changed(
            LabelChanges(
                taxLine = "Pajak: tidak dipakai → Termasuk PPN 11%",
                products = listOf(
                    LabelChange("a", "Semen Tiga Roda 50kg", listOf("Harga: Rp 60.000 → Rp 62.000"), 3, 2, isPriceChanged = true),
                    LabelChange("b", "Besi Beton 10mm", listOf("SKU: BSI-1 → BSI-01"), 0, 5),
                    LabelChange("c", "Cat Avitex 5kg", emptyList(), 0, 5, isGone = true),
                ),
            ),
            isResume = true,
            labels = 7,
        ),
    )

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hpBarcode() = question(
        "hp_barcode_gelap",
        DarkDagaraColors,
        LabelQuestion.Barcode(
            listOf(
                BarcodeIssue("a", "Semen Tiga Roda 50kg", "SEMEN-TIGA-RODA-50KG", BarcodeProblem.TOO_LONG),
                BarcodeIssue("b", "Paku Lama", "PÁKU", BarcodeProblem.UNSUPPORTED),
            ),
            canSkip = true,
            offersPdf = false,
        ),
    )
}
