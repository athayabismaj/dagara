package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import id.dagara.app.data.printer.PriceTagItem
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.ui.products.components.toggleProductInPrintQueue
import id.dagara.app.ui.theme.TbterminalappTheme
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
class OwnerBatchPriceTagBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun batchFilterHelperFiltersInactiveQueryAndSelectedTab() {
        val sample = sampleReferenceOwnerProducts()
        // p6 is inactive -> excluded in ALL
        val allActive = filterBatchPrintActiveProducts(
            products = sample,
            query = "",
            queue = emptyMap(),
            tab = BatchQueueTab.ALL
        )
        assertEquals(listOf("p1", "p2", "p3", "p4", "p5"), allActive.map { it.productId })

        val bySku = filterBatchPrintActiveProducts(
            products = sample,
            query = "BSI-10",
            queue = emptyMap(),
            tab = BatchQueueTab.ALL
        )
        assertEquals(listOf("p2"), bySku.map { it.productId })

        val queue = toggleProductInPrintQueue(emptyMap(), sample.first { it.productId == "p3" })
        val selectedOnly = filterBatchPrintActiveProducts(
            products = sample,
            query = "",
            queue = queue,
            tab = BatchQueueTab.SELECTED
        )
        assertEquals(listOf("p3"), selectedOnly.map { it.productId })
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneModalSupportsMinimalistProductSelectionPreviewModeToggleAndPrinting() {
        val sample = sampleReferenceOwnerProducts()
        var printedPdfItems: List<PriceTagItem>? = null
        var printedThermalItems: List<PriceTagItem>? = null
        var dismissCount = 0

        composeRule.setContent {
            TbterminalappTheme {
                OwnerBatchPriceTagModal(
                    products = sample,
                    onDismissRequest = { dismissCount++ },
                    onPrintPdfOverride = { items -> printedPdfItems = items },
                    onPrintThermalOverride = { items ->
                        printedThermalItems = items
                        PrinterResult.Success
                    }
                )
            }
        }

        composeRule.onNodeWithText("Label massal").assertIsDisplayed()
        val sheetBounds = composeRule.onNodeWithTag("batch-label-modal").getBoundsInRoot()
        assertTrue(sheetBounds.bottom - sheetBounds.top <= 564.dp)
        assertTrue(sheetBounds.bottom >= 843.dp)
        // Inactive product p6 must not appear
        composeRule.onNodeWithTag("batch-label-row-p6").assertDoesNotExist()
        composeRule.onNodeWithTag("batch-label-preview-card").assertDoesNotExist()
        composeRule.onNodeWithTag("batch-label-tab-all").assertIsDisplayed()
        composeRule.onNodeWithTag("batch-label-tab-selected").assertIsDisplayed()

        // Search and select p1, then clear search and select p2
        composeRule.onNodeWithTag("batch-label-search-input").performTextReplacement("Semen")
        composeRule.onNodeWithTag("batch-label-row-p1").performClick()
        composeRule.onNodeWithTag("batch-label-search-clear").performClick()
        composeRule.onNodeWithTag("batch-label-product-list")
            .performScrollToNode(hasTestTag("batch-label-row-p2"))
        composeRule.onNodeWithTag("batch-label-row-p2").performClick()

        // Stepper & stock copy controls are removed (1 label per selected product)
        composeRule.onNodeWithTag("batch-label-inc-p1").assertDoesNotExist()
        composeRule.onNodeWithTag("batch-label-dec-p1").assertDoesNotExist()
        composeRule.onNodeWithTag("batch-label-fill-stock").assertDoesNotExist()

        composeRule.onNodeWithTag("batch-label-preview-card").assertIsDisplayed()
        composeRule.onNodeWithTag("batch-label-preview-price", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("batch-label-preview-name", useUnmergedTree = true)
            .assertTextEquals("Besi Beton Ulir 10mm")
        composeRule.onNodeWithText("Cetak thermal (2)").assertIsDisplayed()

        // Switch to "Dipilih" tab -> shows only p1 & p2
        composeRule.onNodeWithTag("batch-label-tab-selected").performClick()
        composeRule.onNodeWithTag("batch-label-row-p1").assertIsDisplayed()
        composeRule.onNodeWithTag("batch-label-row-p2").assertIsDisplayed()
        composeRule.onNodeWithTag("batch-label-row-p3").assertDoesNotExist()

        // Toggle label content to "Barcode + SKU" -> hides price in preview & PDF output
        composeRule.onNodeWithTag("batch-label-mode-barcode_only").performClick()
        composeRule.onNodeWithTag("batch-label-preview-price", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("batch-label-pdf").performClick()
        assertEquals(2, printedPdfItems?.size)
        assertTrue(printedPdfItems!!.all { it.copies == 1 && !it.showPrice })

        // Switch back to "Harga + barcode" and cycle preview between p2 -> p1
        composeRule.onNodeWithTag("batch-label-mode-price_tag").performClick()
        composeRule.onNodeWithTag("batch-label-preview-box").performClick()
        composeRule.onNodeWithTag("batch-label-preview-name", useUnmergedTree = true)
            .assertTextEquals("Semen Gresik 50kg")

        // Print thermal sends 1 label per selected product with price enabled & dismisses
        composeRule.onNodeWithTag("batch-label-thermal").performClick()
        assertEquals(2, printedThermalItems?.sumOf { it.copies })
        assertTrue(printedThermalItems!!.all { it.showPrice })
        assertEquals(1, dismissCount)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletModalUses600dpDialogAndSticky52dpButtons() {
        val sample = sampleReferenceOwnerProducts()
        composeRule.setContent {
            TbterminalappTheme {
                OwnerBatchPriceTagModal(
                    products = sample,
                    initialSelectedIds = setOf("p1", "p3"),
                    onDismissRequest = {}
                )
            }
        }

        val sheetBounds = composeRule.onNodeWithTag("batch-label-modal").getBoundsInRoot()
        assertEquals(600.dp, sheetBounds.right - sheetBounds.left)
        assertTrue(sheetBounds.bottom <= 768.dp)

        val pdfBounds = composeRule.onNodeWithTag("batch-label-pdf").getBoundsInRoot()
        val thermalBounds = composeRule.onNodeWithTag("batch-label-thermal").getBoundsInRoot()
        assertEquals(52.dp, pdfBounds.bottom - pdfBounds.top)
        assertEquals(52.dp, thermalBounds.bottom - thermalBounds.top)

        composeRule.onNodeWithTag("batch-label-preview-card").assertIsDisplayed()
        composeRule.onNodeWithTag("batch-label-preview-name", useUnmergedTree = true)
            .assertTextEquals("Semen Gresik 50kg")
        composeRule.onNodeWithTag("batch-label-preview-price", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("batch-label-row-p1").assertIsDisplayed()
        composeRule.onNodeWithTag("batch-label-row-p3").assertIsDisplayed()

        // Tapping "Batal pilih" clears all selected products cleanly
        composeRule.onNodeWithTag("batch-label-clear").performClick()
        composeRule.onNodeWithTag("batch-label-preview-card").assertDoesNotExist()
        composeRule.onNodeWithTag("batch-label-select-all").assertIsDisplayed()
        composeRule.onNodeWithText("Cetak thermal").assertIsDisplayed()
    }
}
