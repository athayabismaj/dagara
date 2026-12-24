package id.dagara.app.ui.produk.daftar

import android.app.Application
import androidx.compose.runtime.Composable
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

/** Tangkapan layar Daftar produk: `app/build/roborazzi/daftar_produk_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class DaftarProdukScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val options = RoborazziOptions(taskType = RoborazziTaskType.Record)
    private val sidebar = ProdukSidebarModel(userName = "Hendra Wijaya", role = "OWNER", storeName = "Toko Bangunan Dewi")

    private fun file(name: String) = File("build/roborazzi/daftar_produk_$name.png").apply { parentFile?.mkdirs() }

    private fun capture(
        name: String,
        colors: DagaraColorTokens,
        state: DaftarProdukUiState = sampleDaftarProdukState(),
        fontScale: Float = 1f,
        search: ProdukSearchState = ProdukSearchState(),
        openFilter: Boolean = false,
    ) {
        composeRule.setContent {
            Scaled(fontScale) {
                DaftarProdukScreen(
                    state = state,
                    actions = DaftarProdukActions(),
                    searchState = search,
                    sidebar = sidebar,
                    tabs = DaftarProdukTab.entries,
                    colors = colors,
                )
            }
        }
        if (openFilter) composeRule.onNodeWithTag("daftar-produk-filter").performClick()
        composeRule.waitForIdle()
        val root = if (openFilter) composeRule.onNode(isDialog()) else composeRule.onRoot()
        root.captureRoboImage(file = file(name), roborazziOptions = options)
    }

    @Composable
    private fun Scaled(fontScale: Float, content: @Composable () -> Unit) =
        CompositionLocalProvider(LocalDensity provides Density(1f, fontScale), content = content)

    private val filterState = sampleDaftarProdukState().copy(
        facets = sampleProductFacets(),
        preview = FilterPreviewState.Count(60),
    )

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpTerang() = capture("hp_terang", LightDagaraColors)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hpGelap() = capture("hp_gelap", DarkDagaraColors)

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun hp360HurufBesar() = capture("hp360_huruf_besar", LightDagaraColors, fontScale = 1.3f)

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpFilter() = capture("hp_filter", LightDagaraColors, filterState, openFilter = true)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hpFilterGelap() = capture("hp_filter_gelap", DarkDagaraColors, filterState, openFilter = true)

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpKosong() = capture("hp_kosong", LightDagaraColors, DaftarProdukUiState(isLoading = false))

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpMemuat() = capture("hp_memuat", LightDagaraColors, DaftarProdukUiState())

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hpOfflineCari() = capture(
        "hp_offline_cari",
        DarkDagaraColors,
        sampleDaftarProdukState().copy(
            summary = null,
            isOffline = true,
            hasMore = false,
            note = "Tidak tersambung. Data per 22 Des 2026, 10.32. Filter dan urutan butuh internet; " +
                "pencarian tetap bisa dipakai. Produk nonaktif bisa belum lengkap.",
        ),
        search = ProdukSearchState("bata"),
    )

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun tabletTegak() = capture("tablet_tegak", LightDagaraColors)

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun tabletMendatarGelap() = capture("tablet_mendatar_gelap", DarkDagaraColors)

    @Test @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun tabletFilter() = capture("tablet_filter", LightDagaraColors, filterState, openFilter = true)

    private val priceFilterState = sampleHargaMarginState().copy(
        facets = sampleProductFacets(),
        preview = FilterPreviewState.Count(60),
    )

    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hargaHpTerang() = capture("harga_hp_terang", LightDagaraColors, sampleHargaMarginState())

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hargaHpGelap() = capture("harga_hp_gelap", DarkDagaraColors, sampleHargaMarginState())

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun hargaHp360HurufBesar() =
        capture("harga_hp360_huruf_besar", LightDagaraColors, sampleHargaMarginState(), fontScale = 1.3f)

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hargaHpFilterGelap() = capture("harga_hp_filter_gelap", DarkDagaraColors, priceFilterState, openFilter = true)

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun hargaTabletTegak() = capture("harga_tablet_tegak", LightDagaraColors, sampleHargaMarginState())

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun hargaTabletMendatarGelap() = capture("harga_tablet_mendatar_gelap", DarkDagaraColors, sampleHargaMarginState())
}
