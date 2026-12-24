package id.dagara.app.ui.produk.daftar

import android.app.Application
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.KeyInjectionScope
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.CatalogPriceCondition
import id.dagara.app.data.model.CatalogPromoFilter
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.CatalogStockFilter
import id.dagara.app.ui.produk.shared.ProdukSearchState
import id.dagara.app.ui.produk.shared.testItem
import id.dagara.app.ui.settings.ProfileToastState
import id.dagara.app.ui.settings.ProfileToastTone
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class DaftarProdukScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val events = mutableListOf<String>()
    private val typed = mutableListOf<String>()
    private val submitted = mutableListOf<String>()
    private lateinit var searchState: ProdukSearchState
    private var state by mutableStateOf(sampleDaftarProdukState())
    private var tabs = DaftarProdukTab.entries.toList()
    private var toast by mutableStateOf<ProfileToastState?>(null)

    private fun setScreen(initial: DaftarProdukUiState = sampleDaftarProdukState(), listState: LazyListState = LazyListState()) {
        state = initial
        searchState = ProdukSearchState().apply {
            onTextChanged = { typed += it }
            onSubmit = { submitted += it }
        }
        composeRule.setContent {
            DaftarProdukScreen(
                state = state,
                actions = DaftarProdukActions(
                    onBack = { events += "kembali" },
                    onProductClick = { events += "produk:$it" },
                    onAdd = { events += "tambah" },
                    onImport = { events += "impor" },
                    onLabelMassal = { events += "label" },
                    onShowRestock = { events += "restok" },
                    onShowPriceCondition = { events += "harga:$it" },
                    onClearFilter = { events += "hapus-filter" },
                    onRetry = { events += "coba-lagi" },
                    onApplyFilter = {
                        events += if (it.priceCondition == CatalogPriceCondition.ALL && it.promo == CatalogPromoFilter.ALL) {
                            "filter:${it.status}/${it.stock}/${it.categoryName}"
                        } else {
                            "filter:${it.priceCondition}/${it.promo}/${it.sort}"
                        }
                    },
                    onLoadNextPage = { events += "lanjut" },
                ),
                searchState = searchState,
                tabs = tabs,
                onSelectTab = { events += "tab:${it.key}" },
                toast = toast,
                onConsumeToast = { toast = null },
                listState = listState,
                colors = LightDagaraColors,
            )
        }
        composeRule.waitForIdle()
        events.clear()
    }

    /** Meniru alat pemindai: semua huruf dan Enter dalam satu tarikan, tanpa menunggu layar digambar ulang. */
    private fun scan(code: String, end: Key = Key.Enter) {
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("daftar-produk-screen").performKeyInput {
            code.forEach { typeDigit(it) }
            pressKey(end, pressDurationMillis = 1)
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
    }

    private fun KeyInjectionScope.typeDigit(char: Char) {
        val key = when (char) {
            '0' -> Key.Zero; '1' -> Key.One; '2' -> Key.Two; '3' -> Key.Three; '4' -> Key.Four
            '5' -> Key.Five; '6' -> Key.Six; '7' -> Key.Seven; '8' -> Key.Eight; else -> Key.Nine
        }
        pressKey(key, pressDurationMillis = 1)
    }

    @Test
    fun scannerWorksWithoutOpeningSearchFirst() {
        setScreen()
        scan("8991234567890")

        assertEquals("8991234567890", searchState.value.text)
        assertEquals(listOf("8991234567890"), submitted)
        assertEquals("8991234567890", typed.last())
        composeRule.onNodeWithTag("daftar-produk-kolom-cari").assertIsDisplayed().assertTextEquals("8991234567890")
        // Enter tidak membuka produk, menambah, atau kembali.
        assertTrue(events.isEmpty())
    }

    @Test
    fun nextScanReplacesThePreviousCode() {
        setScreen()
        scan("8991234567890")
        scan("8990000000017", end = Key.NumPadEnter)
        assertEquals("8990000000017", searchState.value.text)
        assertEquals(listOf("8991234567890", "8990000000017"), submitted)
        assertTrue(events.isEmpty())
    }

    @Test
    fun scannerWorksInsideTheOpenSearchField() {
        setScreen()
        composeRule.onNodeWithTag("daftar-produk-cari").performClick()
        composeRule.waitForIdle()
        assertTrue(searchState.isFieldFocused)

        scan("8991234567890")
        assertEquals("8991234567890", searchState.value.text)
        scan("8990000000017")
        assertEquals("8990000000017", searchState.value.text)
        assertEquals(listOf("8991234567890", "8990000000017"), submitted)
        assertTrue(events.isEmpty())
    }

    @Test
    fun scannerWorksAgainAfterSearchIsClosed() {
        setScreen()
        scan("8991234567890")
        composeRule.onNodeWithTag("daftar-produk-tutup-cari").performClick()
        composeRule.waitForIdle()
        assertEquals("", submitted.last())
        scan("8990000000017")
        assertEquals("8990000000017", submitted.last())
    }

    @Test
    fun softKeyboardSearchActionSubmits() {
        setScreen()
        composeRule.onNodeWithTag("daftar-produk-cari").performClick()
        composeRule.onNodeWithTag("daftar-produk-kolom-cari").performTextInput("semen")
        composeRule.onNodeWithTag("daftar-produk-kolom-cari").performImeAction()
        assertEquals(listOf("semen"), submitted)
    }

    @Test
    fun headerButtonsAreLargeEnoughAndTriggerActions() {
        setScreen()
        listOf("kembali", "cari", "filter", "label-massal").forEach {
            composeRule.onNodeWithTag("daftar-produk-$it").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        composeRule.onNodeWithTag("daftar-produk-label-massal").performClick()
        composeRule.onNodeWithTag("daftar-produk-fab").performClick()
        composeRule.onNodeWithTag("daftar-produk-pintasan-restok").performClick()
        composeRule.onNodeWithTag("daftar-produk-baris-SMN-005").performClick()
        composeRule.onNodeWithTag("daftar-produk-kembali").performClick()
        assertEquals(listOf("label", "tambah", "restok", "produk:SMN-005", "kembali"), events.filter { it != "lanjut" })
    }

    @Test
    fun rowsShowStockConditions() {
        setScreen()
        composeRule.onNodeWithTag("daftar-produk-baris-ATP-005").assertTextContains("9 lembar")
        composeRule.onNodeWithTag("daftar-produk-baris-KYU-005").assertTextContains("Habis")
        composeRule.onNodeWithTag("daftar-produk-baris-PSR-003").assertTextContains("Nonaktif")
        composeRule.onNodeWithTag("daftar-produk-baris-PSR-005").assertTextContains("1.883 pcs")
    }

    @Test
    fun unknownStockIsNotShownAsEmpty() {
        setScreen(sampleDaftarProdukState().copy(items = listOf(testItem("a", stock = null)), summary = null, hasMore = false))
        composeRule.onNodeWithTag("daftar-produk-baris-a").assertTextContains("Stok belum diketahui")
        composeRule.onNodeWithTag("daftar-produk-ringkasan").assertDoesNotExist()
    }

    @Test
    fun activeFilterIsOnlyMarkedOnTheIcon() {
        setScreen(sampleDaftarProdukState().copy(filter = ProdukFilter(status = CatalogStatusFilter.ACTIVE)))
        composeRule.onNodeWithContentDescription("Filter, ada filter aktif").assertIsDisplayed()
        composeRule.onNodeWithTag("daftar-produk-filter-titik", useUnmergedTree = true).assertExists()
    }

    @Test
    fun filterSheetAppliesDraftAndKeepsSelectedCategoryWithZeroProducts() {
        setScreen(
            sampleDaftarProdukState().copy(
                filter = ProdukFilter(categoryId = "x", categoryName = "Kaca"),
                facets = sampleProductFacets(),
                preview = FilterPreviewState.Count(7),
            ),
        )
        composeRule.onNodeWithTag("daftar-produk-filter").performClick()
        composeRule.onNodeWithTag("daftar-produk-filter-kategori-x").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("daftar-produk-filter-stok-restock").performScrollTo().performClick()
        composeRule.onNodeWithText("Tampilkan 7 produk").performClick()
        assertEquals(
            listOf("filter:${CatalogStatusFilter.ALL}/${CatalogStockFilter.RESTOCK}/Kaca"),
            events.filter { it != "lanjut" },
        )
        composeRule.onNodeWithTag("daftar-produk-lembar-filter").assertDoesNotExist()
    }

    @Test
    fun offlineDisablesFilterAndExplains() {
        setScreen(sampleDaftarProdukState().copy(isOffline = true, summary = null, note = "Tidak tersambung. Data per 10.32."))
        composeRule.onNodeWithContentDescription("Filter, butuh internet").assertIsNotEnabled()
        composeRule.onNodeWithTag("daftar-produk-keterangan").assertIsDisplayed()
    }

    @Test
    fun emptyStatesDifferByCause() {
        val empty = DaftarProdukUiState(isLoading = false)
        setScreen(empty)
        composeRule.onNodeWithText("Belum ada produk").assertIsDisplayed()
        composeRule.onNodeWithTag("daftar-produk-impor").performClick()
        composeRule.onNodeWithTag("daftar-produk-tambah-pertama").performClick()

        state = empty.copy(filter = ProdukFilter.RESTOCK)
        composeRule.onNodeWithText("Tidak ada produk yang cocok").assertIsDisplayed()
        composeRule.onNodeWithTag("daftar-produk-hapus-filter").performClick()

        state = empty.copy(appliedSearch = "semen")
        composeRule.onNodeWithText("Tidak ada hasil untuk \"semen\"").assertIsDisplayed()

        state = empty.copy(error = "Tidak tersambung", isOffline = true)
        composeRule.onNodeWithText("Belum ada produk").assertDoesNotExist()
        composeRule.onNodeWithTag("daftar-produk-coba-lagi").performClick()
        assertEquals(listOf("impor", "tambah", "hapus-filter", "coba-lagi"), events)
    }

    @Test
    fun labelFailureIsShownInsteadOfOpeningThePrinter() {
        setScreen(sampleDaftarProdukState().copy(labelMassal = LabelMassalState.Failed("Koneksi terputus.")))
        composeRule.onNodeWithText("Label belum bisa disiapkan").assertIsDisplayed()
        composeRule.onNodeWithText("Koneksi terputus.").assertIsDisplayed()
        composeRule.onNodeWithTag("daftar-produk-label-coba-lagi").performClick()
        assertEquals(listOf("label"), events.filter { it != "lanjut" })
    }

    @Test
    fun refreshedRowsKeepScrollAndNewFilterGoesToTop() {
        val listState = LazyListState()
        val many = sampleDaftarProdukState().copy(items = (1..60).map { testItem("p$it") }, hasMore = false)
        setScreen(many, listState)
        composeRule.runOnIdle { runBlocking { listState.scrollToItem(30, 12) } }

        state = many.copy(items = many.items.map { it.copy(product = it.product.copy(productName = "Baru ${it.id}")) })
        composeRule.waitForIdle()
        assertEquals(30, listState.firstVisibleItemIndex)

        state = state.copy(contentToken = state.contentToken + 1)
        composeRule.waitForIdle()
        assertEquals(0, listState.firstVisibleItemIndex)
    }

    @Test
    fun priceTabShowsCostPromoAndMargin() {
        setScreen(sampleHargaMarginState())
        composeRule.onNodeWithTag("produk-tab-harga").assertIsSelected().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("daftar-produk-ringkasan").assertTextContains("+18%")
        composeRule.onNodeWithTag("daftar-produk-ringkasan").assertTextContains("Dari 58 produk dengan harga beli")
        composeRule.onNodeWithTag("daftar-produk-baris-SMN-005").assertTextContains("Harga beli Rp 88.000")
        composeRule.onNodeWithTag("daftar-produk-baris-SMN-005").assertTextContains("Margin +19%")
        composeRule.onNodeWithTag("daftar-produk-baris-ATP-005").assertTextContains("Harga beli belum diisi")
        composeRule.onNodeWithTag("daftar-produk-baris-ATP-005").assertTextContains("Tanpa HPP")
        composeRule.onNodeWithTag("daftar-produk-baris-BSI-004").assertTextContains("Harga beli Rp 85.000 · diskon 5%")
        composeRule.onNodeWithTag("daftar-produk-baris-PSR-005").assertTextContains("Harga beli Rp 7.400 · grosir 2 tingkat")
        composeRule.onNodeWithTag("daftar-produk-baris-PKU-003").assertTextContains("Rugi 4%")

        composeRule.onNodeWithTag("daftar-produk-pintasan-harga").performClick()
        composeRule.onNodeWithTag("produk-tab-semua").performClick()
        assertEquals(listOf("harga:NO_COST", "tab:semua"), events.filter { it != "lanjut" })
    }

    @Test
    fun priceShortcutFallsBackToLowMarginAndHidesWhenFiltered() {
        val state = sampleHargaMarginState()
        val summary = state.summary!!
        val costed = state.copy(summary = summary.copy(pricing = summary.pricing!!.copy(noCostCount = 0)))
        assertEquals(PriceShortcut(CatalogPriceCondition.LOW_MARGIN, 4), costed.priceShortcut)
        assertEquals(null, costed.copy(filter = ProdukFilter(priceCondition = CatalogPriceCondition.LOW_MARGIN)).priceShortcut)
        assertEquals(null, costed.restockShortcutCount)
    }

    @Test
    fun offlinePriceRowsDoNotClaimMissingCost() {
        setScreen(
            sampleHargaMarginState().copy(
                items = listOf(testItem("a").copy(effectiveRetail = null)), summary = null, hasMore = false, isOffline = true,
            ),
        )
        composeRule.onNodeWithTag("daftar-produk-baris-a").assertTextContains("SKU-a · Semen & Perekat")
        composeRule.onNodeWithText("Tanpa HPP").assertDoesNotExist()
    }

    @Test
    fun priceFilterHasItsOwnOptions() {
        setScreen(sampleHargaMarginState().copy(facets = sampleProductFacets(), preview = FilterPreviewState.Count(3)))
        composeRule.onNodeWithTag("daftar-produk-filter").performClick()
        composeRule.onNodeWithText("Filter harga").assertIsDisplayed()
        composeRule.onNodeWithText("Status produk").assertDoesNotExist()
        composeRule.onNodeWithTag("daftar-produk-filter-harga-low_margin").performClick()
        composeRule.onNodeWithTag("daftar-produk-filter-promo-tier").performClick()
        // Chip ini belum terlihat sebelum digulir; ketukan biasa di test akan jatuh di luar lembar.
        composeRule.onNodeWithTag("daftar-produk-filter-urut-margin_asc").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("Tampilkan 3 produk").performClick()
        assertEquals(listOf("filter:LOW_MARGIN/TIER/MARGIN_ASC"), events.filter { it != "lanjut" })
    }

    @Test
    fun tabsAreHiddenWithoutPriceAccess() {
        tabs = listOf(DaftarProdukTab.SEMUA)
        setScreen()
        composeRule.onNodeWithTag("produk-tab-harga").assertDoesNotExist()
        composeRule.onNodeWithTag("produk-tab-semua").assertDoesNotExist()
    }

    @Test
    fun savedMessageIsShownThenDisappears() {
        setScreen(sampleHargaMarginState())
        toast = ProfileToastState(1L, "Harga disimpan", ProfileToastTone.SUCCESS)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("daftar-produk-pesan").assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(3_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("daftar-produk-pesan").assertDoesNotExist()
        assertEquals(null, toast)
    }
}
