package id.dagara.app.ui.produk.stok

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.ui.produk.shared.ProdukSearchState
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Tangkapan layar halaman Stok: `app/build/roborazzi/stok_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class StokScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val options = RoborazziOptions(taskType = RoborazziTaskType.Record)
    private val sidebar = ProdukSidebarModel(userName = "Hendra Wijaya", role = "OWNER", storeName = "Toko Bangunan Dewi")

    private fun capture(
        name: String,
        colors: DagaraColorTokens,
        state: StokUiState,
        fontScale: Float = 1f,
        outlets: List<OutletSummary> = emptyList(),
        openTag: String? = null,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                StokScreen(
                    state = state,
                    actions = StokActions(),
                    searchState = ProdukSearchState(),
                    today = sampleStokToday,
                    outlets = outlets,
                    sidebar = sidebar,
                    colors = colors,
                )
            }
        }
        if (openTag != null) composeRule.onNodeWithTag(openTag).performClick()
        composeRule.waitForIdle()
        val root = if (openTag != null) composeRule.onNode(isDialog()) else composeRule.onRoot()
        val file = File("build/roborazzi/stok_$name.png").apply { parentFile?.mkdirs() }
        root.captureRoboImage(file = file, roborazziOptions = options)
    }

    private fun StokUiState.withFacets() = copy(facets = sampleStokFacets(), preview = FilterPreviewState.Count(57))

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun kartuHpTerang() = capture("kartu_hp_terang", LightDagaraColors, sampleKartuStokState())

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun kartuHpGelapOutlet() =
        capture("kartu_hp_gelap_outlet", DarkDagaraColors, sampleKartuStokState(), outlets = sampleStokOutlets)

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun kartuHp360HurufBesar() = capture(
        "kartu_hp360_huruf_besar", LightDagaraColors, sampleKartuStokState(), fontScale = 1.3f, outlets = sampleStokOutlets,
    )

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun kartuHpFilter() =
        capture("kartu_hp_filter", LightDagaraColors, sampleKartuStokState().withFacets(), openTag = "stok-filter")

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpPilihOutlet() = capture(
        "hp_pilih_outlet", LightDagaraColors, sampleKartuStokState(), outlets = sampleStokOutlets, openTag = "stok-outlet",
    )

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hpKosong() = capture(
        "hp_kosong_filter", DarkDagaraColors, StokUiState(isLoading = false, filter = StokFilter().toRestock()),
    )

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun kartuTabletTegak() = capture("kartu_tablet_tegak", LightDagaraColors, sampleKartuStokState())

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun opnameHpTerang() = capture("opname_hp_terang", LightDagaraColors, sampleOpnameState())

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun opnameHp360HurufBesar() = capture("opname_hp360_huruf_besar", LightDagaraColors, sampleOpnameState(), fontScale = 1.3f)

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun opnameTabletMendatarGelap() =
        capture("opname_tablet_mendatar_gelap", DarkDagaraColors, sampleOpnameState(), outlets = sampleStokOutlets)

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun opnameTabletFilterGelap() =
        capture("opname_tablet_filter_gelap", DarkDagaraColors, sampleOpnameState().withFacets(), openTag = "stok-filter")
}
