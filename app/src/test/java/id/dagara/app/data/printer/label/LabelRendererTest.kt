package id.dagara.app.data.printer.label

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.Result
import id.dagara.app.data.printer.RasterMonoImage
import id.dagara.app.domain.pricing.LabelPrice
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class LabelRendererTest {
    private val renderer = LabelRenderer.create(ApplicationProvider.getApplicationContext())
    private val normal = LabelContent(
        storeName = "Toko Bangunan Demo · Pusat",
        productName = "Semen Gresik 50kg",
        sku = "SMN-005",
        unitName = "Sak",
        price = LabelPrice(60_000),
    )
    private val worst = normal.copy(
        storeName = "Toko Bangunan Sumber Rejeki Makmur Abadi Sentosa · Cabang Kabupaten Barat",
        productName = "Baja Ringan Kanal C75 Tebal 0,75mm Panjang 6 Meter Lapis Galvalum ".repeat(4),
        unitName = "Batang panjang sekali",
        price = LabelPrice(999_999_999_999, originalAmount = 999_999_999_999, taxNote = "Termasuk Pajak Pembangunan Daerah 10,25%"),
    )

    private fun RasterMonoImage.isBlack(x: Int, y: Int) =
        packedBytes[y * ((widthPx + 7) / 8) + x / 8].toInt() and (0x80 shr (x % 8)) != 0

    private fun RasterMonoImage.scan(vararg formats: BarcodeFormat): Result? =
        readBarcode(widthPx, heightPx, *formats) { x, y -> isBlack(x, y) }

    private fun print(content: LabelContent, paper: LabelPaper) =
        LabelRasterizer(renderer, paper).rasterize(renderer.layout(content))

    /** PDF digambar vektor; di sini dirender setara printer 600 dpi. */
    private fun printPdfCell(content: LabelContent): Result? {
        val zoom = 600f / 72f
        val paper = LabelPaper.A4_CELL
        val bitmap = Bitmap.createBitmap((paper.width * zoom).toInt(), (paper.height * zoom).toInt(), Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply { drawColor(Color.WHITE) }.let { renderer.draw(it, renderer.layout(content), paper, zoom) }
        return readBarcode(bitmap.width, bitmap.height, BarcodeFormat.CODE_128, BarcodeFormat.EAN_13) { x, y ->
            Color.green(bitmap.getPixel(x, y)) < 128
        }
    }

    @Test
    fun `finished label scans as its sku on every paper`() {
        val skus = listOf("SMN-005", "A", "12345678", "899999900001", "0012345678905", "8991002101012", "A.B_C-1", "ABCDEFGHIJKL")
        for (sku in skus) for (content in listOf(normal, worst, normal.copy(price = null))) {
            val label = content.copy(sku = sku)
            for (paper in listOf(LabelPaper.THERMAL_58, LabelPaper.THERMAL_80)) {
                assertEquals("$sku $paper", sku, print(label, paper).scan()?.text)
            }
            assertEquals("$sku A4", sku, printPdfCell(label)?.text)
        }
    }

    @Test
    fun `longest sku per paper still scans and one more character is refused`() {
        val letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZABCDEFGHIJ"
        val digits = "12345678901234567890123456789012345678901234567890"
        val limits = listOf(
            Triple(LabelPaper.THERMAL_58, 12, 24),
            Triple(LabelPaper.THERMAL_80, 21, 42),
            Triple(LabelPaper.A4_CELL, 22, 44),
        )
        for ((paper, maxLetters, maxDigits) in limits) for ((source, max) in listOf(letters to maxLetters, digits to maxDigits)) {
            val longest = source.take(max)
            assertNotNull("$paper $max", paper.moduleFor(LabelBarcode.of(longest)!!))
            assertNull("$paper ${max + 1}", paper.moduleFor(LabelBarcode.of(source.take(max + 1))!!))
            val text = if (paper == LabelPaper.A4_CELL) printPdfCell(normal.copy(sku = longest))?.text
            else print(normal.copy(sku = longest), paper).scan(BarcodeFormat.CODE_128)?.text
            assertEquals(longest, text)
        }
    }

    @Test
    fun `long names and large prices never touch the barcode`() {
        for (content in listOf(normal, worst, worst.copy(productName = "X".repeat(200)), worst.copy(price = null))) {
            val layout = renderer.layout(content)
            val (above, below) = layout.texts.partition { it.top < layout.barcodeTop }
            assertTrue(above.all { it.bottom <= layout.barcodeTop })
            assertTrue(below.all { it.top >= layout.barcodeBottom && it.bottom <= LabelLayout.HEIGHT })
            assertTrue(layout.barcodeBottom - layout.barcodeTop >= 50f)
            assertTrue(layout.texts.none { it.top < 0f })
        }
    }

    @Test
    fun `price is printed bold on the first label too`() {
        val fresh = LabelRenderer.create(ApplicationProvider.getApplicationContext())
        val layout = fresh.layout(normal)
        val image = LabelRasterizer(fresh, LabelPaper.THERMAL_58).rasterize(layout)
        val price = layout.texts.single { it.text == "Rp 60.000" }
        val black = (price.top.toInt() until price.bottom.toInt()).sumOf { y -> (0 until 384).count { image.isBlack(it, y) } }
        assertTrue("$black titik hitam", black > 2_200)
    }

    @Test
    fun `price keeps its unit and old price is struck through`() {
        val texts = renderer.layout(normal.copy(price = LabelPrice(54_000, 60_000, "Termasuk PPN 11%"))).texts
        assertEquals(
            listOf("Toko Bangunan Demo · Pusat", "Semen Gresik 50kg", "Rp 60.000", "Rp 54.000", "/ sak", "Termasuk PPN 11%", "SMN-005"),
            texts.map(LabelText::text),
        )
        assertEquals(listOf("Rp 60.000"), texts.filter(LabelText::isStruck).map(LabelText::text))
        assertTrue(renderer.layout(worst).texts.any { it.text.startsWith("/ batang") })
        assertEquals(
            listOf("Toko Bangunan Demo · Pusat", "Semen Gresik 50kg", "SMN-005", "Sak"),
            renderer.layout(normal.copy(price = null)).texts.map(LabelText::text),
        )
    }

    @Test
    fun `preview is the same picture the printer receives`() {
        val content = worst.copy(sku = "SMN-005")
        val paper = LabelPaper.THERMAL_58
        val preview = Bitmap.createBitmap(384, 272, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(preview).apply { drawColor(Color.WHITE) }
        renderer.draw(canvas, renderer.layout(content), paper, zoom = 1f)
        val printed = print(content, paper)
        val seen = BooleanArray(384 * 272) { Color.green(preview.getPixel(it % 384, it / 384)) < 140 }
        assertArrayEquals(seen, BooleanArray(384 * 272) { printed.isBlack(it % 384, it / 384) })
    }

    @Test
    fun `one rasterizer leaves nothing of the previous label behind`() {
        val rasterizer = LabelRasterizer(renderer, LabelPaper.THERMAL_58)
        rasterizer.rasterize(renderer.layout(worst))
        val fresh = LabelRenderer.create(ApplicationProvider.getApplicationContext())
        val expected = LabelRasterizer(fresh, LabelPaper.THERMAL_58).rasterize(fresh.layout(normal))
        assertEquals(expected, rasterizer.rasterize(renderer.layout(normal)))
    }

    @Test
    fun `label without barcode leaves the bar area empty`() {
        val layout = renderer.layout(normal.copy(withBarcode = false))
        val image = LabelRasterizer(renderer, LabelPaper.THERMAL_58).rasterize(layout)
        for (y in layout.barcodeTop.toInt() until layout.barcodeBottom.toInt()) {
            assertTrue((0 until 384).none { image.isBlack(it, y) })
        }
    }

    @Test
    fun `wrap keeps words together and ends with an ellipsis`() {
        val perLetter: (String) -> Float = { it.length.toFloat() }
        assertEquals(listOf("Semen Tiga", "Roda 50kg"), wrapLabelText("Semen Tiga Roda 50kg", 10f, 2, perLetter))
        assertEquals(listOf("Semen Tiga", "Roda 50kg…"), wrapLabelText("Semen Tiga Roda 50kg abu-abu", 10f, 2, perLetter))
        assertEquals(listOf("ABCDEFGHIJ", "KLMNOPQRS…"), wrapLabelText("ABCDEFGHIJKLMNOPQRSTUVW", 10f, 2, perLetter))
        assertEquals(emptyList<String>(), wrapLabelText("  ", 10f, 2, perLetter))
    }

    @Test
    fun saveSamples() {
        val samples = mapOf(
            "normal" to normal,
            "diskon_pajak" to normal.copy(price = LabelPrice(61_050, 66_600, "Termasuk PPN 11%")),
            "terpanjang" to worst,
            "sku" to normal.copy(price = null),
        )
        for ((name, content) in samples) for ((size, paper) in listOf("58" to LabelPaper.THERMAL_58, "80" to LabelPaper.THERMAL_80)) {
            val image = print(content, paper)
            val bitmap = Bitmap.createBitmap(image.widthPx, image.heightPx, Bitmap.Config.ARGB_8888)
            for (y in 0 until image.heightPx) for (x in 0 until image.widthPx) {
                bitmap.setPixel(x, y, if (image.isBlack(x, y)) Color.BLACK else Color.WHITE)
            }
            File("build/roborazzi/label_cetak_${name}_$size.png").apply { parentFile?.mkdirs() }.outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }
}
