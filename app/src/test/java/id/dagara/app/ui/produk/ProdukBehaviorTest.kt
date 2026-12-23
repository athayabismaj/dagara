package id.dagara.app.ui.produk

import android.app.Application
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.dashboard.owner.DashboardNavDestination
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class ProdukBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val actions = mutableListOf<ProdukActionId>()
    private var lastTab: DashboardNavDestination? = null

    private fun withSummary(change: (ProdukSummaryState) -> ProdukSummaryState): ProdukUiState =
        sampleProdukUiState().let { it.copy(summary = change(it.summary)) }

    private fun setScreen(
        state: ProdukUiState = sampleProdukUiState(),
        colors: DagaraColorTokens = LightDagaraColors,
        scrollState: ScrollState? = null,
    ) {
        composeRule.setContent {
            if (scrollState != null) {
                ProdukScreen(
                    state = state,
                    onAction = { actions += it },
                    onSelectPrimaryTab = { lastTab = it },
                    scrollState = scrollState,
                    colors = colors,
                )
            } else {
                ProdukScreen(
                    state = state,
                    onAction = { actions += it },
                    onSelectPrimaryTab = { lastTab = it },
                    colors = colors,
                )
            }
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneShowsProdukTitlesAndBottomTabWithoutBellOrOldStatus() {
        setScreen()

        // Judul besar 28/36 tampil 4 di bawah header, tapi disembunyikan dari pembaca layar.
        val bigTitle = composeRule.onNodeWithTag("produk-judul-besar", useUnmergedTree = true)
        bigTitle.assertHeightIsEqualTo(36.dp)
        val header = composeRule.onNodeWithTag("owner-beranda-header").getBoundsInRoot()
        assertEquals(4f, (bigTitle.getBoundsInRoot().top - header.bottom).value, 0.5f)
        composeRule.onNodeWithTag("owner-header-title", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("nav-STOCK").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-STOCK", useUnmergedTree = true).assertExists()
        composeRule.onAllNodesWithText("Produk").assertCountEquals(2) // judul header + tab bawah
        composeRule.onNodeWithTag("owner-header-bell-btn").assertDoesNotExist()

        // Pil restok, status sync, dan nilai aset lama sudah dihapus.
        composeRule.onNodeWithText("Status sync").assertDoesNotExist()
        composeRule.onNodeWithText("Tersinkron").assertDoesNotExist()
        composeRule.onNodeWithText("6 perlu restok").assertDoesNotExist()
        composeRule.onNodeWithText("Total nilai aset (HPP)").assertDoesNotExist()

        composeRule.onNodeWithTag("nav-HOME").performClick()
        assertEquals(DashboardNavDestination.BERANDA, lastTab)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun summaryCellsShowCountsAndNavigate() {
        setScreen()

        composeRule.onNodeWithContentDescription("Produk aktif, 57 produk, dari 60 produk di katalog").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Perlu restok, 7 produk, di bawah stok minimum").assertIsDisplayed()
        composeRule.onNodeWithTag("produk-titik-restok", useUnmergedTree = true).assertExists()
        // Dua kotak terpisah berjarak 12 dan sama tinggi walau keterangannya beda panjang.
        val aktif = composeRule.onNodeWithTag("produk-ringkasan-aktif").getBoundsInRoot()
        val restok = composeRule.onNodeWithTag("produk-ringkasan-restok").getBoundsInRoot()
        assertEquals(12f, (restok.left - aktif.right).value, 0.5f)
        assertEquals((aktif.bottom - aktif.top).value, (restok.bottom - restok.top).value, 0.5f)

        composeRule.onNodeWithTag("produk-ringkasan-aktif").performClick()
        composeRule.onNodeWithTag("produk-ringkasan-restok").performClick()
        assertEquals(listOf(ProdukActionId.PRODUCTS, ProdukActionId.PRODUCTS_RESTOCK), actions)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun zeroRestockShowsSafeCaptionWithoutDotAndOpensPlainList() {
        setScreen(state = withSummary { it.copy(restockCount = 0) })

        composeRule.onNodeWithContentDescription("Perlu restok, 0 produk, semua stok aman").assertIsDisplayed()
        composeRule.onNodeWithTag("produk-titik-restok", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("produk-ringkasan-restok").performClick()
        assertEquals(listOf(ProdukActionId.PRODUCTS), actions)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun loadingShowsSkeletonsAndHidesDotButMenuDoesNotWait() {
        setScreen(state = withSummary { ProdukSummaryState() })

        composeRule.onAllNodesWithTag("produk-kerangka", useUnmergedTree = true).assertCountEquals(2)
        composeRule.onAllNodesWithTag("produk-kerangka", useUnmergedTree = true)[0]
            .assertWidthIsEqualTo(56.dp)
            .assertHeightIsEqualTo(28.dp)
        composeRule.onNodeWithTag("produk-titik-restok", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Perlu restok, memuat…").assertExists()
        composeRule.onNodeWithText("Daftar produk").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun neverLoadedOfflineShowsDashInsteadOfZeroOrSafe() {
        setScreen(state = withSummary { ProdukSummaryState(neverLoaded = true, loading = false) })

        composeRule.onNodeWithContentDescription("Produk aktif, belum pernah dimuat").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Perlu restok, belum pernah dimuat").assertIsDisplayed()
        composeRule.onNodeWithTag("produk-titik-restok", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun offlineSummaryTellsWhenDataWasSaved() {
        val label = "Tidak tersambung. Data per 22 Des 2026, 10.32."
        setScreen(state = withSummary { it.copy(totalCount = null, dataAsOf = label) })

        composeRule.onNodeWithText(label).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Produk aktif, 57 produk, tampil di kasir").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun fiveMenuRowsTriggerTheirActions() {
        setScreen()

        listOf(
            "Daftar produk" to "Cari, tambah, dan ubah produk",
            "Harga & margin" to "Atur harga jual, modal, dan untung",
            "Kategori & satuan" to "Atur kelompok dan satuan produk",
            "Kartu stok" to "Lihat sisa dan riwayat stok",
            "Sesuaikan stok" to "Catat opname, koreksi, dan retur",
        ).forEach { (title, subtitle) ->
            composeRule.onNodeWithText(title).performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText(subtitle).assertIsDisplayed()
        }
        composeRule.onNodeWithText("Katalog").assertExists()
        composeRule.onNodeWithText("Kontrol stok").assertExists()

        listOf(
            ProdukActionId.PRODUCTS,
            ProdukActionId.PRICES,
            ProdukActionId.STOCK_CARD,
            ProdukActionId.ADJUST_STOCK,
        ).forEach { id ->
            composeRule.onNodeWithTag("produk-baris-${id.name}")
                .performScrollTo()
                .assertHeightIsAtLeast(64.dp)
                .performClick()
        }
        assertEquals(
            listOf(
                ProdukActionId.PRODUCTS,
                ProdukActionId.PRICES,
                ProdukActionId.STOCK_CARD,
                ProdukActionId.ADJUST_STOCK,
            ),
            actions,
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun kategoriDanSatuanRowOpensPageDirectly() {
        setScreen(colors = DarkDagaraColors)

        composeRule.onNodeWithTag("produk-baris-CATEGORIES_AND_UNITS").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(ProdukActionId.CATEGORIES_AND_UNITS), actions)
        composeRule.onNodeWithTag("produk-kategori-satuan-sheet").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w390dp-h640dp-mdpi")
    fun phoneFabIsRound56AndLastRowStops24AboveIt() {
        val scrollState = ScrollState(0)
        setScreen(scrollState = scrollState)

        val fab = composeRule.onNodeWithContentDescription("Tambah produk")
        fab.assertWidthIsEqualTo(56.dp).assertHeightIsEqualTo(56.dp)
        val fabBounds = fab.getBoundsInRoot()
        val navBounds = composeRule.onNodeWithTag("nav-STOCK").getBoundsInRoot()
        assertTrue(navBounds.top - fabBounds.bottom >= 16.dp - 1.dp)

        runBlocking { scrollState.scrollTo(scrollState.maxValue) }
        composeRule.waitForIdle()
        val lastRow = composeRule.onNodeWithTag("produk-baris-ADJUST_STOCK").getBoundsInRoot()
        val gap = fabBounds.top - lastRow.bottom
        assertEquals(24f, gap.value, 1f)

        fab.performClick()
        assertEquals(listOf(ProdukActionId.ADD_PRODUCT), actions)
    }

    @Test
    @Config(qualifiers = "w820dp-h1180dp-mdpi")
    fun tabletPortraitUsesHeaderButtonRailAndNoFabOrBottomBar() {
        setScreen()

        composeRule.onNodeWithTag("produk-fab").assertDoesNotExist()
        composeRule.onNodeWithTag("nav-STOCK").assertDoesNotExist()
        composeRule.onNodeWithTag("owner-sidebar-rail").assertExists()
        composeRule.onNodeWithTag("owner-header-subtitle").assertDoesNotExist()
        composeRule.onNodeWithTag("produk-judul-besar").assertDoesNotExist()

        composeRule.onNodeWithTag("produk-tambah-tablet").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithContentDescription("Tambah produk").assertIsDisplayed()
        composeRule.onNodeWithTag("produk-tambah-tablet").performClick()

        composeRule.onNodeWithTag("produk-baris-PRODUCTS").assertHeightIsAtLeast(68.dp)

        // Satu kolom: Kontrol stok di bawah Katalog.
        val katalog = composeRule.onNodeWithTag("produk-grup-katalog").getBoundsInRoot()
        val kontrol = composeRule.onNodeWithTag("produk-grup-kontrol-stok").getBoundsInRoot()
        assertTrue(kontrol.top > katalog.bottom)
        assertEquals(listOf(ProdukActionId.ADD_PRODUCT), actions)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun tabletLandscapeShowsSidebarProdukAndTwoTopAlignedColumnsWithin880() {
        var collapsed by mutableStateOf(false)
        composeRule.setContent {
            ProdukScreen(
                state = sampleProdukUiState(),
                onAction = { actions += it },
                isLandscapeSidebarCollapsed = collapsed,
                onToggleLandscapeSidebarCollapsed = { collapsed = !collapsed },
                colors = LightDagaraColors,
            )
        }

        composeRule.onNodeWithTag("owner-sidebar-full").assertExists()
        composeRule.onNodeWithTag("owner-sidebar-STOK", useUnmergedTree = true).assertExists()
        composeRule.onNode(hasText("Produk") and androidx.compose.ui.test.hasAnyAncestor(
            androidx.compose.ui.test.hasTestTag("owner-sidebar-full")
        )).assertExists()

        val katalog = composeRule.onNodeWithTag("produk-grup-katalog").getBoundsInRoot()
        val kontrol = composeRule.onNodeWithTag("produk-grup-kontrol-stok").getBoundsInRoot()
        assertEquals(katalog.top.value, kontrol.top.value, 0.5f)
        assertEquals(20f, (kontrol.left - katalog.right).value, 0.5f)

        val summary = composeRule.onNodeWithTag("produk-ringkasan").getBoundsInRoot()
        assertTrue(summary.right - summary.left <= 880.dp)
        assertEquals(summary.left.value, katalog.left.value, 0.5f)
        assertEquals(summary.right.value, kontrol.right.value, 0.5f)

        composeRule.onNodeWithTag("produk-baris-CATEGORIES_AND_UNITS").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("produk-kategori-satuan-dialog").assertDoesNotExist()
        assertTrue(ProdukActionId.CATEGORIES_AND_UNITS in actions)
    }
}
