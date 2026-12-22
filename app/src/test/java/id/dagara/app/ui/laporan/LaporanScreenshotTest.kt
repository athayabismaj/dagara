package id.dagara.app.ui.laporan

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshot Roborazzi K4 Laporan: `app/build/roborazzi/laporan_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class LaporanScreenshotTest {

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
    private fun Laporan(colors: DagaraColorTokens, tab: LaporanTab) {
        CompositionLocalProvider(LocalDagaraColors provides colors) {
            LaporanScreen(
                uiState = sampleLaporanUiState(tab),
                onBack = {},
                onSelectTab = {},
                onApplyPeriod = { _, _, _ -> },
                onRetryActiveTab = {},
                onToggleExpandDaily = {},
                onToggleExpandProducts = {},
                onStockQueryChange = {},
                onToggleShowZeroStock = {},
                onToggleExpandStock = {},
                onSelectTagihanKind = {},
                onOpenKasHarian = {},
                onOpenCustomerDetail = {},
                onOpenSupplierDetail = {},
                reduceMotion = true,
            )
        }
    }

    // Penjualan (HP, tablet tegak, tablet mendatar — terang & gelap)
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun penjualanHpTerang() = capture("laporan_penjualan_hp_terang") { Laporan(LightDagaraColors, LaporanTab.PENJUALAN) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun penjualanHpGelap() = capture("laporan_penjualan_hp_gelap") { Laporan(DarkDagaraColors, LaporanTab.PENJUALAN) }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun penjualanTabletTegakTerang() = capture("laporan_penjualan_tablet_tegak_terang") { Laporan(LightDagaraColors, LaporanTab.PENJUALAN) }

    @Test @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun penjualanTabletTegakGelap() = capture("laporan_penjualan_tablet_tegak_gelap") { Laporan(DarkDagaraColors, LaporanTab.PENJUALAN) }

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun penjualanTabletMendatarTerang() = capture("laporan_penjualan_tablet_mendatar_terang") { Laporan(LightDagaraColors, LaporanTab.PENJUALAN) }

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun penjualanTabletMendatarGelap() = capture("laporan_penjualan_tablet_mendatar_gelap") { Laporan(DarkDagaraColors, LaporanTab.PENJUALAN) }

    // Produk, Shift, Stok, Tagihan
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun produkHpTerang() = capture("laporan_produk_hp_terang") { Laporan(LightDagaraColors, LaporanTab.PRODUK) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun shiftHpGelap() = capture("laporan_shift_hp_gelap") { Laporan(DarkDagaraColors, LaporanTab.SHIFT) }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun stokHpTerang() = capture("laporan_stok_hp_terang") { Laporan(LightDagaraColors, LaporanTab.STOK) }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun tagihanHpGelap() = capture("laporan_tagihan_hp_gelap") { Laporan(DarkDagaraColors, LaporanTab.TAGIHAN) }

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun periodeSheetHpTerang() {
        composeRule.setContent { Laporan(LightDagaraColors, LaporanTab.PENJUALAN) }
        composeRule.onNodeWithTag("laporan-period-button").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(file = output("laporan_periode_sheet_hp_terang"), roborazziOptions = options)
    }
}
