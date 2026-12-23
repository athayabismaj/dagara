package id.dagara.app.ui.transaksi.dokumen

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import id.dagara.app.R
import id.dagara.app.data.local.document.DocumentSessionStore
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.roundToInt

/**
 * Spesifikasi ukuran kertas A5 standar (148 x 210 mm) dalam satuan PostScript points (72 pt/in).
 * Dipakai bersama oleh Faktur Penjualan A5 dan Surat Jalan A5.
 */
object A5PageSpec {
    const val PAGE_WIDTH_PT = 420f
    const val PAGE_HEIGHT_PT = 595f
    const val MARGIN_X = 24f
    const val MARGIN_TOP = 24f
    const val MARGIN_BOTTOM = 24f
    const val PRINTABLE_WIDTH = PAGE_WIDTH_PT - (MARGIN_X * 2f)
    const val PAGE_FOOTER_RESERVE = 14f
    const val CONTENT_BOTTOM = PAGE_HEIGHT_PT - MARGIN_BOTTOM - PAGE_FOOTER_RESERVE
}

/**
 * Keluarga huruf bersama untuk pratinjau Canvas dan PDF A5.
 */
data class A5DocumentFonts(
    val regular: Typeface,
    val bold: Typeface,
    val italic: Typeface,
    val boldItalic: Typeface,
) {
    companion object {
        fun default(): A5DocumentFonts = A5DocumentFonts(
            regular = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL),
            bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD),
            italic = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC),
            boldItalic = Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC),
        )

        fun loadFrom(context: Context): A5DocumentFonts {
            val base = runCatching {
                ResourcesCompat.getFont(context, R.font.plus_jakarta_sans)
            }.getOrNull() ?: return default()
            return A5DocumentFonts(
                regular = Typeface.create(base, Typeface.NORMAL),
                bold = Typeface.create(base, Typeface.BOLD),
                italic = Typeface.create(base, Typeface.ITALIC),
                boldItalic = Typeface.create(base, Typeface.BOLD_ITALIC),
            )
        }
    }
}

/**
 * Sink vektor opsional untuk penulis PDF 1.4 di unit test JVM/Robolectric.
 */
internal interface A5VectorSink {
    fun onLine(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, strokeWidth: Float)
    fun onRect(left: Float, top: Float, right: Float, bottom: Float, color: Int, fill: Boolean, strokeWidth: Float)
    fun onText(
        text: String,
        x: Float,
        baselineY: Float,
        fontSize: Float,
        isBold: Boolean,
        isItalic: Boolean,
        color: Int,
        align: Paint.Align,
    )
}

/**
 * Satu halaman hasil pembagian item dokumen A5.
 */
internal data class A5PaginatedPage<T>(
    val pageIndex: Int,
    val items: List<T>,
    val includeBottomBlock: Boolean,
)

/**
 * Utilitas pengukuran, pemecahan baris teks, dan pembagian halaman bersama untuk dokumen A5.
 */
object A5TextLayout {
    fun lineHeight(paint: Paint): Float = paint.fontMetrics.let { it.descent - it.ascent }

    fun ascentOffset(paint: Paint): Float = -paint.fontMetrics.ascent

    fun descent(paint: Paint): Float = paint.fontMetrics.descent

    fun linesHeight(lines: List<String>, paint: Paint, extraGap: Float): Float {
        if (lines.isEmpty()) return 0f
        val lh = lineHeight(paint)
        return lines.size * lh + (lines.size - 1) * extraGap
    }

    /**
     * Memecah teks berdasarkan lebar piksel sebenarnya dari [paint].
     * Mendukung baris baru eksplisit dan pemotongan karakter untuk kata panjang tanpa spasi.
     */
    fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val safeMax = maxWidth.coerceAtLeast(12f)
        val result = mutableListOf<String>()
        val paragraphs = text.replace("\r\n", "\n").split('\n')
        for (para in paragraphs) {
            val trimmed = para.trim()
            if (trimmed.isEmpty()) {
                result += ""
                continue
            }
            var current = ""
            val words = trimmed.split(Regex("\\s+"))
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= safeMax) {
                    current = candidate
                } else {
                    if (current.isNotEmpty()) {
                        result += current
                        current = ""
                    }
                    if (paint.measureText(word) <= safeMax) {
                        current = word
                    } else {
                        var idx = 0
                        while (idx < word.length) {
                            val count = paint.breakText(word, idx, word.length, true, safeMax, null).coerceAtLeast(1)
                            result += word.substring(idx, (idx + count).coerceAtMost(word.length))
                            idx += count
                        }
                    }
                }
            }
            if (current.isNotEmpty()) result += current
        }
        return result
    }
}

/**
 * Membagi daftar item dan blok bawah (ringkasan + tanda tangan + catatan kaki) ke halaman A5.
 * Blok bawah tidak pernah terpisah lintas halaman.
 */
internal fun <T> paginateA5Items(
    items: List<T>,
    itemHeight: (T) -> Float,
    firstPageStartY: Float,
    continuationPageStartY: Float,
    tableHeaderHeight: Float,
    contentBottom: Float,
    summaryGap: Float,
    totalBottomBlockHeight: Float,
): List<A5PaginatedPage<T>> {
    if (items.isEmpty()) {
        return listOf(A5PaginatedPage(pageIndex = 0, items = emptyList(), includeBottomBlock = true))
    }
    val pages = mutableListOf<A5PaginatedPage<T>>()
    var cursor = 0
    var pageIndex = 0
    while (cursor < items.size) {
        val startY = if (pageIndex == 0) firstPageStartY else continuationPageStartY
        var y = startY + tableHeaderHeight
        val pageItems = mutableListOf<T>()
        while (cursor < items.size) {
            val item = items[cursor]
            val h = itemHeight(item)
            if (y + h <= contentBottom || pageItems.isEmpty()) {
                pageItems += item
                y += h
                cursor++
            } else {
                break
            }
        }
        val isLastItemsPage = cursor >= items.size
        if (isLastItemsPage) {
            val spaceLeft = contentBottom - (y + summaryGap)
            if (spaceLeft >= totalBottomBlockHeight) {
                pages += A5PaginatedPage(pageIndex, pageItems, includeBottomBlock = true)
            } else {
                pages += A5PaginatedPage(pageIndex, pageItems, includeBottomBlock = false)
                pages += A5PaginatedPage(pageIndex + 1, emptyList(), includeBottomBlock = true)
            }
        } else {
            pages += A5PaginatedPage(pageIndex, pageItems, includeBottomBlock = false)
        }
        pageIndex++
    }
    return pages
}

internal fun drawA5Line(
    canvas: Canvas,
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    paint: Paint,
    vectorSink: A5VectorSink?,
) {
    canvas.drawLine(x1, y1, x2, y2, paint)
    vectorSink?.onLine(x1, y1, x2, y2, paint.color, paint.strokeWidth)
}

internal fun drawA5Rect(
    canvas: Canvas,
    rect: RectF,
    paint: Paint,
    vectorSink: A5VectorSink?,
) {
    canvas.drawRect(rect, paint)
    vectorSink?.onRect(
        rect.left,
        rect.top,
        rect.right,
        rect.bottom,
        paint.color,
        paint.style == Paint.Style.FILL,
        paint.strokeWidth,
    )
}

internal fun emitA5VectorText(
    vectorSink: A5VectorSink?,
    text: String,
    x: Float,
    baselineY: Float,
    paint: Paint,
) {
    if (vectorSink == null || text.isEmpty()) return
    val tf = paint.typeface
    vectorSink.onText(
        text = text,
        x = x,
        baselineY = baselineY,
        fontSize = paint.textSize,
        isBold = tf?.isBold == true,
        isItalic = tf?.isItalic == true,
        color = paint.color,
        align = paint.textAlign,
    )
}

/**
 * Keluaran PDF A5 bersama berbasis `android.graphics.pdf.PdfDocument`, `PrintManager`, dan `FileProvider`.
 */
object A5PdfOutput {
    fun writePdf(
        pageCount: Int,
        outputStream: OutputStream,
        pageWidthPt: Float = A5PageSpec.PAGE_WIDTH_PT,
        pageHeightPt: Float = A5PageSpec.PAGE_HEIGHT_PT,
        drawPage: (Canvas, Int) -> Unit,
    ) {
        val pdf = PdfDocument()
        try {
            val pageW = pageWidthPt.roundToInt()
            val pageH = pageHeightPt.roundToInt()
            for (i in 0 until pageCount) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, i + 1).create()
                val page = pdf.startPage(pageInfo)
                drawPage(page.canvas, i)
                pdf.finishPage(page)
            }
            pdf.writeTo(outputStream)
        } finally {
            pdf.close()
        }
    }

    fun createShareablePdfFile(
        context: Context,
        filePrefix: String,
        documentNumber: String,
        pageCount: Int,
        drawPage: (Canvas, Int) -> Unit,
    ): File {
        val docsDir = File(context.cacheDir, DocumentSessionStore.TEMP_DOCUMENTS_DIR).apply { mkdirs() }
        val safeNo = documentNumber.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { filePrefix }
        val outFile = File(docsDir, "$filePrefix-$safeNo.pdf")
        FileOutputStream(outFile).use { fos ->
            writePdf(pageCount = pageCount, outputStream = fos, drawPage = drawPage)
        }
        return outFile
    }

    fun sharePdfFile(
        context: Context,
        file: File,
        subject: String,
        chooserTitle: String,
        errorMessage: String,
        onError: (String) -> Unit = {},
    ) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, subject)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        }.onFailure {
            onError(errorMessage)
        }
    }

    fun printPdf(
        context: Context,
        jobName: String,
        fileName: String,
        pageCount: Int,
        failMessage: String,
        colorMode: Int = PrintAttributes.COLOR_MODE_MONOCHROME,
        drawPage: (Canvas, Int) -> Unit,
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        printManager.print(
            jobName,
            A5PdfPrintAdapter(fileName, pageCount, failMessage, drawPage),
            PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A5)
                .setColorMode(colorMode)
                .build(),
        )
    }
}

private class A5PdfPrintAdapter(
    private val fileName: String,
    private val pageCount: Int,
    private val failMessage: String,
    private val drawPage: (Canvas, Int) -> Unit,
) : PrintDocumentAdapter() {

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        signal: CancellationSignal,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        if (signal.isCanceled) {
            callback.onLayoutCancelled()
            return
        }
        callback.onLayoutFinished(
            PrintDocumentInfo.Builder(fileName)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(pageCount)
                .build(),
            true,
        )
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        signal: CancellationSignal,
        callback: WriteResultCallback,
    ) {
        try {
            if (signal.isCanceled) {
                callback.onWriteCancelled()
                return
            }
            FileOutputStream(destination.fileDescriptor).use { fos ->
                A5PdfOutput.writePdf(pageCount = pageCount, outputStream = fos, drawPage = drawPage)
            }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (error: Exception) {
            callback.onWriteFailed(error.message ?: failMessage)
        }
    }
}
