package id.dagara.app.ui.transaksi.faktur

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Penulis vektor PDF 1.4 tanpa dependensi tambahan yang dijalankan melalui fungsi gambar tunggal
 * [InvoiceA5Renderer.drawPageInternal] (dipakai ketika `android.graphics.pdf.PdfDocument` tidak
 * tersedia seperti di unit test JVM/Robolectric, menghasilkan berkas PDF 1.4 A5 420x595 pt asli
 * yang dapat dibuka di pembaca PDF dan diekstrak teksnya).
 */
internal fun writeInvoiceA5VectorPdf14(
    plan: InvoiceA5DocumentPlan,
    fonts: InvoiceA5Fonts,
    outputStream: OutputStream,
    observer: InvoiceA5DrawObserver? = null,
) {
    val pageW = InvoiceA5PageSpec.PAGE_WIDTH_PT
    val pageH = InvoiceA5PageSpec.PAGE_HEIGHT_PT
    val scratchBmp = Bitmap.createBitmap(pageW.roundToInt().coerceAtLeast(1), pageH.roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val scratchCanvas = Canvas(scratchBmp)

    val pageStreams = mutableListOf<String>()
    try {
        for (i in 0 until plan.pageCount) {
            val sb = StringBuilder()
            val sink = object : InvoiceA5VectorSink {
                override fun onLine(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, strokeWidth: Float) {
                    sb.append(formatGray(color)).append(" G ")
                    sb.append(fmt(strokeWidth)).append(" w ")
                    sb.append(fmt(x1)).append(' ').append(fmt(pageH - y1)).append(" m ")
                    sb.append(fmt(x2)).append(' ').append(fmt(pageH - y2)).append(" l S\n")
                }

                override fun onRect(left: Float, top: Float, right: Float, bottom: Float, color: Int, fill: Boolean, strokeWidth: Float) {
                    val x = left
                    val y = pageH - bottom
                    val w = right - left
                    val h = bottom - top
                    if (fill) {
                        sb.append(formatGray(color)).append(" g ")
                        sb.append(fmt(x)).append(' ').append(fmt(y)).append(' ').append(fmt(w)).append(' ').append(fmt(h)).append(" re f\n")
                    } else {
                        sb.append(formatGray(color)).append(" G ")
                        sb.append(fmt(strokeWidth)).append(" w ")
                        sb.append(fmt(x)).append(' ').append(fmt(y)).append(' ').append(fmt(w)).append(' ').append(fmt(h)).append(" re S\n")
                    }
                }

                override fun onText(
                    text: String,
                    x: Float,
                    baselineY: Float,
                    fontSize: Float,
                    isBold: Boolean,
                    isItalic: Boolean,
                    color: Int,
                    align: Paint.Align,
                ) {
                    val fontKey = when {
                        isBold && isItalic -> "/F4"
                        isBold -> "/F2"
                        isItalic -> "/F3"
                        else -> "/F1"
                    }
                    // Ukur lebar dengan Helvetica AFM agar perataan kanan/tengah dan batas kotak
                    // di PDF 1.4 tepat akurat, lalu pakai Tz (<=100%) bila Helvetica lebih lebar
                    // dari ukuran Paint asli (Plus Jakarta Sans) sehingga tidak pernah meluap/tumpang tindih.
                    val measurePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = fontSize
                        typeface = when {
                            isBold && isItalic -> fonts.boldItalic
                            isBold -> fonts.bold
                            isItalic -> fonts.italic
                            else -> fonts.regular
                        }
                    }
                    val targetW = measurePaint.measureText(text)
                    val helvW = estimateHelveticaWidthPt(text, fontSize, isBold)
                    val hScale = if (helvW > targetW && targetW > 0f) {
                        ((targetW / helvW) * 100f).coerceIn(72f, 100f)
                    } else {
                        100f
                    }
                    val effectiveW = helvW * (hScale / 100f)
                    val drawX = when (align) {
                        Paint.Align.CENTER -> x - effectiveW * 0.5f
                        Paint.Align.RIGHT -> x - effectiveW
                        else -> x
                    }
                    val pdfY = pageH - baselineY
                    sb.append("BT ")
                    sb.append(formatGray(color)).append(" g ")
                    sb.append(fontKey).append(' ').append(fmt(fontSize)).append(" Tf ")
                    if (hScale < 99.9f) {
                        sb.append(fmt(hScale)).append(" Tz ")
                    }
                    sb.append("1 0 0 1 ").append(fmt(drawX)).append(' ').append(fmt(pdfY)).append(" Tm ")
                    sb.append('(').append(escapePdfString(text)).append(") Tj")
                    if (hScale < 99.9f) {
                        sb.append(" 100 Tz")
                    }
                    sb.append(" ET\n")
                }
            }
            InvoiceA5Renderer.drawPageInternal(scratchCanvas, plan, i, fonts, observer, sink)
            pageStreams += sb.toString()
        }
    } finally {
        scratchBmp.recycle()
    }

    // Susun struktur objek PDF 1.4 standar:
    // 1: Catalog, 2: Pages, 3..6: Font F1..F4 (Helvetica variants, WinAnsiEncoding)
    // Setiap halaman i: Page obj = 7 + i*2, Content obj = 8 + i*2
    val objects = mutableListOf<ByteArray>()
    fun addObj(content: String): Int {
        objects += content.toByteArray(StandardCharsets.ISO_8859_1)
        return objects.size
    }

    val pageObjIds = pageStreams.indices.map { idx -> 7 + idx * 2 }
    addObj("<< /Type /Catalog /Pages 2 0 R >>")
    addObj("<< /Type /Pages /Kids [${pageObjIds.joinToString(" ") { "$it 0 R" }}] /Count ${pageObjIds.size} >>")
    addObj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
    addObj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>")
    addObj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Oblique /Encoding /WinAnsiEncoding >>")
    addObj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-BoldOblique /Encoding /WinAnsiEncoding >>")

    pageStreams.forEachIndexed { idx, stream ->
        val contentObjId = 8 + idx * 2
        addObj(
            "<< /Type /Page /Parent 2 0 R " +
                "/MediaBox [0 0 ${fmt(pageW)} ${fmt(pageH)}] " +
                "/Resources << /Font << /F1 3 0 R /F2 4 0 R /F3 5 0 R /F4 6 0 R >> >> " +
                "/Contents $contentObjId 0 R >>",
        )
        val streamBytes = stream.toByteArray(StandardCharsets.ISO_8859_1)
        addObj("<< /Length ${streamBytes.size} >>\nstream\n$stream\nendstream")
    }

    val out = ByteArrayOutputStream()
    out.write("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n".toByteArray(StandardCharsets.ISO_8859_1))
    val offsets = mutableListOf<Int>()
    objects.forEachIndexed { idx, bytes ->
        offsets += out.size()
        out.write("${idx + 1} 0 obj\n".toByteArray(StandardCharsets.ISO_8859_1))
        out.write(bytes)
        out.write("\nendobj\n".toByteArray(StandardCharsets.ISO_8859_1))
    }
    val xrefOffset = out.size()
    out.write("xref\n0 ${objects.size + 1}\n".toByteArray(StandardCharsets.ISO_8859_1))
    out.write("0000000000 65535 f \n".toByteArray(StandardCharsets.ISO_8859_1))
    offsets.forEach { offset ->
        out.write(String.format(Locale.US, "%010d 00000 n \n", offset).toByteArray(StandardCharsets.ISO_8859_1))
    }
    out.write(
        ("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
            .toByteArray(StandardCharsets.ISO_8859_1),
    )
    outputStream.write(out.toByteArray())
}

private fun formatGray(color: Int): String {
    val g = (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f
    return fmt(g.coerceIn(0f, 1f))
}

private fun fmt(v: Float): String = String.format(Locale.US, "%.2f", v)

// Lebar glif standar Adobe AFM (satuan 1/1000 em) untuk ASCII 0x20..0x7E.
private val HELVETICA_WIDTHS = intArrayOf(
    278, 278, 355, 556, 556, 889, 667, 191, 333, 333, 389, 584, 278, 333, 278, 278,
    556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 278, 278, 584, 584, 584, 556,
    1015, 667, 667, 722, 722, 667, 611, 778, 722, 278, 500, 667, 556, 833, 722, 778,
    667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 278, 278, 278, 469, 556,
    333, 556, 556, 500, 556, 556, 278, 556, 556, 222, 222, 500, 222, 833, 556, 556,
    556, 556, 333, 500, 278, 556, 500, 722, 500, 500, 500, 334, 260, 334, 584,
)

private val HELVETICA_BOLD_WIDTHS = intArrayOf(
    278, 333, 474, 556, 556, 889, 722, 238, 333, 333, 389, 584, 278, 333, 278, 278,
    556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 333, 333, 584, 584, 584, 611,
    975, 722, 722, 722, 722, 667, 611, 778, 722, 278, 556, 722, 611, 833, 722, 778,
    667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 333, 278, 333, 584, 556,
    333, 556, 611, 556, 611, 556, 333, 611, 611, 278, 278, 556, 278, 889, 611, 611,
    611, 611, 389, 556, 333, 611, 556, 778, 556, 556, 500, 389, 280, 389, 584,
)

private fun estimateHelveticaWidthPt(text: String, fontSize: Float, isBold: Boolean): Float {
    val table = if (isBold) HELVETICA_BOLD_WIDTHS else HELVETICA_WIDTHS
    var total = 0
    for (ch in text) {
        val code = when (ch) {
            '\u2212', '\u2013', '\u2014' -> '-'.code
            '\u00D7' -> 'x'.code
            '\u00B7' -> '.'.code
            else -> ch.code
        }
        total += if (code in 0x20..0x7E) table[code - 0x20] else 556
    }
    return (total / 1000f) * fontSize
}

private fun escapePdfString(raw: String): String {
    val sb = StringBuilder(raw.length + 8)
    for (ch in raw) {
        when (ch) {
            '\\' -> sb.append("\\\\")
            '(' -> sb.append("\\(")
            ')' -> sb.append("\\)")
            '\u2212', '\u2013', '\u2014' -> sb.append('-')
            '\u00B7' -> sb.append("\\267") // middle dot in WinAnsi
            '\u00D7' -> sb.append('x')
            else -> if (ch.code in 0x20..0x7E) sb.append(ch) else if (ch.code in 0xA0..0xFF) sb.append(ch) else sb.append(' ')
        }
    }
    return sb.toString()
}
