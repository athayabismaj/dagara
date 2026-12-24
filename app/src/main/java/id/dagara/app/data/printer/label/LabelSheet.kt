package id.dagara.app.data.printer.label

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import java.io.OutputStream
import kotlin.math.floor

/** Satu produk di antrean label. */
data class LabelItem(val productId: String, val content: LabelContent, val copies: Int)

fun List<LabelItem>.totalLabels(): Int = sumOf(LabelItem::copies)

/** Pembagian kotak label di kertas; ukuran kotak tetap, jadi lebar garis barcode tidak ikut mengecil di kertas lain. */
data class LabelSheetGrid(val pageWidth: Int, val pageHeight: Int) {
    val columns = fit(pageWidth, CELL_WIDTH)
    val rows = fit(pageHeight, CELL_HEIGHT)
    val perPage = columns * rows
    private val left = (pageWidth - columns * CELL_WIDTH - (columns - 1) * GAP) / 2
    private val top = MARGIN

    fun pageCount(labels: Int): Int = ((labels + perPage - 1) / perPage).coerceAtLeast(1)

    fun cellLeft(index: Int): Float = left + index % columns * (CELL_WIDTH + GAP)

    fun cellTop(index: Int): Float = top + index / columns * (CELL_HEIGHT + GAP)

    private fun fit(page: Int, cell: Float): Int = floor((page - MARGIN * 2 + GAP) / (cell + GAP)).toInt().coerceAtLeast(1)

    companion object {
        const val CELL_WIDTH = 179f
        const val CELL_HEIGHT = 126f
        private const val MARGIN = 20f
        private const val GAP = 8f
    }
}

/** Menggambar lembar label per halaman. Label sama hanya disusun sekali, jadi ribuan label tidak menumpuk di memori. */
class LabelSheetWriter(private val items: List<LabelItem>, private val renderer: LabelRenderer) {
    /** Nomor label terakhir + 1 dari tiap produk. */
    private val ends = items.runningFold(0) { sum, item -> sum + item.copies }.drop(1)
    private var laidOut: Pair<Int, LabelLayout>? = null
    private val border = Paint().apply {
        color = Color.LTGRAY
        style = Paint.Style.STROKE
        strokeWidth = 0.5f
    }
    val total: Int = items.totalLabels()

    fun drawPage(canvas: Canvas, grid: LabelSheetGrid, page: Int) {
        val paper = LabelPaper.A4_CELL
        val first = page * grid.perPage
        for (number in first until minOf(first + grid.perPage, total)) {
            val left = grid.cellLeft(number - first)
            val top = grid.cellTop(number - first)
            canvas.drawRect(left, top, left + LabelSheetGrid.CELL_WIDTH, top + LabelSheetGrid.CELL_HEIGHT, border)
            canvas.save()
            canvas.translate(left + (LabelSheetGrid.CELL_WIDTH - paper.width) / 2, top + (LabelSheetGrid.CELL_HEIGHT - paper.height) / 2)
            renderer.draw(canvas, layoutOf(number), paper)
            canvas.restore()
        }
    }

    /** Menulis halaman [pages] sebagai PDF; `false` bila dibatalkan di tengah jalan. */
    fun writePdf(output: OutputStream, grid: LabelSheetGrid, pages: List<Int>, isCanceled: () -> Boolean): Boolean {
        val document = PdfDocument()
        try {
            for (page in pages) {
                if (isCanceled()) return false
                val pdfPage = document.startPage(PdfDocument.PageInfo.Builder(grid.pageWidth, grid.pageHeight, page + 1).create())
                drawPage(pdfPage.canvas, grid, page)
                document.finishPage(pdfPage)
            }
            if (isCanceled()) return false
            document.writeTo(output)
            return true
        } finally {
            document.close()
        }
    }

    internal fun itemIndexOf(label: Int): Int = ends.binarySearch(label + 1).let { if (it >= 0) it else -it - 1 }

    private fun layoutOf(label: Int): LabelLayout {
        val index = itemIndexOf(label)
        laidOut?.let { (cached, layout) -> if (cached == index) return layout }
        return renderer.layout(items[index].content).also { laidOut = index to it }
    }
}
