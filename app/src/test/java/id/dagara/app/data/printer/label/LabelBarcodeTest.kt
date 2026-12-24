package id.dagara.app.data.printer.label

import com.google.zxing.BarcodeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.random.Random

class LabelBarcodeTest {

    /** Menggambar barcode dua titik per modul lalu membacanya seperti pemindai yang menerima semua jenis. */
    private fun scan(sku: String, vararg formats: BarcodeFormat) = LabelBarcode.of(sku)!!.let { barcode ->
        val width = barcode.totalModules * 2
        readBarcode(width, 60, *formats) { x, _ -> barcode.bars.getOrElse(x / 2 - LabelBarcode.QUIET_MODULES) { false } }
    }

    @Test
    fun `scanned text is exactly the sku`() {
        val skus = listOf(
            "SMN-005", "PRD-000123", "A", "A.B_C-1", "12345678", "00000000", "01234567", "899999900001", "012345678905",
            "0000000000000", "0012345678905", "8991002101012", "8991002101019", "1234567890123", "CAT-5KG-PUTIH",
            "12345678901234567890", "A1234567890",
        )
        for (sku in skus) assertEquals(sku, scan(sku)?.text)
    }

    @Test
    fun `ean13 only for 13 digits with a valid check digit and no leading zero`() {
        assertEquals(LabelSymbology.EAN_13, LabelBarcode.symbologyOf("8991002101012"))
        assertEquals(BarcodeFormat.EAN_13, scan("8991002101012")?.barcodeFormat)
        val others = listOf("8991002101019", "899100210101", "0012345678905", "96385074", "899100210101A", "89910021010127")
        for (sku in others) {
            assertEquals(sku, LabelSymbology.CODE_128, LabelBarcode.symbologyOf(sku))
        }
    }

    @Test
    fun `random skus read back unchanged`() {
        val first = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        val random = Random(20261224)
        repeat(2_000) {
            val sku = first.random(random) + (0 until random.nextInt(50)).map { "$first._-".random(random) }.joinToString("")
            assertEquals(sku, scan(sku, BarcodeFormat.CODE_128, BarcodeFormat.EAN_13)?.text)
        }
    }

    @Test
    fun `unsupported characters are refused instead of dropped`() {
        for (sku in listOf("", "SEMEN²", "KAYU–1", "A\nB")) assertNull(sku, LabelBarcode.of(sku))
    }
}
