package id.dagara.app.data.printer.label

import id.dagara.app.data.printer.EscPosBuilder
import id.dagara.app.data.printer.RasterMonoImage
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Perintah printer untuk satu label. Setiap label berdiri sendiri: diawali dan diakhiri penyetelan ulang printer. */
interface LabelEncoder {
    fun encode(content: LabelContent): ByteArray
}

private const val FEED_LINES = 3

/** Mengatur ulang di akhir supaya ukuran, perataan, dan tinggi barcode label tidak terbawa ke struk berikutnya. */
private fun EscPosBuilder.endLabel(cutsPaper: Boolean): ByteArray {
    feed(FEED_LINES)
    if (cutsPaper) cutPaper()
    return reset().build()
}

/** Label sebagai gambar: hasilnya sama dengan pratinjau di semua printer yang mendukung `GS v 0`. */
class ImageLabelEncoder(
    private val renderer: LabelRenderer,
    private val paperSize: String,
    private val cutsPaper: Boolean,
) : LabelEncoder {
    private val rasterizer = LabelRasterizer(renderer, LabelPaper.thermal(paperSize))

    override fun encode(content: LabelContent): ByteArray =
        encodeImage(rasterizer.rasterize(renderer.layout(content)), paperSize, cutsPaper)

    companion object {
        /** Printer murah hanya punya memori beberapa KB, jadi gambar dikirim per potongan pendek. */
        const val BAND_ROWS = 64

        fun encodeImage(image: RasterMonoImage, paperSize: String, cutsPaper: Boolean): ByteArray {
            val rowBytes = (image.widthPx + 7) / 8
            val builder = EscPosBuilder(paperSize)
            for (top in 0 until image.heightPx step BAND_ROWS) {
                val rows = minOf(BAND_ROWS, image.heightPx - top)
                builder.rasterImage(image.widthPx, rows, image.packedBytes.copyOfRange(top * rowBytes, (top + rows) * rowBytes))
            }
            return builder.endLabel(cutsPaper)
        }
    }
}

/** Label dengan huruf bawaan printer, untuk printer yang tidak bisa mencetak gambar. */
class TextLabelEncoder(
    private val paperSize: String,
    private val cutsPaper: Boolean,
    private val now: () -> LocalDateTime = LocalDateTime::now,
) : LabelEncoder {

    override fun encode(content: LabelContent): ByteArray {
        val builder = EscPosBuilder(paperSize).align(EscPosBuilder.Alignment.CENTER)
        val lineLength = builder.maxCharsPerLine
        fun lines(text: String, maxLines: Int) =
            wrapLabelText(printable(text), lineLength.toFloat(), maxLines) { it.length.toFloat() }.forEach { builder.textLine(it.replace("…", "...").take(lineLength)) }

        if (content.storeName.isNotBlank()) lines(content.storeName, maxLines = 1)
        builder.bold(true)
        lines(content.productName, maxLines = 2)
        builder.bold(false)
        content.price?.let { price ->
            price.originalAmount?.let { builder.textLine("Harga normal ${labelRupiah(it)}") }
            val amount = labelRupiah(price.amount)
            val unit = printable(content.perUnit)
            // Huruf ganda memakan dua tempat; satuan tetap ukuran biasa di baris yang sama bila muat.
            val isLarge = amount.length * 2 <= lineLength
            val width = amount.length * (if (isLarge) 2 else 1) + 1 + unit.length
            builder.bold(true).doubleSize(isLarge).text(amount).doubleSize(false).bold(false)
            if (width <= lineLength) builder.textLine(" $unit") else builder.textLine().also { lines(unit, maxLines = 1) }
            price.taxNote?.let { lines(it, maxLines = 1) }
        }
        if (content.withBarcode && fits(content.sku, LabelPaper.thermal(paperSize))) {
            builder.barcode(
                content = content.sku,
                symbology = when (LabelBarcode.symbologyOf(content.sku)) {
                    LabelSymbology.EAN_13 -> EscPosBuilder.BarcodeSymbology.EAN13
                    LabelSymbology.CODE_128 -> EscPosBuilder.BarcodeSymbology.CODE128
                },
                heightDots = BARCODE_HEIGHT,
                moduleWidth = MODULE_DOTS,
                hriBelow = false,
            )
            builder.textLine()
        }
        builder.textLine(content.sku)
        if (content.price == null && content.unitName.isNotBlank()) lines("Satuan: ${content.unitName}", maxLines = 1)
        builder.textLine("Cetak: ${now().format(PRINTED_AT)}")
        return builder.endLabel(cutsPaper)
    }

    companion object {
        private const val BARCODE_HEIGHT = 64
        private val PRINTED_AT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ROOT)
        private const val MODULE_DOTS = 2

        /** Printer menulis Code 128 satu huruf satu simbol, jadi SKU angka tidak bisa sepadat cara gambar. */
        fun fits(sku: String, paper: LabelPaper): Boolean {
            if (!LabelBarcode.isPrintable(sku)) return false
            val bars = if (LabelBarcode.symbologyOf(sku) == LabelSymbology.EAN_13) 95 else 11 * (sku.length + 2) + 13
            return (bars + LabelBarcode.QUIET_MODULES * 2) * MODULE_DOTS <= paper.width
        }

        /** Huruf bawaan printer tidak punya tanda baca tipografis; diganti yang sepadan supaya tidak menjadi "?". */
        private fun printable(text: String): String = text.trim()
            .replace('·', '-').replace('–', '-').replace('—', '-')
            .replace('’', '\'').replace('‘', '\'').replace('“', '"').replace('”', '"')
            .replace("³", "3").replace("×", "x")
    }
}
