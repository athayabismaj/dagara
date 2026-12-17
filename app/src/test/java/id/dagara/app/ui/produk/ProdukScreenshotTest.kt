package id.dagara.app.ui.produk

import android.app.Application
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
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

/** Tangkapan layar halaman Produk: `app/build/roborazzi/produk_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class ProdukScreenshotTest {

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
    private fun Produk(
        colors: DagaraColorTokens,
        state: ProdukUiState = sampleProdukUiState(),
        scrolled: Boolean = false,
    ) {
        ProdukScreen(
            state = state,
            onAction = {},
            scrollState = ScrollState(if (scrolled) Int.MAX_VALUE else 0),
            colors = colors,
        )
    }

    // HP terang & gelap, atas dan sudah digulir.
    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpTerangAtas() = capture("produk_hp_terang_atas") { Produk(LightDagaraColors) }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hpGelapAtas() = capture("produk_hp_gelap_atas") { Produk(DarkDagaraColors) }

    @Test
    @Config(qualifiers = "w390dp-h640dp-mdpi")
    fun hpTerangDigulir() = capture("produk_hp_terang_digulir") { Produk(LightDagaraColors, scrolled = true) }

    @Test
    @Config(qualifiers = "w390dp-h640dp-night-mdpi")
    fun hpGelapDigulir() = capture("produk_hp_gelap_digulir") { Produk(DarkDagaraColors, scrolled = true) }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun hpTerangMemuat() = capture("produk_hp_terang_memuat") {
        Produk(
            LightDagaraColors,
            state = sampleProdukUiState().copy(activeProductsCount = null, lowStockCount = null, loading = true),
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hpGelapSemuaAman() = capture("produk_hp_gelap_semua_aman") {
        Produk(DarkDagaraColors, state = sampleProdukUiState().copy(lowStockCount = 0))
    }

    // Tablet tegak & mendatar, terang & gelap.
    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun tabletTegakTerang() = capture("produk_tablet_tegak_terang") { Produk(LightDagaraColors) }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun tabletTegakGelap() = capture("produk_tablet_tegak_gelap") { Produk(DarkDagaraColors) }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun tabletMendatarTerang() = capture("produk_tablet_mendatar_terang") { Produk(LightDagaraColors) }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun tabletMendatarGelap() = capture("produk_tablet_mendatar_gelap") { Produk(DarkDagaraColors) }

    // Lembar Kategori & satuan (HP) dan dialog kecil (tablet).
    private fun captureSheet(name: String, colors: DagaraColorTokens) {
        composeRule.setContent { Produk(colors) }
        composeRule.onNodeWithTag("produk-baris-CATEGORIES_AND_UNITS").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        captureScreenRoboImage(file = output(name), roborazziOptions = options)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun sheetKategoriSatuanHpTerang() = captureSheet("produk_sheet_kategori_satuan_hp_terang", LightDagaraColors)

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun sheetKategoriSatuanHpGelap() = captureSheet("produk_sheet_kategori_satuan_hp_gelap", DarkDagaraColors)

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun dialogKategoriSatuanTabletTerang() =
        captureSheet("produk_dialog_kategori_satuan_tablet_terang", LightDagaraColors)

    @Test
    @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun dialogKategoriSatuanTabletGelap() =
        captureSheet("produk_dialog_kategori_satuan_tablet_gelap", DarkDagaraColors)
}
