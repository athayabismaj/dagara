package id.dagara.app.ui.quotations

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.data.model.QuotationItemDetail
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.ui.transaksi.dokumen.A5DocumentFonts
import java.math.BigDecimal
import java.math.RoundingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Semua barang RAB tercetak, jumlah barisnya cocok dengan total, dan isinya sama dengan WhatsApp. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class QuotationPdfTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `1, 15, 40, dan 100 barang tercetak semua dan jumlahnya sama dengan total`() {
        listOf(1, 15, 40, 100).forEach { count ->
            val quotation = quotationOf((1..count).map { mixedItem(it) }, transactionDiscount = "5000")
            val printed = print(quotation)

            assertEveryItemPrinted(quotation, printed, "$count barang")
            val rows = (1..count).sumOf { printed.amountOfRow(it) }
            assertEquals("$count barang: jumlah baris dikurangi diskon nota", quotation.total, rows - BigDecimal("5000"))
            assertTrue("$count barang: total tercetak", printed.texts.any { it.text == formatQuotationMoney(quotation.total) })
        }
    }

    @Test
    fun `nomor halaman tampil di setiap halaman`() {
        listOf(1, 15, 40, 100).forEach { count ->
            val printed = print(quotationOf((1..count).map { mixedItem(it) }))
            (0 until printed.pageCount).forEach { page ->
                val expected = "Halaman ${page + 1} dari ${printed.pageCount}"
                assertTrue("$count barang: $expected", printed.texts.any { it.page == page && it.text == expected })
            }
        }
        assertTrue("100 barang butuh lebih dari satu halaman", print(quotationOf((1..100).map { mixedItem(it) })).pageCount > 1)
    }

    @Test
    fun `nama dan catatan panjang turun baris tanpa terpotong`() {
        val spaced = "Cat Tembok Eksterior Tahan Cuaca Anti Jamur Premium Super Halus Warna Putih Mutiara Edisi Proyek Perumahan 25 kg"
        val unspaced = "PIPA".repeat(37)
        val note = "Kirim bertahap ke lokasi, turunkan di sisi timur gudang, dan hubungi mandor dulu sebelum truk masuk ke area proyek."
        val quotation = quotationOf(listOf(item(1, name = spaced, note = note), item(2, name = unspaced)))
        val printed = print(quotation)

        assertEveryItemPrinted(quotation, printed, "nama panjang")
        assertTrue(note.withoutSpaces() in printed.allText())
    }

    @Test
    fun `satuan kedua, jumlah desimal, potongan barang, dan PPN sama di PDF dan WhatsApp`() {
        listOf("INCLUDE", "EXCLUDE").forEach { taxMode ->
            val quotation = quotationOf(
                listOf(
                    item(1, name = "Semen Gresik 40 kg", quantity = "2.5", unit = "palet", price = "3200000", discount = "150000"),
                    item(2, name = "Semen Gresik 40 kg", quantity = "3", unit = "sak", price = "65000"),
                    item(3, name = "Pasir Lumajang", quantity = "1.75", unit = "m3", price = "285500"),
                ),
                transactionDiscount = "100000",
                taxMode = taxMode,
            )
            val pdf = print(quotation).allText()
            val whatsApp = buildQuotationShareText(quotation, "TB Maju")

            val expected = buildList {
                addAll(listOf("2,5 palet", "3 sak", "1,75 m3", "Rp 3.200.000", "Rp 65.000", "Rp 285.500"))
                quotation.items.forEach { add(formatQuotationMoney(it.subtotal)) }
                addAll(listOf(quotation.grossSubtotal, quotation.taxAmount, quotation.total).map(::formatQuotationMoney))
                addAll(listOf("-Rp 150.000", "-Rp 100.000"))
                add(if (taxMode == "INCLUDE") "PPN 11% (sudah termasuk)" else "PPN 11%")
            }
            expected.forEach { value ->
                assertTrue("PDF $taxMode: $value", value.withoutSpaces() in pdf)
                assertTrue("WhatsApp $taxMode: $value", value.withoutSpaces() in whatsApp.withoutSpaces())
            }
        }
    }

    @Test
    fun `tidak ada tulisan yang keluar dari kertas, juga di kertas A5 dan angka miliaran`() {
        val items = (1..40).map { mixedItem(it) } + item(41, name = "Besi Beton Ulir 16 mm", quantity = "3", unit = "ton", price = "1234567890")
        listOf(595f to 842f, 420f to 595f).forEach { (width, height) ->
            val printed = print(quotationOf(items), width, height)
            assertEveryItemPrinted(quotationOf(items), printed, "kertas $width")
            printed.texts.forEach {
                assertTrue("keluar kertas: ${it.text} (${it.left}..${it.right})", it.left >= 0f && it.right <= width && it.y < height)
            }
        }
    }

    @Test
    fun `tanggal berlaku ditulis lengkap dan status memakai hitungan server`() {
        val active = quotationOf(listOf(item(1)))
        val expected = mapOf(
            "Masih berlaku" to active.copy(status = QuotationStatus.DRAFT),
            "Kedaluwarsa" to active.copy(isExpired = true),
            "Dibatalkan" to active.copy(status = QuotationStatus.CANCELLED, isExpired = true),
            "Sudah jadi penjualan" to active.copy(status = QuotationStatus.CONVERTED),
        )
        expected.forEach { (status, quotation) ->
            val message = buildQuotationShareText(quotation)
            assertTrue(message, "Berlaku sampai: 10 Jan 2027" in message)
            assertTrue(message, "Status: $status" in message)
            assertTrue(status.withoutSpaces() in print(quotation).allText())
        }
    }

    private fun assertEveryItemPrinted(quotation: QuotationDetail, printed: Printed, label: String) {
        val all = printed.allText()
        quotation.items.forEachIndexed { index, item ->
            val rowNumber = index + 1
            assertEquals("$label: nomor $rowNumber", 1, printed.texts.count { it.text == "$rowNumber" && it.left < NUMBER_COLUMN_END })
            assertTrue("$label: ${item.productName}", item.productName.withoutSpaces() in all)
            assertEquals("$label: jumlah baris $rowNumber", item.subtotal, printed.amountOfRow(rowNumber))
        }
    }

    private fun print(quotation: QuotationDetail, width: Float = 595f, height: Float = 842f): Printed {
        val pdf = QuotationPdf(quotation.toDocument("TB Maju"), A5DocumentFonts.loadFrom(context), width, height)
        val texts = mutableListOf<PrintedText>()
        repeat(pdf.pageCount) { page ->
            pdf.drawPage(RecordingCanvas(width.toInt(), height.toInt()) { text, x, y, paint -> texts += PrintedText(page, text, x, y, paint) }, page)
        }
        return Printed(pdf.pageCount, texts)
    }

    /** Setiap barang ketiga dijual per palet, setiap barang kedua berjumlah desimal, dan setiap barang kelima berpotongan. */
    private fun mixedItem(number: Int) = item(
        number = number,
        name = "Barang Bangunan Seri ${number.toString().padStart(3, '0')}",
        quantity = if (number % 2 == 0) "2.75" else "4",
        unit = if (number % 3 == 0) "palet" else "sak",
        price = (12_500 + number * 100).toString(),
        discount = if (number % 5 == 0) "1500" else "0",
    )
}

private const val NUMBER_COLUMN_END = 48f

private class PrintedText(val page: Int, val text: String, x: Float, val y: Float, paint: Paint) {
    val left = when (paint.textAlign) {
        Paint.Align.RIGHT -> x - paint.measureText(text)
        Paint.Align.CENTER -> x - paint.measureText(text) / 2
        else -> x
    }
    val right = left + paint.measureText(text)
}

private class Printed(val pageCount: Int, val texts: List<PrintedText>) {
    fun allText(): String = texts.joinToString("") { it.text }.withoutSpaces()

    /** Angka paling kanan pada garis yang sama dengan nomor barisnya. */
    fun amountOfRow(number: Int): BigDecimal {
        val row = texts.first { it.text == "$number" && it.left < NUMBER_COLUMN_END }
        return texts.filter { it.page == row.page && it.y == row.y }.maxBy { it.right }.text.filter(Char::isDigit).toBigDecimal()
    }
}

private class RecordingCanvas(width: Int, height: Int, private val onText: (String, Float, Float, Paint) -> Unit) :
    Canvas(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)) {
    override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
        onText(text, x, y, paint)
        super.drawText(text, x, y, paint)
    }
}

private fun String.withoutSpaces(): String = filterNot { it.isWhitespace() || it == '*' || it == '\u00A0' }

internal fun item(
    number: Int,
    name: String = "Barang $number",
    quantity: String = "1",
    unit: String = "sak",
    price: String = "10000",
    discount: String = "0",
    note: String? = null,
): QuotationItemDetail {
    val gross = BigDecimal(quantity).multiply(BigDecimal(price)).setScale(0, RoundingMode.HALF_UP)
    return QuotationItemDetail(
        id = "qi-$number",
        productId = "p-$number",
        productName = name,
        unitId = "u-$unit",
        unitName = unit,
        quantity = BigDecimal(quantity),
        unitPrice = BigDecimal(price),
        discountAmount = BigDecimal(discount),
        subtotal = gross - BigDecimal(discount),
        note = note,
    )
}

internal fun quotationOf(items: List<QuotationItemDetail>, transactionDiscount: String = "0", taxMode: String? = null): QuotationDetail {
    val itemDiscount = items.sumOf { it.discountAmount }
    val net = items.sumOf { it.subtotal } - BigDecimal(transactionDiscount)
    val rate = BigDecimal("0.11")
    val base = if (taxMode == "INCLUDE") net.divide(BigDecimal.ONE + rate, 0, RoundingMode.HALF_UP) else net
    val tax = when (taxMode) {
        "INCLUDE" -> net - base
        "EXCLUDE" -> net.multiply(rate).setScale(0, RoundingMode.HALF_UP)
        else -> BigDecimal.ZERO
    }
    return QuotationDetail(
        id = "q-1",
        quotationNumber = "RAB-20261227-001",
        userId = "u-1",
        cashierName = "Dian",
        customerName = "CV Karya Bangunan",
        status = QuotationStatus.SENT,
        validUntil = "2027-01-10",
        notes = "Harga sudah termasuk ongkos muat",
        grossSubtotal = items.sumOf { it.subtotal } + itemDiscount,
        itemDiscountTotal = itemDiscount,
        transactionDiscountAmount = BigDecimal(transactionDiscount),
        totalDiscountAmount = itemDiscount + BigDecimal(transactionDiscount),
        taxEnabled = taxMode != null,
        taxMode = taxMode,
        taxRate = if (taxMode != null) BigDecimal("11") else BigDecimal.ZERO,
        taxLabel = "PPN",
        taxableBase = base,
        taxAmount = tax,
        total = if (taxMode == "EXCLUDE") net + tax else net,
        createdAt = "2026-12-27T10:00:00+07:00",
        updatedAt = "2026-12-27T10:00:00+07:00",
        items = items,
    )
}
