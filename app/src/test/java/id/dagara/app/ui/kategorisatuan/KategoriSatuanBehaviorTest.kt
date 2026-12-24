package id.dagara.app.ui.kategorisatuan

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.theme.LightDagaraColors
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Perilaku halaman "Kategori & satuan" lewat ViewModel asli + repo palsu. Default tablet tegak 820x1180
 * (formulir tampil sebagai dialog 440 yang langsung bisa disentuh); HP diuji terpisah untuk FAB + lembar.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w820dp-h1180dp-mdpi")
class KategoriSatuanBehaviorTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var backCount = 0

    private fun setScreen(
        repo: FakeKategoriSatuanRepository = FakeKategoriSatuanRepository(),
        preference: MemoryTabPreference = MemoryTabPreference(),
        initialTab: KategoriSatuanTab? = null,
    ): KategoriSatuanViewModel {
        val viewModel = KategoriSatuanViewModel(repo, preference, initialTab)
        val actions = viewModel.toActions(onBack = { backCount++ })
        composeRule.setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            KategoriSatuanScreen(state = state, actions = actions, colors = LightDagaraColors)
        }
        composeRule.waitForIdle()
        return viewModel
    }

    private fun tab(tab: KategoriSatuanTab) = composeRule.onNodeWithTag("kategori-satuan-tab-${tab.key}")

    private fun row(id: String) = composeRule.onNodeWithTag("kategori-satuan-row-$id")

    private fun assertText(tag: String, text: String) {
        composeRule.onNode(
            hasTestTag(tag) and (hasText(text, substring = true) or hasAnyDescendant(hasText(text, substring = true))),
            useUnmergedTree = true,
        ).assertExists()
    }

    private fun openAdd() {
        composeRule.onNodeWithTag("kategori-satuan-add-header").performClick()
        composeRule.waitForIdle()
    }

    private fun openSearchAndType(query: String) {
        composeRule.onNodeWithTag("kategori-satuan-search-open").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kategori-satuan-search-input").performTextInput(query)
        composeRule.waitForIdle()
    }

    // ---- Tab ----

    @Test
    fun firstVisitOpensKategoriWithCountAboveList() {
        setScreen()
        tab(KategoriSatuanTab.KATEGORI).assertIsSelected()
        tab(KategoriSatuanTab.SATUAN).assertIsNotSelected()
        assertText("kategori-satuan-list-label", "6 kategori")
        assertText("kategori-satuan-list-label", "Urut nama")
        row("c-2").assertExists()
        tab(KategoriSatuanTab.SATUAN).performClick()
        composeRule.waitForIdle()
        assertText("kategori-satuan-list-label", "5 satuan")
    }

    @Test
    fun switchingTabShowsUnitsAndIsRemembered() {
        val preference = MemoryTabPreference()
        setScreen(preference = preference)
        tab(KategoriSatuanTab.SATUAN).performClick()
        composeRule.waitForIdle()
        tab(KategoriSatuanTab.SATUAN).assertIsSelected()
        row("u-1").assertExists()
        row("c-2").assertDoesNotExist()
        assertEquals("satuan", preference.value)
    }

    @Test
    fun rememberedTabOpensSatuan() {
        setScreen(preference = MemoryTabPreference("satuan"))
        tab(KategoriSatuanTab.SATUAN).assertIsSelected()
        row("u-0").assertExists()
    }

    @Test
    fun linkWithTabArgumentWinsOverRememberedTab() {
        val preference = MemoryTabPreference("satuan")
        setScreen(preference = preference, initialTab = KategoriSatuanTab.KATEGORI)
        tab(KategoriSatuanTab.KATEGORI).assertIsSelected()
        assertEquals("kategori", preference.value)
    }

    @Test
    fun backButtonLeavesPage() {
        setScreen()
        composeRule.onNodeWithTag("kategori-satuan-back").performClick()
        assertEquals(1, backCount)
    }

    // ---- Cari ----

    @Test
    fun oneQueryFiltersBothTabsAndUnitsMatchBySymbol() {
        setScreen()
        openSearchAndType("ba")
        row("c-2").assertExists() // Besi & Baja
        row("c-0").assertDoesNotExist()
        assertText("kategori-satuan-list-label", "1 dari 6 kategori")

        tab(KategoriSatuanTab.SATUAN).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kategori-satuan-search-input").assertTextContains("ba")
        row("u-2").assertExists() // Batang
        row("u-0").assertDoesNotExist()

        composeRule.onNodeWithTag("kategori-satuan-search-input").performTextReplacement("kg")
        composeRule.waitForIdle()
        row("u-1").assertExists() // Kilogram lewat singkatan kg
        row("u-2").assertDoesNotExist()
    }

    @Test
    fun closingSearchRestoresFullList() {
        setScreen()
        openSearchAndType("ba")
        composeRule.onNodeWithTag("kategori-satuan-search-close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kategori-satuan-search-field").assertDoesNotExist()
        composeRule.onNodeWithTag("kategori-satuan-title").assertIsDisplayed()
        row("c-0").assertExists()
    }

    /** HP: tombol Tambah mengambang tetap tampil saat mencari. */
    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun notFoundStateAndAddPrefillsQuery() {
        setScreen()
        openSearchAndType("Keramik")
        composeRule.onNodeWithTag("kategori-satuan-not-found").assertExists()
        composeRule.onNodeWithText("Tidak ada kategori “Keramik”").assertExists()

        composeRule.onNodeWithTag("kategori-satuan-fab").performClick()
        composeRule.waitForIdle()
        assertText("kategori-satuan-form-title", "Tambah kategori")
        composeRule.onNodeWithTag("kategori-satuan-name-input").assertTextContains("Keramik")
    }

    // ---- Keadaan ----

    @Test
    fun emptyStateOffersAdd() {
        setScreen(repo = FakeKategoriSatuanRepository(categories = emptyList(), units = emptyList()))
        composeRule.onNodeWithTag("kategori-satuan-empty").assertExists()
        composeRule.onNodeWithTag("kategori-satuan-search-open").assertDoesNotExist()
        composeRule.onNodeWithTag("kategori-satuan-empty-add").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kategori-satuan-form").assertExists()
    }

    @Test
    fun loadingShowsSkeletonThenRows() {
        val gate = CompletableDeferred<Unit>()
        val repo = FakeKategoriSatuanRepository().apply { categoryGate = gate }
        setScreen(repo = repo)
        composeRule.onNodeWithTag("kategori-satuan-skeleton-0").assertExists()
        gate.complete(Unit)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kategori-satuan-skeleton-0").assertDoesNotExist()
        row("c-0").assertExists()
    }

    @Test
    fun loadFailureShowsRetryThatReloads() {
        val repo = FakeKategoriSatuanRepository().apply {
            categoryPageFailure = { RepositoryResult.Error("NETWORK_UNAVAILABLE", "x") }
        }
        setScreen(repo = repo)
        composeRule.onNodeWithTag("kategori-satuan-load-failed").assertExists()
        composeRule.onNodeWithText("Kategori belum bisa dimuat").assertExists()
        composeRule.onNodeWithText(KategoriSatuanErrorMapper.LOAD_CONNECTION).assertExists()

        repo.categoryPageFailure = null
        composeRule.onNodeWithTag("kategori-satuan-retry").performClick()
        composeRule.waitForIdle()
        row("c-0").assertExists()
    }

    // ---- Tambah / ubah ----

    @Test
    fun addValidatesThenSavesWithToastAndNewRow() {
        val repo = FakeKategoriSatuanRepository()
        setScreen(repo = repo)
        openAdd()

        composeRule.onNodeWithTag("kategori-satuan-submit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Wajib diisi.").assertExists()

        composeRule.onNodeWithTag("kategori-satuan-name-input").performTextInput("  listrik ")
        composeRule.onNodeWithTag("kategori-satuan-submit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Kategori ini sudah ada.").assertExists()
        assertTrue(repo.created.isEmpty())

        composeRule.onNodeWithTag("kategori-satuan-name-input").performTextReplacement("Keramik & Lantai")
        // Nyala baris baru 2,4 detik; jam dihentikan supaya toast belum hilang saat diperiksa.
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("kategori-satuan-submit").performClick()
        composeRule.mainClock.advanceTimeBy(500)
        assertEquals(listOf("Keramik & Lantai" to null), repo.created)
        composeRule.onNodeWithTag("kategori-satuan-form").assertDoesNotExist()
        composeRule.onNodeWithText("Kategori ditambahkan.").assertExists()
        row("c-new-1").assertExists()
    }

    @Test
    fun unitFormShowsPriceExampleFromSymbol() {
        setScreen(preference = MemoryTabPreference("satuan"))
        openAdd()
        composeRule.onNodeWithTag("kategori-satuan-name-input").performTextInput("Kodi")
        composeRule.onNodeWithTag("kategori-satuan-symbol-input").performTextInput("kodi")
        composeRule.waitForIdle()
        // Penghitung "4/20" sengaja tidak dibacakan pembaca layar; teksnya diuji di KategoriSatuanModelsTest.
        composeRule.onNode(hasText("Rp 62.000/kodi", substring = true), useUnmergedTree = true).assertExists()
    }

    @Test
    fun editUnitShowsServerDuplicateAlert() {
        val repo = FakeKategoriSatuanRepository().apply {
            saveResult = RepositoryResult.Error("DUPLICATE_NAME", "apa pun", httpStatus = 409)
        }
        setScreen(repo = repo, preference = MemoryTabPreference("satuan"))
        row("u-1").performClick()
        composeRule.waitForIdle()
        assertText("kategori-satuan-form-title", "Ubah satuan")
        composeRule.onNodeWithTag("kategori-satuan-name-input").performTextReplacement("Kilo")
        composeRule.onNodeWithTag("kategori-satuan-submit").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(Triple("u-1", "Kilo", "kg")), repo.updated)
        assertText("kategori-satuan-form-alert", KategoriSatuanErrorMapper.UNIT_DUPLICATE_UNKNOWN)
    }

    @Test
    fun saveConnectionFailureKeepsFormOpenWithAlert() {
        val repo = FakeKategoriSatuanRepository().apply {
            saveResult = RepositoryResult.Error("NETWORK_UNAVAILABLE", "x")
        }
        setScreen(repo = repo)
        openAdd()
        composeRule.onNodeWithTag("kategori-satuan-name-input").performTextInput("Keramik")
        composeRule.onNodeWithTag("kategori-satuan-submit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kategori-satuan-form").assertExists()
        assertText("kategori-satuan-form-alert", KategoriSatuanErrorMapper.SAVE_CONNECTION)
    }

    @Test
    fun lostSaveAnswerOffersCheckAgain() {
        val repo = FakeKategoriSatuanRepository().apply { saveResult = RepositoryResult.Error("NETWORK_TIMEOUT", "x") }
        setScreen(repo = repo)
        openAdd()
        composeRule.onNodeWithTag("kategori-satuan-name-input").performTextInput("Keramik")
        repo.categoryPageFailure = { RepositoryResult.Error("NETWORK_UNAVAILABLE", "x") }
        composeRule.onNodeWithTag("kategori-satuan-submit").performClick()
        composeRule.waitForIdle()
        assertText("kategori-satuan-form-alert", KategoriSatuanErrorMapper.SAVE_UNKNOWN)
        assertText("kategori-satuan-submit", "Periksa lagi")
        composeRule.onNodeWithTag("kategori-satuan-name-input").performTextInput("x")
        composeRule.onNodeWithTag("kategori-satuan-name-input").assertTextContains("Keramik")
    }

    // ---- Hapus: tiga kasus dialog ----

    private fun openDeleteDialogFor(rowId: String) {
        row(rowId).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kategori-satuan-delete").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun deleteConfirmRemovesRowWithToast() {
        val repo = FakeKategoriSatuanRepository()
        setScreen(repo = repo)
        openDeleteDialogFor("c-3") // Cat & Pelapis
        composeRule.onNodeWithTag("kategori-satuan-delete-dialog").assertExists()
        composeRule.onNodeWithText("Hapus kategori?").assertExists()
        composeRule.onNode(hasText("Ini tidak bisa dibatalkan.", substring = true)).assertExists()

        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("kategori-satuan-delete-confirm").performClick()
        composeRule.mainClock.advanceTimeBy(500)
        assertEquals(listOf("c-3"), repo.deleted)
        composeRule.onNodeWithTag("kategori-satuan-delete-dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("kategori-satuan-form").assertDoesNotExist()
        composeRule.onNodeWithText("Kategori dihapus.").assertExists()
        row("c-3").assertDoesNotExist()
    }

    @Test
    fun deleteCancelReturnsToForm() {
        val repo = FakeKategoriSatuanRepository()
        setScreen(repo = repo)
        openDeleteDialogFor("c-3")
        composeRule.onNodeWithTag("kategori-satuan-delete-dismiss").performClick()
        composeRule.waitForIdle()
        assertTrue(repo.deleted.isEmpty())
        composeRule.onNodeWithTag("kategori-satuan-delete-dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("kategori-satuan-form").assertExists()
    }

    @Test
    fun deleteCategoryInUseExplainsProducts() {
        val repo = FakeKategoriSatuanRepository().apply {
            deleteResult = RepositoryResult.Error("RESOURCE_IN_USE", "x", httpStatus = 409)
        }
        setScreen(repo = repo)
        openDeleteDialogFor("c-3")
        composeRule.onNodeWithTag("kategori-satuan-delete-confirm").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Kategori masih dipakai").assertExists()
        composeRule.onNode(hasText("Ganti kategori di produk itu dulu", substring = true)).assertExists()
        composeRule.onNode(hasTestTag("kategori-satuan-delete-confirm")).assertDoesNotExist()
        composeRule.onNodeWithText("Mengerti").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kategori-satuan-delete-dialog").assertDoesNotExist()
        row("c-3").assertExists()
    }

    @Test
    fun deleteUnitInUseMentionsHistory() {
        val repo = FakeKategoriSatuanRepository().apply {
            deleteResult = RepositoryResult.Error("RESOURCE_IN_USE", "x", httpStatus = 409)
        }
        setScreen(repo = repo, preference = MemoryTabPreference("satuan"))
        openDeleteDialogFor("u-0") // Sak
        composeRule.onNodeWithTag("kategori-satuan-delete-confirm").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Satuan masih dipakai").assertExists()
        composeRule.onNode(hasText("tercatat di riwayat transaksi", substring = true)).assertExists()
    }

    // ---- HP: tombol Tambah mengambang membuka lembar bawah ----

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneFabOpensBottomSheetForActiveTab() {
        setScreen(preference = MemoryTabPreference("satuan"))
        composeRule.onNodeWithTag("kategori-satuan-add-header").assertDoesNotExist()
        composeRule.onNodeWithTag("kategori-satuan-fab").assertTextEquals("Tambah satuan").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kategori-satuan-form").assertExists()
        assertText("kategori-satuan-form-title", "Tambah satuan")
    }

    // ---- Tablet: tombol Tambah saat mencari ----

    @Test
    fun tabletAddStaysVisibleWhileSearchingAndPrefillsOnlyWhenNotFound() {
        val viewModel = setScreen()
        openSearchAndType("Besi")
        composeRule.onNodeWithTag("kategori-satuan-search-input").assertExists()
        composeRule.onNodeWithTag("kategori-satuan-add-header").assertIsDisplayed()
        openAdd()
        assertEquals("Ada hasil: lembar tambah kosong", "", viewModel.uiState.value.form?.name)
        composeRule.onNodeWithTag("kategori-satuan-form-close").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("kategori-satuan-search-input").performTextReplacement("Keramik")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kategori-satuan-not-found").assertExists()
        openAdd()
        composeRule.onNodeWithTag("kategori-satuan-name-input").assertTextContains("Keramik")
    }

    // ---- Jumlah produk (productCount) ----

    private fun countedRepo() = FakeKategoriSatuanRepository(
        categories = FakeKategoriSatuanRepository.countedCategories(),
        units = FakeKategoriSatuanRepository.countedUnits(),
    )

    @Test
    fun tabletShowsDipakaiDiColumn() {
        setScreen(repo = countedRepo())
        // Judul kolom disembunyikan dari pembaca layar (clearAndSetSemantics); yang diuji sel kolomnya.
        assertText("kategori-satuan-usage-c-2", "24 produk") // Besi & Baja
        assertText("kategori-satuan-usage-c-0", "Belum dipakai") // Semen & Mortar
        row("c-2").assertContentDescriptionEquals("Ubah Besi & Baja, 24 produk")
    }

    @Test
    fun tabletWithoutCountFromOldServerHidesColumn() {
        setScreen()
        composeRule.onNodeWithTag("kategori-satuan-usage-c-2", useUnmergedTree = true).assertDoesNotExist()
        row("c-2").assertContentDescriptionEquals("Ubah Besi & Baja")
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneSecondLineShowsUsage() {
        setScreen(repo = countedRepo())
        assertText("kategori-satuan-subline-c-2", "24 produk")
        assertText("kategori-satuan-subline-c-0", "Belum dipakai")
        tab(KategoriSatuanTab.SATUAN).performClick()
        composeRule.waitForIdle()
        assertText("kategori-satuan-subline-u-0", "Singkatan sak · 18 produk")
        row("u-0").assertContentDescriptionEquals("Ubah Sak, singkatan sak, 18 produk")
    }

    @Test
    fun usedCategoryCannotBeDeletedAndSaysWhy() {
        val repo = countedRepo()
        setScreen(repo = repo)
        row("c-2").performClick() // Besi & Baja, 24 produk
        composeRule.waitForIdle()
        assertText(
            "kategori-satuan-delete-blocked",
            "Dipakai 24 produk. Kategori hanya bisa dihapus setelah produknya dipindah.",
        )
        composeRule.onNodeWithTag("kategori-satuan-delete").assertIsNotEnabled().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kategori-satuan-delete-dialog").assertDoesNotExist()
        assertTrue(repo.deleted.isEmpty())
    }

    @Test
    fun usedUnitCannotBeDeletedAndSaysWhy() {
        val repo = countedRepo()
        setScreen(repo = repo, preference = MemoryTabPreference("satuan"))
        row("u-0").performClick() // Sak, 18 produk
        composeRule.waitForIdle()
        assertText(
            "kategori-satuan-delete-blocked",
            "Dipakai 18 produk. Satuan hanya bisa dihapus setelah produknya dipindah.",
        )
        composeRule.onNodeWithTag("kategori-satuan-delete").assertIsNotEnabled()
    }

    @Test
    fun unusedCategoryShowsNoReasonAndDeleteIsOn() {
        setScreen(repo = countedRepo())
        row("c-0").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kategori-satuan-delete-blocked").assertDoesNotExist()
        composeRule.onNodeWithTag("kategori-satuan-delete").assertIsEnabled()
    }

    @Test
    fun deleteUnusedConfirmsNotUsed() {
        val repo = countedRepo()
        setScreen(repo = repo)
        openDeleteDialogFor("c-0") // Semen & Mortar, 0
        composeRule.onNodeWithText("Hapus kategori?").assertExists()
        composeRule.onNode(
            hasText("Semen & Mortar belum dipakai produk apa pun. Ini tidak bisa dibatalkan."),
        ).assertExists()
        composeRule.onNodeWithTag("kategori-satuan-delete-confirm").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("c-0"), repo.deleted)
    }
}
