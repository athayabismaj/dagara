package id.dagara.app.ui.produk.form

import android.app.Application
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.domain.pricing.PricingSettings
import id.dagara.app.ui.produk.harga.TierInput
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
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

/** Tangkapan layar Tambah dan Edit produk: `app/build/roborazzi/produk_form_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class ProdukFormScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val filled = ProdukFormUiState(
        isNew = true,
        form = sampleNewProdukForm().let {
            it.copy(
                hasSecondUnit = true,
                secondUnit = FormOption("u2", "palet"),
                secondFactor = "40",
                price = it.price.copy(tiers = listOf(TierInput(1, "10", "57000"))),
            )
        },
    )
    private val partial = filled.copy(
        phase = FormPhase.PARTIAL,
        savedProductId = "p-1",
        remaining = listOf(SaveStep.STOCK),
        notice = FormNotice("Produk sudah tersimpan. Stok awal belum.", OFFLINE_REJECTION, isWarning = true),
    )
    private val clash = sampleEditProdukState().let { it.copy(form = it.form!!.copy(price = it.form.price.copy(cost = "7600", retail = "9000"))) }

    private fun capture(name: String, colors: DagaraColorTokens, state: ProdukFormUiState, fontScale: Float = 1f) {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                ProdukFormScreen(
                    state = state,
                    options = ProdukFormOptionsState(),
                    actions = ProdukFormActions(),
                    tax = PricingSettings(),
                    sidebar = ProdukSidebarModel(userName = "Hendra Wijaya", role = "OWNER", storeName = "Toko Bangunan Dewi"),
                    scrollState = ScrollState(0),
                    colors = colors,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            file = File("build/roborazzi/produk_form_$name.png").apply { parentFile?.mkdirs() },
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    @Test @Config(qualifiers = "w390dp-h1900dp-mdpi")
    fun tambahKosongTerang() = capture("tambah_kosong", LightDagaraColors, ProdukFormUiState(isNew = true, form = ProdukForm()))

    @Test @Config(qualifiers = "w390dp-h2300dp-night-mdpi")
    fun tambahTerisiGelap() = capture("tambah_terisi_gelap", DarkDagaraColors, filled)

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun tambahSebagian() = capture("tambah_sebagian", LightDagaraColors, partial)

    @Test @Config(qualifiers = "w360dp-h2700dp-mdpi")
    fun tambahHurufBesar() = capture("tambah_huruf_besar", LightDagaraColors, filled, fontScale = 1.3f)

    @Test @Config(qualifiers = "w390dp-h2100dp-mdpi")
    fun editTerang() = capture("edit", LightDagaraColors, clash)

    @Test @Config(qualifiers = "w390dp-h2000dp-night-mdpi")
    fun editGelap() = capture("edit_gelap", DarkDagaraColors, sampleEditProdukState())

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun tabletTegak() = capture("tablet_tegak", LightDagaraColors, filled)

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun tabletMendatarGelap() = capture("tablet_mendatar_gelap", DarkDagaraColors, sampleEditProdukState())
}
