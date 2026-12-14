package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import id.dagara.app.data.printer.PriceTagItem
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class OwnerCetakLabelBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneModalSupportsFormatToggleCopyStepperPdfAndThermalPrint() {
        var printedPdfItems: List<PriceTagItem>? = null
        var printedThermalItems: List<PriceTagItem>? = null
        var dismissCount = 0

        composeRule.setContent {
            TbterminalappTheme {
                OwnerCetakLabelModal(
                    productName = "Besi Beton Ulir 10mm",
                    sku = "BSI-10",
                    barcode = "BSI-10",
                    price = BigDecimal("85000"),
                    unitName = "Btg",
                    onDismissRequest = { dismissCount++ },
                    onPrintPdfOverride = { items -> printedPdfItems = items },
                    onPrintThermalOverride = { items ->
                        printedThermalItems = items
                        PrinterResult.Success
                    }
                )
            }
        }

        composeRule.onNodeWithText("Cetak label").assertIsDisplayed()
        val phoneBounds = composeRule.onNodeWithTag("single-label-modal").getBoundsInRoot()
        assertTrue(phoneBounds.bottom >= 843.dp)
        assertTrue(phoneBounds.bottom - phoneBounds.top <= 564.dp)
        composeRule.onNodeWithTag("single-label-preview-card").assertIsDisplayed()
        composeRule.onNodeWithTag("single-label-preview-name").assertTextEquals("Besi Beton Ulir 10mm")
        composeRule.onNodeWithTag("single-label-preview-price").assertTextEquals("Rp 85.000")
        composeRule.onNodeWithText("Cetak thermal").assertIsDisplayed()

        // Toggle to "Barcode + SKU" -> hides price in preview and PDF item
        composeRule.onNodeWithTag("single-label-mode-barcode_only").performClick()
        composeRule.onNodeWithTag("single-label-preview-price").assertDoesNotExist()
        composeRule.onNodeWithTag("single-label-pdf").performClick()
        assertEquals(1, printedPdfItems?.size)
        assertFalse(printedPdfItems!!.first().showPrice)
        assertEquals(1, printedPdfItems!!.first().copies)

        // Increment quantity and switch back to "Harga + barcode"
        composeRule.onNodeWithTag("single-label-mode-price_tag").performClick()
        composeRule.onNodeWithTag("single-label-inc").performClick()
        composeRule.onNodeWithTag("single-label-preview-price").assertIsDisplayed()
        composeRule.onNodeWithText("2").assertIsDisplayed()
        composeRule.onNodeWithText("Cetak thermal (2)").assertIsDisplayed()

        // Print thermal sends copies=2 with showPrice=true and dismisses modal
        composeRule.onNodeWithTag("single-label-thermal").performClick()
        assertEquals(1, printedThermalItems?.size)
        assertEquals(2, printedThermalItems!!.first().copies)
        assertTrue(printedThermalItems!!.first().showPrice)
        assertEquals(1, dismissCount)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletModalUses480dpDialogWith52dpButtonsAndCloseAction() {
        var dismissCount = 0

        composeRule.setContent {
            TbterminalappTheme {
                OwnerCetakLabelModal(
                    productName = "Besi Beton Ulir 10mm",
                    sku = "BSI-10",
                    barcode = "BSI-10",
                    price = BigDecimal("85000"),
                    unitName = "Btg",
                    onDismissRequest = { dismissCount++ }
                )
            }
        }

        val modalBounds = composeRule.onNodeWithTag("single-label-modal").getBoundsInRoot()
        assertEquals(480.dp, modalBounds.right - modalBounds.left)
        assertTrue(modalBounds.bottom <= 768.dp)

        val pdfBounds = composeRule.onNodeWithTag("single-label-pdf").getBoundsInRoot()
        val thermalBounds = composeRule.onNodeWithTag("single-label-thermal").getBoundsInRoot()
        assertEquals(52.dp, pdfBounds.bottom - pdfBounds.top)
        assertEquals(52.dp, thermalBounds.bottom - thermalBounds.top)

        composeRule.onNodeWithTag("single-label-close").performClick()
        assertEquals(1, dismissCount)
    }
}
