package id.dagara.app.ui.produk.sesuaikan

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.repository.UnsentSales
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File
import java.math.BigDecimal
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Tangkapan layar form Sesuaikan stok: `app/build/roborazzi/sesuaikan_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class SesuaikanStokScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val sidebar = ProdukSidebarModel(userName = "Hendra Wijaya", role = "OWNER", storeName = "Toko Bangunan Dewi")
    private val waiting = listOf(OtherAdjustment("1", AdjustTarget("x"), "Semen Gresik 40 kg", OtherStatus.UNCONFIRMED))

    private fun capture(name: String, colors: DagaraColorTokens, state: SesuaikanStokUiState, fontScale: Float = 1f) {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                SesuaikanStokScreen(state, StockPickerState(), SesuaikanStokActions(), sidebar = sidebar, colors = colors)
            }
        }
        composeRule.waitForIdle()
        val file = File("build/roborazzi/sesuaikan_$name.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(file = file, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test @Config(qualifiers = "w390dp-h1500dp-mdpi")
    fun opnameHpTerang() = capture("opname_hp_terang", LightDagaraColors, sampleSesuaikanState())

    @Test @Config(qualifiers = "w390dp-h1700dp-night-mdpi")
    fun berubahHpGelap() = capture("berubah_hp_gelap", DarkDagaraColors, sampleSesuaikanChangedState().copy(others = waiting))

    @Test @Config(qualifiers = "w390dp-h1700dp-mdpi")
    fun belumTerkirimHpTerang() = capture(
        "belum_terkirim_hp_terang", LightDagaraColors,
        sampleSesuaikanState().copy(unsent = UnsentSales(saleCount = 1, quantity = BigDecimal(2), otherAccountCount = 1)),
    )

    @Test @Config(qualifiers = "w360dp-h2000dp-mdpi")
    fun tambahHp360HurufBesar() = capture(
        "tambah_hp360_huruf_besar", LightDagaraColors,
        sampleSesuaikanState(AdjustForm(quantity = "2", inSecondUnit = true)).let {
            it.copy(stock = it.stock!!.copy(secondUnit = "dus", secondFactor = "40"))
        },
        fontScale = 1.3f,
    )

    @Test @Config(qualifiers = "w820dp-h1500dp-mdpi")
    fun rusakTabletTegak() = capture("rusak_tablet_tegak", LightDagaraColors, sampleSesuaikanDamageState())

    @Test @Config(qualifiers = "w1180dp-h1500dp-night-mdpi")
    fun belumPastiTabletGelap() = capture(
        "belum_pasti_tablet_gelap", DarkDagaraColors,
        sampleSesuaikanState().copy(phase = AdjustPhase.UNCONFIRMED, notice = unconfirmedNotice(null), others = waiting),
    )

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun pilihBarangHp() = capture("pilih_barang_hp", LightDagaraColors, SesuaikanStokUiState(today = sampleSesuaikanState().today, others = waiting))
}
