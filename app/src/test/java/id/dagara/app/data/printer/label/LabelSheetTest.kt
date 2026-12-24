package id.dagara.app.data.printer.label

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.print.PageRange
import androidx.test.core.app.ApplicationProvider
import com.google.zxing.BarcodeFormat
import id.dagara.app.domain.pricing.LabelPrice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class LabelSheetTest {
    private val renderer = LabelRenderer.create(ApplicationProvider.getApplicationContext())
    private val a4 = LabelSheetGrid(LabelPdfAdapter.A4_WIDTH, LabelPdfAdapter.A4_HEIGHT)

    private fun item(sku: String, copies: Int) =
        LabelItem(sku, LabelContent("Toko Demo", "Produk $sku", sku, "Sak", LabelPrice(60_000)), copies)

    /** SKU yang terbaca di setiap kotak, halaman demi halaman. */
    private fun scanAll(items: List<LabelItem>): List<String?> {
        val writer = LabelSheetWriter(items, renderer)
        val zoom = 4
        val cellWidth = LabelSheetGrid.CELL_WIDTH.toInt() * zoom
        val cellHeight = LabelSheetGrid.CELL_HEIGHT.toInt() * zoom
        return (0 until a4.pageCount(writer.total)).flatMap { page ->
            val bitmap = Bitmap.createBitmap(a4.pageWidth * zoom, a4.pageHeight * zoom, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap).apply { drawColor(Color.WHITE); scale(zoom.toFloat(), zoom.toFloat()) }
            writer.drawPage(canvas, a4, page)
            val pixels = IntArray(cellWidth * cellHeight)
            (0 until a4.perPage).map { cell ->
                // Garis tepi kotak dilewati supaya tidak terbaca sebagai garis barcode.
                bitmap.getPixels(pixels, 0, cellWidth, (a4.cellLeft(cell) * zoom).toInt(), (a4.cellTop(cell) * zoom).toInt(), cellWidth, cellHeight)
                readBarcode(cellWidth, cellHeight, BarcodeFormat.CODE_128) { x, y ->
                    x in 12 until cellWidth - 12 && Color.green(pixels[y * cellWidth + x]) < 128
                }?.text
            }.also { bitmap.recycle() }
        }
    }

    @Test
    fun `a4 holds 18 labels inside the page`() {
        assertEquals(18, a4.perPage)
        assertEquals(listOf(1, 1, 2, 28), listOf(1, 18, 19, 500).map(a4::pageCount))
        for (cell in 0 until a4.perPage) {
            assertTrue(a4.cellLeft(cell) >= 18f && a4.cellLeft(cell) + LabelSheetGrid.CELL_WIDTH <= a4.pageWidth - 18f)
            assertTrue(a4.cellTop(cell) >= 18f && a4.cellTop(cell) + LabelSheetGrid.CELL_HEIGHT <= a4.pageHeight - 18f)
        }
        assertEquals(1, LabelSheetGrid(200, 150).perPage)
    }

    @Test
    fun `every label is on the sheet once in order`() {
        val scanned = scanAll(listOf(item("SMN-005", 2), item("BSI-10", 17), item("CAT-1", 3)))
        assertEquals(List(2) { "SMN-005" } + List(17) { "BSI-10" } + List(3) { "CAT-1" }, scanned.filterNotNull())
        assertEquals(36, scanned.size)
        assertTrue(scanned.drop(22).all { it == null })
    }

    @Test
    fun `label number maps to its product for large jobs`() {
        val items = (1..612).map { item("P-$it", it % 5 + 1) }
        val writer = LabelSheetWriter(items, renderer)
        val expected = items.flatMapIndexed { index, item -> List(item.copies) { index } }
        assertEquals(expected, (0 until writer.total).map(writer::itemIndexOf))
    }

    @Test
    fun `only requested pages are written`() {
        assertEquals(listOf(1, 2, 5), LabelPdfAdapter.requestedPages(arrayOf(PageRange(1, 2), PageRange(5, 9)), pageCount = 6))
        assertEquals(listOf(0, 1), LabelPdfAdapter.requestedPages(arrayOf(PageRange.ALL_PAGES), pageCount = 2))
    }
}
