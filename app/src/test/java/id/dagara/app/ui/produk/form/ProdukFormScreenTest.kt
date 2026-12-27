package id.dagara.app.ui.produk.form

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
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
class ProdukFormScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val events = mutableListOf<String>()
    private var state by mutableStateOf(ProdukFormUiState(isNew = true, form = ProdukForm()))
    private var options by mutableStateOf(ProdukFormOptionsState())

    private fun setScreen(initial: ProdukFormUiState) {
        state = initial
        composeRule.setContent {
            ProdukFormScreen(
                state = state,
                options = options,
                actions = ProdukFormActions(
                    onBack = { events += "kembali" },
                    onEdit = { change -> state = state.copy(form = change(state.form!!)) },
                    onSave = { events += "simpan" },
                    onAnswerCostQuestion = { events += "tanpa-hpp:$it" },
                    onCheckAgain = { events += "periksa" },
                    onContinueRemaining = { events += "lanjut" },
                    onSkipRemaining = { events += "lewati" },
                    onEditPrice = { events += "edit-harga" },
                    onAdjustStock = { events += "stok:$it" },
                    onOpenProduct = { events += "buka:$it" },
                    onGallery = { events += "galeri" },
                    onRemovePhoto = { events += "hapus-foto" },
                    onPick = { options = options.copy(picker = it) },
                    onClosePicker = { options = options.copy(picker = null) },
                    onAddOption = { events += "tambah:$it" },
                    onReloadOptions = { events += "muat:$it" },
                ),
                tax = PricingSettings(),
                sidebar = ProdukSidebarModel(
                    userName = "Budi", role = "OWNER", storeName = "Toko", onSettingsClick = { events += "pengaturan" },
                ),
                colors = LightDagaraColors,
            )
        }
    }

    /** Dari Barang masuk stoknya datang dari nota, tetapi isian lama yang dipulihkan tidak disembunyikan. */
    @Test
    fun openingStockIsHiddenWhenOpenedFromPurchase() {
        state = ProdukFormUiState(isNew = true, form = ProdukForm())
        composeRule.setContent {
            ProdukFormScreen(state, options, ProdukFormActions(), PricingSettings(), asksOpeningStock = false, colors = LightDagaraColors)
        }
        node("stok-awal").assertDoesNotExist()
        node("stok-minimum").assertExists()
        composeRule.runOnIdle { state = ProdukFormUiState(isNew = true, form = ProdukForm(openingStock = "5")) }
        node("stok-awal").assertExists()
    }

    private fun new(form: ProdukForm = ProdukForm()) = ProdukFormUiState(isNew = true, form = form)
    private fun node(tag: String) = composeRule.onNodeWithTag("produk-form-$tag")

    @Test
    fun missingInputIsNamedAndSavingOpensWhenComplete() {
        setScreen(new())
        node("petunjuk").assertTextEquals("Belum diisi: nama, kategori, satuan, harga retail")
        node("simpan").assertIsNotEnabled().assertHeightIsAtLeast(48.dp)
        composeRule.runOnIdle { state = new(sampleNewProdukForm().copy(name = "")) }
        node("petunjuk").assertTextEquals("Belum diisi: nama")
        node("nama").performScrollTo().performTextInput("Semen")
        node("harga-kasir").assertTextEquals("Rp 60.000")
        node("simpan").assertIsEnabled().performClick()
        assertEquals(listOf("simpan"), events)
    }

    /** Alat pemindai mengetik kode lalu Enter; Enter tidak boleh menyimpan atau pindah kolom. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun scannerEnterStaysInSkuAndNeverSaves() {
        setScreen(new(sampleNewProdukForm()))
        node("sku").performScrollTo().performClick()
        node("sku").performTextInput("8991234567890")
        node("sku").performKeyInput {
            pressKey(Key.Enter)
            pressKey(Key.NumPadEnter)
        }
        node("sku").assertIsFocused()
        assertEquals("8991234567890", state.form!!.sku)
        assertTrue(events.isEmpty())
    }

    @Test
    fun changingSkuWarnsThatOldLabelsStopWorking() {
        setScreen(sampleEditProdukState())
        val oldSku = state.form!!.sku
        node("sku-label-lama").assertDoesNotExist()
        node("sku").performScrollTo().performTextReplacement("BARU-01")
        node("sku-label-lama").performScrollTo().assertIsDisplayed().assertTextContains(oldSku, substring = true)
        node("sku").performTextReplacement(oldSku)
        node("sku-label-lama").assertDoesNotExist()
        composeRule.runOnIdle { state = new(ProdukForm(sku = "BARU-01")) }
        node("sku-label-lama").assertDoesNotExist()
    }

    @Test
    fun pickingCategoryAndAddingAnotherOne() {
        options = ProdukFormOptionsState(categories = OptionList(listOf(FormOption("c1", "Semen"), FormOption("c2", "Cat"))))
        setScreen(new())
        node("kategori").performScrollTo().performClick()
        node("pilihan-c2").performClick()
        assertEquals("Cat", state.form!!.category!!.name)
        node("kategori-tautan").performScrollTo().performClick()
        assertEquals(listOf("tambah:CATEGORY"), events)
    }

    @Test
    fun emptyOrFailedUnitListOffersTheNextStep() {
        options = ProdukFormOptionsState(units = OptionList())
        setScreen(new())
        node("satuan").performScrollTo().performClick()
        node("pilihan-tambah").performClick()
        composeRule.runOnIdle { options = options.copy(units = OptionList(error = "Koneksi terputus.")) }
        node("pilihan-coba-lagi").performClick()
        assertEquals(listOf("tambah:UNIT", "muat:SATUAN"), events)
    }

    @Test
    fun missingCostIsRemindedAndConfirmed() {
        val form = sampleNewProdukForm().let { it.copy(price = it.price.copy(cost = "")) }
        setScreen(new(form))
        node("tanpa-hpp").performScrollTo().assertIsDisplayed()
        node("simpan").assertIsEnabled()
        composeRule.runOnIdle { state = state.copy(asksAboutCost = true) }
        composeRule.onNodeWithText("Tetap simpan").performClick()
        assertEquals(listOf("tanpa-hpp:true"), events)
    }

    /** Harga beli biasanya diisi lebih dulu; tanpa harga jual belum bisa disebut rugi. */
    @Test
    fun costWithoutSellingPriceIsNotALoss() {
        setScreen(new())
        node("hpp").performScrollTo().performTextReplacement("52000")
        node("rugi").assertDoesNotExist()
        composeRule.onNodeWithText("Rugi", substring = true).assertDoesNotExist()
        node("retail").performScrollTo().performTextReplacement("50000")
        node("rugi").assertExists()
    }

    @Test
    fun wholesaleTiersCanBeAddedToANewProduct() {
        setScreen(new(sampleNewProdukForm()))
        node("tambah-tingkat").performScrollTo().performClick()
        node("jumlah-1").performScrollTo().performTextReplacement("10")
        node("grosir-1").performScrollTo().performTextReplacement("57000")
        assertEquals("57000", state.form!!.price.tiers.single().price)
        node("simpan").assertIsEnabled()
    }

    @Test
    fun oldSecondUnitContentExplainsHowToFixIt() {
        val base = sampleProdukBase().let {
            it.copy(form = it.form.copy(hasSecondUnit = true, secondUnit = FormOption("u-rol", "rol"), secondFactor = "5,8555"))
        }
        setScreen(ProdukFormUiState(isNew = false, base = base, form = base.form))
        composeRule.onNodeWithTag("produk-form-isi-lama").performScrollTo().assertTextContains("misalnya 5,86", substring = true)
        composeRule.onNode(hasTestTag("produk-form-isi") and hasSetTextAction()).performTextReplacement("5,86")
        composeRule.onNodeWithTag("produk-form-isi-lama").assertDoesNotExist()
    }

    @Test
    fun editLocksTheUnitAndSendsWholesaleToEditPrice() {
        setScreen(sampleEditProdukState())
        node("simpan").assertIsNotEnabled()
        composeRule.onNodeWithText("Belum ada perubahan").assertExists()
        node("satuan").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText(UNIT_LOCKED_MESSAGE).assertExists()
        node("stok-awal").assertDoesNotExist()
        node("tambah-tingkat").assertDoesNotExist()
        node("grosir").performScrollTo().assertTextEquals("Harga grosir: 2 tingkat")
        node("retail").performScrollTo().performTextReplacement("9000")
        node("bentrok-grosir").assertExists()
        node("simpan").assertIsNotEnabled()
        node("edit-harga").performScrollTo().performClick()
        assertEquals(listOf("edit-harga"), events)
        assertEquals("9000", state.form!!.price.retail)
    }

    @Test
    fun visibilitySwitchIsSavedWithTheButton() {
        setScreen(sampleEditProdukState())
        node("aktif").performScrollTo().performClick()
        composeRule.onNodeWithText("Produk nonaktif. Nyalakan supaya bisa dijual lagi.").assertExists()
        node("simpan").assertIsEnabled()
        assertTrue(events.isEmpty())
    }

    @Test
    fun unconfirmedAndPartialStatesOfferTheRightButton() {
        setScreen(new(sampleNewProdukForm()).copy(phase = FormPhase.UNCONFIRMED, remaining = SaveStep.entries))
        node("nama").assertIsNotEnabled()
        node("lewati").assertDoesNotExist()
        node("simpan").assertTextEquals("Periksa lagi").performClick()
        composeRule.runOnIdle {
            state = state.copy(phase = FormPhase.PARTIAL, savedProductId = "p-1", remaining = listOf(SaveStep.STOCK))
        }
        node("simpan").assertTextEquals("Lanjutkan").performClick()
        node("lewati").performClick()
        composeRule.runOnIdle {
            state = state.copy(remaining = emptyList(), notice = FormNotice("Produk sudah tersimpan", "Stok awal tidak disimpan.", true, NoticeAction.ADJUST_STOCK))
        }
        node("pemberitahuan-aksi").performScrollTo().performClick()
        node("simpan").assertTextEquals("Selesai")
        assertEquals(listOf("periksa", "lanjut", "lewati", "stok:p-1"), events)
    }

    @Test
    fun inactiveSkuCanBeOpened() {
        val issues = ServerIssues(mapOf(FormField.SKU to "SKU ini milik produk nonaktif."), inactiveProduct = InactiveProduct("p-9", "Lama"))
        setScreen(new(sampleNewProdukForm()).copy(issues = issues))
        node("petunjuk").assertTextEquals("Betulkan kolom yang ditandai merah.")
        node("buka-nonaktif").performScrollTo().performClick()
        assertEquals(listOf("buka:p-9"), events)
    }

    @Test
    fun photoSheetDependsOnTheCurrentPhoto() {
        setScreen(new())
        node("foto").performClick()
        node("foto-hapus").assertDoesNotExist()
        node("foto-galeri").performClick()
        val base = sampleProdukBase().let { it.copy(price = it.price.copy(photoUrl = "https://contoh.test/a.jpg")) }
        composeRule.runOnIdle { state = ProdukFormUiState(isNew = false, base = base, form = base.form) }
        node("foto").performClick()
        node("foto-hapus").performClick()
        assertEquals(listOf("galeri", "hapus-foto"), events)
    }

    @Test
    fun leavingAsksOnlyWhenInputWouldBeLost() {
        setScreen(new())
        composeRule.onNodeWithTag("produk-kembali").performClick()
        assertEquals(listOf("kembali"), events)
        composeRule.runOnIdle { state = new(sampleNewProdukForm()) }
        composeRule.onNodeWithTag("produk-kembali").performClick()
        assertEquals(1, events.size)
        composeRule.onNodeWithText("Buang isian produk?").assertIsDisplayed()
        composeRule.onNodeWithText("Buang").performClick()
        assertEquals(2, events.size)
    }

    @Test
    fun offlineAndLoadFailureAreExplained() {
        setScreen(new(sampleNewProdukForm()).copy(isOnline = false))
        node("petunjuk").assertTextEquals("Menyimpan butuh internet. Isian tetap ada.")
        composeRule.runOnIdle { state = ProdukFormUiState(isNew = false, isLoading = true) }
        node("kerangka").assertExists()
        composeRule.runOnIdle { state = ProdukFormUiState(isNew = false, loadError = "Periksa koneksi.") }
        node("coba-lagi").assertExists()
        node("simpan").assertDoesNotExist()
    }
}
