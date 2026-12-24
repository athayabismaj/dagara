package id.dagara.app.ui.produk.mutasi

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.produk.stok.sampleStokOutlets
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Perilaku dan tangkapan layar Mutasi stok: `app/build/roborazzi/mutasi_stok_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class MutasiStokScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val events = mutableListOf<String>()
    private var state by mutableStateOf(sampleMutasiStokState())

    private fun setScreen(
        initial: MutasiStokUiState = sampleMutasiStokState(),
        outlets: List<OutletSummary> = emptyList(),
        colors: DagaraColorTokens = LightDagaraColors,
        fontScale: Float = 1f,
    ) {
        state = initial
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                MutasiStokScreen(
                    state = state,
                    actions = MutasiStokActions(
                        onBack = { events += "kembali" },
                        onAdjustStock = { events += "sesuaikan" },
                        onSelectOutlet = { events += "outlet:$it" },
                        onSelectPeriod = { preset, _, _ -> events += "periode:$preset" },
                        onShowAllPeriods = { events += "semua" },
                        onRetry = { events += "coba-lagi" },
                    ),
                    outlets = outlets,
                    sidebar = ProdukSidebarModel(userName = "Hendra Wijaya", role = "OWNER", storeName = "Toko Bangunan Dewi"),
                    colors = colors,
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun shoot(name: String, isDialog: Boolean = false) {
        val root = if (isDialog) composeRule.onNode(isDialog()) else composeRule.onRoot()
        val file = File("build/roborazzi/mutasi_stok_$name.png").apply { parentFile?.mkdirs() }
        root.captureRoboImage(file = file, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    private fun row(id: String) = composeRule.run {
        onNodeWithTag("mutasi-stok-list").performScrollToNode(hasTestTag("mutasi-stok-baris-$id"))
        onNodeWithTag("mutasi-stok-baris-$id")
    }

    @Test
    fun showsStockCostSummaryAndRows() {
        setScreen()
        composeRule.onNodeWithTag("mutasi-stok-saat-ini")
            .assertTextContains("9").assertTextContains("Menipis")
            .assertTextContains("Harga beli (HPP) Rp 46.000 per lembar")
        composeRule.onNodeWithTag("mutasi-stok-ringkasan").assertTextContains("−29").assertTextContains("Masuk 19 · keluar 48")
        row("m12").assertTextContains("−6 lembar").assertTextContains("Sisa 9 lembar")
        row("m8").assertTextContains("Koreksi harga beli").assertTextContains("Stok tetap")
        composeRule.onNodeWithTag("mutasi-stok-outlet").assertDoesNotExist()
        composeRule.onNodeWithTag("mutasi-stok-sesuaikan").performClick()
        assertEquals(listOf("sesuaikan"), events)
        shoot("hp_terang")
    }

    @Test
    fun rowOpensDetailsWithStockBeforeAndAfter() {
        setScreen()
        row("m10").performClick()
        composeRule.onNodeWithTag("mutasi-stok-rincian").assertIsDisplayed()
        composeRule.onNodeWithText("21 lembar").assertIsDisplayed()
        composeRule.onNodeWithText("Pecah saat bongkar muat").assertIsDisplayed()
        shoot("hp_rincian", isDialog = true)
    }

    @Test
    fun periodAndOutletCanBeChanged() {
        setScreen(outlets = sampleStokOutlets)
        composeRule.onNodeWithTag("mutasi-stok-periode").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("mutasi-stok-outlet").performClick()
        composeRule.onNodeWithText("Cabang Timur").performClick()
        assertEquals(listOf("outlet:outlet-2"), events)
        composeRule.onNodeWithTag("mutasi-stok-periode").performClick()
        composeRule.onNode(isDialog()).assertExists()
    }

    @Test
    fun emptyPeriodOffersAllRecords() {
        val empty = sampleMutasiStokState().copy(mutations = emptyList(), hasMore = false)
        setScreen(empty)
        composeRule.onNodeWithText("Belum ada mutasi pada periode ini").assertIsDisplayed()
        composeRule.onNodeWithTag("mutasi-stok-lihat-semua").performClick()
        assertEquals(listOf("semua"), events)
        state = empty.copy(period = empty.period.copy(preset = KeuanganPeriodPreset.SEMUA))
        composeRule.onNodeWithText("Belum ada mutasi").assertIsDisplayed()
        composeRule.onNodeWithTag("mutasi-stok-lihat-semua").assertDoesNotExist()
    }

    @Test
    fun firstLoadFailureHidesTheAdjustButton() {
        setScreen(MutasiStokUiState(state.period, state.today, state.zone, isLoading = false, error = "Stok butuh internet."))
        composeRule.onNodeWithTag("mutasi-stok-sesuaikan").assertDoesNotExist()
        composeRule.onNodeWithTag("mutasi-stok-coba-lagi").performClick()
        assertEquals(listOf("coba-lagi"), events)
    }

    @Test @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun hpGelapSaldoBerbeda() {
        val sample = sampleMutasiStokState()
        val card = sample.card?.copy(reconciled = false, ledgerBalance = BigDecimal("11"))
        setScreen(sample.copy(card = card), sampleStokOutlets, DarkDagaraColors)
        composeRule.onNodeWithTag("mutasi-stok-saldo-buku").assertIsDisplayed()
        shoot("hp_gelap_saldo_berbeda")
    }

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun hp360HurufBesar() {
        setScreen(fontScale = 1.3f)
        shoot("hp360_huruf_besar")
    }

    @Test @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun tabletTegak() {
        setScreen()
        shoot("tablet_tegak")
    }

    @Test @Config(qualifiers = "w1180dp-h820dp-night-mdpi")
    fun tabletMendatarGelap() {
        setScreen(colors = DarkDagaraColors)
        shoot("tablet_mendatar_gelap")
    }
}
