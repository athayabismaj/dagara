package id.dagara.app.data.printer.label

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.zxing.BarcodeFormat
import id.dagara.app.data.printer.PrinterRecovery
import id.dagara.app.domain.pricing.LabelPrice
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class LabelEncoderTest {
    private val renderer = LabelRenderer.create(ApplicationProvider.getApplicationContext())
    private val content = LabelContent("Toko Demo · Pusat", "Semen Gresik 50kg", "SMN-005", "Sak", LabelPrice(60_000))
    private val reset = byteArrayOf(0x1B, 0x40)

    private fun image(paperSize: String, cuts: Boolean = true) = ImageLabelEncoder(renderer, paperSize, cuts).encode(content)

    private fun text(content: LabelContent = this.content, paperSize: String = "58mm", cuts: Boolean = true) =
        TextLabelEncoder(paperSize, cuts).encode(content)

    private fun ByteArray.latin() = String(this, Charsets.ISO_8859_1)

    /** Membaca perintah `GS v 0` seperti printer: potongan gambar disambung ke bawah. */
    private fun rasterRows(bytes: ByteArray): Pair<Int, List<ByteArray>> {
        val rows = mutableListOf<ByteArray>()
        var width = 0
        var at = 2
        while (bytes[at] == 0x1D.toByte() && bytes[at + 1] == 0x76.toByte()) {
            width = (bytes[at + 4].toInt() and 0xFF) + (bytes[at + 5].toInt() and 0xFF) * 256
            val height = (bytes[at + 6].toInt() and 0xFF) + (bytes[at + 7].toInt() and 0xFF) * 256
            assertTrue(width * height + 8 <= PrinterRecovery.MAX_PENDING_BYTES)
            at += 8
            repeat(height) { rows += bytes.copyOfRange(at, at + width); at += width }
        }
        return width * 8 to rows
    }

    @Test
    fun `bytes sent to the printer rebuild a label that scans`() {
        for ((paperSize, dots) in listOf("58mm" to 384, "80mm" to 576)) {
            val (width, rows) = rasterRows(image(paperSize))
            assertEquals(dots, width)
            val scanned = readBarcode(width, rows.size, BarcodeFormat.CODE_128) { x, y -> rows[y][x / 8].toInt() and (0x80 shr (x % 8)) != 0 }
            assertEquals("SMN-005", scanned?.text)
        }
    }

    @Test
    fun `every label starts and ends with a printer reset`() {
        for (bytes in listOf(image("58mm"), image("80mm"), text(), text(content.copy(price = null)), text(cuts = false))) {
            assertArrayEquals(reset, bytes.take(2).toByteArray())
            assertArrayEquals(reset, bytes.takeLast(2).toByteArray())
        }
    }

    @Test
    fun `paper is cut only when the shop turned it on`() {
        val cut = byteArrayOf(0x1D, 0x56, 1).toString(Charsets.ISO_8859_1)
        for (make in listOf<(Boolean) -> ByteArray>({ image("58mm", it) }, { text(cuts = it) })) {
            assertTrue(make(true).takeLast(5).toByteArray().latin().startsWith(cut))
            assertFalse(make(false).takeLast(5).toByteArray().latin().contains(cut))
        }
    }

    @Test
    fun `text label shows the paid price with its unit and no purchase price`() {
        val priced = content.copy(price = LabelPrice(61_050, 66_600, "Termasuk PPN 11%"))
        val printed = text(priced).latin()
        for (part in listOf("Toko Demo - Pusat", "Semen Gresik 50kg", "Harga normal Rp 66.600", "Rp 61.050", "/ sak", "Termasuk PPN 11%")) {
            assertTrue(part, printed.contains(part))
        }
        assertFalse(text(content).latin().contains("PPN"))
        assertFalse(text(content.copy(price = null)).latin().contains("Rp"))
    }

    @Test
    fun `text barcode carries the exact sku`() {
        val code128 = byteArrayOf(0x1D, 0x6B, 73).latin()
        val ean13 = byteArrayOf(0x1D, 0x6B, 67, 13).latin()
        for (sku in listOf("SMN-005", "12345678", "0012345678905")) {
            val printed = text(content.copy(sku = sku), paperSize = "80mm").latin()
            assertTrue(sku, printed.contains(code128 + (sku.length + 2).toChar() + "{B" + sku))
        }
        assertTrue(text(content.copy(sku = "8991002101012")).latin().contains(ean13 + "8991002101012"))
    }

    @Test
    fun `sku that does not fit is never sent as a barcode`() {
        val paper = LabelPaper.THERMAL_58
        assertTrue(TextLabelEncoder.fits("A".repeat(11), paper))
        assertFalse(TextLabelEncoder.fits("A".repeat(13), paper))
        assertTrue(TextLabelEncoder.fits("8991002101012", paper))
        val printed = text(content.copy(sku = "A".repeat(20))).latin()
        assertFalse(printed.contains(byteArrayOf(0x1D, 0x6B).latin()))
    }

    @Test
    fun `thousands of labels keep a single label in memory`() {
        val encoder = ImageLabelEncoder(renderer, "80mm", true)
        val runtime = Runtime.getRuntime()
        repeat(20) { encoder.encode(content) }
        System.gc()
        val before = runtime.totalMemory() - runtime.freeMemory()
        repeat(600) { assertTrue(encoder.encode(content.copy(sku = "P-$it")).size < 40_000) }
        System.gc()
        val grown = runtime.totalMemory() - runtime.freeMemory() - before
        assertTrue("bertambah $grown byte", grown < 8_000_000)
    }
}
