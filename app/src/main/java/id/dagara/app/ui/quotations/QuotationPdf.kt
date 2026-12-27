package id.dagara.app.ui.quotations

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.transaksi.dokumen.A5DocumentFonts
import id.dagara.app.ui.transaksi.dokumen.A5TextLayout

/**
 * Penawaran di atas kertas. Isinya disusun menjadi blok, lalu dibagi ke halaman: barang yang tidak muat pindah ke halaman
 * berikutnya beserta kepala tabelnya, dan rincian total tidak pernah terbelah.
 */
internal class QuotationPdf(
    private val document: QuotationDocument,
    fonts: A5DocumentFonts,
    val width: Float,
    val height: Float,
) {
    private val title = paint(fonts.bold, 14f, LightDagaraColors.hijau)
    private val strong = paint(fonts.bold, 8.5f, LightDagaraColors.teks)
    private val body = paint(fonts.regular, 8.5f, LightDagaraColors.teks)
    private val muted = paint(fonts.regular, 7.5f, LightDagaraColors.teksKedua)
    private val totalText = paint(fonts.bold, 11f, LightDagaraColors.hijau)
    private val rule = Paint().apply { color = LightDagaraColors.garisKolom.toArgb(); strokeWidth = 0.8f }
    private val tableHeader = Paint().apply { color = LightDagaraColors.latar.toArgb(); style = Paint.Style.FILL }

    private val left = MARGIN
    private val right = width - MARGIN
    private val contentBottom = height - MARGIN - FOOTER_HEIGHT

    private val columns = measureColumns()
    private val pages: List<Page> = paginate()
    val pageCount: Int = pages.size

    fun drawPage(canvas: Canvas, pageIndex: Int) {
        pages[pageIndex].blocks.forEach { (block, top) -> block.draw(canvas, top) }
        val footer = height - MARGIN
        canvas.drawLine(left, footer - 11f, right, footer - 11f, rule)
        canvas.drawText(document.number, left, footer, muted)
        canvas.drawRight("Halaman ${pageIndex + 1} dari $pageCount", right, footer, muted)
    }

    private fun paginate(): List<Page> {
        val pages = mutableListOf(Page())
        var y = MARGIN
        fun place(block: Block) {
            pages.last().blocks += block to y
            y += block.height
        }
        (listOf(headerBlock()) + document.lines.map(::lineBlock) + totalsBlock() + closingBlocks()).forEach { block ->
            val opensTable = block.isTableRow && pages.last().blocks.none { it.first.isTableRow }
            val needed = block.height + if (opensTable) TABLE_HEADER_HEIGHT else 0f
            if (y + needed > contentBottom && pages.last().blocks.isNotEmpty()) {
                pages += Page()
                y = MARGIN
                place(continuationBlock())
            }
            if (block.isTableRow && pages.last().blocks.none { it.first.isTableRow }) place(tableHeaderBlock())
            place(block)
        }
        return pages
    }

    private fun headerBlock(): Block {
        val documentTitle = QUOTATION_DOCUMENT_TITLE
        val titleWidth = strong.measureText(documentTitle)
        val store = A5TextLayout.wrapText(document.storeName, title, right - left - titleWidth - GAP)
        val valueX = left + document.header.maxOf { muted.measureText(it.label) } + GAP
        val fields = document.header.map { it.label to A5TextLayout.wrapText(it.value, body, right - valueX) }
        val fieldsTop = store.size * TITLE_LINE + 8f
        return Block(fieldsTop + fields.sumOf { it.second.size } * LINE + 12f) { canvas, top ->
            store.forEachIndexed { index, text -> canvas.drawText(text, left, top + 13f + index * TITLE_LINE, title) }
            canvas.drawRight(documentTitle, right, top + 13f, strong)
            var y = top + fieldsTop + LINE_ASCENT
            fields.forEach { (label, values) ->
                canvas.drawText(label, left, y, muted)
                values.forEach { value ->
                    canvas.drawText(value, valueX, y, body)
                    y += LINE
                }
            }
        }
    }

    private fun continuationBlock() = Block(LINE + 10f) { canvas, top ->
        canvas.drawText(listOf(document.storeName, "Lanjutan penawaran").filter(String::isNotEmpty).joinToString(" · ").fitted(), left, top + LINE_ASCENT, strong)
    }

    private fun String.fitted(): String = A5TextLayout.wrapText(this, strong, right - left).first()

    private fun tableHeaderBlock() = Block(TABLE_HEADER_HEIGHT, isTableRow = true) { canvas, top ->
        canvas.drawRect(left, top, right, top + TABLE_HEADER_HEIGHT, tableHeader)
        val y = top + 12f
        canvas.drawText("No.", left + PADDING, y, strong)
        canvas.drawText("Barang", columns.nameLeft, y, strong)
        canvas.drawRight("Banyaknya", columns.quantityRight, y, strong)
        canvas.drawRight("Harga", columns.priceRight, y, strong)
        canvas.drawRight("Jumlah", columns.amountRight, y, strong)
    }

    private fun lineBlock(line: QuotationDocumentLine): Block {
        val name = A5TextLayout.wrapText(line.name, body, columns.nameWidth)
        val quantity = A5TextLayout.wrapText(line.quantity, body, columns.quantityWidth)
        val details = listOfNotNull(line.discount?.let { "Potongan $it" }, line.note?.let { "Catatan: $it" })
            .flatMap { A5TextLayout.wrapText(it, muted, columns.nameWidth) }
        val lines = maxOf(name.size + details.size, quantity.size)
        return Block(lines * LINE + 8f, isTableRow = true) { canvas, top ->
            val first = top + 4f + LINE_ASCENT
            canvas.drawText(line.number.toString(), left + PADDING, first, body)
            name.forEachIndexed { index, text -> canvas.drawText(text, columns.nameLeft, first + index * LINE, body) }
            details.forEachIndexed { index, text -> canvas.drawText(text, columns.nameLeft, first + (name.size + index) * LINE, muted) }
            quantity.forEachIndexed { index, text -> canvas.drawRight(text, columns.quantityRight, first + index * LINE, body) }
            canvas.drawRight(line.unitPrice, columns.priceRight, first, body)
            canvas.drawRight(line.amount, columns.amountRight, first, strong)
            canvas.drawLine(left, top + lines * LINE + 8f, right, top + lines * LINE + 8f, rule)
        }
    }

    private fun totalsBlock(): Block {
        val labelX = minOf(
            right - TOTALS_WIDTH,
            columns.amountRight - GAP - (
                document.amounts.maxOfOrNull { body.measureText(it.label) + body.measureText(it.value) }
                    ?.coerceAtLeast(totalText.measureText("Total") + totalText.measureText(document.total)) ?: 0f
                ),
        ).coerceAtLeast(left)
        return Block(12f + document.amounts.size * TOTALS_LINE + 24f) { canvas, top ->
            var y = top + 12f + LINE_ASCENT
            document.amounts.forEach { amount ->
                canvas.drawText(amount.label, labelX, y, body)
                canvas.drawRight(amount.value, columns.amountRight, y, body)
                y += TOTALS_LINE
            }
            canvas.drawLine(labelX, y - 7f, right, y - 7f, rule)
            canvas.drawText("Total", labelX, y + 7f, totalText)
            canvas.drawRight(document.total, columns.amountRight, y + 7f, totalText)
        }
    }

    private fun closingBlocks(): List<Block> {
        val notes = document.notes?.let { A5TextLayout.wrapText("Catatan: $it", body, right - left) }.orEmpty()
        val closing = A5TextLayout.wrapText(
            "Harga berlaku sampai ${document.validUntil} dan tidak mengikat stok barang. $QUOTATION_DOCUMENT_DISCLAIMER",
            muted,
            right - left,
        )
        return (notes.map { it to body } + listOf("" to body) + closing.map { it to muted }).map { (text, paint) ->
            Block(LINE) { canvas, top -> canvas.drawText(text, left, top + LINE_ASCENT, paint) }
        }
    }

    /** Kolom angka selebar isinya, sehingga harga miliaran tetap utuh dan sisanya untuk nama barang. */
    private fun measureColumns(): Columns {
        fun widest(header: String, paint: Paint, values: List<String>) =
            maxOf(strong.measureText(header), values.maxOfOrNull(paint::measureText) ?: 0f)
        val amount = widest("Jumlah", strong, document.lines.map { it.amount })
        val price = widest("Harga", body, document.lines.map { it.unitPrice })
        val quantity = widest("Banyaknya", body, document.lines.map { it.quantity }).coerceAtMost(MAX_QUANTITY_WIDTH)
        val number = maxOf(strong.measureText("No."), body.measureText(document.lines.size.toString()))
        val amountRight = right - PADDING
        val priceRight = amountRight - amount - GAP
        val quantityRight = priceRight - price - GAP
        val nameLeft = left + PADDING + number + GAP
        return Columns(nameLeft, quantityRight - quantity - GAP - nameLeft, quantity, quantityRight, priceRight, amountRight)
    }

    private class Columns(
        val nameLeft: Float,
        val nameWidth: Float,
        val quantityWidth: Float,
        val quantityRight: Float,
        val priceRight: Float,
        val amountRight: Float,
    )

    private class Block(val height: Float, val isTableRow: Boolean = false, val draw: (Canvas, Float) -> Unit)

    private class Page(val blocks: MutableList<Pair<Block, Float>> = mutableListOf())

    private companion object {
        const val MARGIN = 32f
        const val FOOTER_HEIGHT = 20f
        const val PADDING = 4f
        const val GAP = 10f
        const val LINE = 12f
        const val LINE_ASCENT = 9f
        const val TITLE_LINE = 18f
        const val TOTALS_LINE = 14f
        const val TOTALS_WIDTH = 210f
        const val TABLE_HEADER_HEIGHT = 18f
        const val MAX_QUANTITY_WIDTH = 90f
    }
}

private fun paint(typeface: Typeface, size: Float, color: Color) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.typeface = typeface
    textSize = size
    this.color = color.toArgb()
}

private fun Canvas.drawRight(text: String, x: Float, y: Float, paint: Paint) = drawText(text, x - paint.measureText(text), y, paint)
