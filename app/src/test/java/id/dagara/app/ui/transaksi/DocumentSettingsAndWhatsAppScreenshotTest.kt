package id.dagara.app.ui.transaksi

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.common.DocumentWhatsAppSheet
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.settings.DocumentSettingsCard
import id.dagara.app.ui.settings.DocumentSettingsUiState
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class DocumentSettingsAndWhatsAppScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val options = RoborazziOptions(taskType = RoborazziTaskType.Record)

    private fun output(name: String) = File("build/roborazzi/$name.png").apply { parentFile?.mkdirs() }

    private fun capture(name: String, content: @Composable () -> Unit) {
        composeRule.setContent(content)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(file = output(name), roborazziOptions = options)
    }

    @Composable
    private fun DocSettingsPreview(colors: DagaraColorTokens) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.latar)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            DocumentSettingsCard(
                uiState = DocumentSettingsUiState(
                    isLoadedFromServer = true,
                    invoiceTerms = listOf(
                        "Barang yang sudah dibeli dapat ditukar maksimal 3 hari.",
                        "Simpan faktur ini sebagai bukti pembelian.",
                    ),
                    invoiceFooter = "Terima kasih telah berbelanja.",
                    fleetOptions = listOf("Pick-up toko", "Truk engkel"),
                    driverInstructions = listOf("Hubungi sebelum tiba"),
                ),
                onRetry = {},
                onInvoiceFooterChanged = {},
                onAddTerm = {},
                onUpdateTerm = { _, _ -> },
                onRemoveTerm = {},
                onAddFleet = {},
                onUpdateFleet = { _, _ -> },
                onRemoveFleet = {},
                onAddInstruction = {},
                onUpdateInstruction = { _, _ -> },
                onRemoveInstruction = {},
                onSave = {},
                colors = colors,
            )
        }
    }

    @Composable
    private fun WaSheetPreview(colors: DagaraColorTokens, isTablet: Boolean) {
        DocumentWhatsAppSheet(
            title = "Kirim struk WhatsApp",
            documentNumber = "TRX-22122026-01-001",
            documentSubtitle = "Rp 360.750",
            headerIcon = KeuanganIcons.Receipt,
            messageText = "*TB Maju Jaya*\nCabang Barat\nStruk TRX-22122026-01-001\n22 Des 2026, 09.15 · Kasir Rina\n\nSemen Gresik 40kg\n5 zak × Rp 65.000 = Rp 325.000\n\nSubtotal Rp 325.000\nPPN 11% Rp 35.750\n*Total Rp 360.750*\nTunai Rp 400.000 · Kembalian Rp 39.250",
            initialPhone = "0812-3456-7890",
            sourceHelperText = "Nomor Budi dari data pelanggan.",
            isTablet = isTablet,
            onDismiss = {},
            colors = colors,
        )
    }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun documentSettingsHpTerang() = capture("t3_doc_settings_hp_terang") { DocSettingsPreview(LightDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun documentSettingsHpGelap() = capture("t3_doc_settings_hp_gelap") { DocSettingsPreview(DarkDagaraColors) }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun whatsAppSheetHpTerang() = capture("t3_wa_sheet_hp_terang") { WaSheetPreview(LightDagaraColors, isTablet = false) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun whatsAppSheetHpGelap() = capture("t3_wa_sheet_hp_gelap") { WaSheetPreview(DarkDagaraColors, isTablet = false) }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun whatsAppSheetTabletTerang() = capture("t3_wa_sheet_tablet_terang") { WaSheetPreview(LightDagaraColors, isTablet = true) }

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun whatsAppSheetTabletGelap() = capture("t3_wa_sheet_tablet_gelap") { WaSheetPreview(DarkDagaraColors, isTablet = true) }
}
