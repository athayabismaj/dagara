package id.dagara.app.ui.produk.harga

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import id.dagara.app.domain.pricing.PricingSettings
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.theme.LightDagaraColors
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
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class EditHargaScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val events = mutableListOf<String>()
    private var state by mutableStateOf(sampleEditHargaState())

    private fun setScreen(initial: EditHargaUiState = sampleEditHargaState()) {
        state = initial
        composeRule.setContent {
            EditHargaScreen(
                state = state,
                actions = EditHargaActions(
                    onBack = { events += "kembali" },
                    onEdit = { change -> state = state.copy(form = change(state.form!!)) },
                    onSave = { events += "simpan" },
                    onCheckAgain = { events += "periksa" },
                    onReloadLatest = { events += "muat" },
                    onPriceHistory = { events += "riwayat" },
                ),
                tax = PricingSettings(),
                sidebar = ProdukSidebarModel(
                    userName = "Budi", role = "OWNER", storeName = "Toko", onSettingsClick = { events += "pengaturan" },
                ),
                colors = LightDagaraColors,
            )
        }
    }

    private fun node(tag: String) = composeRule.onNodeWithTag("edit-harga-$tag")

    @Test
    fun typingShowsMarginAndEnablesSaving() {
        setScreen()
        node("simpan").assertIsNotEnabled().assertHeightIsAtLeast(48.dp)
        node("sekarang").assertTextEquals("Harga sekarang Rp 9.500 per pcs")
        node("retail").performScrollTo().performTextReplacement("10000")
        node("jumlah-perubahan").assertTextEquals("Harga di kasir · 1 perubahan")
        node("harga-kasir").assertTextEquals("Rp 10.000")
        composeRule.onNodeWithText("Margin 26%").assertExists()
        node("simpan").assertIsEnabled().performClick()
        assertEquals(listOf("simpan"), events)
    }

    @Test
    fun costChangeAsksForReasonAndExplainsOldReceipts() {
        setScreen()
        node("alasan").assertDoesNotExist()
        node("hpp").performTextReplacement("7600")
        composeRule.onNodeWithText("Laba pada nota lama tidak berubah.", substring = true).assertExists()
        node("petunjuk").assertTextEquals("Tulis alasan mengubah harga beli.")
        node("simpan").assertIsNotEnabled()
        node("alasan").performScrollTo().performTextReplacement("Nota salah")
        node("simpan").assertIsEnabled()
    }

    @Test
    fun lossIsWarnedButCanBeSaved() {
        setScreen()
        node("hpp").performTextReplacement("9900")
        node("alasan").performScrollTo().performTextReplacement("Harga naik")
        node("rugi").performScrollTo().assertIsDisplayed()
        node("simpan").assertIsEnabled()
    }

    @Test
    fun discountAndTiersCanBeRemoved() {
        val base = sampleEditHargaState().base!!
        val form = base.form.copy(discountKind = DiscountKind.PERCENT, discountValue = "5")
        setScreen(EditHargaUiState(base = base.copy(form = form), form = form, isLoading = false))
        node("jenis-diskon-0").performScrollTo().performClick()
        node("diskon").assertDoesNotExist()
        node("hapus-tingkat-1").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        node("tingkat-2").assertDoesNotExist()
        assertEquals(listOf("8600"), state.form!!.tiers.map { it.price })
        assertEquals(2, state.changeCount)
        node("simpan").assertIsEnabled()
    }

    @Test
    fun oldDataBreakingTheRulesIsMarkedOnOpen() {
        val base = sampleEditHargaState().base!!
        val form = base.form.copy(tiers = listOf(TierInput(1, "100", "9000"), TierInput(2, "500", "9200")))
        setScreen(EditHargaUiState(base = base.copy(form = form), form = form, isLoading = false))
        node("data-lama").assertIsDisplayed()
        node("petunjuk").assertTextEquals("Betulkan Tingkat 2.")
        node("grosir-2-salah").performScrollTo().assertTextEquals("Harus lebih murah dari Tingkat 1 (Rp 9.000).")
        node("grosir-2").performTextReplacement("8600")
        node("data-lama").assertDoesNotExist()
        node("simpan").assertIsEnabled()
    }

    @Test
    fun unconfirmedSaveLocksEveryFieldAndOnlyOffersChecking() {
        val sample = sampleEditHargaState()
        setScreen(
            sample.copy(
                form = sample.form!!.copy(retail = "9800"),
                phase = SavePhase.UNCONFIRMED,
                notice = PriceNotice("Belum dipastikan tersimpan", "Ketuk Periksa lagi."),
            ),
        )
        node("pemberitahuan").assertIsDisplayed()
        listOf("hpp", "retail", "kontraktor", "jumlah-1", "grosir-1", "tambah-tingkat").forEach { node(it).assertIsNotEnabled() }
        node("simpan").assertTextContains("Periksa lagi").performClick()
        // Status tersimpan di perangkat, jadi boleh keluar tanpa pertanyaan.
        composeRule.onNodeWithTag("produk-kembali").performClick()
        assertEquals(listOf("periksa", "kembali"), events)
    }

    @Test
    fun leavingWithUnsavedPricesAsksFirst() {
        setScreen()
        composeRule.onNodeWithTag("produk-kembali").performClick()
        node("retail").performScrollTo().performTextReplacement("9800")
        composeRule.onNodeWithTag("produk-kembali").performClick()
        composeRule.onNodeWithText("Buang perubahan harga?").assertIsDisplayed()
        composeRule.onNodeWithText("Batal").performClick()
        assertEquals("9800", state.form!!.retail)
        composeRule.onNodeWithTag("produk-kembali").performClick()
        composeRule.onNodeWithText("Buang").performClick()
        assertEquals(listOf("kembali", "kembali"), events)
    }

    @Test
    @Config(qualifiers = "w1180dp-h820dp-mdpi")
    fun tabletMenuAlsoAsksBeforeDiscarding() {
        setScreen()
        node("retail").performTextReplacement("9800")
        composeRule.onNodeWithText("Pengaturan").performClick()
        assertTrue(events.isEmpty())
        composeRule.onNodeWithText("Buang").performClick()
        assertEquals(listOf("pengaturan"), events)
    }

    @Test
    fun offlineKeepsInputAndExplains() {
        val sample = sampleEditHargaState()
        setScreen(sample.copy(form = sample.form!!.copy(retail = "9800"), isOnline = false))
        node("petunjuk").assertTextEquals("Menyimpan butuh internet. Isian tetap ada.")
        node("simpan").assertIsNotEnabled()
        node("retail").performScrollTo().performTextReplacement("9900")
        assertEquals("9900", state.form!!.retail)
    }

    @Test
    fun serverIssueIsShownOnItsRowAndConflictOffersReload() {
        val sample = sampleEditHargaState()
        setScreen(
            sample.copy(
                form = sample.form!!.copy(retail = "9800"),
                serverIssue = ServerIssue(ServerIssueField.TIER_MIN_QTY, "Jumlah harus naik.", 1),
                notice = PriceNotice("Data produk sudah berubah", "Muat dulu.", offersReload = true),
                needsReload = true,
            ),
        )
        node("jumlah-2-salah").performScrollTo().assertTextEquals("Jumlah harus naik.")
        node("simpan").assertIsNotEnabled()
        node("pemberitahuan-aksi").performScrollTo().performClick()
        assertEquals(listOf("muat"), events)
    }
}
