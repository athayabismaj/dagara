package id.dagara.app.ui.produk.shared

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h800dp-mdpi")
class ProdukSegmentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val methods = listOf("Tunai", "Transfer", "QRIS", "Tempo")
    private val picked = mutableListOf<String>()

    /** 32 = tepi halaman dan bagian dalam kartu pada form Barang masuk di HP. */
    private fun setMethods(fontScale: Float) = composeRule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
            Box(modifier = Modifier.padding(horizontal = 32.dp)) {
                ProdukSegmented(methods.map { it to it }, "Tunai", true, LightDagaraColors, "metode") { picked += it }
            }
        }
    }

    private fun top(index: Int) = composeRule.onNodeWithTag("metode-$index", useUnmergedTree = true).getUnclippedBoundsInRoot().top

    private fun assertNothingIsCut() = methods.forEachIndexed { index, label ->
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        val cell = composeRule.onNodeWithTag("metode-$index", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals("$label harus utuh dalam satu baris", 1, layout.lineCount)
        assertTrue("$label lebih lebar dari kotaknya", layout.multiParagraph.maxIntrinsicWidth <= (cell.right - cell.left).value)
    }

    @Test
    fun largeFontOnSmallPhoneMovesOptionsToTwoColumnsWithoutCuttingText() {
        setMethods(fontScale = 1.3f)
        assertNothingIsCut()
        assertEquals(top(0), top(1))
        assertTrue(top(2) > top(0))
        assertEquals(top(2), top(3))
        composeRule.onNodeWithText("Tempo").performClick()
        assertEquals(listOf("Tempo"), picked)
    }

    @Test
    fun normalFontKeepsEveryOptionOnOneRow() {
        setMethods(fontScale = 1f)
        assertNothingIsCut()
        assertEquals(1, methods.indices.map(::top).distinct().size)
    }

    @Test
    fun columnsDropOnlyAsFarAsNeeded() {
        assertEquals(4, segmentColumns(available = 400, widestOption = 100, count = 4))
        assertEquals(2, segmentColumns(available = 399, widestOption = 100, count = 4))
        assertEquals(1, segmentColumns(available = 199, widestOption = 100, count = 4))
        assertEquals(1, segmentColumns(available = 199, widestOption = 100, count = 2))
    }
}
