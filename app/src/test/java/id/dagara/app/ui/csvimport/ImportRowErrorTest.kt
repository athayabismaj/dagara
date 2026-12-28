package id.dagara.app.ui.csvimport

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import id.dagara.app.data.repository.v1.CsvImportPreviewData
import id.dagara.app.data.repository.v1.CsvImportRowError
import id.dagara.app.ui.dashboard.owner.OwnerDataImportScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Nomor baris cukup sekali, di kepala kartunya. Kolom yang salah tetap disebut. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h1600dp-mdpi")
class ImportRowErrorTest {
    @get:Rule val rule = createComposeRule()

    private fun show(error: CsvImportRowError) = rule.setContent {
        OwnerDataImportScreen(
            uiState = CsvImportUiState(preview = CsvImportPreviewData(totalRows = 5, validRows = 4, invalidRows = 1, allValid = false, errors = listOf(error))),
            onSelectType = {}, onSelectOutlet = {}, onDownloadTemplateClick = {}, onPickCsvClick = {}, onCommitImportClick = {},
            onDismissMessage = {}, onBack = {}, onNavSelect = {},
        )
    }

    @Test fun `nomor baris tidak ditulis dua kali dan kolomnya tetap disebut`() {
        show(CsvImportRowError(3, "SKU-9", "Baris 3, kolom catalog_discount_value: Diskon rupiah harus bulat."))
        rule.onNodeWithText("Baris 3 (SKU-9)").assertIsDisplayed()
        rule.onNodeWithText("Kolom catalog_discount_value: Diskon rupiah harus bulat.").assertIsDisplayed()
        rule.onAllNodesWithText("Baris 3", substring = true).assertCountEquals(1)
    }

    @Test fun `baris lain yang disebut pesannya tidak hilang`() {
        show(CsvImportRowError(3, "", "Baris 30, kolom sku: SKU sama dengan baris lain."))
        rule.onNodeWithText("Baris 30, kolom sku: SKU sama dengan baris lain.").assertIsDisplayed()
    }

    @Test fun `pesan tanpa nomor baris apa adanya`() {
        show(CsvImportRowError(3, "", "Kategori wajib diisi"))
        rule.onNodeWithText("Kategori wajib diisi").assertIsDisplayed()
    }
}
