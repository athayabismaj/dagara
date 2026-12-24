package id.dagara.app.ui.produk.stok

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.ui.produk.sesuaikan.AdjustTarget
import id.dagara.app.ui.produk.sesuaikan.OtherAdjustment
import id.dagara.app.ui.produk.sesuaikan.OtherStatus
import id.dagara.app.ui.produk.shared.ProdukSearchState
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import org.junit.Assert.assertEquals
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
class StokScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val events = mutableListOf<String>()
    private var state by mutableStateOf(sampleKartuStokState())
    private val searchState = ProdukSearchState().apply { onSubmit = { events += "cari:$it" } }

    private fun setScreen(initial: StokUiState = sampleKartuStokState(), outlets: List<OutletSummary> = emptyList(), pending: List<OtherAdjustment> = emptyList()) {
        state = initial
        composeRule.setContent {
            StokScreen(
                state = state,
                actions = StokActions(
                    onBack = { events += "kembali" },
                    onSelectTab = { events += "tab:${it.key}" },
                    onItemClick = { events += "produk:${it.productId}@${it.outletId}" },
                    onAdjust = { events += "sesuaikan" },
                    onSelectOutlet = { events += "outlet:$it" },
                    onApplyFilter = { events += "filter:${it.condition}/${it.opname}/${it.status}/${it.sort}" },
                    onShortcut = { events += "pintasan" },
                    onClearFilter = { events += "hapus-filter" },
                    onRetry = { events += "coba-lagi" },
                    onLoadNextPage = { events += "lanjut" },
                    onOpenPending = { events += "belum-pasti:${it.productId}@${it.outletId}" },
                ),
                searchState = searchState,
                today = sampleStokToday,
                outlets = outlets,
                pending = pending,
                colors = LightDagaraColors,
            )
        }
        composeRule.waitForIdle()
        events.clear()
    }

    private fun tap(tag: String) = composeRule.onNodeWithTag(tag).performClick()

    @Test
    fun rowsAndButtonsReportTheRightProductAndOutlet() {
        setScreen()
        composeRule.onNodeWithTag("stok-baris-ATP-005").assertTextContains("9 lembar").assertTextContains("Menipis")
        tap("stok-baris-ATP-005")
        tap("stok-pintasan")
        composeRule.onNodeWithContentDescription("Sesuaikan stok").assertHeightIsAtLeast(48.dp).performClick()
        tap("produk-tab-opname")
        tap("stok-kembali")
        assertEquals(listOf("produk:ATP-005@outlet-1", "pintasan", "sesuaikan", "tab:opname", "kembali"), events)
    }

    @Test
    fun outletButtonOnlyAppearsWithSeveralOutlets() {
        setScreen(outlets = sampleStokOutlets.take(1))
        composeRule.onNodeWithTag("stok-outlet").assertDoesNotExist()
    }

    @Test
    fun outletCanBeChanged() {
        setScreen(outlets = sampleStokOutlets)
        composeRule.onNodeWithText("Outlet Pusat", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("stok-outlet").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithText("Cabang Timur").performClick()
        assertEquals(listOf("outlet:outlet-2"), events)
        composeRule.onNodeWithText("Pilih outlet").assertDoesNotExist()
    }

    @Test
    fun opnameTabShowsCountAndDifference() {
        setScreen(sampleOpnameState())
        composeRule.onNodeWithTag("produk-tab-opname").assertIsSelected()
        composeRule.onNodeWithTag("stok-ringkasan").assertTextContains("45").assertTextContains("dari 57")
        composeRule.onNodeWithTag("stok-baris-PSR-003")
            .assertTextContains("Kurang 1 m³")
            .assertTextContains("Fisik 7 m³ · dihitung 12 Des")
    }

    @Test
    fun filterSectionsFollowTheTab() {
        setScreen(sampleKartuStokState().copy(facets = sampleStokFacets(), preview = FilterPreviewState.Count(6)))
        tap("stok-filter")
        composeRule.onNodeWithText("Filter kartu stok").assertIsDisplayed()
        composeRule.onNodeWithTag("stok-filter-kondisi-low").performClick()
        // Chip di luar layar: diketuk lewat aksi aksesibilitas.
        composeRule.onNodeWithTag("stok-filter-urut-value_desc").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("Tampilkan 6 produk").performClick()
        assertEquals(listOf("filter:LOW/ALL/ACTIVE/VALUE_DESC"), events)
    }

    @Test
    fun ownerOnlySortsAreHiddenWithoutPermission() {
        setScreen(sampleOpnameState().copy(canSeeValue = false, facets = sampleStokFacets()))
        tap("stok-filter")
        composeRule.onNodeWithTag("stok-filter-opname-difference").assertExists()
        composeRule.onNodeWithTag("stok-filter-kondisi-low").assertDoesNotExist()
        composeRule.onNodeWithTag("stok-filter-urut-difference_desc").assertExists()
        composeRule.onNodeWithTag("stok-filter-urut-count_priority").assertDoesNotExist()
    }

    @Test
    fun scannerSearchesWithoutOpeningAnything() {
        setScreen()
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("stok-screen").performKeyInput {
            listOf(Key.Eight, Key.Nine, Key.Nine, Key.Enter).forEach { pressKey(it, pressDurationMillis = 1) }
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertEquals(listOf("cari:899"), events)
        assertEquals("899", searchState.value.text)
    }

    @Test
    fun emptyAndErrorStatesOfferAWayOut() {
        setScreen(StokUiState(isLoading = false, filter = StokFilter().toRestock()))
        composeRule.onNodeWithText("Tidak ada produk yang cocok").assertIsDisplayed()
        tap("stok-hapus-filter")
        state = StokUiState(isLoading = false)
        composeRule.onNodeWithText("Belum ada produk").assertIsDisplayed()
        composeRule.onNodeWithTag("stok-hapus-filter").assertDoesNotExist()
        state = StokUiState(isLoading = false, error = "Stok butuh internet.")
        composeRule.onNodeWithText("Stok butuh internet.").assertIsDisplayed()
        tap("stok-coba-lagi")
        assertEquals(listOf("hapus-filter", "coba-lagi"), events)
    }

    @Test
    fun unconfirmedAdjustmentStaysVisibleAndOpensItsForm() {
        val other = OtherAdjustment("kirim-1", AdjustTarget("p-9", "outlet-2"), "Semen Tiga Roda 40 kg", OtherStatus.UNCONFIRMED)
        setScreen(sampleOpnameState(), pending = listOf(other))
        composeRule.onNodeWithText("Semen Tiga Roda 40 kg").assertIsDisplayed()
        composeRule.onNodeWithText("Belum pasti tersimpan").assertIsDisplayed()
        tap("stok-belum-pasti-kirim-1-aksi")
        assertEquals(listOf("belum-pasti:p-9@outlet-2"), events)
    }
}
